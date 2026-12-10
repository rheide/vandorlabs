#!/bin/bash
# Headless Forge 1.12.2 client launcher for Vandor Labs rendering tests.
set -e
REPRO_OUT=${VANDOR_LABS_REPRO_OUT:-"$(dirname "$0")/shots"}
mkdir -p "$REPRO_OUT"
REPRO_OUT=$(readlink -f "$REPRO_OUT")
cd "$(dirname "$0")/runtime"
JAVA=/usr/lib/jvm/java-8-openjdk-amd64/bin/java
FORGE_VERSION=${VANDOR_LABS_TEST_FORGE_VERSION:-14.23.5.2864}
FORGE_JAR=${VANDOR_LABS_TEST_FORGE_JAR:-forge/forge-universal-$FORGE_VERSION.jar}
if [[ ! -f "$FORGE_JAR" ]]; then echo "Forge $FORGE_VERSION JAR missing: $FORGE_JAR" >&2; exit 2; fi
# Resolve client classes before the universal JAR's manifest classpath. An
# installed server's adjacent vanilla server JAR otherwise shadows client classes.
CP=$(grep -v '^forge/forge-universal-.*\.jar$' cp.txt | paste -sd:)
CP="$CP:$FORGE_JAR"
# IE uses Forge's Trove 3 collection classes, absent from the minimal vanilla classpath.
TROVE_JAR=$(find "$HOME/.gradle/caches/modules-2/files-2.1/net.sf.trove4j/trove4j/3.0.3" -name trove4j-3.0.3.jar 2>/dev/null | head -n 1)
# Thaumcraft uses Forge's Scala runtime during client model baking.
SCALA_JAR=$(find "$HOME/.gradle/caches/modules-2/files-2.1/org.scala-lang/scala-library/2.11.1" -name scala-library-2.11.1.jar 2>/dev/null | head -n 1)
if [ -z "$TROVE_JAR" ]; then echo "preflight: trove4j-3.0.3.jar is missing from the Gradle cache; run a Forge Gradle build once" >&2; exit 2; fi
CP="$CP:$TROVE_JAR:$SCALA_JAR"
if [ -n "${VANDOR_LABS_TEST_EXTRA_LIBRARIES:-}" ]; then
  EXTRA_CP=$(find "$VANDOR_LABS_TEST_EXTRA_LIBRARIES" -name '*.jar' | LC_ALL=C sort | paste -sd:)
  CP="$CP:$EXTRA_CP"
