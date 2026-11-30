package com.vandorlabs.neoforge.apu;

import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public final class NativeApuMenu extends AbstractContainerMenu {
    final BlockPos pos;
    private final NativeApuEntity owner;
    private final NativeGroundVehicle craft;

    public record Reading(int fuel, int energy, boolean running, boolean inlet) {
        public static final Reading EMPTY = new Reading(0, 0, false, false);
        int flags() { return (running ? 1 : 0) | (inlet ? 2 : 0); }
    }
    public final NativeApuState.Settings initial;
    private final DataSlot fuel, energy, flags;

    NativeApuMenu(int window, BlockPos pos, NativeApuState.Settings initial) {
        this(window, pos, initial, null, null);
    }

    NativeApuMenu(int window, NativeApuEntity owner) {
        this(window, owner.getBlockPos(), owner.settings(), owner, null);
    }

    NativeApuMenu(int window, BlockPos pos, NativeApuState.Settings initial, NativeGroundVehicle craft) {
        this(window, pos, initial, null, craft);
    }

    private NativeApuMenu(int window, BlockPos pos, NativeApuState.Settings initial, NativeApuEntity owner, NativeGroundVehicle craft) {
        super(NativeApuBindings.MENU, window);
        this.pos = pos;
        this.owner = owner;
        this.craft = craft;
        this.initial = initial;
        fuel = addDataSlot(slot(() -> owner == null ? craft.apuReading(pos).fuel : owner.fuelAmount()));
        energy = addDataSlot(slot(() -> owner == null ? craft.apuReading(pos).energy : owner.energyAmount()));
        flags = addDataSlot(slot(() -> owner == null ? craft.apuReading(pos).flags()
                : (owner.running() ? 1 : 0) | (owner.inletConnected() ? 2 : 0)));
    }

    private DataSlot slot(IntSupplier reading) {
        if (owner == null && craft == null) return DataSlot.standalone();
        return new DataSlot() {
            @Override public int get() { return reading.getAsInt(); }
            @Override public void set(int value) {}
        };
    }

    boolean configure(Player actor, NativeApuState.Settings settings) {
        if (!stillValid(actor)) return false;
        return owner != null ? owner.configure(settings) : craft != null && craft.configureApu(actor, pos, settings);
    }

    public BlockPos position() { return pos; }
    public int fuel() { return fuel.get(); }
    public int energy() { return energy.get(); }
    public boolean running() { return (flags.get() & 1) != 0; }
    public boolean inlet() { return (flags.get() & 2) != 0; }

    @Override public boolean stillValid(Player actor) {
        if (owner != null) return NativeApuBindings.canUse(actor, owner);
        return craft == null || craft.canUseApu(actor, pos);
    }
    @Override public ItemStack quickMoveStack(Player actor, int slot) { return ItemStack.EMPTY; }
}
