package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.machines.CoreLayout;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.apu.NativeApuBindings;
import com.vandorlabs.neoforge.apu.NativeApuBlock;
import com.vandorlabs.neoforge.apu.NativeApuEntity;
import com.vandorlabs.neoforge.apu.NativeApuMenu;
import com.vandorlabs.neoforge.apu.NativeApuState;
import com.vandorlabs.neoforge.builders.NativeBuilderFormation;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverBindings;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverEntity;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverTransactions;
import com.vandorlabs.neoforge.ports.NativePortBindings;
import com.vandorlabs.neoforge.ports.NativePortData;
import com.vandorlabs.neoforge.ports.NativePortKind;
import com.vandorlabs.neoforge.rack.NativeBatteryModule;
import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.neoforge.rack.NativeRackData;
import com.vandorlabs.neoforge.rack.NativeRackEntity;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.redstone.NativeTransmitterItem;
import com.vandorlabs.neoforge.reservoir.NativeBufferBindings;
import com.vandorlabs.neoforge.reservoir.NativeBufferBlock;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.ports.ResourcePortSettings;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeApuPlayerFixture {
    public static final BlockPos ROOT = new BlockPos(272, 75, 264);
    public static final BlockPos APU = ROOT.east(2).south();
    public static final int POWER_SIGNAL = 912, FUEL_SIGNAL = 913;
    public static final String WIRED = "APU wired output verified", CARRIED = "APU rack discharge verified", PARKED = "APU parking verified";
    private static final int WIRE_ENABLE = 914, INITIAL_CHARGE = 4321;
    private static final BlockPos FUEL_TANK = APU.east(), RACK = APU.south(), DISH = ROOT.west(3).south().above(2);
    private static final BlockPos WIRE = DISH.east().south().below();
    private static final BlockState DECK = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
    private static Fluid testFuel;
    private static ServerPlayer actor;
    private static ServerLevel world;
    private static NativeGroundVehicle craft;
    private static ItemStack transmitter;
    private static Stage stage;
    private static int ticks, previousCharge, expectedParkCharge, capturedFuel;
    private static boolean openedWithTool, observerRequested, wiredPowerChecked;
    private static BlockPos parkRoot;

    private enum Stage { PLACED, ASSEMBLE, DISCHARGE, CHARGE, PRIORITY, PARK, DONE }

    public static boolean enabled() { return Boolean.getBoolean("vandorlabs.apuChecks"); }

    @EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
    public static final class TestFuel {
        @SubscribeEvent public static void register(RegisterEvent event) {
            if (!enabled()) return;
            event.register(Registries.FLUID, helper -> {
                testFuel = new WaterFluid.Source() {
                    @Override public net.neoforged.neoforge.fluids.FluidType getFluidType() {
                        return net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value();
                    }
                };
                helper.register(ResourceLocation.parse("vandorlabs:ethanol"), testFuel);
            });
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor = player;
        world = player.serverLevel();
        var unit = new NativeApuState();
        require(unit.fill(new FluidStack(testFuel, 1), false) == 1, "one millibucket for exact conservation");
        for (int tick = 1; tick <= 4; tick++) unit.generate(tick, false);
        require(unit.fuel() == 0 && unit.energy() == ApuRules.RF_PER_MB
                && unit.supply(4, 1000, false) == 80 && unit.supply(4, 1000, false) == 0,
                "the final millibucket generates exactly 400 RF and each tick delivers at most 80 RF");
        for (int x = -7; x <= 7; x++) for (int z = -6; z <= 9; z++) put(ROOT.offset(x, -2, z), Blocks.STONE.defaultBlockState());
        for (int x = -4; x <= 3; x++) for (int z = 0; z <= 3; z++) put(ROOT.offset(x, -1, z), DECK);
        put(ROOT, NativeVehicleBindings.CONTROLLER.defaultBlockState());
        ((NativeVehicleControllerEntity)world.getBlockEntity(ROOT)).placedBy(player.getUUID());
        var seat = NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT).defaultBlockState().setValue(NativeSeatBlock.FACING, Direction.SOUTH);
        put(ROOT.east(), seat);
        put(ROOT.east().above(), seat.setValue(NativeSeatBlock.UPPER, true));
        put(APU, NativeApuBindings.BLOCK.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        var inlet = world.getCapability(Capabilities.FluidHandler.BLOCK, APU, Direction.EAST);
        require(inlet != null && inlet.getTankCapacity(0) == ApuRules.TANK_MB
                && inlet.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE) == 0
                && inlet.fill(new FluidStack(testFuel, 200), FluidAction.EXECUTE) == 200
                && world.getCapability(Capabilities.FluidHandler.BLOCK, APU, Direction.WEST) == null, "APU directed fuel inlet");
        require(world.getCapability(Capabilities.EnergyStorage.BLOCK, APU, Direction.UP) == null, "RF output faces down");
        put(FUEL_TANK, NativeBufferBindings.TANK.defaultBlockState().setValue(NativeBufferBlock.FACING, Direction.WEST));
        var supply = world.getCapability(Capabilities.FluidHandler.BLOCK, FUEL_TANK, Direction.EAST);
        require(supply != null && supply.fill(new FluidStack(testFuel, 50), FluidAction.EXECUTE) == 50, "adjacent real reserve tank");
        put(APU.below(), NativePortBindings.BLOCKS.get(NativePortKind.POWER).defaultBlockState());
        var sink = world.getBlockEntity(APU.below());
        var raw = sink.saveWithFullMetadata(world.registryAccess());
        NativePortData.write(raw, new NativePortData.Configuration(ResourcePortSettings.placed(Direction.UP.get3DDataValue()), 0, ChannelList.EMPTY));
        sink.loadWithComponents(raw, world.registryAccess());

        put(RACK, NativeRackBindings.BLOCK.defaultBlockState());
        var rack = (NativeRackEntity)world.getBlockEntity(RACK);
        var battery = new ItemStack(NativeRackBindings.BATTERY);
        NativeBatteryModule.transfer(battery, INITIAL_CHARGE, false, true);
        require(rack.insert(0, battery, false), "insert a physical charged Battery Module");

        put(ROOT.west().south(2), Blocks.IRON_BLOCK.defaultBlockState());
        put(ROOT.west().south(2).above(), Blocks.IRON_BLOCK.defaultBlockState());
        put(WIRE, NativeBufferBindings.BATTERY.defaultBlockState().setValue(NativeBufferBlock.FACING, Direction.DOWN));
        var wire = world.getBlockEntity(WIRE);
        raw = wire.saveWithFullMetadata(world.registryAccess());
        raw.putInt("Energy", 3000);
        var faces = ResourcePortSettings.placed(Direction.DOWN.get3DDataValue())
                .withTransfer(20, false, ResourcePortSettings.OnTexture.TRANSFERRING);
        NativePortData.write(raw, new NativePortData.Configuration(faces, 1, ChannelList.of(WIRE_ENABLE)));
        wire.loadWithComponents(raw, world.registryAccess());

        var dish = NativeObserverBindings.CORES.get("standalone_dish");
        put(DISH, dish.defaultBlockState());
        var shape = new CoreLayout(3, 3, 3, Direction.NORTH.get3DDataValue(), 0, 0);
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) {
            var pos = DISH.offset(shape.x(x, z), y, shape.z(x, z));
            if (!pos.equals(DISH) && shape.frame(x, y, z)) put(pos, NativeBuilderFormation.matter().defaultBlockState());
        }

        transmitter = NativeTransmitterItem.variant(VandorLabsBootstrap.REDSTONE_TRANSMITTER.get(), 3);
        NativeTransmitterItem.configure(transmitter, ChannelList.of(WIRE_ENABLE));
        actor.setGameMode(GameType.SURVIVAL);
        actor.getInventory().clearContent();
        actor.getInventory().setItem(1, new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
        actor.getInventory().selected = 0;
        actor.teleportTo(ROOT.getX() + 2.5, ROOT.getY() - 1, ROOT.getZ() - 1.7);
        stage = Stage.PLACED;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (actor == null || stage == Stage.DONE) return;
        require(++ticks < 1500, "stage " + stage + " timed out with held item " + actor.getMainHandItem());
        var apuLocal = APU.subtract(ROOT);
        switch (stage) {
            case PLACED -> {
                var apu = (NativeApuEntity)world.getBlockEntity(APU);
                int stored = world.getBlockEntity(APU.below()).saveWithoutMetadata(world.registryAccess()).getInt("PortEnergy");
                if (!wiredPowerChecked && stored >= 80 && apu.running() && apu.inletConnected()) {
                    wiredPowerChecked = true;
                    message(WIRED);
                }
                var dish = (NativeObserverEntity)world.getBlockEntity(DISH);
                if (!observerRequested && dish.available()) observerRequested = NativeObserverTransactions.request(dish, actor, true);
                if (actor.containerMenu instanceof NativeApuMenu && actor.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get()))
                    openedWithTool = true;
                if (!wiredPowerChecked || !openedWithTool || actor.containerMenu != actor.inventoryMenu
                        || !dish.formed() || !dish.available() || apu.settings().mode() != ApuRules.OFF || apu.running()) return;
                require(apu.settings().power().equals(ChannelList.of(POWER_SIGNAL))
                        && apu.settings().fuel().equals(ChannelList.of(FUEL_SIGNAL)), "both native analog settings came from the dialog");
                capturedFuel = apu.fuelAmount();
                put(APU.below(), DECK);
                NativeVehicleTransfer.assemble(actor, ROOT);
                stage = Stage.ASSEMBLE;
            }
            case ASSEMBLE -> {
                var nearby = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(12));
                if (nearby.size() != 1 || !nearby.getFirst().admitted() || NativeVehicleTransfer.escrowed(nearby.getFirst())) return;
                craft = nearby.getFirst();
                stage = Stage.DISCHARGE;
            }
            case DISCHARGE -> {
                if (craft.batteryCharge() >= INITIAL_CHARGE || !observerPowered()) return;
                require(cell(WIRE).getInt("Energy") == 3000 && !craft.apuReading(apuLocal).running(),
                        "battery module alone supplies the observer");
                require(craft.apuReading(apuLocal).inlet() && craft.apuReading(apuLocal).fuel() == capturedFuel + 50
                        && !cell(FUEL_TANK).contains("NativeTankFluid"), "carried Fluid Port In owns the transferred reserve fuel");
                previousCharge = craft.batteryCharge();
                message(CARRIED);
                stage = Stage.CHARGE;
            }
            case CHARGE -> {
                var reading = craft.apuReading(apuLocal);
                if (!reading.running() || craft.batteryCharge() <= previousCharge) {
                    previousCharge = craft.batteryCharge();
                    return;
                }
                require(observerPowered() && craft.batteryCharge() - previousCharge == 60,
                        "APU supplies the observer before recharging the tray");
                var at = BlockPos.containing(craft.toWorld(apuLocal));
                require(NativeRedstoneChannels.level(world, at, POWER_SIGNAL) > 0
                        && NativeRedstoneChannels.level(world, at, FUEL_SIGNAL) > 0, "carried generator transmits exact analog levels");
                require(NativeRedstoneChannels.manualToggle(actor, transmitter), "wire the observer through the enabled Power Port");
                previousCharge = craft.batteryCharge();
                stage = Stage.PRIORITY;
            }
            case PRIORITY -> {
                int delta = craft.batteryCharge() - previousCharge;
                previousCharge = craft.batteryCharge();
                if (cell(WIRE).getInt("Energy") == 3000 || actor.containerMenu != actor.inventoryMenu || !craft.canPark()) return;
                require(delta == 80 && observerPowered(), "wired RF powers the observer before the APU and rack");
                var stack = NativeRackData.readItem(cell(RACK).getList("Items", Tag.TAG_COMPOUND).getCompound(0), world.registryAccess());
                expectedParkCharge = NativeBatteryModule.energy(stack);
                require(expectedParkCharge == craft.batteryCharge(), "the physical saved module owns the recharged RF");
                parkRoot = NativeVehicleTransfer.anchor(craft);
                NativeVehicleTransfer.park(actor, craft);
                stage = Stage.PARK;
            }
            case PARK -> {
                if (!craft.isRemoved() || !(world.getBlockEntity(parkRoot.offset(RACK.subtract(ROOT))) instanceof NativeRackEntity rack)) return;
                var apu = (NativeApuEntity)world.getBlockEntity(parkRoot.offset(apuLocal));
                require(rack.batteryEnergy() == expectedParkCharge && apu.fuelAmount() > 0
                        && apu.settings().mode() == ApuRules.ALWAYS, "parked owner keeps APU resources and the precise module charge");
                if (NativeRedstoneChannels.level(world, apu.getBlockPos(), POWER_SIGNAL) == 0
                        || NativeRedstoneChannels.level(world, apu.getBlockPos(), FUEL_SIGNAL) == 0) return;
                message(PARKED);
                System.out.println("[vandorlabs][apu-player] server PASS placed wired RF, carried RF priority, rack recharge and durable parking");
                stage = Stage.DONE;
            }
            case DONE -> {}
        }
    }

    private static net.minecraft.nbt.CompoundTag cell(BlockPos pos) {
        return craft.snapshot().cells().stream().filter(cell -> cell.pos.equals(pos.subtract(ROOT))).findFirst().orElseThrow().tile();
    }

    private static boolean observerPowered() {
        return craft.resources().observers().getFirst().power.received(world.getGameTime()) == 20;
    }

    private static void put(BlockPos pos, BlockState state) { world.setBlockAndUpdate(pos, state); }
    private static void message(String message) { actor.sendSystemMessage(Component.literal(message)); }
    public static void require(boolean passed, String message) { if (!passed) throw new IllegalStateException("Native APU: " + message); }
}
