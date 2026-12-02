package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.builders.NativeBuilderEntity;
import com.vandorlabs.neoforge.rack.NativeRackBlock;
import com.vandorlabs.neoforge.rack.NativeRackEntity;
import com.vandorlabs.screen.VehicleReservesPanel.Reading;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Client-side parked hull traversal uses loaded cells and the same contacts as assembly. */
public final class NativeVehicleReserves {
    private final ArrayDeque<BlockPos> pending=new ArrayDeque<>();
    private final Set<BlockPos> seen=new HashSet<>();
    private final List<BlockPos> sources=new ArrayList<>();
    private long visitedAt=Long.MIN_VALUE,finished;
    private boolean partial;
    private BlockPos controller;
    public BlockPos controller(){return controller;}
    private Reading value=new Reading();
    public NativeVehicleReserves(){value.complete=false;}

    public Reading parked(Level world,BlockPos screen){
        long now=world.getGameTime();
        if(now==visitedAt)return value;
        if(now<visitedAt||visitedAt==Long.MIN_VALUE||pending.isEmpty()&&now-finished>=40){
            seen.clear();pending.clear();sources.clear();partial=false;controller=null;
            pending.add(screen);seen.add(screen);
        }
        visitedAt=now;
        boolean scanning=!pending.isEmpty();
        if(!scanning&&now%5!=0)return value;
        for(int budget=0;budget<512&&!pending.isEmpty();budget++){
            BlockPos at=pending.removeFirst();
            if(!world.hasChunkAt(at)){partial=true;continue;}
            var state=world.getBlockState(at);
            if(state.isAir())continue;
            if(controller==null&&state.getBlock() instanceof NativeVehicleControllerBlock)controller=at;
            if(state.getBlock() instanceof NativeRackBlock||world.getBlockEntity(at) instanceof NativeBuilderEntity)
                sources.add(at);
            for(var side:Direction.values()){
                if(!NativeVehicleStructure.connectingFace(state,side))continue;
                var next=at.relative(side);
                if(seen.contains(next)||world.isOutsideBuildHeight(next))continue;
                if(!world.hasChunkAt(next)){partial=true;continue;}
                var other=world.getBlockState(next);
                if(other.isAir()||!NativeVehicleStructure.touches(state,other,side))continue;
                if(seen.size()>=NativeVehicleStructure.LIMITS.cells()){partial=true;continue;}
                seen.add(next);pending.add(next);
            }
        }
        if(!pending.isEmpty())return value;
        if(scanning)finished=now;
        var next=new Reading();next.complete=!partial;
        for(var pos:sources){
            if(!world.hasChunkAt(pos)){next.complete=false;continue;}
            var owner=world.getBlockEntity(pos);
            if(owner instanceof NativeRackEntity rack&&!rack.inert())next.rack(rack.batteryEnergy(),rack.batteryCapacity());
            if(owner instanceof NativeBuilderEntity drive&&drive.maxwell()&&drive.formed())next.drive(drive.maxwellFuel(),drive.maxwellCapacity());
        }
        return value=next;
    }

    public static Reading carried(NativeGroundVehicle craft){
        var value=new Reading();
        var flight=craft.flightReadout();
        value.drives=flight.drives();value.fuel=flight.fuel();value.tankCapacity=flight.capacity();
        var view=craft.visual();
        if(view!=null){value.racks=view.rackCount;value.charge=craft.batteryCharge();value.batteryCapacity=view.batteryCapacity;}
        return value;
    }
}
