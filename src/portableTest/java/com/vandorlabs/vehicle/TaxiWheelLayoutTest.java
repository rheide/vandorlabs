package com.vandorlabs.vehicle;

/** Taxi wheel roles for common landing-gear layouts. */
public final class TaxiWheelLayoutTest {
    public static void main(String[] args){
        // Craft facing north (front toward smaller z): nose wheel at z=0, mains at z=6.
        TaxiWheelLayout tricycle=TaxiWheelLayout.of(new double[]{0,6,6},-1);
        need(tricycle.kind==TaxiWheelLayout.Kind.TRICYCLE&&tricycle.role(0)==TaxiWheelLayout.STEER
                &&tricycle.role(1)==TaxiWheelLayout.FIXED&&tricycle.role(2)==TaxiWheelLayout.FIXED&&tricycle.pivotForward==6,"tricycle: nose steers, turns about the mains");
        // The same craft facing south: front is toward larger z, so the single wheel at z=6 is the nose.
        TaxiWheelLayout reversed=TaxiWheelLayout.of(new double[]{6,0,0},1);
        need(reversed.kind==TaxiWheelLayout.Kind.TRICYCLE&&reversed.role(0)==TaxiWheelLayout.STEER&&reversed.pivotForward==0,"facing decides the front");
        TaxiWheelLayout tail=TaxiWheelLayout.of(new double[]{2,2,9},-1);
        need(tail.kind==TaxiWheelLayout.Kind.TAILDRAGGER&&tail.role(2)==TaxiWheelLayout.REAR_STEER&&tail.role(0)==TaxiWheelLayout.FIXED&&tail.pivotForward==2,"taildragger: tail steers the other way, turns about the mains");
        TaxiWheelLayout car=TaxiWheelLayout.of(new double[]{1,1,5,5},-1);
        need(car.kind==TaxiWheelLayout.Kind.EQUAL&&car.role(0)==TaxiWheelLayout.STEER&&car.role(2)==TaxiWheelLayout.FIXED&&car.pivotForward==5,"2 + 2: front steers, turns about the rear axle");
        TaxiWheelLayout truck=TaxiWheelLayout.of(new double[]{0,0,8,8,10,10},-1);
        need(truck.role(0)==TaxiWheelLayout.STEER&&truck.role(2)==TaxiWheelLayout.FIXED&&truck.role(5)==TaxiWheelLayout.FIXED&&truck.pivotForward==9,"three axles: turns between the fixed rear axles");
        TaxiWheelLayout wide=TaxiWheelLayout.of(new double[]{3,3.5,3},-1);
        need(wide.centred()&&wide.role(1)==TaxiWheelLayout.STEER&&Double.isNaN(wide.pivotForward),"one axle (large wheels off-centre) keeps centre turning");
        need(TaxiWheelLayout.of(new double[]{},1).centred(),"no contacts");
        need(reversed.frontWheels==1 && tail.frontWheels==2 && truck.frontWheels==2 && wide.frontWheels==0,"distinct front axle follows the craft heading");
        need(TaxiWheelLayout.of(new double[]{0,.5,1,31,31,31},-1).frontWheels==3,"three grounded front wheels share the foremost axle");
        for (int direction : new int[]{-1, 1}) {
            float previous = 63;
            for (int i=0; i<=30; i++) {
                float angle=TaxiWheelLayout.wheelAngle(8, direction*i/100D, tricycle.frontWheels);
                float paired=TaxiWheelLayout.wheelAngle(8, direction*i/100D, car.frontWheels);
                if(i==0) need(paired==59 && angle==63,"one nose wheel has more lock than paired fronts");
                if(i<12) need(TaxiWheelLayout.crawlGain(8,direction*i/100D,1)>TaxiWheelLayout.crawlGain(8,direction*i/100D,2),"single nose turns hull more tightly");
                if(i>=12) need(paired==angle,"same rolling angle");
                need(angle<=previous && previous-angle<7, "smooth speed taper");
                if(i==8) need(angle<28,"limited walking-speed lock");
                if(i>=12) need(angle==18, "ordinary rolling lock");
                previous=angle;
            }
        }
        System.out.println("TaxiWheelLayoutTest PASS");
    }
    private static void need(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
