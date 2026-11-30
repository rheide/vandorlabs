package com.vandorlabs.neoforge.door;

import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.IrisShutter;
import com.vandorlabs.render.LargeDoorMount;
import com.vandorlabs.render.SpaceDoorControlPanel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Gameplay aperture, indexed selection and contained-fluid geometry share the current Iris phase. */
public final class NativeIrisGeometryChecks {
    private static int checks;

    private static void need(boolean result,String message){
        checks++;
        if(!result)throw new AssertionError(message);
    }

    private static NativeDoorSettings settings(int direction,int blades,int depth,boolean corners){
        var defaults=NativeDoorSettings.fresh(false,true);
        var door=new SpaceDoorData(2,1,corners,direction,depth==0,true,false,0,false);
        return new NativeDoorSettings(door,-1,-1,false,depth,0,0,127,defaults.frames(),defaults.glass(),blades,corners);
    }

    private static Vec3 point(Direction face,boolean horizontal,double x,double y,double z){
        Vec3 upright=switch(face){
            case SOUTH -> new Vec3(x,y,z);
            case NORTH -> new Vec3(1-x,y,1-z);
            case EAST -> new Vec3(z,y,1-x);
            case WEST -> new Vec3(1-z,y,x);
            default -> throw new IllegalArgumentException("Horizontal facing required");
        };
        if(!horizontal)return upright;
        return LargeDoorMount.horizontal((a,b,c,d,e,f)->new Vec3(a,b,c),face.get2DDataValue(),
                upright.x,upright.y,upright.z,upright.x,upright.y,upright.z);
    }

    private static boolean contains(VoxelShape shape,Vec3 point){
        return shape.toAabbs().stream().anyMatch(b->b.contains(point));
    }

    private static double volume(VoxelShape shape){
        return shape.toAabbs().stream().mapToDouble(b->b.getXsize()*b.getYsize()*b.getZsize()).sum();
    }

    private static void ordinary(){
        for(Direction face:Direction.Plane.HORIZONTAL)for(int depth=0;depth<3;depth++)
            for(int direction:new int[]{SpaceDoorData.IRIS,SpaceDoorData.IRIS_FULL})for(int blades=4;blades<=8;blades++){
                var cfg=settings(direction,blades,depth,false);
                for(boolean paired:new boolean[]{false,true})for(boolean upper:new boolean[]{false,true}){
                    boolean left=paired;
                    double center=.5+SpaceDoorData.positionOffset(true,false,false,depth);
                    Vec3 bore=point(face,false,paired?.06:.5,upper?.06:.94,center);
                    Vec3 corner=point(face,false,.98,upper?.98:.02,center);
                    var closed=NativeDoorGeometry.shape(cfg,face,true,left,paired,upper,0,true);
                    var moving=NativeDoorGeometry.shape(cfg,face,true,left,paired,upper,8,true);
                    var open=NativeDoorGeometry.shape(cfg,face,true,left,paired,upper,IrisShutter.STEPS,true);
                    need(contains(closed,bore)&&contains(closed,corner),"ordinary closed pose covers bore and corners");
                    need(!contains(open,bore),"ordinary open pose clears the bore");
                    need(contains(open,corner)==!cfg.fullIris(),"ordinary inset corners stay solid");
                    need(volume(moving)<volume(closed)&&volume(moving)>volume(open),"ordinary intermediate pose has partially retracted blades");
                    var shutFluid=NativeDoorFluidGeometry.build(cfg,face,false,left,paired,upper,0,2048,22,-2048).volume();
                    var openFluid=NativeDoorFluidGeometry.build(cfg,face,true,left,paired,upper,IrisShutter.STEPS,2048,22,-2048).volume();
                    need(shutFluid.sideAt(bore.x,bore.y,bore.z)==-1&&openFluid.sideAt(bore.x,bore.y,bore.z)>=0,"ordinary contained fluid follows the clear bore");
                    need((openFluid.sideAt(corner.x,corner.y,corner.z)<0)==!cfg.fullIris(),"ordinary contained fluid respects inset corners");
                }
            }
        var cfg=settings(SpaceDoorData.IRIS_FULL,6,0,false);
        var center=NativeDoorGeometry.trace(cfg,true,Direction.SOUTH,true,false,false,SpaceDoorControlPanel.Side.NONE,false,false,
                IrisShutter.STEPS,.5,.94,-1,.5,.94,2);
        need(center==null,"regular indexed ray passes through the open bore");
        boolean parked=false;
        for(double x=-1;x<0&&!parked;x+=.05)for(double y=.1;y<.95&&!parked;y+=.05)
            parked=NativeDoorGeometry.trace(cfg,true,Direction.SOUTH,true,false,false,SpaceDoorControlPanel.Side.NONE,false,false,
                    IrisShutter.STEPS,x,y,-1,x,y,2)!=null;
        need(parked,"regular open Full Iris remains selectable by its exposed blades");
        var diagonal=settings(0,5,0,true);
        var frame=NativeDoorGeometry.shape(diagonal,Direction.SOUTH,true,true,true,false,0,true);
        need(contains(frame,new Vec3(.98,.02,.5))&&!contains(frame,new Vec3(.1,.94,.5)),"ordinary open sliding diagonal frame retains corners and clears bore");
    }

