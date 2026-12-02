package com.vandorlabs.neoforge.vehicle.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleFlightFixture;
import com.vandorlabs.neoforge.vehicle.NativeVehicleStatus;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import net.minecraft.core.BlockPos;
import com.vandorlabs.neoforge.vehicle.NativeVehicleScreenRowsFixture;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.physics.FlightTuning;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeVehicleFlightPlayerChecks {
    private static final int[] TERRAIN_COLORS = {0x427440, 0x366640, 0x28659b, 0xc7b77c, 0xcbdfe2, 0x7b8281, 0xb77550};
    private static boolean checkedJourneyMap;
    private static int stage, ticks, cameraTicks, boardingAim, statusTicks;
    private static double runwayAltitude;
    private static boolean thrusterResult, cabinResult;
    private static int cabinTicks;
    private static boolean speedResult;
    private static int speedStep, priorSpeedSetting, lastSpeedClick, speedAimTicks;
    private static boolean speedClickPending;
    private static NativeGroundVehicle craft;
    private static boolean captured, becameHigh, assembled;
    private static int arrivalFrame;
    private static boolean arrivalRetired;
    private static final java.lang.reflect.Method USE_ITEM = useItem();

    private static java.lang.reflect.Method useItem() {
        try {
            var method = Minecraft.class.getDeclaredMethod("startUseItem");
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    @SubscribeEvent public static void chat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event) {
        var message = event.getMessage().getString();
        if ((NativeVehicleFlightFixture.enabled() || NativeVehicleScreenRowsFixture.enabled()) && message.equals("Vehicle assembled")) {
            assembled = true;
        }
        if (NativeVehicleFlightFixture.enabled()) {
            if (message.equals(NativeVehicleFlightFixture.CABIN_PASS)) cabinResult = true;
            if (message.equals(NativeVehicleFlightFixture.THRUSTER_PASS)) thrusterResult = true;
            if (message.equals(NativeVehicleFlightFixture.SPEED_SETTLED)) speedResult = true;
            System.out.println("[vandorlabs][vehicle-flight-player] stage=" + stage + " message=" + message);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws ReflectiveOperationException {
        if (!NativeVehicleFlightFixture.enabled()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        if (com.vandorlabs.neoforge.vehicle.NativeVehicleEngineMenuFixture.enabled()) return;
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
        NativeVehicleFlightFixture.require(++ticks < 1500, "client stage " + stage + " pos=" + player.position()
                + " mode=" + mc.gameMode.getPlayerMode() + " hand=" + player.getMainHandItem()
                + " slot=" + player.getInventory().selected + " craft=" + craft);
        if (NativeVehicleFlightFixture.restartPhase().equals("read")) {
            if (!(player.getVehicle() instanceof NativeGroundVehicle restored) || !restored.highFlight()
                    || restored.flightAltitude() <= 1000 || restored.flightReadout().fuel() == 0) return;
            NativeVehicleFlightFixture.require(restored.admitted() && restored.flightReadout().fuel() > 0
                    && Math.hypot(restored.routeX() - restored.getX(), restored.routeZ() - restored.getZ()) > 180,
                    "cold client receives geographic route and attached Pilot Seat");
            System.out.println("[vandorlabs][vehicle-flight-read-player] client PASS watched the original mounted aircraft resume");
            mc.stop();
            return;
        }
        if (stage >= 4 && player.getVehicle() instanceof NativeGroundVehicle active && active.getUUID().equals(craft.getUUID())) craft = active;
        switch (stage) {
            case 0 -> {
                if (!assembled || mc.gameMode.getPlayerMode() != GameType.SURVIVAL || !player.getMainHandItem().isEmpty()) return;
                var found = mc.level.getEntitiesOfClass(NativeGroundVehicle.class, player.getBoundingBox().inflate(10));
                if (found.size() != 1 || !found.getFirst().admitted()
                        || found.getFirst().statusPanels().size() != NativeVehicleFlightFixture.expectedStatusPanels()) return;
                craft = found.getFirst();
                if (player.getVehicle() == craft) {
                    stage++;
                    return;
                }
                var seat = craft.pilotSeat();
                aim(mc, craft.position().add(seat.getX(), seat.getY() + .58, seat.getZ()));
                var hit = craft.hit(player);
                if (!seat.equals(hit) && !seat.above().equals(hit)) {
                    boardingAim = 0;
                    return;
                }
                if (++boardingAim % 8 == 0) mc.gameMode.interact(player, craft, InteractionHand.MAIN_HAND);
            }
            case 1 -> {
                if (player.getVehicle() != craft || !craft.onGround()) return;
                var panel = craft.statusPanels().stream().filter(p -> p.choice() == VehicleInstrument.STATUS.choice).findFirst().orElseThrow();
                var at = panel.pos();
                int height = panel.projection().height;
                var layout = VehicleStatusLayout.forHeight(height);
                if (!NativeVehicleFlightFixture.impact().equals("hover") && statusTicks < 12) {
                    double x = layout.centerX(VehicleStatusLayout.HOVER);
                    double y = layout.centerY(VehicleStatusLayout.HOVER);
                    aimPanel(mc, panel, x / 128, y / height);
                    if (statusTicks == 0) {
                        if (!at.equals(craft.hit(player))) return;
                        NativeVehicleFlightFixture.require(!craft.pointsAtMountedControl(player), "Hover is disabled without a lift package");
                        rightClick(mc);
                    }
                    if (++statusTicks == 12) {
                        NativeVehicleFlightFixture.require(craft.mode() == NativeGroundVehicle.TAXI, "ordinary click on disabled Hover preserves Taxi");
                        snapshot(mc, "vehicle-status-2x2.png");
                    }
                    return;
                }
                double column = layout.centerX(VehicleStatusLayout.FLIGHT);
                double row = layout.centerY(VehicleStatusLayout.FLIGHT);
                aimPanel(mc, panel, column / 128, row / height);
                if (!craft.pointsAtMountedControl(player)) {
                    if (ticks % 40 == 0) System.out.println("[vandorlabs][vehicle-flight-player] Status ray hit=" + craft.hit(player)
                            + " target=" + at + " eye=" + player.getEyePosition() + " pose=" + craft.position());
                    return;
                }
                runwayAltitude = craft.flightAltitude();
                rightClick(mc);
                System.out.println("[vandorlabs][vehicle-flight-player] used actual mouse dispatch on carried Status");
                stage++;
            }
            case 2 -> {
                if (craft.mode() != NativeGroundVehicle.FLIGHT || craft.driveSpeed() < FlightTuning.RUNWAY_TAKEOFF_SPEED - .002) return;
                NativeVehicleFlightFixture.require(craft.hullPitch() == 0 && craft.flightAltitude() <= runwayAltitude + .51,
                        "runway reaches takeoff speed without lifting until pilot pitch-up, initial="
                                + runwayAltitude + " current=" + craft.flightAltitude());
                mc.options.keyDown.setDown(true);
                stage++;
            }
            case 3 -> {
                if (NativeVehicleFlightFixture.speedAutopilot()) {
                    if (!craft.canHoldSpeed() || craft.flightAltitude() < runwayAltitude + 12 || craft.driveSpeed() < 1.13F) return;
                    mc.options.keyDown.setDown(false);
                    mc.options.hideGui = true;
                    stage = 7;
                    return;
                }
                if (NativeVehicleFlightFixture.thrustersOnly()) {
                    boolean climb = craft.flightAltitude() < runwayAltitude + .25 ||
                            craft.flightAltitude() >= 310 && craft.hullPitch() < 14;
                    mc.options.keyDown.setDown(climb);
                    if (thrusterResult) {
                        mc.options.keyDown.setDown(false);
                        NativeVehicleFlightFixture.require(!craft.highFlight() && player.getVehicle() == craft
                                && craft.hullBank() != 0, "client sees the bank pose while still mounted below the geographic flight band");
                        System.out.println("[vandorlabs][vehicle-flight-player] client PASS actual thruster takeoff and approach controls");
                        mc.stop();
                    }
                    return;
                }
                String impact = NativeVehicleFlightFixture.impact();
                if (!impact.isEmpty()) {
                    int expected = impact.equals("hover") ? NativeGroundVehicle.HOVER : NativeGroundVehicle.TAXI;
                    if (craft.mode() != expected) return;
                    // Release pitch-up before asking the recovered Taxi or Hover mode to settle.
                    mc.options.keyDown.setDown(false);
                    if (Math.abs(craft.driveSpeed()) > .005) return;
                    NativeVehicleFlightFixture.require(player.getVehicle() == craft && craft.flightReadout().fuel() > 0
                            && !craft.highFlight(), "connected pilot observes powered terrain-impact recovery");
                    System.out.println("[vandorlabs][vehicle-flight-impact-" + impact + "-player] client PASS seated with matching recovery mode");
                    mc.stop();
                    stage = 6;
                    return;
                }
                if (!craft.highFlight()) return;
                becameHigh = true;
                mc.options.keyDown.setDown(false);
                if (NativeVehicleFlightFixture.cabin()) {
                    stage = 20;
                    return;
                }
                mc.options.keyUp.setDown(true);
                stage++;
            }
            case 20 -> {
                mc.options.keySprint.setDown(true);
                mc.options.keyShift.setDown(true);
                if (!craft.walkingInCabin(player)) return;
                mc.options.keyShift.setDown(false);
                mc.options.keySprint.setDown(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                stage++;
            }
            case 21 -> {
                var feet = craft.cabinFeet(player);
                if (feet == null) return;
                cabinLook(mc, -1);
                mc.options.keyUp.setDown(true);
                if (feet.z > -3.16) return;
                NativeVehicleFlightFixture.require(feet.z > -3.22 && player.getVehicle() == craft,
                        "connected standing rider stops at the cabin wall");
                if (++cabinTicks < 12) return;
                mc.options.keyUp.setDown(false);
                cabinTicks = 0;
                stage = 26;
            }
            case 26 -> {
                var side = craft.rotateLocalDirection(new Vec3(1, -.45, 0), craft.getYRot(), 0, 0);
                aim(mc, player.getEyePosition().add(side));
                mc.getToasts().clear();
                if (++cabinTicks < 8) return;
                var renderer = (net.minecraft.client.renderer.entity.player.PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
                NativeVehicleFlightFixture.require(!renderer.getModel().riding, "third-person renderer shows the standing rider's legs");
                snapshot(mc, "flight-cabin-standing.png");
                mc.options.keyJump.setDown(true);
                stage = 22;
            }
            case 22 -> {
                var feet = craft.cabinFeet(player);
                if (feet == null || feet.y < .4) return;
                mc.options.keyJump.setDown(false);
                stage++;
            }
            case 23 -> {
                var feet = craft.cabinFeet(player);
                if (feet == null) return;
                cabinLook(mc, 1);
                mc.options.keyUp.setDown(true);
                if (feet.z < -1.55) return;
                mc.options.keyUp.setDown(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                stage++;
            }
            case 24 -> {
                if (cabinResult && !craft.walkingInCabin(player)) {
                    NativeVehicleFlightFixture.require(player.getVehicle() == craft, "ordinary right-click reseats without dismount");
                    System.out.println("[vandorlabs][vehicle-flight-player] client PASS keyboard walking, wall, jump, standing model and right-click reseating");
                    mc.stop();
                    stage = 25;
                    return;
                }
                if (!craft.walkingInCabin(player)) return;
                var seat = craft.pilotSeat();
                aim(mc, craft.toWorld(seat, new Vec3(seat.getX(), seat.getY() + .55, seat.getZ())));
                if (ticks % 6 == 0 && craft.pointsAtMountedControl(player)) rightClick(mc);
            }
            case 7 -> checkSpeedPanel(mc);
            case 4 -> {
                if (craft.hullPitch() > 1) return;
                mc.options.keyUp.setDown(false);
                stage++;
            }
            case 5 -> {
                if (craft.highFlight()) {
                    if (Boolean.getBoolean("vandorlabs.vehicleJourneyMap") && !checkedJourneyMap
                            && Math.hypot(craft.routeX()-craft.getX(),craft.routeZ()-craft.getZ())>10) {
                        checkJourneyMap(player, craft);
                        checkedJourneyMap=true;
                        System.out.println("installed JourneyMap geographic map and waypoint positions PASS");
                    }
                    if (NativeVehicleFlightFixture.restartPhase().equals("write") && craft.flightAltitude() > 1000
                            && Math.hypot(craft.routeX() - craft.getX(), craft.routeZ() - craft.getZ()) > 260) {
                        System.out.println("[vandorlabs][vehicle-flight-write-player] client PASS powered aircraft still mounted at save");
                        mc.stop();
                        stage++;
                        return;
                    }
                    if (!captured && craft.flightAltitude() > 1000) {
                        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        mc.options.hideGui = true;
                        player.setYRot(NativeVehicleFlightFixture.normalTerrain() ? -55 : -90);
                        player.setXRot(38);
                        if (++cameraTicks < 8 || cameraTicks % 8 != 0 || !NativeCruiseSky.ready(craft)) return;
                        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                            int[] terrainPixels = terrainPixels(image);
                            int bandCount = 0;
                            for (int count : terrainPixels) if (count >= 64) bandCount++;
                            boolean terrainVisible = NativeVehicleFlightFixture.normalTerrain() ? bandCount >= 2 : terrainPixels[0] >= 64;
                            boolean exhaustVisible = hasCarriedAfterburner(mc, craft);
                            if ((!terrainVisible || !exhaustVisible) && cameraTicks < 64) return;
                            image.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve("maxwell-flight-cruise.png"));
                            NativeVehicleFlightFixture.require(terrainVisible,
                                    "camera can see seeded terrain, pixels=" + java.util.Arrays.toString(terrainPixels));
                            NativeVehicleFlightFixture.require(exhaustVisible, "afterburner particles originate from the carried Maxwell at altitude");
                        } catch (java.io.IOException error) {
                            throw new IllegalStateException("Native high-flight capture", error);
                        }
                        captured = true;
                        if (NativeVehicleFlightFixture.visualArrival()) player.setXRot(60);
                        else {
                            mc.options.setCameraType(CameraType.FIRST_PERSON);
                            mc.options.hideGui = false;
                        }
                    }
                    return;
                }
                if (NativeVehicleFlightFixture.visualArrival() && becameHigh && !arrivalRetired) {
                    player.setXRot(70);
                    if (arrivalFrame == 0 && NativeCruiseSky.arrivalRendered(craft)) {
                        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                            for (int count : terrainPixels(image)) {
                                if (count < 64) continue;
                                arrivalFrame = ticks;
                                image.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve("maxwell-arrival-seed.png"));
                                break;
                            }
                        } catch (java.io.IOException failure) {
                            throw new IllegalStateException("Native arrival seed capture", failure);
                        }
                    } else if (arrivalFrame != 0 && !NativeCruiseSky.ready(craft)) {
                        NativeVehicleFlightFixture.require(ticks - arrivalFrame < 54 && player.getVehicle() == craft,
                                "compiled destination retires the seed view while the pilot remains aboard, elapsed="
                                        + (ticks - arrivalFrame) + " mounted=" + (player.getVehicle() == craft));
                        snapshot(mc, "maxwell-arrival-terrain.png");
                        arrivalRetired = true;
                        System.out.println("[vandorlabs][vehicle-flight-player] client arrived terrain compiled and seed projection retired in "
                                + (ticks - arrivalFrame) + " ticks");
                    }
                }
                if (!becameHigh || craft.mode() != NativeGroundVehicle.TAXI) return;
                NativeVehicleFlightFixture.require(!NativeVehicleFlightFixture.visualArrival() || arrivalRetired,
                        "the rendered seed view was replaced by compiled terrain, seed frame=" + arrivalFrame);
                NativeVehicleFlightFixture.require(player.getVehicle() == craft && captured
                        && craft.flightReadout().fuel() == 0, "client observed terrain projection and mounted safe landing");
                System.out.println("[vandorlabs][vehicle-flight-player] client PASS actual Flight controls, carried afterburner and seeded horizon with mounted landing");
                mc.stop();
                stage++;
            }
            default -> {}
        }
    }

    static boolean assemblyConfirmed() { return assembled; }

    private static void checkJourneyMap(LocalPlayer player, NativeGroundVehicle craft) throws ReflectiveOperationException {
        var expected = player.position().add(craft.routeX() - craft.getX(), craft.flightAltitude() - craft.getY(),
                craft.routeZ() - craft.getZ());
        var block = BlockPos.containing(expected);
        var cache = Class.forName("journeymap.client.data.DataCache");
        var dto = cache.getMethod("getEntityDTO", LivingEntity.class)
                .invoke(cache.getField("INSTANCE").get(null), player);
        var dtoType = dto.getClass();
        dtoType.getMethod("update", LivingEntity.class, boolean.class).invoke(dto, player, false);
        var actual = (Vec3) dtoType.getMethod("getPosition").invoke(dto);
        NativeVehicleFlightFixture.require(actual.distanceToSqr(expected) < 1e-8
                        && Math.abs(dtoType.getField("posX").getDouble(dto) - expected.x) < 1e-5
                        && Math.abs(dtoType.getField("posY").getDouble(dto) - expected.y) < 1e-5
                        && Math.abs(dtoType.getField("posZ").getDouble(dto) - expected.z) < 1e-5,
                "installed JourneyMap position follows the rider at geographic altitude");

        var factory = Class.forName("journeymap.api.client.waypoint.ClientWaypointFactoryImpl");
        var waypoint = factory.getMethod("of", LocalPlayer.class).invoke(null, player);
        var waypointAt = (Vec3) waypoint.getClass().getMethod("getPosition").invoke(waypoint);
        NativeVehicleFlightFixture.require(BlockPos.containing(waypointAt).equals(block),
                "new JourneyMap waypoint records the geographic position " + waypointAt + " expected " + block);

        var manager = Class.forName("journeymap.client.ui.UIManager");
        var minimap = manager.getMethod("getMinimap").invoke(manager.getField("INSTANCE").get(null));
        var caption = (String) minimap.getClass().getMethod("getLocation").invoke(minimap);
        var coordinates = java.util.regex.Pattern.compile("-?\\d+").matcher(caption).results()
                .map(match -> Integer.parseInt(match.group())).toList();
        NativeVehicleFlightFixture.require(coordinates.contains(block.getX()) && coordinates.contains(block.getY())
                        && coordinates.contains(block.getZ()),
                "JourneyMap minimap shows geographic coordinates " + caption + " expected " + block);
    }

    private static int[] terrainPixels(NativeImage image) {
        int[] counts = new int[TERRAIN_COLORS.length];
        for (int y = image.getHeight() / 3; y < image.getHeight(); y += 3) {
            for (int x = 0; x < image.getWidth(); x += 3) {
                int color = image.getPixelRGBA(x, y);
                for (int index = 0; index < TERRAIN_COLORS.length; index++) {
                    if (matchesColor(color, TERRAIN_COLORS[index])) {
                        counts[index]++;
                        break;
                    }
                }
            }
        }
        return counts;
    }

    private static void snapshot(Minecraft mc, String name) {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve(name));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Native Vehicle Status capture", failure);
        }
    }

    private static boolean hasCarriedAfterburner(Minecraft client, NativeGroundVehicle craft) {
        boolean[] found = {false};
        var origin = craft.position();
        client.particleEngine.iterateParticles(particle -> {
            if (particle.getClass().getSimpleName().equals("NativePropulsionParticle")
                    && particle.getRenderBoundingBox(1).distanceToSqr(origin) <= 16 * 16) found[0] = true;
        });
        return found[0];
    }

    private static boolean matchesColor(int rgba, int rgb) {
        return Math.abs((rgba & 255) - (rgb >>> 16 & 255)) <= 9
                && Math.abs((rgba >>> 8 & 255) - (rgb >>> 8 & 255)) <= 9
                && Math.abs((rgba >>> 16 & 255) - (rgb & 255)) <= 9;
    }

    private static void checkSpeedPanel(Minecraft mc) {
        mc.getToasts().clear();
        int[] actions = {SpeedAutopilotPanel.CAPTURE, SpeedAutopilotPanel.TOGGLE, SpeedAutopilotPanel.DECREASE,
                SpeedAutopilotPanel.INCREASE, SpeedAutopilotPanel.DECREASE, SpeedAutopilotPanel.HEADING_CAPTURE,
                SpeedAutopilotPanel.HEADING_TOGGLE, SpeedAutopilotPanel.HEADING_INCREASE, SpeedAutopilotPanel.HEADING_DECREASE,
                SpeedAutopilotPanel.HEADING_TOGGLE, SpeedAutopilotPanel.TOGGLE};
        var primary = NativeVehicleFlightFixture.splitControls() ? NativeVehicleFlightFixture.STATUS : NativeVehicleFlightFixture.SPEED_FULL;
        BlockPos[] places = {primary, NativeVehicleFlightFixture.SPEED_HALF,
                NativeVehicleFlightFixture.SPEED_GLASS, primary,
                NativeVehicleFlightFixture.SPEED_GLASS, primary, NativeVehicleFlightFixture.SPEED_HALF, primary,
                NativeVehicleFlightFixture.SPEED_GLASS, primary, NativeVehicleFlightFixture.SPEED_GLASS};
        NativeVehicleFlightFixture.require(craft.hasSpeedModule() && craft.canHoldSpeed() && mc.player.getVehicle() == craft,
                "mounted powered aircraft exposes speed controls");
        if (speedStep == actions.length) {
            finishSpeedCheck(mc);
            return;
        }
        boolean heading = SpeedAutopilotPanel.heading(actions[speedStep]);
        int setting = heading ? craft.headingHoldSetting() : craft.speedHoldSetting();
        if (speedClickPending) {
            if (setting == priorSpeedSetting) {
                NativeVehicleFlightFixture.require(ticks - lastSpeedClick < 40, "speed panel click reached authority step=" + speedStep);
                return;
            }
            var expected = switch (speedStep) {
                case 0 -> setting < -684;
                case 1, 6, 9, 10 -> setting == -priorSpeedSetting;
                case 2, 4 -> setting == Math.max(684, priorSpeedSetting - 100);
                case 5 -> setting<0;
                case 7,8 -> setting==com.vandorlabs.physics.FlightHeadingHold.change(priorSpeedSetting,actions[speedStep],0);
                case 3 -> setting == priorSpeedSetting + 100;
                default -> false;
            };
            NativeVehicleFlightFixture.require(expected, "matched shared speed panel action " + speedStep + " target=" + setting);
            speedStep++;
            speedAimTicks = 0;
            speedClickPending = false;
            return;
        }
        if (speedStep == actions.length - 1 && !speedResult) return;
        var at = places[speedStep];
        var aim = speedAim(at, actions[speedStep]);
        aim(mc, craft.position().add(craft.rotateLocalDirection(aim, craft.getYRot(), craft.hullPitch())));
        if (!at.equals(craft.hit(mc.player)) || !craft.pointsAtMountedControl(mc.player)) {
            speedAimTicks = 0;
            if (ticks % 40 == 0) System.out.println("[vandorlabs][vehicle-speed-autopilot-player] step=" + speedStep
                    + " hit=" + craft.hit(mc.player) + " target=" + at + " aim=" + aim + " eye=" + mc.player.getEyePosition());
            return;
        }
        if (++speedAimTicks < 6) return;
        if (speedStep <= 2) snapshot(mc, "speed-autopilot-" + speedStep + ".png");
        priorSpeedSetting = setting;
        lastSpeedClick = ticks;
        speedClickPending = true;
        rightClick(mc);
    }

    private static void finishSpeedCheck(Minecraft mc) {
        if (ticks - lastSpeedClick < 12) return;
        System.out.println(NativeVehicleFlightFixture.splitControls()
                ? "[vandorlabs][vehicle-speed-autopilot-player] client PASS bottom Status selects Flight and the same Screen's top Autopilot changes speed"
                : "[vandorlabs][vehicle-speed-autopilot-player] client PASS full, half and glass clicks change the mounted speed setting");
        mc.stop();
    }

    private static Vec3 speedAim(BlockPos at, int action) {
        int width = 128;
        double x = (SpeedAutopilotPanel.left(action) + SpeedAutopilotPanel.right(action)) / (2D * width);
        if (at.equals(NativeVehicleFlightFixture.SPEED_GLASS)) {
            var pane = craft.visual().cells().stream().filter(cell -> cell.pos().equals(at)).findFirst().orElseThrow();
            var display = NativeGlassDisplay.fromSnapshot(at, pane.state(), pane.appearance());
            var face = display.faces()[0];
            double y = speedRow(action, GlassVehicleDisplay.HEIGHT);
            return new Vec3(at.getX() - .5 + Mth.lerp(x, face[1], face[0])/16,
                    at.getY() + Mth.lerp(y, face[4], face[2])/16,
                    at.getZ() - .5 + (Mth.lerp(y, face[5], face[3]) + display.depth())/16);
        }
        var panel = craft.statusPanels().stream().filter(p -> p.pos().equals(at) && p.choice() == VehicleInstrument.AUTOPILOT.choice)
                .findFirst().orElseThrow();
        return panelPoint(panel, x, speedRow(action, panel.projection().height));
    }

    private static void aimPanel(Minecraft mc, NativeVehicleStatus.Panel panel, double column, double row) {
        var target = panelPoint(panel, column, row);
        aim(mc, craft.position().add(craft.rotateLocalDirection(target, craft.getYRot(), craft.hullPitch())));
    }

    private static Vec3 panelPoint(NativeVehicleStatus.Panel panel, double x, double y) {
        var at = panel.pos();
        var quad = panel.projection().surface;
        return new Vec3(at.getX() - .5 + Mth.lerp(x, quad.topRight.x, quad.topLeft.x)/16,
                at.getY() + Mth.lerp(y, quad.topRight.y, quad.bottomRight.y)/16,
                at.getZ() - .5 + Mth.lerp(y, quad.topRight.z, quad.bottomRight.z)/16);
    }

    private static double speedRow(int action, int height) {
        return (SpeedAutopilotPanel.top(action, height) + SpeedAutopilotPanel.bottom(action, height)) / (2D * height);
    }

    private static void cabinLook(Minecraft mc, int direction) {
        var player = mc.player;
        var heading = craft.rotateLocalDirection(new Vec3(0, 0, direction), craft.getYRot(), 0, 0);
        aim(mc, player.getEyePosition().add(heading));
    }

    static void rightClick(Minecraft mc) {
        try {
            USE_ITEM.invoke(mc);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Invoke ordinary right-click", failure);
        }
    }

    static void aim(Minecraft mc, Vec3 target) {
        var player = mc.player;
        var delta = target.subtract(player.getEyePosition());
        player.setYRot((float)(Math.atan2(-delta.x, delta.z) * Mth.RAD_TO_DEG));
        player.setXRot((float)(-Math.atan2(delta.y, delta.horizontalDistance()) * Mth.RAD_TO_DEG));
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
    }

    private NativeVehicleFlightPlayerChecks() {}
}
