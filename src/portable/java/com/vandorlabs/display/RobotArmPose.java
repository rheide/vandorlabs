package com.vandorlabs.display;

import com.vandorlabs.display.DisplayArmGeometry.Box;
import com.vandorlabs.display.DisplayArmGeometry.Bounds;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Equal-length links sweep a planar arc from the swivelling shoulder to the wrist. Model units are pixels. */
public final class RobotArmPose {
    public static final int BODY=4, JOINT=5, STEEL=6, STRIPE=7;
    public static final int SHELL=8, GRAPHITE=9, FILAMENT=10;
    public static final int MIN_JOINTS=1, MAX_JOINTS=4, MIN_LENGTH=4, MAX_LENGTH=16, DEFAULT_LENGTH=5;
    public static final int FOUNDRY=0, PRISM=1;
    public static final Vec X=new Vec(1,0,0), Y=new Vec(0,1,0), Z=new Vec(0,0,1);
    private static final Vec[] NORMALS={Y.scale(-1),Y,Z.scale(-1),Z,X.scale(-1),X};
    public final Vec tip,attachment,shoulder,elbow,wrist,normal;
    public final List<Box> boxes;
    public final List<Vec> pivots;
    public final Bounds bounds;

    public static Vec home(int face){
        Vec n=NORMALS[face], front=Math.abs(n.z)>.5?X:Z;
        return new Vec(8,8,8).add(n.scale(6)).add(front.scale(9));
    }

    public RobotArmPose(int face,Vec target) {
        this(face,target,MIN_JOINTS,DEFAULT_LENGTH,FOUNDRY);
    }

    /** Length is specified in quarter blocks. Each articulation is an independent elbow between rigid links. */
    public RobotArmPose(int face,Vec target,int joints,int length,int style) {
        int links=joints+1;
        double total=4.0*length;
        normal=NORMALS[face];
        Vec base=new Vec(8,8,8).subtract(normal.scale(8));
        shoulder=base.add(normal.scale(5));
        // The gripper points back toward the mounting plane. Keep it above that plane.
        Vec requested=target.subtract(shoulder);
        Vec flat=requested.subtract(normal.scale(requested.dot(normal)));
        Vec radial=flat.length()<1e-9?(Math.abs(normal.z)>.5?X:Z):flat.unit();
        Vec axle=normal.cross(radial);
        double height=Math.max(2,Math.min(total,requested.dot(normal)+3));
        double reach=Math.min(flat.length(),Math.sqrt(total*total-height*height));
        Vec shoulderToWrist=radial.scale(reach).add(normal.scale(height));
        wrist=shoulder.add(shoulderToWrist);
        tip=wrist.subtract(normal.scale(3));
        attachment=tip.subtract(normal.scale(3));
        pivots=articulate(shoulder,wrist,axle,normal,links,total);
        elbow=pivots.get(1);
        List<Box> parts=new ArrayList<>();
        if(style==PRISM)prism(parts,base,radial,axle);
        else foundry(parts,base,radial,axle);
        parts.add(DisplayArmGeometry.beam(wrist,tip.add(normal.scale(1)),.55,STEEL));
        for(int s:new int[]{-1,1}){
            Vec finger=axle.scale(.7*s);
            parts.add(DisplayArmGeometry.beam(tip.add(normal.scale(1.3)).add(finger),tip.add(finger.scale(.65)),.22,JOINT));
        }
        boxes=Collections.unmodifiableList(parts);
        Bounds result=parts.get(0).bounds();
        for(Box part:parts) result=result.union(part.bounds());
        bounds=result;
    }

    private static List<Vec> articulate(Vec start,Vec end,Vec axle,Vec normal,int links,double total){
        Vec chord=end.subtract(start),along=chord.unit(),bend=along.cross(axle);
        double span=chord.length(),link=total/links;
        List<Vec> chain=new ArrayList<>(links+1);
        chain.add(start);
        if(links==2){
            double rise=Math.sqrt(Math.max(0,link*link-span*span/4));
            chain.add(start.add(chord.scale(.5)).add(bend.scale(rise)));
        }else{
            // The chord of equally spaced points on a circular arc decreases monotonically
            // from the full link span to zero over this interval.
            double low=0,high=Math.PI*2/links;
            for(int i=0;i<32;i++){
                double step=(low+high)*.5;
                double distance=link*Math.sin(links*step*.5)/Math.sin(step*.5);
                if(distance>span)low=step;else high=step;
            }
            double angle=(low+high)*.5;
            Vec[] delta=new Vec[links];
            double lift=0,minLift=0;
            int lowest=0;
            for(int i=0;i<links;i++){
                double direction=(links-1-2*i)*angle*.5;
                delta[i]=along.scale(link*Math.cos(direction)).add(bend.scale(link*Math.sin(direction)));
                lift+=delta[i].dot(normal);
                if(lift<minLift){minLift=lift;lowest=i+1;}
            }
            // A long chain folded immediately above its mount can otherwise put an elbow
            // through the support. Starting after the lowest pivot lifts that fold clear
            // while preserving every link's length and the exact summed displacement.
            int first=minLift < -2?lowest:0;
            Vec previous=start;
            for(int i=0;i<links-1;i++){
                previous=previous.add(delta[(first+i)%links]);
                chain.add(previous);
            }
        }
        chain.add(end);
        return Collections.unmodifiableList(chain);
    }

