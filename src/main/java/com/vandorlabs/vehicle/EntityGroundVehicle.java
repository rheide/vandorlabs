package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockPilotSeat;
import com.vandorlabs.entity.EntityChairSeat;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.physics.FlightSpeedHold;
import com.vandorlabs.physics.FlightHeadingHold;
import com.vandorlabs.physics.AircraftAttitude;
import com.vandorlabs.physics.FlightKeyboardControls;
import com.vandorlabs.physics.FlightTuning;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

/** One persistent, ground craft. All movement decisions are server authoritative. */
public final class EntityGroundVehicle extends Entity implements net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData {
    // Metadata IDs are allocated in declaration order. Keep the entire wire layout here:
    // Forge can load event subscribers such as VehicleCruise before the entity class.
    // Tenths of a kiloblock per hour. A negative setpoint is selected but disengaged.
    private static final DataParameter<Integer> SPEED_HOLD=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.VARINT);
    private static final DataParameter<Boolean> TRANSFERRING=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.BOOLEAN);
    private static final DataParameter<Boolean> HOVER_EXHAUST=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.BOOLEAN);
    private static final DataParameter<NBTTagCompound> PILOT_SEATS=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.COMPOUND_TAG);
    private static final DataParameter<Boolean> HOVER_LIFT_READY=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.BOOLEAN);
    static final DataParameter<BlockPos> CRUISE_ROUTE=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.BLOCK_POS);
    static final DataParameter<BlockPos> CRUISE_ANCHOR=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.BLOCK_POS);
    static final DataParameter<Integer> CRUISE_FRACTION=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.VARINT);
    static final DataParameter<Integer> CRUISE_HANDOFF=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.VARINT);
    static final DataParameter<NBTTagCompound> CABIN_POSITION=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.COMPOUND_TAG);
    private static final DataParameter<Integer> HEADING_HOLD=EntityDataManager.createKey(EntityGroundVehicle.class,DataSerializers.VARINT);
    public int headingHoldSetting(){return dataManager.get(HEADING_HOLD);}
    public float compassHeading(){return FlightHeadingHold.compass(structure.facing.getHorizontalAngle(),rotationYaw);}


    public boolean canHoldSpeed(){return structure!=null&&structure.speedModule&&flightPhase==POWERED_FLIGHT;}
    public int speedHoldSetting(){return dataManager.get(SPEED_HOLD);}
    void speedControl(int action){
        if(!canHoldSpeed())return;
        if(com.vandorlabs.screen.SpeedAutopilotPanel.heading(action))
            dataManager.set(HEADING_HOLD,FlightHeadingHold.change(headingHoldSetting(),action,compassHeading()));
        else dataManager.set(SPEED_HOLD,FlightSpeedHold.change(speedHoldSetting(),action,driveSpeed));
    }
    private void disengageFlightHolds(){
        if(headingHoldSetting()>0)dataManager.set(HEADING_HOLD,-headingHoldSetting());
        if(speedHoldSetting()>0)dataManager.set(SPEED_HOLD,-speedHoldSetting());
    }
    NBTTagCompound occupiedSeatAssignments(){return dataManager.get(PILOT_SEATS).copy();}
    void restoreSeatAssignments(NBTTagCompound assignments){dataManager.set(PILOT_SEATS,assignments.copy());}
    public BlockPos seatForPassenger(Entity passenger){
        NBTTagCompound seats=dataManager.get(PILOT_SEATS);String key=passenger.getUniqueID().toString();
        return seats.hasKey(key,4)?BlockPos.fromLong(seats.getLong(key)):structure.seat;
    }
    void assignSeat(Entity passenger,BlockPos seat){
        NBTTagCompound assignments=dataManager.get(PILOT_SEATS).copy();String key=passenger.getUniqueID().toString();
        if(seat==null)assignments.removeTag(key);else assignments.setLong(key,seat.toLong());
        dataManager.set(PILOT_SEATS,assignments);
    }
    public final VehicleDiagnostics diagnostics=new VehicleDiagnostics();
    private final VehicleSteering taxiSteering=new VehicleSteering();
    VehicleSteering.Profile taxiSteeringProfile(){return taxiSteering.profile(view,articulation.active()?articulation.rootCells():null);}
    public VehicleStructure structure;
    public VehicleWorld view;
    public VehicleCollision collision;
    public final VehicleArticulation articulation=new VehicleArticulation(this);
    public final VehicleCollisionCache collisionCache=new VehicleCollisionCache();
    public final VehicleSignals signals=new VehicleSignals(this);
    public long transferEpoch;
    // Entity provenance is outside portable block snapshots and cannot be copied by the Copy Controller.
    java.util.UUID couplingActor;
    public java.util.UUID couplingActor(){return couplingActor;}
    void recordCouplingActor(net.minecraft.entity.player.EntityPlayer actor){if(actor==null)return;if(world.isRemote||actor.world!=world||actor.isDead||actor.isSpectator())throw new IllegalArgumentException("Coupling authorizer must be present in this world");if(actor.getUniqueID().equals(couplingActor))return;couplingActor=actor.getUniqueID();if(isAddedToWorld()&&world.isBlockLoaded(getPosition(),false))world.getChunkFromBlockCoords(getPosition()).markDirty();}
    private void recordCurrentCouplingDriver(){if(world.isRemote||transferInProgress||ownershipBlocked)return;Entity driver=getControllingPassenger();if(driver instanceof EntityPlayerMP&&!driver.isDead&&!((EntityPlayerMP)driver).isSpectator()&&driver.world==world)recordCouplingActor((EntityPlayerMP)driver);}
    public void authorizeCouplingGui(net.minecraft.entity.player.EntityPlayerMP actor,com.vandorlabs.coupler.TileCoupler tile){
        if(tile==null||view==null||tile.getWorld()!=view||view.getTileEntity(tile.getPos())!=tile||!new com.vandorlabs.coupler.ContainerCoupler(tile).canInteractWith(actor))throw new IllegalArgumentException("Open this vehicle's authorized Coupler dialog to enable automation");
        recordCouplingActor(actor);
    }
    public boolean ownershipBlocked;
    public boolean transferInProgress;
    public void setTransferInProgress(boolean value){
        if(value&&!transferInProgress&&world!=null&&!world.isRemote)VehicleChests.close(this);
        transferInProgress=value;dataManager.set(TRANSFERRING,value);
        if(value){pendingInputs.clear();serverInputs.clear();flightKeyboard.clear();nextPrediction=null;motionX=motionY=motionZ=0;}
    }
    @Override public void notifyDataManagerChange(net.minecraft.network.datasync.DataParameter<?> key){
        super.notifyDataManagerChange(key);
        if(cabin!=null)cabin.changed(key);
        if(TRANSFERRING.equals(key)){transferInProgress=dataManager.get(TRANSFERRING);if(transferInProgress){pendingInputs.clear();nextPrediction=null;motionX=motionY=motionZ=0;}}
    }
    public boolean taxiReturnPending;
    public java.util.UUID taxiReturnActor;
    public BlockPos taxiReturnSeat;
    public long taxiNextAttempt;
    public long taxiNextWarning;
    private byte forward, strafe;
    private boolean brake;
    private long lastInput=-100;
    private int interpolation;
    private final VehicleControls serverInputs=new VehicleControls();
    private final FlightKeyboardControls flightKeyboard = new FlightKeyboardControls();
    private Control nextPrediction;
    private long lastServerTick=Long.MIN_VALUE;
    // The server normally publishes every two ticks. Bound local travel during a stalled stream.
    private static final int MAX_UNCONFIRMED_TICKS=12;
    private int lastPoseClientTick;
    private VehiclePose previousVisual,currentVisual;
    private float correctionYaw;
    private int lastAcknowledgement=-1;
    private double targetX,targetY,targetZ;
    private float targetYaw;
    boolean loadedTaxiSupportCheck;
    public double driveSpeed;
    public float steering;
    public boolean localDriver;
    public boolean hover;
    public double hoverTarget;
    private static final int NO_FLIGHT=0, TAKEOFF_ROLL=1, POWERED_FLIGHT=2, RECOVER_FLIGHT=3, RETURN_TAXI=4, RETURN_HOVER=5;
    static final int GLIDING_FLIGHT=6;
    private int flightPhase;
    private boolean landedFromFlight;
    private boolean cruisingRecovery;
    private int initialClimb;
    private float flightPitch,targetPitch,flightBank,targetBank,flightRollRate,flightElevatorRate;
    private double approachClearance=Double.NaN;
    private boolean approaching;
    private float flightViewYaw=Float.NaN;
    private final VehicleFlightReadout.Sampler flightSampler=new VehicleFlightReadout.Sampler();
    private VehicleFlightReadout flightReadout=VehicleFlightReadout.EMPTY;
    private final VehicleFlightMotion flightMotion=new VehicleFlightMotion(this);
    final FlightCabin cabin=new FlightCabin(this);
    public final VehicleCruise cruise=new VehicleCruise(this);

    public boolean flying(){return flightPhase>=POWERED_FLIGHT;}
    public boolean poweredFlight(){return flightPhase==TAKEOFF_ROLL||flightPhase==POWERED_FLIGHT;}
    public boolean maxwellFlightDemand(){return poweredFlight()||flightPhase==GLIDING_FLIGHT;}
    public boolean takeoffRoll(){return flightPhase==TAKEOFF_ROLL;}
    public boolean descendingFromFlight(){return flightPhase>=RECOVER_FLIGHT;}
    public boolean descendingToFlightLimit(){return flightPhase==POWERED_FLIGHT&&!cruise.orbit()&&flightAltitude()>flightReadout.maximumAltitude()+.02;}
    public boolean flightLanded(){return descendingFromFlight()&&landedFromFlight;}
    public float flightPitch(){return flightPitch;}
    /** Signed degrees, positive when the right wing dips. */
    public float flightBank(){return flightBank;}
    public boolean flightTilted(){return flightPitch!=0||flightBank!=0;}
    float flightViewYaw(){return flightViewYaw;}
    public float pilotViewReference(VehiclePose pose){return Float.isFinite(flightViewYaw)?flightViewYaw:pose.yaw;}
    public com.vandorlabs.physics.RigidTransform pilotView(VehiclePose pose){return pose.viewRotation(pilotViewReference(pose));}

    int flightPhase(){return flightPhase;}
    boolean flightLandedState(){return landedFromFlight;}
    public double flightAltitude(){return cruise.altitude();}
    public int vehicleMode(){return flying()?3:hover?2:1;}
    private double reportedGroundSpeed;
    public double cruiseGroundSpeed(){return world.isRemote?reportedGroundSpeed:Math.hypot(motionX,motionZ);}
    double networkDriveSpeed(){return flying()?Math.sqrt(motionX*motionX+motionY*motionY+motionZ*motionZ):driveSpeed;}
    public VehicleFlightReadout flightReadout(){return flightReadout;}
    void flightPayloadChanged(){if(structure!=null&&(!structure.maxwellCells.isEmpty()||structure.liftCells.size()>=3||structure.activeThrusterCount()>0))flightSampler.inventoryDirty(world.getTotalWorldTime());}

    void requestFlight(EntityPlayerMP pilot){
        if(flying()||takeoffRoll())return;
        if(getControllingPassenger()!=pilot)throw new IllegalArgumentException("Sit in the Pilot Seat before selecting Flight.");
        if(autopilot.enabled())throw new IllegalArgumentException("Turn off Autonavigation before selecting Flight.");
        if(VehicleCouplingTransfer.busy(this)||VehicleCouplings.preparingArmRelease(this))throw new IllegalArgumentException("Wait for the vehicle coupling transfer.");
        refreshFlightReadout();
        if(flightReadout.drives==0&&flightReadout.thrusters==0)throw new IllegalArgumentException("Flight requires a Maxwell Drive or vehicle thrusters.");
        if(flightReadout.thrust<=0)throw new IllegalArgumentException("Fuel and enable a Maxwell Drive before selecting Flight.");
        if(!flightReadout.canFly())throw new IllegalArgumentException("Effective weight exceeds the available Maxwell takeoff limit.");
        if(!hover&&(!hasGroundContact()||!VehicleLandingGear.extended(this)||!VehicleSkiTraction.allowed(this)))
            throw new IllegalArgumentException("Takeoff requires ground contact and extended Taxi landing gear.");
        flightPhase=hover?POWERED_FLIGHT:TAKEOFF_ROLL;
        flightViewYaw=hover?MathHelper.wrapDegrees(rotationYaw):Float.NaN;
        flightPitch=flightBank=flightRollRate=flightElevatorRate=0;landedFromFlight=false;cruisingRecovery=false;initialClimb=0;driveSpeed=Math.max(0,driveSpeed);
        serverInputs.clear();flightKeyboard.clear();forward=strafe=0;brake=false;
        taxiReturnPending=false;
        if(hover)VehicleLandingGear.refreshSignals(this);
    }
    private boolean hasGroundContact(){return onGround||VehicleFlight.clearance(this)<=.001;}

    void leaveFlight(int mode){
        if(VehicleStatus.highModeLocked(this,mode))
            throw new IllegalArgumentException("Descend to Y=256 or below before selecting Taxi or Hover.");
        if(takeoffRoll()){
            flightPhase=NO_FLIGHT;
            if(mode==2&&!setHover(true))throw new IllegalArgumentException(hoverRequirement());
            return;
        }
        if(!flying())return;
        if(mode==2&&!checkHoverAdmission())throw new IllegalArgumentException(hoverRequirement());
        beginFlightRecovery(mode==1?RETURN_TAXI:RETURN_HOVER);
    }

    private void refreshFlightReadout(){
        if(structure.maxwellCells.isEmpty()&&structure.liftCells.size()<3&&structure.activeThrusterCount()==0){flightReadout=VehicleFlightReadout.EMPTY;dataManager.set(HOVER_LIFT_READY,false);return;}
        net.minecraft.tileentity.TileEntity raw=view.getTileEntity(VehicleControlSettings.position(structure));
        com.vandorlabs.tiles.TileEntityVehicleController controller=raw instanceof com.vandorlabs.tiles.TileEntityVehicleController?(com.vandorlabs.tiles.TileEntityVehicleController)raw:null;
        double prior=controller==null?0:Math.max(0,controller.vehicleWeight);
        flightReadout=flightSampler.sample(view,world.getTotalWorldTime(),prior,controller!=null&&controller.vehicleWeightIncomplete);
        dataManager.set(HOVER_LIFT_READY,(cruise.orbit()&&flightReadout.canFly()) || (flightReadout.mass>0&&VehicleFlight.canHover(structure,flightReadout.mass)&&structure.activeThruster()));
    }

    public boolean hoverAvailable(){return dataManager.get(HOVER_LIFT_READY);}
    private double hoverAdmissionMass=-1;
    String hoverRequirement(){return VehicleFlight.hoverRequirement(structure,hoverAdmissionMass);}
    private boolean checkHoverAdmission(){
        hoverAdmissionMass=-1;
        if(cruise.orbit() && flightReadout.canFly())return true;
        if(structure==null||view==null||structure.liftCells.size()<3||!structure.activeThruster())return false;
        if(world.isRemote)return hoverAvailable();
        hoverAdmissionMass=VehicleFlight.measure(structure,view);
        boolean ready=VehicleFlight.canHover(structure,hoverAdmissionMass);
        dataManager.set(HOVER_LIFT_READY,ready);
        return ready;
    }
    private boolean canResumeHover(){return hoverAvailable();}
    private void beginFlightRecovery(int phase){
        disengageFlightHolds();
        if(phase==RETURN_HOVER&&flightPhase!=RETURN_HOVER)driveSpeed*=Math.cos(Math.toRadians(flightPitch));
        flightPhase=phase;
        cruisingRecovery|=cruise.active()||flightAltitude()>FlightEnvelope.WORLD_CEILING;
    }
    VehiclePose flightPose(){return new VehiclePose(posX,posY,posZ,rotationYaw,flightPitch,flightBank,structure==null?EnumFacing.NORTH:structure.facing);}
    AxisAlignedBB flightBounds(VehiclePose pose){return flightMotion.bounds(pose);}
    void applyFlightPose(VehiclePose pose){
        rotationYaw=pose.yaw;flightPitch=pose.pitch;flightBank=pose.bank;
        setPosition(pose.x,pose.y,pose.z);view.origin=new BlockPos(pose.x,pose.y,pose.z);
        velocityChanged=true;fallDistance=0;
    }
    void inheritFlightMotion(EntityGroundVehicle source) {
        driveSpeed=source.driveSpeed;
        steering=source.steering;
        motionX=source.motionX; motionY=source.motionY; motionZ=source.motionZ;
        flightRollRate=source.flightRollRate; flightElevatorRate=source.flightElevatorRate;
        flightReadout=source.flightReadout;
        forward=source.forward; strafe=source.strafe; brake=source.brake;
        lastInput=source.lastInput;
        flightKeyboard.receive(source.flightKeyboard.forward(),source.flightKeyboard.strafe());
    }
    void writeFlightMode(NBTTagCompound tag){
        if(headingHoldSetting()!=0)tag.setInteger("HeadingHold",headingHoldSetting());
        if(speedHoldSetting()!=0)tag.setInteger("SpeedHold",speedHoldSetting());
        if(flightPhase!=NO_FLIGHT){tag.setByte("MaxwellFlightPhase",(byte)flightPhase);tag.setDouble("MaxwellFlightSpeed",driveSpeed);tag.setFloat("MaxwellFlightPitch",flightPitch);if(flightBank!=0)tag.setFloat("MaxwellFlightBank",flightBank);if(Float.isFinite(flightViewYaw))tag.setFloat("MaxwellFlightViewYaw",flightViewYaw);tag.setBoolean("MaxwellFlightLanded",landedFromFlight);tag.setBoolean("MaxwellCruiseRecovery",cruisingRecovery);}
    }
    void readFlightMode(NBTTagCompound tag){
        flightPhase=MathHelper.clamp(tag.getByte("MaxwellFlightPhase"),NO_FLIGHT,GLIDING_FLIGHT);
        int heading=FlightHeadingHold.stored(tag.getInteger("HeadingHold"));
        dataManager.set(HEADING_HOLD,flightPhase==POWERED_FLIGHT?heading:-Math.abs(heading));
        int hold=FlightSpeedHold.stored(tag.getInteger("SpeedHold"));
        dataManager.set(SPEED_HOLD,flightPhase==POWERED_FLIGHT?hold:-Math.abs(hold));
        flightRollRate=0;
        float savedViewYaw=tag.hasKey("MaxwellFlightViewYaw",5)?tag.getFloat("MaxwellFlightViewYaw"):rotationYaw;
        flightViewYaw=flying()?MathHelper.wrapDegrees(Float.isFinite(savedViewYaw)?savedViewYaw:rotationYaw):Float.NaN;
        if(flightPhase==NO_FLIGHT){flightPitch=flightBank=flightRollRate=flightElevatorRate=0;landedFromFlight=cruisingRecovery=false;return;}
        double savedSpeed=tag.getDouble("MaxwellFlightSpeed");float savedPitch=tag.getFloat("MaxwellFlightPitch");
        driveSpeed=Double.isFinite(savedSpeed)?MathHelper.clamp(savedSpeed,0,FlightEnvelope.cruiseSpeed(FlightEnvelope.MAX_ALTITUDE)):0;
        flightPitch=Float.isFinite(savedPitch)?MathHelper.clamp(savedPitch,AircraftAttitude.MIN_PITCH,AircraftAttitude.MAX_PITCH):0;
        float savedBank=tag.getFloat("MaxwellFlightBank");flightBank=AircraftAttitude.validBank(savedBank)?savedBank:0;
        landedFromFlight=tag.getBoolean("MaxwellFlightLanded");
        cruisingRecovery=tag.getBoolean("MaxwellCruiseRecovery");
    }
    Entity teleportingPassenger;
    void landAfterTeleport(double x,double y,double z) {
        cruise.endForLanding();
        finishFlight(false);
        snapPosition(x,y,z,rotationYaw);
        hoverTarget=y;
        view.origin=new BlockPos(this);
        onGround=true;
        fallDistance=0;
        velocityChanged=true;
        world.updateEntityWithOptionalForce(this,false);
        for(Entity rider:getPassengers()) {
            updatePassenger(rider);
            world.updateEntityWithOptionalForce(rider,false);
            if (rider instanceof EntityPlayerMP) {
                EntityPlayerMP player=(EntityPlayerMP)rider;
                player.connection.setPlayerLocation(player.posX,player.posY,player.posZ,player.rotationYaw,player.rotationPitch);
            }
        }
        VehicleNetwork.state(this);
    }
    public boolean walkingInCabin(Entity rider){return cabin.walking(rider);}
    public boolean flightDismount;
    void toggleCabin(EntityPlayerMP player){
        Entity previous=getControllingPassenger();
        if(cabin.toggle(player)){
            if(previous==player||previous!=getControllingPassenger())resetHelmInput();
            updatePassenger(player);
        }
    }
    public void exitFlight(EntityPlayerMP player){
        if(!isPassenger(player)||flying())return;
        if(getControllingPassenger()==player && hover && !autopilot.enabled())holdHoverPosition();
        flightDismount=true;try{player.dismountRidingEntity();}finally{flightDismount=false;}
    }
    private byte vertical;
    private boolean flightSprint;
    private int exhaustCursor,liftExhaustCursor;
    // Values live in FlightTuning; keep docs/flight-calculator.html in sync with any change.
    public static final double CRUISE_SPEED=FlightTuning.TAXI_SPEED,UNPOWERED_TAXI_SPEED=FlightTuning.UNPOWERED_TAXI_SPEED;
    public static final double HOVER_CRUISE_SPEED=FlightTuning.HOVER_SPEED;
    public static final double HOVER_VERTICAL_SPEED=FlightTuning.HOVER_VERTICAL_SPEED;
    public static final double HOVER_SPRINT_SPEED=HOVER_CRUISE_SPEED*FlightTuning.HOVER_SPRINT_MULTIPLIER;
    public void predictFlight(boolean sprint){if(!world.isRemote)return;flightSprint=sprint;verticalAt=world.getTotalWorldTime();}
    private long verticalAt=-100,clearanceAt=-100;
    private double clearance=Double.POSITIVE_INFINITY;
    public final VehicleAutopilot autopilot=new VehicleAutopilot(this);
    public double groundClearance(){if(flightAltitude()>=FlightEnvelope.WORLD_CEILING)return Double.POSITIVE_INFINITY;if(world.getTotalWorldTime()-clearanceAt>=5){clearance=VehicleFlight.clearance(this);clearanceAt=world.getTotalWorldTime();}return clearance;}
    public boolean withinOrbitBuildBand(){
        if(!cruise.orbit()||structure==null)return false;
        AxisAlignedBB box=getEntityBoundingBox();
        return posY>=0 && posY+structure.bounds.maxY<=world.getHeight() && box.minY>=0 && box.maxY<=world.getHeight();
    }
    void prepareOrbitParking(){
        if(!withinOrbitBuildBand())throw new IllegalArgumentException("Bring the whole craft into orbit Y=0–255 before parking.");
        if(autopilot.enabled())throw new IllegalArgumentException("Turn off Autonavigation before parking.");
        float aligned=Math.round(rotationYaw/90F)*90F;
        if(flightMotion.move(0,0,0,aligned,0,0)!=VehicleFlightMotion.Result.MOVED)
            throw new IllegalArgumentException("Clear the space around the hull so it can align for parking.");
        finishFlight(false);
        hover=true;
        view.hover=true;
        holdHoverPosition();
    }
    void resumeCruiseFromOrbit(){
        if(!flying()){
            flightPhase=flightReadout.canFly()?POWERED_FLIGHT:RECOVER_FLIGHT;
            flightViewYaw=rotationYaw;
        }
    }
    public boolean setHover(boolean value){
        if(flying()||takeoffRoll())return false;
        if(view!=null&&structure!=null&&structure.controller()!=null&&!VehicleMounts.allowed(view,structure.controller().pos))return false;
        if(!value && structure!=null && !VehicleSkiTraction.allowed(this))return false;
        if(value && !checkHoverAdmission())return false;
        if(value==hover)return true;
        if(value && !(cruise.orbit()&&flightReadout.canFly()))try{VehicleFlight.requireThruster(structure);}catch(IllegalArgumentException unavailable){return false;}
        if(!value){clearance=VehicleFlight.clearance(this);clearanceAt=world.getTotalWorldTime();if(clearance>3 || !VehicleLandingGear.extended(this))return false;}
        hover=value;serverInputs.clear();flightKeyboard.clear();hoverTarget=posY;motionY=0;vertical=0;taxiReturnPending=false;
        if(view!=null)view.hover=hover;
        if(value)VehicleLandingGear.refreshSignals(this);
        return true;
    }
    void selectHover(boolean value){
        if(setHover(value))return;
        if(flying()||takeoffRoll())throw new IllegalArgumentException("Change Flight mode on the Vehicle Status screen.");
        if(view==null||structure==null)throw new IllegalArgumentException("Craft unavailable.");
        VehicleMounts.requireAllowed(view,VehicleControlSettings.position(structure));
        if(value)throw new IllegalArgumentException(hoverRequirement());
        if(!VehicleSkiTraction.allowed(this))throw new IllegalArgumentException("Taxi requires wheels, or only skis over ice.");
        // setHover measured clearance on this request before it refused the transition.
        throw new IllegalArgumentException(VehicleFlight.landingRequirement(this,clearance));
    }
    public void flightInput(EntityPlayerMP player,byte direction,boolean toggle){flightInput(player,direction,toggle,false);}
    public void flightInput(EntityPlayerMP player,byte direction,boolean toggle,boolean sprint){
        if(getControllingPassenger()!=player || direction< -1 || direction>1 || autopilot.enabled()||flying()||takeoffRoll())return;
        if(toggle||direction!=vertical||sprint!=flightSprint)VehicleCouplings.releaseControlsChanged(this);
        recordCurrentCouplingDriver();
        if(toggle&&!structure.hasDedicatedController()){VehicleNetwork.error(player,"Vehicle Controller missing");return;}
        if(toggle)try{selectHover(!hover);}catch(IllegalArgumentException denied){VehicleNetwork.error(player,denied.getMessage());}
        vertical=direction;flightSprint=sprint;verticalAt=world.getTotalWorldTime();
    }
    public void autopilotControls(byte f,byte s,boolean b){couplingInput(f,s,b);forward=f;strafe=s;brake=b;}

    private double correctionX,correctionY,correctionZ;
    private final java.util.ArrayDeque<Control> pendingInputs=new java.util.ArrayDeque<>();
    private static final class Control {
        int sequence;byte f,s;boolean brake,sprint;
        // State predicted directly after this input, compared bit for bit with the server's acknowledgement.
        boolean predicted;double x,y,z,dy,speed;float yaw,steering,pitch,bank;
        Control(int n,byte f,byte s,boolean b,boolean sprint){sequence=n;this.f=f;this.s=s;brake=b;this.sprint=sprint;}
    }
    private void recordPrediction(Control input){
        input.predicted=true;input.x=posX;input.y=posY;input.z=posZ;input.dy=motionY;input.speed=driveSpeed;
        input.yaw=rotationYaw;input.steering=steering;input.pitch=flightPitch;input.bank=flightBank;
    }
    private static boolean confirms(Control input,VehicleNetwork.Packet p){
        return input!=null&&input.predicted&&Double.compare(input.x,p.x)==0&&Double.compare(input.y,p.y)==0&&Double.compare(input.z,p.z)==0
            &&Double.compare(input.dy,p.dy)==0&&Double.compare(input.speed,p.speed)==0&&Float.compare(input.yaw,p.yaw)==0
            &&Float.compare(input.steering,p.steering)==0&&Float.compare(input.pitch,p.flightPitch)==0&&Float.compare(input.bank,p.flightBank)==0;
    }
    /** Client prediction diagnostics: acknowledgements that confirmed the prediction, and replays. */
    public static long confirmedPredictions,replayedPredictions;private static int loggedMismatches;
    /**
     * Taxi turns about the fixed axle chosen by {@link TaxiWheelLayout} instead of the structure centre: keep that
     * axle's centre where it was by adding the difference to this tick's motion.
     */
    private void addTaxiPivotShift(float previousYaw){
        double forward=taxiSteeringProfile().pivotForward;
        if(Double.isNaN(forward))return;
        double px=structure.bounds.maxX/2,pz=structure.bounds.maxZ/2;
        boolean alongX=structure.facing.getAxis()==EnumFacing.Axis.X;
        double dx=alongX?forward-px:0,dz=alongX?0:forward-pz;
        double a0=Math.toRadians(previousYaw),a1=Math.toRadians(rotationYaw);
        motionX+=Math.cos(a0)*dx-Math.sin(a0)*dz-(Math.cos(a1)*dx-Math.sin(a1)*dz);
        motionZ+=Math.sin(a0)*dx+Math.cos(a0)*dz-(Math.sin(a1)*dx+Math.cos(a1)*dz);
    }
    /** Structure coordinate along the craft axis that Taxi turns about, or NaN for the structure centre. */
    public float taxiWheelAngle() {
        VehicleSteering.Profile profile = view == null ? VehicleSteering.DEFAULT : taxiSteeringProfile();
        return profile.tracks == 0 ? TaxiWheelLayout.wheelAngle(profile.radiusFactor, driveSpeed, profile.frontWheels) : 18F;
    }
    public double taxiPivotForward(){return view==null?Double.NaN:taxiSteeringProfile().pivotForward;}
    /** Visual steering role of a ground wheel in Taxi (see {@link TaxiWheelLayout}), or {@code null} for the original all-wheel steering. */
    public Integer taxiWheelRole(BlockPos pos){return view==null?null:taxiSteeringProfile().role(pos);}
    public Vec3d toWorld(Vec3d local) {
        return toWorld(local,new BlockPos(local));
    }
    public Vec3d toWorld(Vec3d local,BlockPos owner){
        double px=structure.bounds.maxX/2,pz=structure.bounds.maxZ/2,c=Math.cos(Math.toRadians(rotationYaw)),s=Math.sin(Math.toRadians(rotationYaw));
        if(articulation.active())local=articulation.point(local,owner,1);
        if(flightTilted())return flightPose().world(local,px,pz);
        double x=local.x-px,z=local.z-pz;return new Vec3d(posX+px+c*x-s*z,posY+local.y,posZ+pz+s*x+c*z);
    }
    public Vec3d toLocal(Vec3d absolute) {
        double px=structure.bounds.maxX/2,pz=structure.bounds.maxZ/2,c=Math.cos(Math.toRadians(rotationYaw)),s=Math.sin(Math.toRadians(rotationYaw));
        if(flightTilted())return flightPose().local(absolute,px,pz);
        double x=absolute.x-posX-px,z=absolute.z-posZ-pz;return new Vec3d(px+c*x+s*z,absolute.y-posY,pz-s*x+c*z);
    }
    public Vec3d toLocal(Vec3d absolute,BlockPos owner){Vec3d local=toLocal(absolute);return articulation.active()?articulation.inverse(local,owner):local;}
    public void setLocalDriver(boolean value) {
        if(localDriver!=value){localDriver=value;if(value)interpolation=0;pendingInputs.clear();lastAcknowledgement=-1;nextPrediction=null;correctionX=correctionY=correctionZ=0;correctionYaw=0;previousVisual=currentVisual=null;}
    }
    public boolean hasRecentServerPose(){
        return lastServerTick!=Long.MIN_VALUE && ticksExisted-lastPoseClientTick<=MAX_UNCONFIRMED_TICKS;
    }
    private boolean predictsTaxi(){
        return localDriver && !transferInProgress && !hover && !flying() && !takeoffRoll() && hasRecentServerPose();
    }
    public void predict(int sequence,byte f,byte s,boolean b) {
        if(!predictsTaxi())return;
        nextPrediction=new Control(sequence,f,s,b,flightSprint);
        forward=f;strafe=s;brake=b;
    }
    private boolean clientProjectedMotion;
    public void authoritative(VehicleNetwork.Packet p) {authoritative(p,null);}
    public void authoritative(VehicleNetwork.Packet p,EntityPlayer localPlayer) {
        if(p.serverTick<lastServerTick||p.serverTick==lastServerTick&&!p.reindex)return;
        if(!admitCouplerScope(p.associationGeneration,p.serverTick))return;
        if(view!=null&&!couplerScopeReady())return;
        if(p.armMotion.arms.isEmpty()||articulation.receiveArmMotion(p.armMotion,p.bodyPose,p.serverTick))receiveGeneralPose(p.bodyPose);
        if(p.jointAngles.length>0&&(generalBodyPose==null||!generalBodyPose.usesGeneral()))articulation.receive(p.jointTopology,p.jointAngles,localDriver);
        hover=p.flag;if(view!=null)view.hover=hover;hoverTarget=p.y;
        int oldPhase=flightPhase;
        if(localPlayer!=null&&localPlayer.getRidingEntity()==this&&Float.isFinite(flightViewYaw)&&!Float.isFinite(p.flightViewYaw))
            releasePilotView(localPlayer,p.yaw);
        // Flight reports total speed and signed vertical velocity. Store the horizontal
        // component before vanilla's lower-precision velocity packets update the entity.
        reportedGroundSpeed=Math.sqrt(Math.max(0,p.speed*p.speed-p.dy*p.dy));
        flightViewYaw=p.flightViewYaw;
        flightPhase=p.flightPhase;flightReadout=p.flightReadout;landedFromFlight=p.flightLanded;
        if(oldPhase!=flightPhase){pendingInputs.clear();nextPrediction=null;}
        long priorTick=lastServerTick;
        boolean stale=!hasRecentServerPose();
        lastServerTick=p.serverTick;lastPoseClientTick=ticksExisted;
        lastAcknowledgement=p.sequence;
        boolean projected=world.isRemote&&cruise.projected();
        boolean continuous=projected&&clientProjectedMotion&&priorTick!=Long.MIN_VALUE&&Math.abs(p.y-posY)<2048;
        clientProjectedMotion=projected;
        if(stale||p.reindex||!continuous&&longPositionChange(p.x,p.y,p.z)){
            flightPitch=targetPitch=p.flightPitch;flightBank=targetBank=p.flightBank;driveSpeed=p.speed;steering=p.steering;motionY=p.dy;
            snapPosition(p.x,p.y,p.z,p.yaw);
            if(p.reindex&&isAddedToWorld())world.updateEntityWithOptionalForce(this,false);
            for(Entity passenger:getPassengers())updatePassenger(passenger);
            return;
        }
        if(projected||!predictsTaxi()){pendingInputs.clear();nextPrediction=null;driveSpeed=p.speed;steering=p.steering;motionY=p.dy;targetX=p.x;targetY=p.y;targetZ=p.z;targetYaw=p.yaw;targetPitch=p.flightPitch;targetBank=p.flightBank;interpolation=continuous?(int)Math.max(2,Math.min(4,p.serverTick-priorTick)):3;return;}
        double oldX=posX+correctionX,oldY=posY+correctionY,oldZ=posZ+correctionZ;
        float oldYaw=rotationYaw+correctionYaw;
        Control acknowledged=null;
        for(Control input:pendingInputs){if(input.sequence>p.sequence)break;acknowledged=input.sequence==p.sequence?input:null;}
        pendingInputs.removeIf(c->c.sequence<=p.sequence);
        // An exact match means replaying the later inputs from the server state reproduces the current prediction.
        if(confirms(acknowledged,p)){confirmedPredictions++;diagnostics.correction(0,pendingInputs.size());return;}
        replayedPredictions++;
        if(VehicleDiagnostics.ENABLED&&acknowledged!=null&&acknowledged.predicted&&loggedMismatches<20){loggedMismatches++;
            System.out.println("[vandorlabs] prediction mismatch seq="+p.sequence+" pending="+pendingInputs.size()+" dx="+(acknowledged.x-p.x)+" dy="+(acknowledged.y-p.y)+" dz="+(acknowledged.z-p.z)
                +" dyaw="+(acknowledged.yaw-p.yaw)+" dspeed="+(acknowledged.speed-p.speed)+" dsteer="+(acknowledged.steering-p.steering)+" dmotionY="+(acknowledged.dy-p.dy));}
        else if(VehicleDiagnostics.ENABLED&&loggedMismatches<20){loggedMismatches++;System.out.println("[vandorlabs] prediction unconfirmed seq="+p.sequence+" acknowledged="+(acknowledged!=null)+" pending="+pendingInputs.size());}
        rotationYaw=p.yaw;flightPitch=targetPitch=p.flightPitch;flightBank=targetBank=p.flightBank;driveSpeed=p.speed;steering=p.steering;motionY=p.dy;
        setPosition(p.x,p.y,p.z);
        if(!pendingInputs.isEmpty())collision.withTerrainCache(world,this,()->{for(Control input:pendingInputs){forward=input.f;strafe=input.s;brake=input.brake;predictFlight(input.sprint);advance(true);recordPrediction(input);}});
        double error=(oldX-posX)*(oldX-posX)+(oldY-posY)*(oldY-posY)+(oldZ-posZ)*(oldZ-posZ);
        correctionX=error<16?oldX-posX:0;correctionY=error<16?oldY-posY:0;correctionZ=error<16?oldZ-posZ:0;
        diagnostics.correction(MathHelper.wrapDegrees(oldYaw-rotationYaw),pendingInputs.size());
        correctionYaw=error<16?MathHelper.wrapDegrees(oldYaw-rotationYaw):0;
        if(error>=16)previousVisual=currentVisual=null;
    }
    public Vec3d renderCorrection(){return new Vec3d(correctionX,correctionY,correctionZ);}
    public VehiclePose visualPose(float partial) {
        if(currentVisual==null)return flightPose();
        return previousVisual.interpolate(currentVisual,partial);
    }
    public Vec3d seatPosition(VehiclePose pose,Entity passenger) {return seatPosition(pose,passenger,0);}
    public Vec3d seatPosition(VehiclePose pose,Entity passenger,float partial) {
        return seatPosition(pose,passenger,partial,0);
    }
    public Vec3d seatEye(VehiclePose pose,Entity passenger,float partial){
        return pose.tilted()?seatPosition(pose,passenger,partial,passenger.getEyeHeight())
                :seatPosition(pose,passenger,partial).addVector(0,passenger.getEyeHeight(),0);
    }
    Vec3d interactionEye(Entity passenger){
        VehiclePose pose=world.isRemote?visualPose(1):flightPose();
        return pose.tilted()||cabin.walking(passenger)?seatEye(pose,passenger,world.isRemote?1:0):passenger.getPositionEyes(1);
    }
    Vec3d interactionLook(Vec3d look){
        VehiclePose pose=world.isRemote?visualPose(1):flightPose();
        if(!pose.tilted()&&!Float.isFinite(flightViewYaw))return look;
        double[] direction=pilotView(pose).vector(look.x,look.y,look.z);
        return new Vec3d(direction[0],direction[1],direction[2]);
    }
    private Vec3d seatPosition(VehiclePose pose,Entity passenger,float partial,double eye) {
        Vec3d deck=cabin.position(passenger,partial);
        if(deck!=null)return pose.world(deck.addVector(0,eye,0),structure.bounds.maxX/2,structure.bounds.maxZ/2);
        BlockPos seat=seatForPassenger(passenger);
        if(view.getTileEntity(seat) instanceof com.vandorlabs.tiles.TileEntityCockpit){com.vandorlabs.tiles.TileEntityCockpit cockpit=(com.vandorlabs.tiles.TileEntityCockpit)view.getTileEntity(seat);Vec3d at=com.vandorlabs.cockpit.CockpitData.rotate(cockpit.seatLocation(partial),cockpit.facing());return seatWorld(pose,new Vec3d(seat.getX()+at.x,seat.getY()+cockpit.seatHeight()+.35-EntityChairSeat.RIDER_PELVIS_OFFSET+passenger.getYOffset()+eye,seat.getZ()+at.z),seat,partial,structure.bounds.maxX/2,structure.bounds.maxZ/2);}
        return seatWorld(pose,new Vec3d(seat.getX()+.5,seat.getY()+VehicleSeats.height(view,seat)+.35-EntityChairSeat.RIDER_PELVIS_OFFSET+passenger.getYOffset()+eye,seat.getZ()+.5),seat,partial,structure.bounds.maxX/2,structure.bounds.maxZ/2);
    }
    private Vec3d seatWorld(VehiclePose pose,Vec3d local,BlockPos owner,float partial,double px,double pz){return pose.world(articulation.active()?articulation.point(local,owner,partial<0?0:partial):local,px,pz);}
    @Override public AxisAlignedBB getRenderBoundingBox() {
        if(structure==null)return getEntityBoundingBox();
        double x=structure.bounds.maxX/2,z=structure.bounds.maxZ/2,r=Math.hypot(x,z)+2;
        if(articulation.active()){r=articulation.renderRadius();VehiclePose a=visualPose(0),b=visualPose(1);return new AxisAlignedBB(a.x+x-r,a.y-r,a.z+z-r,a.x+x+r,a.y+r,a.z+z+r).union(new AxisAlignedBB(b.x+x-r,b.y-r,b.z+z-r,b.x+x+r,b.y+r,b.z+z+r));}
        AxisAlignedBB local=new AxisAlignedBB(x-r,-2,z-r,x+r,structure.bounds.maxY+2,z+r);
        return local.offset(posX+correctionX,posY+correctionY,posZ+correctionZ).union(local.offset(prevPosX,prevPosY,prevPosZ)).union(getEntityBoundingBox().grow(1));
    }
    public int acknowledgedInput(){return serverInputs.acknowledged();}
    private byte[] encoded;
    private VehicleStructure rotationSource,rotatedSnapshot;private int rotationTurns;
    VehicleArmParkingCurrent armParkingPreview;
    static final String COUPLER_GENERATION="CouplerAssociationGeneration";
    private java.util.UUID couplerAssociationGeneration;
    private long associationScopeTick=Long.MIN_VALUE,installedCouplerSourceTick=Long.MIN_VALUE;
    private boolean ownershipSourcePending;
    private long ownershipSourceRetryAt;
    /** Keep this dirty until a complete source succeeds; an early request may hit server rate limiting. */
    public void requestOwnershipSource(){
        if(world==null||!world.isRemote||world instanceof VehicleWorld||isDead)return;
        if(!ownershipSourcePending){ownershipSourcePending=true;ownershipSourceRetryAt=System.nanoTime();}
        retryOwnershipSource();
    }
    private void retryOwnershipSource(){
        if(!ownershipSourcePending||world==null||!world.isRemote||world instanceof VehicleWorld||isDead)return;
        long now=System.nanoTime();boolean decoder=com.vandorlabs.VandorLabs.proxy!=null&&com.vandorlabs.VandorLabs.proxy.vehicleSnapshotPending(getUniqueID());
        if(com.vandorlabs.vehicle.core.OwnershipSourceRetry.due(true,ownershipSourceRetryAt,now,decoder)){
            ownershipSourceRetryAt=com.vandorlabs.vehicle.core.OwnershipSourceRetry.after(now);VehicleNetwork.request(this);
        }
    }
    private NBTTagCompound retainedCouplerAssociation;
    public java.util.UUID couplerAssociationGeneration(){return couplerAssociationGeneration;}
    /** Last admitted external scope/source clock; observation only, never scope renewal. */
    public long couplerAssociationScopeTick(){return associationScopeTick;}
    /** Timestamp of the source actually installed, not the newest STATE observation. */
    public long installedCouplerSourceTick(){return installedCouplerSourceTick;}
    private boolean admitCouplerScope(java.util.UUID generation,long tick){
        if(generation==null)return couplerAssociationGeneration==null;
        if(generation.getMostSignificantBits()==0&&generation.getLeastSignificantBits()==0)return false;
        if(tick<associationScopeTick&&!generation.equals(couplerAssociationGeneration))return false;
        if(tick>=associationScopeTick){couplerAssociationGeneration=generation;associationScopeTick=tick;retainedCouplerAssociation=null;}
        return generation.equals(couplerAssociationGeneration);
    }
    /** Scope arrives with the source, before any component/role admission; old different scopes cannot replace it. */
    public boolean installScopedSnapshot(VehicleStructure next,java.util.UUID owner,java.util.UUID generation,long tick){
        if(world==null||!world.isRemote||generation!=null&&!getUniqueID().equals(owner))return false;
        VehicleWorld.CouplerScope installed=view==null?null:view.couplerScope();
        if(generation!=null&&installed!=null&&generation.equals(installed.generation)&&getUniqueID().equals(installed.owner)&&tick<installedCouplerSourceTick)return false;
        java.util.UUID previous=couplerAssociationGeneration;long previousTick=associationScopeTick,previousSourceTick=installedCouplerSourceTick;NBTTagCompound previousRetained=retainedCouplerAssociation;VehicleStructure before=structure;
        if(!admitCouplerScope(generation,tick))return false;
        try{install(next);installedCouplerSourceTick=tick;ownershipSourcePending=false;return true;}catch(RuntimeException|LinkageError failure){
            couplerAssociationGeneration=previous;associationScopeTick=previousTick;installedCouplerSourceTick=previousSourceTick;retainedCouplerAssociation=previousRetained;
            try{if(before!=null)install(before);else{signals.close();structure=null;view=null;collision=null;encoded=null;collisionCache.clear();VehicleLookup.remove(this);}}
            catch(RuntimeException|LinkageError rollback){failure.addSuppressed(rollback);if(before!=null)retainUnavailableSnapshot(before);}
            com.vandorlabs.VandorLabs.logger.warn("Rejected vehicle snapshot; prior client source retained",failure);return false;
        }
    }

    VehicleWorld.CouplerScope currentCouplerScope(){return couplerAssociationGeneration==null?null:VehicleWorld.CouplerScope.external(getUniqueID(),couplerAssociationGeneration);}
    /** A newer scope may precede its source on the client; freeze old-source consumers meanwhile. */
    public boolean couplerScopeReady(){if(view==null)return false;VehicleWorld.CouplerScope scope=view.couplerScope();return couplerAssociationGeneration==null?scope==null:scope!=null&&getUniqueID().equals(scope.owner)&&couplerAssociationGeneration.equals(scope.generation);}

    public boolean acceptsCouplerUpdate(java.util.UUID generation){return couplerScopeReady()&&java.util.Objects.equals(generation,couplerAssociationGeneration);}
    /** A later STATE is not a source replacement and cannot obsolete a matching motion correction. */
    public boolean acceptsCouplerMotion(java.util.UUID generation,long tick){return acceptsCouplerUpdate(generation)&&(generation==null||tick>=installedCouplerSourceTick);}

    static final class CouplerScopeSnapshot {
        private final EntityGroundVehicle owner;private final java.util.UUID generation;private final NBTTagCompound retained;
        private CouplerScopeSnapshot(EntityGroundVehicle owner){this.owner=owner;generation=owner.couplerAssociationGeneration;retained=owner.retainedCouplerAssociation==null?null:owner.retainedCouplerAssociation.copy();}
    }
    CouplerScopeSnapshot captureCouplerAssociationScope(){return new CouplerScopeSnapshot(this);}
    /** Restore only the scope, including after a failed source installation has become inert. */
    void restoreCouplerAssociationScope(java.util.UUID expected,CouplerScopeSnapshot original){
        if(original==null||original.owner!=this||world==null||world.isRemote||world.getMinecraftServer()==null||!world.getMinecraftServer().isCallingFromMinecraftThread()||!java.util.Objects.equals(expected,couplerAssociationGeneration))throw new IllegalStateException("Coupler scope rollback owner changed");
        couplerAssociationGeneration=original.generation;retainedCouplerAssociation=original.retained==null?null:original.retained.copy();
    }

    /** The authenticated ownership publisher supplies the detached prospective generation. */
    void commitCouplerAssociationGeneration(java.util.UUID expected,java.util.UUID next){
        if(world==null||world.isRemote||world.getMinecraftServer()==null||!world.getMinecraftServer().isCallingFromMinecraftThread()||structure==null||ownershipBlocked||!java.util.Objects.equals(expected,couplerAssociationGeneration)||next==null||next.getMostSignificantBits()==0&&next.getLeastSignificantBits()==0)throw new IllegalStateException("Accepted Coupler ownership generation required");
        couplerAssociationGeneration=next;retainedCouplerAssociation=null;
    }
    private static NBTTagCompound retainedCouplerScope(NBTTagCompound tag){
        if(!tag.hasKey(COUPLER_GENERATION+"Most")&&!tag.hasKey(COUPLER_GENERATION+"Least"))return null;
        NBTTagCompound raw=new NBTTagCompound();for(String suffix:new String[]{"Most","Least"}){String key=COUPLER_GENERATION+suffix;if(tag.hasKey(key))raw.setTag(key,tag.getTag(key).copy());}return raw;
    }
    static java.util.UUID readCouplerGeneration(NBTTagCompound tag){
        if(!tag.hasKey(COUPLER_GENERATION+"Most")&&!tag.hasKey(COUPLER_GENERATION+"Least"))return null;
        if(!tag.hasKey(COUPLER_GENERATION+"Most",4)||!tag.hasKey(COUPLER_GENERATION+"Least",4))throw new IllegalArgumentException("Malformed Coupler ownership generation");
        java.util.UUID result=tag.getUniqueId(COUPLER_GENERATION);if(result.getMostSignificantBits()==0&&result.getLeastSignificantBits()==0)throw new IllegalArgumentException("Empty Coupler ownership generation");return result;
    }
    void writeCouplerOwnershipMetadata(NBTTagCompound tag){
        writeGeneralPose(tag);tag.removeTag(COUPLER_GENERATION+"Most");tag.removeTag(COUPLER_GENERATION+"Least");
        if(retainedCouplerAssociation!=null)for(String key:retainedCouplerAssociation.getKeySet())tag.setTag(key,retainedCouplerAssociation.getTag(key).copy());
        else if(couplerAssociationGeneration!=null)tag.setUniqueId(COUPLER_GENERATION,couplerAssociationGeneration);
    }
    /** Retain before decoding, so even malformed metadata survives a refused recovery. */
    void retainCouplerOwnershipMetadata(NBTTagCompound tag){
        generalBodyPose=VehicleBodyPoseState.retain(tag.getTag(VehicleBodyPoseFrame.NBT_KEY));retainedCouplerAssociation=retainedCouplerScope(tag);couplerAssociationGeneration=readCouplerGeneration(tag);
    }
    void restoreCouplerOwnershipMetadata(NBTTagCompound tag){
        retainCouplerOwnershipMetadata(tag);
        if(generalBodyPose!=null){generalBodyPose.readRetained();if(generalBodyPose.usesGeneral()&&!applyPendingGeneralPose()&&!world.isRemote){if(structure!=null)retainUnavailableSnapshot(structure);if(tag.hasKey("Craft",10))unavailable=tag.getCompoundTag("Craft").copy();throw new IllegalArgumentException("Saved general body pose has no matching runtime layout");}}
        retainedCouplerAssociation=null;
    }
    static void validateCouplerOwnershipMetadata(NBTTagCompound tag){
        readCouplerGeneration(tag);
        if(tag.hasKey(VehicleBodyPoseFrame.NBT_KEY)){
            if(!tag.hasKey(VehicleBodyPoseFrame.NBT_KEY,10))throw new IllegalArgumentException("Invalid general body envelope type");
            VehicleBodyPoseFrame.readNBT(tag.getCompoundTag(VehicleBodyPoseFrame.NBT_KEY));
        }
    }
    private VehicleBodyPoseState generalBodyPose;
    private VehicleBodyPoseState.Receiver generalBodyPoseReceiver;
    VehicleBodyPoseFrame currentGeneralPose(){return generalBodyPose==null?VehicleBodyPoseFrame.NONE:generalBodyPose.current();}
    boolean generalPoseReady(){return generalBodyPose==null||generalBodyPose.ready();}
    /** Runtime calls only after the complete layout/pose has passed its ordinary collision admission. */
    VehicleBodyPoseFrame commitGeneralPose(long layout,java.util.List<VehicleBodyPoseFrame.Body> bodies){
        if(world==null||world.isRemote||world.getMinecraftServer()==null||!world.getMinecraftServer().isCallingFromMinecraftThread()||structure==null||ownershipBlocked)throw new IllegalStateException("Accepted server body pose required");
        if(generalBodyPose==null&&layout==0&&bodies!=null&&bodies.isEmpty())return VehicleBodyPoseFrame.NONE;
        VehicleBodyPoseState state=generalBodyPose==null?new VehicleBodyPoseState():generalBodyPose;
        VehicleBodyPoseFrame frame=state.commit(layout,bodies);generalBodyPose=state;return frame;
    }
    void generalPoseReceiver(VehicleBodyPoseState.Receiver receiver){generalBodyPoseReceiver=receiver;applyPendingGeneralPose();}
    boolean applyPendingGeneralPose(){return generalBodyPose!=null&&generalBodyPose.applyPending(generalBodyPoseReceiver,localDriver);}
    private void receiveGeneralPose(VehicleBodyPoseFrame frame){
        if(!frame.present())return;if(generalBodyPose==null)generalBodyPose=new VehicleBodyPoseState();
        generalBodyPose.receive(frame,generalBodyPoseReceiver,localDriver);
    }
    private void writeGeneralPose(NBTTagCompound tag){if(generalBodyPose==null)tag.removeTag(VehicleBodyPoseFrame.NBT_KEY);else generalBodyPose.write(tag);}

    public VehicleStructure rotatedSnapshot(int turns) {
        articulation.requireParkable();
        if(turns==0)return structure;
        if(rotationSource!=structure || rotationTurns!=turns){rotatedSnapshot=VehicleRotation.rotate(structure,view,turns);rotationSource=structure;rotationTurns=turns;}
        return rotatedSnapshot;
    }
    private float propulsion;
    private NBTTagCompound unavailable;
    private boolean rampGeometryUpgradePending;
    /**
     * Vanilla scans every block in the whole craft's bounds for lava each tick, only to set fire
     * (the craft is immune) and halve fall distance, which craft motion does not use.
     */
    @Override public boolean isInLava(){return false;}
    public EntityGroundVehicle(World world){super(world);setSize(1,1);isImmuneToFire=true;preventEntitySpawning=true;}
    /** Preserve the last complete owner if both a replacement and its rollback fail. */
    public void retainUnavailableSnapshot(VehicleStructure original){
        NBTTagCompound retained=original.write().copy();unavailable=retained;motionX=motionY=motionZ=0;
        try{signals.close();}finally{structure=null;view=null;collision=null;encoded=null;rampGeometryUpgradePending=false;collisionCache.clear();VehicleLookup.remove(this);}
    }
    public void install(VehicleStructure snapshot) {
        install(snapshot,null);
    }
    void install(VehicleStructure snapshot,VehicleCollision prepared) {
        VehiclePaintings.entries(snapshot);
        if(!snapshot.speedModule&&headingHoldSetting()!=0)dataManager.set(HEADING_HOLD,0);
        if(!snapshot.speedModule&&speedHoldSetting()!=0)dataManager.set(SPEED_HOLD,0);
        for(VehicleStructure.Cell cell:snapshot.cells){NBTTagCompound data=cell.tileData();if(data!=null&&data.hasKey(com.vandorlabs.gear.GearTaxiState.KEY,10))com.vandorlabs.gear.GearTaxiState.validate(data.getCompoundTag(com.vandorlabs.gear.GearTaxiState.KEY));}
        VehicleAnimationDiagnostics.selectInstall(this);long installSample=VehicleAnimationDiagnostics.start(this);
        VehicleCanopies.forget(this);
        snapshot=VehicleControlSettings.migrate(snapshot);
        if(!world.isRemote && structure!=null && !structure.seat.equals(snapshot.seat)){
            BlockPos shift=snapshot.seat.subtract(structure.seat);if(taxiReturnSeat!=null)taxiReturnSeat=taxiReturnSeat.add(shift);
            NBTTagCompound assignments=dataManager.get(PILOT_SEATS).copy();
            for(String key:assignments.getKeySet())if(assignments.hasKey(key,4))assignments.setLong(key,BlockPos.fromLong(assignments.getLong(key)).add(shift).toLong());
            dataManager.set(PILOT_SEATS,assignments);
        }
        if(world.isRemote)com.vandorlabs.VandorLabs.proxy.vehicleArmVisualSupport(this,null);
        structure=snapshot;if(view==null)view=new VehicleWorld(world,snapshot,currentCouplerScope());else view.update(snapshot,currentCouplerScope());collision=prepared==null?new VehicleCollision(view):new VehicleCollision(prepared.geometry());encoded=null;
        view.craft=this;view.hover=hover;if(!world.isRemote)view.controlUpdates=signals::changed;
        if(world.isRemote)com.vandorlabs.VandorLabs.proxy.vehicleArmVisualSupport(this,null);
        collisionCache.reset(view,collision);
        rampGeometryUpgradePending=!world.isRemote&&VehicleRamps.needsGeometryUpgrade(this);
        setPosition(posX,posY,posZ);
        VehicleAnimationDiagnostics.elapsed(this,"install-full",installSample);
    }
    /** Preserve live canopy interpolation while publishing an immutable save/parking snapshot. */
    public void updateCanopies(VehicleStructure snapshot,boolean moved){
        if(!couplerScopeReady())throw new IllegalStateException("Full vehicle installation required when ownership scope changes");
        snapshot.requireCouplerScope(view.couplerScope());
        VehicleStructure before=structure;structure=snapshot;view.structure=snapshot;
        snapshot.componentView(view);snapshot.inheritComponents(before);encoded=null;
        if(moved){
            long sampled=VehicleAnimationDiagnostics.start(this);
            collision=collisionCache.collision(view);
            VehicleAnimationDiagnostics.elapsed(this,"collision-rebuild",sampled);
            if(sampled!=0){String side=world.isRemote?"client/":"server/";StackTraceElement[] stack=Thread.currentThread().getStackTrace();String caller=stack.length>2?stack[2].getClassName()+"."+stack[2].getMethodName():"unknown";VehicleAnimationDiagnostics.value(side+"collision-rebuild-count/"+caller,1);VehicleAnimationDiagnostics.value(side+"collision-boxes-count",collision.boxes.size());}
            sampled=VehicleAnimationDiagnostics.start(this);setPosition(posX,posY,posZ);VehicleAnimationDiagnostics.elapsed(this,"bounds-and-lookup",sampled);
        }
    }
    public void updateSettings(VehicleStructure snapshot){
        collisionCache.clear();
        boolean heightChanged=false;
        for(BlockPos seat:structure.pilotSeats()){
            NBTTagCompound before=structure.at(seat).tileData(),after=snapshot.at(seat)==null?null:snapshot.at(seat).tileData();
            if((before==null?0:before.getInteger("PilotHeight"))!=(after==null?0:after.getInteger("PilotHeight")))heightChanged=true;
        }
        structure=snapshot;view.update(snapshot,currentCouplerScope());encoded=null;
        if(heightChanged){collision=new VehicleCollision(view);setPosition(posX,posY,posZ);for(Entity passenger:getPassengers())updatePassenger(passenger);}
        collisionCache.restart(view);
    }
    public byte[] snapshotBytes() throws java.io.IOException {if(encoded==null)encoded=structure.encode();return encoded;}
    @Override protected void entityInit(){dataManager.register(HEADING_HOLD,0);dataManager.register(SPEED_HOLD,0);dataManager.register(PILOT_SEATS,new NBTTagCompound());dataManager.register(TRANSFERRING,false);dataManager.register(HOVER_EXHAUST,false);dataManager.register(HOVER_LIFT_READY,false);VehicleCruise.define(this);FlightCabin.define(this);}
    @Override public void writeSpawnData(io.netty.buffer.ByteBuf buffer){buffer.writeInt(VehicleStructure.SCHEMA);buffer.writeBoolean(transferInProgress);}
    @Override public void readSpawnData(io.netty.buffer.ByteBuf buffer){if(buffer.readInt()==VehicleStructure.SCHEMA){if(buffer.isReadable())setTransferInProgress(buffer.readBoolean());VehicleNetwork.request(this);}}
    @Override protected void writeEntityToNBT(NBTTagCompound tag){
        tag.setTag("OccupiedPilotSeats",dataManager.get(PILOT_SEATS).copy());signals.persist();articulation.write(tag);writeCouplerOwnershipMetadata(tag);
        writeFlightMode(tag);cruise.write(tag);cabin.write(tag);
        if(couplingActor!=null)tag.setUniqueId("CouplingActor",couplingActor);tag.setTag("AutopilotNavigation",autopilot.write());tag.setBoolean("HoverMode",hover);tag.setDouble("HoverTarget",hoverTarget);tag.setLong("TransferEpoch",transferEpoch);tag.setBoolean("TaxiReturnPending",taxiReturnPending);
        if(taxiReturnSeat!=null)tag.setLong("TaxiReturnSeat",taxiReturnSeat.toLong());if(taxiReturnActor!=null)tag.setUniqueId("TaxiReturnActor",taxiReturnActor);if(structure!=null)tag.setTag("Craft",structure.write());else if(unavailable!=null)tag.setTag("Craft",unavailable.copy());
    }
    @Override protected void readEntityFromNBT(NBTTagCompound tag){
        generalBodyPose=VehicleBodyPoseState.retain(tag.getTag(VehicleBodyPoseFrame.NBT_KEY));retainedCouplerAssociation=retainedCouplerScope(tag);articulation.retain(tag);
        dataManager.set(PILOT_SEATS,tag.getCompoundTag("OccupiedPilotSeats").copy());couplingActor=tag.hasUniqueId("CouplingActor")?tag.getUniqueId("CouplingActor"):null;hover=tag.getBoolean("HoverMode");hoverTarget=tag.getDouble("HoverTarget");transferEpoch=tag.getLong("TransferEpoch");taxiReturnPending=tag.getBoolean("TaxiReturnPending");taxiReturnSeat=tag.hasKey("TaxiReturnSeat",4)?BlockPos.fromLong(tag.getLong("TaxiReturnSeat")):null;taxiReturnActor=tag.hasUniqueId("TaxiReturnActor")?tag.getUniqueId("TaxiReturnActor"):null;
        readFlightMode(tag);cruise.read(tag);
        try{
            couplerAssociationGeneration=readCouplerGeneration(tag);structure=null;install(VehicleStructure.read(tag.getCompoundTag("Craft")));articulation.read(tag);cabin.read(tag);autopilot.read(tag.getCompoundTag("AutopilotNavigation"));restoreCouplerOwnershipMetadata(tag);
            for(BlockPos at:java.util.Collections.singletonList(VehicleControlSettings.position(structure))){net.minecraft.tileentity.TileEntity pilot=view.getTileEntity(at);if(pilot instanceof com.vandorlabs.tiles.TileEntityPilotSeat)((com.vandorlabs.tiles.TileEntityPilotSeat)pilot).resumeAfterLoad(world);}
        }catch(Exception|LinkageError failure){
            articulation.retain(tag);signals.close();structure=null;view=null;collision=null;encoded=null;rampGeometryUpgradePending=false;collisionCache.clear();VehicleLookup.remove(this);unavailable=tag.getCompoundTag("Craft").copy();com.vandorlabs.VandorLabs.logger.error("Vehicle data retained but unavailable: "+getUniqueID(),failure);
        }
        motionX=motionY=motionZ=0;loadedTaxiSupportCheck=structure!=null;
    }
    @Override public void setPosition(double x,double y,double z){super.setPosition(x,y,z);if(collision!=null)setEntityBoundingBox(flightTilted()?flightMotion.bounds(flightPose()):articulation!=null&&articulation.active()?articulation.worldBounds(x,y,z,rotationYaw):collision.bounds(rotationYaw).offset(x,y,z));VehicleLookup.update(this);}
    private boolean couplingInputSeen,couplingInputBrake;private byte couplingInputForward,couplingInputStrafe;
    private void couplingInput(byte f,byte s,boolean b){if(!couplingInputSeen){couplingInputSeen=true;couplingInputForward=forward;couplingInputStrafe=strafe;couplingInputBrake=brake;}if(couplingInputForward!=f||couplingInputStrafe!=s||couplingInputBrake!=b){couplingInputForward=f;couplingInputStrafe=s;couplingInputBrake=b;VehicleCouplings.releaseControlsChanged(this);}}
    public void input(EntityPlayerMP player,int sequence,byte forward,byte strafe,boolean brake) {
        if(transferInProgress||player.getRidingEntity()!=this)return;
        if(cabin.walking(player)){cabin.input(player,sequence,forward,strafe,brake);return;}
        if(getControllingPassenger()!=player)return;
        if(!(hover||poweredFlight()||flying()?serverInputs.offerLatest(sequence,forward,strafe,brake):serverInputs.offer(sequence,forward,strafe,brake)))return;
        if (flying()) flightKeyboard.receive(forward, strafe);
        couplingInput(forward,strafe,brake);
        recordCurrentCouplingDriver();
        lastInput=world.getTotalWorldTime();
    }
    @Override protected void addPassenger(Entity passenger){super.addPassenger(passenger);recordCurrentCouplingDriver();}
    @Override public Entity getControllingPassenger(){
        if(structure==null)return null;
        Entity standingPilot=null;
        for(Entity rider:getPassengers()){
            if(!structure.pilotSeats().contains(seatForPassenger(rider)))continue;
            if(!cabin.walking(rider))return rider;
            if(standingPilot==null)standingPilot=rider;
        }
        return standingPilot;
    }
    private void resetHelmInput(){
        serverInputs.clear();flightKeyboard.clear();pendingInputs.clear();lastAcknowledgement=-1;lastInput=-100;
        forward=strafe=vertical=0;verticalAt=-100;brake=false;
    }
    // Vanilla otherwise sends client vehicle positions, overriding the server controller.
    @Override public boolean shouldRiderSit(){return getPassengers().size()!=1 || !cabin.walking(getControllingPassenger());}
    @Override public boolean canPassengerSteer(){return false;}
    @Override protected boolean canFitPassenger(Entity passenger){return structure!=null&&!cruise.projected()&&getPassengers().size()<structure.passengerSeats().size();}
    @Override public boolean processInitialInteract(EntityPlayer player,EnumHand hand) {
        if(hand!=EnumHand.MAIN_HAND)return false;
        VehicleInteraction.Target target=VehicleInteraction.pointed(player);
        return target!=null && target.craft==this && VehicleInteraction.activate(player,target);
    }
    public boolean board(EntityPlayer player) {return structure!=null && board(player,structure.seat);}
    public boolean board(EntityPlayer player,BlockPos seat) {
        if(world.isRemote || isDead || ownershipBlocked || structure==null || player.isSpectator()
                || player.isDead || player.world!=world || !structure.passengerSeats().contains(seat))return false;
        boolean aboard=player.getRidingEntity()==this;
        if(aboard&&transferInProgress)return false;
        // Airborne dismounts require an explicit geographic exit. A boarding request
        // cannot transfer an attached walker between unrelated anchored flight routes.
        if(!aboard&&player.getRidingEntity() instanceof EntityGroundVehicle&&((EntityGroundVehicle)player.getRidingEntity()).flying())return false;
        Entity displaced=null;
        for(Entity passenger:getPassengers()){
            if(passenger==player||!seat.equals(seatForPassenger(passenger)))continue;
            if(!cabin.walking(passenger))return false;
            displaced=passenger;
        }
        Entity previous=getControllingPassenger();
        BlockPos released=aboard?seatForPassenger(player):null;
        if(displaced!=null&&released==null){
            // Keep a distinct return seat for every walker even when a new passenger boards.
            for(BlockPos option:structure.passengerSeats()){
                boolean assigned=false;
                for(Entity rider:getPassengers())if(option.equals(seatForPassenger(rider))){assigned=true;break;}
                if(!assigned){released=option;break;}
            }
            if(released==null)return false;
        }
        String riderKey=player.getUniqueID().toString();
        boolean assigned=dataManager.get(PILOT_SEATS).hasKey(riderKey,4);
        BlockPos previousSeat=assigned?seatForPassenger(player):null;
        boolean resuming=!aboard&&cabin.walking(player)&&seat.equals(previousSeat);
        assignSeat(player,seat);
        if(!aboard&&!player.startRiding(this)){
            assignSeat(player,previousSeat);
            return false;
        }
        if(displaced!=null)assignSeat(displaced,released);
        if(!resuming)cabin.remove(player);
        taxiReturnPending=false;
        if(previous!=getControllingPassenger()||previous==player)resetHelmInput();
        updatePassenger(player);
        return true;
    }
    @Override public void onAddedToWorld(){super.onAddedToWorld();signals.open();VehicleLookup.update(this);}
    @Override public void onRemovedFromWorld(){cruise.cancelArrival();cruise.closeLookAhead();VehicleCanopies.forget(this);collisionCache.clear();signals.close();VehicleLookup.remove(this);super.onRemovedFromWorld();}
    @Override public void setDead(){VehicleCanopies.forget(this);collisionCache.clear();signals.close();VehicleLookup.remove(this);super.setDead();}
    @Override public void updatePassenger(Entity passenger) {
        if(isPassenger(passenger) && structure!=null) {
            Vec3d at=seatPosition(world.isRemote?visualPose(1):flightPose(),passenger,world.isRemote&&(cabin.walking(passenger)||articulation.active())?1:0);
            passenger.setPosition(at.x,at.y,at.z);
            if(world.isRemote) {
                Vec3d before=seatPosition(visualPose(0),passenger,-1);
                passenger.prevPosX=passenger.lastTickPosX=before.x;
                passenger.prevPosY=passenger.lastTickPosY=before.y;
                passenger.prevPosZ=passenger.lastTickPosZ=before.z;
            }
        }
    }
    @Override public double getMountedYOffset(){return 0;}
    @Override protected void removePassenger(Entity passenger) {
        BlockPos exitSeat=structure==null?null:seatForPassenger(passenger);
        boolean wasDriver=getControllingPassenger()==passenger;
        if(wasDriver&&structure!=null)taxiReturnSeat=seatForPassenger(passenger);
        super.removePassenger(passenger);
        if(!world.isRemote){cabin.remove(passenger);assignSeat(passenger,null);recordCurrentCouplingDriver();}
        if(wasDriver){serverInputs.clear();flightKeyboard.clear();pendingInputs.clear();lastAcknowledgement=-1;lastInput=-100;forward=strafe=0;vertical=0;verticalAt=-100;}
        if(world.isRemote || collision==null || VehicleTransfer.isMutating(world) || passenger==teleportingPassenger)return;
        if(wasDriver&&flying()&&getControllingPassenger()==null)beginFlightRecovery(RECOVER_FLIGHT);
        else if(wasDriver && hover && !autopilot.enabled())holdHoverPosition();
        if(flightDismount && flying())return; // FlightCabin places the rider at the geographic exit.
        if(cruise.projected()) { cruise.riderLeft(passenger);return; }
        Vec3d exit=null;
        if(exitSeat!=null){Vec3d near=toWorld(new Vec3d(exitSeat).addVector(.5,0,.5));AxisAlignedBB seatArea=new AxisAlignedBB(near.x-.5,near.y,near.z-.5,near.x+.5,near.y+2,near.z+.5);exit=com.vandorlabs.entity.SafeDismount.findNear(world,passenger,seatArea,near);}
        if(exit==null)exit=com.vandorlabs.entity.SafeDismount.find(world,passenger,getEntityBoundingBox());
        com.vandorlabs.entity.SafeDismount.move(passenger,exit,getEntityBoundingBox());
        if(!isDead && passenger instanceof EntityPlayerMP && getPassengers().isEmpty() && !hover && !flying() && !takeoffRoll() && !autopilot.enabled() && VehicleTaxiMode.enabled(structure,taxiReturnSeat))
            VehicleService.taxiParking((EntityPlayerMP)passenger,this);
    }
    public void stopForParking(){forward=strafe=0;brake=true;driveSpeed=0;steering=0;motionX=motionY=motionZ=0;pendingInputs.clear();serverInputs.clear();flightKeyboard.clear();nextPrediction=null;}
    private void holdHoverPosition(){stopForParking();vertical=0;verticalAt=-100;lastInput=-100;hoverTarget=posY;}
    @Override public boolean canBeCollidedWith(){return !isDead;}
    @Override public boolean canRiderInteract(){return true;}
    @Override public boolean canBePushed(){return false;}
    @Override public AxisAlignedBB getCollisionBoundingBox(){return null;}
    @Override public boolean attackEntityFrom(DamageSource source,float damage){return false;}
    @Override public void setPortal(BlockPos p){}
    @Override public void setPositionAndRotationDirect(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport) {
        // Custom STATE owns position once available, including distant moves and cruise handoffs.
        // A vanilla tracker teleport has no mode or sequence and may describe an older position.
        if(lastServerTick!=Long.MIN_VALUE)return;
        if(teleport&&longPositionChange(x,y,z)){snapPosition(x,y,z,yaw);return;}
        targetX=x;targetY=y;targetZ=z;targetYaw=yaw;interpolation=teleport?1:Math.max(1,steps);
        if(teleport){previousVisual=currentVisual=null;correctionX=correctionY=correctionZ=0;correctionYaw=0;}
    }
    private boolean longPositionChange(double x,double y,double z){return Math.abs(x-posX)>128||Math.abs(y-posY)>128||Math.abs(z-posZ)>128;}
    void snapPosition(double x,double y,double z,float yaw){
        targetX=prevPosX=lastTickPosX=x;targetY=prevPosY=lastTickPosY=y;targetZ=prevPosZ=lastTickPosZ=z;
        targetYaw=prevRotationYaw=rotationYaw=yaw;interpolation=0;
        previousVisual=currentVisual=null;correctionX=correctionY=correctionZ=0;correctionYaw=0;
        pendingInputs.clear();nextPrediction=null;setPosition(x,y,z);
    }
    public boolean stopped(){return motionX*motionX+motionY*motionY+motionZ*motionZ<.0001;}
    @Override public void onUpdate() {
        long sampled=VehicleAnimationDiagnostics.start(this);
        try{updateAnimatedVehicle();}finally{VehicleAnimationDiagnostics.elapsed(this,"entity-full-tick",sampled);}
    }
    private void updateAnimatedVehicle() {
        retryOwnershipSource();
        if(!world.isRemote&&!flying())cruise.closeLookAhead();
        if(world.isRemote&&view!=null&&!couplerScopeReady()){
            super.onUpdate();motionX=motionY=motionZ=0;
            if(ticksExisted%40==1&&(com.vandorlabs.VandorLabs.proxy==null||!com.vandorlabs.VandorLabs.proxy.vehicleSnapshotPending(getUniqueID())))VehicleNetwork.request(this);
            return;
        }
        if(!world.isRemote&&VehicleCouplings.preparingArmRelease(this)){super.onUpdate();VehicleCouplings.pollArmReleaseInputs(this);return;}
        if(transferInProgress){motionX=motionY=motionZ=0;return;}
        super.onUpdate();rotationPitch=prevRotationPitch=0;
        if(world.isRemote){articulation.clientTick();cabin.clientTick();}
        if(rampGeometryUpgradePending&&!world.isRemote&&structure!=null){rampGeometryUpgradePending=false;VehicleRamps.upgradeLoadedGeometry(this);rampGeometryUpgradePending=false;}
        long animationSample=VehicleAnimationDiagnostics.start(this);
        if(animationSample!=0&&view!=null){int gear=0;for(net.minecraft.tileentity.TileEntity raw:view.tiles.values())if(raw instanceof com.vandorlabs.tiles.TileEntityLandingGear){com.vandorlabs.tiles.TileEntityLandingGear tile=(com.vandorlabs.tiles.TileEntityLandingGear)raw;if(tile.progress!=tile.previous)gear++;}VehicleAnimationDiagnostics.value((world.isRemote?"client/":"server/")+"moving-gear-count",gear);}
        VehicleCanopies.tick(this);VehicleAnimationDiagnostics.elapsed(this,"canopy-tick",animationSample);
        animationSample=VehicleAnimationDiagnostics.start(this);signals.tick();VehicleAnimationDiagnostics.elapsed(this,"signals-tick",animationSample);
        animationSample=VehicleAnimationDiagnostics.start(this);VehicleLandingGear.tick(this);VehicleAnimationDiagnostics.elapsed(this,"landing-gear-tick",animationSample);
        collisionCache.tick(view);
        if(world.isRemote) {
            previousVisual=currentVisual==null?flightPose():currentVisual;
            correctionX*=.65;correctionY*=.65;correctionZ*=.65;correctionYaw*=.65;
            if(structure==null && ticksExisted%40==1)VehicleNetwork.request(this);
            if(structure!=null && predictsTaxi()) {
                Control added=nextPrediction;
                if(nextPrediction!=null) {
                    if(pendingInputs.size()>=VehicleControls.LIMIT)pendingInputs.removeFirst();
                    pendingInputs.addLast(nextPrediction);forward=nextPrediction.f;strafe=nextPrediction.s;brake=nextPrediction.brake;predictFlight(nextPrediction.sprint);nextPrediction=null;
                }
                advance(true);
                if(added!=null)recordPrediction(added);
            }
            else if(interpolation>0){rotationYaw+=MathHelper.wrapDegrees(targetYaw-rotationYaw)/interpolation;flightPitch+=(targetPitch-flightPitch)/interpolation;flightBank=AircraftAttitude.wrap(flightBank+AircraftAttitude.wrap(targetBank-flightBank)/interpolation);setPosition(posX+(targetX-posX)/interpolation,posY+(targetY-posY)/interpolation,posZ+(targetZ-posZ)/interpolation);interpolation--;}
            currentVisual=new VehiclePose(posX+correctionX,posY+correctionY,posZ+correctionZ,rotationYaw+correctionYaw,flightPitch,flightBank,structure==null?EnumFacing.NORTH:structure.facing);
            if(view!=null){view.origin=new BlockPos(posX,posY,posZ);
                double speed=view.recordMotion(posX-prevPosX,posY-prevPosY,posZ-prevPosZ,rotationYaw);
                propulsion=(float)approach(propulsion,speed>.002?15:0,1.5);view.propulsionLevel=Math.round(propulsion);view.hover=hover||flying();
                if(view.hover){
                    if(ticksExisted%12==0)emitFlightParticles(true,Vec3d.ZERO);
                    if(dataManager.get(HOVER_EXHAUST)&&ticksExisted%8==0){
                        Vec3d direction=speed>.002?view.propulsionMotion:new Vec3d(structure.facing.getDirectionVec()).scale(driveSpeed<0?-1:1);
                        emitFlightParticles(false,direction);
                    }
                }}
            return;
        }
        if(structure==null || ownershipBlocked){motionX=motionY=motionZ=0;return;}
        recordCurrentCouplingDriver();
        refreshFlightReadout();
        if(taxiReturnPending && getPassengers().isEmpty()){stopForParking();if(ticksExisted%3==0)VehicleNetwork.state(this);return;}
        for(BlockPos at:java.util.Collections.singletonList(VehicleControlSettings.position(structure))){
            net.minecraft.tileentity.TileEntity seat=view.getTileEntity(at);
            if(seat instanceof com.vandorlabs.tiles.TileEntityPilotSeat) {
                com.vandorlabs.tiles.TileEntityPilotSeat pilot=(com.vandorlabs.tiles.TileEntityPilotSeat)seat;
                int requested=pilot.pollMode(world);if(requested>=0)VehicleService.modeSignal(pilot,this,requested);int edge=pilot.poll(world);
                if(edge>=0 || requested>=0) {
                    java.util.List<VehicleStructure.Cell> updated=new java.util.ArrayList<>();
                    for(VehicleStructure.Cell cell:structure.cells)updated.add(cell.pos.equals(at)?new VehicleStructure.Cell(cell.pos,cell.state,pilot.writeToNBT(new NBTTagCompound())):cell);
                    structure=new VehicleStructure(updated,structure.seat,structure.facing,structure.gearCount);view.update(structure);encoded=null;
                    if(edge==1)VehicleService.signal(pilot,this);
                }
            }
        }
        boolean automated=!flying()&&!takeoffRoll()&&autopilot.tick();if(isDead)return;
        VehicleControls.Command command=serverInputs.poll();
        if(command!=null && !automated){forward=command.forward;strafe=command.strafe;brake=command.brake;}
        if(flying())cabin.serverTick();
        boolean controlled=getControllingPassenger() instanceof EntityPlayer && world.getTotalWorldTime()-lastInput<=10;
        boolean walking=cabin.walking(getControllingPassenger());
        if(flying())advanceFlight(controlled&&!walking);
        else if(takeoffRoll())advanceTakeoff(controlled);
        else advance(automated||controlled);
        if(ticksExisted%2==0)VehicleNetwork.state(this);
    }
    /** Independent round-robin budgets keep both exhaust groups continuous on large craft. */
    private void emitFlightParticles(boolean lift,Vec3d direction){
        java.util.List<VehicleStructure.Cell> cells=lift?structure.liftCells:structure.exhaustCells;
        int emitted=0;
        for(int checked=0;checked<cells.size()&&emitted<2;checked++){
            int cursor=lift?liftExhaustCursor++:exhaustCursor++;
            VehicleStructure.Cell cell=cells.get(Math.floorMod(cursor,cells.size()));
            if(!structure.isActive(cell.pos))continue;
            if(!lift&&(VehicleFlight.lift(cell.state.getBlock())||!VehicleFlight.opposes(cell.state,direction)))continue;
            emitted++;
            EnumFacing face=cell.state.getValue(com.vandorlabs.blocks.BlockPropulsionLight.FACING);
            Vec3d center=toWorld(new Vec3d(cell.pos).addVector(.5,.5,.5));
            int style=com.vandorlabs.tiles.TileEntityRedstoneLight.particleStyle(cell.state.getBlock().getRegistryName().getResourcePath());
            com.vandorlabs.VandorLabs.proxy.spawnRotatedThrusterParticle(world,center.x,center.y,center.z,face,
                    com.vandorlabs.tiles.TileEntityRedstoneLight.particleColor(style),style,
                    com.vandorlabs.tiles.TileEntityRedstoneLight.particleSpeed(style),.65F,rotationYaw);
        }
    }
    private void advance(boolean active) {
        long started=VehicleDiagnostics.ENABLED?System.nanoTime():0;float before=rotationYaw;
        collision.begin(world,this);
        boolean articulated=articulation.begin();
        try { advanceController(active); } finally { if(articulated)articulation.end();collision.end();if(VehicleDiagnostics.ENABLED)diagnostics.step(System.nanoTime()-started,collision.terrainQueries,MathHelper.wrapDegrees(rotationYaw-before)); }
    }

    private void advanceTakeoff(boolean controlled){
        if(!controlled||brake||!flightReadout.canFly()){
            flightPhase=NO_FLIGHT;
            advance(controlled);
            return;
        }
        double before=driveSpeed,x=posX,z=posZ;
        advance(true);
        if(!hasGroundContact()||driveSpeed>.05&&posX==x&&posZ==z||before>.05&&driveSpeed==0){
            flightPhase=NO_FLIGHT;
            return;
        }
        if(driveSpeed>=FlightTuning.RUNWAY_TAKEOFF_SPEED&&forward<0){
            flightPhase=POWERED_FLIGHT;
            flightViewYaw=MathHelper.wrapDegrees(rotationYaw);
            double length=structure.facing.getAxis()==EnumFacing.Axis.X?structure.bounds.maxX:structure.bounds.maxZ;
            initialClimb=Math.max(5,2+(int)Math.ceil(length*.5*Math.sin(Math.toRadians(3))/.17));
            applyFlightPose(new VehiclePose(posX,posY,posZ,rotationYaw,0,structure.facing));
            VehicleLandingGear.refreshSignals(this);
        }
    }

    private void advanceFlight(boolean controlled){
        flightKeyboard.advance(controlled && initialClimb == 0);
        boolean hasPilot=!getPassengers().isEmpty();
        boolean powered=flightReadout.thrust>0;
        if(flightPhase==POWERED_FLIGHT){
            if(!hasPilot)beginFlightRecovery(RECOVER_FLIGHT);
            else if(!powered)beginFlightRecovery(GLIDING_FLIGHT);
        }else if(flightPhase==GLIDING_FLIGHT){
            if(!hasPilot)beginFlightRecovery(RECOVER_FLIGHT);
            else if(powered){flightPhase=POWERED_FLIGHT;cruisingRecovery=false;}
        }
        if(cruise.orbit() && (flightPhase==RECOVER_FLIGHT || flightPhase==GLIDING_FLIGHT)){
            motionY-=com.vandorlabs.orbit.OrbitGravity.downward(posY-com.vandorlabs.orbit.OrbitPlanet.mapping(world).entry);
            if(moveFlight(motionX,motionY,motionZ,rotationYaw,flightPitch,flightBank)!=VehicleFlightMotion.Result.MOVED)stopForParking();
            return;
        }
        if(descendingFromFlight()&&flightPhase!=GLIDING_FLIGHT){advanceFlightDescent();return;}

        double altitude=flightAltitude();
        double ceiling=Math.min(flightReadout.maximumAltitude(),flightMotion.ceiling(rotationYaw,flightPitch,flightBank));
        // Thruster-only craft never reach the seed-view handoff, whatever the server configures.
        if(flightReadout.thrusterOnly())ceiling=Math.min(ceiling,cruise.handoffAltitude()-2);
        boolean gliding=flightPhase==GLIDING_FLIGHT;
        if(cruise.orbit() || dimension==0 && ceiling>=FlightEnvelope.MAX_ALTITUDE)ceiling=Double.POSITIVE_INFINITY;
        boolean limited=altitude>ceiling+.02;
        double hullLength=structure.facing.getAxis()==EnumFacing.Axis.X?structure.bounds.maxX:structure.bounds.maxZ;
        boolean flare=false;
        if(!cruise.active()&&(gliding||!flightReadout.canFly())){
            double clearance=groundClearance();
            if(canResumeHover()&&(gliding&&altitude<=FlightEnvelope.REENTRY_ALTITUDE
                    || clearance<=1.5+Math.min(4,driveSpeed*.8))){
                beginFlightRecovery(RETURN_HOVER);
                advanceFlightDescent();
                return;
            }
            flare=clearance<=AircraftAttitude.flareHeight(hullLength,-motionY);
        }

        landedFromFlight=false;onGround=false;
        double response=FlightEnvelope.response(flightReadout.effectiveMass,flightReadout.thrust);
        boolean launching=initialClimb>0;
        flightRollRate=AircraftAttitude.rollRate(flightRollRate,flightKeyboard.strafe(),response);
        float bank=AircraftAttitude.bank(flightBank,flightRollRate);
        if(canHoldSpeed()&&headingHoldSetting()>0&&!launching){
            if(flightKeyboard.strafe()!=0)dataManager.set(HEADING_HOLD,-headingHoldSetting());
            else bank=FlightHeadingHold.bank(headingHoldSetting(),compassHeading(),flightBank);
        }
        double roll=Math.toRadians(bank);
        flightElevatorRate=AircraftAttitude.elevatorRate(flightElevatorRate,-flightKeyboard.forward()*(float)(FlightTuning.PITCH_RATE+FlightTuning.PITCH_RATE_PER_RESPONSE*response));
        float elevator=flightElevatorRate;
        float pitch=AircraftAttitude.pitch(flightPitch,(float)(elevator*Math.cos(roll)));
        float yaw=rotationYaw+AircraftAttitude.coordinatedTurn(roll,response)+(float)(elevator*Math.sin(roll));
        if(getControllingPassenger()==null||cabin.walking(getControllingPassenger())){
            bank=AircraftAttitude.levelBank(flightBank);flightRollRate=0;roll=Math.toRadians(bank);
            pitch=(float)approach(flightPitch,0,2.25);yaw=rotationYaw;
        }
        if(gliding||limited)pitch=AircraftAttitude.recoveryPitch(flightPitch,pitch,Math.max(0,altitude-ceiling),gliding);
        if(flare){
            pitch=AircraftAttitude.flarePitch(flightPitch,hullLength);
            bank=AircraftAttitude.levelBank(flightBank);
            roll=Math.toRadians(bank);
            yaw=rotationYaw;
        }
        if(launching){
            pitch=initialClimb<=2?3:0;bank=0;yaw=rotationYaw;initialClimb--;
        }

        double noseDown=Math.max(0,-pitch);
        double speed=gliding?FlightTuning.GLIDE_SPEED+Math.min(FlightTuning.GLIDE_DIVE_MAX_GAIN,noseDown*FlightTuning.GLIDE_DIVE_GAIN_PER_DEGREE)
                :Math.max(FlightTuning.MIN_FLIGHT_SPEED,flightReadout.cruiseSpeed(altitude));
        if(!gliding&&!cruise.active()&&dimension==0&&altitude<FlightEnvelope.WORLD_CEILING){
            // Ease off on a low approach; climbing away or 30+ blocks of clearance keeps the normal target.
            approachClearance=FlightEnvelope.smoothClearance(approachClearance,groundClearance());
            double approach=FlightEnvelope.approachSpeed(speed,approachClearance,motionY>.05&&pitch>2,hullLength);
            approaching=approach<speed;speed=approach;
        }else{approachClearance=Double.NaN;approaching=false;}
        if(flare)speed=Math.min(gliding?Math.max(driveSpeed,speed):speed,FlightEnvelope.landingSpeed(hullLength));
        if(canHoldSpeed())speed=FlightSpeedHold.limit(speed,speedHoldSetting());
        double acceleration=gliding?FlightTuning.GLIDE_ACCELERATION:FlightEnvelope.acceleration(flightReadout.effectiveMass,flightReadout.thrust)
                *AircraftAttitude.propulsion(pitch)*(1+speed/10);
        // Existing airspeed bleeds off gradually when the throttle or supported altitude falls.
        double deceleration=Math.min(FlightTuning.MAX_FLIGHT_DECELERATION,FlightTuning.FLIGHT_DECELERATION+Math.max(0,driveSpeed-speed)*FlightTuning.FLIGHT_DECELERATION_PER_EXCESS);
        if(approaching||flare)deceleration=Math.max(deceleration,FlightTuning.APPROACH_DECELERATION);
        driveSpeed=approach(driveSpeed,speed,driveSpeed<=speed?acceleration:deceleration);

        double radians=Math.toRadians(pitch),angle=Math.toRadians(yaw);
        EnumFacing front=structure.facing;
        if(!launching && dimension==0){
            double drop=AircraftAttitude.bankSink(roll,driveSpeed)-Math.sin(radians)*driveSpeed;
            driveSpeed=FlightEnvelope.descentSpeed(driveSpeed,altitude,gliding||limited?Math.max(.06,drop):drop);
        }
        double horizontal=Math.cos(radians)*driveSpeed;
        motionX=(front.getFrontOffsetX()*Math.cos(angle)-front.getFrontOffsetZ()*Math.sin(angle))*horizontal;
        motionZ=(front.getFrontOffsetX()*Math.sin(angle)+front.getFrontOffsetZ()*Math.cos(angle))*horizontal;
        if(!Double.isInfinite(ceiling))ceiling=Math.min(ceiling,flightMotion.ceiling(yaw,pitch,bank));
        double vertical=launching?.17:Math.sin(radians)*driveSpeed-AircraftAttitude.bankSink(roll,driveSpeed);
        motionY=gliding||limited?Math.min(vertical,-.06):FlightEnvelope.sustainableClimb(vertical,ceiling-altitude);

        // Bank sink can add to the commanded airspeed on a steep descending turn.
        double distanceSquared=motionX*motionX+motionY*motionY+motionZ*motionZ;
        double limit=altitude>FlightEnvelope.WORLD_CEILING ? VehicleFlightReadout.HIGH_FLIGHT_SPEED_LIMIT : FlightEnvelope.MAX_CRUISE_SPEED;
        if(distanceSquared>limit*limit){
            double scale=limit/Math.sqrt(distanceSquared);
            motionX*=scale;motionY*=scale;motionZ*=scale;
        }
        VehicleFlightMotion.Result result=moveFlight(motionX,motionY,motionZ,yaw,pitch,bank);
        if(result==VehicleFlightMotion.Result.MOVED)return;
        if(result==VehicleFlightMotion.Result.OBSTRUCTED){
            if(flightMotion.touchdown(motionX,motionY,motionZ)){
                finishFlight(false,Math.hypot(motionX,motionZ));
                landedFromFlight=true;
                onGround=true;
                return;
            }
            beginFlightRecovery(RECOVER_FLIGHT);flightRollRate=0;driveSpeed=0;
        }
        motionX=motionY=motionZ=0;
    }

    VehicleFlightMotion.Result moveFlight(double dx,double dy,double dz,float yaw,float pitch,float bank){
        if(!world.isRemote && OrbitCrossing.move(this,dx,dy,dz,yaw,pitch,bank))return VehicleFlightMotion.Result.MOVED;
        cruise.preloadTerrain(dx,dz);
        if(cruise.tiltWouldRaiseArrival(dy,yaw,pitch,bank)){
            pitch=flightPitch;
            bank=flightBank;
            yaw=rotationYaw;
        }
        if(cruise.active()&&cruise.move(dx,dy,dz,yaw,pitch,bank)){
            applyFlightPose(new VehiclePose(posX,posY,posZ,yaw,pitch,bank,structure.facing));
            return VehicleFlightMotion.Result.MOVED;
        }
        boolean enteringCruise=dimension==0&&dy>0&&posY+dy>cruise.handoffAltitude();
        VehicleFlightMotion.Result result=flightMotion.move(dx,dy,dz,yaw,pitch,bank);
        if(enteringCruise&&result==VehicleFlightMotion.Result.MOVED)cruise.move(0,0,0);
        return result;
    }

    private void advanceFlightDescent(){
        double altitude=flightAltitude();
        flightRollRate=0;
        boolean resumeHover=flightPhase!=RETURN_TAXI&&canResumeHover();
        double target=resumeHover?(cruisingRecovery?FlightEnvelope.REENTRY_ALTITUDE:altitude):0;
        if(flightPhase==RETURN_HOVER&&resumeHover&&!cruise.active()&&(cruise.orbit()||altitude<=target+.01)){
            advanceHoverApproach();
            return;
        }
        motionX=motionZ=0;
        driveSpeed=approach(driveSpeed,0,Math.max(.09,driveSpeed/15));
        if(cruise.active()||cruise.orbit()){
            motionY=Math.max(-Math.min(3,.26+altitude/3500),target-altitude);
            moveFlight(0,motionY,0,rotationYaw,(float)approach(flightPitch,0,1.5),AircraftAttitude.levelBank(flightBank));
            return;
        }
        if(flightTilted()){
            float level=(float)approach(flightPitch,0,1.5);
            float bank=AircraftAttitude.levelBank(flightBank);
            motionY=0;
            if(moveFlight(0,0,0,rotationYaw,level,bank)==VehicleFlightMotion.Result.MOVED)return;
            // Clear the contact before pitching or banking farther into the obstacle.
            if(flightMotion.retreat())return;
        }
        if(resumeHover&&altitude<=target+.01&&!flightTilted()){finishFlight(true);return;}
        if(landedFromFlight){if(VehicleLandingGear.extended(this)&&VehicleSkiTraction.allowed(this))finishFlight(false);return;}
        double dy=Math.max(-.24,target-altitude);
        if(dy>=0){motionY=0;return;}
        if(flightTilted()){
            moveFlight(0,dy,0,rotationYaw,flightPitch,flightBank);
            return;
        }
        if(posY>=FlightEnvelope.WORLD_CEILING&&posY+collision.bounds.minY+dy>=FlightEnvelope.WORLD_CEILING){
            moveFlight(0,dy,0,rotationYaw,0,0);
            return;
        }
        collision.begin(world,this);
        boolean articulated=articulation.begin();
        try{
            double accepted=collision.clip(world,this,posX,posY,posZ,dy,1,rotationYaw);
            setPosition(posX,posY+accepted,posZ);view.origin=new BlockPos(posX,posY,posZ);
            onGround=accepted>dy+1e-6;motionY=onGround?0:accepted;fallDistance=0;velocityChanged=true;
        }finally{if(articulated)articulation.end();collision.end();}
        if(onGround){
            if(resumeHover){finishFlight(true);return;}
            if(VehicleLandingGear.extended(this)&&VehicleSkiTraction.allowed(this))finishFlight(false);
            else{beginFlightRecovery(RECOVER_FLIGHT);landedFromFlight=true;driveSpeed=0;}
        }
    }

    private void advanceHoverApproach(){
        driveSpeed=approach(driveSpeed,0,.04+.045*driveSpeed);
        double yaw=Math.toRadians(rotationYaw),cos=Math.cos(yaw),sin=Math.sin(yaw);
        EnumFacing front=structure.facing;
        motionX=(front.getFrontOffsetX()*cos-front.getFrontOffsetZ()*sin)*driveSpeed;
        motionZ=(front.getFrontOffsetX()*sin+front.getFrontOffsetZ()*cos)*driveSpeed;
        double rise=cruise.orbit()?Double.POSITIVE_INFINITY:Math.max(0,world.getActualHeight()-structure.bounds.maxY-posY);
        motionY=Math.min(rise,approach(motionY,0,.08));
        if(motionY<0)motionY=Math.max(motionY,-groundClearance());
        float pitch=(float)approach(flightPitch,0,1.5);
        float bank=AircraftAttitude.levelBank(flightBank);
        if(moveFlight(motionX,motionY,motionZ,rotationYaw,pitch,bank)!=VehicleFlightMotion.Result.MOVED){
            beginFlightRecovery(RECOVER_FLIGHT);
            driveSpeed=motionX=motionY=motionZ=0;
            return;
        }
        if(!flightTilted()&&driveSpeed<=hoverCruiseSpeed()&&Math.abs(motionY)<.025)
            finishFlight(true,driveSpeed);
    }

    private void releasePilotView(Entity player,float yaw){
        float offset=MathHelper.wrapDegrees(yaw-flightViewYaw);
        player.rotationYaw+=offset;
        player.prevRotationYaw+=offset;
        player.setRotationYawHead(player.getRotationYawHead()+offset);
    }

    private void finishFlight(boolean toHover) {finishFlight(toHover,0);}
    private void finishFlight(boolean toHover,double carrySpeed) {
        disengageFlightHolds();
        if(toHover&&!checkHoverAdmission()){
            beginFlightRecovery(RECOVER_FLIGHT);
            return;
        }
        cabin.clear();
        if(Float.isFinite(flightViewYaw))for(Entity passenger:getPassengers())
            if(passenger instanceof EntityPlayer)releasePilotView(passenger,rotationYaw);
        flightViewYaw=Float.NaN;
        flightPhase=NO_FLIGHT;landedFromFlight=false;cruisingRecovery=false;flightPitch=flightBank=flightRollRate=0;hover=toHover;view.hover=toHover;
        holdHoverPosition();
        driveSpeed=carrySpeed;
        if(toHover)VehicleLandingGear.refreshSignals(this);
    }
    /**
     * Thruster push against gross weight, from 0 to 1. A craft whose weight has not been sampled yet (for example
     * one without Maxwell Drives or Hover lift) counts as fully pushed, so both sides predict the same speed.
     */
    private double thrusterPush(){
        if(structure.activeThrusterCount()<=0)return 0;
        double thrusters=PropulsionGroups.effectiveThrusters(structure);
        double mass=flightReadout.mass;
        return mass>0?Math.min(1,thrusters*FlightTuning.THRUSTER_PUSH/mass):1;
    }
    /** Share of the full Hover speed the fitted thrusters reach. */
    public double hoverSpeedShare(){
        if(structure.activeThrusterCount()<=0)return 1;
        return Math.max(FlightTuning.MIN_THRUSTER_SPEED_SHARE,Math.sqrt(thrusterPush()));
    }
    public double hoverCruiseSpeed(){return HOVER_CRUISE_SPEED*hoverSpeedShare();}
    public double hoverSprintSpeed(){return HOVER_SPRINT_SPEED*hoverSpeedShare();}
    public double cruiseSpeed(){
        if(hover)return hoverCruiseSpeed();
        if(!structure.activeThruster())return UNPOWERED_TAXI_SPEED;
        return UNPOWERED_TAXI_SPEED+(CRUISE_SPEED-UNPOWERED_TAXI_SPEED)*thrusterPush();
    }
    /** Maxwell burn multiplier for the carried drives; see {@link FlightEnvelope#burnLoadFactor}. */
    public double maxwellBurnFactor(){return flightReadout.burnLoadFactor();}
    /** Takeoff-roll acceleration for the current weight and thrust; see {@link FlightEnvelope#takeoffAcceleration}. */
    public double takeoffAcceleration(){return flightReadout.takeoffAcceleration();}
    private void advanceController(boolean active) {
        boolean boost=hover&&structure.activeThruster()&&active&&flightSprint&&!autopilot.enabled()&&world.getTotalWorldTime()-verticalAt<=10;
        if(!world.isRemote)dataManager.set(HOVER_EXHAUST,boost);
        double cruise=cruiseSpeed();
        double limit=hover?hoverSprintSpeed():takeoffRoll()?Math.max(cruise,FlightTuning.RUNWAY_TAKEOFF_SPEED):cruise;
        driveSpeed=approach(driveSpeed,takeoffRoll()?limit:active&&(!brake || hover)?forward*(boost?limit:cruise):0,
                takeoffRoll()?flightReadout.takeoffAcceleration()
                        :brake||!active?FlightTuning.BRAKE_DECELERATION:forward==0?FlightTuning.COAST_DECELERATION
                        :boost?FlightTuning.BOOST_ACCELERATION:FlightTuning.DRIVE_ACCELERATION);
        // Preserve forward rollout on touchdown and shed excess speed through wheel braking.
        if(landedFromFlight&&!hover&&!takeoffRoll()&&driveSpeed>limit)
            driveSpeed=approach(driveSpeed,limit,brake?FlightTuning.ROLLOUT_BRAKE_DECELERATION:FlightTuning.ROLLOUT_DECELERATION);
        else{
            driveSpeed=MathHelper.clamp(driveSpeed,-limit,limit);
            landedFromFlight=false;
        }
        steering=(float)approach(steering,active?strafe:0,.18);
        // Hover can yaw in place; the route controller owns its own turns.
        // Both modes reverse steering while travelling backwards.
        float change=VehicleControls.yawChange(steering,driveSpeed,hover,autopilot.enabled(),hover?VehicleSteering.DEFAULT:taxiSteeringProfile(),onGround);
        float turned=collision.turn(world,this,posX,posY,posZ,rotationYaw,change),previousYaw=rotationYaw;
        if(hover||!structure.activeSkisOnly()||turned==rotationYaw||VehicleSkiTraction.onIce(this,posX,posY,posZ,turned))rotationYaw=turned;
        if(articulation.active())articulation.applyTurn();
        EnumFacing front=structure.facing;double angle=Math.toRadians(rotationYaw),c=Math.cos(angle),s=Math.sin(angle);
        motionX=(front.getFrontOffsetX()*c-front.getFrontOffsetZ()*s)*driveSpeed;
        motionZ=(front.getFrontOffsetX()*s+front.getFrontOffsetZ()*c)*driveSpeed;
        if(!hover&&rotationYaw!=previousYaw&&!articulation.active())addTaxiPivotShift(previousYaw);
        if(hover){
            int command=active&&!autopilot.enabled()&&world.getTotalWorldTime()-verticalAt<=10?vertical:0;
            advanceHoverHeight(command);
        }else if(this.cruise.orbit())motionY-=com.vandorlabs.orbit.OrbitGravity.downward(posY-com.vandorlabs.orbit.OrbitPlanet.mapping(world).entry);
        else motionY=Math.max(-.5,motionY-.04);
        if(hover && this.cruise.orbit() && !world.isRemote && OrbitCrossing.move(this,motionX,motionY,motionZ,rotationYaw,0,0))return;
        if(!(articulation.active()?articulation.loaded(posX,posY,posZ,motionX,motionY,motionZ,rotationYaw):collision.loaded(world,posX,posY,posZ,motionX,motionY,motionZ,rotationYaw))){motionX=motionY=motionZ=0;return;}
        double y=collision.clip(world,this,posX,posY,posZ,motionY,1,rotationYaw);
        onGround=motionY<0 && y!=motionY;
        double x=collision.clip(world,this,posX,posY+y,posZ,motionX,0,rotationYaw);
        double z=collision.clip(world,this,posX+x,posY+y,posZ,motionZ,2,rotationYaw);
        // A half-block step is allowed only while grounded and with headroom.
        if(onGround && (x!=motionX || z!=motionZ)) {
            double up=collision.clip(world,this,posX,posY,posZ,.5,1,rotationYaw);
            if(up>.001) {
                double sx=collision.clip(world,this,posX,posY+up,posZ,motionX,0,rotationYaw);
                double sz=collision.clip(world,this,posX+sx,posY+up,posZ,motionZ,2,rotationYaw);
                double down=collision.clip(world,this,posX+sx,posY+up,posZ+sz,-up-.04,1,rotationYaw);
                if(sx*sx+sz*sz>x*x+z*z && down> -up-.04) {x=sx;z=sz;y=up+down;}
            }
        }
        if(!hover&&structure.activeSkisOnly()&&(x!=0||z!=0)&&!VehicleSkiTraction.onIce(this,posX+x,posY+y,posZ+z,rotationYaw)){x=z=0;driveSpeed=0;}
        if(x!=motionX || z!=motionZ)driveSpeed=0;
        if(x!=motionX)motionX=0;if(z!=motionZ)motionZ=0;if(y!=motionY)motionY=0;
        setPosition(posX+x,posY+y,posZ+z);view.origin=new BlockPos(posX,posY,posZ);
        velocityChanged=true;fallDistance=0;
    }
    private void advanceHoverHeight(int command){
        double capacity=VehicleFlight.hoverCapacity(structure);
        double mass=flightReadout.mass>0?flightReadout.mass:hoverAdmissionMass;
        double load=capacity>0&&mass>0?Math.min(1,mass/capacity):1;
        double acceleration=FlightTuning.HOVER_VERTICAL_ACCELERATION_MIN+FlightTuning.HOVER_VERTICAL_ACCELERATION_RANGE*(1-load);
        if(cruise.orbit()){
            if(command!=0){
                motionY=approach(motionY,command*HOVER_VERTICAL_SPEED,acceleration);
                int stopTicks=(int)Math.ceil(Math.abs(motionY)/acceleration);
                hoverTarget=posY+motionY+Math.copySign(stopTicks*(Math.abs(motionY)-acceleration*(stopTicks-1)*.5),motionY);
            }else{
                double delta=hoverTarget-posY;
                int ticks=Math.max(1,(int)Math.ceil((Math.sqrt(1+8*Math.abs(delta)/acceleration)-1)*.5));
                double speed=Math.min(HOVER_VERTICAL_SPEED,Math.abs(delta)/ticks+acceleration*(ticks-1)*.5);
                motionY=approach(motionY,Math.copySign(speed,delta),acceleration);
            }
            return;
        }
        double top=world.getHeight()-structure.bounds.maxY;
        if(command!=0)hoverTarget=command>0?top:1;
        hoverTarget=MathHelper.clamp(hoverTarget,1,top);
        double delta=hoverTarget-posY;
        double distance=Math.abs(delta);
        // Solve the discrete stopping distance. A run of n ticks at speeds
        // v, v-a, ... covers n*v - a*n*(n-1)/2 blocks.
        int ticks=Math.max(1,(int)Math.ceil((Math.sqrt(1+8*distance/acceleration)-1)*.5));
        double targetSpeed=Math.min(HOVER_VERTICAL_SPEED,distance/ticks+acceleration*(ticks-1)*.5);
        motionY=approach(motionY,Math.copySign(targetSpeed,delta),acceleration);
        motionY=MathHelper.clamp(motionY,Math.min(0,1-posY),Math.max(0,top-posY));
        if(command!=0){
            // Latch the natural stopping point for key release or a lost input packet.
            int stopTicks=(int)Math.ceil(Math.abs(motionY)/acceleration);
            double travel=stopTicks*(Math.abs(motionY)-acceleration*(stopTicks-1)*.5);
            hoverTarget=MathHelper.clamp(posY+Math.copySign(travel,motionY),1,top);
        }
    }
    private static double approach(double current,double target,double amount){return current<target?Math.min(target,current+amount):Math.max(target,current-amount);}
}
