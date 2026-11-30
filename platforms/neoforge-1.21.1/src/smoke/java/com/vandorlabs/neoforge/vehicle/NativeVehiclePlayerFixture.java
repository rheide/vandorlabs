package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.landing.NativeLandingBindings;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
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

    public static int expectedCells() { return taxiAxles() ? 33 : 9; }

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
        int deckFront = taxiAxles() ? -4 : 0, deckBack = taxiAxles() ? 4 : 1;
        for (int x=0;x<3;x++) for (int z=deckFront;z<=deckBack;z++) level.setBlockAndUpdate(ROOT.offset(x,-1,z),top);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        if (taxiAxles()) player.teleportTo(ROOT.getX() - 1.75, ROOT.getY() - 1, ROOT.getZ() + .5);
        else player.teleportTo(ROOT.getX()+1.5,ROOT.getY()-1,ROOT.getZ()-1.7);
        player.setYRot(0);
        place(player,ROOT,new ItemStack(NativeVehicleBindings.CONTROLLER));
        place(player,ROOT.east(),new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)));
        require(level.getBlockEntity(ROOT) instanceof NativeVehicleControllerEntity tile && player.getUUID().equals(tile.ownerId()),"placed Controller records owner");
        require(!level.isEmptyBlock(ROOT.east().above()),"Pilot Seat backrest formed");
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
        if (craft==null) {
            var nearby=world.getEntitiesOfClass(NativeGroundVehicle.class,new AABB(ROOT).inflate(12));
            if (nearby.size()==1 && nearby.get(0).admitted() && !NativeVehicleTransfer.escrowed(nearby.get(0))) {
                craft=nearby.get(0); origin=craft.position();
                if (taxiAxles()) actor.teleportTo(ROOT.getX() + 3.6, ROOT.getY() - 1, ROOT.getZ() + .5);
                require(craft.snapshot().cells().size()==expectedCells(), "complete deck, controller and Pilot Seat");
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
                    finished=true;
                    System.out.println("[vandorlabs][vehicle-player] server PASS saved-owner assembly board drive brake park");
                    break;
                }
            }
        }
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
