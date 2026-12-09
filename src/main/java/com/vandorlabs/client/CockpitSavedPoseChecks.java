package com.vandorlabs.client;

import com.vandorlabs.items.ModItems;
import com.vandorlabs.screen.VehicleStatusLayout;
import com.vandorlabs.tiles.TileEntityCockpit;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleInteraction;
import com.vandorlabs.vehicle.VehicleNetwork;
import com.vandorlabs.vehicle.VehicleRotation;
import com.vandorlabs.vehicle.VehicleStructure;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.network.play.server.SPacketHeldItemChange;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.*;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

/** Uses the projected screen position of the drawn word Park, independent of the control picker. */
final class CockpitSavedPoseChecks {
    private static Future<?> ready;
    private static NBTTagCompound snapshot;
    private static int stage,ticks,slot;
    private static Vec3d feet;
    private static double spawnY,lowestY;
    private static float yaw,pitch;
    private static BlockPos parkedSeat;
    private static boolean explicitPose,nativeLogin;
    private static FontProbe probe;
    private static FontRenderer original;
    private static int seenFrame;

    private static final class FontProbe extends FontRenderer {
        private final FloatBuffer model=BufferUtils.createFloatBuffer(16),projection=BufferUtils.createFloatBuffer(16),pixel=BufferUtils.createFloatBuffer(4);
        private final IntBuffer viewport=BufferUtils.createIntBuffer(16);
        double x,y;
        int draws,hints;
        FontProbe(Minecraft mc){
            super(mc.gameSettings,new ResourceLocation("textures/font/ascii.png"),mc.getTextureManager(),mc.fontRenderer.getUnicodeFlag());
            onResourceManagerReload(mc.getResourceManager());
            setBidiFlag(mc.fontRenderer.getBidiFlag());
        }
        @Override public int drawString(String word,float x,float y,int color,boolean shadow){
            if("Park".equals(word)&&!VehicleRenderPass.shadow()){
                if(shadow)hints++;
                else{
                    model.clear();projection.clear();viewport.clear();pixel.clear();
                    GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX,model);GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX,projection);
                    GL11.glGetInteger(GL11.GL_VIEWPORT,viewport);
                    // Aim at the visible second letter. This samples the font draw in the real instrument renderer.
                    if(GLU.gluProject(x+getCharWidth('P')+2,y+4,0,model,projection,viewport,pixel)&&pixel.get(2)>0&&pixel.get(2)<1){
                        this.x=(pixel.get(0)-viewport.get(0))/viewport.get(2)-.5;
                        this.y=.5-(pixel.get(1)-viewport.get(1))/viewport.get(3);
                        draws++;
                    }
                }
            }
            return original.drawString(word,x,y,color,shadow);
        }
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("cockpit-park "+message);}
    private static void next(){stage++;ticks=0;}
    private static EntityPlayerMP actor(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void held(Minecraft mc,boolean config){
        EntityPlayerMP actor=actor(mc);
        actor.inventory.currentItem=slot;actor.setHeldItem(EnumHand.MAIN_HAND,config?new ItemStack(ModItems.CONFIGURIZER):ItemStack.EMPTY);
        actor.connection.sendPacket(new SPacketHeldItemChange(slot));actor.sendContainerToPlayer(actor.inventoryContainer);
    }
    private static void setup(Minecraft mc){
        WorldServer world=mc.getIntegratedServer().getWorld(0);
        EntityPlayerMP actor=actor(mc);
        actor.setGameType(GameType.CREATIVE);
        actor.capabilities.isFlying=true;actor.sendPlayerAbilities();held(mc,false);
        if(nativeLogin){
            require(actor.getRidingEntity() instanceof EntityGroundVehicle,"native login did not restore the mounted craft");
            EntityGroundVehicle craft=(EntityGroundVehicle)actor.getRidingEntity();
            require(craft.getUniqueID().equals(snapshot.getCompoundTag("Entity").getUniqueId("UUID")),"native login restored a different craft");
            require(craft.hover&&actor.getPositionVector().squareDistanceTo(feet)<.01,"native login changed the saved pilot pose");
            spawnY=lowestY=snapshot.getCompoundTag("Entity").getTagList("Pos",6).getDoubleAt(1);
            System.out.println("[vandorlabs][reprolab] using native login rider and saved runway");
            return;
        }
        world.setTotalWorldTime(snapshot.hasKey("WorldTime")?snapshot.getLong("WorldTime"):8000000);
        EntityGroundVehicle craft=new EntityGroundVehicle(world);
        if(explicitPose)craft.readFromNBT(snapshot.getCompoundTag("Entity"));
        else{
            craft.install(VehicleStructure.read(snapshot.getCompoundTag("Craft")));
            if(CockpitRunwayFlightChecks.ENABLED)craft.setPosition(-183,103,-191);else craft.setPosition(90,120,90);
            craft.hoverTarget=craft.posY;craft.hover=true;craft.view.hover=true;craft.rotationYaw=165.92F;
        }
        if(CockpitRunwayFlightChecks.ENABLED)CockpitRunwayFlightChecks.prepare(world);
        spawnY=lowestY=craft.posY;
        actor.dismountRidingEntity();
        Vec3d spawn=explicitPose?feet:craft.getPositionVector();
        actor.connection.setPlayerLocation(spawn.x,spawn.y,spawn.z,yaw,pitch);
        require(world.spawnEntity(craft)&&craft.board(actor,craft.structure.seat),"could not board pilot");
        craft.updatePassenger(actor);actor.connection.setPlayerLocation(actor.posX,actor.posY,actor.posZ,yaw,pitch);
        if(!explicitPose)feet=actor.getPositionVector();
    }
    private static boolean mouseUse(Minecraft mc)throws Exception{
        MouseEvent click=new MouseEvent();
        java.lang.reflect.Field button=MouseEvent.class.getDeclaredField("button"),down=MouseEvent.class.getDeclaredField("buttonstate");
        button.setAccessible(true);down.setAccessible(true);
        button.setInt(click,mc.gameSettings.keyBindUseItem.getKeyCode()+100);down.setBoolean(click,true);
        MinecraftForge.EVENT_BUS.post(click);
        return click.isCanceled();
    }
    static void pressUse(Minecraft mc)throws Exception{
        require(mouseUse(mc),"physical use did not select a carried part");
    }
    private static void shot(Minecraft mc,File dir,String name)throws IOException{
        ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),"png",new File(dir,name+".png"));
    }
    private static String denial(Minecraft mc)throws Exception{
        List<?> lines=(List<?>)ReflectionHelper.findField(GuiNewChat.class,"chatLines","field_146252_h").get(mc.ingameGUI.getChatGUI());
        for(Object entry:lines){
            net.minecraft.util.text.ITextComponent message=((ChatLine)entry).getChatComponent();
            String full=message.getStyle().getHoverEvent()==null?message.getUnformattedText():message.getStyle().getHoverEvent().getValue().getUnformattedText();
            if(full.contains("within 3 blocks")||full.contains("landing surface")||full.contains("landing gear"))return full;
        }
        return "";
    }
    private static boolean aimAtPaint(Minecraft mc){
        if(probe.draws-seenFrame<3)return false;
        seenFrame=probe.draws;
        double x=probe.x,y=probe.y;
        // Move the mouse toward actual framebuffer pixels and wait for the next rendered view.
        if(Math.abs(x)*mc.displayWidth>2||Math.abs(y)*mc.displayHeight>2){
            double vertical=2*Math.tan(Math.toRadians(mc.gameSettings.fovSetting)/2);
            double dx=Math.toDegrees(Math.atan(x*vertical*mc.displayWidth/mc.displayHeight));
            double dy=Math.toDegrees(Math.atan(y*vertical));
            mc.player.rotationYaw+=MathHelper.clamp(dx*.65/Math.max(.35,Math.cos(Math.toRadians(mc.player.rotationPitch))),-30,30);
            mc.player.rotationPitch=MathHelper.clamp(mc.player.rotationPitch+(float)MathHelper.clamp(dy*.65,-20,20),-89,89);
            probe.hints=0;return false;
        }
        require(VehicleInteraction.seatedMode(mc.player)==VehicleStatusLayout.PARK,"rendered Park text and physical picker disagree at "+x+","+y);
        return probe.hints>=2;
    }
    private static void land(Minecraft mc){
        EntityPlayerMP player=actor(mc);
        EntityGroundVehicle craft=(EntityGroundVehicle)player.getRidingEntity();
        WorldServer world=player.getServerWorld();BlockPos base=new BlockPos(craft.posX,craft.posY,craft.posZ);
        for(BlockPos floor:BlockPos.getAllInBox(base.add(-3,-1,-3),base.add((int)craft.structure.bounds.maxX+3,-1,(int)craft.structure.bounds.maxZ+3)))
            world.setBlockState(floor,Blocks.CONCRETE.getDefaultState(),2);
        craft.stopForParking();craft.rotationYaw=180;craft.setPosition(base.getX(),base.getY(),base.getZ());craft.hoverTarget=craft.posY;
        craft.updatePassenger(player);VehicleNetwork.state(craft);
        VehicleRotation.Plan plan=VehicleRotation.plan(craft);parkedSeat=plan.origin.add(plan.structure.seat);
    }
    static boolean tick(Minecraft mc,File dir)throws Exception{
        if(mc.world==null||mc.player==null||mc.getIntegratedServer()==null)return false;
        mc.gameSettings.pauseOnLostFocus=false;
        if(++ticks>500&&stage!=10)throw new IllegalStateException("cockpit-park stage="+stage+" slot="+mc.player.inventory.currentItem+" held="+mc.player.getHeldItemMainhand()+" pos="+mc.player.getPositionVector()+" look="+mc.player.rotationYaw+"/"+mc.player.rotationPitch+" screen="+mc.currentScreen+" projected="+(probe==null?"none":probe.x+"/"+probe.y+" draws="+probe.draws+" hud="+probe.hints));
        if(stage==0){
            String path=System.getenv("VANDOR_LABS_TEST_COCKPIT_POSE");
            try(InputStream in=path==null?CockpitSavedPoseChecks.class.getResourceAsStream("/assets/vandorlabs/fixtures/cockpit-right-panel.nbt"):new FileInputStream(path)){
                snapshot=CompressedStreamTools.readCompressed(in);
            }
            explicitPose=snapshot.hasKey("PlayerPos");
            nativeLogin=explicitPose&&!System.getProperty("vandorlabs.testWorldName","").isEmpty();
            NBTTagList p=snapshot.getTagList("PlayerPos",6),r=snapshot.getTagList("PlayerRotation",5);
            if(explicitPose)feet=new Vec3d(p.getDoubleAt(0),p.getDoubleAt(1),p.getDoubleAt(2));
            yaw=explicitPose?r.getFloatAt(0):74;pitch=explicitPose?r.getFloatAt(1):49;
            slot=snapshot.hasKey("SelectedSlot")?snapshot.getInteger("SelectedSlot"):3;
            mc.gameSettings.fovSetting=95;mc.gameSettings.guiScale=3;mc.gameSettings.hideGUI=false;mc.gameSettings.thirdPersonView=0;
            original=mc.fontRenderer;probe=new FontProbe(mc);mc.fontRenderer=probe;
            ready=mc.getIntegratedServer().addScheduledTask(()->setup(mc));next();return false;
        }
        if(ready!=null){if(!ready.isDone())return false;ready.get();ready=null;}
        if(stage==1){
            if(mc.player.getRidingEntity() instanceof EntityGroundVehicle){
                EntityGroundVehicle mounted=(EntityGroundVehicle)mc.player.getRidingEntity();
                lowestY=Math.min(lowestY,mounted.posY);
            }
            if(!(mc.player.getRidingEntity() instanceof EntityGroundVehicle)||mc.player.inventory.currentItem!=slot||!mc.player.getHeldItemMainhand().isEmpty()
                    ||mc.playerController.getCurrentGameType()!=GameType.CREATIVE||mc.currentScreen!=null||ticks<65)return false;
            if(((EntityGroundVehicle)mc.player.getRidingEntity()).view==null)return false;
            // The spawn packet precedes the mode snapshot. Wait until local prediction and the rider agree with the saved position.
            if(mc.player.getPositionVector().squareDistanceTo(feet)>.01)return false;
            double drop=spawnY-lowestY;
            System.out.println("[vandorlabs][reprolab] restored Hover mount warmup maximum drop="+drop);
            require(drop<.25,"restored Hover mount fell "+drop+" blocks below its stationary spawn during mode synchronization");
            if(nativeLogin)require(Math.abs(MathHelper.wrapDegrees(mc.player.rotationYaw-yaw))<.1&&Math.abs(mc.player.rotationPitch-pitch)<.1,
                    "native login camera "+mc.player.rotationYaw+"/"+mc.player.rotationPitch+" differs from saved "+yaw+"/"+pitch);
            else{mc.player.rotationYaw=mc.player.prevRotationYaw=yaw;mc.player.rotationPitch=mc.player.prevRotationPitch=pitch;}
            next();return false;
        }
        if(stage==2&&ticks>=18){
            shot(mc,dir,"cockpit-saved-ray");
            VehicleInteraction.Target target=VehicleInteraction.pointed(mc.player);
            int mode=VehicleInteraction.seatedMode(mc.player);
            boolean used=mouseUse(mc);
            System.out.println("[vandorlabs][reprolab] recorded pose "+mc.player.getPositionVector()+" yaw="+mc.player.rotationYaw+" pitch="+mc.player.rotationPitch
                    +" slot="+slot+" mode="+mode+" target="+(target==null?"none":target.hit.action+" at "+target.hit.cell.pos)+" handled="+used);
            if(mode>=0)require(used,"rendered recorded control dropped the mouse click");
            next();return false;
        }
        if(stage==3&&ticks>=16){
            require(mc.currentScreen==null,"a pilot's ordinary click opened settings");
            // The recording may look away from the cockpit. Return to the ordinary forward view
            // only after photographing and clicking that recorded gaze. The touch target is
            // located exclusively from the subsequent font draws.
            EntityGroundVehicle craft=(EntityGroundVehicle)mc.player.getRidingEntity();
            mc.player.rotationYaw=mc.player.prevRotationYaw=craft.rotationYaw-92;
            mc.player.rotationPitch=mc.player.prevRotationPitch=49;
            ready=mc.getIntegratedServer().addScheduledTask(()->held(mc,true));next();return false;
        }
        if(stage==4&&ticks>=5&&mc.player.getHeldItemMainhand().getItem()==ModItems.CONFIGURIZER){
            pressUse(mc);next();return false;
        }
        if(stage==5&&mc.currentScreen instanceof GuiCockpit){
            mc.player.closeScreen();ready=mc.getIntegratedServer().addScheduledTask(()->held(mc,false));next();return false;
        }
        if(stage==6&&mc.currentScreen==null&&mc.player.getHeldItemMainhand().isEmpty()&&aimAtPaint(mc)){
            mc.ingameGUI.getChatGUI().clearChatMessages(true);shot(mc,dir,"cockpit-park-airborne-target");
            pressUse(mc);next();return false;
        }
        if(stage==7&&ticks>=14&&!denial(mc).isEmpty()){
            require(mc.currentScreen==null,"airborne Park opened a dialog");
            System.out.println("[vandorlabs][reprolab] physical Park denial: "+denial(mc));
            shot(mc,dir,"cockpit-park-airborne-denial");mc.ingameGUI.getChatGUI().clearChatMessages(true);
            if(CockpitRunwayFlightChecks.ENABLED){stage=10;ticks=0;}
            else{ready=mc.getIntegratedServer().addScheduledTask(()->land(mc));next();}
            return false;
        }
        if(stage==10&&CockpitRunwayFlightChecks.fly(mc)){
            EntityGroundVehicle craft=(EntityGroundVehicle)mc.player.getRidingEntity();
            mc.player.rotationYaw=mc.player.prevRotationYaw=craft.rotationYaw-92;
            mc.player.rotationPitch=mc.player.prevRotationPitch=49;
            ready=mc.getIntegratedServer().addScheduledTask(()->{parkedSeat=CockpitRunwayFlightChecks.checkLanding(actor(mc));});
            stage=8;ticks=0;return false;
        }
        if(stage==8&&ticks>25&&mc.player.getRidingEntity() instanceof EntityGroundVehicle&&aimAtPaint(mc)){
            shot(mc,dir,"cockpit-park-ground-target");pressUse(mc);next();return false;
        }
        if(stage==9&&mc.world.getTileEntity(parkedSeat) instanceof TileEntityCockpit&&!(mc.player.getRidingEntity() instanceof EntityGroundVehicle)){
            require(mc.currentScreen==null,"Park opened cockpit settings");
            if(CockpitRunwayFlightChecks.ENABLED)ready=mc.getIntegratedServer().addScheduledTask(()->CockpitRunwayFlightChecks.checkBlocks(actor(mc).getServerWorld()));
            stage=11;return false;
        }
        if(stage==11){
            mc.fontRenderer=original;
            System.out.println("[vandorlabs][reprolab] cockpit-park PASS saved gaze, explicit settings, rendered Park crosshair, airborne denial, concrete Park conversion");
            return true;
        }
        return false;
    }
}
