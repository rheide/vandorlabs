package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.screen.NativeYokeGeometry;
import com.vandorlabs.neoforge.seating.NativeCockpitLift;
import com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit;
import com.vandorlabs.neoforge.seating.NativeCockpitTouch;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Snapshot authorities and client projections use the same action coordinates as the stationary cockpit. */
public final class NativeCockpitInstrumentActionChecks {
    private static final BlockPos ROOT=BlockPos.ZERO;
    private static final Vec3 BODY_ORIGIN=new Vec3(-.5,0,-.5);

    public static void check(BlockState installed,HolderLookup.Provider registries){
        for(var facing:Direction.Plane.HORIZONTAL){
            var state=installed.setValue(NativeSeatBlock.FACING,facing);
            var data=new CompoundTag();
            data.put("NativeSeatSurface_screen_center",artwork(VehicleInstrument.STATUS,2,true));
            var full=NativeCockpitTouch.cockpitFace(facing,NativeCockpitTouch.CENTER,0,0);
            var layout=VehicleStatusLayout.forHeight(128);
            var taxi=ray(full,layout.centerX(VehicleStatusLayout.TAXI),layout.centerY(VehicleStatusLayout.TAXI),128);
            var authority=meters(state,data,registries,false);
            var client=meters(state,data,registries,true);
            requireAction(authority,taxi,VehicleStatusLayout.TAXI);
            requireAction(client,taxi,VehicleStatusLayout.TAXI);
            require(authority.cockpitHit(ROOT,taxi.start,taxi.end,.2)==null,"solid obstruction before the monitor");
            requireAction(authority,ray(full,64,7,128),-1);

            data.put("NativeSeatSurface_screen_center",artwork(VehicleInstrument.STATUS,2,false));
            require(meters(state,data,registries,false).cockpitHit(ROOT,taxi.start,taxi.end,10)==null,"receiver hides configured instrument actions");
            data.put("NativeSeatSurface_screen_center",artwork(VehicleInstrument.STATUS,0,true));
            require(meters(state,data,registries,false).cockpitHit(ROOT,taxi.start,taxi.end,10)==null,"playback Off hides actions");
            data.put("NativeSeatSurface_screen_center",artwork(VehicleInstrument.STATUS,2,true));
            var retracted=new CompoundTag();
            retracted.putBoolean("Target",true);retracted.putDouble("From",1);retracted.putLong("Started",0);
            data.put(NativeCockpitLift.KEY,retracted);
            require(meters(state,data,registries,false).cockpitHit(ROOT,taxi.start,taxi.end,10)==null,"stowed monitor hides actions");
            data.remove(NativeCockpitLift.KEY);

            data.putInt("CockpitSplitMonitors",1);
            int bottom=NativeCockpitTouch.bottomSurface(NativeCockpitTouch.CENTER);
            data.put("NativeSeatSurface_screen_center_bottom",artwork(VehicleInstrument.AUTOPILOT,2,true));
            var topFace=NativeCockpitTouch.cockpitFace(facing,NativeCockpitTouch.CENTER,0,0,1);
            var bottomFace=NativeCockpitTouch.cockpitFace(facing,bottom,0,0,1);
            layout=VehicleStatusLayout.forHeight(64);
            var splitTaxi=ray(topFace,layout.centerX(VehicleStatusLayout.TAXI),layout.centerY(VehicleStatusLayout.TAXI),64);
            var capture=ray(bottomFace,78,22,64);
            requireAction(meters(state,data,registries,false),splitTaxi,VehicleStatusLayout.TAXI);
            requireAction(meters(state,data,registries,true),capture,SpeedAutopilotPanel.CAPTURE);
            requireAction(meters(state,data,registries,false),ray(bottomFace,78,54,64),SpeedAutopilotPanel.HEADING_CAPTURE);
        }
        System.out.println("[vandorlabs][cockpit-frame] parked/carried instrument action parity PASS");
    }

    private static NativeVehicleMeters meters(BlockState state,CompoundTag data,HolderLookup.Provider registries,boolean visual){
        var limits=NativeVehicleStructure.LIMITS;
        var snapshot=new NativeTransferSnapshot(List.of(new NativeRawCell(ROOT,state,data.copy(),limits.tileBytes())),limits);
        if(!visual)return NativeVehicleMeters.server(snapshot,0);
        return NativeVehicleMeters.client(NativeVehicleVisual.read(NativeVehicleVisual.project(snapshot,registries),registries));
    }

    private static CompoundTag artwork(VehicleInstrument instrument,int playback,boolean active){
        var config=new CompoundTag();
        config.putInt("Artwork",NativeCockpitSurfaceEdit.choice(instrument));
        config.putInt("Playback",playback);
        config.putInt("Speed",1);
        config.putInt("Activation",0);
        config.putIntArray("Channels",new int[0]);
        config.putBoolean("Active",active);
        return config;
    }

    private static Ray ray(NativeYokeGeometry.Face face,int x,int y,int height){
        var point=BODY_ORIGIN.add(face.topLeft()).add(face.right().scale(x/128D)).add(face.down().scale(y/(double)height));
        return new Ray(point.add(face.normal()),point.subtract(face.normal().scale(.01)));
    }

    private static void requireAction(NativeVehicleMeters meters,Ray ray,int expected){
        var pick=meters.cockpitHit(ROOT,ray.start,ray.end,10);
        require(pick!=null&&pick.click()==null&&pick.instrumentAction()==expected,"carried authored instrument action "+expected+" actual "+pick);
    }

    private static void require(boolean value,String description){if(!value)throw new AssertionError(description);}
    private record Ray(Vec3 start,Vec3 end){}
    private NativeCockpitInstrumentActionChecks(){}
}
