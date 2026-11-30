package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.ProgrammableBlock;
import com.vandorlabs.neoforge.ProgrammableBlockEntity;
import com.vandorlabs.neoforge.compat.NativeOptionalTransferSamples;
import com.vandorlabs.ui.ProgrammableBlockDialog;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.redstone.NativeTransmitterItem;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.turntable.TurntableSettings;
import com.vandorlabs.neoforge.surface.NativeSurfaceBindings;
import com.vandorlabs.neoforge.surface.NativeSurfaceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeTurntablePlayerFixture {
    static final BlockPos ROOT = new BlockPos(14, 130, itemPhase().isEmpty() ? 6 : 15);
    static final BlockPos SOURCE = ROOT.east(2).above();
    static final BlockPos TARGET = SOURCE.south();
    static final BlockPos CUBE = ROOT.east().above().south(), ROTATED_CUBE = ROOT.east().above();
    static final Vec3 ACTOR = new Vec3(14.5, 130, ROOT.getZ() - 2.5);
    static final Vec3 USE_FEET = new Vec3(19.5, 131, ROOT.getZ() + .5);
    static final BlockPos OCCLUDER = new BlockPos(18, 132, ROOT.getZ());
    static final String SIGN_EDIT = "Deck 7";
    private static final boolean ENABLED = Boolean.getBoolean("vandorlabs.turntablePlayerChecks");
    private static ServerPlayer player;
    private static boolean captured;
    private static boolean reported;
    private static int signalStage;
    private static long phaseTick;
    private static int riderStage;
    private static final java.util.UUID ITEM_RIDER = new java.util.UUID(0, 4931);
    static final String ITEM_DONE = "Turntable item fixture complete";

    static boolean vanillaGlass() { return Boolean.getBoolean("vandorlabs.turntableVanillaGlass"); }
    static boolean capturedUse() { return Boolean.getBoolean("vandorlabs.turntableCapturedUse"); }

    private static java.util.Map<BlockPos, Block> glassCells() {
        return java.util.Map.of(CUBE.above(), Blocks.GLASS, TARGET, Blocks.RED_STAINED_GLASS, TARGET.above(), Blocks.TINTED_GLASS);
    }

    static String itemPhase() { return System.getProperty("vandorlabs.turntableItemRiders", ""); }

    static Vec3 itemFeet(boolean turned) {
        return new Vec3(ROOT.getX() + 2 - .4, CUBE.getY() + 1, ROOT.getZ() + 1 + (turned ? -.4 : .4));
    }

    static ItemStack itemStack() {
        var item = new ItemStack(Items.IRON_INGOT, 17);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Turntable rider witness"));
        var data = new CompoundTag();
        data.putIntArray("CargoReceipt", new int[]{16, 28, 13});
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return item;
    }

    static Vec3 feet(BlockPos block) {
        return Vec3.atBottomCenterOf(block.above(2));
    }

    static boolean enabled() { return ENABLED; }
    static boolean optional() { return Boolean.getBoolean("vandorlabs.optionalTurntablePlayer"); }

    @SubscribeEvent public static void started(ServerStartedEvent event) {
        if (!enabled() || itemPhase().equals("reopen")) return;
        var world = event.getServer().overworld();
        if (world.getRecipeManager().byKey(NativeTurntableBindings.ID).isEmpty()) {
            throw new AssertionError("Turntable recipe unavailable");
        }
        world.getChunkAt(ROOT);
        world.getChunkAt(SOURCE);
        world.setBlockAndUpdate(BlockPos.containing(ACTOR).below(), Blocks.STONE.defaultBlockState());
        if (capturedUse()) world.setBlockAndUpdate(BlockPos.containing(USE_FEET).below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(ROOT, NativeTurntableBindings.block.defaultBlockState()
                .setValue(NativeTurntableBlock.FACING, Direction.EAST));
        var pad = NativeSurfaceBindings.BLOCK.defaultBlockState().setValue(NativeSurfaceBlock.FACING, Direction.UP);
        for (int x = 1; x <= 2; x++) for (int z = 0; z < 2; z++) world.setBlock(ROOT.offset(x, 0, z), pad, Block.UPDATE_ALL);
        world.setBlockAndUpdate(SOURCE, Blocks.OAK_SIGN.defaultBlockState());
        world.setBlockAndUpdate(SOURCE.above(), Blocks.BARREL.defaultBlockState());
        var barrel=(net.minecraft.world.level.block.entity.BarrelBlockEntity)world.getBlockEntity(SOURCE.above());
        barrel.setItem(12,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT,23));
        world.setBlockAndUpdate(CUBE, VandorLabsBootstrap.PROGRAMMABLE_BLOCK.get().defaultBlockState()
                .setValue(ProgrammableBlock.FACING, Direction.NORTH));
        ((ProgrammableBlockEntity)world.getBlockEntity(CUBE)).apply(
                new ProgrammableBlockDialog.State(9, 1, false, new int[]{-1,-1,-1,-1,-1,-1}, -1));
        ((SignBlockEntity) world.getBlockEntity(SOURCE)).updateText(
                line -> line.setMessage(0, Component.literal("Turntable player sign")), true);
        if (optional()) world.setBlock(TARGET, NativeOptionalTransferSamples.playerHatch().original(), Block.UPDATE_KNOWN_SHAPE);
        if (vanillaGlass()) glassCells().forEach((pos, material) -> world.setBlockAndUpdate(pos, material.defaultBlockState()));
    }

    @SubscribeEvent public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer actor)) return;
        player = actor;
        actor.setGameMode(GameType.SURVIVAL);
        actor.getInventory().selected = 0;
        actor.getInventory().setItem(0, ItemStack.EMPTY);
        actor.getInventory().setItem(1, new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
        if (capturedUse()) actor.getInventory().setItem(2, new ItemStack(Items.GOLD_INGOT, 7));
        actor.connection.teleport(ACTOR.x, ACTOR.y, ACTOR.z, 0, 0);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!enabled() || reported || player == null || player.isRemoved()) return;
        var world = player.serverLevel();
        if (!(world.getBlockEntity(ROOT) instanceof NativeTurntableEntity controller)) return;
        if (itemPhase().equals("reopen")) {
            if (world.getEntity(ITEM_RIDER) instanceof ItemEntity item) finishItem(controller, item);
            return;
        }
        if (controller.hasCapture() && world.getBlockState(SOURCE).isAir()) captured = true;
        if (capturedUse()) {
            tickCapturedUse(controller);
            return;
        }
        if (riderStage == 0 && captured && !controller.busy()) {
            var feet = feet(SOURCE);
            player.connection.teleport(feet.x, feet.y, feet.z, 20, 0);
            if (itemPhase().equals("turn")) {
                var point = itemFeet(false);
                var item = new ItemEntity(world, point.x, point.y, point.z, itemStack());
                item.setUUID(ITEM_RIDER);
                item.setNeverPickUp();
                item.setDeltaMovement(Vec3.ZERO);
                item.setOnGround(true);
                if (!world.addFreshEntity(item)) throw new AssertionError("Could not add the physical item rider");
            }
            riderStage = 1;
        }
        if (riderStage == 1 && controller.positionAngle() == 90 && !controller.moving()
                && player.containerMenu == player.inventoryMenu) {
            if (player.position().distanceToSqr(feet(TARGET)) > .025 || Math.abs(player.getYRot() - 110) > 2) {
                throw new AssertionError("Server rider did not follow the rotating stone: " + player.position()
                        + " heading=" + player.getYRot());
            }
            player.connection.teleport(ACTOR.x, ACTOR.y, ACTOR.z, 0, 0);
            riderStage = 2;
            System.out.println("[vandorlabs][turntable-player] authoritative rider pose PASS");
            if (itemPhase().equals("turn")) {
                if (!(world.getEntity(ITEM_RIDER) instanceof ItemEntity item)) throw new AssertionError("Item rider lost its UUID");
                finishItem(controller, item);
                return;
            }
        }
        if (controller.busy() || !captured || !(player.containerMenu instanceof NativeTurntableMenu)
                || !player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())) return;
        long time = world.getGameTime();
        switch (signalStage) {
            case 0 -> {
                if (controller.hasCapture() || controller.settings().height != 2 || controller.settings().scanMode != TurntableSettings.SIGNAL_ON
                        || !controller.settings().scanChannels.equals(ChannelList.of(5291))) return;
                if (!controller.settings().rotationChannels.equals(ChannelList.of(5292, 5293))
                        || !controller.settings().directionChannels.equals(ChannelList.of(5294))
                        || !controller.settings().restoreChannels.equals(ChannelList.of(5295))) {
                    throw new AssertionError("Configured Turntable signal banks were not saved");
                }
                pulse(5291);
                signalStage++;
            }
            case 1 -> {
                if (!controller.hasCapture() || !world.getBlockState(TARGET).isAir()) return;
                pulse(5292);
                phaseTick = time;
                signalStage++;
            }
            case 2 -> {
                if (time < phaseTick + 8) return;
                if (controller.moving() || controller.positionAngle() != 0) throw new AssertionError("Partial channel bank moved body");
                pulse(5293);
                signalStage++;
            }
            case 3 -> {
                if (!controller.moving() || controller.positionAngle() < 24) return;
                pulse(5294);
                signalStage++;
            }
            case 4 -> {
                if (controller.settings().clockwise || !controller.moving() || controller.positionAngle() > 14) return;
                pulse(5293);
                signalStage++;
            }
            case 5 -> {
                if (controller.moving()) return;
                if (!controller.hasCapture() || controller.positionAngle() == 0) throw new AssertionError("Paused away from snap angle");
                pulse(5295);
                signalStage++;
            }
            case 6 -> {
                if (controller.hasCapture() || !controller.status().equals("Restored at the selected heading")) return;
                if (!(world.getBlockEntity(TARGET) instanceof SignBlockEntity moved)
                        || !moved.getFrontText().getMessage(0, false).getString().equals("Turntable player sign")
                        || !world.getBlockState(SOURCE).isAir()) throw new AssertionError("Signal Restore changed or duplicated Sign");
                var barrel=(net.minecraft.world.level.block.entity.BarrelBlockEntity)world.getBlockEntity(TARGET.above());
                if(barrel==null||!barrel.getItem(12).is(net.minecraft.world.item.Items.IRON_INGOT)
                        ||barrel.getItem(12).getCount()!=23)throw new AssertionError("Rotated barrel lost cargo");
                if (vanillaGlass()) {
                    var turnedGlass = java.util.Map.of(ROTATED_CUBE.above(), Blocks.GLASS,
                            CUBE, Blocks.RED_STAINED_GLASS, CUBE.above(), Blocks.TINTED_GLASS);
                    turnedGlass.forEach((pos, glass) -> {
                        if (!world.getBlockState(pos).is(glass)) throw new AssertionError("Rotated vanilla glass state lost at " + pos);
                    });
                    System.out.println("[vandorlabs][turntable-player] exact restored vanilla glass states PASS");
                }
                reported = true;
                System.out.println("[vandorlabs][turntable-player] server PASS exact owners, channel banks, scan, rotation, reversal and restore");
            }
            default -> throw new AssertionError("Unknown Turntable signal stage");
        }
    }

    private static void tickCapturedUse(NativeTurntableEntity controller) {
        var world = player.serverLevel();
        if (!captured || controller.busy()) return;
        if (riderStage == 0 && player.containerMenu == player.inventoryMenu) {
            world.setBlockAndUpdate(OCCLUDER, Blocks.STONE.defaultBlockState());
            player.connection.teleport(USE_FEET.x, USE_FEET.y, USE_FEET.z, 90, 0);
            phaseTick = world.getGameTime();
            riderStage++;
        }
        if (riderStage == 1) {
            if (player.containerMenu instanceof NativeTurntableBarrelMenu) throw new AssertionError("Occluded captured barrel opened");
            if (world.getGameTime() - phaseTick < 35) return;
            world.removeBlock(OCCLUDER, false);
            if (!controller.setSpeed(8) || !controller.turn(1)) throw new AssertionError("Captured use fixture could not start rotation");
            riderStage++;
        }
        if (riderStage == 2 && player.containerMenu instanceof NativeTurntableBarrelMenu) {
            if (!controller.moving()) throw new AssertionError("Barrel opened after rotation rather than during it");
            riderStage++;
        }
        if (riderStage == 3 && controller.hasCapture() && !controller.moving() && player.containerMenu == player.inventoryMenu) {
            var cell = controller.capture().blocks().cells().stream().filter(raw -> raw.pos.equals(SOURCE)).findFirst().orElseThrow();
            var sign = (SignBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(cell.pos, cell.state, cell.tile(), world.registryAccess());
            if (!edited(sign)) return;
            player.connection.teleport(ACTOR.x, ACTOR.y, ACTOR.z, 0, 0);
            riderStage++;
        }
        if (riderStage != 4 || controller.hasCapture()) return;
        if (!(world.getBlockEntity(TARGET) instanceof SignBlockEntity sign) || !edited(sign)
                || !(world.getBlockEntity(TARGET.above()) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel)
                || !barrel.getItem(0).is(Items.GOLD_INGOT) || barrel.getItem(0).getCount() != 7 || !barrel.getItem(12).isEmpty()
                || player.getInventory().countItem(Items.IRON_INGOT) != 23 || player.getInventory().countItem(Items.GOLD_INGOT) != 0
                || !world.getBlockState(SOURCE).isAir() || !world.getBlockState(SOURCE.above()).isAir()) {
            throw new AssertionError("Captured Sign or Barrel interaction did not follow the sole restored owner");
        }
        reported = true;
        System.out.println("[vandorlabs][turntable-player] server PASS occlusion, moving Barrel exchange and parked edited Sign through Restore");
    }

    static boolean edited(SignBlockEntity sign) {
        return sign.getFrontText().getMessage(1, false).getString().equals(SIGN_EDIT)
                ^ sign.getBackText().getMessage(1, false).getString().equals(SIGN_EDIT);
    }

    private static void finishItem(NativeTurntableEntity controller, ItemEntity item) {
        var world = player.serverLevel();
        var matches = world.getEntitiesOfClass(ItemEntity.class, new AABB(ROOT).inflate(6),
                actor -> ItemStack.matches(actor.getItem(), itemStack()));
        if (!controller.hasCapture() || controller.positionAngle() != 90
                || !item.isAlive() || !item.hasPickUpDelay() || matches.size() != 1 || matches.getFirst() != item
                || item.position().distanceToSqr(itemFeet(true)) > .01) {
            throw new AssertionError("Loose Turntable item expected at " + itemFeet(true) + ", got " + item.position()
                    + "; angle=" + controller.positionAngle() + ", physical owners=" + matches.size());
        }
        reported = true;
        var source = new net.minecraft.world.level.ChunkPos(BlockPos.containing(itemFeet(false)));
        var target = new net.minecraft.world.level.ChunkPos(BlockPos.containing(itemFeet(true)));
        if (source.equals(target) || !item.chunkPosition().equals(target)) {
            throw new AssertionError("The original item must move to the destination entity chunk");
        }
        System.out.println("[vandorlabs][turntable-player] server PASS physical item UUID, 17 named items, components and position " + itemPhase());
        player.displayClientMessage(Component.literal(ITEM_DONE), true);
    }

    private static void pulse(int channel) {
        var transmitter = NativeTransmitterItem.variant(VandorLabsBootstrap.REDSTONE_TRANSMITTER.get(), 1);
        NativeTransmitterItem.configure(transmitter, ChannelList.of(channel));
        if (!NativeRedstoneChannels.manualToggle(player, transmitter)) throw new AssertionError("Transmitter rejected " + channel);
    }

    @SubscribeEvent public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        if (enabled() && reported && event.getEntity() == player) player.getServer().halt(false);
    }
}
