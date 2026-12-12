package com.vandorlabs.robot;

import com.vandorlabs.gear.core.GearMotion;
import com.vandorlabs.ramp.RampLifecycle;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.LoadedRedstonePower;
import com.vandorlabs.redstone.RedstoneChannels;
import com.vandorlabs.ui.RobotArmDialog;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;

/** Two poses share the same chain, reach and gripper contents. Interpolate in joint space. */
final class RobotArmDrive {
    int mode;
    boolean analog;
    ChannelList channels=ChannelList.EMPTY;
    final double[][] saved=new double[2][];
    private double[] from,to;
    private double requested=-1;
    private int elapsed,duration;

    void stop(){requested=-1;from=to=null;}
    void reset(){stop();mode=0;saved[0]=saved[1]=null;}
    boolean ready(){return saved[0]!=null&&saved[1]!=null;}

    void tick(RobotArmTile tile){
        int level=LoadedRedstonePower.level(tile.getWorld(),tile.getPos());
        for(int i=0;i<channels.size()&&level<15;i++)
            level=Math.max(level,RedstoneChannels.level(tile.getWorld(),tile.getPos(),channels.get(i)));
        double goal=RampLifecycle.signalTarget(analog,false,mode==1,level,0);
        if(requested!=goal){
            from=tile.capture();
            to=new double[from.length];
            double fraction=0;
            for(int i=0;i<from.length;i++){
                double range=saved[1][i]-saved[0][i];
                to[i]=goal==0?saved[0][i]:goal==1?saved[1][i]:saved[0][i]+range*goal;
                double delta=Math.abs(to[i]-from[i]);
                if(delta>1e-7)fraction=Math.max(fraction,Math.abs(range)<1e-7?1:delta/Math.abs(range));
            }
            requested=goal;elapsed=0;
            duration=fraction==0?0:Math.max(8,(int)Math.ceil(24*Math.sqrt(Math.min(1,fraction))));
        }
        if(elapsed>=duration)return;
        double t=GearMotion.smoothstep(++elapsed/(double)duration);
        double[] frame=to.clone();
        if(elapsed<duration)for(int i=0;i<frame.length;i++)frame[i]=from[i]+(to[i]-from[i])*t;
        tile.apply(frame);
    }

    void write(NBTTagCompound tag){
        tag.setInteger("RobotActivation",mode);
        tag.setBoolean("RobotAnalog",analog);
        tag.setString("RobotChannels",channels.toString());
        for(int i=0;i<2;i++){
            String key=i==0?"RobotStart":"RobotEnd";
            if(saved[i]==null){tag.removeTag(key);continue;}
            NBTTagList list=new NBTTagList();
            for(double value:saved[i])list.appendTag(new NBTTagDouble(value));
            tag.setTag(key,list);
        }
    }

    void read(NBTTagCompound tag,RobotArmTile tile){
        reset();
        analog=tag.getBoolean("RobotAnalog");
        channels=ChannelList.parse(tag.getString("RobotChannels"));
        if(channels==null)channels=ChannelList.EMPTY;
        for(int i=0;i<2;i++){
            NBTTagList list=tag.getTagList(i==0?"RobotStart":"RobotEnd",6);
            if(list.tagCount()!=RobotArmDialog.AXES+tile.joints())continue;
            double[] values=new double[list.tagCount()];
            boolean valid=true;
            for(int n=0;n<values.length;n++){
                double value=values[n]=list.getDoubleAt(n);
                if(!Double.isFinite(value)||Math.abs(value)>180)valid=false;
                if(n>=RobotArmDialog.AXES&&!tile.validExtra(n-RobotArmDialog.AXES,value))valid=false;
            }
            if(valid)saved[i]=values;
        }
        int activation=tag.getInteger("RobotActivation");
        if(ready()&&(activation==1||activation==2))mode=activation;
    }
}
