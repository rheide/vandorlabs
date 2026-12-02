package com.vandorlabs.client;

import com.vandorlabs.blocks.*;
import com.vandorlabs.render.DoorLeafTransform;
import com.vandorlabs.render.SpaceDoorControlPanel;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.ForgeModContainer;
import org.lwjgl.opengl.GL11;
import java.nio.ByteBuffer;
import java.util.*;

/** Immutable item geometry, transformed into Forge's shared world buffer without GL calls. */
public final class OpaqueDoorBatch {
    private static final Map<Integer,Mesh> PANELS=new HashMap<>();
    private OpaqueDoorBatch() { }
    private static RenderItem checkedRenderer;
    private static boolean compatibleRenderer;
    /** CodeChicken's wrapper delegates ordinary immutable JSON models to vanilla. */
    static boolean compatible(RenderItem renderer){
        if(renderer==checkedRenderer)return compatibleRenderer;
        checkedRenderer=renderer;compatibleRenderer=renderer.getClass()==RenderItem.class;
        if(renderer.getClass().getName().equals("codechicken.lib.render.item.CCRenderItem")){
            try{
                java.lang.reflect.Field parent=renderer.getClass().getDeclaredField("parent");parent.setAccessible(true);
                Object delegate=parent.get(renderer);compatibleRenderer=delegate!=null && delegate.getClass()==RenderItem.class;
            }catch(ReflectiveOperationException | SecurityException ignored){compatibleRenderer=false;}
        }
        return compatibleRenderer;
    }
    static void clear(){PANELS.clear();}

