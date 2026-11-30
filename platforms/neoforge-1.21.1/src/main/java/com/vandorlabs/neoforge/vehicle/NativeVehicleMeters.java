package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.screen.NativeScreenBlock;
import com.vandorlabs.neoforge.screen.NativeScreenCatalog;
import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.screen.NativeScreenSettings;
import com.vandorlabs.neoforge.screen.NativeScreenSplitRows;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeCockpitOptions;
import com.vandorlabs.neoforge.seating.NativeCockpitTouch;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.persistence.SignalControlData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.ChannelSpatialPolicy;
import com.vandorlabs.redstone.TransmissionSettings;
import com.vandorlabs.screen.ScreenControlLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Carried row choices, owned outputs and read-only feedback. The client receives presentation levels only. */
final class NativeVehicleMeters {
    private static final int PULSE_TICKS = 20;
    static final int COCKPIT_VISIBLE = 1 << 28;
    record Click(int surface, int row, int segment) {}
    record CockpitClick(Click click, int instrumentAction, double distance) {
        CockpitClick(Click click,double distance){this(click,-1,distance);}
    }
    private record Receiver(Panel panel, int slot, ChannelList channels, int activation,
                            boolean capturedActive) {}

    private static final class Panel {
        final BlockPos pos;
        final int offset, range;
        final boolean local, splitMain;
        final Surface[] surfaces;
        final NativeVehicleCockpit cockpit;
        final ChannelList defaultTargets;

        Panel(BlockPos pos, int offset, int range, boolean local, NativeVehicleCockpit cockpit, boolean splitMain, int slots,
                ChannelList defaultTargets) {
            this.pos = pos;
            this.offset = offset;
            this.range = range;
            this.local = local;
            this.cockpit = cockpit;
            this.splitMain = splitMain;
            this.defaultTargets = defaultTargets;
            surfaces = new Surface[slots];
        }

        ChannelList targets(NativeScreenControls.Row row) {
            return row.channels().isEmpty()?defaultTargets:row.channels();
        }
    }

    private static final class Surface {
        final String title;
        final ScreenControlLayout.Projection geometry;
        final List<Control> controls = new ArrayList<>();

        Surface(String title, ScreenControlLayout.Projection geometry) {
            this.title = title;
            this.geometry = geometry;
        }

        NativeScreenControls saved() {
            return new NativeScreenControls(true, title, controls.stream().map(control -> control.row).toList());
        }
    }

    private static final class Control {
        final Panel panel;
        final int surface, index;
        NativeScreenControls.Row row;

        Control(Panel panel, int surface, int index, NativeScreenControls.Row row) {
            this.panel = panel;
            this.surface = surface;
            this.index = index;
            this.row = row;
        }

        int output(int channel) {
            return row.pulse() ? row.pulseUntil() > 0 ? 15 : 0 : row.latchedLevel(channel);
        }
    }

    private final Map<BlockPos, Panel> panels = new LinkedHashMap<>();
    private final List<Control> inputs = new ArrayList<>();
    private final List<Receiver> receivers = new ArrayList<>();
    private final Map<Integer, Map<Control, Integer>> channels = new HashMap<>();
    private final Map<BlockPos, Integer> locals = new HashMap<>();
    private final TreeMap<Long, Set<Control>> pulses = new TreeMap<>();
    private final Set<BlockPos> changedPanels = new HashSet<>();
    private NativeTransferSnapshot savedInput, savedSnapshot;
    private int[] levels = new int[0];
    private int cursor, reservedBytes, slotCount;
    private boolean changed, presentationDirty;

