package com.vandorlabs.neoforge.builders;

import com.vandorlabs.machines.CoreLayout;
import com.vandorlabs.drives.MaxwellModels;
import com.vandorlabs.drives.MaxwellSoundSynth;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.builders.client.NativeDriveScreen;
import com.vandorlabs.neoforge.builders.client.NativeBuilderScreen;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.redstone.ChannelList;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class NativeDriveClientFixture {
    private static UUID actor;
    private static int serverStep;
    private static final int TOWER=NativeDriveDesign.SUPPORTED.size(), TOWER_ACTION=TOWER*4;
    private static final boolean MAXWELL_ONLY=Boolean.getBoolean("vandorlabs.maxwellClient");
    private static final int LAST_ACTION=MAXWELL_ONLY?4:TOWER_ACTION+2;
    private static final ChannelList BANK = ChannelList.of(317, 318);
    private static final NativeDriveSettings.Engine MAXWELL_ENGINE = new NativeDriveSettings.Engine(MaxwellModels.EXPOSED_BELL,
            MaxwellSoundSynth.SCIFI, 12, 5, 11);

    private static BlockPos root(int drive) { return NativeBuilderClientFixture.ROOT.east(drive * 8); }
    private static BlockPos ack(int stage) { return root(Math.min(stage/4+1,TOWER)).offset(-3,-1,3+stage%4); }

    static void login(ServerPlayer player) {
        actor = player.getUUID();
        var world = player.serverLevel();
        for (int x = -3; x <= 53; x++) for (int z = -5; z <= 5; z++) {
            world.setBlock(new BlockPos(x, 95, z), Blocks.STONE.defaultBlockState(), 3);
            for (int y = 96; y <= 100; y++) world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        }
        for (int i = 0; i <= (MAXWELL_ONLY?0:TOWER); i++) {
            String id = i == TOWER ? "synthesis_tower" : NativeDriveDesign.SUPPORTED.get(i).id;
            var root = root(i);
            var core = NativeBuilderBindings.CORES.get(id);
            var design = core.design;
            var layout = new CoreLayout(design.width(), design.height(), design.depth(), Direction.NORTH.get3DDataValue(), 0, 0);
            world.setBlock(root, core.defaultBlockState(), 3);
            for (int x = 0; x < design.width(); x++) for (int y = 0; y < design.height(); y++) for (int z = 0; z < design.depth(); z++) {
                var at = root.offset(x, y, z);
                if (!at.equals(root) && layout.frame(x, y, z)) world.setBlock(at, NativeBuilderFormation.matter().defaultBlockState(), 3);
            }
        }
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        held(player, ItemStack.EMPTY, aim(0, 0));
        System.out.println("[vandorlabs][builder-client] drive-setup PASS Survival and authored frames");
    }

    private static Vec3 aim(int machine, int action) {
        var root = root(machine);
        if(machine==TOWER)return new Vec3(root.getX()+(action==0?.5:2.8),root.getY()+(action==0?.5:.95),0);
        var drive = NativeDriveDesign.SUPPORTED.get(machine);
        return switch (action) {
            case 0 -> new Vec3(root.getX() + .5, root.getY() + .5, 0);
            case 3 -> drive.hasChip()?new Vec3(root.getX()+drive.chipX,root.getY()+drive.chipY,drive.chipZ):
                    new Vec3(root.getX()+.5,root.getY()+1.275,0);
            default -> new Vec3(root.getX()+(drive.computer()?.5:1.8),root.getY()+1.275,0);
        };
    }

    static void apply(ServerPlayer player, int operation) {
        need(player.getUUID().equals(actor) && serverStep == operation && operation < LAST_ACTION, "ordered drive actor");
        int machine = operation / 4;
        var tile = (NativeBuilderEntity) player.serverLevel().getBlockEntity(root(machine));
        need(tile != null && tile.formed() && tile.available() && tile.synthesisReady(), "async formation ready");
        if(machine==TOWER){
            if(operation==TOWER_ACTION){
                tile.setItem(3,com.vandorlabs.neoforge.credentials.NativeChipTypes.variant("catalog"));
                held(player,ItemStack.EMPTY,aim(machine,1));
            }else{
                need(player.containerMenu==player.inventoryMenu&&tile.selectedDesign()==NativeBuilderProducts.VECTOR_FOLD&&tile.activation()==2,
                        "Tower selects Vector Fold and its shared activation control remains independent");
                System.out.println("[vandorlabs][builder-client] drive-controls PASS native menus/Configurator/activity/chips/Tower wheel and drag");
            }
            player.serverLevel().setBlock(ack(operation), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
            serverStep++;
            return;
        }
        var settings = tile.driveSettings();
        switch (operation % 4) {
            case 0 -> {
                if (tile.maxwell()) {
                    var side = tile.facing();
                    var inlet = player.serverLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                            tile.maxwellPort(side), side);
                    need(inlet != null && inlet.fill(NativeMaxwellRuntimeChecks.fuel(250),
                            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 250,
                            "actual placed Maxwell inlet fills the visible gauge");
                }
                held(player, tile.drive().manualActivity()?new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()):ItemStack.EMPTY, aim(machine, 1));
            }
            case 1 -> {
                need(player.containerMenu == player.inventoryMenu && settings.redstone() && settings.inverted()==tile.drive().engine() && settings.levels()==tile.drive().engine()
                        && (tile.maxwell() ? tile.maxwellFuel() > 0 && settings.equals(NativeDriveSettings.maxwell(true, true, true, MAXWELL_ENGINE))
                        : !settings.animated() && settings.speed() == 0 && settings.particles() == 0 && settings.threshold() == 8)
                        && tile.channels().equals(BANK),
                        "ordinary open sends real Drive controls and reverse cycling");
                held(player, tile.drive().manualActivity()?ItemStack.EMPTY:new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()), aim(machine, 2));
            }
            case 2 -> {
                need(player.containerMenu == player.inventoryMenu && settings.redstone() && settings.inverted()==tile.drive().engine()
                        && tile.driveLevel() == (tile.drive().engine()&&!tile.maxwell()?15:0) && (!tile.maxwell()||tile.maxwellFuel()==0) && (!tile.drive().manualActivity()||tile.driveActivity()==(tile.drive().defaultActivity()+1)%3), "same drive session or Oculus state click preserves configured power");
                held(player, NativeCredentialItems.dataChip(3), aim(machine, 3));
            }
            case 3 -> {
                if(tile.drive().hasChip()){
                    need(player.getMainHandItem().isEmpty()&&NativeCredentialItems.company(tile.getItem(3))==3,
                            "one mounted chip transfers through the authored hit");
                }else if(tile.maxwell()){
                    need(player.containerMenu == player.inventoryMenu && NativeCredentialItems.company(player.getMainHandItem()) == 3
                            && tile.getItem(3).isEmpty(), "Maxwell opens its controls without taking the held chip");
                    System.out.println("[vandorlabs][builder-client] maxwell-controls PASS filledGauge/normalAndConfigurator/activationAndSignalBothDirections/bellAndSoundSliders/purge/noChip");
                }else{
                    need(NativeCredentialItems.company(player.getMainHandItem())==3&&tile.getItem(3).isEmpty()
                            &&tile.driveActivity()==(tile.drive().defaultActivity()+2)%3,
                            "chipless computer cycles activity without taking the held chip");
                }
                held(player, ItemStack.EMPTY, aim(machine+1, 0));
            }
            default -> throw new IllegalArgumentException("Drive action");
        }
        player.serverLevel().setBlock(ack(operation), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
        serverStep++;
    }

    static void logout(Player player) {
        if (!player.getUUID().equals(actor)) return;
        need(serverStep == LAST_ACTION, "both drive journeys complete");
        System.out.println("[vandorlabs][builder-client] logout PASS");
    }

    private static void held(ServerPlayer player, ItemStack stack, Vec3 target) {
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.connection.send(new ClientboundSetCarriedItemPacket(0));
        player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, 0, stack.copy()));
        player.inventoryMenu.broadcastChanges();
        float pitch = (float) Math.toDegrees(Math.atan2(96 + player.getEyeHeight() - target.y, target.z + 2.5));
        player.connection.teleport(target.x, 96, -2.5, 0, pitch);
    }

    private static void need(boolean value, String reason) {
        if (!value) throw new AssertionError("Drive player step " + serverStep + ": " + reason);
    }

    @EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
    public static final class ClientChecks {
        private static int step, delay;
        private static boolean sent, disconnected, complete, scrolled, activationEdited, maxwellWorldShot, maxwellMenuShot, maxwellAudioEdited;
        private static String capture;

        @SubscribeEvent public static void screenshot(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) throws java.io.IOException {
            if (capture == null) return;
            var mc = Minecraft.getInstance();
            var path = mc.gameDirectory.toPath().resolve("screenshots").resolve(capture + ".png");
            java.nio.file.Files.createDirectories(path.getParent());
            try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(path);
            }
            capture = null;
        }

        @SubscribeEvent public static void tick(ClientTickEvent.Post tick) {
            if (!NativeBuilderClientFixture.enabled() || !NativeBuilderClientFixture.drivesOnly() || complete) return;
            var mc = Minecraft.getInstance();
            try {
                if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen intro) {
                    intro.onClose();
                    return;
                }
                if (disconnected && mc.level == null) {
                    complete = true;
                    System.out.println("[vandorlabs][builder-client] client PASS "+(MAXWELL_ONLY?"Maxwell physicalSurvival/fill/Engine/Configurator/purge"
                            :"MaxwellMeridianOculusVectorFoldComputers physicalSurvival/dialogs/Configurator/mount"));
                    mc.stop();
                    return;
                }
                if (mc.player == null || mc.level == null || mc.gameMode == null) return;
                if (++delay > 450) throw new AssertionError("Drive client operation " + step + " mode "
                        + mc.gameMode.getPlayerMode() + " slot " + mc.player.getInventory().selected
                        + " held " + mc.player.getMainHandItem() + " position " + mc.player.position() + " screen " + mc.screen);
                if (step > 0 && !mc.level.getBlockState(ack(step - 1)).is(Blocks.EMERALD_BLOCK)) return;
                if (step == LAST_ACTION) {
                    disconnected = true;
                    mc.level.disconnect();
                    mc.disconnect();
                    return;
                }
                int machine = step / 4, action = step % 4;
                if (!(mc.level.getBlockEntity(root(machine)) instanceof NativeBuilderEntity tile)) return;
                if (!sent) {
                    if (!ready(mc, aim(machine, action), machine, action)) return;
                    if (tile.maxwell() && action == 1 && !maxwellWorldShot) {
                        if (tile.maxwellFuel() <= 0) return;
                        maxwellWorldShot = true;
                        capture = "native-maxwell-filled-world";
                        return;
                    }
                    if (capture != null) return;
                    var hit = mc.player.pick(mc.player.blockInteractionRange(), 1, false);
                    need(hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                            && NativeBuilderBindings.ownerAt(mc.level, block.getBlockPos()) == tile, "real ray reaches an authored owned cell");
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) hit);
                    sent = true;
                    return;
                }
                if (action == 0 && (!tile.formed() || tile.transactionBlocked())) return;
                boolean manual=tile.drive()!=null&&tile.drive().manualActivity();
                if(action==2&&manual&&tile.driveActivity()!=(tile.drive().defaultActivity()+1)%3)return;
                if(machine==TOWER&&action==1){
                    if(!(mc.screen instanceof NativeBuilderScreen builder)
                            ||(builder.getMenu().value(10)&1<<NativeBuilderProducts.VECTOR_FOLD)==0)return;
                    if(!scrolled){scrollToArray(builder);scrolled=true;return;}
                    if(builder.getMenu().value(0)!=NativeBuilderProducts.VECTOR_FOLD)return;
                    if(!activationEdited){
                        var redstone=builder.control(101);
                        need(builder.mouseClicked(redstone.getX()+4,redstone.getY()+4,0),"Tower Redstone tab");
                        var activation=builder.control(10);
                        need(builder.page()==1&&activation!=null&&activation.getMessage().getString().startsWith("Activation")
                                &&builder.mouseClicked(activation.getX()+4,activation.getY()+4,1),
                                "Redstone activation right-click remains separate from Vector recipe index 10");
                        activationEdited=true;
                        return;
                    }
                    if(builder.getMenu().value(7)!=2)return;
                    builder.onClose();
                }else if (action == 1 || action == 2&&!manual) {
                    if (!(mc.screen instanceof NativeDriveScreen drive)) return;
                    if (action == 1) {
                        if (tile.maxwell() && tile.maxwellFuel() <= 0) return;
                        if (tile.maxwell() && !maxwellAudioEdited) {
                            if (!NativeMaxwellSoundProbe.enginePlaying()) return;
                            click(drive, "Model: Classic", 0);
                            click(drive, "Model: Exposed Bell", 1);
                            click(drive, "Model: Classic", 1);
                            click(drive, "Model: Armored Bell", 1);
                            click(drive, "Model: Exposed Bell", 1);
                            click(drive, "Model: Classic", 0);
                            click(drive, "Sound: Rocket", 0);
                            click(drive, "Preview: Off", 0);
                            slider(drive, "Tone", MAXWELL_ENGINE.tone());
                            slider(drive, "Rumble", MAXWELL_ENGINE.rumble());
                            slider(drive, "Volume", MAXWELL_ENGINE.volume());
                            maxwellAudioEdited = true;
                            return;
                        }
                        if (tile.maxwell() && !maxwellMenuShot) {
                            if (!NativeMaxwellSoundProbe.previewPlaying()) return;
                            maxwellMenuShot = true;
                            capture = "native-maxwell-engine-menu";
                            return;
                        }
                        if (capture != null) return;
                        edit(drive, tile.drive());
                    }
                    else {
                        click(drive, "Redstone", 0);
                        need(drive.children().stream().anyMatch(widget -> widget instanceof EditBox field && BANK.equals(ChannelList.parse(field.getValue()))),
                                "Configurator opens identical controls and persisted channels");
                        if (tile.maxwell()){
                            need(drive.getMenu().settings().engine().equals(MAXWELL_ENGINE), "Reopened Maxwell retains bell and edited sound");
                            click(drive, "Engine", 0);
                            click(drive, "Purge Tank", 0);
                        }
                    }
                    drive.onClose();
                }
                if(action==3){
                    if(tile.drive().hasChip()){
                        if(tile.getItem(3).isEmpty()||!mc.player.getMainHandItem().isEmpty())return;
                    }else if(tile.maxwell()){
                        if (!(mc.screen instanceof NativeDriveScreen drive)) return;
                        drive.onClose();
                    }else if(tile.driveActivity()!=(tile.drive().defaultActivity()+2)%3)return;
                }
                PacketDistributor.sendToServer(new NativeBuilderClientFixture.Mode(step++));
                sent = false;
                delay = 0;
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.out.println("[vandorlabs][builder-client] FAIL " + failure);
                mc.stop();
            }
        }

        private static boolean ready(Minecraft mc, Vec3 target, int machine, int operation) {
            if (mc.screen != null || mc.gameMode.getPlayerMode() != GameType.SURVIVAL || mc.player.getInventory().selected != 0
                    || mc.player.position().distanceToSqr(target.x, 96, -2.5) > .01
                    || mc.player.getLookAngle().dot(target.subtract(mc.player.getEyePosition()).normalize()) <= .9999) return false;
            var stack = mc.player.getMainHandItem();
            return machine==TOWER ? stack.isEmpty() : operation == (NativeDriveDesign.SUPPORTED.get(machine).manualActivity()?1:2) ? stack.is(VandorLabsBootstrap.CONFIGURIZER.get())
                    : operation == 3 ? NativeCredentialItems.accepts(stack, true) : stack.isEmpty();
        }

        private static void scrollToArray(NativeBuilderScreen screen){
            var first=screen.control(0);
            need(first!=null&&screen.control(NativeBuilderProducts.VECTOR_FOLD)==null,"ten designs overflow the initial eight visible rows");
            double startX=first.getX()+2,startY=first.getY()+2;
            double trackX=first.getX()+first.getWidth()+3,bottom=first.getY()+first.getHeight()*8-2;
            need(screen.mouseScrolled(startX,startY,0,-1)&&screen.mouseScrolled(startX,startY,0,-1)
                    &&screen.control(NativeBuilderProducts.VECTOR_FOLD)!=null,"wheel reveals the tenth design");
            need(screen.mouseClicked(trackX,bottom,0)&&screen.mouseDragged(trackX,startY,0,0,startY-bottom),"scrollbar drags back to the first design");
            screen.mouseReleased(trackX,startY,0);
            need(screen.control(0)!=null&&screen.control(NativeBuilderProducts.VECTOR_FOLD)==null,"scrollbar restores the top of the list");
            need(screen.mouseScrolled(startX,startY,0,-1)&&screen.mouseScrolled(startX,startY,0,-1),"wheel works after scrollbar release");
            var oculus=screen.control(NativeBuilderProducts.VECTOR_FOLD);
            need(oculus!=null&&screen.mouseClicked(oculus.getX()+4,oculus.getY()+4,0),"actual Vector Fold recipe selection click");
        }

        private static void edit(NativeDriveScreen screen, NativeDriveDesign design) {
            if (design == NativeDriveDesign.LONGBURN) {
                need(screen.children().stream().noneMatch(w->w instanceof AbstractWidget b
                        && (b.getMessage().getString().equals("Keyboard") || b.getMessage().getString().equals("Displays"))),
                        "Maxwell exposes its Engine and Redstone tabs");
                click(screen, "Redstone", 0);
                for (var child : screen.children()) if (child instanceof EditBox box) box.setValue("317,318");
                click(screen, "Activation: Disabled", 0);
                click(screen, "Activation: Redstone ON", 0);
                click(screen, "Activation: Redstone OFF", 0);
                click(screen, "Activation: Disabled", 1);
                click(screen, "Activation: Redstone OFF", 1);
                click(screen, "Activation: Redstone ON", 1);
                click(screen, "Activation: Disabled", 1);
                click(screen, "Signal: Digital", 0);
                click(screen, "Signal: Analog", 1);
                click(screen, "Signal: Digital", 0);
                return;
            }
            click(screen, "Animated", 0);
            click(screen, "Speed: Normal", 1);
            if(design.computer()){
                need(screen.children().stream().noneMatch(w->w instanceof AbstractWidget b&&b.getMessage().getString().equals("Keyboard")),
                        "computers provide their single authored Displays surface");
            }
            click(screen, "Redstone", 0);
            for (var child : screen.children()) if (child instanceof EditBox box) box.setValue("317,318");
            click(screen, "Activation: Manual", 0);
            if(!design.engine()){
                need(screen.children().stream().noneMatch(w->w instanceof AbstractWidget button&&button.getMessage().getString().startsWith("Engine")),
                        "Vector Fold exposes display and Boolean Redstone controls");
                return;
            }
            click(screen, "Engine: Redstone ON", 1);
            click(screen, "Brightness: On/Off", 0);
            need(screen.children().stream().noneMatch(w->w instanceof AbstractWidget button
                    &&button.getMessage().getString().contains("Particles")),"decorative Redstone has no exhaust controls");
            click(screen, "Engine", 0);
            need(screen.children().stream().noneMatch(w->w instanceof AbstractWidget button
                    &&button.getMessage().getString().contains("Particles")),"decorative Engine has no exhaust controls");
        }

        private static void slider(NativeDriveScreen screen, String label, int value) {
            var slider = screen.children().stream().filter(NativeIntegerSlider.class::isInstance).map(NativeIntegerSlider.class::cast)
                    .filter(widget -> widget.getMessage().getString().startsWith(label + ":")).findFirst().orElseThrow();
            double x = slider.getX() + 4 + (slider.getWidth() - 8) * value / 15D;
            double y = slider.getY() + slider.getHeight() * .5;
            need(screen.mouseClicked(slider.getX() + 5, y, 0) && screen.mouseDragged(x, y, 0, x - slider.getX() - 5, 0),
                    "actual drag updates " + label);
            screen.mouseReleased(x, y, 0);
            need(slider.getIntValue() == value, label + " lands on " + value);
        }

        private static void click(NativeDriveScreen screen, String label, int button) {
            for (var child : screen.children()) {
                if (child instanceof AbstractWidget widget && widget.getMessage().getString().equals(label)) {
                    need(screen.mouseClicked(widget.getX() + widget.getWidth() / 2., widget.getY() + widget.getHeight() / 2., button),
                            "actual option click " + label);
                    return;
                }
            }
            throw new AssertionError("Missing drive option " + label);
        }
    }

    private NativeDriveClientFixture() {}
}
