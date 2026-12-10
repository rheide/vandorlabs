package com.vandorlabs.vehicle;

import com.vandorlabs.VandorLabs;
import com.vandorlabs.network.PacketHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import java.util.UUID;

/** Bounded fragments are sent only for previews and newly tracked vehicles. */
public final class VehicleNetwork {
    public static final int REQUEST=0, INPUT=1, CONFIRM=2, SNAPSHOT=3, PREVIEW=4, ERROR=5, STATE=6, DOORS=7, INTERACT=8, TAXI=9, SETTINGS=10, HEIGHT=11, INSPECTION=12, CANOPIES=13, TILE=14, FLIGHT=15, MODE_SELECT=16, DESIGN=17, SAFE_PARK=18, TELEPORT_DISMOUNT=19;
    public static final int FRAGMENT=28000;
    static final int COUPLER_SCOPE_MAGIC=0x43415331,COUPLER_SCOPE_VERSION=1,COUPLER_SCOPE_BYTES=21;
    private static final int FLIGHT_STATE_MAGIC=0x4d574633, FLIGHT_STATE_BYTES=37;
    private static final int FLIGHT_BANK_MAGIC=0x4d57424b, FLIGHT_VIEW_MAGIC=0x4d575659, CRUISE_HANDOFF_MAGIC=0x4352484F;
    static final int SNAPSHOT_SCOPE_MAGIC=0x43535331,SNAPSHOT_SCOPE_BYTES=45;
    public static final class Packet implements IMessage {
        public int type,entity,sequence,total,offset;
        public UUID token=new UUID(0,0);
        public byte forward,strafe;
        public boolean flag,valid=true;
        public BlockPos origin=BlockPos.ORIGIN;
        public byte[] data=new byte[0];
        public String text="";
        public long serverTick;
        public long jointTopology;
        public short[] jointAngles=new short[0];
        public VehicleArmMotionFrame armMotion=VehicleArmMotionFrame.NONE;
        public VehicleBodyPoseFrame bodyPose=VehicleBodyPoseFrame.NONE;
        public UUID associationGeneration,associationOwner;
        public double x,y,z,dy,speed;public float yaw,steering;
        public int flightPhase;
        public float flightPitch,flightBank,flightViewYaw=Float.NaN;
        public boolean flightLanded,reindex;
        public VehicleFlightReadout flightReadout=VehicleFlightReadout.EMPTY;
        public Packet(){}
        public Packet(int type){this.type=type;}
        private static boolean zero(UUID value){return value.getMostSignificantBits()==0&&value.getLeastSignificantBits()==0;}
        public void toBytes(ByteBuf b){
            b.writeByte(type);b.writeInt(entity);b.writeLong(token.getMostSignificantBits());b.writeLong(token.getLeastSignificantBits());b.writeInt(sequence);
            if(type==STATE){b.writeBoolean(flag);writeState(b);return;}
            b.writeInt(total);b.writeInt(offset);b.writeByte(forward);b.writeByte(strafe);b.writeBoolean(flag);b.writeLong(origin.toLong());b.writeInt(data.length);b.writeBytes(data);ByteBufUtils.writeUTF8String(b,text);if((type==SNAPSHOT||type==PREVIEW)&&associationGeneration!=null){if(associationOwner==null||zero(associationOwner)||zero(associationGeneration)||type==SNAPSHOT&&!associationOwner.equals(token))throw new IllegalArgumentException("Invalid snapshot ownership scope");b.writeInt(SNAPSHOT_SCOPE_MAGIC);b.writeByte(COUPLER_SCOPE_VERSION);b.writeLong(serverTick);b.writeLong(associationOwner.getMostSignificantBits());b.writeLong(associationOwner.getLeastSignificantBits());b.writeLong(associationGeneration.getMostSignificantBits());b.writeLong(associationGeneration.getLeastSignificantBits());}
            if(scopedUpdate(type)&&associationGeneration!=null){if(zero(associationGeneration))throw new IllegalArgumentException("Empty update Coupler scope");b.writeInt(COUPLER_SCOPE_MAGIC);b.writeByte(COUPLER_SCOPE_VERSION);b.writeLong(associationGeneration.getMostSignificantBits());b.writeLong(associationGeneration.getLeastSignificantBits());}
        }
        private static boolean scopedUpdate(int type){return type==TILE||type==CANOPIES||type==DOORS;}
        private void writeState(ByteBuf b){b.writeLong(serverTick);b.writeDouble(x);b.writeDouble(y);b.writeDouble(z);b.writeDouble(dy);b.writeDouble(speed);b.writeFloat(yaw);b.writeFloat(steering);if(jointAngles.length>0){if((jointAngles.length&1)!=0||jointAngles.length>VehicleArticulation.MAX_JOINTS*2)throw new IllegalArgumentException("Joint packet length");b.writeInt(0x4A4F494E);b.writeLong(jointTopology);b.writeShort(jointAngles.length/2);for(short angle:jointAngles)b.writeShort(angle);}armMotion.write(b);bodyPose.write(b);writeFlightState(b);if(reindex)b.writeInt(CRUISE_HANDOFF_MAGIC);if(associationGeneration!=null){if(associationGeneration.getMostSignificantBits()==0&&associationGeneration.getLeastSignificantBits()==0)throw new IllegalArgumentException("Empty Coupler scope");b.writeInt(COUPLER_SCOPE_MAGIC);b.writeByte(COUPLER_SCOPE_VERSION);b.writeLong(associationGeneration.getMostSignificantBits());b.writeLong(associationGeneration.getLeastSignificantBits());}}
        private void writeFlightState(ByteBuf b){
            if(flightPhase==0&&flightReadout.drives==0&&flightReadout.thrusters==0)return;
            b.writeInt(FLIGHT_STATE_MAGIC);b.writeByte(flightPhase);b.writeFloat(flightPitch);b.writeBoolean(flightLanded);
            b.writeInt(flightReadout.drives);b.writeInt(flightReadout.fuel);b.writeInt(flightReadout.capacity);
            b.writeFloat((float)flightReadout.mass);b.writeFloat((float)flightReadout.effectiveMass);
            b.writeFloat((float)flightReadout.thrust);b.writeFloat((float)flightReadout.ratedThrust);b.writeBoolean(flightReadout.partialMass);
            b.writeShort(Math.min(Short.MAX_VALUE,flightReadout.thrusters));
            if(flightBank!=0){b.writeInt(FLIGHT_BANK_MAGIC);b.writeFloat(flightBank);}
            if(Float.isFinite(flightViewYaw)){b.writeInt(FLIGHT_VIEW_MAGIC);b.writeFloat(flightViewYaw);}
        }
        private boolean readFlightState(ByteBuf b){
            if(b.readableBytes()<FLIGHT_STATE_BYTES)return false;
            flightPhase=b.readUnsignedByte();flightPitch=b.readFloat();flightLanded=b.readBoolean();
            int drives=b.readInt(),fuel=b.readInt(),capacity=b.readInt();
            float mass=b.readFloat(),effective=b.readFloat(),thrust=b.readFloat(),rated=b.readFloat();boolean partial=b.readBoolean();int thrusters=b.readShort();
            // Older Maxwell tanks retain fuel above their current fill capacity.
            long savedFuelLimit=(long)drives*com.vandorlabs.drives.MaxwellEngine.maxSavedFuel();
            if(flightPhase>EntityGroundVehicle.GLIDING_FLIGHT||!com.vandorlabs.physics.AircraftAttitude.validPitch(flightPitch)||
                drives<0||fuel<0||capacity<0||fuel>savedFuelLimit||!Float.isFinite(mass)||mass<0||!Float.isFinite(effective)||effective<0||effective>mass||
                !Float.isFinite(thrust)||thrust<0||!Float.isFinite(rated)||rated<thrust||thrusters<0)return false;
            flightReadout=new VehicleFlightReadout(drives,fuel,capacity,mass,effective,thrust,rated,partial,thrusters);return true;
        }
        public void fromBytes(ByteBuf b){
            valid=false;flightPhase=0;flightPitch=flightBank=0;flightViewYaw=Float.NaN;flightLanded=reindex=false;flightReadout=VehicleFlightReadout.EMPTY;jointAngles=new short[0];jointTopology=0;armMotion=VehicleArmMotionFrame.NONE;bodyPose=VehicleBodyPoseFrame.NONE;associationGeneration=null;associationOwner=null;
            try{
                type=b.readUnsignedByte();entity=b.readInt();token=new UUID(b.readLong(),b.readLong());sequence=b.readInt();
                if(type==STATE){
                    flag=b.readBoolean();serverTick=b.readLong();x=b.readDouble();y=b.readDouble();z=b.readDouble();dy=b.readDouble();speed=b.readDouble();yaw=b.readFloat();steering=b.readFloat();
                    boolean joints=false,arms=false,bodies=false,scope=false,flight=false,bank=false;
                    while(b.isReadable()){
                        if(b.readableBytes()<4)return;int marker=b.readInt();
                        if(marker==0x4A4F494E&&!joints&&!arms&&!bodies&&!scope){if(b.readableBytes()<10)return;joints=true;jointTopology=b.readLong();int count=b.readUnsignedShort();if(count>VehicleArticulation.MAX_JOINTS||b.readableBytes()<count*4)return;jointAngles=new short[count*2];for(int i=0;i<jointAngles.length;i++){short angle=b.readShort();if(Math.abs((int)angle)>7500)return;jointAngles[i]=angle;}}
                        else if(marker==VehicleArmMotionFrame.MAGIC&&!arms&&!bodies&&!scope){arms=true;armMotion=VehicleArmMotionFrame.read(b);}
                        else if(marker==VehicleBodyPoseFrame.MAGIC&&!bodies&&!scope){bodies=true;bodyPose=VehicleBodyPoseFrame.read(b);}
                        else if(marker==FLIGHT_STATE_MAGIC&&!flight&&!scope){if(!readFlightState(b))return;flight=true;}
                        else if(marker==FLIGHT_BANK_MAGIC&&flight&&!bank&&!scope){if(b.readableBytes()<4)return;flightBank=b.readFloat();if(flightPhase==0||!com.vandorlabs.physics.AircraftAttitude.validBank(flightBank))return;bank=true;}
                        else if(marker==FLIGHT_VIEW_MAGIC&&flight&&Float.isNaN(flightViewYaw)&&!scope){
                            if(b.readableBytes()<4)return;
                            flightViewYaw=b.readFloat();
                            if(flightPhase<2||!com.vandorlabs.physics.AircraftAttitude.validBank(flightViewYaw))return;
                        }
                        else if(marker==CRUISE_HANDOFF_MAGIC&&!reindex&&!scope)reindex=true;
                        else if(marker==COUPLER_SCOPE_MAGIC&&!scope){if(b.readableBytes()!=17||b.readUnsignedByte()!=COUPLER_SCOPE_VERSION)return;scope=true;long most=b.readLong(),least=b.readLong();if(most==0&&least==0)return;associationGeneration=new UUID(most,least);}
                        else return;
                    }
                    valid=!b.isReadable()&&Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)&&Double.isFinite(dy)&&Double.isFinite(speed)&&Float.isFinite(yaw)&&Float.isFinite(steering);return;
                }
                total=b.readInt();offset=b.readInt();forward=b.readByte();strafe=b.readByte();flag=b.readBoolean();origin=BlockPos.fromLong(b.readLong());
                int n=b.readInt();if(n<0||n>FRAGMENT||n>b.readableBytes())return;
                data=new byte[n];b.readBytes(data);text=ByteBufUtils.readUTF8String(b);
                if(b.isReadable()){
                    if(scopedUpdate(type)){
                        if(b.readableBytes()!=COUPLER_SCOPE_BYTES||b.readInt()!=COUPLER_SCOPE_MAGIC||b.readUnsignedByte()!=COUPLER_SCOPE_VERSION)return;
                        associationGeneration=new UUID(b.readLong(),b.readLong());if(zero(associationGeneration))return;
                    }else{
                        if((type!=SNAPSHOT&&type!=PREVIEW)||b.readableBytes()!=SNAPSHOT_SCOPE_BYTES||b.readInt()!=SNAPSHOT_SCOPE_MAGIC||b.readUnsignedByte()!=COUPLER_SCOPE_VERSION)return;
                        serverTick=b.readLong();associationOwner=new UUID(b.readLong(),b.readLong());associationGeneration=new UUID(b.readLong(),b.readLong());
                        if(zero(associationOwner)||zero(associationGeneration)||type==SNAPSHOT&&!associationOwner.equals(token))return;
                    }
                }
                valid=!b.isReadable()&&text.length()<=com.vandorlabs.redstone.ChannelList.MAX_TEXT_LENGTH&&type<=TELEPORT_DISMOUNT;
            }catch(Exception malformed){valid=false;}
        }
    }
    public static final class Server implements IMessageHandler<Packet,IMessage> {
        public IMessage onMessage(Packet message,MessageContext ctx) {
            if(!message.valid || message.data.length!=0 || message.type>CONFIRM && message.type!=INTERACT && message.type!=TAXI && message.type!=SETTINGS && message.type!=HEIGHT && message.type!=FLIGHT && message.type!=MODE_SELECT && message.type!=DESIGN && message.type!=SAFE_PARK)return null;
            EntityPlayerMP player=ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(message.type==SAFE_PARK){VehicleService.safePark(player,message);return;}
                if(message.type==DESIGN){VehicleService.designSettings(player,message);return;}
                if(message.type==MODE_SELECT){VehicleService.selectMode(player,message);return;}
                if(message.type==HEIGHT){VehicleService.configureHeight(player,message);return;}
                if(message.type==SETTINGS){VehicleService.configureChannels(player,message);return;}
                if(message.type==TAXI){VehicleService.configureTaxi(player,message);return;}
                if(message.type==INTERACT){VehicleInteraction.receive(player,message);return;}
                if(message.type==CONFIRM){VehicleService.confirm(player,message.token);return;}
                Entity raw=player.world.getEntityByID(message.entity);
                if(!(raw instanceof EntityGroundVehicle) || !raw.getUniqueID().equals(message.token))return;
                EntityGroundVehicle vehicle=(EntityGroundVehicle)raw;
                if(message.type==FLIGHT){if(message.sequence==2){vehicle.toggleCabin(player);return;}if(message.sequence==1){vehicle.exitFlight(player);return;}if(message.strafe==0||message.strafe==1)vehicle.flightInput(player,message.forward,message.flag,message.strafe==1);return;}
                if(message.type==REQUEST&&message.flag)CruiseTracking.ready(player);
                if(message.type==INPUT){if(!VehicleNetworkLab.input(player,message,vehicle))vehicle.input(player,message.sequence,message.forward,message.strafe,message.flag);}
                else if(player.getDistanceSq(vehicle)<256*256 && vehicle.structure!=null && VehicleService.allowSnapshot(player,vehicle)){
                    send(player,vehicle.structure,vehicle.getEntityId(),vehicle.getUniqueID(),new BlockPos(vehicle),false,false);
                    PacketHandler.INSTANCE.sendTo(statePacket(vehicle,false),player);
                }
            });return null;
        }
    }
    public static final class Client implements IMessageHandler<Packet,IMessage> {
        public IMessage onMessage(Packet packet,MessageContext ctx){if(packet.valid)VandorLabs.proxy.vehiclePacket(packet);return null;}
    }
    static void releaseTeleportedRider(EntityPlayerMP rider,EntityGroundVehicle craft) {
        Packet packet=new Packet(TELEPORT_DISMOUNT);
        packet.token=craft.getUniqueID();
        PacketHandler.INSTANCE.sendTo(packet,rider);
    }
    public static void state(EntityGroundVehicle e) {state(e,false);}
    static void state(EntityGroundVehicle e,boolean reindex) {
        Packet p=statePacket(e,reindex);
        if(!VehicleNetworkLab.state(p,e))com.vandorlabs.network.TrackingPackets.send(p,e);
    }
    private static Packet statePacket(EntityGroundVehicle e,boolean reindex){
        Packet p=new Packet(STATE);p.reindex=reindex;p.entity=e.getEntityId();p.token=e.getUniqueID();p.sequence=e.acknowledgedInput();
        p.flightPhase=e.flightPhase();p.flightPitch=e.flightPitch();p.flightBank=e.flightBank();p.flightViewYaw=e.flightViewYaw();p.flightLanded=e.flightLandedState();p.flightReadout=e.flightReadout();
        p.flag=e.hover;p.serverTick=e.world.getTotalWorldTime();p.x=e.posX;p.y=e.posY;p.z=e.posZ;p.dy=e.motionY;p.speed=e.networkDriveSpeed();p.yaw=e.rotationYaw;p.steering=e.steering;
        if(e.articulation.active()){p.jointTopology=e.articulation.topologyId();p.jointAngles=e.articulation.network();}
        p.armMotion=e.articulation.armMotion();p.bodyPose=e.currentGeneralPose();p.associationGeneration=e.couplerAssociationGeneration();
        return p;
    }
    public static void request(EntityGroundVehicle entity){Packet p=new Packet(REQUEST);p.entity=entity.getEntityId();p.token=entity.getUniqueID();p.flag=CruiseTracking.clientReady();PacketHandler.INSTANCE.sendToServer(p);}
    public static void send(EntityPlayerMP player,VehicleStructure snapshot,int entity,UUID token,BlockPos origin,boolean preview,boolean parking) {
        send(player,snapshot,entity,token,origin,preview,parking,"");
    }
    public static void send(EntityPlayerMP player,VehicleStructure snapshot,int entity,UUID token,BlockPos origin,boolean preview,boolean parking,String status) {
        send(player,snapshot,entity,token,origin,preview,parking,status,false);
    }
    public static void send(EntityPlayerMP player,VehicleStructure snapshot,int entity,UUID token,BlockPos origin,boolean preview,boolean parking,String status,boolean controller) {
        try {
            Entity raw=entity<0?null:player.world.getEntityByID(entity);
            byte[] bytes=!preview && raw instanceof EntityGroundVehicle && ((EntityGroundVehicle)raw).structure==snapshot
                    ?((EntityGroundVehicle)raw).snapshotBytes():snapshot.encode();
            for(int offset=0;offset<bytes.length;offset+=FRAGMENT) {
                Packet p=new Packet(preview?PREVIEW:SNAPSHOT);p.entity=entity;p.token=token;p.origin=origin;p.flag=parking;p.total=bytes.length;p.offset=offset;
                p.text=status; p.sequence=status.isEmpty()?0:-1;p.forward=(byte)(controller?1:0);p.strafe=(byte)(raw instanceof EntityGroundVehicle?((EntityGroundVehicle)raw).vehicleMode():0);
                p.data=java.util.Arrays.copyOfRange(bytes,offset,Math.min(bytes.length,offset+FRAGMENT));
                if(raw instanceof EntityGroundVehicle){p.associationGeneration=((EntityGroundVehicle)raw).couplerAssociationGeneration();if(p.associationGeneration!=null){p.associationOwner=raw.getUniqueID();p.serverTick=raw.world.getTotalWorldTime();}}
                PacketHandler.INSTANCE.sendTo(p,player);
            }
        }catch(Exception e){error(player,"Cannot send craft: "+e.getMessage());}
    }
    public static void inspection(EntityPlayerMP player,BlockPos seat,String text) {
        Packet packet=new Packet(INSPECTION);packet.origin=seat;packet.text=text==null?"Inspection failed.":text.substring(0,Math.min(500,text.length()));PacketHandler.INSTANCE.sendTo(packet,player);
    }
    public static void controllerInspection(EntityPlayerMP player,BlockPos pos,String text){Packet packet=new Packet(INSPECTION);packet.entity=-1;packet.forward=1;packet.sequence=-1;packet.origin=pos;packet.text=text==null?"Inspection unavailable.":text.substring(0,Math.min(500,text.length()));PacketHandler.INSTANCE.sendTo(packet,player);}
    public static void controllerInspection(EntityPlayerMP player,BlockPos pos,String text,java.util.UUID token,net.minecraft.nbt.NBTTagCompound control){
        try{Packet packet=new Packet(INSPECTION);packet.entity=-1;packet.forward=1;packet.sequence=-1;packet.origin=pos;packet.token=token;packet.text=text==null?"Inspection unavailable.":text.substring(0,Math.min(500,text.length()));
            net.minecraft.nbt.NBTTagCompound data=new net.minecraft.nbt.NBTTagCompound();data.setUniqueId("PreviewToken",token);data.setTag("Seat",control.copy());java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();net.minecraft.nbt.CompressedStreamTools.writeCompressed(data,bytes);packet.data=bytes.toByteArray();PacketHandler.INSTANCE.sendTo(packet,player);
        }catch(java.io.IOException failure){error(player,"Cannot send Vehicle Controller settings.");}
    }
    public static void error(EntityPlayerMP player,String text){Packet p=new Packet(ERROR);p.text=text.length()>500?text.substring(0,500):text;PacketHandler.INSTANCE.sendTo(p,player);}
}
