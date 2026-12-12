package com.vandorlabs.client;

import com.vandorlabs.circuit.CircuitRuntimeChecks;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.BlockPos;
import net.minecraft.init.Blocks;
import java.io.File;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;

final class CircuitBuilderLiveChecks {
    private static Future<?> setup;
    private static int ticks,clicks,testButton;
    private static LiveGallery gallery;
    private static boolean etching;
    private static int powerStage;
    private static net.minecraft.tileentity.TileEntity originalDuct;
    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.getIntegratedServer()==null||mc.getIntegratedServer().getPlayerList().getPlayers().isEmpty())return false;
        if(setup==null){
            com.vandorlabs.circuit.CircuitRenderer.checkWorkingSet();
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
                EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                net.minecraft.world.World world=machine.getWorld();
                BlockPos port=machine.synthesisPowerPort(),duct=port.down(),source=duct.down();
                world.setBlockToAir(duct);
                world.setBlockState(source,com.vandorlabs.ports.ResourcePorts.POWER.getDefaultState(),3);
                com.vandorlabs.ports.PowerPortTile supply=(com.vandorlabs.ports.PowerPortTile)world.getTileEntity(source);
                supply.place(EnumFacing.DOWN);
                com.vandorlabs.tiles.DeferredTileLoad.flush(world);
                ItemStack wire=new ItemStack(net.minecraft.item.Item.getByNameOrId("thermaldynamics:duct_0"),1,1);
                actor.setHeldItem(EnumHand.MAIN_HAND,wire);
                CircuitRuntimeChecks.check(wire.onItemUse(actor,world,source,EnumHand.MAIN_HAND,EnumFacing.UP,.5f,1,.5f)==net.minecraft.util.EnumActionResult.SUCCESS,"place actual hardened fluxduct");
                originalDuct=world.getTileEntity(duct);
                CircuitRuntimeChecks.check(!machine.circuitPowered(),"empty connected duct is unpowered");
                supply.getCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY,EnumFacing.DOWN).receiveEnergy(50000,false);
            });
            gallery=null;etching=true;ticks=0;return false;
        }
        if(++ticks>300)throw new IllegalStateException("Circuit builder sync timeout at "+mc.player.getPosition()+" powerStage="+powerStage+" click="+clicks+" mode="+mc.playerController.getCurrentGameType()+" held="+mc.player.getHeldItemMainhand());
        if(!(mc.world.getTileEntity(CircuitRuntimeChecks.ROOT) instanceof TileEntityConstructor))return false;
        TileEntityConstructor tile=(TileEntityConstructor)mc.world.getTileEntity(CircuitRuntimeChecks.ROOT);
        if(((!etching||powerStage!=1)&&!tile.renderReady())||tile.circuitBoard.empty()||ticks<15)return false;
        if(etching){
            if(powerStage<3){
                setup=mc.getIntegratedServer().addScheduledTask(()->{
                    TileEntityConstructor machine=(TileEntityConstructor)mc.getIntegratedServer().getWorld(0).getTileEntity(CircuitRuntimeChecks.ROOT);
                    if(powerStage==0 && machine.circuitPowered()){
                        machine.dismantle();
                        CircuitRuntimeChecks.check(!machine.formed(),"fluxduct machine disassembled");
                        powerStage=1;ticks=0;
                    }else if(powerStage==1 && ticks>20){
                        CircuitRuntimeChecks.check(machine.assemble(),"reform at original fluxduct");
                        machine.synthesisInventory().insertItem(0,new ItemStack(com.vandorlabs.items.ModItems.PROGRAMMABLE_MATTER_INGOT),false);
                        powerStage=2;
                    }else if(powerStage==2 && machine.circuitPowered() && machine.buildProgress()>0){
                        CircuitRuntimeChecks.check(machine.getWorld().getTileEntity(machine.synthesisPowerPort().down())==originalDuct,"same fluxduct resumes powering a print");
                        System.out.println("[vandorlabs] circuit-fluxduct PASS powered after reassembly");
                        powerStage=3;
                    }
                });
                return false;
            }
            if(!tile.processing()||!tile.working()||tile.buildProgress()<.42)return false;
            gallery=new LiveGallery("circuit-builder",CircuitRuntimeChecks.ROOT);
            gallery.shot("etch",3.45,1.45,4.3,143,29);
            return false;
        }
        if(clicks<2){
            if(mc.playerController.getCurrentGameType()!=net.minecraft.world.GameType.SURVIVAL||mc.player.inventory.currentItem!=0
                    ||mc.player.getHeldItemMainhand().getCount()!=3||Math.abs(mc.player.posX-(tile.getPos().getX()+2.15))>.01)return false;
            if(testButton<2){
                if(testButton==1&&!tile.circuitTest.pressed(3))return false;
                clickBoard(mc,com.vandorlabs.circuit.CircuitWorkbench.buttonX(3),1,com.vandorlabs.circuit.CircuitWorkbench.buttonZ(3));
                testButton++;return false;
            }
            if(tile.circuitTest.pressed(3))return false;
            if(clicks==1&&tile.circuitBoard.state(255).getBlock()!=Blocks.DIRT)return false;
            Vec3d eye=mc.player.getPositionEyes(1);
            Vec3d aim=new Vec3d(tile.getPos()).addVector(2.3203125,1,2.6953125).subtract(eye).normalize();
            net.minecraft.util.math.RayTraceResult hit=mc.world.rayTraceBlocks(eye,eye.add(aim.scale(4)));
            CircuitRuntimeChecks.check(hit!=null&&hit.sideHit==EnumFacing.UP,"corner pixel visible from walkable deck");
            CircuitRuntimeChecks.check(mc.playerController.processRightClickBlock(mc.player,mc.world,hit.getBlockPos(),hit.sideHit,hit.hitVec,EnumHand.MAIN_HAND)==net.minecraft.util.EnumActionResult.SUCCESS,"real Survival hotbar click");
            clicks++;return false;
        }
        if(tile.circuitBoard.state(255).getBlock()!=Blocks.AIR)return false;
        CircuitRuntimeChecks.check(mc.player.getHeldItemMainhand().getCount()==3&&mc.world.isAirBlock(tile.cell(2,1,2)),"sample retained and corner deck walkable");
        if(clicks==2){
            clickBoard(mc,1.9921875,1,2.3671875);
            clicks++;
            return false;
        }
        if(clicks==3){
            if(tile.circuitBoard.state(204).getBlock()!=Blocks.DIRT)return false;
            setup=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
                actor.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(Blocks.REDSTONE_TORCH,3));
                actor.inventoryContainer.detectAndSendChanges();
            });
            clicks++;
            return false;
        }
        if(clicks==4){
            if(mc.player.getHeldItemMainhand().getItem()!=net.minecraft.item.Item.getItemFromBlock(Blocks.REDSTONE_TORCH))return false;
            clickBoard(mc,1.9921875,1.053,2.421875);
            clicks++;
            return false;
        }
        CircuitRuntimeChecks.check(tile.circuitBoard.state(204).getBlock()==Blocks.DIRT,"clicking the south face with a torch must preserve the miniature support");
        net.minecraft.block.state.IBlockState mounted=tile.circuitBoard.state(220);
        if(mounted.getBlock()!=Blocks.REDSTONE_TORCH)return false;
        CircuitRuntimeChecks.check(mounted.getValue(net.minecraft.block.BlockTorch.FACING)==EnumFacing.SOUTH,"torch mounted on the visible south face");
        if(clicks==5){
            setup=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                actor.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_SYNTHESIS_TOWER,actor.world,
                        CircuitRuntimeChecks.ROOT.getX(),CircuitRuntimeChecks.ROOT.getY(),CircuitRuntimeChecks.ROOT.getZ());
            });clicks++;return false;
        }
        if(clicks==6){
            if(!(mc.currentScreen instanceof GuiSynthesisTower))return false;
            GuiSynthesisTower screen=(GuiSynthesisTower)mc.currentScreen;
            com.vandorlabs.ui.SynthesisDialog.Layout layout=com.vandorlabs.ui.SynthesisDialog.layout(screen.width,screen.height);
            screen.mouseClicked(screen.dialogLeft()+layout.secondTabX()+8,screen.dialogTop()+39,0);
            screen.mouseClicked(screen.dialogLeft()+19,screen.dialogTop()+82,0);
            for(char key:"Line A".toCharArray())screen.keyTyped(key,0);
            screen.keyTyped('\r',28);
            com.vandorlabs.ui.DialogPage controls=com.vandorlabs.ui.SynthesisDialog.circuitPorts(layout,screen.dialogLeft(),screen.dialogTop());
            for(int side=0;side<2;side++){
                com.vandorlabs.ui.DialogControl port=controls.control(com.vandorlabs.ui.SynthesisDialog.FIRST_PORT+side);
                screen.mouseClicked(port.x+5,port.y+5,side);
            }
            clicks++;return false;
        }
        if(clicks==7){
            if(!tile.circuitBoard.name().endsWith("Line A"))return false;
            if(tile.circuitBoard.port(0)!=com.vandorlabs.circuit.CircuitDesign.Port.INPUT || tile.circuitBoard.port(1)!=com.vandorlabs.circuit.CircuitDesign.Port.MULTIPLEXED)return false;
            GuiSynthesisTower screen=(GuiSynthesisTower)mc.currentScreen;
            SynthesisTowerLiveChecks.captureGui(mc,screen,output,"circuit-builder-port-dialog.png");
            mc.player.closeScreen();clicks++;
            setup=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                BlockPos p=CircuitRuntimeChecks.MUX;
                actor.world.getBlockState(p).getBlock().onBlockActivated(actor.world,p,actor.world.getBlockState(p),actor,EnumHand.MAIN_HAND,EnumFacing.UP,.5f,1,.5f);
            });
            return false;
        }
        if(clicks==8){
            if(!(mc.currentScreen instanceof GuiMultiplexer))return false;
            GuiMultiplexer dialog=(GuiMultiplexer)mc.currentScreen;
            mc.getFramebuffer().bindFramebuffer(true);mc.entityRenderer.setupOverlayRendering();mc.entityRenderer.disableLightmap();
            dialog.drawScreen(-1,-1,0);GL11.glFinish();
            ImageIO.write(net.minecraft.util.ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),
                    "png",new File(output,"multiplexer-dialog.png"));
            dialog.mouseClicked((dialog.width-316)/2+32,(dialog.height-234)/2+39+21*7+4,1);
            clicks++;return false;
        }
        if(clicks==9){
            com.vandorlabs.circuit.MultiplexerTile mux=(com.vandorlabs.circuit.MultiplexerTile)mc.world.getTileEntity(CircuitRuntimeChecks.MUX);
            if(mux.settings.mode[7]!=com.vandorlabs.circuit.MultiplexerTile.RIGHT)return false;
            mc.player.closeScreen();clicks++;
        }
        checkIcon(mc,output,tile.circuitBoard.product());
        ImageIO.write(SynthesisTowerLiveChecks.tower(mc,tile,30,145),"png",new File(output,"circuit-builder-assembled.png"));
        GuiSynthesisTower gui=new GuiSynthesisTower(mc.player.inventory,tile);mc.displayGuiScreen(gui);
        SynthesisTowerLiveChecks.captureGui(mc,gui,output,"circuit-builder-dialog.png");
        mc.displayGuiScreen(null);
        gallery=new LiveGallery("circuit-builder",CircuitRuntimeChecks.ROOT);
        for(int stage=1;stage<=3;stage++)gallery.shot("step-"+stage,4.4,3.4,-1.7-stage*8,42,37);
        gallery.shot("step-4",4.4,3.4,-1.7,42,37);
        gallery.shot("multiplexer",6,-.48,4.06,180,62);
        gallery.shot("plate",9.5,-.35,-.68,0,44);
        gallery.shot("wall-torch",1.98,1.14,3.25,177,58);
        gallery.shot("rear-ports",1.5,-.1,5.5,180,20);
        gallery.shot("pixels",1.5,1.85,3.25,180,61);
        return false;
    }
    private static void clickBoard(Minecraft mc,double x,double y,double z){
        Vec3d eye=mc.player.getPositionEyes(1);
        Vec3d target=new Vec3d(CircuitRuntimeChecks.ROOT).addVector(x,y,z);
        net.minecraft.util.math.RayTraceResult hit=mc.world.rayTraceBlocks(eye,eye.add(target.subtract(eye).normalize().scale(4)));
        CircuitRuntimeChecks.check(hit!=null && hit.sideHit==EnumFacing.UP,"visible board under miniature");
        CircuitRuntimeChecks.check(mc.playerController.processRightClickBlock(mc.player,mc.world,hit.getBlockPos(),hit.sideHit,hit.hitVec,EnumHand.MAIN_HAND)==net.minecraft.util.EnumActionResult.SUCCESS,"board accepted Survival click");
    }
    private static void checkIcon(Minecraft mc,File output,ItemStack stack)throws Exception{
        Framebuffer frame=new Framebuffer(32,32,true);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0,32,32,0,-1000,1000);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        try(TurntableRenderState restore=new TurntableRenderState()){
            frame.bindFramebuffer(true);
            GlStateManager.loadIdentity();
            GlStateManager.clearColor(.1f,.15f,.2f,1);
            GlStateManager.clear(16640);
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack,8,8);
            java.awt.image.BufferedImage icon=net.minecraft.util.ScreenShotHelper.createScreenshot(32,32,frame);
            ImageIO.write(icon,"png",new File(output,"circuit-builder-icon.png"));
            int drawn=0;
            for(int y=0;y<32;y++)for(int x=0;x<32;x++)if(icon.getRGB(x,y)!=icon.getRGB(0,0)){
                CircuitRuntimeChecks.check(x>8&&x<23&&y>8&&y<23,"icon spills into hotbar padding at "+x+","+y);
                drawn++;
            }
            CircuitRuntimeChecks.check(drawn>15,"populated circuit icon visible");
        }finally{
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            frame.deleteFramebuffer();mc.getFramebuffer().bindFramebuffer(true);
        }
    }
    private static boolean finished(){
        System.out.println("[vandorlabs] circuit-builder PASS 32 buttons, wired and channel routing, nested pins, six multiplexer mounts, Survival packet place/remove on enlarged corner, clear deck, fabrication chip transfer six mounts passive analog propagation torch chain saved delay and burnout");
        return true;
    }
}