    public static boolean available(TileEntitySpaceDoor tile) {
        // Forge's shared tile buffer uses the vanilla block format, which shaders replace.
        if (net.minecraftforge.fml.client.FMLClientHandler.instance().hasOptifine()
                || DefaultVertexFormats.BLOCK.getNextOffset()!=28) return false;
        return geometry(tile,false);
    }
    /**
     * The same immutable door geometry can be emitted into a chunk section: the chunk
     * builder converts it to whatever vertex format OptiFine or shaders select.
     */
    static boolean chunkEligible(TileEntitySpaceDoor tile) {
        // Translucent glass stays in the tile's pass-1 draw; only its opaque frame and leaf are baked.
        // Large Door anchors qualify through the same unjoined, upright conditions as the tile batch.
        return (tile.getClass()==TileEntitySpaceDoor.class||tile.getClass()==com.vandorlabs.tiles.TileEntityLargeProgrammableDoor.class)
                && !tile.hasCompanyGlass() && geometry(tile,!tile.opaqueGlass());
    }
    /** Vehicle batches have no translucent pass: only doors without see-through glass qualify. */
    static boolean vehicleEligible(TileEntitySpaceDoor tile) {
        return chunkEligible(tile)&&!(tile.hasGlass()&&!tile.opaqueGlass());
    }
    /** The whole door at a pose, as the tile batch draws it: both leaves of a Large Door. */
    static void drawAll(TileEntitySpaceDoor tile,IBlockState state,float progress,Sink sink) {
        if(tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor){
            for(int hand=0;hand<2;hand++)drawLeaf(tile,state.withProperty(BlockVandorDoor.HINGE,hand==0?BlockDoor.EnumHingePosition.RIGHT:BlockDoor.EnumHingePosition.LEFT),progress,0,0,0,sink,1.5,hand*1.5);
        }else drawLeaf(tile,state,progress,0,0,0,sink,1,0);
    }
    /** Diagnostic only: the first chunk-eligibility condition a door fails, or null. */
    static String chunkReason(TileEntitySpaceDoor tile) {
        if(tile.getClass()!=TileEntitySpaceDoor.class)return "class";
        if(tile.hasCompanyGlass())return "company-glass";
        if(tile.diagonalFrame())return "diagonal-frame";
        if(tile.securityMode()>0)return "security";
        if(tile.panelMode()==2)return "panel-mode-2";
        if(tile.hasGlass()&&tile.opaqueGlass())return "opaque-glass";
        if(tile.getFaceTexture()>=0)return "face-texture";
        if(!compatible(Minecraft.getMinecraft().getRenderItem()))return "item-renderer "+Minecraft.getMinecraft().getRenderItem().getClass().getName();
        if(!ForgeModContainer.allowEmissiveItems)return "emissive-items-off";
        if(com.vandorlabs.blocks.RenderFluidPresence.wet(tile))return "wet";
        IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        state=state.getBlock().getActualState(state,tile.getWorld(),tile.getPos());
        boolean paired=state.getValue(BlockConnectingDetailedDoor.PAIRED);
        boolean right=state.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.LEFT;
        for(int part=0;part<2;part++){
            DoorRenderModels.Entry entry=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,part));
            net.minecraft.client.renderer.block.model.IBakedModel model=FrameDoorModel.applies(tile.frameAppearance,part)?entry.framed(tile.frameAppearance,1):entry.model;
            if(mesh(tile,state,paired,right,part)!=null)continue;
            net.minecraft.client.renderer.block.model.ItemTransformVec3f transform=model.getItemCameraTransforms().getTransform(net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.NONE);
            if(!transform.equals(net.minecraft.client.renderer.block.model.ItemTransformVec3f.DEFAULT))return "part"+part+"-transform";
            if(!model.getOverrides().getOverrides().isEmpty())return "part"+part+"-overrides";
            DoorQuadPlan plan=entry.plan(model);
            if(plan==null)return "part"+part+"-no-plan";
            if(entry.stack.hasEffect())return "part"+part+"-effect";
            for(DoorQuadPlan.Segment segment:plan.segments)if(segment.shade)return "part"+part+"-shaded-quads";
            return "part"+part+"-mesh "+model.getClass().getSimpleName();
        }
        return null;
    }
    private static boolean geometry(TileEntitySpaceDoor tile,boolean translucentGlass) {
        if (tile.getWorld()==null || tile.diagonalFrame() || tile.securityMode()>0 || tile.panelMode()==2 || !tile.getWorld().isRemote || tile.hasGlass()&&!translucentGlass
                || tile.getFaceTexture()>=0
                || !compatible(Minecraft.getMinecraft().getRenderItem())
                || !ForgeModContainer.allowEmissiveItems) return false;
        // Shaders and unsupported item renderers cannot use this batch, so
        // reject them before asking the world about aperture water adjacency.
        if(com.vandorlabs.blocks.RenderFluidPresence.wet(tile))return false;
        IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        if (!(state.getBlock() instanceof BlockConfigurableSpaceDoor)
                || tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor && (!((com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)tile).isAnchor()
                    || ((com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)tile).isHorizontal()
                    || ((com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)tile).joins())
                || tile.panelSplit()==com.vandorlabs.render.DoorPanelSplit.IRIS) return false; // Iris blades turn in the door plane.
        state=state.getBlock().getActualState(state,tile.getWorld(),tile.getPos());
        if(state.getValue(BlockVandorDoor.HALF)!=BlockDoor.EnumDoorHalf.LOWER)return false;
        boolean paired=state.getValue(BlockConnectingDetailedDoor.PAIRED);
        boolean right=state.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.LEFT;
        return mesh(tile,state,paired,right,0)!=null && mesh(tile,state,paired,right,1)!=null
                && (!(tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor) || mesh(tile,state,true,true,0)!=null && mesh(tile,state,true,true,1)!=null);
    }
    private static Mesh mesh(TileEntitySpaceDoor tile,IBlockState state,boolean paired,boolean right,int part){
        DoorRenderModels.Entry entry=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,part));
        net.minecraft.client.renderer.block.model.IBakedModel model=FrameDoorModel.applies(tile.frameAppearance,part)?entry.framed(tile.frameAppearance,tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor?1.5:1):entry.model;
        return model instanceof FrameDoorModel?((FrameDoorModel)model).batch(entry):entry.batchMesh();
    }
    static Mesh prepare(DoorRenderModels.Entry entry) {return prepare(entry,entry.model);}
    static Mesh prepare(DoorRenderModels.Entry entry,net.minecraft.client.renderer.block.model.IBakedModel model) {
        net.minecraft.client.renderer.block.model.ItemTransformVec3f transform=model.getItemCameraTransforms().getTransform(net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.NONE);
        if(!transform.equals(net.minecraft.client.renderer.block.model.ItemTransformVec3f.DEFAULT) || !model.getOverrides().getOverrides().isEmpty())return null;
        DoorQuadPlan plan=entry.plan(model);
        if(plan==null || entry.stack.hasEffect()) return null;
        // Diffuse/emissive transitions cannot be replayed as GL state changes in a shared batch.
        for(DoorQuadPlan.Segment segment:plan.segments)if(segment.shade)return null;
        // Read each quad in its own record size: shader packs extend the item format, but every
        // record still begins with the vanilla position, colour and UV layout.
        List<int[]> records=new ArrayList<>();
        net.minecraft.client.renderer.color.ItemColors colors=Minecraft.getMinecraft().getItemColors();
        for(DoorQuadPlan.Segment segment:plan.segments)for(net.minecraft.client.renderer.block.model.BakedQuad quad:segment.quads){
            int[] data=quad.getVertexData();if(data.length<28||data.length%4!=0)return null;
            int stride=data.length/4,colour=-1;
            if(quad.hasTintIndex())colour=colors.colorMultiplier(entry.stack,quad.getTintIndex())|0xFF000000;
            int packed=0xFF000000|(colour&255)<<16|(colour>>8&255)<<8|(colour>>16&255);
            int[] out=new int[28];
            for(int v=0;v<4;v++){
                out[v*7]=data[v*stride];out[v*7+1]=data[v*stride+1];out[v*7+2]=data[v*stride+2];
                out[v*7+3]=packed;out[v*7+4]=data[v*stride+4];out[v*7+5]=data[v*stride+5];out[v*7+6]=0;
            }
            records.add(out);
        }
        int[] all=new int[records.size()*28];for(int i=0;i<records.size();i++)System.arraycopy(records.get(i),0,all,i*28,28);
        return new Mesh(all,false);
    }
    private static Mesh copy(BufferBuilder buffer,int stride,float units,boolean panel) {
        ByteBuffer bytes=buffer.getByteBuffer();int count=buffer.getVertexCount();int[] data=new int[count*7];
        for(int v=0;v<count;v++)for(int i=0;i<7;i++)data[v*7+i]=bytes.getInt(v*stride+i*4);
        if(units!=1)for(int v=0;v<count;v++)for(int i=0;i<3;i++)
            data[v*7+i]=Float.floatToRawIntBits(Float.intBitsToFloat(data[v*7+i])/units);
        buffer.reset();return new Mesh(data,panel);
    }
    private static Mesh panel(TileEntitySpaceDoor tile,SpaceDoorControlPanel.Side side) {
        int key=side.ordinal()*4+(tile.isSliding()?2:0)+(tile.getPlacementDepth()==2?1:0);
        Mesh mesh=PANELS.get(key);if(mesh!=null)return mesh;
        BufferBuilder buffer=new BufferBuilder(2048);buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        TESlidingDoor.panelGeometry(buffer,tile.isSliding(),tile.getPlacementDepth()==2,side);
        buffer.finishDrawing();mesh=copy(buffer,BlockSurfaceFormat.get().getNextOffset(),16,true);
        PANELS.put(key,mesh);return mesh;
    }
    /** Receives transformed seven-int vertex records (position, colour, UV, lightmap). */
    interface Sink { void add(int[] vertices); }
    static void draw(TileEntitySpaceDoor tile,IBlockState state,float progress,double x,double y,double z,BufferBuilder buffer) {
        buffer.setTranslation(0,0,0);
        Sink sink=buffer::addVertexData;
        if(tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor){
            for(int hand=0;hand<2;hand++)drawLeaf(tile,state.withProperty(BlockVandorDoor.HINGE,hand==0?BlockDoor.EnumHingePosition.RIGHT:BlockDoor.EnumHingePosition.LEFT),progress,x,y,z,sink,1.5,hand*1.5);
        }else drawLeaf(tile,state,progress,x,y,z,sink,1,0);
    }
    static void drawLeaf(TileEntitySpaceDoor tile,IBlockState state,float progress,double x,double y,double z,Sink buffer,double size,double leafOffset){
        boolean paired=state.getValue(BlockConnectingDetailedDoor.PAIRED);
        boolean right=state.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.LEFT;
        BlockDetailedDoor motion=tile.model(tile.isSliding()).getVisualModel(state);
        int light=tile.getWorld().getCombinedLight(tile.getPos(),0);
        EnumFacing facing=state.getValue(BlockVandorDoor.FACING);
        double shiftX=0,shiftY=0,pivotX=0,pivotZ=0,angle=0;
        if(tile.isSliding() && tile.getSlideDirection()!=0)shiftY=tile.verticalTravel()*progress*size;
        else {
            DoorLeafTransform pose=DoorLeafTransform.calculate(tile.isSliding(),motion.getSlide(right),
                    motion.getPivot(right),motion.getPivotZ(),motion.getAngle(right),progress);
            shiftX=pose.translateX*size;pivotX=pose.pivotX*size;pivotZ=pose.pivotZ;angle=pose.angleDegrees;
        }
        mesh(tile,state,paired,right,0).draw(buffer,facing,x,y,z,tile.positionOffset(),light,0,0,0,0,0,size,leafOffset);
        com.vandorlabs.render.DoorPanelSplit split=tile.panelSplit();
        if(split!=null) {
            StaticSurfaceMesh[] panels=XDoorMeshes.get(tile,state,right,1);
            drawSplitPanels(split,panels,tile.isFramed(),facing,progress,x,y,z,tile.positionOffset(),light,size,leafOffset,buffer);
        } else mesh(tile,state,paired,right,1).draw(buffer,facing,x,y,z,tile.positionOffset(),light,shiftX,shiftY,pivotX,pivotZ,angle,size,leafOffset);
        SpaceDoorControlPanel.Side side=BlockConfigurableSpaceDoor.panelSide(tile.getWorld(),tile.getPos(),state);
        if(side!=SpaceDoorControlPanel.Side.NONE)
            panel(tile,side).draw(buffer,facing,x,y,z,tile.positionOffset(),light,0,0,0,0,0,size,leafOffset);
    }
    /**
     * The translucent glass of a door at the given pose, transformed like its leaf, for chunk
     * glazing. Returns false when it cannot be prepared; the tile then keeps drawing its glass.
     */
    static boolean drawGlass(TileEntitySpaceDoor tile,IBlockState state,float progress,Sink sink){
        if(tile.panelSplit()!=null)return false;
        boolean paired=state.getValue(BlockConnectingDetailedDoor.PAIRED);
        boolean right=state.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.LEFT;
        BlockDetailedDoor motion=tile.model(tile.isSliding()).getVisualModel(state);
        double shiftX=0,shiftY=0,pivotX=0,pivotZ=0,angle=0;
        if(tile.isSliding()&&tile.getSlideDirection()!=0)shiftY=tile.verticalTravel()*progress;
        else{
            DoorLeafTransform pose=DoorLeafTransform.calculate(tile.isSliding(),motion.getSlide(right),motion.getPivot(right),motion.getPivotZ(),motion.getAngle(right),progress);
            shiftX=pose.translateX;pivotX=pose.pivotX;pivotZ=pose.pivotZ;angle=pose.angleDegrees;
        }
        DoorRenderModels.Entry entry=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,2));
        Mesh mesh=prepare(entry,DoorGlassModel.get(entry.model,tile,1,1));
        if(mesh==null)return false;
        mesh.draw(sink,state.getValue(BlockVandorDoor.FACING),0,0,0,tile.positionOffset(),0,shiftX,shiftY,pivotX,pivotZ,angle,1,0);
        return true;
    }
    /** Keep the fast batch's endpoint identical to the ordinary TESR and collision geometry. */
    static void drawXPanels(StaticSurfaceMesh[] panels,boolean framed,EnumFacing facing,float progress,
            double x,double y,double z,double depth,int light,double size,double leafOffset,BufferBuilder buffer) {
        buffer.setTranslation(0,0,0);
        drawSplitPanels(com.vandorlabs.render.DoorPanelSplit.DIAGONAL,panels,framed,facing,progress,x,y,z,depth,light,size,leafOffset,buffer::addVertexData);
    }
    private static void drawSplitPanels(com.vandorlabs.render.DoorPanelSplit split,StaticSurfaceMesh[] panels,boolean framed,
            EnumFacing facing,float progress,double x,double y,double z,double depth,int light,double size,double leafOffset,Sink buffer) {
        double travel=com.vandorlabs.render.DoorPanelSplit.travel(progress,framed,size);
        for(int panel=0;panel<panels.length;panel++)panels[panel].batchMesh().draw(buffer,facing,x,y,z,depth,light,
                size*split.shiftX(panel,travel),
                size*split.shiftY(panel,travel),0,0,0,size,leafOffset);
    }
    static final class Mesh {
        private final int[] source;
        private final boolean panel;
        private final ThreadLocal<int[]> work;
        Mesh(int[] source,boolean panel){this.source=source;this.panel=panel;work=ThreadLocal.withInitial(()->source.clone());}
        void draw(BufferBuilder buffer,EnumFacing facing,double x,double y,double z,double depth,int light,
                double shiftX,double shiftY,double pivotX,double pivotZ,double angle,double size,double leafOffset) {
            draw((Sink)buffer::addVertexData,facing,x,y,z,depth,light,shiftX,shiftY,pivotX,pivotZ,angle,size,leafOffset);
        }
        void draw(Sink buffer,EnumFacing facing,double x,double y,double z,double depth,int light,
                double shiftX,double shiftY,double pivotX,double pivotZ,double angle,double size,double leafOffset) {
            int[] out=work.get();
            com.vandorlabs.render.DoorMeshTransform.write(source,7,out,panel,true,facing.getIndex(),x,y,z,depth,light,shiftX,shiftY,pivotX,pivotZ,angle,size,leafOffset);
            buffer.add(out);
        }
    }
}
