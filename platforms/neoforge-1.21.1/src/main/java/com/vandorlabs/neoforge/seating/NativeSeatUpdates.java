package com.vandorlabs.neoforge.seating;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
/** Deferred loaded-identity work only. Captures also refresh their selected profiles synchronously. */
@EventBusSubscriber(modid="vandorlabs")
public final class NativeSeatUpdates {
    private static final Map<ServerLevel,LinkedHashSet<NativeChairEntity>> PENDING=new IdentityHashMap<>();
    private static final Map<ServerLevel,Set<NativeChairEntity>> RETURNING=new IdentityHashMap<>();
    private static final Map<ServerLevel,Set<NativeChairEntity>> ARMREST_PULSES=new IdentityHashMap<>();
    private static final Map<ServerLevel,LinkedHashSet<NativeChairEntity>> WAITING_REAR_ROOT=new IdentityHashMap<>();

    static void awaitRearRoot(NativeChairEntity tile){
        if(tile.getLevel() instanceof ServerLevel world)
            WAITING_REAR_ROOT.computeIfAbsent(world,unused->new LinkedHashSet<>()).add(tile);
    }
    static void trackSlide(NativeChairEntity tile){
        if(tile.getLevel() instanceof ServerLevel world){
            if(tile.seatReturning())RETURNING.computeIfAbsent(world,unused->Collections.newSetFromMap(new IdentityHashMap<>())).add(tile);
            else {
                var returning=RETURNING.get(world);
                if(returning!=null)returning.remove(tile);
                if(!tile.seatNeedsRear())NativeCockpitRear.reconcile(tile,world);
            }
        }
    }
    static void trackArmrests(NativeChairEntity tile){
        if(!(tile.getLevel() instanceof ServerLevel world))return;
        if(tile.hasArmrestPulse())ARMREST_PULSES.computeIfAbsent(world,unused->Collections.newSetFromMap(new IdentityHashMap<>())).add(tile);
        else{
            var active=ARMREST_PULSES.get(world);
            if(active!=null&&active.remove(tile)&&active.isEmpty())ARMREST_PULSES.remove(world);
        }
    }
    public static void queue(NativeChairEntity tile){if(tile.getLevel() instanceof ServerLevel world&&(!NativeSeatBlock.proxy(tile.getBlockState())||tile.getBlockState().getBlock() instanceof NativeAdvancedChairBlock)){if(!world.getServer().isSameThread())throw new IllegalStateException("Seat update thread");PENDING.computeIfAbsent(world,unused->new LinkedHashSet<>()).add(tile);}}
    @SubscribeEvent public static void tick(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel world))return;
        var pulses=ARMREST_PULSES.get(world);
        if(pulses!=null){
            pulses.removeIf(owner->!installed(world,owner)||owner.inert()||!owner.tickArmrestPulses(world.getGameTime()));
            if(pulses.isEmpty())ARMREST_PULSES.remove(world);
        }
        var waiting=WAITING_REAR_ROOT.get(world);
        if(waiting!=null&&world.getGameTime()%20==0){
            for(int budget=Math.min(32,waiting.size());budget>0;budget--){
                var proxy=waiting.iterator().next();waiting.remove(proxy);
                if(installed(world,proxy))queue(proxy);
            }
            if(waiting.isEmpty())WAITING_REAR_ROOT.remove(world);
        }
        var queue=PENDING.get(world);
        if(queue!=null){
            for(int budget=0;budget<32&&!queue.isEmpty();budget++){
                var owner=queue.iterator().next();queue.remove(owner);
                if(!installed(world,owner)||owner.heldForTransfer())continue;
                if(owner.getBlockState().getBlock() instanceof NativeAdvancedChairBlock assembly)assembly.repair(world,owner);
                else owner.repairUpper();
                if(owner.kind()==NativeSeatKind.COCKPIT&&!owner.inert()&&!NativeSeatBlock.proxy(owner.getBlockState())&&owner.seatReturning())trackSlide(owner);
                owner.refreshAppearance();
                owner.registerTouch();
            }
            if(queue.isEmpty())PENDING.remove(world);
        }
        var returning=RETURNING.get(world);
        if(returning==null)return;
        returning.removeIf(owner->{
            if(!installed(world,owner)||owner.inert())return true;
            if(owner.seatReturning())return false;
            NativeCockpitRear.reconcile(owner,world);
            return true;
        });
        if(returning.isEmpty())RETURNING.remove(world);
    }
    private static boolean installed(ServerLevel world,NativeChairEntity owner){
        return !owner.isRemoved()&&NativeSeatBlock.loaded(world,owner.getBlockPos())&&world.getBlockEntity(owner.getBlockPos())==owner;
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event){
        if(event.getLevel() instanceof ServerLevel world){PENDING.remove(world);RETURNING.remove(world);WAITING_REAR_ROOT.remove(world);ARMREST_PULSES.remove(world);}
    }
    private NativeSeatUpdates(){}
}
