package com.vandorlabs.client;

import com.vandorlabs.vehicle.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.*;
import net.minecraft.client.renderer.vertex.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;
import java.util.*;

/** Static geometry is uploaded once per layer; existing programmable tile renderers use local storage. */
public final class RenderGroundVehicle extends Render<EntityGroundVehicle> {
    private static final Map<EntityGroundVehicle,Regions> meshes=new HashMap<>();
    private static int generation;
    static boolean reuseTileOrder=true;
    static boolean batchOpaqueTiles=true;
    private static final Set<EntityGroundVehicle> drawn=Collections.newSetFromMap(new IdentityHashMap<>());
    private static int fallbackDraws,tileDraws;
    public static int tileDraws(){return tileDraws;}
    private static final long[] frameSamples=VehicleDiagnostics.ENABLED?new long[256]:null,meshSamples=VehicleDiagnostics.ENABLED?new long[256]:null,uploadSamples=VehicleDiagnostics.ENABLED?new long[256]:null;
    private static int frameCount,meshCount,uploadCount;private static long lastFrame;
    private static String percentile(String label,long[] samples,int count){if(count==0)return label+"=none";long[] sorted=Arrays.copyOf(samples,Math.min(count,samples.length));Arrays.sort(sorted);return label+"-us[p50/p95/p99]="+sorted[sorted.length/2]/1000+"/"+sorted[(sorted.length-1)*95/100]/1000+"/"+sorted[(sorted.length-1)*99/100]/1000;}
    private static final VehicleMeshUpload.Budget uploads=new VehicleMeshUpload.Budget();
    private static long uploadedBytes,uploadBatches,largeTranslucentUploads;
    public static String profile(){return !VehicleDiagnostics.ENABLED?"disabled":percentile("frame-interval",frameSamples,frameCount)+" "+percentile("mesh-work",meshSamples,meshCount)+" "+percentile("upload",uploadSamples,uploadCount)+" upload-bytes="+uploadedBytes+" upload-batches="+uploadBatches+" large-translucent="+largeTranslucentUploads;}
    public static int fallbackDraws(){return fallbackDraws;}
    private static long renderFrame;
    static long renderFrame(){return renderFrame;}
    public static void beginFrame(){renderFrame++;TECanopy.cleanup();if(VehicleDiagnostics.ENABLED){long now=System.nanoTime();if(lastFrame!=0 && !drawn.isEmpty())frameSamples[frameCount++%frameSamples.length]=now-lastFrame;lastFrame=now;}drawn.clear();fallbackDraws=tileDraws=0;buildNanos=2000000;buildCells=512;uploads.reset();}
    private static long buildNanos;private static int buildCells;
    public static void renderMissing(float partial) {
        if(VehicleRenderPass.shadow())return;
        Minecraft mc=Minecraft.getMinecraft();
        net.minecraft.entity.Entity camera=mc.getRenderViewEntity();
        if(mc.world==null || camera==null)return;
        net.minecraft.client.renderer.culling.Frustum frustum=new net.minecraft.client.renderer.culling.Frustum();
        frustum.setPosition(camera.lastTickPosX+(camera.posX-camera.lastTickPosX)*partial,camera.lastTickPosY+(camera.posY-camera.lastTickPosY)*partial,camera.lastTickPosZ+(camera.posZ-camera.lastTickPosZ)*partial);
        mc.entityRenderer.enableLightmap();
        for(EntityGroundVehicle craft:VehicleLookup.loaded(mc.world))
            if(!drawn.contains(craft) && frustum.isBoundingBoxInFrustum(craft.getRenderBoundingBox())){mc.getRenderManager().renderEntityStatic(craft,partial,false);fallbackDraws++;}
        mc.entityRenderer.disableLightmap();
    }
    private static final class Regions {
        VehicleStructure structure;
        VehicleStructure tileStructure;
        int tileRevision;long articulation;
        final List<TileDraw> tiles=new ArrayList<>(),opaque=new ArrayList<>(),glazing=new ArrayList<>();
        final List<TileEntity> liquids=new ArrayList<>();
        final List<VehicleStructure.Cell> wheels=new ArrayList<>();
        final VehicleOpaqueTileCache opaqueTiles=new VehicleOpaqueTileCache();
        final Map<BlockPos,VehicleOpaqueTileBatch> opaqueBatches=new LinkedHashMap<>();
        final List<TileDraw> unbatchedOpaque=new ArrayList<>();
        final Map<BlockPos,Mesh[]> sections=new LinkedHashMap<>();
        void delete(){for(Mesh[] pair:sections.values())for(Mesh mesh:pair)mesh.delete();sections.clear();opaqueTiles.delete();for(VehicleOpaqueTileBatch batch:opaqueBatches.values())batch.delete();opaqueBatches.clear();unbatchedOpaque.clear();tiles.clear();}
    }
    private static final class TileDraw {
        final TileEntity tile;final TileEntitySpecialRenderer<TileEntity> renderer;
        TileDraw(TileEntity tile,TileEntitySpecialRenderer<TileEntity> renderer){this.tile=tile;this.renderer=renderer;}
    }
    private static final class Mesh {
        final List<VertexBuffer> buffers=new ArrayList<>();final List<BlockRenderLayer> layers=new ArrayList<>();
        final Map<Integer,BufferBuilder.State> translucent=new HashMap<>();
        double sortedX=Double.NaN,sortedY,sortedZ;
        List<VehicleStructure.Cell> cells=Collections.emptyList(),builtCells;
        int generation,light,level,body;long lightBuilt;
        net.minecraft.util.math.AxisAlignedBB bounds;
        Build pending;
        VertexFormat format;
        void delete(){for(VertexBuffer b:buffers)b.deleteGlBuffers();buffers.clear();layers.clear();translucent.clear();sortedX=Double.NaN;if(pending!=null){pending.result.delete();pending=null;}}
    }
    private static final class Build {
        final Mesh result=new Mesh();final List<VehicleStructure.Cell> cells;
        final BufferBuilder component=new BufferBuilder(4096);
        final VertexFormat format=new VertexFormat(DefaultVertexFormats.BLOCK);
        final List<int[]> extendedComponents=new ArrayList<>();
        BufferBuilder builder;
        BufferBuilder.State translucentState;
        VehicleMeshUpload.Bounds scannedBounds;
        boolean finished,ready;
        int layer,cell,uploadOffset;
        Build(Mesh source,int light,int level){cells=source.cells;result.generation=generation;result.light=light;result.level=level;}
        void nextLayer(){builder=null;translucentState=null;scannedBounds=null;finished=ready=false;uploadOffset=cell=0;layer++;}
    }
    public static void reload(){VehiclePaintingRenderer.clear();generation++;for(Regions regions:meshes.values())regions.delete();meshes.clear();VehicleWheelMotion.clear();TELandingGear.clearWheelModels();}
    public static void cleanup(net.minecraft.world.World world){Iterator<Map.Entry<EntityGroundVehicle,Regions>> i=meshes.entrySet().iterator();while(i.hasNext()){Map.Entry<EntityGroundVehicle,Regions> e=i.next();if(e.getKey().isDead || e.getKey().world!=world){e.getValue().delete();i.remove();}}}
    private static boolean same(List<VehicleStructure.Cell> a,List<VehicleStructure.Cell> b) {
        if(a.size()!=b.size())return false;
        for(int n=0;n<a.size();n++) {
            VehicleStructure.Cell x=a.get(n),y=b.get(n);if(x==y)continue;
            if(!x.pos.equals(y.pos) || x.state!=y.state)return false;
            // Canopy geometry is emitted by its live renderer, never the baked hull mesh.
            if(x.state.getBlock() instanceof com.vandorlabs.blocks.BlockCanopy || x.state.getBlock() instanceof com.vandorlabs.blocks.BlockTelescopicLandingGear)continue;
            if(x.state.getBlock() instanceof com.vandorlabs.gear.GearBlock){if(!x.sameGearConfiguration(y))return false;continue;}
            if(x.state.getBlock() instanceof com.vandorlabs.blocks.BlockPilotSeat
                    && x.tileInteger("PilotHeight")!=y.tileInteger("PilotHeight"))return false;
            if(!(x.state.getBlock() instanceof com.vandorlabs.blocks.BlockPilotSeat) && !x.sameTileData(y))return false;
        }
        return true;
    }
    private Regions regions(EntityGroundVehicle e) {
        Regions regions=meshes.computeIfAbsent(e,k->new Regions());long articulated=e.articulation.active()?e.articulation.topologyId():0;if(regions.articulation!=articulated){regions.delete();regions.structure=regions.tileStructure=null;regions.articulation=articulated;}if(regions.structure==e.structure)return regions;
        if(regions.structure!=null && same(regions.structure.cells,e.structure.cells)){regions.structure=e.structure;return regions;}
        Map<BlockPos,List<VehicleStructure.Cell>[]> groups=new LinkedHashMap<>();
        regions.wheels.clear();
        Set<BlockPos> dirty=new HashSet<>();
        if(regions.structure!=null) {
            for(VehicleStructure.Cell cell:e.structure.cells) {
                VehicleStructure.Cell before=regions.structure.at(cell.pos);
                if(before==null || !same(Collections.singletonList(before),Collections.singletonList(cell)))
                    for(net.minecraft.util.EnumFacing side:net.minecraft.util.EnumFacing.values())dirty.add(section(e,cell.pos.offset(side)));
            }
        }
        if(regions.structure!=null)for(VehicleStructure.Cell cell:regions.structure.cells)if(e.structure.at(cell.pos)==null)
            for(net.minecraft.util.EnumFacing side:net.minecraft.util.EnumFacing.values())dirty.add(section(e,cell.pos.offset(side)));
        // TILE packets can mutate an existing tile without changing tileRevision;
        // adjacent non-tile edits also change wall contact geometry. Invalidate
        // the affected section meshes independently of tile-list membership.
        if(!dirty.isEmpty()){
            regions.opaqueTiles.delete();
            for(BlockPos changed:dirty){
                VehicleOpaqueTileBatch batch=regions.opaqueBatches.get(changed);if(batch!=null)batch.delete();
                int x=changed.getX()*8,y=(changed.getY()<0?changed.getY():changed.getY()&15)*8,z=changed.getZ()*8;
                DiagonalWallMeshCache.invalidate(e.view,x-1,y-1,z-1,x+8,y+8,z+8);
            }
        }
        for(VehicleStructure.Cell cell:e.structure.cells) {
            if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockWheel){if(cell.state.getValue(com.vandorlabs.blocks.BlockWheel.PART)==0)regions.wheels.add(cell);continue;}
            List<VehicleStructure.Cell>[] lists=groups.computeIfAbsent(section(e,cell.pos),k->new List[]{new ArrayList<>(),new ArrayList<>()});
            lists[cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockPropulsionLight || VehicleWorld.isMovingControl(cell.state.getBlock())?1:0].add(cell);
        }
        Iterator<Map.Entry<BlockPos,Mesh[]>> removed=regions.sections.entrySet().iterator();
        while(removed.hasNext()){Map.Entry<BlockPos,Mesh[]> entry=removed.next();if(!groups.containsKey(entry.getKey())){for(Mesh mesh:entry.getValue())mesh.delete();removed.remove();}}
        for(Map.Entry<BlockPos,List<VehicleStructure.Cell>[]> entry:groups.entrySet()) {
            Mesh[] pair=regions.sections.computeIfAbsent(entry.getKey(),k->{Mesh a=new Mesh(),b=new Mesh();a.body=b.body=k.getY()>>4;return new Mesh[]{a,b};});
            for(int n=0;n<2;n++)if(dirty.contains(entry.getKey()) || !same(pair[n].cells,entry.getValue()[n])) {
                pair[n].cells=entry.getValue()[n];pair[n].builtCells=null;
                if(pair[n].pending!=null){pair[n].pending.result.delete();pair[n].pending=null;}
            }
        }
        regions.structure=e.structure;return regions;
    }
    static void checkStorageMesh(EntityGroundVehicle craft){
        Regions regions=meshes.get(craft);
        if(regions==null || !regions.tiles.isEmpty() || regions.sections.values().stream()
                .flatMap(java.util.Arrays::stream).noneMatch(mesh->!mesh.buffers.isEmpty()))
            throw new IllegalStateException("Carried storage must use only its baked section mesh");
    }
    private static void tiles(EntityGroundVehicle craft,Regions regions){
        if(regions.tileStructure==craft.structure || regions.tileStructure!=null && regions.tileRevision==craft.view.tileRevision)return;
        for(VehicleOpaqueTileBatch batch:regions.opaqueBatches.values())batch.delete();regions.opaqueBatches.clear();regions.unbatchedOpaque.clear();
        regions.opaqueTiles.delete();regions.tiles.clear();regions.opaque.clear();regions.glazing.clear();regions.liquids.clear();
        for(TileEntity tile:craft.view.tiles.values()){
            com.vandorlabs.blocks.ContainedFluids fluid=com.vandorlabs.blocks.WaterloggedParts.data(tile);
            if(fluid!=null&&fluid.any())regions.liquids.add(tile);
            TileEntitySpecialRenderer<TileEntity> renderer=TileEntityRendererDispatcher.instance.getRenderer(tile);
            if(renderer==null || tile instanceof com.vandorlabs.tiles.TileEntityProgrammableStorage)continue;
            if(tile instanceof com.vandorlabs.tiles.TileEntityCanopy && !((com.vandorlabs.tiles.TileEntityCanopy)tile).draws())continue;
            // Block, slab and stair housings are part of the craft's block mesh, as HousingTileFilter
            // treats them in the world; contained fluids draw in the liquid pass below.
            if((Object)renderer instanceof TEAnimatedScreenSelector && (tile.getBlockType().getClass()==com.vandorlabs.blocks.BlockProgrammableBlock.class || tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableSlab
                    || tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableStairs))continue;
            TileDraw draw=new TileDraw(tile,renderer);regions.tiles.add(draw);
            (glassRamp(tile)?regions.glazing:regions.opaque).add(draw);
        }
        regions.opaque.sort(Comparator.comparing(draw->draw.tile.getPos()));
        Map<BlockPos,List<TileEntity>> batches=new LinkedHashMap<>();
        for(TileDraw draw:regions.opaque)if(VehicleOpaqueTileBatch.eligible(draw.tile,draw.renderer))batches.computeIfAbsent(section(craft,draw.tile.getPos()),key->new ArrayList<>()).add(draw.tile);else regions.unbatchedOpaque.add(draw);
        for(Map.Entry<BlockPos,List<TileEntity>> entry:batches.entrySet())regions.opaqueBatches.put(entry.getKey(),new VehicleOpaqueTileBatch(entry.getValue()));
        if(VehicleRenderProfile.enabled()){
            Map<String,Integer> reasons=new TreeMap<>();
            for(TileDraw draw:regions.tiles)if(draw.tile instanceof com.vandorlabs.tiles.TileEntityAnimatedScreenSelector||draw.tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor)reasons.merge((glassRamp(draw.tile)?"glazing/":"")+VehicleOpaqueTileCache.reason(draw.tile,draw.renderer),1,Integer::sum);
            System.out.println("[vandorlabs] vehicle-render screen and door batching "+reasons+" batches="+regions.opaqueBatches.size()+" unbatched-opaque="+regions.unbatchedOpaque.size());
        }
        regions.tileStructure=craft.structure;
        regions.tileRevision=craft.view.tileRevision;
    }
    private static BlockPos section(EntityGroundVehicle e,BlockPos p){int body=e.articulation.active()?e.articulation.bodyAt(p):0;return new BlockPos(p.getX()>>3,(p.getY()>>3)+(body<<4),p.getZ()>>3);}
    private static BlockPos section(BlockPos p){return new BlockPos(p.getX()>>3,p.getY()>>3,p.getZ()>>3);}
    public RenderGroundVehicle(RenderManager manager){super(manager);shadowSize=0;}
    @Override protected ResourceLocation getEntityTexture(EntityGroundVehicle e){return TextureMap.LOCATION_BLOCKS_TEXTURE;}
    @Override public boolean shouldRender(EntityGroundVehicle e,net.minecraft.client.renderer.culling.ICamera camera,double x,double y,double z){return e.structure==null || camera.isBoundingBoxInFrustum(e.getRenderBoundingBox());}
    private Mesh mesh(EntityGroundVehicle e,Mesh mesh,boolean propulsion) {
        int light=e.view.getCombinedLight(e.structure.seat,0),appearance=e.view.propulsionAppearance();
        // OptiFine mutates the global BLOCK format when shaders toggle. Never draw
        // old records with new pointers, even while a replacement build is pending.
        if(mesh.format!=null&&!mesh.format.equals(DefaultVertexFormats.BLOCK)||mesh.pending!=null&&!mesh.pending.format.equals(DefaultVertexFormats.BLOCK)){mesh.delete();mesh.format=null;mesh.builtCells=null;}
        // Driving through shade changes the seat light continuously. A light-only rebuild renders
        // every block again, so a built mesh keeps its light for a short while first.
        boolean lightCurrent=mesh.light==light||mesh.builtCells!=null&&System.nanoTime()-mesh.lightBuilt<RampRenderMeshes.VEHICLE_LIGHT_HOLD_NANOS&&mesh.pending==null;
        if(mesh.builtCells==mesh.cells && mesh.generation==generation && lightCurrent && (!propulsion || mesh.level==appearance))return mesh;
        if(mesh.pending==null) {
            if(buildCells<=0 || buildNanos<=0)return mesh;
            mesh.pending=new Build(mesh,light,appearance);
        }
        Build job=mesh.pending;
        while(job.layer<BlockRenderLayer.values().length) {
            BlockRenderLayer layer=BlockRenderLayer.values()[job.layer];
            if(!job.ready) {
                if(buildNanos<=0 || !job.finished && job.cell<job.cells.size() && buildCells<=0)break;
                long start=System.nanoTime();
                try { prepareLayer(e,job,layer,start+buildNanos); }
                finally {
                    net.minecraftforge.client.ForgeHooksClient.setRenderLayer(null);
                    long elapsed=System.nanoTime()-start;buildNanos-=elapsed;
                    if(VehicleDiagnostics.ENABLED)meshSamples[meshCount++%meshSamples.length]=elapsed;
                }
                if(!job.ready)break;
            }
            int total=Math.multiplyExact(job.builder.getVertexCount(),job.format.getNextOffset());
            if(total==0){job.nextLayer();continue;}
            boolean translucent=layer==BlockRenderLayer.TRANSLUCENT;
            int size=VehicleMeshUpload.nextBytes(total,job.uploadOffset,job.format.getNextOffset(),translucent);
            if(!uploads.allows(size,translucent))break;
            long start=System.nanoTime();
            VertexBuffer buffer=new VertexBuffer(job.format);
            try { buffer.bufferData(VehicleMeshUpload.slice(job.builder.getByteBuffer(),job.uploadOffset,size)); }
            catch(RuntimeException|LinkageError failure){buffer.deleteGlBuffers();throw failure;}
            finally {
                long elapsed=System.nanoTime()-start;uploads.submitted(size,elapsed);
                if(VehicleDiagnostics.ENABLED){uploadSamples[uploadCount++%uploadSamples.length]=elapsed;uploadedBytes+=size;uploadBatches++;if(translucent&&size>VehicleMeshUpload.BATCH_BYTES)largeTranslucentUploads++;}
            }
            if(translucent)job.result.translucent.put(job.result.buffers.size(),job.translucentState);
            job.result.buffers.add(buffer);job.result.layers.add(layer);job.uploadOffset+=size;
            if(job.uploadOffset==total)job.nextLayer();
        }
        if(job.layer==BlockRenderLayer.values().length) {
            mesh.pending=null;mesh.delete();mesh.buffers.addAll(job.result.buffers);mesh.layers.addAll(job.result.layers);mesh.translucent.putAll(job.result.translucent);
            mesh.builtCells=mesh.cells;mesh.generation=generation;mesh.light=job.result.light;mesh.level=job.result.level;mesh.lightBuilt=System.nanoTime();
            mesh.bounds=job.result.bounds;mesh.format=job.format;
        }
        return mesh;
    }
    /** CPU preparation yields independently of GPU admission; the previous mesh stays visible. */
    private static void prepareLayer(EntityGroundVehicle e,Build job,BlockRenderLayer layer,long deadline) {
        if(!job.finished) {
            net.minecraftforge.client.ForgeHooksClient.setRenderLayer(layer);
            if(job.builder==null){job.builder=new BufferBuilder(65536);job.builder.begin(GL11.GL_QUADS,job.format);}
            Minecraft mc=Minecraft.getMinecraft();
            while(job.cell<job.cells.size() && buildCells>0 && System.nanoTime()<deadline) {
                VehicleStructure.Cell cell=job.cells.get(job.cell++);buildCells--;
                job.component.begin(GL11.GL_QUADS,job.format);
                try {if(cell.state.getBlock().canRenderInLayer(cell.state,layer))mc.getBlockRendererDispatcher().renderBlock(e.view.getBlockState(cell.pos),cell.pos,e.view,job.component);}
                catch(RuntimeException | LinkageError error) {
                    VehicleCompatibility.warn(cell.state.getBlock(),"block model",error);job.component.finishDrawing();job.component.begin(GL11.GL_QUADS,job.format);
                    if(layer==BlockRenderLayer.SOLID)mc.getBlockRendererDispatcher().getBlockModelRenderer().renderModel(e.view,mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getMissingModel(),cell.state,cell.pos,job.component,false);
                }
                job.component.finishDrawing();if(job.component.getVertexCount()>0){int[] raw=job.component.getVertexState().getRawBuffer();if(job.format.getNextOffset()>28)job.extendedComponents.add(raw);else job.builder.addVertexData(raw);}
            }
            if(job.cell<job.cells.size() || System.nanoTime()>=deadline)return;
            if(!job.extendedComponents.isEmpty()){BlockMeshVbo.merge(job.builder,job.extendedComponents,job.format);job.extendedComponents.clear();}
            job.builder.finishDrawing();job.finished=true;job.scannedBounds=new VehicleMeshUpload.Bounds();
            if(layer==BlockRenderLayer.TRANSLUCENT)job.translucentState=job.builder.getVertexState();
        }
        int count=job.builder.getVertexCount(),position=0;
        for(int i=0;i<job.format.getElementCount();i++)if(job.format.getElement(i).getUsage()==VertexFormatElement.EnumUsage.POSITION){position=job.format.getOffset(i);break;}
        while(System.nanoTime()<deadline) {
            if(!job.scannedBounds.scan(job.builder.getByteBuffer(),count,job.format.getNextOffset(),position,1024))continue;
            if(count>0){VehicleMeshUpload.Bounds b=job.scannedBounds;net.minecraft.util.math.AxisAlignedBB bounds=new net.minecraft.util.math.AxisAlignedBB(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ);job.result.bounds=job.result.bounds==null?bounds:job.result.bounds.union(bounds);}
            job.ready=true;return;
        }
    }
    private static double posedDistance(EntityGroundVehicle e,BlockPos p,net.minecraft.util.math.Vec3d camera,float partial){
        if(!e.articulation.active())return p.distanceSq(camera.x,camera.y,camera.z);
        return camera.squareDistanceTo(e.articulation.point(new net.minecraft.util.math.Vec3d(p).addVector(.5,.5,.5),p,partial));
    }
    private static void tileCamera(EntityGroundVehicle e,int body,float partial,net.minecraft.util.math.Vec3d camera,Map<Integer,net.minecraft.util.math.Vec3d> cache,TileEntityRendererDispatcher dispatcher){
        net.minecraft.util.math.Vec3d local=body==0?camera:cache.get(body);if(local==null){double[] p=e.articulation.renderBody(body,partial).inverse(camera.x,camera.y,camera.z);local=new net.minecraft.util.math.Vec3d(p[0],p[1],p[2]);cache.put(body,local);}
        dispatcher.entityX=TileEntityRendererDispatcher.staticPlayerX=local.x;dispatcher.entityY=TileEntityRendererDispatcher.staticPlayerY=local.y;dispatcher.entityZ=TileEntityRendererDispatcher.staticPlayerZ=local.z;
    }
    private void sortTranslucent(Mesh mesh,double x,double y,double z) {
        if(mesh.translucent.isEmpty())return;
        if(!Double.isNaN(mesh.sortedX) && (x-mesh.sortedX)*(x-mesh.sortedX)+(y-mesh.sortedY)*(y-mesh.sortedY)+(z-mesh.sortedZ)*(z-mesh.sortedZ)<1)return;
        mesh.sortedX=x;mesh.sortedY=y;mesh.sortedZ=z;
        for(Map.Entry<Integer,BufferBuilder.State> entry:mesh.translucent.entrySet()) {
            BufferBuilder builder=new BufferBuilder(4096);builder.begin(GL11.GL_QUADS,mesh.format);
            builder.setVertexState(entry.getValue());builder.sortVertexData((float)x,(float)y,(float)z);builder.finishDrawing();
            mesh.buffers.get(entry.getKey()).bufferData(builder.getByteBuffer());
        }
    }
    @Override public void doRender(EntityGroundVehicle e,double x,double y,double z,float yaw,float partial) {
        if(e.structure==null)return;
        boolean shadowPass=VehicleRenderPass.shadow();long entityStarted=VehicleRenderProfile.start();
        // OptiFine renders entities into the shadow map before the main view.
        // A shadow draw cannot suppress the hidden-origin fallback for the pilot.
        if(!shadowPass)drawn.add(e);
        e.view.origin=new BlockPos(e.posX,e.posY,e.posZ);Regions regions=regions(e);List<Mesh> pair=new ArrayList<>();
        for(Mesh[] section:regions.sections.values()){pair.add(section[0]);pair.add(section[1]);}
        // Finish new/changed geometry before refreshing light on already visible regions.
        for(int pass=0;pass<2;pass++)for(Mesh[] section:regions.sections.values())for(int n=0;n<2;n++)
            if((section[n].builtCells!=section[n].cells)==(pass==0))mesh(e,section[n],n==1);
        VehiclePose pose=e.visualPose(partial);
        double cameraXWorld=e.lastTickPosX+(e.posX-e.lastTickPosX)*partial-x;
        double cameraYWorld=e.lastTickPosY+(e.posY-e.lastTickPosY)*partial-y;
        double cameraZWorld=e.lastTickPosZ+(e.posZ-e.lastTickPosZ)*partial-z;
        x=pose.x-cameraXWorld;y=pose.y-cameraYWorld;z=pose.z-cameraZWorld;
        float angle=pose.yaw;
        net.minecraft.util.math.Vec3d localCamera=pose.local(new net.minecraft.util.math.Vec3d(cameraXWorld,cameraYWorld,cameraZWorld),e.structure.bounds.maxX/2,e.structure.bounds.maxZ/2);
        for(Mesh mesh:pair){if(mesh.body==0)sortTranslucent(mesh,localCamera.x,localCamera.y,localCamera.z);else{double[] camera=e.articulation.renderBody(mesh.body,partial).inverse(localCamera.x,localCamera.y,localCamera.z);sortTranslucent(mesh,camera[0],camera[1],camera[2]);}}
        // Capture the camera planes before applying the craft's model transform.
        net.minecraft.client.renderer.culling.Frustum tileFrustum=new net.minecraft.client.renderer.culling.Frustum();
        tileFrustum.setPosition(cameraXWorld,cameraYWorld,cameraZWorld);
        pair.removeIf(mesh->mesh.bounds!=null && mesh.builtCells==mesh.cells && !tileFrustum.isBoundingBoxInFrustum(pose.world(e.articulation.localBounds(mesh.bounds,mesh.body,partial),e.structure.bounds.maxX/2,e.structure.bounds.maxZ/2)));
        GlStateManager.pushMatrix();GlStateManager.translate(x,y,z);GlStateManager.translate(e.structure.bounds.maxX/2,0,e.structure.bounds.maxZ/2);GlStateManager.rotate(-angle,0,1,0);if(pose.pitch!=0)GlStateManager.rotate(pose.pitch,-pose.facing.getFrontOffsetZ(),0,pose.facing.getFrontOffsetX());if(pose.bank!=0)GlStateManager.rotate(pose.bank,pose.facing.getFrontOffsetX(),0,pose.facing.getFrontOffsetZ());GlStateManager.translate(-e.structure.bounds.maxX/2,0,-e.structure.bounds.maxZ/2);GlStateManager.disableLighting();GlStateManager.enableTexture2D();bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.color(1,1,1,1);
        pair.sort(Comparator.comparingDouble((Mesh mesh)->mesh.cells.isEmpty()?0:-posedDistance(e,mesh.cells.get(0).pos,localCamera,partial)));
        long meshStarted=VehicleRenderProfile.start();
        for(BlockRenderLayer layer:BlockRenderLayer.values())for(Mesh mesh:pair)for(int i=0;i<mesh.buffers.size();i++) {
            if(mesh.layers.get(i)!=layer)continue;
            if(mesh.layers.get(i)==BlockRenderLayer.TRANSLUCENT){GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,0);GlStateManager.depthMask(false);}else {GlStateManager.disableBlend();GlStateManager.depthMask(true);}
            if(mesh.body==0)BlockMeshVbo.draw(mesh.buffers.get(i),mesh.format,layer);else{GlStateManager.pushMatrix();try{VehicleArticulationRender.apply(e,mesh.body,partial);BlockMeshVbo.draw(mesh.buffers.get(i),mesh.format,layer);}finally{GlStateManager.popMatrix();}}
        }
        VehicleRenderProfile.end("block-meshes",shadowPass,meshStarted);
        GlStateManager.depthMask(true);GlStateManager.disableBlend();GlStateManager.enableLighting();
        long fittingsStarted=VehicleRenderProfile.start();
        VehicleWheelRenderer.render(e,regions.wheels,partial);VehiclePaintingRenderer.render(e,partial);
        VehicleRenderProfile.end("wheels-and-paintings",shadowPass,fittingsStarted);
        // Each vehicle owns a separate World identity, isolating renderer adjacency and animation caches.
        TileEntityRendererDispatcher dispatcher=TileEntityRendererDispatcher.instance;
        double cameraX=dispatcher.entityX,cameraY=dispatcher.entityY,cameraZ=dispatcher.entityZ;
        double staticX=TileEntityRendererDispatcher.staticPlayerX,staticY=TileEntityRendererDispatcher.staticPlayerY,staticZ=TileEntityRendererDispatcher.staticPlayerZ;
        net.minecraft.world.World previousWorld=dispatcher.world;
        tiles(e,regions);
        // Glass never writes depth: draw opaque tile artwork first, then blend
        // glazing from the far side of the craft toward the local camera.
        // Opaque artwork has a stable order until tile membership changes. Only
        // transparent ramp faces need a camera-dependent sort each frame.
        List<TileDraw> orderedTiles=reuseTileOrder?regions.glazing:new ArrayList<>(regions.tiles);
        boolean batched=batchOpaqueTiles&&OpenGlHelper.useVbo();
        List<TileDraw> opaque=batched?regions.unbatchedOpaque:regions.opaque;
        int opaqueCount=reuseTileOrder?opaque.size():0;
        orderedTiles.sort((a,b)->{
            boolean glassA=glassRamp(a.tile),glassB=glassRamp(b.tile);
            if(glassA!=glassB)return glassA?1:-1;
            if(!glassA)return a.tile.getPos().compareTo(b.tile.getPos());
            int distance=Double.compare(posedDistance(e,b.tile.getPos(),localCamera,partial),posedDistance(e,a.tile.getPos(),localCamera,partial));
            return distance!=0?distance:a.tile.getPos().compareTo(b.tile.getPos());
        });
        List<TileDraw> canopyGlass=new ArrayList<>();
        Map<Integer,net.minecraft.util.math.Vec3d> bodyCameras=e.articulation.active()?new HashMap<>():null;
        try {
        dispatcher.world=e.view;dispatcher.entityX=localCamera.x;dispatcher.entityY=localCamera.y;dispatcher.entityZ=localCamera.z;
        TileEntityRendererDispatcher.staticPlayerX=localCamera.x;TileEntityRendererDispatcher.staticPlayerY=localCamera.y;TileEntityRendererDispatcher.staticPlayerZ=localCamera.z;
        if(batched&&reuseTileOrder)for(Map.Entry<BlockPos,VehicleOpaqueTileBatch> entry:regions.opaqueBatches.entrySet()){VehicleOpaqueTileBatch batch=entry.getValue();int body=entry.getKey().getY()>>4;if(batch.bounds!=null&&Double.isFinite(batch.bounds.minX)&&Double.isFinite(batch.bounds.maxX)&&Double.isFinite(batch.bounds.minY)&&Double.isFinite(batch.bounds.maxY)&&Double.isFinite(batch.bounds.minZ)&&Double.isFinite(batch.bounds.maxZ)&&!tileFrustum.isBoundingBoxInFrustum(pose.world(e.articulation.localBounds(batch.bounds,body,partial),e.structure.bounds.maxX/2,e.structure.bounds.maxZ/2)))continue;GlStateManager.pushMatrix();try{tileCamera(e,body,partial,localCamera,bodyCameras,dispatcher);VehicleArticulationRender.apply(e,body,partial);long batchStarted=VehicleRenderProfile.start();batch.draw(regions.opaqueTiles,e.structure,partial);VehicleRenderProfile.end("opaque-batches",shadowPass,batchStarted);tileDraws+=batch.size();}finally{GlStateManager.popMatrix();}}
        for(int tileIndex=0;tileIndex<opaqueCount+orderedTiles.size();tileIndex++) {
            TileDraw draw=tileIndex<opaqueCount?opaque.get(tileIndex):orderedTiles.get(tileIndex-opaqueCount);
            TileEntity tile=draw.tile;
            try {
                net.minecraft.util.math.AxisAlignedBB box=tile.getRenderBoundingBox();
                if(box!=null && Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                        && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ)
                        && !tileFrustum.isBoundingBoxInFrustum(pose.world(e.articulation.localBounds(box,e.articulation.bodyAt(tile.getPos()),partial),e.structure.bounds.maxX/2,e.structure.bounds.maxZ/2)))continue;
            }catch(RuntimeException | LinkageError error){VehicleCompatibility.warn(tile.getBlockType(),"tile visibility",error);}
            TileEntitySpecialRenderer<TileEntity> renderer=draw.renderer;
            if(renderer!=null){BlockPos p=tile.getPos();GlStateManager.pushMatrix();long tileStarted=VehicleRenderProfile.start();
                try{
                    tileCamera(e,e.articulation.bodyAt(p),partial,localCamera,bodyCameras,dispatcher);VehicleArticulationRender.apply(e,p,partial);
                    if((Object)renderer instanceof TECanopy){
                        canopyGlass.add(draw);
                        ((TECanopy)(Object)renderer).renderPass((com.vandorlabs.tiles.TileEntityCanopy)tile,p.getX(),p.getY(),p.getZ(),partial,-1,1,0);
                    }else regions.opaqueTiles.draw(tile,renderer,e.structure,partial);
                    tileDraws++;
                }
                catch(RuntimeException | LinkageError error){VehicleCompatibility.warn(tile.getBlockType(),"tile renderer",error);}
                finally{VehicleRenderProfile.end(tile.getClass(),shadowPass,tileStarted);GlStateManager.popMatrix();}
            }
        }
            // A later solid screen/wall must never overwrite canopy tint.
            canopyGlass.sort((a,b)->Double.compare(posedDistance(e,b.tile.getPos(),localCamera,partial),posedDistance(e,a.tile.getPos(),localCamera,partial)));
            for(TileDraw draw:canopyGlass){BlockPos p=draw.tile.getPos();GlStateManager.pushMatrix();long glassStarted=VehicleRenderProfile.start();
                try{tileCamera(e,e.articulation.bodyAt(p),partial,localCamera,bodyCameras,dispatcher);VehicleArticulationRender.apply(e,p,partial);((TECanopy)(Object)draw.renderer).renderPass((com.vandorlabs.tiles.TileEntityCanopy)draw.tile,p.getX(),p.getY(),p.getZ(),partial,-1,1,1);tileDraws++;}
                catch(RuntimeException | LinkageError error){VehicleCompatibility.warn(draw.tile.getBlockType(),"canopy glass renderer",error);}
                finally{VehicleRenderProfile.end("canopy-glass",shadowPass,glassStarted);GlStateManager.popMatrix();}
            }
            List<TileEntity> liquids=regions.liquids;
            liquids.sort((a,b)->Double.compare(posedDistance(e,b.getPos(),localCamera,partial),posedDistance(e,a.getPos(),localCamera,partial)));
            tileCamera(e,0,partial,localCamera,bodyCameras,dispatcher);
            GlStateManager.depthMask(false);long fluidStarted=VehicleRenderProfile.start();
            try{for(TileEntity tile:liquids){BlockPos p=tile.getPos();if(!e.articulation.active())WaterloggedRenderer.render(tile,p.getX(),p.getY(),p.getZ());else{GlStateManager.pushMatrix();try{VehicleArticulationRender.apply(e,p,partial);WaterloggedRenderer.render(tile,p.getX(),p.getY(),p.getZ());}finally{GlStateManager.popMatrix();}}}}
            finally{VehicleRenderProfile.end("contained-fluids",shadowPass,fluidStarted);GlStateManager.depthMask(true);}
        }finally{TileEntityRendererDispatcher.staticPlayerX=staticX;TileEntityRendererDispatcher.staticPlayerY=staticY;TileEntityRendererDispatcher.staticPlayerZ=staticZ;dispatcher.world=previousWorld;dispatcher.entityX=cameraX;dispatcher.entityY=cameraY;dispatcher.entityZ=cameraZ;}
        GlStateManager.color(1,1,1,1);GlStateManager.popMatrix();
        VehicleRenderProfile.end("whole-vehicle",shadowPass,entityStarted);
    }
    private static boolean glassRamp(TileEntity tile){
        return tile instanceof com.vandorlabs.tiles.TileEntityControlledRamp
                && com.vandorlabs.compat.RampMaterials.isFullGlass(((com.vandorlabs.tiles.TileEntityControlledRamp)tile).source);
    }
}
