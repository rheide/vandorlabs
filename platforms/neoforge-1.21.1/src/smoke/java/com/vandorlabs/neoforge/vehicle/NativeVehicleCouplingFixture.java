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
    public static final BlockPos SECOND = ROOT.east(8);
    private static final BlockPos PRIMARY_BARREL = ROOT.south();
    public static final UUID RECEIPT = new UUID(0, 4930);
    private static ServerPlayer player;
    private static NativeGroundVehicle initial, stale;
    private static int obstructedFor;
    private static boolean complete;
    private static int splitStage;
    private static NativeGroundVehicle primary, secondary;
    private static Vec3 startPrimary, startSecondary;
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
    public static boolean bentSplit() { return Boolean.getBoolean("vandorlabs.vehicleCouplerBentSplit"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (phase().isEmpty() || !(event.getEntity() instanceof ServerPlayer actor)) return;
        player = actor;
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        var world = player.serverLevel();
        if (phase().equals("attach") || phase().equals("split-assemble")) {
            for (int x = -3; x <= (splitPhase() ? 11 : 6); x++) for (int z = -3; z <= 4; z++) {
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
            if (splitPhase()) {
                for (int x = 5; x < 8; x++) world.setBlockAndUpdate(ROOT.east(x), Blocks.STONE.defaultBlockState());
                place(new ItemStack(NativeVehicleBindings.CONTROLLER), SECOND);
                place(new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)), SECOND.east());
                world.setBlockAndUpdate(PRIMARY_BARREL, Blocks.BARREL.defaultBlockState());
                var firstCargo = (BarrelBlockEntity) world.getBlockEntity(PRIMARY_BARREL);
                firstCargo.setItem(6, new ItemStack(Items.DIAMOND));
                firstCargo.setChanged();
                for (var at : new BlockPos[]{ROOT.offset(HEAD), ROOT.offset(MATE)}) {
                    var tile = world.getBlockEntity(at);
                    var data = com.vandorlabs.neoforge.coupler.NativeCouplerEntity.manualState(
                            tile.saveWithFullMetadata(world.registryAccess()), true);
                    if (bentSplit()) data.putBoolean(com.vandorlabs.neoforge.coupler.NativeCouplerEntity.ARTICULATION, true);
                    world.setBlockAndUpdate(at, tile.getBlockState().setValue(NativeCouplerBlock.LOCKED, true));
                    world.getBlockEntity(at).loadWithComponents(data, world.registryAccess());
                }
            }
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
        player.teleportTo(ROOT.getX() + 2.45, splitPhase() ? ROOT.getY() : ROOT.getY() - 1,
                ROOT.getZ() + (splitPhase() ? 2.8 : 2.4));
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

    private static java.util.List<NativeGroundVehicle> splitVehicles(ServerLevel world) {
        return world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(14));
    }

    private static NativeGroundVehicle atAnchor(java.util.List<NativeGroundVehicle> vehicles, BlockPos anchor) {
        return vehicles.stream().filter(craft -> NativeVehicleTransfer.anchor(craft).getX() == anchor.getX()).findFirst().orElseThrow();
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
        var seat=craft.toWorld(craft.pilotSeat());
        player.teleportTo(seat.x,ROOT.getY(),seat.z+2.2);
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
