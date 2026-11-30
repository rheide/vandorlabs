package com.vandorlabs.neoforge.navigation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Saved artwork playback and activation settings shared by every cell of a table. */
public record NativeNavigationTableDisplay(boolean animated,int speed,boolean redstone) {
    public static final NativeNavigationTableDisplay DEFAULT=new NativeNavigationTableDisplay(true,1,false);
    public static final String ANIMATED="NavigationAnimated",SPEED="NavigationSpeed",REDSTONE="NavigationRedstone";

    public NativeNavigationTableDisplay {
        if(speed<0||speed>2)throw new IllegalArgumentException("Navigation Table playback speed");
    }

    public static NativeNavigationTableDisplay read(CompoundTag tag){
        int speed=DEFAULT.speed;
        if(tag.contains(SPEED)){
            if(!tag.contains(SPEED,Tag.TAG_INT))throw new IllegalArgumentException("Navigation Table speed type");
            speed=tag.getInt(SPEED);
        }
        return new NativeNavigationTableDisplay(flag(tag,ANIMATED,DEFAULT.animated),speed,
                flag(tag,REDSTONE,DEFAULT.redstone));
    }

    private static boolean flag(CompoundTag tag,String key,boolean fallback){
        if(!tag.contains(key))return fallback;
        if(!tag.contains(key,Tag.TAG_BYTE)||tag.getByte(key)<0||tag.getByte(key)>1)
            throw new IllegalArgumentException("Navigation Table flag "+key);
        return tag.getBoolean(key);
    }

    void write(CompoundTag tag){
        if(animated!=DEFAULT.animated)tag.putBoolean(ANIMATED,animated);
        if(speed!=DEFAULT.speed)tag.putInt(SPEED,speed);
        if(redstone!=DEFAULT.redstone)tag.putBoolean(REDSTONE,redstone);
    }
}
