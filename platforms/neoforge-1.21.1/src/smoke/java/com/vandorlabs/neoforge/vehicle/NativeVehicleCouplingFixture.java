package com.vandorlabs.neoforge.vehicle;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.neoforge.coupler.NativeCouplerBindings;
import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeBuilderJournalFault;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeVehicleCouplingFixture {
    public static final BlockPos ROOT = new BlockPos(8, 67, 8);
    public static final BlockPos HEAD = new BlockPos(2, 0, 0);
    public static final BlockPos MATE = new BlockPos(3, 0, 0);
    public static final BlockPos BARREL = new BlockPos(4, 0, 0);
    public static final UUID RECEIPT = new UUID(0, 4930);
    private static ServerPlayer player;
    private static NativeGroundVehicle initial, stale;
    private static int obstructedFor;
    private static boolean complete;
    private static ServerLevel crashWorld;

    public static String phase() { return System.getProperty("vandorlabs.vehicleCouplerChecks", ""); }

    @SubscribeEvent public static void started(ServerStartedEvent event) {
        if (!phase().equals("crash-detach")) return;
        crashWorld = event.getServer().overworld();
        crashWorld.getChunk(ROOT);
        NativeBuilderJournalFault.set((point, header, cell) -> {
            if (!point.equals("checkpoint-durable") || !header.family().getPath().equals("vehicle_transfer")) return;
            require(header.root().equals(ROOT), "detachment checkpoint anchor");
            var owned = crashWorld.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(8));
            require(owned.size() == 1 && NativeVehicleTransfer.escrowed(owned.getFirst())
                    && !NativeVehicleCouplings.attached(owned.getFirst().snapshot(), HEAD), "held checkpoint has only the retained hull");
            require(crashWorld.getBlockEntity(ROOT.offset(BARREL)) instanceof BarrelBlockEntity box
                    && ItemStack.matches(box.getItem(6), cargo()), "uncommitted terrain owns exact cargo at checkpoint");
            System.out.println("[vandorlabs][vehicle-coupler-player] crash after both detachment checkpoints");
            System.out.flush();
            Runtime.getRuntime().halt(0);
        });
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (phase().isEmpty() || !(event.getEntity() instanceof ServerPlayer actor)) return;
        player = actor;
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        var world = player.serverLevel();
        if (phase().equals("attach")) {
            for (int x = -3; x <= 6; x++) for (int z = -3; z <= 4; z++) {
                world.setBlockAndUpdate(ROOT.offset(x, -2, z), Blocks.STONE.defaultBlockState());
                for (int y = -1; y <= 2; y++) world.setBlockAndUpdate(ROOT.offset(x, y, z), Blocks.AIR.defaultBlockState());
            }
            player.teleportTo(ROOT.getX() + .5, ROOT.getY() - 1, ROOT.getZ() - 1.7);
            player.setYRot(0);
            place(new ItemStack(NativeVehicleBindings.CONTROLLER), ROOT);
            place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), ROOT.west());
            world.setBlockAndUpdate(ROOT.east(), Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(ROOT.offset(HEAD), NativeCouplerBindings.SQUARE.defaultBlockState()
                    .setValue(NativeCouplerBlock.FACING, Direction.EAST));
            world.setBlockAndUpdate(ROOT.offset(MATE), NativeCouplerBindings.SQUARE.defaultBlockState()
                    .setValue(NativeCouplerBlock.FACING, Direction.WEST));
            world.setBlockAndUpdate(ROOT.offset(BARREL), Blocks.BARREL.defaultBlockState());
            var box = (BarrelBlockEntity) world.getBlockEntity(ROOT.offset(BARREL));
            box.setItem(6, cargo());
            box.setChanged();
        } else {
            moveToCoupler();
        }
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
    }

    private static void place(ItemStack item, BlockPos at) {
        var world = player.serverLevel();
        world.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
        require(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "placed at " + at);
        world.removeBlock(at.below(), false);
    }

    private static void moveToCoupler() {
        player.teleportTo(ROOT.getX() + 2.45, ROOT.getY() - 1, ROOT.getZ() + 2.4);
    }

    private static ItemStack cargo() {
        var stack = new ItemStack(Items.AMETHYST_SHARD, 13);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Ferry manifest"));
        return stack;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (crashWorld != null) {
            crashDetach();
            return;
        }
        if (player == null || complete) return;
        var world = player.serverLevel();
        var nearby = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(8));
        if (nearby.isEmpty()) return;
        require(nearby.size() == 1, "exactly one vehicle identity");
        var craft = nearby.getFirst();
        if (!craft.admitted() || NativeVehicleTransfer.escrowed(craft)) return;
        if (initial == null) {
            initial = craft;
            if (phase().equals("attach")) {
                // Provide the aligned loading berth after assembly so the road never joins the static hull.
                for (int x = -1; x <= 1; x++) world.setBlockAndUpdate(ROOT.offset(x, -1, 0), Blocks.STONE.defaultBlockState());
                craft.setPos(ROOT.getX() + .5, ROOT.getY(), ROOT.getZ() + .5);
                craft.setOnGround(true);
                craft.hurtMarked = true;
                craft.getPersistentData().putUUID("CouplerFixture", RECEIPT);
                craft.getPersistentData().putUUID("CouplerOriginal", craft.getUUID());
                moveToCoupler();
                return;
            }
            checkLoadedCargo(craft);
            require(world.isEmptyBlock(ROOT.offset(MATE)) && world.isEmptyBlock(ROOT.offset(BARREL)), "cold trailer cells absent from terrain");
            world.setBlockAndUpdate(ROOT.offset(BARREL), Blocks.STONE.defaultBlockState());
            System.out.println("[vandorlabs][vehicle-coupler-player] cold owner and exact cargo loaded");
            return;
        }
        if (craft == initial) {
            if (!phase().equals("attach") && ++obstructedFor == 100) {
                checkLoadedCargo(craft);
                require(world.getBlockState(ROOT.offset(BARREL)).is(Blocks.STONE) && world.isEmptyBlock(ROOT.offset(MATE)),
                        "obstructed release left the carried cargo in place");
                world.removeBlock(ROOT.offset(BARREL), false);
            }
            return;
        }
        require(craft.owner().equals(player.getUUID()) && !craft.getUUID().equals(initial.getUUID())
                && craft.pilotSeat().equals(initial.pilotSeat()), "new entity retains the controller owner and Pilot Seat");
        if (stale == null) {
            stale = NativeVehicleBindings.VEHICLE.create(world);
            require(stale != null, "old vehicle identity fixture factory");
            stale.load(initial.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            stale.setPos(ROOT.getX() - 16.5, ROOT.getY(), ROOT.getZ() + .5);
            world.getChunk(stale.blockPosition());
            require(world.addFreshEntity(stale) && NativeVehicleTransfer.escrowed(stale),
                    "previous chunk's old identity stayed unusable while checking retirement");
            return;
        }
        if (!stale.isRemoved()) return;
        if (phase().equals("attach")) {
            checkLoadedCargo(craft);
            require(world.isEmptyBlock(ROOT.offset(MATE)) && world.isEmptyBlock(ROOT.offset(BARREL)), "attachment removed both terrain owners");
        } else {
            require(!NativeVehicleCouplings.attached(craft.snapshot(), HEAD), "retained Coupler opened");
            require(world.getBlockEntity(ROOT.offset(BARREL)) instanceof BarrelBlockEntity box
                    && ItemStack.matches(box.getItem(6), cargo()), "released barrel took the exact cargo stack");
            require(!world.getBlockState(ROOT.offset(MATE)).getValue(NativeCouplerBlock.LOCKED), "parked Coupler opened");
        }
        require(world.getEntitiesOfClass(ItemEntity.class, new AABB(ROOT).inflate(6)).isEmpty(), "no duplicated cargo drops");
        complete = true;
        System.out.println("[vandorlabs][vehicle-coupler-player] server PASS " + phase());
        player.displayClientMessage(Component.literal("Coupler fixture complete"), true);
    }

    private static void crashDetach() {
        if (initial != null) return;
        var vehicles = crashWorld.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(8));
        if (vehicles.size() != 1 || !vehicles.getFirst().canPark() || NativeVehicleTransfer.escrowed(vehicles.getFirst())) return;
        initial = vehicles.getFirst();
        var actor = FakePlayerFactory.get(crashWorld, new GameProfile(initial.owner(), "CouplerOwner"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.setPos(ROOT.getX() + 2.45, ROOT.getY() - 1, ROOT.getZ() + 2.4);
        NativeVehicleTransfer.toggleCoupler(actor, initial, HEAD);
    }

    private static void checkLoadedCargo(NativeGroundVehicle craft) {
        var data = craft.getPersistentData();
        require(RECEIPT.equals(data.getUUID("CouplerFixture")) && data.hasUUID("CouplerOriginal")
                && !craft.getUUID().equals(data.getUUID("CouplerOriginal")), "carried entity metadata and replacement identity persisted");
        var snapshot = craft.snapshot();
        require(NativeVehicleCouplings.attached(snapshot, HEAD), "both carried heads are locked");
        var cell = snapshot.cells().stream().filter(raw -> raw.pos.equals(BARREL)).findFirst().orElseThrow();
        var items = cell.tile().getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND);
        require(items.size() == 1 && items.getCompound(0).getByte("Slot") == 6
                && ItemStack.matches(ItemStack.parseOptional(player.registryAccess(), items.getCompound(0)), cargo()),
                "carried barrel retains the exact slot, count and name");
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Coupler " + phase() + ": " + message);
    }

    private NativeVehicleCouplingFixture() {}
}
