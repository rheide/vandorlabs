#!/bin/bash
# Build the mod, boot a software-rendered Forge client, and verify pixels/state.
set -euo pipefail
unset VANDOR_LABS_COUPLER_ARTICULATION_CHECKS_ONLY VANDOR_LABS_RAMP_AXIS_CHECKS_ONLY VANDOR_LABS_FURNITURE_CHECKS_ONLY VANDOR_LABS_RFTOOLS_BUILDER_CHECKS_ONLY VANDOR_LABS_GLASS_DISPLAY_ORDER_ONLY VANDOR_LABS_DISPLAY_EXPANSION_CHECKS_ONLY VANDOR_LABS_CLASSIC_CONTROLS_CHECKS_ONLY VANDOR_LABS_DISPLAY_MATERIAL_CHECKS_ONLY VANDOR_LABS_SCREEN_CATALOG_CHECKS_ONLY VANDOR_LABS_TRAPDOOR_FRAME_REGRESSION_ONLY VANDOR_LABS_DOOR_APPEARANCE_CHECKS_ONLY VANDOR_LABS_SOLID_HOUSING_CHECKS_ONLY VANDOR_LABS_PILOT_SEAT_CHECKS_ONLY VANDOR_LABS_FLUID_CHECKS_ONLY VANDOR_LABS_COCKPIT_CHECKS_ONLY VANDOR_LABS_GLASS_APPEARANCE_CHECKS_ONLY
unset VANDOR_LABS_LIGHT_CHECKS_ONLY VANDOR_LABS_LIGHT_PICKER_CHECKS_ONLY
unset VANDOR_LABS_CREATIVE_CATALOG_CHECKS_ONLY VANDOR_LABS_RENDER_REGRESSION_CHECKS_ONLY VANDOR_LABS_EXISTING_VEHICLE_HOVER_CHECKS_ONLY
unset VANDOR_LABS_REDSTONE_TAB_DISPATCH_ONLY VANDOR_LABS_HOVER_CONTROLS_CHECKS_ONLY VANDOR_LABS_REACTOR_GLASS_CHECKS_ONLY VANDOR_LABS_FOREIGN_BUILDING_CHECKS_ONLY VANDOR_LABS_VEHICLE_TAXI_CHECKS_ONLY VANDOR_LABS_VEHICLE_RAMP_CHECKS_ONLY VANDOR_LABS_ARM_LIVE_CHECKS
unset VANDOR_LABS_TRAPDOOR_GROUP_ONLY
unset VANDOR_LABS_HORIZONTAL_DOOR_ONLY
unset VANDOR_LABS_ARM_START_ONLY VANDOR_LABS_ARM_PUSH_ONLY VANDOR_LABS_SIGN_CHECKS_ONLY
unset VANDOR_LABS_TAXI_VISIBILITY_CHECKS_ONLY VANDOR_LABS_TAXI_LANDING27_CHECKS_ONLY
unset VANDOR_LABS_SEGMENTED_TALL_CHECKS_ONLY VANDOR_LABS_SEGMENTED_DOOR_BENCHMARK_ONLY VANDOR_LABS_SEGMENTED_DOOR_LEGACY_CHECKS_ONLY
unset VANDOR_LABS_VEHICLE_RENDER_COST_CHECKS_ONLY VANDOR_LABS_DENSE_RENDER_CHECKS_ONLY
unset VANDOR_LABS_VEHICLE_STATUS_CHECKS_ONLY VANDOR_LABS_VEHICLE_SAFE_PARK_CHECKS_ONLY VANDOR_LABS_VEHICLE_DESIGN_CHECKS_ONLY VANDOR_LABS_ARTWORK27_CHECKS_ONLY
unset VANDOR_LABS_COPY_SURFACE_CHECKS_ONLY VANDOR_LABS_UTILITY26_CHECKS_ONLY VANDOR_LABS_BRIDGE_MACHINE_CHECKS_ONLY VANDOR_LABS_MACHINE_BUILD_DOCS_ONLY

unset VANDOR_LABS_CANOPY_ITEMS_ONLY VANDOR_LABS_CANOPY_ITEM_SAFETY_CHECKS_ONLY VANDOR_LABS_CANOPY_CHECKS_ONLY VANDOR_LABS_ARMOR_DUPLIFIER_ONLY VANDOR_LABS_ARMOR_TOOLS_ONLY VANDOR_LABS_ARMOR_CHECKS_ONLY VANDOR_LABS_MOVED_DOOR_CHECKS_ONLY VANDOR_LABS_CONTROL_ICONS_ONLY VANDOR_LABS_REDSTONE_SCREEN_CHECKS_ONLY VANDOR_LABS_CHANNEL_GUI_CHECKS_ONLY VANDOR_LABS_REDSTONE_SCREEN_FOCUSED VANDOR_LABS_REPRO_SHOT_PREFIX VANDOR_LABS_TRAPDOOR_CHECKS_ONLY VANDOR_LABS_STORAGE_CHECKS_ONLY VANDOR_LABS_DIALOG_CHECKS_ONLY

unset VANDOR_LABS_CHANNEL_SOURCE_INDEX_CHECKS_ONLY VANDOR_LABS_MATERIAL_SPRITE_CHECKS_ONLY VANDOR_LABS_FILESYSTEM_DISCOVERY_CHECKS_ONLY VANDOR_LABS_CUBE_REFERENCE_EXPORT_ONLY VANDOR_LABS_CUBE_JOINING_CHECKS_ONLY VANDOR_LABS_TRIGGER_STATE_CHECKS_ONLY

unset VANDOR_LABS_CONTROL_LATCH_LEVELS_CHECKS_ONLY

unset VANDOR_LABS_SHAPE_DIALOG_CHECKS_ONLY VANDOR_LABS_STAIR_SETTINGS_CHECKS_ONLY VANDOR_LABS_MOUNTED_CONTROL_DIALOG_CHECKS_ONLY VANDOR_LABS_GLASS_DIALOG_CHECKS_ONLY

unset VANDOR_LABS_PULSE_SCREEN_CHECKS_ONLY VANDOR_LABS_SCREEN_MODE_CHECKS_ONLY
unset VANDOR_LABS_CORE_HANDOFF_ONLY
unset VANDOR_LABS_RAMP_DIALOG_CHECKS_ONLY
unset VANDOR_LABS_MACHINE_JEI_CHECKS_ONLY
unset VANDOR_LABS_CIRCUIT_BUILDER_CHECKS_ONLY VANDOR_LABS_SYNTHESIS_TOWER_CHECKS_ONLY VANDOR_LABS_INFUSER_GUI_CHECKS_ONLY VANDOR_LABS_CORE_ICONS_CHECKS_ONLY
unset VANDOR_LABS_MAXWELL_DRIVE_CHECKS_ONLY
unset VANDOR_LABS_MODULE_RACK_CHECKS_ONLY
unset VANDOR_LABS_NAVIGATION_MODULE_CHECKS_ONLY VANDOR_LABS_NAVIGATION_VEHICLE_CHECKS_ONLY
unset VANDOR_LABS_APPLIANCE_CHECKS_ONLY VANDOR_LABS_OBSERVER_PERFORMANCE_ONLY VANDOR_LABS_NAVIGATION_PERFORMANCE_ONLY VANDOR_LABS_NAVIGATION_WORLD_CHECKS_ONLY

