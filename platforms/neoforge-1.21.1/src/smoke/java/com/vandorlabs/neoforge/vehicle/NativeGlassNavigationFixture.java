package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import com.vandorlabs.neoforge.glass.NativeGlassRegistrations;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverClientScene;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverEntity;
import com.vandorlabs.neoforge.ports.NativePortData;
import com.vandorlabs.neoforge.ports.NativePowerPortEntity;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.redstone.NativeTransmitterItem;
import com.vandorlabs.ports.ResourcePortSettings;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeGlassNavigationFixture {
    public static final BlockPos ROOT = new BlockPos(8, 96, 8);
    public static final BlockPos FLAT = ROOT.west();
    public static final BlockPos DIAGONAL = FLAT.west();
    public static final BlockPos ACK = ROOT.east(4).above();
    private static final BlockPos DISH = ROOT.offset(3, 1, 2), ARRAY = ROOT.offset(8, 0, -7);
    private static final ChannelList CHANNELS = ChannelList.of(71);
    private static ServerPlayer actor;
    private static NativeGroundVehicle craft;
    private static int stage;
    private static boolean initialized, motion, aimedAfterMove;
    private static long movedAt;
    private static BlockPos parkingRoot;

    public static boolean enabled() { return Boolean.getBoolean("vandorlabs.glassNavigationPlayer"); }

    public record Advance(int stage) implements CustomPacketPayload {
        static final Type<Advance> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:glass_navigation_fixture"));
        @Override public Type<Advance> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
    public static class Packets {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            if (!enabled()) return;
            event.registrar("1").playToServer(Advance.TYPE,
                    StreamCodec.of((RegistryFriendlyByteBuf buf, Advance value) -> buf.writeByte(value.stage),
                            buf -> new Advance(buf.readUnsignedByte())),
                    (payload, context) -> context.enqueueWork(() -> {
                        if (context.player() == actor) advance(payload.stage);
                    }));
        }
    }

    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor = player;
        var world = actor.serverLevel();
        for (int x = -8; x <= 20; x++) for (int z = -12; z <= 12; z++) {
            world.setBlockAndUpdate(ROOT.offset(x, -2, z), Blocks.STONE.defaultBlockState());
        }
        for (int x = -2; x <= 1; x++) world.setBlockAndUpdate(ROOT.offset(x, -1, 0),
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        actor.setGameMode(GameType.CREATIVE);
        actor.getInventory().clearContent();
        world.setBlockAndUpdate(ROOT, NativeVehicleBindings.CONTROLLER.defaultBlockState());
        ((NativeVehicleControllerEntity) world.getBlockEntity(ROOT)).placedBy(actor.getUUID());
        var seat = ROOT.east();
        var seatItem = new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT));
        actor.teleportTo(ROOT.getX() + .5, ROOT.getY() - 1, ROOT.getZ() - 1.7);
        actor.setYRot(0);
        actor.getInventory().setItem(0, seatItem);
        need(seatItem.useOn(new net.minecraft.world.item.context.UseOnContext(actor, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(seat), Direction.UP, seat.below(), false)))
                .consumesAction(), "place the real Pilot Seat");
        world.setBlockAndUpdate(FLAT, NativeGlassRegistrations.BLOCK.get().defaultBlockState());
        world.setBlockAndUpdate(DIAGONAL, VandorLabsBootstrap.PROGRAMMABLE_DIAGONAL_GLASS.get().defaultBlockState()
                .setValue(com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock.INVERTED, true));
        actor.teleportTo(ROOT.getX() + 5, ROOT.getY(), ROOT.getZ() - 2);
        NativeObserverClientScene.begin(actor, DISH, ARRAY);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!enabled() || actor == null) return;
        var world = actor.serverLevel();
        if (!initialized && NativeObserverClientScene.ready(world, DISH, ARRAY)) {
            var dish = (NativeObserverEntity) world.getBlockEntity(DISH);
            BlockPos supply = dish.powerPort().below();
            var port = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("vandorlabs:power_port"));
            world.setBlockAndUpdate(supply, port.defaultBlockState());
            for (int x = ROOT.getX() + 1; x <= supply.getX(); x++)
                world.setBlockAndUpdate(new BlockPos(x, ROOT.getY(), ROOT.getZ() + 1), Blocks.IRON_BLOCK.defaultBlockState());
            for (int z = ROOT.getZ() + 2; z < supply.getZ(); z++)
                world.setBlockAndUpdate(new BlockPos(supply.getX(), ROOT.getY(), z), Blocks.IRON_BLOCK.defaultBlockState());
            var source = (NativePowerPortEntity) world.getBlockEntity(supply);
            var raw = source.saveWithoutMetadata(world.registryAccess());
            raw.putInt("PortEnergy", 1_000_000);
            source.loadWithComponents(raw, world.registryAccess());
            var power = ResourcePortSettings.placed(Direction.DOWN.get3DDataValue())
                    .withTransfer(20, false, ResourcePortSettings.OnTexture.TRANSFERRING);
            need(source.configure(new NativePortData.Configuration(power, 0, ChannelList.EMPTY)), "power the survey dish");
            held(new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
            editor(FLAT);
            initialized = true;
            acknowledge(0);
        }
        if (stage == 5 && !motion) {
            craft = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(10)).stream()
                    .filter(NativeGroundVehicle::admitted).findFirst().orElse(null);
            if (craft == null || NativeVehicleTransfer.escrowed(craft)) return;
            need(world.getBlockState(FLAT).isAir() && world.getBlockState(DIAGONAL).isAir(), "only the vehicle owns both panes");
            for (BlockPos pane : new BlockPos[]{FLAT, DIAGONAL}) {
                var local = pane.subtract(ROOT);
                need(craft.navigationGlass(local) != null && craft.navigationGlassChannels(local).equals(CHANNELS), "captured Navigation choice and channels " + pane);
            }
            need(world.getBlockState(DISH).isAir() && !craft.resources().observers().isEmpty(), "the vehicle carries the powered Survey Dish");
            var transmitter = NativeTransmitterItem.variant(VandorLabsBootstrap.REDSTONE_TRANSMITTER.get(), 3);
            NativeTransmitterItem.configure(transmitter, CHANNELS);
            need(NativeRedstoneChannels.manualToggle(actor, transmitter), "turn on the carried Survey Dish");
            craft.setPos(craft.position().add(0, 0, 2));
            motion = true;
            movedAt = world.getGameTime();
        }
        if (stage == 5 && motion && !aimedAfterMove && craft.onGround() && world.getGameTime() - movedAt >= 8) {
            aim(craft.navigationGlass(DIAGONAL.subtract(ROOT)), 1, 5, craft);
            aimedAfterMove = true;
            acknowledge(5);
        }
        if (parkingRoot != null && !craft.isAlive() && !NativeTransferHolds.reserved(world, parkingRoot)) {
            var restoredRoot = parkingRoot;
            for (BlockPos original : new BlockPos[]{FLAT, DIAGONAL}) {
                var at = restoredRoot.offset(original.subtract(ROOT));
                var tile = world.getBlockEntity(at);
                need(NativeGlassNavigation.selected(tile) != null && NativeGlassNavigation.channels(tile).equals(CHANNELS),
                        "parking restores Navigation choice and receive channel " + at);
            }
            System.out.println("[vandorlabs][glass-navigation-player] server PASS both editor channels/real transfer/relocated target/parked settings");
            acknowledge(7);
            parkingRoot = null;
        }
    }

    private static void advance(int operation) {
        need(initialized && operation == stage, "fixture operation order " + operation);
        var world = actor.serverLevel();
        switch (operation) {
            case 0 -> { verify(FLAT); editor(DIAGONAL); }
            case 1 -> {
                verify(DIAGONAL);
                held(ItemStack.EMPTY);
                actor.setGameMode(GameType.SURVIVAL);
                aim(NativeGlassNavigation.selected(world.getBlockEntity(FLAT)), 0, 5, null);
            }
            case 2 -> aim(NativeGlassNavigation.selected(world.getBlockEntity(DIAGONAL)), 1, 2, null);
            case 3 -> {
                // Parked energy contents must be quiescent before an asynchronous transfer takes its before-images.
                ((NativeObserverEntity) world.getBlockEntity(DISH)).setRedstoneActivation(true);
                actor.connection.teleport(ROOT.getX() + .5, ROOT.getY() - 1, ROOT.getZ() - 1.7, 0, 0);
            }
            case 4 -> NativeVehicleTransfer.assemble(actor, ROOT);
            case 5 -> {
                need(motion && craft.isAlive(), "carried pan or zoom after relocation");
                aim(craft.navigationGlass(FLAT.subtract(ROOT)), 0, 5, craft);
            }
            case 6 -> {
                parkingRoot = NativeVehicleTransfer.anchor(craft);
                need(parkingRoot.getX() == ROOT.getX() && parkingRoot.getZ() == ROOT.south(2).getZ(), "park at the relocated anchor");
                need(NativeVehicleTransfer.park(actor, craft, null), "submit stationary restore");
            }
            default -> throw new IllegalArgumentException("Unexpected Glass Navigation fixture operation");
        }
        stage++;
        if (stage != 5 && stage != 7) acknowledge(stage);
    }

    private static void verify(BlockPos pos) {
        var owner = actor.level().getBlockEntity(pos);
        need(NativeGlassNavigation.selected(owner) != null && NativeGlassNavigation.channels(owner).equals(CHANNELS),
                "configured real Navigation editor " + pos);
        actor.closeContainer();
    }

    private static void editor(BlockPos pos) {
        actor.connection.teleport(pos.getX() + .5, pos.getY() - 1, pos.getZ() - 1.7, 0, 0);
    }

    private static void held(ItemStack item) {
        actor.getInventory().selected = 0;
        actor.getInventory().setItem(0, item);
        actor.connection.send(new ClientboundSetCarriedItemPacket(0));
        actor.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, 0, item.copy()));
    }

    private static void acknowledge(int op) {
        actor.serverLevel().setBlockAndUpdate(ACK.east(op), Blocks.GOLD_BLOCK.defaultBlockState());
    }

    private static void aim(NativeGlassDisplay.Panel panel, int side, int button, NativeGroundVehicle craft) {
        var canvas = NativeGlassNavigation.canvas(panel);
        double u = canvas.buttonU(button), v = canvas.buttonV(button);
        double[] face = panel.faces()[side];
        double x = face[1] + (face[0] - face[1]) * u, y = face[4] + (face[2] - face[4]) * v;
        double z = face[5] + (face[3] - face[5]) * v;
        var hit = NativeVehicleGlassFixture.point(panel, side, x, y, z, craft);
        var eye = NativeVehicleGlassFixture.point(panel, side, x, y, z - 27, craft);
        eye = new Vec3(eye.x, ROOT.getY() - 1 + actor.getEyeHeight(), eye.z);
        var direction = hit.subtract(eye).normalize();
        actor.connection.teleport(eye.x, eye.y - actor.getEyeHeight(), eye.z,
                (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)), (float) Math.toDegrees(Math.asin(-direction.y)));
    }

    private static void need(boolean condition, String message) {
        if (!condition) throw new AssertionError("Glass Navigation fixture stage=" + stage + " " + message);
    }
}
