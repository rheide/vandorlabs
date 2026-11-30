package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.coupler.NativeCouplerBindings;
import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeVehicleArticulationFixture {
    public static final BlockPos ROOT = new BlockPos(8, 67, 8);
    public static final BlockPos PILOT = new BlockPos(-1, 0, 0);
    public static final BlockPos CHAIR = new BlockPos(0, 1, 9);
    public static final BlockPos MARKER = new BlockPos(0, 0, 11);
    public static final AABB SEARCH = new AABB(ROOT).inflate(35);
    public static final int TURN = 8;
    public static final String PILOT_READY = "Articulation fixture ready for pilot";
    public static final String BRAKE = "Articulation fixture reached turn";
    public static final String CHAIR_READY = "Articulation fixture ready for passenger";
    public static final String COMPLETE = "Articulation fixture complete";
    private static final BlockPos HEAD = new BlockPos(0, 0, 1);
    private static final BlockPos MATE = HEAD.south();
    private static ServerPlayer player;
    private static Vec3 origin;
    private static int stage;
    private static int stoppedTicks;
    private static int boardedTicks;
    private static int brakeTicks;
    private static int drivingTicks;
    private static double maxGroundTurn;

    public static String phase() { return System.getProperty("vandorlabs.vehicleArticulationChecks", ""); }
    public static boolean cold() { return phase().equals("cold"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (phase().isEmpty() || !(event.getEntity() instanceof ServerPlayer actor)) return;
        player = actor;
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        if (!cold()) prepare(player.serverLevel());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
    }

    private static void prepare(ServerLevel world) {
        for (int x = -29; x <= 29; x++) for (int z = -29; z <= 29; z++) {
            world.setBlockAndUpdate(ROOT.offset(x, -2, z), Blocks.STONE.defaultBlockState());
            for (int y = -1; y <= 3; y++) world.setBlockAndUpdate(ROOT.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        player.teleportTo(ROOT.getX() + .5, ROOT.getY() - 1, ROOT.getZ() - 1.7);
        player.setYRot(0);
        place(new ItemStack(NativeVehicleBindings.CONTROLLER), ROOT);
        place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), ROOT.offset(PILOT));
        coupler(world, HEAD, Direction.SOUTH);
        coupler(world, MATE, Direction.NORTH);
        for (int z = 3; z < MARKER.getZ(); z++)
            world.setBlockAndUpdate(ROOT.south(z), Blocks.IRON_BLOCK.defaultBlockState());
        world.setBlockAndUpdate(ROOT.offset(MARKER), Blocks.GOLD_BLOCK.defaultBlockState());
        place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.CHAIR)), ROOT.offset(CHAIR));
    }

    private static void place(ItemStack item, BlockPos at) {
        var world = player.serverLevel();
        var support = at.below();
        var previous = world.getBlockState(support);
        world.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, support, false);
        require(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "placed at " + at);
        world.setBlockAndUpdate(support, previous);
    }

    private static void coupler(ServerLevel world, BlockPos local, Direction face) {
        var at = ROOT.offset(local);
        world.setBlockAndUpdate(at, NativeCouplerBindings.SQUARE.defaultBlockState()
                .setValue(NativeCouplerBlock.FACING, face).setValue(NativeCouplerBlock.LOCKED, true));
        var tile = world.getBlockEntity(at);
        var raw = NativeCouplerEntity.manualState(tile.saveWithFullMetadata(world.registryAccess()), true);
        raw.putBoolean(NativeCouplerEntity.ARTICULATION, true);
        tile.loadWithComponents(raw, world.registryAccess());
        tile.setChanged();
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (player == null || stage == 4) return;
        var world = player.serverLevel();
        var found = world.getEntitiesOfClass(NativeGroundVehicle.class, SEARCH);
        if (found.isEmpty()) return;
        require(found.size() == 1, "one carried vehicle identity");
        var craft = found.getFirst();
        if (!craft.admitted() || NativeVehicleTransfer.escrowed(craft)) return;
        require(craft.bodyCount() == 2 && craft.bodyAt(PILOT) == 0 && craft.bodyAt(CHAIR) == 1
                && craft.bodyAt(MARKER) == 1, "the captured Couplers separate two bodies");
        if (cold()) {
            checkTrailerClearance(craft);
            var saved = craft.getPersistentData();
            var point = markerOffset(craft);
            require(craft.getUUID().equals(saved.getUUID("ArticulationFixtureId"))
                    && craft.bodyTransform(1, 1F).angle() >= TURN - 1
                    && point.distanceTo(new Vec3(saved.getDouble("FixturePoseX"), saved.getDouble("FixturePoseY"),
                            saved.getDouble("FixturePoseZ"))) < .02, "cold load restored the same nonzero joint pose: " + point);
            finish();
            return;
        }
        if (stage == 0 && craft.onGround()) {
            origin = craft.position();
            require(craft.pilotSeat().equals(PILOT), "captured reference Pilot Seat");
            System.out.println("[vandorlabs][vehicle-articulation-player] settled " + telemetry(craft));
            positionForSeat(craft, PILOT);
            stage = 1;
            notice(PILOT_READY);
        } else if (stage == 1 && player.getVehicle() == craft && craft.isPilot(player)) {
            if (craft.onGround()) maxGroundTurn = Math.max(maxGroundTurn, horizontalTurn(craft));
            require(++drivingTicks < 180, "Taxi steering did not bend the trailer, max grounded angle="
                    + maxGroundTurn + " " + telemetry(craft));
            if (craft.onGround() && horizontalTurn(craft) >= TURN && craft.position().distanceToSqr(origin) > 1) {
                var hinge = new Vec3(HEAD.getX(), HEAD.getY() + .5, HEAD.getZ() + .5);
                require(craft.toWorld(HEAD, hinge).distanceToSqr(craft.toWorld(MATE, hinge)) < 1e-8,
                        "the turning Couplers share the same physical pivot");
                System.out.println("[vandorlabs][vehicle-articulation-player] turned " + telemetry(craft));
                stage = 2;
                notice(BRAKE);
            }
        } else if (stage == 2) {
            if (++brakeTicks == 15)
                System.out.println("[vandorlabs][vehicle-articulation-player] after braking " + telemetry(craft));
            if (Math.abs(craft.driveSpeed()) >= .001 || craft.getDeltaMovement().lengthSqr() >= 1e-6) {
                stoppedTicks = 0;
                return;
            }
            if (++stoppedTicks < 4) return;
            require(craft.onGround() && horizontalTurn(craft) >= TURN - 1,
                    "the trailer remains bent on the road after braking: " + telemetry(craft));
            player.stopRiding();
            positionForSeat(craft, CHAIR);
            stage = 3;
            notice(CHAIR_READY);
        } else if (stage == 3 && player.getVehicle() == craft && ++boardedTicks >= 8) {
            var seat = craft.snapshot().cells().stream().filter(cell -> cell.pos.equals(CHAIR)).findFirst().orElseThrow();
            var cushion = com.vandorlabs.neoforge.seating.NativeCarriedSeat.cushion(seat.state, seat.tile())
                    .add(CHAIR.getX() - .5, CHAIR.getY(), CHAIR.getZ() - .5);
            var expected = worldPoint(craft, CHAIR, cushion).subtract(player.getVehicleAttachmentPoint(craft));
            var straight = craft.position().add(craft.rotateLocalDirection(cushion, craft.getYRot(), craft.hullPitch()));
            require(!craft.isPilot(player) && player.position().distanceTo(expected) < 1e-4
                    && player.position().distanceTo(straight) > .7, "real click boarded and projected the rear chair, expected "
                            + expected + " and received " + player.position());
            var saved = craft.getPersistentData();
            var point = markerOffset(craft);
            saved.putUUID("ArticulationFixtureId", craft.getUUID());
            saved.putDouble("FixturePoseX", point.x);
            saved.putDouble("FixturePoseY", point.y);
            saved.putDouble("FixturePoseZ", point.z);
            player.stopRiding();
            positionForSeat(craft, CHAIR);
            finish();
        }
    }

    private static void positionForSeat(NativeGroundVehicle craft, BlockPos seat) {
        var side = worldPoint(craft, seat, Vec3.atLowerCornerOf(seat).add(-2.2, 0, 0));
        player.teleportTo(side.x, ROOT.getY() - 1, side.z);
    }

    private static void checkTrailerClearance(NativeGroundVehicle craft) {
        // Above the deck both segment frames are clear. A small obstacle on the bent
        // trailer's side must stop that Arm sweep while leaving the lead frame clear.
        var point = new Vec3(MARKER.getX(), MARKER.getY() + 4.5, MARKER.getZ() + 4);
        var sweep = new AABB(point, point).inflate(.04);
        var at = BlockPos.containing(craft.toWorld(MARKER, point));
        var world = player.serverLevel();
        require(world.getBlockState(at).isAir() && craft.armSweepClear(MARKER, sweep), "trailer Arm sweep starts clear");
        var before = world.getBlockState(at);
        try {
            world.setBlockAndUpdate(at, Blocks.IRON_BLOCK.defaultBlockState());
            require(!craft.armSweepClear(MARKER, sweep) && craft.armSweepClear(PILOT, sweep),
                    "a bent trailer tests Arm clearance in its own frame");
        } finally {
            world.setBlockAndUpdate(at, before);
        }
    }

    private static Vec3 markerOffset(NativeGroundVehicle craft) {
        var point = craft.bodyTransform(1, 1F).point(MARKER.getX(), MARKER.getY(), MARKER.getZ());
        return new Vec3(point[0], point[1], point[2]);
    }

    private static double horizontalTurn(NativeGroundVehicle craft) {
        var rear = craft.bodyTransform(1, 1F).vector(0, 0, 1);
        return Math.abs(Math.toDegrees(Math.atan2(rear[0], rear[2])));
    }

    private static Vec3 worldPoint(NativeGroundVehicle craft, BlockPos owner, Vec3 point) {
        var body = craft.bodyTransform(craft.bodyAt(owner), 1F).point(point.x, point.y, point.z);
        return craft.position().add(craft.rotateLocalDirection(new Vec3(body[0], body[1], body[2]),
                craft.getYRot(), craft.hullPitch()));
    }

    private static void notice(String message) {
        player.sendSystemMessage(Component.literal(message));
    }

    private static String telemetry(NativeGroundVehicle craft) {
        return "pos=" + craft.position() + " yaw=" + craft.getYRot() + " speed=" + craft.driveSpeed()
                + " grounded=" + craft.onGround() + " delta=" + craft.getDeltaMovement()
                + " angle=" + craft.bodyTransform(1, 1F).angle();
    }

    private static void finish() {
        stage = 4;
        System.out.println("[vandorlabs][vehicle-articulation-player] server PASS " + phase());
        notice(COMPLETE);
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("Vehicle articulation " + phase() + ": " + message);
    }

    private NativeVehicleArticulationFixture() {}
}