unset VANDOR_LABS_ARM_RESOURCE_INDICATOR_ONLY
# Capture scope is explicit: routine fixes use --focus, full regressions use --full.
unset VANDOR_LABS_APPEARANCE_COMPAT_CHECKS_ONLY
case "${1:-}" in
    --full) MODE=full; PREFIX= ;;
    --focus)
        MODE=focus
        TARGET=${2:?Usage: test_viewscreen.sh --focus door-selection/trapdoors/dialogs/storage/scene-prefix}
        if [ "$TARGET" = appearance-compat ]; then
            PREFIX=appearance_compat_
            export VANDOR_LABS_APPEARANCE_COMPAT_CHECKS_ONLY=true
        elif [ "$TARGET" = shape-dialog ]; then
            PREFIX=shape_dialog_
            export VANDOR_LABS_SHAPE_DIALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = glass-dialog ]; then
            PREFIX=glass_dialog_
            export VANDOR_LABS_GLASS_DIALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = stair-settings ]; then
            PREFIX=stair_settings_
            export VANDOR_LABS_STAIR_SETTINGS_CHECKS_ONLY=true
        elif [ "$TARGET" = mounted-control-dialog ]; then
            PREFIX=mounted_control_dialog_
            export VANDOR_LABS_MOUNTED_CONTROL_DIALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = placed-tokens ]; then
            PREFIX=placed-token-
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.placedTokenChecksOnly=true"
        elif [ "$TARGET" = display-arm ]; then
            PREFIX=display-arm-
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.displayArmChecksOnly=true"
        elif [ "$TARGET" = control-latch-levels ]; then
            PREFIX=control_latch_
            export VANDOR_LABS_CONTROL_LATCH_LEVELS_CHECKS_ONLY=true
        elif [ "$TARGET" = control-mount-settings ]; then
            PREFIX=control_mount_
            export VANDOR_LABS_CONTROL_MOUNT_SETTINGS_CHECKS_ONLY=true
        elif [ "$TARGET" = thruster-lever ]; then
            PREFIX=thruster_
            export VANDOR_LABS_THRUSTER_LEVER_CHECKS_ONLY=true
        elif [ "$TARGET" = material-sprites ]; then
            PREFIX=material_sprites_
            export VANDOR_LABS_MATERIAL_SPRITE_CHECKS_ONLY=true
        elif [ "$TARGET" = filesystem-discovery ]; then
            PREFIX=material_filesystem_
            export VANDOR_LABS_FILESYSTEM_DISCOVERY_CHECKS_ONLY=true
        elif [ "$TARGET" = cube-reference ]; then
            PREFIX=cube_reference_
            export VANDOR_LABS_CUBE_REFERENCE_EXPORT_ONLY=true
        elif [ "$TARGET" = directional-joins ]; then
            PREFIX=directional_join_
            export VANDOR_LABS_CUBE_JOINING_CHECKS_ONLY=true
            export VANDOR_LABS_DIRECTIONAL_JOIN_CHECKS_ONLY=true
        elif [ "$TARGET" = cube-joining ]; then
            PREFIX=joined_cube_
            export VANDOR_LABS_CUBE_JOINING_CHECKS_ONLY=true
        elif [ "$TARGET" = channel-source-index ]; then
            PREFIX=channel_source_index_
            export VANDOR_LABS_CHANNEL_SOURCE_INDEX_CHECKS_ONLY=true
        elif [ "$TARGET" = trigger-state ]; then
            PREFIX=channels_2
            export VANDOR_LABS_TRIGGER_STATE_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-signs ]; then
            PREFIX=vehicle_sign_
            export VANDOR_LABS_SIGN_CHECKS_ONLY=true
        elif [ "$TARGET" = reactor-glass ]; then
            PREFIX=reactor_glass_
            export VANDOR_LABS_REACTOR_GLASS_CHECKS_ONLY=true
        elif [ "$TARGET" = arm-duct-flow ]; then
            # Self-contained: the reported Servo/duct/Retriever layout under an Extender is built in code.
            PREFIX=arm_duct_flow_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.armDuctFlowOnly=true"
        elif [ "$TARGET" = corner-wall ]; then
            PREFIX=corner_wall_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.cornerWallOnly=true"
        elif [ "$TARGET" = joined-door-render ]; then
            PREFIX=joined_door_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.joinedDoorRenderOnly=true"
        elif [ "$TARGET" = rftools-arm ]; then
            PREFIX=rftools_arm_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.rftoolsArmOnly=true"
        elif [ "$TARGET" = diagonal-corner ]; then
            PREFIX=diagonal_corner_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.diagonalCornerOnly=true"
        elif [ "$TARGET" = corner-stack ]; then
            PREFIX=corner_stack_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.cornerStackOnly=true"
        elif [ "$TARGET" = door-surface-arm ]; then
            PREFIX=door_surface_arm_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.doorSurfaceArmOnly=true"
        elif [ "$TARGET" = door-join ]; then
            PREFIX=door_join_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.doorJoinOnly=true"
        elif [ "$TARGET" = arm-conduit-power ]; then
            PREFIX=arm_conduit_power_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.armConduitPowerOnly=true -Dfml.queryResult=confirm"
        elif [ "$TARGET" = arm-foreign ]; then
            PREFIX=arm_foreign_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_FOREIGN_ONLY=true
        elif [ "$TARGET" = optional-decor ]; then
            PREFIX=optional_decor_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.optionalDecorOnly=true"
        elif [ "$TARGET" = foreign-buildings ]; then
            PREFIX=foreign_building_
            export VANDOR_LABS_FOREIGN_BUILDING_CHECKS_ONLY=true
        elif [ "$TARGET" = glass-migration ]; then
            PREFIX=retired_glass_
            export VANDOR_LABS_RETIRED_GLASS_CHECKS_ONLY=true
        elif [ "$TARGET" = segmented-door ]; then
            PREFIX=segmented_door_
            export VANDOR_LABS_SEGMENTED_DOOR_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-saved-coupling ]; then
            PREFIX=vehicle_saved_coupling_
            export VANDOR_LABS_SAVED_COUPLING_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-hover-recovery ]; then
            PREFIX=vehicle_hover_recovery_
            export VANDOR_LABS_SAVED_HOVER_CHECKS_ONLY=true
        elif [ "$TARGET" = coupler-articulation ]; then
            PREFIX=coupler_articulation_
            export VANDOR_LABS_COUPLER_ARTICULATION_CHECKS_ONLY=true
        elif [ "$TARGET" = ramp-axis ]; then
            PREFIX=ramp_axis_
            export VANDOR_LABS_RAMP_AXIS_CHECKS_ONLY=true
        elif [ "$TARGET" = rftools-builder ]; then
            PREFIX=rftools_builder_
            export VANDOR_LABS_RFTOOLS_BUILDER_CHECKS_ONLY=true
        elif [ "$TARGET" = furniture ]; then
            PREFIX=furniture_
            export VANDOR_LABS_FURNITURE_CHECKS_ONLY=true
        elif [ "$TARGET" = navigation-module ]; then
            PREFIX=navigation_module_
            export VANDOR_LABS_NAVIGATION_MODULE_CHECKS_ONLY=true
        elif [ "$TARGET" = navigation-vehicle ]; then
            PREFIX=navigation_vehicle_
            export VANDOR_LABS_NAVIGATION_VEHICLE_CHECKS_ONLY=true
        elif [ "$TARGET" = appliances ]; then
            PREFIX=appliances_
            export VANDOR_LABS_APPLIANCE_CHECKS_ONLY=true
        elif [ "$TARGET" = observer-performance ]; then
            PREFIX=observer_performance_
            export VANDOR_LABS_OBSERVER_PERFORMANCE_ONLY=true
        elif [ "$TARGET" = navigation-performance ]; then
            PREFIX=navigation_performance_
            export VANDOR_LABS_NAVIGATION_PERFORMANCE_ONLY=true
        elif [ "$TARGET" = navigation-world ]; then
            PREFIX=navigation_world_
            export VANDOR_LABS_NAVIGATION_WORLD_CHECKS_ONLY=true
        elif [ "$TARGET" = screen-chips ]; then
            PREFIX=screen_chip_
            export VANDOR_LABS_SCREEN_CHIP_CHECKS_ONLY=true
        elif [ "$TARGET" = core-icons ]; then
            PREFIX=core_icons_
            export VANDOR_LABS_CORE_ICONS_CHECKS_ONLY=true
        elif [ "$TARGET" = infuser-gui ]; then
            PREFIX=infuser_gui_
            export VANDOR_LABS_INFUSER_GUI_CHECKS_ONLY=true
        elif [ "$TARGET" = ramp-dialog ]; then
            PREFIX=ramp_dialog_
            export VANDOR_LABS_RAMP_DIALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = machine-jei ]; then
            PREFIX=machine_jei_
            export VANDOR_LABS_MACHINE_JEI_CHECKS_ONLY=true
        elif [ "$TARGET" = circuit-builder ]; then
            PREFIX=circuit-builder-
            export VANDOR_LABS_CIRCUIT_BUILDER_CHECKS_ONLY=true
        elif [ "$TARGET" = synthesis-tower ]; then
            PREFIX=synthesis_tower_
            export VANDOR_LABS_SYNTHESIS_TOWER_CHECKS_ONLY=true
        elif [ "$TARGET" = maxwell-drive ]; then
            PREFIX=maxwell-
            export VANDOR_LABS_MAXWELL_DRIVE_CHECKS_ONLY=true
        elif [ "$TARGET" = module-rack ]; then
            PREFIX=module_rack_
            export VANDOR_LABS_MODULE_RACK_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-segmented-flight ]; then
            PREFIX=vehicle_segmented_flight_
            export VANDOR_LABS_VEHICLE_STATUS_CHECKS_ONLY=true
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.segmentedFlightOnly=true"
        elif [ "$TARGET" = vehicle-reserves ]; then
            PREFIX=vehicle_reserves_
            export VANDOR_LABS_VEHICLE_STATUS_CHECKS_ONLY=true
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.reservePanelOnly=true"
        elif [ "$TARGET" = vehicle-status ]; then
            PREFIX=vehicle_status_
            export VANDOR_LABS_VEHICLE_STATUS_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-design ]; then
            PREFIX=vehicle_design_
            export VANDOR_LABS_VEHICLE_DESIGN_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-safe-park ]; then
            PREFIX=vehicle_safe_park_
            export VANDOR_LABS_VEHICLE_SAFE_PARK_CHECKS_ONLY=true
        elif [ "$TARGET" = hover-controls ]; then
            PREFIX=hover_controls_
            export VANDOR_LABS_HOVER_CONTROLS_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-taxi ]; then
            PREFIX=vehicle_taxi_
            export VANDOR_LABS_VEHICLE_TAXI_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-ramps ]; then
            PREFIX=vehicle_ramp_
            export VANDOR_LABS_VEHICLE_RAMP_CHECKS_ONLY=true
        elif [ "$TARGET" = copy-surfaces ]; then
            PREFIX=copy_surface_
            export VANDOR_LABS_COPY_SURFACE_CHECKS_ONLY=true
        elif [ "$TARGET" = copy-thermal ]; then
            PREFIX=copy_thermal_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.copyThermalChecksOnly=true"
        elif [ "$TARGET" = arm-docs ]; then
            PREFIX=joined_arm_
            export VANDOR_LABS_JOINED_ARM_DOCS=true
        elif [ "$TARGET" = mekanism-tanks ]; then
            PREFIX=mekanism_tank_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_MEKANISM_TANK_ONLY=true
        elif [ "$TARGET" = arm-start ]; then
            PREFIX=arm_start_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_START_ONLY=true
        elif [ "$TARGET" = arm-push ]; then
            PREFIX=arm_push_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_PUSH_ONLY=true
        elif [ "$TARGET" = arm-improvements ]; then
            PREFIX=arm_improvements_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_IMPROVEMENTS_ONLY=true
        elif [ "$TARGET" = arm-wall ]; then
            PREFIX=arm_wall_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_WALL_ONLY=true
        elif [ "$TARGET" = arm-placement ]; then
            PREFIX=arm_placement_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_PLACEMENT_ONLY=true
        elif [ "$TARGET" = arm-riders ]; then
            PREFIX=arm_riders_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_RIDER_ONLY=true
        elif [ "$TARGET" = surface-arms ]; then
            PREFIX=surface_arm_
            export VANDOR_LABS_SURFACE_ARM_CHECKS_ONLY=true
        elif [ "$TARGET" = arm-endpoints ]; then
            PREFIX=arm_endpoint_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_JOINED_ONLY=true VANDOR_LABS_ARM_ENDPOINT_ONLY=true
        elif [ "$TARGET" = arm-joined ]; then
            PREFIX=arm_joined_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_JOINED_ONLY=true
        elif [ "$TARGET" = arm-mining ]; then
            PREFIX=arm_mining_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_MINING_ONLY=true
        elif [ "$TARGET" = arm-dish-continuity ]; then
            PREFIX=arm_dish_continuity_
            export VANDOR_LABS_UTILITY26_CHECKS_ONLY=true VANDOR_LABS_DISH_CONTINUITY_ONLY=true
        elif [ "$TARGET" = arm-core-handoff ]; then
            PREFIX=arm_core_handoff_
            export VANDOR_LABS_UTILITY26_CHECKS_ONLY=true VANDOR_LABS_CORE_HANDOFF_ONLY=true
        elif [ "$TARGET" = observer-arm-power ]; then
            PREFIX=observer_arm_power_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_CORE_ONLY=true VANDOR_LABS_OBSERVER_ARM_POWER_ONLY=true
        elif [ "$TARGET" = arm-core-use ]; then
            PREFIX=arm_core_use_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true VANDOR_LABS_ARM_CORE_ONLY=true VANDOR_LABS_ARM_CORE_USE_ONLY=true
        elif [ "$TARGET" = arm-live ]; then
            PREFIX=arm_live_
            export VANDOR_LABS_ARM_LIVE_CHECKS=true
        elif [ "$TARGET" = arm-recovery ]; then
            PREFIX=arm_recovery_
            : "${VANDOR_LABS_ARM_RECOVERY_PHASE:?Set the isolated arm recovery phase}"
        elif [ "$TARGET" = taxi-visibility ]; then
            PREFIX=saved_taxi_visibility_
            export VANDOR_LABS_TAXI_VISIBILITY_CHECKS_ONLY=true
        elif [ "$TARGET" = taxi-landing27 ]; then
            PREFIX=taxi_landing27_
            export VANDOR_LABS_TAXI_LANDING27_CHECKS_ONLY=true
        elif [ "$TARGET" = transmission ]; then
            PREFIX=transmission_
            export VANDOR_LABS_TRANSMISSION_CHECKS_ONLY=true
        elif [ "$TARGET" = shader-startup ]; then
            PREFIX=shader_startup_
            export VANDOR_LABS_SHADER_STARTUP_CHECKS_ONLY=true
        elif [ "$TARGET" = programmable-lights ]; then
            PREFIX=light_
            export VANDOR_LABS_LIGHT_CHECKS_ONLY=true
        elif [ "$TARGET" = split-diagonal-screens ]; then
            PREFIX=shot_split_diagonal_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.splitDiagonalChecksOnly=true"
        elif [ "$TARGET" = screen-modes ]; then
            PREFIX=shot_screen_status_to_redstone_
            export VANDOR_LABS_SCREEN_MODE_CHECKS_ONLY=true
        elif [ "$TARGET" = cruise-physical ]; then
            PREFIX=cruise-physical
            export VANDOR_LABS_CRUISE_CHECKS_ONLY=true
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.cruisePhysicalChecks=true"
        elif [ "$TARGET" = maxwell-cruise ]; then
            PREFIX=maxwell-cruise
            export VANDOR_LABS_CRUISE_CHECKS_ONLY=true
        elif [ "$TARGET" = pulse-screens ]; then
            PREFIX=shot_pulse_screen_
            export VANDOR_LABS_PULSE_SCREEN_CHECKS_ONLY=true
        elif [ "$TARGET" = display-activation ]; then
            PREFIX=activation_
            export VANDOR_LABS_DISPLAY_ACTIVATION_CHECKS_ONLY=true
        elif [ "$TARGET" = display-materials ]; then
            PREFIX=display-material_
            export VANDOR_LABS_DISPLAY_MATERIAL_CHECKS_ONLY=true
        elif [ "$TARGET" = glass-display-order ]; then
            PREFIX=glass-display-order_
            export VANDOR_LABS_GLASS_DISPLAY_ORDER_ONLY=true
        elif [ "$TARGET" = display-expansion ]; then
            PREFIX=screen-catalog_
            export VANDOR_LABS_SCREEN_CATALOG_CHECKS_ONLY=true
            export VANDOR_LABS_DISPLAY_EXPANSION_CHECKS_ONLY=true
        elif [ "$TARGET" = classic-controls ]; then
            PREFIX=screen-catalog_
            export VANDOR_LABS_SCREEN_CATALOG_CHECKS_ONLY=true
            export VANDOR_LABS_CLASSIC_CONTROLS_CHECKS_ONLY=true
        elif [ "$TARGET" = screen-catalog ]; then
            PREFIX=screen-catalog_
            export VANDOR_LABS_SCREEN_CATALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = artwork27 ]; then
            PREFIX=artwork27_
            export VANDOR_LABS_ARTWORK27_CHECKS_ONLY=true
        elif [ "$TARGET" = coupling ]; then
            PREFIX=coupling_
            export VANDOR_LABS_UTILITY26_CHECKS_ONLY=true
            export VANDOR_LABS_COUPLING_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-arm-observer ]; then
            PREFIX=vehicle_arm_observer_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.vehicleArmObserverChecksOnly=true"
        elif [ "$TARGET" = rack-battery-observers ]; then
            PREFIX=rack_battery_observers_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.rackBatteryObserverChecksOnly=true"
        elif [ "$TARGET" = copy-compat ]; then
            PREFIX=copy_compat_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.copyCompatChecksOnly=true"
        elif [ "$TARGET" = thruster-flight ]; then
            PREFIX=thruster_flight_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.thrusterFlightChecksOnly=true"
        elif [ "$TARGET" = vehicle-duct-fuel ]; then
            PREFIX=vehicle_duct_fuel_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.vehicleDuctFuelChecksOnly=true -Dfml.queryResult=confirm"
            export VANDOR_LABS_TEST_PORT_MODS="${VANDOR_LABS_TEST_PORT_MODS:-${VANDOR_LABS_COMPAT_MODS:-$HOME/.minecraft/mods}}"
        elif [ "$TARGET" = vehicle-resources ]; then
            PREFIX=vehicle_resources_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.vehicleResourceChecksOnly=true -Dfml.queryResult=confirm"
            export VANDOR_LABS_TEST_PORT_MODS="${VANDOR_LABS_TEST_PORT_MODS:-${VANDOR_LABS_COMPAT_MODS:-$HOME/.minecraft/mods}}"
        elif [ "$TARGET" = utility26 ]; then
            PREFIX=utility26_
            export VANDOR_LABS_UTILITY26_CHECKS_ONLY=true
        elif [ "$TARGET" = bridge-machines ]; then
            PREFIX=bridge_machine_
            export VANDOR_LABS_BRIDGE_MACHINE_CHECKS_ONLY=true
        elif [ "$TARGET" = machine-build-docs ]; then
            PREFIX=machine_build_
            export VANDOR_LABS_MACHINE_BUILD_DOCS_ONLY=true
        elif [ "$TARGET" = render-regressions ]; then
            PREFIX=regression_
            export VANDOR_LABS_RENDER_REGRESSION_CHECKS_ONLY=true
        elif [ "$TARGET" = actual-plate-hover ]; then
            PREFIX=actual_plate_
            export VANDOR_LABS_EXISTING_VEHICLE_HOVER_CHECKS_ONLY=true
        elif [ "$TARGET" = creative-catalog ]; then
            PREFIX=catalog_
            export VANDOR_LABS_CREATIVE_CATALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = pbr-materials ]; then
            PREFIX=pbr_
            export VANDOR_LABS_PBR_MATERIAL_CHECKS_ONLY=true
        elif [ "$TARGET" = material-finishes ]; then
            PREFIX=material_
            export VANDOR_LABS_MATERIAL_FINISH_CHECKS_ONLY=true
        elif [ "$TARGET" = duplifier-direction ]; then
            PREFIX=duplifier_
            export VANDOR_LABS_DUPLIFIER_DIRECTION_CHECKS_ONLY=true
        elif [ "$TARGET" = solid-housing ]; then
            PREFIX=fluid_
            export VANDOR_LABS_FLUID_CHECKS_ONLY=true VANDOR_LABS_SOLID_HOUSING_CHECKS_ONLY=true
        elif [ "$TARGET" = fluids ]; then
            PREFIX=fluid_
            export VANDOR_LABS_FLUID_CHECKS_ONLY=true
        elif [ "$TARGET" = cockpit-park ]; then
            PREFIX=cockpit_
            export VANDOR_LABS_COCKPIT_PARK_ONLY=true
        elif [ "$TARGET" = cockpit-touch ]; then
            PREFIX=cockpit_
            export VANDOR_LABS_COCKPIT_TOUCH_ONLY=true
        elif [ "$TARGET" = cockpit ]; then
            PREFIX=cockpit_
            export VANDOR_LABS_COCKPIT_CHECKS_ONLY=true
        elif [ "$TARGET" = trapdoor-frames ]; then
            PREFIX=trapdoor_
            export VANDOR_LABS_TRAPDOOR_FRAME_REGRESSION_ONLY=true
        elif [ "$TARGET" = door-appearance ]; then
            PREFIX=door_
            export VANDOR_LABS_DOOR_APPEARANCE_CHECKS_ONLY=true
        elif [ "$TARGET" = corner-glass ]; then
            PREFIX=corner_glass_
            export VANDOR_LABS_CORNER_GLASS_ONLY=true
        elif [ "$TARGET" = glass-appearance ]; then
            PREFIX=glass_
            export VANDOR_LABS_GLASS_APPEARANCE_CHECKS_ONLY=true
        elif [ "$TARGET" = pilot-seat ]; then
            PREFIX=pilot_seat_
            export VANDOR_LABS_PILOT_SEAT_CHECKS_ONLY=true
        elif [ "$TARGET" = canopy-items ]; then
            PREFIX=canopy_
            export VANDOR_LABS_CANOPY_CHECKS_ONLY=true VANDOR_LABS_CANOPY_ITEMS_ONLY=true
        elif [ "$TARGET" = canopy-item-placement ]; then
            PREFIX=canopy_item_
            export VANDOR_LABS_CANOPY_CHECKS_ONLY=true VANDOR_LABS_CANOPY_ITEM_SAFETY_CHECKS_ONLY=true
        elif [ "$TARGET" = canopies ]; then
            PREFIX=canopy_
            export VANDOR_LABS_CANOPY_CHECKS_ONLY=true
        elif [ "$TARGET" = canopy-stretch ]; then
            PREFIX=canopy-stretch
            export VANDOR_LABS_CANOPY_STRETCH_ONLY=true VANDOR_LABS_LARGE_CANOPY_CHECKS_ONLY=true
        elif [ "$TARGET" = doors ]; then
            PREFIX=doors_live
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.doorChecksOnly=true"
        elif [ "$TARGET" = wheel-motion ]; then
            PREFIX=wheel_motion
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.wheelMotionChecksOnly=true"
        elif [ "$TARGET" = apu ]; then
            PREFIX=apu
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.apuChecksOnly=true"
        elif [ "$TARGET" = large-door-iris ]; then
            PREFIX=large_door_iris
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.largeDoorIrisChecksOnly=true"
        elif [ "$TARGET" = maxwell-sound ]; then
            PREFIX=maxwell_sound
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.maxwellSoundChecksOnly=true"
        elif [ "$TARGET" = taxi-wheels ]; then
            PREFIX=taxi_wheels
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.taxiWheelChecksOnly=true"
        elif [ "$TARGET" = glass-navigation ]; then
            PREFIX=glass_navigation
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.glassNavigationChecksOnly=true"
        elif [ "$TARGET" = glass-status ]; then
            PREFIX=glass_status
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.glassStatusChecksOnly=true"
        elif [ "$TARGET" = maxwell-models ]; then
            PREFIX=maxwell_model_
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.maxwellModelChecksOnly=true"
        elif [ "$TARGET" = large-door-tiling ]; then
            PREFIX=large_door_tiling-
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.largeDoorTilingChecksOnly=true"
        elif [ "$TARGET" = journeymap-labels ]; then
            PREFIX=journeymap_label-
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.journeyMapLabelChecksOnly=true"
        elif [ "$TARGET" = canopy-pilot-hud ]; then
            PREFIX=canopy_pilot_hud-
            export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.canopyPilotHudChecksOnly=true"
        elif [ "$TARGET" = canopy-displays ]; then
            PREFIX=shot_canopy-display-
            export VANDOR_LABS_CANOPY_DISPLAY_CHECKS_ONLY=true
        elif [ "$TARGET" = large-canopies ]; then
            PREFIX=large_
            export VANDOR_LABS_LARGE_CANOPY_CHECKS_ONLY=true
        elif [ "$TARGET" = canopy-glass-order ]; then
            PREFIX=canopy_glass_
            export VANDOR_LABS_CANOPY_GLASS_ORDER_CHECKS_ONLY=true
        elif [ "$TARGET" = vehicle-render-cost ]; then
            PREFIX=vehicle_render_
            export VANDOR_LABS_VEHICLE_RENDER_COST_CHECKS_ONLY=true
        elif [ "$TARGET" = segmented-door-tall ]; then
            PREFIX=segmented_tall_
            export VANDOR_LABS_SEGMENTED_TALL_CHECKS_ONLY=true
        elif [ "$TARGET" = segmented-benchmark ]; then
            PREFIX=segmented_
            export VANDOR_LABS_SEGMENTED_DOOR_BENCHMARK_ONLY=true
        elif [ "$TARGET" = segmented-door-legacy ]; then
            PREFIX=segmented_
            export VANDOR_LABS_SEGMENTED_DOOR_LEGACY_CHECKS_ONLY=true
        elif [ "$TARGET" = render-density ]; then
            PREFIX=density_
            export VANDOR_LABS_DENSE_RENDER_CHECKS_ONLY=true
        elif [ "$TARGET" = canopy-cost ]; then
            PREFIX=canopy_
            export VANDOR_LABS_CANOPY_GLASS_COST_CHECKS_ONLY=true
        elif [ "$TARGET" = armor ] || [ "$TARGET" = armor-tools ] || [ "$TARGET" = armor-duplifier ]; then
            PREFIX=armor_
            export VANDOR_LABS_ARMOR_CHECKS_ONLY=true
            if [ "$TARGET" = armor-duplifier ]; then export VANDOR_LABS_ARMOR_DUPLIFIER_ONLY=true; fi
            if [ "$TARGET" = armor-tools ]; then export VANDOR_LABS_ARMOR_TOOLS_ONLY=true; fi
        elif [ "$TARGET" = trapdoors ]; then
            PREFIX=gallery_trapdoor_followup_
            export VANDOR_LABS_TRAPDOOR_CHECKS_ONLY=true
        elif [ "$TARGET" = arm-resource-indicator ]; then
            PREFIX=arm_resource_indicator_
            export VANDOR_LABS_ARM_RESOURCE_INDICATOR_ONLY=true
        elif [ "$TARGET" = trapdoor-groups ]; then
            PREFIX=trapdoor_groups_
            export VANDOR_LABS_TRAPDOOR_GROUP_ONLY=true
        elif [ "$TARGET" = horizontal-door ]; then
            PREFIX=horizontal_door_
            export VANDOR_LABS_HORIZONTAL_DOOR_ONLY=true
        elif [ "$TARGET" = door-selection ]; then
            PREFIX=large_door_selection_
            export VANDOR_LABS_MOVED_DOOR_CHECKS_ONLY=true
        elif [ "$TARGET" = signals ]; then
            PREFIX=redstone_screen_
            export VANDOR_LABS_REDSTONE_SCREEN_CHECKS_ONLY=true VANDOR_LABS_REDSTONE_SCREEN_FOCUSED=true
        elif [ "$TARGET" = control-icons ]; then
            PREFIX=controls_
            export VANDOR_LABS_CHANNEL_GUI_CHECKS_ONLY=true VANDOR_LABS_CONTROL_ICONS_ONLY=true
        elif [ "$TARGET" = redstone-tab-dispatch ]; then
            PREFIX=redstone_tab_dispatch_
            export VANDOR_LABS_REDSTONE_TAB_DISPATCH_ONLY=true
        elif [ "$TARGET" = redstone-dialogs ]; then
            PREFIX=channels_
            export VANDOR_LABS_CHANNEL_GUI_CHECKS_ONLY=true
        elif [ "$TARGET" = dialogs ]; then
            PREFIX=console_gui
            export VANDOR_LABS_DIALOG_CHECKS_ONLY=true
        elif [ "$TARGET" = storage ]; then
            PREFIX=gallery_storage_
            export VANDOR_LABS_STORAGE_CHECKS_ONLY=true
        else
            PREFIX=$TARGET
            # Focuses defined only in run_windows.py run the same checks here, with the same PASS marker.
            TABLE_ENTRY=$(python3 -I "$(dirname "$0")/focus_table.py" "$TARGET" || true)
            if [ "$TABLE_ENTRY" = WINDOWS_ONLY ]; then
                echo "$TARGET needs testclient/run_windows.py (per-focus scene setup or a dedicated server; vehicle-network uses run_vehicle_network.py)"
                exit 2
            fi
            if [ -n "$TABLE_ENTRY" ]; then
                if [ "$TARGET" = vehicle-render ]; then
                    export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.vehicleRenderChecksOnly=true"
                fi
                TABLE_MARKER=${TABLE_ENTRY#* }
                export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dvandorlabs.${TABLE_ENTRY%% *}=true"
            fi
        fi
        # Like run_windows.py, table focuses pass no shot prefix; their property selects the scenes.
        if [ "$TARGET" != dialogs ] && [ -z "${TABLE_MARKER:-}" ]; then export VANDOR_LABS_REPRO_SHOT_PREFIX=$PREFIX; fi
        ;;
    *) echo "Usage: test_viewscreen.sh --focus door-selection/trapdoors/dialogs/storage/scene-prefix | --full"; exit 2 ;;
