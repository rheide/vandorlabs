package com.vandorlabs.neoforge.copier;

import com.vandorlabs.copier.core.CopyChannelFields;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeCockpitOptions;
import com.vandorlabs.neoforge.seating.NativeCockpitTouch;
import com.vandorlabs.redstone.ChannelRange;
import java.util.List;
import net.minecraft.nbt.*;

/** Typed setting children only. Inventories, private item components and capability envelopes remain exact. */
final class NativeCopyChannels {
    static NativeRawCell increment(NativeRawCell source,int delta){ChannelRange.requireIncrement(delta);if(delta==0||!source.hasTile()||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(source.state.getBlock()).getNamespace().equals("vandorlabs"))return source;var raw=source.tile();tile(raw,delta,0);
        if (NativeCarriedSeat.pilot(source.state))
            NativeCockpitTouch.shiftCopiedChannels(raw, NativeCarriedSeat.cockpit(source.state), delta);
        if (NativeCarriedSeat.cockpit(source.state) && raw.contains(NativeCockpitOptions.DEFAULTS, Tag.TAG_INT_ARRAY))
            shiftBank(raw,NativeCockpitOptions.DEFAULTS,delta);
        if (NativeCarriedSeat.cockpit(source.state) || source.state.getBlock() instanceof com.vandorlabs.neoforge.screen.NativeScreenBlock) {
            var bank = raw.getCompound("ForgeData").getCompound(com.vandorlabs.redstone.TransmissionSettings.SETTINGS).getCompound("main");
            if (bank.contains("Channels",Tag.TAG_INT_ARRAY)) shiftBank(bank,"Channels",delta);
        }
        if(source.state.getBlock() instanceof com.vandorlabs.neoforge.navigation.observer.NativeObserverCoreBlock)shiftBank(raw,"TransmittedChannels",delta);if(source.state.getBlock() instanceof com.vandorlabs.neoforge.builders.NativeBuilderCoreBlock)shiftBank(raw,"Channels",delta);return new NativeRawCell(source.pos,source.state,raw,2*1024*1024);}
    private static void shiftBank(CompoundTag raw,String key,int delta){
        var channels=raw.getIntArray(key);
        for(int i=0;i<channels.length;i++)channels[i]=ChannelRange.shift(channels[i],delta);
        raw.putIntArray(key,channels);
    }
    private static void fields(CompoundTag raw,int delta){CopyChannelFields.shift(new com.vandorlabs.neoforge.ModernHousingTags(raw),delta);}
    private static void tile(CompoundTag raw,int delta,int depth){
        if(depth>64)throw new IllegalArgumentException("Nested channel data bound");fields(raw,delta);
        for(String key:List.of("VehicleModeChannels0","VehicleModeChannels1","VehicleModeChannels2","DoorKeyReader","DoorRearKeyReader"))if(raw.contains(key,Tag.TAG_COMPOUND))tile(raw.getCompound(key),delta,depth+1);
        for(String key:List.of("RedstonePrimary","RedstoneSecondary"))if(raw.contains(key,Tag.TAG_COMPOUND))for(Tag value:raw.getCompound(key).getList("Rows",Tag.TAG_COMPOUND))fields((CompoundTag)value,delta);
        for (Tag value : raw.getList("CockpitControls", Tag.TAG_COMPOUND)) {
            var control = (CompoundTag)value;
            fields(control,delta);
            if (control.contains("LevelChannels", Tag.TAG_INT_ARRAY)) shiftBank(control,"LevelChannels",delta);
        }
        for(Tag value:raw.getList("CockpitDisplays",Tag.TAG_COMPOUND)){var display=(CompoundTag)value;if(display.contains("Gate",Tag.TAG_INT))display.putInt("Gate",ChannelRange.shift(display.getInt("Gate"),delta));}
        for(String key:List.of("Sources","Cells","Origins","RampSourceTiles"))for(Tag value:raw.getList(key,Tag.TAG_COMPOUND)){var row=(CompoundTag)value;if(row.contains("Tile",Tag.TAG_COMPOUND)&&row.getCompound("Tile").getString("id").startsWith("vandorlabs:"))tile(row.getCompound("Tile"),delta,depth+1);}
    }
    private NativeCopyChannels(){}
}
