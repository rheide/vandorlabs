package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.canopy.NativeCanopyControl;
import com.vandorlabs.neoforge.canopy.NativeCanopyEntity;
import com.vandorlabs.neoforge.canopy.NativeCanopyFootprint;
import com.vandorlabs.neoforge.canopy.NativeCanopyLifecycle;
import com.vandorlabs.neoforge.canopy.NativeCanopyRegistrations;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.landing.NativeLandingBindings;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="vandorlabs")
public final class NativeVehiclePlayerFixture {
    public static final BlockPos ROOT=new BlockPos(8,67,8);
    public static final BlockPos CANOPY=new BlockPos(1,1,0);
    public static final BlockPos CANOPY_READY=ROOT.west(4).above();
    private static int expectedCanopyCells;
    private static NativeGroundVehicle craft;
    private static ServerPlayer actor;
    private static boolean drove,rode,positioned,finished;
    private static Vec3 origin;
    private static BlockPos landing;
    public static final BlockPos NOSE_WHEEL = new BlockPos(-1, -1, -4);
    public static final BlockPos LEFT_MAIN = new BlockPos(-1, -1, 4);
    public static final BlockPos RIGHT_MAIN = new BlockPos(3, -1, 4);
    private static Vec3 previousAxle;
    private static float previousYaw;
    private static double axleTravel, axleSlip, centreSlip;

    public static boolean enabled() {return Boolean.getBoolean("vandorlabs.vehiclePlayerChecks");}

    public static boolean taxiAxles() { return Boolean.getBoolean("vandorlabs.vehicleTaxiAxles"); }

    public static boolean canopies() { return System.getProperty("vandorlabs.vehicleCanopies") != null; }

    public static boolean canopyOpen() { return "open".equals(System.getProperty("vandorlabs.vehicleCanopies")); }

    private static boolean rearPilot() { return canopies() && !canopyOpen(); }

    public static int canopyColumns() { return rearPilot() ? 3 : 2; }

    public static boolean matchesCells(int count) {
        if (canopies()) return canopyOpen() ? count >= 11 && count <= 15 : count == 26;
        return count == (taxiAxles() ? 33 : 9);
    }

