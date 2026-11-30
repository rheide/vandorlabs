package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.navigation.ObserverPower;
import com.vandorlabs.neoforge.apu.NativeApuBlock;
import com.vandorlabs.neoforge.apu.NativeApuState;
import com.vandorlabs.neoforge.rack.NativeRackBlock;
import com.vandorlabs.gear.core.ArmResource;
import com.vandorlabs.neoforge.gear.NativeGearResourceTransfer;
import com.vandorlabs.neoforge.gear.NativeGearEntity;
import com.vandorlabs.neoforge.builders.*;
import com.vandorlabs.neoforge.ports.*;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.reservoir.*;
import com.vandorlabs.neoforge.storage.*;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.ports.ResourcePortSettings.Face;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.ChannelSpatialPolicy;
import com.vandorlabs.redstone.TransmissionSettings;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Adjacent carried owners transfer locally. Physical tile capabilities and neighbor writes stay parked. */
final class NativeVehicleResources {
    private static final int ROUTES_PER_TICK = 192;
    // A pilot may enter a full channel bank and the drive may acquire fuel while carried.
    static final int MAXWELL_DYNAMIC_BYTES = 1024;
    private static final int APU_DYNAMIC_BYTES = 2048;
    private final boolean speedModule;
    final NativeVehicleAutonavigation.Module autonavigation;
    private final Map<BlockPos, NativeVehicleApu> generators = new LinkedHashMap<>();
    private final Map<BlockPos, NativeVehicleBatteries> batteries = new LinkedHashMap<>();
    private final Map<BlockPos, NativeRawCell> updates = new HashMap<>();
    private final Map<BlockPos, Integer> growth = new HashMap<>();
    private final Map<BlockPos, NativeRawCell> states = new HashMap<>();
    private final List<Route> routes = new ArrayList<>();
    private final Map<BlockPos, List<Endpoint>> mounted;
    private final List<ArmLink> armLinks = new ArrayList<>();
    private final NativeVehicleArms arms;
    final NativeVehicleCouplerControls couplers;
    private final Map<BlockPos, BufferSignal> outputPositions = new HashMap<>();
    private final Map<Integer, List<BufferSignal>> outputChannels = new HashMap<>();
    private final List<NativeVehicleObservers.Receiver> observers;
    private final NativeVehiclePropulsion propulsion;
    private final NativeVehicleMeters controls;
    private NativeTransferSnapshot savedInput, saved;
    private int next, nextArm, availableBytes, extraBytes, savedArmRevision;
    private long tick = Long.MIN_VALUE, fluidMassMb, conversionTick = Long.MIN_VALUE;
    private NativeVehicleMekanismCube.Quantum forgeQuantum;
    private boolean changed;

