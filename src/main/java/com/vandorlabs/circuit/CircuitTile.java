package com.vandorlabs.circuit;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3i;

public final class CircuitTile extends TileEntity implements net.minecraft.util.ITickable {
    /** Range checks for nested wireless components use the physical plate's location. */
    public static CircuitTile enclosingPlate(net.minecraft.world.World world) {
        return world instanceof CircuitWorld ? ((CircuitWorld) world).physical() : null;
    }
    public final CircuitDesign design=new CircuitDesign();
    public EnumFacing top=EnumFacing.NORTH;
    private int[] outputs=new int[4];
    private final int[] buses=new int[4];
    private CircuitWorld simulation;
    boolean accepts(EnumFacing direction){
        for(int i=0;i<4;i++)if(design.mux(i)&&edge(i)==direction)return true;
        return false;
    }
    int bus(EnumFacing direction){
        for(int i=0;i<4;i++)if(design.mux(i)&&edge(i)==direction)return buses[i];
        return 0;
    }
    private int incoming(net.minecraft.util.math.BlockPos neighbor,EnumFacing side){
        TileEntity peer=world.getTileEntity(neighbor);
        if(peer instanceof CircuitTile && ((CircuitTile)peer).normal()==normal())
            return ((CircuitTile)peer).bus(side.getOpposite());
        if(peer instanceof MultiplexerTile)return ((MultiplexerTile)peer).input(normal(),side.getOpposite());
        return 0;
    }
    private PassiveCircuit passive;
    private final int[] inputs=new int[4];
    private boolean sampling;
    private EnumFacing readingEdge;
    private final boolean[] dustNeighbor=new boolean[4];
    private NBTTagCompound pending=new NBTTagCompound();
    private boolean dirty=true,ready;
    public void onLoad(){com.vandorlabs.tiles.DeferredTileLoad.schedule(this,()->{ready=true;dirty=true;});}
    public void invalidate(){close();super.invalidate();}
    public void onChunkUnload(){if(simulation!=null)pending=simulation.save();close();super.onChunkUnload();}
    private void close(){passive=null;if(simulation!=null){CircuitWorld previous=simulation;simulation=null;previous.close();}}
    public void update(){
        if(world==null||world.isRemote||(!ready&&!(world instanceof CircuitWorld)))return;
        if(passive==null && simulation==null){
            if(design.empty())return;
            passive=design.hasBus()?null:PassiveCircuit.compile(design);
            if(passive==null){simulation=new CircuitWorld(this);simulation.initialize(design,pending);}
            pending=new NBTTagCompound();dirty=true;
        }
        if(dirty||design.hasBus())sample();
        if(passive!=null)return;
        simulation.advance();
        if(simulation.takeChanges())publishOutputs();
    }
    private void sample(){
        if(sampling)return;
        boolean ordinary=dirty;
        sampling=true;dirty=false;
        try{
            for(int i=0;i<4;i++){
                if(!ordinary&&!design.mux(i))continue;
                EnumFacing side=edge(i);readingEdge=side;
                net.minecraft.util.math.BlockPos neighbor=pos.offset(side);
                boolean available=world instanceof CircuitWorld||world.isBlockLoaded(neighbor);
                if(design.mux(i)){
                    simulation.busInput(i,available?incoming(neighbor,side):0);
                    continue;
                }
                dustNeighbor[i]=available&&world.getBlockState(neighbor).getBlock()==net.minecraft.init.Blocks.REDSTONE_WIRE;
                int level=available && design.port(i)!=CircuitDesign.Port.OUTPUT?world.getRedstonePower(neighbor,side):0;
                inputs[i]=dustNeighbor[i]?Math.max(0,level-1):level;
                if(simulation!=null)simulation.input(i,level,dustNeighbor[i],available&&world.getBlockState(neighbor).getBlock() instanceof net.minecraft.block.BlockRedstoneDiode);
            }
            readingEdge=null;
            if(passive!=null)publishOutputs();
        }finally{readingEdge=null;sampling=false;}
    }
    private void publishOutputs(){
        boolean changed=false;
        for(int i=0;i<4;i++){
            if(design.mux(i)){buses[i]=simulation.busOutput(i);continue;}
            int next=design.port(i)==CircuitDesign.Port.INPUT?0:passive==null?simulation.output(i):passive.output(i,inputs,dustNeighbor[i]);if(next!=outputs[i]){outputs[i]=next;changed=true;}}
        if(changed){markDirty();world.notifyNeighborsOfStateChange(pos,getBlockType(),true);}
    }
    public EnumFacing normal(){return world.getBlockState(pos).getValue(CircuitBlock.NORMAL);}
    public EnumFacing edge(int i){
        if(i==0)return top;if(i==2)return top.getOpposite();
        EnumFacing right=rightEdge(normal(),top);
        return i==1?right:right.getOpposite();
    }
    static EnumFacing rightEdge(EnumFacing normal,EnumFacing top){
        Vec3i right=top.getDirectionVec().crossProduct(normal.getDirectionVec());
        return EnumFacing.getFacingFromVector(right.getX(),right.getY(),right.getZ());
    }
    public int power(EnumFacing side){if(readingEdge==side)return 0;for(int i=0;i<4;i++)if(edge(i)==side && !design.mux(i) && design.port(i)!=CircuitDesign.Port.INPUT)return outputs[i];return 0;}
    public void changed(){dirty=true;if((passive!=null||simulation!=null)&&!world.isRemote&&!sampling){sample();if(simulation!=null&&simulation.takeChanges())publishOutputs();}}
    void place(EnumFacing facing,ItemStack stack){
        top=facing;
        if(stack.hasTagCompound())design.read(stack.getTagCompound().getCompoundTag(CircuitDesign.KEY));
        markDirty();world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),3);changed();
    }
    boolean activate(double x,double y,double z,net.minecraft.entity.player.EntityPlayer player){
        if(simulation==null)return false;
        net.minecraft.util.math.Vec3d d=new net.minecraft.util.math.Vec3d(x-.5,y-.5,z-.5);
        double col=Math.max(0,Math.min(15.999999,16*(.5+8./7*d.dotProduct(new net.minecraft.util.math.Vec3d(edge(1).getDirectionVec())))));
        double row=Math.max(0,Math.min(15.999999,16*(.5+8./7*d.dotProduct(new net.minecraft.util.math.Vec3d(edge(2).getDirectionVec())))));
        boolean used=simulation.activate((int)row*16+(int)col,col-(int)col,row-(int)row,player);
        if(used&&simulation.takeChanges())publishOutputs();return used;
    }
    public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);close();java.util.Arrays.fill(buses,0);pending=tag.getCompoundTag("Runtime");dirty=true;top=EnumFacing.getFront(tag.getByte("Top"));design.read(tag.getCompoundTag(CircuitDesign.KEY));
        int[] saved=tag.getIntArray("Outputs");outputs=saved.length==4?saved:new int[4];
    }
    public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);tag.setByte("Top",(byte)top.getIndex());tag.setTag(CircuitDesign.KEY,design.write());tag.setIntArray("Outputs",outputs);if(simulation!=null||!pending.hasNoTags())tag.setTag("Runtime",simulation!=null?simulation.save():pending.copy());return tag;
    }
    public NBTTagCompound getUpdateTag(){NBTTagCompound tag=super.writeToNBT(new NBTTagCompound());tag.setByte("Top",(byte)top.getIndex());tag.setTag(CircuitDesign.KEY,design.write());return tag;}
    public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    public void onDataPacket(NetworkManager manager,SPacketUpdateTileEntity packet){readFromNBT(packet.getNbtCompound());}
}
