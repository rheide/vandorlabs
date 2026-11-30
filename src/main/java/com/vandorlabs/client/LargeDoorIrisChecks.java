package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockLargeProgrammableDoor;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.tiles.TileEntityLargeProgrammableDoor;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.Future;

/**
 * An upright Large Door set to Iris: closed it blocks the opening; while opening its five blades turn and
 * retract; open, the 3 x 3 opening is clear apart from the frame. Captures closed, mid-opening and open views.
 */
final class LargeDoorIrisChecks {
    private static final BlockPos FLOOR=new BlockPos(40,100,140);
    private static final BlockPos RESTING=FLOOR.east(3).south(3).up();
    private static Future<?> pending;
    private static int stage,ticks,frame;
    private static BlockPos anchor,regular;
    private static BufferedImage closed,open;
    private static boolean sawClosing;
    private static double movingDifference;
    private static BufferedImage squareOpening;
    private static final String[] BLADE_SKINS={"hazard_shutter","pressure_seal","sensor_interlock","observation_window"};

    private LargeDoorIrisChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;ticks=0;}
        require(++ticks<600,"timeout stage="+stage+" "+DoorChunkBake.diagnostics()+" "+WallChunkBake.diagnostics());
        if(stage==0){
            mc.gameSettings.hideGUI=true;mc.gameSettings.fovSetting=70;mc.gameSettings.clouds=0;mc.gameSettings.pauseOnLostFocus=false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));stage=1;return false;
        }
        if(stage==1){
            if(ticks<60)return false;
            look(mc);if(ticks<70)return false;
            com.vandorlabs.tiles.TileEntityAnimatedScreenSelector wall=(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector)mc.world.getTileEntity(FLOOR.west(2).up());
            if(wall==null||wall.wallChunk==null||!wall.wallChunk.settled())return false;
            com.vandorlabs.tiles.TileEntitySpaceDoor resting=(com.vandorlabs.tiles.TileEntitySpaceDoor)mc.world.getTileEntity(RESTING);
            if(resting==null||resting.chunkState==null||!resting.chunkState.settled())return false;
            require(!resting.shouldRenderInPass(0),"uploaded resting door leaves opaque tile pass");
            require(!wall.shouldRenderInPass(0)&&!wall.shouldRenderInPass(1),"uploaded flat wall leaves both tile passes");
            require(((TileEntityLargeProgrammableDoor)mc.world.getTileEntity(anchor)).chunkState==null,"Iris retains animated blades");
            System.out.println("[vandorlabs] scene-baking PASS resting door and wall sections uploaded, both tile passes skipped, Iris stays animated");
            closed=shot(mc,output,"closed");
            pending=mc.getIntegratedServer().addScheduledTask(()->{WorldServer w=player(mc).getServerWorld();((BlockLargeProgrammableDoor)w.getBlockState(anchor).getBlock()).toggleDoor(w,anchor,true);
                for(BlockPos leaf:new BlockPos[]{regular,regular.east()}){
                    net.minecraft.block.state.IBlockState state=w.getBlockState(leaf).getActualState(w,leaf);
                    System.out.println("[vandorlabs] large-door-iris regular leaf "+leaf+" paired="+state.getValue(com.vandorlabs.blocks.BlockConnectingDetailedDoor.PAIRED)+" hinge="+state.getValue(com.vandorlabs.blocks.BlockVandorDoor.HINGE));
                    ((com.vandorlabs.blocks.BlockVandorDoor)state.getBlock()).toggleDoor(w,leaf,true);
                }});
            stage=2;return false;
        }
        if(stage==2){
            look(mc);
            // Several frames while the blades move.
            // Tick catch-up can run several checks between rendered frames under shaders.
            // Keep sampling until a frame actually shows the door partway through opening.
            if(ticks<=45 && frame<3){
                BufferedImage moving=ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
                double delta=difference(closed,moving);
                if(delta>3 && delta>movingDifference+1){
                    ImageIO.write(moving,"png",new File(output,"large_door_iris-opening-"+(++frame)+".png"));
                    movingDifference=delta;
                }
            }
            if(ticks<60)return false;
            open=shot(mc,output,"open");
            double opened=difference(closed,open);
            System.out.println(String.format(Locale.ROOT,"[vandorlabs] large-door-iris measured moving=%.2f open=%.2f",movingDifference,opened));
            require(movingDifference>3,"the blades move while opening: "+movingDifference);
            require(opened>8,"the open iris reveals the background: "+opened);
            pending=mc.getIntegratedServer().addScheduledTask(()->collision(mc));
            stage=3;return false;
        }
        if(stage==3){
            if(ticks<20){
                if(!sawClosing){
                    BufferedImage pose=ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
                    if(difference(open,pose)>4&&difference(closed,pose)>4){
                        ImageIO.write(pose,"png",new File(output,"large_door_iris-closing.png"));
                        sawClosing=true;
                    }
                }
                return false;
            }
            require(sawClosing,"closing renders intermediate blade poses");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer w=player(mc).getServerWorld();
                require(!w.getCollisionBoxes(null,centreProbe()).isEmpty(),"closed leaves block the centre");
            });
            stage=4;return false;
        }
        if(stage==4){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP pilot=player(mc);WorldServer world=pilot.getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor tile=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                tile.configure(2,1,true,0,true,true,false,0,false);
                ((com.vandorlabs.blocks.BlockVandorDoor)world.getBlockState(RESTING).getBlock()).toggleDoor(world,RESTING,true);
                pilot.connection.setPlayerLocation(RESTING.getX()+.5,RESTING.getY()+1-pilot.getEyeHeight(),RESTING.getZ()-2.3,0,0);
            });
            stage=5;return false;
        }
        if(stage==5){
            look(mc);if(ticks<40)return false;
            squareOpening=shot(mc,output,"square-frame");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor tile=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                player(mc).openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_SPACE_DOOR,
                        world,RESTING.getX(),RESTING.getY(),RESTING.getZ());
            });
            stage=6;return false;
        }
        if(stage==6){
            if(!(mc.currentScreen instanceof GuiSpaceDoor))return false;
            GuiSpaceDoor gui=(GuiSpaceDoor)mc.currentScreen;
            ScreenModeTransitionRuntimeChecks.button(gui,191);
            ScreenModeTransitionRuntimeChecks.button(gui,3009);
            stage=7;return false;
        }
        if(stage==7){
            com.vandorlabs.tiles.TileEntitySpaceDoor clientDoor=(com.vandorlabs.tiles.TileEntitySpaceDoor)mc.world.getTileEntity(RESTING);
            if(clientDoor==null||!clientDoor.diagonalFrame())return false;
            mc.player.closeScreen();
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                AxisAlignedBB corner=new AxisAlignedBB(.08,.08,-.3,.10,.10,1.3).offset(RESTING);
                AxisAlignedBB passage=new AxisAlignedBB(.45,.94,-.3,.55,1.06,1.3).offset(RESTING);
                require(!world.getCollisionBoxes(null,corner).isEmpty()&&world.getCollisionBoxes(null,passage).isEmpty(),
                        "regular frame dialog sets solid corners and a clear opening");
            });
            stage=8;return false;
        }
        if(stage==8){
            look(mc);if(ticks<45)return false;
            com.vandorlabs.tiles.TileEntitySpaceDoor tile=(com.vandorlabs.tiles.TileEntitySpaceDoor)mc.world.getTileEntity(RESTING);
            require(tile!=null&&tile.diagonalFrame()&&tile.chunkState==null,"replicated straight frame leaves the square frame bake");
            BufferedImage diagonal=shot(mc,output,"diagonal-frame");
            require(difference(squareOpening,diagonal)>.3,"straight frame corners visibly change the open doorway");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                door.frameAppearance.front=com.vandorlabs.tiles.ScreenHousingTextures.screenIndex("frames/frames-door-window/silver-1");
                door.markDirty();world.notifyBlockUpdate(RESTING,world.getBlockState(RESTING),world.getBlockState(RESTING),3);
            });
            stage=9;return false;
        }
        if(stage==9){
            if(ticks<40)return false;
            BufferedImage custom=shot(mc,output,"diagonal-silver-frame");
            require(difference(squareOpening,custom)>.3,"custom silver diagonal frame is visible");
        }
        if(stage>=9&&stage<9+BLADE_SKINS.length){
            if(ticks<40)return false;
            if(stage>9)shot(mc,output,"skin-"+BLADE_SKINS[stage-10]);
            final int style=stage-9;
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                door.configure(2,1,true,SpaceDoorData.IRIS,true,true,false,0,false);
                door.setIrisBlades(new int[]{4,6,8,5}[style]);
                door.setFaceTexture(java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("iris_blade_"+BLADE_SKINS[style]));
                ((com.vandorlabs.blocks.BlockVandorDoor)world.getBlockState(RESTING).getBlock()).toggleDoor(world,RESTING,false);
            });
            stage++;return false;
        }
        if(stage==13){
            if(ticks<40)return false;
            shot(mc,output,"skin-observation_window");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                door.setFaceTexture(java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("iris_blade_pressure_seal"));
                door.setIrisBlades(8);
                // Look along the leaf stack with a contrasting wall immediately behind it.
                backdrop(world,Blocks.REDSTONE_BLOCK);
                double angle=Math.toRadians(65),distance=1.4;
                player(mc).connection.setPlayerLocation(RESTING.getX()+.5-distance*Math.sin(angle),
                        RESTING.getY()+1-player(mc).getEyeHeight(),RESTING.getZ()+.5-distance*Math.cos(angle),-65,0);
            });
            stage++;return false;
        }
        if(stage==14){
            if(ticks<35)return false;
            closed=shot(mc,output,"angled-seal-red");
            pending=mc.getIntegratedServer().addScheduledTask(()->backdrop(player(mc).getServerWorld(),Blocks.EMERALD_BLOCK));
            stage++;return false;
        }
        if(stage==15){
            if(ticks<35)return false;
            BufferedImage green=shot(mc,output,"angled-seal-green");
            int leaks=0;
            for(int y=green.getHeight()/2-6;y<=green.getHeight()/2+6;y++)
                for(int x=green.getWidth()/2-6;x<=green.getWidth()/2+6;x++){
                    int a=closed.getRGB(x,y),b=green.getRGB(x,y);
                    int redLoss=(a>>16&255)-(b>>16&255),greenGain=(b>>8&255)-(a>>8&255);
                    if(redLoss>18&&greenGain>18)leaks++;
                }
            require(leaks==0,"background visible through closed oblique blade tips at "+leaks+" pixels");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                door.setIrisBlades(5);
                door.setFaceTexture(java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("iris_blade_hazard_shutter"));
                player(mc).connection.setPlayerLocation(RESTING.getX()+.5,RESTING.getY()+1-player(mc).getEyeHeight(),
                        RESTING.getZ()-.45,0,0);
            });
            stage++;return false;
        }
        if(stage==16){
            if(ticks<30)return false;
            shot(mc,output,"closed-hazard-center");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(RESTING);
                door.configure(2,1,true,SpaceDoorData.IRIS_FULL,true,true,false,0,false);
                ((com.vandorlabs.blocks.BlockVandorDoor)world.getBlockState(RESTING).getBlock()).toggleDoor(world,RESTING,true);
                player(mc).connection.setPlayerLocation(RESTING.getX()+.5,RESTING.getY()+1-player(mc).getEyeHeight(),
                        RESTING.getZ()-2.5,0,0);
            });
            stage++;return false;
        }
        if(stage==17){
            if(ticks<60)return false;
            shot(mc,output,"open-hazard-full");
        }
        System.out.println("[vandorlabs] large-door-iris PASS closed blocks, blades turn and retract, open blades park outside the opening");
        return true;
    }

    private static void backdrop(WorldServer world,Block block){
        for(BlockPos pos:BlockPos.getAllInBox(RESTING.south().west(),RESTING.south().east(5).up(2)))
            world.setBlockState(pos,block.getDefaultState(),3);
    }

    private static void build(Minecraft mc){
        EntityPlayerMP p=player(mc);WorldServer w=p.getServerWorld();
        w.getGameRules().setOrCreateGameRule("doDaylightCycle","false");w.setWorldTime(6000);w.getWorldInfo().setRaining(false);
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-8,0,-8),FLOOR.add(8,8,12)))w.setBlockToAir(at);
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-8,0,-8),FLOOR.add(8,0,12)))w.setBlockState(at,Blocks.STONE.getDefaultState(),2);
        w.setBlockState(FLOOR.west(2).up(),Block.getBlockFromName("vandorlabs:programmable_wall").getDefaultState(),3);
        // A lit wall behind the door makes the opening visible.
        for(int x=-4;x<=4;x++)for(int y=1;y<=6;y++)w.setBlockState(FLOOR.add(x,y,6),Blocks.GOLD_BLOCK.getDefaultState(),2);
        p.setGameType(GameType.CREATIVE);p.capabilities.isFlying=true;p.sendPlayerAbilities();
        BlockLargeProgrammableDoor door=(BlockLargeProgrammableDoor)Block.getBlockFromName("vandorlabs:large_programmable_door");
        p.connection.setPlayerLocation(FLOOR.getX()+.5,FLOOR.getY()+1,FLOOR.getZ()-4.5,0,0);p.rotationYaw=0;
        p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(door));
        require(p.getHeldItemMainhand().onItemUse(p,w,FLOOR,EnumHand.MAIN_HAND,EnumFacing.UP,.5F,1,.5F)==EnumActionResult.SUCCESS,"Large Door placed");
        p.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        TileEntityLargeProgrammableDoor root=door.root(w,FLOOR.up());
        require(root!=null,"Large Door root");anchor=root.getPos();
        // Previous builds used schema 2 and numeric finishes. A Reactor door in this format
        // retains its exact selection, and an old explicit Full shutter keeps its opening.
        net.minecraft.nbt.NBTTagCompound saved=root.itemSettings();
        saved.setInteger("SpaceDoorSchema",2);saved.setInteger("SpaceSlideDirection",SpaceDoorData.IRIS);
        saved.setBoolean("SpaceDoorSliding",true);saved.setInteger("DoorFaceTexture",902);
        TileEntityLargeProgrammableDoor legacy=new TileEntityLargeProgrammableDoor();
        legacy.applyItemSettings(saved);
        require(legacy.getFaceTexture()==902&&legacy.irisBlades()==5&&!legacy.fullIris(),"legacy Reactor choice and default blade count");
        saved.setInteger("SpaceSlideDirection",0);
        saved.setInteger("DoorFaceTexture",com.vandorlabs.tiles.FilesystemTextures.ID_BASE+123);
        legacy.applyItemSettings(saved);
        require(legacy.panelSplit()==null&&legacy.itemSettings().getInteger("DoorFaceTexture")==saved.getInteger("DoorFaceTexture"),
                "missing external artwork keeps its saved ID and sideways motion");
        saved.setInteger("SpaceSlideDirection",SpaceDoorData.IRIS);
        int oldFull=java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("iris_door_industrial_full");
        require(oldFull>=0,"original Full shutter slot");
        saved.setInteger("DoorFaceTexture",oldFull);legacy.applyItemSettings(saved);
        require(legacy.fullIris(),"old Full shutter opens through the corners");
        java.util.List<String> ids=java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS);
        for(String[] alias:new String[][]{{"plain","pressure_seal"},{"industrial","hazard_shutter"}}){
            int old=ids.indexOf("iris_blade_"+alias[0]),replacement=ids.indexOf("iris_blade_"+alias[1]);
            require(old>=0&&replacement>=0&&!com.vandorlabs.tiles.ScreenHousingTextures.visible(old)
                    &&com.vandorlabs.tiles.ScreenHousingTextures.canonicalChoice(old)==replacement,
                    "retired Iris artwork resolves to "+alias[1]);
        }
        for(com.vandorlabs.tiles.TileEntitySpaceDoor timingDoor:new com.vandorlabs.tiles.TileEntitySpaceDoor[]{
                new com.vandorlabs.tiles.TileEntitySpaceDoor(),new TileEntityLargeProgrammableDoor()}){
            int ordinary=timingDoor.closingTicks();
            for(int direction:new int[]{SpaceDoorData.IRIS,SpaceDoorData.IRIS_FULL}){
                timingDoor.configure(2,1,true,direction,true,true,false);
                int opening=direction==SpaceDoorData.IRIS?ordinary*3/2:ordinary*4;
                require(timingDoor.openingTicks()==opening&&timingDoor.closingTicks()==opening,"equal shutter stroke durations for "+direction);
                com.vandorlabs.animation.DoorAnimation motion=new com.vandorlabs.animation.DoorAnimation(timingDoor.openingTicks(),timingDoor.closingTicks());
                motion.sample(false,0);motion.sample(true,0);
                require(motion.sample(true,ordinary)<1&&motion.sample(true,opening)==1,"slower opening reaches full travel");
                motion.sample(false,opening);
                double half=motion.sample(false,opening*1.5);
                require(Math.abs(half-.5)<1e-6&&motion.sample(false,2*opening)==0,"gradual return to the closed endpoint");
                motion.sample(true,2*opening);
                double partial=motion.sample(true,2.5*opening);
                require(motion.sample(false,2.5*opening)==partial&&motion.sample(false,3*opening)<partial,
                        "reversing a moving shutter continues from its current pose");
            }
        }
        root.setIrisBlades(6);
        root.configure(23,1,true,SpaceDoorData.IRIS,true,true,false,0,false);
        root.setFaceTexture(java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("iris_blade_industrial"));
        require(root.getFaceTexture()>=0,"inset Iris artwork installed");
        require(root.getSlideDirection()==SpaceDoorData.IRIS&&root.isSliding(),"Iris selected: "+root.getSlideDirection());
        // A paired regular double door beside it, also set to Iris.
        Block single=Block.getBlockFromName("vandorlabs:programmable_door");
        p.connection.setPlayerLocation(FLOOR.getX()+5,FLOOR.getY()+1,FLOOR.getZ()-4.5,0,0);p.rotationYaw=0;
        p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(single));
        require(p.getHeldItemMainhand().onItemUse(p,w,RESTING.down(),EnumHand.MAIN_HAND,EnumFacing.UP,.5F,1,.5F)==EnumActionResult.SUCCESS,"stationary comparison door placed");
        for(int x=0;x<2;x++){
            p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(single));
            require(p.getHeldItemMainhand().onItemUse(p,w,FLOOR.east(4+x),EnumHand.MAIN_HAND,EnumFacing.UP,.5F,1,.5F)==EnumActionResult.SUCCESS,"regular door "+x+" placed");
        }
        p.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        regular=FLOOR.east(4).up();
        for(int x=0;x<2;x++){
            net.minecraft.tileentity.TileEntity raw=w.getTileEntity(FLOOR.east(4+x).up());
            require(raw instanceof com.vandorlabs.tiles.TileEntitySpaceDoor,"regular door tile "+x);
            ((com.vandorlabs.tiles.TileEntitySpaceDoor)raw).setIrisBlades(8);
            ((com.vandorlabs.tiles.TileEntitySpaceDoor)raw).configure(2,1,true,SpaceDoorData.IRIS_FULL,true,true,false,0,false);
            ((com.vandorlabs.tiles.TileEntitySpaceDoor)raw).setFaceTexture(java.util.Arrays.asList(com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("iris_blade_windowed"));
            require(((com.vandorlabs.tiles.TileEntitySpaceDoor)raw).panelSplit()==com.vandorlabs.render.DoorPanelSplit.IRIS,"regular door "+x+" uses the iris");
        }
        p.connection.setPlayerLocation(FLOOR.getX()+3,FLOOR.getY()+2.5-p.getEyeHeight(),FLOOR.getZ()-5.5,0,0);
    }
    private static void collision(Minecraft mc){
        WorldServer w=player(mc).getServerWorld();
        // A thin probe through the middle of the opening.
        AxisAlignedBB probe=centreProbe();
        require(w.getCollisionBoxes(null,probe).isEmpty(),"the open iris leaves the centre of the opening clear");
        ((BlockLargeProgrammableDoor)w.getBlockState(anchor).getBlock()).toggleDoor(w,anchor,false);
        require(w.getCollisionBoxes(null,probe).isEmpty(),"a closing iris starts from its open pose");
    }
    private static AxisAlignedBB centreProbe(){return new AxisAlignedBB(FLOOR.getX()+.3,FLOOR.getY()+2.3,FLOOR.getZ()-2,FLOOR.getX()+.7,FLOOR.getY()+2.7,FLOOR.getZ()+3);}
    private static void look(Minecraft mc){mc.player.rotationYaw=mc.player.prevRotationYaw=0;mc.player.rotationPitch=mc.player.prevRotationPitch=0;}
    private static BufferedImage shot(Minecraft mc,File output,String name)throws java.io.IOException{
        BufferedImage image=ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
        ImageIO.write(image,"png",new File(output,"large_door_iris-"+name+".png"));return image;
    }
    private static double difference(BufferedImage a,BufferedImage b){
        long total=0;int count=0;
        for(int y=a.getHeight()/4;y<a.getHeight()*3/4;y+=2)for(int x=a.getWidth()/3;x<a.getWidth()*2/3;x+=2){
            int p=a.getRGB(x,y),q=b.getRGB(x,y);
            total+=Math.abs((p>>16&255)-(q>>16&255))+Math.abs((p>>8&255)-(q>>8&255))+Math.abs((p&255)-(q&255));count+=3;
        }
        return total/(double)count;
    }
    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("large-door-iris stage="+stage+" "+message);}
}