    NativeVehicleResources(NativeTransferSnapshot snapshot, Level world,
                           NativeVehiclePropulsion propulsion, NativeVehicleMeters controls, Set<BlockPos> driven) {
        var registries = world.registryAccess();
        this.propulsion = propulsion;
        this.controls = controls;
        couplers = new NativeVehicleCouplerControls(snapshot, driven);
        var mounted = new LinkedHashMap<BlockPos, List<Endpoint>>();
        var pipes = new ArrayList<NativeRawCell>();
        availableBytes = NativeVehicleStructure.LIMITS.bytes() - snapshot.decodedBytes - controls.reservedBytes();
        boolean speedInstalled = false;
        NativeVehicleAutonavigation.Module navigation = null;
        int navigationCount = 0;
        for (var cell : snapshot.cells()) {
            states.put(cell.pos, cell);
            if (!cell.hasTile()) continue;
            if (!driven.contains(cell.pos)) {
                var cargo = Endpoint.owned(cell, world);
                if (cargo != null && cargo.kind == NativePortKind.FLUID) fluidMassMb += cargo.fluid.getAmount();
                continue;
            }
            if (NativeVehiclePipez.supports(cell.state)) pipes.add(cell);
            if (cell.state.getBlock() instanceof NativeApuBlock) {
                int originalBytes = cell.tile().sizeInBytes();
                if (originalBytes > NativeVehicleStructure.LIMITS.tileBytes() - APU_DYNAMIC_BYTES)
                    throw new IllegalArgumentException("APU has no space for carried fuel and channel settings");
                availableBytes -= APU_DYNAMIC_BYTES;
                var apu = new NativeVehicleApu(cell, registries);
                generators.put(cell.pos, apu);
                add(mounted, cell.pos, new Endpoint(apu, NativeApuBlock.inlet(cell.state)));
            }
            if (cell.state.getBlock() instanceof NativeRackBlock) {
                var pack = new NativeVehicleBatteries(cell, registries);
                speedInstalled |= pack.speedModule;
                for (var module : pack.navigation) {
                    if (++navigationCount > 1) throw new IllegalArgumentException("Use one Autonavigation Module per vehicle");
                    var marker = com.vandorlabs.neoforge.rack.NativeRackData.marker(module, registries);
                    if (marker.getItem() instanceof net.minecraft.world.item.BlockItem item)
                        navigation = new NativeVehicleAutonavigation.Module(cell.pos, item.getBlock(), module);
                }
                if (!pack.empty()) {
                    if (cell.tile().sizeInBytes() + pack.growth > NativeVehicleStructure.LIMITS.tileBytes())
                        throw new IllegalArgumentException("Module Rack has no space for carried charge data");
                    availableBytes -= pack.growth;
                    batteries.put(cell.pos, pack);
                }
            }
            var endpoint = Endpoint.owned(cell, world);
            if (endpoint != null) {
                add(mounted, cell.pos, endpoint);
                if (endpoint.kind == NativePortKind.FLUID) fluidMassMb += endpoint.fluid.getAmount();
                if (cell.state.getBlock() instanceof NativeBufferBlock buffer) {
                    var output = BufferSignal.read(endpoint, buffer);
                    if (output.local) outputPositions.put(cell.pos, output);
                    for (int i = 0; i < output.channels.size(); i++) {
                        outputChannels.computeIfAbsent(output.channels.get(i), unused -> new ArrayList<>()).add(output);
                    }
                }
            }
            var tank = propulsion.tank(cell.pos);
            if (tank == null) continue;
            availableBytes -= MAXWELL_DYNAMIC_BYTES;
            var core = (NativeBuilderCoreBlock)cell.state.getBlock();
            var facing = cell.state.getValue(NativeBuilderCoreBlock.FACING);
            var layout = NativeBuilderFormation.savedLayout(core.design, facing, cell.tile());
            for (var side : new Direction[]{facing, facing.getCounterClockWise(), facing.getClockWise()}) {
                int x = side == facing ? MaxwellEngine.faceCenter(layout.width) : side == facing.getCounterClockWise() ? 0 : layout.width - 1;
                int z = side == facing ? 0 : MaxwellEngine.faceCenter(layout.depth);
                var inlet = cell.pos.offset(layout.x(x, z), MaxwellEngine.faceCenter(layout.height), layout.z(x, z));
                add(mounted, inlet, new Endpoint(cell, side, tank));
            }
        }
        speedModule = speedInstalled;
        autonavigation = navigation;
        observers = NativeVehicleObservers.build(snapshot.cells().stream().filter(cell -> driven.contains(cell.pos)).toList(), states);
        for (var observer : observers) add(mounted, observer.inlet, new Endpoint(states.get(observer.core), observer));
        arms = new NativeVehicleArms(states, registries);
        availableBytes -= arms.reservedBytes();
        if (availableBytes < 0) throw new IllegalArgumentException("Vehicle snapshot has no space for dynamic machine data");
        for (var arm : arms.arms()) {
            if (!driven.contains(arm.cell.pos)) continue;
            var mode = arm.gear.settings().resourceTransfer();
            if (mode == ArmResource.DISABLED) continue;
            for (var column : arm.gear.columns()) {
                var mounting = arm.cell.pos.offset(column);
                var base = mounted.get(mounting.relative(arm.gear.mount().getOpposite()));
                if (base != null) armLinks.add(new ArmLink(arm, mounting, List.copyOf(base)));
            }
        }
        this.mounted = Map.copyOf(mounted);
        for (var apu : generators.values()) {
            var face = NativeApuBlock.inlet(apu.original.state);
            var adjacent = mounted.get(apu.original.pos.relative(face));
            apu.setInlet(adjacent != null && adjacent.stream().anyMatch(source ->
                    source.kind == NativePortKind.FLUID && source.emits(face.getOpposite())));
        }
        for (var entry : mounted.entrySet()) {
            for (var source : entry.getValue()) for (var side : Direction.values()) {
                if (!source.emits(side)) continue;
                var neighbors = mounted.get(entry.getKey().relative(side));
                if (neighbors == null) continue;
                for (var target : neighbors) {
                    if (source.cell.pos.equals(target.cell.pos) || source.kind != target.kind || !target.accepts(side.getOpposite())) continue;
                    if (mayRoute(source, target)) {
                        routes.add(new Route(source, target, Integer.MAX_VALUE, false));
                    }
                }
            }
        }
        for (var cell : pipes) {
            var connection = NativeVehiclePipez.connection(cell.state, cell.tile());
            var from = cell.pos.relative(connection.extracting());
            var to = cell.pos.relative(connection.delivering());
            var source = fluidEndpoint(from, connection.extracting().getOpposite(), true);
            var target = fluidEndpoint(to, connection.delivering().getOpposite(), false);
            if (source == null || target == null || source.cell.pos.equals(target.cell.pos))
                throw NativeVehiclePipez.invalid();
            routes.add(new Route(source, target, NativeVehiclePipez.rate(), true));
        }
    }

    private Endpoint fluidEndpoint(BlockPos pos, Direction face, boolean extract) {
        for (var endpoint : mounted.getOrDefault(pos, List.of())) {
            if (endpoint.kind == NativePortKind.FLUID && (extract ? endpoint.emits(face) : endpoint.accepts(face)))
                return endpoint;
        }
        return null;
    }

    boolean speedModule() { return speedModule; }

    private void add(Map<BlockPos, List<Endpoint>> mounted, BlockPos pos, Endpoint endpoint) {
        mounted.computeIfAbsent(pos, unused -> new ArrayList<>()).add(endpoint);
    }

    List<NativeVehicleObservers.Receiver> observers() { return observers; }

