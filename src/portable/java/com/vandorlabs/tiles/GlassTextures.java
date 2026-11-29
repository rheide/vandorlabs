package com.vandorlabs.tiles;

/** Stable glass finish IDs: append new shades so existing saved selections retain their IDs. */
public final class GlassTextures {
    public static final int TINT_COUNT=4, OPAQUE=3;
    public static final String[] IDS={"clear","soft_cyan","soft_dark_grey","white","orange","magenta","light_blue","yellow","lime","pink","grey","light_grey","cyan","purple","blue","brown","green","red","black","gold"};
    public static final String[] LABELS={"Clear","Soft Cyan","Soft Dark Grey","White","Orange","Magenta","Light Blue","Yellow","Lime","Pink","Grey","Light Grey","Cyan","Purple","Blue","Brown","Green","Red","Black","Gold"};
    public static boolean valid(int id){return id>=0 && id<IDS.length;}
    public static int clamp(int id){return valid(id)?id:0;}
    // Names are requested for every glazing draw; build each one once.
    private static final String[] BASE=new String[IDS.length];
    private static final String[][] TINTED=new String[IDS.length][TINT_COUNT];
    static {
        for(int id=0;id<IDS.length;id++){
            BASE[id]="vandorlabs:blocks/programmable_glass/low/"+IDS[id];
            for(int tint=0;tint<TINT_COUNT;tint++)TINTED[id][tint]=BASE[id]+suffix(id,tint);
        }
    }
    private static String suffix(int id,int tint){return tint==OPAQUE?"_opaque":tint==2?"_strong":clamp(id)==0?"":tint==0?"_mild":"";}
    public static String texture(int id,int size){return BASE[clamp(id)];}
    public static String fullTexture(int id,int size){return texture(id,size).replace(":blocks/",":textures/blocks/")+".png";}
    public static boolean validTint(int tint){return tint>=0 && tint<TINT_COUNT;}
    public static int clampTint(int tint){return validTint(tint)?tint:1;}
    public static String tintLabel(int tint){return new String[]{"Mild","Normal","Strong","Opaque"}[clampTint(tint)];}
    public static String texture(int id,int size,int tint){return validTint(tint)?TINTED[clamp(id)][tint]:texture(id,size)+suffix(id,tint);}
    public static String fullTexture(int id,int size,int tint){return texture(id,size,tint).replace(":blocks/",":textures/blocks/")+".png";}
    private GlassTextures() { }
}