    public static boolean emergency() { return Boolean.getBoolean("vandorlabs.vehicleEmergencyPark"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor=player;
        var level=player.serverLevel();
        require(level.getRecipeManager().byKey(ResourceLocation.parse("vandorlabs:vehicle_controller")).isPresent(),"Controller crafting recipe");
        var top=Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);
        int roadLeft = taxiAxles() ? -22 : -6, roadRight = taxiAxles() ? 22 : 8;
        for (int x=roadLeft;x<=roadRight;x++) for(int z=-24;z<=24;z++) {
            level.setBlockAndUpdate(ROOT.offset(x,-2,z),Blocks.STONE.defaultBlockState());
            for(int y=-1;y<=2;y++) level.setBlockAndUpdate(ROOT.offset(x,y,z),Blocks.AIR.defaultBlockState());
        }
        int deckFront = taxiAxles() ? -4 : 0, deckBack = taxiAxles() ? 4 : rearPilot() ? 2 : 1;
        int deckWidth = rearPilot() ? 4 : 3;
        for (int x=0;x<deckWidth;x++) for (int z=deckFront;z<=deckBack;z++) level.setBlockAndUpdate(ROOT.offset(x,-1,z),top);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        if (taxiAxles()) player.teleportTo(ROOT.getX() - 1.75, ROOT.getY() - 1, ROOT.getZ() + .5);
        else player.teleportTo(ROOT.getX()+1.5,ROOT.getY()-1,ROOT.getZ()-1.7);
        player.setYRot(0);
        place(player,ROOT,new ItemStack(NativeVehicleBindings.CONTROLLER));
        var pilot = rearPilot() ? ROOT.east(2).south(2) : ROOT.east();
        if (!rearPilot()) place(player, pilot, new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)));
        require(level.getBlockEntity(ROOT) instanceof NativeVehicleControllerEntity tile && player.getUUID().equals(tile.ownerId()),"placed Controller records owner");
        if (canopies()) {
            level.setBlockAndUpdate(ROOT.east(2), Blocks.STONE.defaultBlockState());
            if (rearPilot()) {
                level.setBlockAndUpdate(ROOT.east(), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(ROOT.east(3), Blocks.STONE.defaultBlockState());
            }
            for (int column = 1; column <= canopyColumns(); column++) {
                var stack = new ItemStack(NativeCanopyRegistrations.ITEMS.get("long_canopy").get());
                var data = new CompoundTag();
                data.putInt("CanopyMaterial", -26);
                data.putInt("CanopyAngle", 3);
                data.putInt("CanopyTint", 0);
                data.putIntArray("CanopyChannels", new int[]{71, 172});
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
                var target = ROOT.east(column).above();
                if (column == 1 && !rearPilot()) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
                    require(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                            "replace the shared upper reservation through the canopy item");
                } else place(player, target, stack);
            }
            var canopy = NativeCanopyLifecycle.at(level, ROOT.offset(CANOPY));
            require(canopy != null && canopy.width() == canopyColumns() && canopy.links().pair().equals(canopy.getBlockPos()),
                    "joined width over the real Pilot upper cell");
            if (canopyOpen()) require(NativeCanopyControl.toggle(canopy), "open the real joined canopy before capture");
        }
        if (rearPilot()) place(player, pilot, new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)));
        require(!level.isEmptyBlock(pilot.above()), "Pilot Seat upper cell formed or shared");
        if (taxiAxles()) {
            placeWheel(player, NOSE_WHEEL, Direction.WEST);
            placeWheel(player, LEFT_MAIN, Direction.WEST);
            placeWheel(player, RIGHT_MAIN, Direction.EAST);
        }
        player.getInventory().selected=0;
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        player.getInventory().setItem(1,new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
        player.inventoryMenu.broadcastChanges();
    }

    private static void place(ServerPlayer player,BlockPos pos,ItemStack item) {
        player.setItemInHand(InteractionHand.MAIN_HAND,item);
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos),Direction.UP,pos.below(),false);
        require(item.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction(),"normal item placement at "+pos);
    }

    private static void placeWheel(ServerPlayer player, BlockPos local, Direction face) {
        var pos = ROOT.offset(local);
        var support = pos.relative(face.getOpposite());
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, support, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(NativeLandingBindings.ITEMS.get("wheel_small")));
        require(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "placed side wheel " + pos + " against the slab");
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!enabled() || actor==null || finished) return;
        var world=actor.serverLevel();
        if (canopies() && expectedCanopyCells == 0) {
            var canopy = NativeCanopyLifecycle.at(world, ROOT.offset(CANOPY));
            require(canopy != null, "joined canopy keeps the Pilot upper cell");
            if (canopy.links().progress() != (canopyOpen() ? 1 : 0)) return;
            int released = 0;
            for (int column = 0; column < canopyColumns(); column++)
                released += canopyMember(canopy, column).links().released().size();
            expectedCanopyCells = (rearPilot() ? 26 : 15) - released;
            require(matchesCells(expectedCanopyCells), "settled canopy footprint count " + expectedCanopyCells);
            world.setBlockAndUpdate(CANOPY_READY, Blocks.LIME_WOOL.defaultBlockState());
        }
        if (craft==null) {
            var nearby=world.getEntitiesOfClass(NativeGroundVehicle.class,new AABB(ROOT).inflate(12));
            if (nearby.size()==1 && nearby.get(0).admitted() && !NativeVehicleTransfer.escrowed(nearby.get(0))) {
                craft=nearby.get(0); origin=craft.position();
                if (taxiAxles()) actor.teleportTo(ROOT.getX() + 3.6, ROOT.getY() - 1, ROOT.getZ() + .5);
                if (rearPilot()) actor.teleportTo(ROOT.getX() + 2.5, ROOT.getY() - 1, ROOT.getZ() + 5);
                require(matchesCells(craft.snapshot().cells().size()), "complete deck, controller and Pilot Seat");
                if (canopies()) verifyCarried();
                previousYaw = craft.getYRot();
            }
            return;
        }
        if (taxiAxles()) {
            measureTaxi();
            return;
        }
        if (actor.getVehicle()==craft) {
            rode=true;
            if (craft.position().subtract(origin).horizontalDistanceSqr()>=1) drove=true;
        } else if (rode && drove && !positioned && craft.canPark()) {
            require(actor.isAlive() && actor.position().distanceToSqr(craft.position())<36,
                "ordinary dismount lands beside the vehicle within Controller reach");
            landing=NativeVehicleTransfer.anchor(craft); positioned=true;
            if (rearPilot()) actor.teleportTo(craft.getX() - 2, ROOT.getY() - 1, craft.getZ());
            if (emergency()) {
                require(!craft.mayEmergencyPark(actor), "Survival owner cannot trigger emergency parking");
                actor.setGameMode(GameType.CREATIVE);
                var foreign = net.neoforged.neoforge.common.util.FakePlayerFactory.get(world,
                    new com.mojang.authlib.GameProfile(new java.util.UUID(0, 8903), "AnotherPilot"));
                foreign.setPos(actor.position());
                foreign.setGameMode(GameType.CREATIVE);
                foreign.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
                require(!craft.mayEmergencyPark(foreign), "a different Creative player cannot emergency park the hull");
            }
        }
        if (craft.isRemoved() && positioned && landing!=null) {
            for(BlockPos pos:BlockPos.betweenClosed(landing.offset(-2,-2,-2),landing.offset(2,2,2))) {
                if(world.getBlockEntity(pos) instanceof NativeVehicleControllerEntity tile && actor.getUUID().equals(tile.ownerId())) {
                    if (canopies()) {
                        if (NativeTransferHolds.reserved(world, pos)) return;
                        verifyParked(pos);
                    }
                    finished=true;
                    System.out.println("[vandorlabs][vehicle-player] server PASS saved-owner assembly board drive brake park");
                    break;
                }
            }
        }
    }

    private static void verifyCarried() {
        var snapshot = craft.snapshot();
        require(snapshot.cells().size() == expectedCanopyCells, "complete captured canopy footprint");
        var appearance = NativeVehicleCanopies.owners(snapshot);
        require(appearance.size() == 1 && appearance.containsKey(CANOPY), "one linked draw owner in the captured hull");
        var canopy = appearance.get(CANOPY);
        require(canopy.canopy().width() == canopyColumns() && canopy.canopy().settings().data().material == -26
                && canopy.progress() == (canopyOpen() ? 1 : 0), "captured windshield width, material and pose");
        var saved = new CompoundTag();
        require(craft.save(saved), "write complete carried canopy to entity NBT");
        var loaded = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, craft.level());
        loaded.load(saved);
        require(loaded.snapshot() != null && loaded.snapshot().write().equals(snapshot.write()),
                "read joined windshield settings and pose from a fresh entity");
        verifyParkingClearance(snapshot);
        for (var rotation : Rotation.values()) {
            var offset = ROOT.offset(8, 6, 11);
            var turned = NativeVehicleStructure.translate(snapshot, BlockPos.ZERO, rotation);
            NativeVehicleStructure.validate(turned, craft.pilotSeat().rotate(rotation), rotation.rotate(craft.facing()), actor.registryAccess());
            var moved = NativeVehicleStructure.translate(snapshot, offset, rotation);
            var owners = NativeVehicleCanopies.owners(moved);
            require(owners.size() == 1 && owners.containsKey(offset.offset(CANOPY.rotate(rotation))),
                    "each cardinal turn moves canopy and pilot together");
        }
    }

    private static void verifyParkingClearance(NativeTransferSnapshot snapshot) {
        var world = actor.serverLevel();
        var candidate = NativeVehicleStructure.translate(snapshot, ROOT.offset(3, 8, 0), Rotation.CLOCKWISE_90);
        NativeVehicleCanopies.requireClearParking(world, candidate);
        var occupied = new HashSet<BlockPos>();
        for (var cell : candidate.cells()) occupied.add(cell.pos);
        for (var local : NativeVehicleCanopies.collision(NativeVehicleCanopies.owners(candidate))) {
            var box = local.move(.5, 0, .5).deflate(1e-6);
            for (var pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
                if (occupied.contains(pos) || !world.isEmptyBlock(pos) || !new AABB(pos).intersects(box)) continue;
                world.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                try {
                    NativeVehicleCanopies.requireClearParking(world, candidate);
                } catch (IllegalArgumentException rejected) {
                    require(rejected.getMessage().contains("canopy overhang"), "obstructed canopy parking reports the overhang");
                    return;
                } finally {
                    world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
                throw new IllegalStateException("Parking accepted terrain in the rotated canopy overhang");
            }
        }
        require(!canopyOpen(), "open canopy has a physical overhang beyond reserved cells");
    }

    private static NativeCanopyEntity canopyMember(NativeCanopyEntity canopy, int column) {
        var member = NativeCanopyLifecycle.at(canopy.getLevel(), canopy.getBlockPos().relative(canopy.facing().getClockWise(), column));
        require(member != null && canopy.getBlockPos().equals(member.links().pair()), "counterpart points at the paired root");
        return member;
    }

    private static void verifyParked(BlockPos pos) {
        var world = actor.serverLevel();
        var canopy = NativeCanopyLifecycle.at(world, pos.offset(CANOPY));
        require(canopy != null && canopy.width() == canopyColumns() && canopy.links().open() == canopyOpen()
                && canopy.links().progress() == (canopyOpen() ? 1 : 0) && canopy.settings().data().material == -26,
                "parked canopy retains translated pose, join and HUD settings at " + pos);
        for (int column = 0; column < canopy.width(); column++) {
            var member = canopyMember(canopy, column);
            var cells = NativeCanopyFootprint.cells(member.kind(), member.getBlockPos(), member.facing(), member.settings(), member.links());
            for (int i = 0; i < cells.size(); i++) {
                var at = cells.get(i);
                if (member.links().released().contains(i)) require(world.isEmptyBlock(at), "parked released helper stays empty");
                else {
                    var helper = NativeCanopyLifecycle.at(world, at);
                    require(helper != null && member.getBlockPos().equals(helper.links().anchor()), "parked helper points at its moved constituent");
                }
            }
        }
        require(NativeCanopyLifecycle.at(world, ROOT.offset(CANOPY)) == null, "source canopy did not duplicate");
        System.out.println("[vandorlabs][vehicle-player] joined canopy pose, reservation and entity NBT checks passed");
    }

    private static void measureTaxi() {
        if (actor.getVehicle() != craft || !craft.onGround()) return;
        var axle = craft.position().add(craft.rotateLocalDirection(new Vec3(0, 0, 4), craft.getYRot(), 0));
        var forward = craft.rotateLocalDirection(Vec3.atLowerCornerOf(craft.facing().getNormal()), craft.getYRot(), 0);
        if (previousAxle != null && Math.abs(craft.wheelSteering(NOSE_WHEEL)) > 1) {
            var travel = axle.subtract(previousAxle);
            axleTravel += travel.horizontalDistance();
            axleSlip += Math.abs(travel.x * forward.z - travel.z * forward.x);
            var movement = craft.getDeltaMovement();
            centreSlip += Math.abs(movement.x * forward.z - movement.z * forward.x);
            require(craft.wheelSteering(LEFT_MAIN) == 0 && craft.wheelSteering(RIGHT_MAIN) == 0,
                    "fixed main wheels stay straight");
        }
        previousAxle = axle;
        if (Math.abs(craft.getYRot() - previousYaw) < 45 || axleTravel < 4) return;
        require(axleSlip / axleTravel < .015 && centreSlip / axleTravel > .05,
                "main axle rolls without side-slip through a turn: " + axleSlip + "/" + axleTravel
                        + " (centre slip " + centreSlip + ")");
        finished = true;
        actor.sendSystemMessage(net.minecraft.network.chat.Component.literal("Taxi axle check passed"));
        System.out.println("[vandorlabs][vehicle-player] server PASS tricycle rolls about the fixed main axle, slip="
                + axleSlip + "/" + axleTravel + " (centre slip " + centreSlip + ")");
    }

    public static void require(boolean value,String detail){if(!value)throw new IllegalStateException("Vehicle player: "+detail);}
    private NativeVehiclePlayerFixture(){}
}