    BlockPos engineOwner(BlockPos target) {
        if (propulsion.tank(target) != null) return target;
        var cell = states.get(target);
        if (cell == null || !(cell.state.getBlock() instanceof NativeBuilderPartBlock)) return null;
        var owner = target.offset(BlockPos.of(cell.tile().getLong("ConstructorOwner")));
        return propulsion.tank(owner) == null ? null : owner;
    }

    double fluidMass() {
        long total = fluidMassMb;
        for (var apu : generators.values()) total += apu.state.fuel();
        return total / 1000D;
    }

    int batteryCharge() {
        int level = 0;
        for (var rack : batteries.values()) level += rack.charge();
        return level;
    }

    NativeVehicleApu apu(BlockPos pos) { return generators.get(pos); }

    int[] apuFlags() {
        int[] flags = new int[generators.size() * 2];
        int index = 0;
        for (var apu : generators.values()) {
            flags[index++] = NativeVehiclePropulsion.gaugePosition(apu.original.pos);
            flags[index++] = apu.appearance();
        }
        return flags;
    }

    boolean configureApu(BlockPos local, NativeApuState.Settings settings, HolderLookup.Provider registries) {
        var apu = generators.get(local);
        if (apu == null) return false;
        var prior = apu.state.settings();
        apu.state.configure(settings);
        var candidate = apu.original.tile();
        apu.state.write(candidate, registries);
        if (candidate.sizeInBytes() > apu.original.tile().sizeInBytes() + APU_DYNAMIC_BYTES) {
            apu.state.configure(prior);
            return false;
        }
        apu.changed();
        changed = true;
        return true;
    }

    void closeOutputs() {
        for (var apu : generators.values()) apu.close();
    }

    static double fluidMass(NativeTransferSnapshot snapshot, HolderLookup.Provider registries) {
        long amount = 0;
        for (var cell : snapshot.cells()) {
            var block = cell.state.getBlock();
            if (block instanceof NativeApuBlock) {
                amount += NativeApuState.read(cell.tile(), registries).fuel();
            } else if (block instanceof NativeBufferBlock buffer && !buffer.battery) {
                amount += fluidContents(cell.tile(), "NativeTankFluid", NativeHexTankEntity.CAPACITY, registries).getAmount();
            } else if (NativeVehicleMekanismTank.supports(cell.state)) {
                amount += NativeVehicleMekanismTank.contents(cell.tile(), registries).getAmount();
            } else if (block instanceof NativePortBlock port && port.kind == NativePortKind.FLUID) {
                amount += fluidContents(cell.tile(), "PortFluid", NativeFluidPortEntity.CAPACITY, registries).getAmount();
            }
        }
        return amount / 1000D;
    }

    void tick(NativeGroundVehicle craft) {
        if (!(craft.level() instanceof ServerLevel level) || tick == level.getGameTime()) return;
        tick = level.getGameTime();
        for (var apu : generators.values()) {
            var signal = apu.state.settings().activation();
            int levelAt = signal.isEmpty() ? localLevel(apu.original.pos) : channelLevel(craft, apu.original.pos, signal);
            changed |= apu.generate(tick, levelAt > 0);
        }
        for (var observer : observers) observer.sample(craft, this);
        arms.tick(craft, this);
        int armCount = armLinks.size(), armWork = Math.min(ROUTES_PER_TICK, armCount);
        for (int i = 0; i < armWork; i++) {
            relay(craft, armLinks.get((nextArm + i) % armCount), level.registryAccess());
        }
        if (armCount != 0) nextArm = (nextArm + (armWork == armCount ? 1 : armWork)) % armCount;
        int size = routes.size(), work = Math.min(ROUTES_PER_TICK, size);
        for (int i = 0; i < work; i++) {
            var route = routes.get((next + i) % size);
            // Preserve the exact terrain before image until the carried owner starts ticking.
            if (route.pipe && route.target.apu != null && !route.target.apu.inlet()) {
                route.target.apu.setInlet(true);
                changed = true;
            }
            transfer(craft, route.source, route.target, level.registryAccess(), route.limit);
        }
        if (size != 0) next = (next + (work == size ? 1 : work)) % size;

        supplyObservers();
        rechargeBatteries();
        for (var apu : generators.values()) apu.publish(craft);
    }

    private void supplyObservers() {
        if (generators.isEmpty() && batteries.isEmpty()) return;
        for (var observer : observers) {
            if (!observer.requested) continue;
            int wanted = observer.power.receive(tick, ObserverPower.RF_PER_TICK, true);
            for (var apu : generators.values()) {
                if (wanted == 0) break;
                int used = apu.supply(tick, wanted, false);
                observer.power.receive(tick, used, false);
                wanted -= used;
                changed |= used > 0;
            }
            for (var rack : batteries.values()) {
                if (wanted == 0) break;
                int used = rack.transfer(wanted, false);
                observer.power.receive(tick, used, false);
                wanted -= used;
                changed |= used > 0;
            }
        }
    }

    private void rechargeBatteries() {
        if (batteries.isEmpty()) return;
        for (var apu : generators.values()) {
            if (!apu.state.running()) continue;
            for (var rack : batteries.values()) {
                int available = apu.supply(tick, ApuRules.OUTPUT_RF_PER_TICK, true);
                if (available == 0) break;
                int transferred = rack.transfer(available, true);
                apu.supply(tick, transferred, false);
                changed |= transferred > 0;
            }
        }
    }

