package com.vandorlabs.neoforge.programmer;

import com.vandorlabs.neoforge.NativeProgrammerBlockRenderer;
import com.vandorlabs.neoforge.client.NativeProgrammerScreen;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.vehicle.VehiclePreviewShape;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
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
public final class ProgrammerVehiclePreviewChecks {
    private static final String MARKER = "[vandorlabs][programmer-vehicle-preview-player]";
    private static final String NAME = "Survey Skiff";
    private static final String PRIVATE = "PRIVATE_CHIP_CONSTRUCTION";
    private static final BlockPos ROOT = new BlockPos(0, 96, -1);
    private static final Vec3 ACTOR = new Vec3(.5, 96, -3.1);
    private static final Vec3 CASING = new Vec3(.4, 96.55, -1);
    private static NativeProgrammerEntity station;
    private static ServerPlayer actor;
    private static boolean copied,finished;
    private static ItemStack expectedWritten;

    private static boolean enabled() { return Boolean.getBoolean("vandorlabs.programmerVehiclePreviewCheck"); }

    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor = player;
        var level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.getServer());
        level.setDayTime(6000);
        for (var pos : BlockPos.betweenClosed(ROOT.offset(-3, -1, -4), ROOT.offset(4, 3, 3))) {
            level.setBlockAndUpdate(pos, (pos.getY() < ROOT.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.connection.teleport(ACTOR.x, ACTOR.y, ACTOR.z, 0, 0);
        var item = new ItemStack(NativeProgrammerRegistrations.ITEM.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        var support = ROOT.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, .5, 0), Direction.UP, support, false);
        need(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "real Programmer placement");
        station = (NativeProgrammerEntity)level.getBlockEntity(ROOT);
        need(station != null && station.getBlockState().getValue(NativeProgrammerBlock.FACING) == Direction.NORTH,
                "normal north-facing Programmer owner");
        var written = NativeCredentialItems.dataChip(6);
        NativeChipJournal.writeBlankVehicle(written);
        var data = written.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        data.putString("VehicleName", NAME);
        int[] shape = new int[VehiclePreviewShape.WORDS];
        for (int x = 0; x < 5; x++) for (int z = 0; z < 3; z++) {
            if (z == 1 || x == 2 || x == 3) VehiclePreviewShape.addCell(shape, x, 0, z, 5, 3, 3);
        }
        VehiclePreviewShape.addCell(shape, 2, 1, 1, 5, 3, 3);
        VehiclePreviewShape.addCell(shape, 2, 2, 1, 5, 3, 3);
        VehiclePreviewShape.addCell(shape, 4, 1, 1, 5, 3, 3);
        data.putIntArray("VehicleShape", shape);
        data.putByteArray("VehicleDesign", new byte[]{27, 91});
        data.putString("FixturePrivate", PRIVATE);
        written.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        station.setItem(1, written);
        expectedWritten = written.copy();
        player.getInventory().setItem(3, NativeCredentialItems.dataChip(0));
        var empty = NativeCredentialItems.dataChip(3);
        NativeChipJournal.writeBlankVehicle(empty);
        station.setItem(2, empty);
        need(NAME.equals(station.vehiclePreviewName()) && station.vehiclePreview() != null, "Input silhouette takes priority");
        var publicTag = station.getUpdateTag(level.registryAccess());
        need(publicTag.getIntArray("VehicleShape").length == VehiclePreviewShape.WORDS
                && publicTag.getInt("VehicleCompany") == 6 && !publicTag.toString().contains(PRIVATE) && !publicTag.contains("VehicleDesign"), "bounded public projection");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
    }

    @SubscribeEvent public static void server(ServerTickEvent.Post event) {
        if (!enabled() || station == null || actor == null || finished || expectedWritten == null) return;
        if (ItemStack.matches(station.getItem(1), expectedWritten) && ItemStack.matches(station.getItem(2), expectedWritten))
            copied = true;
        if (!copied || actor.containerMenu != actor.inventoryMenu || !station.getItem(1).isEmpty()) return;
        need(station.getItem(0).isEmpty() && "".equals(station.vehiclePreviewName()) && station.vehiclePreview() == null
                && NativeChipJournal.vehicle(station.getItem(2)) && NativeCredentialItems.company(station.getItem(2)) == 0,
                "Survival Program without Master owns one blank Vehicle Chip in Output");
        need(actor.getInventory().items.stream().filter(chip -> ItemStack.isSameItemSameComponents(chip, expectedWritten))
                .mapToInt(ItemStack::getCount).sum() == 2, "Copy and normal quick-move preserve exactly two complete written chips");
        finished = true;
        System.out.println(MARKER + " server PASS exact Copy, Survival Program without Master, bounded preview and blank Output");
    }

    private static void need(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException("Programmer vehicle preview: " + detail);
    }

    @EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
    public static final class Client {
        private static int stage, frames, ticks;
        private static String nextScreenshot;
        private static boolean captured;
        private static int[] firstFrame;
        private static int guiX, guiY;

        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            if (!enabled()) return;
            var mc = Minecraft.getInstance();
            if (mc.screen instanceof AccessibilityOnboardingScreen onboarding) { onboarding.onClose(); return; }
            if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getOverlay() != null) return;
            need(++ticks < 900, "timeout stage=" + stage + " mode=" + mc.gameMode.getPlayerMode() + " selected="
                    + mc.player.getInventory().selected + " hand=" + mc.player.getMainHandItem() + " screen=" + mc.screen);
            frames++;
            if (!(mc.level.getBlockEntity(ROOT) instanceof NativeProgrammerEntity owner)) return;
            switch (stage) {
                case 0 -> {
                    if (mc.screen != null) { frames = 0; return; }
                    if (frames < 20 || mc.gameMode.getPlayerMode() != GameType.SURVIVAL || !mc.player.getMainHandItem().isEmpty()
                            || mc.player.getInventory().selected != 0 || mc.player.position().distanceToSqr(ACTOR) > .01
                            || !NAME.equals(owner.vehiclePreviewName()) || owner.vehiclePreview() == null) return;
                    need(mc.getBlockEntityRenderDispatcher().getRenderer(owner) instanceof NativeProgrammerBlockRenderer
                            && owner.getItem(1).isEmpty() && owner.vehiclePreviewCompany() == 6, "actual BER with redacted public copy");
                    mc.options.hideGui = true;
                    var plane = ((NativeProgrammerBlock)owner.getBlockState().getBlock()).journalPlane();
                    var center = plane.point(160, 78);
                    aim(mc, Vec3.atLowerCornerOf(ROOT).add(center.x, center.y, center.z));
                    capture("vehicle-chip-world-a.png");
                    advance();
                }
                case 1 -> {
                    if (!captured || frames < 30) return;
                    capture("vehicle-chip-world-b.png");
                    advance();
                }
                case 2 -> {
                    if (!captured) return;
                    mc.options.hideGui = false;
                    aim(mc, CASING);
                    advance();
                }
                case 3 -> {
                    if (frames < 6) return;
                    mc.gameRenderer.pick(1);
                    need(mc.hitResult instanceof BlockHitResult hit
                            && ((NativeProgrammerBlock)owner.getBlockState().getBlock()).installed(mc.level, hit.getBlockPos()) == owner,
                            "authored chassis pick");
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult)mc.hitResult);
                    advance();
                }
                case 4 -> {
                    if (!(mc.screen instanceof NativeProgrammerScreen screen)) return;
                    var input = screen.getMenu().contents().getItem(1);
                    if (!NAME.equals(NativeChipJournal.vehicleName(input)) || !screen.button(6).visible) {
                        need(frames < 75, "preview menu synchronization input=" + input + " name=" + NativeChipJournal.vehicleName(input)
                                + " draftVehicle=" + screen.editingDraft().vehicle()
                                + " tileVehicle=" + screen.getMenu().tile.draft().vehicle() + " tab=" + screen.button(6).visible
                                + " screen=" + screen + " menuId=" + screen.getMenu().containerId);
                        return;
                    }
                    need(screen.button(6).getMessage().getString().equals("Vehicle"), "normal Vehicle tab");
                    if (screen.vehiclePage()) click(screen, 5);
                    click(screen, 6);
                    need(screen.vehiclePage() && !screen.button(1).visible && !screen.button(2).visible
                            && !screen.getMenu().slots.get(3).isActive(), "dedicated read-only preview panel");
                    guiX = screen.button(5).getX() - 15 + 126;
                    guiY = screen.button(5).getY() - 80 + 143 + (screen.paperBottom() - 164) / 2;
                    capture("vehicle-chip-dialog.png");
                    advance();
                }
                case 5 -> {
                    if (!captured || !(mc.screen instanceof NativeProgrammerScreen screen)) return;
                    click(screen, 8);
                    advance();
                }
                case 6 -> {
                    if (!(mc.screen instanceof NativeProgrammerScreen screen)) return;
                    var input = screen.getMenu().contents().getItem(1);
                    var output = screen.getMenu().contents().getItem(2);
                    if (!ItemStack.matches(input, output)) return;
                    need(NAME.equals(NativeChipJournal.vehicleName(input))
                            && PRIVATE.equals(output.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                                    .copyTag().getString("FixturePrivate")), "mouse Copy preserves the committed source and private design");
                    click(screen, 5);
                    quickMove(mc, screen, 2);
                    advance();
                }
                case 7 -> {
                    if (!(mc.screen instanceof NativeProgrammerScreen screen) || !screen.getMenu().contents().getItem(2).isEmpty()) return;
                    quickMove(mc, screen, 1);
                    advance();
                }
                case 8 -> {
                    if (!(mc.screen instanceof NativeProgrammerScreen screen) || !screen.getMenu().contents().getItem(1).isEmpty()) return;
                    quickMove(mc, screen, 33);
                    advance();
                }
                case 9 -> {
                    if (!(mc.screen instanceof NativeProgrammerScreen screen)) return;
                    var own = screen.getMenu().contents();
                    if (own.getItem(1).isEmpty() || screen.editingDraft().vehicle()) return;
                    need(own.getItem(0).isEmpty() && own.getItem(2).isEmpty() && !NativeChipJournal.vehicle(own.getItem(1)),
                            "ordinary Data Chip with Master and Output empty");
                    click(screen, 0, 1);
                    need(screen.editingDraft().vehicle() && screen.button(6).getMessage().getString().equals("Vehicle"),
                            "right-click Type reaches Vehicle from Master");
                    click(screen, 4);
                    advance();
                }
                case 10 -> {
                    if (!(mc.screen instanceof NativeProgrammerScreen screen)) return;
                    var own = screen.getMenu().contents();
                    if (!own.getItem(1).isEmpty() || !"".equals(NativeChipJournal.vehicleName(own.getItem(2)))) return;
                    need(NativeChipJournal.vehiclePreview(own.getItem(2)) == null, "real Program produces a blank without a shape");
                    click(screen, 7);
                    advance();
                }
                case 11 -> {
                    if (mc.screen != null || !"".equals(owner.vehiclePreviewName()) || owner.vehiclePreview() != null) return;
                    mc.options.hideGui = true;
                    var center = ((NativeProgrammerBlock)owner.getBlockState().getBlock()).journalPlane().point(160, 78);
                    aim(mc, Vec3.atLowerCornerOf(ROOT).add(center.x, center.y, center.z));
                    capture("vehicle-chip-world-blank.png");
                    advance();
                }
                case 12 -> {
                    if (!captured || frames < 10) return;
                    mc.options.hideGui = false;
                    System.out.println(MARKER + " client PASS rotating physical silhouette, Vehicle menu pixels and real Copy and Program");
                    mc.stop();
                    advance();
                }
                default -> {}
            }
        }

        private static void click(NativeProgrammerScreen screen, int id) { click(screen, id, 0); }

        private static void click(NativeProgrammerScreen screen, int id, int buttonId) {
            var button = screen.button(id);
            need(button.visible && button.active && screen.mouseClicked(button.getX() + 5, button.getY() + 5, buttonId),
                    "widget " + id);
        }

        private static void quickMove(Minecraft mc, NativeProgrammerScreen screen, int slot) {
            mc.gameMode.handleInventoryMouseClick(screen.getMenu().containerId, slot, 0, ClickType.QUICK_MOVE, mc.player);
        }

        private static void advance() { stage++; frames = 0; }

        private static void capture(String name) { nextScreenshot = name; captured = false; }

        private static void aim(Minecraft mc, Vec3 target) {
            var p = mc.player;
            Vec3 offset = target.subtract(p.getEyePosition());
            float yaw = (float)-Math.toDegrees(Math.atan2(offset.x, offset.z));
            float pitch = (float)-Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance()));
            p.setYRot(yaw);
            p.setYHeadRot(yaw);
            p.setXRot(pitch);
            p.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, p.onGround()));
        }

        @SubscribeEvent public static void frame(RenderFrameEvent.Post event) throws IOException {
            if (!enabled() || nextScreenshot == null || frames < 8) return;
            var mc = Minecraft.getInstance();
            if (mc.getOverlay() != null) return;
            String filename = nextScreenshot;
            if (filename.equals("vehicle-chip-dialog.png") ? !(mc.screen instanceof NativeProgrammerScreen) : mc.screen != null) return;
            nextScreenshot = null;
            try (var pixels = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                pixels.writeToFile(mc.gameDirectory.toPath().resolve(filename));
                int centerX = pixels.getWidth() / 2, centerY = pixels.getHeight() / 2;
                if (filename.equals("vehicle-chip-dialog.png")) {
                    centerX = (int)(guiX * mc.getWindow().getGuiScale());
                    centerY = (int)(guiY * mc.getWindow().getGuiScale());
                }
                int[] region = new int[64 * 40];
                int lit = 0;
                for (int y = 0; y < 40; y++) for (int x = 0; x < 64; x++) {
                    int color = pixels.getPixelRGBA(centerX + x - 32, centerY + y - 20);
                    region[y * 64 + x] = color;
                    if ((color & 255) > 115 && (color >>> 8 & 255) > 115 && (color >>> 16 & 255) > 115) lit++;
                }
                if (filename.equals("vehicle-chip-world-a.png")) {
                    need(lit > 25, "physical screen contains bright shaded geometry, pixels=" + lit);
                    firstFrame = region;
                } else if (filename.equals("vehicle-chip-world-b.png")) {
                    int changed = 0;
                    for (int i = 0; i < region.length; i++) if (region[i] != firstFrame[i]) changed++;
                    need(lit > 25 && changed > 20, "shaded geometry actually rotates, changed=" + changed + " bright=" + lit);
                } else if (filename.equals("vehicle-chip-dialog.png")) {
                    need(lit > 25, "GUI contains bright shaded geometry, pixels=" + lit);
                } else {
                    need(lit < 20, "blank machine face has no hull, pixels=" + lit);
                }
            }
            captured = true;
        }
    }
}
