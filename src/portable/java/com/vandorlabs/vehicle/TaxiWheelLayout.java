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
    /** Role per input contact, in input order. */
    private final int[] roles;
    /** Forward coordinate the craft turns about, or NaN to turn about the structure centre. */
    public final double pivotForward;

    private TaxiWheelLayout(Kind kind,int[] roles,double pivotForward){this.kind=kind;this.roles=roles;this.pivotForward=pivotForward;}

    /** Extra steering lock for long turning radii, tapering to normal by 0.12 blocks/tick. */
    public static double crawlGain(double radiusFactor, double speed) {
        double leverage = Math.min(1, Math.max(0, (radiusFactor - 1) / 3));
        double crawl = Math.max(0, 1 - Math.abs(speed) / .12);
        return 1 + 2 * leverage * crawl * crawl;
    }

    public static float wheelAngle(double gain) {
        return gain == 1 ? 18F : (float)Math.toDegrees(Math.atan(Math.tan(Math.toRadians(18)) * gain));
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
        if(axles.size()<2){Arrays.fill(roles,STEER);return new TaxiWheelLayout(Kind.CENTRE,roles,Double.NaN);}
        List<Integer> front=axles.get(0),rear=axles.get(axles.size()-1);
        boolean tail=front.size()>rear.size();
        Kind kind=tail?Kind.TAILDRAGGER:front.size()<rear.size()?Kind.TRICYCLE:Kind.EQUAL;
        List<Integer> steering=tail?rear:front;
        double sum=0;int count=0;
        for(List<Integer> axle:axles){
            boolean steers=axle==steering;
            for(int index:axle){roles[index]=steers?(tail?REAR_STEER:STEER):FIXED;if(!steers){sum+=forward[index];count++;}}
        }
        return new TaxiWheelLayout(kind,roles,sum/count);
    }
}
