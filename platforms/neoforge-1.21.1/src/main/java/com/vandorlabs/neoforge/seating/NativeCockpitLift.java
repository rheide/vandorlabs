package com.vandorlabs.neoforge.seating;

import com.vandorlabs.animation.CockpitTimeline;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** The server owns the original reversible, thirty-tick, 12-pixel lift timeline. */
public record NativeCockpitLift(boolean retracted, double from, long started, long revision) {
    public static final String KEY="CockpitScreenLift", SEAT_KEY="CockpitSeatSlide";
    public static final int DURATION=CockpitTimeline.DURATION;
    public static final double TRAVEL=CockpitTimeline.SCREEN_TRAVEL;
    static final NativeCockpitLift DEPLOYED=new NativeCockpitLift(false,0,0,0);

    public double at(double now){return CockpitTimeline.at(from,retracted,started,now);}

    public boolean moving(long now){return CockpitTimeline.moving(from,retracted,started,now);}

    public static double interpolate(double from,boolean goal,double fraction){
        return CockpitTimeline.interpolate(from,goal,fraction);
    }

    NativeCockpitLift toggle(long now){
        return new NativeCockpitLift(!retracted,at(now),now,revision==Long.MAX_VALUE?revision:revision+1);
    }

    static NativeCockpitLift read(CompoundTag root){return read(root,KEY);}

    static NativeCockpitLift read(CompoundTag root,String key){
        if(!root.contains(key))return DEPLOYED;
        if(!root.contains(key,Tag.TAG_COMPOUND))throw new IllegalArgumentException("Malformed Cockpit lift");
        var tag=root.getCompound(key);
        if(!tag.contains("Target",Tag.TAG_BYTE)||!tag.contains("From",Tag.TAG_DOUBLE)||!tag.contains("Started",Tag.TAG_LONG)
            ||tag.contains("Revision")&&!tag.contains("Revision",Tag.TAG_LONG))throw new IllegalArgumentException("Malformed Cockpit lift fields");
        double from=tag.getDouble("From");
        long started=tag.getLong("Started"),revision=tag.getLong("Revision");
        if(!Double.isFinite(from)||from<0||from>1||started<0||revision<0)throw new IllegalArgumentException("Invalid Cockpit lift timeline");
        return new NativeCockpitLift(tag.getBoolean("Target"),from,started,revision);
    }

    void write(CompoundTag root){write(root,KEY);}

    void write(CompoundTag root,String key){
        var tag=root.getCompound(key).copy();
        tag.putBoolean("Target",retracted);
        tag.putDouble("From",from);
        tag.putLong("Started",started);
        tag.putLong("Revision",revision);
        root.put(key,tag);
    }
}
