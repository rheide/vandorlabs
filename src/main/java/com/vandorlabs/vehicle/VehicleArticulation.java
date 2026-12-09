package com.vandorlabs.vehicle;

import com.vandorlabs.coupler.*;
import com.vandorlabs.physics.*;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;

/** Independent rigid-body poses inside one durable vehicle owner. No blocks or inventories are transferred here. */
public final class VehicleArticulation {
    public static final double MAX_ANGLE=75;
    public static final int MAX_JOINTS=VehicleStructure.MAX_BLOCKS/2;
    public static void requireAssemblyLimit(VehicleStructure structure){
        VehicleCouplerTopology topology=VehicleCouplerTopology.of(structure);if(topology==null)return;
        List<HingeGraph.Edge> edges=new ArrayList<>();for(VehicleCouplerTopology.Link link:topology.links)edges.add(new HingeGraph.Edge(link.first,link.second,link.articulation));
        int limit=com.vandorlabs.config.BlockAvailability.vehicleMaxArticulationPoints();
        if(new HingeGraph(topology.sections.size(),topology.root,edges).joints.size()>limit)throw new IllegalArgumentException("Vehicle exceeds the configured limit of "+limit+" independent articulation points; use rigid couplers for additional sections");
    }
    private final EntityGroundVehicle craft;
    private VehicleStructure observed;
    private long signature=Long.MIN_VALUE;
    private VehicleCouplerTopology topology;
    private HingeGraph graph;
    private VehicleArmCouplerRuntime general;
    private VehicleArmCouplerRuntime.Motion pendingArmMotion;
    private RigidTransform[] previousGeneral;
    private Map<BlockPos,Integer> bodyAt=Collections.emptyMap();
    private List<Joint> joints=Collections.emptyList();
    private List<List<Shape>> shapes=Collections.emptyList();
    private AxisAlignedBB[] bodyBounds=new AxisAlignedBB[0];
    private List<ShapeIndex> shapeIndexes=Collections.emptyList();
    private VehicleCollision observedCollision;
    private double[] yaw=new double[0],pitch=new double[0],previousYaw=new double[0],previousPitch=new double[0],targetYaw=new double[0],targetPitch=new double[0];
    private int remoteTicks;
    private RigidTransform[] matrices={RigidTransform.IDENTITY},visualMatrices;
    private float visualPartial=Float.NaN;
    private double generalVisualTime=Double.NaN;
    private long topologyId;
    private NBTTagCompound retained;
    private short[] pendingNetwork;
    private long pendingTopology;
    private Frame base;
    private RigidTransform[] collisionMatrices;private VehicleCollision collisionSource;private double collisionX,collisionY,collisionZ;private float collisionYaw;private List<AxisAlignedBB> cachedCollision=Collections.emptyList();
    private RigidTransform baseRoot;
    private final Map<BlockPos,List<AxisAlignedBB>> terrain=new HashMap<>();
    private double turnX,turnZ;
    private float turnYaw;
    private double baseX,baseY,baseZ;private float baseYaw;
    private VehicleCollision radiusSource;private long radiusTopology;private double radius;
    private Set<BlockPos> rootCells=Collections.emptySet();private double pivotX,pivotZ;
    public long topologyBuilds,shapeBuilds,poseChecks,terrainQueries,broadChecks,narrowChecks;
    public static final int MAX_STEP_WORK=1000000;
    private int shapeCount,stepWork;private boolean stepLimited;public long budgetStops;public int peakStepWork;
    private boolean spend(int work){if(base==null)return true;if(stepLimited)return false;if(work>MAX_STEP_WORK-stepWork){stepLimited=true;budgetStops++;return false;}stepWork+=work;peakStepWork=Math.max(peakStepWork,stepWork);return true;}
    private static final boolean TRACE_COLLISION=Boolean.getBoolean("vandorlabs.traceArticulation");
    public String lastObstruction="";
    private static final boolean COMPARE_COLLISION=Boolean.getBoolean("vandorlabs.compareArticulationCollision");
    private static final class Shape {
        final AxisAlignedBB box;final BlockPos coupler;
        Shape(AxisAlignedBB box,BlockPos coupler){this.box=box;this.coupler=coupler;}
    }
    /** Immutable local-space hierarchy, rebuilt only when collision geometry changes. */
    private static final class ShapeIndex {
        final AxisAlignedBB bounds;final ShapeIndex left,right;final int[] indices;
        ShapeIndex(List<Shape> shapes,Integer[] order,int start,int end){
            AxisAlignedBB b=shapes.get(order[start]).box;for(int n=start+1;n<end;n++)b=b.union(shapes.get(order[n]).box);bounds=b;
            if(end-start<=8){indices=new int[end-start];for(int n=start;n<end;n++)indices[n-start]=order[n];left=right=null;}
            else{indices=null;double dx=b.maxX-b.minX,dy=b.maxY-b.minY,dz=b.maxZ-b.minZ;int axis=dx>=dy&&dx>=dz?0:dy>=dz?1:2;
                Arrays.sort(order,start,end,Comparator.comparingDouble(i->{AxisAlignedBB q=shapes.get(i).box;return axis==0?q.minX+q.maxX:axis==1?q.minY+q.maxY:q.minZ+q.maxZ;}));int mid=(start+end)/2;left=new ShapeIndex(shapes,order,start,mid);right=new ShapeIndex(shapes,order,mid,end);}
        }
    }
    // Scratch storage belongs to this vehicle and is reused only by sequential safety queries.
    private final CollisionPose collisionPose=new CollisionPose();
    long poseArrayAllocations;
    private final class CollisionPose {
        RigidTransform[] transforms=new RigidTransform[0];OrientedBounds[][] exact=new OrientedBounds[0][];AxisAlignedBB[] bounds=new AxisAlignedBB[0];
        void reset(Frame frame,RigidTransform root){
            int count=shapes.size();
            if(transforms.length!=count){transforms=new RigidTransform[count];exact=new OrientedBounds[count][];bounds=new AxisAlignedBB[count];poseArrayAllocations+=3;}
            Arrays.fill(bounds,null);
            for(int body=0;body<count;body++){
                RigidTransform t=transforms[body]=root.then(frame.bodies[body]);double[] r=t.r;List<Shape> members=shapes.get(body);if(exact[body]==null||exact[body].length!=members.size()){exact[body]=new OrientedBounds[members.size()];poseArrayAllocations++;}else Arrays.fill(exact[body],null);
                double x0=Double.POSITIVE_INFINITY,y0=x0,z0=x0,x1=Double.NEGATIVE_INFINITY,y1=x1,z1=x1;
                for(Shape shape:members){AxisAlignedBB b=shape.box;double cx=(b.minX+b.maxX)/2,cy=(b.minY+b.maxY)/2,cz=(b.minZ+b.maxZ)/2,hx=Math.max(0,(b.maxX-b.minX)/2-1e-7),hy=Math.max(0,(b.maxY-b.minY)/2-1e-7),hz=Math.max(0,(b.maxZ-b.minZ)/2-1e-7);
                    double x=t.x+r[0]*cx+r[1]*cy+r[2]*cz,y=t.y+r[3]*cx+r[4]*cy+r[5]*cz,z=t.z+r[6]*cx+r[7]*cy+r[8]*cz,dx=Math.abs(r[0])*hx+Math.abs(r[1])*hy+Math.abs(r[2])*hz,dy=Math.abs(r[3])*hx+Math.abs(r[4])*hy+Math.abs(r[5])*hz,dz=Math.abs(r[6])*hx+Math.abs(r[7])*hy+Math.abs(r[8])*hz;
                    x0=Math.min(x0,x-dx);y0=Math.min(y0,y-dy);z0=Math.min(z0,z-dz);x1=Math.max(x1,x+dx);y1=Math.max(y1,y+dy);z1=Math.max(z1,z+dz);}
                if(!members.isEmpty())bounds[body]=new AxisAlignedBB(x0,y0,z0,x1,y1,z1);
            }
        }
        OrientedBounds box(int body,int index){OrientedBounds result=exact[body][index];if(result==null){AxisAlignedBB b=shapes.get(body).get(index).box;exact[body][index]=result=new OrientedBounds(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ,transforms[body]);}return result;}
    }
    private static AxisAlignedBB inverseBounds(AxisAlignedBB b,RigidTransform t){
        double cx=(b.minX+b.maxX)/2-t.x,cy=(b.minY+b.maxY)/2-t.y,cz=(b.minZ+b.maxZ)/2-t.z,hx=(b.maxX-b.minX)/2,hy=(b.maxY-b.minY)/2,hz=(b.maxZ-b.minZ)/2;double[] r=t.r;
        double x=r[0]*cx+r[3]*cy+r[6]*cz,y=r[1]*cx+r[4]*cy+r[7]*cz,z=r[2]*cx+r[5]*cy+r[8]*cz,dx=Math.abs(r[0])*hx+Math.abs(r[3])*hy+Math.abs(r[6])*hz+1e-6,dy=Math.abs(r[1])*hx+Math.abs(r[4])*hy+Math.abs(r[7])*hz+1e-6,dz=Math.abs(r[2])*hx+Math.abs(r[5])*hy+Math.abs(r[8])*hz+1e-6;
        return new AxisAlignedBB(x-dx,y-dy,z-dz,x+dx,y+dy,z+dz);
    }
    private boolean intersects(ShapeIndex index,AxisAlignedBB query,CollisionPose pose,int body,OrientedBounds other,Shape source){
        if(index==null)return false;if(!spend(1))return true;broadChecks++;if(!index.bounds.intersects(query))return false;
        if(index.indices==null)return intersects(index.left,query,pose,body,other,source)||intersects(index.right,query,pose,body,other,source);
        for(int n:index.indices){Shape shape=shapes.get(body).get(n);if(shape.box.intersects(query)&&(source==null||!exempt(source,shape))){if(!spend(8))return true;narrowChecks++;if(pose.box(body,n).intersects(other))return true;}}return false;
    }
    private static final class Joint {
        final BlockPos a,b;final int parent,child;final double px,py,pz,hx,hz;final double[] axle;final VehicleArmCouplers.Head parentHead,childHead;final double[] armParent,armChild;
        Joint(BlockPos a,BlockPos b,int parent,int child,double[] pivot,double[] axle){this(a,b,parent,child,pivot,axle,null,null);}
        Joint(BlockPos a,BlockPos b,int parent,int child,double[] pivot,double[] axle,VehicleArmCouplers.Head parentHead,VehicleArmCouplers.Head childHead){this.parentHead=parentHead;this.childHead=childHead;boolean dynamic=parentHead!=null&&(parentHead.address.arm!=null||childHead.address.arm!=null);armParent=dynamic?new double[3]:null;armChild=dynamic?new double[3]:null;this.a=a;this.b=b;this.parent=parent;this.child=child;px=pivot[0];py=pivot[1];pz=pivot[2];this.axle=axle;double x=axle[0]-px,z=axle[2]-pz,length=Math.hypot(x,z);hx=length>.01?x/length:0;hz=length>.01?z/length:1;}
    }
    private static final class Frame {
        final double[] yaw,pitch;final RigidTransform[] bodies;
        Frame(double[] yaw,double[] pitch,RigidTransform[] bodies){this.yaw=yaw;this.pitch=pitch;this.bodies=bodies;}
    }
    private VehicleArmCouplerControls capturedControls;
    VehicleArmCouplerControls capturedControls(){if(capturedControls==null)capturedControls=new VehicleArmCouplerControls(craft);return capturedControls;}
    void tickCapturedControls(){if(VehicleArmCouplers.runtime())capturedControls().tick();}
    public VehicleArticulation(EntityGroundVehicle craft){this.craft=craft;}
    private static long mix(long h,long value){return (h^value)*1099511628211L;}
    public void bind(){
        if(craft.structure==observed)return;
        VehicleStructure priorStructure=observed;Map<BlockPos,Integer> priorBodies=bodyAt;List<Joint> priorJoints=joints;RigidTransform[] priorPoses=matrices;VehicleStructure structure=craft.structure;observed=structure;
        if(structure==null)return;
        boolean enabled=false;for(VehicleStructure.Cell cell:structure.couplers){TileEntity raw=craft.view.getTileEntity(cell.pos);if(raw instanceof TileCoupler&&((TileCoupler)raw).articulation()){enabled=true;break;}}
        boolean armHeads=VehicleArmCouplers.hasPayloadHeads(craft.view);enabled|=armHeads;
        if(!enabled){signature=Long.MIN_VALUE;topologyId=0;topology=structure.couplerTopology;general=null;pendingArmMotion=null;previousGeneral=null;craft.generalPoseReceiver(null);graph=null;shapes=Collections.emptyList();shapeIndexes=Collections.emptyList();shapeCount=0;bodyBounds=new AxisAlignedBB[0];observedCollision=null;collisionMatrices=null;cachedCollision=Collections.emptyList();joints=Collections.emptyList();bodyAt=Collections.emptyMap();yaw=pitch=previousYaw=previousPitch=targetYaw=targetPitch=new double[0];matrices=new RigidTransform[]{RigidTransform.IDENTITY};visualMatrices=null;return;}
        long key=1469598103934665603L;key=mix(key,structure.seat.toLong());key=mix(key,structure.facing.getIndex());
        if(!structure.couplers.isEmpty())for(VehicleStructure.Cell cell:structure.cells){key=mix(key,cell.pos.toLong());key=mix(key,Block.getStateId(cell.state));if(cell.state.getBlock() instanceof BlockCoupler){TileEntity raw=craft.view.getTileEntity(cell.pos);key=mix(key,raw instanceof TileCoupler&&((TileCoupler)raw).articulation()?1:0);}}
        if(armHeads)key=mix(key,VehicleArmCouplers.signature(craft.view));
        VehicleWorld.CouplerScope scope=craft.view.couplerScope();if(scope!=null){key=mix(key,scope.owner.getMostSignificantBits());key=mix(key,scope.owner.getLeastSignificantBits());key=mix(key,scope.generation.getMostSignificantBits());key=mix(key,scope.generation.getLeastSignificantBits());}
        if(key==signature){structure.couplerTopology=topology;return;}
        signature=key;structure.componentView(craft.view);structure.couplerTopology=null;
        Map<String,double[]> old=new HashMap<>();for(int i=0;i<joints.size();i++)old.put(id(joints.get(i)),new double[]{yaw[i],pitch[i]});
        if(structure.couplers.isEmpty()&&!armHeads){topology=null;graph=null;joints=Collections.emptyList();bodyAt=Collections.emptyMap();yaw=pitch=previousYaw=previousPitch=targetYaw=targetPitch=new double[0];matrices=new RigidTransform[]{RigidTransform.IDENTITY};visualMatrices=null;return;}
        topology=VehicleCouplerTopology.of(structure);List<HingeGraph.Edge> edges=new ArrayList<>();for(VehicleCouplerTopology.Link link:topology.links)edges.add(new HingeGraph.Edge(link.first,link.second,link.articulation));
        boolean closed=VehicleArmCouplerRuntime.needed(topology);if(closed){edges.clear();for(VehicleCouplerTopology.Link link:topology.links)edges.add(new HingeGraph.Edge(link.first,link.second,link.articulation||armLink(link)));}graph=new HingeGraph(topology.sections.size(),topology.root,edges,closed);Map<BlockPos,Integer> ids=new HashMap<>();for(Map.Entry<BlockPos,Integer> entry:topology.section.entrySet())ids.put(entry.getKey(),graph.body[entry.getValue()]);bodyAt=Collections.unmodifiableMap(ids);
        Set<BlockPos> rootSet=new HashSet<>();AxisAlignedBB rootBounds=null;for(Map.Entry<BlockPos,Integer> e:ids.entrySet())if(e.getValue()==0){rootSet.add(e.getKey());rootBounds=rootBounds==null?new AxisAlignedBB(e.getKey()):rootBounds.union(new AxisAlignedBB(e.getKey()));}rootCells=Collections.unmodifiableSet(rootSet);pivotX=(rootBounds.minX+rootBounds.maxX)/2;pivotZ=(rootBounds.minZ+rootBounds.maxZ)/2;
        topologyBuilds++;observedCollision=null;captureShapes();List<Joint> created=new ArrayList<>();long token=1469598103934665603L;
        for(HingeGraph.Joint edge:graph.joints){VehicleCouplerTopology.Link link=topology.links.get(edge.edge);boolean forward=graph.body[link.first]==edge.parent;VehicleArmCouplers.Head ph=forward?link.headA:link.headB,ch=forward?link.headB:link.headA;BlockPos a=ph==null?(forward?link.a:link.b):ph.legacyCell,b=ch==null?(forward?link.b:link.a):ch.legacyCell;
            double[] pivot;if(ph!=null)pivot=new double[]{ph.x,ph.y,ph.z};else{VehicleStructure.Cell cell=structure.at(a);EnumFacing facing=cell.state.getValue(BlockCoupler.FACING);pivot=new double[]{a.getX()+.5+facing.getFrontOffsetX()*.5,a.getY()+.5+facing.getFrontOffsetY()*.5,a.getZ()+.5+facing.getFrontOffsetZ()*.5};if(facing.getAxis()!=EnumFacing.Axis.Y)pivot[1]=a.getY()+BlockCoupler.couplingHeight(cell.state);}
            AxisAlignedBB bounds=bodyBounds[edge.child];double[] axle={(bounds.minX+bounds.maxX)/2,bounds.minY,(bounds.minZ+bounds.maxZ)/2};created.add(new Joint(a,b,edge.parent,edge.child,pivot,axle,ph,ch));token=mix(mix(token,a.toLong()),b.toLong());
        }
        joints=Collections.unmodifiableList(created);topologyId=token;yaw=new double[joints.size()];pitch=new double[joints.size()];for(int i=0;i<joints.size();i++){double[] angle=old.get(id(joints.get(i)));if(angle!=null){yaw[i]=angle[0];pitch[i]=angle[1];}}
        general=closed?new VehicleArmCouplerRuntime(craft,topology):null;pendingArmMotion=null;
        if(general!=null){RigidTransform[] prior=new RigidTransform[general.bodies()];Arrays.fill(prior,RigidTransform.IDENTITY);int[] depths=new int[priorPoses.length],best=new int[prior.length];Arrays.fill(best,Integer.MAX_VALUE);for(Joint joint:priorJoints)if(joint.child<depths.length&&joint.parent<depths.length)depths[joint.child]=depths[joint.parent]+1;BlockPos shift=priorStructure==null?BlockPos.ORIGIN:structure.seat.subtract(priorStructure.seat);
            for(Map.Entry<BlockPos,Integer> entry:bodyAt.entrySet()){Integer previous=priorBodies.get(entry.getKey().subtract(shift));int body=entry.getValue();if(previous!=null&&previous<priorPoses.length&&depths[previous]<best[body]){best[body]=depths[previous];prior[body]=RigidTransform.translation(shift.getX(),shift.getY(),shift.getZ()).then(priorPoses[previous]).then(RigidTransform.translation(-shift.getX(),-shift.getY(),-shift.getZ()));}}
            VehicleArmCouplerRuntime.Motion fit=general.solve(Collections.<BlockPos,Double>emptyMap(),prior,false);if(fit==null)throw new IllegalArgumentException("Closed arm constraints have no valid current pose");matrices=fit.bodies;Arrays.fill(yaw,0);Arrays.fill(pitch,0);previousGeneral=matrices.clone();craft.generalPoseReceiver(this::receiveGeneralPose);}
        else {matrices=build(yaw,pitch);previousGeneral=null;craft.generalPoseReceiver(null);}
        previousYaw=yaw.clone();previousPitch=pitch.clone();targetYaw=yaw.clone();targetPitch=pitch.clone();visualMatrices=null;
        if(pendingNetwork!=null&&pendingTopology==topologyId&&pendingNetwork.length==joints.size()*2){applyNetwork(pendingNetwork);pendingNetwork=null;}
    }
    private static String id(Joint j){return Math.min(j.a.toLong(),j.b.toLong())+":"+Math.max(j.a.toLong(),j.b.toLong());}
    public boolean active(){bind();return craft.structure!=null&&!joints.isEmpty();}
    public int bodyAt(BlockPos pos){bind();if(joints.isEmpty())return 0;Integer id=bodyAt.get(pos);if(id!=null)return id;for(EnumFacing side:EnumFacing.VALUES){id=bodyAt.get(pos.offset(side));if(id!=null)return id;}return 0;}
    public Set<BlockPos> rootCells(){bind();return rootCells;}
    private void captureShapes(){
        if(graph==null||observedCollision==craft.collision)return;
        collectShapes(craft.view,craft.structure);observedCollision=craft.collision;
    }
    private void collectShapes(VehicleWorld view,VehicleStructure structure){collectShapes(view,structure,null);}
    private void collectShapes(VehicleWorld view,VehicleStructure structure,Map<BlockPos,? extends Number> desired){
        boolean armShapes=VehicleArmCouplers.hasPayloadHeads(view);
        shapeBuilds++;List<List<AxisAlignedBB>> merge=new ArrayList<>();List<List<Shape>> result=new ArrayList<>();for(int i=0;i<graph.bodies;i++){merge.add(new ArrayList<>());result.add(new ArrayList<>());}Set<BlockPos> canopyOwners=new HashSet<>();AxisAlignedBB query=structure.bounds.grow(16);
        for(VehicleStructure.Cell cell:structure.cells){List<AxisAlignedBB> boxes=new ArrayList<>();
            if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCanopy){TileEntity raw=view.getTileEntity(cell.pos);if(raw instanceof com.vandorlabs.tiles.TileEntityCanopy){com.vandorlabs.tiles.TileEntityCanopy owner=((com.vandorlabs.tiles.TileEntityCanopy)raw).owner();if(owner.draws()&&canopyOwners.add(owner.getPos()))boxes.addAll(owner.boxes());}}
            else if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockTelescopicLandingGear)boxes.addAll(((com.vandorlabs.blocks.BlockTelescopicLandingGear)cell.state.getBlock()).vehicleBoxes(view,cell.pos));
            else if(armShapes&&cell.state.getBlock() instanceof com.vandorlabs.gear.GearBlock){TileEntity raw=view.getTileEntity(cell.pos);if(raw instanceof com.vandorlabs.gear.GearTileEntity){com.vandorlabs.gear.GearTileEntity gear=(com.vandorlabs.gear.GearTileEntity)raw;if(gear.isOperational()&&gear.isController()){Number phase=desired==null?null:desired.get(cell.pos);List<AxisAlignedBB> component=com.vandorlabs.gear.GearGeometry.boxes(gear,phase==null?gear.progress():phase.doubleValue());com.vandorlabs.gear.ArmPayload payload=gear.payload();int payloadCount=payload==null?0:payload.collisionBoxCount(gear),begin=component.size()-payloadCount,body=bodyAt.getOrDefault(cell.pos,0);for(int i=0;i<component.size();i++){AxisAlignedBB box=component.get(i);BlockPos identity=null;if(i>=begin&&payload!=null){int originalIndex=payload.collisionCellIndex(gear,i-begin);VehicleStructure.Cell owner=payload.blocks.cells.get(originalIndex);if(owner.state.getBlock() instanceof BlockCoupler)identity=payload.placedCellPosition(gear,originalIndex);}if(identity==null)merge.get(body).add(box);else result.get(body).add(new Shape(box,identity));}continue;}}cell.state.addCollisionBoxToList(view,cell.pos,query,boxes,null,false);}
            else cell.state.addCollisionBoxToList(view,cell.pos,query,boxes,null,false);
            int body=bodyAt.getOrDefault(cell.pos,0);for(AxisAlignedBB box:boxes)if(box.maxX-box.minX>1e-8&&box.maxY-box.minY>1e-8&&box.maxZ-box.minZ>1e-8){if(cell.state.getBlock() instanceof BlockCoupler)result.get(body).add(new Shape(box,cell.pos));else merge.get(body).add(box);}
        }
        bodyBounds=new AxisAlignedBB[graph.bodies];int total=0;
        for(int body=0;body<graph.bodies;body++){
            if(!merge.get(body).isEmpty())for(AxisAlignedBB box:VehicleCollision.prepare(new VehicleCollision.Raw(merge.get(body),structure.bounds.maxX/2,structure.bounds.maxZ/2,0,null,true)).boxes)result.get(body).add(new Shape(box,null));
            AxisAlignedBB bounds=null;for(Shape shape:result.get(body))if(shape.coupler==null)bounds=bounds==null?shape.box:bounds.union(shape.box);
            if(bounds==null)for(Map.Entry<BlockPos,Integer> entry:bodyAt.entrySet())if(entry.getValue()==body)bounds=bounds==null?new AxisAlignedBB(entry.getKey()):bounds.union(new AxisAlignedBB(entry.getKey()));bodyBounds[body]=bounds;total+=result.get(body).size();
        }
        if(total>8192)throw new IllegalArgumentException("Articulated collision exceeds 8192 boxes");shapeCount=total;shapes=result;List<ShapeIndex> indexes=new ArrayList<>();for(List<Shape> members:result){Integer[] order=new Integer[members.size()];for(int n=0;n<order.length;n++)order[n]=n;indexes.add(order.length==0?null:new ShapeIndex(members,order,0,order.length));}shapeIndexes=indexes;
    }
    private RigidTransform[] build(double[] ys,double[] ps){return build(ys,ps,craft.view,null);}
    private RigidTransform[] build(double[] ys,double[] ps,VehicleWorld view,Map<BlockPos,? extends Number> desired){RigidTransform[] result=new RigidTransform[graph==null?1:graph.bodies];Arrays.fill(result,RigidTransform.IDENTITY);for(int i=0;i<joints.size();i++){Joint j=joints.get(i);RigidTransform relative;if(dynamic(j)){VehicleArmCouplers.point(j.parentHead,view,desired,j.armParent);VehicleArmCouplers.point(j.childHead,view,desired,j.armChild);RigidTransform rotation=RigidTransform.joint(0,0,0,j.hx,j.hz,ys[i],ps[i]);double[] r=rotation.r;relative=new RigidTransform(r,j.armParent[0]-r[0]*j.armChild[0]-r[1]*j.armChild[1]-r[2]*j.armChild[2],j.armParent[1]-r[3]*j.armChild[0]-r[4]*j.armChild[1]-r[5]*j.armChild[2],j.armParent[2]-r[6]*j.armChild[0]-r[7]*j.armChild[1]-r[8]*j.armChild[2]);}else relative=RigidTransform.joint(j.px,j.py,j.pz,j.hx,j.hz,ys[i],ps[i]);result[j.child]=result[j.parent].then(relative);}return result;}
    private static boolean dynamic(Joint joint){return joint.parentHead!=null&&(joint.parentHead.address.arm!=null||joint.childHead.address.arm!=null);}
    public boolean constrainsArm(BlockPos root){if(!VehicleArmCouplers.runtime())return false;bind();if(general!=null&&general.contains(root))return true;for(Joint joint:joints)if(dynamic(joint)&&(root.equals(joint.parentHead.address.arm)||root.equals(joint.childHead.address.arm)))return true;return false;}
    private static boolean armLink(VehicleCouplerTopology.Link link){return link.headA!=null&&(link.headA.address.arm!=null||link.headB.address.arm!=null);}
    public VehicleArmCouplers.Address capturedPartner(VehicleArmCouplers.Address address){if(!VehicleArmCouplers.runtime())return null;bind();if(topology!=null)for(VehicleCouplerTopology.Link link:topology.links)if(armLink(link)){if(link.headA.address.equals(address))return link.headB.address;if(link.headB.address.equals(address))return link.headA.address;}return null;}
    public boolean capturedClosed(BlockPos nativeCell){if(!VehicleArmCouplers.runtime())return false;bind();if(topology!=null)for(VehicleCouplerTopology.Link link:topology.links)if(armLink(link)&&(nativeCell.equals(link.headA.legacyCell)||nativeCell.equals(link.headB.legacyCell)))return VehicleArmCouplers.locked(craft,link.headA.address)&&VehicleArmCouplers.locked(craft,link.headB.address);return false;}
    public boolean capturedPair(BlockPos nativeCell){if(!VehicleArmCouplers.runtime())return false;bind();if(topology!=null)for(VehicleCouplerTopology.Link link:topology.links)if(armLink(link)&&(nativeCell.equals(link.headA.legacyCell)||nativeCell.equals(link.headB.legacyCell)))return true;return false;}
    public void armPosesCommitted(){if(!VehicleArmCouplers.runtime())return;
        if(general!=null&&pendingArmMotion==null){VehicleArmCouplerRuntime.Motion retained=general.solve(Collections.<BlockPos,Double>emptyMap(),matrices,false);if(retained==null)throw new IllegalArgumentException("Current arm contact frame is unavailable");pendingArmMotion=retained;}
        if(general!=null&&pendingArmMotion!=null){matrices=pendingArmMotion.bodies;if(!craft.world.isRemote){for(BlockPos at:pendingArmMotion.passive)((com.vandorlabs.gear.GearTileEntity)craft.view.tiles.get(at)).acceptCouplerPassive();publishGeneral();}pendingArmMotion=null;visualMatrices=null;collisionMatrices=null;observedCollision=null;craft.applyPendingGeneralPose();return;}for(Joint joint:joints)if(dynamic(joint)){matrices=build(yaw,pitch);visualMatrices=null;collisionMatrices=null;observedCollision=null;break;}}

    /** Prepare all linked scalar phases before collision and the existing immutable Source publication. */
    public boolean fitArmPoses(Map<BlockPos,Double> desired){
        bind();if(general==null)return true;pendingArmMotion=general.solve(desired,matrices,true);if(pendingArmMotion==null)return false;desired.putAll(pendingArmMotion.phases);return true;
    }
    /** Cosmetic preparation only; it cannot grant server motion or mutate scalar phases. */
    public double[] visualArmReferences(){bind();return general==null?new double[0]:general.visualReferences();}
    public VehicleArmVisualFrame fitVisualArmFrame(long layout,double[] phases,double[] minimum,double[] maximum,RigidTransform[] orientations){return craft.world.isRemote&&general!=null?general.visualFrame(layout,phases,minimum,maximum,orientations):null;}
    public boolean prepareVisualArmFrame(BlockPos root,float partial){bind();if(general==null||!general.contains(root))return false;if(general.bodies()>1)renderBody(1,partial);return true;}
    public RigidTransform[] fitVisualArmPoses(long layout,double[] phases,RigidTransform[] orientations){return craft.world.isRemote&&general!=null?general.visual(layout,phases,orientations):null;}
    public boolean coupledStateFrames(){bind();return general!=null;}
    public VehicleArmMotionFrame armMotion(){bind();return general==null?VehicleArmMotionFrame.NONE:general.motion();}
    public boolean receiveArmMotion(VehicleArmMotionFrame motion,VehicleBodyPoseFrame bodies,long tick){bind();if(general==null)return motion.arms.isEmpty();if(general.received(bodies,motion)==null)return false;boolean applied=general.receiveMotion(motion,tick);if(applied){collisionMatrices=null;observedCollision=null;}return applied;}
    /** Reconcile the optional saved envelope after a validated control edit, before serializing it. */
    private void reconcileControlEnvelope(){
        if(craft.world.isRemote||!(craft.world instanceof net.minecraft.world.WorldServer)||!((net.minecraft.world.WorldServer)craft.world).getMinecraftServer().isCallingFromMinecraftThread()||craft.isDead||craft.ownershipBlocked||craft.transferInProgress||craft.world.getEntityByID(craft.getEntityId())!=craft)return;
        if(general==null||craft.currentGeneralPose().layout==general.token()||craft.currentGeneralPose().bodies.isEmpty()&&general.neutral(matrices))return;
        VehicleArmCouplerRuntime.Motion proof=general.solve(Collections.<BlockPos,Double>emptyMap(),matrices,false);if(proof==null)throw new IllegalArgumentException("Configured Coupler layout has no matching saved pose");matrices=proof.bodies;publishGeneral();visualMatrices=null;collisionMatrices=null;observedCollision=null;
    }
    private void publishGeneral(){if(!craft.world.isRemote){if(general.neutral(matrices)){if(!craft.currentGeneralPose().bodies.isEmpty())craft.commitGeneralPose(0,Collections.emptyList());}else craft.commitGeneralPose(general.token(),general.saved(matrices));}}
    private boolean receiveGeneralPose(VehicleBodyPoseFrame frame,boolean localDriver){
        if(general==null)return frame.reset();RigidTransform[] received=general.received(frame);if(received==null)return false;
        if(previousGeneral==null||!craft.world.isRemote)previousGeneral=received.clone();matrices=received;visualMatrices=null;collisionMatrices=null;observedCollision=null;return true;
    }
    private Frame proposeGeneral(RigidTransform newRoot){
        if(!spend(joints.size()*32))return null;RigidTransform[] prior=base.bodies.clone();
        for(Joint joint:joints){
            RigidTransform parent=newRoot.then(prior[joint.parent]),old=baseRoot.then(base.bodies[joint.child]);
            double[] anchor=new double[3];VehicleArmCouplers.point(joint.parentHead,craft.view,null,anchor);double[] pivot=parent.point(anchor[0],anchor[1],anchor[2]),center=old.point(joint.axle[0],joint.axle[1],joint.axle[2]),neutral=parent.point(joint.axle[0],joint.axle[1],joint.axle[2]);
            double targetY=craft.hover?center[1]+(neutral[1]-center[1])*.35:ground(center[0],center[1],center[2]);if(!Double.isFinite(targetY))return null;
            double[] rotation=new double[9];if(CouplerBodyPrior.write(old.r,center[0],center[1],center[2],pivot[0],pivot[1],pivot[2],center[0],targetY,center[2],Math.toRadians(4),rotation)==CouplerBodyPrior.Status.INVALID)return null;
            prior[joint.child]=new RigidTransform(VehicleArmCouplerRuntime.relative(newRoot.r,rotation),0,0,0);
        }
        prior=general.align(prior);if(prior==null)return null;VehicleArmCouplerRuntime.Motion fit=general.solve(Collections.<BlockPos,Double>emptyMap(),prior,false);
        if(fit!=null&&spend(fit.evaluations*Math.max(1,topology.links.size())*24)){Frame next=new Frame(base.yaw,base.pitch,fit.bodies);if(safe(next,newRoot))return next;}
        Frame held=new Frame(base.yaw,base.pitch,base.bodies);return !stepLimited&&safe(held,newRoot)?held:null;
    }
    private void endGeneral(){
        Frame accepted=stepLimited?null:propose(root());double targetX=craft.posX,targetY=craft.posY,targetZ=craft.posZ;float targetYaw=craft.rotationYaw;Frame last=base;double fraction=0;
        if(accepted!=null){double distance=0;RigidTransform endRoot=root();for(int body=0;body<bodyBounds.length;body++){AxisAlignedBB box=bodyBounds[body];RigidTransform a=baseRoot.then(base.bodies[body]),b=endRoot.then(accepted.bodies[body]);for(int n=0;n<8;n++){double x=(n&1)==0?box.minX:box.maxX,y=(n&2)==0?box.minY:box.maxY,z=(n&4)==0?box.minZ:box.maxZ;double[] p=a.point(x,y,z),q=b.point(x,y,z);distance=Math.max(distance,Math.sqrt((p[0]-q[0])*(p[0]-q[0])+(p[1]-q[1])*(p[1]-q[1])+(p[2]-q[2])*(p[2]-q[2])));}}
            int steps=Math.max(1,(int)Math.ceil(distance/.025));for(int n=1;n<=steps&&!stepLimited;n++){double t=(double)n/steps;RigidTransform[] orientation=new RigidTransform[matrices.length];for(int i=0;i<orientation.length;i++)orientation[i]=VehicleArmCouplerRuntime.interpolate(base.bodies[i],accepted.bodies[i],t);VehicleArmCouplerRuntime.Motion fit=general.solve(Collections.<BlockPos,Double>emptyMap(),orientation,false);if(fit==null||!spend(fit.evaluations*Math.max(1,topology.links.size())*24))break;Frame trial=new Frame(base.yaw,base.pitch,fit.bodies);RigidTransform posedRoot=root(baseX+(targetX-baseX)*t,baseY+(targetY-baseY)*t,baseZ+(targetZ-baseZ)*t,baseYaw+MathHelper.wrapDegrees(targetYaw-baseYaw)*(float)t);if(!safe(trial,posedRoot))break;last=trial;fraction=t;}
        }
        matrices=last.bodies;visualMatrices=null;collisionMatrices=null;craft.rotationYaw=baseYaw+MathHelper.wrapDegrees(targetYaw-baseYaw)*(float)fraction;craft.setPosition(baseX+(targetX-baseX)*fraction,baseY+(targetY-baseY)*fraction,baseZ+(targetZ-baseZ)*fraction);if(fraction<1){craft.motionX=craft.motionY=craft.motionZ=0;craft.driveSpeed=0;}publishGeneral();base=null;terrain.clear();
    }

    public RigidTransform body(int id,float partial){return body(id,partial,false);}
    /** Cosmetic body query for the actual render phase, including a frame ending at partial one. */
    public RigidTransform renderBody(int id,float partial){return body(id,partial,true);}
    RigidTransform physicalBody(int id){return !active()||id==0?RigidTransform.IDENTITY:matrices[id];}
    private RigidTransform body(int id,float partial,boolean render){bind();if(!active()||id==0)return RigidTransform.IDENTITY;if(!craft.world.isRemote||craft.transferInProgress||partial>=1&&!render)return matrices[id];if(general!=null){double now=com.vandorlabs.VandorLabs.proxy.vehicleBodyVisualClock();if(visualMatrices==null||visualPartial!=partial||generalVisualTime!=now){RigidTransform[] fitted=com.vandorlabs.VandorLabs.proxy.vehicleBodyVisuals(craft,general.token(),general.roots(),general.carriers(),matrices,partial);visualMatrices=fitted==null?matrices:fitted;visualPartial=partial;generalVisualTime=now;}return visualMatrices[id];}if(visualMatrices==null||visualPartial!=partial){double[] y=new double[yaw.length],p=new double[yaw.length];for(int i=0;i<y.length;i++){y[i]=previousYaw[i]+(yaw[i]-previousYaw[i])*Math.max(0,partial);p[i]=previousPitch[i]+(pitch[i]-previousPitch[i])*Math.max(0,partial);}visualMatrices=build(y,p);visualPartial=partial;}return visualMatrices[id];}
    private RigidTransform root(double x,double y,double z,float yaw){double px=craft.structure.bounds.maxX/2,pz=craft.structure.bounds.maxZ/2;return RigidTransform.translation(x+px,y,z+pz).then(RigidTransform.rotation(0,1,0,-yaw)).then(RigidTransform.translation(-px,0,-pz));}
    private RigidTransform root(){return root(craft.posX,craft.posY,craft.posZ,craft.rotationYaw);}
    public Vec3d point(Vec3d local,BlockPos owner,float partial){double[] p=body(bodyAt(owner),partial).point(local.x,local.y,local.z);return new Vec3d(p[0],p[1],p[2]);}
    public Vec3d inverse(Vec3d posed,BlockPos owner){double[] p=body(bodyAt(owner),1).inverse(posed.x,posed.y,posed.z);return new Vec3d(p[0],p[1],p[2]);}
    public AxisAlignedBB localBounds(AxisAlignedBB box,int body,float partial){if(body==0)return box;return transformBounds(box,body(body,partial));}
    private static AxisAlignedBB transformBounds(AxisAlignedBB b,RigidTransform t){double cx=(b.minX+b.maxX)/2,cy=(b.minY+b.maxY)/2,cz=(b.minZ+b.maxZ)/2,hx=(b.maxX-b.minX)/2,hy=(b.maxY-b.minY)/2,hz=(b.maxZ-b.minZ)/2;double[] r=t.r;double x=t.x+r[0]*cx+r[1]*cy+r[2]*cz,y=t.y+r[3]*cx+r[4]*cy+r[5]*cz,z=t.z+r[6]*cx+r[7]*cy+r[8]*cz,dx=Math.abs(r[0])*hx+Math.abs(r[1])*hy+Math.abs(r[2])*hz,dy=Math.abs(r[3])*hx+Math.abs(r[4])*hy+Math.abs(r[5])*hz,dz=Math.abs(r[6])*hx+Math.abs(r[7])*hy+Math.abs(r[8])*hz;return new AxisAlignedBB(x-dx,y-dy,z-dz,x+dx,y+dy,z+dz);}
    private static AxisAlignedBB broad(OrientedBounds box){return new AxisAlignedBB(box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ);}
    public AxisAlignedBB worldBounds(double x,double y,double z,float yaw){bind();captureShapes();RigidTransform root=root(x,y,z,yaw);AxisAlignedBB result=null;for(int i=0;i<bodyBounds.length;i++){AxisAlignedBB b=bodyBounds[i];RigidTransform t=root.then(matrices[i]);AxisAlignedBB next=transformBounds(b,t);for(Shape shape:shapes.get(i))if(shape.coupler!=null)next=next.union(transformBounds(shape.box,t));result=result==null?next:result.union(next);}return result;}
    /** Current physical boxes for entity collision queries; no ownership changes. */
    public List<AxisAlignedBB> collisionBoxes(){
        bind();captureShapes();if(collisionMatrices==matrices&&collisionSource==craft.collision&&collisionX==craft.posX&&collisionY==craft.posY&&collisionZ==craft.posZ&&collisionYaw==craft.rotationYaw)return cachedCollision;
        List<AxisAlignedBB> result=new ArrayList<>();RigidTransform root=root();for(int i=0;i<shapes.size();i++){RigidTransform t=root.then(matrices[i]);for(Shape shape:shapes.get(i))result.add(transformBounds(shape.box,t));}
        collisionMatrices=matrices;collisionSource=craft.collision;collisionX=craft.posX;collisionY=craft.posY;collisionZ=craft.posZ;collisionYaw=craft.rotationYaw;return cachedCollision=Collections.unmodifiableList(result);
    }
    /** Check a geometry-only change in the existing body frame before publishing it. */
    public boolean permitsPose(VehicleWorld source,Map<BlockPos,? extends Number> desired){
        if(!active()||craft.world.isRemote)return true;if(VehicleArmCouplers.runtime()){boolean arm=false;for(BlockPos pos:desired.keySet())arm|=constrainsArm(pos);if(arm)return permitsArmPose(source,desired);}
        VehicleWorld probe=new VehicleWorld(craft.world,source.structure,source.couplerScope());
        for(Map.Entry<BlockPos,? extends Number> e:desired.entrySet()){TileEntity tile=probe.getTileEntity(e.getKey());double value=e.getValue().doubleValue();if(tile instanceof com.vandorlabs.tiles.TileEntityCanopy)((com.vandorlabs.tiles.TileEntityCanopy)tile).progress=(float)value;else if(tile instanceof com.vandorlabs.gear.GearTileEntity)((com.vandorlabs.gear.GearTileEntity)tile).captureProgress(value);else if(tile instanceof com.vandorlabs.tiles.TileEntityLandingGear)((com.vandorlabs.tiles.TileEntityLandingGear)tile).progress=(float)value;}
        return permits(probe,source.structure);
    }
    private boolean permitsArmPose(VehicleWorld view,Map<BlockPos,? extends Number> desired){
        captureShapes();List<List<Shape>> old=shapes;List<ShapeIndex> oldIndexes=shapeIndexes;int oldCount=shapeCount;AxisAlignedBB[] oldBounds=bodyBounds;RigidTransform[] before=matrices;
        try{collectShapes(view,view.structure,desired);RigidTransform[] next=general!=null&&pendingArmMotion!=null?pendingArmMotion.bodies:build(yaw,pitch,view,desired);terrain.clear();if(!safe(new Frame(yaw,pitch,next),root()))return false;
            RigidTransform worldRoot=root();for(int body=1;body<next.length;body++){if(Math.abs(before[body].x-next[body].x)+Math.abs(before[body].y-next[body].y)+Math.abs(before[body].z-next[body].z)<1e-10)continue;AxisAlignedBB local=bodyBounds[body];for(Shape shape:shapes.get(body))local=local.union(shape.box);AxisAlignedBB swept=transformBounds(local,worldRoot.then(before[body])).union(transformBounds(local,worldRoot.then(next[body]))).shrink(1e-6);if(!craft.world.isAreaLoaded(new BlockPos(swept.minX,swept.minY,swept.minZ),new BlockPos(swept.maxX,swept.maxY,swept.maxZ),false)||!craft.world.getCollisionBoxes(craft,swept).isEmpty())return false;}return true;
        }finally{shapes=old;shapeIndexes=oldIndexes;shapeCount=oldCount;bodyBounds=oldBounds;terrain.clear();}
    }
    public boolean permits(VehicleWorld view,VehicleStructure structure){
        if(!active())return true;captureShapes();List<List<Shape>> old=shapes;List<ShapeIndex> oldIndexes=shapeIndexes;int oldCount=shapeCount;AxisAlignedBB[] oldBounds=bodyBounds;
        try{collectShapes(view,structure);terrain.clear();return safe(new Frame(yaw,pitch,matrices),root());}finally{shapes=old;shapeIndexes=oldIndexes;shapeCount=oldCount;bodyBounds=oldBounds;terrain.clear();}
    }
    /** A cached reach bound encloses every intermediate hinge and root-yaw pose. */
    public double renderRadius(){
        bind();captureShapes();if(radiusSource==craft.collision&&radiusTopology==topologyId)return radius;
        double[] distance=new double[bodyBounds.length];double[][] anchor=new double[bodyBounds.length][3];anchor[0]=new double[]{pivotX,0,pivotZ};for(Joint j:joints){double[] parent=anchor[j.parent];double dx=j.px-parent[0],dy=j.py-parent[1],dz=j.pz-parent[2];distance[j.child]=distance[j.parent]+Math.sqrt(dx*dx+dy*dy+dz*dz);anchor[j.child]=new double[]{j.px,j.py,j.pz};}
        AxisAlignedBB[] visible=bodyBounds.clone();for(Map.Entry<BlockPos,Integer> cell:bodyAt.entrySet()){int body=cell.getValue();visible[body]=visible[body].union(new AxisAlignedBB(cell.getKey()));}
        double reach=0;for(int body=0;body<bodyBounds.length;body++){AxisAlignedBB b=visible[body];double[] at=anchor[body];double dx=Math.max(Math.abs(b.minX-at[0]),Math.abs(b.maxX-at[0])),dy=Math.max(Math.abs(b.minY-at[1]),Math.abs(b.maxY-at[1])),dz=Math.max(Math.abs(b.minZ-at[2]),Math.abs(b.maxZ-at[2]));reach=Math.max(reach,distance[body]+Math.sqrt(dx*dx+dy*dy+dz*dz));}
        radiusSource=craft.collision;radiusTopology=topologyId;return radius=reach+Math.hypot(pivotX-craft.structure.bounds.maxX/2,pivotZ-craft.structure.bounds.maxZ/2)+2;
    }
    public boolean aligned(){if(!active())return true;if(general!=null)for(int body=1;body<matrices.length;body++)if(matrices[body].angle()>.25)return false;for(int i=0;i<yaw.length;i++)if(Math.abs(yaw[i])>.25||Math.abs(pitch[i])>.25)return false;return true;}
    public void requireAligned(){if(!aligned())throw new IllegalArgumentException("Straighten articulated sections on level ground before parking, coupling or detaching");}
    public boolean parkable(){
        if(!active())return true;captureShapes();
        for(int i=0;i<yaw.length;i++)if(Math.abs(yaw[i])>5||Math.abs(pitch[i])>3)return false;
        // Bound accumulated drift down a long chain, not just each individual joint.
        for(int body=1;body<bodyBounds.length;body++){AxisAlignedBB box=bodyBounds[body];if(matrices[body].angle()>7.5)return false;for(int n=0;n<8;n++){double x=(n&1)==0?box.minX:box.maxX,y=(n&2)==0?box.minY:box.maxY,z=(n&4)==0?box.minZ:box.maxZ;double[] p=matrices[body].point(x,y,z);if((p[0]-x)*(p[0]-x)+(p[1]-y)*(p[1]-y)+(p[2]-z)*(p[2]-z)>.75*.75)return false;}}
        return true;
    }
    public void requireParkable(){if(!parkable())throw new IllegalArgumentException("Straighten trailers before parking (within 5 degrees yaw, 3 degrees pitch and 0.75 block of the grid)");}
    /** Arm parking solves integer body translations separately; angular straightening still applies. */
    public void requireArmParkable(){
        if(!active())return;captureShapes();
        for(int i=0;i<yaw.length;i++)if(Math.abs(yaw[i])>5||Math.abs(pitch[i])>3)throw new IllegalArgumentException("Straighten articulated sections before parking (within 5 degrees yaw and 3 degrees pitch)");
        for(int body=1;body<bodyBounds.length;body++)if(matrices[body].angle()>7.5)throw new IllegalArgumentException("Straighten articulated sections before parking (within 7.5 degrees of the grid)");
    }
    /** Retain the ordinary accumulated-drift limit relative to the solved integer arm translation. */
    public void requireArmBodyParkable(BlockPos carrier,long dx,long dy,long dz){
        int body=bodyAt(carrier);
        if(!active()){
            if(dx!=0||dy!=0||dz!=0)throw new IllegalArgumentException("Arm sections are not at their current native grid positions; use Safe Park");
            return;
        }
        captureShapes();AxisAlignedBB box=bodyBounds[body];RigidTransform transform=matrices[body];double[] r=transform.r;
        for(int n=0;n<8;n++){
            double x=(n&1)==0?box.minX:box.maxX,y=(n&2)==0?box.minY:box.maxY,z=(n&4)==0?box.minZ:box.maxZ;
            double ex=transform.x+r[0]*x+r[1]*y+r[2]*z-x-dx,ey=transform.y+r[3]*x+r[4]*y+r[5]*z-y-dy,ez=transform.z+r[6]*x+r[7]*y+r[8]*z-z-dz;
            if(ex*ex+ey*ey+ez*ez>.75*.75)throw new IllegalArgumentException("Align articulated sections within 0.75 block of their native arm positions before parking, or use Safe Park");
        }
    }
    public boolean canConfigure(BlockPos at,boolean value){if(value||!active())return true;
        if(VehicleArmCouplers.runtime()&&topology!=null)for(VehicleCouplerTopology.Link link:topology.links){VehicleArmCouplers.Head first=link.headA,second=link.headB;if(first==null||second==null)continue;VehicleArmCouplers.Head other=at.equals(first.legacyCell)?second:at.equals(second.legacyCell)?first:null;if(other==null||other.articulated)continue;if(first.address.arm!=null||second.address.arm!=null){VehicleArmCouplerRuntime candidate=general!=null?general:new VehicleArmCouplerRuntime(craft,topology);if(!candidate.canMakeRigid(topology.links.indexOf(link),matrices))return false;continue;}if(general!=null){RigidTransform a=matrices[bodyAt.getOrDefault(first.carrier,0)],b=matrices[bodyAt.getOrDefault(second.carrier,0)];double[] offset=a.inverse(b.x,b.y,b.z);RigidTransform relative=new RigidTransform(VehicleArmCouplerRuntime.relative(a.r,b.r),offset[0],offset[1],offset[2]);if(VehicleArmCouplerRuntime.distance(relative,RigidTransform.IDENTITY)>1e-7)return false;}}
        if(general!=null)return true;for(int i=0;i<joints.size();i++){Joint j=joints.get(i);if(at.equals(j.a)||at.equals(j.b)){TileEntity other=craft.view.getTileEntity(at.equals(j.a)?j.b:j.a);if(other instanceof TileCoupler&&((TileCoupler)other).articulation())return true;if(Math.abs(yaw[i])>.25||Math.abs(pitch[i])>.25)return false;}}return true;}
    public boolean begin(){if(!active())return false;captureShapes();stepWork=0;stepLimited=false;base=new Frame(yaw.clone(),pitch.clone(),matrices);baseRoot=root();baseX=craft.posX;baseY=craft.posY;baseZ=craft.posZ;baseYaw=craft.rotationYaw;terrain.clear();return true;}
    private double ground(double x,double y,double z){
        int bx=MathHelper.floor(x),bz=MathHelper.floor(z);if(!craft.world.isBlockLoaded(new BlockPos(bx,MathHelper.clamp((int)y,0,255),bz)))return Double.NaN;double best=Double.NEGATIVE_INFINITY;
        for(AxisAlignedBB box:obstacles(new AxisAlignedBB(x-.15,Math.max(0,y-3),z-.15,x+.15,Math.min(craft.world.getHeight(),y+.5),z+.15)))if(box.maxY<=y+.50001&&box.maxY>=y-3&&box.maxX>x-.15&&box.minX<x+.15&&box.maxZ>z-.15&&box.minZ<z+.15)best=Math.max(best,box.maxY);
        return best==Double.NEGATIVE_INFINITY?y-.04:best;
    }
    private List<AxisAlignedBB> obstacles(AxisAlignedBB area){Set<AxisAlignedBB> result=new HashSet<>();for(int x=MathHelper.floor(area.minX)>>3;x<=MathHelper.floor(area.maxX)>>3;x++)for(int y=MathHelper.floor(area.minY)>>3;y<=MathHelper.floor(area.maxY)>>3;y++)for(int z=MathHelper.floor(area.minZ)>>3;z<=MathHelper.floor(area.maxZ)>>3;z++){BlockPos key=new BlockPos(x,y,z);List<AxisAlignedBB> boxes=terrain.get(key);if(boxes==null){if(!spend(1024))return Collections.singletonList(area);boxes=craft.world.getCollisionBoxes(craft,new AxisAlignedBB(x*8,y*8,z*8,x*8+8,y*8+8,z*8+8).grow(1e-6));terrain.put(key,boxes);terrainQueries++;}for(AxisAlignedBB b:boxes)if(b.intersects(area))result.add(b);}return new ArrayList<>(result);}
    private Frame propose(RigidTransform newRoot){
        if(general!=null)return proposeGeneral(newRoot);
        if(!spend(joints.size()*16))return null;
        double[] ys=base.yaw.clone(),ps=base.pitch.clone();RigidTransform[] next=build(ys,ps);
        for(int i=0;i<joints.size();i++){
            Joint j=joints.get(i);RigidTransform parent=newRoot.then(next[j.parent]),oldBody=baseRoot.then(base.bodies[j.child]);double[] pivot=parent.point(j.px,j.py,j.pz),old=oldBody.point(j.axle[0],j.axle[1],j.axle[2]),neutral=parent.point(j.axle[0],j.axle[1],j.axle[2]);
            double targetY=craft.hover?old[1]+(neutral[1]-old[1])*.35:ground(old[0],old[1],old[2]);if(!Double.isFinite(targetY))return null;
            double[] target=parent.inverse(old[0],targetY,old[2]);double lx=j.axle[0]-j.px,ly=j.axle[1]-j.py,lz=j.axle[2]-j.pz;
            double desiredYaw;
            if(Math.hypot(lx,lz)<=.01){
                // A centered vertical axle has no horizontal direction. Use the previous
                // child heading rather than amplifying rounding noise from atan2(0,0).
                double ox=oldBody.r[0]*j.hx+oldBody.r[2]*j.hz,oy=oldBody.r[3]*j.hx+oldBody.r[5]*j.hz,oz=oldBody.r[6]*j.hx+oldBody.r[8]*j.hz;
                double hx=parent.r[0]*ox+parent.r[3]*oy+parent.r[6]*oz,hz=parent.r[2]*ox+parent.r[5]*oy+parent.r[8]*oz;
                desiredYaw=Math.hypot(hx,hz)<1e-9?base.yaw[i]:Math.toDegrees(Math.atan2(hz,hx)-Math.atan2(j.hz,j.hx));
            }else desiredYaw=Math.toDegrees(Math.atan2(target[2]-j.pz,target[0]-j.px)-Math.atan2(lz,lx));
            desiredYaw=MathHelper.wrapDegrees(desiredYaw);desiredYaw=approach(base.yaw[i],desiredYaw,4);
            double[] h=RigidTransform.rotation(0,1,0,-desiredYaw).vector(j.hx,0,j.hz),wh=parent.vector(h[0],h[1],h[2]),up=parent.vector(0,1,0);double length=Math.hypot(lx,lz),a=wh[1]*length+up[1]*ly,b=-wh[1]*ly+up[1]*length,r=Math.hypot(a,b);
            double desiredPitch=r<1e-9?base.pitch[i]:Math.toDegrees(Math.asin(MathHelper.clamp((targetY-pivot[1])/r,-1,1))-Math.atan2(a,b));desiredPitch=approach(base.pitch[i],MathHelper.wrapDegrees(desiredPitch),4);double[] limited=RigidTransform.limitedAngles(desiredYaw,desiredPitch,MAX_ANGLE);ys[i]=limited[0];ps[i]=limited[1];next[j.child]=dynamic(j)?build(ys,ps)[j.child]:next[j.parent].then(RigidTransform.joint(j.px,j.py,j.pz,j.hx,j.hz,ys[i],ps[i]));
        }
        Frame result=new Frame(ys,ps,next);if(safe(result,newRoot))return result;
        for(int i=joints.size()-1;i>=0;i--){if(stepLimited)return null;double ty=ys[i],tp=ps[i];ys[i]=base.yaw[i];ps[i]=base.pitch[i];Frame old=new Frame(ys,ps,build(ys,ps));if(safe(old,newRoot)){double lo=0,hi=1;for(int n=0;n<12;n++){double t=(lo+hi)/2;ys[i]=base.yaw[i]+(ty-base.yaw[i])*t;ps[i]=base.pitch[i]+(tp-base.pitch[i])*t;Frame trial=new Frame(ys,ps,build(ys,ps));if(safe(trial,newRoot))lo=t;else hi=t;}ys[i]=base.yaw[i]+(ty-base.yaw[i])*lo;ps[i]=base.pitch[i]+(tp-base.pitch[i])*lo;return new Frame(ys,ps,build(ys,ps));}ys[i]=ty;ps[i]=tp;}
        if(stepLimited)return null;Frame held=new Frame(base.yaw,base.pitch,base.bodies);return safe(held,newRoot)?held:null;
    }
    private static double approach(double old,double target,double step){return old+MathHelper.clamp(target-old,-step,step);}
    private boolean exempt(Shape a,Shape b){if(a.coupler==null||b.coupler==null)return false;if(general!=null)for(VehicleCouplerTopology.Link link:topology.links){BlockPos first=link.headA.legacyCell,second=link.headB.legacyCell;if(a.coupler.equals(first)&&b.coupler.equals(second)||a.coupler.equals(second)&&b.coupler.equals(first))return true;}for(Joint j:joints)if(a.coupler.equals(j.a)&&b.coupler.equals(j.b)||a.coupler.equals(j.b)&&b.coupler.equals(j.a))return true;return false;}
    private boolean safe(Frame frame,RigidTransform root){
        poseChecks++;boolean result=safeIndexed(frame,root);if(COMPARE_COLLISION&&!stepLimited&&result!=safeReference(frame,root))throw new IllegalStateException("Articulated collision broadphase disagrees with exact previous geometry");return result;
    }
    private boolean safeIndexed(Frame frame,RigidTransform root){
        if(!spend(shapeCount+shapes.size()*16))return false;
        CollisionPose pose=collisionPose;pose.reset(frame,root);
        for(int body=0;body<shapes.size();body++){
            AxisAlignedBB area=pose.bounds[body];if(area==null)continue;if(!craft.cruise.orbit()&&(area.minY<0||area.maxY>=craft.world.getHeight())||!craft.world.getWorldBorder().contains(new BlockPos(area.minX,area.minY,area.minZ))||!craft.world.getWorldBorder().contains(new BlockPos(area.maxX,area.maxY,area.maxZ)))return false;
            for(int x=MathHelper.floor(area.minX)>>4;x<=MathHelper.floor(area.maxX)>>4;x++)for(int z=MathHelper.floor(area.minZ)>>4;z<=MathHelper.floor(area.maxZ)>>4;z++)if(!craft.world.isBlockLoaded(new BlockPos(x*16,64,z*16)))return false;
            for(AxisAlignedBB obstacle:obstacles(area)){OrientedBounds terrainBox=new OrientedBounds(obstacle.minX,obstacle.minY,obstacle.minZ,obstacle.maxX,obstacle.maxY,obstacle.maxZ,RigidTransform.IDENTITY);if(intersects(shapeIndexes.get(body),inverseBounds(obstacle,pose.transforms[body]),pose,body,terrainBox,null)){if(TRACE_COLLISION)lastObstruction="terrain body="+body+" "+obstacle;return false;}}
        }
        for(int a=0;a<shapes.size();a++)for(int b=a+1;b<shapes.size();b++)if(pose.bounds[a]!=null&&pose.bounds[b]!=null&&pose.bounds[a].intersects(pose.bounds[b]))for(int n=0;n<shapes.get(a).size();n++){
            OrientedBounds box=pose.box(a,n);if(intersects(shapeIndexes.get(b),inverseBounds(broad(box),pose.transforms[b]),pose,b,box,shapes.get(a).get(n))){if(TRACE_COLLISION)lastObstruction="self bodies="+a+","+b;return false;}
        }
        return true;
    }
    private boolean safeReference(Frame frame,RigidTransform root){List<List<OrientedBounds>> boxes=new ArrayList<>();AxisAlignedBB[] bounds=new AxisAlignedBB[shapes.size()];
        for(int body=0;body<shapes.size();body++){
            List<OrientedBounds> posed=new ArrayList<>();RigidTransform t=root.then(frame.bodies[body]);for(Shape shape:shapes.get(body)){AxisAlignedBB b=shape.box;OrientedBounds box=new OrientedBounds(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ,t);posed.add(box);AxisAlignedBB broad=broad(box);bounds[body]=bounds[body]==null?broad:bounds[body].union(broad);}boxes.add(posed);
            AxisAlignedBB area=bounds[body];if(area==null)continue;if(!craft.cruise.orbit()&&(area.minY<0||area.maxY>=craft.world.getHeight())||!craft.world.getWorldBorder().contains(new BlockPos(area.minX,area.minY,area.minZ))||!craft.world.getWorldBorder().contains(new BlockPos(area.maxX,area.maxY,area.maxZ)))return false;
            for(int x=MathHelper.floor(area.minX)>>4;x<=MathHelper.floor(area.maxX)>>4;x++)for(int z=MathHelper.floor(area.minZ)>>4;z<=MathHelper.floor(area.maxZ)>>4;z++)if(!craft.world.isBlockLoaded(new BlockPos(x*16,64,z*16)))return false;
            for(AxisAlignedBB obstacle:obstacles(area)){OrientedBounds terrainBox=new OrientedBounds(obstacle.minX,obstacle.minY,obstacle.minZ,obstacle.maxX,obstacle.maxY,obstacle.maxZ,RigidTransform.IDENTITY);for(OrientedBounds box:posed)if(box.intersects(terrainBox))return false;}
        }
        for(int a=0;a<shapes.size();a++)for(int b=a+1;b<shapes.size();b++)if(bounds[a]!=null&&bounds[b]!=null&&bounds[a].intersects(bounds[b]))for(int i=0;i<boxes.get(a).size();i++)for(int n=0;n<boxes.get(b).size();n++)if(!exempt(shapes.get(a).get(i),shapes.get(b).get(n))&&boxes.get(a).get(i).intersects(boxes.get(b).get(n)))return false;
        return true;
    }
    public float turn(double x,double y,double z,float from,float change){
        if(base==null)begin();turnX=turnZ=0;turnYaw=from;if(Math.abs(change)<1e-7)return from;double px=pivotX,pz=pivotZ;double[] anchor=root(x,y,z,from).point(px,0,pz);
        int steps=Math.max(1,(int)Math.ceil(Math.abs(change)/.25));float accepted=from;
        for(int i=1;i<=steps;i++){float next=from+change*i/steps;double[] moved=root(x,y,z,next).point(px,0,pz);double dx=anchor[0]-moved[0],dz=anchor[2]-moved[2];if(propose(root(x+dx,y,z+dz,next))==null)break;accepted=next;turnX=dx;turnZ=dz;}turnYaw=accepted;return accepted;
    }
    public void applyTurn(){if(active()&&craft.rotationYaw==turnYaw&&(turnX!=0||turnZ!=0)){craft.setPosition(craft.posX+turnX,craft.posY,craft.posZ+turnZ);}turnX=turnZ=0;}
    public boolean loaded(double x,double y,double z,double dx,double dy,double dz,float yaw){AxisAlignedBB b=worldBounds(x+dx,y+dy,z+dz,yaw).grow(1);if(!craft.cruise.orbit()&&(b.minY<0||b.maxY>=craft.world.getHeight()))return false;if(!craft.world.getWorldBorder().contains(new BlockPos(b.minX,b.minY,b.minZ))||!craft.world.getWorldBorder().contains(new BlockPos(b.maxX,b.maxY,b.maxZ)))return false;for(int cx=MathHelper.floor(b.minX)>>4;cx<=MathHelper.floor(b.maxX)>>4;cx++)for(int cz=MathHelper.floor(b.minZ)>>4;cz<=MathHelper.floor(b.maxZ)>>4;cz++)if(!craft.world.isBlockLoaded(new BlockPos(cx*16,64,cz*16)))return false;return true;}
    public double clip(double x,double y,double z,double amount,int axis,float yaw){
        if(base==null)begin();if(amount==0)return 0;
        double angle=Math.toRadians(yaw),cos=Math.cos(angle),sin=Math.sin(angle),px=craft.structure.bounds.maxX/2,pz=craft.structure.bounds.maxZ/2;
        for(Shape shape:shapes.get(0)){VehicleCollision.OrientedBox box=new VehicleCollision.OrientedBox(shape.box,px,pz,cos,sin);AxisAlignedBB query=box.broad.offset(x,y,z).expand(axis==0?amount:0,axis==1?amount:0,axis==2?amount:0);for(AxisAlignedBB obstacle:obstacles(query)){double was=amount;amount=box.clip(obstacle.offset(-x,-y,-z),amount,axis);if(TRACE_COLLISION&&was!=amount)lastObstruction="root clip axis="+axis+" obstacle="+obstacle;}}
        if(Math.abs(amount)<1e-8)return 0;int steps=Math.max(1,(int)Math.ceil(Math.abs(amount)/.04));double accepted=0;
        for(int n=1;n<=steps;n++){double next=amount*n/steps;if(propose(root(x+(axis==0?next:0),y+(axis==1?next:0),z+(axis==2?next:0),yaw))==null){double lo=accepted,hi=next;for(int i=0;i<14;i++){double mid=(lo+hi)/2;if(propose(root(x+(axis==0?mid:0),y+(axis==1?mid:0),z+(axis==2?mid:0),yaw))!=null)lo=mid;else hi=mid;}return lo;}accepted=next;}return amount;
    }
    public void end(){
        if(base==null)return;if(general!=null){endGeneral();return;}Frame accepted=stepLimited?null:propose(root());double targetX=craft.posX,targetY=craft.posY,targetZ=craft.posZ;float targetYaw=craft.rotationYaw;
        if(accepted==null){craft.rotationYaw=baseYaw;craft.setPosition(baseX,baseY,baseZ);craft.motionX=craft.motionY=craft.motionZ=0;craft.driveSpeed=0;}
        else{
            double distance=0;RigidTransform endRoot=root();
            for(int body=0;body<bodyBounds.length;body++){AxisAlignedBB box=bodyBounds[body];RigidTransform before=baseRoot.then(base.bodies[body]),after=endRoot.then(accepted.bodies[body]);for(int n=0;n<8;n++){double x=(n&1)==0?box.minX:box.maxX,y=(n&2)==0?box.minY:box.maxY,z=(n&4)==0?box.minZ:box.maxZ;double[] p=before.point(x,y,z),q=after.point(x,y,z);distance=Math.max(distance,Math.sqrt((p[0]-q[0])*(p[0]-q[0])+(p[1]-q[1])*(p[1]-q[1])+(p[2]-q[2])*(p[2]-q[2])));}}
            int steps=Math.max(1,(int)Math.ceil(distance/.025));Frame last=base;double fraction=0;
            for(int n=1;n<=steps;n++){double t=(double)n/steps;double[] y=new double[yaw.length],p=new double[pitch.length];for(int i=0;i<y.length;i++){y[i]=base.yaw[i]+(accepted.yaw[i]-base.yaw[i])*t;p[i]=base.pitch[i]+(accepted.pitch[i]-base.pitch[i])*t;}Frame trial=new Frame(y,p,build(y,p));RigidTransform r=root(baseX+(targetX-baseX)*t,baseY+(targetY-baseY)*t,baseZ+(targetZ-baseZ)*t,baseYaw+MathHelper.wrapDegrees(targetYaw-baseYaw)*(float)t);if(!safe(trial,r))break;last=trial;fraction=t;}
            // A leveling endpoint may be clear while its intermediate rotation
            // dips a following section into the ground. Allow a clear upward
            // vertical translation with the existing pose first; level once it
            // has room. Simultaneous turns retain their original swept path.
            if(craft.hover&&targetY>baseY&&Math.abs(targetX-baseX)<1e-9&&Math.abs(targetZ-baseZ)<1e-9&&Math.abs(MathHelper.wrapDegrees(targetYaw-baseYaw))<1e-6&&fraction<1&&!stepLimited){
                double heldFraction=0;
                for(int n=1;n<=steps;n++){double t=(double)n/steps;RigidTransform r=root(baseX+(targetX-baseX)*t,baseY+(targetY-baseY)*t,baseZ+(targetZ-baseZ)*t,baseYaw+MathHelper.wrapDegrees(targetYaw-baseYaw)*(float)t);if(!safe(base,r))break;heldFraction=t;}
                if(heldFraction>fraction){last=base;fraction=heldFraction;}
            }
            yaw=last.yaw;pitch=last.pitch;matrices=last.bodies;visualMatrices=null;craft.rotationYaw=baseYaw+MathHelper.wrapDegrees(targetYaw-baseYaw)*(float)fraction;craft.setPosition(baseX+(targetX-baseX)*fraction,baseY+(targetY-baseY)*fraction,baseZ+(targetZ-baseZ)*fraction);if(fraction<1){craft.motionX=craft.motionY=craft.motionZ=0;craft.driveSpeed=0;}
        }
        base=null;terrain.clear();
    }
    public void clientTick(){if(!active()||craft.transferInProgress)return;if(general!=null){previousGeneral=matrices.clone();craft.applyPendingGeneralPose();return;}previousYaw=yaw.clone();previousPitch=pitch.clone();if(remoteTicks>0){for(int i=0;i<yaw.length;i++){yaw[i]+=(targetYaw[i]-yaw[i])/remoteTicks;pitch[i]+=(targetPitch[i]-pitch[i])/remoteTicks;}remoteTicks--;matrices=build(yaw,pitch);}visualMatrices=null;}
    public int jointCount(){bind();return joints.size();}
    public double jointYaw(int joint){bind();return yaw[joint];}
    public double jointPitch(int joint){bind();return pitch[joint];}
    public boolean validPose(){if(!active())return true;captureShapes();terrain.clear();try{return safe(new Frame(yaw,pitch,matrices),root());}finally{terrain.clear();}}
    public short[] network(){if(!active())return new short[0];short[] result=new short[yaw.length*2];for(int i=0;i<yaw.length;i++){result[i*2]=(short)Math.round(yaw[i]*100);result[i*2+1]=(short)Math.round(pitch[i]*100);}return result;}
    public long topologyId(){bind();return topologyId;}
    public void receive(long token,short[] data,boolean local){bind();if(general!=null)return;if(!active()||token!=topologyId||data.length!=yaw.length*2){pendingNetwork=data.clone();pendingTopology=token;return;}if(local)applyNetwork(data);else{boolean changed=false;for(int i=0;i<yaw.length;i++){double[] limited=RigidTransform.limitedAngles(data[i*2]/100D,data[i*2+1]/100D,MAX_ANGLE);changed|=targetYaw[i]!=limited[0]||targetPitch[i]!=limited[1];targetYaw[i]=limited[0];targetPitch[i]=limited[1];}if(changed)remoteTicks=3;}}
    private void applyNetwork(short[] data){for(int i=0;i<yaw.length;i++){double[] angle=RigidTransform.limitedAngles(data[i*2]/100D,data[i*2+1]/100D,MAX_ANGLE);yaw[i]=angle[0];pitch[i]=angle[1];}matrices=build(yaw,pitch);visualMatrices=null;}
    public void write(NBTTagCompound tag){if(craft.structure==null&&retained!=null){tag.setTag("CouplerJointPose",retained.copy());return;}if(!active()){tag.removeTag("CouplerJointPose");return;}reconcileControlEnvelope();if(general!=null){tag.removeTag("CouplerJointPose");return;}NBTTagCompound saved=new NBTTagCompound();saved.setInteger("Version",1);NBTTagList list=new NBTTagList();for(int i=0;i<joints.size();i++)if(Math.abs(yaw[i])+Math.abs(pitch[i])>1e-8){Joint j=joints.get(i);NBTTagCompound n=new NBTTagCompound();n.setLong("A",j.a.toLong());n.setLong("B",j.b.toLong());n.setDouble("Yaw",yaw[i]);n.setDouble("Pitch",pitch[i]);list.appendTag(n);}saved.setTag("Joints",list);if(list.tagCount()>0)tag.setTag("CouplerJointPose",saved);else tag.removeTag("CouplerJointPose");}
    /** Re-root joint angles; small residual tilts require a separately checked settling sweep. */
    NBTTagCompound splitPose(EntityGroundVehicle source,BlockPos origin){
        bind();NBTTagCompound out=new NBTTagCompound(),saved=new NBTTagCompound();NBTTagList rows=new NBTTagList();saved.setInteger("Version",1);
        for(Joint joint:joints){RigidTransform a=source.articulation.body(source.articulation.bodyAt((joint.parentHead==null?joint.a:joint.parentHead.carrier).add(origin)),1),b=source.articulation.body(source.articulation.bodyAt((joint.childHead==null?joint.b:joint.childHead.carrier).add(origin)),1);double[] r=new double[9];for(int i=0;i<3;i++)for(int j=0;j<3;j++)for(int k=0;k<3;k++)r[i*3+j]+=a.r[k*3+i]*b.r[k*3+j];
            double p=Math.toDegrees(Math.atan2(r[3]*joint.hx+r[5]*joint.hz,r[4]));RigidTransform tilt=RigidTransform.rotation(-joint.hz,0,joint.hx,p);double r0=0,r6=0;for(int k=0;k<3;k++){r0+=r[k]*tilt.r[k];r6+=r[6+k]*tilt.r[k];}double y=Math.toDegrees(Math.atan2(r6,r0));RigidTransform test=RigidTransform.joint(0,0,0,joint.hx,joint.hz,y,p);double trace=0;for(int i=0;i<9;i++)trace+=test.r[i]*r[i];VehicleCouplingPlan.require(Math.toDegrees(Math.acos(MathHelper.clamp((trace-1)/2,-1,1)))<=3,"Level the detached driver's segment before separating this tilted joint");
            if(Math.abs(y)+Math.abs(p)>1e-8){NBTTagCompound row=new NBTTagCompound();row.setLong("A",joint.a.toLong());row.setLong("B",joint.b.toLong());row.setDouble("Yaw",y);row.setDouble("Pitch",p);rows.appendTag(row);}
        }
        saved.setTag("Joints",rows);if(rows.tagCount()>0)out.setTag("CouplerJointPose",saved);return out;
    }
    /** A small suspension tilt may settle into a new vehicle frame, with the full swept hull checked. */
    void alignSplit(EntityGroundVehicle target,BlockPos origin,BlockPos head){alignSplit(target,origin,head,null);}
    void alignSplit(EntityGroundVehicle target,BlockPos origin,VehicleArmCouplerReleaseContact contact){if(contact==null)throw new IllegalArgumentException("Missing captured release contact");alignSplit(target,origin,null,contact);}
    private void alignSplit(EntityGroundVehicle target,BlockPos origin,BlockPos head,VehicleArmCouplerReleaseContact contact){
        bind();captureShapes();VehicleCouplingPlan.require(base==null,"Finish vehicle movement before separating");
        Frame savedBase=base;int savedWork=stepWork;boolean savedLimited=stepLimited;RigidTransform[] start=new RigidTransform[matrices.length];RigidTransform oldRoot=root();for(int i=0;i<start.length;i++)start[i]=oldRoot.then(matrices[i]);
        Map<Integer,Integer> moved=new HashMap<>();for(VehicleStructure.Cell cell:target.structure.cells)moved.put(bodyAt(cell.pos.add(origin)),target.articulation.bodyAt(cell.pos));
        BlockPos other=null;double[] away;
        if(contact==null){other=head.offset(craft.structure.at(head).state.getValue(BlockCoupler.FACING));BlockPos fixed=moved.containsKey(bodyAt(head))?other:head;EnumFacing face=craft.structure.at(fixed).state.getValue(BlockCoupler.FACING);away=start[bodyAt(fixed)].vector(face.getFrontOffsetX(),face.getFrontOffsetY(),face.getFrontOffsetZ());}
        else{VehicleCouplingPlan.require(bodyAt(contact.firstCarrier)==contact.firstBody&&bodyAt(contact.secondCarrier)==contact.secondBody,"Captured release body mapping changed");boolean first=moved.containsKey(contact.firstBody),second=moved.containsKey(contact.secondBody);VehicleCouplingPlan.require(first!=second,"Released section must contain exactly one contact body");away=first?new double[]{contact.secondNx,contact.secondNy,contact.secondNz}:new double[]{contact.nx,contact.ny,contact.nz};}
        double x=target.posX,y=target.posY,z=target.posZ;
        base=new Frame(yaw,pitch,matrices);stepWork=0;stepLimited=false;terrain.clear();
        try{
            VehicleCouplingPlan.require(safe(new Frame(yaw,pitch,start),RigidTransform.IDENTITY),"Clear the vehicle's existing terrain collision before separating");
            for(int attempt=0;attempt<=4&&!stepLimited;attempt++){
                double nudge=attempt*.1;target.setPosition(x+away[0]*nudge,y+away[1]*nudge,z+away[2]*nudge);RigidTransform[] end=splitWorldFrames(target,origin,start,moved);double lift=0;
                for(int body:moved.keySet()){double angle=rotationDistance(start[body],end[body]);VehicleCouplingPlan.require(angle<=Math.toRadians(3)+1e-7,"Level the detached driver's segment before separating");lift=Math.max(lift,angle*shapeRadius(body)-(end[body].y-start[body].y));}
                if(lift>1e-7){target.setPosition(target.posX,target.posY+lift+1e-5,target.posZ);end=splitWorldFrames(target,origin,start,moved);}
                boolean bounded=true;double distance=0;for(int body:moved.keySet()){
                    double dx=end[body].x-start[body].x,dy=end[body].y-start[body].y,dz=end[body].z-start[body].z;distance=Math.max(distance,Math.sqrt(dx*dx+dy*dy+dz*dz)+rotationDistance(start[body],end[body])*shapeRadius(body));
                    for(Shape shape:shapes.get(body))for(int corner=0;corner<8;corner++){AxisAlignedBB b=shape.box;double px=(corner&1)==0?b.minX:b.maxX,py=(corner&2)==0?b.minY:b.maxY,pz=(corner&4)==0?b.minZ:b.maxZ;double[] a=start[body].point(px,py,pz),v=end[body].point(px,py,pz);double ddx=a[0]-v[0],ddy=a[1]-v[1],ddz=a[2]-v[2];if(ddx*ddx+ddy*ddy+ddz*ddz>.75*.75)bounded=false;}
                }
                if(!bounded||distance>6.4)continue;boolean clear=true;int steps=Math.max(1,(int)Math.ceil(distance/.025));
                for(int step=1;step<=steps;step++){double t=(double)step/steps;RigidTransform[] trial=start.clone();for(int body:moved.keySet())trial[body]=between(start[body],end[body],t);if(!safe(new Frame(yaw,pitch,trial),RigidTransform.IDENTITY)){clear=false;break;}}
                if(clear&&(contact==null?splitHeadsClear(end,head,other):splitHeadsClear(end,contact))){target.hoverTarget=target.posY;return;}
            }
            throw new IllegalArgumentException("Clear space around the detached section before separating; its small leveling motion is blocked");
        }finally{base=savedBase;stepWork=savedWork;stepLimited=savedLimited;terrain.clear();}
    }
    private RigidTransform[] splitWorldFrames(EntityGroundVehicle target,BlockPos origin,RigidTransform[] start,Map<Integer,Integer> moved){RigidTransform[] result=start.clone();RigidTransform root=target.articulation.root();for(Map.Entry<Integer,Integer> e:moved.entrySet())result[e.getKey()]=root.then(target.articulation.body(e.getValue(),1)).then(RigidTransform.translation(-origin.getX(),-origin.getY(),-origin.getZ()));return result;}
    private double shapeRadius(int body){double radius=0;for(Shape shape:shapes.get(body)){AxisAlignedBB b=shape.box;double x=Math.max(Math.abs(b.minX),Math.abs(b.maxX)),y=Math.max(Math.abs(b.minY),Math.abs(b.maxY)),z=Math.max(Math.abs(b.minZ),Math.abs(b.maxZ));radius=Math.max(radius,Math.sqrt(x*x+y*y+z*z));}return radius;}
    private boolean splitHeadsClear(RigidTransform[] frame,BlockPos a,BlockPos b){int first=bodyAt(a),second=bodyAt(b);for(Shape one:shapes.get(first))if(a.equals(one.coupler))for(Shape two:shapes.get(second))if(b.equals(two.coupler)){if(!spend(8))return false;AxisAlignedBB p=one.box,q=two.box;if(new OrientedBounds(p.minX,p.minY,p.minZ,p.maxX,p.maxY,p.maxZ,frame[first]).intersects(new OrientedBounds(q.minX,q.minY,q.minZ,q.maxX,q.maxY,q.maxZ,frame[second])))return false;}return true;}
    private boolean splitHeadsClear(RigidTransform[] frame,VehicleArmCouplerReleaseContact contact){boolean first=false,second=false;for(Shape one:shapes.get(contact.firstBody))if(contact.firstAlias.equals(one.coupler)){first=true;for(Shape two:shapes.get(contact.secondBody))if(contact.secondAlias.equals(two.coupler)){second=true;if(!spend(8))return false;AxisAlignedBB p=one.box,q=two.box;if(new OrientedBounds(p.minX,p.minY,p.minZ,p.maxX,p.maxY,p.maxZ,frame[contact.firstBody]).intersects(new OrientedBounds(q.minX,q.minY,q.minZ,q.maxX,q.maxY,q.maxZ,frame[contact.secondBody])))return false;}}return first&&second;}
    private static double rotationDistance(RigidTransform a,RigidTransform b){double trace=0;for(int i=0;i<9;i++)trace+=a.r[i]*b.r[i];return Math.acos(MathHelper.clamp((trace-1)/2,-1,1));}
    private static RigidTransform between(RigidTransform a,RigidTransform b,double t){if(t>=1)return b;double angle=rotationDistance(a,b);RigidTransform rotation=a;if(angle>1e-8){double[] r=new double[9];for(int i=0;i<3;i++)for(int j=0;j<3;j++)for(int k=0;k<3;k++)r[i*3+j]+=a.r[k*3+i]*b.r[k*3+j];rotation=a.then(RigidTransform.rotation(r[7]-r[5],r[2]-r[6],r[3]-r[1],Math.toDegrees(angle)*t));}return new RigidTransform(rotation.r,a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t,a.z+(b.z-a.z)*t);}
    public void retain(NBTTagCompound tag){retained=tag.hasKey("CouplerJointPose",10)?tag.getCompoundTag("CouplerJointPose").copy():null;}
    public void read(NBTTagCompound tag){retain(tag);bind();if(general!=null&&tag.hasKey(VehicleBodyPoseFrame.NBT_KEY)){retained=null;return;}if(retained==null)return;if(retained.getInteger("Version")!=1)throw new IllegalArgumentException("Unknown articulated pose version");NBTTagList list=retained.getTagList("Joints",10);if(list.tagCount()>joints.size())throw new IllegalArgumentException("Articulated joint count changed");Set<String> seen=new HashSet<>();for(int n=0;n<list.tagCount();n++){NBTTagCompound data=list.getCompoundTagAt(n);BlockPos a=BlockPos.fromLong(data.getLong("A")),b=BlockPos.fromLong(data.getLong("B"));int found=-1;for(int i=0;i<joints.size();i++)if(joints.get(i).a.equals(a)&&joints.get(i).b.equals(b)||joints.get(i).a.equals(b)&&joints.get(i).b.equals(a)){found=i;break;}if(found<0||!seen.add(id(joints.get(found))))throw new IllegalArgumentException("Unknown or duplicate articulated joint");double y=data.getDouble("Yaw"),p=data.getDouble("Pitch");if(!Double.isFinite(y)||!Double.isFinite(p)||Math.abs(y)>MAX_ANGLE||Math.abs(p)>MAX_ANGLE||RigidTransform.joint(0,0,0,joints.get(found).hx,joints.get(found).hz,y,p).angle()>MAX_ANGLE+1e-6)throw new IllegalArgumentException("Invalid articulated joint angles");yaw[found]=y;pitch[found]=p;}matrices=build(yaw,pitch);if(general!=null){VehicleArmCouplerRuntime.Motion proof=general.solve(Collections.<BlockPos,Double>emptyMap(),matrices,false);if(proof==null)throw new IllegalArgumentException("Legacy joint pose conflicts with closed arm contacts");matrices=proof.bodies;Arrays.fill(yaw,0);Arrays.fill(pitch,0);}previousYaw=yaw.clone();previousPitch=pitch.clone();visualMatrices=null;retained=null;}
}
