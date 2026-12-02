package com.vandorlabs.client;

import java.util.*;
import com.vandorlabs.vehicle.VehicleStructure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.tileentity.*;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import org.lwjgl.opengl.GL11;

/** Shader-safe rigid wall sections. Retain immutable formats and bound total VBO bytes. */
final class VehicleOpaqueTileBatch {
    private static final long LIMIT=64L*1024*1024;
    private static final Map<VehicleOpaqueTileBatch,Integer> RETAINED=new LinkedHashMap<>(64,.75F,true);
    private static long retainedBytes;
    // Only the client render thread builds these meshes. Reuse native staging
    // buffers instead of allocating a direct ByteBuffer for every tile/relight.
    private static final BufferBuilder COMPONENT=new BufferBuilder(16384),JOINED=new BufferBuilder(65536);
    private final List<TileEntity> members;
    private final int[] lights,sampled,offsets,signatures;
    private final boolean[] perFaceLighting;
    private int[] records;private WallLightRecords lightRecords;
    private VertexBuffer buffer;
    private VertexFormat format;
    private boolean disabled,live,rebuildLighting;
    private long checkedFrame=-1;
    int builds,relights;
    final AxisAlignedBB bounds;
    VehicleOpaqueTileBatch(List<TileEntity> members){
        this.members=Collections.unmodifiableList(new ArrayList<>(members));lights=new int[members.size()];sampled=new int[members.size()];offsets=new int[members.size()+1];signatures=new int[members.size()];AxisAlignedBB box=null;
        perFaceLighting=new boolean[members.size()];
        for(int i=0;i<members.size();i++){
            TileEntity tile=members.get(i);
            perFaceLighting[i]=tile instanceof com.vandorlabs.tiles.TileEntityProgrammableLight||tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor;
            AxisAlignedBB next=tile.getRenderBoundingBox();box=box==null?next:box.union(next);
        }
        bounds=box;
    }
    static boolean eligible(TileEntity tile,TileEntitySpecialRenderer<?> renderer){
        if(light(tile,renderer)||doorCandidate(tile))return true;
        if(!VehicleOpaqueTileCache.eligible(tile,renderer))return false;
        return com.vandorlabs.blocks.PanelJoins.flatBar(tile.getWorld().getBlockState(tile.getPos()),tile.getWorld(),tile.getPos())==null;
    }
    /**
     * Full-size Programmable Lights use the same atlas fast path as walls. Their face and group
     * edges change with power and neighbours, so they carry a signature that forces a rebuild.
     */
    static volatile boolean batchLights=!Boolean.getBoolean("vandorlabs.vehicleLightBatchOff");
    static boolean light(TileEntity tile,TileEntitySpecialRenderer<?> renderer){
        return batchLights&&tile instanceof com.vandorlabs.tiles.TileEntityProgrammableLight&&(Object)renderer instanceof TEAnimatedScreenSelector
                &&tile.getBlockType().getClass()==com.vandorlabs.blocks.BlockProgrammableLight.class&&tile.hasFastRenderer()
                &&!((com.vandorlabs.tiles.TileEntityProgrammableLight)tile).fluids.any();
    }
    static volatile boolean batchDoors=!Boolean.getBoolean("vandorlabs.vehicleDoorBatchOff");
    /** Configurable Space Doors at rest, as native chunk baking accepts them, without see-through glass. */
    static boolean doorCandidate(TileEntity tile){
        return batchDoors&&tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor&&OpaqueDoorBatch.vehicleEligible((com.vandorlabs.tiles.TileEntitySpaceDoor)tile);
    }
    /** A door joins its batch's vertices only at rest; while it moves the batch draws live. */
    static boolean door(TileEntity tile){
        if(!doorCandidate(tile))return false;
        com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)tile;
        net.minecraft.block.state.IBlockState actual=doorState(door);
        return actual!=null&&TESlidingDoor.pose(door,actual)==(actual.getValue(com.vandorlabs.blocks.BlockVandorDoor.OPEN)?1F:0F);
    }
    private static net.minecraft.block.state.IBlockState doorState(com.vandorlabs.tiles.TileEntitySpaceDoor door){
        net.minecraft.block.state.IBlockState state=door.getWorld().getBlockState(door.getPos());
        if(!(state.getBlock() instanceof com.vandorlabs.blocks.BlockConfigurableSpaceDoor))return null;
        return state.getBlock().getActualState(state,door.getWorld(),door.getPos());
    }
    /** Door records are vanilla 28-byte block vertices; re-emit them so shaders fill their attributes. */
    private static void emitDoor(BufferBuilder buffer,int[] records,double x,double y,double z){
        boolean normals=buffer.getVertexFormat().hasNormal();
        for(int quad=0;quad+28<=records.length;quad+=28){
            float nx=0,ny=0,nz=0;
            if(normals){
                float x0=Float.intBitsToFloat(records[quad]),y0=Float.intBitsToFloat(records[quad+1]),z0=Float.intBitsToFloat(records[quad+2]);
                float ax=Float.intBitsToFloat(records[quad+7])-x0,ay=Float.intBitsToFloat(records[quad+8])-y0,az=Float.intBitsToFloat(records[quad+9])-z0;
                float bx=Float.intBitsToFloat(records[quad+14])-x0,by=Float.intBitsToFloat(records[quad+15])-y0,bz=Float.intBitsToFloat(records[quad+16])-z0;
                nx=ay*bz-az*by;ny=az*bx-ax*bz;nz=ax*by-ay*bx;float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
                if(length>1e-6F){nx/=length;ny/=length;nz/=length;}else{nx=0;ny=1;nz=0;}
            }
            for(int vertex=0;vertex<4;vertex++){
                int at=quad+vertex*7,color=records[at+3],light=records[at+6];
                buffer.pos(x+Float.intBitsToFloat(records[at]),y+Float.intBitsToFloat(records[at+1]),z+Float.intBitsToFloat(records[at+2]))
                        .color(color&255,color>>>8&255,color>>>16&255,color>>>24&255)
                        .tex(Float.intBitsToFloat(records[at+4]),Float.intBitsToFloat(records[at+5]))
                        .lightmap(light&65535,light>>>16);
                if(normals)buffer.normal(nx,ny,nz);
                buffer.endVertex();
            }
        }
    }
    /** Lights are lit from their neighbours, as their tile renderer lights them. */
    private static int sample(TileEntity tile){
        return tile instanceof com.vandorlabs.tiles.TileEntityProgrammableLight?TEAnimatedScreenSelector.neighborLight((com.vandorlabs.tiles.TileEntityAnimatedScreenSelector)tile):tile.getWorld().getCombinedLight(tile.getPos(),0);
    }
    private static int signature(TileEntity tile){
        if(tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor){
            com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)tile;net.minecraft.block.state.IBlockState actual=doorState(door);
            return actual==null?0:31*actual.hashCode()+com.vandorlabs.blocks.BlockConfigurableSpaceDoor.panelSide(door.getWorld(),door.getPos(),actual).ordinal();
        }
        if(!(tile instanceof com.vandorlabs.tiles.TileEntityProgrammableLight))return 0;
        com.vandorlabs.tiles.TileEntityProgrammableLight lamp=(com.vandorlabs.tiles.TileEntityProgrammableLight)tile;
        net.minecraft.block.state.IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        TEAnimatedScreenSelector.LightGroup group=TEAnimatedScreenSelector.lightGroup(lamp,state);
        net.minecraft.util.EnumFacing facing=state.getValue(com.vandorlabs.blocks.BlockAnimatedScreenSelector.FACING);
        int hash=lamp.activeFaceTexture().hashCode();
        hash=31*hash+Double.hashCode(group.left(tile.getPos()));hash=31*hash+Double.hashCode(group.right(tile.getPos()));
        hash=31*hash+Double.hashCode(group.top(tile.getPos()));hash=31*hash+Double.hashCode(group.bottom(tile.getPos()));
        hash=31*hash+TEAnimatedScreenSelector.lightVisibleFaces(lamp,facing);hash=31*hash+lamp.getMainTextureLayout();
        return 31*hash+facing.ordinal();
    }
    boolean ready(VehicleOpaqueTileCache ignored){
        boolean valid=buffer!=null&&format.equals(BlockSurfaceFormat.get());
        rebuildLighting=false;
        for(int i=0;i<members.size();i++){
            sampled[i]=sample(members.get(i));
            if(sampled[i]!=lights[i]){
                valid=false;
                // A uniform lightmap patch would overwrite emissive faces and other per-face light.
                rebuildLighting|=perFaceLighting[i];
            }
        }
        return valid;
    }
    /** Artwork changes need new vertices; light changes only patch the lightmap. */
    private boolean changed(){
        for(int i=0;i<members.size();i++)if(signature(members.get(i))!=signatures[i])return true;
        return false;
    }
    void draw(VehicleOpaqueTileCache cache,VehicleStructure structure,float partial){
        if(disabled||!OpenGlHelper.useVbo()||BlockSurfaceFormat.get().getNextOffset()>32&&!VehicleShaderContext.available()){individual(cache,structure,partial);return;}
        try{
            // Shader shadow and main passes draw the same batch each frame: check members once per frame.
            long frame=RenderGroundVehicle.renderFrame();
            if(frame!=checkedFrame||buffer==null||!format.equals(BlockSurfaceFormat.get())){
                checkedFrame=frame;live=false;
                for(TileEntity tile:members)if(!eligible(tile,TileEntityRendererDispatcher.instance.getRenderer(tile))||tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor&&!door(tile)){live=true;break;}
                if(!live){
                    if(changed())build(partial);
                    else if(!ready(cache)){if(buffer!=null&&records!=null&&lightRecords!=null&&!rebuildLighting&&format.equals(BlockSurfaceFormat.get()))relight();else build(partial);}
                }
            }
            if(live){delete();individual(cache,structure,partial);return;}
            RETAINED.get(this);
            Minecraft.getMinecraft().getTextureManager().bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.color(1,1,1,1);GlStateManager.disableLighting();GlStateManager.disableCull();GlStateManager.disableBlend();GlStateManager.depthMask(true);
            try{BlockMeshVbo.draw(buffer,format,BlockRenderLayer.SOLID);}finally{GlStateManager.enableCull();GlStateManager.enableLighting();}
        }catch(RuntimeException|LinkageError failure){delete();disabled=true;com.vandorlabs.vehicle.VehicleCompatibility.warn(members.get(0).getBlockType(),"opaque VBO section",failure);individual(cache,structure,partial);}
    }
    private void build(float partial){
        for(int i=0;i<members.size();i++){sampled[i]=sample(members.get(i));signatures[i]=signature(members.get(i));}
        delete();format=new VertexFormat(BlockSurfaceFormat.get());List<int[]> components=new ArrayList<>();int bytes=0,member=0;boolean joining=false;
        BlockRenderLayer previous=net.minecraftforge.client.MinecraftForgeClient.getRenderLayer();
        try{
            net.minecraftforge.client.ForgeHooksClient.setRenderLayer(BlockRenderLayer.SOLID);
            for(TileEntity tile:members){
                offsets[member++]=bytes/4;
                COMPONENT.begin(GL11.GL_QUADS,format);
                boolean context=false;
                try{
                    context=VehicleShaderContext.push(tile,COMPONENT);
                    @SuppressWarnings("unchecked") TileEntitySpecialRenderer<TileEntity> renderer=TileEntityRendererDispatcher.instance.getRenderer(tile);
                    if(tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor){
                        com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)tile;net.minecraft.block.state.IBlockState actual=doorState(door);
                        if(actual!=null){net.minecraft.util.math.BlockPos p=tile.getPos();boolean open=actual.getValue(com.vandorlabs.blocks.BlockVandorDoor.OPEN);
                            OpaqueDoorBatch.drawAll(door,actual,open?1F:0F,records->emitDoor(COMPONENT,records,p.getX(),p.getY(),p.getZ()));}
                    }else{
                        ProgrammableSolidRenderer.retained=true;
                        try{renderer.renderTileEntityFast(tile,tile.getPos().getX(),tile.getPos().getY(),tile.getPos().getZ(),partial,-1,1,COMPONENT);}
                        finally{ProgrammableSolidRenderer.retained=false;}
                    }
                }finally{if(context)VehicleShaderContext.pop(COMPONENT);COMPONENT.finishDrawing();COMPONENT.setTranslation(0,0,0);}
                int[] record=COMPONENT.getVertexState().getRawBuffer();bytes=Math.addExact(bytes,record.length*4);
                if(bytes>8*1024*1024)throw new IllegalStateException("Opaque section exceeds 8 MiB");components.add(record);
            }
            offsets[member]=bytes/4;
            JOINED.begin(GL11.GL_QUADS,format);joining=true;
            // OptiFine addVertexData rewrites component block/entity IDs. A raw
            // vertex-state merge preserves each tile's captured extended payload.
            records=BlockMeshVbo.mergeRetained(JOINED,components,format);JOINED.finishDrawing();joining=false;
            int retained=Math.multiplyExact(bytes,2);lightRecords=WallLightRecords.forFormat(format);
            while(!RETAINED.isEmpty()&&retainedBytes+retained>LIMIT)RETAINED.keySet().iterator().next().delete();
            buffer=new VertexBuffer(format);buffer.bufferData(JOINED.getByteBuffer());builds++;System.arraycopy(sampled,0,lights,0,lights.length);RETAINED.put(this,retained);retainedBytes+=retained;
        }finally{if(joining)JOINED.finishDrawing();net.minecraftforge.client.ForgeHooksClient.setRenderLayer(previous);}
    }
    private void relight(){
        lightRecords.update(records,offsets,lights,sampled);
        JOINED.begin(GL11.GL_QUADS,format);
        try{JOINED.setVertexState(JOINED.new State(records,new VertexFormat(format)));}finally{JOINED.finishDrawing();}
        buffer.bufferData(JOINED.getByteBuffer());System.arraycopy(sampled,0,lights,0,lights.length);relights++;
    }
    int[] recordCopy(){return records.clone();}
    private void individual(VehicleOpaqueTileCache cache,VehicleStructure structure,float partial){for(TileEntity tile:members){GlStateManager.pushMatrix();try{cache.draw(tile,TileEntityRendererDispatcher.instance.getRenderer(tile),structure,partial);}catch(RuntimeException|LinkageError failure){com.vandorlabs.vehicle.VehicleCompatibility.warn(tile.getBlockType(),"opaque tile fallback",failure);}finally{GlStateManager.popMatrix();}}}
    void delete(){records=null;lightRecords=null;if(buffer!=null){buffer.deleteGlBuffers();buffer=null;}Integer bytes=RETAINED.remove(this);if(bytes!=null)retainedBytes-=bytes;}
    int size(){return members.size();}
}