    private void foundry(List<Box> parts,Vec base,Vec radial,Vec axle){
        plate(parts,JOINT,base.add(normal.scale(1)),radial,axle,normal,5.5,5.5,1);
        plate(parts,STEEL,base.add(normal.scale(2.25)),radial,axle,normal,4,4,.4);
        parts.add(DisplayArmGeometry.beam(base.add(normal.scale(2.5)),shoulder,2.7,BODY));
        for(int i=1;i<pivots.size();i++){
            Vec a=pivots.get(i-1),b=pivots.get(i);
            if(i==1){
                for(int side:new int[]{-1,1}){
                    Vec offset=axle.scale(1.25*side);
                    parts.add(DisplayArmGeometry.beam(a.add(offset),b.add(offset),.8,BODY));
                }
            }else{
                parts.add(DisplayArmGeometry.beam(a,b,1.05,BODY));
                parts.add(DisplayArmGeometry.beam(a.add(normal.scale(1.35)),b,.38,STEEL));
            }
            if(i<pivots.size()-1)hinge(parts,b,axle,1.85,2.15);
        }
        hinge(parts,shoulder,axle,2.3,2.6);
        hinge(parts,wrist,axle,1.15,1.35);
    }

    /** Paired graphite rails run through pearl armour collars with cyan joint bearings. */
    private void prism(List<Box> parts,Vec base,Vec radial,Vec axle){
        plate(parts,GRAPHITE,base.add(normal.scale(.8)),radial,axle,normal,4.6,4.6,.8);
        plate(parts,FILAMENT,base.add(normal.scale(1.8)),radial,axle,normal,4,4,.3);
        plate(parts,SHELL,base.add(normal.scale(2.7)),radial,axle,normal,3.4,3.4,.65);
        for(int i=1;i<pivots.size();i++){
            Vec a=pivots.get(i-1),b=pivots.get(i),d=b.subtract(a);
            double taper=1-.45*(double)(i-1)/(pivots.size()-1);
            for(int sign:new int[]{-1,1}){
                Vec rail=axle.scale(sign*1.2*taper);
                parts.add(DisplayArmGeometry.beam(a.add(rail),b.add(rail),.45*taper,GRAPHITE));
            }
            parts.add(DisplayArmGeometry.beam(a,b,.37*taper,FILAMENT));
            parts.add(DisplayArmGeometry.beam(a.add(d.scale(.15)),a.add(d.scale(.48)),1.45*taper,SHELL));
        }
        for(Vec joint:pivots){
            plate(parts,GRAPHITE,joint,radial,axle,normal,1.18,1.6,1.18);
            for(int sign:new int[]{-1,1})
                plate(parts,FILAMENT,joint.add(axle.scale(1.75*sign)),radial,axle,normal,.74,.15,.74);
        }
    }

    private static void plate(List<Box> parts,int kind,Vec at,Vec along,Vec side,Vec up,double a,double b,double c){
        parts.add(new Box(kind,at,along,side,up,a,b,c));
    }

    private static void hinge(List<Box> parts,Vec center,Vec axis,double radius,double half){
        parts.add(DisplayArmGeometry.beam(center.subtract(axis.scale(half)),center.add(axis.scale(half)),radius,JOINT));
        for(int side:new int[]{-1,1}){
            Vec end=center.add(axis.scale(half*side));
            // A shallow cap has a different axial length to its cross section.
            Vec across=Math.abs(axis.y)>.9?X:Y;
            Vec u=across.cross(axis).unit(),v=axis.cross(u);
            plate(parts,STRIPE,end,u,v,axis,radius*.56,radius*.56,.22);
        }
    }
}
