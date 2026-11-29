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
 * An upright Large Door set to Iris: closed it blocks the opening; while opening its eight blades turn and
 * retract; open, the 3 x 3 opening is clear apart from the frame. Captures closed, mid-opening and open views.
 */
final class LargeDoorIrisChecks {
    private static final BlockPos FLOOR=new BlockPos(40,100,140);
    private static Future<?> pending;
    private static int stage,ticks,frame;
    private static BlockPos anchor,regular;
    private static BufferedImage closed;
    private static double movingDifference;

    private LargeDoorIrisChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;ticks=0;}
        require(++ticks<600,"timeout");
        if(stage==0){
            mc.gameSettings.hideGUI=true;mc.gameSettings.fovSetting=70;mc.gameSettings.clouds=0;mc.gameSettings.pauseOnLostFocus=false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));stage=1;return false;
        }
        if(stage==1){
            if(ticks<60)return false;
            look(mc);if(ticks<70)return false;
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
            if(ticks==3||ticks==6||ticks==9){BufferedImage moving=shot(mc,output,"opening-"+(++frame));movingDifference=Math.max(movingDifference,difference(closed,moving));}
            if(ticks<60)return false;
            BufferedImage open=shot(mc,output,"open");
            double opened=difference(closed,open);
            System.out.println(String.format(Locale.ROOT,"[vandorlabs] large-door-iris measured moving=%.2f open=%.2f",movingDifference,opened));
            require(movingDifference>3,"the blades move while opening: "+movingDifference);
            require(opened>8,"the open iris reveals the background: "+opened);
            pending=mc.getIntegratedServer().addScheduledTask(()->collision(mc));
            stage=3;return false;
        }
        System.out.println("[vandorlabs] large-door-iris PASS closed blocks, blades turn and retract, open leaves the frame only");
        return true;
    }

    private static void build(Minecraft mc){
        EntityPlayerMP p=player(mc);WorldServer w=p.getServerWorld();
        w.getGameRules().setOrCreateGameRule("doDaylightCycle","false");w.setWorldTime(6000);w.getWorldInfo().setRaining(false);
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-8,0,-8),FLOOR.add(8,8,12)))w.setBlockToAir(at);
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-8,0,-8),FLOOR.add(8,0,12)))w.setBlockState(at,Blocks.STONE.getDefaultState(),2);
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
        root.configure(23,1,true,SpaceDoorData.IRIS,true,true,false,0,false);
        require(root.getSlideDirection()==SpaceDoorData.IRIS&&root.isSliding(),"Iris selected: "+root.getSlideDirection());
        // A paired regular double door beside it, also set to Iris.
        Block single=Block.getBlockFromName("vandorlabs:programmable_door");
        p.connection.setPlayerLocation(FLOOR.getX()+5,FLOOR.getY()+1,FLOOR.getZ()-4.5,0,0);p.rotationYaw=0;
        for(int x=0;x<2;x++){
            p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(single));
            require(p.getHeldItemMainhand().onItemUse(p,w,FLOOR.east(4+x),EnumHand.MAIN_HAND,EnumFacing.UP,.5F,1,.5F)==EnumActionResult.SUCCESS,"regular door "+x+" placed");
        }
        p.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        regular=FLOOR.east(4).up();
        for(int x=0;x<2;x++){
            net.minecraft.tileentity.TileEntity raw=w.getTileEntity(FLOOR.east(4+x).up());
            require(raw instanceof com.vandorlabs.tiles.TileEntitySpaceDoor,"regular door tile "+x);
            ((com.vandorlabs.tiles.TileEntitySpaceDoor)raw).configure(2,1,true,SpaceDoorData.IRIS,true,true,false,0,false);
            require(((com.vandorlabs.tiles.TileEntitySpaceDoor)raw).panelSplit()==com.vandorlabs.render.DoorPanelSplit.IRIS,"regular door "+x+" uses the iris");
        }
        p.connection.setPlayerLocation(FLOOR.getX()+3,FLOOR.getY()+2.5-p.getEyeHeight(),FLOOR.getZ()-5.5,0,0);
    }
    private static void collision(Minecraft mc){
        WorldServer w=player(mc).getServerWorld();
        // A thin probe through the middle of the opening.
        AxisAlignedBB probe=new AxisAlignedBB(FLOOR.getX()+.3,FLOOR.getY()+2.3,FLOOR.getZ()-2,FLOOR.getX()+.7,FLOOR.getY()+2.7,FLOOR.getZ()+3);
        require(w.getCollisionBoxes(null,probe).isEmpty(),"the open iris leaves the centre of the opening clear");
        ((BlockLargeProgrammableDoor)w.getBlockState(anchor).getBlock()).toggleDoor(w,anchor,false);
        require(!w.getCollisionBoxes(null,probe).isEmpty(),"the closed iris blocks the opening");
    }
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
