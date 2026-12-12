package com.vandorlabs.robot;

import com.vandorlabs.blocks.DisplayArmShape;
import com.vandorlabs.display.DisplayArmGeometry.Box;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.display.RobotArmPose;
import com.vandorlabs.display.RobotJoints;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.items.ConfigurationAccess;
import com.vandorlabs.world.LoadedTileIndex;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import com.vandorlabs.ui.RobotArmDialog;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.WorldServer;

public final class RobotArmTile extends TileEntity implements net.minecraft.util.ITickable {
    public static final LoadedTileIndex<RobotArmTile> INDEX=new LoadedTileIndex<>(RobotArmTile.class);
    private Vec target;
    private int joints=RobotArmPose.MIN_JOINTS,length=RobotArmPose.DEFAULT_LENGTH,style=RobotArmPose.FOUNDRY;
    private double[] manual;
    private final int[] payloadAngles=new int[3];

    private final RobotJoints types=new RobotJoints();
    private final RobotArmDrive drive=new RobotArmDrive();
    public int kind(int i){return types.type[i];}
    public int activation(){return drive.mode;}
    public boolean analog(){return drive.analog;}
    public boolean saved(int index){return drive.saved[index]!=null;}
    public ChannelList channels(){return drive.channels;}
    public void channels(ChannelList value){drive.channels=value;settingsChanged();}
    @Override public void update(){
        if(world!=null&&!world.isRemote&&drive.mode!=0)drive.tick(this);
    }

    double[] capture(){
        double[] frame=new double[RobotArmDialog.AXES+joints];
        System.arraycopy(pose().angles(),0,frame,0,joints+2);
        for(int i=0;i<3;i++)frame[RobotArmDialog.PAYLOAD_YAW+i]=payloadAngles[i];
        System.arraycopy(types.extra,0,frame,RobotArmDialog.AXES,joints);
        return frame;
    }
    void apply(double[] frame){
        manual=java.util.Arrays.copyOf(frame,joints+2);
        for(int i=0;i<3;i++)payloadAngles[i]=(int)Math.round(frame[RobotArmDialog.PAYLOAD_YAW+i]);
        System.arraycopy(frame,RobotArmDialog.AXES,types.extra,0,joints);
        rebuildPose();
    }
    private void rebuildPose(){
        pose();
        pose=new RobotArmPose(poseFace,target,joints,length,style,manual,types);
        target=pose.tip;shape=null;poseChanged();
    }
    boolean validExtra(int i,double value){
        return kind(i)==RobotJoints.ACTUATOR?value>=0&&value<=100:
                kind(i)==RobotJoints.BALL?Math.abs(value)<=90:value==0;
    }
    void select(int i,int kind){
        if(drive.mode!=0||kind(i)==kind)return;
        manual=pose().angles();
        types.select(i,kind);
        if(kind==RobotJoints.ACTUATOR)manual[i+2]=0;
        drive.reset();
        rebuildPose();settingsChanged();
    }
    boolean control(int action){
        if(action==RobotArmContainer.SAVE_START||action==RobotArmContainer.SAVE_END){
            if(drive.mode!=0)return false;
            drive.saved[action-RobotArmContainer.SAVE_START]=capture();
        }else if(action==RobotArmContainer.RECALL_START||action==RobotArmContainer.RECALL_END){
            int index=action-RobotArmContainer.RECALL_START;
            if(drive.mode!=0||!saved(index))return false;
            apply(drive.saved[index]);return true;
        }else if(action>=RobotArmContainer.ACTIVATION&&action<=RobotArmContainer.ACTIVATION+2){
            if(action!=RobotArmContainer.ACTIVATION&&!drive.ready())return false;
            drive.mode=action-RobotArmContainer.ACTIVATION;
            drive.stop();
        }else if(action==RobotArmContainer.DEPLOYMENT)drive.analog=!drive.analog;
        else return false;
        settingsChanged();return true;
    }

