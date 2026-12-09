package com.vandorlabs.circuit;

import com.vandorlabs.items.ModItems;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.util.ResourceLocation;

/** One editable layer. Designs carry placement states, never copies of an item's inventory. */
public final class CircuitDesign {
    public static final String KEY="CircuitDesign";
    private final NBTTagCompound[] cells=new NBTTagCompound[256];
    private long revision;
    public long revision(){return revision;}
    public static boolean chip(ItemStack stack){
        return stack.getItem()==ModItems.DATA_CHIP && "circuit".equals(com.vandorlabs.items.ItemDesignToken.chipType(stack));
    }
    public static ItemStack blankChip(){
        ItemStack stack=new ItemStack(ModItems.DATA_CHIP);
        NBTTagCompound tag=new NBTTagCompound();
        tag.setString("ChipType","circuit");
        stack.setTagCompound(tag);
        return stack;
    }
    public boolean empty(){for(NBTTagCompound cell:cells)if(cell!=null)return false;return true;}
    public IBlockState state(int i){
        NBTTagCompound cell=cells[i];
        return cell==null?Blocks.AIR.getDefaultState():NBTUtil.readBlockState(cell);
    }
    public NBTTagCompound nested(int i){return cells[i]!=null && cells[i].hasKey(KEY,10)?cells[i].getCompoundTag(KEY):null;}
    public boolean put(int index,IBlockState state,ItemStack stack){
        if(cells[index]!=null)return false;
        NBTTagCompound cell=NBTUtil.writeBlockState(new NBTTagCompound(),state);
        if(state.getBlock() instanceof CircuitBlock && stack.hasTagCompound() && stack.getTagCompound().hasKey(KEY,10))
            cell.setTag(KEY,stack.getTagCompound().getCompoundTag(KEY).copy());
        cells[index]=cell;revision++;
        return true;
    }
    public boolean erase(int i){boolean occupied=cells[i]!=null;cells[i]=null;if(occupied)revision++;return occupied;}
    public NBTTagCompound write(){
        NBTTagCompound tag=new NBTTagCompound();
        NBTTagList list=new NBTTagList();
        for(int i=0;i<cells.length;i++)if(cells[i]!=null){
            NBTTagCompound entry=cells[i].copy();entry.setByte("Pixel",(byte)i);list.appendTag(entry);
        }
        tag.setTag("Cells",list);
        return tag;
    }
    public void read(NBTTagCompound tag){
        revision++;java.util.Arrays.fill(cells,null);
        NBTTagList list=tag.getTagList("Cells",10);
        for(int j=0;j<Math.min(256,list.tagCount());j++){
            NBTTagCompound entry=list.getCompoundTagAt(j);
            cells[entry.getByte("Pixel")&255]=entry.copy();
        }
    }
    public void store(ItemStack stack){stack.setTagInfo(KEY,write());}
    public ItemStack product(){
        if(empty())return ItemStack.EMPTY;
        ItemStack stack=new ItemStack(Item.REGISTRY.getObject(new ResourceLocation("vandorlabs:circuit")));
        store(stack);return stack;
    }
}