fi
BENCH_GAME_DIR=${VANDOR_LABS_TEST_GAME_DIR:-"$PWD/game"}
mkdir -p "$BENCH_GAME_DIR"
python3 - "$BENCH_GAME_DIR/options.txt" <<'PY'
import sys
from pathlib import Path
p = Path(sys.argv[1])
lines = p.read_text().splitlines() if p.exists() else []
lines = [line for line in lines if not line.startswith(('soundCategory_master:', 'pauseOnLostFocus:'))]
p.write_text('\n'.join(lines + ['soundCategory_master:0.0', 'pauseOnLostFocus:false']) + '\n')
PY
CAPTURE_JVM=("-Dvandorlabs.largeBenchmarkFamilies=${VANDOR_LABS_BENCH_FAMILIES:-false}" "-Dvandorlabs.largeBenchmarkTerrain=${VANDOR_LABS_BENCH_TERRAIN:-false}" "-Dvandorlabs.largeBenchmarkMovingSamples=${VANDOR_LABS_BENCH_MOVING_SAMPLES:-${VANDOR_LABS_BENCH_SAMPLES:-60}}" "-Dvandorlabs.largeBenchmarkCompare=${VANDOR_LABS_BENCH_COMPARE:-false}" "-Dvandorlabs.largeBenchmarkSamples=${VANDOR_LABS_BENCH_SAMPLES:-60}" "-Dvandorlabs.largeBenchmarkWarmFrames=${VANDOR_LABS_BENCH_WARM_FRAMES:-50}" "-Dvandorlabs.largeVehicleBenchmark=${VANDOR_LABS_LARGE_VEHICLE_BENCHMARK:-false}" "-Dvandorlabs.vehicleDiagnostics=${VANDOR_LABS_LARGE_VEHICLE_BENCHMARK:-false}" "-Dvandorlabs.reactorGlassChecksOnly=${VANDOR_LABS_REACTOR_GLASS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armForeignOnly=${VANDOR_LABS_ARM_FOREIGN_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.screenModeChecksOnly=${VANDOR_LABS_SCREEN_MODE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.cruiseChecksOnly=${VANDOR_LABS_CRUISE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.pulseScreenChecksOnly=${VANDOR_LABS_PULSE_SCREEN_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.shapeDialogChecksOnly=${VANDOR_LABS_SHAPE_DIALOG_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.glassDialogChecksOnly=${VANDOR_LABS_GLASS_DIALOG_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.mountedControlDialogChecksOnly=${VANDOR_LABS_MOUNTED_CONTROL_DIALOG_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.controlLatchLevelsChecksOnly=${VANDOR_LABS_CONTROL_LATCH_LEVELS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.retiredGlassClientOnly=${VANDOR_LABS_RETIRED_GLASS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.filesystemDiscoveryChecksOnly=${VANDOR_LABS_FILESYSTEM_DISCOVERY_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.stairSettingsChecksOnly=${VANDOR_LABS_STAIR_SETTINGS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.controlMountSettingsChecksOnly=${VANDOR_LABS_CONTROL_MOUNT_SETTINGS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.thrusterLeverChecksOnly=${VANDOR_LABS_THRUSTER_LEVER_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.materialSpriteChecksOnly=${VANDOR_LABS_MATERIAL_SPRITE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.cubeReferenceExportOnly=${VANDOR_LABS_CUBE_REFERENCE_EXPORT_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.cubeJoiningChecksOnly=${VANDOR_LABS_CUBE_JOINING_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.directionalJoinChecksOnly=${VANDOR_LABS_DIRECTIONAL_JOIN_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.channelSourceIndexChecksOnly=${VANDOR_LABS_CHANNEL_SOURCE_INDEX_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.triggerStateChecksOnly=${VANDOR_LABS_TRIGGER_STATE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.segmentedDoorChecksOnly=${VANDOR_LABS_SEGMENTED_DOOR_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.savedCouplingChecksOnly=${VANDOR_LABS_SAVED_COUPLING_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.savedHoverChecksOnly=${VANDOR_LABS_SAVED_HOVER_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.couplerArticulationChecksOnly=${VANDOR_LABS_COUPLER_ARTICULATION_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.rampAxisChecksOnly=${VANDOR_LABS_RAMP_AXIS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.rftoolsBuilderChecksOnly=${VANDOR_LABS_RFTOOLS_BUILDER_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.furnitureChecksOnly=${VANDOR_LABS_FURNITURE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.screenChipChecksOnly=${VANDOR_LABS_SCREEN_CHIP_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.infuserGuiChecksOnly=${VANDOR_LABS_INFUSER_GUI_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.coreIconsChecksOnly=${VANDOR_LABS_CORE_ICONS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.rampDialogChecksOnly=${VANDOR_LABS_RAMP_DIALOG_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.machineJeiChecksOnly=${VANDOR_LABS_MACHINE_JEI_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.circuitBuilderChecksOnly=${VANDOR_LABS_CIRCUIT_BUILDER_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.synthesisTowerChecksOnly=${VANDOR_LABS_SYNTHESIS_TOWER_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.maxwellDriveChecksOnly=${VANDOR_LABS_MAXWELL_DRIVE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.moduleRackChecksOnly=${VANDOR_LABS_MODULE_RACK_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.vehicleSafeParkChecksOnly=${VANDOR_LABS_VEHICLE_SAFE_PARK_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.vehicleStatusChecksOnly=${VANDOR_LABS_VEHICLE_STATUS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.vehicleDesignChecksOnly=${VANDOR_LABS_VEHICLE_DESIGN_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.vehicleRenderCostChecksOnly=${VANDOR_LABS_VEHICLE_RENDER_COST_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.segmentedDoorBenchmarkOnly=${VANDOR_LABS_SEGMENTED_DOOR_BENCHMARK_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.segmentedTallChecksOnly=${VANDOR_LABS_SEGMENTED_TALL_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.segmentedDoorLegacyChecksOnly=${VANDOR_LABS_SEGMENTED_DOOR_LEGACY_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.denseRenderChecksOnly=${VANDOR_LABS_DENSE_RENDER_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.foreignBuildingChecksOnly=${VANDOR_LABS_FOREIGN_BUILDING_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.legacyVehicleFixture=$PWD/../fixtures/legacy-vehicle-controller-2.6.nbt")
CAPTURE_JVM+=("-Dvandorlabs.taxiVisibilityChecksOnly=${VANDOR_LABS_TAXI_VISIBILITY_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.taxiLanding27ChecksOnly=${VANDOR_LABS_TAXI_LANDING27_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.transmissionChecksOnly=${VANDOR_LABS_TRANSMISSION_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.artwork27ChecksOnly=${VANDOR_LABS_ARTWORK27_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.couplingChecksOnly=${VANDOR_LABS_COUPLING_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.utility26ChecksOnly=${VANDOR_LABS_UTILITY26_CHECKS_ONLY:-false}")
if [ "${VANDOR_LABS_DISH_CONTINUITY_ONLY:-false}" = true ]; then
    CAPTURE_JVM+=("-Dvandorlabs.savedOculusChecks=true" "-Dvandorlabs.dishContinuity=true" "-XX:CompileCommand=exclude,net/minecraft/client/renderer/Tessellator.getInstance" "-XX:CompileCommand=exclude,net/minecraft/client/renderer/Tessellator.func_178181_a")
