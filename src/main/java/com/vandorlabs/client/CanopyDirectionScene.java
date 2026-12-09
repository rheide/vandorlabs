package com.vandorlabs.client;

import com.vandorlabs.GuiHandler;
import com.vandorlabs.VandorLabs;
import com.vandorlabs.blocks.BlockCanopy;
import com.vandorlabs.tiles.TileEntityCanopy;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import java.util.concurrent.Future;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

/** Exercise the editor packet and its visible world result from one fixed camera. */
final class CanopyDirectionScene {
    private static final BlockPos ROOT=new BlockPos(95,125,88);
    private static Future<?> setup;
    private static int stage,ticks;
    private static LiveGallery gallery;

    static boolean tick(Minecraft mc,File directory)throws Exception{
        if(stage==5)return true;
        if(++ticks>600)throw new IllegalStateException("Canopy Placement editor timeout stage="+stage+" player="+mc.player.getPosition());
        if(stage==0){
            mc.gameSettings.pauseOnLostFocus=false;
            setup=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                WorldServer world=actor.getServerWorld();
                world.setWorldTime(6000);world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
                actor.setGameType(GameType.CREATIVE);
                actor.capabilities.allowFlying=true;actor.capabilities.isFlying=true;actor.sendPlayerAbilities();
                // Keep the camera grounded while login and OptiFine settle the player abilities.
                for(int x=2;x<=4;x++)for(int z=-5;z<=-3;z++)
                    world.setBlockState(ROOT.add(x,0,z),Blocks.STONE.getDefaultState(),2);
                world.setBlockState(ROOT.down(),Blocks.STONE.getDefaultState(),2);
                actor.rotationYaw=0;
                Block block=Block.getBlockFromName("vandorlabs:long_canopy");
                if(!LiveGallery.place(world,actor,new ItemStack(block),ROOT.down(),EnumFacing.UP,.5F,1,.5F))throw new IllegalStateException("Long Canopy placement");
            });
            gallery=view("horizontal");stage=1;return false;
        }
        if(setup!=null){if(!setup.isDone())return false;setup.get();setup=null;}
        if(stage==1){
            if(!mc.player.capabilities.isCreativeMode)return false;
            if(!capture(mc,directory,"horizontal"))return false;
            setup=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                actor.openGui(VandorLabs.instance,GuiHandler.GUI_LARGE_CANOPY,actor.world,ROOT.getX(),ROOT.getY(),ROOT.getZ());
            });
            stage=2;return false;
        }
        if(stage==2){
            if(!(mc.currentScreen instanceof GuiLargeCanopy))return false;
            GuiLargeCanopy gui=(GuiLargeCanopy)mc.currentScreen;
            CanopyDisplayRuntimeChecks.click(gui,13);stage=3;return false;
        }
        TileEntityCanopy tile=TileEntityCanopy.at(mc.world,ROOT);
        if(stage==3){
            if(tile==null||tile.large.mount!=2||!tile.cells().contains(ROOT.up(2)))return false;
            mc.player.closeScreen();gallery=view("vertical");stage=4;return false;
        }
        if(!capture(mc,directory,"vertical"))return false;
        if(tile.selectionBounds().maxY-tile.selectionBounds().minY<2.75)throw new IllegalStateException("upright canopy selection bounds");
        System.out.println("[vandorlabs] canopy-direction-scene PASS real editor packet rotates three-cell selection and synchronized footprint");
        stage=5;return true;
    }
    private static boolean capture(Minecraft mc,File directory,String direction)throws Exception{
        if(!gallery.tick(mc,directory))return false;
        // Shader chunk uploads can finish after the camera settles. Both poses place the
        // canopy anchor and its stone plinth in this central patch against the sky.
        BufferedImage frame=ImageIO.read(new File(directory,"canopy-direction-"+direction+".png"));
        int darkest=255,lightest=0;
        for(int y=frame.getHeight()/2;y<frame.getHeight()*63/100;y+=2){
            for(int x=frame.getWidth()*43/100;x<frame.getWidth()*55/100;x+=2){
                int pixel=frame.getRGB(x,y);
                int luma=(((pixel>>16)&255)*54+((pixel>>8)&255)*183+(pixel&255)*19)>>8;
                darkest=Math.min(darkest,luma);lightest=Math.max(lightest,luma);
            }
        }
        if(lightest-darkest>60)return true;
        gallery=view(direction);return false;
    }
    private static LiveGallery view(String name){return new LiveGallery("canopy-direction",ROOT).shot(name,3.7,1,-3.4,35,14);}
}
