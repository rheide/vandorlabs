package com.vandorlabs.client;

import com.vandorlabs.circuit.CircuitRuntimeChecks;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.Minecraft;
import java.io.File;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;

final class CircuitBuilderLiveChecks {
    private static Future<?> setup;
    private static int ticks;
    private static LiveGallery gallery;
    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.getIntegratedServer()==null||mc.getIntegratedServer().getPlayerList().getPlayers().isEmpty())return false;
        if(setup==null){
            setup=mc.getIntegratedServer().addScheduledTask(()->CircuitRuntimeChecks.run(mc.getIntegratedServer().getPlayerList().getPlayers().get(0)));
            return false;
        }
        if(!setup.isDone())return false;
        setup.get();
        if(gallery!=null)return gallery.tick(mc,output)&&finished();
        if(++ticks>300)throw new IllegalStateException("Circuit builder sync timeout at "+mc.player.getPosition());
        if(!(mc.world.getTileEntity(CircuitRuntimeChecks.ROOT) instanceof TileEntityConstructor))return false;
        TileEntityConstructor tile=(TileEntityConstructor)mc.world.getTileEntity(CircuitRuntimeChecks.ROOT);
        if(!tile.renderReady()||tile.circuitBoard.empty()||ticks<15)return false;
        ImageIO.write(SynthesisTowerLiveChecks.tower(mc,tile,30,145),"png",new File(output,"circuit-builder-assembled.png"));
        GuiSynthesisTower gui=new GuiSynthesisTower(mc.player.inventory,tile);mc.displayGuiScreen(gui);
        SynthesisTowerLiveChecks.captureGui(mc,gui,output,"circuit-builder-dialog.png");
        mc.displayGuiScreen(null);
        gallery=new LiveGallery("circuit-builder",CircuitRuntimeChecks.ROOT);
        for(int stage=1;stage<=3;stage++)gallery.shot("step-"+stage,4.4,3.4,-1.7-stage*8,42,37);
        gallery.shot("step-4",4.4,3.4,-1.7,42,37);
        gallery.shot("plate",9.5,.68,-.3,0,69);
        gallery.shot("pixels",1.5,1.7,.68,0,69);
        return false;
    }
    private static boolean finished(){
        System.out.println("[vandorlabs] circuit-builder PASS fabrication chip transfer six mounts passive analog propagation torch chain saved delay and burnout");
        return true;
    }
}
