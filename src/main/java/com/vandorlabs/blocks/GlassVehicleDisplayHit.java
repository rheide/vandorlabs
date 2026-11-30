package com.vandorlabs.blocks;

import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Right-click on a Vehicle Status panel shown on Programmable Glass or Programmable Diagonal Glass. */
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

    public static boolean use(World world,BlockPos pos,IBlockState state,EntityPlayer player,EnumHand hand){
        if(hand!=EnumHand.MAIN_HAND||player.isSneaking())return false;
        Object raw=world.getTileEntity(pos);
        int choice;double[][] faces;double[] eye,end;
        double[][] ray=ray(player,pos);
        if(raw instanceof TileEntityProgrammableGlass&&state.getBlock() instanceof BlockProgrammableGlass&&!(state.getBlock() instanceof BlockProgrammableCornerGlass)){
            TileEntityProgrammableGlass tile=(TileEntityProgrammableGlass)raw;
            if(!tile.showsVehicleDisplay())return false;
            choice=tile.getVehicleDisplay();faces=GlassVehicleDisplay.flatFaces(tile.isFramed());
            boolean rotated=state.getValue(BlockGlassWall.ROTATED);double depth=PanelDepth.offset(state.getValue(BlockGlassWall.DEPTH));
            eye=flat(ray[0],rotated,depth);end=flat(ray[1],rotated,depth);
        }else if(raw instanceof TileEntityAnimatedScreenSelector&&state.getBlock() instanceof BlockProgrammableDiagonalGlass){
            TileEntityAnimatedScreenSelector tile=(TileEntityAnimatedScreenSelector)raw;
            if(!tile.showsGlassVehicleDisplay()||!diagonalSupported(tile,state))return false;
            choice=tile.getGlassVehicleDisplay();
            faces=diagonalFaces(tile,state);
            float angle=state.getValue(BlockProgrammableWall.FACING).getHorizontalAngle();
            eye=turn(ray[0],angle);end=turn(ray[1],angle);
        }else return false;
        if(!VehicleInstrument.interactive(choice))return false;
        double[] best=null;
        for(int side=0;side<2;side++){
            double[] hit=side==0?GlassVehicleDisplay.hit(faces[0],eye,end):GlassVehicleDisplay.hit(faces[1],GlassVehicleDisplay.turned(eye),GlassVehicleDisplay.turned(end));
            if(hit!=null&&(best==null||hit[2]<best[2]))best=hit;
        }
        if(best==null)return false;
        int action=com.vandorlabs.vehicle.VehicleStatus.panelAction(choice,GlassVehicleDisplay.HEIGHT,best[0],best[1]);
        if(action<0)return false;
        if(!world.isRemote)com.vandorlabs.vehicle.VehicleStatus.activate(world,pos,player,action);
        return true;
    }

    /** Eye and reach end relative to the block, in blocks, from the authoritative view angles. */
    private static double[][] ray(EntityPlayer player,BlockPos pos){
        double reach=Math.min(8,player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue());
        Vec3d eye=player.getPositionEyes(1).subtract(new Vec3d(pos));
        Vec3d end=eye.add(Vec3d.fromPitchYaw(player.rotationPitch,player.rotationYaw).scale(reach));
        return new double[][]{{eye.x,eye.y,eye.z},{end.x,end.y,end.z}};
    }
    /** Block-relative point into the flat pane's 1/16 frame (see TEProgrammableGlass). */
    private static double[] flat(double[] p,boolean rotated,double depth){
        double x=rotated?p[2]:p[0],z=rotated?1-p[0]:p[2];
        return new double[]{x*16,p[1]*16,z*16-depth};
    }
    /** Block-relative point into a wall's 1/16 frame, turned by 180 - facing angle about the block centre. */
    private static double[] turn(double[] p,float facingAngle){
        double a=Math.toRadians(180-facingAngle),cos=Math.cos(a),sin=Math.sin(a),x=p[0]-.5,z=p[2]-.5;
        return new double[]{(x*cos-z*sin+.5)*16,p[1]*16,(x*sin+z*cos+.5)*16};
    }
}