esac

ROOT=$(cd "$(dirname "$0")/.." && pwd)
JAVA8=/usr/lib/jvm/java-8-openjdk-amd64
RUN_ROOT=${VANDOR_LABS_TEST_RUN_ROOT:-"$ROOT/testclient"}
# The client launcher changes directory; every owned runtime path must stay absolute.
mkdir -p "$RUN_ROOT"
RUN_ROOT=$(cd "$RUN_ROOT" && pwd)
RUN_OUT=$(mktemp -d "$RUN_ROOT/render-run.XXXXXX")
echo "Vandor client run directory: $RUN_OUT"

# Claim only this fresh run and its generated default game directory. Custom
# VANDOR_LABS_TEST_GAME_DIR paths are never registered for deletion.
ARTIFACT_LEASE=$(python3 "$ROOT/tools/test_artifacts.py" begin --run-dir "$RUN_OUT" --pid "$$" --disposable game)
finish_test_artifacts() {
    local result=$?
    trap - EXIT
    python3 "$ROOT/tools/test_artifacts.py" finish --run-dir "$RUN_OUT" --lease "$ARTIFACT_LEASE" --exit-code "$result" || \
        echo "Artifact retention could not finish safely; preserved run: $RUN_OUT" >&2
    exit "$result"
}
trap finish_test_artifacts EXIT