    static NativeVehicleMeters server(NativeTransferSnapshot snapshot, long now) {
        var meters = new NativeVehicleMeters();
        for (var cell : snapshot.cells()) {
            if (NativeVehicleStatus.supports(cell.state)) meters.add(cell.pos, cell.state, cell.tile(), true);
            else if (NativeCarriedSeat.cockpit(cell.state)) meters.addCockpit(cell.pos, cell.state, cell.tile(), true);
        }
        meters.initializeLevels();
        for (var panel : meters.panels.values()) for (var surface : panel.surfaces) {
            if (surface == null) continue;
            for (var control : surface.controls) {
                var row = control.row;
                if (row.status()) {
                    meters.inputs.add(control);
                    continue;
                }
                if (row.pulseUntil() > 0) {
                    meters.schedule(control);
                    // Preserve the exact receipt before publication. The first live tick clears expired rows.
                    if (row.pulseUntil() <= now) continue;
                }
                meters.publish(control);
            }
        }
        return meters;
    }

    static NativeVehicleMeters client(NativeVehicleVisual visual) {
        var meters = new NativeVehicleMeters();
        for (var cell : visual.cells()) {
            if (NativeVehicleStatus.supports(cell.state())) meters.add(cell.pos(), cell.state(), cell.appearance(), false);
            else if (NativeCarriedSeat.cockpit(cell.state())) meters.addCockpit(cell.pos(), cell.state(), cell.appearance(), false);
        }
        meters.initializeLevels();
        return meters;
    }

    private void initializeLevels() {
        levels = new int[slotCount];
        for (var receiver : receivers) {
            if (receiver.capturedActive) levels[receiver.panel.offset + receiver.slot] = COCKPIT_VISIBLE;
        }
        for (var panel : panels.values()) if (panel.cockpit != null) {
            for (int slot = NativeVehicleCockpit.FIRST_THROTTLE; slot < panel.surfaces.length; slot++)
                levels[panel.offset + slot] = panel.surfaces[slot].controls.getFirst().row.level();
        }
    }

    private void add(BlockPos pos, BlockState state, CompoundTag tag, boolean server) {
        if (tag == null) return;
        boolean hasControls = false;
        for (int slot = 0; slot < NativeScreenSplitRows.SLOTS; slot++) {
            if (tag.getCompound(NativeScreenSplitRows.key(slot)).getBoolean("Enabled")) {
                hasControls = true;
                break;
            }
        }
        if (!hasControls) return;
        var block = (NativeScreenBlock)state.getBlock();
        var family = block.family();
        var settings = NativeScreenSettings.read(tag, NativeScreenCatalog.INSTANCE);
        var shape = block.screenState(state);
        var arm = block instanceof com.vandorlabs.neoforge.screen.NativeDisplayArmBlock
                ? com.vandorlabs.neoforge.screen.NativeDisplayArmData.read(tag).geometry(state) : null;
        var scalar = settings.scalar();
        var transmission = tag.getCompound("ForgeData").getCompound(TransmissionSettings.SETTINGS).getCompound("main");
        int range = TransmissionSettings.readRange(transmission.contains("Range", Tag.TAG_INT), transmission.getInt("Range"), true);
        var frames = NativeVehicleStatus.frames(tag);
        boolean armHalf = arm != null && arm.settings.half;
        boolean supportsSplit = NativeScreenSplitRows.supports(family, armHalf);
        var panel = new Panel(pos, slotCount, range, transmission.getBoolean("Local"), null,
                NativeVehicleStatus.splitPanel(family, frames, armHalf),
                supportsSplit && NativeScreenSplitRows.hasRows(frames) ? NativeScreenSplitRows.SLOTS : 2, ChannelList.EMPTY);
        CompoundTag largest = server ? tag.copy() : null;
        for (int slot = 0; slot < panel.surfaces.length; slot++) {
            boolean half = NativeScreenSplitRows.half(slot);
            if ((!half && !family.supportsSlot(slot)) || !NativeScreenSplitRows.publishes(frames, supportsSplit, slot)) continue;
            int capacity = half ? NativeScreenControls.HALF_ROWS : family.standaloneControlRows(slot);
            var rows = NativeScreenControls.read(tag.getCompound(NativeScreenSplitRows.key(slot)), capacity);
            if (!rows.enabled() || rows.rows().isEmpty()) continue;
            int geometrySlot = half ? 0 : slot;
            var projection = arm == null ? ScreenControlLayout.of(family, shape, geometrySlot, scalar.smallInput, scalar.wallPosition,
                    settings.ceilingMounted(), settings.ceilingPosition(), false, settings.shallowDiagonal()) : ScreenControlLayout.forArm(arm, geometrySlot);
            if (projection == null) continue;
            if (half) projection = NativeScreenSplitRows.projection(projection, frames, slot);
            var surface = new Surface(rows.title(), projection);
            for (var row : rows.rows()) surface.controls.add(new Control(panel, slot, surface.controls.size(), row));
            panel.surfaces[slot] = surface;
            if (largest != null) {
                var expanded = largest.getCompound(NativeScreenSplitRows.key(slot));
                var full = rows.rows().stream().map(row -> !row.status() && !row.pulse() ? latchRow(row, row.channels(), 15) : row).toList();
                new NativeScreenControls(true, rows.title(), full).write(expanded);
                largest.put(NativeScreenSplitRows.key(slot), expanded);
            }
        }
        if (java.util.Arrays.stream(panel.surfaces).allMatch(java.util.Objects::isNull)) return;
        register(panel, tag, largest);
    }

