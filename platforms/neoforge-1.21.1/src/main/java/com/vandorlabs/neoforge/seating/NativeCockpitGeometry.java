package com.vandorlabs.neoforge.seating;

import com.google.gson.JsonArray;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.vandorlabs.animation.CockpitTimeline;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Parked cushion and collision from the release Cockpit assembly resource. */
final class NativeCockpitGeometry {
    static final int CELLS=8, WITH_REAR=12;
    private record Source(Vec3 cushion, List<AABB> housing, List<AABB> bank, List<AABB> seat, AABB lift, AABB slide) {}
    record Button(BlockHitResult hit, boolean slide) {}
    private record Pose(int part, Direction facing, int lift, int slide) {}
    private static final int STEPS=32;
    private static final Source SOURCE=load();
    private static final LoadingCache<Pose,VoxelShape> SHAPES=CacheBuilder.newBuilder().maximumSize(2048)
            .build(CacheLoader.from(NativeCockpitGeometry::shape));

    static Vec3 cushion(Direction facing){return cushion(facing,0);}
    static Vec3 cushion(Direction facing, double slide) {
        return NativeAdvancedChairGeometry.turn(SOURCE.cushion().add(0,0,slide*CockpitTimeline.SEAT_TRAVEL),facing);
    }
    static BlockPos offset(int part,Direction facing) {
        Vec3 center=part<CELLS?new Vec3(.5+(part>>2),part&1,.5-((part>>1)&1))
                :new Vec3(.5+((part-CELLS)>>1),part&1,1.5);
        return BlockPos.containing(NativeAdvancedChairGeometry.turn(center,facing));
    }
    static VoxelShape shape(int part,Direction facing){return shape(part,facing,0,0);}
    static VoxelShape shape(int part,Direction facing,double progress){return shape(part,facing,progress,0);}
    static VoxelShape shape(int part,Direction facing,double lift,double slide){
        return SHAPES.getUnchecked(new Pose(part,facing,(int)Math.round(STEPS*lift),(int)Math.round(STEPS*slide)));
    }

    static BlockHitResult button(BlockPos root,Direction facing,BlockPos clicked,Vec3 start,Vec3 end){
        return button(SOURCE.lift(),root,facing,clicked,start,end,0);
    }

    static Button button(BlockPos root,Direction facing,BlockPos clicked,Vec3 start,Vec3 end,double slide){
        BlockHitResult lift=button(SOURCE.lift(),root,facing,clicked,start,end,slide);
        BlockHitResult seat=button(SOURCE.slide(),root,facing,clicked,start,end,slide);
        if(seat!=null&&(lift==null||start.distanceToSqr(seat.getLocation())<start.distanceToSqr(lift.getLocation())))return new Button(seat,true);
        return lift==null?null:new Button(lift,false);
    }

    private static BlockHitResult button(AABB local,BlockPos root,Direction facing,BlockPos clicked,Vec3 start,Vec3 end,double slide){
        var button=turn(local.move(0,0,slide*CockpitTimeline.SEAT_TRAVEL),facing).move(root).inflate(.008);
        var hit=button.clip(start,end);
        if(hit.isEmpty()||!BlockPos.containing(hit.get()).equals(clicked))return null;
        return new BlockHitResult(hit.get(),Direction.UP,clicked,false);
    }

    static boolean clearSeat(ServerLevel level,BlockPos root,Direction facing,double current,boolean withdrawing){
        for(var part:SOURCE.seat()){
            var from=turn(part.move(0,0,current*CockpitTimeline.SEAT_TRAVEL),facing).move(root);
            var to=turn(part.move(0,0,withdrawing?CockpitTimeline.SEAT_TRAVEL:0),facing).move(root);
            if(!level.getEntitiesOfClass(LivingEntity.class,from.minmax(to).deflate(1e-6),entity->entity.isAlive()
                    &&(!(entity instanceof Player player)||!player.isSpectator())
                    &&(!(entity.getVehicle() instanceof NativeChairMount mount)||!root.equals(mount.chairPos()))).isEmpty())return false;
        }
        return true;
    }

    static boolean clearLift(ServerLevel level,BlockPos root,Direction facing,double current,boolean retracting){
        double from=-NativeCockpitLift.TRAVEL*current,end=retracting?-NativeCockpitLift.TRAVEL:0;
        for(var box:SOURCE.bank()){
            var a=turn(box.move(0,from,0),facing).move(root);
            var b=turn(box.move(0,end,0),facing).move(root);
            var swept=a.minmax(b);
            // The lower end stows inside the existing housing and never claims the supporting block.
            if(swept.minY<root.getY())swept=new AABB(swept.minX,root.getY(),swept.minZ,swept.maxX,swept.maxY,swept.maxZ);
            if(!level.getEntitiesOfClass(LivingEntity.class,swept,entity->entity.isAlive()
                &&(!(entity instanceof Player player)||!player.isSpectator())).isEmpty())return false;
        }
        return true;
    }