    public int angle(int axis){
        if(axis>=RobotArmDialog.AXES)return (int)Math.round(types.extra[axis-RobotArmDialog.AXES]);
        return axis>=RobotArmDialog.PAYLOAD_YAW?payloadAngles[axis-RobotArmDialog.PAYLOAD_YAW]:(int)Math.round(pose().angle(axis));
    }
    public void setAngle(int axis,int degrees){
        if(drive.mode!=0)return;
        if(axis>=RobotArmDialog.AXES){
            int i=axis-RobotArmDialog.AXES;
            if(i>=joints||kind(i)==RobotJoints.CIRCULAR||!validExtra(i,degrees))return;
            types.extra[i]=degrees;
            manual=pose().angles();
            rebuildPose();return;
        }
        if(axis>=2&&axis<joints+2&&kind(axis-2)==RobotJoints.ACTUATOR)return;
        if(!RobotArmDialog.validAxis(axis,joints)||degrees< -180||degrees>180||angle(axis)==degrees)return;
        if(axis>=RobotArmDialog.PAYLOAD_YAW){
            payloadAngles[axis-RobotArmDialog.PAYLOAD_YAW]=degrees;
        }else{
            RobotArmPose current=pose();
            manual=current.angles();
            manual[axis]=degrees;
            pose=new RobotArmPose(poseFace,current.tip,joints,length,style,manual,types);
            target=pose.tip;
        }
        shape=null;poseChanged();
    }
    public int joints(){return joints;}
    public int length(){return length;}
    public int style(){return style;}

    void configure(int nextJoints,int nextLength,int nextStyle){
        if(joints==nextJoints&&length==nextLength&&style==nextStyle)return;
        Vec previous=pose().tip;
        boolean resized=nextJoints!=joints;
        if(resized){
            drive.reset();
            for(int i=nextJoints;i<types.type.length;i++)types.select(i,RobotJoints.CIRCULAR);
            manual=null;
        }
        joints=nextJoints;length=nextLength;style=nextStyle;
        if(resized&&types.custom(joints)){
            RobotArmPose seed=new RobotArmPose(poseFace,previous,joints,length,style);
            manual=types.fit(seed,seed.wrist,length);
        }
        pose=new RobotArmPose(poseFace,previous,joints,length,style,manual,types);
        target=pose.tip;shape=null;poseChanged();
        if(resized)settingsChanged();
    }
    private RobotArmPose pose;
    private DisplayArmShape shape;
    private int poseFace=-1;
    private ItemStack payload=ItemStack.EMPTY;

    public RobotArmPose pose(){
        IBlockState state=world.getBlockState(pos);
        int face=state.getBlock() instanceof RobotArmBlock?state.getValue(RobotArmBlock.FACE).getIndex():1;
        if(pose==null||poseFace!=face){
            poseFace=face;
            pose=new RobotArmPose(face,target==null?RobotArmPose.home(face):target,joints,length,style,manual,types);
            shape=null;
        }
        return pose;
    }

    public DisplayArmShape shape(){
        RobotArmPose arm=pose();
        if(shape==null){
            if(payload.isEmpty())shape=new DisplayArmShape(arm.boxes,arm.bounds);
            else{
                List<Box> parts=new ArrayList<>(arm.boxes);
                Box held=new Box(RobotArmPose.STEEL,arm.attachment,payloadAxis(RobotArmPose.X),payloadAxis(RobotArmPose.Y),payloadAxis(RobotArmPose.Z),4,4,4);
                parts.add(held);
                shape=new DisplayArmShape(parts,arm.bounds.union(held.bounds()));
            }
        }
        return shape;
    }

    private Vec payloadAxis(Vec axis){
        return RobotArmPose.payloadAxis(axis,payloadAngles[0],payloadAngles[1],payloadAngles[2]);
    }

