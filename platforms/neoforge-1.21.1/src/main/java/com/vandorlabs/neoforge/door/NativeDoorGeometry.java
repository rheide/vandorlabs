package com.vandorlabs.neoforge.door;

import com.vandorlabs.neoforge.NativeVoxelShapes;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.IrisShutter;
import com.vandorlabs.render.LegacyBoxTrace;
import com.vandorlabs.render.SpaceDoorBounds;
import com.vandorlabs.render.SpaceDoorControlPanel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Released ordinary-door geometry only. World/half/pair resolution and moving-leaf targeting stay outside it. */
public final class NativeDoorGeometry {
    private static final SpaceDoorBounds.Factory<AABB> BOXES=AABB::new;
    private static final int KEYS=4096,MASK=KEYS-1,BUDGET=4*1024*1024,FIXED_BYTES=KEYS*12+128;
    private static final AtomicReferenceArray<Entry> CACHE=new AtomicReferenceArray<>(KEYS);
    private static final int[] FIFO=new int[KEYS];private static int head,size,retained;
    private record Entry(AABB bounds,VoxelShape shape,int cost){}
    private record ShutterKey(Direction face,double offset,boolean full,boolean frame,int blades,int step,int width,int column,int row,AABB leaf){}
    private record Shutter(List<AABB> boxes,VoxelShape shape,int cost){}
    private static final LinkedHashMap<ShutterKey,Shutter> SHUTTERS=new LinkedHashMap<>();
    private static int shutterBytes;
    private NativeDoorGeometry(){}
    private static int face(Direction face){int value=face.get3DDataValue()-2;if(value<0||value>3)throw new IllegalArgumentException("Ordinary door facing must be horizontal");return value;}
    private static void depth(int value){if(value<0||value>2)throw new IllegalArgumentException("Ordinary door depth");}
    private static int leafKey(boolean sliding,boolean framed,boolean hinges,int depth,Direction face,boolean open,boolean left,boolean paired,boolean orphan){
        depth(depth);if(sliding){open=false;left=false;framed=false;paired=false;hinges=false;}else{if(!open){left=false;paired=false;if(depth!=2||!hinges)framed=false;}else if(!framed)paired=false;if(depth!=2)hinges=false;}
        return face(face)|(sliding?4:0)|(open?8:0)|(left?16:0)|(framed?32:0)|(paired?64:0)|(hinges?128:0)|(depth<<8)|(orphan?1024:0);
    }
    private static Entry entry(int key){
        Entry found=CACHE.get(key);if(found!=null)return found;
        synchronized(CACHE){found=CACHE.get(key);if(found!=null)return found;Entry built=create(key);if(built.cost+FIXED_BYTES>BUDGET)throw new IllegalStateException("Door geometry exceeds retained budget");
            while(size>0&&retained+built.cost+FIXED_BYTES>BUDGET){int victim=FIFO[head];head=(head+1)&MASK;size--;Entry removed=CACHE.getAndSet(victim,null);if(removed!=null)retained-=removed.cost;}
            if(size==KEYS)throw new IllegalStateException("Door geometry queue overflow");FIFO[(head+size)&MASK]=key;size++;retained+=built.cost;CACHE.set(key,built);return built;
        }
    }
    private static Entry create(int key){
        if((key&2048)!=0)return panelEntry(key&2047);
        int face=(key&3)+2,d=(key>>>8)&3;boolean sliding=(key&4)!=0,open=(key&8)!=0,left=(key&16)!=0,framed=(key&32)!=0,paired=(key&64)!=0,hinges=(key&128)!=0,orphan=(key&1024)!=0;
        AABB local=!sliding&&open?SpaceDoorBounds.rotatingOpen(BOXES,face,left,framed,paired):SpaceDoorBounds.closed(BOXES,face,sliding);
        double offset=orphan?0:SpaceDoorData.positionOffset(sliding,framed,hinges,d);AABB bounds=SpaceDoorBounds.positioned(BOXES,local.minX,local.minY,local.minZ,local.maxX,local.maxY,local.maxZ,face,offset,!sliding&&open);
        VoxelShape shape=NativeVoxelShapes.union(List.of(bounds),BUDGET-FIXED_BYTES);return new Entry(bounds,shape,NativeVoxelShapes.retainedCost(shape,1)+128);
    }
    public static AABB outline(NativeDoorSettings settings,Direction face,boolean open,boolean hingeLeft,boolean paired){var d=settings.door();return entry(leafKey(d.sliding,d.framed,d.hinges,settings.depth(),face,open,hingeLeft,paired,false)).bounds;}
    public static VoxelShape shape(NativeDoorSettings settings,Direction face,boolean open,boolean hingeLeft,boolean paired,boolean collision){
        return shape(settings,face,open,hingeLeft,paired,false,open?IrisShutter.STEPS:0,collision);
    }
    public static VoxelShape shape(NativeDoorSettings settings,Direction face,boolean open,boolean hingeLeft,boolean paired,boolean upper,int step,boolean collision){
        if(settings.iris())return shutter(settings,face,hingeLeft,paired,upper,step,null).shape();
        var d=settings.door();
        boolean clear=collision&&d.sliding&&open;
        if(settings.diagonalFrame())return shutter(settings,face,hingeLeft,paired,upper,0,clear?null:outline(settings,face,open,hingeLeft,paired)).shape();
        if(clear)return Shapes.empty();
        return entry(leafKey(d.sliding,d.framed,d.hinges,settings.depth(),face,open,hingeLeft,paired,false)).shape;
    }
    private static Shutter shutter(NativeDoorSettings settings,Direction face,boolean hingeLeft,boolean paired,boolean upper,int step,AABB leaf){
        int width=paired?2:1,column=paired&&hingeLeft?1:0,row=upper?1:0;
        var d=settings.door();boolean frame=settings.diagonalFrame();
        double offset=SpaceDoorData.positionOffset(d.sliding,d.framed,d.hinges,settings.depth())+(frame&&!d.sliding?5.24/16:0);
        var key=new ShutterKey(face,offset,settings.fullIris(),frame,frame?0:settings.irisBlades(),step,width,column,row,leaf);
        synchronized(SHUTTERS){
            var found=SHUTTERS.get(key);
            if(found!=null)return found;
            var strips=IrisShutter.collision(key.full(),key.frame(),key.blades(),key.step(),width,2,column,row,1,1,offset,face.get2DDataValue());
            List<AABB> boxes=new ArrayList<>(strips.size()+1);
            for(var strip:strips)boxes.add(new AABB(strip.x0,strip.y0,strip.z0,strip.x1,strip.y1,strip.z1));
            if(leaf!=null)boxes.add(leaf);
            var shape=NativeVoxelShapes.union(boxes,BUDGET);
            int cost=256+boxes.size()*80+NativeVoxelShapes.retainedCost(shape,boxes.size());
            while(shutterBytes+cost>BUDGET&&!SHUTTERS.isEmpty()){
                var entries=SHUTTERS.values().iterator();
                shutterBytes-=entries.next().cost();
                entries.remove();
            }
            var built=new Shutter(List.copyOf(boxes),shape,cost);
            SHUTTERS.put(key,built);
            shutterBytes+=cost;
            return built;
        }
    }
    /** Missing-host fallback is the block prototype, not a newly configured near-edge door. */
    public static AABB orphanOutline(boolean slidingModel,Direction face,boolean open,boolean hingeLeft,boolean paired){return entry(leafKey(slidingModel,true,false,0,face,open,hingeLeft,paired,true)).bounds;}
    public static VoxelShape orphanShape(boolean slidingModel,Direction face,boolean open,boolean hingeLeft,boolean paired,boolean collision){if(collision&&slidingModel&&open)return Shapes.empty();return entry(leafKey(slidingModel,true,false,0,face,open,hingeLeft,paired,true)).shape;}
    private static Entry panelEntry(int key){
        int face=(key&3)+2,d=(key>>>5)&3;boolean sliding=(key&4)!=0,framed=(key&8)!=0,hinges=(key&16)!=0,right=(key&128)!=0,security=(key&256)!=0,upper=(key&512)!=0,mirror=(key&1024)!=0;
        double offset=SpaceDoorData.positionOffset(sliding,framed,hinges,d);AABB box=SpaceDoorControlPanel.bounds(BOXES,face,right?SpaceDoorControlPanel.Side.RIGHT:SpaceDoorControlPanel.Side.LEFT,offset,sliding,d==2);
        if(security)box=box.inflate(0,.7/16,0);if(mirror)box=SpaceDoorControlPanel.mirror(BOXES,box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ,face);box=box.move(0,upper?-1:0,0);return new Entry(box,null,160);
    }
    public static AABB panel(NativeDoorSettings settings,Direction face,SpaceDoorControlPanel.Side side,boolean upper,boolean mirrored){
        if(side==SpaceDoorControlPanel.Side.NONE)return null;var d=settings.door();int dep=settings.depth();depth(dep);boolean framed=d.framed,hinges=d.hinges;
        if(d.sliding||dep!=2){framed=false;hinges=false;}else if(!hinges)framed=false;
        int key=2048|face(face)|(d.sliding?4:0)|(framed?8:0)|(hinges?16:0)|(dep<<5)|(side==SpaceDoorControlPanel.Side.RIGHT?128:0)|(settings.securityMode()>0?256:0)|(upper?512:0)|(mirrored?1024:0);return entry(key).bounds;
    }
    public static boolean panelContains(NativeDoorSettings settings,double normalZ,double lowerY,double scale){var d=settings.door();return SpaceDoorControlPanel.containsConfigured(d.sliding,settings.depth()==2,settings.panelMode(),settings.securityMode(),SpaceDoorData.positionOffset(d.sliding,d.framed,d.hinges,settings.depth()),normalZ,lowerY,scale);}
    private static com.vandorlabs.render.LegacyBoxTrace.Hit clip(AABB b,double sx,double sy,double sz,double ex,double ey,double ez){return com.vandorlabs.render.LegacyBoxTrace.clip(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ,sx,sy,sz,ex,ey,ez);}
    /** Local coordinates relative to the queried half. Pad-facing hits intentionally override nearer leaves. */
    public static com.vandorlabs.render.LegacyBoxTrace.Hit trace(NativeDoorSettings settings,boolean slidingPrototype,Direction face,boolean open,boolean hingeLeft,boolean paired,SpaceDoorControlPanel.Side side,boolean upper,boolean missingLower,net.minecraft.world.phys.Vec3 start,net.minecraft.world.phys.Vec3 end){
        return trace(settings,slidingPrototype,face,open,hingeLeft,paired,side,upper,missingLower,start.x,start.y,start.z,end.x,end.y,end.z);
    }
    /** Scalar adapter avoids creating local-coordinate vectors for every indexed owner. */
    public static com.vandorlabs.render.LegacyBoxTrace.Hit trace(NativeDoorSettings settings,boolean slidingPrototype,Direction face,boolean open,boolean hingeLeft,boolean paired,SpaceDoorControlPanel.Side side,boolean upper,boolean missingLower,double sx,double sy,double sz,double ex,double ey,double ez){
        return trace(settings,slidingPrototype,face,open,hingeLeft,paired,side,upper,missingLower,open?IrisShutter.STEPS:0,sx,sy,sz,ex,ey,ez);
    }
    public static LegacyBoxTrace.Hit trace(NativeDoorSettings settings,boolean slidingPrototype,Direction face,boolean open,boolean hingeLeft,boolean paired,SpaceDoorControlPanel.Side side,boolean upper,boolean missingLower,int irisStep,double sx,double sy,double sz,double ex,double ey,double ez){
        LegacyBoxTrace.Hit hit;
        if(settings!=null&&!missingLower&&(settings.iris()||settings.diagonalFrame())){
            hit=settings.iris()?NativeIrisGeometry.overhang(settings.fullIris(),settings.irisBlades(),SpaceDoorData.positionOffset(true,false,false,settings.depth()),
                    face,false,irisStep,paired?2:1,2,paired&&hingeLeft?1:0,upper?1:0,sx,sy,sz,ex,ey,ez):null;
            var leaf=settings.iris()?null:outline(settings,face,open,hingeLeft,paired);
            for(var box:shutter(settings,face,hingeLeft,paired,upper,settings.iris()?irisStep:0,leaf).boxes()){
                var candidate=clip(box,sx,sy,sz,ex,ey,ez);
                if(candidate!=null&&(hit==null||candidate.distance(sx,sy,sz)<hit.distance(sx,sy,sz)))hit=candidate;
            }
        }else hit=clip(settings==null||missingLower?orphanOutline(slidingPrototype,face,open,hingeLeft,paired):outline(settings,face,open,hingeLeft,paired),sx,sy,sz,ex,ey,ez);
        if(missingLower||settings==null||side==SpaceDoorControlPanel.Side.NONE)return hit;
        int priority=(side==SpaceDoorControlPanel.Side.RIGHT?face.getClockWise():face.getCounterClockWise()).get3DDataValue();
        for(int index=0;index<(settings.panelMode()==2?2:1);index++){
            var candidate=clip(panel(settings,face,side,upper,index!=0),sx,sy,sz,ex,ey,ez);if(candidate==null)continue;
            if(candidate.face==priority||hit==null||candidate.distance(sx,sy,sz)<hit.distance(sx,sy,sz))hit=candidate;
        }return hit;
    }
    static long retainedBytes(){synchronized(CACHE){return FIXED_BYTES+(long)retained;}}
    static int entries(){synchronized(CACHE){return size;}}
    static void clear(){synchronized(CACHE){for(int i=0;i<KEYS;i++)CACHE.set(i,null);head=size=retained=0;}}
}