    private static VoxelShape shape(Pose pose){
        var cell=offset(pose.part(),pose.facing());
        var bounds=new AABB(cell);
        VoxelShape shape=Shapes.empty();
        if(pose.part()<CELLS){
            for(var box:SOURCE.housing())shape=include(shape,turn(box,pose.facing()),bounds,cell);
            for(var box:SOURCE.bank()){
                var moved=box.move(0,-NativeCockpitLift.TRAVEL*pose.lift()/STEPS,0);
                shape=include(shape,turn(moved,pose.facing()),bounds,cell);
            }
        }
        for(var box:SOURCE.seat()){
            var moved=box.move(0,0,CockpitTimeline.SEAT_TRAVEL*pose.slide()/STEPS);
            shape=include(shape,turn(moved,pose.facing()),bounds,cell);
        }
        return shape.optimize();
    }

    private static VoxelShape include(VoxelShape existing,AABB box,AABB bounds,BlockPos cell){
        return box.intersects(bounds)?Shapes.or(existing,Shapes.create(box.intersect(bounds)
            .move(-cell.getX(),-cell.getY(),-cell.getZ()))):existing;
    }

    private static AABB turn(AABB box,Direction facing){
        var min=NativeAdvancedChairGeometry.turn(new Vec3(box.minX,box.minY,box.minZ),facing);
        var max=NativeAdvancedChairGeometry.turn(new Vec3(box.maxX,box.maxY,box.maxZ),facing);
        return new AABB(min,max);
    }

    private static Source load(){
        String path="/assets/vandorlabs/cockpits/cockpit/assembly.json";
        try(var stream=NativeCockpitGeometry.class.getResourceAsStream(path)){
            if(stream==null)throw new IllegalStateException("Missing authored Cockpit geometry");
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            Set<BlockPos> cells=new HashSet<>();
            for(var entry:json.getAsJsonArray("reserved_cells"))
                cells.add(BlockPos.containing(vector(entry.getAsJsonArray())));
            for(int part=0;part<CELLS;part++)
                if(!cells.remove(offset(part,Direction.NORTH)))throw new IllegalStateException("Changed Cockpit footprint");
            if(!cells.isEmpty())throw new IllegalStateException("Unmapped Cockpit reservation");
            var result=new ArrayList<AABB>();
            var bank=new ArrayList<AABB>();
            var seat=new ArrayList<AABB>();
            AABB lift=null, slide=null;
            for(var entry:json.getAsJsonArray("collision_boxes")){
                var box=entry.getAsJsonObject();
                var bounds=new AABB(vector(box.getAsJsonArray("min")),vector(box.getAsJsonArray("max")));
                String part=box.get("part").getAsString();
                if(part.equals("screen_bank"))bank.add(bounds);
                else if(part.equals("seat_assembly")||part.equals("seat_slide_button")||part.equals("screen_lift_button")){
                    seat.add(bounds);
                    if(part.equals("screen_lift_button"))lift=bounds;
                    if(part.equals("seat_slide_button"))slide=bounds;
                }else result.add(bounds);
            }
            if(bank.isEmpty()||lift==null||slide==null||seat.isEmpty())throw new IllegalStateException("Missing moving Cockpit geometry");
            Set<BlockPos> rear=new HashSet<>();
            for(var box:seat){
                AABB sweep=box.minmax(box.move(0,0,CockpitTimeline.SEAT_TRAVEL)).deflate(1e-6);
                for(var pos:BlockPos.betweenClosed(BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ),
                        BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ)))if(pos.getZ()>=1)rear.add(pos.immutable());
            }
            for(int part=CELLS;part<WITH_REAR;part++)
                if(!rear.remove(offset(part,Direction.NORTH)))throw new IllegalStateException("Changed Cockpit rear clearance");
            if(!rear.isEmpty())throw new IllegalStateException("Unmapped Cockpit seat sweep");
            return new Source(vector(json.getAsJsonArray("seat_position_blocks")),List.copyOf(result),
                    List.copyOf(bank),List.copyOf(seat),lift,slide);
        }catch(java.io.IOException failure){
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static Vec3 vector(JsonArray value){
        return new Vec3(value.get(0).getAsDouble(),value.get(1).getAsDouble(),value.get(2).getAsDouble());
    }

    private NativeCockpitGeometry(){}
}