    boolean armsReadyToPark() { return arms.readyToPark(); }
    java.util.Set<BlockPos> armPayloadRoots() { return arms.payloadRoots(); }
    NativeGearEntity armAt(BlockPos root) { return arms.gearAt(root); }
    int armRevision() { return arms.revision(); }
    CompoundTag armPoses() { return arms.poses(); }
    List<net.minecraft.world.phys.AABB> armCollision() { return arms.collision(); }
    Map<BlockPos, List<net.minecraft.world.phys.AABB>> armCollisionByRoot() { return arms.collisionByRoot(); }

    private void relay(NativeGroundVehicle craft, ArmLink link, HolderLookup.Provider registries) {
        var gear = link.arm.gear;
        var contact = NativeGearResourceTransfer.carriedEndpoint(gear, link.mounting);
        if (contact == null) return;
        var far = mounted.get(contact.cell());
        if (far == null) return;
        var kind = switch (gear.settings().resourceTransfer()) {
            case POWER -> NativePortKind.POWER;
            case FLUID -> NativePortKind.FLUID;
            case ITEM -> NativePortKind.MATTER;
            case DISABLED -> null;
        };
        boolean inward = gear.settings().resourceOut();
        var sources = inward ? far : link.base;
        var receivers = inward ? link.base : far;
        var from = inward ? contact.face() : gear.mount();
        var to = inward ? gear.mount() : contact.face();
        for (var source : sources) {
            if (source.kind != kind || !source.emits(from)) continue;
            for (var target : receivers) {
                if (source.cell.pos.equals(target.cell.pos) || target.kind != kind || !target.accepts(to)) continue;
                if (mayRoute(source, target)) {
                    transfer(craft, source, target, registries);
                }
            }
        }
    }

    private static boolean pulls(Endpoint endpoint) {
        return endpoint.config != null && endpoint.config.settings().pullInputs;
    }

    private static boolean mayRoute(Endpoint source, Endpoint target) {
        return source.config != null || source.rftools || source.cube != null && source.cube.ejecting() || pulls(target)
                || target.apu != null;
    }

    private void transfer(NativeGroundVehicle craft, Endpoint source, Endpoint target, HolderLookup.Provider registries) {
        transfer(craft, source, target, registries, Integer.MAX_VALUE);
    }

    private void transfer(NativeGroundVehicle craft, Endpoint source, Endpoint target, HolderLookup.Provider registries, int limit) {
        prepare(craft, source);
        prepare(craft, target);
        if (!source.active || !target.active || source.remaining == 0) return;
        if (source.cube != null && !pulls(target) && !source.cube.automatic(localLevel(source.cell.pos))) return;
        switch (source.kind) {
            case POWER -> power(source, target);
            case FLUID -> source.remaining -= fluid(source, target, registries, limit);
            case MATTER -> source.remaining -= items(source, target, registries);
        }
    }

    private void prepare(NativeGroundVehicle craft, Endpoint endpoint) {
        if (endpoint.budgetTick == tick) return;
        endpoint.budgetTick = tick;
        endpoint.remaining = endpoint.limit;
        if (endpoint.rftools) endpoint.inputRemaining = endpoint.limit;
        if (endpoint.cube != null) endpoint.joulesRemaining = endpoint.cube.output();
        endpoint.active = endpoint.config == null || activated(craft, endpoint);
    }

    private boolean activated(NativeGroundVehicle craft, Endpoint endpoint) {
        var config = endpoint.config;
        if (config.redstoneMode() == 0) return true;
        int signal = config.channels().isEmpty() ? localLevel(endpoint.cell.pos) : channelLevel(craft, endpoint.cell.pos, config.channels());
        return (signal > 0) == (config.redstoneMode() == 1);
    }

    int localLevel(BlockPos receiver) {
        int level = 0;
        for (var side : Direction.values()) {
            var adjacent = receiver.relative(side);
            var neighbor = states.get(adjacent);
            if (neighbor != null && neighbor.state.is(Blocks.REDSTONE_BLOCK)) return 15;
            var output = outputPositions.get(adjacent);
            if (output != null) level = Math.max(level, output.level());
            level = Math.max(level, controls.localOutput(adjacent));
        }
        return level;
    }

    boolean hasLocalOutputs() { return !outputPositions.isEmpty() || controls.hasLocalOutput(); }

    int channelLevel(NativeGroundVehicle craft, BlockPos receiver, ChannelList selected) {
        if (selected.isEmpty()) return 0;
        var world = (ServerLevel)craft.level();
        var physical = BlockPos.containing(NativeVehicleObservers.worldPoint(craft, receiver));
        int signal = controls.channelOutput(receiver, selected);
        if (signal == 15) return signal;
        for (int i = 0; i < selected.size(); i++) {
            int channel = selected.get(i);
            signal = Math.max(signal, NativeRedstoneChannels.level(world, physical, channel));
            if (signal == 15) break;
            var outputs = outputChannels.get(channel);
            if (outputs != null) for (var output : outputs) {
                var at = output.source.cell.pos;
                if (ChannelSpatialPolicy.finiteContains(at.getX(), at.getY(), at.getZ(),
                    receiver.getX(), receiver.getY(), receiver.getZ(), output.range)) signal = Math.max(signal, output.level());
            }
            if (signal == 15) break;
        }
        return signal;
    }

