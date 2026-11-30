package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.neoforge.redstone.NativeChannelMember;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class NativeWaypointEntity extends BlockEntity implements NativeChannelMember {
    private NativeWaypointSettings settings = NativeWaypointSettings.DEFAULT;
    private long pulseUntil;

    public NativeWaypointEntity(BlockPos pos, BlockState state) {
        super(NativeWaypointBindings.ENTITY, pos, state);
    }

    public NativeWaypointSettings settings() { return settings; }
    public int level() { return level != null && level.getGameTime() < pulseUntil ? 15 : 0; }

    void configure(NativeWaypointSettings value) {
        if (settings.equals(value)) return;
        settings = value;
        if (level instanceof ServerLevel server) {
            setChanged();
            if (level() > 0) NativeRedstoneChannels.outputChanged(this);
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void pulse() {
        if (!(level instanceof ServerLevel server) || !isChannelMemberActive()) return;
        pulseUntil = server.getGameTime() + 4;
        publishPulse(server);
        server.scheduleTick(worldPosition, getBlockState().getBlock(), 4);
    }

    void endPulse(ServerLevel server) {
        if (level() > 0) {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), (int)(pulseUntil - server.getGameTime()));
            return;
        }
        NativeRedstoneChannels.unregister(this);
        server.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    private void publishPulse(ServerLevel world) {
        NativeRedstoneChannels.outputChanged(this);
        world.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    @Override public BlockEntity channelBlockEntity() { return this; }
    @Override public ChannelList getRedstoneChannels() { return ChannelList.EMPTY; }
    @Override public void setChannelLevel(int level) {}
    @Override public ChannelList transmittedChannels() { return level() > 0 ? settings.channels() : ChannelList.EMPTY; }
    @Override public int transmissionRange() { return 16; }
    @Override public int localSignalLevel(int channel) { return level(); }

    @Override public void setRemoved() {
        if (level instanceof ServerLevel) NativeRedstoneChannels.unregister(this);
        super.setRemoved();
    }
    @Override public void onChunkUnloaded() {
        if (level instanceof ServerLevel) NativeRedstoneChannels.unregister(this);
        super.onChunkUnloaded();
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        settings = NativeWaypointSettings.read(tag);
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        settings.write(tag);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        settings.write(tag);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
