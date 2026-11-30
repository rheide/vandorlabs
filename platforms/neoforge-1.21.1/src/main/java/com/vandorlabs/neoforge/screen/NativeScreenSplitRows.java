package com.vandorlabs.neoforge.screen;

import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.screen.ScreenControlLayout;
import com.vandorlabs.screen.ScreenFamily;

/** Controls retain their own bank when the half shows different artwork. */
public final class NativeScreenSplitRows {
    public static final int TOP=2, BOTTOM=3, SLOTS=4;
    private static final String[] KEYS={"RedstonePrimary","RedstoneSecondary","RedstoneSplitTop","RedstoneSplitBottom"};

    public static String key(int slot){return KEYS[slot];}
    public static boolean half(int slot){return slot==TOP||slot==BOTTOM;}
    public static int slot(int fragmentHalf){return fragmentHalf==1?TOP:BOTTOM;}
    public static boolean supports(ScreenFamily family,boolean armHalf){return !family.half(0)&&!armHalf;}
    public static int choice(FrameSettings frames,int slot){return slot==TOP?frames.splitTop:frames.splitBottom;}
    public static boolean hasRows(FrameSettings frames){
        return frames.split&&(frames.splitTop==FrameSettings.SPLIT_REDSTONE||frames.splitBottom==FrameSettings.SPLIT_REDSTONE);
    }
    public static boolean publishes(FrameSettings frames,boolean supports,int slot){
        if(!supports)return !half(slot);
        if(half(slot))return frames.split&&choice(frames,slot)==FrameSettings.SPLIT_REDSTONE;
        return slot!=0||!hasRows(frames);
    }
    public static ScreenControlLayout.Projection projection(ScreenControlLayout.Projection full,FrameSettings frames,int slot){
        return full.half(slot==TOP,hasRows(frames)&&frames.front>=0&&!frames.bare);
    }

    private NativeScreenSplitRows(){}
}
