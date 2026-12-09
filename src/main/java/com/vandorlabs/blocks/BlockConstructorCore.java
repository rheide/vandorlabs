package com.vandorlabs.blocks;

import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Creative-only assembly seed. The complete model is drawn once by the formed core. */
public final class BlockConstructorCore extends BlockVandorDirectional {
    public static final PropertyBool FORMED=PropertyBool.create("formed");
    public final String design;public final int width,height,depth;public static final int DEPTH=3;
    public BlockConstructorCore(String design,int width,int height){this(FrameMachineDesign.get(design));}
    public BlockConstructorCore(FrameMachineDesign spec){super(spec.block);this.design=spec.design;this.width=spec.width;this.height=spec.height;this.depth=spec.depth;setDefaultState(getDefaultState().withProperty(FORMED,false));}
    public FrameMachineDesign specification(){return FrameMachineDesign.get(design);}
    @Override protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,FACING,FORMED);}
    @Override public IBlockState getStateFromMeta(int meta){return super.getStateFromMeta(meta&3).withProperty(FORMED,(meta&4)!=0);}
    @Override public int getMetaFromState(IBlockState state){return super.getMetaFromState(state)|(state.getValue(FORMED)?4:0);}
    @Override public boolean hasTileEntity(IBlockState state){return true;}
    @Override public TileEntity createTileEntity(World world,IBlockState state){return new TileEntityConstructor();}
    @Override public boolean isOpaqueCube(IBlockState state){return false;}
    @Override public boolean isSideSolid(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos,net.minecraft.util.EnumFacing side){return !state.getValue(FORMED)||ConstructorWallSupport.solid(world,pos);}
    @Override public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(net.minecraft.world.IBlockAccess world,IBlockState state,BlockPos pos,net.minecraft.util.EnumFacing side){return !state.getValue(FORMED)||ConstructorWallSupport.solid(world,pos)?net.minecraft.block.state.BlockFaceShape.SOLID:net.minecraft.block.state.BlockFaceShape.UNDEFINED;}
    @Override public boolean isFullCube(IBlockState state){return false;}
    @Override public int getLightOpacity(IBlockState state){return 0;}
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,EntityPlayer player,EnumHand hand,EnumFacing side,float x,float y,float z){
        if(state.getValue(FORMED)&&"circuit_builder".equals(design)){
            TileEntity raw=world.getTileEntity(pos);
            if(raw instanceof TileEntityConstructor){
                TileEntityConstructor tile=(TileEntityConstructor)raw;
                int pixel=com.vandorlabs.circuit.CircuitWorkbench.pixel(tile,pos,side,x,z);
                if(pixel>=0)return com.vandorlabs.circuit.CircuitEditing.click(tile,player,hand,pixel,x,z);
            }
        }
        return activateMachine(world,pos,state,player,hand,side,x,y,z);
    }
    boolean activateMachine(World world,BlockPos pos,IBlockState state,EntityPlayer player,EnumHand hand,EnumFacing side,float x,float y,float z){
        if(state.getValue(FORMED)&&com.vandorlabs.drives.MaxwellEngine.DESIGN.equals(design)&&!player.isSneaking()){
            com.vandorlabs.container.ContainerMaxwellDrive.open(player,world,pos);
            return true;
        }
        TileEntity early=world.getTileEntity(pos);if(state.getValue(FORMED)&&early instanceof TileEntityConstructor&&((TileEntityConstructor)early).digitizing()&&((TileEntityConstructor)early).enclosureHit(player)&&player.getHeldItem(hand).getItem() instanceof net.minecraft.item.ItemBlock){if(!world.isRemote&&!((TileEntityConstructor)early).placeDigitizeSample(player,hand))player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("Insert one supported block while the Digitizer is idle."),true);return true;}
        if(state.getValue(FORMED)&&ConstructorWallSupport.solid(world,pos)&&player.getHeldItem(hand).getItem() instanceof net.minecraft.item.ItemBlock)return false;
        if(!world.isRemote){TileEntityConstructor tile=(TileEntityConstructor)world.getTileEntity(pos);
            if(state.getValue(FORMED)&&tile.observer()&&!player.isSneaking()){
                player.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_TOKEN_SLOT,world,pos.getX(),pos.getY(),pos.getZ());
                return true;
            }
            if(state.getValue(FORMED)&&tile.observer()&&player.getHeldItem(hand).getItem()==com.vandorlabs.items.ModItems.DATA_CHIP){player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("This observer has no chip slot."),true);return true;}
            if(state.getValue(FORMED)&&tile.builder()&&!player.isSneaking()){
                if(tile.synthesisModuleInteraction(player,hand))return true;
                if(tile.mount()!=null&&tile.mount().hit(player))return TokenSlotInteractions.activate(tile,player,hand);
                if(!tile.takeCompletedCore(player,hand))player.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_SYNTHESIS_TOWER,world,pos.getX(),pos.getY(),pos.getZ());return true;
            }
            if(state.getValue(FORMED) && tile.mount()!=null && (tile.mount().hit(player)||tile.accepts(player.getHeldItem(hand))))return TokenSlotInteractions.activate(tile,player,hand);
            if(state.getValue(FORMED) && player.isSneaking())tile.dismantle();else if(!state.getValue(FORMED) && !tile.assemble())player.sendStatusMessage(new net.minecraft.util.text.TextComponentString((tile.maxwell()?"Maxwell Drive frame":width+" x "+depth+" x "+height+" frame")+": "+tile.assemblyProblem()),true);
            else if(state.getValue(FORMED)&&specification().state_models!=null){tile.cycleActivity();player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("Activity: "+specification().stateLabel(tile.activity())),true);}
        }return true;
    }
    @Override public void breakBlock(World world,BlockPos pos,IBlockState state){TileEntity tile=world.getTileEntity(pos);if(tile instanceof TileEntityConstructor)((TileEntityConstructor)tile).dismantle(state);TokenSlotInteractions.drop(world,pos);super.breakBlock(world,pos,state);}
    @Override public int damageDropped(IBlockState state){return 0;}
    @Override public void updateTick(World world,BlockPos pos,IBlockState state,java.util.Random random){TokenSlotInteractions.tick(world,pos);}
    @Override public boolean canProvidePower(IBlockState state){return false;}
    @Override public void neighborChanged(IBlockState state,World world,BlockPos pos,Block block,BlockPos from){TileEntity raw=world.getTileEntity(pos);if(raw instanceof TileEntityConstructor)((TileEntityConstructor)raw).sampleInput(pos);}
    @Override public int getStrongPower(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos,EnumFacing side){return 0;}
    @Override public int getWeakPower(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos,EnumFacing side){return 0;}
}
