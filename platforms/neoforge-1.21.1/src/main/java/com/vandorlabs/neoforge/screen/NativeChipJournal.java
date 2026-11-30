package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.programmer.JournalText;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Current chip text overrides the retained import envelope; decoding never mutates either owner. */
public final class NativeChipJournal {
    private NativeChipJournal(){}
    private static CompoundTag data(ItemStack stack){
        var root=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return root.contains("ChipType")?root:root.getCompound(NativeCredentialItems.LEGACY_KEY).getCompound("tag");
    }
    public static boolean journal(ItemStack stack){return !stack.isEmpty()&&stack.is(NativeCredentialItems.DATA_CHIP.get())&&"journal".equals(data(stack).getString("ChipType"));}
    /** Exact current/imported type precedence; used only to refuse unavailable mutation paths. */
    public static boolean vehicle(ItemStack stack){return !stack.isEmpty()&&stack.is(NativeCredentialItems.DATA_CHIP.get())&&"vehicle".equals(data(stack).getString("ChipType"));}
    public static String vehicleName(ItemStack stack) {
        return vehicle(stack) ? JournalText.bounded(data(stack).getString("VehicleName"),40) : null;
    }
    public static com.vandorlabs.vehicle.VehiclePreviewShape vehiclePreview(ItemStack stack) {
        if (!vehicle(stack)) return null;
        int[] words = data(stack).getIntArray("VehicleShape");
        return words.length == com.vandorlabs.vehicle.VehiclePreviewShape.WORDS
                ? new com.vandorlabs.vehicle.VehiclePreviewShape(words) : null;
    }
    public static void writeBlankVehicle(ItemStack stack) {
        write(stack,false,"",new String[0]);
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        tag.putString("ChipType","vehicle");
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
    }
    public static boolean master(ItemStack stack){return NativeCredentialItems.accepts(stack,true)&&NativeCredentialItems.company(stack)>0&&!journal(stack)&&!"vehicle".equals(data(stack).getString("ChipType"))&&!"navigation".equals(data(stack).getString("ChipType"))&&!"catalog".equals(data(stack).getString("ChipType"));}
    public static JournalText view(ItemStack stack){
        return viewText(textData(stack));
    }
    /** Only authored journal text may leave the inventory owner; arbitrary item fields are excluded. */
    public static CompoundTag textData(ItemStack stack){
        if(stack.isEmpty()||!stack.is(NativeCredentialItems.DATA_CHIP.get()))return null;var tag=data(stack);if(!"journal".equals(tag.getString("ChipType")))return null;
        var result=new CompoundTag();result.putString("ChipType","journal");result.putString("JournalTitle",JournalText.bounded(tag.getString("JournalTitle"),JournalText.TITLE_LIMIT));var source=tag.getList("JournalPages",Tag.TAG_STRING);var pages=new ListTag();for(int entry=0;entry<JournalText.MAX_ENTRIES;entry++)pages.add(StringTag.valueOf(JournalText.bounded(entry<source.size()?source.getString(entry):"",JournalText.PAGE_LIMIT)));result.put("JournalPages",pages);if(enchanting(tag))result.putString("JournalFont","enchanting");return result;
    }
    public static boolean enchanting(CompoundTag tag){return tag!=null&&tag.contains("JournalFont",Tag.TAG_STRING)&&tag.getString("JournalFont").equals("enchanting");}
    public static JournalText viewText(CompoundTag tag){return viewText(tag,"Chip");}
    /** Consuming displays may supply their released Input/Output caption without changing text policy. */
    public static JournalText viewText(CompoundTag tag,String source){
        if(tag==null||!"journal".equals(tag.getString("ChipType")))return null;
        var list=tag.getList("JournalPages",Tag.TAG_STRING);var entries=new String[JournalText.MAX_ENTRIES];for(int entry=0;entry<entries.length;entry++)entries[entry]=JournalText.bounded(entry<list.size()?list.getString(entry):"",JournalText.PAGE_LIMIT);
        return JournalText.layout(JournalText.bounded(tag.getString("JournalTitle"),JournalText.TITLE_LIMIT),source,entries);
    }
    /** Retain company/components and opaque import data while publishing one complete native payload. */
    public static void write(ItemStack stack,boolean journal,String title,String[] entries){
        if(stack.isEmpty()||!stack.is(NativeCredentialItems.DATA_CHIP.get()))throw new IllegalArgumentException("Journal requires a data chip");
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();for(String key:new String[]{"Catalog","CatalogName","VehicleDesign","VehicleDesignCodec","VehicleName","VehicleShape","JournalTitle","JournalPages","JournalFont","NavigationMapPixels","NavigationLocation"})tag.remove(key);
        tag.putString("ChipType",journal?"journal":"master");if(journal){tag.putString("JournalTitle",JournalText.bounded(title,JournalText.TITLE_LIMIT));var pages=new ListTag();for(int entry=0;entry<JournalText.MAX_ENTRIES;entry++)pages.add(StringTag.valueOf(JournalText.bounded(entry<entries.length?entries[entry]:"",JournalText.PAGE_LIMIT)));tag.put("JournalPages",pages);}
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
    }
}
