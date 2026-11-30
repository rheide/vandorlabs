package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockCanopy;
import com.vandorlabs.blocks.BlockPilotSeat;
import com.vandorlabs.cockpit.CockpitAssembly;
import com.vandorlabs.entity.EntityChairSeat;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.TileEntityCanopy;
import com.vandorlabs.tiles.TileEntityCockpit;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.Future;

/**
 * A reported cockpit: a 3-wide Long Canopy sloping over all three rows (angle 3) with the small HUD, and a
 * side-rest Pilot Seat at height 3 under its rear row. The pilot sits through the real seat path and looks
 * ahead and around; both HUD sizes must be sharp and stay attached to the windshield.
 */
final class CanopyPilotHudChecks {
    private static final BlockPos CANOPY=new BlockPos(168,107,260),SEAT=CANOPY.add(0,-1,2),CONTROL=CANOPY.add(1,-1,0);
    private static final int CARRIED_SAMPLES=200;
    private static HudPixels parkedSmall,parkedLarge,carriedLarge;
    private static final int FLASH_SAMPLES=120;
    private static int stage,ticks,samples,worstFrame=-1;
    private static double worstWhite;
    private static Future<?> pending;

    private CanopyPilotHudChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        require(++ticks<650,"timeout riding="+mc.player.getRidingEntity()+" eye="+mc.player.getPositionEyes(1));
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        switch(stage){
            case 0:
                mc.gameSettings.hideGUI=true;mc.gameSettings.fovSetting=70;mc.gameSettings.pauseOnLostFocus=false;
                mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));
                next(1);
                return false;
            case 1:
                if(ticks<20)return false;
                // Use the ordinary empty-handed activation; the initial up-look avoids the cockpit controls.
                pending=mc.getIntegratedServer().addScheduledTask(()->{
                    EntityPlayerMP p=player(mc);p.rotationPitch=-85;p.rotationYaw=EnumFacing.NORTH.getHorizontalAngle();
                    p.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);p.setSneaking(false);
                    require(CockpitAssembly.activate(p.world,SEAT,p,EnumHand.MAIN_HAND),"seat activation handled");
                });
                next(2);
                return false;
            case 2:
                if(!(mc.player.getRidingEntity() instanceof EntityChairSeat))return false;
                look(mc,0,0);
                TileEntityCanopy small=TileEntityCanopy.at(mc.world,CANOPY);
                if(small==null||small.owner().width()!=3||ticks<30
                        ||!CanopyDisplayRenderer.captured(small.owner(),VehicleInstrument.HUD,false))return false;
                if(samples==0)contaminatedCapture(small.owner());
                if(samples<FLASH_SAMPLES){whiteShare(mc);samples++;return false;}
                parkedSmall=proof(mc,output,"parked-small");
                require(worstWhite<.08,"HUD glass never flashes white: worst share="+worstWhite+" at "+worstFrame);
                pending=mc.getIntegratedServer().addScheduledTask(()->setHud(TileEntityCanopy.at(player(mc).world,CANOPY),VehicleInstrument.HUD_LARGE));
                next(3);
                return false;
            case 3:
                look(mc,0,0);
                if(ticks<15||!hudChoice(mc,VehicleInstrument.HUD_LARGE))return false;
                parkedLarge=proof(mc,output,"parked-large");
                scales(parkedSmall,parkedLarge,"parked");
                next(4);
                return false;
            case 4:
                look(mc,14,0);
                if(ticks<10)return false;
                HudPixels aside=shot(mc,output,"parked-look-aside");
                require(aside.pixels>parkedLarge.pixels/2&&Math.abs(aside.centerX()-parkedLarge.centerX())>.075,
                        "head turn moves the windshield projection through the view: "+aside);
                next(5);
                return false;
            case 5:
                look(mc,180,0);
                if(ticks<10)return false;
                HudPixels away=shot(mc,output,"parked-look-away");
                require(away.pixels<parkedSmall.pixels/12,"windshield is absent when looking behind the seat: "+away);
                pending=mc.getIntegratedServer().addScheduledTask(()->{
                    EntityPlayerMP p=player(mc);p.dismountRidingEntity();
                    com.vandorlabs.vehicle.VehicleService.screenMode(p,CONTROL,null,1);
                });
                samples=0;worstWhite=0;worstFrame=-1;
                next(6);
                return false;
            case 6:
                com.vandorlabs.vehicle.EntityGroundVehicle craft=craft(mc);
                if(ticks<40||craft==null||craft.structure==null||!craft.stopped())return false;
                pending=mc.getIntegratedServer().addScheduledTask(()->{
                    EntityPlayerMP p=player(mc);
                    com.vandorlabs.vehicle.EntityGroundVehicle actual=null;
                    for(net.minecraft.entity.Entity e:p.world.loadedEntityList)
                        if(e instanceof com.vandorlabs.vehicle.EntityGroundVehicle&&!e.isDead&&e.getDistanceSq(CANOPY)<900)actual=(com.vandorlabs.vehicle.EntityGroundVehicle)e;
                    require(actual!=null&&actual.board(p),"board the carried Pilot Seat");
                });
                next(7);
                return false;
            case 7:
                if(ticks<40||mc.player.getRidingEntity()!=craft(mc)){require(ticks<200,"pilot rides the carried craft: "+mc.player.getRidingEntity());return false;}
                if(samples<CARRIED_SAMPLES){
                    look(mc,(float)(12*Math.sin(samples/9.0)),(float)(6*Math.sin(samples/13.0)));
                    whiteShare(mc);samples++;return false;
                }
                look(mc,0,0);
                if(ticks<CARRIED_SAMPLES+50)return false;
                carriedLarge=proof(mc,output,"carried-large");
                require(worstWhite<.08,"carried HUD glass never flashes white: worst share="+worstWhite+" at "+worstFrame);
                pending=mc.getIntegratedServer().addScheduledTask(()->{
                    EntityPlayerMP p=player(mc);
                    require(p.getRidingEntity() instanceof com.vandorlabs.vehicle.EntityGroundVehicle,"the original pilot is seated");
                    setHud(carriedCanopy((com.vandorlabs.vehicle.EntityGroundVehicle)p.getRidingEntity()),VehicleInstrument.HUD);
                });
                next(8);
                return false;
            case 8:
                look(mc,0,0);
                if(ticks<20||!hudChoice(mc,VehicleInstrument.HUD))return false;
                HudPixels carriedSmall=proof(mc,output,"carried-small");
                scales(carriedSmall,carriedLarge,"carried");
                System.out.println("[vandorlabs] canopy-pilot-hud PASS parked and carried Small/Large, contrast and head turn; GL renderer="+GL11.glGetString(GL11.GL_RENDERER));
                next(9);
                return true;
            case 9:
                return true;
            default:
                throw new IllegalStateException("Unexpected HUD fixture stage "+stage);
        }
    }

    private static void look(Minecraft mc,float yaw,float pitch){
        mc.player.rotationYaw=mc.player.prevRotationYaw=EnumFacing.NORTH.getHorizontalAngle()+yaw;
        mc.player.rotationPitch=mc.player.prevRotationPitch=pitch;
    }

    private static void setHud(TileEntityCanopy tile,VehicleInstrument instrument){
        require(tile!=null,"find the same windshield to change size");
        tile=tile.owner();
        NBTTagCompound settings=tile.writeToNBT(new NBTTagCompound());
        settings.setInteger("CanopyMaterial",instrument.choice);
        tile.readFromNBT(settings);
        tile.markDirty();
        net.minecraft.block.state.IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        tile.getWorld().notifyBlockUpdate(tile.getPos(),state,state,3);
    }

    private static TileEntityCanopy carriedCanopy(com.vandorlabs.vehicle.EntityGroundVehicle craft){
        if(craft.structure==null||craft.view==null)return null;
        for(com.vandorlabs.vehicle.VehicleStructure.Cell cell:craft.structure.cells){
            TileEntityCanopy candidate=TileEntityCanopy.at(craft.view,cell.pos);
            if(candidate!=null&&candidate.block()!=null&&"long_canopy".equals(candidate.block().kind))return candidate.owner();
        }
        return null;
    }

    private static boolean hudChoice(Minecraft mc,VehicleInstrument expected){
        TileEntityCanopy tile=mc.player.getRidingEntity() instanceof com.vandorlabs.vehicle.EntityGroundVehicle
                ?carriedCanopy((com.vandorlabs.vehicle.EntityGroundVehicle)mc.player.getRidingEntity())
                :TileEntityCanopy.at(mc.world,CANOPY);
        return tile!=null&&CanopyDisplayRenderer.captured(tile.owner(),expected,false);
    }

    private static HudPixels proof(Minecraft mc,File output,String name)throws Exception{
        HudPixels hud=shot(mc,output,name);
        System.out.println("[vandorlabs] canopy-pilot-hud "+name+" eye="+mc.player.getPositionEyes(1)+" "+hud);
        require(hud.pixels>160 && Math.abs(hud.centerX()-.5)<.055 && hud.centerY()>.40&&hud.centerY()<.565,
                "HUD is readable at the seated forward sightline: "+hud);
        require(hud.height()>.26*hud.width() && hud.height()<.68*hud.width(),
                "upright symbology and digits keep their proportions: "+hud);
        require(hud.keylined>=hud.pixels*.7,"legible outline against the world background: "+hud);
        require(hud.headingBarWidth()>.24*hud.width(),"complete heading box remains visible against the sky: "+hud);
        return hud;
    }

    private static void scales(HudPixels small,HudPixels large,String phase){
        double width=small.width()/(double)large.width(),height=small.height()/(double)large.height();
        require(width>.46&&width<.54&&height>.44&&height<.56,phase+" half-size width="+width+" height="+height);
    }

    private static HudPixels shot(Minecraft mc,File output,String name)throws Exception{
        java.awt.image.BufferedImage image=ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
        ImageIO.write(image,"png",new File(output,"canopy_pilot_hud-"+name+".png"));
        return HudPixels.inspect(image);
    }

    private static final class HudPixels {
        final int width,height;
        final int[] rowInk,columnInk;
        int minX,minY,maxX,maxY,pixels,keylined;
        long sumX,sumY;
        HudPixels(int width,int height){this.width=width;this.height=height;minX=width;minY=height;rowInk=new int[height];columnInk=new int[width];}
        static HudPixels inspect(java.awt.image.BufferedImage image){
            HudPixels result=new HudPixels(image.getWidth(),image.getHeight());
            int[] rgb=image.getRGB(0,0,result.width,result.height,null,0,result.width);
            // Exclude the installed green Vehicle Controller at the bottom of the pilot frame.
            for(int y=result.height*35/100;y<result.height*60/100;y++)for(int x=result.width/7;x<result.width*6/7;x++){
                int color=rgb[y*result.width+x],r=color>>16&255,g=color>>8&255,b=color&255;
                // The shader pack grades the green toward white over the bright horizon.
                if(g<140||g-r<15||g-b<10||b<55)continue;
                result.minX=Math.min(result.minX,x);result.maxX=Math.max(result.maxX,x);
                result.minY=Math.min(result.minY,y);result.maxY=Math.max(result.maxY,y);
                result.sumX+=x;result.sumY+=y;result.pixels++;result.rowInk[y]++;result.columnInk[x]++;
                if(hasOutline(rgb,result.width,x,y,g))result.keylined++;
            }
            // A lone graded pixel outside the strokes must not enlarge the measured HUD.
            while(result.minX<result.maxX&&result.columnInk[result.minX]<2)result.minX++;
            while(result.maxX>result.minX&&result.columnInk[result.maxX]<2)result.maxX--;
            return result;
        }
        private static boolean hasOutline(int[] rgb,int width,int x,int y,int green){
            for(int dy=-3;dy<=3;dy++)for(int dx=-3;dx<=3;dx++)
                if(green-(rgb[(y+dy)*width+x+dx]>>8&255)>55)return true;
            return false;
        }
        double centerX(){return sumX/(double)Math.max(1,pixels)/width;}
        double centerY(){return sumY/(double)Math.max(1,pixels)/height;}
        int width(){return Math.max(0,maxX-minX+1);}
        int height(){return Math.max(0,maxY-minY+1);}
        int headingBarWidth(){
            int widest=0;
            for(int y=minY;y<=minY+height()/8&&y<height;y++)widest=Math.max(widest,rowInk[y]);
            return widest;
        }
        @Override public String toString(){return String.format(Locale.ROOT,"%d pixels, extent %dx%d, centroid %.3f,%.3f, %d contrasting pixels, heading bar %d pixels",
                pixels,width(),height(),centerX(),centerY(),keylined,headingBarWidth());}
    }

    private static void build(Minecraft mc){
        EntityPlayerMP p=player(mc);WorldServer world=p.getServerWorld();
        world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");world.setWorldTime(6000);world.getWorldInfo().setRaining(false);
        for(BlockPos at:BlockPos.getAllInBox(CANOPY.add(-6,-4,-8),CANOPY.add(6,6,8))){world.getChunkFromBlockCoords(at);world.removeTileEntity(at);world.setBlockToAir(at);}
        // Ground below the wheels; a 3 x 3 deck carries the seat, the Vehicle Controller and three wheels.
        for(BlockPos at:BlockPos.getAllInBox(CANOPY.add(-6,-4,-8),CANOPY.add(6,-4,8)))world.setBlockState(at,Blocks.STONE.getDefaultState(),2);
        for(BlockPos at:BlockPos.getAllInBox(CANOPY.add(-9,-4,-60),CANOPY.add(9,-4,-9))){
            int across=Math.abs(at.getX()-CANOPY.getX());
            boolean marking=across==8||across==0&&Math.floorMod(at.getZ(),9)<4;
            world.setBlockState(at,Blocks.CONCRETE.getStateFromMeta(marking?0:7),2);
        }
        for(BlockPos at:BlockPos.getAllInBox(CANOPY.add(-1,-2,0),CANOPY.add(1,-2,2)))world.setBlockState(at,Blocks.STONE.getDefaultState(),2);
        Block wheel=null;for(Block candidate:Block.REGISTRY)if(candidate instanceof com.vandorlabs.blocks.BlockWheel){wheel=candidate;break;}
        require(wheel!=null,"wheel available");
        for(BlockPos at:new BlockPos[]{CANOPY.add(-1,-3,0),CANOPY.add(1,-3,0),CANOPY.add(1,-3,2)})world.setBlockState(at,wheel.getDefaultState(),2);
        p.setGameType(GameType.CREATIVE);p.capabilities.isFlying=true;p.sendPlayerAbilities();
        p.connection.setPlayerLocation(SEAT.getX()+.5,SEAT.getY(),SEAT.getZ()+2.5,EnumFacing.NORTH.getHorizontalAngle(),0);
        // Pilot Seat first, facing the nose, at the reported height 3.
        Block seat=Block.getBlockFromName("vandorlabs:chair_siderests");
        world.setBlockState(SEAT,seat.getDefaultState().withProperty(BlockPilotSeat.FACING,EnumFacing.NORTH),2);
        CockpitAssembly.install(world,SEAT,p);
        TileEntityCockpit cockpit=(TileEntityCockpit)world.getTileEntity(SEAT);
        cockpit.setTaxiMode(false);cockpit.setHeight(3);
        world.setBlockState(CONTROL,com.vandorlabs.blocks.ModBlocks.VEHICLE_CONTROLLER.getDefaultState(),2);
        com.vandorlabs.blocks.ModBlocks.VEHICLE_CONTROLLER.onBlockPlacedBy(world,CONTROL,world.getBlockState(CONTROL),p,new ItemStack(com.vandorlabs.blocks.ModBlocks.VEHICLE_CONTROLLER));
        // Three joined roots give the reported 3-wide canopy; the seat sits under its middle column.
        BlockCanopy block=(BlockCanopy)Block.getBlockFromName("vandorlabs:long_canopy");
        for(BlockPos root:new BlockPos[]{CANOPY.west(),CANOPY,CANOPY.east()}){
            require(world.setBlockState(root,block.getDefaultState().withProperty(BlockCanopy.FACING,EnumFacing.NORTH),3),"place Long Canopy root "+root);
            block.onBlockPlacedBy(world,root,world.getBlockState(root),p,new ItemStack(block));
        }
        TileEntityCanopy canopy=TileEntityCanopy.at(world,CANOPY).owner();
        require(canopy.facing()==EnumFacing.NORTH&&canopy.width()==3,"3-wide canopy nose faces north, seat under its rear row: width="+canopy.width());
        NBTTagCompound settings=canopy.writeToNBT(new NBTTagCompound());
        settings.setInteger("CanopyAngle",3);settings.setInteger("CanopyMaterial",VehicleInstrument.HUD.choice);
        settings.setInteger("CanopyShade",12);settings.setInteger("CanopyHinge",2);
        settings.setInteger("CanopySideMaterial",-1);settings.setInteger("CanopySideShade",12);settings.setInteger("CanopySideTint",0);settings.setInteger("CanopySideTextureLayout",0);
        canopy.readFromNBT(settings);canopy.markDirty();
        world.notifyBlockUpdate(canopy.getPos(),world.getBlockState(canopy.getPos()),world.getBlockState(canopy.getPos()),3);
        require(canopy.large.angle==3&&canopy.large.material==VehicleInstrument.HUD.choice&&canopy.large.material(true)==-1,"reported canopy settings applied");
    }

    private static void contaminatedCapture(TileEntityCanopy tile)throws Exception{
        java.lang.reflect.Field cache=CanopyDisplayRenderer.class.getDeclaredField("DISPLAYS");cache.setAccessible(true);
        Object[] displays=(Object[])((java.util.Map<?,?>)cache.get(null)).get(tile);
        java.lang.reflect.Method capture=CanopyDisplayRenderer.class.getDeclaredMethod("capture",displays[0].getClass());
        capture.setAccessible(true);
        GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT|GL11.GL_SCISSOR_BIT);
        try{
            // A native renderer restored opaque white behind Minecraft's clear-colour cache.
            net.minecraft.client.renderer.GlStateManager.clearColor(0,0,0,0);
            GL11.glClearColor(1,1,1,1);
            capture.invoke(null,displays[0]);
            CanopyDisplayRuntimeChecks.checkHud(tile);
        }finally{GL11.glPopAttrib();}
    }
    /** Share of near-white pixels in the central half of the last rendered frame. */
    private static void whiteShare(Minecraft mc){
        int w=mc.displayWidth/2,h=mc.displayHeight/2;ByteBuffer pixels=read(mc,mc.displayWidth/4,mc.displayHeight/4,w,h);
        int white=0;
        for(int i=0;i<w*h;i++){int r=pixels.get(i*4)&255,g=pixels.get(i*4+1)&255,b=pixels.get(i*4+2)&255;if(r>=248&&g>=248&&b>=248)white++;}
        double share=white/(double)(w*h);
        if(share>worstWhite){worstWhite=share;worstFrame=samples;}
    }
    private static ByteBuffer read(Minecraft mc,int x,int y,int w,int h){
        Framebuffer main=mc.getFramebuffer();ByteBuffer pixels=BufferUtils.createByteBuffer(w*h*4);
        int previous=GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        if(net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled())main.bindFramebuffer(false);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT,1);
        GL11.glReadPixels(x,y,w,h,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
        net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER,previous);
        return pixels;
    }
    private static com.vandorlabs.vehicle.EntityGroundVehicle craft(Minecraft mc){
        for(net.minecraft.entity.Entity e:mc.world.loadedEntityList)
            if(e instanceof com.vandorlabs.vehicle.EntityGroundVehicle&&!e.isDead&&e.getDistanceSq(CANOPY)<900)return (com.vandorlabs.vehicle.EntityGroundVehicle)e;
        return null;
    }
    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());}
    private static void next(int value){stage=value;ticks=0;}
    private static void require(boolean ok,String message){
        if(!ok)throw new IllegalStateException("canopy-pilot-hud stage="+stage+" ticks="+ticks+": "+message);
    }
}
