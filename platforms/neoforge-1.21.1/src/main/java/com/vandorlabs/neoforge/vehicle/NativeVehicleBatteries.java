package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.rack.NativeBatteryModule;
import com.vandorlabs.neoforge.rack.NativeRackData;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.rack.ModuleRackPolicy;
import com.vandorlabs.rack.AutopilotModuleSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Transfer only the charge on the original module stacks. Every other rack field stays with its cell. */
final class NativeVehicleBatteries {
    private record Bay(int row, int slot, ItemStack stack) {}
    private final NativeRawCell original;
    private final List<Bay> batteries = new ArrayList<>();
    private NativeRawCell cached;
    final int growth;
    final boolean speedModule;
    final List<AutopilotModuleSettings> navigation;
    private int charge;

    NativeVehicleBatteries(NativeRawCell original, HolderLookup.Provider registries) {
        this.original = original;
        cached = original;
        int reserved = 0;
        boolean speed = false;
        var modules = new ArrayList<AutopilotModuleSettings>();
        var list = original.tile().getList("Items", Tag.TAG_COMPOUND);
        for (int row = 0; row < list.size(); row++) {
            var tag = list.getCompound(row);
            int slot = tag.getByte("Slot") & 255;
            var stack = NativeRackData.readItem(tag, registries);
            int kind = NativeRackData.kind(stack);
            if (kind == ModuleRackPolicy.SPEED) speed = true;
            if (kind == ModuleRackPolicy.AUTOPILOT) modules.add(NativeRackData.settings(stack));
            if (!NativeBatteryModule.valid(stack)) continue;
            charge += NativeBatteryModule.energy(stack);
            batteries.add(new Bay(row, slot, stack));
            var full = stack.copy();
            NativeBatteryModule.transfer(full, NativeBatteryModule.CAPACITY, false, true);
            reserved += Math.max(0, NativeRackData.writeItem(full, slot, registries).sizeInBytes() - tag.sizeInBytes());
        }
        growth = reserved;
        speedModule = speed;
        navigation = List.copyOf(modules);
    }

    boolean empty() { return batteries.isEmpty(); }
    int charge() { return charge; }

    int transfer(int maximum, boolean receive) {
        int total = 0;
        for (var battery : batteries) {
            total += NativeBatteryModule.transfer(battery.stack, maximum - total, false, receive);
            if (total == maximum) break;
        }
        if (total > 0) {
            cached = null;
            charge += receive ? total : -total;
        }
        return total;
    }

    NativeRawCell saved(HolderLookup.Provider registries) {
        if (cached != null) return cached;
        CompoundTag tag = original.tile();
        var list = tag.getList("Items", Tag.TAG_COMPOUND);
        for (var battery : batteries) {
            list.set(battery.row, NativeRackData.writeItem(battery.stack, battery.slot, registries));
            tag.putInt("BatteryCharge" + battery.slot, NativeBatteryModule.energy(battery.stack));
        }
        return cached = new NativeRawCell(original.pos, original.state, tag, NativeVehicleStructure.LIMITS.tileBytes());
    }
}