    void expireCouplerOverride(BlockPos position) {
        var cell = states.get(position);
        var settings = cell.tile();
        com.vandorlabs.neoforge.coupler.NativeCouplerEntity.expireManualState(settings);
        updates.put(position, new NativeRawCell(position, cell.state, settings, NativeVehicleStructure.LIMITS.tileBytes()));
        changed = true;
    }

    NativeTransferSnapshot snapshot(NativeTransferSnapshot withPropulsion, HolderLookup.Provider registries) {
        if (updates.isEmpty() && arms.revision() == 0 && generators.isEmpty() && batteries.isEmpty()) return withPropulsion;
        if (!changed && savedInput == withPropulsion && savedArmRevision == arms.revision()) return saved;
        var cells = new ArrayList<NativeRawCell>(withPropulsion.cells().size());
        for (var cell : withPropulsion.cells()) {
            var apu = generators.get(cell.pos);
            var rack = batteries.get(cell.pos);
            if (apu != null) cells.add(apu.saved(registries));
            else if (rack != null) cells.add(rack.saved(registries));
            else cells.add(arms.updated(updates.getOrDefault(cell.pos, cell), registries));
        }
        savedArmRevision = arms.revision();
        saved = new NativeTransferSnapshot(cells, NativeVehicleStructure.LIMITS);
        savedInput = withPropulsion;
        changed = false;
        return saved;
    }

    private void power(Endpoint from, Endpoint to) {
        boolean foreignSource = from.cube != null, foreignTarget = to.cube != null;
        var quantum = foreignSource == foreignTarget ? NativeVehicleMekanismCube.Quantum.ONE : forgeQuantum();
        if (quantum == null) return;
        long debitUnit = foreignSource ? quantum.joules() : quantum.forge();
        long creditUnit = foreignTarget ? quantum.joules() : quantum.forge();
        long budget = foreignSource ? from.joulesRemaining : from.remaining;
        long portions = Math.min(from.energy, budget) / debitUnit;
        if (to.observer != null) {
            if (!to.observer.requested) return;
            int wanted = to.observer.power.receive(tick, com.vandorlabs.navigation.ObserverPower.RF_PER_TICK, true);
            portions = Math.min(portions, wanted / creditUnit);
        } else {
            long capacity = foreignTarget ? to.cube.capacity() : to.capacity;
            long room = capacity - to.energy;
            if (to.rftools) room = Math.min(room, to.inputRemaining);
            portions = Math.min(portions, room / creditUnit);
        }
        if (portions == 0) return;
        long debit = portions * debitUnit, credit = portions * creditUnit;
        var first = energyTag(from, from.energy - debit);
        if (to.observer == null) {
            var second = energyTag(to, to.energy + credit);
            if (!checkBytes(from, first, to, second)) return;
            to.energy += credit;
            if (to.rftools) to.inputRemaining -= Math.toIntExact(credit);
            store(to, second);
        } else {
            to.observer.power.receive(tick, Math.toIntExact(credit), false);
        }
        from.energy -= debit;
        if (foreignSource) from.joulesRemaining -= debit;
        else from.remaining -= Math.toIntExact(debit);
        store(from, first);
    }

    private NativeVehicleMekanismCube.Quantum forgeQuantum() {
        if (conversionTick != tick) {
            conversionTick = tick;
            forgeQuantum = NativeVehicleMekanismCube.forgeQuantum();
        }
        return forgeQuantum;
    }

    private static CompoundTag energyTag(Endpoint endpoint, long energy) {
        var tag = endpoint.cell.tile();
        if (endpoint.rftools) NativeVehicleRftoolsCell.write(tag, Math.toIntExact(energy));
        else if (endpoint.cube == null) tag.putInt(endpoint.key, Math.toIntExact(energy));
        else NativeVehicleMekanismCube.write(tag, energy);
        return tag;
    }

