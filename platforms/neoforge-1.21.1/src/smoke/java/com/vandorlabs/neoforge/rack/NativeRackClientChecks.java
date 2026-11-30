package com.vandorlabs.neoforge.rack;

import com.vandorlabs.neoforge.rack.client.*;
import com.vandorlabs.rack.*;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

/** Actual player controls and terrain-to-animation publication, followed by ordinary mining. */
@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class NativeRackClientChecks {
    private static int stage,ticks,stageTicks,checks,window,idleTicks;private static long idleDraws,movingBefore;private static boolean capture,drawn,catalogChecked;private static String movingShot;private static boolean movingFrame;private static AutopilotModuleSettings stale;
    private static void need(boolean ok,String why){checks++;if(!ok)throw new AssertionError("Native Rack client stage="+stage+" tick="+ticks+": "+why);}
    private static void next(int value){stage=value;stageTicks=0;}
    private static void mode(int operation){PacketDistributor.sendToServer(new NativeRackClientFixture.Mode(operation));}
    private static boolean ack(Minecraft mc,int operation){return mc.level.getBlockState(NativeRackClientFixture.ACK.east(operation)).is(Blocks.STONE);}
    private static NativeRackEntity rack(Minecraft mc){return mc.level.getBlockEntity(NativeRackClientFixture.RACK) instanceof NativeRackEntity owner?owner:null;}
    private static NativeRackScreen screen(Minecraft mc){return mc.screen instanceof NativeRackScreen value?value:null;}
    private static void click(NativeRackScreen screen,int id,int mouse){var button=screen.control(id);need(button!=null&&button.active&&screen.mouseClicked(button.getX()+button.getWidth()/2D,button.getY()+8,mouse),"real widget "+id);}
    private static void use(Minecraft mc,BlockPos pos,Direction side,double x,double y,double z){mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(new Vec3(pos.getX()+x,pos.getY()+y,pos.getZ()+z),side,pos,false));}
    private static void bay(Minecraft mc,int slot){use(mc,NativeRackClientFixture.RACK,Direction.SOUTH,.4,ModuleRackGeometry.slotCenterY(slot)/16D,1);}
    private static void rim(Minecraft mc){use(mc,NativeRackClientFixture.RACK,Direction.SOUTH,.96,.96,1);}
    private static void terrain(Minecraft mc,NativeRackEntity rack){var state=rack.getBlockState();var model=mc.getBlockRenderer().getBlockModel(state);var quads=model.getQuads(state,null,RandomSource.create(0),rack.getModelData(),RenderType.solid());need(!quads.isEmpty()&&quads==model.getQuads(state,null,RandomSource.create(0),rack.getModelData(),RenderType.solid()),"terrain immutable combination reused");boolean face=false,housing=false;int indicators=0;
        for(var quad:quads){
            String name=quad.getSprite().contents().name().toString();
            need(!name.contains("missingno"),"resolved native Rack sprite");
            face|=name.endsWith("/module_rack/autonavigation_module");
            if(name.endsWith("/indicators"))indicators++;
            housing|=name.equals(com.vandorlabs.neoforge.ModernFinishCatalog.option(1).texture());
        }
        need(rack.kind(2)==2&&face&&indicators==0&&housing,"seated amber navigation face with selected housing; kind="+rack.kind(2)+" face="+face+" indicators="+indicators+" housing="+housing);
        var before=rack.visual();
        int slot=2, kinds=(before.kinds()&~(3<<(slot*2)))|com.vandorlabs.rack.ModuleRackPolicy.flightSlot(slot,com.vandorlabs.rack.ModuleRackPolicy.SPEED);
        var speed=new NativeRackEntity.Visual(before.occupied(),kinds,before.visible(),before.housing(),false,before.batteryLevels(),before.powerOut());
        var data=net.neoforged.neoforge.client.model.data.ModelData.builder().with(NativeRackEntity.VISUAL,speed).build();
        var speedQuads=model.getQuads(state,null,RandomSource.create(0),data,RenderType.solid());
        need(speedQuads.stream().anyMatch(quad->quad.getSprite().contents().name().toString().endsWith("/module_rack/module"))
                &&speedQuads.stream().filter(quad->quad.getSprite().contents().name().toString().endsWith("/indicators")).count()==indicators+5,
                "speed cassette has its own front and five additional indicator quads");
    }
    private static void catalog(Minecraft mc){need(System.getProperty("vandorlabs.moduleRack")==null&&NativeRackBindings.enabled(),"public default without enable flag");net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(),false,mc.level.registryAccess());var tab=net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(net.minecraft.resources.ResourceLocation.parse("vandorlabs:vandorlabs"));for(String name:new String[]{"module_rack","blank_module","autopilot_module","speed_autopilot_module"}){var id=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vandorlabs",name);var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);need(item!=Items.AIR,"canonical native item "+name);need(tab.getDisplayItems().stream().filter(stack->stack.is(item)).count()==1&&net.minecraft.world.item.CreativeModeTabs.searchTab().getDisplayItems().stream().filter(stack->stack.is(item)).count()==1,"exact creative/search entry "+name);}need(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(NativeRackBindings.ENTITY).toString().equals("vandorlabs:module_rack"),"canonical shared Rack tile ID");catalogChecked=true;System.out.println("[vandorlabs][rack-client] catalog PASS publicDefault/canonical4/creative4/search4");}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!NativeRackClientFixture.enabled())return;var mc=Minecraft.getInstance();if(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen intro){intro.onClose();return;}if(stage==40&&mc.level==null){System.out.println("[vandorlabs][rack-client] client PASS checks="+checks+" actualSurvival/insertExtract/standardHousing/independentModuleUI/previousCycle/C2Sstale/realTerrainUpload/pauseAwareTimeline/zeroIdleRenderer/actualMine");next(41);mc.stop();return;}need(!(mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen),"unexpected disconnect before completed journey");if(mc.level==null||mc.player==null||mc.gameMode==null)return;
        need(++ticks<2400&&++stageTicks<400,"timeout mode="+mc.gameMode.getPlayerMode()+" slot="+mc.player.getInventory().selected+" held="+mc.player.getMainHandItem()+" pos="+mc.player.position()+" gui="+mc.screen+" occupied="+(rack(mc)==null?-1:rack(mc).occupied())+" animation="+java.util.Arrays.toString(NativeRackAnimation.stats()));if(stageTicks%80==0)System.out.println("[vandorlabs][rack-client] progress stage="+stage+" tick="+stageTicks+" held="+mc.player.getMainHandItem()+" mode="+mc.gameMode.getPlayerMode()+" mask="+(rack(mc)==null?-1:rack(mc).occupied()));mc.getToasts().clear();mc.gui.getChat().clearMessages(true);var rack=rack(mc);var gui=screen(mc);
        switch(stage){
            case 0->{if(!catalogChecked)catalog(mc);if(mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||mc.player.getInventory().selected!=0||!mc.player.getMainHandItem().is(NativeRackBindings.BLOCK.asItem())||mc.player.getMainHandItem().getCount()!=1||mc.player.position().distanceToSqr(.5,96,3.5)>.01)return;use(mc,NativeRackClientFixture.RACK.below(),Direction.UP,.5,1,.5);next(1);}
            case 1->{if(rack==null||!mc.player.getMainHandItem().isEmpty())return;mode(0);next(2);}
            case 2->{if(!ack(mc,0)||!mc.player.getMainHandItem().is(NativeRackBindings.BLANK)||Math.abs(mc.player.getXRot()-18)>.5)return;movingBefore=NativeRackAnimation.stats()[1];movingShot="inserting";bay(mc,0);next(3);}
            case 3->{if(movingShot!=null)return;if(rack==null||rack.occupied()!=1||!mc.player.getMainHandItem().isEmpty()||NativeRackAnimation.stats()[0]!=0)return;mode(1);next(4);}
            case 4->{if(!ack(mc,1)||!mc.player.getMainHandItem().is(NativeRackBindings.AUTOPILOT))return;bay(mc,2);next(5);}
            case 5->{if(rack.occupied()!=5||!mc.player.getMainHandItem().isEmpty()||NativeRackAnimation.stats()[0]!=0)return;mode(2);next(6);}
            case 6->{if(!ack(mc,2))return;movingBefore=NativeRackAnimation.stats()[1];movingShot="extracting";bay(mc,0);next(7);}
            case 7->{if(movingShot!=null)return;if(rack.occupied()!=4||!mc.player.getMainHandItem().is(NativeRackBindings.BLANK)||NativeRackAnimation.stats()[0]!=0)return;mode(3);next(8);}
            case 8->{if(!ack(mc,3)||!mc.player.getMainHandItem().isEmpty()||!mc.player.getInventory().getItem(2).is(Items.RED_WOOL))return;rim(mc);next(9);}
            case 9->{if(gui==null)return;need(gui.getMenu().tile==rack,"empty-hand same dedicated Rack editor");need(new ItemStack(NativeRackBindings.BLOCK).getHoverName().getString().equals("Module Rack")&&new ItemStack(NativeRackBindings.BLANK).getHoverName().getString().equals("Blank Module")&&new ItemStack(NativeRackBindings.AUTOPILOT).getHoverName().getString().equals("Autonavigation Module"),"canonical Source item translations");click(gui,104,0);next(10);}
            case 10->{if(gui.samplePicker()==null)return;var layout=gui.samplePicker().layout;need(gui.mouseClicked(layout.cellX(2)+8,layout.cellY(2)+8,0),"actual non-consuming hotbar route sample");click(gui,201,0);gui.channelField().setValue("8,9");click(gui,2,1);click(gui,2,1);next(11);}
            case 11->{if(rack.moduleSettings(2).activation!=2||!rack.moduleSettings(2).channels.equals(ChannelList.of(8,9))||!rack.moduleSettings(2).marker.equals("minecraft:red_wool"))return;stale=rack.moduleSettings(2);click(gui,200,0);mc.options.hideGui=true;capture=true;next(12);}
            case 12->{if(capture)return;click(gui,100,0);gui.housingPicker().searchField().setValue(com.vandorlabs.neoforge.ModernFinishCatalog.option(1).texture());next(13);}
            case 13->{var picker=gui.housingPicker();int index=picker.rows().indexOf(1);need(index>=0&&index<picker.visible(),"filtered standard housing row");need(gui.mouseClicked(picker.searchField().getX()+8,picker.top()+index*22+10,0),"actual material row");next(14);}
            case 14->{if(rack.housing()!=1)return;click(gui,101,0);click(gui,0,1);gui.transmission().channelField().setValue("41010");var local=gui.transmission().localControl();need(gui.mouseClicked(local.getX()+8,local.getY()+8,1),"previous/right local output toggle");next(15);}
            case 15->{if(!rack.emits()||!rack.transmission().channels().equals(ChannelList.of(41010))||rack.transmission().local())return;if(NativeRackAnimation.stats()[0]!=0)return;terrain(mc,rack);need(NativeRackAnimation.stats()[1]>0&&NativeRackAnimation.stats()[2]==3&&NativeRackAnimation.stats()[3]>=3,"real animation draws after terrain-upload acknowledgements "+java.util.Arrays.toString(NativeRackAnimation.stats()));idleDraws=NativeRackAnimation.stats()[1];idleTicks=0;next(16);}
            case 16->{if(++idleTicks<25)return;need(com.vandorlabs.neoforge.client.NativeSegmentedSectionUploads.observers()==0&&NativeRackAnimation.stats()[0]==0&&NativeRackAnimation.stats()[1]==idleDraws,"settled racks have no idle renderer or repeated animation");click(gui,1,0);mode(4);next(17);}
            case 17->{if(!ack(mc,4)||!mc.player.getMainHandItem().is(com.vandorlabs.neoforge.VandorLabsBootstrap.CONFIGURIZER.get()))return;bay(mc,2);next(18);}
            case 18->{if(gui==null)return;need(gui.getMenu().tile==rack,"Configurator opens same dedicated editor");window=gui.getMenu().containerId;long sequence=rack.sequence(2);click(gui,1,0);PacketDistributor.sendToServer(NativeRackSettingsPayload.module(window,NativeRackClientFixture.RACK,2,sequence,new AutopilotModuleSettings(ChannelList.EMPTY,0,stale.marker,0)));mode(5);next(19);}
            case 19->{if(!ack(mc,5)||!mc.player.getMainHandItem().is(Items.IRON_PICKAXE)||mc.player.position().distanceToSqr(.5,96,3.5)>.01)return;mc.gameRenderer.pick(1);need(mc.hitResult instanceof BlockHitResult hit&&hit.getBlockPos().equals(NativeRackClientFixture.RACK),"fresh ordinary mining ray");mc.gameMode.startDestroyBlock(NativeRackClientFixture.RACK,Direction.SOUTH);next(20);}
            case 20->{if(!mc.level.getBlockState(NativeRackClientFixture.RACK).isAir()){mc.gameMode.continueDestroyBlock(NativeRackClientFixture.RACK,Direction.SOUTH);return;}mc.gameMode.stopDestroyBlock();mode(6);next(21);}
            case 21->{if(!ack(mc,6))return;mc.level.disconnect();mc.disconnect();next(40);}
            default->{}
        }
    }
    @SubscribeEvent public static void beforeFrame(RenderFrameEvent.Pre event){if(!NativeRackClientFixture.enabled()||movingShot==null)return;var mc=Minecraft.getInstance();if(mc.level!=null&&mc.screen==null&&NativeRackAnimation.stats()[0]>0&&NativeRackAnimation.stats()[1]>movingBefore){mc.options.hideGui=true;movingFrame=true;}}
    @SubscribeEvent public static void movingImage(RenderFrameEvent.Post event)throws Exception{if(!NativeRackClientFixture.enabled()||movingShot==null||!movingFrame)return;var mc=Minecraft.getInstance();try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){var path=mc.gameDirectory.toPath().resolve("screenshots/native-module-"+movingShot+".png");java.nio.file.Files.createDirectories(path.getParent());image.writeToFile(path);}mc.options.hideGui=false;movingShot=null;movingFrame=false;}
    @SubscribeEvent public static void draw(ScreenEvent.Render.Post event){if(!NativeRackClientFixture.enabled()||!capture||!(event.getScreen() instanceof NativeRackScreen gui)||gui.samplePicker()==null)return;var graphics=event.getGuiGraphics();var items=new ItemStack[]{new ItemStack(NativeRackBindings.BLOCK),new ItemStack(NativeRackBindings.BLANK),new ItemStack(NativeRackBindings.AUTOPILOT)};for(int index=0;index<3;index++){int x=16+index*28,y=gui.height-28;graphics.fill(x,y,x+24,y+24,0xff202830);graphics.renderItem(items[index],x+4,y+4);}graphics.flush();drawn=true;}
    @SubscribeEvent public static void screenshot(RenderFrameEvent.Post event)throws Exception{if(!NativeRackClientFixture.enabled()||!capture||!drawn)return;var mc=Minecraft.getInstance();try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int scale=(int)mc.getWindow().getGuiScale();for(int index=0;index<3;index++){int ink=0;for(int y=0;y<16*scale;y++)for(int x=0;x<16*scale;x++){int pixel=image.getPixelRGBA((20+index*28)*scale+x,(mc.getWindow().getGuiScaledHeight()-24)*scale+y)&0xffffff;if(pixel==0x302820)continue;ink++;need(x>=scale&&x<15*scale&&y>=scale&&y<15*scale,"actual inventory icon padding "+index+" "+x+","+y);}need(ink>30,"visible authored native item "+index);}var path=mc.gameDirectory.toPath().resolve("screenshots/native-module-rack.png");java.nio.file.Files.createDirectories(path.getParent());image.writeToFile(path);}mc.options.hideGui=false;capture=false;drawn=false;}
}
