package com.vandorlabs.client;

import com.vandorlabs.circuit.CircuitRuntimeChecks;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.Minecraft;
import java.io.File;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;

final class CircuitBuilderLiveChecks {
    private static Future<?> setup;
    private static int ticks,clicks;
    private static LiveGallery gallery;
    private static boolean etching;
    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.getIntegratedServer()==null||mc.getIntegratedServer().getPlayerList().getPlayers().isEmpty())return false;
        if(setup==null){
            setup=mc.getIntegratedServer().addScheduledTask(()->CircuitRuntimeChecks.run(mc.getIntegratedServer().getPlayerList().getPlayers().get(0)));
            return false;
        }
        if(!setup.isDone())return false;
        setup.get();
        if(gallery!=null){
            if(!gallery.tick(mc,output))return false;
            if(etching)return finished();
            setup=mc.getIntegratedServer().addScheduledTask(()->{
                TileEntityConstructor machine=(TileEntityConstructor)mc.getIntegratedServer().getWorld(0).getTileEntity(CircuitRuntimeChecks.ROOT);
                machine.synthesisInventory().extractItem(1,64,false);
                net.minecraft.item.ItemStack battery=new net.minecraft.item.ItemStack(com.vandorlabs.items.ModItems.BATTERY_MODULE);
                com.vandorlabs.rack.ModuleBatteryData.receive(battery,8000,false);
                machine.synthesisInventory().insertItem(2,battery,false);
                machine.synthesisInventory().insertItem(0,new net.minecraft.item.ItemStack(com.vandorlabs.items.ModItems.PROGRAMMABLE_MATTER_INGOT),false);
            });
            gallery=null;etching=true;ticks=0;return false;
        }
        if(++ticks>300)throw new IllegalStateException("Circuit builder sync timeout at "+mc.player.getPosition());
        if(!(mc.world.getTileEntity(CircuitRuntimeChecks.ROOT) instanceof TileEntityConstructor))return false;
        TileEntityConstructor tile=(TileEntityConstructor)mc.world.getTileEntity(CircuitRuntimeChecks.ROOT);
        if(!tile.renderReady()||tile.circuitBoard.empty()||ticks<15)return false;
        if(etching){
            if(!tile.processing()||!tile.working()||tile.buildProgress()<.04)return false;
            gallery=new LiveGallery("circuit-builder",CircuitRuntimeChecks.ROOT);
            gallery.shot("etch",3.5,2.8,3.6,134,36);
            return false;
        }
        if(clicks<2){
            if(mc.playerController.getCurrentGameType()!=net.minecraft.world.GameType.SURVIVAL||mc.player.inventory.currentItem!=0
                    ||mc.player.getHeldItemMainhand().getCount()!=3||Math.abs(mc.player.posX-(tile.getPos().getX()+2.15))>.01)return false;
            if(clicks==1&&tile.circuitBoard.state(255).getBlock()!=net.minecraft.init.Blocks.DIRT)return false;
            net.minecraft.util.math.Vec3d eye=mc.player.getPositionEyes(1);
            net.minecraft.util.math.Vec3d aim=new net.minecraft.util.math.Vec3d(tile.getPos()).addVector(2.203125,1,2.453125).subtract(eye).normalize();
            net.minecraft.util.math.RayTraceResult hit=mc.world.rayTraceBlocks(eye,eye.add(aim.scale(4)));
            CircuitRuntimeChecks.check(hit!=null&&hit.sideHit==net.minecraft.util.EnumFacing.UP,"corner pixel visible from walkable deck");
            CircuitRuntimeChecks.check(mc.playerController.processRightClickBlock(mc.player,mc.world,hit.getBlockPos(),hit.sideHit,hit.hitVec,net.minecraft.util.EnumHand.MAIN_HAND)==net.minecraft.util.EnumActionResult.SUCCESS,"real Survival hotbar click");
            clicks++;return false;
        }
        if(tile.circuitBoard.state(255).getBlock()!=net.minecraft.init.Blocks.AIR)return false;
        CircuitRuntimeChecks.check(mc.player.getHeldItemMainhand().getCount()==3&&mc.world.isAirBlock(tile.cell(2,1,2)),"sample retained and corner deck walkable");
        ImageIO.write(SynthesisTowerLiveChecks.tower(mc,tile,30,145),"png",new File(output,"circuit-builder-assembled.png"));
        GuiSynthesisTower gui=new GuiSynthesisTower(mc.player.inventory,tile);mc.displayGuiScreen(gui);
        SynthesisTowerLiveChecks.captureGui(mc,gui,output,"circuit-builder-dialog.png");
        mc.displayGuiScreen(null);
        gallery=new LiveGallery("circuit-builder",CircuitRuntimeChecks.ROOT);
        for(int stage=1;stage<=3;stage++)gallery.shot("step-"+stage,4.4,3.4,-1.7-stage*8,42,37);
        gallery.shot("step-4",4.4,3.4,-1.7,42,37);
        gallery.shot("plate",9.5,.68,-.3,0,69);
        gallery.shot("pixels",1.5,2.5,3.25,180,62);
        return false;
    }
    private static boolean finished(){
        System.out.println("[vandorlabs] circuit-builder PASS Survival packet place/remove on enlarged corner, clear deck, fabrication chip transfer six mounts passive analog propagation torch chain saved delay and burnout");
        return true;
    }
}