    private int fluid(Endpoint from, Endpoint to, HolderLookup.Provider registries, int limit) {
        var current = from.fluid;
        if (current.isEmpty()) return 0;
        int offered = Math.min(limit, Math.min(from.remaining, current.getAmount()));
        int amount;
        if (to.apu != null) {
            amount = to.apu.state.fill(current.copyWithAmount(offered), true);
        } else if (to.fuel != null) {
            amount = to.inlet.fill(current.copyWithAmount(offered), IFluidHandler.FluidAction.SIMULATE);
        } else {
            if (!to.fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(current, to.fluid)) return 0;
            amount = Math.min(offered, to.capacity - to.fluid.getAmount());
        }
        if (amount <= 0) return 0;
        var left = current.copyWithAmount(current.getAmount() - amount);
        var oldTarget = to.apu != null ? to.apu.state.fuel() : to.fuel == null ? to.fluid.getAmount() : to.fuel.amount();
        var filled = current.copyWithAmount(oldTarget + amount);
        var first = fluidTag(from.cell, from.key, left, registries);
        var second = fluidTag(to.apu == null ? to.cell : to.apu.saved(registries), to.key, filled, registries);
        if (to.apu != null) {
            if (second.sizeInBytes() > to.originalBytes + APU_DYNAMIC_BYTES
                    || first.sizeInBytes() > NativeVehicleStructure.LIMITS.tileBytes()
                    || extraBytes + growthDelta(from, first) > availableBytes) return 0;
            if (to.apu.state.fill(current.copyWithAmount(amount), false) != amount)
                throw new IllegalStateException("Carried APU inlet changed during local transfer");
            to.apu.changed();
            fluidMassMb -= amount;
        } else if (!checkBytes(from, first, to, second)) {
            return 0;
        } else if (to.fuel != null) {
            if (to.inlet.fill(current.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE) != amount) {
                throw new IllegalStateException("Carried Maxwell inlet changed during local transfer");
            }
            propulsion.fuelChanged();
            fluidMassMb -= amount;
            recordGrowth(to, second);
        } else {
            to.fluid = filled;
            store(to, second);
        }
        from.fluid = left;
        store(from, first);
        return amount;
    }

