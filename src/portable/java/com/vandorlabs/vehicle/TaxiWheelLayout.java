package com.vandorlabs.vehicle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Taxi running-gear roles from ground contacts. Contacts are grouped into axles across the craft; the axle at
 * one end steers and the remaining axles stay fixed, and the craft turns about the middle of the fixed axles.
 * <ul>
 * <li>Tricycle (one nose wheel, two or more main wheels behind): the nose axle steers.</li>
 * <li>Taildragger (two or more main wheels in front, fewer behind): the tail axle steers, turning the other way.</li>
 * <li>Equal ends (2 + 2, cars and trucks): the front axle steers.</li>
 * <li>A single axle or tracks keep the original behaviour: every wheel steers and the craft turns about its centre.</li>
 * </ul>
 */
public final class TaxiWheelLayout {
    public static final int FIXED=0,STEER=1,REAR_STEER=-1;
    public enum Kind { CENTRE, TRICYCLE, TAILDRAGGER, EQUAL }
    /** Contacts in the same axle lie within this distance along the craft. */
    public static final double AXLE_TOLERANCE=1.01;

    public final Kind kind;
    /** Ground contacts on the foremost axle. Zero means there is no distinct front axle. */
    public final int frontWheels;
    /** Role per input contact, in input order. */
    private final int[] roles;
    /** Forward coordinate the craft turns about, or NaN to turn about the structure centre. */
    public final double pivotForward;

    private TaxiWheelLayout(Kind kind,int[] roles,double pivotForward,int frontWheels){this.frontWheels=frontWheels;this.kind=kind;this.roles=roles;this.pivotForward=pivotForward;}

    private static final double NORMAL_LOCK = 18;
    private static final double NORMAL_TANGENT = Math.tan(Math.toRadians(NORMAL_LOCK));

    private static final double SINGLE_GAIN = Math.tan(Math.toRadians(63)) / NORMAL_TANGENT;
    private static final double MULTI_GAIN = Math.tan(Math.toRadians(59)) / NORMAL_TANGENT;

    public static float wheelAngle(double radiusFactor, double speed, int frontWheels) {
        return (float)Math.toDegrees(Math.atan(NORMAL_TANGENT * crawlGain(radiusFactor, speed, frontWheels)));
    }

    public static double crawlGain(double radiusFactor, double speed, int frontWheels) {
        double leverage = Math.min(1, Math.max(0, (radiusFactor - 1) / 3));
        double crawl = Math.max(0, 1 - Math.abs(speed) / .12);
        double peak = frontWheels == 1 ? SINGLE_GAIN : frontWheels > 1 ? MULTI_GAIN : 3;
        return 1 + (peak - 1) * leverage * crawl * crawl;
    }

    public int role(int contact){return roles[contact];}
    public boolean centred(){return kind==Kind.CENTRE;}

    /**
     * @param forward each contact's coordinate along the craft axis
     * @param frontSign +1 when the craft's front is toward larger coordinates, -1 otherwise
     */
    public static TaxiWheelLayout of(double[] forward,int frontSign){
        int n=forward.length;int[] roles=new int[n];
        Integer[] order=new Integer[n];for(int i=0;i<n;i++)order[i]=i;
        // Front first.
        Arrays.sort(order,(a,b)->Double.compare(forward[b]*frontSign,forward[a]*frontSign));
        List<List<Integer>> axles=new ArrayList<>();
        for(int index:order){
            List<Integer> last=axles.isEmpty()?null:axles.get(axles.size()-1);
            if(last!=null&&Math.abs(forward[last.get(0)]-forward[index])<=AXLE_TOLERANCE)last.add(index);
            else axles.add(new ArrayList<>(Collections.singletonList(index)));
        }
        if(axles.size()<2){Arrays.fill(roles,STEER);return new TaxiWheelLayout(Kind.CENTRE,roles,Double.NaN,0);}
        List<Integer> front=axles.get(0),rear=axles.get(axles.size()-1);
        boolean tail=front.size()>rear.size();
        Kind kind=tail?Kind.TAILDRAGGER:front.size()<rear.size()?Kind.TRICYCLE:Kind.EQUAL;
        List<Integer> steering=tail?rear:front;
        double sum=0;int count=0;
        for(List<Integer> axle:axles){
            boolean steers=axle==steering;
            for(int index:axle){roles[index]=steers?(tail?REAR_STEER:STEER):FIXED;if(!steers){sum+=forward[index];count++;}}
        }
        return new TaxiWheelLayout(kind,roles,sum/count,front.size());
    }
}
