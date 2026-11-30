package com.vandorlabs.neoforge.gear;

import com.vandorlabs.neoforge.door.LargeDoorWorldClientFixture;
import com.vandorlabs.neoforge.door.NativeLargeDoorBlock;
import com.vandorlabs.neoforge.door.NativeLargeDoorEntity;
import com.vandorlabs.neoforge.door.NativeLargeDoorLifecycle;
import com.vandorlabs.render.LargeDoorJoin;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeVerticalDoorArmFixture {
    public static final BlockPos DOOR = new BlockPos(9, 67, 8);
    public static final BlockPos ROOT = DOOR.south(2).above().west(2);
    public static final BlockPos CROSSING = ROOT.east(2);
    public static final BlockPos END = ROOT.east(5);
    public static final String DONE = "Vertical Door and Arm fixture complete";
    private static ServerPlayer player;
    private static NativeLargeDoorEntity firstDoor, secondDoor;
    private static int stage, ticks;
    private static boolean crossed, completed;

    public static boolean enabled() { return Boolean.getBoolean("vandorlabs.verticalDoorArmChecks"); }
    public static boolean wide() { return Boolean.getBoolean("vandorlabs.verticalDoorArmWideSurface"); }

    public static java.util.List<BlockPos> payloadCells(BlockPos tip) {
        if (!wide()) return java.util.List.of(tip, tip.south());
        var cells = new java.util.ArrayList<BlockPos>();
        for (int y = -1; y <= 1; y++) for (int z = 0; z < 3; z++) cells.add(tip.offset(0, y, z));
        return cells;
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer actor)) return;
        player = actor;
        var world = actor.serverLevel();
        actor.setGameMode(GameType.SURVIVAL);
        actor.getInventory().clearContent();
        actor.teleportTo(ROOT.getX() - 2, DOOR.getY(), ROOT.getZ() - 3);
        actor.setYRot(Direction.EAST.toYRot());
        actor.setXRot(0);
        for (var at : BlockPos.betweenClosed(DOOR.offset(-6, -1, -4), DOOR.offset(6, 6, 7))) {
            world.setBlockAndUpdate(at, at.getY() == DOOR.getY() - 1
                    ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        var door = new ItemStack(LargeDoorWorldClientFixture.item(), 2);
        var settings = new CompoundTag();
        settings.putInt("SpaceDoorSchema", 2);
        settings.putInt("SpaceDesign", 23);
        settings.putInt("SpaceDetail", 1);
        settings.putBoolean("SpaceFramed", false);
        settings.putBoolean("SpaceDoorPanel", false);
        settings.putBoolean("SpaceDoorSliding", true);
        settings.putInt("SpaceSlideDirection", 2);
        settings.putBoolean(LargeDoorJoin.TAG, true);
        var data = new CompoundTag();
        data.put("SpaceDoorSettings", settings);
        door.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        actor.setItemInHand(InteractionHand.MAIN_HAND, door);
        place(DOOR.south().below(), Direction.UP);
        place(DOOR.south(4).below(), Direction.UP);
        require(door.isEmpty(), "ordinary placement consumes both modules");
        firstDoor = NativeLargeDoorLifecycle.root(world, DOOR);
        secondDoor = NativeLargeDoorLifecycle.root(world, DOOR.south(3));
        require(firstDoor != null && secondDoor != null && firstDoor.joinEnabled() && secondDoor.joinEnabled()
                && !firstDoor.isHorizontal() && !secondDoor.isHorizontal(), "two joined vertical modules");
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        require(NativeLargeDoorLifecycle.toggle(world, DOOR, actor) && open(firstDoor) && open(secondDoor),
                "one toggle opens the joined aperture");
        var arm = new ItemStack(NativeGearBindings.ITEMS.get(NativeGearDefinition.EXTENDER.id), 8);
        var arms = NativeGearSettings.defaults().choices();
        arms.putBoolean("JoinArms", true);
        arms.putInt("JoinRange", 3);
        var item = new CompoundTag();
        item.put(NativeGearItem.SETTINGS, arms);
        arm.set(DataComponents.CUSTOM_DATA, CustomData.of(item));
        actor.setItemInHand(InteractionHand.MAIN_HAND, arm);
        for (int column = 0; column < 2; column++) {
            var line = ROOT.south(column);
            world.setBlockAndUpdate(line.west(), Blocks.STONE.defaultBlockState());
            for (int step : new int[]{0, 1, 3, 4}) place(line.east(step - 1), Direction.EAST);
        }
        for (var cell : payloadCells(END)) {
            world.setBlockAndUpdate(cell, wide() ? NativeSurfaceBindings.BLOCK.defaultBlockState()
                    .setValue(NativeSurfaceBlock.FACING, Direction.EAST) : Blocks.DIAMOND_BLOCK.defaultBlockState());
            if (wide()) {
                var surface = (NativeSurfaceEntity) world.getBlockEntity(cell);
                surface.getPersistentData().putInt("ClearanceSurfaceRow", cell.getY() - END.getY() + 1);
            }
        }
        require(arm.isEmpty(), "ordinary placement consumes the eight arm sections");
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        actor.inventoryMenu.broadcastChanges();
    }

    private static void place(BlockPos support, Direction face) {
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)),
                face, support, false);
        require(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "ordinary item placement at " + support.relative(face).toShortString());
    }

    private static boolean open(NativeLargeDoorEntity door) { return door.getBlockState().getValue(NativeLargeDoorBlock.OPEN); }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (player == null || completed) return;
        var world = player.serverLevel();
        var arm = NativeGearFormation.at(world, ROOT);
        require(++ticks < 720, "motion or formation timeout, arm=" + (arm == null ? null : arm.progress() + " " + arm.error()));
        require(NativeLargeDoorLifecycle.root(world, CROSSING) == firstDoor
                && NativeLargeDoorLifecycle.root(world, CROSSING.south()) == secondDoor && open(firstDoor) && open(secondDoor),
                "both doorway cells and their reservation stay installed and open");
        if (stage == 0) {
            if (arm == null || !arm.controller() || arm.columns().size() != 2 || arm.assembly().columnHeight() != 5) return;
            require(arm.members().size() == 8 && !arm.members().contains(CROSSING) && !arm.members().contains(CROSSING.south()),
                    "doorway contributes to span without becoming an arm-owned block");
            var raw = arm.saveWithFullMetadata(world.registryAccess());
            var staged = (NativeGearEntity) arm.getType().create(ROOT, arm.getBlockState());
            staged.loadWithComponents(raw, world.registryAccess());
            require(!staged.inert() && staged.members().equals(arm.members())
                    && raw.getLongArray("GearDoorPassages").length == 2, "exact native gap topology round-trips");
            require(!NativeLargeDoorLifecycle.toggle(world, CROSSING, player) && open(firstDoor) && open(secondDoor),
                    "a deployed arm keeps the whole group open");
            require(!player.gameMode.destroyBlock(CROSSING.south()), "player break is refused on either module while occupied");
            clickArm();
            stage = 1;
            return;
        }
        require(arm != null && !arm.blocked(), "stroke clearance, arm=" + (arm == null ? null : arm.error()));
        if (arm.payload() == null) return;
        if (!arm.payload().materialized()) {
            require(arm.payload().size() == (wide() ? 9 : 2), "captures the complete connected payload layer");
            var aperture = new AABB(CROSSING).minmax(new AABB(CROSSING.south()));
            crossed |= arm.payload().boxes(arm, arm.progress()).stream().anyMatch(aperture::intersects);
            return;
        }
        if (NativeGearJournal.busy(arm)) return;
        if (stage == 1 && arm.progress() == 0) {
            require(crossed && payloadAt(ROOT.east()) && !payloadAt(END), "retraction carried the complete native payload layer through");
            crossed = false;
            clickArm();
            stage = 2;
        } else if (stage == 2 && arm.progress() == 1) {
            require(crossed && payloadAt(END) && !payloadAt(ROOT.east()), "extension carried the complete native payload layer back through");
            completed = true;
            System.out.println("[vandorlabs][vertical-door-arm-player] server PASS joined columns/open and break guards/exact gap record/both strokes on "
                    + (wide() ? "3x3 Programmable Surface" : "two-block attachment"));
            player.displayClientMessage(Component.literal(DONE), true);
        }
    }

    private static boolean payloadAt(BlockPos at) {
        for (var cell : payloadCells(at)) {
            if (wide()) {
                if (!(player.level().getBlockEntity(cell) instanceof NativeSurfaceEntity tile) || tile.inert()
                        || tile.getPersistentData().getInt("ClearanceSurfaceRow") != cell.getY() - at.getY() + 1) return false;
            } else if (!player.level().getBlockState(cell).is(Blocks.DIAMOND_BLOCK)) return false;
        }
        return true;
    }

    private static void clickArm() {
        var hit = new BlockHitResult(Vec3.atCenterOf(ROOT), Direction.WEST, ROOT, false);
        require(player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit)
                .consumesAction(), "ordinary Arm toggle");
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Vertical Door and Arm stage=" + stage + " tick=" + ticks + " " + message);
    }

    private NativeVerticalDoorArmFixture() {}
}
