package com.vandorlabs.neoforge.screen;

import com.vandorlabs.ui.RedstoneRowsLayout;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.client.NativeScreenScreen;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.ui.ScreenEditorDialog;
import com.vandorlabs.redstone.ChannelList;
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
    private static final int TOP_CHANNEL=83121, BOTTOM_CHANNEL=83122;
    private static boolean complete, armed, clicked;

    private static boolean enabled(){return Boolean.getBoolean(PROPERTY);}
    private static boolean rows(){return Boolean.getBoolean("vandorlabs.stationarySplitRows");}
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
        var screen=(NativeScreenEntity)actor.serverLevel().getBlockEntity(ROOT);
        if(rows()){
            checkRows(screen);
            return;
        }
        if(opens<(cold()?1:2))return;
        need(configured(screen),"authoritative full Screen preserves both selected instruments");
        var data=screen.saveWithoutMetadata(actor.serverLevel().registryAccess());
        need(data.getBoolean("DisplaySplit")&&data.getInt("DisplaySplitTop")==TOP&&data.getInt("DisplaySplitBottom")==BOTTOM,
                "exact signed instrument choices in the save fields");
        complete=true;
        System.out.println(MARKER+" server PASS "+phase()+" with two saved signed choices");
    }

    private static void checkRows(NativeScreenEntity screen){
        if(opens<1)return;
        need(configured(screen),"both half choices and their own row settings reached the authority, top="
                +screen.visual().frames().splitTop+" "+screen.controls(NativeScreenSplitRows.TOP)
                +", bottom="+screen.visual().frames().splitBottom+" "+screen.controls(NativeScreenSplitRows.BOTTOM));
        if(!armed){
            actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            actor.inventoryMenu.broadcastChanges();
            armed=true;
            return;
        }
        var world=actor.serverLevel();
        int top=NativeRedstoneChannels.level(world,ROOT,TOP_CHANNEL);
        int bottom=NativeRedstoneChannels.level(world,ROOT,BOTTOM_CHANNEL);
        if(!clicked){
            if(top!=15||bottom!=10)return;
            actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
            actor.inventoryMenu.broadcastChanges();
            clicked=true;
            return;
        }
        if(opens<2)return;
        var data=screen.saveWithoutMetadata(world.registryAccess());
        var picked=NativeScreenItemSettings.choices(screen,world.registryAccess());
        com.vandorlabs.neoforge.vehicle.NativeSplitScreenVehicleChecks.check(screen,data,TOP_CHANNEL,BOTTOM_CHANNEL);
        need(data.getInt("DisplaySplitTop")==FrameSettings.SPLIT_REDSTONE
                &&data.getInt("DisplaySplitBottom")==FrameSettings.SPLIT_REDSTONE,"both signed Redstone choices are saved");
        for(int slot=NativeScreenSplitRows.TOP;slot<=NativeScreenSplitRows.BOTTOM;slot++){
            var key=NativeScreenSplitRows.key(slot);
            var saved=NativeScreenControls.read(data.getCompound(key),4).rows().getFirst();
            var copy=NativeScreenControls.read(picked.getCompound(key),4).rows().getFirst();
            int channel=slot==NativeScreenSplitRows.TOP?TOP_CHANNEL:BOTTOM_CHANNEL;
            need(saved.latchedLevel(channel)==(slot==NativeScreenSplitRows.TOP?15:10),"latched level survives capture for slot "+slot);
            need(copy.channels().equals(ChannelList.of(channel))&&copy.latchedLevel(channel)==0,"pick retains choices and clears active ownership for slot "+slot);
        }
        var frame=screen.visual().frames();
        var disabled=new FrameSettings(frame.front,frame.interior,frame.exterior,frame.artworkVersion,
                frame.splitTop,frame.splitBottom,frame.tile,frame.displayFit,false,frame.bare);
        need(screen.applyFrames(new NativeScreenFrameEdit(disabled))&&NativeRedstoneChannels.level(world,ROOT,TOP_CHANNEL)==0
                &&NativeRedstoneChannels.level(world,ROOT,BOTTOM_CHANNEL)==0,"turning Split off withdraws both output sources");
        need(screen.applyFrames(new NativeScreenFrameEdit(frame))&&NativeRedstoneChannels.level(world,ROOT,TOP_CHANNEL)==15
                &&NativeRedstoneChannels.level(world,ROOT,BOTTOM_CHANNEL)==10,"turning Split back on restores both saved sources");
        complete=true;
        System.out.println(MARKER+" server PASS split Redstone banks, exact saves, and publication");
    }

    private static boolean configured(NativeScreenEntity screen){
        if(screen==null||screen.inert())return false;
        var frame=screen.visual().frames();
        if(!rows())return frame.split&&frame.splitTop==TOP&&frame.splitBottom==BOTTOM;
        return frame.split&&frame.splitTop==FrameSettings.SPLIT_REDSTONE&&frame.splitBottom==FrameSettings.SPLIT_REDSTONE
                &&screen.controls(NativeScreenSplitRows.TOP).rows().size()==1
                &&screen.controls(NativeScreenSplitRows.BOTTOM).rows().size()==1
                &&screen.controls(NativeScreenSplitRows.TOP).rows().getFirst().label().equals("Upper toggle")
                &&screen.controls(NativeScreenSplitRows.BOTTOM).rows().getFirst().label().equals("Lower");
    }

    private static void need(boolean pass,String detail){
        if(!pass)throw new IllegalStateException("Stationary split Screen "+phase()+": "+detail);
    }

    @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
    public static final class Client{
        private static int stage,ticks,frames;
        private static boolean capture, captured;
        private static String menuShot;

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
                    game.options.guiScale().set(3);
                    game.resizeDisplay();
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
                    else if(rows())configureRows(editor);
                    else {
                        click(editor,93);
                        menuShot="split-frame-editor.png";
                        next(14);return;
                    }
                    editor.onClose();
                    next(3);
                }
                case 3 -> {
                    if(game.screen!=null||!configured(screen))return;
                    if(rows()){next(9);return;}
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
                    if(rows())readRows(editor);else readPicks(editor);
                    editor.onClose();
                    next(7);
                }
                case 7 -> {
                    if(game.screen!=null||frames<15)return;
                    System.out.println(MARKER+" client PASS "+(rows()?"actual split Redstone picker, separate physical clicks and retained rows":"real Frame buttons, retained picks and separately rendered halves after "+phase()));
                    game.stop();
                    next(8);
                }
                case 9 -> {
                    if(!p.getMainHandItem().isEmpty())return;
                    aimRow(game,64,12);next(10);
                }
                case 10 -> {
                    if(frames<5)return;
                    open(game);next(11);
                }
                case 11 -> {
                    if(!screen.controls(NativeScreenSplitRows.TOP).rows().getFirst().active(game.level.getGameTime()))return;
                    aimRow(game,97,76);next(12);
                }
                case 12 -> {
                    if(frames<5)return;
                    open(game);next(13);
                }
                case 13 -> {
                    if(!p.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())
                            ||screen.controls(NativeScreenSplitRows.BOTTOM).rows().getFirst().level()!=10)return;
                    game.options.hideGui=true;aim(game);capture=true;captured=false;next(4);
                }
                case 14 -> {
                    if(menuShot!=null||!(game.screen instanceof NativeScreenScreen editor))return;
                    configure(editor);
                    revealPick(editor);
                    menuShot="split-display-bottom-editor.png";
                    next(15);
                }
                case 15 -> {
                    if(menuShot!=null||!(game.screen instanceof NativeScreenScreen editor))return;
                    splitSide(editor,ScreenEditorDialog.SPLIT_TOP);
                    revealPick(editor);
                    menuShot="split-display-top-editor.png";
                    next(16);
                }
                case 16 -> {
                    if(menuShot!=null||!(game.screen instanceof NativeScreenScreen editor))return;
                    editor.onClose();
                    next(3);
                }
                default -> {}
            }
        }

        private static void configure(NativeScreenScreen editor){
            if(editor.page()!=3)click(editor,93);
            need(editor.button(ScreenEditorDialog.FRAME_TEXTURE)!=null&&editor.button(ScreenEditorDialog.FRAME_FRONT)!=null
                    &&editor.button(ScreenEditorDialog.SPLIT_DISPLAY)==null,"Frame shows only its own texture and framing options");
            click(editor,90);
            need(editor.button(ScreenEditorDialog.SPLIT_DISPLAY).getMessage().getString().endsWith("Off"),"default split state");
            click(editor,ScreenEditorDialog.SPLIT_DISPLAY);
            pick(editor,ScreenEditorDialog.SPLIT_TOP,TOP,VehicleInstrument.forChoice(TOP).label+" (Half)");
            pick(editor,ScreenEditorDialog.SPLIT_BOTTOM,BOTTOM,VehicleInstrument.forChoice(BOTTOM).label+" (Half)");
        }

        private static void configureRows(NativeScreenScreen editor){
            displays(editor);
            click(editor,ScreenEditorDialog.SPLIT_DISPLAY);
            pickRows(editor,ScreenEditorDialog.SPLIT_TOP);
            click(editor,RedstoneRowsLayout.ADD);
            editor.rowLabel().setValue("Upper toggle");
            editor.rowChannels().setValue(Integer.toString(TOP_CHANNEL));
            click(editor,580);
            pickRows(editor,ScreenEditorDialog.SPLIT_BOTTOM);
            click(editor,RedstoneRowsLayout.ADD);
            editor.rowLabel().setValue("Lower");
            editor.rowChannels().setValue(Integer.toString(BOTTOM_CHANNEL));
            click(editor,RedstoneRowsLayout.TYPE);
            click(editor,580);
        }

        private static void readRows(NativeScreenScreen editor){
            displays(editor);
            pickRows(editor,ScreenEditorDialog.SPLIT_TOP);
            need(editor.rowLabel().getValue().equals("Upper toggle")&&editor.rowChannels().getValue().equals(Integer.toString(TOP_CHANNEL)),
                    "Top reopens its own row and channel");
            click(editor,580);
            pickRows(editor,ScreenEditorDialog.SPLIT_BOTTOM);
            need(editor.rowLabel().getValue().equals("Lower")&&editor.rowChannels().getValue().equals(Integer.toString(BOTTOM_CHANNEL)),
                    "Bottom reopens its own row and channel");
            click(editor,580);
        }

        private static void displays(NativeScreenScreen editor){
            if(editor.page()!=0)click(editor,90);
        }
        private static void splitSide(NativeScreenScreen editor,int half){
            if(editor.button(half).active)click(editor,half);
        }
        private static void revealPick(NativeScreenScreen editor){
            var picker=editor.activePicker();
            picker.searchField().setValue("");
            picker.select(picker.selected(),true);
        }

        private static void pickRows(NativeScreenScreen editor,int half){
            pick(editor,half,FrameSettings.SPLIT_REDSTONE,"Redstone (Half)");
            need(editor.page()==5,"material click opens the selected row editor");
        }

        private static void pick(NativeScreenScreen editor,int half,int choice,String caption){
            splitSide(editor,half);
            var picker=editor.activePicker();
            picker.searchField().setValue(caption);
            int row=picker.rows().indexOf(choice)-picker.scroll();
            need(row>=0&&row<picker.visible(),caption+" appears in the split artwork list");
            need(editor.mouseClicked(editor.panel().listX+30,picker.top()+22*row+11,0),"actual "+caption+" choice");
        }

        private static void readPicks(NativeScreenScreen editor){
            displays(editor);
            need(editor.button(ScreenEditorDialog.SPLIT_DISPLAY).getMessage().getString().endsWith("On"),"Split remains enabled");
            splitSide(editor,ScreenEditorDialog.SPLIT_TOP);
            need(editor.activePicker().selected()==TOP,"Top keeps Fuel and Battery");
            splitSide(editor,ScreenEditorDialog.SPLIT_BOTTOM);
            need(editor.activePicker().selected()==BOTTOM,"Bottom keeps Compass");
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

        private static void aim(Minecraft game){aim(game,TARGET);}

        private static void aimRow(Minecraft game,int column,int line){
            var owner=(NativeScreenEntity)game.level.getBlockEntity(ROOT);
            var frame=owner.visual().frames();
            double inset=frame.front>=0&&!frame.bare?1D/16:0;
            double span=1-2*inset;
            aim(game,new Vec3(ROOT.getX()+1-inset-span*column/128,ROOT.getY()+1-inset-span*line/128,ROOT.getZ()+.01));
        }

        private static void aim(Minecraft game,Vec3 target){
            var p=game.player;
            var ray=target.subtract(p.getEyePosition());
            float yaw=(float)-Math.toDegrees(Math.atan2(ray.x,ray.z)),pitch=(float)-Math.toDegrees(Math.atan2(ray.y,ray.horizontalDistance()));
            p.setYRot(yaw);p.setYHeadRot(yaw);p.setXRot(pitch);
            p.connection.send(new ServerboundMovePlayerPacket.Rot(yaw,pitch,p.onGround()));
        }

        private static void next(int value){stage=value;frames=0;}

        @SubscribeEvent public static void frame(RenderFrameEvent.Post event) throws IOException{
            if(enabled()&&menuShot!=null&&frames>=4){
                var game=Minecraft.getInstance();
                if(game.screen instanceof NativeScreenScreen&&game.getOverlay()==null){
                    try(var image=Screenshot.takeScreenshot(game.getMainRenderTarget())){
                        image.writeToFile(game.gameDirectory.toPath().resolve(menuShot));
                    }
                    menuShot=null;
                }
            }
            if(!enabled()||!capture||frames<12)return;
            var game=Minecraft.getInstance();
            if(game.screen!=null||game.getOverlay()!=null)return;
            capture=false;
            try(var image=Screenshot.takeScreenshot(game.getMainRenderTarget())){
                image.writeToFile(game.gameDirectory.toPath().resolve(rows()?"split-redstone.png":cold()?"split-instruments-cold.png":"split-instruments.png"));
                int cx=image.getWidth()/2,cy=image.getHeight()/2;
                int upperBar=0,lowerBar=0,upperNeedle=0,lowerNeedle=0;
                for(int y=cy-135;y<cy+135;y++)for(int x=cx-130;x<cx+130;x++){
                    int abgr=image.getPixelRGBA(x,y);
                    int r=abgr&255,g=abgr>>>8&255,b=abgr>>>16&255;
                    boolean reserve=rows()?Math.abs(r-0x30)<=3&&Math.abs(g-0xc5)<=3&&Math.abs(b-0x8a)<=3
                            :Math.abs(r-0x32)<=3&&Math.abs(g-0x44)<=3&&Math.abs(b-0x4f)<=3;
                    boolean compass=rows()?Math.abs(r-0x38)<=3&&Math.abs(g-0xdd)<=3&&Math.abs(b-0xe4)<=3
                            :r>=232&&g>=166&&g<=204&&b>=59&&b<=107;
                    if(y<cy){if(reserve)upperBar++;if(compass)upperNeedle++;}
                    else{if(reserve)lowerBar++;if(compass)lowerNeedle++;}
                }
                need(upperBar>40&&lowerNeedle>8&&lowerBar<upperBar/4&&upperNeedle<lowerNeedle/4,
                        (rows()?"active toggle in Top and active slider in Bottom, pixels ":"Fuel/Battery bars in Top and Compass needle in Bottom, pixels ")
                                +upperBar+"/"+lowerBar+" and "+upperNeedle+"/"+lowerNeedle);
            }
            captured=true;
        }
    }
}