    public void move(Vec goal){
        if(drive.mode!=0)return;
        if(!Double.isFinite(goal.x)||!Double.isFinite(goal.y)||!Double.isFinite(goal.z))return;
        // Quantizing only the input avoids useless saves and packets from idle hand movement.
        Vec next=new Vec(Math.rint(goal.x*4)/4,Math.rint(goal.y*4)/4,Math.rint(goal.z*4)/4);
        if(target!=null&&next.subtract(target).length()<1e-8)return;
        RobotArmPose before=pose();
        if(types.custom(joints)){
            Vec wrist=new RobotArmPose(poseFace,next,joints,length,style).wrist;
            double[] old=types.extra.clone();
            double[] fitted=types.fit(before,wrist,length);
            RobotArmPose candidate=new RobotArmPose(poseFace,next,joints,length,style,fitted,types);
            if(before.tip.subtract(candidate.tip).length()<.01){
                System.arraycopy(old,0,types.extra,0,old.length);return;
            }
            manual=fitted;pose=candidate;target=pose.tip;shape=null;poseChanged();return;
        }
        RobotArmPose after=manual==null?new RobotArmPose(poseFace,next,joints,length,style):before.dragged(poseFace,next,joints,length,style);
        if(before.tip.subtract(after.tip).length()<.01)return;
        if(manual!=null)manual=after.angles();
        pose=after;target=after.tip;shape=null;poseChanged();
    }

    public ItemStack payload(){return payload;}

    public boolean interact(EntityPlayer player,EnumHand hand){
        if(!ConfigurationAccess.canEditDialog(player,world,pos))return false;
        ItemStack held=player.getHeldItem(hand);
        if(payload.isEmpty()&&held.isEmpty())return false;
        if(world.isRemote)return true;
        if(payload.isEmpty()){
            payload=held.copy();
            payload.setCount(1);
            if(!player.capabilities.isCreativeMode)held.shrink(1);
        }else if(held.isEmpty()){
            player.setHeldItem(hand,detach());
        }else return true;
        shape=null;changed();return true;
    }

    ItemStack detach(){ItemStack previous=payload;payload=ItemStack.EMPTY;shape=null;return previous;}
    private void changed(){
        markDirty();IBlockState state=world.getBlockState(pos);world.notifyBlockUpdate(pos,state,state,2);
    }
    private void settingsChanged(){sendPose(true);}
    private void poseChanged(){sendPose(false);}
    private void sendPose(boolean settings){
        markDirty();
        if(world instanceof WorldServer){
            PlayerChunkMapEntry watchers=((WorldServer)world).getPlayerChunkMap().getEntry(pos.getX()>>4,pos.getZ()>>4);
            if(watchers!=null&&watchers.isSentToPlayers())watchers.sendPacket(posePacket(settings));
        }
    }

