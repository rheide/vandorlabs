package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockLargeProgrammableDoor;
import com.vandorlabs.render.TextureLayoutMode;
import com.vandorlabs.tiles.ScreenHousingTextures;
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
 * Four upright Large Doors joined 2 x 2 into one 6 x 6 opening. With a face texture selected, Tile must
 * repeat the artwork across the opening instead of stretching one copy over it.
 */
final class LargeDoorTilingChecks {
    private static final BlockPos FLOOR=new BlockPos(60,100,60);
    private static int stage,ticks,choice=-1;
    private static Future<?> pending;
    private static BufferedImage stretched;

    private LargeDoorTilingChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        require(++ticks<800,"timeout");
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        if(stage==0){
            mc.gameSettings.hideGUI=true;mc.gameSettings.fovSetting=70;mc.gameSettings.clouds=0;mc.gameSettings.pauseOnLostFocus=false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));
            next(1);return false;
        }
        if(stage==1||stage==2){
            if(ticks<50)return false;
            mc.player.rotationYaw=mc.player.prevRotationYaw=180;mc.player.rotationPitch=mc.player.prevRotationPitch=0;
            if(ticks<70)return false;
            BufferedImage shot=ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
            ImageIO.write(shot,"png",new File(output,"large_door_tiling-"+(stage==1?"stretch":"tile")+".png"));
            if(stage==1){
                stretched=shot;
                pending=mc.getIntegratedServer().addScheduledTask(()->layout(mc,TextureLayoutMode.TILE));
                next(2);return false;
            }
            double difference=difference(stretched,shot);
            System.out.println(String.format(Locale.ROOT,"[vandorlabs] large-door-tiling measured choice=%d mean difference=%.2f",choice,difference));
            require(difference>2.5,"Tile changes the joined 6 x 6 opening from one stretched copy: mean difference "+difference);
            System.out.println("[vandorlabs] large-door-tiling PASS joined 2 x 2 upright Large Doors repeat their artwork in Tile");
            return true;
        }
        return false;
    }

    private static void build(Minecraft mc){
        EntityPlayerMP p=mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());WorldServer w=p.getServerWorld();
        w.getGameRules().setOrCreateGameRule("doDaylightCycle","false");w.setWorldTime(6000);w.getWorldInfo().setRaining(false);
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-10,0,-10),FLOOR.add(10,10,10)))w.setBlockToAir(at);
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-10,0,-10),FLOOR.add(10,0,10)))w.setBlockState(at,Blocks.STONE.getDefaultState(),2);
        p.setGameType(GameType.CREATIVE);p.capabilities.isFlying=true;p.sendPlayerAbilities();
        BlockLargeProgrammableDoor door=(BlockLargeProgrammableDoor)Block.getBlockFromName("vandorlabs:large_programmable_door");
        // First door on the floor, facing the viewer standing to the south.
        p.connection.setPlayerLocation(FLOOR.getX()+.5,FLOOR.getY()+1,FLOOR.getZ()+5.5,180,0);p.rotationYaw=180;
        place(p,w,door,FLOOR,EnumFacing.UP,.5F,1,.5F);
        TileEntityLargeProgrammableDoor first=anchor(w,door);
        require(first!=null,"first Large Door placed");
        EnumFacing front=w.getBlockState(first.getPos()).getValue(com.vandorlabs.blocks.BlockVandorDoor.FACING),across=front.rotateYCCW();
        // Beside it: click its outer side edge. Above each: click the top edge.
        BlockPos sideCell=first.cell(first.getPos(),front,2,1);
        place(p,w,door,sideCell,across,.5F,.5F,.5F);
        BlockPos topCell=first.cell(first.getPos(),front,1,2);
        place(p,w,door,topCell,EnumFacing.UP,.5F,1,.5F);
        TileEntityLargeProgrammableDoor second=null;
        for(TileEntityLargeProgrammableDoor tile:anchors(w,door))if(!tile.getPos().equals(first.getPos())&&tile.getPos().getY()==first.getPos().getY())second=tile;
        require(second!=null,"second Large Door beside the first");
        place(p,w,door,second.cell(second.getPos(),front,1,2),EnumFacing.UP,.5F,1,.5F);
        List<TileEntityLargeProgrammableDoor> doors=anchors(w,door);
        require(doors.size()==4,"four Large Doors placed: "+doors.size());
        for(TileEntityLargeProgrammableDoor tile:doors)tile.setJoin(true);
        for(TileEntityLargeProgrammableDoor tile:doors)door.joinChanged(w,tile);
        TileEntityLargeProgrammableDoor any=doors.get(0);
        require(any.joinedGroup().columns==2&&any.joinedGroup().rows==2,"the four doors join into one 2 x 2 group: "+any.joinedGroup().columns+" x "+any.joinedGroup().rows);
        for(String key:new String[]{"panel","plate","hull","metal"})for(int i=0;i<ScreenHousingTextures.IDS.length&&choice<0;i++)if(ScreenHousingTextures.IDS[i]!=null&&ScreenHousingTextures.IDS[i].contains(key))choice=i;
        System.out.println("[vandorlabs] large-door-tiling texture "+(choice<0?"none":ScreenHousingTextures.IDS[choice]));
        require(choice>=0,"a patterned housing texture");
        layout(mc,TextureLayoutMode.STRETCH);
        p.connection.setPlayerLocation(FLOOR.getX()+.5,FLOOR.getY()+3.5-p.getEyeHeight()+.5,FLOOR.getZ()+9.5,180,0);
    }
    private static void layout(Minecraft mc,int mode){
        WorldServer w=mc.getIntegratedServer().getWorld(0);
        BlockLargeProgrammableDoor door=(BlockLargeProgrammableDoor)Block.getBlockFromName("vandorlabs:large_programmable_door");
        for(TileEntityLargeProgrammableDoor tile:anchors(w,door)){tile.setFaceTexture(choice);tile.setTextureLayout(mode);tile.markDirty();
            w.notifyBlockUpdate(tile.getPos(),w.getBlockState(tile.getPos()),w.getBlockState(tile.getPos()),3);}
    }
    private static void place(EntityPlayerMP p,WorldServer w,BlockLargeProgrammableDoor door,BlockPos clicked,EnumFacing side,float x,float y,float z){
        p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(door));
        require(p.getHeldItemMainhand().onItemUse(p,w,clicked,EnumHand.MAIN_HAND,side,x,y,z)==EnumActionResult.SUCCESS,"Large Door placement at "+clicked+" "+side);
        p.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
    }
    private static TileEntityLargeProgrammableDoor anchor(WorldServer w,BlockLargeProgrammableDoor door){List<TileEntityLargeProgrammableDoor> all=anchors(w,door);return all.isEmpty()?null:all.get(0);}
    private static List<TileEntityLargeProgrammableDoor> anchors(WorldServer w,BlockLargeProgrammableDoor door){
        List<TileEntityLargeProgrammableDoor> result=new ArrayList<>();
        for(BlockPos at:BlockPos.getAllInBox(FLOOR.add(-10,1,-10),FLOOR.add(10,10,10))){
            net.minecraft.tileentity.TileEntity raw=w.getTileEntity(at);
            if(raw instanceof TileEntityLargeProgrammableDoor&&((TileEntityLargeProgrammableDoor)raw).isAnchor())result.add((TileEntityLargeProgrammableDoor)raw);
        }
        return result;
    }
    /** Mean per-channel difference over the central half of the frame, where the opening is. */
    private static double difference(BufferedImage a,BufferedImage b){
        long total=0;int count=0;
        for(int y=a.getHeight()/4;y<a.getHeight()*3/4;y+=2)for(int x=a.getWidth()/4;x<a.getWidth()*3/4;x+=2){
            int p=a.getRGB(x,y),q=b.getRGB(x,y);
            total+=Math.abs((p>>16&255)-(q>>16&255))+Math.abs((p>>8&255)-(q>>8&255))+Math.abs((p&255)-(q&255));count+=3;
        }
        return total/(double)count;
    }
    private static void next(int value){stage=value;ticks=0;}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("large-door-tiling stage="+stage+" "+message);}
}
