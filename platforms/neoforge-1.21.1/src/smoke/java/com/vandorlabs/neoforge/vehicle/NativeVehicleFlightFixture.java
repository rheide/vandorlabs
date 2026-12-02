package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.neoforge.builders.NativeBuilderBindings;
import com.vandorlabs.neoforge.builders.NativeBuilderCoreBlock;
import com.vandorlabs.neoforge.builders.NativeBuilderEntity;
import com.vandorlabs.neoforge.builders.NativeBuilderFormation;
import com.vandorlabs.neoforge.builders.NativeBuilderTransactions;
import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.neoforge.rack.NativeRackEntity;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.screen.NativeScreenRegistrations;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.physics.FlightTuning;
import com.vandorlabs.rack.ModuleRackPolicy;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.screen.VehicleInstrument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeVehicleFlightFixture {
    private static BlockPos root = new BlockPos(272, 70, 264);
    private static ServerPlayer actor;
    private static Fluid fuel;
    private static NativeGroundVehicle craft;
    private static Stage stage;
    private static ChunkPos departure;
    private static Vec3 departed;
    private static int ticks, unexpectedLoads, airborneTicks;
    private static double descendingFrom;
    private static double expectedRoll, rollStart, rollEnd;
    private static double lastRouteX, lastRouteZ, peakSpeed;
    private static boolean reachedTarget;
    private static final String ARRIVAL = System.getProperty("vandorlabs.vehicleFlightArrival", "");
    private static int lowGlideTicks;
    private static Vec3 lastLowPosition;
    private static Vec3 arrivalStart, lastArrival;
    private static int movingArrivalTicks, physicalArrivalTicks;
    private static final java.util.Set<ChunkPos> WARM_ARRIVAL_CHUNKS = new java.util.HashSet<>();
    private static boolean aheadReady;
    private static float priorPitch, priorBank;
    public static final BlockPos SPEED_FULL = new BlockPos(0, 1, 2);
    public static final BlockPos SPEED_HALF = new BlockPos(2, 1, 2);
    public static final BlockPos SPEED_GLASS = new BlockPos(2, 2, 2);
    public static final BlockPos STATUS = new BlockPos(1, 1, 3);
    public static final String SPEED_SETTLED = "Speed hold reached the selected airspeed";
    private static boolean speedReduced, savedSpeedHold;
    private static double speedBeforeHold;
    private static int heldTicks;
    public static final String THRUSTER_PASS = "Thruster Flight check passed";

    private static int wheelWallZ, wheelWait;
    private static double lastWheelZ;
    private static boolean landed, sawRunway;
    private static Vec3 startFeet, startRoute;
    private static boolean cabinWall, cabinJump, cabinSave;
    public static final String CABIN_PASS = "Flight cabin check passed";

    private enum Stage { FORM, ASSEMBLE, BOARD, LOW, TRANSIT, CABIN, BURN, REENTRY, ARRIVAL_VIEW, TOUCHDOWN, COLD, WHEEL_CONTACT, IMPACT }

    public static boolean enabled() { return Boolean.getBoolean("vandorlabs.vehicleFlightChecks"); }
    public static String restartPhase() { return System.getProperty("vandorlabs.vehicleFlightRestart", ""); }
    public static String impact() { return System.getProperty("vandorlabs.vehicleFlightImpact", ""); }
    private static boolean groupCruise() { return Boolean.getBoolean("vandorlabs.vehicleFlightGroup"); }
    public static boolean cabin() { return Boolean.getBoolean("vandorlabs.vehicleFlightCabin"); }
    public static boolean normalTerrain() { return Boolean.getBoolean("vandorlabs.vehicleFlightNormalTerrain"); }

    public static boolean visualArrival() { return Boolean.getBoolean("vandorlabs.vehicleFlightVisualArrival"); }

    public static boolean speedAutopilot() { return Boolean.getBoolean("vandorlabs.vehicleSpeedAutopilot"); }

    public static boolean splitControls() { return Boolean.getBoolean("vandorlabs.vehicleSplitControls"); }

    public static int expectedStatusPanels() { return splitControls() ? 4 : speedAutopilot() ? 3 : 1; }

    public static boolean thrustersOnly() { return Boolean.getBoolean("vandorlabs.vehicleFlightThrusters"); }

    private static int initialFuel() {
        if (speedAutopilot()) return 150;
        return impact().isEmpty() && restartPhase().isEmpty() && !NativeVehicleEngineMenuFixture.enabled() ? 32 : 20;
    }

    @EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
    public static final class Fuel {
        @SubscribeEvent public static void register(RegisterEvent event) {
            if (!enabled()) return;
            event.register(Registries.FLUID, helper -> {
                fuel = new WaterFluid.Source();
                helper.register(ResourceLocation.parse("vandorlabs:ethanol"), fuel);
            });
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor = player;
        if (restartPhase().equals("read")) {
            stage = Stage.COLD;
            return;
        }
        var world = player.serverLevel();
        if (normalTerrain()) {
            int height = root.getY();
            for (int x = -5; x <= 12; x++) for (int z = -14; z <= 80; z++) {
                height = Math.max(height, world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        root.getX() + x, root.getZ() + z) + 2);
            }
            root = root.atY(height);
        }
        var pilot = root.east();
        var panelPos = pilot.south(3).above();
        var core = root.east(3);
        var top = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        for (int x = -5; x <= 12; x++) for (int z = -14; z <= (thrustersOnly() ? 52 : 80); z++) {
            world.setBlockAndUpdate(root.offset(x, -2, z), Blocks.STONE.defaultBlockState());
            for (int y = -1; y <= 6; y++) {
                var at = root.offset(x, y, z);
                if (!world.isEmptyBlock(at)) world.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            }
        }
        for (int x = 0; x <= 5; x++) for (int z = 0; z <= 3; z++) {
            world.setBlockAndUpdate(root.offset(x, -1, z), top);
        }
        if (Boolean.getBoolean("vandorlabs.flightRunwayGlide")) {
            var wheel = com.vandorlabs.neoforge.landing.NativeLandingBindings.WHEELS.get("wheel_small");
            for (int z : new int[]{0, 3}) for (int x : new int[]{-1, 6}) {
                world.setBlockAndUpdate(root.offset(x, -1, z), wheel.defaultBlockState().setValue(
                        com.vandorlabs.neoforge.landing.NativeSideWheel.FACING, x < 0 ? Direction.WEST : Direction.EAST));
            }
        }
        if (impact().equals("runway")) {
            var wheel = com.vandorlabs.neoforge.landing.NativeLandingBindings.WHEELS.get("wheel_small");
            world.setBlockAndUpdate(root.offset(6, -1, 3), wheel.defaultBlockState()
                    .setValue(com.vandorlabs.neoforge.landing.NativeSideWheel.FACING, Direction.EAST));
        }
        if (impact().equals("hover")) {
            String[] lift = {"antigravity_plate", "repulsor_array", "vertical_hover_thruster", "ion_drive"};
            for (int index = 0; index < lift.length; index++) {
                var at = root.west().south(index);
                world.setBlockAndUpdate(at.below(), top);
                var device = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("vandorlabs", lift[index]));
                world.setBlockAndUpdate(at, device.defaultBlockState());
            }
        }
        world.setBlockAndUpdate(root, NativeVehicleBindings.CONTROLLER.defaultBlockState());
        ((NativeVehicleControllerEntity)world.getBlockEntity(root)).placedBy(player.getUUID());
        var seat = NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT).defaultBlockState()
                .setValue(NativeSeatBlock.FACING, Direction.SOUTH);
        world.setBlockAndUpdate(pilot, seat);
        world.setBlockAndUpdate(pilot.above(), seat.setValue(NativeSeatBlock.UPPER, true));
        if (groupCruise()) NativeVehiclePassengerChecks.placeChair(world, root);
        if (cabin()) {
            for (int z = -4; z < 0; z++) world.setBlockAndUpdate(root.offset(1, -1, z), top);
            world.setBlockAndUpdate(root.offset(1, 0, -4), Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(root.offset(1, 1, -4), Blocks.STONE.defaultBlockState());
        }
        var panel = NativeScreenRegistrations.BLOCKS.get(ScreenFamily.SCREEN).get();
        world.setBlockAndUpdate(panelPos.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(panelPos, panel.state(new ScreenFamily.State(Direction.NORTH.get3DDataValue(), false, false, false)));
        var monitor = (NativeScreenEntity)world.getBlockEntity(panelPos);
        var config = monitor.saveWithFullMetadata(world.registryAccess());
        if (splitControls()) {
            config.remove("PrimarySurfaceTexture");
            config.putBoolean("DisplaySplit", true);
            config.putInt("DisplaySplitTop", VehicleInstrument.AUTOPILOT.choice);
            config.putInt("DisplaySplitBottom", VehicleInstrument.STATUS.choice);
        } else config.putInt("PrimarySurfaceTexture", NativeVehicleStatus.SURFACE);
        monitor.loadWithComponents(config, world.registryAccess());
        if (splitControls()) {
            var frames = monitor.visual().frames();
            require(frames.split && frames.splitTop == VehicleInstrument.AUTOPILOT.choice
                    && frames.splitBottom == VehicleInstrument.STATUS.choice, "stationary Screen retains both saved instrument choices");
        }
        monitor.setChanged();
        if (speedAutopilot()) installSpeedPanels(player);
        if (thrustersOnly()) {
            var engine = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("vandorlabs:impulse_engine"));
            for (int x = 3; x <= 4; x++) {
                for (int y = 0; y <= 1; y++) {
                    world.setBlockAndUpdate(root.offset(x, y, 2), Blocks.STONE.defaultBlockState());
                    world.setBlockAndUpdate(root.offset(x, y, 3), engine.defaultBlockState());
                }
            }
        } else {
            var maxwell = NativeBuilderBindings.CORES.get(MaxwellEngine.DESIGN);
            world.setBlockAndUpdate(core, maxwell.defaultBlockState().setValue(NativeBuilderCoreBlock.FACING, Direction.NORTH));
            var layout = NativeBuilderFormation.layout(maxwell.design, 3, Direction.NORTH.get3DDataValue(), 0, 0);
            for (int x = 0; x < layout.width; x++) for (int y = 0; y < layout.height; y++) for (int z = 0; z < layout.depth; z++) {
                var at = core.offset(layout.x(x, z), y, layout.z(x, z));
                if (!at.equals(core) && layout.frame(x, y, z)) {
                    world.setBlock(at, NativeBuilderFormation.matter().defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.teleportTo(root.getX() + 2.5, root.getY() - 1, root.getZ() - 1.5);
        stage = Stage.FORM;
    }

    private static void installSpeedPanels(ServerPlayer player) {
        var world = player.serverLevel();
        var rackPos = root.offset(SPEED_FULL).below();
        world.setBlockAndUpdate(rackPos, NativeRackBindings.BLOCK.defaultBlockState());
        var rack = (NativeRackEntity)world.getBlockEntity(rackPos);
        var module = new ItemStack(NativeRackBindings.SPEED);
        require(world.getRecipeManager().byKey(ResourceLocation.parse("vandorlabs:speed_autopilot_module")).isPresent(), "real module recipe is registered");
        require(rack.insert(2, module, false) && module.isEmpty() && rack.kind(2) == ModuleRackPolicy.SPEED
                && ModuleRackPolicy.autopilots(rack.visual().kinds()) == 0, "ordinary Survival module insertion leaves navigation bays off");
        world.setBlockAndUpdate(root.offset(SPEED_HALF).below(), Blocks.STONE.defaultBlockState());
        for (var offset : new BlockPos[]{SPEED_FULL, SPEED_HALF}) {
            var family = offset.equals(SPEED_FULL) ? ScreenFamily.SCREEN : ScreenFamily.HALF_DIAGONAL;
            var block = NativeScreenRegistrations.BLOCKS.get(family).get();
            var pos = root.offset(offset);
            world.setBlockAndUpdate(pos, block.state(new ScreenFamily.State(Direction.NORTH.get3DDataValue(), false, false, false)));
            var screen = (NativeScreenEntity)world.getBlockEntity(pos);
            var tag = screen.saveWithFullMetadata(world.registryAccess());
            tag.putInt("PrimarySurfaceTexture", VehicleInstrument.AUTOPILOT.choice);
            screen.loadWithComponents(tag, world.registryAccess());
            screen.setChanged();
        }
        var glass = com.vandorlabs.neoforge.glass.NativeGlassRegistrations.BLOCK.get();
        var pos = root.offset(SPEED_GLASS);
        world.setBlockAndUpdate(pos, glass.defaultBlockState());
        var panel = world.getBlockEntity(pos);
        var tag = panel.saveWithFullMetadata(world.registryAccess());
        tag.putInt(GlassVehicleDisplay.TAG, VehicleInstrument.AUTOPILOT.choice);
        panel.loadWithComponents(tag, world.registryAccess());
        panel.setChanged();
    }

    private static void tickSpeedHold() {
        int setting = craft.speedHoldSetting();
        if (!craft.canHoldSpeed()) return;
        if (!speedReduced && setting <= 0) speedBeforeHold = Math.max(speedBeforeHold, craft.driveSpeed());
        if (!speedReduced && setting > 0 && speedBeforeHold - setting / 720D >= .09) {
            heldTicks++;
            if (heldTicks >= 20 && Math.abs(craft.driveSpeed() - setting / 720D) < .025) {
                speedReduced = true;
                var saved = craft.saveWithoutId(new CompoundTag());
                var restored = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, craft.level());
                restored.load(saved);
                require(restored.hasSpeedModule() && restored.canHoldSpeed() && restored.speedHoldSetting() == setting,
                        "saved aircraft restores the active speed setting and actual module ownership");
                if (splitControls()) verifySplitControls(restored);
                savedSpeedHold = true;
                actor.sendSystemMessage(net.minecraft.network.chat.Component.literal(SPEED_SETTLED));
            }
        }
        if (speedReduced && setting < 0 && savedSpeedHold) {
            require(craft.driveSpeed() > 0 && actor.getVehicle() == craft, "original pilot remains in control after disengaging");
            System.out.println("[vandorlabs][vehicle-speed-autopilot-player] server PASS speed target controls Flight and survives entity save");
            landed = true;
        }
    }

    private static void verifySplitControls(NativeGroundVehicle vehicle) {
        var panels = vehicle.statusPanels().stream().filter(panel -> panel.pos().equals(STATUS)).toList();
        require(panels.size() == 2 && panels.get(0).choice() == VehicleInstrument.AUTOPILOT.choice
                && panels.get(1).choice() == VehicleInstrument.STATUS.choice
                && panels.get(0).projection().height == 64 && panels.get(1).projection().height == 64,
                "one carried Screen retains top Speed Autopilot and bottom Status as independent half-height panels");
    }

    @SubscribeEvent public static void load(ChunkEvent.Load event) {
        if (actor == null || craft == null || departure == null || craft.level() != event.getLevel()
                || stage != Stage.TRANSIT && stage != Stage.BURN) return;
        var pos = event.getChunk().getPos();
        int departureRadius = visualArrival() ? 22 : 12;
        if (Math.abs(pos.x - departure.x) > departureRadius || Math.abs(pos.z - departure.z) > departureRadius) unexpectedLoads++;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (actor == null || landed) return;
        var world = actor.serverLevel();
        if (++ticks >= 1500) throw new IllegalStateException("Native Flight: server stage " + stage
                + " pos=" + actor.position() + " craft=" + craft
                + " carried=" + actor.getVehicle() + " hand=" + actor.getMainHandItem() + " slot=" + actor.getInventory().selected
                + (craft == null ? "" : " hit=" + craft.hit(actor) + " grounded=" + craft.onGround() + " mode=" + craft.mode()));
        switch (stage) {
            case FORM -> {
                if (thrustersOnly()) {
                    if (ticks < 15) return;
                    NativeVehicleTransfer.assemble(actor, root);
                    stage = Stage.ASSEMBLE;
                    return;
                }
                var engine = (NativeBuilderEntity)world.getBlockEntity(root.east(3));
                if (!engine.formed()) {
                    if (engine.available() && engine.synthesisReady()) {
                        require(NativeBuilderTransactions.request(engine, actor, true), "real Maxwell formation submission");
                    }
                    return;
                }
                if (!engine.available() || !engine.synthesisReady()) return;
                var side = engine.facing();
                var inlet = world.getCapability(Capabilities.FluidHandler.BLOCK, engine.maxwellPort(side), side);
                require(inlet != null && inlet.fill(new FluidStack(fuel, initialFuel()), FluidAction.EXECUTE) == initialFuel(), "real Maxwell fuel inlet");
                actor.teleportTo(root.getX() + (cabin() ? -1.5 : 1.5), root.getY() - 1, root.getZ() - 1.5);
                var hull = NativeVehicleScan.scan(world, root, actor.getUUID());
                var admissionProbe = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, world);
                admissionProbe.install(hull.local(), hull.pilot(), hull.facing());
                require(admissionProbe.statusPanels().size() == expectedStatusPanels(), "Flight monitor present in verified assembly preview");
                NativeVehicleTransfer.assemble(actor, root);
                stage = Stage.ASSEMBLE;
            }
            case ASSEMBLE -> {
                var found = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(root).inflate(12));
                if (found.size() != 1 || !found.getFirst().admitted() || NativeVehicleTransfer.escrowed(found.getFirst())) return;
                craft = found.getFirst();
                var telemetry = craft.flightReadout();
                if (thrustersOnly()) {
                    double expected = 4 * FlightTuning.THRUSTER_FLIGHT_THRUST * FlightEnvelope.joinedEfficiency(2);
                    require(telemetry.drives() == 0 && telemetry.ceiling() == FlightTuning.THRUSTER_ONLY_CEILING
                            && Math.abs(telemetry.thrust() - expected) < 1e-9, "joined thruster group supplies its weighted Flight thrust");
                } else {
                    require(telemetry.drives() == 1 && telemetry.fuel() == initialFuel() && telemetry.ceiling() > 1000,
                            "formed Maxwell carried at the measured takeoff weight");
                }
                require(craft.statusPanels().size() == expectedStatusPanels(), "carried Vehicle Status");
                if (splitControls()) verifySplitControls(craft);
                expectedRoll = FlightEnvelope.runwayLength(telemetry.effectiveMass(), telemetry.thrust());
                if (NativeVehicleEngineMenuFixture.enabled()) NativeVehicleEngineMenuFixture.prepare(actor, craft);
                if (groupCruise()) NativeVehiclePassengerChecks.board(world, craft);
                if (cabin()) actor.teleportTo(root.getX() + 1.5, root.getY() - 1, root.getZ() - 1.5);
                stage = Stage.BOARD;
            }
            case BOARD -> {
                if (NativeVehicleEngineMenuFixture.enabled()) {
                    landed = NativeVehicleEngineMenuFixture.tick(actor, craft);
                    return;
                }
                if (actor.getVehicle() != craft || craft.mode() != NativeGroundVehicle.FLIGHT) return;
                if (craft.onGround()) {
                    if (!sawRunway) rollStart = craft.getZ();
                    sawRunway = true;
                    if (rollEnd == 0 && craft.driveSpeed() >= FlightTuning.RUNWAY_TAKEOFF_SPEED - 1e-6) rollEnd = craft.getZ();
                    return;
                }
                require(sawRunway && Math.abs(rollEnd - rollStart - expectedRoll) < 1,
                        "a supported Flight roll matches the loaded runway calculation, measured=" + (rollEnd - rollStart)
                                + " expected=" + expectedRoll);
                System.out.println("[vandorlabs][vehicle-flight-player] measured runway=" + (rollEnd - rollStart));
                stage = Stage.LOW;
            }
            case LOW -> {
                if (speedAutopilot()) { tickSpeedHold(); return; }
                if (thrustersOnly()) {
                    tickThrusterFlight(world);
                    return;
                }
                if (!impact().isEmpty()) {
                    if (++airborneTicks < 9) return;
                    var box = craft.getBoundingBox();
                    int wall = Mth.floor(box.maxZ) + 2;
                    if (impact().equals("runway")) {
                        wheelWallZ = wall;
                        wheelPillar(world, Blocks.STONE.defaultBlockState());
                        lastWheelZ = craft.getZ();
                        stage = Stage.WHEEL_CONTACT;
                        return;
                    }
                    for (int x = Mth.floor(box.minX) - 1; x <= Mth.ceil(box.maxX) + 1; x++) {
                        for (int y = root.getY(); y <= Mth.ceil(box.maxY) + 4; y++) {
                            world.setBlockAndUpdate(new BlockPos(x, y, wall), Blocks.STONE.defaultBlockState());
                        }
                    }
                    stage = Stage.IMPACT;
                    return;
                }
                if (craft.highFlight()) {
                    require(craft.flightAltitude() > FlightEnvelope.WORLD_CEILING && craft.flightAltitude() < 260,
                            "powered tick crosses Y=256 into geographic transit");
                    if (groupCruise()) NativeVehiclePassengerChecks.reconnect(craft);
                    departure = craft.chunkPosition();
                    departed = craft.position();
                    stage = cabin() ? Stage.CABIN : Stage.TRANSIT;
                    return;
                }
                if (++airborneTicks == 10) {
                    craft.setPos(craft.getX(), 254.0, craft.getZ());
                    craft.setOldPosAndRot();
                }
            }
            case CABIN -> {
                var feet = craft.cabinFeet(actor);
                if (feet != null) {
                    require(actor.getVehicle() == craft && craft.highFlight() && craft.isPilot(actor),
                        "standing pilot remains a passenger without losing the flight helm");
                    if (startFeet == null) {
                        startFeet = feet;
                        startRoute = new Vec3(craft.routeX(), 0, craft.routeZ());
                        require(Math.abs(startFeet.x - 1) < .05 && Math.abs(startFeet.z + 1) < .1,
                            "steps onto the nearest clear deck beside the Pilot Seat");
                    }
                    if (feet.z < -3.15) {
                        require(feet.z >= -3.201 && Math.abs(feet.x - 1) < .12, "walk clips at the cabin wall");
                        cabinWall = true;
                    }
                    if (cabinWall && feet.y > .35) cabinJump = true;
                    if (cabinJump && !cabinSave) {
                        var restored = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, world);
                        restored.load(craft.saveWithoutId(new CompoundTag()));
                        require(restored.admitted() && restored.walkingInCabin(actor)
                            && restored.cabinFeet(actor).distanceToSqr(feet) < 1e-12, "saved walking feet restore on a native actor");
                        cabinSave = true;
                    }
                    return;
                }
                if (!cabinSave) return;
                require(actor.getVehicle() == craft && craft.isPilot(actor)
                        && new Vec3(craft.routeX(), 0, craft.routeZ()).distanceTo(startRoute) > 12
                        && Math.abs(craft.hullPitch()) < .1 && Math.abs(craft.hullBank()) < .1,
                    "clicking the Pilot Seat ends walking while the unsteered flight continues");
                actor.sendSystemMessage(net.minecraft.network.chat.Component.literal(CABIN_PASS));
                System.out.println("[vandorlabs][vehicle-flight-player] server PASS standing pilot walks, jumps, saves and clicks back into the Pilot Seat");
                landed = true;
            }
            case TRANSIT -> {
                require(unexpectedLoads == 0, "high transit generated no distant route chunks");
                if (Math.abs(craft.hullPitch()) > 2 || actor.getVehicle() != craft) return;
                double height = Math.min(6000, craft.flightReadout().ceiling() - 100);
                craft.setPos(craft.getX(), NativeVehicleCruise.SKY_OFFSET + height, craft.getZ());
                craft.setOldPosAndRot();
                lastRouteX = craft.routeX();
                lastRouteZ = craft.routeZ();
                stage = Stage.BURN;
            }
            case BURN -> {
                require(unexpectedLoads == 0 && craft.chunkPosition().equals(departure), "geographic route retains departure tracking chunk");
                if (restartPhase().equals("write")) {
                    if (Math.hypot(craft.routeX() - departed.x, craft.routeZ() - departed.z) <= 200) return;
                    require(craft.flightReadout().fuel() > 0 && actor.getVehicle() == craft, "checkpoint powered and still mounted");
                    event.getServer().saveEverything(true, true, true);
                    landed = true;
                    System.out.println("[vandorlabs][vehicle-flight-write-player] server PASS saved powered geographic craft and mounted pilot");
                    return;
                }
                var readout = craft.flightReadout();
                if (readout.fuel() > 0) {
                    double measured = Math.hypot(craft.routeX() - lastRouteX, craft.routeZ() - lastRouteZ);
                    lastRouteX = craft.routeX();
                    lastRouteZ = craft.routeZ();
                    peakSpeed = Math.max(peakSpeed, measured);
                    double expected = FlightEnvelope.reserveCruiseSpeed(craft.flightAltitude(), readout.effectiveMass(), readout.thrust());
                    double horizontalTarget = expected * Math.cos(Math.toRadians(craft.hullPitch()));
                    reachedTarget |= Math.abs(measured - horizontalTarget) < .02 && measured > FlightEnvelope.LOW_SPEED;
                    require(measured <= FlightEnvelope.MAX_CRUISE_SPEED + 1e-6,
                            "server geographic speed exceeds 300 m/s: " + measured);
                    return;
                }
                double distance = Math.hypot(craft.routeX() - departed.x, craft.routeZ() - departed.z);
                require(reachedTarget && distance > 800, "cruise reaches its powered speed and a distant destination"
                        + " distance=" + distance + " peak speed=" + peakSpeed + " reached target=" + reachedTarget);
                System.out.println("[vandorlabs][vehicle-flight-player] cruise distance=" + distance
                        + " blocks, peak horizontal speed=" + peakSpeed + " blocks/tick, fuel=" + initialFuel() + " mB");
                var tag = craft.saveWithoutId(new CompoundTag());
                var saved = NativeGroundVehicle.readSavedVehicle(tag, world.registryAccess());
                require(saved.route() != null && saved.seatAssignments().getLong(actor.getStringUUID()) == craft.pilotSeat().asLong(),
                        "high-flight route and pilot assignment persisted");
                if (groupCruise()) NativeVehiclePassengerChecks.saved(craft, actor, tag, saved);
                descendingFrom = craft.flightAltitude();
                stage = Stage.REENTRY;
            }
            case REENTRY -> {
                if (craft.highFlight() && craft.flightAltitude() < descendingFrom - 2 && craft.flightAltitude() > 300) {
                    if (!ARRIVAL.isEmpty() && arrivalStart == null) prepareArrivalProbe(world);
                    craft.setPos(craft.getX(), NativeVehicleCruise.SKY_OFFSET + 258.0, craft.getZ());
                    craft.setOldPosAndRot();
                }
                if (arrivalStart != null) checkArrival(world);
                if (craft.highFlight()) return;
                require(!craft.chunkPosition().equals(departure) && actor.getVehicle() == craft
                        && craft.getY() >= world.getMaxBuildHeight(), "bounded destination reentry relocates the actual mounted pilot");
                if (groupCruise()) NativeVehiclePassengerChecks.arrived(craft);
                if (visualArrival()) stage = Stage.ARRIVAL_VIEW;
                else prepareTouchdown(world);
            }
            case ARRIVAL_VIEW -> {
                require(actor.getVehicle() == craft && !craft.highFlight(), "pilot remains aboard during the client's terrain handoff");
                if (++physicalArrivalTicks >= 75) prepareTouchdown(world);
            }
            case WHEEL_CONTACT -> {
                require(craft.mode() == NativeGroundVehicle.FLIGHT && actor.getVehicle() == craft,
                        "an outboard wheel touching the post preserves powered Flight");
                require(craft.getZ() < wheelWallZ, "the outboard wheel cannot pass through its post");
                wheelWait = Math.abs(lastWheelZ - craft.getZ()) < .0001 ? wheelWait + 1 : 0;
                lastWheelZ = craft.getZ();
                if (wheelWait < 4) return;
                wheelPillar(world, Blocks.AIR.defaultBlockState());
                for (int x = root.getX() - 2; x <= root.getX() + 8; x++) {
                    for (int y = root.getY() - 3; y < root.getY() + 22; y++) {
                        world.setBlockAndUpdate(new BlockPos(x, y, wheelWallZ + 3), Blocks.STONE.defaultBlockState());
                    }
                }
                System.out.println("[vandorlabs][vehicle-flight-impact-runway-player] wheel-only contact PASS");
                stage = Stage.IMPACT;
            }
            case IMPACT -> {
                int expected = impact().equals("hover") ? NativeGroundVehicle.HOVER : NativeGroundVehicle.TAXI;
                if (craft.mode() != expected || Math.abs(craft.driveSpeed()) > .005) return;
                require(!craft.highFlight() && actor.getVehicle() == craft && craft.flightReadout().fuel() > 0
                        && craft.flightReadout().canHover() == impact().equals("hover"), "powered hull impact applies its available recovery mode");
                landed = true;
                System.out.println("[vandorlabs][vehicle-flight-impact-" + impact() + "-player] server PASS powered terrain sweep and capability-specific recovery");
            }
            case COLD -> {
                if (!(actor.getVehicle() instanceof NativeGroundVehicle restored) || !restored.admitted()) return;
                require(restored.highFlight() && restored.flightAltitude() > 1000 && restored.flightReadout().fuel() > 0
                        && Math.hypot(restored.routeX() - restored.getX(), restored.routeZ() - restored.getZ()) > 200,
                        "cold JVM restores physical pilot attachment, virtual route and retained fuel");
                landed = true;
                System.out.println("[vandorlabs][vehicle-flight-read-player] server PASS cold carried ownership and seated high-flight geographic pose");
            }
            case TOUCHDOWN -> {
                if (craft.mode() == NativeGroundVehicle.FLIGHT && craft.hullPitch() < -.5 && craft.hullPitch() > -6) {
                    if (lastLowPosition != null && craft.position().subtract(lastLowPosition).horizontalDistance() > .1)
                        lowGlideTicks++;
                    lastLowPosition = craft.position();
                }
                if (craft.mode() != NativeGroundVehicle.TAXI || !craft.onGround()) return;
                require(actor.getVehicle() == craft && craft.flightReadout().fuel() == 0, "Maxwell-only fuel loss returns to Taxi at touchdown");
                if (!normalTerrain()) require(lowGlideTicks >= 3, "forward shallow approach before runway contact");
                if (Boolean.getBoolean("vandorlabs.flightRunwayGlide"))
                    require(craft.driveSpeed() > .25, "wheels carry glide speed into Taxi rollout, speed=" + craft.driveSpeed());
                landed = true;
                System.out.println("[vandorlabs][vehicle-flight-player] server PASS formed Maxwell runway high transit no route chunk loads reentry fuel-loss landing");
            }
        }
    }

    private static void prepareTouchdown(ServerLevel world) {
        double ground = world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                craft.getBlockX(), craft.getBlockZ());
        // Keep the entire pitched hull above the runway when shortening the test descent.
        double bottomOffset = craft.getY() - craft.getBoundingBox().minY;
        craft.setPos(craft.getX(), ground + bottomOffset + 10, craft.getZ());
        craft.setOldPosAndRot();
        stage = Stage.TOUCHDOWN;
    }

    private static void prepareArrivalProbe(ServerLevel world) {
        arrivalStart = new Vec3(craft.routeX(), 0, craft.routeZ());
        lastArrival = arrivalStart;
        var center = new ChunkPos(BlockPos.containing(arrivalStart));
        require(world.getChunkSource().getChunkNow(center.x, center.z) == null, "remote arrival starts outside resident terrain");
        if (ARRIVAL.equals("warm")) {
            var movement = craft.getDeltaMovement().multiply(1, 0, 1).normalize();
            for (int step = 0; step <= 5; step++) {
                var heading = arrivalStart.add(movement.scale(step * 16));
                var chunk = new ChunkPos(BlockPos.containing(heading));
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                    var warm = new ChunkPos(chunk.x + x, chunk.z + z);
                    if (WARM_ARRIVAL_CHUNKS.add(warm)) {
                        world.setChunkForced(warm.x, warm.z, true);
                        world.getChunk(warm.x, warm.z);
                    }
                }
            }
        }
    }

    private static void checkArrival(ServerLevel world) {
        var current = new Vec3(craft.routeX(), 0, craft.routeZ());
        if (craft.highFlight()) {
            if (craft.approachingTerrain()) {
                require(current.distanceToSqr(lastArrival) > .0025 && actor.getVehicle() == craft,
                        "a seated aircraft advances its route while native terrain is pending");
                require(craft.flightAltitude() > FlightEnvelope.WORLD_CEILING, "waiting pose stays within saved geographic flight");
                movingArrivalTicks++;
            }
            lastArrival = current;
            return;
        }
        var heading = craft.getDeltaMovement().multiply(1, 0, 1).normalize();
        var ahead = new ChunkPos(BlockPos.containing(current.add(heading.scale(32))));
        require(world.getChunkSource().getChunkNow(ahead.x, ahead.z) != null, "two chunks ahead are ready on the first physical frame");
        require(current.distanceToSqr(lastArrival) > .0025 && current.distanceToSqr(arrivalStart) > .0025,
                "the handoff tick preserves forward progress");
        require(ARRIVAL.equals("cold") ? movingArrivalTicks > 0 : movingArrivalTicks == 0,
                "expected terrain readiness class " + ARRIVAL + " with waiting ticks=" + movingArrivalTicks);
        for (var chunk : WARM_ARRIVAL_CHUNKS) world.setChunkForced(chunk.x, chunk.z, false);
        WARM_ARRIVAL_CHUNKS.clear();
        System.out.println("[vandorlabs][vehicle-flight-player] " + ARRIVAL + " moving terrain handoff PASS waiting="
                + movingArrivalTicks + " blocks=" + current.distanceTo(arrivalStart));
    }

    private static void tickThrusterFlight(net.minecraft.server.level.ServerLevel world) {
        require(craft.mode() == NativeGroundVehicle.FLIGHT && actor.getVehicle() == craft && !craft.highFlight(),
                "thruster craft remains in powered physical Flight");
        int tick = ++airborneTicks;
        if (tick == 28) {
            require(Math.abs(craft.driveSpeed() - FlightEnvelope.landingSpeed(craft.hull().length(craft.facing()))) < .055,
                    "low level Flight slows to approach speed, measured " + craft.driveSpeed());
            priorPitch = craft.hullPitch();
            priorBank = craft.hullBank();
            craft.input(actor, NativeVehicleInput.BACK | NativeVehicleInput.LEFT);
            craft.input(actor, 0);
        }
        if (tick == 29) {
            float pitchDelta = craft.hullPitch() - priorPitch;
            float bankDelta = Math.abs(craft.hullBank() - priorBank);
            require(pitchDelta > .25F && pitchDelta < 1.5F && bankDelta > .5F && bankDelta < 1.8F,
                    "a press and release in one server tick applies a fine elevator and roll tap");
            var save = craft.saveWithoutId(new CompoundTag());
            var pose = NativeGroundVehicle.readSavedVehicle(save, world.registryAccess());
            require(pose.bank() == craft.hullBank() && pose.pitch() == craft.hullPitch(), "bank and pitch survive saved vehicle decoding");
        }
        var chunk = craft.chunkPosition();
        if (world.getChunkSource().getChunkNow(chunk.x, chunk.z + 3) != null) aheadReady = true;
        if (tick == 54) {
            require(aheadReady, "physical Flight keeps terrain ready three chunks along the heading");
            craft.setPos(craft.getX(), 310, craft.getZ());
            craft.setOldPosAndRot();
        }
        if (tick <= 54 || craft.flightAltitude() < 314 || craft.getDeltaMovement().y > .03) return;
        require(craft.flightAltitude() <= FlightTuning.THRUSTER_ONLY_CEILING
                && craft.driveSpeed() <= FlightTuning.THRUSTER_ONLY_MAX_SPEED + 1e-6, "thruster-only altitude and speed limits");
        landed = true;
        actor.sendSystemMessage(net.minecraft.network.chat.Component.literal(THRUSTER_PASS));
        System.out.println("[vandorlabs][vehicle-flight-player] server PASS joined thrusters, preloaded heading, low approach, fine taps and physical ceiling "
                + craft.flightAltitude());
    }

    private static void wheelPillar(net.minecraft.server.level.ServerLevel world, net.minecraft.world.level.block.state.BlockState state) {
        for (int y = root.getY() - 3; y < root.getY() + 22; y++) {
            world.setBlockAndUpdate(new BlockPos(root.getX() + 6, y, wheelWallZ), state);
        }
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Native Flight: " + message);
    }

    private NativeVehicleFlightFixture() {}
}
