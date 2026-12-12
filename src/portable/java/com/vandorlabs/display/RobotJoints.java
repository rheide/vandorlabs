package com.vandorlabs.display;

import com.vandorlabs.display.DisplayArmGeometry.Vec;
import java.util.ArrayList;
import java.util.List;

/** Elbow settings. A ball adds lateral swing, a linear actuator replaces bending with stroke. */
public final class RobotJoints {
    public static final int CIRCULAR=0, ACTUATOR=1, BALL=2, COUNT=3;
    public final int[] type=new int[RobotArmPose.MAX_JOINTS];
    public final double[] extra=new double[type.length];

    public boolean custom(int count){
        for(int i=0;i<count;i++)if(type[i]!=CIRCULAR)return true;
        return false;
    }

    public void select(int i,int kind){
        type[i]=kind;
        extra[i]=kind==ACTUATOR?100:0;
    }

    /** Local pitch and lateral axes follow all preceding joints. Full stroke is one link. */
    List<Vec> chain(Vec shoulder,Vec normal,Vec radial,double[] angles,double segment,Vec[] axes){
        List<Vec> pivots=new ArrayList<>(angles.length);
        pivots.add(shoulder);
        Vec forward=radial,up=normal,side=normal.cross(radial);
        for(int i=1;i<angles.length;i++){
            int j=i-2;
            if(axes!=null)axes[i]=side;
            double span=segment;
            if(j>=0&&type[j]==ACTUATOR){
                span*=.5+extra[j]/200;
            }else{
                double pitch=Math.toRadians(angles[i]);
                Vec bent=forward.scale(Math.cos(pitch)).add(up.scale(Math.sin(pitch)));
                up=up.scale(Math.cos(pitch)).subtract(forward.scale(Math.sin(pitch)));
                forward=bent;
                if(j>=0&&type[j]==BALL){
                    double swing=Math.toRadians(extra[j]);
                    forward=bent.scale(Math.cos(swing)).add(side.scale(Math.sin(swing)));
                    side=side.scale(Math.cos(swing)).subtract(bent.scale(Math.sin(swing)));
                }
            }
            pivots.add(pivots.get(i-1).add(forward.scale(span)));
        }
        if(axes!=null)axes[angles.length]=side;
        return pivots;
    }

    /** Fit one degree of freedom at a time, from wrist to base, respecting each joint's limits. */
    public double[] fit(RobotArmPose seed,Vec goal,int length){
        double[] angles=seed.angles();
        int last=angles.length-1;
        double segment=4.0*length/last;
        Vec normal=seed.normal,front=Math.abs(normal.z)>.5?RobotArmPose.X:RobotArmPose.Z;
        Vec[] axes=new Vec[angles.length+1];
        for(int pass=0;pass<24;pass++){
            double turn=Math.toRadians(angles[0]);
            Vec radial=front.scale(Math.cos(turn)).add(normal.cross(front).scale(Math.sin(turn)));
            List<Vec> pivots=chain(seed.shoulder,normal,radial,angles,segment,axes);
            Vec tip=pivots.get(last);
            if(tip.subtract(goal).length()<.025)break;
            // Work backwards with the actual link frame, including the axes of turned hinges.
            for(int i=last;i>=1;i--){
                int j=i-2;
                Vec pivot=pivots.get(i-1),forward=pivots.get(i).subtract(pivot).unit();
                if(j>=0&&type[j]==ACTUATOR){
                    double old=extra[j];
                    extra[j]=clamp(old+goal.subtract(tip).dot(forward)*200/segment,0,100);
                    tip=tip.add(forward.scale(segment*(extra[j]-old)/200));
                    angles[i]=0;
                    continue;
                }
                if(j>=0&&type[j]==BALL){
                    Vec axis=forward.cross(axes[i+1]).unit();
                    double old=extra[j];
                    extra[j]=clamp(old+adjust(tip,goal,pivot,axis),-90,90);
                    tip=rotate(tip,pivot,axis,extra[j]-old);
                }
                Vec axis=axes[i].scale(-1);
                double change=adjust(tip,goal,pivot,axis);
                angles[i]=Math.IEEEremainder(angles[i]+change,360);
                tip=rotate(tip,pivot,axis,change);
            }
            angles[0]=Math.IEEEremainder(angles[0]+adjust(tip,goal,seed.shoulder,normal),360);
        }
        return angles;
    }

    private static double adjust(Vec point,Vec goal,Vec pivot,Vec axis){
        Vec a=point.subtract(pivot),b=goal.subtract(pivot);
        double x=a.dot(b)-a.dot(axis)*b.dot(axis),y=axis.dot(a.cross(b));
        return Math.abs(x)+Math.abs(y)<1e-10?0:Math.toDegrees(Math.atan2(y,x));
    }

    private static Vec rotate(Vec point,Vec pivot,Vec axis,double degrees){
        double r=Math.toRadians(degrees),c=Math.cos(r);
        Vec v=point.subtract(pivot);
        return pivot.add(v.scale(c)).add(axis.cross(v).scale(Math.sin(r))).add(axis.scale(axis.dot(v)*(1-c)));
    }

    private static double clamp(double value,double low,double high){return Math.max(low,Math.min(high,value));}
}