cd "$ROOT"
if [ "${TARGET:-}" = vehicle-taxi ]; then
    export VANDOR_LABS_FOLDED_WHEEL_FIXTURE=${VANDOR_LABS_FOLDED_WHEEL_FIXTURE:-"$ROOT/testclient/fixtures/folded-wheel-runway.nbt"}
fi
if [ "${TARGET:-}" = arm-live ]; then export VANDOR_LABS_ARM_SECOND_FIXTURE=${VANDOR_LABS_ARM_SECOND_FIXTURE:-"$ROOT/testclient/fixtures/arm-rotating-replacement-2.6.nbt"}; export VANDOR_LABS_ARM_SAVED_FIXTURE=${VANDOR_LABS_ARM_SAVED_FIXTURE:-"$ROOT/testclient/fixtures/arm-pending-detach-2.6.nbt"}; fi
BUILD_ARGS=(build --no-daemon)
if [ "${VANDOR_LABS_TEST_OFFLINE:-false}" = true ]; then BUILD_ARGS+=(--offline); fi
if [ "${VANDOR_LABS_TEST_SKIP_BUILD:-false}" != true ]; then
    JAVA_HOME="$JAVA8" PATH="$JAVA8/bin:$PATH" ./gradlew "${BUILD_ARGS[@]}" 2>&1 | tee "$RUN_OUT/build.log"
fi
TEST_RUNTIME_GAME=${VANDOR_LABS_TEST_GAME_DIR:-"$RUN_OUT/game"}
export VANDOR_LABS_TEST_GAME_DIR="$TEST_RUNTIME_GAME"
mkdir -p "$TEST_RUNTIME_GAME/mods"
if [ "${TARGET:-}" = door-appearance ] || [ "${TARGET:-}" = glass-appearance ] || [ "${TARGET:-}" = cube-reference ] || [ "${TARGET:-}" = filesystem-discovery ] || [ "${TARGET:-}" = segmented-door ] || [ "${VANDOR_LABS_SHAPE_TEXTURE_CHECKS:-false}" = true ]; then python3 testclient/prepare_cube_reference.py "$TEST_RUNTIME_GAME"; fi
VERSION=$(sed -n "s/^version = '\([^']*\)'/\1/p" build.gradle | head -1)
TEST_JAR=${VANDOR_LABS_TEST_JAR:-build/libs/vandorlabs-$VERSION.jar}
rm -f "$TEST_RUNTIME_GAME"/mods/vandorlabs-*.jar
sha256sum "$TEST_JAR" > "$RUN_OUT/artifact.sha256"
git rev-parse HEAD > "$RUN_OUT/source-commit.txt"
cp "$TEST_JAR" "$TEST_RUNTIME_GAME/mods/vandorlabs-$VERSION.jar"
if [ -n "${VANDOR_LABS_TEST_RFTOOLS:-}" ]; then
    cp "$VANDOR_LABS_TEST_RFTOOLS" "$VANDOR_LABS_TEST_MCJTYLIB" "$TEST_RUNTIME_GAME/mods/"
    if [ -n "${VANDOR_LABS_TEST_REDSTONEFLUX:-}" ]; then cp "$VANDOR_LABS_TEST_REDSTONEFLUX" "$TEST_RUNTIME_GAME/mods/"; fi
fi
# Set VANDOR_LABS_COMPAT_MODS to the external test-mod directory when needed.
COMPAT_MODS=${VANDOR_LABS_COMPAT_MODS:-"$HOME/.minecraft/mods"}
if [ "${TARGET:-}" = arm-foreign ] || [ "${TARGET:-}" = arm-duct-flow ] || [ "${TARGET:-}" = observer-arm-power ]; then
    for arm_mod in CoFHCore-1.12.2-4.6.3.27-universal.jar CoFHWorld-1.12.2-1.3.1.7-universal.jar RedstoneFlux-1.12-2.1.0.6-universal.jar ThermalFoundation-1.12.2-2.6.3.27-universal.jar ThermalExpansion-1.12.2-5.5.4.43-universal.jar ThermalDynamics-1.12.2-2.5.5.21-universal.jar CodeChickenLib-1.12.2-3.2.3.358-universal.jar Mekanism-1.12.2-9.8.2.389.jar MekanismGenerators-1.12.2-9.8.2.389.jar; do
        cp "$COMPAT_MODS/$arm_mod" "$TEST_RUNTIME_GAME/mods/"
    done
