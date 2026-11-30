package com.vandorlabs.neoforge.screen;

import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.neoforge.NativeBinaryControlBlockEntity;
import com.vandorlabs.neoforge.NativeMountedSwitchBlock;
import com.vandorlabs.neoforge.NativeSignalControlBlock;
import com.vandorlabs.neoforge.NativeSignalControlBlockEntity;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderBlock;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity;
import com.vandorlabs.neoforge.credentials.NativeReaderRegistrations;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.persistence.ControlMountSettings;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeAlignifierPlayerFixture {
    private static final BlockPos CHAIR = new BlockPos(-8, 96, 0);
    private static final BlockPos BENCH = CHAIR.east(3), PILOT = BENCH.east(3), SWITCH = PILOT.east(3);
    private static final BlockPos THRUSTER = SWITCH.east(3), READER = THRUSTER.east(3), CONTROLLER = READER.east(3);
    private static final BlockPos OCCLUDED = CONTROLLER.east(3), ACK = CHAIR.offset(0, -1, 3);
    private static final ControlMountSettings READER_MOUNT = ControlMountSettings.of(1, 1, 3);
    private static final int READER_CHANNEL = 67;
    private static UUID actor;
    private static int step;

    enum Case {
        CHAIR_POSITION(CHAIR, AlignifierMotion.POSITION, true),
        CHAIR_AIM(CHAIR, AlignifierMotion.AIM, true),
        BENCH_POSITION(BENCH, AlignifierMotion.POSITION, true),
        BENCH_AIM(BENCH, AlignifierMotion.AIM, false),
        PILOT_UPPER(PILOT.above(), AlignifierMotion.POSITION, true),
        SWITCH_POSITION(SWITCH, AlignifierMotion.POSITION, true),
        SWITCH_AIM(SWITCH, AlignifierMotion.AIM, true),
        SWITCH_DEPTH(SWITCH, AlignifierMotion.DEPTH_ROLL, false),
        THRUSTER_AIM(THRUSTER, AlignifierMotion.AIM, true),
        READER_POSITION(READER, AlignifierMotion.POSITION, true),
        VEHICLE_CONTROLLER(CONTROLLER, AlignifierMotion.POSITION, false),
        OCCLUDED_SWITCH(OCCLUDED, AlignifierMotion.POSITION, false);

        final BlockPos target;
        final int mode;
        final boolean drag;

        Case(BlockPos target, int mode, boolean drag) {
            this.target = target;
            this.mode = mode;
            this.drag = drag;
        }

        Vec3 start() { return new Vec3(target.getX() + .5, CHAIR.getY(), -2.5); }
        BlockPos expectedHit() { return this == OCCLUDED_SWITCH ? target.north() : target; }

        boolean projected(Level level) {
            return switch (this) {
                case CHAIR_POSITION -> chairPose(level, CHAIR, 2, 0, 2, false);
                case CHAIR_AIM -> chairPose(level, CHAIR, 2, 1, 2, false);
                case BENCH_POSITION, BENCH_AIM -> chairPose(level, BENCH, 2, 0, 0, false);
                case PILOT_UPPER -> level.getBlockEntity(PILOT) instanceof NativeChairEntity pilot && pilot.pilotHeight() == 3;
                case SWITCH_POSITION -> switchPose(level, SWITCH, 3, 0, 0);
                case SWITCH_AIM, SWITCH_DEPTH -> switchPose(level, SWITCH, 3, 2, 1);
                case THRUSTER_AIM -> level.getBlockEntity(THRUSTER) instanceof NativeSignalControlBlockEntity tile
                        && mountMatches(tile.mountSettings(), 1, 2, 1)
                        && tile.getStep() == 2 && tile.getLowLimit() == 3 && tile.getHighLimit() == 12;
                case READER_POSITION -> level.getBlockEntity(READER) instanceof NativeCredentialReaderEntity reader
                        && mountMatches(reader.mountSettings(), 3, READER_MOUNT.tilt, READER_MOUNT.direction)
                        && reader.getRedstoneChannels().first() == READER_CHANNEL && reader.behavior() == 0;
                case VEHICLE_CONTROLLER -> level.getBlockState(CONTROLLER).is(NativeVehicleBindings.CONTROLLER);
                case OCCLUDED_SWITCH -> switchPose(level, OCCLUDED, 0, 0, 0) && level.getBlockState(target.north()).is(Blocks.STONE);
            };
        }
    }

    static boolean enabled() { return Boolean.getBoolean("vandorlabs.alignifierPlayer"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        actor = player.getUUID();
        for (int x = -10; x <= 27; x++) for (int z = -5; z <= 3; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 95, z), Blocks.STONE.defaultBlockState());
            for (int y = 96; y < 100; y++) level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
        seat(level, CHAIR, NativeSeatKind.CHAIR, 2);
        seat(level, BENCH, NativeSeatKind.LUXURY, 0);
        seat(level, PILOT, NativeSeatKind.PILOT, 0);
        rocker(level, SWITCH, true);
        rocker(level, OCCLUDED, false);
        level.setBlockAndUpdate(OCCLUDED.north(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(THRUSTER.south(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(THRUSTER, VandorLabsBootstrap.THRUSTER_LEVER.get().defaultBlockState().setValue(NativeSignalControlBlock.FACING, Direction.NORTH));
        var thruster = (NativeSignalControlBlockEntity)level.getBlockEntity(THRUSTER);
        thruster.configureMount(ControlMountSettings.of(1, 0, 0));
        thruster.configureCopiedLimits(3, 12);
        thruster.setStep(2);
        level.setBlockAndUpdate(READER.south(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(READER, NativeReaderRegistrations.DATA_CHIP_SLOT.get().defaultBlockState().setValue(NativeCredentialReaderBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(CONTROLLER, NativeVehicleBindings.CONTROLLER.defaultBlockState());
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        prepare(player, Case.values()[0]);
    }

    private static void seat(ServerLevel level, BlockPos pos, NativeSeatKind kind, int style) {
        var block = NativeSeatBindings.BLOCKS.get(kind);
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        level.setBlockAndUpdate(pos.above(), state.setValue(NativeSeatBlock.UPPER, true));
        var seat = (NativeChairEntity)level.getBlockEntity(pos);
        var save = new CompoundTag();
        save.putInt("ChairStyle", style);
        save.putInt("ChairHeight", 0);
        save.putBoolean("SeatJoin", false);
        seat.loadWithComponents(save, level.registryAccess());
    }

    private static void rocker(ServerLevel level, BlockPos pos, boolean powered) {
        level.setBlockAndUpdate(pos.south(), Blocks.STONE.defaultBlockState());
        var block = VandorLabsBootstrap.ROCKER_SWITCH.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(NativeMountedSwitchBlock.FACING, Direction.NORTH));
        if (powered) {
            var switchTile = (NativeBinaryControlBlockEntity)level.getBlockEntity(pos);
            switchTile.setLocalOn(true);
            level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(NativeMountedSwitchBlock.ON, true));
        }
    }

    private static void prepare(ServerPlayer player, Case test) {
        var start = test.start();
        player.connection.teleport(start.x, start.y, start.z, 0, 0);
        var tool = new ItemStack(NativeScreenRegistrations.ALIGNIFIER.get());
        CustomData.update(DataComponents.CUSTOM_DATA, tool, tag -> tag.putInt("AlignmentMode", test.mode));
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.connection.send(new ClientboundSetCarriedItemPacket(0));
        player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, 0, tool.copy()));
        player.inventoryMenu.broadcastChanges();
        if (test == Case.READER_POSITION) {
            var reader = (NativeCredentialReaderEntity)player.serverLevel().getBlockEntity(READER);
            var choices = new CompoundTag();
            choices.putInt("Channel", READER_CHANNEL);
            choices.putInt("ControlMountVersion", 2);
            choices.putInt("BaseHeight", READER_MOUNT.height);
            choices.putInt("BaseTilt", READER_MOUNT.tilt);
            choices.putInt("TiltDirection", READER_MOUNT.direction);
            reader.place(choices, 0);
            reader.setItem(0, NativeCredentialItems.dataChip(0));
            require(!reader.getItem(0).isEmpty(), "fixture reader has an inserted chip");
        }
    }

    private static void complete(ServerPlayer player, int operation) {
        require(player.getUUID().equals(actor) && operation == step, "actor/step " + operation + "/" + step);
        var test = Case.values()[step];
        var level = player.serverLevel();
        require(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && player.getInventory().selected == 0
                && player.getMainHandItem().is(NativeScreenRegistrations.ALIGNIFIER.get())
                && NativeAlignifierItem.mode(player.getMainHandItem()) == test.mode
                && player.position().distanceToSqr(test.start()) < .01, "authoritative mode, hand and position for " + test + " " + player.position());
        require(!player.isUsingItem() && !player.isPassenger() && test.projected(level), "authoritative pose and release for " + test);
        if (test == Case.READER_POSITION) {
            var reader = (NativeCredentialReaderEntity)level.getBlockEntity(READER);
            require(ItemStack.matches(reader.getItem(0), NativeCredentialItems.dataChip(0)), "mount edit preserves the inserted chip");
        }
        if (test == Case.CHAIR_AIM) {
            var chair = (NativeChairEntity)level.getBlockEntity(CHAIR);
            var saved = chair.saveWithoutMetadata(level.registryAccess());
            var restored = new NativeChairEntity(CHAIR, chair.getBlockState());
            restored.loadWithComponents(saved, level.registryAccess());
            require(!restored.inert() && restored.settings().height == 2 && restored.settings().angle == 1, "saved chair pose");
        }
        level.setBlockAndUpdate(ACK.east(step++), Blocks.EMERALD_BLOCK.defaultBlockState());
        if (step < Case.values().length) prepare(player, Case.values()[step]);
        else System.out.println("[vandorlabs][alignifier-player] server PASS seats, pilot proxy, mounted controls, occupied reader and excluded targets");
    }

    private static boolean chairPose(Level level, BlockPos pos, int height, int angle, int style, boolean join) {
        if (!(level.getBlockEntity(pos) instanceof NativeChairEntity chair)) return false;
        var pose = chair.settings();
        return pose.height == height && pose.angle == angle && pose.style == style
                && (!level.isClientSide || chair.kind().connected() ? pose.join == join : true);
    }

    private static boolean mountMatches(ControlMountSettings mount, int height, int tilt, int direction) {
        return mount.height == height && mount.tilt == tilt && mount.direction == direction;
    }

    private static boolean switchPose(Level level, BlockPos pos, int height, int tilt, int direction) {
        return level.getBlockEntity(pos) instanceof NativeBinaryControlBlockEntity tile
                && mountMatches(tile.mountSettings(), height, tilt, direction)
                && level.getBlockState(pos).getValue(NativeMountedSwitchBlock.ON) == pos.equals(SWITCH);
    }

    static boolean ack(Level level, int step) { return level.getBlockState(ACK.east(step)).is(Blocks.EMERALD_BLOCK); }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("Alignifier fixture " + message);
    }

    public record Step(int value) implements CustomPacketPayload {
        static final Type<Step> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:alignifier_fixture_step"));
        @Override public Type<Step> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
    public static final class Packets {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            if (!enabled()) return;
            event.registrar("1").playToServer(Step.TYPE, new StreamCodec<RegistryFriendlyByteBuf, Step>() {
                @Override public Step decode(RegistryFriendlyByteBuf buffer) { return new Step(buffer.readUnsignedByte()); }
                @Override public void encode(RegistryFriendlyByteBuf buffer, Step step) { buffer.writeByte(step.value); }
            }, (step, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) complete(player, step.value);
            }));
        }
    }

    private NativeAlignifierPlayerFixture() {}
}
