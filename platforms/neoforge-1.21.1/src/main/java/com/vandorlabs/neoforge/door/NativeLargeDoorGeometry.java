package com.vandorlabs.neoforge.door;

import com.vandorlabs.neoforge.NativeVoxelShapes;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Exact released Large collision boxes. Raw cache is world-free; world snapshots retain source rounding. */
public final class NativeLargeDoorGeometry {
    private static final int BUDGET=4*1024*1024,SNAPSHOT_BUDGET=4*1024*1024;
    private record Raw(List<LargeDoorGeometry.Box> boxes,int cost){}
    private static final LinkedHashMap<Integer,Raw> CACHE=new LinkedHashMap<>();private static int retained;
    private NativeLargeDoorGeometry(){}
    public record Key(boolean sliding,boolean framed,boolean hinges,int direction,int depth,boolean panel,int panelMode,boolean security,Direction face,boolean open,boolean horizontal,int irisBlades,int irisStep,boolean diagonalFrame){
        public boolean iris(){return irisBlades!=0;}
        boolean shaped(){return iris()||diagonalFrame;}
        double depthOffset(){return SpaceDoorData.positionOffset(sliding,framed,hinges,depth);}
    }
    public static Key key(NativeDoorSettings s,Direction face,boolean open){return key(s,face,open,false);}
    public static Key key(NativeDoorSettings s,Direction face,boolean open,boolean horizontal){return key(s,face,open,horizontal,open?IrisShutter.STEPS:0);}
    public static Key key(NativeDoorSettings s,Direction face,boolean open,boolean horizontal,int irisStep){if(face.getAxis()==Direction.Axis.Y||s.depth()<0||s.depth()>2)throw new IllegalArgumentException("Large Door pose");var d=s.door();return new Key(d.sliding,d.framed,d.hinges,d.sliding?d.direction:0,s.depth(),d.panel,s.panelMode(),s.securityMode()>0,face,open,horizontal,s.iris()?s.irisBlades():0,s.iris()?irisStep:0,s.diagonalFrame());}
    private static Raw raw(Key k){boolean open=k.iris()||k.open();int key=k.face().get2DDataValue()|(k.sliding()?4:0)|(k.framed()?8:0)|(k.hinges()?16:0)|(k.direction()<<5)|(k.depth()<<8)|(k.panel()?1<<10:0)|(open?1<<11:0);
        synchronized(CACHE){var found=CACHE.get(key);if(found!=null)return found;var boxes=List.copyOf(LargeDoorGeometry.boxes(k.framed(),k.sliding(),k.direction(),open,k.depthOffset(),k.face().get2DDataValue(),k.panel(),k.depth()==2));int cost=512+boxes.size()*80;if(cost+128>BUDGET)throw new IllegalStateException("Large Door raw geometry exceeds byte budget");while(retained+cost+128>BUDGET){var it=CACHE.entrySet().iterator();var victim=it.next();retained-=victim.getValue().cost();it.remove();}var built=new Raw(boxes,cost);CACHE.put(key,built);retained+=cost;return built;}
    }
    public static final class Snapshot {
        private final Key key;private final BlockPos root;private final List<AABB> boxes;private final AABB bounds;private final AtomicReferenceArray<Part> parts;private final int columns,rows;private int cost;private volatile List<VoxelShape> worldShapes;
        private Snapshot(Key key,BlockPos root,List<AABB> boxes,int columns,int rows){this.columns=columns;this.rows=rows;parts=new AtomicReferenceArray<>(9*columns*rows);this.key=key;this.root=root.immutable();this.boxes=List.copyOf(boxes);AABB broad=null;for(var b:boxes)broad=broad==null?b:broad.minmax(b);bounds=broad==null?new AABB(root):broad;cost=512+boxes.size()*80;}
        public int columns(){return columns;}public int rows(){return rows;}
        public Key key(){return key;}public BlockPos root(){return root;}public List<AABB> boxes(){return boxes;}public AABB bounds(){return bounds;}
        public Part part(int column,int row){if(column<0||column>=columns*3||row<0||row>=rows*3)throw new IllegalArgumentException("Large Door part");int index=column*rows*3+row;var found=parts.get(index);if(found!=null)return found;synchronized(this){found=parts.get(index);if(found!=null)return found;var built=buildPart(this,column,row);if((long)cost+built.cost()>SNAPSHOT_BUDGET)throw new IllegalStateException("Large Door snapshot exceeds checked retained budget");cost+=built.cost();parts.set(index,built);return built;}}
        /** Absolute per-box shapes retain source ordering without a Cartesian union grid. */
        public List<VoxelShape> worldShapes(){var found=worldShapes;if(found!=null)return found;synchronized(this){found=worldShapes;if(found!=null)return found;var shapes=new ArrayList<VoxelShape>(boxes.size());int added=64+boxes.size()*8;for(var box:boxes){var shape=net.minecraft.world.phys.shapes.Shapes.create(box);shapes.add(shape);added+=NativeVoxelShapes.retainedCost(shape,1);}if((long)cost+added>SNAPSHOT_BUDGET)throw new IllegalStateException("Large Door world shapes exceed checked retained budget");cost+=added;return worldShapes=List.copyOf(shapes);}}
        public synchronized int retainedBytes(){return cost;}
    }
    public record Part(BlockPos pos,List<AABB> collision,AABB outline,VoxelShape collisionShape,VoxelShape outlineShape,int cost){public Part{collision=List.copyOf(collision);}}
    public static Snapshot build(NativeDoorSettings settings,Direction face,boolean open,BlockPos root){return build(settings,face,open,root,false);}
    public static Snapshot build(NativeDoorSettings settings,Direction face,boolean open,BlockPos root,boolean horizontal){
        return build(settings,face,open,root,horizontal,1,1);
    }
    public static Snapshot build(NativeDoorSettings settings,Direction face,boolean open,BlockPos root,boolean horizontal,int columns,int rows){
        return build(key(settings,face,open,horizontal),root,columns,rows);
    }
    public static Snapshot build(Key k,BlockPos root,int columns,int rows){
        if(columns<1||columns>2||rows<1||rows>2)throw new IllegalArgumentException("Large Door group size");
        var face=k.face();boolean horizontal=k.horizontal();
        var source=raw(k).boxes();List<AABB> boxes=new ArrayList<>(source.size()+1);for(var b:source)boxes.add(new AABB(b.x0,b.y0,b.z0,b.x1,b.y1,b.z1).move(root));
        if(k.panel()&&!boxes.isEmpty()){var pad=boxes.removeLast().move(-root.getX(),-root.getY(),-root.getZ());if(k.security()){pad=pad.inflate(0,1.05/16,0);pad=face.getAxis()==Direction.Axis.X?pad.inflate(.75/16,0,0):pad.inflate(0,0,.75/16);}boxes.add(pad.move(root));if(k.panelMode()==2)boxes.add(SpaceDoorControlPanel.mirror(AABB::new,pad.minX,pad.minY,pad.minZ,pad.maxX,pad.maxY,pad.maxZ,face.get3DDataValue()).move(root));}
        if(k.shaped()){
            double offset=k.depthOffset()+(k.diagonalFrame()&&!k.sliding()?5.24/16:0);
            var strips=IrisShutter.collision(k.direction()==SpaceDoorData.IRIS_FULL,k.diagonalFrame(),k.irisBlades(),k.irisStep(),3,3,0,0,columns,rows,offset,face.get2DDataValue());
            for(var b:strips)boxes.add(new AABB(b.x0,b.y0,b.z0,b.x1,b.y1,b.z1).move(root));
        }
        if(horizontal)boxes.replaceAll(box->LargeDoorMount.horizontal(AABB::new,face.get2DDataValue(),
                box.minX-root.getX(),box.minY-root.getY(),box.minZ-root.getZ(),
                box.maxX-root.getX(),box.maxY-root.getY(),box.maxZ-root.getZ()).move(root));
        if(columns!=1||rows!=1)boxes.replaceAll(box->LargeDoorJoin.project(AABB::new,face.get2DDataValue(),horizontal,columns,rows,
                box.minX-root.getX(),box.minY-root.getY(),box.minZ-root.getZ(),box.maxX-root.getX(),box.maxY-root.getY(),box.maxZ-root.getZ()).move(root));
        return new Snapshot(k,root,boxes,columns,rows);
    }
    private static Part buildPart(Snapshot s,int column,int row){
        Direction face=s.key.face(),width=face.getCounterClockWise(),rows=NativeLargeDoorLifecycle.rows(face,s.key.horizontal());
        BlockPos pos=NativeLargeDoorLifecycle.cell(s.root,face,s.key.horizontal(),column,row);
        double[] min={Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        double[] max={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY};
        clipAxis(min,max,pos,width,column,s.columns*3);
        clipAxis(min,max,pos,rows,row,s.rows*3);
        var partition=new AABB(min[0],min[1],min[2],max[0],max[1],max[2]);
        var unit=new AABB(pos);
        List<AABB> collisions=new ArrayList<>(),local=new ArrayList<>();AABB outline=null;
        List<AABB> shapedSelection=s.key.shaped()?new ArrayList<>():null;
        for(var b:s.boxes){
            if(b.intersects(partition)){var clipped=b.intersect(partition);collisions.add(clipped);local.add(clipped.move(-pos.getX(),-pos.getY(),-pos.getZ()));}
            if(b.intersects(unit)){
                var clipped=b.intersect(unit);
                outline=outline==null?clipped:outline.minmax(clipped);
                if(shapedSelection!=null)shapedSelection.add(clipped.move(-pos.getX(),-pos.getY(),-pos.getZ()));
            }
        }
        boolean clearAperture=outline==null&&s.key.horizontal()&&s.key.open();
        outline=outline==null?new AABB(0,0,0,1,1,1):outline.move(-pos.getX(),-pos.getY(),-pos.getZ());
        var collision=NativeVoxelShapes.union(local,SNAPSHOT_BUDGET);
        var selection=shapedSelection!=null?NativeVoxelShapes.union(shapedSelection,SNAPSHOT_BUDGET):clearAperture?Shapes.empty():NativeVoxelShapes.union(List.of(outline),SNAPSHOT_BUDGET);
        int cost=128+collisions.size()*80+NativeVoxelShapes.retainedCost(collision,local.size())+NativeVoxelShapes.retainedCost(selection,shapedSelection!=null?shapedSelection.size():clearAperture?0:1);
        return new Part(pos,collisions,outline,collision,selection,cost);
    }
    private static void clipAxis(double[] min,double[] max,BlockPos cell,Direction axis,int part,int count){
        double low=part==0?Double.NEGATIVE_INFINITY:0;
        double high=part==count-1?Double.POSITIVE_INFINITY:1;
        boolean positive=axis.getAxisDirection()==Direction.AxisDirection.POSITIVE;
        int index=axis.getAxis()==Direction.Axis.X?0:axis.getAxis()==Direction.Axis.Y?1:2;
        int coordinate=axis.getAxis().choose(cell.getX(),cell.getY(),cell.getZ());
        min[index]=coordinate+(positive?low:1-high);
        max[index]=coordinate+(positive?high:1-low);
    }
    /** Source Large rays compare every full box in original order; no ordinary-pad priority rule applies. */
    public static LegacyBoxTrace.Hit trace(Snapshot s,double sx,double sy,double sz,double ex,double ey,double ez){
        LegacyBoxTrace.Hit best=null;
        var key=s.key;
        if(key.iris()){
            var root=s.root;
            var tip=NativeIrisGeometry.overhang(key.direction()==SpaceDoorData.IRIS_FULL,key.irisBlades(),key.depthOffset(),key.face(),key.horizontal(),key.irisStep(),
                    s.columns*3,s.rows*3,-1,-1,sx-root.getX(),sy-root.getY(),sz-root.getZ(),ex-root.getX(),ey-root.getY(),ez-root.getZ());
            if(tip!=null)best=new LegacyBoxTrace.Hit(tip.x+root.getX(),tip.y+root.getY(),tip.z+root.getZ(),tip.face);
        }
        for(var b:s.boxes){var hit=LegacyBoxTrace.clip(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ,sx,sy,sz,ex,ey,ez);if(hit!=null&&(best==null||hit.distance(sx,sy,sz)<best.distance(sx,sy,sz)))best=hit;}
        return best;
    }
    /** Same physical owner selection as released MovedDoorInteractions, including negative-width edge ownership. */
    public static BlockPos owner(Snapshot s,double x,double y,double z){
        Direction face=s.key.face(),width=face.getCounterClockWise();
        double column=(x-s.root.getX())*width.getStepX()+(z-s.root.getZ())*width.getStepZ();
        if(width.getAxisDirection()==Direction.AxisDirection.NEGATIVE)column+=1;
        double row=s.key.horizontal()?LargeDoorMount.row(face.get2DDataValue(),x-s.root.getX(),z-s.root.getZ()):y-s.root.getY();
        return NativeLargeDoorLifecycle.cell(s.root,face,s.key.horizontal(),cellIndex(column,s.columns*3),cellIndex(row,s.rows*3));
    }
    private static int cellIndex(double value,int count){return Math.max(0,Math.min(count-1,(int)Math.floor(value)));}
    public static void appendCollisions(Snapshot s,AABB query,List<AABB> output){for(var box:s.boxes)if(box.intersects(query)&&!output.contains(box))output.add(box);}
    public static boolean panelContains(NativeDoorSettings settings,double normal,double y){return NativeDoorGeometry.panelContains(settings,normal,y,1.5);}
    static long retainedBytes(){synchronized(CACHE){return retained+128L;}}static int entries(){synchronized(CACHE){return CACHE.size();}}static void clear(){synchronized(CACHE){CACHE.clear();retained=0;}}
}
