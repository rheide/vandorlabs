package com.vandorlabs.neoforge.turntable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.compat.NativeOptionalTransferSamples;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeTurntablePlayerChecks {
    private static int stage;
    private static int ticks;
    private static int window;
    private static boolean itemReady;

    @SubscribeEvent public static void chat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event) {
        if (!NativeTurntablePlayerFixture.itemPhase().isEmpty()
                && event.getMessage().getString().equals(NativeTurntablePlayerFixture.ITEM_DONE)) itemReady = true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!NativeTurntablePlayerFixture.enabled()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen intro) {
            intro.onClose();
            return;
        }
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        var root = NativeTurntablePlayerFixture.ROOT;
        var screen = mc.screen instanceof NativeTurntableScreen panel ? panel : null;
        var menu = screen == null ? null : screen.getMenu();
        if (++ticks >= 1000) {
            throw new AssertionError("Turntable stage=" + stage + " mode=" + mc.gameMode.getPlayerMode()
                    + " slot=" + mc.player.getInventory().selected + " held=" + mc.player.getMainHandItem()
                    + " pos=" + mc.player.position() + " screen=" + screen + " status=" + (menu == null ? "" : menu.status()));
        }
        var itemPhase = NativeTurntablePlayerFixture.itemPhase();
        if (itemPhase.equals("reopen") || itemPhase.equals("turn") && stage == 9) {
            if (!itemReady || screen != null) return;
            var goal = NativeTurntablePlayerFixture.itemFeet(true);
            var items = mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(goal, goal).inflate(1));
            if (items.stream().noneMatch(item -> item.position().distanceToSqr(goal) < .027
                    && ItemStack.matches(item.getItem(), NativeTurntablePlayerFixture.itemStack()))) return;
            System.out.println("[vandorlabs][turntable-player] client PASS tracked item at rotated Surface " + itemPhase);
            mc.stop();
            return;
        }
        switch (stage) {
            case 0 -> {
                if (mc.screen != null || mc.gameMode.getPlayerMode() != GameType.SURVIVAL
                        || !mc.player.getMainHandItem().isEmpty() || mc.player.getInventory().selected != 0
                        || mc.player.position().distanceToSqr(NativeTurntablePlayerFixture.ACTOR) > .02
                        || !(mc.level.getBlockEntity(root) instanceof NativeTurntableEntity)) return;
                CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), false, mc.level.registryAccess());
                var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse("vandorlabs:vandorlabs"));
                var item = NativeTurntableBindings.block.asItem();
                if (tab.getDisplayItems().stream().filter(stack -> stack.is(item)).count() != 1
                        || CreativeModeTabs.searchTab().getDisplayItems().stream().filter(stack -> stack.is(item)).count() != 1) {
                    throw new AssertionError("Experimental Turntable must appear once in Creative and search");
                }
                use(mc);
                stage++;
            }
            case 1 -> {
                if (menu == null || menu.busy()) return;
                window = menu.containerId;
                click(screen, "Height:", .07);
                click(screen, "RPM:", .998);
                stage++;
            }
            case 2 -> {
                if (menu == null || menu.height() != 2 || menu.rpm() != 10) return;
                click(screen, "Scan", .5);
                stage++;
            }
            case 3 -> {
                if (menu == null || !menu.captured() || menu.busy() || !mc.level.getBlockState(NativeTurntablePlayerFixture.SOURCE).isAir()) return;
                if (NativeTurntablePlayerFixture.capturedUse()) {
                    click(screen, "Done", .5);
                    stage = 20;
                    return;
                }
                if (mc.player.position().distanceToSqr(NativeTurntablePlayerFixture.feet(NativeTurntablePlayerFixture.SOURCE)) > .02
                        || Math.abs(mc.player.getYRot() - 20) > 1) return;
                if (menu.containerId != window) throw new AssertionError("Native Turntable window dropped its physical identity");
                checkCapturedRender(mc);
                click(screen, "Angle:", .333);
                click(screen, "Turn", .5);
                stage++;
            }
            case 4 -> {
                if (menu == null || menu.moving() || !menu.status().equals("Turntable stopped at 90 degrees")) return;
                var owner = (NativeTurntableEntity) mc.level.getBlockEntity(root);
                if (owner.visualAngle() != 90) throw new AssertionError("Client has the wrong authoritative angle");
                owner.readAngle(owner.key(), Long.MIN_VALUE, 20);
                if (owner.visualAngle() != 90) throw new AssertionError("Older pose packet replaced the current angle");
                if (mc.player.position().distanceToSqr(NativeTurntablePlayerFixture.feet(NativeTurntablePlayerFixture.TARGET)) > .025
                        || Math.abs(mc.player.getYRot() - 110) > 2 || !mc.player.onGround()) return;
                checkCapturedRender(mc);
                System.out.println("[vandorlabs][turntable-player] client rider position, feet and heading PASS");
                click(screen, "Done", .5);
                stage = 9;
            }
            case 9 -> {
                if (mc.screen != null || mc.player.position().distanceToSqr(NativeTurntablePlayerFixture.ACTOR) > .02) return;
                use(mc);
                stage = 10;
            }
            case 10 -> {
                if (menu == null || menu.busy() || !menu.captured()) return;
                click(screen, "Restore", .5);
                stage = 5;
            }
            case 5 -> {
                if (menu == null || menu.captured() || menu.busy()
                        || !(mc.level.getBlockEntity(NativeTurntablePlayerFixture.ROTATED_CUBE)
                                instanceof com.vandorlabs.neoforge.ProgrammableBlockEntity cube) || cube.settings().mainTexture != 9
                        || !(mc.level.getBlockEntity(NativeTurntablePlayerFixture.TARGET) instanceof SignBlockEntity sign)) return;
                if (NativeTurntablePlayerFixture.capturedUse()) {
                    if (!NativeTurntablePlayerFixture.edited(sign)) return;
                    System.out.println("[vandorlabs][turntable-player] client PASS right-clicked occluded and rotating Barrel and edited parked Sign");
                    stage = 25;
                    mc.stop();
                    return;
                }
                if (!sign.getFrontText().getMessage(0, false).getString().equals("Turntable player sign")) return;
                if (NativeTurntablePlayerFixture.optional()) {
                    if (mc.level.getBlockState(NativeTurntablePlayerFixture.CUBE)
                            != NativeOptionalTransferSamples.playerHatch().clockwise()) return;
                    if (NativeOptionalTransferSamples.yuushya())
                        System.out.println("[vandorlabs][turntable-player] Yuushya artwork PASS native rotated television facing and form");
                    else System.out.println("[vandorlabs][turntable-player] optional hatch PASS native rotated open state");
                }
                click(screen, "Done", .5);
                mc.player.getInventory().selected = 1;
                mc.player.connection.send(new ServerboundSetCarriedItemPacket(1));
                stage++;
            }
            case 6 -> {
                if (mc.screen != null || !mc.player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())) return;
                use(mc);
                stage++;
            }
            case 7 -> {
                if (menu == null || menu.containerId == window || menu.height() != 2) return;
                click(screen, "Redstone", .5);
                click(screen, "Scan: Manual", .5, 1);
                click(screen, "Scan: Redstone OFF", .5, 1);
                var fields = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
                if (fields.size() != 4) throw new AssertionError("Expected four Turntable channel banks");
                fields.get(0).setValue("5291");
                fields.get(1).setValue("5292, 5293");
                fields.get(2).setValue("5294");
                fields.get(3).setValue("5295");
                click(screen, "Save Redstone", .5);
                stage++;
            }
            case 8 -> {
                if (menu == null || menu.busy() || menu.captured() || !menu.status().equals("Restored at the selected heading")
                        || menu.signalSettings().clockwise || menu.signalSettings().restoreChannels.first() != 5295
                        || !(mc.level.getBlockEntity(NativeTurntablePlayerFixture.TARGET) instanceof SignBlockEntity sign)
                        || !sign.getFrontText().getMessage(0, false).getString().equals("Turntable player sign")) return;
                if (screen.children().stream().noneMatch(control -> control instanceof AbstractWidget widget
                        && widget.getMessage().getString().equals("Counterclockwise"))) return;
                System.out.println("[vandorlabs][turntable-player] client PASS ordinary/height/Scan/Turn/Restore/Configurator/Redstone");
                stage++;
                mc.stop();
            }
            case 20 -> {
                if (mc.screen != null || mc.player.position().distanceToSqr(NativeTurntablePlayerFixture.USE_FEET) > .025
                        || mc.level.getBlockState(NativeTurntablePlayerFixture.OCCLUDER).isAir()) return;
                var owner = (NativeTurntableEntity) mc.level.getBlockEntity(root);
                var barrel = NativeTurntablePlayerFixture.SOURCE.above();
                aim(mc, barrel.getCenter());
                if (useCaptured(mc)) throw new AssertionError("Captured use intercepted a solid terrain hit");
                mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot(
                        mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround()));
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NativeTurntableInteraction.Use(root,
                        owner.interactionId(), barrel, owner.visualAngle()));
                stage++;
            }
            case 21 -> {
                var owner = (NativeTurntableEntity) mc.level.getBlockEntity(root);
                if (mc.screen != null || !owner.moving() || owner.visualAngle() < 10) return;
                aim(mc, owner.targets().rotate(NativeTurntablePlayerFixture.SOURCE.above().getCenter(), owner.visualAngle()));
                if (useCaptured(mc)) stage++;
            }
            case 22 -> {
                if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen chest)
                        || !chest.getMenu().getSlot(12).getItem().is(net.minecraft.world.item.Items.IRON_INGOT)) return;
                var menuId = chest.getMenu().containerId;
                mc.gameMode.handleInventoryMouseClick(menuId, 12, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                mc.gameMode.handleInventoryMouseClick(menuId, 56, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                mc.player.closeContainer();
                stage++;
            }
            case 23 -> {
                var owner = (NativeTurntableEntity) mc.level.getBlockEntity(root);
                if (mc.screen != null || owner.moving() || owner.visualAngle() != 90) return;
                aim(mc, owner.targets().rotate(NativeTurntablePlayerFixture.SOURCE.getCenter(), owner.visualAngle()));
                if (useCaptured(mc)) stage++;
            }
            case 24 -> {
                if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.SignEditScreen editor)) return;
                editor.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN, 0, 0);
                for (char value : NativeTurntablePlayerFixture.SIGN_EDIT.toCharArray()) editor.charTyped(value, 0);
                editor.onClose();
                stage = 9;
            }
            default -> {}
        }
    }

    private static void checkCapturedRender(Minecraft mc) {
        var root = (NativeTurntableEntity) mc.level.getBlockEntity(NativeTurntablePlayerFixture.ROOT);
        var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(root);
        if (!(renderer instanceof NativeTurntableRenderer turntable)
                || !turntable.getRenderBoundingBox(root).contains(NativeTurntablePlayerFixture.SOURCE.getCenter())) {
            throw new AssertionError("Captured body is missing from renderer bounds");
        }
        int[] vertices = {0};
        boolean[] cube = {false};
        boolean[] foreign = {false};
        String optionalNamespace = NativeTurntablePlayerFixture.optional()
                ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(
                        NativeOptionalTransferSamples.playerHatch().original().getBlock()).getNamespace() : "";
        VertexConsumer sink = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("putBulkData") && args != null && args.length > 1 && args[1] instanceof BakedQuad quad) {
                        var sprite = quad.getSprite().contents().name();
                        if (sprite.toString().equals("vandorlabs:housing/industrial_block")) cube[0] = true;
                        if (NativeTurntablePlayerFixture.optional() && sprite.getNamespace().equals(optionalNamespace)) foreign[0] = true;
                    }
                    if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
                    if (method.getName().equals("addVertex")) vertices[0]++;
                    return method.getReturnType() == VertexConsumer.class ? proxy : null;
                });
        turntable.render(root, 0, new PoseStack(), layer -> sink, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        if (vertices[0] < 24 || !cube[0]) {
            throw new AssertionError("Expected captured Sign geometry and configured block artwork: " + vertices[0] + "/" + cube[0]);
        }
        if (NativeTurntablePlayerFixture.optional() && !foreign[0]) {
            throw new AssertionError("Expected captured artwork from " + optionalNamespace);
        }
        if (NativeTurntablePlayerFixture.vanillaGlass()) {
            com.vandorlabs.neoforge.transfer.client.NativeVanillaGlassMaterialProof.verify(buffers ->
                    turntable.render(root, 0, new PoseStack(), buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY));
            System.out.println("[vandorlabs][turntable-player] captured vanilla glass materials PASS");
        }
        System.out.println("[vandorlabs][turntable-player] captured geometry PASS vertices=" + vertices[0]);
    }

    private static void use(Minecraft mc) {
        var root = NativeTurntablePlayerFixture.ROOT;
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(root).add(0, 0, -.5), Direction.NORTH, root, false));
    }

    private static void aim(Minecraft mc, Vec3 point) {
        var offset = point.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-offset.x, offset.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance())));
        mc.gameRenderer.pick(1);
    }

    private static boolean useCaptured(Minecraft mc) {
        var interaction = new net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered(
                1, mc.options.keyUse, InteractionHand.MAIN_HAND);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(interaction);
        return interaction.isCanceled();
    }

    public static void click(NativeTurntableScreen screen, String label, double horizontal) {
        click(screen, label, horizontal, 0);
    }

    private static void click(NativeTurntableScreen screen, String label, double horizontal, int button) {
        var control = screen.children().stream().filter(entry -> entry instanceof AbstractWidget widget
                && (widget.getMessage().getString().equals(label) || label.endsWith(":")
                && widget.getMessage().getString().startsWith(label))).map(AbstractWidget.class::cast)
                .findFirst().orElseThrow();
        double x = control.getX() + horizontal * control.getWidth();
        double y = control.getY() + 10;
        if (!screen.mouseClicked(x, y, button)) throw new AssertionError("Turntable widget click refused: " + label);
        screen.mouseReleased(x, y, button);
    }
}
