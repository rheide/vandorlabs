package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.apu.NativeApuBlock;
import com.vandorlabs.neoforge.apu.NativeApuState;
import com.vandorlabs.neoforge.redstone.NativeChannelMember;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.TransmissionSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A carried generator owns its changing resource data and two analog transmitters. */
final class NativeVehicleApu {
    final NativeRawCell original;
    final NativeApuState state;
    private NativeRawCell cached;
    private final Output fuel = new Output(true);
    private final Output power = new Output(false);
    private boolean inlet;
    private BlockEntity channelAnchor;

    NativeVehicleApu(NativeRawCell original, HolderLookup.Provider registries) {
        this.original = original;
        state = NativeApuState.read(original.tile(), registries);
        cached = original;
    }

    boolean inlet() { return inlet; }

    void setInlet(boolean value) {
        if (inlet != value) cached = null;
        inlet = value;
    }

    boolean generate(long tick, boolean signal) {
        int fuel = state.fuel(), energy = state.energy();
        boolean running = state.running();
        state.generate(tick, signal);
        if (fuel == state.fuel() && energy == state.energy() && running == state.running()) return false;
        cached = null;
        return true;
    }

    int supply(long tick, int amount, boolean simulate) {
        int supplied = state.supply(tick, amount, simulate);
        if (!simulate && supplied > 0) cached = null;
        return supplied;
    }

    void changed() { cached = null; }

    int appearance() { return (state.running() ? 1 : 0) | (inlet ? 2 : 0); }

    NativeRawCell saved(HolderLookup.Provider registries) {
        if (cached != null) return cached;
        var tag = original.tile();
        state.write(tag, registries);
        var look = original.state.setValue(NativeApuBlock.RUNNING, state.running()).setValue(NativeApuBlock.INLET, inlet);
        return cached = new NativeRawCell(original.pos, look, tag, NativeVehicleStructure.LIMITS.tileBytes());
    }

    void publish(NativeGroundVehicle craft) {
        if (channelAnchor == null) {
            if (state.settings().power().isEmpty() && state.settings().fuel().isEmpty()) return;
            channelAnchor = ((NativeApuBlock)original.state.getBlock()).newBlockEntity(original.pos, original.state);
            channelAnchor.setLevel(craft.level());
        }
        var at = BlockPos.containing(NativeVehicleObservers.worldPoint(craft, original.pos));
        power.publish(craft, at);
        fuel.publish(craft, at);
    }

    void close() {
        if (channelAnchor == null) return;
        power.unregister();
        fuel.unregister();
        channelAnchor = null;
    }

    private final class Output implements NativeChannelMember {
        private final boolean tank;
        private ChannelList channels = ChannelList.EMPTY;
        private BlockPos pos = BlockPos.ZERO;
        private int level;
        private NativeGroundVehicle owner;

        Output(boolean tank) { this.tank = tank; }

        void publish(NativeGroundVehicle craft, BlockPos at) {
            var next = tank ? state.settings().fuel() : state.settings().power();
            int nextLevel = tank ? state.fuelLevel() : state.powerLevel();
            if (next.isEmpty()) {
                unregister();
                return;
            }
            boolean configured = !channels.equals(next), moved = !pos.equals(at), changedLevel = level != nextLevel;
            channels = next;
            pos = at;
            level = nextLevel;
            owner = craft;
            if (configured) NativeRedstoneChannels.channelsChanged(this);
            else if (moved) NativeRedstoneChannels.positionChanged(this);
            else if (changedLevel) NativeRedstoneChannels.outputChanged(this);
        }

        void unregister() {
            if (!channels.isEmpty()) NativeRedstoneChannels.unregister(this);
            channels = ChannelList.EMPTY;
            owner = null;
        }

        @Override public BlockEntity channelBlockEntity() { return channelAnchor; }
        @Override public BlockPos channelPosition() { return pos; }
        @Override public ChannelList getRedstoneChannels() { return ChannelList.EMPTY; }
        @Override public ChannelList transmittedChannels() { return channels; }
        @Override public int transmissionRange() { return TransmissionSettings.DEFAULT_RANGE; }
        @Override public void setChannelLevel(int value) {}
        @Override public int localSignalLevel(int channel) { return level; }
        @Override public boolean isChannelMemberActive() {
            return owner != null && owner.admitted() && owner.isAlive() && !NativeVehicleTransfer.escrowed(owner);
        }
    }
}