    private void addCockpit(BlockPos pos, BlockState state, CompoundTag tag, boolean server) {
        var cockpit = new NativeVehicleCockpit(state, tag);
        var panel = new Panel(pos,slotCount,NativeCockpitOptions.transmissionRange(tag),NativeCockpitOptions.transmissionLocal(tag),
            cockpit,false,NativeVehicleCockpit.FIRST_THROTTLE+cockpit.throttleCount,NativeCockpitOptions.transmissionDefaults(tag));
        var largest = server ? tag.copy() : null;
        for (int slot = 0; slot < panel.surfaces.length; slot++) {
            if (NativeVehicleCockpit.throttle(slot)) {
                var row = NativeVehicleCockpit.readThrottle(tag, slot);
                var surface = new Surface("", null);
                surface.controls.add(new Control(panel, slot, 0, row));
                panel.surfaces[slot] = surface;
                if (largest != null) NativeVehicleCockpit.writeThrottle(largest, slot, latchRow(row,panel.targets(row),15));
                continue;
            }
            if (!NativeCockpitTouch.present(cockpit.splits,slot)) continue;
            var config = NativeCockpitTouch.cockpitSurfaceData(tag, slot);
            int activation = config.getInt("Activation");
            var selected = ChannelList.of(config.getIntArray("Channels"));
            var rows = NativeVehicleCockpit.controls(tag, slot);
            receivers.add(new Receiver(panel, slot, selected, activation,
                    config.isEmpty() || config.getBoolean("Active")));
            if (rows == null) continue;
            var surface = new Surface(rows.title(), null);
            for (var row : rows.rows()) surface.controls.add(new Control(panel, slot, surface.controls.size(), row));
            panel.surfaces[slot] = surface;
            if (largest != null) {
                String key = NativeCockpitTouch.cockpitRowKey(slot);
                var expanded = largest.getCompound(key);
                var full = rows.rows().stream().map(row -> !row.status() && !row.pulse() ? latchRow(row,panel.targets(row),15) : row).toList();
                preserveDormantCockpitRows(slot, expanded, new NativeScreenControls(true, rows.title(), full)).write(expanded);
                largest.put(key, expanded);
            }
        }
        register(panel, tag, largest);
    }

    private static NativeScreenControls preserveDormantCockpitRows(int slot, CompoundTag raw, NativeScreenControls next) {
        var prior=NativeScreenControls.read(raw,NativeCockpitTouch.cockpitRowCapacity(slot)).rows();
        if(prior.size()<=next.rows().size())return next;
        var merged=new ArrayList<>(next.rows());
        merged.addAll(prior.subList(merged.size(),prior.size()));
        return new NativeScreenControls(next.enabled(),next.title(),merged);
    }

