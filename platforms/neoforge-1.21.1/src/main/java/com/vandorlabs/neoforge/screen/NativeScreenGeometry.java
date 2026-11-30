package com.vandorlabs.neoforge.screen;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.render.InputSurfaceLayout;
import com.vandorlabs.render.DiagonalScreenProfile;
import net.minecraft.world.phys.AABB;
import java.util.*;
/** Immutable block geometry. Build on settings/state changes and retain with the host projection. */
public record NativeScreenGeometry(AABB bounds,List<AABB> collision,AABB readerPick,boolean shallow) {
 public NativeScreenGeometry(AABB bounds,List<AABB> collision){this(bounds,collision,null,false);}
 public NativeScreenGeometry {Objects.requireNonNull(bounds);collision=List.copyOf(collision);}
 public static NativeScreenGeometry of(ScreenFamily family,ScreenFamily.State state,NativeScreenSettings settings){return of(family,state,settings.scalar().smallInput,settings.scalar().wallPosition,settings.ceilingMounted(),settings.ceilingPosition(),false,settings.shallowDiagonal());}
 public static NativeScreenGeometry of(ScreenFamily family,ScreenFamily.State state,boolean small,int wall,boolean ceiling,int ceilingPosition){
  return of(family,state,small,wall,ceiling,ceilingPosition,false,false);
 }
 public static NativeScreenGeometry of(ScreenFamily family,ScreenFamily.State state,boolean small,int wall,boolean ceiling,int ceilingPosition,boolean chip,boolean shallow){
  Objects.requireNonNull(family);Objects.requireNonNull(state);if(wall < -1||wall>2||ceilingPosition < -1||ceilingPosition>2||family.horizontal&&(state.facing<2)||state.keyboard&&!family.keyboard||state.upper&&!(family.keyboard||family==ScreenFamily.HALF_DIAGONAL)||state.inverted&&family!=ScreenFamily.DIAGONAL)throw new IllegalArgumentException("Invalid screen geometry state");
  AABB bounds=new AABB(0,0,0,1,1,1);List<AABB> collision=new ArrayList<>();
  if(family==ScreenFamily.HALF_CONSOLE){double offset=ceiling?InputSurfaceLayout.ceilingStart(16,ceilingPosition<0?1:ceilingPosition)/16:0;bounds=rotate(new AABB(0,0,offset,1,.5,1+offset),state.facing);}
  else if(family.keyboard){boolean full=family==ScreenFamily.INPUT;InputSurfaceLayout.Box box=ceiling?InputSurfaceLayout.ceilingInput(full,small,ceilingPosition<0?(full?1:2):ceilingPosition).housing:full?InputSurfaceLayout.fullInput(state.keyboard,state.upper,small).housing:InputSurfaceLayout.halfInput(state.keyboard,state.upper,wall<0?(state.upper?2:0):wall,small).housing;bounds=rotate(new AABB(box.x0/16,box.y0/16,box.z0/16,box.x1/16,box.y1/16,box.z1/16),state.facing);}
  else if(family==ScreenFamily.HALF_DIAGONAL)bounds=rotate(new AABB(0,state.upper?.5:0,.5,1,state.upper?1:.5,1),state.facing);
  boolean diagonal=family==ScreenFamily.DIAGONAL;
  shallow=diagonal&&shallow;
  if(diagonal||family==ScreenFamily.HALF_DIAGONAL){
   int first=diagonal?DiagonalScreenProfile.firstSlice(shallow):8;
   boolean upper=diagonal?state.inverted:state.upper;
   if(shallow){
    double height=DiagonalScreenProfile.height(15,true);
    bounds=rotate(new AABB(0,upper?1-height:0,first/16D,1,upper?1:height,1),state.facing);
   }
   for(int slice=first;slice<16;slice++){
    double height=diagonal?DiagonalScreenProfile.height(slice,shallow):(slice-7)/16D;
    collision.add(rotate(new AABB(0,upper?1-height:0,slice/16D,1,upper?1:height,(slice+1)/16D),state.facing));
   }
  }else collision.add(bounds);
  if(!chip||!com.vandorlabs.screen.ScreenChipMount.integrated(family))return new NativeScreenGeometry(bounds,collision,null,shallow);
  var frame=com.vandorlabs.screen.ScreenChipMount.frame(family,state.facing,family==ScreenFamily.DIAGONAL?state.inverted:state.upper,ceiling,ceilingPosition<0?1:ceilingPosition,shallow);var reader=new AABB(frame.bound(0),frame.bound(1),frame.bound(2),frame.bound(3),frame.bound(4),frame.bound(5));
  if(diagonal)return new NativeScreenGeometry(bounds,collision,reader,shallow);
  if(family!=ScreenFamily.HALF_DIAGONAL)return new NativeScreenGeometry(bounds,collision);
  var tray=rotate(new AABB(0,state.upper?15D/16:0,0,1,state.upper?1:1D/16,.5),state.facing);collision.add(0,tray);collision.add(0,reader);return new NativeScreenGeometry(bounds.minmax(reader).minmax(tray),collision);
 }
 public static NativeScreenGeometry of(ScreenFamily family,ScreenFamily.State state,boolean small,int wall,boolean ceiling,int ceilingPosition,boolean chip){
  return of(family,state,small,wall,ceiling,ceilingPosition,chip,false);
 }
 private static AABB rotate(AABB b,int facing){return switch(facing){case 5->new AABB(1-b.maxZ,b.minY,b.minX,1-b.minZ,b.maxY,b.maxX);case 3->new AABB(1-b.maxX,b.minY,1-b.maxZ,1-b.minX,b.maxY,1-b.minZ);case 4->new AABB(b.minZ,b.minY,1-b.maxX,b.maxZ,b.maxY,1-b.minX);default->b;};}
}
