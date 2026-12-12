package com.vandorlabs.display;

import com.vandorlabs.display.DisplayArmGeometry.Box;
import com.vandorlabs.display.DisplayArmGeometry.Bounds;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Articulated links run from the swivelling shoulder to the wrist. Model units are pixels. */
public final class RobotArmPose {
    public static final int BODY=4, JOINT=5, STEEL=6, STRIPE=7;
    public static final int SHELL=8, GRAPHITE=9, FILAMENT=10, OBSIDIAN=11, VIOLET=12, PLASMA=13, PIN=14;
    public static final int MIN_JOINTS=1, MAX_JOINTS=4, MIN_LENGTH=4, MAX_LENGTH=16, DEFAULT_LENGTH=5;
    public static final int FOUNDRY=0, PRISM=1, CYBER=2;
    public static final Vec X=new Vec(1,0,0), Y=new Vec(0,1,0), Z=new Vec(0,0,1);
    private static final Vec[] NORMALS={Y.scale(-1),Y,Z.scale(-1),Z,X.scale(-1),X};
    public final Vec tip,attachment,shoulder,elbow,wrist,normal;
    private final double[] angles; // Base swivel, shoulder elevation, then relative elbow bends.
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
        this(face,target,joints,length,style,null);
    }

    public RobotArmPose(int face,Vec target,int joints,int length,int style,double[] manual){
        this(face,target,joints,length,style,manual,null);
    }

    public RobotArmPose(int face,Vec target,int joints,int length,int style,double[] manual,RobotJoints settings){
        int links=joints+1;
        double total=4.0*length;
        normal=NORMALS[face];
        Vec base=new Vec(8,8,8).subtract(normal.scale(8));
        shoulder=base.add(normal.scale(5));
        // The gripper points back toward the mounting plane. Keep it above that plane.
        Vec front=Math.abs(normal.z)>.5?X:Z;
        Vec side=normal.cross(front);
        Vec radial;
        if(manual==null){
            Vec requested=target.subtract(shoulder);
            Vec flat=requested.subtract(normal.scale(requested.dot(normal)));
            radial=flat.length()<1e-9?front:flat.unit();
            double height=Math.max(2,Math.min(total,requested.dot(normal)+3));
            double reach=Math.min(flat.length(),Math.sqrt(total*total-height*height));
            Vec end=shoulder.add(radial.scale(reach)).add(normal.scale(height));
            pivots=articulate(shoulder,end,normal.cross(radial),normal,links,total);
            angles=measure(pivots,normal,radial,Math.toDegrees(Math.atan2(radial.dot(side),radial.dot(front))));
        }else{
            if(manual.length!=links+1)throw new IllegalArgumentException("Wrong Robot Arm joint count");
            angles=manual.clone();
            double yaw=Math.toRadians(angles[0]);
            radial=front.scale(Math.cos(yaw)).add(side.scale(Math.sin(yaw)));
            RobotJoints types=settings==null?new RobotJoints():settings;
            pivots=Collections.unmodifiableList(types.chain(shoulder,normal,radial,angles,total/links,null));
        }
        Vec axle=normal.cross(radial);
        wrist=pivots.get(links);
        tip=wrist.subtract(normal.scale(3));
        attachment=tip.subtract(normal.scale(3));
        elbow=pivots.get(1);
        List<Box> parts=new ArrayList<>();
        if(style==CYBER)cyber(parts,base,radial,axle);
        else if(style==PRISM)prism(parts,base,radial,axle);
        else foundry(parts,base,radial,axle);
        if(settings!=null)for(int i=0;i<joints;i++){
            Vec pivot=pivots.get(i+1),link=pivots.get(i+2).subtract(pivot);
            if(settings.type[i]==RobotJoints.ACTUATOR)
                parts.add(DisplayArmGeometry.beam(pivot,pivot.add(link.unit().scale(total/links*.45)),1.52,STEEL));
            if(settings.type[i]==RobotJoints.BALL)
                plate(parts,STEEL,pivot,radial.add(normal).unit(),axle,normal.subtract(radial).unit(),1.55,1.7,1.55);
        }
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

    public double[] angles(){return angles.clone();}
    public double angle(int index){return angles[index];}

    private static double[] measure(List<Vec> chain,Vec normal,Vec radial,double yaw){
        double[] measured=new double[chain.size()];
        measured[0]=yaw;
        double previous=0;
        for(int i=1;i<chain.size();i++){
            Vec link=chain.get(i).subtract(chain.get(i-1));
            double pitch=Math.toDegrees(Math.atan2(link.dot(normal),link.dot(radial)));
            measured[i]=Math.IEEEremainder(pitch-previous,360);
            previous=pitch;
        }
        return measured;
    }

    /** Keep the current bend solution when dragging a hand-posed chain. */
    public RobotArmPose dragged(int face,Vec goal,int joints,int length,int style){
        RobotArmPose targetPose=new RobotArmPose(face,goal,joints,length,style);
        Vec delta=targetPose.wrist.subtract(shoulder);
        Vec flat=delta.subtract(normal.scale(delta.dot(normal)));
        double yaw=flat.length()<1e-8?angles[0]:targetPose.angles[0];
        // The same bending plane can be reached from either side of the swivel.
        if(Math.abs(Math.IEEEremainder(yaw-angles[0],360))>90)yaw=Math.IEEEremainder(yaw+180,360);
        double[] next=angles();
        next[0]=yaw;
        Vec front=Math.abs(normal.z)>.5?X:Z;
        double turn=Math.toRadians(yaw);
        Vec radial=front.scale(Math.cos(turn)).add(normal.cross(front).scale(Math.sin(turn)));
        RobotArmPose seed=new RobotArmPose(face,goal,joints,length,style,next);
        List<Vec> chain=new ArrayList<>(seed.pivots);
        double segment=4.0*length/(joints+1);
        for(int pass=0;pass<32;pass++){
            int last=chain.size()-1;
            if(chain.get(last).subtract(targetPose.wrist).length()<.025){
                return new RobotArmPose(face,goal,joints,length,style,measure(chain,normal,radial,yaw));
            }
            chain.set(last,targetPose.wrist);
            for(int i=last-1;i>=0;i--)
                chain.set(i,atDistance(chain.get(i+1),chain.get(i),segment,normal));
            chain.set(0,shoulder);
            for(int i=1;i<=last;i++)
                chain.set(i,atDistance(chain.get(i-1),chain.get(i),segment,normal));
        }
        return targetPose;
    }

    private static Vec atDistance(Vec fixed,Vec moving,double distance,Vec fallback){
        Vec delta=moving.subtract(fixed);
        return fixed.add((delta.length()<1e-8?fallback:delta.unit()).scale(distance));
    }

    /** Matches the renderer's Y (yaw), X (pitch), Z (roll) transforms. */
    public static Vec payloadAxis(Vec axis,int yaw,int pitch,int roll){
        return rotated(rotated(rotated(axis,Z,roll),X,pitch),Y,yaw);
    }
    private static Vec rotated(Vec v,Vec axis,int degrees){
        double radians=Math.toRadians(degrees),cos=Math.cos(radians);
        return v.scale(cos).add(axis.cross(v).scale(Math.sin(radians))).add(axis.scale(axis.dot(v)*(1-cos)));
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

    /** Slate shells frame a muted violet core with brushed metal pins. */
    private void cyber(List<Box> parts,Vec base,Vec radial,Vec axle){
        plate(parts,OBSIDIAN,base.add(normal.scale(.8)),radial,axle,normal,5,4,.8);
        plate(parts,PLASMA,base.add(normal.scale(1.8)),radial,axle,normal,4.2,3.3,.3);
        plate(parts,VIOLET,base.add(normal.scale(2.65)),radial,axle,normal,3.5,2.7,.6);
        for(int i=1;i<pivots.size();i++){
            Vec a=pivots.get(i-1),b=pivots.get(i),link=b.subtract(a);
            double width=2.2-.25*(i-1);
            parts.add(DisplayArmGeometry.beam(a,b,.36,PLASMA));
            for(int sign:new int[]{-1,1}){
                Vec crown=a.add(link.scale(.40)).add(axle.scale(width*sign));
                parts.add(DisplayArmGeometry.beam(a.add(link.scale(.06)),crown,.72,VIOLET));
                parts.add(DisplayArmGeometry.beam(crown,b.subtract(link.scale(.08)),.48,OBSIDIAN));
            }
        }
        Vec diagonal=radial.add(normal).unit(),other=normal.subtract(radial).unit();
        for(Vec joint:pivots){
            plate(parts,OBSIDIAN,joint,diagonal,axle,other,1.55,1.75,1.55);
            for(int sign:new int[]{-1,1})
                plate(parts,PIN,joint.add(axle.scale(1.84*sign)),diagonal,axle,other,.66,.15,.66);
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