    private void register(Panel panel, CompoundTag tag, CompoundTag largest) {
        panels.put(panel.pos, panel);
        slotCount += panel.surfaces.length;
        if (largest != null) {
            if (largest.sizeInBytes() > NativeVehicleStructure.LIMITS.tileBytes()) {
                throw new IllegalArgumentException("Vehicle display has no room for its saved control state");
            }
            reservedBytes += Math.max(0, largest.sizeInBytes() - tag.sizeInBytes());
        }
    }

    int reservedBytes() { return reservedBytes; }

    Click hit(BlockPos at, Vec3 start, Vec3 end) {
        var panel = panels.get(at);
        if (panel == null || panel.cockpit != null) return null;
        double x = at.getX() - .5, y = at.getY(), z = at.getZ() - .5;
        for (int slot = 0; slot < panel.surfaces.length; slot++) {
            if (slot == 0 && panel.splitMain) continue;
            var surface = panel.surfaces[slot];
            if (surface == null) continue;
            var sample = surface.geometry.sample(start.x - x, start.y - y, start.z - z, end.x - x, end.y - y, end.z - z);
            int index = sample.row(surface.controls.size());
            if (index < 0) continue;
            var row = surface.controls.get(index).row;
            if (row.status()) return null;
            int segment = row.slider() ? sample.sliderStep() : -1;
            return row.slider() && segment < 0 ? null : new Click(slot, index, segment);
        }
        return null;
    }

    CockpitClick cockpitHit(BlockPos at, Vec3 start, Vec3 end, double obstruction) {
        var panel = panels.get(at);
        if (panel == null || panel.cockpit == null) return null;
        var origin = new Vec3(at.getX() - .5, at.getY(), at.getZ() - .5);
        start = start.subtract(origin);
        end = end.subtract(origin);
        CockpitClick closest = null;
        for (int slot = 0; slot < panel.surfaces.length; slot++) {
            var surface = panel.surfaces[slot];
            CockpitClick picked;
            if (NativeVehicleCockpit.throttle(slot)) {
                var row = surface.controls.getFirst().row;
                picked = panel.cockpit.grip(slot, row, levels[panel.offset + slot] & 15, start, end);
            } else {
                if ((levels[panel.offset + slot] & COCKPIT_VISIBLE) == 0) continue;
                if (surface == null) {
                    picked = panel.cockpit.instrument(slot, start, end);
                } else {
                    picked = panel.cockpit.touch(slot, surface.controls.size(), start, end);
                    if (picked != null) {
                        var row = surface.controls.get(picked.click.row).row;
                        if (row.status() || row.slider() && picked.click.segment < 0) continue;
                    }
                }
            }
            if (picked != null && picked.distance < obstruction) {
                closest = picked;
                obstruction = picked.distance;
            }
        }
        return closest;
    }

    void activate(BlockPos at, Click click, long now) {
        var panel = panels.get(at);
        if (panel == null || click.surface < 0 || click.surface >= panel.surfaces.length) return;
        var surface = panel.surfaces[click.surface];
        if (surface == null || click.row < 0 || click.row >= surface.controls.size()) return;
        var control = surface.controls.get(click.row);
        var row = control.row;
        var targets=panel.targets(row);
        if (row.status() || targets.isEmpty() && panel.cockpit==null) return;
        if (row.pulse()) {
            cancelTimer(control);
            replace(control, pulseRow(row, now + PULSE_TICKS));
            schedule(control);
        } else if (row.slider() && click.segment >= 0) {
            replace(control, latchRow(row,targets,SignalControlData.levelForStep(click.segment,row.min(),row.max())));
        } else if (!row.slider()) {
            boolean on=targets.isEmpty()?row.active():row.latched().containsAll(targets);
            replace(control,latchRow(row,targets,on?0:15));
        }
    }

