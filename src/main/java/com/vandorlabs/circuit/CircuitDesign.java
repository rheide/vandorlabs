package com.vandorlabs.circuit;

import com.vandorlabs.items.ModItems;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.util.ResourceLocation;

/** One editable layer of placement states, nested layouts and intentional container samples. */
public final class CircuitDesign {
    public static final String KEY="CircuitDesign";
    private final NBTTagCompound[] cells=new NBTTagCompound[256];
    private final IBlockState[] states=new IBlockState[256];
    private long revision;
    private final byte[] ports=new byte[4];
    public static final int NAME_LIMIT=48;
    private String name="";
    public String name(){return name;}
    public void rename(String value){
        String clean=net.minecraft.util.ChatAllowedCharacters.filterAllowedCharacters(value).trim();
        name=clean.substring(0,Math.min(clean.length(),NAME_LIMIT));
    }
    public enum Port {
        BOTH("Both",0xc64035), INPUT("Input",0x39c6e5), OUTPUT("Output",0xf3ae42), MULTIPLEXED("Multiplexed",0xa878ed);
        public final String label;
        public final int color;
        Port(String label,int color){this.label=label;this.color=color;}
    }
    private static final Port[] MODES=Port.values();
    public Port port(int side){return MODES[ports[side]];}
    public boolean mux(int side){return port(side)==Port.MULTIPLEXED;}
    public int pins(int side){return mux(side)?8:1;}
    public boolean hasBus(){return mux(0)||mux(1)||mux(2)||mux(3);}
    public boolean hasPortSettings(){for(byte port:ports)if(port!=0)return true;return false;}
    public void cyclePort(int side,int step){
        ports[side]=(byte)Math.floorMod(ports[side]+step,MODES.length);
        revision++;
    }
    NBTTagCompound cell(int i){return cells[i]==null?new NBTTagCompound():cells[i];}
    net.minecraft.util.EnumFacing top(int i){return cell(i).hasKey("Top")?net.minecraft.util.EnumFacing.getFront(cell(i).getByte("Top")):net.minecraft.util.EnumFacing.NORTH;}
    void orient(int i,net.minecraft.util.EnumFacing facing){cells[i].setByte("Top",(byte)facing.getIndex());revision++;}
    void stock(int index,ItemStack sample){
        cells[index].setTag("Sample",sample.writeToNBT(new NBTTagCompound()));revision++;
    }
    void tune(int i,ItemStack remote){
        if(!com.vandorlabs.items.ItemRedstoneTransmitter.valid(remote))return;
        com.vandorlabs.redstone.ChannelData.write(cells[i],com.vandorlabs.items.ItemRedstoneTransmitter.channels(remote));
        cells[i].setInteger("Range",com.vandorlabs.items.ItemRedstoneTransmitter.range(remote));revision++;
    }
    private long pathRevision=-1;
    private int[] path;
    public int[] etchPath(){
        if(pathRevision!=revision){
            int[] pixels=new int[256];int count=0;
            for(int row=0;row<16;row++)for(int col=0;col<16;col++){
                int pixel=row*16+((row&1)==0?col:15-col);
                if(cells[pixel]!=null)pixels[count++]=pixel;
            }
            path=java.util.Arrays.copyOf(pixels,count);
            pathRevision=revision;
        }
        return path;
    }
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
        return states[i]==null?Blocks.AIR.getDefaultState():states[i];
    }
    public NBTTagCompound nested(int i){return cells[i]!=null && cells[i].hasKey(KEY,10)?cells[i].getCompoundTag(KEY):null;}
    public boolean put(int index,IBlockState state,ItemStack stack){
        if(cells[index]!=null)return false;
        NBTTagCompound cell=NBTUtil.writeBlockState(new NBTTagCompound(),state);
        if(state.getBlock() instanceof CircuitBlock && stack.hasTagCompound() && stack.getTagCompound().hasKey(KEY,10))
            cell.setTag(KEY,stack.getTagCompound().getCompoundTag(KEY).copy());
        if(CircuitWorld.storesSettings(state.getBlock()) && stack.hasTagCompound() && stack.getTagCompound().hasKey("BlockEntityTag",10))
            cell.setTag("Settings",stack.getTagCompound().getCompoundTag("BlockEntityTag").copy());
        cells[index]=cell;states[index]=state;revision++;
        return true;
    }
    boolean changeState(int index,IBlockState next){
        if(states[index]==null||states[index]==next||next.getBlock()!=states[index].getBlock())return false;
        NBTUtil.writeBlockState(cells[index],next);states[index]=next;revision++;return true;
    }
    public boolean erase(int i){boolean occupied=cells[i]!=null;cells[i]=null;states[i]=null;if(occupied)revision++;return occupied;}
    public NBTTagCompound write(){
        NBTTagCompound tag=new NBTTagCompound();
        NBTTagList list=new NBTTagList();
        for(int i=0;i<cells.length;i++)if(cells[i]!=null){
            NBTTagCompound entry=cells[i].copy();entry.setByte("Pixel",(byte)i);list.appendTag(entry);
        }
        tag.setTag("Cells",list);
        if(!name.isEmpty())tag.setString("Name",name);
        if(hasPortSettings())tag.setByteArray("Ports",ports.clone());
        return tag;
    }
    public void read(NBTTagCompound tag){
        rename(tag.getString("Name"));
        revision++;java.util.Arrays.fill(cells,null);java.util.Arrays.fill(states,null);
        byte[] saved=tag.getByteArray("Ports");
        for(int i=0;i<ports.length;i++)ports[i]=i<saved.length&&saved[i]>=0&&saved[i]<MODES.length?saved[i]:0;
        NBTTagList list=tag.getTagList("Cells",10);
        for(int j=0;j<Math.min(256,list.tagCount());j++){
            NBTTagCompound entry=list.getCompoundTagAt(j);
            int index=entry.getByte("Pixel")&255;cells[index]=entry.copy();states[index]=NBTUtil.readBlockState(entry);
        }
    }
    public void store(ItemStack stack){
        stack.setTagInfo(KEY,write());
        if(!name.isEmpty()&&stack.getItem() instanceof CircuitItem)stack.setStackDisplayName(name);
    }
    public ItemStack product(){
        if(empty())return ItemStack.EMPTY;
        ItemStack stack=new ItemStack(Item.REGISTRY.getObject(new ResourceLocation("vandorlabs:circuit")));
        store(stack);return stack;
    }
}
