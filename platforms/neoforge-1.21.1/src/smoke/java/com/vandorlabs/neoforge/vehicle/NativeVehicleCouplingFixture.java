package com.vandorlabs.neoforge.vehicle;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.neoforge.coupler.NativeCouplerBindings;
import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.landing.NativeLandingBindings;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.screen.NativeScreenRegistrations;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.redstone.TransmissionSettings;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeBuilderJournalFault;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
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
    public static final BlockPos SECOND = ROOT.east(8);
    public static final BlockPos CONTROL = ROOT.west().south();
    private static final BlockPos THIRD = SECOND.east(4);
    private static final BlockPos TAIL_HEAD = SECOND.east(2);
    private static final int COUPLER_CONTROL = 823;
    private static final BlockPos PRIMARY_BARREL = ROOT.south();
    private static final BlockPos CHILD = ROOT.east(3).above(2);
    private static final BlockPos CHILD_CARGO = CHILD.east();
    public static final UUID RECEIPT = new UUID(0, 4930);
    private static ServerPlayer player;
    private static NativeGroundVehicle initial, stale;
    private static int obstructedFor;
    private static boolean complete;
    private static int splitStage;
    private static NativeGroundVehicle primary, secondary;
    private static Vec3 startPrimary, startSecondary;
    private static float splitSpeed;
    private static ServerLevel crashWorld;

    public static String phase() { return System.getProperty("vandorlabs.vehicleCouplerChecks", ""); }

    @SubscribeEvent public static void started(ServerStartedEvent event) {
        if (phase().equals("split-committed")) {
            var world = event.getServer().overworld();
            world.getChunk(ROOT);
            world.getChunk(SECOND);
            return;
        }
        if (!phase().equals("crash-detach") && !phase().startsWith("split-crash-")) return;
        crashWorld = event.getServer().overworld();
        crashWorld.getChunk(ROOT);
        crashWorld.getChunk(SECOND);
        NativeBuilderJournalFault.set((point, header, cell) -> {
            if (!header.family().getPath().equals("vehicle_transfer")) return;
            if (phase().startsWith("split-crash-")) {
                var expected = phase().equals("split-crash-applied") ? "committed-durable" : "checkpoint-durable";
                if (!point.equals(expected)) return;
                var owned = splitVehicles(crashWorld);
                require(owned.size() == 2 && owned.stream().allMatch(NativeVehicleTransfer::escrowed),
                        "two inert actors saved across entity chunks");
                require(owned.stream().noneMatch(craft -> craft == initial), "original actor unpublished before outage");
                System.out.println("[vandorlabs][vehicle-coupler-player] split crash " + expected);
                System.out.flush();
                Runtime.getRuntime().halt(0);
            }
            if (!point.equals("checkpoint-durable")) return;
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

    public static boolean splitPhase() { return phase().startsWith("split-"); }
    public static boolean movingSplit() { return phase().equals("split-moving"); }
    public static boolean hoverPhase() { return phase().equals("hover"); }
    public static boolean parkedChild() { return phase().equals("parked-child"); }
    public static boolean bentSplit() { return Boolean.getBoolean("vandorlabs.vehicleCouplerBentSplit"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (phase().isEmpty() || !(event.getEntity() instanceof ServerPlayer actor)) return;
        player = actor;
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        var world = player.serverLevel();
        if (parkedChild()) {
            placeParkedChild(world);
        } else if (phase().equals("attach") || phase().equals("split-assemble") || movingSplit() || hoverPhase()) {
            for (int x = -3; x <= (movingSplit() ? 16 : splitPhase() || hoverPhase() ? 11 : 6); x++) for (int z = -3; z <= 4; z++) {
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
            if (splitPhase() || hoverPhase()) {
                for (int x = 5; x < 8; x++) world.setBlockAndUpdate(ROOT.east(x), Blocks.STONE.defaultBlockState());
                place(new ItemStack(NativeVehicleBindings.CONTROLLER), SECOND);
                place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), SECOND.east());
                world.setBlockAndUpdate(PRIMARY_BARREL, Blocks.BARREL.defaultBlockState());
                var firstCargo = (BarrelBlockEntity) world.getBlockEntity(PRIMARY_BARREL);
                firstCargo.setItem(6, new ItemStack(Items.DIAMOND));
                firstCargo.setChanged();
                for (var at : movingSplit() || hoverPhase() ? new BlockPos[]{ROOT.offset(MATE)} : new BlockPos[]{ROOT.offset(HEAD), ROOT.offset(MATE)}) {
                    var tile = world.getBlockEntity(at);
                    var data = com.vandorlabs.neoforge.coupler.NativeCouplerEntity.manualState(
                            tile.saveWithFullMetadata(world.registryAccess()), true);
                    if (bentSplit()) data.putBoolean(com.vandorlabs.neoforge.coupler.NativeCouplerEntity.ARTICULATION, true);
                    world.setBlockAndUpdate(at, tile.getBlockState().setValue(NativeCouplerBlock.LOCKED, true));
                    world.getBlockEntity(at).loadWithComponents(data, world.registryAccess());
                }
            }
            if (movingSplit()) prepareMovingSplit(world);
            if (hoverPhase()) {
                for (var at : new BlockPos[]{ROOT.above(), ROOT.east().above(), ROOT.east().above(2), ROOT.east(4).above(), ROOT.east(5).above()})
                    world.setBlockAndUpdate(at, hoverDevice("repulsor_array"));
                world.setBlockAndUpdate(ROOT.above(2), hoverDevice("ion_drive"));
                world.setBlockAndUpdate(ROOT.east(6).above(), hoverDevice("ion_drive"));
            }
        } else {
            moveToCoupler();
        }
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
    }

    private static void prepareMovingSplit(ServerLevel world) {
        place(new ItemStack(NativeVehicleBindings.CONTROLLER), THIRD);
        place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), THIRD.east());
        for (var at : new BlockPos[]{TAIL_HEAD, TAIL_HEAD.east()}) {
            var facing = at.equals(TAIL_HEAD) ? Direction.EAST : Direction.WEST;
            world.setBlockAndUpdate(at, NativeCouplerBindings.SQUARE.defaultBlockState()
                    .setValue(NativeCouplerBlock.FACING, facing).setValue(NativeCouplerBlock.LOCKED, true));
            var coupler = world.getBlockEntity(at);
            var data = com.vandorlabs.neoforge.coupler.NativeCouplerEntity.manualState(
                    coupler.saveWithFullMetadata(world.registryAccess()), true);
            data.putBoolean(com.vandorlabs.neoforge.coupler.NativeCouplerEntity.ARTICULATION, true);
            coupler.loadWithComponents(data, world.registryAccess());
        }
        var head = world.getBlockEntity(ROOT.offset(HEAD));
        var headData = head.saveWithFullMetadata(world.registryAccess());
        headData.putBoolean("CouplerInverted", true);
        headData.putBoolean(com.vandorlabs.neoforge.coupler.NativeCouplerEntity.ARTICULATION, true);
        headData.putIntArray("RedstoneChannels", new int[]{COUPLER_CONTROL});
        head.loadWithComponents(headData, world.registryAccess());

        var screen = NativeScreenRegistrations.BLOCKS.get(ScreenFamily.SCREEN).get();
        world.setBlockAndUpdate(CONTROL, screen.state(new ScreenFamily.State(Direction.NORTH.get3DDataValue(), false, false, false)));
        var tile = (NativeScreenEntity)world.getBlockEntity(CONTROL);
        var data = tile.saveWithFullMetadata(world.registryAccess());
        var row = new CompoundTag();
        row.putString("Label", "Release Coupler");
        row.putIntArray("RedstoneChannels", new int[]{COUPLER_CONTROL});
        row.putIntArray("LatchedChannels", new int[]{COUPLER_CONTROL});
        row.putIntArray("Levels", new int[]{15});
        row.putBoolean("Active", true);
        var rows = new ListTag();
        rows.add(row);
        var panel = new CompoundTag();
        panel.putBoolean("Enabled", true);
        panel.put("Rows", rows);
        data.put("RedstonePrimary", panel);
        var medium = new CompoundTag();
        medium.putInt("Range", 16);
        var slots = new CompoundTag();
        slots.put("main", medium);
        var forge = new CompoundTag();
        forge.put(TransmissionSettings.SETTINGS, slots);
        data.put("ForgeData", forge);
        tile.loadWithComponents(data, world.registryAccess());
    }

    private static void placeParkedChild(ServerLevel world) {
        for (int x = -3; x <= 7; x++) for (int z = -4; z <= 4; z++) {
            world.setBlockAndUpdate(ROOT.offset(x, -2, z), Blocks.STONE.defaultBlockState());
            for (int y = -1; y <= 5; y++) world.removeBlock(ROOT.offset(x, y, z), false);
        }
        player.teleportTo(ROOT.getX() + .5, ROOT.getY() - 1, ROOT.getZ() - 1.7);
        player.setYRot(0);
        place(new ItemStack(NativeVehicleBindings.CONTROLLER), ROOT);
        place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), ROOT.west());
        for (int x = 1; x <= 5; x++) for (int z = -1; z <= 1; z++)
            world.setBlockAndUpdate(ROOT.offset(x, 0, z), Blocks.STONE.defaultBlockState());
        place(new ItemStack(NativeVehicleBindings.CONTROLLER), CHILD);
        place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), CHILD.west());
        for (int x = 2; x <= 5; x++)
            world.setBlockAndUpdate(ROOT.offset(x, 1, 0), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        world.setBlockAndUpdate(CHILD_CARGO, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity)world.getBlockEntity(CHILD_CARGO);
        barrel.setItem(6, cargo());
        barrel.setChanged();
        for (var at : new BlockPos[]{CHILD.above(), CHILD_CARGO.above(), CHILD.east(2)})
            world.setBlockAndUpdate(at, hoverDevice("repulsor_array"));
        world.setBlockAndUpdate(CHILD.above(2), hoverDevice("ion_drive"));
        placeChildWheel(ROOT.offset(2, 1, 0), Direction.NORTH);
        placeChildWheel(ROOT.offset(4, 1, 0), Direction.NORTH);
        require(NativeVehicleScan.scan(world, CHILD, player.getUUID()).physical().cells().stream()
            .noneMatch(cell -> cell.pos.equals(ROOT)), "selecting the child leaves its supporting deck parked");
        try {
            NativeVehicleScan.scan(world, ROOT, player.getUUID());
            throw new IllegalStateException("An incomplete child with two wheels was admitted");
        } catch (IllegalArgumentException refused) {
            require(refused.getMessage().contains("three wheels"), "two-wheel child refused before capture: " + refused.getMessage());
        }
        placeChildWheel(ROOT.offset(4, 1, 0), Direction.SOUTH);
    }

    private static void placeChildWheel(BlockPos slab, Direction face) {
        var wheel = new ItemStack(NativeLandingBindings.ITEMS.get("wheel_medium"));
        player.setItemInHand(InteractionHand.MAIN_HAND, wheel);
        var hit = new BlockHitResult(slab.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, slab, false);
        require(wheel.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "ordinary child vehicle wheel placement at " + slab.relative(face));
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
        player.teleportTo(ROOT.getX() + 2.45, splitPhase() ? ROOT.getY() : ROOT.getY() - 1,
                ROOT.getZ() + (splitPhase() || hoverPhase() || parkedChild() ? 2.8 : 2.4));
    }

    private static net.minecraft.world.level.block.state.BlockState hoverDevice(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("vandorlabs", id)).defaultBlockState();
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
        if (phase().equals("split-committed")) {
            var world = event.getServer().overworld();
            var owned = splitVehicles(world);
            if (owned.size() != 2 || owned.stream().anyMatch(NativeVehicleTransfer::escrowed)) return;
            checkSplit(world, owned);
            System.out.println("[vandorlabs][vehicle-coupler-player] split committed cold PASS");
            event.getServer().halt(false);
            return;
        }
        if (player == null || complete) return;
        var world = player.serverLevel();
        if (movingSplit()) {
            movingSplitTick(world);
            return;
        }
        if (hoverPhase()) {
            hoverTick(world);
            return;
        }
        if (parkedChild()) {
            parkedChildTick(world);
            return;
        }
        if (splitPhase()) {
            splitTick(world);
            return;
        }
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
        var vehicles = splitPhase() ? splitVehicles(crashWorld)
                : crashWorld.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(8));
        if (vehicles.size() != 1 || !vehicles.getFirst().canPark() || NativeVehicleTransfer.escrowed(vehicles.getFirst())) return;
        initial = vehicles.getFirst();
        var actor = FakePlayerFactory.get(crashWorld, new GameProfile(initial.owner(), "CouplerOwner"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.setPos(ROOT.getX() + 2.45, splitPhase() ? ROOT.getY() : ROOT.getY() - 1,
                ROOT.getZ() + (splitPhase() ? 2.8 : 2.4));
        NativeVehicleTransfer.toggleCoupler(actor, initial, HEAD);
    }

    private static void hoverTick(ServerLevel world) {
        var owned = splitVehicles(world);
        if (owned.isEmpty() || owned.stream().anyMatch(craft -> !craft.admitted() || NativeVehicleTransfer.escrowed(craft))) return;
        if (splitStage == 0) {
            initial = owned.getFirst();
            require(owned.size() == 1 && controllers(initial) == 1, "Hover assembles only the lead hull");
            initial.setPos(Vec3.atBottomCenterOf(ROOT));
            require(initial.waypointMode(true, ROOT.getY()) == NativeGroundVehicle.WaypointMode.READY
                    && !initial.onGround(), "stopped fixture enters Hover without ground contact");
            initial.getPersistentData().putUUID("CouplerFixture", RECEIPT);
            initial.getPersistentData().putUUID("CouplerOriginal", initial.getUUID());
            moveToCoupler();
            // The opposing hull has only two lift blocks. Rejection must leave its physical cargo untouched.
            NativeVehicleTransfer.toggleCoupler(player, initial, HEAD);
            require(!NativeVehicleTransfer.escrowed(initial) && world.getBlockEntity(ROOT.offset(BARREL)) instanceof BarrelBlockEntity,
                    "Hover refused a section with insufficient lift");
            world.setBlockAndUpdate(ROOT.east(7).above(), hoverDevice("repulsor_array"));
            player.displayClientMessage(Component.literal("Lock the Hover Coupler"), true);
            splitStage++;
            return;
        }
        if (splitStage == 1 && owned.size() == 1 && owned.getFirst() != initial) {
            primary = owned.getFirst();
            require(primary.mode() == NativeGroundVehicle.HOVER && !primary.onGround() && controllers(primary) == 2,
                    "attachment retained Hover with two independently controlled sections");
            checkLoadedCargo(primary);
            require(world.isEmptyBlock(ROOT.offset(BARREL)), "attached cargo has one owner");
            player.displayClientMessage(Component.literal("Release the Hover Coupler"), true);
            splitStage++;
            return;
        }
        if (splitStage != 2 || owned.size() != 2) return;
        require(owned.stream().allMatch(craft -> craft.mode() == NativeGroundVehicle.HOVER && !craft.onGround()
                && craft.hasHoverLift()), "both split craft maintain Hover under their own lift");
        secondary = atAnchor(owned, SECOND);
        checkCargo(secondary, BARREL.subtract(SECOND.subtract(ROOT)), cargo());
        require(world.isEmptyBlock(ROOT.offset(BARREL)), "split retained exact airborne cargo without terrain copies");
        pass();
    }

    private static void parkedChildTick(ServerLevel world) {
        var owned = splitVehicles(world);
        if (splitStage == 0 && owned.size() == 1 && owned.getFirst().admitted() && !NativeVehicleTransfer.escrowed(owned.getFirst())) {
            initial = owned.getFirst();
            checkCargo(initial, CHILD_CARGO.subtract(ROOT), cargo());
            require(controllers(initial) == 2 && initial.pilotSeat().equals(ROOT.west().subtract(ROOT))
                && !initial.drivesCell(CHILD.subtract(ROOT)) && !initial.hasHoverLift(),
                "child retained its own controller, with its lift inactive as cargo");
            require(world.isEmptyBlock(CHILD) && world.isEmptyBlock(CHILD_CARGO), "only the vehicle owns the child cargo");
            world.setBlockAndUpdate(ROOT.below(), Blocks.STONE.defaultBlockState());
            initial.setPos(Vec3.atBottomCenterOf(ROOT));
            initial.setOnGround(true);
            moveToCoupler();
            NativeVehicleTransfer.park(player, initial);
            require(NativeVehicleTransfer.escrowed(initial), "whole deck and child enter durable parking");
            splitStage++;
        }
        if (splitStage != 1 || !owned.isEmpty()) return;
        if (NativeVehicleTransfer.holdsTerrain(world, ROOT)) return;
        require(world.getBlockEntity(CHILD) instanceof NativeVehicleControllerEntity child && player.getUUID().equals(child.ownerId()),
            "parking restores the child's original controller owner");
        require(world.getBlockEntity(CHILD_CARGO) instanceof BarrelBlockEntity barrel && ItemStack.matches(barrel.getItem(6), cargo()),
            "parking restored one exact child cargo stack");
        var rescanned = NativeVehicleScan.scan(world, CHILD, player.getUUID());
        require(rescanned.physical().cells().stream().noneMatch(cell -> cell.pos.equals(ROOT)),
            "the parked child can be assembled independently again");
        pass();
    }

    private static java.util.List<NativeGroundVehicle> splitVehicles(ServerLevel world) {
        return world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(14));
    }

    private static NativeGroundVehicle atAnchor(java.util.List<NativeGroundVehicle> vehicles, BlockPos anchor) {
        return vehicles.stream().filter(craft -> NativeVehicleTransfer.anchor(craft).getX() == anchor.getX()).findFirst().orElseThrow();
    }

    private static void movingSplitTick(ServerLevel world) {
        var owned = splitVehicles(world);
        if (splitStage == 2 && owned.size() == 1 && owned.getFirst() == initial && NativeVehicleTransfer.escrowed(initial))
            splitSpeed = initial.driveSpeed();
        if (owned.isEmpty() || owned.stream().anyMatch(craft -> !craft.admitted() || NativeVehicleTransfer.escrowed(craft))) return;
        if (splitStage == 0) {
            require(owned.size() == 1 && controllers(owned.getFirst()) == 1, "the open head assembles only the lead hull");
            initial = owned.getFirst();
            for (int x = -2; x <= 1; x++) for (int z = -3; z <= 2; z++)
                world.setBlockAndUpdate(ROOT.offset(x,-1,z), Blocks.STONE.defaultBlockState());
            initial.setPos(Vec3.atBottomCenterOf(ROOT));
            initial.setOnGround(true);
            moveToSeat(initial, -1.7);
            player.displayClientMessage(Component.literal("Board and lock the Coupler"), true);
            splitStage++;
            return;
        }
        if (splitStage == 1 && owned.getFirst() != initial) {
            var joined = owned.getFirst();
            require(owned.size() == 1 && controllers(joined) == 3 && NativeVehicleCouplings.attached(joined.snapshot(), HEAD),
                    "the onboard bank attached a parked consist with two controllers");
            if (player.getVehicle() != joined) return;
            require(joined.isPilot(player), "attachment returned the operator to the lead pilot station");
            for (int x = -3; x <= 16; x++) for (int z = -6; z <= 6; z++)
                world.setBlockAndUpdate(ROOT.offset(x,-1,z), Blocks.STONE.defaultBlockState());
            initial = joined;
            player.displayClientMessage(Component.literal("Drive and release the Coupler"), true);
            splitStage++;
            return;
        }
        if (splitStage == 2 && owned.size() == 1 && initial.driveSpeed() > .025) startPrimary = initial.position();
        if (splitStage == 2 && owned.size() == 2) {
            primary = owned.stream().filter(craft -> controllers(craft) == 1).findFirst().orElseThrow();
            secondary = owned.stream().filter(craft -> controllers(craft) == 2).findFirst().orElseThrow();
            require(initial.isRemoved() && startPrimary != null && splitSpeed > .025,
                    "release escrow captured the original with active Taxi speed: " + splitSpeed);
            require(primary.position().distanceToSqr(Vec3.atBottomCenterOf(ROOT)) > .0025
                    && !NativeVehicleCouplings.attached(primary.snapshot(), HEAD), "lead hull retained its non-grid release pose");
            require(secondary.pilotSeat().equals(new BlockPos(1,0,0)) && secondary.bodyCount() == 2
                    && NativeVehicleCouplings.attached(secondary.snapshot(), TAIL_HEAD.subtract(SECOND)),
                    "the nearest detached controller leads the intact two-controller consist");
            checkCargo(secondary, BARREL.subtract(SECOND.subtract(ROOT)), cargo());
            if (player.getVehicle() != primary) return;
            require(primary.isPilot(player), "release restored the live rider in the original pilot station");
            player.stopRiding();
            startSecondary = secondary.position();
            moveToSeat(secondary, 2.2);
            player.displayClientMessage(Component.literal("Drive the detached consist"), true);
            splitStage++;
            return;
        }
        if (splitStage == 3 && player.getVehicle() == secondary && secondary.position().distanceToSqr(startSecondary) > .4) {
            require(secondary.isPilot(player) && Math.abs(primary.driveSpeed()) < .001,
                    "the detached consist drove from its own pilot station while the unoccupied lead settled");
            pass();
        }
    }

    private static void splitTick(ServerLevel world) {
        var owned = splitVehicles(world);
        if (owned.isEmpty() || owned.stream().anyMatch(craft -> !craft.admitted() || NativeVehicleTransfer.escrowed(craft))) return;
        if (phase().equals("split-assemble")) {
            require(owned.size() == 1, "ordinary assembly produced one joined actor");
            var craft = owned.getFirst();
            require(NativeVehicleCouplings.attached(craft.snapshot(), HEAD)
                    && controllers(craft) == 2 && craft.pilotSeat().equals(new BlockPos(-1,0,0)), "primary station selected across the locked joint");
            for (int x = -3; x <= 11; x++) for (int z = -3; z <= 4; z++)
                world.setBlockAndUpdate(ROOT.offset(x,-1,z), Blocks.STONE.defaultBlockState());
            craft.setPos(ROOT.getX()+.5,ROOT.getY(),ROOT.getZ()+.5);
            craft.setOnGround(true);
            craft.getPersistentData().putUUID("CouplerOriginal", craft.getUUID());
            if (bentSplit()) prepareBentSplit(craft);
            pass();
            return;
        }
        if (splitStage == 0) {
            require(owned.size()==1, "cold rollback restored exactly one joined actor");
            initial=owned.getFirst();
            require(initial.getUUID().equals(initial.getPersistentData().getUUID("CouplerOriginal"))
                    && NativeVehicleCouplings.attached(initial.snapshot(),HEAD) && controllers(initial)==2,
                    "cold rollback kept the original identity and locked pair");
            checkCargo(initial,PRIMARY_BARREL.subtract(ROOT),new ItemStack(Items.DIAMOND));
            checkCargo(initial,BARREL,cargo());
            if (bentSplit()) {
                require(initial.bodyCount() == 2 && Math.abs(initial.bodyTransform(1, 1).angle() - 27) < .01,
                        "cold rollback retains the exact nonzero articulated pose");
                var target = initial.toWorld(HEAD);
                player.teleportTo(target.x, ROOT.getY(), target.z + 2.4);
            }
            splitStage=1;
            player.displayClientMessage(Component.literal("Rigid split rollback recovered"),true);
            return;
        }
        if (splitStage == 1 && owned.size() == 2) {
            checkSplit(world,owned);
            require(initial.isRemoved(),"retired original before admission");
            if (bentSplit()) {
                pass();
                return;
            }
            primary=atAnchor(owned,ROOT);
            secondary=atAnchor(owned,SECOND);
            startPrimary=primary.position();
            startSecondary=secondary.position();
            moveToSeat(primary);
            splitStage=2;
        }
        if (splitStage == 2 && primary.position().distanceToSqr(startPrimary) > .4) {
            require(player.getVehicle()==primary && primary.isPilot(player)
                    && secondary.position().distanceToSqr(startSecondary)<.002,
                    "primary drove from its station while detached vehicle stayed stopped");
            player.stopRiding();
            moveToSeat(secondary);
            splitStage=3;
        }
        if (splitStage == 3 && secondary.position().distanceToSqr(startSecondary) > .4) {
            require(player.getVehicle()==secondary && secondary.isPilot(player),
                    "detached vehicle drove from its own station");
            player.stopRiding();
            checkSplit(world,owned);
            pass();
        }
    }

    private static void prepareBentSplit(NativeGroundVehicle craft) {
        require(craft.bodyCount() == 2, "articulated assembly has both controlled bodies");
        var entity = craft.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var rotation = new net.minecraft.nbt.ListTag();
        rotation.add(net.minecraft.nbt.FloatTag.valueOf(13.5F));
        rotation.add(net.minecraft.nbt.FloatTag.valueOf(0));
        entity.put("Rotation", rotation);
        var pose = new net.minecraft.nbt.CompoundTag();
        pose.putInt("Version", 1);
        var rows = new net.minecraft.nbt.ListTag();
        var joint = new net.minecraft.nbt.CompoundTag();
        joint.putLong("Parent", HEAD.asLong());
        joint.putLong("Child", MATE.asLong());
        joint.putDouble("Yaw", -27);
        joint.putDouble("Pitch", 0);
        rows.add(joint);
        pose.put("Joints", rows);
        entity.getCompound("Vehicle").put(NativeVehicleArticulation.POSE, pose);
        craft.load(entity);
        require(craft.admitted() && Math.abs(craft.bodyTransform(1, 1).angle() - 27) < .01,
                "seeded noncardinal yaw and exact saved articulated pose");
    }

    private static void moveToSeat(NativeGroundVehicle craft) {
        moveToSeat(craft, 2.2);
    }

    private static void moveToSeat(NativeGroundVehicle craft, double approach) {
        var seat=craft.toWorld(craft.pilotSeat());
        player.teleportTo(seat.x,ROOT.getY(),seat.z+approach);
    }

    private static long controllers(NativeGroundVehicle craft) {
        return craft.snapshot().cells().stream().filter(raw -> raw.state.is(NativeVehicleBindings.CONTROLLER)).count();
    }

    private static void checkSplit(ServerLevel world, java.util.List<NativeGroundVehicle> owned) {
        var first=atAnchor(owned,ROOT);
        var second=atAnchor(owned,SECOND);
        if (bentSplit()) {
            require(first.bodyCount() == 1 && second.bodyCount() == 1
                    && Math.abs(first.getYRot() - 13.5) < .01 && Math.abs(second.getYRot() + 13.5) < .01,
                    "detached section preserves its own heading and releases only the selected joint");
            double angle = Math.toRadians(13.5);
            var controller = new Vec3(ROOT.getX() + .5 + 8 * Math.cos(angle), ROOT.getY(),
                    ROOT.getZ() + .5 + (2.5 - 5.5) * Math.sin(angle));
            require(second.position().distanceTo(controller) < .001,
                    "separate actor keeps its fractional posed controller position: " + second.position());
        }
        require(controllers(first)==1 && controllers(second)==1 && first.owner().equals(second.owner())
                && !first.getUUID().equals(second.getUUID()),"distinct controllers and actor identities retain the same owner");
        require(first.pilotSeat().equals(new BlockPos(-1,0,0)) && second.pilotSeat().equals(new BlockPos(1,0,0)),
                "two separately rooted pilot stations");
        require(!first.getPersistentData().getUUID("CouplerOriginal").equals(first.getUUID())
                && !second.getPersistentData().contains("CouplerOriginal"),"source actor metadata retained exactly once");
        require(!NativeVehicleCouplings.attached(first.snapshot(),HEAD)
                && !NativeVehicleCouplings.attached(second.snapshot(),MATE.subtract(SECOND.subtract(ROOT))),"both Couplers opened");
        require(world.isEmptyBlock(ROOT)&&world.isEmptyBlock(SECOND)&&world.isEmptyBlock(ROOT.offset(BARREL))
                && world.isEmptyBlock(PRIMARY_BARREL),"no terrain acquired a copy of either hull or cargo");
        require(!new net.minecraft.world.level.ChunkPos(ROOT).equals(new net.minecraft.world.level.ChunkPos(SECOND)),
                "split transaction checkpoint spans two entity chunks");
        checkCargo(first,PRIMARY_BARREL.subtract(ROOT),new ItemStack(Items.DIAMOND));
        checkCargo(second,BARREL.subtract(SECOND.subtract(ROOT)),cargo());
    }

    private static void checkCargo(NativeGroundVehicle craft, BlockPos pos, ItemStack expected) {
        var cell=craft.snapshot().cells().stream().filter(raw->raw.pos.equals(pos)).findFirst().orElseThrow();
        var tags=cell.tile().getList("Items",net.minecraft.nbt.Tag.TAG_COMPOUND);
        require(tags.size()==1 && tags.getCompound(0).getByte("Slot")==6
                && ItemStack.matches(ItemStack.parseOptional(craft.level().registryAccess(),tags.getCompound(0)),expected),
                "exact single cargo owner and stack at " + pos);
    }

    private static void pass() {
        complete=true;
        System.out.println("[vandorlabs][vehicle-coupler-player] server PASS "+phase());
        player.displayClientMessage(Component.literal("Coupler fixture complete"),true);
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
