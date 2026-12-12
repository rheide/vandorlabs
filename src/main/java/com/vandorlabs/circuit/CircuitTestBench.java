package com.vandorlabs.circuit;

import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Temporary, isolated redstone preview. Never run inventories or wireless devices on the workbench. */
public final class CircuitTestBench {
    private int inputs,outputs;
    private long revision=-1,releaseUntil;
    private CircuitWorld world;
    private int[] changes=new int[0];
    private CircuitDesign display;

    public boolean pressed(int edge){return (inputs&(1<<edge))!=0;}
    public boolean powered(int edge){return (outputs&(1<<edge))!=0;}
    public CircuitDesign display(CircuitDesign design){return display==null?design:display;}

    void toggle(TileEntityConstructor tile,int edge){
        if(tile.circuitBoard.port(edge)==CircuitDesign.Port.OUTPUT)return;
        inputs^=1<<edge;
        // Let repeaters and inverted outputs respond to the final falling edge.
        if(inputs==0)releaseUntil=tile.getWorld().getTotalWorldTime()+200;
        tick(tile);
    }
    private void sync(TileEntityConstructor tile){
        IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        tile.getWorld().notifyBlockUpdate(tile.getPos(),state,state,2);
    }
    public void close(){
        if(world!=null)world.close();
        world=null;display=null;revision=-1;inputs=outputs=0;changes=new int[0];
    }
    private void start(TileEntityConstructor tile){
        if(world!=null)world.close();
        CircuitTile owner=new CircuitTile();
        owner.setWorld(tile.getWorld());owner.setPos(tile.getPos());
        world=new CircuitWorld(owner);
        revision=tile.circuitBoard.revision();
        for(int side=0;side<4;side++)if(tile.circuitBoard.port(side)==CircuitDesign.Port.OUTPUT)inputs&=~(1<<side);
        for(int cell:tile.circuitBoard.etchPath()){
            IBlockState state=tile.circuitBoard.state(cell);
            Block b=state.getBlock();
            if(!(b==Blocks.REDSTONE_WIRE||b==Blocks.REDSTONE_BLOCK||b instanceof BlockRedstoneTorch
                    ||b instanceof BlockRedstoneDiode||b instanceof BlockRedstoneLight||b instanceof BlockObserver
                    ||b instanceof BlockLever||b instanceof BlockButton))
                state=state.isNormalCube()?Blocks.STONE.getDefaultState():Blocks.GLASS.getDefaultState();
            owner.design.put(cell,state,ItemStack.EMPTY);
        }
        world.initialize(owner.design,new NBTTagCompound());
    }
    public void tick(TileEntityConstructor tile){
        if(inputs==0&&world==null)return;
        if((inputs==0&&tile.getWorld().getTotalWorldTime()>=releaseUntil)||tile.processing()||!tile.formed()){
            if(world!=null||inputs!=0){close();sync(tile);}
            return;
        }
        CircuitDesign design=tile.circuitBoard;
        if(world==null||revision!=design.revision())start(tile);
        for(int side=0;side<4;side++)
            world.input(side,pressed(side)&&design.port(side)!=CircuitDesign.Port.OUTPUT?15:0);
        world.advance();
        if(!world.takeChanges())return;
        outputs=0;
        for(int i=0;i<4;i++)
            if(design.port(i)!=CircuitDesign.Port.INPUT&&world.output(i)>0)outputs|=1<<i;
        int[] stateIds=new int[256];
        int n=0;
        for(int cell:design.etchPath()){
            IBlockState state=world.getBlockState(CircuitWorld.position(cell));
            if(state!=design.state(cell)&&state.getBlock()!=Blocks.STONE&&state.getBlock()!=Blocks.GLASS)
                stateIds[n++]=(Block.getStateId(state)<<8)|cell;
        }
        changes=java.util.Arrays.copyOf(stateIds,n);
        sync(tile);
    }

    public void writePreview(NBTTagCompound tag){
        if(world==null)return;
        tag.setByte("TestInputs",(byte)inputs);tag.setByte("TestOutputs",(byte)outputs);
        tag.setIntArray("TestCells",changes);
    }
    public void readPreview(NBTTagCompound tag,CircuitDesign design){
        inputs=tag.getByte("TestInputs");outputs=tag.getByte("TestOutputs");
        display=null;
        if(!tag.hasKey("TestCells"))return;
        display=new CircuitDesign();display.read(design.write());
        for(int entry:tag.getIntArray("TestCells")){
            int cell=entry&255;
            display.erase(cell);display.put(cell,Block.getStateById(entry>>>8),ItemStack.EMPTY);
        }
    }
}
