package com.vandorlabs.drives;

/**
 * Cosmetic Maxwell Drive models. Classic stretches one body to the drive size; the others have an exact
 * asset per supported size, rendered at unit scale so inlets and mounting faces stay one block across.
 */
public final class MaxwellModels {
    public static final int CLASSIC=0,EXPOSED_BELL=1,ARMORED_BELL=2,COUNT=3;
    private static final String[] LABELS={"Classic","Exposed Bell","Armored Bell"};
    private static final String[] FOLDERS={null,"01_exposed_bell","03_armored_bell"};

    private MaxwellModels(){}

    public static int clamp(int model){return model<0||model>=COUNT?CLASSIC:model;}
    public static String label(int model){return LABELS[clamp(model)];}
    /** Asset folder for an exact-size model, or null for Classic. */
    public static String folder(int model){return FOLDERS[clamp(model)];}
    public static String size(int width){return width+"x"+width+"x"+MaxwellEngine.depth(width);}
    /** Body and light OBJ paths below the Maxwell model folder, for an exact-size model. */
    public static String body(int model,int width){return "maxwell_v2/"+folder(model)+"/"+size(width)+"/body_minecraft.obj";}
    public static String lights(int model,int width){return "maxwell_v2/"+folder(model)+"/"+size(width)+"/lights_minecraft.obj";}
}
