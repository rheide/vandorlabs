package com.vandorlabs.canopy;
import java.util.*;
import com.vandorlabs.blocks.BlockCanopy;
import com.vandorlabs.tiles.TileEntityCanopy;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
/** Validate the complete new footprint before changing any blocks. */
public final class LargeCanopyOwnership {
    public static List<BlockPos> itemCells(BlockCanopy block,BlockPos pos,EnumFacing facing,ItemStack stack){
        LargeCanopySettings settings=new LargeCanopySettings();if(stack.hasTagCompound())settings.read(stack.getTagCompound());
        int depth=LargeCanopySettings.supports(block.kind)?settings.length():block.length;
        // New two-wide Visors are centered within three reserved cells; old tile NBT keeps its own footprint.
        int occupiedWidth=block.kind.equals("space_visor_2x1")?3:block.width;
        List<BlockPos> cells=LargeCanopySettings.supports(block.kind)?shellCells(block,pos,facing,settings):block.cells(pos,facing,depth,occupiedWidth,settings.mount);
        // ItemBlock installs this generic owner snapshot before onBlockPlacedBy reads its stored cells.
        // Validate both the established item footprint and every additional cell that callback may write.
        if(!stack.hasTagCompound()||!stack.getTagCompound().hasKey("BlockEntityTag",10))return cells;
        com.vandorlabs.persistence.CanopyFootprintData.Offsets stored=com.vandorlabs.persistence.CanopyFootprintData.decode(stack.getTagCompound().getCompoundTag("BlockEntityTag").getIntArray("CanopyFootprint"));
        if(stored==null)return cells;Set<BlockPos> checked=new LinkedHashSet<>(cells);for(int i=0;i<stored.size();i++)checked.add(pos.add(stored.x(i),stored.y(i),stored.z(i)));return new ArrayList<>(checked);
    }
    /** Reserve only surface cells so hollow space remains available to other blocks. */
    public static List<BlockPos> shellCells(BlockCanopy block,BlockPos pos,EnumFacing facing,LargeCanopySettings settings){return shellCells(block,pos,facing,settings,true);}
    public static List<BlockPos> shellCells(BlockCanopy block,BlockPos pos,EnumFacing facing,LargeCanopySettings settings,boolean backAnchored){
        List<net.minecraft.util.math.AxisAlignedBB> surfaces=CanopyMesh.collision(CanopyPose.faces(LargeCanopyGeometry.faces(block.width,settings,backAnchored),block.kind,block.width,settings,0),block.kind,block.width,0,facing,pos);
        List<BlockPos> candidates=new ArrayList<>();
        int h=settings.mount>=2?(int)Math.ceil(Math.max(1D/64,settings.depth/16D)+CanopyPose.FRONT_MOUNT_CLEARANCE):block.height,d=settings.mount>=2?block.height:settings.length();
        for(int x=0;x<block.width;x++)for(int y=0;y<h;y++)for(int z=0;z<d;z++)candidates.add(pos.offset(facing.rotateY(),x).up(settings.mount==3?y-h+1:y).offset(facing.getOpposite(),z));Set<BlockPos> allowed=new HashSet<>(candidates),occupied=new HashSet<>();occupied.add(pos);
        for(net.minecraft.util.math.AxisAlignedBB surface:surfaces){
            BlockPos min=new BlockPos(surface.minX,surface.minY,surface.minZ),max=new BlockPos(surface.maxX,surface.maxY,surface.maxZ);
            for(BlockPos sample:BlockPos.getAllInBox(min,max))if(allowed.contains(sample) && surface.intersects(new net.minecraft.util.math.AxisAlignedBB(sample).shrink(.00001)))occupied.add(sample.toImmutable());
        }
        List<BlockPos> result=new ArrayList<>();for(BlockPos cell:candidates)if(occupied.contains(cell))result.add(cell);
        return result;
    }
    public static boolean fitsItem(BlockCanopy block,World world,BlockPos pos,EnumFacing facing,ItemStack stack){for(BlockPos cell:itemCells(block,pos,facing,stack))if(!available(block,world,cell))return false;return true;}
    private static boolean blockAngleInvalid(TileEntityCanopy tile,LargeCanopySettings settings){return tile.block()!=null && tile.block().opening() && settings.angle>(tile.block().length==3?3:2);}
    private static boolean available(BlockCanopy block,World world,BlockPos cell){return cell.getY()>=0 && cell.getY()<world.getHeight() && world.getWorldBorder().contains(cell) && world.isBlockLoaded(cell) && (world.getBlockState(cell).getBlock().isReplaceable(world,cell) || block.sharesUpperSpace(world,cell));}
    public static boolean apply(TileEntityCanopy tile,EntityPlayer player,int depth,int scale,int shade,int tint){
        net.minecraft.nbt.NBTTagCompound tag=new net.minecraft.nbt.NBTTagCompound();tile.large.write(tag);
        LargeCanopySettings next=new LargeCanopySettings();next.read(tag);next.depth=depth;next.scale=scale;next.shade=shade;next.tint=tint;
        return apply(tile,player,next);
    }
    public static boolean apply(TileEntityCanopy tile,EntityPlayer player,LargeCanopySettings nextSettings){
        int depth=nextSettings.depth,scale=nextSettings.scale,shade=nextSettings.shade,tint=nextSettings.tint;
        if(blockAngleInvalid(tile,nextSettings) || !tile.configurable() || !tile.draws() || !LargeCanopySettings.valid(depth,scale,shade,tint))return false;
        World world=tile.getWorld();BlockCanopy block=tile.block();
        if((nextSettings.hasDisplay()||nextSettings.hasSideFinish())&&!LargeCanopySettings.supportsDisplays(block.kind))return false;
        boolean reorient=nextSettings.mount!=tile.large.mount;
        if(reorient&&(nextSettings.mount!=(tile.large.mount^2)||tile.progress!=0||tile.targetOpen||tile.hasReleasedCells()))return false;
        if(tile.progress!=0 && (nextSettings.motion!=tile.large.motion || nextSettings.slideForward!=tile.large.slideForward || nextSettings.angle!=tile.large.angle || nextSettings.hinge!=tile.large.hinge || nextSettings.openable!=tile.large.openable))return false;
        net.minecraft.nbt.NBTTagCompound nextTag=new net.minecraft.nbt.NBTTagCompound();nextSettings.write(nextTag);
        if(!tile.resizable()&&reorient)return rotateFixedFootprints(tile,player,nextSettings,nextTag);
        if(!tile.resizable()){
            List<TileEntityCanopy> members=new ArrayList<>();
            for(int column=0;column<tile.width()/block.width;column++){
                TileEntityCanopy constituent=TileEntityCanopy.at(world,tile.getPos().offset(tile.facing().rotateY(),column*block.width));
                if(constituent==null || constituent.owner()!=tile)return false;
                for(BlockPos cell:constituent.reservedCells()){
                    TileEntityCanopy member=TileEntityCanopy.at(world,cell);
                    if(member==null || member.owner()!=tile || !editable(world,player,cell))return false;
                    members.add(member);
                }
            }
            for(TileEntityCanopy member:members){member.large.read(nextTag);member.sync();}
            tile.reservationGeometryChanged();tile.setRedstoneChannels(nextSettings.channels);tile.refreshPower();return true;
        }
        if(tile.hasReleasedCells()){
            boolean sameShape=nextSettings.depth==tile.large.depth&&nextSettings.scale==tile.large.scale&&nextSettings.mount==tile.large.mount&&nextSettings.hinge==tile.large.hinge&&nextSettings.openable==tile.large.openable&&nextSettings.motion==tile.large.motion&&nextSettings.slideForward==tile.large.slideForward&&nextSettings.angle==tile.large.angle;
            if(sameShape){
                for(BlockPos cell:tile.reservedCells()){TileEntityCanopy member=TileEntityCanopy.at(world,cell);if(!world.isBlockLoaded(cell)||member==null||member.constituent()!=tile||!editable(world,player,cell))return false;}
                for(BlockPos cell:tile.reservedCells()){TileEntityCanopy member=TileEntityCanopy.at(world,cell);member.large.read(nextTag);member.sync();}
                tile.reservationGeometryChanged();tile.setRedstoneChannels(nextSettings.channels);tile.refreshPower();return true;
            }
            // Size/shape edits may reacquire only air; a foreign ramp or placed
            // block keeps its exact state and makes the edit fail without resize.
            Set<BlockPos> existing=new HashSet<>(tile.cells());
            for(BlockPos cell:existing){
                if(!world.isBlockLoaded(cell)||!editable(world,player,cell))return false;
                if(!tile.isReleasedCell(cell)){TileEntityCanopy member=TileEntityCanopy.at(world,cell);if(world.getBlockState(cell).getBlock()!=block||member==null||!tile.getPos().equals(member.anchor))return false;}
            }
            for(BlockPos cell:shellCells(block,tile.getPos(),tile.facing(),nextSettings,tile.centeredPlacement))
                if(!world.isBlockLoaded(cell)||!editable(world,player,cell)||!existing.contains(cell)&&!available(block,world,cell))return false;
            if(!CanopyReservations.restoreFootprint(tile))return false;
            tile.reservationGeometryChanged();
        }
        Set<BlockPos> old=new HashSet<>(tile.cells());List<BlockPos> next=shellCells(block,tile.getPos(),tile.facing(),nextSettings,tile.centeredPlacement);
        for(BlockPos cell:old){TileEntityCanopy member=TileEntityCanopy.at(world,cell);if(!world.isBlockLoaded(cell) || world.getBlockState(cell).getBlock()!=block || member==null || !tile.getPos().equals(member.anchor) || !editable(world,player,cell))return false;}
        for(BlockPos cell:next)if(!world.isBlockLoaded(cell) || !editable(world,player,cell) || !old.contains(cell) && !available(block,world,cell))return false;
        Set<BlockPos> affected=new HashSet<>(old);affected.addAll(next);
        Map<BlockPos,net.minecraft.block.state.IBlockState> before=new LinkedHashMap<>();Map<BlockPos,net.minecraft.nbt.NBTTagCompound> data=new HashMap<>();
        for(BlockPos cell:affected){before.put(cell,world.getBlockState(cell));net.minecraft.tileentity.TileEntity member=world.getTileEntity(cell);if(member!=null)data.put(cell,member.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));}
        tile.removing=true;
        try{
            for(BlockPos cell:next){if(!old.contains(cell) && !world.setBlockState(cell,world.getBlockState(tile.getPos()),2))throw new IllegalStateException("Canopy expansion was refused");TileEntityCanopy member=TileEntityCanopy.at(world,cell);if(member==null)throw new IllegalStateException("Missing canopy footprint member");member.anchor=tile.getPos();member.centeredPlacement=tile.centeredPlacement;}
            for(BlockPos cell:old)if(!next.contains(cell)){TileEntityCanopy member=TileEntityCanopy.at(world,cell);member.removing=true;if(!world.setBlockToAir(cell))throw new IllegalStateException("Canopy contraction was refused");}
            tile.setFootprint(next);tile.large.read(nextTag);net.minecraft.nbt.NBTTagCompound settings=new net.minecraft.nbt.NBTTagCompound();tile.large.write(settings);
            for(BlockPos cell:next){TileEntityCanopy member=TileEntityCanopy.at(world,cell);member.large.read(settings);member.hollowPlacement=true;member.sync();}
            tile.removing=false;tile.reservationGeometryChanged();tile.setRedstoneChannels(nextSettings.channels);tile.refreshPower();tile.sync();world.notifyNeighborsOfStateChange(tile.getPos(),block,false);return true;
        }catch(RuntimeException failure){
            for(BlockPos cell:affected){TileEntityCanopy member=TileEntityCanopy.at(world,cell);if(member!=null)member.removing=true;}
            for(Map.Entry<BlockPos,net.minecraft.block.state.IBlockState> entry:before.entrySet()){BlockPos cell=entry.getKey();world.setBlockState(cell,entry.getValue(),2);net.minecraft.tileentity.TileEntity member=world.getTileEntity(cell);if(member!=null && data.containsKey(cell)){member.readFromNBT(data.get(cell));member.markDirty();if(member instanceof TileEntityCanopy){((TileEntityCanopy)member).removing=false;((TileEntityCanopy)member).sync();}}}
            com.vandorlabs.VandorLabs.logger.warn("Canopy resize was rolled back",failure);return false;
        }finally{tile.removing=false;}
    }
    private static boolean rotateFixedFootprints(TileEntityCanopy root,EntityPlayer player,LargeCanopySettings settings,net.minecraft.nbt.NBTTagCompound tag){
        World world=root.getWorld();
        BlockCanopy block=root.block();
        Map<TileEntityCanopy,List<BlockPos>> layouts=new LinkedHashMap<>();
        Set<BlockPos> old=new LinkedHashSet<>(),next=new LinkedHashSet<>();
        for(TileEntityCanopy part:root.reservationMembers()){
            if(part.hasReleasedCells()||part.progress!=0||part.targetOpen)return false;
            for(BlockPos p:part.cells()){
                TileEntityCanopy helper=TileEntityCanopy.at(world,p);
                if(helper==null||helper.constituent()!=part||!editable(world,player,p))return false;
                old.add(p);
            }
            List<BlockPos> footprint=part.cells(settings);
            for(BlockPos p:footprint)if(!next.add(p)||!editable(world,player,p))return false;
            layouts.put(part,footprint);
        }
        if(layouts.size()*block.width!=root.width())return false;
        for(BlockPos p:next)if(!old.contains(p)&&!available(block,world,p))return false;
        Set<BlockPos> changed=new LinkedHashSet<>(old);changed.addAll(next);
        Map<BlockPos,net.minecraft.block.state.IBlockState> states=new LinkedHashMap<>();
        Map<BlockPos,net.minecraft.nbt.NBTTagCompound> tiles=new HashMap<>();
        for(BlockPos p:changed){
            states.put(p,world.getBlockState(p));net.minecraft.tileentity.TileEntity tile=world.getTileEntity(p);
            if(tile!=null)tiles.put(p,tile.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        }
        try{
            for(Map.Entry<TileEntityCanopy,List<BlockPos>> layout:layouts.entrySet()){
                TileEntityCanopy part=layout.getKey();
                for(BlockPos p:layout.getValue()){
                    if(!old.contains(p)&&!world.setBlockState(p,states.get(part.getPos()),2))throw new IllegalStateException("Canopy rotation refused");
                    TileEntityCanopy helper=TileEntityCanopy.at(world,p);
                    helper.anchor=part.getPos();helper.centeredPlacement=part.centeredPlacement;helper.large.read(tag);helper.sync();
                }
                part.setFootprint(layout.getValue());part.sync();
            }
            for(BlockPos p:old)if(!next.contains(p)){
                TileEntityCanopy.at(world,p).removing=true;
                if(!world.setBlockToAir(p))throw new IllegalStateException("Canopy helper removal refused");
            }
        }catch(RuntimeException failure){
            for(BlockPos p:changed){TileEntityCanopy tile=TileEntityCanopy.at(world,p);if(tile!=null)tile.removing=true;}
            for(BlockPos p:changed){
                world.setBlockState(p,states.get(p),2);net.minecraft.tileentity.TileEntity tile=world.getTileEntity(p);
                if(tile!=null&&tiles.containsKey(p)){tile.readFromNBT(tiles.get(p));tile.markDirty();}
                if(tile instanceof TileEntityCanopy){((TileEntityCanopy)tile).removing=false;((TileEntityCanopy)tile).sync();}
            }
            com.vandorlabs.VandorLabs.logger.warn("Canopy rotation was rolled back",failure);return false;
        }
        root.setRedstoneChannels(settings.channels);root.refreshPower();
        world.notifyNeighborsOfStateChange(root.getPos(),block,false);
        return true;
    }
    private static boolean editable(World world,EntityPlayer player,BlockPos cell){return player==null || world.isBlockModifiable(player,cell) && player.canPlayerEdit(cell,EnumFacing.UP,player.getHeldItemMainhand());}
    private LargeCanopyOwnership(){}
}
