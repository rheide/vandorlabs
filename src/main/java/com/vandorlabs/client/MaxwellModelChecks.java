package com.vandorlabs.client;

import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.drives.MaxwellModels;
import com.vandorlabs.drives.MaxwellRuntimeChecks;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

/**
 * Every supported Maxwell Drive size in a row, captured with each cosmetic model. The exact-size models
 * must draw a different body from Classic and from each other, with the same instruments.
 */
final class MaxwellModelChecks {
    private static final BlockPos ROOT=new BlockPos(200,100,200);
    private static final String[] SHOTS={"row-front","small-quarter","large-quarter","row-rear"};
    private static final List<TileEntityConstructor> DRIVES=new ArrayList<>();
    private static LiveGallery gallery;
    private static Future<?> pending;
    private static int model=-1,ticks,glowFrame=-1;

    private MaxwellModelChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;ticks=0;}
        if(glowFrame>=0){
            int level=(glowFrame%4)*5;
            TileEntityConstructor engine=(TileEntityConstructor)mc.world.getTileEntity(ROOT);
            if(engine==null||engine.maxwellActiveLevel()!=level){
                require(++ticks<250,"waiting for client thrust "+level);return false;
            }
            if(gallery==null)gallery=new LiveGallery(glowFrame<4?"maxwell-glow":"maxwell-classic-glow",ROOT)
                    .shot("power-"+level,4.3,.65,8.1,151,6);
            if(!gallery.tick(mc,output))return false;
            gallery=null;
            if(++glowFrame==8){
                System.out.println("[vandorlabs] maxwell-models PASS model row and four measured Exposed Bell and Classic thrust levels");
                return true;
            }
            pending=mc.getIntegratedServer().addScheduledTask(()->glow(mc,(glowFrame%4)*5));return false;
        }
        if(model<0){
            mc.gameSettings.fovSetting=70;mc.gameSettings.clouds=0;mc.gameSettings.pauseOnLostFocus=false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);mc.getToastGui().clear();
            pending=mc.getIntegratedServer().addScheduledTask(()->setup(mc));
            model=0;return false;
        }
        if(gallery==null){
            if(++ticks<(model==0?100:20))return false;
            gallery=new LiveGallery("maxwell_model_"+MaxwellModels.label(model).toLowerCase(Locale.ROOT).replace(' ','_'),ROOT)
                    .shot(SHOTS[0],22,9,-23,0,18).shot(SHOTS[1],-3.2,3.4,-3.2,-40,24)
                    .shot(SHOTS[2],24,7,-6,-30,23).shot(SHOTS[3],22,9,37,180,16);
        }
        if(!gallery.tick(mc,output))return false;
        gallery=null;
        if(model+1<MaxwellModels.COUNT){
            int next=++model;
            pending=mc.getIntegratedServer().addScheduledTask(()->select(next));
            return false;
        }
        for(String shot:SHOTS){
            BufferedImage classic=read(output,MaxwellModels.CLASSIC,shot),exposed=read(output,MaxwellModels.EXPOSED_BELL,shot),armored=read(output,MaxwellModels.ARMORED_BELL,shot);
            double a=difference(classic,exposed),b=difference(classic,armored),c=difference(exposed,armored);
            System.out.println(String.format(Locale.ROOT,"[vandorlabs] maxwell-models %s classic/exposed=%.2f classic/armored=%.2f exposed/armored=%.2f",shot,a,b,c));
            require(a>1.5&&b>1.5&&c>.8,"each model draws a distinct body in "+shot);
        }
        glowFrame=0;
        pending=mc.getIntegratedServer().addScheduledTask(()->glow(mc,0));return false;
    }

    private static void glow(Minecraft mc,int level){
        TileEntityConstructor drive=DRIVES.get(0);
        drive.configureDrive(drive.driveSettings().withModel(glowFrame<4?MaxwellModels.EXPOSED_BELL:MaxwellModels.CLASSIC).withLevels(true));
        WorldServer world=mc.getIntegratedServer().getWorld(0);
        BlockPos input=drive.getPos().down();
        world.setBlockState(input.down(),Blocks.STONE.getDefaultState(),3);
        world.setBlockState(input,Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.getDefaultState()
                .withProperty(net.minecraft.block.BlockPressurePlateWeighted.POWER,level),3);
    }

    private static void setup(Minecraft mc){
        EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);WorldServer world=player.getServerWorld();
        world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");world.setWorldTime(6000);world.getWorldInfo().setRaining(false);
        player.setGameType(GameType.CREATIVE);
        for(BlockPos p:BlockPos.getAllInBox(ROOT.add(-8,0,-20),ROOT.add(52,12,34)))if(!world.isAirBlock(p))world.setBlockToAir(p);
        for(BlockPos p:BlockPos.getAllInBox(ROOT.add(-8,-1,-20),ROOT.add(52,-1,34)))world.setBlockState(p,Blocks.STONE.getDefaultState(),2);
        DRIVES.clear();int x=0;
        for(int width:MaxwellEngine.widths()){
            TileEntityConstructor engine=MaxwellRuntimeChecks.assemble(world,ROOT.east(x),width,EnumFacing.NORTH,0,0);
            int part=engine.maxwellCapacity()*13/20;
            require(MaxwellRuntimeChecks.inlet(engine,EnumFacing.NORTH).fill(new net.minecraftforge.fluids.FluidStack(MaxwellRuntimeChecks.testFuel(),part),true)==part,"fixture fills the "+width+" drive to 65%");
            engine.configureMachine(new com.vandorlabs.navigation.NavigationScreenSettings(-1,false,1,true,false),
                    new int[0],false,127,0,com.vandorlabs.redstone.ChannelList.EMPTY);
            world.setBlockState(engine.getPos().down(),Blocks.REDSTONE_BLOCK.getDefaultState(),3);
            DRIVES.add(engine);x+=width+2;
        }
        select(MaxwellModels.CLASSIC);
        // Arrive early so the row's chunks are compiled before the first Classic shot.
        player.capabilities.isFlying=true;player.sendPlayerAbilities();
        player.connection.setPlayerLocation(ROOT.getX()+17.5,ROOT.getY()+7,ROOT.getZ()-17,0,18);
    }
    private static void select(int value){
        for(TileEntityConstructor engine:DRIVES){engine.configureDrive(engine.driveSettings().withModel(value));
            require(engine.driveSettings().model==value,"server keeps the selected model "+value);}
    }
    private static BufferedImage read(File output,int value,String shot)throws java.io.IOException{
        return ImageIO.read(new File(output,"maxwell_model_"+MaxwellModels.label(value).toLowerCase(Locale.ROOT).replace(' ','_')+"-"+shot+".png"));
    }
    private static double difference(BufferedImage a,BufferedImage b){
        long total=0;int count=0;
        for(int y=0;y<a.getHeight();y+=2)for(int x=0;x<a.getWidth();x+=2){
            int p=a.getRGB(x,y),q=b.getRGB(x,y);
            total+=Math.abs((p>>16&255)-(q>>16&255))+Math.abs((p>>8&255)-(q>>8&255))+Math.abs((p&255)-(q&255));count+=3;
        }
        return total/(double)count;
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("maxwell-models model="+model+" "+message);}
}