fi
if { [ "${TARGET:-}" = optional-decor ] || [ "${TARGET:-}" = synthesis-tower ] || [ "${TARGET:-}" = foreign-buildings ]; } && [ -n "${VANDOR_LABS_DECOR_MODS:-}" ]; then
    cp "$VANDOR_LABS_DECOR_MODS"/*.jar "$TEST_RUNTIME_GAME/mods/"
fi
if [ "${TARGET:-}" = copy-thermal ] || [ "${TARGET:-}" = circuit-builder ]; then
    for thermal_mod in CoFHCore-1.12.2-4.6.3.27-universal.jar CoFHWorld-1.12.2-1.3.1.7-universal.jar RedstoneFlux-1.12-2.1.0.6-universal.jar ThermalFoundation-1.12.2-2.6.3.27-universal.jar ThermalDynamics-1.12.2-2.5.5.21-universal.jar CodeChickenLib-1.12.2-3.2.3.358-universal.jar Mekanism-1.12.2-9.8.2.389.jar; do
        cp "$COMPAT_MODS/$thermal_mod" "$TEST_RUNTIME_GAME/mods/"
    done
fi
if [ -n "${VANDOR_LABS_TEST_PORT_MODS:-}" ]; then
    for port_mod in CoFHCore-1.12.2-4.6.3.27-universal.jar CoFHWorld-1.12.2-1.3.1.7-universal.jar RedstoneFlux-1.12-2.1.0.6-universal.jar ThermalFoundation-1.12.2-2.6.3.27-universal.jar ThermalDynamics-1.12.2-2.5.5.21-universal.jar CodeChickenLib-1.12.2-3.2.3.358-universal.jar Mekanism-1.12.2-9.8.2.389.jar MicdoodleCore-1.12.2-4.0.2.280.jar GalacticraftCore-local4.1.0.280-1.12.2-4.0.2.280.jar Galacticraft-Planets-1.12.2-4.0.2.280.jar rftools-1.12-7.72.jar mcjtylib-1.12-3.5.4.jar; do
        if [ ! -f "$VANDOR_LABS_TEST_PORT_MODS/$port_mod" ]; then
            printf 'Missing installed resource fixture %s. Set VANDOR_LABS_TEST_PORT_MODS to the complete compatibility-mod directory.\n' "$port_mod" >&2
            exit 2
        fi
        cp "$VANDOR_LABS_TEST_PORT_MODS/$port_mod" "$TEST_RUNTIME_GAME/mods/"
    done
fi
if [ "${TARGET:-}" = maxwell-drive ] && [ -n "${VANDOR_LABS_TEST_MAXWELL_FUEL_MODS:-}" ]; then
    cp "$VANDOR_LABS_TEST_MAXWELL_FUEL_MODS"/*.jar "$TEST_RUNTIME_GAME/mods/"
fi
cp "$COMPAT_MODS/worldedit-forge-mc1.12.2-6.1.10-dist.jar" \
    "$TEST_RUNTIME_GAME/mods/worldedit-forge-mc1.12.2-6.1.10-dist.jar"
cp "$COMPAT_MODS/BetterBuildersWands-1.12-0.11.1.245+69d0d70.jar" \
    "$TEST_RUNTIME_GAME/mods/BetterBuildersWands-1.12-0.11.1.245+69d0d70.jar"
cp "$COMPAT_MODS/ImmersiveEngineering-0.12-98.jar" "$TEST_RUNTIME_GAME/mods/"
if [ "${TARGET:-}" = arm-conduit-power ]; then
    for conduit_mod in CoFHCore-1.12.2-4.6.3.27-universal.jar CoFHWorld-1.12.2-1.3.1.7-universal.jar RedstoneFlux-1.12-2.1.0.6-universal.jar ThermalFoundation-1.12.2-2.6.3.27-universal.jar ThermalExpansion-1.12.2-5.5.4.43-universal.jar ThermalDynamics-1.12.2-2.5.5.21-universal.jar CodeChickenLib-1.12.2-3.2.3.358-universal.jar Mekanism-1.12.2-9.8.2.389.jar MicdoodleCore-1.12.2-4.0.2.280.jar GalacticraftCore-local4.1.0.280-1.12.2-4.0.2.280.jar Galacticraft-Planets-1.12.2-4.0.2.280.jar; do
        cp "$COMPAT_MODS/$conduit_mod" "$TEST_RUNTIME_GAME/mods/"
    done
fi
if [ "${TARGET:-}" = rftools-arm ]; then
    for rftools_mod in rftools-1.12-7.72.jar mcjtylib-1.12-3.5.4.jar RedstoneFlux-1.12-2.1.0.6-universal.jar; do
        cp "$COMPAT_MODS/$rftools_mod" "$TEST_RUNTIME_GAME/mods/"
    done
fi
# Exact optional reference renderers for the segmented comparison, isolated from production.
if [ -n "${VANDOR_LABS_TEST_MALISIS_CORE:-}" ]; then cp "$VANDOR_LABS_TEST_MALISIS_CORE" "$TEST_RUNTIME_GAME/mods/"; fi
if [ -n "${VANDOR_LABS_TEST_MALISIS_DOORS:-}" ]; then cp "$VANDOR_LABS_TEST_MALISIS_DOORS" "$TEST_RUNTIME_GAME/mods/"; fi
# Exact optional HUD/building integrations used by --focus appearance-compat.
if [ -n "${VANDOR_LABS_TEST_HWYLA:-}" ]; then cp "$VANDOR_LABS_TEST_HWYLA" "$TEST_RUNTIME_GAME/mods/"; fi
if [ -n "${VANDOR_LABS_TEST_INDUSTRIAL_RENEWAL:-}" ]; then cp "$VANDOR_LABS_TEST_INDUSTRIAL_RENEWAL" "$TEST_RUNTIME_GAME/mods/"; fi
# Optional Mekanism fixtures for supported block rotation, enabled explicitly.
if [ -n "${VANDOR_LABS_TEST_MEKANISM:-}" ]; then
    cp "$VANDOR_LABS_TEST_MEKANISM" "$TEST_RUNTIME_GAME/mods/"
fi
# Optional renderer compatibility run, kept separate from the baseline client.
if [ -n "${VANDOR_LABS_TEST_JEI:-}" ]; then
    cp "$VANDOR_LABS_TEST_JEI" "$TEST_RUNTIME_GAME/mods/"
fi
if { [ "${TARGET:-}" = maxwell-cruise ] || [ "${TARGET:-}" = cruise-physical ] || [ "${TARGET:-}" = journeymap-labels ]; } && [ -n "${VANDOR_LABS_TEST_JOURNEYMAP:-}" ]; then
    cp "$VANDOR_LABS_TEST_JOURNEYMAP" "$TEST_RUNTIME_GAME/mods/"
fi
if [ -n "${VANDOR_LABS_TEST_OPTIFINE:-}" ]; then
    cp "$VANDOR_LABS_TEST_OPTIFINE" "$TEST_RUNTIME_GAME/mods/"
fi
if [ -n "${VANDOR_LABS_TEST_SHADERPACK:-}" ]; then
    mkdir -p "$TEST_RUNTIME_GAME/shaderpacks"
    cp "$VANDOR_LABS_TEST_SHADERPACK" "$TEST_RUNTIME_GAME/shaderpacks/"
    printf "specularMapEnabled=true\nnormalMapEnabled=true\nshaderPack=%s\n" "$(basename "$VANDOR_LABS_TEST_SHADERPACK")" > "$TEST_RUNTIME_GAME/optionsshaders.txt"
fi
# Allow the full software-rendered gallery to finish on a busy host.
VANDOR_LABS_REPRO_OUT="$RUN_OUT" python3 "$ROOT/tools/test_artifacts.py" run --run-dir "$RUN_OUT" --lease "$ARTIFACT_LEASE" -- \
    timeout "${VANDOR_LABS_TEST_TIMEOUT:-1200}" testclient/run.sh \
    > "$RUN_OUT/client.log" 2>&1
if [ -n "${VANDOR_LABS_TEST_FORGE_VERSION:-}" ]; then
    grep -Fq "Forge Mod Loader version $VANDOR_LABS_TEST_FORGE_VERSION for Minecraft 1.12.2 loading" "$RUN_OUT/client.log"
fi
model_errors='Exception loading model|Problem: broken aspect ratio'
if [ "${TARGET:-}" = optional-decor ]; then
    # This focus checks third-party block data. Some releases contain unrelated broken item models.
    model_errors='(Exception loading model|Problem: broken aspect ratio).*vandorlabs:'
fi
if grep -Eq "$model_errors" "$RUN_OUT/client.log"; then
    echo "FAIL: missing or invalid baked model; see $RUN_OUT/client.log"
    exit 1
fi
if [ "$MODE" = focus ]; then
    if [ "$TARGET" = arm-duct-flow ]; then
        grep -q "arm-duct-flow PASS" "$RUN_OUT/client.log"
        echo "PASS: Thermal duct items conserved through a moving Arm"
        exit 0
    fi
    if [ "$TARGET" = corner-wall ]; then
        grep -q "corner-wall PASS" "$RUN_OUT/client.log"
        echo "PASS: Corner Walls and Diagonal Corner Walls place, join, edit and draw"
        exit 0
    fi
    if [ "$TARGET" = joined-door-render ]; then
        grep -q "joined-door-render PASS" "$RUN_OUT/client.log"
        echo "PASS: joined Large Doors stay drawn, tile their texture and open to the group width"
        exit 0
    fi
    if [ "$TARGET" = rftools-arm ]; then
        grep -q "rftools-arm PASS" "$RUN_OUT/client.log"
        echo "PASS: RFTools machines and Power Cells travel on Arms"
        exit 0
    fi
    if [ "$TARGET" = diagonal-corner ]; then
        grep -q "diagonal-corner PASS" "$RUN_OUT/client.log"
        echo "PASS: Diagonal Corner Glass continues every diagonal glass size, lean and position"
        exit 0
    fi
    if [ "$TARGET" = corner-stack ]; then
        grep -q "corner-stack PASS" "$RUN_OUT/client.log"
        echo "PASS: every stacked corner glass block renders"
        exit 0
    fi
    if [ "$TARGET" = door-surface-arm ]; then
        grep -q "door-surface-arm PASS" "$RUN_OUT/client.log"
        echo "PASS: a 3x3 Surface on an Extender passes an open horizontal Large Door"
        exit 0
    fi
    if [ "$TARGET" = door-join ]; then
        grep -q "door-join PASS" "$RUN_OUT/client.log"
        echo "PASS: Large Doors placed with Join On form one 2x2 door; sneak-clicks place on the clicked side"
        exit 0
    fi
    if [ "$TARGET" = arm-conduit-power ]; then
        grep -q "arm-conduit-power PASS" "$RUN_OUT/client.log"
        echo "PASS: arm-carried Dish stays powered by Thermal, Mekanism and Galacticraft conduits"
        exit 0
    fi
    if [ "$TARGET" = arm-resource-indicator ]; then
        grep -q "arm-resource-indicator PASS" "$RUN_OUT/client.log"
        grep -q "arm-item-flow PASS" "$RUN_OUT/client.log"
        echo "Arm resource indicator checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = trapdoor-groups ]; then
        grep -q "trapdoor-groups PASS" "$RUN_OUT/client.log"
        grep -q "trapdoor-groups-render PASS" "$RUN_OUT/client.log"
        grep -q "trapdoor-groups-dialog PASS" "$RUN_OUT/client.log"
        echo "Trapdoor geometric group checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = horizontal-door ]; then
        grep -q "horizontal-door PASS" "$RUN_OUT/client.log"
        grep -q "horizontal-door-arm PASS" "$RUN_OUT/client.log"
        grep -q "vertical-door-arm PASS" "$RUN_OUT/client.log"
        grep -q "hatch-arm PASS" "$RUN_OUT/client.log"
        grep -q "joined-large-door PASS" "$RUN_OUT/client.log"
        grep -q "vertical-door-split-render PASS" "$RUN_OUT/client.log"
        echo "Horizontal Large Door checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = appearance-compat ]; then
        for marker in appearance-compat picked-item-models waila-appearance industrial-renewal-catwalk industrial-renewal-catwalk-client; do grep -q "$marker PASS" "$RUN_OUT/client.log"; done
        echo "Appearance compatibility passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = shape-dialog ]; then
        grep -q "shape-dialog legacy PASS" "$RUN_OUT/client.log"
        grep -q "stair-dialog-live PASS" "$RUN_OUT/client.log"
        echo "Shape dialog passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = glass-dialog ]; then
        grep -q "glass-dialog legacy PASS" "$RUN_OUT/client.log"
        echo "Glass dialog passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = stair-settings ]; then
        for marker in stair-configuration slab-merge-policy stair-emitted-geometry stair-mesh stair-appearance stair-icons stair-settings-live; do grep -q "$marker PASS" "$RUN_OUT/client.log"; done
        if [ "${VANDOR_LABS_SHAPE_TEXTURE_CHECKS:-false}" = true ]; then grep -q "shape-texture-reference PASS world=4920 items=440" "$RUN_OUT/client.log"; fi
        echo "Stair settings checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = mounted-control-dialog ]; then
        grep -q "mounted-control-dialog legacy PASS" "$RUN_OUT/client.log"
        grep -q "power-lever-size-dialog PASS" "$RUN_OUT/client.log"
        echo "Mounted control dialog passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = placed-tokens ]; then
        grep -q "placed-tokens PASS" "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = display-arm ]; then
        grep -q "display-arm PASS" "$RUN_OUT/client.log"
        echo "Display arm placement, dialog and rendering passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = control-latch-levels ]; then
        grep -q "control-latch-levels-live PASS" "$RUN_OUT/client.log"
        echo "Control latch levels passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = control-mount-settings ]; then
        for marker in control-mount-settings-live binary-control-runtime signal-control-mounts binary-control-mounts; do grep -q "$marker PASS" "$RUN_OUT/client.log"; done
        echo "Control mount settings checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = thruster-lever ]; then
        grep -q "thruster-lever-live PASS" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/shot_thruster-pilot-low.png"
        exit 0
    fi
    if [ "$TARGET" = material-sprites ]; then
        grep -q "material-sprites] legacy PASS vanilla=254" "$RUN_OUT/client.log"
        grep -q "inventory-sample-grid-live PASS" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/legacy-material-sprites.json"
        echo "Material sprites assessed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = filesystem-discovery ]; then
        grep -q "filesystem-discovery-live PASS" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/material-filesystem-portrait.png"
        echo "Filesystem discovery checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = cube-reference ]; then
        grep -q "cube-reference-export PASS world=432" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/legacy-cube-reference.json"
        echo "Cube reference exported: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = directional-joins ]; then
        grep -q "directional-join-regression PASS" "$RUN_OUT/client.log"
        grep -q "directional-join-player PASS" "$RUN_OUT/client.log"
        echo "Directional joining checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = cube-joining ]; then
        grep -q "joined-fit-vanilla-appearance PASS cases=15" "$RUN_OUT/client.log"
        grep -q "joined-block-textures PASS 72" "$RUN_OUT/client.log"
        grep -q "cube-joining-live PASS" "$RUN_OUT/client.log"
        echo "Cube joining checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = channel-source-index ]; then
        grep -q "channel-source-index-range PASS" "$RUN_OUT/client.log"
        grep -q "channel-source-index-live PASS" "$RUN_OUT/client.log"
        echo "Channel source index checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = trigger-state ]; then
        grep -q "noncube-picker-input PASS" "$RUN_OUT/client.log"
        grep -q "channel-gui PASS GuiProgrammableTrigger" "$RUN_OUT/client.log"
        grep -q "trigger-state-live PASS" "$RUN_OUT/client.log"
        python3 - "$RUN_OUT" <<'PYIMAGE'
from pathlib import Path
from PIL import Image
import sys
for name in ('channels_2','trigger_state_world'):
    with Image.open(Path(sys.argv[1])/('shot_'+name+'.png')) as image:
        assert image.size==(1280,720), (name,image.size)
        image.verify()
PYIMAGE
        echo "Trigger state checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-render-cost ]; then
        grep -q "vehicle-render-cost PASS" "$RUN_OUT/client.log"
        echo "Vehicle render cost checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = segmented-door-tall ]; then
        grep -q "segmented-door-tall PASS" "$RUN_OUT/client.log"
        echo "Tall segmented checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = segmented-benchmark ]; then
        grep -q "segmented-benchmark PASS" "$RUN_OUT/client.log"
        echo "Segmented reference benchmark passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = segmented-door-legacy ]; then
        grep -q "segmented-door-legacy PASS" "$RUN_OUT/client.log"
        echo "Segmented door checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = render-density ]; then
        grep -q "dense-render PASS" "$RUN_OUT/client.log"
        echo "Dense rendering checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-docs ]; then
        grep -q "joined-arm-docs PASS" "$RUN_OUT/client.log"
        echo "Joined arm documentation captured: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = mekanism-tanks ]; then
        if [ "${VANDOR_LABS_MEKANISM_TANK_RESTART:-}" = save ]; then grep -q "mekanism-tank-save PASS" "$RUN_OUT/client.log"; else grep -q "mekanism-tank PASS" "$RUN_OUT/client.log"; fi
        echo "Native Mekanism tank vehicle checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = reactor-glass ]; then
        grep -q "reactor-glass PASS" "$RUN_OUT/client.log"
        echo "Standalone reactor glass checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-foreign ]; then
        grep -q "arm-foreign PASS" "$RUN_OUT/client.log"
        echo "PASS: installed arm foreign tank checks"
        exit 0
    fi
    if [ "$TARGET" = optional-decor ]; then
        grep -q "optional-decor PASS" "$RUN_OUT/client.log"
        echo "Optional decoration compatibility passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = foreign-buildings ]; then
        grep -q "foreign-building-live PASS" "$RUN_OUT/client.log"
        echo "Foreign building live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = glass-migration ]; then
        for marker in retired-glass-client ramp-glass-world moat-glass-render retired-glass-artwork; do grep -q "$marker PASS" "$RUN_OUT/client.log"; done
        echo "Retired glass client checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = segmented-door ]; then
        grep -q "segmented-door-live PASS" "$RUN_OUT/client.log"
        echo "Segmented door checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-saved-coupling ]; then
        grep -q "saved-coupling PASS" "$RUN_OUT/client.log"
        echo "Saved vehicle coupling checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-hover-recovery ]; then
        grep -q "saved-hover-recovery PASS" "$RUN_OUT/client.log"
        echo "Saved Hover recovery checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = coupler-articulation ]; then
        if [ "${VANDOR_LABS_COUPLER_PEERS_ONLY:-0}" = 1 ]; then
            grep -q "coupler-peers-live PASS" "$RUN_OUT/client.log"
        elif [ "${VANDOR_LABS_COUPLER_ARM_RELEASE_ONLY:-0}" = 1 ]; then
            grep -q "carried-arm-coupler-release-live PASS" "$RUN_OUT/client.log"
        elif [ "${VANDOR_LABS_COUPLER_ARM_MULTI_ONLY:-0}" = 1 ]; then
            grep -q "carried-arm-coupler-multi-live PASS" "$RUN_OUT/client.log"
        elif [ "${VANDOR_LABS_COUPLER_ARM_ONLY:-0}" = 1 ]; then
            grep -q "carried-arm-coupler-live PASS" "$RUN_OUT/client.log"
        else
            grep -q "coupler-articulation-live PASS" "$RUN_OUT/client.log"
            grep -q "vehicle-terrain-access PASS" "$RUN_OUT/client.log"
        fi
        echo "Coupler articulation live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = ramp-axis ]; then
        grep -q "ramp-axis-world PASS" "$RUN_OUT/client.log"
        grep -q "ramp-axis-live PASS" "$RUN_OUT/client.log"
        echo "Ramp axis live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = rftools-builder ]; then
        grep -q "rftools-builder PASS" "$RUN_OUT/client.log"
        echo "RFTools Builder live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = furniture ]; then
        grep -q "furniture-live PASS" "$RUN_OUT/client.log"
        echo "Furniture live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = navigation-module ]; then
        grep -q "navigation-module PASS" "$RUN_OUT/client.log"
        echo "Navigation module live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = navigation-vehicle ]; then
        grep -q "navigation-vehicle-${VANDOR_LABS_NAVIGATION_VEHICLE_PHASE:-write} PASS" "$RUN_OUT/client.log"
        echo "Vehicle navigation checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = redstone-tab-dispatch ]; then
        grep -q "redstone-tab-dispatch PASS" "$RUN_OUT/client.log"
        echo "Redstone tab input checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = appliances ]; then
        grep -q "appliances PASS" "$RUN_OUT/client.log"
        echo "Appliance checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = observer-performance ]; then
        grep -q "observer-performance PASS" "$RUN_OUT/client.log"
        echo "Observer performance checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = navigation-performance ]; then
        grep -q "navigation-performance PASS" "$RUN_OUT/client.log"
        echo "Navigation performance checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = navigation-world ]; then
        grep -q "navigation-world PASS" "$RUN_OUT/client.log"
        echo "Navigation world live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = screen-chips ]; then
        grep -q "screen-chips PASS" "$RUN_OUT/client.log"
        echo "Screen chip live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = core-icons ]; then
        grep -q "core-icons PASS" "$RUN_OUT/client.log"
        echo "Core icon live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = infuser-gui ]; then
        grep -q "infuser-gui PASS" "$RUN_OUT/client.log"
        echo "Matter Infuser GUI live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = ramp-dialog ]; then
        grep -q "ramp-dialog PASS" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/ramp-dialog-0-ramp.png"
        test -s "$RUN_OUT/ramp-dialog-1-ramp-compact.png"
        echo "Ramp dialog live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = machine-jei ]; then
        grep -q "machine-jei PASS" "$RUN_OUT/client.log"
        grep -q "machine-jei-transfer PASS" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/machine-jei-infusing.png"
        test -s "$RUN_OUT/machine-jei-synthesis.png"
        test -s "$RUN_OUT/machine-jei-assembly-press.png"
        test -s "$RUN_OUT/machine-jei-enclosed-gantry.png"
        echo "Machine JEI live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = circuit-builder ]; then
        grep "circuit-builder PASS" "$RUN_OUT/client.log"
        if [ "${VANDOR_LABS_CIRCUIT_BENCHMARK:-0}" = 1 ]; then grep "circuit-performance" "$RUN_OUT/client.log"; fi
        exit 0
    fi
    if [ "$TARGET" = synthesis-tower ]; then
        grep -q "synthesis-tower PASS" "$RUN_OUT/client.log"
        echo "Synthesis Tower live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = module-rack ]; then
        grep -q "module-rack PASS" "$RUN_OUT/client.log"
        echo "Module Rack live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-segmented-flight ]; then
        grep -q 'vehicle-segmented-flight PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = vehicle-reserves ]; then
        grep -q 'vehicle-reserves PASS' "$RUN_OUT/client.log"
        grep -q 'screen-native-state PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = vehicle-status ]; then
        if [ "${VANDOR_LABS_TEST_FLIGHT_KEYBOARD_ONLY:-0}" = 1 ]; then
            grep -q 'flight-keyboard-live PASS' "$RUN_OUT/client.log"
        else
            if [ "${VANDOR_LABS_TEST_MAXWELL_FLIGHT_ONLY:-0}" != 1 ]; then grep -q 'vehicle-status-client PASS' "$RUN_OUT/client.log"; fi
            grep -q 'maxwell-flight-basic PASS' "$RUN_OUT/client.log"
        fi
        grep -q 'screen-native-state PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = vehicle-design ]; then
        grep -q "vehicle-design PASS" "$RUN_OUT/client.log"
        echo "Vehicle design live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-safe-park ]; then
        if [ "${VANDOR_LABS_VEHICLE_SAFE_PARK_ARM_CURRENT:-}" = 1 ]; then grep -q "vehicle-safe-park-arm-current PASS" "$RUN_OUT/client.log"; elif [ "${VANDOR_LABS_VEHICLE_SAFE_PARK_ARM_ONLY:-}" = 1 ]; then grep -q "vehicle-safe-park-arm PASS" "$RUN_OUT/client.log"; else grep -q "vehicle-safe-park PASS" "$RUN_OUT/client.log"; fi
        echo "Safe Park live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = hover-controls ]; then
        grep -q "hover-client-controls PASS" "$RUN_OUT/client.log"
        echo "Hover controls checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-taxi ]; then
        grep -q "vehicle-taxi PASS" "$RUN_OUT/client.log"
        echo "Vehicle Taxi checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-ramps ]; then
        grep -q "vehicle-ramps PASS" "$RUN_OUT/client.log"
        echo "Saved vehicle ramp checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = copy-surfaces ]; then
        grep -q "copy-surfaces PASS" "$RUN_OUT/client.log"
        echo "Copy surface checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = copy-thermal ]; then
        grep -q "copy-thermal PASS" "$RUN_OUT/client.log"
        echo "Copy Thermal Dynamics checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-improvements ]; then
        grep -q "arm-improvements PASS" "$RUN_OUT/client.log"
        echo "Arm improvements passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-wall ]; then
        grep -q "arm-wall PASS" "$RUN_OUT/client.log"
        echo "Saved wall arm checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-placement ]; then
        grep -q "arm-placement PASS" "$RUN_OUT/client.log"
        echo "Arm placement and joining checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-riders ]; then
        grep -q "arm-rider PASS" "$RUN_OUT/client.log"
        echo "Arm rider checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-signs ]; then
        grep -q "vehicle-sign-render PASS" "$RUN_OUT/client.log"
        grep -q "vehicle-painting-render PASS" "$RUN_OUT/client.log"
        echo "Carried sign checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-start ]; then
        grep -q "arm-start PASS" "$RUN_OUT/client.log"
        echo "Arm starting-angle checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-push ]; then
        grep -q "arm-push PASS" "$RUN_OUT/client.log"
        echo "Incremental arm push checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = surface-arms ]; then
        grep -q "surface-arm-world PASS" "$RUN_OUT/client.log"
        echo "Saved Surface arm checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-endpoints ]; then
        grep -q "joined-arm PASS arm-endpoint" "$RUN_OUT/client.log"
        echo "Arm endpoint checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-joined ]; then
        grep -q "joined-arm PASS" "$RUN_OUT/client.log"
        echo "Joined arm checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-mining ]; then
        grep -q "arm-payload-mining PASS" "$RUN_OUT/client.log"
        echo "Arm payload mining passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-dish-continuity ]; then
        grep -q '\[vandorlabs\]\[dish-continuity\] PASS checks=' "$RUN_OUT/client.log"
        echo "Carried Dish animation continuity passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-core-handoff ]; then
        grep -q '\[vandorlabs\]\[core-handoff\] PASS checks=' "$RUN_OUT/client.log"
        echo "Core native/captured render handoff passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = observer-arm-power ]; then
        grep -q "arm-live PASS observer-power" "$RUN_OUT/client.log"
        grep -q "observer-duct-motion PASS" "$RUN_OUT/client.log"
        echo "Observer Arm power checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-core-use ]; then
        grep -q "arm-live PASS carried-core-use checks=" "$RUN_OUT/client.log"
        echo "Carried Core player operations passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-live ]; then
        grep -q "arm-live PASS" "$RUN_OUT/client.log"
        if [ "${VANDOR_LABS_ARM_LANDING_ANGLES_ONLY:-false}" = true ]; then
            if [ "${VANDOR_LABS_LANDING_ANGLE_TAXI_ONLY:-false}" = true ]; then
                grep -q "arm-live PASS landing-angles-taxi" "$RUN_OUT/client.log"
            else
                grep -q "arm-live PASS landing-angles checks=" "$RUN_OUT/client.log"
            fi
            echo "Landing angle player checks passed: $RUN_OUT"
            exit 0
        fi
        if [ "${VANDOR_LABS_ARM_CORE_ONLY:-false}" = true ]; then
            grep -q "arm-live PASS arm-core" "$RUN_OUT/client.log"
            for core_profile in 0 1 2; do grep -q "arm-core case PASS profile=$core_profile " "$RUN_OUT/client.log"; done
            echo "Core arm live checks passed: $RUN_OUT"
            exit 0
        fi
        grep -q "arm-saved PASS" "$RUN_OUT/client.log"
        grep -q "arm-replacement PASS" "$RUN_OUT/client.log"
        grep -q "arm-payload-mining PASS" "$RUN_OUT/client.log"
        echo "Live arm checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = arm-recovery ]; then
        grep -q "arm-durable-recovery PASS" "$RUN_OUT/client.log"
        echo "Arm restart recovery passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = taxi-visibility ]; then
        grep -q "saved-taxi-world-visibility PASS" "$RUN_OUT/client.log"
        echo "Saved Taxi visibility checked: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = taxi-landing27 ]; then
        grep -q "taxi-landing27 PASS" "$RUN_OUT/client.log"
        echo "Taxi landing gear checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = transmission ]; then
        grep -q "transmission-settings PASS" "$RUN_OUT/client.log"
        grep -q "inline-transmitter-survival PASS" "$RUN_OUT/client.log"
        echo "Transmission settings passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = shader-startup ]; then
        grep -q "shader-startup PASS" "$RUN_OUT/client.log"
        grep -q "glass-native-scene PASS" "$RUN_OUT/client.log"
        if grep -Eiq "error: invalid program|error compiling|failed creating shader|shader.*compile.*failed" "$RUN_OUT/client.log"; then echo "FAIL: shader program compilation failed; see $RUN_OUT/client.log"; exit 1; fi
        echo "Shader startup checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = programmable-lights ]; then
        grep -q "light-hidden-faces PASS" "$RUN_OUT/client.log"
        echo "Programmable Light focused client checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = split-diagonal-screens ]; then
        grep -q "split-diagonal-screens PASS" "$RUN_OUT/client.log"
        exit $?
    fi
    if [ "$TARGET" = screen-modes ]; then
        grep -q "screen-mode-world PASS" "$RUN_OUT/client.log"
        grep -q "screen-mode-client PASS" "$RUN_OUT/client.log"
        echo "Screen mode live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = cruise-physical ]; then
        grep -q "cruise-physical PASS" "$RUN_OUT/client.log"
        exit $?
    fi
    if [ "$TARGET" = maxwell-cruise ]; then
        grep -q "maxwell-cruise PASS" "$RUN_OUT/client.log" && test -s "$RUN_OUT/maxwell-cruise.png"
        exit $?
    fi
    if [ "$TARGET" = maxwell-drive ]; then
        grep -q "maxwell-runtime PASS" "$RUN_OUT/client.log"
        grep -q "maxwell-block-burn PASS" "$RUN_OUT/client.log"
        grep -q "maxwell-drive PASS" "$RUN_OUT/client.log"
        test -s "$RUN_OUT/shot_maxwell-assembly-front.png"
        exit 0
    fi
    if [ "$TARGET" = pulse-screens ]; then
        grep -q "pulse-screen-world PASS" "$RUN_OUT/client.log"
        grep -q "pulse-screen-client PASS" "$RUN_OUT/client.log"
        echo "Pulse screen live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = display-activation ]; then
        grep -q "display-activation PASS" "$RUN_OUT/client.log"
        echo "Display activation live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = display-materials ]; then
        grep -q "display-material-live PASS" "$RUN_OUT/client.log"
        echo "Display material live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = glass-display-order ]; then
        if [ "${VANDOR_LABS_TEST_EXISTING_GLASS_SCENE:-false}" = true ]; then
            grep -q "glass-native-scene CAPTURE" "$RUN_OUT/client.log"
            echo "Existing native glass scene captured (requires visual review): $RUN_OUT"
        else
            grep -q "glass-display-order PASS" "$RUN_OUT/client.log"
            echo "Glass display ordering checks passed: $RUN_OUT"
        fi
        exit 0
    fi
    if [ "$TARGET" = display-expansion ]; then
        grep -q "display-expansion-animations PASS" "$RUN_OUT/client.log"
        grep -q "screen-catalog-live PASS" "$RUN_OUT/client.log"
        echo "Display expansion live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = classic-controls ]; then
        grep -q "classic-controls PASS" "$RUN_OUT/client.log"
        grep -q "screen-catalog-live PASS" "$RUN_OUT/client.log"
        echo "Classic controls live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = screen-catalog ]; then
        grep -q "screen-catalog-live PASS" "$RUN_OUT/client.log"
        echo "Screen catalog live checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = artwork27 ]; then
        grep -q "artwork27-focused PASS" "$RUN_OUT/client.log"
        grep -q "shared-screen-transmitter PASS" "$RUN_OUT/client.log"
        echo "Live artwork 2.7 checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = coupling ]; then
        grep -q "coupling-focused PASS" "$RUN_OUT/client.log"
        echo "Live coupling checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-arm-observer ]; then
        grep -q "vehicle-arm-observer PASS" "$RUN_OUT/client.log"
        echo "Vehicle Arm observer checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = rack-battery-observers ]; then
        grep -q "rack-battery-observers PASS" "$RUN_OUT/client.log"
        echo "Rack battery observer checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = copy-compat ]; then
        grep -q 'copy-compat-runtime PASS' "$RUN_OUT/client.log"
        grep -q 'WorldEdit Large Door paste PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = thruster-flight ]; then
        grep -q "thruster-flight PASS" "$RUN_OUT/client.log"
        echo "Thruster-only Flight checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-duct-fuel ]; then
        grep -q "vehicle-duct-fuel PASS" "$RUN_OUT/client.log"
        echo "Fuelled Fluiduct vehicle checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = vehicle-resources ]; then
        grep -q "vehicle-resources PASS" "$RUN_OUT/client.log"
        echo "Carried resource network checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = utility26 ]; then
        grep -q "utility26-focused PASS" "$RUN_OUT/client.log"
        echo "Live utility 2.6 checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = bridge-machines ]; then
        grep -q 'bridge-machines PASS' "$RUN_OUT/client.log"
        grep -q 'integrated-chip-mounts PASS' "$RUN_OUT/client.log"
        grep -q 'navigation-tables PASS' "$RUN_OUT/client.log"
        grep -q 'navigation-display-inputs PASS' "$RUN_OUT/client.log"
        grep -q 'navigation-display-client PASS' "$RUN_OUT/client.log"
        grep -q 'constructor-render-lifetime PASS' "$RUN_OUT/client.log"
        grep -q 'machine-display-inputs PASS' "$RUN_OUT/client.log"
        grep -q 'machine-display-pixels PASS' "$RUN_OUT/client.log"
        grep -q 'machine-display-client PASS' "$RUN_OUT/client.log"
        grep -q 'reverse-hover-steering PASS' "$RUN_OUT/client.log"
        echo "Live bridge machine regressions passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = machine-build-docs ]; then
        grep -q 'machine-build-docs PASS' "$RUN_OUT/client.log"
        echo "Machine build documentation captured: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = render-regressions ]; then
        grep -q 'render-regressions PASS' "$RUN_OUT/client.log"
        grep -q 'vehicle-interior-visibility PASS' "$RUN_OUT/client.log"
        if [ -n "${VANDOR_LABS_TEST_OPTIFINE:-}" ]; then grep -q 'OptiFine shadow flag=true' "$RUN_OUT/client.log"; fi
        grep -q 'vehicle-vertex-format-live PASS' "$RUN_OUT/client.log"
        grep -q 'diagonal-filled-caps PASS' "$RUN_OUT/client.log"
        grep -q 'ramp-active-face-models PASS' "$RUN_OUT/client.log"
        grep -q 'vehicle-status-controller-live PASS' "$RUN_OUT/client.log"
        echo "Live render regressions passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = actual-plate-hover ]; then
        grep -q 'actual-plate-hover PASS' "$RUN_OUT/client.log"
        echo "Actual plate Hover checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = creative-catalog ]; then
        grep -q 'creative-catalog PASS' "$RUN_OUT/client.log"
        if [ -n "${VANDOR_LABS_TEST_JEI:-}" ]; then
            grep -q 'creative-catalog-JEI-live PASS' "$RUN_OUT/client.log"
        fi
        echo "Live creative catalog checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = pbr-materials ]; then
        grep -q 'pbr-materials-live PASS' "$RUN_OUT/client.log"
        echo "Live PBR resource checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = material-finishes ]; then
        grep -q 'material-finishes-live PASS' "$RUN_OUT/client.log"
        grep -q 'cube-dialog-live PASS' "$RUN_OUT/client.log"
        echo "Live material picker checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = duplifier-direction ]; then
        grep -q 'duplifier-direction-live PASS' "$RUN_OUT/client.log"
        echo "Live Duplifier direction checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = solid-housing ]; then
        grep -q "solid-housing PASS" "$RUN_OUT/client.log"
        echo "Live solid housing checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = fluids ]; then
        grep -q 'mount-company-filter PASS' "$RUN_OUT/client.log"
        grep -q 'mount-filter-live PASS' "$RUN_OUT/client.log"
        grep -q 'stair-appearance PASS' "$RUN_OUT/client.log"
        grep -q 'diagonal-trapdoor-direction-dialog PASS' "$RUN_OUT/client.log"
        grep -q 'fluid-render-bounds PASS cases=132 cameraViews=10' "$RUN_OUT/client.log"
        grep -q 'fluid-lightmap PASS cases=256' "$RUN_OUT/client.log"
        grep -q 'fluid-boundary-matrix PASS' "$RUN_OUT/client.log"
        grep -q 'submerged-contact-views PASS' "$RUN_OUT/client.log"
        grep -q 'fluid-pool PASS' "$RUN_OUT/client.log"
        grep -q 'fluid-focused PASS' "$RUN_OUT/client.log"
        echo "Live fluid checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = cockpit-park ]; then
        grep -q "cockpit-park PASS" "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = cockpit-touch ]; then
        grep -q 'cockpit-touch PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = cockpit ]; then
        grep -q 'cockpit-controls PASS' "$RUN_OUT/client.log"
        grep -q 'cockpit-linked-screens PASS' "$RUN_OUT/client.log"
        grep -q 'cockpit-redstone-render PASS' "$RUN_OUT/client.log"
        grep -q 'cockpit-control-dialog PASS' "$RUN_OUT/client.log"
        grep -q 'vehicle-status-autopilot-live PASS' "$RUN_OUT/client.log"
        grep -q 'cockpit-network-clock-live PASS' "$RUN_OUT/client.log"
        grep -q 'plain-canopy-glass-pilot PASS cases=16' "$RUN_OUT/client.log"
        grep -q 'cockpit-wall-canopy PASS cases=6' "$RUN_OUT/client.log"
        grep -q 'cockpit-focused PASS' "$RUN_OUT/client.log"
        echo "Live cockpit checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = trapdoor-frames ]; then
        grep -q "trapdoor-solid-materials PASS" "$RUN_OUT/client.log"
        grep -q "trapdoor-frame-aperture PASS" "$RUN_OUT/client.log"
        echo "Live trapdoor material and cutout checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = door-appearance ]; then
        grep -q "door-appearance-live PASS" "$RUN_OUT/client.log"
        echo "Live door appearance checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = corner-glass ]; then
        grep -q 'corner-glass PASS' "$RUN_OUT/client.log"
        test -s "$RUN_OUT/corner-glass-middle.png"
        echo "Corner glass checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = glass-appearance ]; then
        python3 testclient/analyze_diagonal_frame_edges.py "$RUN_OUT"
        grep -q 'glass-appearance-live PASS' "$RUN_OUT/client.log"
        echo "Live glass checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = pilot-seat ]; then
        grep -q "pilot-seat-world PASS" "$RUN_OUT/client.log"
        grep -q "pilot-seat-model PASS" "$RUN_OUT/client.log"
        grep -q "pilot-seat-live PASS" "$RUN_OUT/client.log"
        for name in icons facings mounted; do test -s "$RUN_OUT/shot_pilot_seat_$name.png"; done
        python3 testclient/analyze_pilot_seat.py "$RUN_OUT"
        echo "Live Pilot Seat checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = canopy-glass-order ]; then
        grep -q "canopy-glass-order PASS" "$RUN_OUT/client.log"
        echo "Canopy glass order checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = canopy-cost ]; then
        grep -q 'canopy-glass-cost PASS cases=60' "$RUN_OUT/client.log"
        echo "Canopy Glass cost comparison passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = canopy-stretch ]; then
        grep -q 'canopy-stretch PASS' "$RUN_OUT/client.log"
        test -s "$RUN_OUT/canopy-stretch-canopy.png" && test -s "$RUN_OUT/canopy-stretch-long.png"
        exit 0
    fi
    if [ -n "${TABLE_MARKER:-}" ]; then
        grep -q "$TABLE_MARKER" "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = doors ]; then
        grep -q 'programmable-doors-live PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = wheel-motion ]; then
        grep -q 'wheel-motion-client PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = apu ]; then
        grep -q 'apu PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = large-door-iris ]; then
        grep -q 'large-door-iris PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = maxwell-sound ]; then
        grep -q 'maxwell-sound PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = taxi-wheels ]; then
        grep -q 'taxi-wheels PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = glass-navigation ]; then
        grep -q 'glass-navigation PASS' "$RUN_OUT/client.log"
        for scene in parked-regular parked-wide-half carried-regular carried-wide-half; do
            for state in blank map; do test -s "$RUN_OUT/glass_navigation-$scene-$state.png"; done
        done
        exit 0
    fi
    if [ "$TARGET" = glass-status ]; then
        grep -q 'glass-status PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = maxwell-models ]; then
        grep -q 'maxwell-models PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = large-door-tiling ]; then
        grep -q 'large-door-tiling PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = journeymap-labels ]; then
        grep -q 'journeymap-labels PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = canopy-pilot-hud ]; then
        grep -q 'canopy-pilot-hud PASS parked and carried' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = canopy-displays ]; then
        grep -q 'canopy-displays PASS' "$RUN_OUT/client.log"
        exit 0
    fi
    if [ "$TARGET" = large-canopies ]; then
        grep -q 'large-canopy-live PASS' "$RUN_OUT/client.log"
        grep -q 'canopy-opacity-render PASS' "$RUN_OUT/client.log"
        echo "Live large canopy and material opacity checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = canopy-items ]; then
        grep -q 'canopy-item-presentation PASS' "$RUN_OUT/client.log"
        echo "Canopy item presentation checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = canopy-item-placement ]; then
        grep -q 'canopy-item-placement PASS cases=2' "$RUN_OUT/client.log"
        echo "Canopy stored-footprint player placement checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = canopies ]; then
        grep -q "canopy-world PASS" "$RUN_OUT/client.log"
        grep -q "canopy-saved-collision PASS" "$RUN_OUT/client.log"
        grep -q "canopy-three-wide PASS" "$RUN_OUT/client.log"
        grep -q "canopy-surfaces PASS" "$RUN_OUT/client.log"
        grep -q "canopy-harvest-clicks PASS" "$RUN_OUT/client.log"
        grep -q "canopy-icons PASS" "$RUN_OUT/client.log"
        grep -q "canopy-live PASS" "$RUN_OUT/client.log"
        for name in closed open designs icons side_trim side_trim_shifted; do test -s "$RUN_OUT/shot_canopy_$name.png"; done
        echo "Live canopy checks passed: $RUN_OUT"
        exit 0
    fi
    if [ "$TARGET" = armor ] || [ "$TARGET" = armor-tools ] || [ "$TARGET" = armor-duplifier ]; then
        grep -q 'armor-duplifier-matrix PASS native=192' "$RUN_OUT/client.log"
        grep -q 'armor-custom-picker PASS cases=4' "$RUN_OUT/client.log"
        grep -q 'armor-duplifier-interactions PASS cases=6' "$RUN_OUT/client.log"
        if [ "$TARGET" = armor-duplifier ]; then
            echo "Live armor Duplifier checks passed: $RUN_OUT"
            exit 0
        fi
        grep -q 'armor-world-sampling PASS cases=25' "$RUN_OUT/client.log"
        grep -q 'armor-stand-configuration PASS cases=8' "$RUN_OUT/client.log"
        if [ "$TARGET" = armor-tools ]; then
            echo "Live armor tool checks passed: $RUN_OUT"
            exit 0
        fi
        grep -q 'armor-material-centering PASS' "$RUN_OUT/client.log"
        grep -q 'programmable-armor PASS' "$RUN_OUT/client.log"
        grep -q 'role-armor PASS choices=48 icons=48 sets=16' "$RUN_OUT/client.log"
        test -s "$RUN_OUT/shot_armor_picker.png"
        test -s "$RUN_OUT/shot_armor_worn_and_icons.png"
        for role in bioengineer scientist hazmat repairman pilot civilian_staff spaceship_staff security_rescue; do
            test -s "$RUN_OUT/shot_armor_stand_set_$role.png"
            test -s "$RUN_OUT/shot_armor_stand_set_${role}_open.png"
        done
        echo "Live armor checks passed: $RUN_OUT"
        echo "Live-client artifacts: $RUN_OUT"
        exit 0
    fi
    python3 testclient/validate_focused_gallery.py "$RUN_OUT" "$PREFIX" "$TARGET"
    if [ "$TARGET" = redstone-dialogs ] || [ "$TARGET" = control-icons ]; then python3 testclient/analyze_signal_control_icons.py "$RUN_OUT"; fi
    echo "Live-client artifacts: $RUN_OUT"
    exit 0
fi
grep -q '\[vandorlabs\]\[reprolab\] followup-1.2-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] distant-geometry-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] version-1.2-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] face-textures-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] duplifier-connected-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] duplifier-options-gui PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] duplifier-mode-icon PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-assembly PASS flat_rotating_open' "$RUN_OUT/client.log"
grep -q 'trapdoor-assembly PASS rectangle_rotating_open' "$RUN_OUT/client.log"
grep -q 'trapdoor-assembly PASS v_sliding_open' "$RUN_OUT/client.log"
grep -q 'trapdoor-assembly PASS stagger_sliding_open' "$RUN_OUT/client.log"
python3 testclient/analyze_viewscreen.py "$RUN_OUT" --texture-variant
python3 testclient/analyze_space_doors.py "$RUN_OUT"
python3 testclient/analyze_landing_gear.py "$RUN_OUT"
python3 testclient/analyze_seat_icons.py "$RUN_OUT"
python3 testclient/analyze_light_and_glass.py "$RUN_OUT"
python3 testclient/analyze_diagonal_joins.py "$RUN_OUT"
python3 testclient/analyze_ramp_rendering.py "$RUN_OUT"
for shape in halfwidth shallow; do
    for layout in horizontal stagger; do
        for motion in rotating sliding inset_sliding; do
            grep -q "diagonal-partial-patch-runtime PASS client patch_${shape}_${layout}_${motion}_open" "$RUN_OUT/client.log"
        done
    done
done
for family in block slab door trapdoor; do
    grep -q "custom-picker-reopen-runtime PASS $family" "$RUN_OUT/client.log"
done
grep -q 'diagonal-sliding-style-gui PASS into wall' "$RUN_OUT/client.log"
grep -q 'diagonal-sliding-style-gui PASS over wall' "$RUN_OUT/client.log"
grep -q 'opposing-next-block-runtime PASS client' "$RUN_OUT/client.log"
grep -q 'next-block-open-placement-runtime PASS' "$RUN_OUT/client.log"
grep -q 'diagonal-staggered-mode-runtime PASS gallery_trapdoor_stagger_halfwidth_sliding_open' "$RUN_OUT/client.log"
grep -q 'diagonal-staggered-mode-runtime PASS gallery_trapdoor_stagger_shallow_rotating_open' "$RUN_OUT/client.log"
grep -q 'diagonal-outward-runtime PASS client' "$RUN_OUT/client.log"
grep -q 'diagonal-trapdoor-hotbar-runtime PASS' "$RUN_OUT/client.log"
grep -q 'duplifier-dialog-layout PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-side-placement-runtime PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-offset-copy-neighbor-runtime PASS' "$RUN_OUT/client.log"
grep -q 'offset-trapdoor-hitbox-runtime PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-group-offset-guard PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-controls-runtime PASS' "$RUN_OUT/client.log"
grep -q 'sliding-next-mount-overlap-runtime PASS client closed' "$RUN_OUT/client.log"
grep -q 'sliding-next-mount-overlap-runtime PASS client open' "$RUN_OUT/client.log"
grep -q 'vanilla-trapdoor-alignment-runtime PASS client' "$RUN_OUT/client.log"
grep -q 'imported-materials-runtime PASS' "$RUN_OUT/client.log"
grep -q 'retired-texture-fallback PASS' "$RUN_OUT/client.log"
grep -q 'batched-lighting-inputs PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-movement-hinge-gui PASS' "$RUN_OUT/client.log"
grep -q 'trapdoor-material-runtime PASS diagonal_custom_door_tile' "$RUN_OUT/client.log"
grep -q 'trapdoor-material-runtime PASS flat_custom_door_tile' "$RUN_OUT/client.log"
grep -q 'light-hidden-faces PASS' "$RUN_OUT/client.log"
grep -q 'placement-texture-and-distance PASS' "$RUN_OUT/client.log"
grep -q 'diagonal-lighting-data PASS' "$RUN_OUT/client.log"
grep -q 'diagonal-fill-textures PASS' "$RUN_OUT/client.log"
grep -q 'diagonal-direction-gui PASS' "$RUN_OUT/client.log"
grep -q 'ramp-texture-option PASS' "$RUN_OUT/client.log"
grep -q 'ramp-matching-gui PASS' "$RUN_OUT/client.log"
grep -q 'redstone-load-safety PASS' "$RUN_OUT/client.log"
echo "PASS: optional ramp texture matching and redstone load safety"
echo "PASS: filled diagonal faces use the main texture; slope dialog preserves the upper half"
grep -q '\[vandorlabs\]\[reprolab\] door-runtime PASS' "$RUN_OUT/client.log"
echo "PASS: live door state, pairing, and collision contracts"
grep -q '\[vandorlabs\]\[reprolab\] space-door-settings PASS' "$RUN_OUT/client.log"
echo "PASS: Programmable Door defaults and creative pick-block settings round trips"
grep -q '\[vandorlabs\]\[reprolab\] redstone-channel-runtime PASS' "$RUN_OUT/client.log"
echo "PASS: loaded-block redstone channel propagation and persistence"
grep -q '\[vandorlabs\]\[reprolab\] chair-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] pilot-seat-world PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] pilot-seat-model PASS' "$RUN_OUT/client.log"
echo "PASS: live chair mounting, seat height, and cleanup contracts"
grep -q '\[vandorlabs\]\[reprolab\] controller-runtime PASS' "$RUN_OUT/client.log"
echo "PASS: controller selection, redstone, obstruction and source-restoration contracts"
grep -q '\[vandorlabs\]\[reprolab\] light-picker-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] custom-materials-runtime PASS' "$RUN_OUT/client.log"
grep -q '\[vandorlabs\]\[reprolab\] screen-runtime PASS' "$RUN_OUT/client.log"
echo "PASS: programmable screen persistence, packets, and facing contracts"
grep -q '\[vandorlabs\]\[reprolab\] copy-compat-runtime PASS' "$RUN_OUT/client.log"
echo "PASS: WorldEdit and Better Builder's Wands copy contracts"
grep -q '\[vandorlabs\]\[reprolab\] item-runtime PASS' "$RUN_OUT/client.log"
echo "PASS: standalone item registration, shaped crafting, and baked model"
echo "Live-client artifacts: $RUN_OUT"
