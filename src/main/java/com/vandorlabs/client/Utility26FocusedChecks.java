package com.vandorlabs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;

/** Independent focused fixtures report all failures before ending the disposable client. */
final class Utility26FocusedChecks {
    private static int ticks;private static boolean splitLive,arms210,batteryPolicyDone;
    private interface Check{void run()throws Exception;}
    private static void check(java.util.List<Throwable> failures,String name,Check action){
        try{action.run();}catch(Exception|LinkageError failure){System.err.println("[vandorlabs][reprolab] utility26 fixture FAILED "+name);failure.printStackTrace();failures.add(failure);}
    }
    private static java.util.concurrent.Future<Boolean> orbitCold;
    static boolean tick(Minecraft mc,java.io.File output)throws Exception{
        if(Boolean.getBoolean("vandorlabs.maxwellServoChecks"))return MaxwellServoChecks.tick(mc);
        if(System.getProperty("vandorlabs.parkedOwnershipPhase")!=null)return com.vandorlabs.vehicle.ParkedOwnershipChecks.tick(mc);
        if(Boolean.getBoolean("vandorlabs.savedOculusChecks"))return com.vandorlabs.gear.SavedOculusArmChecks.tick(mc,output);
        if(Boolean.getBoolean("vandorlabs.stowedFootOnly"))return com.vandorlabs.gear.ArmStowedFootLiveChecks.tick(mc);
        if(Boolean.getBoolean("vandorlabs.glassStaleOwnerOnly"))return GlassStaleOwnerLiveChecks.tick(mc);
        if(Boolean.getBoolean("vandorlabs.glassArtworkTerrainOnly"))return GlassArtworkTerrainLiveChecks.tick(mc);
        if(Boolean.getBoolean("vandorlabs.xDoorLiftOnly"))return com.vandorlabs.gear.XDoorLiftAnimation.tick(mc);
        if("true".equals(System.getenv("VANDOR_RESOURCE_PORT_MODS_ONLY")))return ResourcePortModLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_RESOURCE_PORTS_ONLY")))return ResourcePortLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_DIALOG_GALLERY"))){if(++ticks<80)return false;SourceDialogGallery.run(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS dialog gallery");return true;}
        String orbitPhase=System.getenv("VANDOR_ORBIT_RECOVERY_PHASE");
        if(orbitPhase!=null){
            if(++ticks<80)return false;
            if(orbitCold==null)orbitCold=mc.getIntegratedServer().callFromMainThread(()->{
                if(com.vandorlabs.vehicle.OrbitRecoveryChecks.recovering())return false;
                com.vandorlabs.vehicle.OrbitRecoveryChecks.run(mc.getIntegratedServer().getPlayerList().getPlayers().get(0),"write".equals(orbitPhase));
                return true;
            });
            if(!orbitCold.isDone())return false;
            if(!orbitCold.get()){orbitCold=null;return false;}
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS orbit partial saves "+orbitPhase);return true;
        }
        if("true".equals(System.getenv("VANDOR_DRIVE_RENDER_ONLY"))){
            if(++ticks<80)return false;
            DriveClientChecks.run(mc,output);
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS drive rendering and climbing exhaust");
            return true;
        }
        if("true".equals(System.getenv("VANDOR_MACHINE_DIALOGS_ONLY"))){if(++ticks<80)return false;MachineDialogVisualChecks.run(mc,output);SurfaceClientChecks.dialogs(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS machine-dialogs-only actualSourcePort+Surface");return true;}
        if("true".equals(System.getenv("VANDOR_BATTERY_POLICY_ONLY"))){
            if(batteryPolicyDone)return true;if(++ticks<80)return false;
            mc.getIntegratedServer().callFromMainThread(()->{com.vandorlabs.ports.BatteryPortRuntimeChecks.run(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));return null;}).get();
            batteryPolicyDone=true;System.out.println("[vandorlabs][reprolab] utility26-focused PASS battery-policy-only");return true;
        }
        if(arms210){if(!com.vandorlabs.gear.ArmMiddleLiveChecks.tick(mc))return false;System.out.println("[vandorlabs][reprolab] utility26-focused PASS arms-210-only");return true;}
        if(splitLive){if(!VehicleSplitClientChecks.tick(mc))return false;System.out.println("[vandorlabs][reprolab] coupling-focused PASS");return true;}
        if(++ticks==1){mc.displayGuiScreen(null);mc.gameSettings.pauseOnLostFocus=false;mc.gameSettings.renderDistanceChunks=3;}
        if(Boolean.getBoolean("vandorlabs.armDoubleOnly")){
            if(ticks<80)return false;
            if(!arms210){com.vandorlabs.gear.client.ArmDoubleHingeRenderChecks.run(mc);GearDialogChecks.run(mc,output);arms210=true;}
            return false;
        }
        if(Boolean.getBoolean("vandorlabs.landingFootDialogOnly")){if(ticks<80)return false;GearDialogChecks.landingDirections(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS landing-foot-dialog");return true;}
        if("true".equals(System.getenv("VANDOR_SEGMENTED_COLLISIONS_ONLY")))return SegmentedCollisionLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_GEAR_TILE_OWNERSHIP_ONLY")))return GearTileOwnershipLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_NATIVE_RECEIPT_ROLLBACK_ONLY")))return NativeReceiptRollbackClientChecks.tick(mc);
        if("true".equals(System.getenv("VANDOR_NATIVE_RECEIPT_ONLY")))return NativeCouplerReceiptClientChecks.tick(mc);
        if("true".equals(System.getenv("VANDOR_GEAR_MOTION_SCOPE_ONLY")))return GearMotionScopeLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_ARM_UNPAIRED_COUPLER_ONLY")))return VehicleArmCouplerUnpairedLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_ARMS_210_FRAME_ONLY"))){if(ticks<80)return false;com.vandorlabs.gear.client.ArmMiddleRenderChecks.runFootFrames(mc);System.out.println("[vandorlabs][reprolab] utility26-focused PASS arms-210-foot-frame");return true;}
        if("true".equals(System.getenv("VANDOR_ARMS_210_JOINED_LANDING_ONLY"))||"true".equals(System.getenv("VANDOR_ARMS_210_JOINED_WHEELS_ONLY")))return com.vandorlabs.gear.ArmJoinedLandingLiveChecks.tick(mc);
        if("true".equals(System.getenv("VANDOR_ARMS_210_SOCKET_ONLY"))||"true".equals(System.getenv("VANDOR_ARMS_210_LARGE_ONLY")))return com.vandorlabs.gear.ArmSocketLandingLiveChecks.tick(mc);
        if("true".equals(System.getenv("VANDOR_ARMS_210_ENDPOINT_ONLY")))return com.vandorlabs.gear.ArmEndpointLandingLiveChecks.tick(mc);
        if("true".equals(System.getenv("VANDOR_ARM_ENDPOINT_COUPLER_ONLY")))return com.vandorlabs.gear.ArmEndpointCouplerLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_ARM_PARKING_HOLD_ONLY")))return ArmParkingHoldLiveChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_WALL_PLACEMENT_ONLY")))return WallAgainstPlacementChecks.tick(mc);
        if("true".equals(System.getenv("VANDOR_TAXI_HOVER_GESTURE_ONLY"))){if(ticks<80)return false;return TaxiHoverGestureChecks.tick(mc);}
        if("true".equals(System.getenv("VANDOR_DENSE_GLASS_CACHE_ONLY")))return DenseGlassCacheChecks.tick(mc,output);
        if("true".equals(System.getenv("VANDOR_SEGMENTED_DENSITY_ONLY")))return SegmentedDoorDensityChecks.run(mc,output);
        if("true".equals(System.getenv("VANDOR_SEGMENTED_GATES_ONLY")))return SegmentedGateLiveChecks.tick(mc,output);
        if(ticks!=80)return false;
        if("true".equals(System.getenv("VANDOR_RETRACTED_VEHICLE_SCAN_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{
                com.vandorlabs.gear.Gear26RuntimeChecks.retractedVehicle(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));
                return null;
            }).get();
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS retracted-vehicle-scan");
            return true;
        }
        if("true".equals(System.getenv("VANDOR_PORT_HULL_ONLY"))){PortHullPickerChecks.run(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS port-hull-only");return true;}
        if("true".equals(System.getenv("VANDOR_STRUCTURE_EDIT_ROLLBACK_ONLY"))){mc.getIntegratedServer().callFromMainThread(()->{com.vandorlabs.vehicle.VehicleStructureEditChecks.run(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));return null;}).get();System.out.println("[vandorlabs][reprolab] utility26-focused PASS structure-publication-rollback");return true;}
        if("true".equals(System.getenv("VANDOR_ARMS_210_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{Arm210Checks.server(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));NonWheeledGearRuntimeChecks.twoSkis(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));ModularGearFollowupRuntimeChecks.skis(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));return null;}).get();
            GearDialogChecks.run(mc,output);GearDialogChecks.landingDirections(mc,output);com.vandorlabs.gear.client.ArmMiddleRenderChecks.run(mc,output);
            arms210=true;return false;
        }
        if("true".equals(System.getenv("VANDOR_HEX_TANK_CACHE_ONLY"))){HexTankClientChecks.run(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS hex-tank-cache-only");return true;}
        if("true".equals(System.getenv("VANDOR_BATTERY_CACHE_ONLY"))){BatteryCacheClientChecks.run(mc);System.out.println("[vandorlabs][reprolab] utility26-focused PASS battery-cache-only");return true;}
        if("true".equals(System.getenv("VANDOR_UTILITY_DOORS_ONLY"))){UtilityDoorArtworkChecks.run(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS utility-doors-only");return true;}
        if("true".equals(System.getenv("VANDOR_SEGMENTED_TILE_ONLY"))){SegmentedTileModeChecks.run(mc,output);System.out.println("[vandorlabs][reprolab] utility26-focused PASS segmented-tile-only");return true;}
        if("true".equals(System.getenv("VANDOR_CHANNEL_INPUT_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);net.minecraft.entity.player.EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);CopyChannelChecks.run();com.vandorlabs.copier.CopyPlanRuntimeChecks.run(world,actor);com.vandorlabs.copier.CopyRuntimeChecks.channelRangeFocus(world,actor);com.vandorlabs.vehicle.VehicleCouplingTransferChecks.channelRangeFocus(world,actor);return null;}).get();
            ChannelInputClientChecks.run(mc,output);
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS channel-input-only");return true;
        }
        if(Boolean.getBoolean("vandorlabs.couplingChecksOnly")){
            if(!Boolean.getBoolean("vandorlabs.splitClientOnly"))mc.getIntegratedServer().callFromMainThread(()->{
                net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);
                net.minecraft.entity.player.EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                com.vandorlabs.vehicle.VehicleUpgradeChecks.run(world);
                com.vandorlabs.vehicle.VehicleCouplingRuntimeChecks.run(world,actor);
                com.vandorlabs.vehicle.VehicleCouplingTransferChecks.run(world,actor);
                com.vandorlabs.vehicle.VehicleSplitChecks.run(world,actor);
                return null;
            }).get();
            splitLive=true;return false;
        }
        if("true".equals(System.getenv("VANDOR_COPY_POLICY_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{
                net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);
                net.minecraft.entity.player.EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                com.vandorlabs.copier.CopyPlanRuntimeChecks.run(world,actor);CopyChannelChecks.run();return null;
            }).get();
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS copy-policy-only");return true;
        }
        if("true".equals(System.getenv("VANDOR_TRACK_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{
                net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);
                net.minecraft.entity.player.EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                com.vandorlabs.gear.track.TrackRuntimeChecks.run(world,actor);return null;
            }).get();
            TrackClientChecks.run(mc,output);
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS track-only");return true;
        }
        if("true".equals(System.getenv("VANDOR_PLATE_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{
                net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);
                net.minecraft.entity.player.EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                com.vandorlabs.plate.PlateRuntimeChecks.run(world,actor,new BlockPos(560,104,170));return null;
            }).get();
            PressurePlateClientChecks.run(mc,output);
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS pressure-plate-only");return true;
        }
        if("true".equals(System.getenv("VANDOR_PROGRAMMER_ONLY"))){
            mc.getIntegratedServer().callFromMainThread(()->{com.vandorlabs.programmer.ProgrammerRuntimeChecks.run(mc.getIntegratedServer().getWorld(0),new BlockPos(500,104,120));com.vandorlabs.programmer.ProgrammerMiningSourceChecks.run(mc.getIntegratedServer().getWorld(0),new BlockPos(800,110,120),output);return null;}).get();
            com.vandorlabs.programmer.client.ProgrammerClientChecks.run(mc,output);
            System.out.println("[vandorlabs][reprolab] utility26-focused PASS programmer-only");return true;
        }
        java.util.List<Throwable> failures=mc.getIntegratedServer().callFromMainThread(()->{
            java.util.List<Throwable> problems=new java.util.ArrayList<>();
            net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);
            net.minecraft.entity.player.EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
            check(problems,"spatial redstone range",()->RedstoneRangeRuntimeChecks.run(world,actor));
            check(problems,"cockpit copy",()->CockpitCopyRuntimeChecks.run(world,actor));
            check(problems,"boundaries and ramps",()->Utility26RuntimeChecks.run(world,actor));
            check(problems,"optional block compatibility",()->ForeignCompatibility26Checks.run(world,actor));
            check(problems,"arms and tracks",()->com.vandorlabs.gear.Gear26RuntimeChecks.run(world,actor));
            check(problems,"analog ramp and stationary supports",()->RampAnalogRuntimeChecks.run(world,actor));
            check(problems,"joined tank storage",()->UtilityStorageRuntimeChecks.run(world));
            check(problems,"surface appearance",()->com.vandorlabs.surface.SurfaceRuntimeChecks.run(world,actor));
            check(problems,"moving block exact snapshots",()->com.vandorlabs.vehicle.MovingSupportRuntimeChecks.run(world));
            check(problems,"previous-release vehicle snapshots",()->com.vandorlabs.vehicle.VehicleUpgradeChecks.run(world));
            check(problems,"attachment scan",()->com.vandorlabs.vehicle.AttachmentScanRuntimeChecks.run(world));
            check(problems,"Taxi support radius and wheelbase",()->com.vandorlabs.vehicle.VehicleSteeringChecks.run(world));
            check(problems,"stacked complete vehicles",()->com.vandorlabs.vehicle.VehicleStackChecks.run(world,actor));
            check(problems,"decorative drive activation",()->com.vandorlabs.drives.DriveRuntimeChecks.run(world,actor));
            check(problems,"copy player-relative placement",()->com.vandorlabs.copier.CopyPlacementChecks.run(world,actor));
            check(problems,"copy channel schemas",CopyChannelChecks::run);
            check(problems,"copy plan and materials",()->com.vandorlabs.copier.CopyPlanRuntimeChecks.run(world,actor));
            check(problems,"copy transactions and recovery",()->com.vandorlabs.copier.CopyRuntimeChecks.run(world,actor));
            check(problems,"pressure plate",()->com.vandorlabs.plate.PlateRuntimeChecks.run(world,actor,new BlockPos(560,104,170)));
            check(problems,"Track player placement and style",()->com.vandorlabs.gear.track.TrackRuntimeChecks.run(world,actor));
            check(problems,"thruster joined shape",()->com.vandorlabs.blocks.ThrusterJoinChecks.run(world,actor));
            check(problems,"programmer",()->com.vandorlabs.programmer.ProgrammerRuntimeChecks.run(world,new BlockPos(500,104,120)));
            check(problems,"carried chest access",()->com.vandorlabs.vehicle.VehicleChestRuntimeChecks.run(world,actor));
            check(problems,"vehicle coupler static",()->com.vandorlabs.coupler.CouplerStaticChecks.run(world,new BlockPos(1440,110,300)));
            check(problems,"dynamic vehicle coupling",()->com.vandorlabs.vehicle.VehicleCouplingRuntimeChecks.run(world,actor));
            check(problems,"vehicle coupling recovery",()->com.vandorlabs.vehicle.VehicleCouplingTransferChecks.run(world,actor));
            return problems;
        }).get();
        check(failures,"decorative drive rendering and dialog",()->DriveClientChecks.run(mc,output));
        check(failures,"programmer rendering and dialog",()->com.vandorlabs.programmer.client.ProgrammerClientChecks.run(mc,output));
        check(failures,"pressure plate rendering and dialog",()->PressurePlateClientChecks.run(mc,output));
        check(failures,"copy controller rendering and dialog",()->com.vandorlabs.copier.client.CopyClientChecks.run(mc,output));
        check(failures,"surface rendering and dialog",()->SurfaceClientChecks.run(mc,output));
        check(failures,"legacy vanilla Fit appearance",()->JoinedFitAppearanceChecks.run(mc));
        check(failures,"vehicle coupler models and dialog",()->CouplerClientChecks.run(mc,output));
        check(failures,"Track appearance bounds and errors",()->TrackClientChecks.run(mc,output));
        check(failures,"Track tread animation",()->com.vandorlabs.gear.client.TrackTreadChecks.run(mc,output));
        check(failures,"thruster joined hex rendering",()->ThrusterJoinClientChecks.run(mc,output));
        check(failures,"joined tank rendering",()->HexTankClientChecks.run(mc,output));
        check(failures,"battery static shell cache",()->BatteryCacheClientChecks.run(mc));
        check(failures,"coupler models",()->Utility26RuntimeChecks.models(mc));
        check(failures,"arm and track rendering",()->com.vandorlabs.gear.client.Gear26ClientChecks.run(mc,output));
        if(!failures.isEmpty()){IllegalStateException failure=new IllegalStateException("Utility 2.6 failed fixtures="+failures.size());for(Throwable problem:failures)failure.addSuppressed(problem);throw failure;}
        System.out.println("[vandorlabs][reprolab] utility26-focused PASS");return true;
    }
}
