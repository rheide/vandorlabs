package com.vandorlabs.blocks;

import com.vandorlabs.tiles.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Reserved model cells have no inventory form; break the core to recover the frame. */
public final class BlockConstructorPart extends BlockVandor {
    public BlockConstructorPart(){super("constructor_part");setCreativeTab(null);setHardness(5);setResistance(10);setLightOpacity(0);}
    @Override public boolean removedByPlayer(IBlockState state,World world,BlockPos pos,net.minecraft.entity.player.EntityPlayer player,boolean harvest){
        if(!world.isRemote){TileEntity raw=world.getTileEntity(pos);if(raw instanceof TileEntityConstructorPart){TileEntity core=world.getTileEntity(((TileEntityConstructorPart)raw).owner());if(core instanceof TileEntityConstructor)((TileEntityConstructor)core).dismantle();}
            IBlockState restored=world.getBlockState(pos);if(!player.capabilities.isCreativeMode&&!world.isAirBlock(pos))restored.getBlock().dropBlockAsItem(world,pos,restored,0);
        }
        return world.setBlockToAir(pos);
    }
    @Override public boolean isOpaqueCube(IBlockState state){return false;}
    private TileEntityConstructor controller(World world,BlockPos pos){TileEntity raw=world.getTileEntity(pos);if(!(raw instanceof TileEntityConstructorPart))return null;BlockPos owner=((TileEntityConstructorPart)raw).owner();if(!world.isBlockLoaded(owner))return null;TileEntity tile=world.getTileEntity(owner);return tile instanceof TileEntityConstructor&&((TileEntityConstructor)tile).formed()?(TileEntityConstructor)tile:null;}
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,net.minecraft.entity.player.EntityPlayer player,net.minecraft.util.EnumHand hand,net.minecraft.util.EnumFacing side,float x,float y,float z){
        TileEntityConstructor root=controller(world,pos);
        int pixel=root==null?-1:com.vandorlabs.circuit.CircuitWorkbench.pixel(root,pos,side,x,z);
        if(pixel>=0)return com.vandorlabs.circuit.CircuitEditing.click(root,player,hand,pixel,x,z);
        if(root!=null&&root.maxwell()&&!player.isSneaking()){
            com.vandorlabs.container.ContainerMaxwellDrive.open(player,world,pos);
            return true;
        }
        return root!=null&&root.core().activateMachine(world,root.getPos(),world.getBlockState(root.getPos()),player,hand,side,x,y,z);
    }
    // Old saves can still own the five former rim blocks. Keep their saved frames for
    // dismantling, while letting players stand on the deck and aim through those cells.
    @Override public net.minecraft.util.math.AxisAlignedBB getBoundingBox(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos){
        if(!(world instanceof World))return FULL_BLOCK_AABB;
        TileEntityConstructor root=controller((World)world,pos);
        if(root==null || !root.circuitBuilder() || pos.getY()==root.getPos().getY())return FULL_BLOCK_AABB;
        switch(root.facing()){
            case NORTH:return new net.minecraft.util.math.AxisAlignedBB(0,0,0,1,1,.75);
            case EAST:return new net.minecraft.util.math.AxisAlignedBB(.25,0,0,1,1,1);
            case SOUTH:return new net.minecraft.util.math.AxisAlignedBB(0,0,.25,1,1,1);
            default:return new net.minecraft.util.math.AxisAlignedBB(0,0,0,.75,1,1);
        }
    }
    private boolean openDeck(World world,BlockPos pos){
        TileEntityConstructor root=controller(world,pos);
        if(root==null||!root.circuitBuilder()||pos.getY()==root.getPos().getY())return false;
        BlockPos console=root.cell(1,1,0);
        return root.facing().getAxis()==net.minecraft.util.EnumFacing.Axis.Z?pos.getZ()!=console.getZ():pos.getX()!=console.getX();
    }
    @Override public net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos){
        return world instanceof World&&openDeck((World)world,pos)?NULL_AABB:super.getCollisionBoundingBox(state,world,pos);
    }
    @Override public net.minecraft.util.math.RayTraceResult collisionRayTrace(IBlockState state,World world,BlockPos pos,net.minecraft.util.math.Vec3d start,net.minecraft.util.math.Vec3d end){
        return openDeck(world,pos)?null:super.collisionRayTrace(state,world,pos,start,end);
    }
    @Override public void neighborChanged(IBlockState state,World world,BlockPos pos,net.minecraft.block.Block block,BlockPos from){TileEntityConstructor root=controller(world,pos);if(root!=null)root.sampleInput(pos);}
    @Override public int getStrongPower(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos,net.minecraft.util.EnumFacing side){return 0;}
    @Override public boolean canProvidePower(IBlockState state){return false;}
    @Override public int getWeakPower(IBlockState state,net.minecraft.world.IBlockAccess access,BlockPos pos,net.minecraft.util.EnumFacing side){return 0;}
    @Override public boolean isSideSolid(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos,net.minecraft.util.EnumFacing side){return ConstructorWallSupport.solid(world,pos);}
    @Override public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(net.minecraft.world.IBlockAccess world,IBlockState state,BlockPos pos,net.minecraft.util.EnumFacing side){return ConstructorWallSupport.solid(world,pos)?net.minecraft.block.state.BlockFaceShape.SOLID:net.minecraft.block.state.BlockFaceShape.UNDEFINED;}
    @Override public boolean isFullCube(IBlockState state){return false;}
    @Override public boolean hasTileEntity(IBlockState state){return true;}
    @Override public TileEntity createTileEntity(World world,IBlockState state){return new TileEntityConstructorPart();}
    @Override public net.minecraft.item.Item getItemDropped(IBlockState state,java.util.Random random,int fortune){return net.minecraft.init.Items.AIR;}
    @Override public void breakBlock(World world,BlockPos pos,IBlockState state){
        TileEntity raw=world.getTileEntity(pos);if(raw instanceof TileEntityConstructorPart){BlockPos owner=((TileEntityConstructorPart)raw).owner();if(world.isBlockLoaded(owner)){TileEntity core=world.getTileEntity(owner);if(core instanceof TileEntityConstructor)((TileEntityConstructor)core).dismantle();}}
        super.breakBlock(world,pos,state);
    }
}
