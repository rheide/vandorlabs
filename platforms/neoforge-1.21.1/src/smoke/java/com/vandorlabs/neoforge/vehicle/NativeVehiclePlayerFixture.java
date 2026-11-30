package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.copier.NativeBlueprintDesign;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity;
import com.vandorlabs.neoforge.credentials.NativeReaderRegistrations;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.neoforge.canopy.NativeCanopyControl;
import com.vandorlabs.neoforge.canopy.NativeCanopyEntity;
import com.vandorlabs.neoforge.canopy.NativeCanopyFootprint;
import com.vandorlabs.neoforge.canopy.NativeCanopyLifecycle;
import com.vandorlabs.neoforge.canopy.NativeCanopyRegistrations;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.landing.NativeLandingBindings;
import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.neoforge.rack.NativeRackEntity;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.waypoint.NativeWaypointEntity;
import com.vandorlabs.neoforge.waypoint.NativeWaypointSettings;
import com.vandorlabs.rack.AutopilotModuleSettings;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.screen.NativeScreenRegistrations;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.neoforge.turntable.NativeTurntableTaxiFixture;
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
    public static final BlockPos CHIP_MOUNT=ROOT.west();
    public static final String CHIP_NAME="Switchback Survey Ship";
    private static boolean chipAuthored;
    public static final BlockPos CANOPY=new BlockPos(1,1,0);
    public static final BlockPos NAV_RACK = new BlockPos(2,0,0);
    public static final BlockPos NAV_SCREEN = new BlockPos(1,1,1);
    public static final BlockPos NAV_WAYPOINT = ROOT.offset(2,-2,-3);
    public static final BlockPos NAV_DESTINATION = ROOT.offset(8,-2,-5);
    private static final BlockPos STAIR_DESTINATION = ROOT.offset(8,-2,-9);
    private static int staircaseSamples;
    private static double minimumStairYaw = Double.POSITIVE_INFINITY, maximumStairYaw = Double.NEGATIVE_INFINITY;
    public static final BlockPos SECOND_WAYPOINT = ROOT.offset(5,-2,-5);
    private static final int REDSTONE_DELAY = 42, DIRECT_DELAY = 24;
    private static final NativeWaypointSettings REDSTONE = new NativeWaypointSettings(true, false, REDSTONE_DELAY, ChannelList.of(87));
    private static final NativeWaypointSettings DIRECT = new NativeWaypointSettings(true, true, DIRECT_DELAY, ChannelList.of(88));
    private static final NativeWaypointSettings HOVER_REDSTONE = new NativeWaypointSettings(true, false, REDSTONE_DELAY,
            ChannelList.of(87), NativeWaypointSettings.HOVER, NativeWaypointSettings.HOVER, 5);
    private static final NativeWaypointSettings HOVER_DIRECT = new NativeWaypointSettings(true, true, DIRECT_DELAY,
            ChannelList.of(88), NativeWaypointSettings.HOVER, NativeWaypointSettings.TAXI, 3);
    private static final NativeWaypointSettings BLOCK_REDSTONE = new NativeWaypointSettings(true, false, REDSTONE_DELAY,
            ChannelList.of(87), NativeWaypointSettings.BLOCK, NativeWaypointSettings.TAXI, 0);
    private static int waypointEditors, arrivals, pulses;
    private static BlockPos waypointParkingRoot;
    private static boolean parkedRouteSaved, autoAssembled;
    private static java.util.UUID originalCraft;
    private static boolean witnessedHoverLeg, witnessedLanding;
    private static long stoppedAt = -1, pulsedAt = -1;
    private static boolean firstWaypoint, leftWaypointEarly;
    public static final BlockPos CANOPY_READY=ROOT.west(4).above();
    private static int expectedCanopyCells;
    private static NativeGroundVehicle craft;
    private static ServerPlayer actor;
    public static final int COCKPIT_TOGGLE=78528, COCKPIT_THROTTLE=78529;
    private static boolean drove,rode,positioned,finished,controlsPassed;
    private static boolean chairStayedMounted, interruptedParking;
    public static final String PARK_FAULT = "Occupied parking fixture interrupted after the first cell";
    private static int detents;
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

    public static boolean autonavigation() { return Boolean.getBoolean("vandorlabs.vehicleAutonavigation"); }

    public static boolean waypointControls() { return Boolean.getBoolean("vandorlabs.waypointControls"); }

    public static boolean waypointHover() { return Boolean.getBoolean("vandorlabs.waypointHover"); }

    public static boolean waypointBlock() { return Boolean.getBoolean("vandorlabs.waypointBlock"); }

    static boolean waypointStaircase() { return Boolean.getBoolean("vandorlabs.waypointStaircase"); }

    public static boolean vehicleChip() { return Boolean.getBoolean("vandorlabs.vehicleChipWrite"); }

    public static boolean canopies() { return System.getProperty("vandorlabs.vehicleCanopies") != null; }

    public static String mainCanopyHud() { return System.getProperty("vandorlabs.vehicleMainCanopyHud", ""); }

    public static BlockPos mainHudPos() { return mainCanopyHud().equals("canopy") ? new BlockPos(1, 1, -1) : new BlockPos(0, 1, -3); }

    public static int mainHudMaterial() { return mainCanopyHud().equals("canopy") ? -25 : -26; }

    public static boolean canopyOpen() { return "open".equals(System.getProperty("vandorlabs.vehicleCanopies")); }

    private static boolean rearPilot() { return canopies() && !canopyOpen(); }

    public static int canopyColumns() { return rearPilot() ? 3 : 2; }

    public static boolean vanillaGlass() { return Boolean.getBoolean("vandorlabs.vehicleVanillaGlass"); }

    private static java.util.Map<BlockPos, net.minecraft.world.level.block.Block> glassHull() {
        return java.util.Map.of(new BlockPos(2, 0, 0), Blocks.GLASS, new BlockPos(2, 0, 1), Blocks.RED_STAINED_GLASS,
                new BlockPos(2, 1, 1), Blocks.TINTED_GLASS);
    }

    public static boolean matchesCells(int count) {
        if (canopies()) return canopyOpen() ? count >= 11 && count <= 15 : count == 26;
        if (!mainCanopyHud().isEmpty()) return count >= 10 && count <= 25;
        if (taxiAxles()) return count == 33;
        if (NativeTurntableTaxiFixture.enabled()) return count == 11;
        if (autonavigation()) return count == (waypointHover() ? 16 : 12);
        if (vanillaGlass()) return count == 12;
        if (cockpitSeat()) return count == (withdrawnCockpit() ? 22 : 18);
        return count == (advancedSeat() ? 11 : 9);
    }

    public static boolean advancedSeat() { return Boolean.getBoolean("vandorlabs.vehicleAdvancedSeat"); }

    public static boolean cockpitSeat() {return System.getProperty("vandorlabs.vehicleCockpitSeat")!=null;}
    public static boolean cockpitControls() {return Boolean.getBoolean("vandorlabs.vehicleCockpitControls");}
    public static boolean withdrawnCockpit() {return "withdrawn".equals(System.getProperty("vandorlabs.vehicleCockpitSeat"));}
    public static boolean authoredSeat() {return advancedSeat()||cockpitSeat();}
    private static BlockPos authoredAnchor() {return cockpitSeat()?ROOT.east().south(2):ROOT.east(2).south();}

    public static boolean occupiedSeats() { return Boolean.getBoolean("vandorlabs.vehicleOccupiedSeats"); }

    public static boolean emergency() { return Boolean.getBoolean("vandorlabs.vehicleEmergencyPark"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor=player;
        if (occupiedSeats()) {
            com.vandorlabs.neoforge.transfer.NativeBuilderJournalFault.set((stage, header, index) -> {
                if (!interruptedParking && drove && stage.equals("after-cell")
                        && header.family().getPath().equals("vehicle_transfer")) {
                    interruptedParking = true;
                    throw new IllegalStateException(PARK_FAULT);
                }
            });
        }
        var level=player.serverLevel();
        require(level.getRecipeManager().byKey(ResourceLocation.parse("vandorlabs:vehicle_controller")).isPresent(),"Controller crafting recipe");
        var top=Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);
        int roadLeft = taxiAxles() ? -22 : -6, roadRight = taxiAxles() ? 22 : autonavigation() ? 15 : 8;
        for (int x=roadLeft;x<=roadRight;x++) for(int z=-24;z<=24;z++) {
            level.setBlockAndUpdate(ROOT.offset(x,-2,z),Blocks.STONE.defaultBlockState());
            for(int y=-1;y<=2;y++) level.setBlockAndUpdate(ROOT.offset(x,y,z),Blocks.AIR.defaultBlockState());
        }
        int deckFront=taxiAxles()?-4:0,deckBack=taxiAxles()?4:rearPilot()||cockpitSeat()?2:1;
        int deckWidth = rearPilot() ? 4 : 3;
        for (int x=0;x<deckWidth;x++) for (int z=deckFront;z<=deckBack;z++) level.setBlockAndUpdate(ROOT.offset(x,-1,z),top);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        if (taxiAxles()) player.teleportTo(ROOT.getX() - 1.75, ROOT.getY() - 1, ROOT.getZ() + .5);
        else player.teleportTo(ROOT.getX()+1.5,ROOT.getY()-1,ROOT.getZ()-1.7);
        player.setYRot(0);
        place(player,ROOT,new ItemStack(NativeVehicleBindings.CONTROLLER));
        var pilot = rearPilot() ? ROOT.east(2).south(2) : authoredSeat() ? authoredAnchor() : ROOT.east();
        if (mainCanopyHud().equals("canopy")) {
            // Recess the seat by one block while keeping its road support separate from the hull.
            pilot = pilot.below();
            level.setBlockAndUpdate(pilot, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pilot.below(), Blocks.STONE_SLAB.defaultBlockState());
        }
        if(cockpitSeat())player.setYRot(180);
        if(!rearPilot())place(player,pilot,new ItemStack(NativeSeatBindings.ITEMS.get(
                cockpitSeat()?NativeSeatKind.COCKPIT:advancedSeat()?NativeSeatKind.ADVANCED:NativeSeatKind.PILOT)));
        if(cockpitSeat()){
            var owner=NativeSeatBlock.owner(level,pilot);
            require(owner!=null&&owner.cockpitTouch().configure(2,new com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit(
                    com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit.BLACK,1,1,0,com.vandorlabs.redstone.ChannelList.of(78526))),"configure Cockpit monitor artwork and channels");
            if(cockpitControls()){
                var toggle=new com.vandorlabs.neoforge.screen.NativeScreenRowEdit.Row("BUS ON",
                        com.vandorlabs.redstone.ChannelList.of(COCKPIT_TOGGLE),false,false,5,15);
                var readout=new com.vandorlabs.neoforge.screen.NativeScreenRowEdit.Row("THROTTLE",
                        com.vandorlabs.redstone.ChannelList.of(COCKPIT_THROTTLE),false,false,5,15,true);
                require(owner.cockpitTouch().configure(0,new com.vandorlabs.neoforge.screen.NativeScreenRowEdit("TAXI CONTROLS",
                        java.util.List.of(toggle,readout))),"configure right keyboard bank");
                com.vandorlabs.neoforge.seating.NativeCockpitSlideChecks.configureVehicleThrottle(owner,COCKPIT_THROTTLE,!withdrawnCockpit());
            }
            if(withdrawnCockpit())com.vandorlabs.neoforge.seating.NativeCockpitSlideChecks.withdrawForVehicle(owner,player);
        }
        if (advancedSeat()) {
            var chair = NativeSeatBlock.owner(level, pilot);
            require(chair != null && chair.configureCopied(chair.settings(), 3, null), "configure authored height on installed Advanced Pilot Chair");
        }
        require(level.getBlockEntity(ROOT) instanceof NativeVehicleControllerEntity tile && player.getUUID().equals(tile.ownerId()),"placed Controller records owner");
        if (vanillaGlass()) glassHull().forEach((offset, block) -> level.setBlockAndUpdate(ROOT.offset(offset), block.defaultBlockState()));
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
        if (!mainCanopyHud().isEmpty()) installMainHud(player);
        if (taxiAxles()) {
            placeWheel(player, NOSE_WHEEL, Direction.WEST);
            placeWheel(player, LEFT_MAIN, Direction.WEST);
            placeWheel(player, RIGHT_MAIN, Direction.EAST);
        }
        if (NativeTurntableTaxiFixture.enabled()) {
            placeWheel(player, new BlockPos(-1, -1, 0), Direction.WEST);
            placeWheel(player, new BlockPos(3, -1, 1), Direction.EAST);
            NativeTurntableTaxiFixture.setup(player);
        }
        if (autonavigation()) setupAutonavigation(player);
        player.getInventory().selected=0;
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        player.getInventory().setItem(1,new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
        if (vehicleChip()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(NativeReaderRegistrations.DATA_CHIP_SLOT_ITEM.get()));
            var hit = new BlockHitResult(ROOT.getCenter().add(-.5, 0, 0), Direction.WEST, ROOT, false);
            require(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "mount a Data Chip Slot on the actual Controller face");
            var blank = NativeCredentialItems.dataChip(2);
            NativeChipJournal.writeBlankVehicle(blank);
            var tag = blank.get(DataComponents.CUSTOM_DATA).copyTag();
            tag.putString("ChipFixtureProof", "preserve");
            blank.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            player.getInventory().setItem(2, blank);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        player.inventoryMenu.broadcastChanges();
    }

    private static void installMainHud(ServerPlayer player) {
        var world = player.serverLevel();
        var target = ROOT.offset(mainHudPos());
        var stack = new ItemStack(NativeCanopyRegistrations.ITEMS.get(mainCanopyHud()).get());
        var tag = new CompoundTag();
        tag.putInt("CanopyMaterial", mainHudMaterial());
        tag.putInt("CanopyTint", 0);
        tag.putInt("CanopyAngle", 2);
        tag.putBoolean("CanopyOpenable", true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        BlockHitResult hit;
        if (mainCanopyHud().equals("canopy")) {
            var support = target.below();
            world.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
            hit = new BlockHitResult(Vec3.atBottomCenterOf(target), Direction.UP, support, false);
        } else {
            for (int z = -1; z >= -4; z--) world.setBlockAndUpdate(ROOT.offset(0, 0, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y <= 2; y++) world.setBlockAndUpdate(ROOT.offset(1, y, -4), Blocks.STONE.defaultBlockState());
            var support = ROOT.offset(1, 2, -4);
            hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0, .5), Direction.SOUTH, support, false);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        require(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "place the physical HUD Canopy with its ordinary configured item");
        var owner = NativeCanopyLifecycle.at(world, target);
        require(owner != null && owner.kind().equals(mainCanopyHud()) && owner.settings().data().material == mainHudMaterial(),
                "placed Canopy retains the configured Main HUD");
        player.teleportTo(ROOT.getX() - 2.1, ROOT.getY() - 1, ROOT.getZ() + .5);
    }

    private static void setupAutonavigation(ServerPlayer player) {
        var world = player.serverLevel();
        require(world.getRecipeManager().byKey(ResourceLocation.parse("vandorlabs:waypoint")).isPresent(), "waypoint crafting recipe is registered");
        place(player, ROOT.offset(NAV_RACK), new ItemStack(NativeRackBindings.BLOCK));
        var rack = (NativeRackEntity)world.getBlockEntity(ROOT.offset(NAV_RACK));
        var cassette = new ItemStack(NativeRackBindings.AUTOPILOT);
        if (waypointControls()) com.vandorlabs.neoforge.rack.NativeRackData.configure(cassette,
                new AutopilotModuleSettings(ChannelList.of(87), 1, "minecraft:white_concrete", 0));
        require(rack.insert(1, cassette, false), "physical route cassette inserted into the rack");
        if (waypointHover()) {
            var lift = new String[]{"antigravity_plate", "repulsor_array", "vertical_hover_thruster", "ion_drive"};
            for (int z = 0; z < lift.length; z++) {
                var type = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                        .get(ResourceLocation.fromNamespaceAndPath("vandorlabs", lift[z]));
                world.setBlockAndUpdate(ROOT.west().south(z), type.defaultBlockState());
            }
        }
        var panelPos = ROOT.offset(NAV_SCREEN);
        world.setBlockAndUpdate(panelPos.below(), Blocks.STONE.defaultBlockState());
        var screen = NativeScreenRegistrations.BLOCKS.get(ScreenFamily.SCREEN).get();
        world.setBlockAndUpdate(panelPos, screen.state(new ScreenFamily.State(Direction.NORTH.get3DDataValue(), false, false, false)));
        var panel = (NativeScreenEntity)world.getBlockEntity(panelPos);
        var tag = panel.saveWithFullMetadata(world.registryAccess());
        tag.putInt("PrimarySurfaceTexture", NativeVehicleStatus.SURFACE);
        panel.loadWithComponents(tag, world.registryAccess());
        panel.setChanged();
        for (int z = 0; z >= -5; z--) world.setBlockAndUpdate(ROOT.offset(2,-2,z), Blocks.WHITE_CONCRETE.defaultBlockState());
        int z = -5;
        for (int x = 3; x <= 8; x++) {
            world.setBlockAndUpdate(ROOT.offset(x,-2,z), Blocks.WHITE_CONCRETE.defaultBlockState());
            if (waypointStaircase() && x <= 6)
                world.setBlockAndUpdate(ROOT.offset(x,-2,--z), Blocks.WHITE_CONCRETE.defaultBlockState());
        }
        world.setBlockAndUpdate(NAV_WAYPOINT.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(NAV_WAYPOINT, Blocks.AIR.defaultBlockState());
        place(player, NAV_WAYPOINT, new ItemStack(NativeRackBindings.WAYPOINT));
        if (waypointControls()) {
            world.setBlockAndUpdate(SECOND_WAYPOINT.below(), Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(SECOND_WAYPOINT, Blocks.AIR.defaultBlockState());
            place(player, SECOND_WAYPOINT, new ItemStack(NativeRackBindings.WAYPOINT));
        }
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
        if (NativeTurntableTaxiFixture.enabled()) {
            if (craft == null) craft = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(12)).stream()
                    .filter(NativeGroundVehicle::admitted).filter(candidate -> !NativeVehicleTransfer.escrowed(candidate))
                    .findFirst().orElse(null);
            finished = NativeTurntableTaxiFixture.tick(actor, craft);
            return;
        }
        if (vehicleChip()) {
            verifyVehicleChip(actor);
            return;
        }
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
        if (waypointControls() && waypointEditors < 2) {
            verifyWaypointEditors(actor);
            return;
        }
        if(cockpitSeat()&&craft==null&&world.getBlockEntity(authoredAnchor()) instanceof NativeChairEntity owner
                &&owner.seatPosition()==(withdrawnCockpit()?1:0)&&!world.getBlockState(CANOPY_READY).is(Blocks.LIME_WOOL))
            world.setBlockAndUpdate(CANOPY_READY,Blocks.LIME_WOOL.defaultBlockState());
        if (craft==null) {
            if (occupiedSeats() && NativeVehicleTransfer.holdsTerrain(world, ROOT) && world.isEmptyBlock(ROOT)) {
                require(actor.getVehicle() instanceof com.vandorlabs.neoforge.seating.NativeChairMount,
                    "the source chair keeps its rider while its cell receipt is pending");
                chairStayedMounted = true;
            }
            var nearby=world.getEntitiesOfClass(NativeGroundVehicle.class,new AABB(ROOT).inflate(12));
            if (nearby.size()==1 && nearby.get(0).admitted() && !NativeVehicleTransfer.escrowed(nearby.get(0))) {
                craft=nearby.get(0); origin=craft.position();
                if (taxiAxles()) actor.teleportTo(ROOT.getX() + 3.6, ROOT.getY() - 1, ROOT.getZ() + .5);
                if (rearPilot()) actor.teleportTo(ROOT.getX() + 2.5, ROOT.getY() - 1, ROOT.getZ() + 5);
                if (authoredSeat()) actor.teleportTo(ROOT.getX()+4,ROOT.getY()-1,authoredAnchor().getZ()+.5);
                require(matchesCells(craft.snapshot().cells().size()), "complete deck, controller and Pilot Seat");
                if (canopies()) verifyCarried();
                if (!mainCanopyHud().isEmpty()) {
                    var canopy = NativeVehicleCanopies.owners(craft.snapshot()).get(mainHudPos());
                    require(canopy != null && canopy.canopy().kind().equals(mainCanopyHud())
                            && canopy.canopy().settings().data().material == mainHudMaterial(), "capture retains the actual Main HUD source");
                    actor.teleportTo(ROOT.getX() + 4, ROOT.getY() - 1, ROOT.getZ() + .5);
                }
                if (authoredSeat()) verifyAuthoredSeat();
                if (vanillaGlass()) glassHull().forEach((offset, block) -> require(world.isEmptyBlock(ROOT.offset(offset))
                        && craft.snapshot().cells().stream().anyMatch(cell -> cell.pos.equals(offset) && cell.state.is(block)),
                        "exact vanilla glass left its original cell and entered the craft"));
                previousYaw = craft.getYRot();
            }
            return;
        }
        if (autonavigation()) { verifyAutonavigation(); return; }
        if (taxiAxles()) {
            measureTaxi();
            return;
        }
        if (actor.getVehicle()==craft) {
            if (occupiedSeats()) {
                require(craft.isPilot(actor) && craft.liveSeatAssignments().getLong(actor.getStringUUID()) == craft.pilotSeat().asLong(),
                        "occupied stationary pilot retains the helm at its exact seat");
                if (drove && craft.canParkWithRiders()) {
                    landing = NativeVehicleTransfer.anchor(craft);
                    positioned = true;
                }
            }
            if(authoredSeat()&&rode){
                var station=craft.snapshot().cells().stream().filter(cell->cell.pos.equals(craft.pilotSeat())).findFirst().orElseThrow();
                Vec3 seat=NativeCarriedSeat.cushion(station.state,station.tile());
                var expected = craft.position().add(craft.rotateLocalDirection(
                        seat.add(Vec3.atLowerCornerOf(craft.pilotSeat())).add(-.5, 0, -.5), craft.getYRot(), craft.hullPitch()));
                require(actor.position().subtract(expected).horizontalDistanceSqr() < .02,
                        "actual pilot follows authored horizontal cushion");
            }
            if(cockpitControls()&&!controlsPassed)verifyCockpitControls(world);

            rode=true;
            if (craft.position().subtract(origin).horizontalDistanceSqr()>=1) drove=true;
        } else if (rode && drove && !positioned && craft.canPark()) {
            require(actor.isAlive() && actor.position().distanceToSqr(craft.position())<36,
                "ordinary dismount lands beside the vehicle within Controller reach");
            landing=NativeVehicleTransfer.anchor(craft); positioned=true;
            if (authoredSeat()) {
                craft.setYRot(90);
                actor.teleportTo(craft.getX() - 2, ROOT.getY() - 1, craft.getZ() - (cockpitSeat() ? 1.75 : 0));
            }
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
                    if (occupiedSeats()) {
                        if (!(actor.getVehicle() instanceof com.vandorlabs.neoforge.seating.NativeChairMount chair)) return;
                        require(chairStayedMounted && interruptedParking, "occupied chair hold and parking rollback were exercised");
                        com.vandorlabs.neoforge.transfer.NativeBuilderJournalFault.set(null);
                        require(chair.chairPos().equals(pos.offset(craft.pilotSeat().rotate(
                            Rotation.values()[Math.floorMod(Math.round(craft.getYRot() / 90F), 4)]))),
                            "parked pilot remains mounted to its exact transformed stationary chair");
                    }
                    if (canopies()) {
                        if (NativeTransferHolds.reserved(world, pos)) return;
                        verifyParked(pos);
                    }
                    if (!mainCanopyHud().isEmpty()) {
                        if (NativeTransferHolds.reserved(world, pos)) return;
                        var canopy = NativeCanopyLifecycle.at(world, pos.offset(mainHudPos()));
                        require(canopy != null && canopy.settings().data().material == mainHudMaterial(), "parking preserves the selected Main HUD");
                    }
                    if (authoredSeat()) {
                        if (NativeTransferHolds.reserved(world, pos)) return;
                        var at = pos.offset(authoredAnchor().subtract(ROOT).rotate(Rotation.CLOCKWISE_90));
                        var seat = NativeSeatBlock.owner(world, at);
                        require(seat!=null&&seat.getBlockState().getValue(NativeSeatBlock.FACING)==Direction.EAST
                                &&((NativeSeatBlock)seat.getBlockState().getBlock()).complete(world,at),"rotated restored complete pilot station");
                        var data=seat.saveWithoutMetadata(world.registryAccess());
                        if(cockpitSeat()){
                            require(seat.seatPosition()==(withdrawnCockpit()?1:0)&&seat.cockpitTouch().settings(2).channels().contains(78526),
                                    "parked Cockpit restores pose and private editor settings");
                            if(cockpitControls()){
                                var rows=seat.cockpitTouch().controls(0).rows();
                                if(rows.get(1).level()!=5
                                        ||com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.level(world,at,COCKPIT_THROTTLE)!=5)return;
                                var row=rows.getFirst();
                                require(controlsPassed&&seat.throttleCount()==(withdrawnCockpit()?2:1)
                                        &&seat.armrestLevel(3)==5&&row.latchedLevel(COCKPIT_TOGGLE)==15,
                                        "parked Cockpit restores activated keyboard and throttle");
                            }
                            for(var member:NativeCarriedSeat.cells(at,seat.getBlockState(),data))
                                require(NativeSeatBlock.owner(world,member)==seat,"parked Cockpit preserves every reservation");
                        }else require(seat.pilotHeight()==3,"parked Advanced Pilot Chair retains configured height");
                    }
                    if (vanillaGlass()) {
                        if (NativeTransferHolds.reserved(world, pos)) return;
                        var rotation = net.minecraft.world.level.block.Rotation.values()[Math.floorMod(Math.round(craft.getYRot() / 90), 4)];
                        for (var entry : glassHull().entrySet()) require(world.getBlockState(pos.offset(entry.getKey().rotate(rotation)))
                                .is(entry.getValue()), "one rotated and restored vanilla glass state");
                        System.out.println("[vandorlabs][vehicle-player] exact parked glass states PASS");
                    }
                    finished=true;
                    System.out.println("[vandorlabs][vehicle-player] server PASS saved-owner assembly board drive brake park");
                    break;
                }
            }
        }
    }

    private static void verifyCockpitControls(net.minecraft.server.level.ServerLevel world) {
        if(craft.resources().channelLevel(craft,craft.pilotSeat(),com.vandorlabs.redstone.ChannelList.of(COCKPIT_TOGGLE))!=15)return;
        int throttle=craft.resources().channelLevel(craft,craft.pilotSeat(),com.vandorlabs.redstone.ChannelList.of(COCKPIT_THROTTLE));
        detents|=1<<throttle;
        if(detents!=((1<<0)|(1<<5)|(1<<10)|(1<<15))||throttle!=5)return;
        controlsPassed=true;
        var tag=new CompoundTag();
        require(craft.save(tag),"save activated controls");
        var restored=new NativeGroundVehicle(NativeVehicleBindings.VEHICLE,world);
        restored.load(tag);
        require(restored.resources().channelLevel(restored,restored.pilotSeat(),com.vandorlabs.redstone.ChannelList.of(COCKPIT_TOGGLE))==15
                &&restored.resources().channelLevel(restored,restored.pilotSeat(),com.vandorlabs.redstone.ChannelList.of(COCKPIT_THROTTLE))==5,
                "live vehicle channel ownership reloads with saved latches");
        System.out.println("[vandorlabs][vehicle-player] mounted keyboard, channel feedback and four throttle detents PASS");
    }

    private static void verifyAuthoredSeat() {
        var snapshot=craft.snapshot();
        var local=authoredAnchor().subtract(ROOT);
        var root=snapshot.cells().stream().filter(value->value.pos.equals(local)).findFirst().orElseThrow();
        int members=cockpitSeat()?withdrawnCockpit()?12:8:4;
        require(craft.pilotSeat().equals(local)&&NativeCarriedSeat.pilot(root.state)
                &&NativeCarriedSeat.cells(local,root.state,root.tile()).size()==members,"complete authored pilot station selected");
        var saved=new CompoundTag();
        require(craft.save(saved),"save carried pilot station");
        var loaded=new NativeGroundVehicle(NativeVehicleBindings.VEHICLE,craft.level());
        loaded.load(saved);
        require(loaded.snapshot()!=null&&loaded.snapshot().write().equals(snapshot.write())&&loaded.pilotSeat().equals(local),
                "restore the same pilot station and member states");
        System.out.println("[vandorlabs][vehicle-player] "+root.state.getBlock().getName().getString()+" snapshot PASS");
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

    private static void verifyVehicleChip(ServerPlayer actor) {
        var world = actor.serverLevel();
        var mount = (NativeCredentialReaderEntity)world.getBlockEntity(CHIP_MOUNT);
        var chip = mount.getItem(0);
        if (!chipAuthored && CHIP_NAME.equals(NativeChipJournal.vehicleName(chip))) {
            var design = NativeBlueprintDesign.read(chip, world.registryAccess());
            var shape = NativeChipJournal.vehiclePreview(chip);
            require(design.cells.size() == 9 && shape != null && shape.words().length == 54
                    && shape.occupied(0, 2, 0) && !shape.occupied(11, 11, 11),
                    "chip silhouette fits the normalized asymmetrical hull");
            var serializedController = design.cells.stream().filter(cell -> cell.state.is(NativeVehicleBindings.CONTROLLER))
                    .findFirst().orElseThrow();
            require(serializedController.offset.equals(new BlockPos(0, 1, 0))
                    && CHIP_NAME.equals(serializedController.tile().getString("VehicleName"))
                    && !serializedController.tile().contains("VehicleOwner"), "construction Chip has no source owner");
            require(design.cells.stream().noneMatch(cell -> cell.state.getBlock() instanceof com.vandorlabs.neoforge.credentials.NativeCredentialReaderBlock),
                    "the writer mount and its own Chip stay outside the design");
            var controller = (NativeVehicleControllerEntity)world.getBlockEntity(ROOT);
            var restored = new NativeVehicleControllerEntity(ROOT, controller.getBlockState());
            restored.loadWithComponents(controller.saveWithFullMetadata(world.registryAccess()), world.registryAccess());
            require(CHIP_NAME.equals(restored.vehicleName()) && actor.getUUID().equals(restored.ownerId()),
                    "fresh parked Controller preserves both its name and actual owner");
            require(NativeCredentialItems.company(chip) == 2
                    && "preserve".equals(chip.get(DataComponents.CUSTOM_DATA).copyTag().getString("ChipFixtureProof")),
                    "writing preserves the existing physical Chip and unrelated components");
            chipAuthored = true;
        }
        if (chipAuthored && mount.isEmpty()
                && actor.getInventory().items.stream().filter(stack -> CHIP_NAME.equals(NativeChipJournal.vehicleName(stack))).count() == 1) {
            finished = true;
            actor.sendSystemMessage(net.minecraft.network.chat.Component.literal("Vehicle Chip check passed"));
            System.out.println("[vandorlabs][vehicle-player] server PASS mounted Vehicle Chip, exact normalized payload, silhouette, name and owner isolation");
        }
    }

    private static void verifyWaypointEditors(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) return;
        var world = player.serverLevel();
        BlockPos marker = waypointEditors == 0 ? NAV_WAYPOINT : SECOND_WAYPOINT;
        var tile = (NativeWaypointEntity)world.getBlockEntity(marker);
        var expected = waypointHover() ? (waypointEditors == 0 ? HOVER_REDSTONE : HOVER_DIRECT)
                : (waypointEditors == 0 ? waypointBlock() ? BLOCK_REDSTONE : REDSTONE : DIRECT);
        if (!tile.settings().equals(expected)) return;
        var restored = new NativeWaypointEntity(marker, tile.getBlockState());
        restored.loadWithComponents(tile.saveWithFullMetadata(world.registryAccess()), world.registryAccess());
        require(restored.settings().equals(expected), "configured Waypoint settings survive a fresh block entity");
        waypointEditors++;
        if (waypointEditors == 1) player.teleportTo(marker.getX() + 3.5, ROOT.getY() - 1, marker.getZ() - 2.5);
        else player.teleportTo(ROOT.getX() + 1.5, ROOT.getY() - 1, ROOT.getZ() - 1.7);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                waypointEditors == 1 ? "Edit direct waypoint" : "Waypoint editors saved"));
    }

    private static void verifyWaypointControls(Vec3 rack) {
        long now = craft.level().getGameTime();
        boolean waiting = craft.autonavigationStatus().equals("Waiting at waypoint");
        if (waiting && stoppedAt < 0) {
            require(arrivals < 2, "exactly two configured waypoint stops");
            var marker = arrivals == 0 ? NAV_WAYPOINT : SECOND_WAYPOINT;
            require(Math.hypot(rack.x - marker.getX() - .5, rack.z - marker.getZ() - .5) < .03
                    && craft.driveSpeed() == 0, "configured waypoint stops at its marker center");
            if (waypointHover()) {
                int height = arrivals == 0 ? 5 : 3;
                require(craft.mode() == NativeGroundVehicle.HOVER && !craft.onGround()
                        && Math.abs(rack.y - marker.getY() - 1 - height) < .002,
                        "powered craft settles at each authored hover height before starting the timer, sensor " + rack);
                var saved = craft.saveWithoutId(new CompoundTag());
                var restored = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, craft.level());
                restored.load(saved);
                require(restored.admitted() && restored.mode() == NativeGroundVehicle.HOVER
                        && restored.autonavigationRunning()
                        && restored.autonavigationStatus().equals("Waiting at waypoint"),
                        "fresh entity restores an active Hover waypoint wait");
                require(restored.saveWithoutId(new CompoundTag()).getCompound("Vehicle").getCompound("Autonavigation")
                        .equals(saved.getCompound("Vehicle").getCompound("Autonavigation")),
                        "Hover reload retains the exact waypoint, route leg, arrival time and departure state");
                var stopped = saved.copy();
                stopped.getCompound("Vehicle").remove("Autonavigation");
                restored.load(stopped);
                require(restored.admitted() && restored.mode() == NativeGroundVehicle.HOVER
                        && !restored.autonavigationRunning()
                        && !restored.saveWithoutId(new CompoundTag()).getCompound("Vehicle").contains("Autonavigation"),
                        "stopped Hover route remains stopped after reload");
                var malformed = saved.copy();
                malformed.getCompound("Vehicle").getCompound("Autonavigation").putInt("Direction", 4);
                restored.load(malformed);
                require(!restored.admitted() && !restored.autonavigationRunning()
                        && restored.saveWithoutId(new CompoundTag()).getCompound("Vehicle").equals(malformed.getCompound("Vehicle")),
                        "invalid Hover route retains the original vehicle inert for recovery");
            }
            stoppedAt = now;
            pulsedAt = -1;
        }
        if (stoppedAt >= 0) {
            var marker = arrivals == 0 ? NAV_WAYPOINT : SECOND_WAYPOINT;
            int channel = arrivals == 0 ? 87 : 88;
            int delay = arrivals == 0 ? REDSTONE_DELAY : DIRECT_DELAY;
            var world = actor.serverLevel();
            int wireless = NativeRedstoneChannels.level(world, marker.above(), channel);
            int local = world.getSignal(marker, Direction.UP);
            if (wireless > 0 && pulsedAt < 0) {
                require(local == 15 && now - stoppedAt == delay, "departure emits both channels and local redstone at the configured tick");
                require(waiting == (arrivals == 0), "indirect departure waits for the cassette to hear the pulse");
                pulsedAt = now;
                pulses++;
            }
            if (!waiting) {
                require(pulsedAt >= 0 && now == pulsedAt + (arrivals == 0 ? 1 : 0),
                        "matching redstone or direct departure resumes travel despite different delays");
                stoppedAt = -1;
                arrivals++;
            }
        }
        if (waypointHover() && arrivals == 1 && !waiting && stoppedAt < 0
                && craft.driveSpeed() > .03 && craft.mode() == NativeGroundVehicle.HOVER
                && Math.abs(rack.y - NAV_WAYPOINT.getY() - 6) < .002) witnessedHoverLeg = true;
        if (waypointHover() && arrivals == 2 && craft.mode() == NativeGroundVehicle.TAXI && craft.onGround())
            witnessedLanding = true;
        if (!craft.autonavigationStatus().equals("End of route")) return;
        require(!waypointHover() || witnessedHoverLeg && witnessedLanding,
                "travelled an airborne marked leg and landed before the last Taxi leg");
        require(arrivals == 2 && pulses == 2 && (waypointBlock() ? autoAssembled && actor.getVehicle() == null : actor.getVehicle() == craft)
                && Math.hypot(rack.x - NAV_DESTINATION.getX() - .5, rack.z - NAV_DESTINATION.getZ() - .5) < .03,
                "completed the timed and redstone waypoint route with its pilot aboard");
        require(NativeRedstoneChannels.level(actor.serverLevel(), SECOND_WAYPOINT, 88) == 0,
                "waypoint wireless pulse shuts off");
        finished = true;
        actor.sendSystemMessage(net.minecraft.network.chat.Component.literal("Autonavigation check passed"));
        if (waypointBlock()) {
            require(actor.serverLevel().isEmptyBlock(waypointParkingRoot) && parkedRouteSaved && autoAssembled,
                    "Block stop keeps the only hull through both journal publications");
            System.out.println("[vandorlabs][vehicle-player] server PASS durable Block stop, cassette pulse and autonomous reassembly");
        }
        System.out.println(waypointHover()
                ? "[vandorlabs][vehicle-player] server PASS powered Hover waypoints at two heights, airborne turn and Taxi landing"
                : "[vandorlabs][vehicle-player] server PASS configured and restored Waypoints, timed pulses, matching cassette redstone and direct departure");
    }

    private static boolean verifyBlockWaypoint() {
        var world = actor.serverLevel();
        if (waypointParkingRoot == null) {
            if (!craft.autonavigationStatus().equals("Waiting for waypoint parking")) return false;
            waypointParkingRoot = NativeVehicleTransfer.anchor(craft);
            originalCraft = craft.getUUID();
        }
        if (NativeVehicleTransfer.holdsScreenChannels(world, waypointParkingRoot)) return false;
        if (world.getBlockEntity(waypointParkingRoot) instanceof NativeVehicleControllerEntity controller) {
            var route = controller.waypointDeparture();
            if (route == null || route.parkedAt() < 0) return false;
            if (!parkedRouteSaved) {
                require(craft.isRemoved() && world.getEntity(originalCraft) == null && actor.getVehicle() == null,
                        "dismounted owner sees only the durably parked blocks");
                var restored = new NativeVehicleControllerEntity(waypointParkingRoot, controller.getBlockState());
                restored.loadWithComponents(controller.saveWithFullMetadata(world.registryAccess()), world.registryAccess());
                require(route.equals(restored.waypointDeparture()) && route.marker().equals(NAV_WAYPOINT)
                        && world.getBlockEntity(route.rack()) instanceof NativeRackEntity bank
                        && bank.module(1).is(NativeRackBindings.AUTOPILOT), "fresh Controller restores the waiting marker and physical cassette");
                actor.sendSystemMessage(net.minecraft.network.chat.Component.literal("Waypoint parked as blocks"));
                parkedRouteSaved = true;
            }
            if (route.pulsedAt() >= 0 && pulses == 0) {
                require(route.pulsedAt() - route.parkedAt() == REDSTONE_DELAY
                        && NativeRedstoneChannels.level(world, route.rack(), 87) == 15, "parked waypoint emits at its configured game tick");
                pulses++;
            }
            return false;
        }
        if (!parkedRouteSaved) return false;
        var admitted = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(waypointParkingRoot).inflate(8),
                candidate -> candidate.admitted() && !NativeVehicleTransfer.escrowed(candidate));
        if (admitted.isEmpty()) return false;
        require(admitted.size() == 1 && !admitted.getFirst().getUUID().equals(originalCraft) && pulses == 1
                && world.isEmptyBlock(waypointParkingRoot), "normal assembly admitted its replacement after the matching pulse");
        craft = admitted.getFirst();
        arrivals = 1;
        autoAssembled = true;
        return true;
    }

    private static void verifyStaircase(Vec3 rack) {
        var world = actor.serverLevel();
        var tile = world.getBlockState(BlockPos.containing(rack.x, NAV_WAYPOINT.getY(), rack.z));
        require(tile.is(Blocks.WHITE_CONCRETE) || tile.is(NativeRackBindings.WAYPOINT),
                "asymmetric carried rack stays over the exact staircase cells");
        if (rack.x < ROOT.getX() + 3.5 || rack.x > ROOT.getX() + 5.8 || craft.driveSpeed() <= .03) return;
        double yaw = Math.abs(craft.getYRot());
        minimumStairYaw = Math.min(minimumStairYaw, yaw);
        maximumStairYaw = Math.max(maximumStairYaw, yaw);
        staircaseSamples++;
    }

    private static void verifyAutonavigation() {
        if (waypointBlock() && !autoAssembled && !verifyBlockWaypoint()) return;
        var rack = craft.position().add(craft.rotateLocalDirection(Vec3.atLowerCornerOf(NAV_RACK), craft.getYRot(), 0));
        if (waypointControls()) { verifyWaypointControls(rack); return; }
        if (waypointStaircase() && firstWaypoint) verifyStaircase(rack);
        if (craft.autonavigationStatus().equals("Waiting at waypoint") && !firstWaypoint) {
            require(Math.hypot(rack.x - NAV_WAYPOINT.getX() - .5, rack.z - NAV_WAYPOINT.getZ() - .5) < .03
                    && craft.driveSpeed() == 0, "carried sensor stops exactly on the real waypoint");
            var restored = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, craft.level());
            restored.load(craft.saveWithoutId(new CompoundTag()));
            require(restored.autonavigationRunning() && restored.autonavigationStatus().equals("Waiting at waypoint"),
                    "fresh entity restores the active leg and waypoint wait");
            stoppedAt = craft.level().getGameTime();
            firstWaypoint = true;
        }
        if (firstWaypoint && craft.autonavigationStatus().equals("Following route") && craft.level().getGameTime() - stoppedAt < 100)
            leftWaypointEarly = true;
        if (!craft.autonavigationStatus().equals("End of route")) return;
        var endpoint = waypointStaircase() ? STAIR_DESTINATION : NAV_DESTINATION;
        require(firstWaypoint && Math.hypot(rack.x - endpoint.getX() - .5, rack.z - endpoint.getZ() - .5) < .03
                && craft.driveSpeed() == 0 && Math.abs(craft.getYRot()) > 70 && actor.getVehicle() == craft,
                "through-corner route reaches marked endpoint with the pilot aboard, sensor " + rack);
        require(leftWaypointEarly, "manual Next skipped the default waypoint wait");
        if (waypointStaircase()) {
            require(staircaseSamples >= 12 && maximumStairYaw - minimumStairYaw < 44,
                    "continuing diagonals hold an averaged angle across " + staircaseSamples + " samples: "
                            + minimumStairYaw + " .. " + maximumStairYaw);
            System.out.println("[vandorlabs][vehicle-player] server PASS exact staircase with stabilized steering");
        }
        finished = true;
        actor.sendSystemMessage(net.minecraft.network.chat.Component.literal("Autonavigation check passed"));
        System.out.println("[vandorlabs][vehicle-player] server PASS carried waypoint wait, durable leg, manual advance and cardinal turn");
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
