package com.vandorlabs.neoforge.gear;

import com.vandorlabs.neoforge.door.LargeDoorWorldClientFixture;
import com.vandorlabs.neoforge.door.NativeLargeDoorBlock;
import com.vandorlabs.neoforge.door.NativeLargeDoorLifecycle;
import com.vandorlabs.neoforge.surface.NativeSurfaceBindings;
import com.vandorlabs.neoforge.surface.NativeSurfaceBlock;
import com.vandorlabs.neoforge.surface.NativeSurfaceEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeSeatedDoorArmFixture {
    public static final BlockPos ROOT = new BlockPos(8, 68, 8);
    public static final BlockPos HATCH = ROOT.above(3);
    public static final BlockPos TOP = ROOT.above(5);
    public static final BlockPos BOTTOM = ROOT.above();
    public static final String DONE = "Seated Door and Arm fixture complete";
    private static final BlockPos WALL = HATCH.west(2);
    private static ServerPlayer player;
    private static int step, ticks;
    private static boolean finished;

    public static String phase() { return System.getProperty("vandorlabs.seatedDoorArm", ""); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (phase().isEmpty() || !(event.getEntity() instanceof ServerPlayer server)) return;
        player = server;
        var world = player.serverLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.teleportTo(ROOT.getX() + 2.6, ROOT.getY(), ROOT.getZ() - 1.9);
        if (phase().equals("prepare")) {
            for (var pos : BlockPos.betweenClosed(ROOT.offset(-4, -1, -4), ROOT.offset(4, 7, 4))) {
                world.setBlockAndUpdate(pos, pos.getY() == ROOT.getY() - 1
                        ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            var items = new ItemStack(NativeGearBindings.ITEMS.get(NativeGearDefinition.EXTENDER.id), 5);
            player.setItemInHand(InteractionHand.MAIN_HAND, items);
            for (int n = 0; n < 5; n++) require(place(ROOT.above(n - 1), Direction.UP), "native Extender section " + n);
            require(items.isEmpty(), "consumed five Extender sections");
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                var pos = TOP.offset(x, 0, z);
                world.setBlockAndUpdate(pos, NativeSurfaceBindings.BLOCK.defaultBlockState().setValue(NativeSurfaceBlock.FACING, Direction.UP));
                ((NativeSurfaceEntity) world.getBlockEntity(pos)).getPersistentData().putInt("SeatedSurfaceReceipt", signature(x, z));
            }
            for (int z = -1; z <= 1; z++) world.setBlockAndUpdate(WALL.south(z), Blocks.STONE.defaultBlockState());
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
    }

    private static boolean place(BlockPos at, Direction face) {
        var hit = new BlockHitResult(Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, at, false);
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private static boolean seatDoor(boolean expect) {
        var item = new ItemStack(LargeDoorWorldClientFixture.item());
        var settings = new CompoundTag();
        settings.putInt("SpaceDoorSchema", 2);
        settings.putInt("SpaceDesign", 23);
        settings.putInt("SpaceDetail", 1);
        settings.putBoolean("SpaceFramed", false);
        settings.putBoolean("SpaceDoorPanel", false);
        settings.putBoolean("SpaceDoorSliding", true);
        settings.putInt("SpaceSlideDirection", 2);
        var data = new CompoundTag();
        data.put("SpaceDoorSettings", settings);
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        boolean placed = place(WALL, Direction.EAST);
        require(placed == expect && item.isEmpty() == expect, "hatch placement and item consumption");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return placed;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (player == null || finished) return;
        var world = player.serverLevel();
        var arm = NativeGearFormation.at(world, ROOT);
        require(++ticks < 900, "bounded fixture, arm=" + (arm == null ? null : arm.progress() + " " + arm.error()));
        if (arm == null || !arm.controller() || !arm.formationReady()) return;
        require(arm.assembly().columnHeight() == 5 && !arm.blocked(), "full Extender column: " + arm.error());
        if (phase().equals("prepare")) {
            if (step == 0) {
                require(surface(TOP) && !seatDoor(false), "extended strut prevents seating");
                var hidden = NativeGearFormation.at(world, HATCH);
                hidden.getPersistentData().putString("SeatedSectionReceipt", "original column link");
                hidden.setChanged();
                arm.getPersistentData().putUUID("ExpectedSeatedSection", hidden.identity());
                clickArm();
                step = 1;
            } else if (settled(arm, 0)) {
                require(surface(BOTTOM) && arm.payload().size() == 9, "entire Surface retracts below the hatch");
                require(seatDoor(true), "ordinary seated door placement");
                var hatch = NativeLargeDoorLifecycle.root(world, HATCH);
                require(hatch != null && hatch.isHorizontal() && NativeLargeDoorLifecycle.complete(world, hatch),
                        "nine hatch cells installed across the retracted strut");
                require(!arm.members().contains(HATCH) && arm.completeMembers(), "root records a doorway instead of a physical strut");
                done("survival replacement and retracted native 3x3 Surface");
            }
            return;
        }
        var hatch = NativeLargeDoorLifecycle.root(world, HATCH);
        require(hatch != null && hatch.isHorizontal() && NativeLargeDoorLifecycle.complete(world, hatch), "saved hatch loaded");
        if (step == 0) {
            require(settled(arm, 0) && surface(BOTTOM) && arm.completeMembers(), "cold retracted arm keeps all owned cells");
            require(!NativeGearTargets.clearPath(arm, 0, 1), "closed native hatch still obstructs the Arm");
            require(NativeLargeDoorLifecycle.toggle(world, HATCH, player), "open the seated hatch");
            clickArm();
            step = 1;
        } else if (step == 1 && settled(arm, 1)) {
            require(surface(TOP) && !surface(BOTTOM), "nine exact Surface tiles and artwork reach the other side");
            require(!NativeLargeDoorLifecycle.toggle(world, HATCH, player), "deployed strut holds the hatch open");
            clickArm();
            step = 2;
        } else if (step == 2 && settled(arm, 0)) {
            require(surface(BOTTOM) && !surface(TOP), "same nine Surface tiles return before removal");
            require(NativeLargeDoorLifecycle.toggle(world, HATCH, player), "clear, retracted arm permits closing");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            require(player.gameMode.destroyBlock(HATCH), "ordinary player break on the seated hatch cell");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var restored = NativeGearFormation.at(world, HATCH);
            var expected = arm.getPersistentData().getUUID("ExpectedSeatedSection");
            require(restored != null && restored.identity().equals(expected) && restored.controllerEntity() == arm
                    && restored.getPersistentData().getString("SeatedSectionReceipt").equals("original column link")
                    && arm.members().contains(HATCH) && arm.completeMembers(), "exact original strut restored after breaking the hatch");
            require(NativeLargeDoorLifecycle.root(world, HATCH) == null, "door group disassembled");
            done("cold seated strut/closed leaf collision/nine Surface owners both ways/normal exact strut restoration");
        }
    }

    private static void done(String evidence) {
        finished = true;
        System.out.println("[vandorlabs][seated-door-arm-player] server PASS " + evidence);
        player.displayClientMessage(Component.literal(DONE), true);
    }

    private static void clickArm() {
        var hit = new BlockHitResult(Vec3.atCenterOf(ROOT), Direction.NORTH, ROOT, false);
        require(player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit)
                .consumesAction(), "ordinary Extender toggle");
    }

    private static boolean settled(NativeGearEntity arm, double progress) {
        return arm.progress() == progress && !NativeGearJournal.busy(arm) && arm.payload() != null && arm.payload().materialized();
    }

    private static int signature(int x, int z) { return (x + 1) * 3 + z + 2; }

    private static boolean surface(BlockPos centre) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var pos = centre.offset(x, 0, z);
            if (!(player.level().getBlockEntity(pos) instanceof NativeSurfaceEntity tile) || tile.inert()
                    || tile.getPersistentData().getInt("SeatedSurfaceReceipt") != signature(x, z)) return false;
        }
        return true;
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Seated Door and Arm " + phase() + " step=" + step + " tick=" + ticks + " " + message);
    }

    private NativeSeatedDoorArmFixture() {}
}