    private void writePose(NBTTagCompound tag){
        tag.setByte("Elbows",(byte)joints);tag.setByte("QuarterBlocks",(byte)length);tag.setByte("Style",(byte)style);
        if(target!=null){tag.setDouble("TipX",target.x);tag.setDouble("TipY",target.y);tag.setDouble("TipZ",target.z);}
        if(manual!=null){
            NBTTagList angles=new NBTTagList();
            for(double degrees:manual)angles.appendTag(new NBTTagDouble(degrees));
            tag.setTag("JointAngles",angles);
        }
        if(types.custom(joints)){
            tag.setIntArray("RobotTypes",types.type.clone());
            NBTTagList values=new NBTTagList();
            for(double value:types.extra)values.appendTag(new NBTTagDouble(value));
            tag.setTag("RobotExtra",values);
        }else{tag.removeTag("RobotTypes");tag.removeTag("RobotExtra");}
        tag.setIntArray("PayloadAngles",payloadAngles.clone());
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);
        writePose(tag);
        drive.write(tag);
        if(!payload.isEmpty())tag.setTag("Payload",payload.writeToNBT(new NBTTagCompound()));
        return tag;
    }
    private void readPose(NBTTagCompound tag){
        joints=net.minecraft.util.math.MathHelper.clamp(tag.getInteger("Elbows"),RobotArmPose.MIN_JOINTS,RobotArmPose.MAX_JOINTS);
        length=tag.hasKey("QuarterBlocks",99)?net.minecraft.util.math.MathHelper.clamp(tag.getInteger("QuarterBlocks"),RobotArmPose.MIN_LENGTH,RobotArmPose.MAX_LENGTH):RobotArmPose.DEFAULT_LENGTH;
        style=net.minecraft.util.math.MathHelper.clamp(tag.getByte("Style"),RobotArmPose.FOUNDRY,RobotArmPose.CYBER);
        manual=null;
        NBTTagList angles=tag.getTagList("JointAngles",6);
        if(angles.tagCount()==joints+2){
            manual=new double[angles.tagCount()];
            for(int i=0;i<manual.length;i++){
                double degrees=angles.getDoubleAt(i);
                if(!Double.isFinite(degrees)||Math.abs(degrees)>180){manual=null;break;}
                manual[i]=degrees;
            }
        }
        int[] kinds=tag.getIntArray("RobotTypes");
        NBTTagList values=tag.getTagList("RobotExtra",6);
        for(int i=0;i<types.type.length;i++){
            int kind=manual!=null&&i<joints&&i<kinds.length?kinds[i]:0;
            types.select(i,kind>=0&&kind<RobotJoints.COUNT?kind:0);
            if(i<values.tagCount()&&validExtra(i,values.getDoubleAt(i)))types.extra[i]=values.getDoubleAt(i);
            if(kind(i)==RobotJoints.ACTUATOR)manual[i+2]=0;
        }
        int[] stored=tag.getIntArray("PayloadAngles");
        for(int i=0;i<3;i++)payloadAngles[i]=stored.length==3?net.minecraft.util.math.MathHelper.clamp(stored[i],-180,180):0;
        double x=tag.getDouble("TipX"),y=tag.getDouble("TipY"),z=tag.getDouble("TipZ");
        target=tag.hasKey("TipX",99)&&tag.hasKey("TipY",99)&&tag.hasKey("TipZ",99)
                &&Math.abs(x)<96&&Math.abs(y)<96&&Math.abs(z)<96?new Vec(x,y,z):null;
        pose=null;shape=null;
    }
    @Override public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);
        readPose(tag);drive.read(tag,this);
        payload=tag.hasKey("Payload",10)?new ItemStack(tag.getCompoundTag("Payload")):ItemStack.EMPTY;
    }
    public SPacketUpdateTileEntity posePacket(){return posePacket(false);}
    private SPacketUpdateTileEntity posePacket(boolean settings){
        NBTTagCompound tag=new NBTTagCompound();
        tag.setBoolean("PoseOnly",true);
        writePose(tag);
        if(settings)drive.write(tag);
        return new SPacketUpdateTileEntity(pos,0,tag);
    }
    @Override public NBTTagCompound getUpdateTag(){return writeToNBT(new NBTTagCompound());}
    @Override public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    @Override public void onDataPacket(NetworkManager network,SPacketUpdateTileEntity packet){
        NBTTagCompound tag=packet.getNbtCompound();
        if(tag.getBoolean("PoseOnly")){readPose(tag);if(tag.hasKey("RobotActivation"))drive.read(tag,this);}
        else readFromNBT(tag);
    }
    @Override public AxisAlignedBB getRenderBoundingBox(){return shape().bounds.offset(pos).grow(.2);}
    @Override public void onLoad(){super.onLoad();INDEX.add(this);}
    @Override public void onChunkUnload(){INDEX.remove(this);super.onChunkUnload();}
    @Override public void invalidate(){INDEX.remove(this);super.invalidate();}
}