fi
if [ "${VANDOR_LABS_CORE_HANDOFF_ONLY:-false}" = true ]; then
    CAPTURE_JVM+=("-Dvandorlabs.savedOculusChecks=true" "-Dvandorlabs.coreHandoff=true" "-XX:CompileCommand=exclude,net/minecraft/client/renderer/Tessellator.getInstance" "-XX:CompileCommand=exclude,net/minecraft/client/renderer/Tessellator.func_178181_a")
fi
CAPTURE_JVM+=("-Dvandorlabs.redstoneTabDispatchOnly=${VANDOR_LABS_REDSTONE_TAB_DISPATCH_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.hoverControlsChecksOnly=${VANDOR_LABS_HOVER_CONTROLS_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.vehicleTaxiChecksOnly=${VANDOR_LABS_VEHICLE_TAXI_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.vehicleRampChecksOnly=${VANDOR_LABS_VEHICLE_RAMP_CHECKS_ONLY:-false}" "-Dvandorlabs.vehicleRampFixture=$PWD/../fixtures/vehicle-ramps-2.6.nbt")
CAPTURE_JVM+=("-Dvandorlabs.copySurfaceChecksOnly=${VANDOR_LABS_COPY_SURFACE_CHECKS_ONLY:-false}" "-Dvandorlabs.copySurfaceFixture=$PWD/../fixtures/copy-surfaces-2.6.nbt")
CAPTURE_JVM+=("-Dvandorlabs.armResourceIndicatorOnly=${VANDOR_LABS_ARM_RESOURCE_INDICATOR_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.cornerGlassOnly=${VANDOR_LABS_CORNER_GLASS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.trapdoorGroupOnly=${VANDOR_LABS_TRAPDOOR_GROUP_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.horizontalDoorChecksOnly=${VANDOR_LABS_HORIZONTAL_DOOR_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armWallOnly=${VANDOR_LABS_ARM_WALL_ONLY:-false}" "-Dvandorlabs.armWallFixture=${VANDOR_LABS_ARM_WALL_FIXTURE:-$PWD/../fixtures/arm-wall-rotating-2.6.nbt}")
CAPTURE_JVM+=("-Dvandorlabs.armSecondFixture=${VANDOR_LABS_ARM_SECOND_FIXTURE:-}")
CAPTURE_JVM+=("-Dvandorlabs.armSavedFixture=${VANDOR_LABS_ARM_SAVED_FIXTURE:-}")
CAPTURE_JVM+=("-Dvandorlabs.joinedArmDocs=${VANDOR_LABS_JOINED_ARM_DOCS:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armRiderOnly=${VANDOR_LABS_ARM_RIDER_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armEndpointOnly=${VANDOR_LABS_ARM_ENDPOINT_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armJoinedOnly=${VANDOR_LABS_ARM_JOINED_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armMiningOnly=${VANDOR_LABS_ARM_MINING_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armCoreOnly=${VANDOR_LABS_ARM_CORE_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armCoreUseOnly=${VANDOR_LABS_ARM_CORE_USE_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.signChecksOnly=${VANDOR_LABS_SIGN_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armStartOnly=${VANDOR_LABS_ARM_START_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armPushOnly=${VANDOR_LABS_ARM_PUSH_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armImprovementsOnly=${VANDOR_LABS_ARM_IMPROVEMENTS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armLiveChecks=${VANDOR_LABS_ARM_LIVE_CHECKS:-false}")
CAPTURE_JVM+=("-Dvandorlabs.armPlacementOnly=${VANDOR_LABS_ARM_PLACEMENT_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.mekanismTankOnly=${VANDOR_LABS_MEKANISM_TANK_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.mekanismTankRestart=${VANDOR_LABS_MEKANISM_TANK_RESTART:-}")
CAPTURE_JVM+=("-Dvandorlabs.armLiveStart=${VANDOR_LABS_ARM_LIVE_START:-0}")
CAPTURE_JVM+=("-Dvandorlabs.armRecoveryPhase=${VANDOR_LABS_ARM_RECOVERY_PHASE:-}")
CAPTURE_JVM+=("-Dvandorlabs.navigationModuleChecksOnly=${VANDOR_LABS_NAVIGATION_MODULE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.navigationVehicleChecksOnly=${VANDOR_LABS_NAVIGATION_VEHICLE_CHECKS_ONLY:-false}" "-Dvandorlabs.navigationVehiclePhase=${VANDOR_LABS_NAVIGATION_VEHICLE_PHASE:-write}")
CAPTURE_JVM+=("-Dvandorlabs.applianceChecksOnly=${VANDOR_LABS_APPLIANCE_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.observerPerformanceOnly=${VANDOR_LABS_OBSERVER_PERFORMANCE_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.navigationPerformanceOnly=${VANDOR_LABS_NAVIGATION_PERFORMANCE_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.navigationWorldChecksOnly=${VANDOR_LABS_NAVIGATION_WORLD_CHECKS_ONLY:-false}")
CAPTURE_JVM+=("-Dvandorlabs.bridgeMachineChecksOnly=${VANDOR_LABS_BRIDGE_MACHINE_CHECKS_ONLY:-false}" "-Dvandorlabs.machineBuildDocsOnly=${VANDOR_LABS_MACHINE_BUILD_DOCS_ONLY:-false}")
if [ "${VANDOR_LABS_DOCUMENTATION_ANIMATIONS:-false}" = true ] || [ "${VANDOR_LABS_DOCUMENTATION_DOOR_GIF:-false}" = true ]; then
  CAPTURE_JVM+=(-XX:+UseG1GC -XX:+PrintGCDetails -XX:+PrintGCTimeStamps "-Xloggc:$REPRO_OUT/gc.log")
