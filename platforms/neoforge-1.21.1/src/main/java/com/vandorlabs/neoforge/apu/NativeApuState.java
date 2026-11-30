package com.vandorlabs.neoforge.apu;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.neoforge.builders.NativeMaxwellTank;
import com.vandorlabs.redstone.ChannelList;
import java.util.function.BooleanSupplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Fuel, buffered power, and channel settings belong to the same placed or carried generator. */
public final class NativeApuState {
    public static final String FUEL = "ApuFuel";
    public static final String ENERGY = "ApuEnergy";
    private static final String REMAINDER = "ApuFuelRemainder";
    private static final String MODE = "ApuMode";
    private static final String ACTIVATION = "ApuReceive";
    private static final String POWER_CHANNELS = "ApuRfChannels";
    private static final String FUEL_CHANNELS = "ApuFuelChannels";

    public record Settings(int mode, ChannelList activation, ChannelList power, ChannelList fuel) {
        public static final Settings DEFAULT = new Settings(ApuRules.ALWAYS, ChannelList.EMPTY, ChannelList.EMPTY, ChannelList.EMPTY);

        public Settings {
            if (mode < 0 || mode >= ApuRules.MODES || activation == null || power == null || fuel == null
                    || activation.size() > ChannelList.MAX_CHANNELS || power.size() > ChannelList.MAX_CHANNELS
                    || fuel.size() > ChannelList.MAX_CHANNELS) throw new IllegalArgumentException("APU settings");
        }
    }

    private Settings settings = Settings.DEFAULT;
    private FluidStack fuel = FluidStack.EMPTY;
    private int energy, remainder, delivered;
    private boolean running;
    private long lastTick = Long.MIN_VALUE, generatedAt = Long.MIN_VALUE;

    public Settings settings() { return settings; }
    public void configure(Settings next) { settings = next; }
    public int fuel() { return fuel.getAmount(); }
    public int energy() { return energy; }
    public boolean running() { return running; }
    public int powerLevel() { return ApuRules.level(energy, ApuRules.ENERGY_CAPACITY); }
    public int fuelLevel() { return ApuRules.level(fuel(), ApuRules.TANK_MB); }
    public FluidStack contents() { return fuel.copy(); }

    public void generate(long tick, boolean powered) {
        if (generatedAt == tick) return;
        generatedAt = tick;
        beginTick(tick);
        boolean enabled = ApuRules.enabled(settings.mode, powered);
        int made = Math.min(ApuRules.generation(enabled, energy, fuel()), fuel() * ApuRules.RF_PER_MB - remainder);
        if (made > 0) {
            energy += made;
            int paid = remainder + made;
            fuel.shrink(paid / ApuRules.RF_PER_MB);
            remainder = paid % ApuRules.RF_PER_MB;
        }
        running = enabled && (made > 0 || fuel() > 0 && energy > 0);
    }

    private void beginTick(long tick) {
        if (lastTick == tick) return;
        lastTick = tick;
        delivered = 0;
    }

    public int supply(long tick, int wanted, boolean simulate) {
        beginTick(tick);
        int sent = Math.max(0, Math.min(wanted, Math.min(energy, ApuRules.OUTPUT_RF_PER_TICK - delivered)));
        if (!simulate) {
            energy -= sent;
            delivered += sent;
        }
        return sent;
    }

    public int fill(FluidStack resource, boolean simulate) {
        if (!NativeMaxwellTank.acceptsFluid(resource)
                || !fuel.isEmpty() && !FluidStack.isSameFluidSameComponents(resource, fuel)) return 0;
        int accepted = Math.min(resource.getAmount(), ApuRules.TANK_MB - fuel());
        if (!simulate && accepted > 0) {
            if (fuel.isEmpty()) fuel = resource.copyWithAmount(accepted);
            else fuel.grow(accepted);
        }
        return accepted;
    }

    public IFluidHandler inlet(BooleanSupplier available, Runnable changed) {
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public int getTankCapacity(int index) { return index == 0 ? ApuRules.TANK_MB : 0; }
            @Override public FluidStack getFluidInTank(int index) { return index == 0 && available.getAsBoolean() ? contents() : FluidStack.EMPTY; }
            @Override public boolean isFluidValid(int index, FluidStack resource) {
                return index == 0 && available.getAsBoolean() && NativeMaxwellTank.acceptsFluid(resource)
                        && (fuel.isEmpty() || FluidStack.isSameFluidSameComponents(resource, fuel));
            }
            @Override public int fill(FluidStack resource, FluidAction action) {
                if (!available.getAsBoolean()) return 0;
                int accepted = NativeApuState.this.fill(resource, action.simulate());
                if (accepted > 0 && action.execute()) changed.run();
                return accepted;
            }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
            @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
        };
    }

    public static NativeApuState read(CompoundTag raw, HolderLookup.Provider registries) {
        var state = new NativeApuState();
        state.settings = new Settings(value(raw, MODE, ApuRules.MODES - 1), channels(raw, ACTIVATION),
                channels(raw, POWER_CHANNELS), channels(raw, FUEL_CHANNELS));
        state.energy = value(raw, ENERGY, ApuRules.ENERGY_CAPACITY);
        state.remainder = value(raw, REMAINDER, ApuRules.RF_PER_MB - 1);
        if (raw.contains(FUEL)) {
            if (!raw.contains(FUEL, Tag.TAG_COMPOUND)) throw new IllegalArgumentException("APU fuel type");
            var saved = raw.getCompound(FUEL);
            state.fuel = FluidStack.parse(registries, saved).orElseThrow(() -> new IllegalArgumentException("APU fuel data"));
            if (!NativeMaxwellTank.acceptsFluid(state.fuel) || state.fuel() > ApuRules.TANK_MB
                    || !state.fuel.save(registries).equals(saved)) throw new IllegalArgumentException("APU fuel bounds");
        }
        if (state.fuel.isEmpty() && state.remainder != 0) throw new IllegalArgumentException("APU fuel remainder");
        return state;
    }

    public void write(CompoundTag raw, HolderLookup.Provider registries) {
        raw.putInt(MODE, settings.mode);
        raw.putIntArray(ACTIVATION, settings.activation.toArray());
        raw.putIntArray(POWER_CHANNELS, settings.power.toArray());
        raw.putIntArray(FUEL_CHANNELS, settings.fuel.toArray());
        raw.putInt(ENERGY, energy);
        raw.putInt(REMAINDER, remainder);
        if (fuel.isEmpty()) raw.remove(FUEL);
        else raw.put(FUEL, fuel.save(registries));
    }

    private static int value(CompoundTag raw, String key, int limit) {
        if (!raw.contains(key)) return 0;
        int value = raw.getInt(key);
        if (!raw.contains(key, Tag.TAG_INT) || value < 0 || value > limit) throw new IllegalArgumentException("APU " + key);
        return value;
    }

    private static ChannelList channels(CompoundTag raw, String key) {
        if (raw.contains(key) && !raw.contains(key, Tag.TAG_INT_ARRAY)) throw new IllegalArgumentException("APU " + key);
        return ChannelList.of(raw.getIntArray(key));
    }
}
