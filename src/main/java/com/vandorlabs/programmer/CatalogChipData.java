package com.vandorlabs.programmer;
import com.vandorlabs.credentials.CatalogChipPolicy;
import com.vandorlabs.items.ModItems;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
/** Explicit versioned buildable designs on each physical chip. Unknown data is never replaced while reading. */
public final class CatalogChipData {
 public static boolean catalog(ItemStack stack){return ChipJournal.isChip(stack)&&stack.hasTagCompound()&&"catalog".equals(stack.getTagCompound().getString("ChipType"));}
 public static final String CIRCUIT_CORE="circuit_builder_core";
 private static final List<String> KNOWN_TOWER=towerDesigns("synthesis_tower",com.vandorlabs.machines.BuilderRecipeCatalog.known("synthesis_tower"));
 public static List<String> known(String machine){
     return "synthesis_tower".equals(machine)?KNOWN_TOWER:com.vandorlabs.machines.BuilderRecipeCatalog.known(machine);
 }
 private static List<String> towerDesigns(String machine,List<String> base){
     if(!"synthesis_tower".equals(machine))return base;
     List<String> result=new ArrayList<>(base);
     result.add(CIRCUIT_CORE);
     return Collections.unmodifiableList(result);
 }
 private static boolean originalMaster(ItemStack stack){
     if(!catalog(stack)||!"Master".equals(stack.getTagCompound().getString("CatalogName"))||stack.getTagCompound().hasKey("CatalogBlock"))return false;
     for(String name:CatalogChipPolicy.MACHINES)if(!stored(stack,name).equals(CatalogChipPolicy.master(name)))return false;
     return true;
 }
 public static List<String> designs(ItemStack stack,String machine){
     List<String> saved=stored(stack,machine);
     return "synthesis_tower".equals(machine)&&!saved.contains(CIRCUIT_CORE)&&originalMaster(stack)?towerDesigns(machine,saved):saved;
 }
 private static List<String> stored(ItemStack stack,String machine){if(!catalog(stack)||!CatalogChipPolicy.machine(machine))return Collections.emptyList();NBTTagCompound payload=stack.getTagCompound().getCompoundTag("Catalog");if(payload.getInteger("Version")!=CatalogChipPolicy.VERSION)return Collections.emptyList();NBTTagCompound designs=payload.getCompoundTag("Designs");if(!designs.hasKey(machine,9))return Collections.emptyList();NBTTagList list=designs.getTagList(machine,8);if(list.tagCount()>CatalogChipPolicy.MAX_DESIGNS)return Collections.emptyList();LinkedHashSet<String> result=new LinkedHashSet<>();for(int i=0;i<list.tagCount();i++){String id=list.getStringTagAt(i);if(!CatalogChipPolicy.valid(id))return Collections.emptyList();result.add(id);}return Collections.unmodifiableList(new ArrayList<>(result));}
 public static List<String> designs(ItemStack stack){LinkedHashSet<String> all=new LinkedHashSet<>();for(String machine:CatalogChipPolicy.MACHINES)all.addAll(designs(stack,machine));return Collections.unmodifiableList(new ArrayList<>(all));}
 public static ItemStack masterStack(){ItemStack stack=new ItemStack(ModItems.DATA_CHIP);NBTTagCompound tag=new NBTTagCompound(),payload=new NBTTagCompound(),designs=new NBTTagCompound();tag.setString("ChipType","catalog");tag.setString("CatalogName","Master");payload.setInteger("Version",CatalogChipPolicy.VERSION);for(String machine:CatalogChipPolicy.MACHINES){NBTTagList list=new NBTTagList();for(String id:towerDesigns(machine,CatalogChipPolicy.master(machine)))list.appendTag(new NBTTagString(id));designs.setTag(machine,list);}payload.setTag("Designs",designs);tag.setTag("Catalog",payload);stack.setTagCompound(tag);return stack;}
 private CatalogChipData(){}
}