fi
CLIENT_NAME=${VANDOR_LABS_TEST_USERNAME:-REPROBOT}
if [ -n "${VANDOR_LABS_CABIN_PEER_PORT:-}" ]; then
  CLIENT_NAME=CrewPeer
  set -- "$@" --server 127.0.0.1 --port "$VANDOR_LABS_CABIN_PEER_PORT"
fi
exec xvfb-run -a --server-args="-screen 0 1280x720x24 -ac +extension GLX +render -noreset" \
  env LIBGL_ALWAYS_SOFTWARE=1 \
  "$JAVA" "-Xmx${VANDOR_LABS_TEST_HEAP:-3G}" "${CAPTURE_JVM[@]}" \
  -Dvandorlabs.solidHousingChecksOnly="${VANDOR_LABS_SOLID_HOUSING_CHECKS_ONLY:-false}" \
  -Dvandorlabs.surfaceArmChecksOnly="${VANDOR_LABS_SURFACE_ARM_CHECKS_ONLY:-false}" \
  -Dvandorlabs.shaderStartupChecksOnly="${VANDOR_LABS_SHADER_STARTUP_CHECKS_ONLY:-false}" \
  -Dvandorlabs.displayActivationChecksOnly="${VANDOR_LABS_DISPLAY_ACTIVATION_CHECKS_ONLY:-false}" \
  -Dvandorlabs.displayMaterialChecksOnly="${VANDOR_LABS_DISPLAY_MATERIAL_CHECKS_ONLY:-false}" \
  -Dvandorlabs.screenCatalogChecksOnly="${VANDOR_LABS_SCREEN_CATALOG_CHECKS_ONLY:-false}" \
  -Dvandorlabs.glassDisplayOrderOnly="${VANDOR_LABS_GLASS_DISPLAY_ORDER_ONLY:-false}" \
  -Dvandorlabs.glassExistingScene="${VANDOR_LABS_TEST_EXISTING_GLASS_SCENE:-false}" \
  -Dvandorlabs.displayExpansionChecksOnly="${VANDOR_LABS_DISPLAY_EXPANSION_CHECKS_ONLY:-false}" \
  -Dvandorlabs.classicControlsChecksOnly="${VANDOR_LABS_CLASSIC_CONTROLS_CHECKS_ONLY:-false}" \
  -Dvandorlabs.pbrMaterialChecksOnly="${VANDOR_LABS_PBR_MATERIAL_CHECKS_ONLY:-false}" \
  -Dvandorlabs.materialFinishChecksOnly="${VANDOR_LABS_MATERIAL_FINISH_CHECKS_ONLY:-false}" \
  -Dvandorlabs.duplifierDirectionChecksOnly="${VANDOR_LABS_DUPLIFIER_DIRECTION_CHECKS_ONLY:-false}" \
  -Dvandorlabs.doorAppearanceChecksOnly="${VANDOR_LABS_DOOR_APPEARANCE_CHECKS_ONLY:-false}" \
  -Dvandorlabs.fluidChecksOnly="${VANDOR_LABS_FLUID_CHECKS_ONLY:-false}" \
  -Dvandorlabs.cockpitParkOnly="${VANDOR_LABS_COCKPIT_PARK_ONLY:-false}" \
  -Dvandorlabs.cockpitTouchOnly="${VANDOR_LABS_COCKPIT_TOUCH_ONLY:-false}" \
  -Dvandorlabs.cockpitChecksOnly="${VANDOR_LABS_COCKPIT_CHECKS_ONLY:-false}" \
  -Dvandorlabs.renderRegressionChecksOnly="${VANDOR_LABS_RENDER_REGRESSION_CHECKS_ONLY:-false}" \
  -Dvandorlabs.existingVehicleHoverChecksOnly="${VANDOR_LABS_EXISTING_VEHICLE_HOVER_CHECKS_ONLY:-false}" \
  -Dvandorlabs.interiorFixture="${VANDOR_LABS_INTERIOR_FIXTURE:-}" \
  -Dvandorlabs.hoverFixture="${VANDOR_LABS_HOVER_FIXTURE:-}" \
  -Dvandorlabs.creativeCatalogChecksOnly="${VANDOR_LABS_CREATIVE_CATALOG_CHECKS_ONLY:-false}" \
  -Dvandorlabs.canopyChecksOnly="${VANDOR_LABS_CANOPY_CHECKS_ONLY:-false}" \
  -Dvandorlabs.canopyItemsOnly="${VANDOR_LABS_CANOPY_ITEMS_ONLY:-false}" \
  -Dvandorlabs.canopyDisplayChecksOnly="${VANDOR_LABS_CANOPY_DISPLAY_CHECKS_ONLY:-false}" \
  -Dvandorlabs.largeCanopyChecksOnly="${VANDOR_LABS_LARGE_CANOPY_CHECKS_ONLY:-false}" \
  -Dvandorlabs.canopyGlassOrderChecksOnly="${VANDOR_LABS_CANOPY_GLASS_ORDER_CHECKS_ONLY:-false}" \
  -Dvandorlabs.canopyGlassCostChecksOnly="${VANDOR_LABS_CANOPY_GLASS_COST_CHECKS_ONLY:-false}" \
  -Dvandorlabs.glassAppearanceChecksOnly="${VANDOR_LABS_GLASS_APPEARANCE_CHECKS_ONLY:-false}" \
  -Dvandorlabs.pilotSeatChecksOnly="${VANDOR_LABS_PILOT_SEAT_CHECKS_ONLY:-false}" \
  -Dvandorlabs.armorChecksOnly="${VANDOR_LABS_ARMOR_CHECKS_ONLY:-false}" \
  -Dvandorlabs.worldBenchmark="${VANDOR_LABS_WORLD_BENCHMARK:-false}" \
  -Dvandorlabs.worldBenchmarkReload="${VANDOR_LABS_WORLD_RELOAD:-false}" \
  -Dvandorlabs.duplifierChecksOnly="${VANDOR_LABS_DUPLIFIER_CHECKS_ONLY:-false}" \
  -Dvandorlabs.reproShotPrefix="${VANDOR_LABS_REPRO_SHOT_PREFIX:-}" \
  -Dvandorlabs.storageChecksOnly="${VANDOR_LABS_STORAGE_CHECKS_ONLY:-false}" \
  -Dvandorlabs.redstoneScreenFocused="${VANDOR_LABS_REDSTONE_SCREEN_FOCUSED:-false}" \
  -Dvandorlabs.redstoneScreenChecksOnly="${VANDOR_LABS_REDSTONE_SCREEN_CHECKS_ONLY:-false}" \
  -Dvandorlabs.controlIconsOnly="${VANDOR_LABS_CONTROL_ICONS_ONLY:-false}" \
  -Dvandorlabs.channelGuiChecksOnly="${VANDOR_LABS_CHANNEL_GUI_CHECKS_ONLY:-false}" \
  -Dvandorlabs.movedDoorChecksOnly="${VANDOR_LABS_MOVED_DOOR_CHECKS_ONLY:-false}" \
  -Dvandorlabs.dialogChecksOnly="${VANDOR_LABS_DIALOG_CHECKS_ONLY:-false}" \
  -Dvandorlabs.documentationDoorGif="${VANDOR_LABS_DOCUMENTATION_DOOR_GIF:-false}" \
  -Dvandorlabs.documentationAnimations="${VANDOR_LABS_DOCUMENTATION_ANIMATIONS:-false}" \
  -Dvandorlabs.documentationAnimationFilter="${VANDOR_LABS_DOCUMENTATION_ANIMATION_FILTER:-}" \
  -Dvandorlabs.trapdoorFrameRegressionOnly="${VANDOR_LABS_TRAPDOOR_FRAME_REGRESSION_ONLY:-false}" \
  -Dvandorlabs.trapdoorChecksOnly="${VANDOR_LABS_TRAPDOOR_CHECKS_ONLY:-false}" \
  -Dvandorlabs.lightPickerChecksOnly="${VANDOR_LABS_LIGHT_PICKER_CHECKS_ONLY:-false}" \
  -Dvandorlabs.lightChecksOnly="${VANDOR_LABS_LIGHT_CHECKS_ONLY:-false}" \
  -Dvandorlabs.benchmarkOnly="${VANDOR_LABS_BENCHMARK_ONLY:-false}" \
  -Dvandorlabs.renderBenchmark="${VANDOR_LABS_RENDER_BENCHMARK:-false}" \
  -Dforge.logging.console.level=info \
  -Dvandorlabs.reprolab="$REPRO_OUT" \
  -Djava.library.path="$PWD/natives" \
  -cp "$CP" net.minecraft.launchwrapper.Launch \
  --tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker \
  --gameDir "$BENCH_GAME_DIR" --assetsDir "$PWD/assets" --assetIndex 1.12 \
  --username "$CLIENT_NAME" --accessToken duck0000 --version "1.12.2-Forge$FORGE_VERSION" \
  --fml.forgeVersion "$FORGE_VERSION" --fml.mcVersion 1.12.2 --fml.forgeGroup net.minecraftforge \
  --width "${VANDOR_LABS_REPRO_WIDTH:-1280}" --height "${VANDOR_LABS_REPRO_HEIGHT:-720}" "$@"