    private int items(Endpoint from, Endpoint to, HolderLookup.Provider registries) {
        var source = from.inventory;
        var target = to.inventory;
        for (int n = 0; n < source.size(); n++) {
            int slot = (from.itemCursor + n) % source.size();
            var stack = source.get(slot);
            if (stack.isEmpty()) continue;
            int remaining = Math.min(stack.getCount(), from.remaining);
            var nextTarget = NonNullList.withSize(target.size(), ItemStack.EMPTY);
            for (int i = 0; i < target.size(); i++) nextTarget.set(i, target.get(i));
            for (int i = 0; i < target.size() && remaining > 0; i++) {
                var old = target.get(i);
                if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, stack)) continue;
                int take = Math.min(remaining, Math.min(64, stack.getMaxStackSize()) - old.getCount());
                if (take <= 0) continue;
                nextTarget.set(i, stack.copyWithCount(old.getCount() + take));
                remaining -= take;
            }
            int moved = Math.min(stack.getCount(), from.remaining) - remaining;
            if (moved == 0) continue;
            var nextSource = NonNullList.withSize(source.size(), ItemStack.EMPTY);
            for (int i = 0; i < source.size(); i++) nextSource.set(i, source.get(i));
            nextSource.set(slot, stack.copyWithCount(stack.getCount() - moved));
            CompoundTag first, second;
            try {
                first = itemTag(from, nextSource, registries);
                second = itemTag(to, nextTarget, registries);
            } catch (IllegalArgumentException unsupported) {
                continue;
            }
            if (!checkBytes(from, first, to, second)) continue;
            from.inventory = nextSource;
            to.inventory = nextTarget;
            from.itemCursor = (slot + 1) % source.size();
            store(from, first);
            store(to, second);
            return moved;
        }
        return 0;
    }

    private boolean checkBytes(Endpoint a, CompoundTag first, Endpoint b, CompoundTag second) {
        int max = NativeVehicleStructure.LIMITS.tileBytes();
        return first.sizeInBytes() <= max && second.sizeInBytes() <= max - (b.fuel == null ? 0 : MAXWELL_DYNAMIC_BYTES)
            && extraBytes + growthDelta(a, first) + growthDelta(b, second) <= availableBytes;
    }

    private int growthDelta(Endpoint endpoint, CompoundTag next) {
        return Math.max(0, next.sizeInBytes() - endpoint.originalBytes) - growth.getOrDefault(endpoint.cell.pos, 0);
    }

    private void recordGrowth(Endpoint endpoint, CompoundTag tag) {
        extraBytes += growthDelta(endpoint, tag);
        growth.put(endpoint.cell.pos, Math.max(0, tag.sizeInBytes() - endpoint.originalBytes));
    }

    private void store(Endpoint endpoint, CompoundTag tag) {
        recordGrowth(endpoint, tag);
        var cell = endpoint.cell;
        updates.put(cell.pos, new NativeRawCell(cell.pos, cell.state, tag, NativeVehicleStructure.LIMITS.tileBytes()));
        changed = true;
    }

    private static FluidStack fluidContents(CompoundTag raw, String key, int capacity, HolderLookup.Provider registries) {
        if (!raw.contains(key)) return FluidStack.EMPTY;
        var fluid = FluidStack.parse(registries, raw.get(key))
            .orElseThrow(() -> new IllegalArgumentException("Invalid carried tank contents"));
        if (fluid.isEmpty() || fluid.getAmount() > capacity || !fluid.save(registries).equals(raw.get(key))) {
            throw new IllegalArgumentException("Invalid carried tank identity or amount");
        }
        return fluid;
    }

    private static CompoundTag fluidTag(NativeRawCell cell, String key, FluidStack contents, HolderLookup.Provider registries) {
        var tag = cell.tile();
        if (NativeVehicleMekanismTank.TANKS.equals(key)) NativeVehicleMekanismTank.write(tag, contents, registries);
        else if (contents.isEmpty()) tag.remove(key);
        else tag.put(key, contents.save(registries));
        return tag;
    }

    private static CompoundTag itemTag(Endpoint endpoint, NonNullList<ItemStack> items, HolderLookup.Provider registries) {
        var tag = endpoint.cell.tile();
        if (endpoint.config != null) {
            var rows = new ListTag();
            for (int i = 0; i < items.size(); i++) if (!items.get(i).isEmpty()) {
                var entry = new CompoundTag();
                entry.putInt("Slot", i);
                entry.put("Item", items.get(i).save(registries));
                rows.add(entry);
            }
            tag.put("PortItems", rows);
            Endpoint.readMatter(tag, NonNullList.withSize(items.size(), ItemStack.EMPTY), registries);
        } else if (endpoint.cell.state.getBlock() instanceof NativeStorageBlock) {
            NativeStorageInventory.write(tag, items, registries);
            NativeStorageInventory.read(tag, registries, NativeStorageInventory.empty());
        } else {
            ContainerHelper.saveAllItems(tag, items, registries);
        }
        return tag;
    }

    private record Route(Endpoint source, Endpoint target, int limit, boolean pipe) {}
    private record ArmLink(NativeVehicleArms.Arm arm, BlockPos mounting, List<Endpoint> base) {}

    private record BufferSignal(Endpoint source, ChannelList channels, int range, boolean local) {
        static BufferSignal read(Endpoint source, NativeBufferBlock buffer) {
            var main = source.cell.tile().getCompound("ForgeData").getCompound(TransmissionSettings.SETTINGS).getCompound("main");
            var channels = TransmissionSettings.readChannels(main.contains("Channels", Tag.TAG_INT_ARRAY),
                main.getIntArray("Channels"), ChannelList.EMPTY);
            int range = TransmissionSettings.readRange(main.contains("Range", Tag.TAG_INT), main.getInt("Range"), true);
            boolean local = TransmissionSettings.readLocal(main.contains("Local", Tag.TAG_BYTE), main.getBoolean("Local"), !buffer.battery);
            return new BufferSignal(source, channels, range, local);
        }

        int level() {
            int amount = source.kind == NativePortKind.POWER ? Math.toIntExact(source.energy) : source.fluid.getAmount();
            return NativeBufferOutput.level(amount, source.capacity);
        }
    }

    private static final class Endpoint {
        final NativeRawCell cell;
        final NativePortKind kind;
        final NativePortData.Configuration config;
        final String key;
        final int capacity, limit, originalBytes;
        Direction.Axis axis;
        Direction inletSide;
        NativeMaxwellTank fuel;
        NativeVehicleApu apu;
        NativeVehicleObservers.Receiver observer;
        IFluidHandler inlet;
        int remaining, inputRemaining, itemCursor;
        long energy, joulesRemaining;
        NativeVehicleMekanismCube.Description cube;
        long budgetTick = Long.MIN_VALUE;
        boolean active = true, rftools;
        FluidStack fluid = FluidStack.EMPTY;
        NonNullList<ItemStack> inventory;

        Endpoint(NativeRawCell cell, NativePortKind kind, NativePortData.Configuration config, String key, int capacity) {
            this(cell, kind, config, key, capacity, Integer.MAX_VALUE);
        }

        Endpoint(NativeRawCell cell, NativePortKind kind, NativePortData.Configuration config, String key, int capacity, int rate) {
            this.cell = cell;
            this.kind = kind;
            this.config = config;
            this.key = key;
            this.capacity = capacity;
            var raw = cell.tile();
            originalBytes = raw.sizeInBytes();
            long requested = config == null ? 0 : config.settings().throughput;
            int legacy = raw.getInt("BatteryLegacyRate");
            limit = Math.min(rate, Math.min(legacy == 0 ? Integer.MAX_VALUE : legacy,
                (int)Math.min(Integer.MAX_VALUE, requested == 0 ? Integer.MAX_VALUE : requested)));
            remaining = limit;
        }

        Endpoint(NativeRawCell cell, Direction inletSide, NativeMaxwellTank tank) {
            this(cell, NativePortKind.FLUID, null, NativeMaxwellTank.FUEL_TAG, tank.capacity());
            this.inletSide = inletSide;
            fuel = tank;
            inlet = tank.inlet(() -> true, () -> {});
        }

        Endpoint(NativeVehicleApu apu, Direction inletSide) {
            this(apu.original, NativePortKind.FLUID, null, NativeApuState.FUEL, ApuRules.TANK_MB);
            this.inletSide = inletSide;
            this.apu = apu;
        }

        Endpoint(NativeRawCell cell, NativeVehicleObservers.Receiver observer) {
            this(cell, NativePortKind.POWER, null, "", com.vandorlabs.navigation.ObserverPower.RF_PER_TICK);
            this.inletSide = Direction.DOWN;
            this.observer = observer;
        }

        boolean emits(Direction face) {
            if (inletSide != null) return false;
            if (cube != null) return cube.emits(face);
            if (rftools) return NativeVehicleRftoolsCell.mode(cell.state, face).equals("output");
            return config == null ? axis == null || axis == face.getAxis() : config.settings().face(face.get3DDataValue()) == Face.OUTPUT;
        }

        boolean accepts(Direction face) {
            if (inletSide != null) return inletSide == face;
            if (cube != null) return cube.accepts(face);
            if (rftools) return NativeVehicleRftoolsCell.mode(cell.state, face).equals("input");
            return config == null ? axis == null || axis == face.getAxis() : config.settings().face(face.get3DDataValue()) == Face.INPUT;
        }

        static Endpoint owned(NativeRawCell cell, Level world) {
            var registries = world.registryAccess();
            var block = cell.state.getBlock();
            var raw = cell.tile();
            Endpoint result;
            if (NativeVehicleRftoolsCell.supports(cell.state)) {
                var storage = NativeVehicleRftoolsCell.storage(cell);
                result = new Endpoint(cell, NativePortKind.POWER, null, "", storage.capacity(), storage.rate());
                result.rftools = true;
                result.energy = storage.energy();
                return result;
            }
            if (NativeVehicleMekanismCube.supports(cell.state)) {
                result = new Endpoint(cell, NativePortKind.POWER, null, "", 0);
                result.cube = NativeVehicleMekanismCube.read(cell, registries);
                result.energy = result.cube.joules();
                return result;
            }
            if (NativeVehicleMekanismTank.supports(cell.state)) {
                result = new Endpoint(cell, NativePortKind.FLUID, null, NativeVehicleMekanismTank.TANKS,
                    NativeVehicleMekanismTank.capacity(cell, world));
                result.fluid = NativeVehicleMekanismTank.contents(raw, registries);
                if (result.fluid.getAmount() > result.capacity) throw new IllegalArgumentException("Mekanism tank exceeds its tier capacity");
                return result;
            }
            if (block instanceof NativeBufferBlock buffer) {
                result = buffer.battery
                    ? new Endpoint(cell, NativePortKind.POWER, NativePortData.read(raw), "Energy", NativeBatteryEntity.CAPACITY)
                    : new Endpoint(cell, NativePortKind.FLUID, null, "NativeTankFluid", NativeHexTankEntity.CAPACITY);
                if (!buffer.battery) result.axis = cell.state.getValue(NativeBufferBlock.FACING).getAxis();
            } else if (block instanceof NativePortBlock port) {
                var config = NativePortData.read(raw);
                result = switch (port.kind) {
                    case POWER -> new Endpoint(cell, port.kind, config, "PortEnergy", NativePowerPortEntity.CAPACITY);
                    case FLUID -> new Endpoint(cell, port.kind, config, "PortFluid", NativeFluidPortEntity.CAPACITY);
                    case MATTER -> new Endpoint(cell, port.kind, config, "PortItems", NativeMatterPortEntity.SLOTS);
                };
            } else if (block instanceof NativeStorageBlock || block instanceof BarrelBlock || block instanceof ChestBlock) {
                if (raw.contains("LootTable")) throw new IllegalArgumentException("Open the loot container before moving it");
                result = new Endpoint(cell, NativePortKind.MATTER, null, "Items", 27);
            } else return null;

            switch (result.kind) {
                case POWER -> {
                    if (raw.contains(result.key) && !raw.contains(result.key, Tag.TAG_INT)) {
                        throw new IllegalArgumentException("Invalid carried energy type");
                    }
                    result.energy = raw.getInt(result.key);
                    if (result.energy < 0 || result.energy > result.capacity) throw new IllegalArgumentException("Invalid carried energy amount");
                }
                case FLUID -> result.fluid = fluidContents(raw, result.key, result.capacity, registries);
                case MATTER -> {
                    result.inventory = NonNullList.withSize(result.capacity, ItemStack.EMPTY);
                    if (block instanceof NativeStorageBlock) result.inventory = NativeStorageInventory.read(raw, registries, result.inventory);
                    else if (result.config != null) readMatter(raw, result.inventory, registries);
                    else ContainerHelper.loadAllItems(raw, result.inventory, registries);
                }
            }
            return result;
        }

        private static void readMatter(CompoundTag raw, NonNullList<ItemStack> items, HolderLookup.Provider registries) {
            if (raw.contains("PortItems") && !raw.contains("PortItems", Tag.TAG_LIST)) throw new IllegalArgumentException("Invalid carried matter inventory");
            var rows = raw.getList("PortItems", Tag.TAG_COMPOUND);
            if (raw.get("PortItems") instanceof ListTag list && rows != list && !list.isEmpty()
                || rows.size() > items.size()) throw new IllegalArgumentException("Invalid carried matter rows");
            var budget = new com.vandorlabs.neoforge.inventory.NativeInventoryItems.Budget();
            for (var item : rows) {
                var row = (CompoundTag)item;
                int slot = row.getInt("Slot");
                if (!row.contains("Slot", Tag.TAG_INT) || !row.contains("Item", Tag.TAG_COMPOUND)
                    || slot < 0 || slot >= items.size() || !items.get(slot).isEmpty()) {
                    throw new IllegalArgumentException("Invalid carried matter slot");
                }
                var stack = com.vandorlabs.neoforge.inventory.NativeInventoryItems.modern(row.getCompound("Item"), registries, budget);
                if (stack.isEmpty() || stack.getCount() > Math.min(64, stack.getMaxStackSize())) {
                    throw new IllegalArgumentException("Invalid carried matter stack");
                }
                items.set(slot, stack);
            }
        }
    }
}