    private static NativeScreenControls.Row latchRow(NativeScreenControls.Row row,ChannelList targets,int next) {
        var levels = new HashMap<Integer, Integer>();
        for (int i=0;i<targets.size();i++) levels.put(targets.get(i),next);
        return new NativeScreenControls.Row(row.label(), row.channels(), row.slider(), false, row.min(), row.max(),
                row.slider()?next:0,levels,next==0?ChannelList.EMPTY:targets,next!=0,0,false);
    }

    private static NativeScreenControls.Row pulseRow(NativeScreenControls.Row row, long until) {
        return new NativeScreenControls.Row(row.label(), row.channels(), false, true, row.min(), row.max(),
                0, Map.of(), ChannelList.EMPTY, until > 0, until, false);
    }

    private void schedule(Control control) {
        pulses.computeIfAbsent(control.row.pulseUntil(), unused -> new HashSet<>()).add(control);
    }

    private void cancelTimer(Control control) {
        long until = control.row.pulseUntil();
        var bucket = pulses.get(until);
        if (bucket != null && bucket.remove(control) && bucket.isEmpty()) pulses.remove(until);
    }

    void expire(long now) {
        while (!pulses.isEmpty() && pulses.firstKey() <= now) {
            for (var control : pulses.pollFirstEntry().getValue()) replace(control, pulseRow(control.row, 0));
        }
    }

    private void replace(Control control, NativeScreenControls.Row next) {
        if (control.row.equals(next)) return;
        control.row = next;
        changed = true;
        changedPanels.add(control.panel.pos);
        publish(control);
    }

    private void publish(Control control) {
        var row = control.row;
        var targets=control.panel.targets(row);
        int display = 0;
        for (int i = 0; i < targets.size(); i++) {
            int channel = targets.get(i);
            int signal = control.output(channel);
            display = Math.max(display, signal);
            if (signal > 0) channels.computeIfAbsent(channel, unused -> new HashMap<>()).put(control, signal);
            else {
                var owners = channels.get(channel);
                if (owners != null && owners.remove(control) != null && owners.isEmpty()) channels.remove(channel);
            }
        }
        if(control.panel.cockpit!=null&&(targets.isEmpty()||NativeVehicleCockpit.throttle(control.surface)))
            display=row.slider()?row.level():row.pulse()?row.pulseUntil()>0?15:0:row.active()?15:0;
        presentation(control, display);
        if (!control.panel.local) return;
        int output = 0;
        for (var other : control.panel.surfaces) if (other != null) {
            for (var source : other.controls) {
                if (!source.row.status()) output = Math.max(output, (levels[source.panel.offset + source.surface] >>> (4 * source.index)) & 15);
            }
        }
        if (output > 0) locals.put(control.panel.pos, output);
        else locals.remove(control.panel.pos);
    }

    private void presentation(Control control, int signal) {
        int slot = control.panel.offset + control.surface;
        int shift = 4 * control.index;
        int old = levels[slot];
        int next = (old & ~(15 << shift)) | (signal << shift);
        if (old != next) {
            levels[slot] = next;
            presentationDirty = true;
        }
    }

    boolean sample(NativeGroundVehicle craft, NativeVehicleResources resources, boolean readInputs) {
        if (readInputs) {
            for (var receiver : receivers) {
                if (receiver.channels.isEmpty() || receiver.activation == 0) continue;
                int slot = receiver.panel.offset + receiver.slot;
                boolean visible = (resources.channelLevel(craft, receiver.panel.pos, receiver.channels) > 0) == (receiver.activation == 1);
                int next = visible ? levels[slot] | COCKPIT_VISIBLE : levels[slot] & ~COCKPIT_VISIBLE;
                if (next != levels[slot]) {
                    levels[slot] = next;
                    presentationDirty = true;
                }
            }
            int count = Math.min(96, inputs.size());
            for (int i = 0; i < count; i++) {
                var input = inputs.get(cursor++);
                if (cursor == inputs.size()) cursor = 0;
                presentation(input, resources.channelLevel(craft, input.panel.pos, input.panel.targets(input.row)));
            }
        }
        boolean dirty = presentationDirty;
        presentationDirty = false;
        return dirty;
    }

