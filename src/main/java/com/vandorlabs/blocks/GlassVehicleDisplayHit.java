package com.vandorlabs.blocks;

import com.vandorlabs.navigation.NavigationInteractions;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Map the authoritative player ray onto either readable face of a glass display. */
public final class GlassVehicleDisplayHit {
    private GlassVehicleDisplayHit(){}

    /** True when the slope has a single flat plane a panel can cover: unfilled, without a corner. */
    public static boolean diagonalSupported(TileEntityAnimatedScreenSelector tile,IBlockState state){
        if(tile.getDiagonalFill()!=0||!(state.getBlock() instanceof BlockProgrammableWall))return false;
        return ((BlockProgrammableWall)state.getBlock()).corner(state,tile.getWorld(),tile.getPos())==null;
    }

    public static double[][] diagonalFaces(TileEntityAnimatedScreenSelector tile,IBlockState state){
        boolean inverted=state.getValue(BlockProgrammableWall.INVERTED);
        if(tile.isDiagonalHalfHeight())return GlassVehicleDisplay.wideHalfFaces(inverted,tile.isGlassFramed());
        return GlassVehicleDisplay.diagonalFaces(inverted,BlockProgrammableWall.diagonalSpan(tile.getWorld(),tile.getPos()),tile.isGlassFramed());
    }

    public static boolean flatSupported(IBlockState state){
        return state.getBlock() instanceof BlockProgrammableGlass&&!(state.getBlock() instanceof BlockProgrammableCornerGlass);
    }

    public static boolean navigation(TileEntity tile){
        if(tile==null||tile.getWorld()==null)return false;
        if(tile instanceof TileEntityProgrammableGlass){
            return ((TileEntityProgrammableGlass)tile).getVehicleDisplay()==NavigationMap.SURFACE
                    &&flatSupported(tile.getWorld().getBlockState(tile.getPos()));
        }
        if(tile instanceof TileEntityAnimatedScreenSelector){
            TileEntityAnimatedScreenSelector glass=(TileEntityAnimatedScreenSelector)tile;
            return glass.getGlassVehicleDisplay()==NavigationMap.SURFACE
                    &&glass.getBlockType() instanceof BlockProgrammableDiagonalGlass
                    &&diagonalSupported(glass,glass.getWorld().getBlockState(glass.getPos()));
        }
        return false;
    }

    public static boolean use(World world,BlockPos pos,IBlockState state,EntityPlayer player,EnumHand hand){
        if(hand!=EnumHand.MAIN_HAND||player.isSneaking())return false;
        double reach=Math.min(8,player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue());
        Vec3d eye=player.getPositionEyes(1).subtract(new Vec3d(pos));
        Vec3d end=eye.add(Vec3d.fromPitchYaw(player.rotationPitch,player.rotationYaw).scale(reach));
        return use(world.getTileEntity(pos),state,player,hand,eye,end);
    }

    /** Ray endpoints are block-relative in both world and carried views. */
    public static boolean use(TileEntity raw,IBlockState state,EntityPlayer player,EnumHand hand,Vec3d start,Vec3d finish){
        if(hand!=EnumHand.MAIN_HAND||player.isSneaking())return false;
        int choice;double[][] faces;double[] eye,end;
        if(raw instanceof TileEntityProgrammableGlass&&flatSupported(state)){
            TileEntityProgrammableGlass tile=(TileEntityProgrammableGlass)raw;
            if(!tile.showsVehicleDisplay())return false;
            choice=tile.getVehicleDisplay();faces=GlassVehicleDisplay.flatFaces(tile.isFramed());
            boolean rotated=state.getValue(BlockGlassWall.ROTATED);double depth=PanelDepth.offset(state.getValue(BlockGlassWall.DEPTH));
            eye=flat(start,rotated,depth);end=flat(finish,rotated,depth);
        }else if(raw instanceof TileEntityAnimatedScreenSelector&&state.getBlock() instanceof BlockProgrammableDiagonalGlass){
            TileEntityAnimatedScreenSelector tile=(TileEntityAnimatedScreenSelector)raw;
            if(!tile.showsGlassVehicleDisplay()||!diagonalSupported(tile,state))return false;
            choice=tile.getGlassVehicleDisplay();
            faces=diagonalFaces(tile,state);
            float angle=state.getValue(BlockProgrammableWall.FACING).getHorizontalAngle();
            eye=turn(start,angle);end=turn(finish,angle);
        }else return false;
        if(choice!=NavigationMap.SURFACE&&!VehicleInstrument.interactive(choice))return false;
        double[] best=null;
        for(int side=0;side<2;side++){
            double[] hit=side==0?GlassVehicleDisplay.hit(faces[0],eye,end):GlassVehicleDisplay.hit(faces[1],GlassVehicleDisplay.turned(eye),GlassVehicleDisplay.turned(end));
            if(hit!=null&&(best==null||hit[2]<best[2]))best=hit;
        }
        if(best==null)return false;
        if(choice==NavigationMap.SURFACE)return NavigationInteractions.glass(raw,player,hand,best[0]/128,best[1]/GlassVehicleDisplay.HEIGHT);
        int action=com.vandorlabs.vehicle.VehicleStatus.panelAction(choice,GlassVehicleDisplay.HEIGHT,best[0],best[1]);
        if(action<0)return false;
        if(!raw.getWorld().isRemote)com.vandorlabs.vehicle.VehicleStatus.activate(raw.getWorld(),raw.getPos(),player,action);
        return true;
    }

    /** Block-relative point into the flat pane's 1/16 frame (see TEProgrammableGlass). */
    private static double[] flat(Vec3d p,boolean rotated,double depth){
        double x=rotated?p.z:p.x,z=rotated?1-p.x:p.z;
        return new double[]{x*16,p.y*16,z*16-depth};
    }
    /** Block-relative point into a wall's 1/16 frame, turned by 180 - facing angle about the block centre. */
    private static double[] turn(Vec3d p,float facingAngle){
        double a=Math.toRadians(180-facingAngle),cos=Math.cos(a),sin=Math.sin(a),x=p.x-.5,z=p.z-.5;
        return new double[]{(x*cos-z*sin+.5)*16,p.y*16,(x*sin+z*cos+.5)*16};
    }
}
