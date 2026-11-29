package com.vandorlabs.tiles;

import net.minecraft.nbt.NBTTagCompound;

/** Independent frame finish selection; absent fields retain previous-release artwork. */
public final class FrameAppearance {
    /** Shared ownership lookup for settings, dialogs and authenticated packets. */
    public static FrameAppearance of(net.minecraft.tileentity.TileEntity tile){
        return tile instanceof TileEntityProgrammableGlass?((TileEntityProgrammableGlass)tile).frameAppearance
            :tile instanceof TileEntityAnimatedScreenSelector?((TileEntityAnimatedScreenSelector)tile).frameAppearance
            :tile instanceof TileEntitySpaceDoor?((TileEntitySpaceDoor)tile).frameAppearance:null;
    }
    public int front=-1, interior=-1, exterior=-2;
    public int artworkVersion;
    public boolean tile,displayFit,split,bare;
    public boolean hasFront(){return front>=0&&!bare;}
    public int splitTop=-1,splitBottom=-1;
    public static boolean usesMainFront(net.minecraft.block.Block block){return block instanceof com.vandorlabs.blocks.BlockProgrammableWall&&((com.vandorlabs.blocks.BlockProgrammableWall)block).isPortholeShape();}
    public static boolean valid(int choice){return choice==-1 || ScreenHousingTextures.validChoice(choice) && "Frame".equals(ScreenHousingTextures.category(choice));}
    public static boolean validSurface(int choice){return valid(choice)||ScreenHousingTextures.validChoice(choice)&&ScreenHousingTextures.generalTexture(choice);}
    public void write(NBTTagCompound tag){
        if(artworkVersion>0)tag.setInteger("DisplayArtworkVersion",artworkVersion);else tag.removeTag("DisplayArtworkVersion");
        if(artworkVersion>0)tag.setInteger("FrameFront",front);else optional(tag,"FrameFront",front);optional(tag,"FrameInterior",interior);if(exterior>=-1)tag.setInteger("FrameExterior",exterior);else tag.removeTag("FrameExterior");
        writeSplit(tag,"DisplaySplitTop",splitTop);writeSplit(tag,"DisplaySplitBottom",splitBottom);
        flag(tag,"FrameBare",bare);flag(tag,"FrameTile",tile);flag(tag,"DisplayFit",displayFit);flag(tag,"DisplaySplit",split);
    }
    private static void optional(NBTTagCompound tag,String key,int value){if(value<0)tag.removeTag(key);else tag.setInteger(key,value);}
    private static void flag(NBTTagCompound tag,String key,boolean value){if(value)tag.setBoolean(key,true);else tag.removeTag(key);}

