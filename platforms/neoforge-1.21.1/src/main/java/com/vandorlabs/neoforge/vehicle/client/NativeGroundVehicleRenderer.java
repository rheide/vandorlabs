package com.vandorlabs.neoforge.vehicle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.physics.RigidTransform;
import com.vandorlabs.neoforge.apu.NativeApuBlock;
import com.vandorlabs.neoforge.NativeCanopyHud;
import com.vandorlabs.neoforge.NativeCanopyRenderer;
import com.vandorlabs.neoforge.NativeVehicleStatusRenderer;
import com.vandorlabs.neoforge.builders.NativeBuilderBindings;
import com.vandorlabs.neoforge.builders.NativeBuilderEntity;
import com.vandorlabs.neoforge.gear.NativeGearBlock;
import com.vandorlabs.neoforge.gear.NativeGearEntity;
import com.vandorlabs.neoforge.gear.client.NativeGearRenderer;
import com.vandorlabs.neoforge.landing.NativeSideWheel;
import com.vandorlabs.neoforge.propulsion.NativePropulsionParticles;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.transfer.client.NativeSnapshotPalette;
import com.vandorlabs.neoforge.transfer.client.NativeSnapshotPalette.Palette;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleCanopies;
import com.vandorlabs.neoforge.vehicle.NativeVehicleMechanisms;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.NativeVehicleVisual;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Uses the public snapshot and the same baked palette as other native moving blocks. */
@EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NativeGroundVehicleRenderer extends EntityRenderer<NativeGroundVehicle> {
    private static final int MAX_CACHE = 16 * 1024 * 1024;
    private static final int MAX_QUADS = 8 * 1024 * 1024;
    private static final Map<NativeVehicleVisual, Mesh> MESHES = new WeakHashMap<>();
    private static Object level;

    private record Key(BlockState state, BlockPos tile, CompoundTag appearance) {}
    private record Cell(BlockPos pos, Palette palette, NativeGearEntity arm, NativeVehicleCanopies.Visual canopy) {
        boolean mechanism() { return palette == null && arm == null && canopy == null; }
    }
    private static final class Mesh {
        final List<List<Cell>> bodies;
        final int bytes;
        int lastExhaustTick = Integer.MIN_VALUE;

        Mesh(List<List<Cell>> bodies, int bytes) {
            this.bodies = bodies;
            this.bytes = bytes;
        }
    }

    private final NativeVehicleStatusRenderer status;
    private final BlockPos.MutableBlockPos lightPosition=new BlockPos.MutableBlockPos();
    private final Matrix3f hullRotation = new Matrix3f();
    private final Matrix3f bodyRotation = new Matrix3f();
    private final Matrix4f bodyMatrix = new Matrix4f();

    public NativeGroundVehicleRenderer(EntityRendererProvider.Context context) {
        super(context);
        status = new NativeVehicleStatusRenderer(context.getFont());
    }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        if (NativeVehicleBindings.VEHICLE != null) event.registerEntityRenderer(NativeVehicleBindings.VEHICLE, NativeGroundVehicleRenderer::new);
    }

    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) ignored -> clear());
    }

    static void clear() { MESHES.clear(); level = null; }

    private static Mesh mesh(NativeGroundVehicle craft, NativeVehicleVisual visual) {
        if (level != craft.level()) {
            clear();
            level = craft.level();
        }
        var existing = MESHES.get(visual);
        if (existing != null) return existing;
        var materials = new HashMap<Key, Palette>();
        int bodyCount = craft.bodyCount();
        var bodies = new ArrayList<List<Cell>>(bodyCount);
        for (int body = 0; body < bodyCount; body++) bodies.add(new ArrayList<>());
        int bytes = 256 + visual.cells().size() * 96;
        int quadBytes = 0;
        for (var cell : visual.cells()) {
            var cells = bodies.get(craft.bodyAt(cell.pos()));
            if (cell.state().getBlock() instanceof NativeGearBlock) {
                var arm = craft.visualArm(cell.pos());
                if (arm != null) {
                    cells.add(new Cell(cell.pos(), null, arm, null));
                    bytes += 1024;
                }
                continue;
            }
            if (NativeVehicleCanopies.block(cell.state())) {
                var canopy = craft.canopy(cell.pos());
                if (canopy != null) {
                    cells.add(new Cell(cell.pos(), null, null, canopy));
                    bytes += 1024;
                }
                continue;
            }
            if (NativeVehicleMechanisms.block(cell.state())) {
                var mechanisms = craft.mechanisms();
                if (mechanisms.door(cell.pos()) != null || mechanisms.trapdoor(cell.pos()) != null
                        || mechanisms.segmented(cell.pos()) != null) cells.add(new Cell(cell.pos(), null, null, null));
                continue;
            }
            var at = craft.blockPosition().offset(cell.pos());
            var key = new Key(cell.state(), cell.state().hasBlockEntity() ? cell.pos() : null, cell.appearance());
            var palette = materials.get(key);
            if (palette == null) {
                palette = NativeSnapshotPalette.build(craft.level(), at, cell.state(), key.appearance, MAX_QUADS - quadBytes);
                quadBytes += palette.quadBytes();
                bytes += palette.retainedBytes();
                materials.put(key, palette);
            }
            cells.add(new Cell(cell.pos(), palette, null, null));
        }
        var built = new Mesh(bodies.stream().map(List::copyOf).toList(), bytes);
        int used = MESHES.values().stream().mapToInt(value -> value.bytes).sum();
        while (used + bytes > MAX_CACHE && !MESHES.isEmpty()) {
            var iterator = MESHES.entrySet().iterator();
            used -= iterator.next().getValue().bytes;
            iterator.remove();
        }
        if (bytes <= MAX_CACHE) MESHES.put(visual, built);
        return built;
    }

    @Override public ResourceLocation getTextureLocation(NativeGroundVehicle craft) { return InventoryMenu.BLOCK_ATLAS; }

    @Override public void render(NativeGroundVehicle craft, float entityYaw, float partial, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        var visual = craft.visual();
        if (visual == null || !craft.admitted()) return;
        var world = craft.level();
        var client = Minecraft.getInstance();
        var mesh = mesh(craft, visual);
        float yaw = Mth.rotLerp(partial, craft.yRotO, craft.getYRot());
        float pitch = craft.renderPitch(partial);
        float bank = craft.renderBank(partial);
        double originX=Mth.lerp(partial,craft.xo,craft.getX());
        double originY=Mth.lerp(partial,craft.yo,craft.getY());
        double originZ=Mth.lerp(partial,craft.zo,craft.getZ());
        hullRotation.rotationY(-yaw*Mth.DEG_TO_RAD);
        if(pitch!=0)hullRotation.rotate(pitch*Mth.DEG_TO_RAD,-craft.facing().getStepZ(),0,craft.facing().getStepX());
        if(bank!=0)hullRotation.rotate(bank*Mth.DEG_TO_RAD,craft.facing().getStepX(),0,craft.facing().getStepZ());
        boolean emitExhaust = mesh.lastExhaustTick != craft.tickCount;
        mesh.lastExhaustTick = craft.tickCount;
        poses.pushPose();
        try {
            poses.mulPose(Axis.YP.rotationDegrees(-yaw));
            if (pitch != 0) poses.mulPose(Axis.of(new Vector3f(-craft.facing().getStepZ(), 0, craft.facing().getStepX())).rotationDegrees(pitch));
            if (bank != 0) poses.mulPose(Axis.of(new Vector3f(craft.facing().getStepX(), 0, craft.facing().getStepZ())).rotationDegrees(bank));
            for (int body = 0; body < mesh.bodies.size(); body++) {
                var cells = mesh.bodies.get(body);
                if (cells.isEmpty()) continue;
                var pose = craft.bodyTransform(body, partial);
                double worldX = originX + hullRotation.m00()*pose.x + hullRotation.m10()*pose.y + hullRotation.m20()*pose.z;
                double worldY = originY + hullRotation.m01()*pose.x + hullRotation.m11()*pose.y + hullRotation.m21()*pose.z;
                double worldZ = originZ + hullRotation.m02()*pose.x + hullRotation.m12()*pose.y + hullRotation.m22()*pose.z;
                bodyRotation.set(hullRotation);
                poses.pushPose();
                try {
                    if (pose != RigidTransform.IDENTITY) {
                        setBodyMatrix(bodyMatrix, pose);
                        poses.mulPose(bodyMatrix);
                        bodyRotation.set(bodyMatrix);
                        hullRotation.mul(bodyRotation, bodyRotation);
                    }
                    poses.translate(-.5, 0, -.5);
                    for (var cell : cells) {
                        var palette = cell.palette;
                        // A deck can rest half a cell above its logical owner. Sample its drawn center so
                        // floor rounding cannot borrow the light inside the opaque road beneath it.
                        double x=cell.pos.getX(),y=cell.pos.getY()+.5,z=cell.pos.getZ();
                        var at=lightPosition.set(worldX + bodyRotation.m00()*x + bodyRotation.m10()*y + bodyRotation.m20()*z,
                            worldY + bodyRotation.m01()*x + bodyRotation.m11()*y + bodyRotation.m21()*z,
                            worldZ + bodyRotation.m02()*x + bodyRotation.m12()*y + bodyRotation.m22()*z);
                        int cellLight = !craft.highFlight() && world.hasChunkAt(at) ? LevelRenderer.getLightColor(world, at) : light;
                        poses.pushPose();
                        try {
                            poses.translate(cell.pos.getX(), cell.pos.getY(), cell.pos.getZ());
                            if (cell.mechanism()) {
                                renderMechanism(craft, cell.pos, poses, buffers, cellLight);
                                continue;
                            }
                            if (cell.canopy != null) {
                                var canopy = cell.canopy;
                                var bake = NativeCanopyRenderer.currentBake();
                                if (bake != null) {
                                    var draw = bake.draw(canopy.canopy(), canopy.progress());
                                    draw.emit(poses.last(), buffers, cellLight, OverlayTexture.NO_OVERLAY, true, true);
                                    NativeCanopyHud.draw(draw, canopy.canopy(), craft, cell.pos, partial, poses, buffers);
                                }
                                continue;
                            }
                            if (cell.arm != null) {
                                NativeGearRenderer.renderCarried(cell.arm, craft.armPose(cell.pos), world, at, partial, poses, buffers, cellLight, OverlayTexture.NO_OVERLAY);
                                continue;
                            }
                            if (palette.state().getBlock() instanceof NativeSideWheel
                                    && palette.state().getValue(NativeSideWheel.PART) == 0) {
                                float steering = craft.wheelSteering(cell.pos);
                                if (steering != 0) {
                                    var centre = craft.wheelCentre(cell.pos);
                                    poses.translate(centre.x, 0, centre.z);
                                    poses.mulPose(Axis.YP.rotationDegrees(steering));
                                    poses.translate(-centre.x, 0, -centre.z);
                                }
                            }
                            if (palette.state().getBlock() instanceof NativeApuBlock) {
                                int flags = craft.apuFlags(cell.pos);
                                var state = flags < 0 ? palette.state() : palette.state().setValue(NativeApuBlock.RUNNING, (flags & 1) != 0)
                                        .setValue(NativeApuBlock.INLET, (flags & 2) != 0);
                                if (state != palette.state()) {
                                    client.getBlockRenderer().renderSingleBlock(state, poses, buffers, cellLight,
                                            OverlayTexture.NO_OVERLAY, palette.data(), null);
                                    continue;
                                }
                            }
                            if (palette.fallback()) {
                                client.getBlockRenderer().renderSingleBlock(palette.state(), poses, buffers, cellLight,
                                        OverlayTexture.NO_OVERLAY, palette.data(), null);
                            } else for (var layer : palette.layers()) {
                                var buffer = buffers.getBuffer(layer.type());
                                for (var quad : layer.quads()) {
                                    int tint = quad.isTinted() ? client.getBlockColors().getColor(palette.state(), world, at, quad.getTintIndex()) : 0xffffff;
                                    float shade = world.getShade(quad.getDirection(), quad.isShade());
                                    buffer.putBulkData(poses.last(), quad, (tint >> 16 & 255) / 255F * shade,
                                            (tint >> 8 & 255) / 255F * shade, (tint & 255) / 255F * shade,
                                            1, cellLight, OverlayTexture.NO_OVERLAY);
                                }
                            }
                            var tile = palette.tile();
                            if (tile instanceof NativeBuilderEntity builder && builder.maxwell()) {
                                builder.updateCarriedMaxwellEngine(craft.maxwellSettings(cell.pos).engine());
                                int gauge = craft.maxwellGauge(cell.pos);
                                if (gauge >= 0) builder.updateCarriedMaxwellVisual(gauge >>> 4, gauge & 15);
                                if (emitExhaust && builder.driveLevel() == 15 && world instanceof ClientLevel level) {
                                    exhaust(level, builder, cell.pos, new Vec3(worldX, worldY, worldZ), bodyRotation);
                                }
                                // The entity already passed culling. Render the detached engine at
                                // the hull pose with current light, independent of its cached block position.
                                client.getBlockEntityRenderDispatcher().renderItem(builder, poses, buffers, cellLight,
                                        OverlayTexture.NO_OVERLAY);
                            } else if (tile instanceof NativeScreenEntity screen) {
                                status.renderScreen(craft, cell.pos, screen, poses, buffers, cellLight, OverlayTexture.NO_OVERLAY);
                            } else if (tile instanceof com.vandorlabs.neoforge.glass.NativeGlassEntity glass) {
                                com.vandorlabs.neoforge.client.NativeGlassBlockEntityRenderer.renderGlass(glass,craft,cell.pos,poses,buffers,cellLight,
                                        OverlayTexture.NO_OVERLAY);
                            } else if (tile instanceof com.vandorlabs.neoforge.shape.NativeWallEntity wall && wall.isGlass()) {
                                com.vandorlabs.neoforge.NativePanelPlaybackRenderer.renderWall(wall,craft,cell.pos,poses,buffers,cellLight,
                                        OverlayTexture.NO_OVERLAY);
                            } else if (tile instanceof com.vandorlabs.neoforge.seating.NativeChairEntity seat
                                    && seat.kind() == com.vandorlabs.neoforge.seating.NativeSeatKind.COCKPIT
                                    && client.getBlockEntityRenderDispatcher().getRenderer(seat) instanceof com.vandorlabs.neoforge.NativeCockpitLiftRenderer cockpit) {
                                cockpit.renderCarried(seat, craft, cell.pos, poses, buffers, cellLight, OverlayTexture.NO_OVERLAY);
                            } else if (tile != null && client.getBlockEntityRenderDispatcher().getRenderer(tile) != null) {
                                client.getBlockEntityRenderDispatcher().render(tile, partial, poses, buffers);
                            }
                        } finally {
                            poses.popPose();
                        }
                    }
                } finally {
                    poses.popPose();
                }
            }
        } finally {
            poses.popPose();
        }
    }

    private static void renderMechanism(NativeGroundVehicle craft, BlockPos pos, PoseStack poses,
                                        MultiBufferSource buffers, int light) {
        var mechanism = craft.mechanisms();
        var trapdoor = mechanism.trapdoor(pos);
        if (trapdoor != null) {
            com.vandorlabs.neoforge.NativeTrapdoorRenderer.render(trapdoor, craft, pos, poses, buffers, light,
                    OverlayTexture.NO_OVERLAY);
            return;
        }
        var door = mechanism.door(pos);
        if (door != null) {
            com.vandorlabs.neoforge.NativeDoorRenderer.renderCarried(door, craft, pos, poses, buffers, light,
                    OverlayTexture.NO_OVERLAY);
            return;
        }
        var segmented = mechanism.segmented(pos);
        if (segmented != null) {
            var lights = new int[segmented.visual().height()];
            java.util.Arrays.fill(lights, light);
            com.vandorlabs.neoforge.NativeSegmentedRenderer.render(segmented.visual(), segmented.motion(), craft, pos,
                    poses, buffers, lights, OverlayTexture.NO_OVERLAY);
        }
    }

    private static void setBodyMatrix(Matrix4f matrix, RigidTransform transform) {
        var r = transform.r;
        matrix.set((float) r[0], (float) r[3], (float) r[6], 0,
                (float) r[1], (float) r[4], (float) r[7], 0,
                (float) r[2], (float) r[5], (float) r[8], 0,
                (float) transform.x, (float) transform.y, (float) transform.z, 1);
    }

    private static void exhaust(ClientLevel world, NativeBuilderEntity builder, BlockPos local, Vec3 origin,
                                Matrix3f rotation) {
        var camera = Minecraft.getInstance().getCameraEntity();
        if (camera == null) return;
        var layout = builder.layout();
        var original = builder.getBlockPos();
        var outlet = NativeBuilderBindings.world(builder, layout.width * .5, layout.height * .55, layout.depth - .05)
                .add(local.getX() - original.getX() - .5, local.getY() - original.getY(),
                        local.getZ() - original.getZ() - .5);
        var nozzle = origin.add(rotated(rotation, outlet));
        if (camera.distanceToSqr(nozzle) > 64 * 64) return;
        var up = new Vec3(rotation.m10(), rotation.m11(), rotation.m12());
        var rear = rotated(rotation, Vec3.atLowerCornerOf(builder.facing().getOpposite().getNormal()));
        NativePropulsionParticles.carriedMaxwell(world, nozzle, up, rear, .95F * layout.width / MaxwellEngine.BASE_WIDTH);
    }

    private static Vec3 rotated(Matrix3f rotation, Vec3 vector) {
        return new Vec3(rotation.m00()*vector.x + rotation.m10()*vector.y + rotation.m20()*vector.z,
                rotation.m01()*vector.x + rotation.m11()*vector.y + rotation.m21()*vector.z,
                rotation.m02()*vector.x + rotation.m12()*vector.y + rotation.m22()*vector.z);
    }
}
