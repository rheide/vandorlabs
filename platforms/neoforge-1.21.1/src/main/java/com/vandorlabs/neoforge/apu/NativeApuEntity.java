package com.vandorlabs.neoforge.apu;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.neoforge.NativePlatformComponents;
import com.vandorlabs.neoforge.redstone.NativeChannelMember;
import com.vandorlabs.neoforge.redstone.NativeLoadedRedstonePower;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.TransmissionSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class NativeApuEntity extends BlockEntity implements NativeChannelMember {
    private NativeApuState generator = new NativeApuState();
    private CompoundTag retained = new CompoundTag();
    private boolean inert, unloading, connected;
    private int channelLevel;
    private long lastInletCheck = Long.MIN_VALUE;
    private final Output power = new Output(false);
    private final Output fuel = new Output(true);

    NativeApuEntity(BlockPos pos, BlockState state) { super(NativeApuBindings.ENTITY, pos, state); }

    public boolean inert() { return inert; }
    public int fuelAmount() { return generator.fuel(); }
    public int energyAmount() { return generator.energy(); }
    public boolean running() { return generator.running(); }
    public boolean inletConnected() { return connected; }
    public NativeApuState.Settings settings() { return generator.settings(); }

    boolean installed() {
        if (inert || unloading || isRemoved() || !(level instanceof ServerLevel server)
                || !server.getServer().isSameThread() || NativeTransferHolds.reserved(level, worldPosition)
                || com.vandorlabs.neoforge.vehicle.NativeVehicleTransfer.holdsScreenChannels(server, worldPosition)
                || com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(level, worldPosition)) return false;
        var chunk = server.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(worldPosition) == this;
    }

    boolean configure(NativeApuState.Settings settings) {
        if (!installed()) return false;
        generator.configure(settings);
        NativeRedstoneChannels.channelsChanged(this);
        power.register();
        fuel.register();
        setChanged();
        return true;
    }

    IFluidHandler fluid(Direction side) {
        if (side != NativeApuBlock.inlet(getBlockState()) || !installed()) return null;
        return generator.inlet(this::installed, this::changed);
    }

    private final IEnergyStorage outlet = new IEnergyStorage() {
        @Override public int receiveEnergy(int amount, boolean simulate) { return 0; }
        @Override public int extractEnergy(int amount, boolean simulate) {
            if (!installed()) return 0;
            int supplied = generator.supply(level.getGameTime(), amount, simulate);
            if (!simulate && supplied > 0) changed();
            return supplied;
        }
        @Override public int getEnergyStored() { return installed() ? generator.energy() : 0; }
        @Override public int getMaxEnergyStored() { return ApuRules.ENERGY_CAPACITY; }
        @Override public boolean canExtract() { return installed(); }
        @Override public boolean canReceive() { return false; }
    };

    IEnergyStorage energy(Direction side) { return side == Direction.DOWN && installed() ? outlet : null; }

    static void tick(Level level, BlockPos pos, BlockState state, NativeApuEntity owner) {
        if (!owner.installed()) return;
        long now = level.getGameTime();
        if (owner.lastInletCheck == Long.MIN_VALUE || now - owner.lastInletCheck >= 20) {
            owner.lastInletCheck = now;
            var side = NativeApuBlock.inlet(state);
            var adjacent = pos.relative(side);
            owner.connected = level.hasChunkAt(adjacent)
                    && level.getCapability(Capabilities.FluidHandler.BLOCK, adjacent, side.getOpposite()) != null;
        }
        int beforeEnergy = owner.generator.energy(), beforeFuel = owner.generator.fuel();
        var activation = owner.generator.settings().activation();
        boolean powered = activation.isEmpty() ? NativeLoadedRedstonePower.level(level, pos) > 0 : owner.channelLevel > 0;
        owner.generator.generate(now, powered);
        int offered = owner.generator.supply(now, ApuRules.OUTPUT_RF_PER_TICK, true);
        if (offered > 0 && level.hasChunkAt(pos.below())) {
            var sink = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.below(), Direction.UP);
            if (sink != null && sink.canReceive()) {
                int accepted = sink.receiveEnergy(offered, false);
                owner.generator.supply(now, accepted, false);
            }
        }
        if (owner.generator.running() || owner.generator.energy() != beforeEnergy || owner.generator.fuel() != beforeFuel) owner.changed();
        var appearance = state.setValue(NativeApuBlock.RUNNING, owner.generator.running()).setValue(NativeApuBlock.INLET, owner.connected);
        if (state != appearance) level.setBlock(pos, appearance, Block.UPDATE_CLIENTS);
    }

    private void changed() {
        setChanged();
        power.publish();
        fuel.publish();
    }

    @Override public BlockEntity channelBlockEntity() { return this; }
    @Override public ChannelList getRedstoneChannels() { return generator.settings().activation(); }
    @Override public void setChannelLevel(int value) { channelLevel = value; }
    @Override public boolean isChannelMemberActive() { return installed(); }

    @Override public void onLoad() {
        super.onLoad();
        unloading = false;
        refreshChannels();
    }

    public void refreshChannels() {
        NativeRedstoneChannels.queueRegistration(this);
        NativeRedstoneChannels.queueRegistration(power);
        NativeRedstoneChannels.queueRegistration(fuel);
    }

    private void unloadChannels() {
        unloading = true;
        NativeRedstoneChannels.unregister(this);
        NativeRedstoneChannels.unregister(power);
        NativeRedstoneChannels.unregister(fuel);
    }

    @Override public void setRemoved() {
        unloadChannels();
        super.setRemoved();
    }

    @Override public void onChunkUnloaded() {
        unloadChannels();
        super.onChunkUnloaded();
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        retained = tag.copy();
        try {
            NativePlatformComponents.requireSupported(tag, registries);
            try (var guard = NativePlatformComponents.guardLoad(this)) {
                super.loadAdditional(tag, registries);
                guard.requireSuccessful();
            }
            generator = NativeApuState.read(tag, registries);
            NativePlatformComponents.forgetLoadedFields(retained);
            inert = false;
        } catch (RuntimeException malformed) {
            generator = new NativeApuState();
            inert = true;
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        tag.merge(retained.copy());
        if (inert) {
            NativePlatformComponents.clearForInertSave(this);
            return;
        }
        super.saveAdditional(tag, registries);
        generator.write(tag, registries);
    }

    private final class Output implements NativeChannelMember {
        private final boolean tank;
        private int published;

        Output(boolean tank) { this.tank = tank; }
        @Override public BlockEntity channelBlockEntity() { return NativeApuEntity.this; }
        @Override public ChannelList getRedstoneChannels() { return ChannelList.EMPTY; }
        @Override public void setChannelLevel(int level) {}
        @Override public ChannelList transmittedChannels() { return tank ? generator.settings().fuel() : generator.settings().power(); }
        @Override public int transmissionRange() { return TransmissionSettings.DEFAULT_RANGE; }
        @Override public int localSignalLevel(int channel) { return tank ? generator.fuelLevel() : generator.powerLevel(); }
        @Override public boolean isChannelMemberActive() { return installed() && !transmittedChannels().isEmpty(); }

        void register() {
            if (transmittedChannels().isEmpty()) NativeRedstoneChannels.unregister(this);
            else NativeRedstoneChannels.channelsChanged(this);
        }

        void publish() {
            int level = localSignalLevel(0);
            if (level == published) return;
            published = level;
            if (!transmittedChannels().isEmpty()) NativeRedstoneChannels.outputChanged(this);
        }
    }
}
