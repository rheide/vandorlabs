package com.vandorlabs.blocks;

import com.vandorlabs.GuiHandler;
import com.vandorlabs.VandorLabs;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.SpaceDoorControlPanel;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class BlockConfigurableSpaceDoor extends BlockSpaceDoor {
    private static final ThreadLocal<Integer> PLACEMENT_DEPTH = new ThreadLocal<>();

    @Override protected net.minecraft.block.state.BlockStateContainer createBlockState() {
        return new net.minecraftforge.common.property.ExtendedBlockState(this,
                new net.minecraft.block.properties.IProperty<?>[]{FACING,HALF,OPEN,HINGE,POWERED,PAIRED},
                new net.minecraftforge.common.property.IUnlistedProperty<?>[]{DoorChunkState.PROPERTY});
    }

    /** Prepared door glass is drawn with the translucent terrain layer. */
    @Override public boolean canRenderInLayer(IBlockState state,net.minecraft.util.BlockRenderLayer layer){
        // The same choice as the client-only getBlockLayer, without referencing it from common code.
        return layer==(cutout?net.minecraft.util.BlockRenderLayer.CUTOUT:net.minecraft.util.BlockRenderLayer.SOLID)
                ||layer==net.minecraft.util.BlockRenderLayer.TRANSLUCENT;
    }
    /** A door at rest carries its prepared geometry into the chunk build; see {@link DoorChunkState}. */
    @Override public IBlockState getExtendedState(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos) {
        if(!(state instanceof net.minecraftforge.common.property.IExtendedBlockState)
                ||state.getValue(HALF)!=BlockDoor.EnumDoorHalf.LOWER)return state;
        TileEntity raw=world.getTileEntity(pos);
        if(raw==null||raw.getClass()!=TileEntitySpaceDoor.class&&raw.getClass()!=com.vandorlabs.tiles.TileEntityLargeProgrammableDoor.class)return state;
        DoorChunkState prepared=((TileEntitySpaceDoor)raw).chunkState;
        if(prepared==null||prepared.mesh==null||!prepared.matches(state))return state;
        prepared.emitted();
        return ((net.minecraftforge.common.property.IExtendedBlockState)state).withProperty(DoorChunkState.PROPERTY,prepared.lit(WallChunkState.buildLight(world,pos)));
    }
    @Override public int getPackedLightmapCoords(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos){
        if(state instanceof net.minecraftforge.common.property.IExtendedBlockState){
            DoorChunkState prepared=((net.minecraftforge.common.property.IExtendedBlockState)state).getValue(DoorChunkState.PROPERTY);
            if(prepared!=null&&prepared.light>=0)return prepared.light;
        }
        return super.getPackedLightmapCoords(state,world,pos);
    }

    @Override public IBlockState getStateForPlacement(World world, BlockPos pos,
            EnumFacing side, float hitX, float hitY, float hitZ, int meta,
            EntityLivingBase placer, EnumHand hand) {
        EnumFacing front = placer.getHorizontalFacing().getOpposite();
        PLACEMENT_DEPTH.set(PanelDepth.fromHit(front, hitX, hitZ));
        return super.getStateForPlacement(world, pos, side, hitX, hitY, hitZ,
                meta, placer, hand);
    }
    @Override protected boolean canToggleByHand(World world,BlockPos lowerPos) {
        TileEntity raw=world.getTileEntity(lowerPos);
        return !(raw instanceof TileEntitySpaceDoor)
                || ((TileEntitySpaceDoor)raw).securityMode()==0&&((TileEntitySpaceDoor)raw).getTrigger()==SpaceDoorData.TRIGGER_DISABLED;
    }
    @Override public void updateRedstoneState(World world,BlockPos pos,IBlockState state) {
        BlockPos lower=state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER?pos.down():pos;
        TileEntity raw=world.getTileEntity(lower);
        if (!(raw instanceof TileEntitySpaceDoor)) { super.updateRedstoneState(world,pos,state); return; }
        TileEntitySpaceDoor tile=(TileEntitySpaceDoor)raw;
        boolean powered=com.vandorlabs.redstone.LoadedRedstonePower.isPowered(world,lower)
                || com.vandorlabs.redstone.LoadedRedstonePower.isPowered(world,lower.up())
                || tile.isChannelSignalPowered();
        boolean open=tile.securityMode()>0?tile.securityOpen():tile.getTrigger()==SpaceDoorData.TRIGGER_DISABLED
                ?world.getBlockState(lower).getValue(OPEN)
                :SpaceDoorData.openForSignal(tile.getTrigger(),powered);
        if (getActualState(state,world,pos).getValue(POWERED)!=powered
                || world.getBlockState(lower).getValue(OPEN)!=open)
            setPowered(world,pos,state,powered,open);
    }
    public BlockConfigurableSpaceDoor(String name,boolean sliding,BlockDetailedDoor paired) {
        super(name,sliding,true,paired);
    }
    @Override public TileEntity createTileEntity(World world,IBlockState state) {
        TileEntitySpaceDoor tile=new TileEntitySpaceDoor();
        if (isSlidingModel()) tile.configure(tile.getDesign(),tile.getDetail(),tile.isFramed(),0,true,true);
        return tile;
    }
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,EntityPlayer player,
            EnumHand hand,EnumFacing face,float x,float y,float z) {
        BlockPos securityRoot=state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER?pos.down():pos;
        TileEntity securityRaw=world.getTileEntity(securityRoot);
        if(securityRaw instanceof TileEntitySpaceDoor&&((TileEntitySpaceDoor)securityRaw).securityMode()>0&&!player.isSneaking()&&player.getHeldItem(hand).getItem()!=com.vandorlabs.items.ModItems.CONFIGURIZER){
            if(hitControlPanel(world,pos,state,face,x,y,z)||((TileEntitySpaceDoor)securityRaw).holdingCredential(player,hand))return ((TileEntitySpaceDoor)securityRaw).useSecurity(player,hand,((TileEntitySpaceDoor)securityRaw).readerIndex(new Vec3d(pos.getX()+x,pos.getY()+y,pos.getZ()+z)));return true;
        }
        if (hand != EnumHand.MAIN_HAND || !player.capabilities.isCreativeMode
                || (!player.isSneaking() && !hitControlPanel(world,pos,state,face,x,y,z)))
            return super.onBlockActivated(world,pos,getActualState(state,world,pos),
                    player,hand,face,x,y,z);
        BlockPos lower=state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER?pos.down():pos;
        if (!world.isRemote) player.openGui(VandorLabs.instance,GuiHandler.GUI_SPACE_DOOR,world,
                lower.getX(),lower.getY(),lower.getZ());
        return true;
    }
    protected boolean hitControlPanel(World world,BlockPos pos,IBlockState state,
            EnumFacing face,float x,float y,float z) {
        boolean upper=state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER;
        BlockPos lower=upper?pos.down():pos;
        IBlockState lowerState=world.getBlockState(lower);
        if (lowerState.getBlock()!=this) return false;
        IBlockState actual=getActualState(lowerState,world,lower);
        SpaceDoorControlPanel.Side side=panelSide(world,lower,actual);
        if (side==SpaceDoorControlPanel.Side.NONE) return false;
        EnumFacing front=actual.getValue(FACING);
        if (face!=panelFacing(front,side)) return false;
        double localZ=front==EnumFacing.SOUTH?z:front==EnumFacing.NORTH?1-z
                :front==EnumFacing.EAST?x:1-x;
        TileEntitySpaceDoor tile=settings(state,world,pos);
        return tile!=null && panelContains(tile,localZ,y+(upper?1:0),1);
    }
    public static boolean panelContains(TileEntitySpaceDoor tile,double localZ,double localY,double size){
        return SpaceDoorControlPanel.containsConfigured(tile.isSliding(),tile.getPlacementDepth()==2,tile.panelMode(),tile.securityMode(),tile.positionOffset(),localZ,localY,size);
    }
    @Override public void updateTick(World world,BlockPos pos,IBlockState state,java.util.Random random){TileEntity raw=world.getTileEntity(pos);if(raw instanceof TileEntitySpaceDoor)((TileEntitySpaceDoor)raw).tickReaders();DoorWaterGush.opened(world,pos);}
    @Override public void breakBlock(World world,BlockPos pos,IBlockState state){
        DoorWaterGush.stop(world,state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER?pos.down():pos);
        if(!world.isRemote&&!com.vandorlabs.vehicle.VehicleTransfer.isMutating(world)){TileEntity raw=world.getTileEntity(pos);if(raw instanceof TileEntitySpaceDoor){for(int side=0;side<2;side++){ItemStack token=((TileEntitySpaceDoor)raw).keyReader(side).takeForDrop();if(!token.isEmpty())net.minecraft.inventory.InventoryHelper.spawnItemStack(world,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,token);}}}
        super.breakBlock(world,pos,state);
    }
    public static SpaceDoorControlPanel.Side panelSide(World world,BlockPos lower,IBlockState actual) {
        TileEntity raw=world.getTileEntity(lower);
        if (raw instanceof TileEntitySpaceDoor && !((TileEntitySpaceDoor)raw).hasPanel())
            return SpaceDoorControlPanel.Side.NONE;
        if(raw instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)
            return SpaceDoorControlPanel.side(actual.getValue(HINGE)==BlockDoor.EnumHingePosition.RIGHT,
                    ((TileEntitySpaceDoor)raw).isSliding(),true,false,false);
        EnumFacing front=actual.getValue(FACING);
        boolean sliding=raw instanceof TileEntitySpaceDoor && ((TileEntitySpaceDoor)raw).isSliding();
        SpaceDoorControlPanel.Side side=SpaceDoorControlPanel.side(
                actual.getValue(HINGE)==BlockDoor.EnumHingePosition.RIGHT,
                sliding,actual.getValue(PAIRED),false,false);
        // Neighbours only suppress an otherwise visible pad when BOTH are
        // complete doors. An absent pad, or one free side, needs no more reads.
        if(side==SpaceDoorControlPanel.Side.NONE)return side;
        return hasDoorBeside(world,lower,front.rotateY(),front)
                && hasDoorBeside(world,lower,front.rotateYCCW(),front)
                ?SpaceDoorControlPanel.Side.NONE:side;
    }
    private static boolean hasDoorBeside(World world,BlockPos lower,EnumFacing side,EnumFacing front) {
        BlockPos neighbor=lower.offset(side);
        if (!world.isBlockLoaded(neighbor) || !world.isBlockLoaded(neighbor.up())) return false;
        IBlockState state=world.getBlockState(neighbor);
        return state.getBlock() instanceof BlockConfigurableSpaceDoor
                && state.getValue(HALF)==BlockDoor.EnumDoorHalf.LOWER
                && state.getValue(FACING)==front
                && world.getBlockState(neighbor.up()).getBlock()==state.getBlock();
    }
    private static EnumFacing panelFacing(EnumFacing front,SpaceDoorControlPanel.Side side) {
        return side==SpaceDoorControlPanel.Side.RIGHT?front.rotateY():front.rotateYCCW();
    }
    @Override public RayTraceResult collisionRayTrace(IBlockState state,World world,BlockPos pos,
            Vec3d start,Vec3d end) {
        RayTraceResult door=super.collisionRayTrace(state,world,pos,start,end);
        boolean upper=state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER;
        BlockPos lower=upper?pos.down():pos;
        IBlockState lowerState=world.getBlockState(lower);
        // A ray may retain the door state after its lower half is removed.
        if (lowerState.getBlock()!=this) return door;
        IBlockState actual=getActualState(lowerState,world,lower);
        SpaceDoorControlPanel.Side side=panelSide(world,lower,actual);
        if (side==SpaceDoorControlPanel.Side.NONE) return door;
        TileEntitySpaceDoor tile=settings(state,world,pos);
        if (tile==null) return door;
        AxisAlignedBB panel=controlPanelBounds(actual.getValue(FACING),side,tile.positionOffset(),tile.isSliding(),tile.getPlacementDepth()==2);
        if(tile.securityMode()>0)panel=panel.grow(0,.7/16,0);
        Vec3d localStart=start.subtract(pos.getX(),pos.getY(),pos.getZ()),localEnd=end.subtract(pos.getX(),pos.getY(),pos.getZ());
        for(int index=0;index<(tile.panelMode()==2?2:1);index++){
            AxisAlignedBB box=index==0?panel:mirrorPanel(panel,actual.getValue(FACING));box=box.offset(0,upper?-1:0,0);
            RayTraceResult local=box.calculateIntercept(localStart,localEnd);if(local==null)continue;
            Vec3d hit=local.hitVec.addVector(pos.getX(),pos.getY(),pos.getZ());
            if(local.sideHit==panelFacing(actual.getValue(FACING),side)||door==null||start.squareDistanceTo(hit)<start.squareDistanceTo(door.hitVec))door=new RayTraceResult(hit,local.sideHit,pos);
        }
        return door;
    }
    public static AxisAlignedBB mirrorPanel(AxisAlignedBB box,EnumFacing face){return SpaceDoorControlPanel.mirror(SPACE_BOXES,box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ,face.getIndex());}

    private static AxisAlignedBB controlPanelBounds(EnumFacing facing,
            SpaceDoorControlPanel.Side side,double offset,boolean sliding,boolean farEdge) {
        return SpaceDoorControlPanel.bounds(SPACE_BOXES,facing.getIndex(),side,offset,sliding,farEdge);
    }
    @Override public void onBlockPlacedBy(World world,BlockPos pos,IBlockState state,EntityLivingBase placer,ItemStack stack) {
        super.onBlockPlacedBy(world,pos,state,placer,stack);
        Integer clickedDepth = PLACEMENT_DEPTH.get();
        PLACEMENT_DEPTH.remove();
        TileEntity raw=world.getTileEntity(pos);
        if (!world.isRemote && raw instanceof TileEntitySpaceDoor) {
            TileEntitySpaceDoor tile=(TileEntitySpaceDoor)raw;
            if (stack.hasTagCompound() && stack.getTagCompound().hasKey("SpaceDoorSettings",10)) {
                // An explicitly picked configuration takes precedence over
                // both placement defaults and neighbor appearance inheritance.
                tile.applyItemSettings(stack.getTagCompound().getCompoundTag("SpaceDoorSettings"));
                tile.setPlacementDepth(clickedDepth == null ? 1 : clickedDepth);
                return;
            }
            BlockPos mate=tile.mate();
            if (mate!=null && world.isBlockLoaded(mate) && world.getTileEntity(mate) instanceof TileEntitySpaceDoor) {
                TileEntitySpaceDoor other=(TileEntitySpaceDoor)world.getTileEntity(mate);
                tile.setIrisBlades(other.irisBlades());
                tile.setDiagonalFrame(other.diagonalFrameCorners());
                tile.configure(other.getDesign(),other.getDetail(),other.isFramed(),other.getSlideDirection(),
                        other.isMiddle(),other.isSliding(),other.hasHinges(),other.getTrigger(),other.hasPanel());
            } else if (isSlidingModel()) {
                // Both the unified block and legacy sliding item default to
                // sideways sliding on the centre track.
                tile.configure(tile.getDesign(),tile.getDetail(),tile.isFramed(),
                        tile.getSlideDirection(),true,true);
            }
            tile.setPlacementDepth(clickedDepth == null ? 1 : clickedDepth);
        }
    }
    @Override public ItemStack getPickBlock(IBlockState state,net.minecraft.util.math.RayTraceResult target,
            World world,BlockPos pos,EntityPlayer player) {
        net.minecraft.block.Block unified=net.minecraft.block.Block.REGISTRY.getObject(
                new net.minecraft.util.ResourceLocation("vandorlabs","programmable_door"));
        ItemStack stack=new ItemStack(unified);
        TileEntitySpaceDoor tile=settings(state,world,pos);
        if (tile!=null) stack.setTagInfo("SpaceDoorSettings",tile.itemSettings());
        return stack;
    }
    private TileEntitySpaceDoor settings(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos) {
        BlockPos lower=state.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER?pos.down():pos;
        TileEntity raw=world.getTileEntity(lower);
        return raw instanceof TileEntitySpaceDoor?(TileEntitySpaceDoor)raw:null;
    }
    @Override public net.minecraft.util.math.AxisAlignedBB getBoundingBox(IBlockState state,
            net.minecraft.world.IBlockAccess world,BlockPos pos) {
        TileEntitySpaceDoor tile=settings(state,world,pos);
        IBlockState actual=getActualState(state,world,pos);
        net.minecraft.util.math.AxisAlignedBB box=tile==null?super.getBoundingBox(state,world,pos)
                :tile.model(tile.isSliding()).spaceBounds(actual,world,pos);
        return tile==null?box:positionedBounds(box,actual.getValue(FACING),tile.positionOffset(),!tile.isSliding() && actual.getValue(OPEN));
    }
    @Override public void addCollisionBoxToList(IBlockState state,World world,BlockPos pos,AxisAlignedBB query,
            java.util.List<AxisAlignedBB> boxes,net.minecraft.entity.Entity entity,boolean actualState){
        TileEntitySpaceDoor tile=settings(state,world,pos);
        if(tile==null || tile.panelSplit()!=com.vandorlabs.render.DoorPanelSplit.IRIS){
            super.addCollisionBoxToList(state,world,pos,query,boxes,entity,actualState);
            if(tile==null||!tile.diagonalFrame())return;
        }
        IBlockState actual=getActualState(state,world,pos);
        boolean paired=actual.getValue(PAIRED);
        int hand=paired&&actual.getValue(HINGE)==net.minecraft.block.BlockDoor.EnumHingePosition.LEFT?1:0;
        int row=actual.getValue(HALF)==BlockDoor.EnumDoorHalf.UPPER?1:0;
        for(com.vandorlabs.render.LargeDoorGeometry.Box b:tile.irisCollision(actual.getValue(FACING),paired?2:1,2,hand,row,1,1,tile.diagonalFrame()?0:tile.irisStep(actual.getValue(OPEN))))
            addCollisionBoxToList(pos,query,boxes,new AxisAlignedBB(b.x0,b.y0,b.z0,b.x1,b.y1,b.z1));
    }
    @Override public net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox(IBlockState state,
            net.minecraft.world.IBlockAccess world,BlockPos pos) {
        TileEntitySpaceDoor tile=settings(state,world,pos);
        if (tile==null) return super.getCollisionBoundingBox(state,world,pos);
        IBlockState actual=getActualState(state,world,pos);
        if (tile.isSliding() && actual.getValue(OPEN)) return NULL_AABB;
        net.minecraft.util.math.AxisAlignedBB box=tile.model(tile.isSliding()).spaceBounds(actual,world,pos);
        EnumFacing facing=actual.getValue(FACING);
        return positionedBounds(box,facing,tile.positionOffset(),!tile.isSliding() && actual.getValue(OPEN));
    }
    private static AxisAlignedBB positionedBounds(AxisAlignedBB box,EnumFacing facing,double offset,boolean rotatedOpen) {
        return com.vandorlabs.render.SpaceDoorBounds.positioned(SPACE_BOXES,box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ,facing.getIndex(),offset,rotatedOpen);
    }

    @Override public Boolean isAABBInsideMaterial(World world,BlockPos pos,net.minecraft.util.math.AxisAlignedBB box,net.minecraft.block.material.Material material){return WaterloggedParts.intersects(world,pos,box,material);}
    @Override public Boolean isAABBInsideLiquid(World world,BlockPos pos,net.minecraft.util.math.AxisAlignedBB box){return WaterloggedParts.liquid(world,pos,box);}
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    @Override public net.minecraft.util.math.Vec3d getFogColor(net.minecraft.world.World world,BlockPos pos,IBlockState state,net.minecraft.entity.Entity entity,net.minecraft.util.math.Vec3d original,float partialTicks){return WaterloggedParts.fogColor(world,pos,entity,original,partialTicks);}
    @Override public IBlockState getStateAtViewpoint(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos,net.minecraft.util.math.Vec3d point){return WaterloggedParts.viewpoint(state,world,pos,point);}
    @Override public Boolean isEntityInsideMaterial(net.minecraft.world.IBlockAccess world,BlockPos pos,IBlockState state,net.minecraft.entity.Entity entity,double height,net.minecraft.block.material.Material material,boolean head){return WaterloggedParts.entity(world,pos,entity,height,material,head);}
    @Override public int getLightValue(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos){TileEntity tile=world==null?null:world.getTileEntity(pos);return Math.max(Math.max(super.getLightValue(state,world,pos),WaterloggedParts.light(world,pos)),tile instanceof TileEntitySpaceDoor&&((TileEntitySpaceDoor)tile).isFramed()?((TileEntitySpaceDoor)tile).frameAppearance.light():0);}
}
