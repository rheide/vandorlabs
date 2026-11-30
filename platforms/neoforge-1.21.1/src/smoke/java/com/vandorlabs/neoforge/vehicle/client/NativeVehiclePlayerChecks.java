package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.turntable.NativeTurntablePlayerChecks;
import com.vandorlabs.neoforge.turntable.NativeTurntableScreen;
import com.vandorlabs.neoforge.turntable.NativeTurntableTaxiFixture;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.NativeVehiclePlayerFixture;
import com.vandorlabs.screen.VehicleStatusLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class NativeVehiclePlayerChecks {
    private static NativeGroundVehicle craft;
    private static int stage,ticks,frames,detent;
    private static final int[] THROTTLE_LEVELS={5,10,15,0,5};
    private static Vec3 start,parking;
    private static float taxiTurnStartYaw;
    private static boolean priorHideGui, retriedOccupiedParking;

    private static String lastMessage="";
    @SubscribeEvent public static void chat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event){
        if(!NativeVehiclePlayerFixture.enabled())return;
        lastMessage=event.getMessage().getString();
        System.out.println("[vandorlabs][vehicle-player] stage="+stage+" message="+lastMessage);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!NativeVehiclePlayerFixture.enabled()) return;
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof AccessibilityOnboardingScreen intro){intro.onClose();return;}
        if(mc.player==null||mc.level==null||mc.gameMode==null)return;
        var p=mc.player;
        var root=NativeVehiclePlayerFixture.ROOT;
        var screen=mc.screen instanceof NativeVehicleControllerScreen dialog?dialog:null;
        var table=mc.screen instanceof NativeTurntableScreen dialog?dialog:null;
        NativeVehiclePlayerFixture.require(++ticks<1500,"client stage "+stage+" ticks="+ticks+" pos="+p.position()+
                " mode="+mc.gameMode.getPlayerMode()+" slot="+p.getInventory().selected+" hand="+p.getMainHandItem()+
                " screen="+mc.screen+" vehicle="+p.getVehicle()+" craft="+craft+" controller="+mc.level.getBlockState(root)+" nearby="+mc.level.getEntitiesOfClass(NativeGroundVehicle.class,new AABB(root).inflate(6)).size()+" message="+lastMessage
                + (table == null ? "" : " Turntable=" + table.getMenu().status()));
        mc.getToasts().clear();mc.gui.getChat().clearMessages(false);
        frames++;
        switch(stage){
            case 0 -> {
                if(mc.screen!=null || mc.gameMode.getPlayerMode()!=GameType.SURVIVAL || !p.getMainHandItem().isEmpty()
                        || !p.getInventory().getItem(1).is(VandorLabsBootstrap.CONFIGURIZER.get())
                        || !mc.level.getBlockState(root).is(NativeVehicleBindings.CONTROLLER) || !p.onGround())return;
                if (NativeTurntableTaxiFixture.enabled() && !lastMessage.equals(NativeTurntableTaxiFixture.SCANNED)) {
                    if (p.position().distanceToSqr(NativeTurntableTaxiFixture.OPERATOR) > .025) return;
                    useBlock(mc, NativeTurntableTaxiFixture.TABLE, Direction.EAST);
                    stage = 90;
                    return;
                }
                if ((NativeVehiclePlayerFixture.canopies()||NativeVehiclePlayerFixture.cockpitSeat()) && !mc.level.getBlockState(NativeVehiclePlayerFixture.CANOPY_READY)
                        .is(net.minecraft.world.level.block.Blocks.LIME_WOOL)) return;
                if (NativeVehiclePlayerFixture.waypointControls() && !lastMessage.equals("Waypoint editors saved")) {
                    useBlock(mc, NativeVehiclePlayerFixture.NAV_WAYPOINT);
                    stage = 70;
                    frames = 0;
                    return;
                }
                if (NativeVehiclePlayerFixture.vehicleChip()) {
                    p.getInventory().selected = 2;
                    stage = 80;
                    frames = 0;
                    return;
                }
                useBlock(mc,root); next();
            }
            case 1 -> {
                if(screen==null||!screen.getMenu().mayChangeSecurity())return;
                press(screen,option(screen,"Security"));
                press(screen,option(screen,"Security"));
                stage=31;frames=0;
            }
            case 31 -> {
                if(screen==null||!screen.getMenu().securityEnabled())return;
                var option=option(screen,"Security:");
                NativeVehiclePlayerFixture.require(screen.mouseClicked(option.getX()+5,option.getY()+5,1),"right-click security off");
                stage=32;frames=0;
            }
            case 32 -> {
                if(screen==null||screen.getMenu().securityEnabled())return;
                press(screen,option(screen,"Vehicle"));
                press(screen,screen.scanButton());
                press(screen,screen.flightTab());stage=20;frames=0;
            }
            case 20 -> {
                if(screen==null||frames<10||screen.getMenu().blocks()==0)return;
                var measured=screen.getMenu().flightReadout();
                NativeVehiclePlayerFixture.require(NativeVehiclePlayerFixture.matchesCells(screen.getMenu().blocks()) && measured!=null
                        && measured.mass() > 0 && measured.drives() == 0
                        && (NativeVehiclePlayerFixture.waypointHover() ? measured.canHover() : measured.thrust() == 0),
                        "server preflight preview, blocks=" + screen.getMenu().blocks() + ", flight=" + measured);
                snap(mc,"controller-flight.png");
                p.closeContainer();
                if (NativeVehiclePlayerFixture.occupiedSeats()) {
                    stage=33;frames=0;
                } else {
                    p.getInventory().selected=1;stage=2;frames=0;
                }
            }
            case 33 -> {
                if (mc.screen != null || frames < 5 || !p.getMainHandItem().isEmpty()) return;
                useBlock(mc, root.east());
                next();
            }
            case 34 -> {
                if (!(p.getVehicle() instanceof com.vandorlabs.neoforge.seating.NativeChairMount chair)
                        || !root.east().equals(chair.chairPos())) return;
                p.getInventory().selected=1;stage=2;frames=0;
            }
            case 2 -> {
                if(frames<5||mc.screen!=null||!p.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get()))return;
                useBlock(mc,root);next();
            }
            case 3 -> {
                if(screen==null)return;
                click(screen);next();
            }
            case 4 -> {
                if(mc.screen!=null || !mc.level.isEmptyBlock(root))return;
                var found=mc.level.getEntitiesOfClass(NativeGroundVehicle.class,new AABB(root).inflate(6));
                if(found.size()!=1 || !found.get(0).admitted())return;
                craft=found.get(0);
                NativeVehiclePlayerFixture.require(craft.visual()!=null && NativeVehiclePlayerFixture.matchesCells(craft.visual().cells().size()),"complete carried hull on client");
                if (NativeVehiclePlayerFixture.vanillaGlass()) {
                    var renderer = mc.getEntityRenderDispatcher().getRenderer(craft);
                    com.vandorlabs.neoforge.transfer.client.NativeVanillaGlassMaterialProof.verify(buffers ->
                            renderer.render(craft, craft.getYRot(), 0, new com.mojang.blaze3d.vertex.PoseStack(), buffers,
                                    net.minecraft.client.renderer.LightTexture.FULL_BRIGHT));
                    System.out.println("[vandorlabs][vehicle-player] carried vanilla glass material PASS");
                }
                p.getInventory().selected=0;
                if (NativeVehiclePlayerFixture.occupiedSeats()) { stage=6;frames=0; } else next();
            }
            case 5 -> {
                if(frames<5||!p.getMainHandItem().isEmpty())return;
                var seat=craft.pilotSeat();
                if(NativeVehiclePlayerFixture.authoredSeat()){
                    if(!aimAtAuthoredSeat(mc,seat))return;
                    stage=55;frames=0;return;
                }else{
                    double cushion = NativeVehiclePlayerFixture.mainCanopyHud().equals("canopy") ? 1.05 : .55;
                    aim(mc,craft.position().add(seat.getX(),seat.getY()+cushion,seat.getZ()));
                    if(!seat.equals(craft.hit(p))&&!seat.above().equals(craft.hit(p)))return;
                }
                mc.gameMode.interact(p,craft,InteractionHand.MAIN_HAND);next();
            }
            case 55 -> {
                if(frames<5)return;
                var owner=craft.visual().cells().stream().filter(cell->cell.pos().equals(craft.pilotSeat())).findFirst().orElseThrow();
                var hit=craft.hit(p);
                var members=com.vandorlabs.neoforge.seating.NativeCarriedSeat.cells(craft.pilotSeat(),owner.state(),owner.appearance());
                if(hit==null||!members.contains(hit)){stage=5;frames=0;return;}
                mc.gameMode.interact(p,craft,InteractionHand.MAIN_HAND);
                stage=6;frames=0;
            }
            case 6 -> {
                if(p.getVehicle()!=craft){
                    if(NativeVehiclePlayerFixture.authoredSeat()&&frames>10){stage=5;frames=0;}
                    return;
                }
                if (NativeVehiclePlayerFixture.autonavigation()) { stage=160; frames=0; return; }
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                p.setXRot(17);stage=21;frames=0;
            }
            case 80 -> {
                if (frames < 5 || !com.vandorlabs.neoforge.screen.NativeChipJournal.vehicle(p.getMainHandItem())) return;
                useBlock(mc, NativeVehiclePlayerFixture.CHIP_MOUNT, Direction.WEST);
                next();
            }
            case 81 -> {
                if (!p.getMainHandItem().isEmpty()
                        || !(mc.level.getBlockEntity(NativeVehiclePlayerFixture.CHIP_MOUNT)
                        instanceof com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity reader)
                        || !reader.visual().contents().occupied()) return;
                useBlock(mc, root);
                next();
            }
            case 82 -> {
                if (screen == null || !screen.getMenu().mayChangeSecurity()) return;
                press(screen, screen.scanButton());
                next();
            }
            case 83 -> {
                if (screen == null || screen.getMenu().blocks() != 9) return;
                press(screen, screen.designTab());
                screen.designName().setValue(NativeVehiclePlayerFixture.CHIP_NAME);
                press(screen, screen.writeDesignButton());
                next();
            }
            case 84 -> {
                if (frames < 5 || !lastMessage.equals("Wrote Vehicle Chip")) return;
                snap(mc, "vehicle-controller-chip-design.png");
                p.closeContainer();
                next();
            }
            case 85 -> {
                if (mc.screen != null || frames < 5 || !p.getMainHandItem().isEmpty()) return;
                useBlock(mc, NativeVehiclePlayerFixture.CHIP_MOUNT, Direction.WEST);
                next();
            }
            case 86 -> {
                if (!lastMessage.equals("Vehicle Chip check passed")) return;
                NativeVehiclePlayerFixture.require(p.getInventory().items.stream().anyMatch(stack ->
                        NativeVehiclePlayerFixture.CHIP_NAME.equals(com.vandorlabs.neoforge.screen.NativeChipJournal.vehicleName(stack))),
                        "ordinary Data Chip Mount withdrawal returns the authored Chip");
                System.out.println("[vandorlabs][vehicle-player] client PASS scan, configure and write a mounted Vehicle Chip");
                mc.stop();
            }
            case 70 -> {
                if (!(mc.screen instanceof com.vandorlabs.neoforge.waypoint.NativeWaypointScreen waypoint)) return;
                var automatic = waypoint.automaticControl();
                NativeVehiclePlayerFixture.require(waypoint.mouseClicked(automatic.getX()+5,automatic.getY()+5,0)
                        && automatic.getMessage().getString().endsWith("Off"), "ordinary empty-hand Waypoint control");
                NativeVehiclePlayerFixture.require(waypoint.mouseClicked(automatic.getX()+5,automatic.getY()+5,1)
                        && automatic.getMessage().getString().endsWith("On"), "reverse automatic departure click");
                waypoint.delayField().setValue("42");
                if (NativeVehiclePlayerFixture.waypointHover()) hoverWaypoint(waypoint, 5, true);
                if (NativeVehiclePlayerFixture.waypointBlock()) {
                    var stop = waypoint.stopModeControl();
                    NativeVehiclePlayerFixture.require(waypoint.mouseClicked(stop.getX()+5, stop.getY()+5, 1)
                            && stop.getMessage().getString().endsWith("Park"), "choose the previous Park stop");
                }
                openWaypointRedstone(waypoint);
                var direct = waypoint.departureControl();
                NativeVehiclePlayerFixture.require(waypoint.mouseClicked(direct.getX()+5,direct.getY()+5,0),
                        "select redstone departure");
                waypoint.channelsField().setValue("87");
                snap(mc, "waypoint-redstone-editor.png");
                p.closeContainer();
                p.getInventory().selected = 1;
                next();
            }
            case 71 -> {
                var marker = NativeVehiclePlayerFixture.SECOND_WAYPOINT;
                if (!lastMessage.equals("Edit direct waypoint") || frames < 5 || mc.screen != null
                        || !p.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())
                        || p.distanceToSqr(marker.getCenter()) > 12) return;
                useBlock(mc, marker);
                next();
            }
            case 72 -> {
                if (!(mc.screen instanceof com.vandorlabs.neoforge.waypoint.NativeWaypointScreen waypoint)) return;
                waypoint.delayField().setValue("24");
                if (NativeVehiclePlayerFixture.waypointHover()) hoverWaypoint(waypoint, 3, false);
                openWaypointRedstone(waypoint);
                waypoint.channelsField().setValue("88");
                snap(mc, "waypoint-direct-editor.png");
                p.closeContainer();
                p.getInventory().selected = 0;
                next();
            }
            case 73 -> {
                if (!lastMessage.equals("Waypoint editors saved") || frames < 5 || p.distanceToSqr(root.getCenter()) > 12) return;
                stage = 0;
                frames = 0;
            }
            case 160 -> {
                if (!craft.hasAutonavigation() || frames < 5) return;
                if (navigationClick(mc, false)) {
                    if (NativeVehiclePlayerFixture.waypointHover()) { stage = 74; frames = 0; }
                    else if (NativeVehiclePlayerFixture.waypointBlock()) { stage = 76; frames = 0; }
                    else if (NativeVehiclePlayerFixture.waypointControls()) { stage = 164; frames = 0; }
                    else next();
                }
            }
            case 161 -> {
                if (!craft.autonavigationRunning() || craft.driveSpeed() < .05 || frames < 6) return;
                if (navigationClick(mc, false)) next();
            }
            case 162 -> {
                if (craft.autonavigationRunning() || frames < 5) return;
                NativeVehiclePlayerFixture.require(craft.driveSpeed() == 0, "pilot can stop route motion from the panel");
                if (navigationClick(mc, false)) next();
            }
            case 163 -> {
                if (!craft.autonavigationStatus().equals("Waiting at waypoint") || frames < 8) return;
                if (navigationClick(mc, true)) {
                    snap(mc, "autonavigation-waypoint.png");
                    next();
                }
            }
            case 76 -> {
                if (!lastMessage.equals("Waypoint parked as blocks") || p.isPassenger()) return;
                aim(mc, NativeVehiclePlayerFixture.NAV_WAYPOINT.getCenter().add(-1, 1, 0));
                snap(mc, "waypoint-parked-vehicle.png");
                next();
            }
            case 77 -> {
                if (!lastMessage.equals("Autonavigation check passed")) return;
                NativeVehiclePlayerFixture.require(!p.isPassenger(), "craft continued the marked route without a rider");
                System.out.println("[vandorlabs][vehicle-player] client PASS Block waypoint parks and departs through real vehicle journals");
                mc.stop();
            }
            case 74 -> {
                if (craft.mode() != NativeGroundVehicle.HOVER || craft.getY() < root.getY() + 2 || craft.driveSpeed() <= .05) return;
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                p.setXRot(23);
                stage = 75;
                frames = 0;
            }
            case 75 -> {
                if (frames < 5) return;
                snap(mc, "waypoint-hover-leg.png");
                stage = 164;
                frames = 0;
            }
            case 164 -> {
                if (!lastMessage.equals("Autonavigation check passed") || craft.autonavigationRunning() || craft.driveSpeed() != 0) return;
                NativeVehiclePlayerFixture.require(craft.autonavigationStatus().equals("End of route"), "ended route releases controls");
                System.out.println(NativeVehiclePlayerFixture.waypointControls()
                        ? "[vandorlabs][vehicle-player] client PASS ordinary and Configurizer Waypoint menus and autonomous route"
                        : "[vandorlabs][vehicle-player] client PASS mounted Status toggle, waypoint wait and Next");
                mc.stop();
            }
            case 21 -> {
                if(frames<10)return;
                if (NativeVehiclePlayerFixture.taxiAxles()) {
                    mc.options.keyUp.setDown(true);
                    mc.options.keyLeft.setDown(true);
                    stage = 41;
                    return;
                }
                if(NativeVehiclePlayerFixture.cockpitSeat()){
                    var owner=craft.visual().cells().stream().filter(cell->cell.pos().equals(craft.pilotSeat())).findFirst().orElseThrow();
                    var monitor=owner.appearance().getCompound("NativeSeatSurface_screen_left");
                    NativeVehiclePlayerFixture.require(monitor.getInt("Artwork")==-3&&monitor.getIntArray("Channels").length==0,
                            "carried monitor keeps appearance with private channels omitted");
                }
                snap(mc, NativeVehiclePlayerFixture.canopies() ? "carried-canopy.png"
                        : NativeVehiclePlayerFixture.cockpitSeat() ? "carried-cockpit.png" : NativeVehiclePlayerFixture.advancedSeat() ? "carried-pilot-chair.png" : "taxi-vehicle.png");
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                if (!NativeVehiclePlayerFixture.mainCanopyHud().isEmpty()) {
                    var canopy = craft.canopy(NativeVehiclePlayerFixture.mainHudPos());
                    NativeVehiclePlayerFixture.require(canopy != null
                            && canopy.canopy().settings().data().material == NativeVehiclePlayerFixture.mainHudMaterial(),
                            "connected craft receives the actual selected Main HUD");
                    com.vandorlabs.neoforge.NativeCanopyHudProof.verify(canopy.canopy());
                    var focus = com.vandorlabs.neoforge.NativeCanopyHudProof.center(canopy.canopy(), canopy.progress());
                    var local = Vec3.atLowerCornerOf(NativeVehiclePlayerFixture.mainHudPos()).add(focus).add(-.5, 0, -.5);
                    var target = craft.position().add(craft.rotateLocalDirection(local, craft.getYRot(), craft.hullPitch()));
                    var forward = craft.rotateLocalDirection(Vec3.atLowerCornerOf(craft.facing().getNormal()), craft.getYRot(), craft.hullPitch());
                    var sightline = target.subtract(p.getEyePosition());
                    double alignment = sightline.normalize().dot(forward);
                    NativeVehiclePlayerFixture.require(alignment > .2,
                            "Main HUD is forward of the ordinary seated eye=" + p.getEyePosition() + " target=" + target);
                    System.out.println("[vandorlabs][canopy-main-hud] forward eye alignment=" + alignment);
                    aim(mc, target);
                    priorHideGui = mc.options.hideGui;
                    mc.options.hideGui = true;
                    stage=22;frames=0;
                    return;
                }
                if (NativeVehiclePlayerFixture.canopies()) {
                    var canopy = craft.canopy(NativeVehiclePlayerFixture.CANOPY);
                    NativeVehiclePlayerFixture.require(canopy != null && canopy.canopy().width() == NativeVehiclePlayerFixture.canopyColumns()
                            && canopy.canopy().settings().data().material == -26 && canopy.canopy().settings().data().channels.isEmpty(),
                            "client receives the joined HUD windshield with private channels omitted");
                    p.setXRot(0);
                    p.setYRot(net.minecraft.core.Direction.NORTH.toYRot());
                    priorHideGui = mc.options.hideGui;
                    mc.options.hideGui = true;
                    stage=22;frames=0;
                    return;
                }
                if(NativeVehiclePlayerFixture.cockpitControls()){
                    stage=61;frames=0;return;
                }
                start=craft.position();mc.options.keyUp.setDown(true);stage=7;frames=0;
            }
            case 61 -> {
                if(frames==1)aimCockpit(mc,false);
                if(frames<6)return;
                NativeVehiclePlayerFixture.require(craft.pointsAtMountedControl(p),"camera picks the authored right keyboard");
                NativeVehicleFlightPlayerChecks.rightClick(mc);
                stage=62;frames=0;
            }
            case 62 -> {
                if((craft.meterSurface(craft.pilotSeat(),0)&15)!=15){
                    if(frames>16){stage=61;frames=0;}
                    return;
                }
                stage=63;frames=0;
            }
            case 63 -> {
                if(frames==1)aimCockpit(mc,true);
                if(frames<6)return;
                NativeVehiclePlayerFixture.require(craft.pointsAtMountedControl(p),"camera picks the authored throttle grip");
                NativeVehicleFlightPlayerChecks.rightClick(mc);
                stage=64;frames=0;
            }
            case 64 -> {
                int expected=THROTTLE_LEVELS[detent];
                int actual=craft.cockpitThrottleLevel(craft.pilotSeat(),0);
                if(actual!=expected){
                    if(frames>16){stage=63;frames=0;}
                    return;
                }
                if((craft.meterSurface(craft.pilotSeat(),0)>>>4&15)!=expected)return;
                if(++detent<THROTTLE_LEVELS.length){stage=63;frames=0;return;}
                snap(mc,"carried-cockpit-throttle.png");
                aimCockpit(mc,false);
                stage=65;frames=0;
            }
            case 65 -> {
                if(frames<6)return;
                snap(mc,"carried-cockpit-keyboard.png");
                start=craft.position();mc.options.keyUp.setDown(true);stage=7;frames=0;
            }
            case 22 -> {
                if (frames < 8) return;
                if (!NativeVehiclePlayerFixture.mainCanopyHud().isEmpty()) {
                    try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                        int ink = com.vandorlabs.neoforge.NativeCanopyHudProof.centeredInk(image);
                        if (frames < 30 && ink < 100) return;
                        if (ink < 100) snap(mc, "carried-canopy-missed-hud.png");
                        NativeVehiclePlayerFixture.require(ink >= 100, "first-person seated view contains the carried glazing HUD: " + ink);
                        System.out.println("[vandorlabs][canopy-main-hud] real mounted HUD pixels=" + ink);
                    }
                }
                snap(mc, "carried-canopy-pilot.png");
                mc.options.hideGui = priorHideGui;
                start=craft.position();mc.options.keyUp.setDown(true);stage=7;frames=0;
            }
            case 41 -> {
                if (Math.abs(craft.wheelSteering(NativeVehiclePlayerFixture.NOSE_WHEEL)) < 12) return;
                NativeVehiclePlayerFixture.require(craft.wheelSteering(NativeVehiclePlayerFixture.LEFT_MAIN) == 0
                        && craft.wheelSteering(NativeVehiclePlayerFixture.RIGHT_MAIN) == 0, "client turns only the tricycle nose wheel");
                snap(mc, "taxi-axles.png");
                next();
            }
            case 42 -> {
                if (!lastMessage.equals("Taxi axle check passed")) return;
                mc.options.keyUp.setDown(false);
                mc.options.keyLeft.setDown(false);
                System.out.println("[vandorlabs][vehicle-player] client PASS tricycle steering from mounted controls");
                mc.stop();
            }
            case 7 -> {
                if (NativeTurntableTaxiFixture.enabled() ? craft.getZ() > 5.05
                        : craft.position().subtract(start).horizontalDistanceSqr()<1.7) return;
                mc.options.keyUp.setDown(false);mc.options.keyJump.setDown(true);next();
            }
            case 8 -> {
                if(frames<8||Math.abs(craft.driveSpeed())>.005)return;
                if (NativeTurntableTaxiFixture.occupied()) {
                    mc.options.keyJump.setDown(false);
                    stage = 102;
                    return;
                }
                mc.options.keyJump.setDown(false);
                if (NativeVehiclePlayerFixture.occupiedSeats()) {
                    p.getInventory().selected=1;stage=10;frames=0;
                } else {
                    mc.options.keyShift.setDown(true);next();
                }
            }
            case 9 -> {
                if(p.getVehicle()!=null)return;
                mc.options.keyShift.setDown(false);
                if (NativeTurntableTaxiFixture.enabled()) {
                    if (!tablePosition(p, NativeTurntableTaxiFixture.PARKED)) return;
                    useBlock(mc, NativeTurntableTaxiFixture.TABLE, Direction.EAST);
                    stage = 94;
                    return;
                }
                p.getInventory().selected=1;next();
            }
            case 90 -> {
                if (table == null || table.getMenu().busy()) return;
                NativeTurntablePlayerChecks.click(table, "RPM:", .998);
                stage++;
            }
            case 91 -> {
                if (table == null || table.getMenu().rpm() != 10) return;
                NativeTurntablePlayerChecks.click(table, "Scan", .5);
                stage++;
            }
            case 92 -> {
                if (table == null || !table.getMenu().captured() || table.getMenu().busy()) return;
                NativeTurntablePlayerChecks.click(table, "Done", .5);
                stage++;
            }
            case 93 -> {
                if (mc.screen == null && lastMessage.equals(NativeTurntableTaxiFixture.SCANNED)
                        && p.distanceToSqr(root.getCenter()) < 9) stage = 0;
            }
            case 94 -> {
                if (table == null || !table.getMenu().captured() || table.getMenu().busy()) return;
                taxiTurnStartYaw = craft.getYRot();
                NativeTurntablePlayerChecks.click(table, "Angle:", .333);
                NativeTurntablePlayerChecks.click(table, "Turn", .5);
                stage++;
            }
            case 95 -> {
                if (table == null || table.getMenu().moving()
                        || !table.getMenu().status().equals("Turntable stopped at 90 degrees")) return;
                if (Math.abs(net.minecraft.util.Mth.wrapDegrees(craft.getYRot() - taxiTurnStartYaw - 90)) > .15F) return;
                NativeTurntablePlayerChecks.click(table, "Done", .5);
                stage++;
            }
            case 96 -> {
                if (mc.screen != null || !lastMessage.equals(NativeTurntableTaxiFixture.ROTATED)
                        || !p.onGround() || p.getVehicle() != null) return;
                var seat = craft.pilotSeat();
                aim(mc, craft.position().add(craft.rotateLocalDirection(Vec3.atLowerCornerOf(seat), craft.getYRot(), 0)).add(0, .55, 0));
                var hit = craft.hit(p);
                if (!seat.equals(hit) && !seat.above().equals(hit)) return;
                mc.gameMode.interact(p, craft, InteractionHand.MAIN_HAND);
                stage++;
                frames = 0;
            }
            case 97 -> {
                if (p.getVehicle() != craft) return;
                if (frames < 12) {
                    mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                    p.setXRot(30);
                    return;
                }
                snap(mc, "turntable-rotated-taxi.png");
                mc.options.keyUp.setDown(true);
                start = craft.position();
                stage++;
            }
            case 98 -> {
                if (craft.getBoundingBox().minX <= 12.25 || craft.getX() <= start.x + 4.1) return;
                NativeVehiclePlayerFixture.require(Math.abs(craft.getZ() - start.z) < .15,
                        "mounted Taxi drives straight off in the rotated direction");
                mc.options.keyUp.setDown(false);
                mc.options.keyJump.setDown(true);
                stage++;
            }
            case 99 -> {
                if (p.getVehicle() == craft) {
                    if (Math.abs(craft.driveSpeed()) >= .005) return;
                    mc.options.keyJump.setDown(false);
                    mc.options.keyShift.setDown(true);
                    return;
                }
                mc.options.keyShift.setDown(false);
                if (!tablePosition(p, NativeTurntableTaxiFixture.OFF)) return;
                useBlock(mc, NativeTurntableTaxiFixture.TABLE, Direction.EAST);
                stage++;
            }
            case 100 -> {
                if (table == null || !table.getMenu().captured() || table.getMenu().busy()) return;
                NativeTurntablePlayerChecks.click(table, "Restore", .5);
                stage++;
            }
            case 101 -> {
                if (table == null || table.getMenu().captured() || table.getMenu().busy()) return;
                System.out.println("[vandorlabs][vehicle-player] client PASS scanned, piloted on, turned, piloted off and restored");
                mc.stop();
            }
            case 102 -> {
                if (p.getVehicle() != craft) throw new AssertionError("Turntable dismounted the original Taxi pilot");
                if (!lastMessage.equals(NativeTurntableTaxiFixture.ROTATED)) return;
                stage = 97;
                frames = 0;
            }
            case 10 -> {
                if(frames<12||!p.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get()))return;
                aim(mc,craft.position().add(0,.5,0));
                if(craft.hit(p)==null)return;
                if (NativeVehiclePlayerFixture.occupiedSeats()) NativeVehicleFlightPlayerChecks.rightClick(mc);
                else mc.gameMode.interact(p,craft,InteractionHand.MAIN_HAND);
                next();
            }
            case 11 -> {
                if(screen==null)return;
                NativeVehiclePlayerFixture.require(screen.getMenu().craft==craft,"carried Controller on the selected entity");
                parking=craft.position();
                if(NativeVehiclePlayerFixture.emergency()) {
                    if(mc.gameMode.getPlayerMode()!=GameType.CREATIVE || !screen.getMenu().offersEmergencyPark())return;
                    press(screen,option(screen,"Emergency Park"));
                } else {
                    NativeVehiclePlayerFixture.require(!screen.getMenu().offersEmergencyPark(), "Survival hides Emergency Park");
                    click(screen);
                }
                next();
            }
            case 12 -> {
                if (NativeVehiclePlayerFixture.occupiedSeats() && !retriedOccupiedParking
                        && lastMessage.equals(NativeVehiclePlayerFixture.PARK_FAULT)) {
                    NativeVehiclePlayerFixture.require(p.getVehicle() == craft && !craft.isRemoved(),
                            "interrupted parking keeps the live mounted pilot on the restored vehicle");
                    retriedOccupiedParking = true;
                    stage=10;frames=0;
                    return;
                }
                if(!craft.isRemoved() || mc.screen!=null)return;
                if (NativeVehiclePlayerFixture.occupiedSeats()
                        && (!(p.getVehicle() instanceof com.vandorlabs.neoforge.seating.NativeChairMount chair)
                            || !BlockPos.containing(parking.x, Math.round(parking.y), parking.z).east().equals(chair.chairPos()))) return;
                if (NativeVehiclePlayerFixture.canopies() && !lastMessage.equals("Vehicle parked")) return;
                for(var pos:BlockPos.betweenClosed(BlockPos.containing(parking).offset(-2,-2,-2),BlockPos.containing(parking).offset(2,2,2))){
                    if(mc.level.getBlockState(pos).is(NativeVehicleBindings.CONTROLLER)){
                        System.out.println("[vandorlabs][vehicle-player] client PASS placed and carried Controller Taxi input park");
                        mc.stop();return;
                    }
                }
            }
            default -> throw new AssertionError(stage);
        }
    }
    private static boolean navigationClick(Minecraft mc, boolean advance) {
        var panel = craft.statusPanels().getFirst();
        int height = panel.projection().height;
        var layout = VehicleStatusLayout.forHeight(height);
        double u = advance ? 24 / 128D : .5;
        double v = advance ? (layout.footerTop + layout.footerBottom) / (2D * height)
                : (layout.autopilotTop + layout.autopilotBottom) / (2D * height);
        var at = panel.pos();
        var quad = panel.projection().surface;
        var point = new Vec3(at.getX() - .5 + Mth.lerp(u, quad.topRight.x, quad.topLeft.x) / 16,
                at.getY() + Mth.lerp(v, quad.topRight.y, quad.bottomRight.y) / 16,
                at.getZ() - .5 + Mth.lerp(v, quad.topRight.z, quad.bottomRight.z) / 16);
        aim(mc, craft.position().add(craft.rotateLocalDirection(point, craft.getYRot(), 0)));
        if (!at.equals(craft.hit(mc.player)) || !craft.pointsAtMountedControl(mc.player)) return false;
        NativeVehicleFlightPlayerChecks.rightClick(mc);
        return true;
    }
    private static void next(){stage++;frames=0;}
    private static void openWaypointRedstone(com.vandorlabs.neoforge.waypoint.NativeWaypointScreen waypoint){
        var tab=waypoint.redstoneTabControl();
        NativeVehiclePlayerFixture.require(waypoint.mouseClicked(tab.getX()+5,tab.getY()+5,0)
                && waypoint.channelsField()!=null && waypoint.delayField()==null, "select the shared Waypoint redstone page");
        waypoint.mouseReleased(tab.getX()+5,tab.getY()+5,0);
    }

    private static void hoverWaypoint(com.vandorlabs.neoforge.waypoint.NativeWaypointScreen waypoint, int height,
                                      boolean departHover) {
        var stop = waypoint.stopModeControl();
        NativeVehiclePlayerFixture.require(waypoint.mouseClicked(stop.getX() + 4, stop.getY() + 4, 0)
                && stop.getMessage().getString().endsWith("Hover"), "choose Hover stop");
        if (departHover) {
            var departure = waypoint.departureModeControl();
            NativeVehiclePlayerFixture.require(waypoint.mouseClicked(departure.getX() + 4, departure.getY() + 4, 1)
                    && departure.getMessage().getString().endsWith("Hover"), "choose Hover departure with previous mode");
        }
        var slider = waypoint.heightControl();
        double x = slider.getX() + 4 + (slider.getWidth() - 8) * height / 16.0;
        double y = slider.getY() + 5;
        NativeVehiclePlayerFixture.require(waypoint.mouseClicked(slider.getX() + 4, y, 0)
                && waypoint.mouseDragged(x, y, 0, x - slider.getX() - 4, 0), "drag the shared Hover height slider");
        waypoint.mouseReleased(x, y, 0);
        NativeVehiclePlayerFixture.require(slider.getIntValue() == height, "set the exact author-selected altitude");
    }

    private static void useBlock(Minecraft mc,BlockPos pos){
        useBlock(mc, pos, Direction.NORTH);
    }

    private static boolean tablePosition(net.minecraft.client.player.LocalPlayer player, String message) {
        return lastMessage.equals(message) && player.getMainHandItem().isEmpty()
                && player.position().distanceToSqr(NativeTurntableTaxiFixture.OPERATOR) < .025;
    }
    private static void useBlock(Minecraft mc, BlockPos pos, Direction face) {
        var target = pos.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        aim(mc,target);mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(target,face,pos,false));
    }
    private static void aimCockpit(Minecraft mc,boolean throttle){
        var seat=craft.pilotSeat();
        var owner=craft.visual().cells().stream().filter(cell->cell.pos().equals(seat)).findFirst().orElseThrow();
        var facing=owner.state().getValue(com.vandorlabs.neoforge.seating.NativeSeatBlock.FACING);
        boolean withdrawn=NativeVehiclePlayerFixture.withdrawnCockpit();
        Vec3 point;
        if(throttle){
            point=com.vandorlabs.neoforge.seating.NativeCockpitSlideChecks.vehicleThrottleTarget(detent%4,withdrawn,facing);
        }else{
            var face=com.vandorlabs.neoforge.seating.NativeCockpitTouch.cockpitFace(facing,0,0,withdrawn?1:0);
            point=face.topLeft().add(face.right().scale(.55)).add(face.down().scale(.25));
        }
        var local=point.add(Vec3.atLowerCornerOf(seat)).add(-.5,0,-.5);
        aim(mc,craft.position().add(craft.rotateLocalDirection(local,craft.getYRot(),craft.hullPitch())));
    }

    private static boolean aimAtAuthoredSeat(Minecraft mc,BlockPos seat){
        var owner=craft.visual().cells().stream().filter(cell->cell.pos().equals(seat)).findFirst().orElseThrow();
        var parts=com.vandorlabs.neoforge.seating.NativeCarriedSeat.cells(seat,owner.state(),owner.appearance());
        for(var cell:craft.visual().cells()){
            if(!parts.contains(cell.pos()))continue;
            var boxes=com.vandorlabs.neoforge.seating.NativeCarriedSeat.collision(cell.state(),owner.appearance());
            for(var box:boxes){
                var local=box.getCenter().add(Vec3.atLowerCornerOf(cell.pos())).add(-.5,0,-.5);
                var target=craft.position().add(craft.rotateLocalDirection(local,craft.getYRot(),craft.hullPitch()));
                aim(mc,target,false);
                var hit=craft.hit(mc.player);
                if(hit!=null&&parts.contains(hit)){aim(mc,target);return true;}
            }
        }
        return false;
    }
    private static void aim(Minecraft mc,Vec3 target){aim(mc,target,true);}
    private static void aim(Minecraft mc,Vec3 target,boolean send){
        var player=mc.player;var d=target.subtract(player.getEyePosition());
        player.setYRot((float)(Math.atan2(-d.x,d.z)*Mth.RAD_TO_DEG));
        player.setXRot((float)(-Math.atan2(d.y,d.horizontalDistance())*Mth.RAD_TO_DEG));
        if(send)player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(),player.getXRot(),player.onGround()));
    }
    private static void click(NativeVehicleControllerScreen screen){
        press(screen,screen.actionButton());
    }
    private static void snap(Minecraft mc,String file) {
        try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            if(file.equals("taxi-vehicle.png")){
                int deck=0,road=0;
                for(int i=0;i<16;i++){
                    int y=image.getHeight()*(510+i)/720;
                    deck+=image.getPixelRGBA(image.getWidth()*505/1280,y)&255;
                    road+=image.getPixelRGBA(image.getWidth()*425/1280,y)&255;
                }
                NativeVehiclePlayerFixture.require(road>16*45&&deck>road*.45,"sunlit carried slab and adjacent road "+deck+"/"+road);
            }
            image.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve(file));
        }catch(java.io.IOException ex){throw new IllegalStateException("Vehicle fixture capture",ex);}
    }
    private static net.minecraft.client.gui.components.Button option(NativeVehicleControllerScreen gui,String label){
        return gui.children().stream().filter(component->component instanceof net.minecraft.client.gui.components.Button button
            &&button.active&&button.getMessage().getString().startsWith(label))
            .map(component->(net.minecraft.client.gui.components.Button)component).findFirst().orElseThrow();
    }
    private static void press(NativeVehicleControllerScreen screen,net.minecraft.client.gui.components.Button button){
        NativeVehiclePlayerFixture.require(screen.mouseClicked(button.getX()+button.getWidth()*.5,button.getY()+10,0),"click real Controller action");
    }
    private NativeVehiclePlayerChecks(){}
}
