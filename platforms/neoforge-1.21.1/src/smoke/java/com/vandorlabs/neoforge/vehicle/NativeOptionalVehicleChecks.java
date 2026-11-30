package com.vandorlabs.neoforge.vehicle;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.neoforge.apu.NativeApuBindings;
import com.vandorlabs.neoforge.apu.NativeApuState;
import com.vandorlabs.neoforge.compat.NativeOptionalTransferSamples;
import com.vandorlabs.neoforge.reservoir.NativeBufferBindings;
import com.vandorlabs.neoforge.reservoir.NativeBufferBlock;
import com.vandorlabs.neoforge.reservoir.NativeHexTankEntity;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeCellTransactions;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.redstone.ChannelList;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeOptionalVehicleChecks {
    private static final BlockPos ROOT = new BlockPos(15, 91, 8);
    private static final BlockPos PARK = ROOT.east(9);
    private static final BlockPos PIPE = ROOT.offset(1, 0, 4);
    private static final BlockPos FUEL = PIPE.west();
    private static final BlockPos APU = PIPE.east();
    private static final int FUEL_MB = 1000;
    private static final UUID OWNER = new UUID(0, 3131);
    private static final Map<BlockPos, NativeOptionalTransferSamples.Sample> samples = new LinkedHashMap<>();
    private static ServerLevel world;
    private static FakePlayer player;
    private static NativeGroundVehicle craft;
    private static int stage, ticks, priorFuel, parkedFuel;
    private static String status = "";

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        if (!System.getProperty("vandorlabs.optionalMovement", "").equals("vehicle")) return;
        try {
            world = event.getServer().overworld();
            for (int x = 0; x <= 1; x++) {
                world.setChunkForced(x, 0, true);
                world.getChunk(x, 0);
            }
            for (var cursor : BlockPos.betweenClosed(ROOT.offset(-3, -2, -4), PARK.offset(4, 4, 6))) {
                world.setBlock(cursor.immutable(), cursor.getY() == ROOT.getY() - 2
                        ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
            }
            var deck = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
                world.setBlock(ROOT.offset(x, -1, z), deck, Block.UPDATE_KNOWN_SHAPE);
            }
            world.setBlock(ROOT, NativeVehicleBindings.CONTROLLER.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
            ((NativeVehicleControllerEntity) world.getBlockEntity(ROOT)).placedBy(OWNER);
            var seat = NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT)
                    .defaultBlockState().setValue(NativeSeatBlock.FACING, Direction.EAST);
            world.setBlock(ROOT.east(), seat, Block.UPDATE_KNOWN_SHAPE);
            world.setBlock(ROOT.east().above(), seat.setValue(NativeSeatBlock.UPPER, true), Block.UPDATE_KNOWN_SHAPE);
            ((NativeChairEntity) world.getBlockEntity(ROOT.east())).placed();
            var inputs = NativeOptionalTransferSamples.states();
            int index = 0;
            for (int z = 0; z < 3; z++) for (int x = 0; x < 5 && index < inputs.size(); x++) {
                var pos = ROOT.offset(x, 0, z);
                if (pos.equals(ROOT) || pos.equals(ROOT.east())) continue;
                place(pos, inputs.get(index++));
            }
            int x = 3;
            for (var door : NativeOptionalTransferSamples.doors()) {
                var pos = ROOT.offset(x++, 0, 2);
                place(pos, door);
                place(pos.above(), NativeOptionalTransferSamples.upper(door));
            }
            player = new FakePlayer(world, new GameProfile(OWNER, "OptionalHull")) {
                @Override public void displayClientMessage(Component message, boolean actionBar) {
                    status = message.getString();
                }
            };
            player.setGameMode(GameType.SURVIVAL);
            movePlayer(ROOT);
            if (!NativeOptionalTransferSamples.yuushya()) placePipe();
        } catch (Throwable bad) { fail(event.getServer(), bad); }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (world == null) return;
        try {
            need(++ticks < 500, "bounded asynchronous assembly and parking");
            if (ticks < 10) return;
            if (stage == 0) {
                var top = ROOT.offset(3, 1, 2);
                var original = world.getBlockState(top);
                world.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
                NativeVehicleTransfer.assemble(player, ROOT);
                need(!busy(ROOT) && world.isEmptyBlock(top), "refused incomplete door without mutation");
                world.setBlock(top, original, Block.UPDATE_KNOWN_SHAPE);
                var refused = ROOT.west();
                for (String id : NativeOptionalTransferSamples.refusedBlocks()) {
                    var state = NativeOptionalTransferSamples.state(id);
                    world.setBlock(refused, state, Block.UPDATE_KNOWN_SHAPE);
                    NativeVehicleTransfer.assemble(player, ROOT);
                    need(!busy(ROOT) && world.getBlockState(refused) == state, "untouched unsupported attached block " + id);
                    world.setBlock(refused, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
                }
                if (!NativeOptionalTransferSamples.yuushya()) {
                    refuseUpgradedPipe();
                    var id = ResourceLocation.parse("immersiveengineering:ethanol");
                    need(BuiltInRegistries.FLUID.containsKey(id), "installed ethanol fuel");
                    var tank = (NativeHexTankEntity) world.getBlockEntity(FUEL);
                    need(tank.fill(new FluidStack(BuiltInRegistries.FLUID.get(id), FUEL_MB), FluidAction.EXECUTE) == FUEL_MB,
                            "fill the native source tank");
                }
                NativeVehicleTransfer.assemble(player, ROOT);
                need(busy(ROOT), "native assembly admitted reviewed decorations");
                stage++;
            } else if (stage == 1 && !busy(ROOT)) {
                var actors = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(12));
                need(actors.size() == 1 && !NativeTransferHolds.active(world), "one durable carried owner");
                craft = actors.getFirst();
                var contents = craft.snapshot().cells();
                samples.forEach((pos, sample) -> need(world.isEmptyBlock(pos) && contents.stream().anyMatch(
                        cell -> cell.pos.equals(pos.subtract(ROOT)) && cell.state == sample.original() && !cell.hasTile()),
                        "carried state matches original " + pos));
                if (!NativeOptionalTransferSamples.yuushya()) {
                    priorFuel = carriedFuel();
                    need(priorFuel < FUEL_MB, "onboard route has fluid to transfer");
                }
                stage++;
            } else if (stage == 2) {
                if (!NativeOptionalTransferSamples.yuushya()) {
                    int amount = carriedFuel();
                    if (amount <= priorFuel) return;
                    need(amount - priorFuel <= NativeVehiclePipez.rate(), "onboard extraction obeys the installed pipe rate");
                }
                craft.setYRot(90);
                craft.setPos(PARK.getX() + .5, PARK.getY(), PARK.getZ() + .5);
                movePlayer(PARK);
                stage++;
            } else if (stage == 3 && craft.canPark() && !NativeVehicleTransfer.escrowed(craft)) {
                NativeVehicleTransfer.park(player, craft);
                need(busy(PARK), "native parking admitted rotated decorations");
                stage++;
            } else if (stage == 4 && !busy(PARK)) {
                need(craft.isRemoved() && !NativeTransferHolds.active(world), "one native owner after parking");
                samples.forEach((pos, sample) -> {
                    var target = PARK.offset(pos.subtract(ROOT).rotate(Rotation.CLOCKWISE_90));
                    need(world.getBlockState(target) == sample.clockwise(), "rotated state at " + target + ": " + world.getBlockState(target));
                });
                if (NativeOptionalTransferSamples.yuushya()) {
                    finish(event.getServer());
                    return;
                }
                var pipePos = parked(PIPE);
                var state = world.getBlockState(pipePos);
                var raw = world.getBlockEntity(pipePos).saveWithFullMetadata(world.registryAccess());
                var connection = NativeVehiclePipez.connection(state, raw);
                need(connection.extracting() == Direction.NORTH && connection.delivering() == Direction.SOUTH
                        && raw.getList("DisconnectedSides", 1).get(Direction.EAST.get3DDataValue()).equals(net.minecraft.nbt.ByteTag.ONE),
                        "restored native pipe connection and blocked face");
                var tank = (NativeHexTankEntity) world.getBlockEntity(parked(FUEL));
                var apu = world.getBlockEntity(parked(APU));
                int amount = NativeApuState.read(apu.saveWithFullMetadata(world.registryAccess()), world.registryAccess()).fuel();
                need(amount > priorFuel && tank.amount() + amount == FUEL_MB, "parking conserves all fluid");
                parkedFuel = amount;
                stage++;
            } else if (stage == 5) {
                var tank = (NativeHexTankEntity) world.getBlockEntity(parked(FUEL));
                var apu = (com.vandorlabs.neoforge.apu.NativeApuEntity) world.getBlockEntity(parked(APU));
                if (apu.fuelAmount() <= parkedFuel) return;
                need(tank.amount() + apu.fuelAmount() == FUEL_MB, "native pipe resumes and conserves fluid after parking");
                System.out.println("[vandorlabs][optional-movement] Pipez fluid route and parked rotation PASS");
                finish(event.getServer());
            }
        } catch (Throwable bad) { fail(event.getServer(), bad); }
    }

    private static void finish(net.minecraft.server.MinecraftServer server) {
        System.out.println("[vandorlabs][optional-movement] vehicle PASS " + samples.size()
                + " exact states, unsupported families refused");
        world = null;
        server.halt(false);
    }

    private static void refuseUpgradedPipe() throws Throwable {
        var tile = world.getBlockEntity(PIPE);
        var id = ResourceLocation.parse("pipez:basic_upgrade");
        need(BuiltInRegistries.ITEM.containsKey(id), "installed pipe upgrade");
        var item = new ItemStack(BuiltInRegistries.ITEM.get(id));
        var upgrade = MethodHandles.publicLookup().findVirtual(tile.getClass(), "setUpgradeItem",
                MethodType.methodType(ItemStack.class, Direction.class, ItemStack.class));
        upgrade.invoke(tile, Direction.WEST, item);
        NativeVehicleTransfer.assemble(player, ROOT);
        need(!busy(ROOT) && status.contains("unupgraded"), "upgraded pipe refused");
        var retained = (ItemStack) upgrade.invoke(tile, Direction.WEST, ItemStack.EMPTY);
        need(ItemStack.matches(item, retained), "upgrade remains in the native pipe");
    }

    private static void placePipe() throws Throwable {
        world.setBlock(FUEL, NativeBufferBindings.TANK.defaultBlockState().setValue(NativeBufferBlock.FACING,
                Direction.EAST), Block.UPDATE_KNOWN_SHAPE);
        world.setBlock(APU, NativeApuBindings.BLOCK.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                Direction.NORTH), Block.UPDATE_KNOWN_SHAPE);
        // Measure transfer independently of fuel burned by the generator.
        var registries = world.registryAccess();
        var generator = world.getBlockEntity(APU);
        var saved = generator.saveWithoutMetadata(registries);
        var configuration = NativeApuState.read(saved, registries);
        configuration.configure(new NativeApuState.Settings(ApuRules.OFF, ChannelList.EMPTY, ChannelList.EMPTY, ChannelList.EMPTY));
        configuration.write(saved, registries);
        generator.loadWithComponents(saved, registries);
        var initial = NativeOptionalTransferSamples.state("pipez:fluid_pipe");
        var block = initial.getBlock();
        world.setBlock(PIPE, initial, Block.UPDATE_ALL);
        var lookup = MethodHandles.publicLookup();
        lookup.findVirtual(block.getClass(), "neighborChanged", MethodType.methodType(void.class,
                net.minecraft.world.level.block.state.BlockState.class, Level.class, BlockPos.class, Block.class,
                BlockPos.class, boolean.class)).invoke(block, initial, world, PIPE, NativeBufferBindings.TANK, FUEL, false);
        var sideSetter = MethodType.methodType(void.class, Level.class, BlockPos.class, Direction.class, boolean.class);
        lookup.findVirtual(block.getClass(), "setExtracting", sideSetter).invoke(block, world, PIPE, Direction.WEST, true);
        lookup.findVirtual(block.getClass(), "setDisconnected", sideSetter).invoke(block, world, PIPE, Direction.NORTH, true);
        var connection = NativeVehiclePipez.connection(world.getBlockState(PIPE),
                world.getBlockEntity(PIPE).saveWithFullMetadata(world.registryAccess()));
        need(connection.extracting() == Direction.WEST && connection.delivering() == Direction.EAST,
                "real Pipez connection is configured");
    }

    private static int carriedFuel() {
        var registries = world.registryAccess();
        var snapshot = craft.snapshot();
        var target = snapshot.cells().stream().filter(cell -> cell.pos.equals(APU.subtract(ROOT))).findFirst().orElseThrow();
        var source = snapshot.cells().stream().filter(cell -> cell.pos.equals(FUEL.subtract(ROOT))).findFirst().orElseThrow();
        int amount = NativeApuState.read(target.tile(), registries).fuel();
        int remaining = FluidStack.parseOptional(registries, source.tile().getCompound("NativeTankFluid")).getAmount();
        need(amount + remaining == FUEL_MB, "onboard transfer conserves all fluid");
        return amount;
    }

    private static BlockPos parked(BlockPos source) {
        return PARK.offset(source.subtract(ROOT).rotate(Rotation.CLOCKWISE_90));
    }

    private static void place(BlockPos pos, NativeOptionalTransferSamples.Sample sample) {
        samples.put(pos, sample);
        world.setBlock(pos, sample.original(), Block.UPDATE_KNOWN_SHAPE);
    }

    private static boolean busy(BlockPos pos) { return NativeCellTransactions.busy(world, pos, OWNER); }
    private static void movePlayer(BlockPos anchor) { player.setPos(anchor.getX() + .5, anchor.getY(), anchor.getZ() - 2.5); }
    private static void need(boolean ok, String description) {
        if (!ok) throw new AssertionError("Optional Vehicle stage=" + stage + " tick=" + ticks + ": "
                + description + " [" + status + "]");
    }
    private static void fail(net.minecraft.server.MinecraftServer server, Throwable error) {
        error.printStackTrace();
        world = null;
        server.halt(false);
    }
    private NativeOptionalVehicleChecks() {}
}