    private static void large(){
        var anchor=new BlockPos(-51,70,43);
        var base=Vec3.atLowerCornerOf(anchor);
        for(Direction face:Direction.Plane.HORIZONTAL)for(boolean horizontal:new boolean[]{false,true})
            for(int cols=1;cols<=2;cols++)for(int rows=1;rows<=2;rows++)
                for(int direction:new int[]{SpaceDoorData.IRIS,SpaceDoorData.IRIS_FULL}){
                    var cfg=settings(direction,7,0,false);
                    int w=cols*3,h=rows*3;
                    Vec3 bore=point(face,horizontal,w*.5-.2,h*.5-.2,.5).add(base);
                    Vec3 corner=point(face,horizontal,.02,.02,.5).add(base);
                    var closed=NativeLargeDoorGeometry.build(NativeLargeDoorGeometry.key(cfg,face,true,horizontal,0),anchor,cols,rows);
                    var moving=NativeLargeDoorGeometry.build(NativeLargeDoorGeometry.key(cfg,face,true,horizontal,8),anchor,cols,rows);
                    var open=NativeLargeDoorGeometry.build(cfg,face,true,anchor,horizontal,cols,rows);
                    need(closed.boxes().stream().anyMatch(b->b.contains(bore))&&open.boxes().stream().noneMatch(b->b.contains(bore)),"Large joined and horizontal endpoints preserve the bore");
                    need(open.boxes().stream().anyMatch(b->b.contains(corner))==!cfg.fullIris(),"Large inset frame retains the physical corners");
                    Vec3 start=point(face,horizontal,w*.5-.2,h*.5-.2,-2).add(base);
                    Vec3 end=point(face,horizontal,w*.5-.2,h*.5-.2,3).add(base);
                    need(NativeLargeDoorGeometry.trace(closed,start.x,start.y,start.z,end.x,end.y,end.z)!=null,"Large index hits closed leaves");
                    need(NativeLargeDoorGeometry.trace(open,start.x,start.y,start.z,end.x,end.y,end.z)==null,"Large index passes through the open bore");
                    int col=(int)(w*.5-.2),row=(int)(h*.5-.2);
                    var closedPart=closed.part(col,row);
                    Vec3 local=bore.subtract(Vec3.atLowerCornerOf(closedPart.pos()));
                    need(contains(closedPart.collisionShape(),local)&&!contains(open.part(col,row).outlineShape(),local),"Large part shapes follow the actual aperture");
                    double area=0;
                    for(int x=0;x<w;x++)for(int y=0;y<h;y++)area+=volume(moving.part(x,y).collisionShape());
                    need(area>0&&area<w*h*.326,"Large intermediate phase remains partially obstructed");
                    var fluid=NativeLargeDoorFluidGeometry.build(cfg,open,col,row).volume();
                    need(fluid.sideAt(local.x,local.y,local.z)>=0,"Large fluid occupies the open bore");
                    if(cfg.fullIris()){
                        boolean parked=false;
                        for(double x=-1;x<0&&!parked;x+=.125)for(double y=.125;y<h&&!parked;y+=.125){
                            var near=point(face,horizontal,x,y,-1).add(base);
                            var far=point(face,horizontal,x,y,2).add(base);
                            var hit=NativeLargeDoorGeometry.trace(open,near.x,near.y,near.z,far.x,far.y,far.z);
                            if(hit!=null){
                                var owner=NativeLargeDoorGeometry.owner(open,hit.x,hit.y,hit.z);
                                need(NativeLargeDoorLifecycle.distance(anchor,owner,face.getCounterClockWise())==0,"Large overhang is owned by its outer column");
                                parked=true;
                            }
                        }
                        need(parked,"Large open Full Iris keeps exposed blade tips targetable");
                    }
                    need(moving.retainedBytes()<4*1024*1024,"Large Iris phase stays within the checked snapshot budget");
                }
        var frame=NativeLargeDoorGeometry.build(settings(0,5,0,true),Direction.SOUTH,true,BlockPos.ZERO);
        need(frame.boxes().stream().anyMatch(b->b.contains(.15,.15,.34)),"Large diagonal contour extends the square jambs");
    }

    public static void main(String[] args){
        ordinary();
        large();
        System.out.println("Native Iris geometry PASS checks="+checks+" ordinary, paired, mounted and joined aperture, parked rays, fluid and diagonal frames");
    }
}
