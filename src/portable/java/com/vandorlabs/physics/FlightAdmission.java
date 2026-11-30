package com.vandorlabs.physics;

/** First physical or crew requirement visible on a full-size Vehicle Status display. */
public final class FlightAdmission {
    private FlightAdmission(){}
    public static String blocker(boolean hasPropulsion,double thrust,long fuel,double mass,boolean seated){
        if(!hasPropulsion)return "Flight needs a Maxwell Drive or thrusters";
        if(thrust<=0)return fuel<=0?"Flight: fuel the Maxwell Drive":"Flight: Maxwell Drive has no throttle";
        if(mass<=0)return "Flight: weighing the craft...";
        if(!FlightEnvelope.canFly(mass,thrust))
            return "Flight: weight "+Math.round(mass)+" > limit "+(long)Math.floor(FlightEnvelope.takeoffMass(thrust));
        return seated?null:"Flight: sit in the Pilot Seat";
    }
}