    public void read(NBTTagCompound tag){bare=tag.getBoolean("FrameBare");artworkVersion=tag.getInteger("DisplayArtworkVersion")==1?1:0;front=com.vandorlabs.persistence.FrameSettings.choice(tag.hasKey("FrameFront",3),tag.getInteger("FrameFront"),-1,FrameAppearance::valid);interior=com.vandorlabs.persistence.FrameSettings.choice(tag.hasKey("FrameInterior",3),tag.getInteger("FrameInterior"),-1,FrameAppearance::validSurface);exterior=com.vandorlabs.persistence.FrameSettings.choice(tag.hasKey("FrameExterior",3),tag.getInteger("FrameExterior"),-2,FrameAppearance::validSurface);tile=tag.getBoolean("FrameTile");displayFit=tag.getBoolean("DisplayFit");split=tag.getBoolean("DisplaySplit");splitTop=com.vandorlabs.persistence.FrameSettings.choice(tag.hasKey("DisplaySplitTop",3),tag.getInteger("DisplaySplitTop"),-1,FrameAppearance::validSplit);splitBottom=com.vandorlabs.persistence.FrameSettings.choice(tag.hasKey("DisplaySplitBottom",3),tag.getInteger("DisplaySplitBottom"),-1,FrameAppearance::validSplit);}
    private static void writeSplit(NBTTagCompound tag,String key,int choice){if(choice==-1)tag.removeTag(key);else tag.setInteger(key,choice);}
    public static boolean validSplit(int choice){return choice==-1||interactiveSplit(choice)||ScreenHousingTextures.validChoice(choice);}
    public static boolean redstoneSplit(int choice){return choice==TileEntityAnimatedScreenSelector.REDSTONE_SURFACE;}
    public static boolean interactiveSplit(int choice){return redstoneSplit(choice)||vehicleSplit(choice);}
    public static boolean vehicleSplit(int choice){return com.vandorlabs.screen.VehicleInstrument.includes(choice);}
    public static boolean statusSplit(int choice){return com.vandorlabs.screen.VehicleInstrument.interactive(choice);}
    public static boolean displayBlock(net.minecraft.block.Block block){
        return block.getClass()==com.vandorlabs.blocks.BlockAnimatedScreenSelector.class
            ||block instanceof com.vandorlabs.blocks.BlockProgrammableFullInput
            ||block instanceof com.vandorlabs.blocks.BlockProgrammableConsole
            ||block instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalScreen;
    }
    /** The unpaired engineering image also contains a border; renderer samples its body only. */
    public static boolean initializeDisplay(net.minecraft.block.Block block,NBTTagCompound tag){
        if(!displayBlock(block))return false;
        if(tag.getInteger("DisplayArtworkVersion")>=1){if(tag.getInteger("DisplayArtworkVersion")==1&&!tag.hasKey("FrameFront",3)){tag.setInteger("FrameFront",-1);return true;}return false;}
        tag.setInteger("DisplayArtworkVersion",1);
        boolean overridden=tag.hasKey("PrimarySurfaceTexture",3)&&tag.getInteger("PrimarySurfaceTexture")!=-1;
        if(!overridden&&"engineering_screen".equals(tag.getString("selectedScreen"))&&!tag.hasKey("FrameFront",3)){
            int frame=ScreenHousingTextures.screenIndex("frames/frames-screen-full/frame_bolted_1254");
            if(frame<=0)throw new IllegalStateException("Missing default engineering frame");tag.setInteger("FrameFront",frame);tag.setBoolean("framed",false);
        }
        if(!tag.hasKey("FrameFront",3))tag.setInteger("FrameFront",-1);
        return true;
    }
    public static String bare(String id){
        return com.vandorlabs.screen.ScreenArtworkMigration.bare(id);
    }
    public static boolean framed(String id){return com.vandorlabs.screen.ScreenArtworkMigration.framed(id);}
    public static String bareInput(String id){String next=bare(id);return TileEntityAnimatedScreenSelector.isValidInputPanel(next)?next:id;}
    public static int bareChoice(int choice){if(choice<0||choice>=ScreenHousingTextures.BUILTIN_COUNT)return choice;com.google.gson.JsonObject e=ScreenHousingTextures.entry(choice);if(e==null)return choice;String source=e.get("source").getAsString();String next=bare(source);if(next.equals(source))return choice;int result=ScreenHousingTextures.screenIndex(next);return result==0?choice:result;}
    private static boolean framedChoice(int choice){if(choice<0||choice>=ScreenHousingTextures.BUILTIN_COUNT)return false;com.google.gson.JsonObject e=ScreenHousingTextures.entry(choice);return e!=null&&framed(e.get("source").getAsString());}
    /** Explicit artwork migration; the legacy framed flag alone also exists on plain blocks. */
    private static final com.vandorlabs.screen.ScreenArtworkMigration.Catalog SCREEN_MIGRATION=new com.vandorlabs.screen.ScreenArtworkMigration.Catalog(){
        public boolean legacyFramed(String screen){return com.vandorlabs.blocks.ModBlocks.DISPLAY_FRAMED_IDS.contains(screen);}
        public String pairedBare(String selected){for(com.vandorlabs.blocks.ModBlocks.ScreenOption option:com.vandorlabs.blocks.ModBlocks.SCREEN_OPTIONS)if(option.hasPair()&&option.framedId.equals(selected))return option.bareId;return null;}
        public boolean validInput(String input){return TileEntityAnimatedScreenSelector.isValidInputPanel(input);}
        public boolean framedChoice(int choice){return FrameAppearance.framedChoice(choice);}
        public int bareChoice(int choice){return FrameAppearance.bareChoice(choice);}
        public int defaultFrame(){return ScreenHousingTextures.screenIndex("frames/frames-screen-full/frame_bolted_1254");}
    };
    public static boolean needsLegacyScreen(NBTTagCompound tag){return com.vandorlabs.screen.ScreenArtworkMigration.needed(new com.vandorlabs.persistence.NbtPrimitiveData(tag),SCREEN_MIGRATION);}
    public static boolean migrateLegacyScreen(NBTTagCompound tag){return com.vandorlabs.screen.ScreenArtworkMigration.migrate(new com.vandorlabs.persistence.NbtPrimitiveData(tag),SCREEN_MIGRATION);}
    public void migrateLegacyFrame(){int choice=ScreenHousingTextures.screenIndex("frames/frames-screen-full/frame_bolted_1254");if(choice>0)front=choice;}
    public static double aspect(int choice){com.google.gson.JsonObject e=choice<0?null:ScreenHousingTextures.entry(choice);return e!=null&&e.has("frameAspect")?Math.max(1,e.get("frameAspect").getAsDouble()):1;}
    public static boolean border(int choice){com.google.gson.JsonObject e=choice<0?null:ScreenHousingTextures.entry(choice);return e==null||!e.has("frameBorder")||e.get("frameBorder").getAsBoolean();}
    /** Resolved frame-rail texture per choice, or NO_RAIL; requested for every frame draw. */
    private static volatile String[] RAILS=new String[0];
    private static final String NO_RAIL=new String("");
    private static String railTexture(int choice){
        String[] cache=RAILS;
        if(choice<cache.length&&cache[choice]!=null)return cache[choice]==NO_RAIL?null:cache[choice];
        com.google.gson.JsonObject e=ScreenHousingTextures.entry(choice);
        String rail=e!=null&&e.has("frameRail")&&border(choice)?"vandorlabs:blocks/"+e.get("frameRail").getAsString():null;
        synchronized(FrameAppearance.class){
            String[] grown=RAILS.length>choice?RAILS.clone():java.util.Arrays.copyOf(RAILS,Math.max(choice+1,RAILS.length*2));
            grown[choice]=rail==null?NO_RAIL:rail;RAILS=grown;
        }
        return rail;
    }
    public String rail(String fallback){if(front<0)return fallback;String rail=railTexture(front);return rail!=null?rail:front(fallback);}
    public String front(String fallback){return front<0?fallback:ScreenHousingTextures.texture(front);}
    public static String interiorTexture(int choice,String fallback){if(choice<0)return fallback;String rail=railTexture(choice);return rail!=null?rail:ScreenHousingTextures.texture(choice);}
    public String interior(String fallback){return interiorTexture(interior,fallback);}
    public int exteriorChoice(){return exterior==-2?interior:exterior;}
    public String exterior(String fallback){return interiorTexture(exteriorChoice(),fallback);}
    private static int light(int choice){if(choice<0)return 0;com.google.gson.JsonObject e=ScreenHousingTextures.entry(choice);return e!=null&&e.has("frameLight")?Math.max(0,Math.min(5,e.get("frameLight").getAsInt())):0;}
    public int light(){return light(true);}
    public int light(boolean includeFront){return Math.max(bare||!includeFront?0:light(front),Math.max(light(interior),light(exteriorChoice())));}
}
