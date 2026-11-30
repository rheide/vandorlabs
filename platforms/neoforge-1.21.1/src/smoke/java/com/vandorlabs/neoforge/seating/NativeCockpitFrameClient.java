package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.screen.NativeScreenCatalog;
import com.vandorlabs.neoforge.seating.client.NativeCockpitScreen;
import com.vandorlabs.ui.CockpitDialogLayout;
import com.vandorlabs.screen.VehicleInstrument;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import static com.vandorlabs.neoforge.seating.NativeCockpitFrameFixture.*;

@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class NativeCockpitFrameClient {
    private static int stage,ticks,wait;
    private static String screenshot;
    private record GalleryPage(int category, int child, int subpage, String name) {}
    private static final ArrayDeque<GalleryPage> gallery = new ArrayDeque<>();
    private static java.util.concurrent.CompletableFuture<Void> reload;

    private static void control(NativeCockpitScreen editor,int id,int mouse){
        var control=editor.button(id);
        check(control!=null&&control.active&&editor.mouseClicked(control.getX()+control.getWidth()/2D,
            control.getY()+control.getHeight()/2D,mouse),"actual Cockpit editor control "+id);
    }
    private static void selectSurface(NativeCockpitScreen editor,int slot,int subpage){
        int category=editor.getMenu().cockpitTouch().monitor(slot)?200:201;
        clickEnabled(editor,category);
        clickEnabled(editor,300+slot);
        clickEnabled(editor,400+subpage);
    }
    private static void clickEnabled(NativeCockpitScreen editor,int id){
        var button=editor.button(id);
        if(button!=null&&button.active)control(editor,id,0);
    }
    private static void tab(NativeCockpitScreen editor,int id,String caption){
        var button=editor.button(id);
        check(button!=null&&button.getMessage().getString().equals(caption),"Cockpit tab label "+caption);
        if(button.active)control(editor,id,0);
    }
    private static void controlArtworkStartsVisible(NativeCockpitScreen editor){
        var picker=editor.activePicker();
        check(picker!=null&&picker.selected()==NativeCockpitSurfaceEdit.choice(VehicleInstrument.STATUS),
            "opening Controls keeps the selected Vehicle Status artwork");
        check(visibleArtwork(editor).stream().anyMatch(choice->choice>=0
                &&ModernFinishCatalog.option(choice).category().equals(CockpitDialogLayout.CONTROL_ARTWORK_CATEGORY)),
            "fresh center Controls opens with actual control artwork thumbnails visible");
    }
    private static List<Integer> visibleArtwork(NativeCockpitScreen editor){
        var picker=editor.activePicker();
        return picker.rows().subList(picker.scroll(),Math.min(picker.scroll()+picker.visible(),picker.rows().size()));
    }
    private static void keyboardArtworkStartsSelected(NativeCockpitScreen editor,int choice,String label){
        var picker=editor.activePicker();
        check(picker!=null&&picker.selected()==choice&&visibleArtwork(editor).contains(choice),
            label+" starts with the authored keyboard artwork selected and visible");
    }
    private static void prepareGallery(){
        for(int slot:new int[]{2,1,3,0,4,6,5}){
            int category=slot>=1&&slot<=3?200:201;
            for(int tab:new int[]{CockpitDialogLayout.ARTWORK,CockpitDialogLayout.CONTROLS,CockpitDialogLayout.ROWS,CockpitDialogLayout.RECEIVE})
                gallery.add(new GalleryPage(category,slot,tab,"cockpit-editor-"+(category==200?"display":"touch")+"-"+slot+"-"+tab+".png"));
        }
        gallery.add(new GalleryPage(202,0,-1,"cockpit-editor-throttle-left.png"));
        gallery.add(new GalleryPage(202,1,-1,"cockpit-editor-throttle-right.png"));
        gallery.add(new GalleryPage(203,-1,-1,"cockpit-editor-pilot.png"));
        gallery.add(new GalleryPage(204,-1,-1,"cockpit-editor-casing.png"));
        gallery.add(new GalleryPage(205,-1,-1,"cockpit-editor-redstone.png"));
    }
    private static void choose(NativeCockpitScreen editor,String search,int choice){
        var picker=editor.activePicker();
        picker.searchField().setValue(search);
        int row=picker.rows().indexOf(choice);
        while(row>=picker.scroll()+picker.visible()){
            int before=picker.scroll();
            check(editor.mouseScrolled(editor.layout().left+16,picker.top()+5,0,-1)&&picker.scroll()>before,
                "wheel reaches cockpit artwork choice");
        }
        check(row>=picker.scroll()&&editor.mouseClicked(editor.layout().left+16,picker.top()+5+(row-picker.scroll())*22,0)
            &&(choice==NativeCockpitSurfaceEdit.REDSTONE||editor.activePicker().selected()==choice),"select real Cockpit artwork row "+search);
    }

    private static void aimThrottle(Minecraft game,NativeChairEntity owner){
        var facing=owner.getBlockState().getValue(NativeSeatBlock.FACING);
        float angle=(float)Math.toRadians(NativeCockpitThrottle.angle(0,owner.throttleStep(0),owner.throttleCount()));
        var local=NativeCockpitThrottle.pivot(0,owner.throttleCount()).add(new Vec3(0,.25,0).xRot(-angle));
        aim(game,Vec3.atLowerCornerOf(ROOT).add(NativeAdvancedChairGeometry.turn(local,facing)));
    }
    private static void clickThrottle(Minecraft game,NativeChairEntity owner){
        var actor=game.player;
        var start=actor.getEyePosition();
        var end=start.add(actor.getViewVector(1).scale(actor.blockInteractionRange()));
        var hit=game.level.clip(new ClipContext(start,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,actor));
        var grip=NativeCockpitThrottle.pick(owner,owner.getBlockState().getValue(NativeSeatBlock.FACING),hit.getBlockPos(),start,end);
        check(grip!=null&&grip.index()==NativeCockpitThrottle.LEFT
            &&hit.getLocation().distanceToSqr(grip.ray().getLocation())<1e-8,"seated ray hits the rendered throttle detent");
        game.gameMode.useItemOn(actor,InteractionHand.MAIN_HAND,hit);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!enabled())return;
        var game=Minecraft.getInstance();
        var player=game.player;
        if(player==null||game.level==null||game.gameMode==null||game.getOverlay()!=null)return;
        check(++ticks<1200,"timeout stage="+stage+" pos="+player.position()+" slot="+player.getInventory().selected+
            " held="+player.getMainHandItem()+" mode="+game.gameMode.getPlayerMode());
        var item=NativeSeatBindings.ITEMS.get(NativeSeatKind.COCKPIT);
        var block=NativeSeatBindings.BLOCKS.get(NativeSeatKind.COCKPIT);
        var owner=NativeSeatBlock.owner(game.level,ROOT);
        switch(stage){
            case 0 -> {
                if(game.gameMode.getPlayerMode()!=GameType.SURVIVAL||player.getInventory().selected!=0
                    ||!player.getMainHandItem().is(item)||player.position().distanceToSqr(START)>.01)return;
                player.setXRot(27);
                screenshot="cockpit-placement-clearance.png";
                stage++;
            }
            case 1 -> {
                if(screenshot!=null)return;
                click(game,ROOT.below(),Direction.UP);
                stage++;
            }
            case 2 -> {
                if(owner==null||!block.complete(game.level,ROOT)||!player.getMainHandItem().isEmpty())return;
                if(owner.cockpitTouch().settings(NativeCockpitTouch.CENTER).instrument()!=VehicleInstrument.STATUS)return;
                check(owner.cockpitTouch().settings(NativeCockpitTouch.TOUCH).artwork()==NativeCockpitSurfaceEdit.ORIGINAL
                    &&owner.cockpitTouch().originalArtwork(NativeCockpitTouch.TOUCH)==rightKeyboardArtwork(),
                    "fresh cockpit uses the authored communications keyboard");
                check(owner.getBlockState().getValue(NativeSeatBlock.FACING)==Direction.NORTH,"source player-oriented formation");
                for(int part=0;part<NativeCockpitGeometry.CELLS;part++){
                    var pos=ROOT.offset(NativeCockpitGeometry.offset(part,Direction.NORTH));
                    check(NativeSeatBlock.owner(game.level,pos)==owner,"one root for section "+part);
                    var state=game.level.getBlockState(pos);
                    var model=game.getBlockRenderer().getBlockModel(state);
                    var data=model.getModelData(game.level,pos,state,owner.getModelData());
                    var quads=model.getQuads(state,null,RandomSource.create(0),data,null);
                    check((part==0?!quads.isEmpty():quads.isEmpty())
                        &&quads.stream().noneMatch(quad->quad.getSprite().contents().name().getPath().equals("missingno")),
                        "only the root emits the authored shell, section "+part);
                }
                player.setXRot(18);
                screenshot="cockpit-stationary-formed.png";
                stage++;
            }
            case 3 -> {
                if(screenshot!=null)return;
                select(game,2);
                wait=ticks;stage=20;
            }
            case 20 -> {
                if(ticks<wait+8||!player.getMainHandItem().is(com.vandorlabs.neoforge.VandorLabsBootstrap.CONFIGURIZER.get()))return;
                click(game,MINE,Direction.SOUTH);
                stage++;
            }
            case 21 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor))return;
                check(editor.getMenu().programmableCockpit()&&editor.button(200)!=null&&editor.button(205)!=null,
                    "Configurer opens the dedicated cockpit editor with its six shared tabs");
                game.getToasts().clear();
                game.gui.getChat().clearMessages(true);
                tab(editor,203,"Pilot");
                tab(editor,10,"Taxi on boarding: On");
                stage=110;
            }
            case 110 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||owner.cockpitPilot().taxi())return;
                tab(editor,10,"Taxi on boarding: Off");
                stage=111;
            }
            case 111 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||!owner.cockpitPilot().taxi())return;
                prepareGallery();
                stage=74;
            }
            case 74 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||screenshot!=null)return;
                game.getToasts().clear();
                var page=gallery.poll();
                if(page==null){stage=75;return;}
                clickEnabled(editor,page.category());
                if(page.child()>=0)clickEnabled(editor,300+page.child());
                if(page.subpage()>=0)clickEnabled(editor,400+page.subpage());
                if(page.child()==NativeCockpitTouch.CENTER&&page.subpage()==CockpitDialogLayout.CONTROLS)
                    controlArtworkStartsVisible(editor);
                if(page.category()==201&&page.child()==NativeCockpitTouch.TOUCH&&CockpitDialogLayout.isArtworkPage(page.subpage()))
                    keyboardArtworkStartsSelected(editor,rightKeyboardArtwork(),"right arm");
                if(page.category()==201&&page.child()==5&&page.subpage()==CockpitDialogLayout.CONTROLS)
                    keyboardArtworkStartsSelected(editor,NativeScreenCatalog.INSTANCE.inputArtwork("extra_bare_personal_terminal"),
                        "center keyboard Controls");
                screenshot=page.name();
            }
            case 75 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor))return;
                tab(editor,NativeCockpitScreen.CATEGORY+CockpitDialogLayout.DISPLAYS,"Displays");
                tab(editor,NativeCockpitScreen.CHILD+NativeCockpitTouch.CENTER,"center");
                tab(editor,NativeCockpitScreen.SURFACE+CockpitDialogLayout.ARTWORK,"Displays");
                int displayOnly=NativeScreenCatalog.INSTANCE.screenArtwork("bridge_bare_pilot");
                var displayPicker=editor.activePicker();
                displayPicker.searchField().setValue("Pilot (Classic/Full)");
                check(displayPicker.rows().contains(displayOnly),"Displays includes the authored full Pilot display");
                tab(editor,NativeCockpitScreen.SURFACE+CockpitDialogLayout.CONTROLS,"Controls");
                var controlsPicker=editor.activePicker();
                check(controlsPicker!=displayPicker&&controlsPicker.searchField().getValue().isEmpty(),"independent Controls picker cache");
                controlArtworkStartsVisible(editor);
                controlsPicker.searchField().setValue("Pilot (Classic/Full)");
                check(!controlsPicker.rows().contains(displayOnly),"Controls uses input artwork rather than the display catalog");
                choose(editor,"Navigation Controls",centerControlArtwork());
                stage=100;
            }
            case 100 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)
                    ||owner.cockpitTouch().settings(NativeCockpitTouch.CENTER).artwork()!=centerControlArtwork())return;
                tab(editor,NativeCockpitScreen.SURFACE+CockpitDialogLayout.ROWS,"Rows");
                check(editor.activePicker()==null&&editor.button(NativeCockpitScreen.ADD_ROW).active,"Rows opens its separate editor");
                wait=ticks;stage=101;
            }
            case 101 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||ticks<wait+8)return;
                check(owner.cockpitTouch().settings(NativeCockpitTouch.CENTER).artwork()==centerControlArtwork(),
                    "visiting Rows without edits keeps the synchronized control artwork");
                tab(editor,NativeCockpitScreen.SURFACE+CockpitDialogLayout.CONTROLS,"Controls");
                check(editor.activePicker().selected()==centerControlArtwork()
                    &&editor.activePicker().searchField().getValue().equals("Navigation Controls"),"Controls retains the search and selection");
                control(editor,30,0);
                stage=102;
            }
            case 102 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)
                    ||owner.cockpitTouch().settings(NativeCockpitTouch.CENTER).playback()!=1)return;
                selectSurface(editor,3,CockpitDialogLayout.ARTWORK);
                var picker=editor.activePicker();
                picker.searchField().setValue("Vehicle Status");
                for(var instrument:VehicleInstrument.CHOICES)
                    check(picker.rows().contains(NativeCockpitSurfaceEdit.choice(instrument)),"cockpit folder includes "+instrument.label);
                choose(editor,"Status",NativeCockpitSurfaceEdit.choice(VehicleInstrument.STATUS));
                stage=90;
            }
            case 90 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||owner.cockpitTouch().settings(3).instrument()!=VehicleInstrument.STATUS)return;
                control(editor,35,0);
                check(editor.activePicker().searchField().getValue().isEmpty(),"split top has its own picker cache");
                choose(editor,"Compass (Half)",NativeCockpitSurfaceEdit.choice(VehicleInstrument.COMPASS));
                screenshot="cockpit-editor-split-top.png";
                stage=76;
            }
            case 76 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||screenshot!=null)return;
                control(editor,36,0);
                check(editor.activePicker().searchField().getValue().isEmpty(),"split bottom has its own picker cache");
                screenshot="cockpit-editor-split-bottom.png";
                stage=77;
            }
            case 77 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)||screenshot!=null)return;
                choose(editor,"Redstone controls",NativeCockpitSurfaceEdit.REDSTONE);
                control(editor,NativeCockpitScreen.ADD_ROW,0);
                editor.labelField().setValue("Lower half");
                selectSurface(editor,0,CockpitDialogLayout.ROWS);
                for(int row=0;row<3;row++)control(editor,NativeCockpitScreen.ADD_ROW,0);
                check(!editor.button(NativeCockpitScreen.ADD_ROW).active,"authored three-row touch capacity");
                editor.labelField().setValue("Trim");
                editor.channelField().setValue(Integer.toString(TOUCH_CHANNEL));
                control(editor,NativeCockpitScreen.ROW_KIND,0);
                selectSurface(editor,1,CockpitDialogLayout.ROWS);
                for(int row=0;row<6;row++)control(editor,NativeCockpitScreen.ADD_ROW,0);
                check(!editor.button(NativeCockpitScreen.ADD_ROW).active,"six center rows");
                editor.labelField().setValue("Last");
                editor.channelField().setValue(Integer.toString(CENTER_CHANNEL));
                selectSurface(editor,1,CockpitDialogLayout.ARTWORK);
                control(editor,35,0);
                control(editor,NativeCockpitScreen.SURFACE+CockpitDialogLayout.ROWS,0);
                control(editor,NativeCockpitScreen.REMOVE_ROW,0);
                stage=82;
            }
            case 82 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor)
                    ||owner.cockpitTouch().dormantRows(1).size()!=3||owner.cockpitTouch().controls(1).rows().size()!=2)return;
                check(owner.cockpitTouch().dormantRows(1).getLast().label().equals("Last"),
                    "deleting a visible row preserves the original hidden full-height rows");
                control(editor,NativeCockpitScreen.ADD_ROW,0);
                selectSurface(editor,1,CockpitDialogLayout.ARTWORK);
                control(editor,35,0);
                selectSurface(editor,2,CockpitDialogLayout.ARTWORK);
                choose(editor,"Black",NativeCockpitSurfaceEdit.BLACK);
                control(editor,401,0);
                editor.channelField().setValue(Integer.toString(DISPLAY_CHANNEL));
                control(editor,32,1);
                selectSurface(editor,6,CockpitDialogLayout.ARTWORK);
                choose(editor,"Redstone controls",NativeCockpitSurfaceEdit.REDSTONE);
                check(!editor.button(NativeCockpitScreen.SURFACE+CockpitDialogLayout.ROWS).active,
                    "choosing Redstone artwork keeps the same window on Rows");
                control(editor,NativeCockpitScreen.ADD_ROW,0);
                editor.labelField().setValue("Sensors");
                editor.channelField().setValue(Integer.toString(EXTRA_CHANNEL));
                control(editor,NativeCockpitScreen.ROW_KIND,1);
                check(editor.button(NativeCockpitScreen.ROW_KIND).getMessage().getString().equals("Control: Channel status"),
                    "reverse cycle reaches the read-only meter");
                control(editor,205,0);
                var transmission=editor.transmitter();
                transmission.channelField().setValue(Integer.toString(SPLIT_CHANNEL));
                var range=transmission.rangeControl();
                editor.mouseClicked(range.getX()+range.getWidth()*.5,range.getY()+3,0);
                editor.mouseReleased(range.getX()+range.getWidth()*.5,range.getY()+3,0);
                var local=transmission.localControl();
                editor.mouseClicked(local.getX()+3,local.getY()+3,1);
                control(editor,NativeCockpitScreen.DONE,0);
                select(game,3);
                wait=ticks;stage=22;
            }
            case 22 -> {
                if(ticks<wait+8||game.screen!=null||!player.getMainHandItem().isEmpty()
                    ||owner.cockpitTouch().controls(0).rows().size()!=3)return;
                click(game,MINE,Direction.SOUTH);
                stage=4;
            }
            case 4 -> {
                if(!(player.getVehicle() instanceof NativeChairMount mount)||!ROOT.equals(mount.chairPos()))return;
                var seat=NativeCockpitGeometry.cushion(Direction.NORTH);
                check(Math.abs(player.getX()-ROOT.getX()-seat.x)<.001&&Math.abs(player.getZ()-ROOT.getZ()-seat.z)<.001
                    &&Math.abs(net.minecraft.util.Mth.wrapDegrees(player.getYRot()-mount.getYRot()))<1,"actual authored cushion and heading");
                game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setXRot(13);
                screenshot="cockpit-stationary-seated.png";
                stage++;
            }
            case 5 -> {
                if(screenshot!=null)return;
                game.options.setCameraType(CameraType.FIRST_PERSON);
                var face=owner.cockpitTouch().surface(Direction.NORTH,3,0);
                aim(game,Vec3.atLowerCornerOf(ROOT).add(face.topLeft()).add(face.right().scale(.5)).add(face.down().scale(.5)));
                game.options.hideGui=true;
                wait=ticks;stage=91;
            }
            case 91 -> {
                if(ticks<wait+8)return;
                screenshot="cockpit-vehicle-compass-seated.png";
                stage=92;
            }
            case 92 -> {
                if(screenshot!=null)return;
                game.options.hideGui=false;
                aimLift(game);
                wait=ticks;stage=40;
            }
            case 40 -> {
                if(ticks<wait+8)return;
                check(!owner.lift().retracted()&&owner.lift().revision()==0,"initial deployed bank");
                press(game);
                stage++;
            }
            case 41 -> {
                if(owner.lift().revision()!=1)return;
                check(owner.lift().retracted()&&owner.lift().from()==0,"actual seated screen button retracts");
                wait=ticks;stage++;
            }
            case 42 -> {
                if(ticks<wait+8)return;
                press(game);
                stage++;
            }
            case 43 -> {
                if(owner.lift().revision()!=2)return;
                check(!owner.lift().retracted()&&owner.lift().from()>0&&owner.lift().from()<1,
                    "actual reversal samples the moving server bank");
                wait=ticks;stage++;
            }
            case 44 -> {
                if(ticks<wait+36)return;
                press(game);
                stage++;
            }
            case 45 -> {
                if(owner.lift().revision()!=3||owner.liftPosition()<.999)return;
                var upper=ROOT.north().above();
                check(NativeCockpitGeometry.shape(3,Direction.NORTH,0)!=NativeCockpitGeometry.shape(3,Direction.NORTH,1)
                    &&game.level.getBlockState(upper).getCollisionShape(game.level,upper)==NativeCockpitGeometry.shape(3,Direction.NORTH,1),
                    "client predicts authored retracted collision using the synchronized timeline");
                cameraOverview(game);
                screenshot="cockpit-screens-retracted.png";
                stage++;
            }
            case 46 -> {
                if(screenshot!=null)return;
                aimLift(game);
                wait=ticks;stage++;
            }
            case 47 -> {
                if(ticks<wait+8)return;
                press(game);
                stage++;
            }
            case 48 -> {
                if(owner.lift().revision()!=4||owner.liftPosition()>.001
                    ||com.vandorlabs.neoforge.NativeCockpitLiftRenderer.visualProgress(owner)>.001)return;
                cameraOverview(game);
                screenshot="cockpit-screens-deployed.png";
                stage++;
            }
            case 49 -> {
                if(screenshot!=null)return;
                reload=game.reloadResourcePacks();
                stage++;
            }
            case 50 -> {
                if(reload==null||!reload.isDone())return;
                reload.join();
                check(com.vandorlabs.neoforge.NativeCockpitLiftRenderer.visualProgress(owner)<.001,
                    "resource reload must not replay the completed screen motion");
                var face=NativeCockpitTouch.face(Direction.NORTH);
                var aim=Vec3.atLowerCornerOf(ROOT).add(face.topLeft()).add(face.right().scale(98D/128)).add(face.down().scale(2.5/3));
                aim(game,aim);
                wait=ticks;stage=54;
            }
            case 54 -> {
                if(ticks<wait+8)return;
                var eye=player.getEyePosition();
                var end=eye.add(player.getViewVector(1).scale(4));
                var hit=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                var panel=NativeCockpitTouch.pick(ROOT,Direction.NORTH,MINE,eye,end,3);
                check(panel!=null&&panel.row()==2&&panel.segment()==2&&hit.getLocation().distanceToSqr(panel.hit().getLocation())<1e-8,
                    "actual seated authored panel target is the third row and third slider detent");
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
                stage++;
            }
            case 55 -> {
                if(owner.cockpitTouch().controls(0).rows().get(2).level()!=10)return;
                screenshot="cockpit-touch-panel-energized.png";
                stage++;
            }
            case 56 -> {
                if(screenshot!=null)return;
                var face=NativeCockpitTouch.face(Direction.NORTH,NativeCockpitTouch.CENTER,0);
                check(NativeCockpitTouch.face(Direction.NORTH,NativeCockpitTouch.CENTER,1)==null,"stowed monitor is hidden");
                var target=Vec3.atLowerCornerOf(ROOT).add(face.topLeft()).add(face.right().scale(.44)).add(face.down().scale(5.5/6));
                aim(game,target);
                wait=ticks;stage++;
            }
            case 57 -> {
                if(ticks<wait+8)return;
                var eye=player.getEyePosition();
                var end=eye.add(player.getViewVector(1).scale(4));
                var hit=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                var monitor=owner.cockpitTouch().pick(hit.getBlockPos(),eye,end);
                check(monitor!=null&&monitor.slot()==NativeCockpitTouch.CENTER&&monitor.row()==5,"real seated center monitor sixth row");
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
                stage++;
            }
            case 58 -> {
                if(!owner.cockpitTouch().controls(NativeCockpitTouch.CENTER).rows().get(5).active(game.level.getGameTime()))return;
                screenshot="cockpit-center-monitor-energized.png";
                stage++;
            }
            case 59 -> {
                if(screenshot!=null)return;
                var face=owner.cockpitTouch().surface(Direction.NORTH,NativeCockpitTouch.bottomSurface(3),0);
                aim(game,Vec3.atLowerCornerOf(ROOT).add(face.topLeft()).add(face.right().scale(.5)).add(face.down().scale(.5)));
                wait=ticks;stage=79;
            }
            case 79 -> {
                if(ticks<wait+8)return;
                var eye=player.getEyePosition();
                var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
                var hit=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                var panel=owner.cockpitTouch().pick(hit.getBlockPos(),eye,end);
                check(panel!=null&&panel.slot()==NativeCockpitTouch.bottomSurface(3)&&panel.row()==0,"seated click resolves to the lower split monitor");
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
                stage++;
            }
            case 80 -> {
                if(!owner.cockpitTouch().controls(NativeCockpitTouch.bottomSurface(3)).rows().getFirst().active(game.level.getGameTime()))return;
                var eye=player.getEyePosition();
                var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
                var hit=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
                stage++;
            }
            case 81 -> {
                if(owner.cockpitTouch().controls(NativeCockpitTouch.bottomSurface(3)).rows().getFirst().active(game.level.getGameTime()))return;
                var face=NativeCockpitTouch.face(Direction.NORTH,2,0);
                aim(game,Vec3.atLowerCornerOf(ROOT).add(face.topLeft()).add(face.right().scale(.5)).add(face.down().scale(.5)));
                wait=ticks;stage=67;
            }
            case 67 -> {
                if(ticks<wait+8)return;
                var eye=player.getEyePosition();
                var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
                var hit=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                var screen=owner.cockpitTouch().pick(hit.getBlockPos(),eye,end);
                check(screen!=null&&screen.slot()==2&&player.getMainHandItem().isEmpty(),
                    "unheld Survival click reaches the authored left monitor");
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
                stage++;
            }
            case 68 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor))return;
                check(editor.getMenu().initialSlot()==2&&editor.getMenu().programmableCockpit(),
                    "normal monitor click opens the same editor focused on the aimed surface");
                editor.onClose();
                aimThrottle(game,owner);
                wait=ticks;stage=60;
            }
            case 60 -> {
                if(ticks<wait+8)return;
                clickThrottle(game,owner);
                stage++;
            }
            case 61 -> {
                if(owner.armrestLevel(NativeCockpitThrottle.LEFT)!=5)return;
                check(owner.armrestLevel(NativeCockpitThrottle.RIGHT)==5,"unassigned throttles receive their shared default channel");
                select(game,2);
                aimThrottle(game,owner);
                wait=ticks;stage++;
            }
            case 62 -> {
                if(ticks<wait+8||!player.getMainHandItem().is(com.vandorlabs.neoforge.VandorLabsBootstrap.CONFIGURIZER.get()))return;
                clickThrottle(game,owner);
                stage++;
            }
            case 63 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor))return;
                check(editor.getMenu().initialThrottle()==0&&!editor.button(202).active,
                    "Configurator on the physical grip opens the same editor focused on its throttle");
                editor.channelField().setValue(Integer.toString(THROTTLE_CHANNEL));
                editor.labelField().setValue("Main thrust");
                control(editor,204,0);
                control(editor,13,1);
                control(editor,NativeCockpitScreen.DONE,0);
                select(game,3);
                stage++;
            }
            case 64 -> {
                if(owner.throttleCount()!=1||!player.getMainHandItem().isEmpty()
                    ||!owner.armrestChannels(NativeCockpitThrottle.LEFT).contains(THROTTLE_CHANNEL))return;
                check(NativeCockpitThrottle.pivot(0,1).x>NativeCockpitThrottle.pivot(0,2).x,
                    "single throttle uses its own authored central pivot");
                aimThrottle(game,owner);
                wait=ticks;stage++;
            }
            case 65 -> {
                if(ticks<wait+8)return;
                clickThrottle(game,owner);
                stage++;
            }
            case 66 -> {
                if(owner.armrestLevel(NativeCockpitThrottle.LEFT)==0)return;
                game.options.keyShift.setDown(true);
                wait=ticks;stage=6;
            }
            case 6 -> {
                if(player.isPassenger()||ticks<wait+8)return;
                game.options.keyShift.setDown(false);
                player.getInventory().selected=1;
                player.connection.send(new ServerboundSetCarriedItemPacket(1));
                wait=ticks;stage++;
            }
            case 7 -> {
                if(ticks<wait+8||!player.getMainHandItem().is(Items.DIAMOND_PICKAXE))return;
                game.gameMode.startDestroyBlock(MINE,Direction.SOUTH);
                stage++;
            }
            case 8 -> {
                if(game.level.isEmptyBlock(ROOT)&&game.level.isEmptyBlock(MINE)){
                    game.gameMode.stopDestroyBlock();
                    wait=ticks;stage++;
                }else game.gameMode.continueDestroyBlock(MINE,Direction.SOUTH);
            }
            case 9 -> {
                if(ticks<wait+8)return;
                System.out.println("[vandorlabs][cockpit-frame] client PASS");
                game.stop();
                stage++;
            }
        }
    }

    private static void cameraOverview(Minecraft game){
        game.player.setXRot(26);
        game.player.xRotO=26;
        game.player.setYRot(180);
        game.player.yRotO=180;
    }

    private static void select(Minecraft game,int slot){
        game.player.getInventory().selected=slot;
        game.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }

    private static void aimLift(Minecraft game){aim(game,Vec3.atLowerCornerOf(ROOT).add(1.71875,.68125,.128125));}
    private static void aim(Minecraft game,Vec3 target){
        var delta=target.subtract(game.player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        game.player.setYRot(yaw);
        game.player.setXRot(pitch);
        game.player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw,pitch,game.player.onGround()));
    }

    private static void press(Minecraft game){
        var eye=game.player.getEyePosition();
        var end=eye.add(game.player.getViewVector(1).scale(4));
        var hit=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,game.player));
        check(hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(MINE)
            &&NativeCockpitGeometry.button(ROOT,Direction.NORTH,MINE,eye,end)!=null,"real view points at the native screen-lift button");
        game.gameMode.useItemOn(game.player,InteractionHand.MAIN_HAND,hit);
    }

    private static void click(Minecraft game,BlockPos pos,Direction face){
        var point=Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        game.gameMode.useItemOn(game.player,InteractionHand.MAIN_HAND,new BlockHitResult(point,face,pos,false));
    }

    @SubscribeEvent public static void render(RenderFrameEvent.Post event) throws Exception {
        if(!enabled()||screenshot==null)return;
        var game=Minecraft.getInstance();
        var path=game.gameDirectory.toPath().resolve("screenshots/"+screenshot);
        try(var image=Screenshot.takeScreenshot(game.getMainRenderTarget())){
            Files.createDirectories(path.getParent());
            image.writeToFile(path);
        }finally{screenshot=null;}
    }
}