    boolean hasLocalOutput() { return !locals.isEmpty(); }
    int localOutput(BlockPos source) { return locals.getOrDefault(source, 0); }

    int channelOutput(BlockPos receiver, ChannelList selected) {
        int maximum = 0;
        for (int i = 0; i < selected.size(); i++) {
            var owners = channels.get(selected.get(i));
            if (owners == null) continue;
            for (var entry : owners.entrySet()) {
                int strength = entry.getValue();
                if (strength <= maximum) continue;
                var panel = entry.getKey().panel;
                if (ChannelSpatialPolicy.finiteContains(panel.pos.getX(), panel.pos.getY(), panel.pos.getZ(),
                        receiver.getX(), receiver.getY(), receiver.getZ(), panel.range)) maximum = strength;
                if (maximum == 15) return maximum;
            }
        }
        return maximum;
    }

    NativeTransferSnapshot snapshot(NativeTransferSnapshot input) {
        if (changedPanels.isEmpty()) return input;
        if (!changed && input == savedInput) return savedSnapshot;
        var cells = new ArrayList<NativeRawCell>(input.cells().size());
        for (var cell : input.cells()) {
            if (!changedPanels.contains(cell.pos)) {
                cells.add(cell);
                continue;
            }
            var raw = cell.tile();
            var panel = panels.get(cell.pos);
            for (int slot = 0; slot < panel.surfaces.length; slot++) {
                var surface = panel.surfaces[slot];
                if (surface == null) continue;
                if (panel.cockpit != null && NativeVehicleCockpit.throttle(slot)) {
                    NativeVehicleCockpit.writeThrottle(raw, slot, surface.controls.getFirst().row);
                    continue;
                }
                String key = panel.cockpit == null ? NativeScreenSplitRows.key(slot) : NativeCockpitTouch.cockpitRowKey(slot);
                var data = raw.getCompound(key);
                var next=surface.saved();
                if(panel.cockpit!=null)next=preserveDormantCockpitRows(slot,data,next);
                next.write(data);
                raw.put(key, data);
            }
            cells.add(new NativeRawCell(cell.pos, cell.state, raw, NativeVehicleStructure.LIMITS.tileBytes()));
        }
        savedInput = input;
        savedSnapshot = new NativeTransferSnapshot(cells, NativeVehicleStructure.LIMITS);
        changed = false;
        return savedSnapshot;
    }

    CompoundTag publicData() {
        var tag = new CompoundTag();
        tag.putIntArray("Levels", levels.clone());
        return tag;
    }

    void receive(CompoundTag tag) {
        if (tag.get("Levels") instanceof IntArrayTag values && values.size() == levels.length) levels = values.getAsIntArray();
    }

    int surface(BlockPos pos, int slot) {
        var panel = panels.get(pos);
        return panel == null || slot < 0 || slot >= panel.surfaces.length ? 0 : levels[panel.offset + slot];
    }

    static void project(CompoundTag source, CompoundTag target, String name, int capacity) {
        if (!source.contains(name, Tag.TAG_COMPOUND)) return;
        var rows = NativeScreenControls.read(source.getCompound(name), capacity);
        if (!rows.enabled()) return;
        var result = rows.configuration();
        for (var entry : result.getList("Rows", Tag.TAG_COMPOUND)) ((CompoundTag)entry).remove("RedstoneChannels");
        target.put(name, result);
    }
}
