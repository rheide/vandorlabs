package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.client.NativeScreenScreen;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.screen.VehicleInstrument;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="vandorlabs")
public final class NativeStationarySplitPlayerChecks {
    static final String PROPERTY="vandorlabs.stationarySplitCheck", COLD="vandorlabs.stationarySplitCold";
    static final String MARKER="[vandorlabs][stationary-split-player]";
    private static final BlockPos ROOT=new BlockPos(8,97,8);
    private static final Vec3 ACTOR=new Vec3(8.5,96,5.7);
    private static final Vec3 TARGET=Vec3.atCenterOf(ROOT).add(0,0,-.49);
    private static final int TOP=VehicleInstrument.RESERVES.choice, BOTTOM=VehicleInstrument.COMPASS.choice;
    private static ServerPlayer actor;
    private static int lastMenu=-1, opens;
    private static boolean complete;

    private static boolean enabled(){return Boolean.getBoolean(PROPERTY);}
    private static boolean cold(){return Boolean.getBoolean(COLD);}
    private static String phase(){return cold()?"cold restart":"initial configure and reopen";}

    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent event){
        if(!enabled()||!(event.getEntity() instanceof ServerPlayer player))return;
        actor=player;
        var world=player.serverLevel();
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,player.getServer());
        world.setDayTime(6000);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected=0;
        player.connection.teleport(ACTOR.x,ACTOR.y,ACTOR.z,0,0);
        if(!cold()){
            for(var at:BlockPos.betweenClosed(ROOT.offset(-3,-2,-5),ROOT.offset(3,2,3)))
                world.setBlockAndUpdate(at,(at.getY()==95||at.equals(ROOT.below())?Blocks.STONE:Blocks.AIR).defaultBlockState());
            var screen=new ItemStack(NativeScreenRegistrations.ITEMS.get(ScreenFamily.SCREEN).get());
            player.setItemInHand(InteractionHand.MAIN_HAND,screen);
            var support=ROOT.below();
            var hit=new BlockHitResult(Vec3.atCenterOf(support).add(0,.5,0),Direction.UP,support,false);
            need(screen.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction(),"regular full Viewscreen placement");
        }
        need(world.getBlockEntity(ROOT) instanceof NativeScreenEntity screen&&screen.family()==ScreenFamily.SCREEN
                &&screen.getBlockState().getValue(NativeScreenBlock.FACING)==Direction.NORTH,"installed full screen faces the player");
        if(cold())need(configured((NativeScreenEntity)world.getBlockEntity(ROOT)),"the saved halves load from disk");
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
        player.inventoryMenu.broadcastChanges();
    }

    @SubscribeEvent public static void server(ServerTickEvent.Post event){
        if(!enabled()||actor==null||complete)return;
        if(actor.containerMenu instanceof NativeScreenMenu menu&&menu.hostPos().equals(ROOT)){
            if(lastMenu!=menu.containerId){lastMenu=menu.containerId;opens++;}
            return;
        }
        if(opens<(cold()?1:2))return;
        var screen=(NativeScreenEntity)actor.serverLevel().getBlockEntity(ROOT);
        need(configured(screen),"authoritative full Screen preserves both selected instruments");
        var data=screen.saveWithoutMetadata(actor.serverLevel().registryAccess());
        need(data.getBoolean("DisplaySplit")&&data.getInt("DisplaySplitTop")==TOP&&data.getInt("DisplaySplitBottom")==BOTTOM,
                "exact signed instrument choices in the save fields");
        complete=true;
        System.out.println(MARKER+" server PASS "+phase()+" with two saved signed choices");
    }

    private static boolean configured(NativeScreenEntity screen){
        if(screen==null||screen.inert())return false;
        var frame=screen.visual().frames();
        return frame.split&&frame.splitTop==TOP&&frame.splitBottom==BOTTOM;
    }

    private static void need(boolean pass,String detail){
        if(!pass)throw new IllegalStateException("Stationary split Screen "+phase()+": "+detail);
    }

    @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
    public static final class Client{
        private static int stage,ticks,frames;
        private static boolean capture, captured;

        @SubscribeEvent public static void tick(ClientTickEvent.Post event){
            if(!enabled())return;
            var game=Minecraft.getInstance();
            if(game.screen instanceof AccessibilityOnboardingScreen onboarding){onboarding.onClose();return;}
            if(game.player==null||game.level==null||game.gameMode==null||game.getOverlay()!=null)return;
            var p=game.player;
            var screen=game.level.getBlockEntity(ROOT) instanceof NativeScreenEntity installed?installed:null;
            need(++ticks<1100,"stage="+stage+" gameMode="+game.gameMode.getPlayerMode()+" hotbar="+p.getInventory().selected
                    +" held="+p.getMainHandItem()+" position="+p.position()+" menu="+game.screen
                    +" frames="+(screen==null?"no owner":screen.visual().frames().splitTop+"/"+screen.visual().frames().splitBottom));
            game.getToasts().clear();
            frames++;
            switch(stage){
                case 0 -> {
                    if(game.screen!=null){frames=0;return;}
                    if(frames<15||screen==null||game.gameMode.getPlayerMode()!=GameType.SURVIVAL
                            ||p.position().distanceToSqr(ACTOR)>.01||p.getInventory().selected!=0
                            ||!p.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get()))return;
                    if(cold()&&!configured(screen))return;
                    aim(game);
                    next(1);
                }
                case 1 -> {
                    if(frames<5)return;
                    open(game);
                    next(2);
                }
                case 2 -> {
                    if(!(game.screen instanceof NativeScreenScreen editor))return;
                    need(editor.getMenu().hostPos().equals(ROOT),"Configurizer opens the real placed Screen");
                    if(cold())readPicks(editor);
                    else configure(editor);
                    editor.onClose();
                    next(3);
                }
                case 3 -> {
                    if(game.screen!=null||!configured(screen))return;
                    game.options.hideGui=true;
                    aim(game);
                    capture=true;captured=false;
                    next(4);
                }
                case 4 -> {
                    if(!captured)return;
                    game.options.hideGui=false;
                    if(cold()){next(7);return;}
                    aim(game);
                    next(5);
                }
                case 5 -> {
                    if(frames<5)return;
                    open(game);
                    next(6);
                }
                case 6 -> {
                    if(!(game.screen instanceof NativeScreenScreen editor))return;
                    readPicks(editor);
                    editor.onClose();
                    next(7);
                }
                case 7 -> {
                    if(game.screen!=null||frames<15)return;
                    System.out.println(MARKER+" client PASS real Frame buttons, retained picks and separately rendered halves after "+phase());
                    game.stop();
                    next(8);
                }
                default -> {}
            }
        }

        private static void configure(NativeScreenScreen editor){
            click(editor,93);
            need(editor.button(3007).getMessage().getString().endsWith("Off"),"default split state");
            click(editor,3007);
            click(editor,3003);
            click(editor,119);
            click(editor,3600-TOP);
            click(editor,3004);
            click(editor,119);
            click(editor,3600-BOTTOM);
        }

        private static void readPicks(NativeScreenScreen editor){
            click(editor,93);
            need(editor.button(3007).getMessage().getString().endsWith("On"),"Split remains enabled");
            click(editor,3003);
            click(editor,119);
            need(!editor.button(3600-TOP).active&&editor.button(3600-BOTTOM).active,"Top keeps Fuel and Battery");
            click(editor,93);
            click(editor,3004);
            click(editor,119);
            need(!editor.button(3600-BOTTOM).active&&editor.button(3600-TOP).active,"Bottom keeps Compass");
        }

        private static void click(NativeScreenScreen editor,int id){
            var button=editor.button(id);
            need(button!=null&&button.visible&&button.active,"available Frame control "+id+" on page "+editor.page());
            need(editor.mouseClicked(button.getX()+button.getWidth()/2D,button.getY()+button.getHeight()/2D,0),"ordinary click control "+id);
        }

        private static void open(Minecraft game){
            game.gameRenderer.pick(1);
            need(game.hitResult instanceof BlockHitResult hit&&hit.getBlockPos().equals(ROOT),"camera hits the actual Viewscreen");
            game.gameMode.useItemOn(game.player,InteractionHand.MAIN_HAND,(BlockHitResult)game.hitResult);
        }

        private static void aim(Minecraft game){
            var p=game.player;
            var ray=TARGET.subtract(p.getEyePosition());
            float yaw=(float)-Math.toDegrees(Math.atan2(ray.x,ray.z)),pitch=(float)-Math.toDegrees(Math.atan2(ray.y,ray.horizontalDistance()));
            p.setYRot(yaw);p.setYHeadRot(yaw);p.setXRot(pitch);
            p.connection.send(new ServerboundMovePlayerPacket.Rot(yaw,pitch,p.onGround()));
        }

        private static void next(int value){stage=value;frames=0;}

        @SubscribeEvent public static void frame(RenderFrameEvent.Post event) throws IOException{
            if(!enabled()||!capture||frames<12)return;
            var game=Minecraft.getInstance();
            if(game.screen!=null||game.getOverlay()!=null)return;
            capture=false;
            try(var image=Screenshot.takeScreenshot(game.getMainRenderTarget())){
                image.writeToFile(game.gameDirectory.toPath().resolve(cold()?"split-instruments-cold.png":"split-instruments.png"));
                int cx=image.getWidth()/2,cy=image.getHeight()/2;
                int upperBar=0,lowerBar=0,upperNeedle=0,lowerNeedle=0;
                for(int y=cy-135;y<cy+135;y++)for(int x=cx-130;x<cx+130;x++){
                    int abgr=image.getPixelRGBA(x,y);
                    int r=abgr&255,g=abgr>>>8&255,b=abgr>>>16&255;
                    boolean reserve=Math.abs(r-0x32)<=3&&Math.abs(g-0x44)<=3&&Math.abs(b-0x4f)<=3;
                    boolean compass=r>=232&&g>=166&&g<=204&&b>=59&&b<=107;
                    if(y<cy){if(reserve)upperBar++;if(compass)upperNeedle++;}
                    else{if(reserve)lowerBar++;if(compass)lowerNeedle++;}
                }
                need(upperBar>40&&lowerNeedle>8&&lowerBar<upperBar/4&&upperNeedle<lowerNeedle/4,
                        "Fuel/Battery bars in Top and Compass needle in Bottom, pixels "
                                +upperBar+"/"+lowerBar+" and "+upperNeedle+"/"+lowerNeedle);
            }
            captured=true;
        }
    }
}
