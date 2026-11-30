package com.vandorlabs.neoforge.programmer;

import com.vandorlabs.credentials.CatalogChipPolicy;
import com.vandorlabs.neoforge.builders.NativeBlockRecipeData;
import com.vandorlabs.neoforge.credentials.NativeChipTypes;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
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

@EventBusSubscriber(modid = "vandorlabs")
public final class ProgrammerCatalogPlayerChecks {
    private static final String PROPERTY = "vandorlabs.programmerCatalogCheck";
    private static final String MARKER = "[vandorlabs][programmer-catalog-player]";
    private static final BlockPos ROOT = new BlockPos(0,96,-1);
    private static final Vec3 ACTOR = new Vec3(.5,96,-3.25);
    private static final String PRIVATE = "PRIVATE_CATALOG_OWNER_PAYLOAD";
    private static NativeProgrammerEntity station;
    private static ServerPlayer actor;
    private static ItemStack master, learned;
    private static boolean browsed, finished;

    private static boolean enabled() { return Boolean.getBoolean(PROPERTY); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor = player;
        var world = player.serverLevel();
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.getServer());
        world.setDayTime(6000);
        for (BlockPos at : BlockPos.betweenClosed(ROOT.offset(-3,-1,-4),ROOT.offset(4,3,3)))
            world.setBlockAndUpdate(at,(at.getY()<ROOT.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected=0;
        player.connection.teleport(ACTOR.x,ACTOR.y,ACTOR.z,0,0);
        var item = new ItemStack(NativeProgrammerRegistrations.ITEM.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,item);
        var support=ROOT.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0,.5,0),Direction.UP,support,false);
        need(item.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction(),"normal Programmer placement");
        station=(NativeProgrammerEntity)world.getBlockEntity(ROOT);
        need(station!=null&&station.getBlockState().getValue(NativeProgrammerBlock.FACING)==Direction.NORTH,"north-facing console");
        master=NativeChipTypes.variant("catalog");
        var rootData=master.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        rootData.putString("FixturePrivate",PRIVATE);
        master.set(DataComponents.CUSTOM_DATA,CustomData.of(rootData));
        learned=NativeCredentialItems.dataChip(0);
        NativeBlockRecipeData.write(learned,new ItemStack(Blocks.COPPER_BLOCK),world.registryAccess());
        station.setItem(1,master.copy());
        station.setItem(2,learned.copy());
        var shown = station.journalView();
        need(shown!=null&&shown.catalog.slot()==1&&shown.catalog.designs.getFirst().equals("synthesis_tower_core")
                &&shown.pageCount()>10,"complete ordered Master Catalog takes Input priority");
        var publicData=station.getUpdateTag(world.registryAccess());
        need(!publicData.toString().contains(PRIVATE) && !publicData.contains("Items"),"Catalog wire excludes private retained stacks");
        var wire=publicData.getCompound("Journal");
        var decoded=NativeProgrammerJournalView.read(wire);
        need(decoded.catalog.designs.equals(shown.catalog.designs),"bounded ordered public round trip");
        var longNamed = master.copy();
        String fullName = "Research equipment and propulsion module";
        var namedData = rootData.copy();
        namedData.putString("CatalogName",fullName);
        longNamed.set(DataComponents.CUSTOM_DATA,CustomData.of(namedData));
        var named = NativeProgrammerCatalog.prepare(longNamed,1);
        need(NativeProgrammerCatalog.read(named.write()).title().equals("Catalog Chip ("+fullName+")"),
                "the full 40-character title projects alongside its chip label");
        var oversized = wire.copy();
        oversized.put("Page", IntTag.valueOf(CatalogChipPolicy.MAX_DESIGNS * CatalogChipPolicy.MACHINES.length));
        boolean rejected=false;
        try { NativeProgrammerJournalView.read(oversized); } catch (IllegalArgumentException invalid) { rejected=true; }
        need(rejected,"out-of-range Catalog page refused");
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(!enabled()||actor==null||station==null||finished)return;
        if(station.journalView()!=null&&station.journalView().page==10){
            need(ItemStack.matches(station.getItem(1),master)&&ItemStack.matches(station.getItem(2),learned),"page browsing never rewrites either chip");
            browsed=true;
        }
        if(!browsed||!station.getItem(1).isEmpty())return;
        var view=station.journalView();
        need(ItemStack.matches(actor.getMainHandItem(),master)&&ItemStack.matches(station.getItem(2),learned)
                &&view!=null&&view.catalog.slot()==2&&view.page==0&&view.pageCount()==1&&view.catalog.recipe().is(Blocks.COPPER_BLOCK.asItem()),
                "real Input removal preserves ownership and selects the digitized Output");
        finished=true;
        System.out.println(MARKER+" server PASS ordered bounded projection, read-only browsing and digitized Output");
    }

    private static void need(boolean value,String detail){
        if(!value)throw new IllegalStateException("Programmer Catalog: "+detail);
    }

    @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
    public static final class Client {
        private static int stage, frames, ticks, current;
        private static String screenshot;
        private static boolean captured;

        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            if(!enabled())return;
            var game=Minecraft.getInstance();
            if(game.screen instanceof AccessibilityOnboardingScreen onboarding){onboarding.onClose();return;}
            if(game.player==null||game.level==null||game.gameMode==null||game.screen!=null||game.getOverlay()!=null)return;
            frames++;
            need(++ticks<1200,"client timeout stage="+stage+" page="+current+" held="+game.player.getMainHandItem()
                    +" initialMode="+game.gameMode.getPlayerMode()+" selected="+game.player.getInventory().selected+" position="+game.player.position());
            if(!(game.level.getBlockEntity(ROOT) instanceof NativeProgrammerEntity owner)||owner.journalView()==null)return;
            var view=owner.journalView();
            var block=(NativeProgrammerBlock)owner.getBlockState().getBlock();
            switch(stage){
                case 0 -> {
                    if(frames<20||view.catalog==null||view.catalog.slot()!=1||game.gameMode.getPlayerMode()!=GameType.SURVIVAL
                            || !game.player.getMainHandItem().isEmpty() || game.player.position().distanceToSqr(ACTOR)>.01) return;
                    need(owner.getItem(1).isEmpty()&&view.page==0&&view.pageCount()>10,"redacted client Catalog on page one");
                    game.options.hideGui=true;
                    aimAt(game,block,160,66);
                    capture("catalog-master-tower.png");
                    next(1);
                }
                case 1 -> {
                    if(!captured)return;
                    aimAt(game,block,280,124);
                    next(2);
                }
                case 2 -> {
                    if(frames<6)return;
                    click(game,block,owner,3);
                    next(3);
                }
                case 3 -> {
                    if(view.page!=current+1)return;
                    current=view.page;
                    if(current==1){
                        aimAt(game,block,160,66);
                        capture("catalog-master-press.png");
                        next(1);
                    }else if(current==10){
                        aimAt(game,block,40,124);
                        next(4);
                    }else next(2);
                }
                case 4 -> {
                    if(frames<6)return;
                    click(game,block,owner,3);
                    next(5);
                }
                case 5 -> {
                    if(view.page!=9)return;
                    aim(game,new Vec3(28D/16,96+16.02/16,-1+.546875));
                    next(6);
                }
                case 6 -> {
                    if(frames<6)return;
                    click(game,block,owner,1);
                    next(7);
                }
                case 7 -> {
                    if(view.catalog==null||view.catalog.slot()!=2||!NativeChipTypes.type(game.player.getMainHandItem()).equals("catalog"))return;
                    need(view.page==0&&view.catalog.recipe().is(Blocks.COPPER_BLOCK.asItem()),"client receives one valid inert recipe");
                    aimAt(game,block,160,66);
                    capture("catalog-digitized-copper.png");
                    next(8);
                }
                case 8 -> {
                    if(!captured)return;
                    game.options.hideGui=false;
                    System.out.println(MARKER+" client PASS actual Prev/Next through eleven pages and digitized block rendering");
                    game.stop();
                    next(9);
                }
                default -> {}
            }
        }

        private static void next(int value){stage=value;frames=0;}

        private static void aimAt(Minecraft game, NativeProgrammerBlock block, double x,double y) {
            var pixel=block.journalPlane().point(x,y);
            aim(game,Vec3.atLowerCornerOf(ROOT).add(pixel.x,pixel.y,pixel.z));
        }

        private static void aim(Minecraft game,Vec3 at){
            var p=game.player;
            var d=at.subtract(p.getEyePosition());
            float yaw=(float)-Math.toDegrees(Math.atan2(d.x,d.z));
            float pitch=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance()));
            p.setYRot(yaw);p.setYHeadRot(yaw);p.setXRot(pitch);
            p.connection.send(new ServerboundMovePlayerPacket.Rot(yaw,pitch,p.onGround()));
        }

        private static void click(Minecraft game,NativeProgrammerBlock block,NativeProgrammerEntity owner,int expected){
            game.gameRenderer.pick(1);
            need(game.hitResult instanceof BlockHitResult,"actual physical Programmer hit");
            var hit=(BlockHitResult)game.hitResult;
            var player=game.player;
            var start=player.getEyePosition();
            var pickup=block.trace(hit.getBlockPos(),game.level.getBlockState(hit.getBlockPos()),start,
                    start.add(player.getLookAngle().scale(player.blockInteractionRange())));
            need(block.installed(game.level,hit.getBlockPos())==owner&&pickup!=null&&pickup.slot()==expected,
                    "authored physical slot="+expected+" traced="+pickup+" hit="+hit);
            game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
        }

        private static void capture(String name){screenshot=name;captured=false;}

        @SubscribeEvent public static void frame(RenderFrameEvent.Post event) throws IOException {
            if(!enabled()||screenshot==null||frames<8)return;
            var game=Minecraft.getInstance();
            if(game.screen!=null||game.getOverlay()!=null)return;
            String name=screenshot;
            screenshot=null;
            try(var image=Screenshot.takeScreenshot(game.getMainRenderTarget())){
                image.writeToFile(game.gameDirectory.toPath().resolve(name));
                int color=0, copper=0;
                int cx=image.getWidth()/2,cy=image.getHeight()/2;
                for(int y=cy-20;y<cy+20;y++)for(int x=cx-35;x<cx+35;x++){
                    int pixel=image.getPixelRGBA(x,y);
                    int r=pixel&255,g=pixel>>>8&255,b=pixel>>>16&255;
                    if(Math.max(r,Math.max(g,b))>55)color++;
                    if(r>g+20&&g>b+8) copper++;
                }
                need(color>30&&(name.contains("copper")?copper>30:true),"visible physical blueprint pixels="+color+" copper="+copper+" file="+name);
            }
            captured=true;
        }
    }
}
