package com.vandorlabs.cockpit;

import com.vandorlabs.tiles.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import java.util.*;

/** Shared placement and per-cell collision for seated cockpits and the yoke peripheral. */
public final class CockpitAssembly {
    public static TileEntityCockpit root(IBlockAccess world,BlockPos pos){
        TileEntity t=world.getTileEntity(pos);
        if(t instanceof TileEntityCockpit)return (TileEntityCockpit)t;
        if(t instanceof TileEntityCockpitPart){
            BlockPos owner=((TileEntityCockpitPart)t).anchor;
            TileEntityCockpit direct=ownerAt(world,owner,pos);
            if(direct!=null)return direct;
            // Older structure copies retain an absolute Anchor. Resolve only a local
            // authored footprint, never the distant original's controller.
            TileEntityCockpit found=null;
            for(BlockPos candidate:BlockPos.getAllInBox(pos.add(-4,-3,-4),pos.add(4,0,4))){
                TileEntityCockpit local=ownerAt(world,candidate,pos);
                if(local!=null){if(found!=null&&found!=local)return null;found=local;}
            }
            return found;
        }
        if(world.getBlockState(pos).getBlock() instanceof com.vandorlabs.blocks.BlockCanopy && ((com.vandorlabs.blocks.BlockCanopy)world.getBlockState(pos).getBlock()).supportsSeatBackrest())return below(world,pos);
        return null;
    }
    private static TileEntityCockpit ownerAt(IBlockAccess world,BlockPos owner,BlockPos member){
        if(world instanceof World&&!((World)world).isBlockLoaded(owner))return null;
        TileEntity tile=world.getTileEntity(owner);
        if(!(tile instanceof TileEntityCockpit))return null;
        TileEntityCockpit root=(TileEntityCockpit)tile;
        if(root.data().cells(owner,root.facing()).contains(member))return root;
        if(root.design().equals("cockpit")&&root.getWorld()!=null
                &&(root.seatSlide.target()||root.seatSlide.moving(root.getWorld().getTotalWorldTime()))
                &&CockpitReservations.rear(root,root.facing()).contains(member))return root;
        return null;
    }
    /** Shared cells route to the visible surface before resolving any canopy owner. */
    public static TileEntityCockpit pointed(World world,BlockPos pos,EntityPlayer player){
        return pointed(world,pos,player,null);
    }
    public static TileEntityCockpit pointed(World world,BlockPos pos,EntityPlayer player,Vec3d contact){
        TileEntityCockpit cockpit=root(world,pos);TileEntityCanopy canopy=TileEntityCanopy.at(world,pos);
        if(cockpit==null||canopy==null)return cockpit;
        Vec3d eye=player.getPositionEyes(1),end=clickEnd(player,eye,contact);
        RayTraceResult body=ray(world,pos,eye,end),shell=canopy.owner().trace(eye,end);
        return body!=null&&(shell==null||eye.squareDistanceTo(body.hitVec)<eye.squareDistanceTo(shell.hitVec))?cockpit:null;
    }
    /** Upper body cells and an active rear seat reservation can share a hollow shell. */
    public static TileEntityCockpit below(IBlockAccess world,BlockPos cell){
        if(world instanceof World&&!((World)world).isBlockLoaded(cell.down()))return null;
        TileEntity t=world.getTileEntity(cell.down());
        if(!(t instanceof TileEntityCockpit)&&!(t instanceof TileEntityCockpitPart))return null;
        TileEntityCockpit owner=root(world,cell.down());
        return owner!=null&&cell.getY()==owner.getPos().getY()+1&&(owner.data().cells(owner.getPos(),owner.facing()).contains(cell)
                || owner.design().equals("cockpit") && (owner.seatSlide.target()||owner.getWorld()!=null && owner.seatSlide.moving(owner.getWorld().getTotalWorldTime())) && CockpitReservations.rear(owner,owner.facing()).contains(cell))?owner:null;
    }
    public static boolean shares(World world,BlockPos cell,com.vandorlabs.blocks.BlockCanopy canopy){
        return canopy.supportsSeatBackrest()&&world.getTileEntity(cell) instanceof TileEntityCockpitPart&&below(world,cell)!=null;
    }
    /** Recreate the upper reservation after a shell releases it, just like a Pilot Seat. */
    public static void restoreAbove(World world,BlockPos lower){
        if(world.isRemote||com.vandorlabs.vehicle.VehicleTransfer.isMutating(world)||!world.isBlockLoaded(lower.up())||!world.isAirBlock(lower.up()))return;
        TileEntityCockpit owner=below(world,lower.up());if(owner==null)return;
        Set<BlockPos> removing=REMOVING.get(world);if(removing!=null&&removing.contains(owner.getPos()))return;
        world.setBlockState(lower.up(),net.minecraft.block.Block.getBlockFromName("vandorlabs:cockpit_part").getDefaultState(),2);
        TileEntityCockpitPart part=(TileEntityCockpitPart)world.getTileEntity(lower.up());part.anchor=owner.getPos().toImmutable();part.markDirty();
        world.notifyBlockUpdate(lower.up(),world.getBlockState(lower.up()),world.getBlockState(lower.up()),3);
    }
    public static List<AxisAlignedBB> boxes(IBlockAccess world,BlockPos pos){return boxes(world,pos,false);}
    private static List<AxisAlignedBB> boxes(IBlockAccess world,BlockPos pos,boolean collision){
        TileEntityCockpit root=root(world,pos);if(root==null)return Collections.emptyList();List<AxisAlignedBB> result=new ArrayList<>();AxisAlignedBB cell=new AxisAlignedBB(pos);
        for(AxisAlignedBB authored:root.data().boxes){AxisAlignedBB shape=root.posedBox(authored);if(collision&&world instanceof com.vandorlabs.vehicle.VehicleWorld&&root.data().moving.getOrDefault(authored,0)==1&&(root.seatSlide.target()||root.seatSlide.moving(((World)world).getTotalWorldTime())))shape=authored.union(authored.offset(0,0,1));if(collision&&world instanceof com.vandorlabs.vehicle.VehicleWorld&&root.data().moving.getOrDefault(authored,0)==2&&root.screenLift.moving(((World)world).getTotalWorldTime()))shape=authored.union(authored.offset(0,-.75,0));AxisAlignedBB b=CockpitData.rotate(shape,root.facing()).offset(root.getPos());if(!b.intersects(cell))continue;result.add(b.intersect(cell).offset(-pos.getX(),-pos.getY(),-pos.getZ()));}return result;
    }
    public static AxisAlignedBB bounds(IBlockAccess world,BlockPos pos){AxisAlignedBB found=null;for(AxisAlignedBB b:boxes(world,pos))found=found==null?b:found.union(b);return found==null?new AxisAlignedBB(0,0,0,0,0,0):found;}
    public static void collision(IBlockAccess world,BlockPos pos,AxisAlignedBB query,List<AxisAlignedBB> out){for(AxisAlignedBB b:boxes(world,pos,true)){b=b.offset(pos);if(b.intersects(query))out.add(b);}}
    public static RayTraceResult ray(World world,BlockPos pos,Vec3d start,Vec3d end){RayTraceResult nearest=null;TileEntityCockpit owner=root(world,pos);if(owner!=null){RayTraceResult control=owner.controlRay(start.subtract(new Vec3d(owner.getPos())),end.subtract(new Vec3d(owner.getPos())));if(control!=null){Vec3d point=control.hitVec.add(new Vec3d(owner.getPos()));if(new AxisAlignedBB(pos).grow(1e-7).contains(point))nearest=new RayTraceResult(point,control.sideHit,pos);}}for(AxisAlignedBB b:boxes(world,pos)){RayTraceResult h=b.offset(pos).calculateIntercept(start,end);if(h!=null && (nearest==null || start.squareDistanceTo(h.hitVec)<start.squareDistanceTo(nearest.hitVec)))nearest=new RayTraceResult(h.hitVec,h.sideHit,pos);}return nearest;}
    public static boolean available(World world,BlockPos root,EnumFacing facing,String id,EntityPlayer player,net.minecraft.item.ItemStack held){
        for(BlockPos p:CockpitData.get(id).cells(root,facing))if(p.getY()<0 || p.getY()>=world.getHeight() || !world.isBlockLoaded(p)
                || !world.getBlockState(p).getBlock().isReplaceable(world,p)
                || player!=null && (!world.isBlockModifiable(player,p) || !player.canPlayerEdit(p,EnumFacing.UP,held)))return false;
        return true;
    }
    public static void install(World world,BlockPos pos,EntityPlayer owner){
        TileEntityCockpit tile=(TileEntityCockpit)world.getTileEntity(pos);if(tile==null)return;
        tile.owner=owner==null?null:owner.getUniqueID();
        for(BlockPos cell:tile.data().cells(pos,tile.facing()))if(!cell.equals(pos)){
            world.setBlockState(cell,net.minecraft.block.Block.getBlockFromName("vandorlabs:cockpit_part").getDefaultState(),2);
            ((TileEntityCockpitPart)world.getTileEntity(cell)).anchor=pos.toImmutable();world.getTileEntity(cell).markDirty();
            world.notifyBlockUpdate(cell,world.getBlockState(cell),world.getBlockState(cell),3);
        }
        tile.changed();
    }
    private static final Map<World,Set<BlockPos>> REMOVING=new WeakHashMap<>();
    public static void remove(World world,BlockPos pos){
        remove(world,pos,null);
    }
    public static void remove(World world,BlockPos pos,EnumFacing removedFacing){
        if(world.isRemote || com.vandorlabs.vehicle.VehicleTransfer.isMutating(world))return;TileEntityCockpit tile=root(world,pos);if(tile==null)return;
        BlockPos root=tile.getPos();Set<BlockPos> active=REMOVING.computeIfAbsent(world,w->new HashSet<>());if(active.contains(root))return;
        if(!root.equals(pos)){world.destroyBlock(root,true);return;}
        active.add(root);
        try{
            for(BlockPos cell:com.vandorlabs.cockpit.CockpitReservations.allCells(tile,removedFacing==null?tile.facing():removedFacing))if(!cell.equals(root) && world.isBlockLoaded(cell)){
                TileEntity t=world.getTileEntity(cell);if(t instanceof TileEntityCockpitPart && root(world,cell)==tile)world.setBlockToAir(cell);
            }
        }finally{active.remove(root);if(active.isEmpty())REMOVING.remove(world);}
    }
    private static Vec3d clickEnd(EntityPlayer player,Vec3d eye,Vec3d contact){
        // The block-use packet already carries the point under the crosshair. A quick
        // mouse turn can precede the movement packet containing the new camera angles.
        Vec3d direction=contact==null?player.getLook(1):contact.subtract(eye);
        if(!Double.isFinite(direction.lengthSquared())||direction.lengthSquared()<1e-12)direction=player.getLook(1);
        else direction=direction.normalize();
        return eye.add(direction.scale(8));
    }
    public static boolean activate(World world,BlockPos pos,EntityPlayer player,EnumHand hand){
        return activate(world,pos,player,hand,null);
    }
    public static boolean activate(World world,BlockPos pos,EntityPlayer player,EnumHand hand,Vec3d contact){
        if(hand!=EnumHand.MAIN_HAND)return false;TileEntityCockpit root=root(world,pos);if(root==null)return false;
        if(player.getHeldItem(hand).getItem() instanceof net.minecraft.item.ItemBlock&&((net.minecraft.item.ItemBlock)player.getHeldItem(hand).getItem()).getBlock() instanceof com.vandorlabs.blocks.BlockCanopy)return false;
        if(world.isRemote)return true;
        if(player.isSneaking() || player.getHeldItemMainhand().getItem()==com.vandorlabs.items.ModItems.CONFIGURIZER){com.vandorlabs.container.ContainerCockpit.open(player,root);return true;}
        Vec3d origin=new Vec3d(root.getPos()),eye=player.getPositionEyes(1),end=clickEnd(player,eye,contact);
        if(root.use(eye.subtract(origin),end.subtract(origin),player))return true;
        if(root.data().seat==null){com.vandorlabs.container.ContainerCockpit.open(player,root);return true;}
        for(com.vandorlabs.entity.EntityChairSeat mount:world.getEntitiesWithinAABB(com.vandorlabs.entity.EntityChairSeat.class,new AxisAlignedBB(root.getPos()).grow(2)))if(root.getPos().equals(mount.getChairPos()) && !mount.isDead){if(mount.getPassengers().isEmpty() && player.startRiding(mount,true))com.vandorlabs.vehicle.VehicleService.taxiAssembly((net.minecraft.entity.player.EntityPlayerMP)player,root.getPos());return true;}
        com.vandorlabs.entity.EntityChairSeat mount=new com.vandorlabs.entity.EntityChairSeat(world,root.getPos(),root.seatHeight());Vec3d seat=CockpitData.rotate(root.seatLocation(),root.facing());mount.setPosition(root.getPos().getX()+seat.x,mount.posY,root.getPos().getZ()+seat.z);mount.rotationYaw=root.facing().getHorizontalAngle();
        if(world.spawnEntity(mount)){if(!player.startRiding(mount,true))mount.setDead();else com.vandorlabs.vehicle.VehicleService.taxiAssembly((net.minecraft.entity.player.EntityPlayerMP)player,root.getPos());}return true;
    }
    private CockpitAssembly(){}
}
