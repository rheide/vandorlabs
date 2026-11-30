package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.seating.client.NativeCockpitScreen;
import java.nio.file.Files;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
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

import static com.vandorlabs.neoforge.seating.NativeAdvancedChairFixture.*;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeAdvancedChairClientCheck {
    private static int stage, ticks, wait;
    private static String screenshot;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!enabled()) return;
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || game.level == null || game.gameMode == null || game.getOverlay() != null) return;
        require(++ticks < 1200, "timeout stage=" + stage + " pos=" + player.position()
            + " selected=" + player.getInventory().selected + " held=" + player.getMainHandItem()
            + " mode=" + game.gameMode.getPlayerMode());
        var block = NativeSeatBindings.BLOCKS.get(NativeSeatKind.ADVANCED);
        var owner = NativeSeatBlock.owner(game.level, ROOT);
        game.getToasts().clear();
        game.gui.getChat().clearMessages(true);
        switch (stage) {
            case 0 -> {
                if (game.gameMode.getPlayerMode() != GameType.SURVIVAL || player.getInventory().selected != 0
                    || !player.getMainHandItem().is(NativeSeatBindings.ITEMS.get(NativeSeatKind.ADVANCED))
                    || player.position().distanceToSqr(START) > .01) return;
                use(game, ROOT.below(), Direction.UP);
                stage++;
            }
            case 1 -> {
                if (owner == null || !block.complete(game.level, ROOT) || !player.getMainHandItem().isEmpty()) return;
                require(NativeSeatBlock.owner(game.level, SIDE) == owner && NativeSeatBlock.owner(game.level, ROOT.east()) == owner
                    && NativeSeatBlock.owner(game.level, ROOT.above()) == owner && owner.pilotHeight() == 0,
                    "all four cells resolve the single placed owner");
                require(geometry(game, ROOT, owner) > 0 && geometry(game, SIDE, owner) == 0, "only anchor emits authored chair");
                player.setXRot(19);
                screenshot = "advanced-pilot-chair-placed.png";
                select(game, 1);
                stage++;
            }
            case 2 -> {
                if (screenshot != null || !player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())) return;
                use(game, SIDE, Direction.NORTH);
                stage++;
            }
            case 3 -> {
                if (!(game.screen instanceof NativeCockpitScreen editor)) return;
                require(editor.getMenu().hostPos().equals(ROOT)&&editor.getMenu().cockpit()&&!editor.getMenu().programmableCockpit()
                    &&editor.button(200)==null&&!editor.button(201).active,"side opens the shared cockpit editor on the single Touch surface");
                screenshot="advanced-chair-touch-editor.png";
                stage=31;
            }
            case 31 -> {
                if(screenshot!=null||!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,401,0);
                screenshot="advanced-chair-receive-editor.png";
                stage=35;
            }
            case 35 -> {
                if(screenshot!=null||!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,402,0);
                screenshot="advanced-chair-rows-editor.png";
                stage=36;
            }
            case 36 -> {
                if(screenshot!=null||!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,203,0);
                screenshot="advanced-chair-pilot-editor.png";
                stage=37;
            }
            case 37 -> {
                if(screenshot!=null||!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,205,0);
                screenshot="advanced-chair-redstone-editor.png";
                stage=38;
            }
            case 38 -> {
                if(screenshot!=null||!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,204,0);
                click(editor,12,1);
                screenshot="advanced-chair-casing-editor.png";
                stage=4;
            }
            case 4 -> {
                if (screenshot!=null||owner == null || owner.pilotHeight() != 3 || !(game.screen instanceof NativeCockpitScreen editor)) return;
                click(editor,202,0);
                editor.channelField().setValue("8451,8452");
                for(int step=0;step<5;step++)click(editor,42,1);
                screenshot="advanced-chair-left-armrest-editor.png";
                stage++;
            }
            case 5 -> {
                if (screenshot != null || owner==null || owner.armrestChannels(3).size()!=2||owner.armrestMin(3)!=0
                    || !(game.screen instanceof NativeCockpitScreen editor)) return;
                click(editor,301,0);
                editor.channelField().setValue("8452");
                screenshot="advanced-chair-right-armrest-editor.png";
                stage=32;
            }
            case 32 -> {
                if(screenshot!=null||!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,201,0);
                stage=30;
            }
            case 30 -> {
                if(owner==null||owner.armrestChannels(4).first()!=8452)return;
                player.closeContainer();
                select(game, 3);
                wait = ticks;
                stage=6;
            }
            case 6 -> {
                if (game.screen != null || ticks < wait + 6 || !player.getMainHandItem().isEmpty()) return;
                use(game, SIDE, Direction.NORTH);
                stage++;
            }
            case 7 -> {
                if (!(player.getVehicle() instanceof NativeChairMount mount) || !ROOT.equals(mount.chairPos())) return;
                var cushion = NativeAdvancedChairGeometry.cushion(Direction.NORTH, 3);
                require(Math.abs(player.getX() - ROOT.getX() - cushion.x) < .001
                    && Math.abs(player.getZ() - ROOT.getZ() - cushion.z) < .001, "real rider matches authored cushion offset");
                require(Math.abs(net.minecraft.util.Mth.wrapDegrees(player.getYRot() - mount.getYRot())) < 1,
                    "boarding faces the player towards the chair's front");
                game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                screenshot = "advanced-pilot-chair-seated.png";
                stage++;
            }
            case 8 -> {
                if (screenshot != null) return;
                game.options.setCameraType(CameraType.FIRST_PERSON);
                aimAtGrip(game,owner,3);
                wait=ticks;
                stage=20;
            }
            case 20 -> {
                if(ticks<wait+8)return;
                var hit=actualGrip(game,owner,3);
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
                stage++;
            }
            case 21 -> {
                if(owner==null||owner.armrestLevel(3)!=7||owner.armrestLevel(4)!=7)return;
                require(player.isPassenger(),"left click reaches both linked grips while seated");
                aimAtGrip(game,owner,4);
                wait=ticks;
                stage++;
            }
            case 22 -> {
                if(ticks<wait+8)return;
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,actualGrip(game,owner,4));
                stage++;
            }
            case 23 -> {
                if(owner==null||owner.armrestLevel(3)!=10||owner.armrestLevel(4)!=10)return;
                screenshot="advanced-pilot-chair-armrest.png";
                stage++;
            }
            case 24 -> {
                if(screenshot!=null)return;
                aimAtTouch(game,owner);
                wait=ticks;
                stage=33;
            }
            case 33 -> {
                if(ticks<wait+8)return;
                openTouch(game,owner);
                stage=34;
            }
            case 34 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor))return;
                require(editor.getMenu().hostPos().equals(ROOT)&&!editor.button(201).active,
                    "ordinary Touch click and Configurizer use the same editor on the same owner");
                click(editor,202,0);click(editor,301,0);
                editor.channelField().setValue(Integer.toString(MODE_CHANNEL));
                click(editor,40,1);
                require(editor.button(40).getMessage().getString().equals("Control: Toggle")&&!editor.button(42).active,
                    "real reverse mode selection activates Toggle and disables limits");
                click(editor,NativeCockpitScreen.DONE,0);
                stage=41;
            }
            case 41 -> {
                if(game.screen!=null||owner.armrestKind(4)!=NativeChairArmrest.TOGGLE
                    ||!owner.armrestChannels(4).contains(MODE_CHANNEL)||owner.armrestLevel(4)!=0)return;
                aimAtGrip(game,owner,4);wait=ticks;stage=42;
            }
            case 42 -> {
                if(ticks<wait+8)return;
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,actualGrip(game,owner,4));
                stage=43;
            }
            case 43 -> {
                if(owner.armrestLevel(4)!=15)return;
                wait=ticks;stage=44;
            }
            case 44 -> {
                if(ticks<wait+26)return;
                require(owner.armrestLevel(4)==15,"Toggle remains latched beyond a pulse interval");
                aimAtTouch(game,owner);wait=ticks;stage=45;
            }
            case 45 -> {
                if(ticks<wait+8)return;
                openTouch(game,owner);stage=46;
            }
            case 46 -> {
                if(!(game.screen instanceof NativeCockpitScreen editor))return;
                click(editor,202,0);click(editor,301,0);click(editor,40,1);
                require(editor.button(40).getMessage().getString().equals("Control: Pulse (1 second)"),
                    "reverse direction wraps from Toggle to Pulse");
                click(editor,NativeCockpitScreen.DONE,0);
                stage=47;
            }
            case 47 -> {
                if(game.screen!=null||owner.armrestKind(4)!=NativeChairArmrest.PULSE||owner.armrestLevel(4)!=0)return;
                aimAtGrip(game,owner,4);wait=ticks;stage=48;
            }
            case 48 -> {
                if(ticks<wait+8)return;
                game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,actualGrip(game,owner,4));
                stage=49;
            }
            case 49 -> {
                if(owner.armrestLevel(4)!=15)return;
                stage=50;
            }
            case 50 -> {
                if(owner.armrestLevel(4)!=0)return;
                game.options.keyShift.setDown(true);
                wait=ticks;
                stage=9;
            }
            case 9 -> {
                if (player.isPassenger() || ticks < wait + 4) return;
                game.options.keyShift.setDown(false);
                select(game, 2);
                wait = ticks;
                stage++;
            }
            case 10 -> {
                if (ticks < wait + 6 || !player.getMainHandItem().is(Items.DIAMOND_PICKAXE)) return;
                game.gameMode.startDestroyBlock(SIDE, Direction.NORTH);
                stage++;
            }
            case 11 -> {
                if (game.level.isEmptyBlock(SIDE) && game.level.isEmptyBlock(ROOT)
                    && game.level.isEmptyBlock(ROOT.east()) && game.level.isEmptyBlock(ROOT.above())) {
                    game.gameMode.stopDestroyBlock();
                    stage++;
                    wait = ticks;
                } else game.gameMode.continueDestroyBlock(SIDE, Direction.NORTH);
            }
            case 12 -> {
                if (ticks < wait + 8) return;
                System.out.println("[vandorlabs][advanced-chair] client PASS");
                game.stop();
                stage++;
            }
        }
    }

    private static void click(NativeCockpitScreen editor,int id,int mouseButton){
        var control=editor.button(id);
        require(control!=null&&control.active&&editor.mouseClicked(control.getX()+4,control.getY()+4,mouseButton),
            "actual shared advanced chair control "+id);
    }

    private static void aimAtGrip(Minecraft game,NativeChairEntity owner,int index) {
        Vec3 pivot=NativeAdvancedChairGeometry.gripPivot(index,owner.armrestLevel(index));
        aimAt(game,Vec3.atLowerCornerOf(ROOT).add(pivot).add(0,.09,0));
    }
    private static void aimAtTouch(Minecraft game,NativeChairEntity owner){
        var face=owner.cockpitTouch().surface(Direction.NORTH,0,0);
        aimAt(game,Vec3.atLowerCornerOf(ROOT).add(face.topLeft()).add(face.right().scale(.45)).add(face.down().scale(.5)));
    }
    private static void openTouch(Minecraft game,NativeChairEntity owner){
        var player=game.player;
        var eye=player.getEyePosition();
        var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit=game.level.clip(new net.minecraft.world.level.ClipContext(eye,end,
            net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,player));
        var input=owner.cockpitTouch().pick(hit.getBlockPos(),eye,end);
        require(input!=null&&input.slot()==0&&input.row()==-1,"ordinary ray reaches the unassigned advanced touch surface");
        game.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
    }
    private static void aimAt(Minecraft game,Vec3 aim){
        Vec3 delta=aim.subtract(game.player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        game.player.setYRot(yaw);
        game.player.setXRot(pitch);
        game.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot(yaw,pitch,game.player.onGround()));
    }
    private static BlockHitResult actualGrip(Minecraft game,NativeChairEntity owner,int index) {
        Vec3 eye=game.player.getEyePosition();
        var hit=game.level.clip(new net.minecraft.world.level.ClipContext(eye,eye.add(game.player.getViewVector(1).scale(4.5)),
            net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,game.player));
        require(hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK
            &&hit.getBlockPos().equals(index==3?SIDE:ROOT),"posed, seated grip resolves via the native pick ray: "+hit.getBlockPos());
        return hit;
    }

    private static int geometry(Minecraft game, BlockPos pos, NativeChairEntity owner) {
        var state = game.level.getBlockState(pos);
        var model = game.getBlockRenderer().getBlockModel(state);
        var data = model.getModelData(game.level, pos, state, owner.getModelData());
        var quads = model.getQuads(state, null, RandomSource.create(0), data, null);
        require(quads.stream().noneMatch(quad -> quad.getSprite().contents().name().getPath().equals("missingno")),
            "all authored materials resolve");
        return quads.size();
    }

    private static void use(Minecraft game, BlockPos pos, Direction face) {
        var point = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
    }

    private static void select(Minecraft game, int hotbarSlot) {
        game.player.getInventory().selected = hotbarSlot;
        game.player.connection.send(new ServerboundSetCarriedItemPacket(hotbarSlot));
    }

    @SubscribeEvent
    public static void render(RenderFrameEvent.Post event) throws Exception {
        if (!enabled() || screenshot == null) return;
        var game = Minecraft.getInstance();
        var path = game.gameDirectory.toPath().resolve("screenshots/" + screenshot);
        try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
            Files.createDirectories(path.getParent());
            image.writeToFile(path);
        } finally {
            screenshot = null;
        }
    }

    private NativeAdvancedChairClientCheck() {}
}
