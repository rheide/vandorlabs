package com.vandorlabs.display;

import com.vandorlabs.display.DisplayArmGeometry.Box;
import com.vandorlabs.display.DisplayArmGeometry.Bounds;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Planar two-link inverse kinematics on a swivelling shoulder, in Minecraft pixels. */
public final class RobotArmPose {
    public static final int BODY=4, JOINT=5, STEEL=6, STRIPE=7;
    private static final double LINK=10;
    public static final Vec X=new Vec(1,0,0), Y=new Vec(0,1,0), Z=new Vec(0,0,1);
    private static final Vec[] NORMALS={Y.scale(-1),Y,Z.scale(-1),Z,X.scale(-1),X};
    public final Vec tip,attachment,shoulder,elbow,wrist,normal;
    public final List<Box> boxes;
    public final Bounds bounds;

    public static Vec home(int face){
        Vec n=NORMALS[face], front=Math.abs(n.z)>.5?X:Z;
        return new Vec(8,8,8).add(n.scale(6)).add(front.scale(9));
    }

    public RobotArmPose(int face,Vec target) {
        normal=NORMALS[face];
        Vec base=new Vec(8,8,8).subtract(normal.scale(8));
        shoulder=base.add(normal.scale(5));
        // The gripper points back toward the mounting plane. Keep it above that plane.
        Vec requested=target.subtract(shoulder);
        Vec flat=requested.subtract(normal.scale(requested.dot(normal)));
        Vec radial=flat.length()<1e-9?(Math.abs(normal.z)>.5?X:Z):flat.unit();
        Vec axle=normal.cross(radial);
        double height=Math.max(2,Math.min(2*LINK,requested.dot(normal)+3));
        double reach=Math.min(flat.length(),Math.sqrt(4*LINK*LINK-height*height));
        Vec shoulderToWrist=radial.scale(reach).add(normal.scale(height));
        wrist=shoulder.add(shoulderToWrist);
        tip=wrist.subtract(normal.scale(3));
        attachment=tip.subtract(normal.scale(3));
        double half=shoulderToWrist.length()/2;
        Vec bend=shoulderToWrist.unit().cross(axle);
        elbow=shoulder.add(shoulderToWrist.scale(.5)).add(bend.scale(Math.sqrt(Math.max(0,LINK*LINK-half*half))));
        List<Box> parts=new ArrayList<>();
        plate(parts,JOINT,base.add(normal.scale(1)),radial,axle,normal,5.5,5.5,1);
        plate(parts,STEEL,base.add(normal.scale(2.25)),radial,axle,normal,4,4,.4);
        parts.add(DisplayArmGeometry.beam(base.add(normal.scale(2.5)),shoulder,2.7,BODY));
        for(int side:new int[]{-1,1}){
            Vec offset=axle.scale(1.25*side);
            parts.add(DisplayArmGeometry.beam(shoulder.add(offset),elbow.add(offset),.8,BODY));
        }
        parts.add(DisplayArmGeometry.beam(elbow,wrist,1.05,BODY));
        parts.add(DisplayArmGeometry.beam(elbow.add(normal.scale(1.35)),wrist,0.38,STEEL));
        hinge(parts,shoulder,axle,2.3,2.6);
        hinge(parts,elbow,axle,1.85,2.15);
        hinge(parts,wrist,axle,1.15,1.35);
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
