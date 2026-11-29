package com.vandorlabs.redstone;

import com.vandorlabs.tiles.TileEntityBattery;
import com.vandorlabs.tiles.TileEntityHexTank;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Fullness transmitter for each storage owner. Battery receive channels use the port policy. */
public final class StorageChannelOutput implements RedstoneChannelMember {
    private final TileEntity tile;
    /** APU outputs: whether this one reports fuel rather than RF. */
    private final boolean apuFuel;
    private int published;

    public StorageChannelOutput(TileEntityBattery tile) { this.tile = tile; apuFuel = false; }
    public StorageChannelOutput(TileEntityHexTank tile) { this.tile = tile; apuFuel = false; }
    private StorageChannelOutput(com.vandorlabs.tiles.TileEntityAPU tile, boolean fuel) { this.tile = tile; apuFuel = fuel; }
    /** An APU's RF-level or fuel-level transmitter; its channels are set in the APU's Redstone tab. */
    public static StorageChannelOutput apu(com.vandorlabs.tiles.TileEntityAPU tile, boolean fuel) { return new StorageChannelOutput(tile, fuel); }
    /** Every fullness transmitter of a tile: one for storage blocks, two for an APU. */
    public static java.util.List<StorageChannelOutput> all(TileEntity tile) {
        if (tile instanceof com.vandorlabs.tiles.TileEntityAPU) {
            com.vandorlabs.tiles.TileEntityAPU apu = (com.vandorlabs.tiles.TileEntityAPU)tile;
            return java.util.Arrays.asList(apu.rfOutput, apu.fuelOutput);
        }
        StorageChannelOutput single = of(tile);
        return single == null ? java.util.Collections.<StorageChannelOutput>emptyList() : java.util.Collections.singletonList(single);
    }

    public static StorageChannelOutput of(TileEntity tile) {
        if (tile instanceof TileEntityBattery) return ((TileEntityBattery)tile).fullnessOutput;
        if (tile instanceof TileEntityHexTank) return ((TileEntityHexTank)tile).fullnessOutput;
        return null;
    }

    public int level() {
        if (tile instanceof com.vandorlabs.tiles.TileEntityAPU) {
            com.vandorlabs.tiles.TileEntityAPU apu = (com.vandorlabs.tiles.TileEntityAPU)tile;
            return apuFuel ? com.vandorlabs.appliance.ApuRules.level(apu.fuel(), com.vandorlabs.appliance.ApuRules.TANK_MB)
                    : com.vandorlabs.appliance.ApuRules.level(apu.energy(), com.vandorlabs.appliance.ApuRules.ENERGY_CAPACITY);
        }
        if (tile instanceof TileEntityBattery) {
            TileEntityBattery battery = (TileEntityBattery)tile;
            return battery.inert() ? 0 : level(battery.stored(), TileEntityBattery.CAPACITY);
        }
        TileEntityHexTank tank = (TileEntityHexTank)tile;
        return level(tank.tank.getFluidAmount(), TileEntityHexTank.CAPACITY);
    }

    private static int level(int amount, int capacity) {
        return amount <= 0 ? 0 : Math.min(15, 1 + (int)(14L * amount / capacity));
    }

    @Override public TileEntity channelTile() { return tile; }
    @Override public String transmitterSlot() { return tile instanceof com.vandorlabs.tiles.TileEntityAPU ? (apuFuel ? "apu_fuel" : "apu_rf") : "main"; }
    @Override public ChannelList transmittedChannels() {
        if (tile instanceof com.vandorlabs.tiles.TileEntityAPU) {
            com.vandorlabs.tiles.TileEntityAPU apu = (com.vandorlabs.tiles.TileEntityAPU)tile;
            return apuFuel ? apu.fuelChannels() : apu.rfChannels();
        }
        return TransmitterSlots.channels(this);
    }
    /** APU levels reach every listener in the dimension (or on the craft), like an unbounded transmitter. */
    @Override public int transmissionRange() { return tile instanceof com.vandorlabs.tiles.TileEntityAPU ? 0 : TransmitterSlots.range(this); }
    @Override public int getRedstoneChannel() { return 0; }
    @Override public void setRedstoneChannel(int ignored) { throw new UnsupportedOperationException(); }
    @Override public boolean hasLocalRedstoneSignal() { return level() > 0; }
    @Override public int localSignalLevel(int channel) { return level(); }
    @Override public void setChannelSignal(boolean ignored) { }

    public void publish() {
        World world = tile.getWorld();
        if (world == null || world.isRemote || !isChannelMemberActive()) return;
        int next = level();
        if (next == published) return;
        published = next;
        if (!transmittedChannels().isEmpty()) RedstoneChannels.inputChanged(this);
        if (!(tile instanceof com.vandorlabs.tiles.TileEntityAPU) && TransmitterSlots.localRedstone(tile)) TransmitterSlots.notifyLocalOutput(tile);
    }

    public static int localLevel(TileEntity tile) {
        StorageChannelOutput output = of(tile);
        return output != null && TransmitterSlots.localRedstone(tile) ? output.level() : 0;
    }
}
