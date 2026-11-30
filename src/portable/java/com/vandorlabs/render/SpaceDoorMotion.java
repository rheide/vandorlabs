package com.vandorlabs.render;

import com.vandorlabs.persistence.SpaceDoorData;

/** Dialog choices; the existing saved sliding/direction fields remain compatible. */
public enum SpaceDoorMotion {
    ROTATING("Rotating", false, 0),
    SIDEWAYS("Sliding Sideways", true, 0),
    UP("Sliding Up", true, 1),
    DOWN("Sliding Down", true, 2),
    X_SPLIT("Sliding X", true, SpaceDoorData.X_SPLIT),
    VERTICAL_SPLIT("Sliding Split", true, SpaceDoorData.VERTICAL_SPLIT),
    IRIS("Iris (Inset)", true, SpaceDoorData.IRIS),
    IRIS_FULL("Iris (Full)", true, SpaceDoorData.IRIS_FULL);

    public final String label;
    public final boolean sliding;
    public final int direction;
    SpaceDoorMotion(String label, boolean sliding, int direction) {
        this.label=label; this.sliding=sliding; this.direction=direction;
    }
    public SpaceDoorMotion next() { return values()[(ordinal()+1)%values().length]; }
    public static SpaceDoorMotion fromSettings(boolean sliding,int direction) {
        return !sliding?ROTATING:direction==1?UP:direction==2?DOWN:direction==SpaceDoorData.X_SPLIT?X_SPLIT:direction==SpaceDoorData.VERTICAL_SPLIT?VERTICAL_SPLIT:direction==SpaceDoorData.IRIS?IRIS:direction==SpaceDoorData.IRIS_FULL?IRIS_FULL:SIDEWAYS;
    }
}
