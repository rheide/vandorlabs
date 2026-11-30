package com.vandorlabs.client.constructors;

import com.google.common.collect.ImmutableMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.client.model.obj.OBJLoader;
import net.minecraftforge.client.model.pipeline.LightUtil;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Integration example for Forge 1.12.2, Java 8. It does not register blocks or TEs.
 * Invoke preInit() once from your client proxy during FMLPreInitializationEvent.
 * Register extra part paths before the first TextureStitchEvent.Pre.
 * This cache is rebuilt on every resource reload, including F3+T.
 */
@SideOnly(Side.CLIENT)
public final class UniversalConstructorModelCache {
    private static final String DOMAIN = "vandorlabs";
    private static final UniversalConstructorModelCache EVENTS = new UniversalConstructorModelCache();
    private static final Map<String, ResourceLocation> LOCATIONS = new LinkedHashMap<>();
    private static final Map<String, IModel> UNBAKED = new LinkedHashMap<>();
    private static Map<String, Mesh> meshes = Collections.emptyMap();
    private static boolean installed;

    private UniversalConstructorModelCache() { }

    public static void preInit() {
        if (installed) return;
        installed = true;
        OBJLoader.INSTANCE.addDomain(DOMAIN);
        for(com.vandorlabs.blocks.FrameMachineDesign spec:com.vandorlabs.blocks.FrameMachineDesign.all()){
            if(spec.design.equals("enclosed_gantry"))for(String path:new String[]{"static.obj","gantry_arm.obj","gantry_head.obj"})register(spec.design,path,new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+path));
            String[] paths=spec.state_models!=null?spec.state_models:spec.hasChip()?new String[]{"complete.obj","active/complete.obj"}:new String[]{"complete.obj"};
            for(String path:paths)register(spec.design,path,new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+path));
            if(spec.motion!=null)for(String state:spec.state_models){
                String folder=state.substring(0,state.lastIndexOf('/')+1)+"parts/";
                String[] parts="shutters".equals(spec.motion)?new String[]{"static","shutter_upper","shutter_lower","field"}:new String[]{"static","rotor"};
                for(String part:parts)register(spec.design,folder+part+".obj",new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+folder+part+".obj"));
            }
            if(spec.hasChip()&&spec.state_models==null)for(String path:new String[]{"static.obj","active/static.obj"})register(spec.design,path,new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+path));
            if(spec.design.equals("longburn_drive"))for(String path:new String[]{"maxwell_body.obj","drive_lights.obj","active/drive_lights.obj"})register(spec.design,path,new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+path));
            if(spec.design.equals("longburn_drive"))for(int model=1;model<com.vandorlabs.drives.MaxwellModels.COUNT;model++)for(int width:com.vandorlabs.drives.MaxwellEngine.widths())
                for(String path:new String[]{com.vandorlabs.drives.MaxwellModels.body(model,width),com.vandorlabs.drives.MaxwellModels.lights(model,width)})register(spec.design,path,new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+path));
            if(spec.design.equals("meridian_core"))for(String path:new String[]{"active/drive_body.obj","active/drive_lights.obj"})register(spec.design,path,new ResourceLocation(DOMAIN,"block/"+spec.model+"/"+path));
        }
        MinecraftForge.EVENT_BUS.register(EVENTS);
    }

    /** Example: register("assembly_press", "parts/press.obj"). */
    public static void register(String machineId, String relativeObjPath) {
        register(machineId,relativeObjPath,new ResourceLocation(DOMAIN,"block/universal_constructor/"+machineId+"/"+relativeObjPath));
    }
    public static void register(String id,String path,ResourceLocation resource){LOCATIONS.put(key(id,path),resource);}

    public static Mesh get(String machineId, String relativeObjPath) {
        Mesh mesh = meshes.get(key(machineId, relativeObjPath));
        if (mesh == null) {
            throw new IllegalStateException("Model not registered/baked: " + key(machineId, relativeObjPath));
        }
        return mesh;
    }

    /** Precomputed keys avoid per-frame path strings; lookup still follows resource reloads. */
    public static Mesh getByKey(String modelKey){Mesh mesh=meshes.get(modelKey);if(mesh==null)throw new IllegalStateException("Model not registered/baked: "+modelKey);return mesh;}

    public static boolean isReady() {
        return !meshes.isEmpty();
    }

    private static String key(String machineId, String path) {
        return machineId + "/" + path;
    }

    @SubscribeEvent
    public void beforeTextureStitch(TextureStitchEvent.Pre event) {
        if (event.getMap() != Minecraft.getMinecraft().getTextureMapBlocks()) return;
        UNBAKED.clear();
        meshes = Collections.emptyMap();
        MaxwellRenderer.stitch(event.getMap());
        for (Map.Entry<String, ResourceLocation> entry : LOCATIONS.entrySet()) {
            try {
                // Java IModel.process values are strings; blockstate JSON uses booleans.
                IModel model = ModelLoaderRegistry.getModel(entry.getValue())
                    .process(ImmutableMap.of("flip-v", "true", "ambient", "false"));
                UNBAKED.put(entry.getKey(), model);
                for (ResourceLocation texture : model.getTextures()) event.getMap().registerSprite(texture);
            } catch (Exception e) {
                throw new IllegalStateException("Cannot load constructor asset " + entry.getValue(), e);
            }
        }
    }

    @SubscribeEvent
    public void afterModelBake(ModelBakeEvent event) {
        Map<String, Mesh> next = new LinkedHashMap<>();
        for (Map.Entry<String, IModel> entry : UNBAKED.entrySet()) {
            IModel source = entry.getValue();
            IBakedModel baked = source.bake(source.getDefaultState(), DefaultVertexFormats.ITEM,
                location -> Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(location.toString()));
            next.put(entry.getKey(), Mesh.fromObj(baked));
        }
        meshes = Collections.unmodifiableMap(next);
        SynthesisTowerRenderer.clear();
    }

    /**
     * Immutable CPU-side vertex cache with atlas UVs. Only translations and the
     * machine's four horizontal facings are applied during frame rendering.
     * No per-frame OBJ parsing, rebaking, texture binding, or OpenGL state changes.
     */
    public static final class Mesh {
        private final Face[] faces;
        private float[] thermalUv;
        private final double[][] oriented=new double[4][];
        private double cachedWidth=Double.NaN,cachedDepth=Double.NaN;

        private Mesh(Face[] faces) { this.faces = faces; }

        private static Mesh fromObj(IBakedModel model) {
            List<Face> result = new ArrayList<>();
            // Forge 1.12.x's OBJ model returns all faces for side == null.
            for (BakedQuad quad : model.getQuads(null, null, 0L)) {
                VertexFormat format = quad.getFormat();
                int position = find(format, VertexFormatElement.EnumUsage.POSITION, 0);
                int color = find(format, VertexFormatElement.EnumUsage.COLOR, 0);
                int uv = find(format, VertexFormatElement.EnumUsage.UV, 0);
                float[] data = new float[4 * 9]; // per vertex: x y z r g b a u v
                float[] temp = new float[4];
                for (int vertex = 0; vertex < 4; vertex++) {
                    int offset = vertex * 9;
                    LightUtil.unpack(quad.getVertexData(), temp, format, vertex, position);
                    System.arraycopy(temp, 0, data, offset, 3);
                    LightUtil.unpack(quad.getVertexData(), temp, format, vertex, color);
                    System.arraycopy(temp, 0, data, offset + 3, 4);
                    LightUtil.unpack(quad.getVertexData(), temp, format, vertex, uv);
                    System.arraycopy(temp, 0, data, offset + 7, 2);
                }
                result.add(new Face(data, quad.getFace(), quad.shouldApplyDiffuseLighting()));
            }
            return new Mesh(result.toArray(new Face[0]));
        }

        private static int find(VertexFormat format, VertexFormatElement.EnumUsage usage, int index) {
            for (int i = 0; i < format.getElementCount(); i++) {
                VertexFormatElement element = format.getElement(i);
                if (element.getUsage() == usage && element.getIndex() == index) return i;
            }
            throw new IllegalArgumentException("OBJ vertex format lacks " + usage + "/" + index);
        }

        public int getQuadCount() { return faces.length; }

        /**
         * originX/Y/Z are camera-relative coordinates of the minimum corner of
         * the whole, rotated footprint. width/depth are UNROTATED block dimensions.
         * Offsets are in unrotated model-local axes and are applied before facing.
         * packedLight is World.getCombinedLight(...), supplied by the host renderer.
         */
        public void emit(BufferBuilder buffer, double originX, double originY, double originZ,
                         EnumFacing facing, double width, double depth,
                         double offsetX, double offsetY, double offsetZ, int packedLight) {
            emitTinted(buffer,originX,originY,originZ,facing,width,depth,offsetX,offsetY,offsetZ,packedLight,1);
        }
        public void emitTinted(BufferBuilder buffer,double originX,double originY,double originZ,EnumFacing facing,double width,double depth,double offsetX,double offsetY,double offsetZ,int packedLight,float brightness){
            if (facing.getAxis().isVertical()) throw new IllegalArgumentException("Horizontal facing required");
            if(offsetX!=0||offsetY!=0||offsetZ!=0){emitUncached(buffer,originX,originY,originZ,facing,width,depth,offsetX,offsetY,offsetZ,packedLight);return;}
            emitScaled(buffer,originX,originY,originZ,facing,width,depth,packedLight,brightness,1,1,1);
        }

        public void emitScaled(BufferBuilder buffer,double x,double y,double z,EnumFacing facing,double width,double depth,
                               int light,float brightness,double widthScale,double heightScale,double depthScale){
            emitScaled(buffer,x,y,z,facing,width,depth,light,brightness,widthScale,heightScale,depthScale,0);
        }

        public void emitScaled(BufferBuilder buffer,double x,double y,double z,EnumFacing facing,double width,double depth,
                               int light,float brightness,double widthScale,double heightScale,double depthScale,int heat){
            if(cachedWidth!=width||cachedDepth!=depth){java.util.Arrays.fill(oriented,null);cachedWidth=width;cachedDepth=depth;}
            int index=facing.getHorizontalIndex();double[] data=oriented[index];
            if(data==null){data=prepare(facing,width,depth);oriented[index]=data;}
            boolean rotated=facing.getAxis()==EnumFacing.Axis.X;
            double scaleX=rotated?depthScale:widthScale,scaleZ=rotated?widthScale:depthScale;
            if(heat>0){
                if(thermalUv==null)thermalUv=thermalCoordinates(width);
                float t=heat/15F,red=com.vandorlabs.drives.MaxwellModels.heatRed(t),green=com.vandorlabs.drives.MaxwellModels.heatGreen(t),
                        blue=com.vandorlabs.drives.MaxwellModels.heatBlue(t);
                for(int i=0,uv=0;i<data.length;i+=9,uv+=2){
                    buffer.pos(x+data[i]*scaleX,y+data[i+1]*heightScale,z+data[i+2]*scaleZ)
                            .color(red,green,blue,1F).tex(thermalUv[uv],thermalUv[uv+1])
                            .lightmap(light&65535,light>>>16&65535).endVertex();
                }
                return;
            }
            for(int i=0;i<data.length;i+=9)buffer.pos(x+data[i]*scaleX,y+data[i+1]*heightScale,z+data[i+2]*scaleZ)
                    .color((float)data[i+3]*brightness,(float)data[i+4]*brightness,(float)data[i+5]*brightness,(float)data[i+6])
                    .tex(data[i+7],data[i+8]).lightmap(light&65535,light>>>16&65535).endVertex();
        }

        /** Project the liner in unrotated nozzle space, including the recessed chamber and bezel. */
        private float[] thermalCoordinates(double width){
            net.minecraft.client.renderer.texture.TextureAtlasSprite liner=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(MaxwellRenderer.BELL_HEAT);
            float[] result=new float[faces.length*8];
            int i=0;
            for(Face face:faces)for(int p=0;p<face.data.length;p+=9){
                double u=16*com.vandorlabs.drives.MaxwellModels.heatCoordinate(face.data[p],width);
                double v=16*com.vandorlabs.drives.MaxwellModels.heatCoordinate(width-face.data[p+1],width);
                result[i++]=liner.getInterpolatedU(u);result[i++]=liner.getInterpolatedV(v);
            }
            return result;
        }

        private double[] prepare(EnumFacing facing,double width,double depth){
            double[] data=new double[faces.length*36];int i=0;
            for(Face face:faces){float shade=face.diffuse?LightUtil.diffuseLight(rotate(face.side,facing)):1f;
                for(int v=0;v<4;v++){int p=v*9;double x=face.data[p],z=face.data[p+2],rx,rz;
                    switch(facing){case EAST:rx=depth-z;rz=x;break;case SOUTH:rx=width-x;rz=depth-z;break;case WEST:rx=z;rz=width-x;break;default:rx=x;rz=z;}
                    data[i++]=rx;data[i++]=face.data[p+1];data[i++]=rz;
                    data[i++]=face.data[p+3]*shade;data[i++]=face.data[p+4]*shade;data[i++]=face.data[p+5]*shade;data[i++]=face.data[p+6];data[i++]=face.data[p+7];data[i++]=face.data[p+8];
                }
            }return data;
        }

        /** Baseline path also handles optional animated part offsets. */
        public void emitUncached(BufferBuilder buffer,double originX,double originY,double originZ,EnumFacing facing,double width,double depth,double offsetX,double offsetY,double offsetZ,int packedLight){
            emitTransformed(buffer,originX,originY,originZ,facing,width,depth,offsetX,offsetY,offsetZ,packedLight,0,0,0);
        }
        public void emitTransformed(BufferBuilder buffer,double originX,double originY,double originZ,EnumFacing facing,double width,double depth,double offsetX,double offsetY,double offsetZ,int packedLight,double yaw,double pivotX,double pivotZ){
            if (facing.getAxis().isVertical()) throw new IllegalArgumentException("Horizontal facing required");
            double cosine=Math.cos(yaw),sine=Math.sin(yaw);
            int blockLight = packedLight & 0xFFFF;
            int skyLight = (packedLight >>> 16) & 0xFFFF;
            for (Face face : faces) {
                EnumFacing litSide = rotate(face.side, facing);
                float shade = face.diffuse ? LightUtil.diffuseLight(litSide) : 1.0F;
                for (int v = 0; v < 4; v++) {
                    int i = v * 9;
                    double localX=face.data[i]-pivotX,localZ=face.data[i+2]-pivotZ;
                    double px = pivotX+localX*cosine+localZ*sine+offsetX;
                    double py = face.data[i + 1] + offsetY;
                    double pz = pivotZ-localX*sine+localZ*cosine+offsetZ;
                    double rx, rz;
                    switch (facing) {
                        case EAST: rx = depth - pz; rz = px; break;
                        case SOUTH: rx = width - px; rz = depth - pz; break;
                        case WEST: rx = pz; rz = width - px; break;
                        default: rx = px; rz = pz; break; // NORTH
                    }
                    buffer.pos(originX + rx, originY + py, originZ + rz)
                        .color(face.data[i + 3] * shade, face.data[i + 4] * shade,
                               face.data[i + 5] * shade, face.data[i + 6])
                        .tex(face.data[i + 7], face.data[i + 8])
                        .lightmap(blockLight, skyLight).endVertex();
                }
            }
        }

        /** Uniform observer scaling keeps UVs and animation in authored model coordinates. */
        public void emitObserver(BufferBuilder buffer,double x,double y,double z,EnumFacing facing,double width,double height,double depth,int light,double scale,boolean inverted,double yaw,double pivotX,double pivotZ){
            if(yaw==0&&!inverted){
                emitScaled(buffer,x,y,z,facing,width,depth,light,1,scale,scale,scale);return;
            }
            double cosine=Math.cos(yaw),sine=Math.sin(yaw);
            for(Face face:faces){EnumFacing side=rotate(face.side,facing);if(inverted&&side.getAxis().isVertical())side=side.getOpposite();float shade=face.diffuse?LightUtil.diffuseLight(side):1;
                for(int v=0;v<4;v++){int i=(inverted?3-v:v)*9;double lx=face.data[i]-pivotX,lz=face.data[i+2]-pivotZ,px=pivotX+lx*cosine+lz*sine,pz=pivotZ-lx*sine+lz*cosine,rx,rz;
                    switch(facing){case EAST:rx=depth-pz;rz=px;break;case SOUTH:rx=width-px;rz=depth-pz;break;case WEST:rx=pz;rz=width-px;break;default:rx=px;rz=pz;}
                    double py=inverted?height-face.data[i+1]:face.data[i+1];
                    buffer.pos(x+rx*scale,y+py*scale,z+rz*scale).color(face.data[i+3]*shade,face.data[i+4]*shade,face.data[i+5]*shade,face.data[i+6]).tex(face.data[i+7],face.data[i+8]).lightmap(light&65535,light>>>16&65535).endVertex();
                }
            }
        }

        public void emitInverted(BufferBuilder buffer,double x,double y,double z,EnumFacing facing,double width,double height,double depth,int light,double yaw,double pivotX,double pivotZ){
            double cosine=Math.cos(yaw),sine=Math.sin(yaw);
            for(Face face:faces){EnumFacing side=rotate(face.side,facing);if(side.getAxis().isVertical())side=side.getOpposite();float shade=face.diffuse?LightUtil.diffuseLight(side):1;
                for(int v=3;v>=0;v--){int i=v*9;double lx=face.data[i]-pivotX,lz=face.data[i+2]-pivotZ,px=pivotX+lx*cosine+lz*sine,pz=pivotZ-lx*sine+lz*cosine,rx,rz;
                    switch(facing){case EAST:rx=depth-pz;rz=px;break;case SOUTH:rx=width-px;rz=depth-pz;break;case WEST:rx=pz;rz=width-px;break;default:rx=px;rz=pz;}
                    buffer.pos(x+rx,y+height-face.data[i+1],z+rz).color(face.data[i+3]*shade,face.data[i+4]*shade,face.data[i+5]*shade,face.data[i+6]).tex(face.data[i+7],face.data[i+8]).lightmap(light&65535,light>>>16&65535).endVertex();
                }
            }
        }

        private static EnumFacing rotate(EnumFacing side, EnumFacing machineFacing) {
            if (side.getAxis().isVertical()) return side;
            switch (machineFacing) {
                case EAST: return side.rotateY();
                case SOUTH: return side.getOpposite();
                case WEST: return side.rotateYCCW();
                default: return side;
            }
        }
    }

    private static final class Face {
        final float[] data;
        final EnumFacing side;
        final boolean diffuse;
        Face(float[] data, EnumFacing side, boolean diffuse) {
            this.data = data; this.side = side; this.diffuse = diffuse;
        }
    }
}
