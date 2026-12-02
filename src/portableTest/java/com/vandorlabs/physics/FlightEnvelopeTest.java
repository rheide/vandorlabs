package com.vandorlabs.physics;

import com.vandorlabs.screen.SpeedAutopilotPanel;

/** Thresholds and continuous terrain contact used by both normal and cruise Flight. */
public final class FlightEnvelopeTest {
    private static void require(boolean valid,String message) {
        if(!valid)throw new AssertionError(message);
    }

    public static void main(String[] args) {
        require(WaypointRoute.lookahead(new int[]{2, 3, 2, 3}, 4) == 4
                && WaypointRoute.lookahead(new int[]{2, 3, 3, 3}, 4) == 2.5
                && WaypointRoute.lookahead(new int[]{2, 3, 0, 3}, 4) == 2.5,
                "navigation averages repeated diagonal steps but keeps corners and switchbacks short");
        for (int front = 0; front < 4; front++) {
            int left = (front + 1) & 3, right = (front + 3) & 3, rear = (front + 2) & 3;
            require(WaypointRoute.next((1 << front) | (1 << right), front, true) == front,
                    "navigation starts straight ahead when a side marker is present");
            require(WaypointRoute.next(1 << rear, front, true) == WaypointRoute.END
                    && WaypointRoute.next((1 << left) | (1 << right), front, true) == WaypointRoute.AMBIGUOUS,
                    "navigation refuses a U-turn and ambiguous departure");
            require(WaypointRoute.next((1 << front) | (1 << right), front, false) == WaypointRoute.AMBIGUOUS
                    && WaypointRoute.next(1 << right, front, false) == right, "navigation selects only an unambiguous continuation");
        }
        require(FlightHeadingHold.change(0,SpeedAutopilotPanel.HEADING_CAPTURE,359.8F)==-1,"capture north without engaging");
        require(FlightHeadingHold.change(1,SpeedAutopilotPanel.HEADING_DECREASE,0)==356,"decrement north wraps to 355");
        require(FlightHeadingHold.change(356,SpeedAutopilotPanel.HEADING_INCREASE,0)==1,"increment 355 wraps to north");
        for(float start:new float[]{350,10,180}){
            float compass=start,bank=0;
            for(int tick=0;tick<1600;tick++){
                bank=FlightHeadingHold.bank(1,compass,bank);
                if(tick==0) require(Math.abs(bank)<=1.5 && (start!=350||bank>0) && (start!=10||bank<0),"short gradual turn through north");
                compass+=AircraftAttitude.coordinatedTurn(Math.toRadians(bank),1);
            }
            require(Math.abs(AircraftAttitude.wrap(compass))<.01 && Math.abs(bank)<.02,"settled heading with level wings");
        }
        for(int height:new int[]{64,128})for(int action=7;action<=14;action++){
            int x=(SpeedAutopilotPanel.left(action)+SpeedAutopilotPanel.right(action))/2;
            int y=(SpeedAutopilotPanel.top(action,height)+SpeedAutopilotPanel.bottom(action,height))/2;
            require(SpeedAutopilotPanel.action(height,x,y)==action,"full and half button picks");
        }
        int selected = FlightSpeedHold.change(0, SpeedAutopilotPanel.CAPTURE, 1.25);
        require(selected == -900 && FlightSpeedHold.change(selected, SpeedAutopilotPanel.TOGGLE, 2) == 900,
                "capture records signed deci-kb/h without engaging until toggled");
        require(FlightSpeedHold.change(900, SpeedAutopilotPanel.DECREASE, 2) == 800
                && FlightSpeedHold.change(700, SpeedAutopilotPanel.DECREASE, 2) == 684
                && FlightSpeedHold.change(-10800, SpeedAutopilotPanel.INCREASE, 2) == -10800,
                "step size and limits are identical for the two loaders");
        require(FlightSpeedHold.limit(2, 900) == 1.25 && FlightSpeedHold.limit(1, 900) == 1
                && FlightSpeedHold.limit(2, -900) == 2 && FlightSpeedHold.stored(Integer.MIN_VALUE) == 0,
                "speed hold obeys the power envelope and rejects an invalid saved setting");
        require(FlightEnvelope.weightEquation(230,200).equals("Weight: 230 actual - 30 hover plates = 200"),"displayed lift reduction");
        double limit=FlightEnvelope.takeoffMass(1);
        // Masses below were chosen against the original 512 takeoff limit; keep them proportional.
        double k=limit/512;
        require(FlightEnvelope.canFly(limit,1)&&!FlightEnvelope.canFly(Math.nextUp(limit),1),"maximum weight inclusive");
        require(!FlightEnvelope.canFly(1,0)&&FlightEnvelope.maximumAltitude(1,0)==0,"no fueled drive");
        require(FlightEnvelope.effectiveMass(100,0,0)==100,"unassisted mass");
        double assisted=FlightEnvelope.effectiveMass(100,2,3);
        require(assisted<FlightEnvelope.effectiveMass(100,1,0)&&assisted>25,"lift reduction has diminishing returns");
        require(FlightEnvelope.acceleration(assisted,1)>FlightEnvelope.acceleration(470*k,1),"light craft accelerate faster");
        require(FlightEnvelope.maximumAltitude(limit,1)==FlightEnvelope.WORLD_CEILING,"zero altitude reserve at takeoff limit");
        require(FlightEnvelope.maximumAltitude(470*k,1)>FlightEnvelope.WORLD_CEILING&&FlightEnvelope.maximumAltitude(470*k,1)<FlightEnvelope.MAX_ALTITUDE,"underpowered altitude envelope");
        require(Math.abs(FlightEnvelope.maximumAltitude(limit,2)-4245.76)<.01,"twice takeoff thrust reaches Y=4246");
        require(FlightEnvelope.maximumAltitude(limit,3.59)<FlightEnvelope.MAX_ALTITUDE&&
                FlightEnvelope.maximumAltitude(limit,3.60)==FlightEnvelope.MAX_ALTITUDE,"Y=10000 needs about 3.60 times takeoff thrust");
        require(FlightEnvelope.cruiseSpeed(256)==1.5&&FlightEnvelope.cruiseSpeed(300)<1.51,"continuous handoff at build height");
        require(FlightEnvelope.cruiseSpeed(10000)==15&&FlightEnvelope.cruiseSpeed(20000)==15,"speed cap");

        require(FlightEnvelope.cruiseSpeed(256,200*k,1)==1.5,"light drive handoff is continuous");
        require(FlightEnvelope.cruiseSpeed(257,200*k,1)<1.62,"first cruise block has no speed jump");
        require(FlightEnvelope.cruiseSpeed(320,200*k,1)<1.8,"low approach speed at terrain handoff");
        require(FlightEnvelope.cruiseSpeed(600,200*k,1)*20>=100,"cruise performance returns above the transition");
        for(int y=256;y<=512;y++)
            require(FlightEnvelope.cruiseSpeed(y+1,200*k,1)-FlightEnvelope.cruiseSpeed(y,200*k,1)<.016,
                    "climb speed changes gradually throughout the approach");
        require(FlightEnvelope.cruiseSpeed(800,400*k,1)<FlightEnvelope.cruiseSpeed(800,200*k,1),"payload reduces cruise speed");
        require(FlightEnvelope.cruiseSpeed(10000,120*k,1)==15,"light craft retain the absolute speed cap");
        require(FlightEnvelope.cruiseSpeed(10000,limit,1)==1.5,"takeoff-limited load cannot accelerate into cruise");

        require(FlightEnvelope.seedOpacity(255,512)==0&&FlightEnvelope.seedOpacity(288)==.5&&FlightEnvelope.seedOpacity(513,512)==1,
                "seed transition endpoints and midpoint");
        require(FlightEnvelope.seedOpacity(288,320)==.5&&FlightEnvelope.seedOpacity(320,320)==1
                &&FlightEnvelope.seedOpacity(256,256)==0&&FlightEnvelope.seedOpacity(257,256)==1,"short or direct handoff");
        require(FlightEnvelope.sustainableClimb(3,500)==3&&FlightEnvelope.sustainableClimb(3,48)==.75
                &&FlightEnvelope.sustainableClimb(3,0)==0&&FlightEnvelope.sustainableClimb(-2,0)==-2,
                "climb rate tapers to the service ceiling and descent remains available");
        double speed=FlightEnvelope.MAX_CRUISE_SPEED,y=FlightEnvelope.DESCENT_BRAKING_ALTITUDE;
        while(y>250){
            double previous=speed;
            double drop=speed; // Steepest possible approach, one tick at a time.
            speed=FlightEnvelope.descentSpeed(speed,y,drop);
            require(speed<=previous && previous-speed<=.150001,"bounded descent braking");
            y-=drop;
            if(y<=320)require(speed<1.55,"shed excess speed before default handoff");
        }
        require(speed==FlightEnvelope.LOW_SPEED&&FlightEnvelope.descentSpeed(1,290,60)==1,"low-flight limit without speeding up a slow craft");
        require(FlightEnvelope.descentSpeed(15,320,12)>=14.85,"late legacy overspeed begins braking smoothly");
        require(FlightEnvelope.descentSpeed(15,400,0)==15,"level flight retains speed");

        // 3.1 Forge rules.
        require(Math.abs(FlightEnvelope.runwayLength(0,1)-FlightTuning.RUNWAY_MIN)<1e-9
                &&Math.abs(FlightEnvelope.runwayLength(limit,1)-FlightTuning.RUNWAY_MAX)<1e-9
                &&FlightEnvelope.runwayLength(limit/2,1)>FlightTuning.RUNWAY_MIN&&FlightEnvelope.runwayLength(limit/2,1)<FlightTuning.RUNWAY_MAX,"runway grows with load");
        for(double mass:new double[]{1,limit/4,limit*300/512,limit}){
            double a=FlightEnvelope.takeoffAcceleration(mass,1),v=0,run=0;
            while(v<FlightTuning.RUNWAY_TAKEOFF_SPEED){v=Math.min(FlightTuning.RUNWAY_TAKEOFF_SPEED,v+a);run+=v;}
            require(Math.abs(run-FlightEnvelope.runwayLength(mass,1))<1,"discrete roll covers the planned runway, mass="+mass+" run="+run);
        }
        require(FlightEnvelope.lowAltitudeSpeed(limit,1)==FlightTuning.LOW_SPEED_MIN&&FlightEnvelope.lowAltitudeSpeed(limit/2,1)==FlightTuning.LOW_SPEED_MAX
                &&FlightEnvelope.lowAltitudeSpeed(limit/4,1)==FlightTuning.LOW_SPEED_MAX,"low-altitude speed follows thrust reserve up to twice the need");
        require(FlightEnvelope.reserveCruiseSpeed(200,limit/2,1)==FlightTuning.LOW_SPEED_MAX
                &&FlightEnvelope.reserveCruiseSpeed(256,limit,1)==FlightTuning.LOW_SPEED_MIN,"reserve speed holds below the cruise band");
        require(FlightEnvelope.reserveCruiseSpeed(10000,120*k,1)==15&&FlightEnvelope.reserveCruiseSpeed(1,1,0)==0,"reserve speed keeps the cap and needs thrust");
        for(int h=256;h<=600;h++)require(FlightEnvelope.reserveCruiseSpeed(h+1,300*k,1)>=FlightEnvelope.reserveCruiseSpeed(h,300*k,1),"reserve speed rises with altitude");
        require(FlightEnvelope.cruiseSpeed(256,200*k,1)==1.5,"3.0 cruise speed is unchanged for NeoForge");
        require(Math.abs(FlightEnvelope.burnLoadFactor(limit,1)-1)<1e-12&&Math.abs(FlightEnvelope.burnLoadFactor(1,0)-1)<1e-12
                &&Math.abs(FlightEnvelope.burnLoadFactor(0,1)-(1-FlightTuning.MAXWELL_LOAD_BURN_SHARE))<1e-12
                &&FlightEnvelope.burnLoadFactor(100*k,1)<FlightEnvelope.burnLoadFactor(400*k,1),"lighter craft burn less");

        // 3.1 joined propulsion groups.
        require(FlightEnvelope.joinedEfficiency(1)==1&&Math.abs(FlightEnvelope.joinedEfficiency(2)-1.05)<1e-12&&Math.abs(FlightEnvelope.joinedEfficiency(3)-1.1)<1e-12
                &&FlightEnvelope.joinedEfficiency(8)==FlightEnvelope.joinedEfficiency(20),"joined groups gain 5% per size step up to 8 x 8");
        require(Math.abs(FlightEnvelope.effectiveMass(300,6.0)-FlightEnvelope.effectiveMass(300,6,0))<1e-9,"fractional lift units match whole plates");
        // 3.1 landing approach.
        require(FlightEnvelope.approachSpeed(2,40,false)==2&&FlightEnvelope.approachSpeed(2,10,true)==2,"approach rule leaves high and climbing flight alone");
        require(Math.abs(FlightEnvelope.approachSpeed(2,FlightTuning.APPROACH_FLOOR,false)-FlightTuning.APPROACH_SPEED)<1e-9
                &&FlightEnvelope.approachSpeed(2,1,false)==FlightTuning.APPROACH_SPEED,"near the ground the target is the approach speed");
        for(int length=1;length<=128;length++){
            double landing=FlightEnvelope.landingSpeed(length);
            require(landing>=.70 && landing<=.95 && landing<=FlightTuning.LOW_SPEED_MIN,"bounded landing target");
            require(FlightEnvelope.approachSpeed(.65,1,false,length)==.65,"retain a slower propulsion target");
            require(FlightEnvelope.approachSpeed(2,1,false,length)==landing,"powered approach matches flare target");
        }
        require(FlightEnvelope.landingSpeed(8)<FlightEnvelope.landingSpeed(32)
                &&FlightEnvelope.landingSpeed(32)<FlightEnvelope.landingSpeed(55),"larger hulls carry more speed into landing");
        double previousTarget=0;
        for(int h=0;h<=30;h++){double v=FlightEnvelope.approachSpeed(2,h,false);require(v>=previousTarget&&v<=2,"approach target rises with clearance");previousTarget=v;}
        require(FlightEnvelope.approachSpeed(.5,1,false)==.5,"a slower target is never raised");
        double average=FlightEnvelope.smoothClearance(Double.NaN,80);
        average=FlightEnvelope.smoothClearance(average,5);
        require(average>30,"a one-tick dip over a tall feature does not trigger the approach: "+average);
        for(int tick=0;tick<16;tick++)average=FlightEnvelope.smoothClearance(average,5);
        require(average<8,"sustained low flight converges on the clearance: "+average);
        require(FlightEnvelope.smoothClearance(10,Double.POSITIVE_INFINITY)>10,"unknown clearance reads as high");

        OrientedBounds hull=new OrientedBounds(0,0,0,.04,.5,.5,RigidTransform.IDENTITY);
        OrientedBounds pane=new OrientedBounds(.4,0,0,.42,.5,.5,RigidTransform.IDENTITY);
        require(!hull.intersects(pane)&&hull.sweepsInto(pane,1.5,0,0),"thin terrain crossed between positional samples");
        require(!hull.sweepsInto(pane,-1.5,0,0)&&!hull.sweepsInto(pane,.32,0,0),"moving away and stopping short stay clear");
        OrientedBounds side=new OrientedBounds(.4,.5,0,.42,1,.5,RigidTransform.IDENTITY);
        require(!hull.sweepsInto(side,1.5,0,0),"approach along a touching face stays clear");
        RigidTransform rotated=RigidTransform.rotation(0,1,0,-45);
        OrientedBounds tilted=new OrientedBounds(0,0,0,.04,.5,.5,rotated);
        require(tilted.sweepsInto(pane,1.5,0,-.25),"oriented hull sweeps on all separating axes");
        System.out.println("Flight envelope PASS takeoff-limit lift acceleration diminishing-altitude-ceiling cruise-cap thin-terrain-sweep");
    }

    private FlightEnvelopeTest() {}
}
