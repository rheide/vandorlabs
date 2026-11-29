package com.vandorlabs.client;

import net.minecraft.client.renderer.BufferBuilder;
import java.util.Arrays;

/** Static positions, atlas UVs and normals; lighting and shader vertex generation stay live. */
final class StaticSurfaceMesh {
    private final float[] vertices;
    private StaticSurfaceMesh(float[] vertices) { this.vertices=vertices; }
    private OpaqueDoorBatch.Mesh batch;
    OpaqueDoorBatch.Mesh batchMesh() {
        if(batch!=null)return batch;
        int[] data=new int[vertexCount()*7];
        for(int v=0;v<vertexCount();v++) {
            for(int axis=0;axis<3;axis++)data[v*7+axis]=Float.floatToRawIntBits(vertices[v*8+axis]);
            data[v*7+3]=-1;data[v*7+4]=Float.floatToRawIntBits(vertices[v*8+3]);
            data[v*7+5]=Float.floatToRawIntBits(vertices[v*8+4]);
        }
        batch=new OpaqueDoorBatch.Mesh(data,false);return batch;
    }
    /** Reflect the artwork about the leaf centre, retaining face winding and outward normals. */
    StaticSurfaceMesh mirrorX(double centerSum){
        float[] data=new float[vertices.length];for(int q=0;q<vertices.length;q+=32)for(int v=0;v<4;v++){int from=q+(3-v)*8,to=q+v*8;System.arraycopy(vertices,from,data,to,8);data[to]=(float)(centerSum-data[to]);data[to+5]=-data[to+5];}return new StaticSurfaceMesh(data);
    }
    /** The flat glass mesh bent onto a corner bevel by the shared geometry. */
    StaticSurfaceMesh cornerGlass(com.vandorlabs.render.CornerGlassGeometry geometry){
        java.util.List<double[]> out=new java.util.ArrayList<>();
        for(int q=0;q+32<=vertices.length;q+=32){
            double[][] quad=new double[4][];
            for(int v=0;v<4;v++){int i=q+v*8;quad[v]=new double[]{vertices[i]/16D,vertices[i+1]/16D,vertices[i+2]/16D,vertices[i+3],vertices[i+4]};}
            out.addAll(geometry.projectQuad(quad));
        }
        float[] data=new float[out.size()*8];
        for(int v=0;v<out.size();v++){double[] p=out.get(v);for(int k=0;k<5;k++)data[v*8+k]=(float)p[k];}
        for(int q=0;q<data.length;q+=32){
            double ax=data[q+8]-data[q],ay=data[q+9]-data[q+1],az=data[q+10]-data[q+2];
            double bx=data[q+16]-data[q],by=data[q+17]-data[q+1],bz=data[q+18]-data[q+2];
            double nx=ay*bz-az*by,ny=az*bx-ax*bz,nz=ax*by-ay*bx;
            double length=Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(length<1E-9){bx=data[q+24]-data[q];by=data[q+25]-data[q+1];bz=data[q+26]-data[q+2];nx=ay*bz-az*by;ny=az*bx-ax*bz;nz=ax*by-ay*bx;length=Math.sqrt(nx*nx+ny*ny+nz*nz);}
            if(length>1E-9)for(int i=q;i<q+32;i+=8){data[i+5]=(float)(nx/length);data[i+6]=(float)(ny/length);data[i+7]=(float)(nz/length);}
        }
        return new StaticSurfaceMesh(data);
    }
    int vertexCount() { return vertices.length/8; }
    /** Read-only view: x,y,z in pixels, u,v, normal per vertex. Callers must not modify it. */
    float[] vertexArray() { return vertices; }
    int geometryHash() { return Arrays.hashCode(vertices); }
    boolean sameGeometry(StaticSurfaceMesh other) { return Arrays.equals(vertices,other.vertices); }
    /** Include float records and reserve both lazy packed batch arrays on the render thread. */
    long cacheRetainedBytes() { return 256L+vertexCount()*88L; }
    StaticSurfaceMesh glassTexture(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,GlassSurfaceGroups.Layout layout,boolean raw,double borderX,double borderY){
        float[] data=vertices.clone();double width=layout.columns-2*borderX,height=layout.rows-2*borderY;
        for(int i=0;i<data.length;i+=8){
            double u=raw?data[i+3]:(data[i+3]-sprite.getMinU())/(sprite.getMaxU()-sprite.getMinU());
            double v=raw?data[i+4]:(data[i+4]-sprite.getMinV())/(sprite.getMaxV()-sprite.getMinV());
            if(layout.flipU)u=1-u;if(layout.flipV)v=1-v;
            u=com.vandorlabs.render.PanelTextureMapping.stretch(u,layout.column,borderX,width);v=com.vandorlabs.render.PanelTextureMapping.stretch(v,layout.rows-1-layout.row,borderY,height);
            data[i+3]=sprite.getInterpolatedU(u*16);data[i+4]=sprite.getInterpolatedV(v*16);
        }
        return new StaticSurfaceMesh(data);
    }
    private static final com.vandorlabs.render.PanelTextureMesh.Sink<Capture,net.minecraft.client.renderer.texture.TextureAtlasSprite> TEXTURE_VERTEX=new com.vandorlabs.render.PanelTextureMesh.Sink<Capture,net.minecraft.client.renderer.texture.TextureAtlasSprite>(){
        public void atlas(Capture capture,net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,double x,double y,double z,double u,double v,float nx,float ny,float nz){capture.pos(x,y,z).tex(u,v).normal(nx,ny,nz).endVertex();}
        public void pixel(Capture capture,net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,double x,double y,double z,double u,double v,float nx,float ny,float nz){capture.pos(x,y,z).tex(sprite.getInterpolatedU(u),sprite.getInterpolatedV(v)).normal(nx,ny,nz).endVertex();}
    };
    /** Subdivide at repeat boundaries so rectangular images never sample neighboring atlas slots. */
    StaticSurfaceMesh textureLayout(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,GlassSurfaceGroups.Layout layout,boolean raw,double borderX,double borderY,int mode){
        Capture out=capture();
        com.vandorlabs.render.PanelTextureMesh.map(TEXTURE_VERTEX,out,sprite,vertices,sprite.getMinU(),sprite.getMaxU(),sprite.getMinV(),sprite.getMaxV(),UnifiedTextureSprites.aspect(sprite),layout.column,layout.row,layout.columns,layout.rows,layout.flipU,layout.flipV,raw,borderX,borderY,mode);
        return out.finish();
    }
    /** Keep only the connector surfaces around a sloped porthole's open central body. */
    StaticSurfaceMesh diagonalArms(int mode,boolean inverted,double lower,double upper) {
        return new StaticSurfaceMesh(com.vandorlabs.render.PanelMeshTransform.diagonalArms(vertices,mode,inverted,lower,upper));
    }
    boolean samplesOnly(net.minecraft.client.renderer.texture.TextureAtlasSprite... sprites) {
        for(int i=0;i<vertices.length;i+=8){
            boolean found=false;
            for(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite:sprites){
                if(vertices[i+3]>=sprite.getMinU()-1E-6 && vertices[i+3]<=sprite.getMaxU()+1E-6
                        && vertices[i+4]>=sprite.getMinV()-1E-6 && vertices[i+4]<=sprite.getMaxV()+1E-6){found=true;break;}
            }
            if(!found)return false;
        }
        return true;
    }

    private static final com.vandorlabs.render.PanelVertexEmitter.RawSink<Capture> MESH_VERTEX=(capture,x,y,z,u,v,nx,ny,nz)->capture.pos(x,y,z).color(255,255,255,255).tex(u,v).normal(nx,ny,nz).endVertex();

    /** Rotate local panel coordinates and normals together; UVs retain donor orientation. */
    StaticSurfaceMesh panelTransform(int turns,double depth,double left,double width) {
        return new StaticSurfaceMesh(com.vandorlabs.render.PanelMeshTransform.transform(vertices,turns,depth,left,width));
    }
    /** Bake the existing positive-scale porthole model transform before VBO upload. */
    StaticSurfaceMesh portholeTransform(double left,double width,double depth,double zScale) {
        if(width<=0||zScale<=0)throw new IllegalArgumentException("Invalid porthole scale");
        if(left==0&&width==1&&depth==0&&zScale==1)return this;
        float[] data=vertices.clone();
        for(int i=0;i<data.length;i+=8){
            data[i]=(float)(left+data[i]*width);data[i+2]=(float)(depth+data[i+2]*zScale);
            double nx=data[i+5]/width,ny=data[i+6],nz=data[i+7]/zScale,length=Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(length>0){data[i+5]=(float)(nx/length);data[i+6]=(float)(ny/length);data[i+7]=(float)(nz/length);}
        }
        return new StaticSurfaceMesh(data);
    }
    /** Exact flat aperture polygons, centered and duplicated only for back-face culling. */
    StaticSurfaceMesh centeredPorthole() {
        float[] data=new float[vertices.length];int used=0;
        for(int q=0;q<vertices.length;q+=32){
            float plane=vertices[q+2];
            for(int v=0;v<4;v++)if(vertices[q+v*8+2]!=plane||(plane!=7&&plane!=9))
                throw new IllegalArgumentException("Only unprojected porthole panes may be centered");
            if(plane!=7)continue;
            for(int face=0;face<2;face++)for(int v=0;v<4;v++){
                int from=q+(face==0?v:3-v)*8;System.arraycopy(vertices,from,data,used,8);data[used+2]=8;
                if(face!=0){data[used+5]=-data[used+5];data[used+6]=-data[used+6];data[used+7]=-data[used+7];}used+=8;
            }
        }
        if(used!=data.length)throw new IllegalArgumentException("Unpaired porthole aperture sheets");
        return new StaticSurfaceMesh(data);
    }
    /** A complete pane may share a sort item only when all its polygons are parallel. */
    long[] portholePlanes(int rotation,net.minecraft.util.math.BlockPos origin){
        double nx=0,ny=0,nz=0,near=Double.NaN,far=Double.NaN;
        for(int i=0;i<vertices.length;i+=8){
            double x=vertices[i]/16D,y=vertices[i+1]/16D,z=vertices[i+2]/16D;
            double ax=vertices[i+5],ay=vertices[i+6],az=vertices[i+7],rx=x,rz=z,anx=ax,anz=az;
            switch(rotation){case 1:rx=z;rz=1-x;anx=az;anz=-ax;break;case 2:rx=1-x;rz=1-z;anx=-ax;anz=-az;break;case 3:rx=1-z;rz=x;anx=-az;anz=ax;break;default:break;}
            double length=Math.sqrt(anx*anx+ay*ay+anz*anz);if(length<1E-9)continue;
            anx/=length;ay/=length;anz/=length;
            if(nx==0&&ny==0&&nz==0){
                double dominant=Math.abs(anx)>Math.abs(ay)?(Math.abs(anx)>Math.abs(anz)?anx:anz):(Math.abs(ay)>Math.abs(anz)?ay:anz);
                double sign=dominant<0?-1:1;nx=anx*sign;ny=ay*sign;nz=anz*sign;
            }
            if(Math.abs(anx*nx+ay*ny+anz*nz)<1-1E-7)return null;
            double plane=(origin.getX()+rx)*nx+(origin.getY()+y)*ny+(origin.getZ()+rz)*nz;
            if(Double.isNaN(near))near=plane;
            else if(Math.abs(plane-near)>1E-5){
                if(Double.isNaN(far))far=plane;else if(Math.abs(plane-far)>1E-5)return null;
            }
        }
        if(Double.isNaN(near))return null;if(Double.isNaN(far))far=near;
        return new long[]{Math.round(nx*1E6),Math.round(ny*1E6),Math.round(nz*1E6),Math.round(Math.min(near,far)*1E5),Math.round(Math.max(near,far)*1E5)};
    }
    /** Close the opaque stem at a material boundary, retaining porthole openings in its section. */
    StaticSurfaceMesh panelEnd(double cut,double near,net.minecraft.client.renderer.texture.TextureAtlasSprite metal,boolean right) {
        Capture result=capture();com.vandorlabs.render.PanelMeshTransform.end(TEXTURE_VERTEX,result,metal,vertices,cut,near,right);return result.finish();
    }
    boolean hasPlaneFace(int axis,double plane,double normal) {
        for(int q=0;q<vertices.length;q+=32) {
            boolean match=true;
            for(int v=0;v<4;v++)match&=Math.abs(vertices[q+v*8+axis]-plane)<1E-4 && vertices[q+v*8+5+axis]*normal>.5;
            if(match)return true;
        }
        return false;
    }
    boolean inside(double x0,double y0,double z0,double x1,double y1,double z1) {
        for(int i=0;i<vertices.length;i+=8)if(vertices[i]<x0-1E-4 || vertices[i]>x1+1E-4
                || vertices[i+1]<y0-1E-4 || vertices[i+1]>y1+1E-4 || vertices[i+2]<z0-1E-4 || vertices[i+2]>z1+1E-4)return false;
        return true;
    }
    /** Clip original surfaces, interpolating atlas UVs at each new edge. No interior seam caps. */
    StaticSurfaceMesh box(double x0,double y0,double z0,double x1,double y1,double z1,boolean outside) {
        Capture result=capture();com.vandorlabs.render.PanelMeshTransform.box(MESH_VERTEX,result,vertices,0,vertices.length,new double[]{x0,x1,y0,y1,z0,z1},outside);return result.finish();
    }

    /** Remove a shared cap once when caching joined transparent panel geometry. */
    StaticSurfaceMesh withoutPlane(int axis,float plane) {
        float[] result=com.vandorlabs.render.PanelMeshTransform.withoutPlane(vertices,axis,plane);return result==vertices?this:new StaticSurfaceMesh(result);
    }

    /** One-pixel rails on the pane faces, using the regular glass frame artwork. */
    StaticSurfaceMesh outlineFrame(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
            boolean hideLeft,boolean hideRight,boolean hideFront,boolean hideBack,boolean hideLower,boolean hideUpper,int rowAxis) {
        return outlineFrame(sprite,hideLeft,hideRight,hideFront,hideBack,hideLower,hideUpper,rowAxis,false,null,null,null);
    }
    StaticSurfaceMesh outlineFrame(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,net.minecraft.client.renderer.texture.TextureAtlasSprite pane,net.minecraft.client.renderer.texture.TextureAtlasSprite interior,
            boolean hideLeft,boolean hideRight,boolean hideFront,boolean hideBack,boolean hideLower,boolean hideUpper,int rowAxis){return outlineFrame(sprite,hideLeft,hideRight,hideFront,hideBack,hideLower,hideUpper,rowAxis,false,pane,interior,interior);}
    StaticSurfaceMesh outlineFlatFrame(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) {
        return outlineFrame(sprite,false,false,false,false,false,false,1,true,null,null,null);
    }
    StaticSurfaceMesh outlineFrame(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,net.minecraft.client.renderer.texture.TextureAtlasSprite pane,net.minecraft.client.renderer.texture.TextureAtlasSprite interior,net.minecraft.client.renderer.texture.TextureAtlasSprite exterior,
            boolean hideLeft,boolean hideRight,boolean hideFront,boolean hideBack,boolean hideLower,boolean hideUpper,int rowAxis){return outlineFrame(sprite,hideLeft,hideRight,hideFront,hideBack,hideLower,hideUpper,rowAxis,false,pane,interior,exterior);}
    StaticSurfaceMesh outlineFlatFrame(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,net.minecraft.client.renderer.texture.TextureAtlasSprite pane,net.minecraft.client.renderer.texture.TextureAtlasSprite interior,net.minecraft.client.renderer.texture.TextureAtlasSprite exterior){return outlineFrame(sprite,false,false,false,false,false,false,1,true,pane,interior,exterior);}
    private static final com.vandorlabs.render.PanelTextureMesh.Sink<BufferBuilder,net.minecraft.client.renderer.texture.TextureAtlasSprite> FRAME_VERTEX=new com.vandorlabs.render.PanelTextureMesh.Sink<BufferBuilder,net.minecraft.client.renderer.texture.TextureAtlasSprite>(){
        public void atlas(BufferBuilder buffer,net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,double x,double y,double z,double u,double v,float nx,float ny,float nz){
            if(buffer instanceof GlassFrameMesh.Sprites)((GlassFrameMesh.Sprites)buffer).texture(sprite);
            buffer.pos(x,y,z).tex(u,v).normal(nx,ny,nz).endVertex();
        }
        public void pixel(BufferBuilder buffer,net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,double x,double y,double z,double u,double v,float nx,float ny,float nz){atlas(buffer,sprite,x,y,z,sprite.getInterpolatedU(u),sprite.getInterpolatedV(v),nx,ny,nz);}
    };
    /** Retain the authored sprite on each corner/junction face while reusing the exact outline emitter. */
    void emitFlatFrame(BufferBuilder buffer,net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,net.minecraft.client.renderer.texture.TextureAtlasSprite pane,net.minecraft.client.renderer.texture.TextureAtlasSprite interior,net.minecraft.client.renderer.texture.TextureAtlasSprite exterior){
        com.vandorlabs.render.PanelOutlineFrame.emit(FRAME_VERTEX,buffer,FRAME_TEXTURES,vertices,sprite,pane,interior,exterior,false,false,false,false,false,false,1,true);
    }
    private static final com.vandorlabs.render.PanelOutlineFrame.Textures<net.minecraft.client.renderer.texture.TextureAtlasSprite> FRAME_TEXTURES=new com.vandorlabs.render.PanelOutlineFrame.Textures<net.minecraft.client.renderer.texture.TextureAtlasSprite>(){
        public net.minecraft.client.renderer.texture.TextureAtlasSprite edge(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,double[] a,double[] b){return FrameEdgeTextures.edge(sprite,a,b);}
        public boolean authored(net.minecraft.client.renderer.texture.TextureAtlasSprite original,net.minecraft.client.renderer.texture.TextureAtlasSprite edge){return edge!=original||original.getIconName().contains("/frames/");}
        public net.minecraft.client.renderer.texture.TextureAtlasSprite map(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,double[][] points){return FrameEdgeTextures.map(sprite,points);}
        public double unU(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,float u){return sprite.getUnInterpolatedU(u);}
        public double unV(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,float v){return sprite.getUnInterpolatedV(v);}
    };
    private StaticSurfaceMesh outlineFrame(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
            boolean hideLeft,boolean hideRight,boolean hideFront,boolean hideBack,boolean hideLower,boolean hideUpper,int rowAxis,boolean flat,net.minecraft.client.renderer.texture.TextureAtlasSprite pane,net.minecraft.client.renderer.texture.TextureAtlasSprite interior,net.minecraft.client.renderer.texture.TextureAtlasSprite exterior) {
        Capture result=capture();com.vandorlabs.render.PanelOutlineFrame.emit(TEXTURE_VERTEX,result,FRAME_TEXTURES,vertices,sprite,pane,interior,exterior,hideLeft,hideRight,hideFront,hideBack,hideLower,hideUpper,rowAxis,flat);return result.finish();
    }

    /** Apply the standard horizontal housing transform while appending to Forge's shared buffer. */
    void drawPlaced(BufferBuilder buffer,double x,double y,double z,int rotation,int light){
        drawPlacedColored(buffer,x,y,z,rotation,light,1F);
    }
    /** Static glazing shares the placement path while retaining per-pane opacity. */
    void drawPlacedColored(BufferBuilder buffer,double x,double y,double z,int rotation,int light,float opacity){
        boolean normals=buffer.getVertexFormat().hasNormal();
        for(int i=0;i<vertices.length;i+=8){
            double a=vertices[i]/16D,b=vertices[i+1]/16D,c=vertices[i+2]/16D,rx=a,rz=c;
            float nx=vertices[i+5],ny=vertices[i+6],nz=vertices[i+7],fx=nx,fz=nz;
            switch(rotation){case 1:rx=c;rz=1-a;fx=nz;fz=-nx;break;case 2:rx=1-a;rz=1-c;fx=-nx;fz=-nz;break;case 3:rx=1-c;rz=a;fx=-nz;fz=nx;break;default:break;}
            buffer.pos(x+rx,y+b,z+rz).color(1F,1F,1F,opacity).tex(vertices[i+3],vertices[i+4]).lightmap(light>>>16,light&65535);
            if(normals)buffer.normal(fx,ny,fz);buffer.endVertex();
        }
    }
    /** {@link #drawPlaced} as block-local vertex records (position, colour, UV, unused) for chunk quads. */
    int[] placedRecords(double x,double y,double z,int rotation){return placedRecords(x,y,z,rotation,1F);}
    /** Placed records whose vertex alpha carries a glazing opacity. */
    int[] placedRecords(double x,double y,double z,int rotation,float opacity){
        int colour=(Math.round(Math.max(0,Math.min(1,opacity))*255)<<24)|0xFFFFFF;
        int[] out=new int[vertices.length/8*7];
        for(int i=0,o=0;i<vertices.length;i+=8,o+=7){
            double a=vertices[i]/16D,b=vertices[i+1]/16D,c=vertices[i+2]/16D,rx=a,rz=c;
            switch(rotation){case 1:rx=c;rz=1-a;break;case 2:rx=1-a;rz=1-c;break;case 3:rx=1-c;rz=a;break;default:break;}
            out[o]=Float.floatToRawIntBits((float)(x+rx));out[o+1]=Float.floatToRawIntBits((float)(y+b));out[o+2]=Float.floatToRawIntBits((float)(z+rz));
            out[o+3]=colour;out[o+4]=Float.floatToRawIntBits(vertices[i+3]);out[o+5]=Float.floatToRawIntBits(vertices[i+4]);out[o+6]=0;
        }
        return out;
    }
    /** Rigid Segmented Door panel transform; cached atlas vertices stay unchanged. */
    private static final ThreadLocal<double[]> SECTION_VERTEX=ThreadLocal.withInitial(()->new double[6]);
    private static final com.google.common.cache.Cache<TreadKey,float[]> TREADS=com.google.common.cache.CacheBuilder.newBuilder().maximumWeight(4*1024*1024).weigher((TreadKey k,float[] v)->128+v.length*4+k.source.length*4).build();
    private static final class TreadKey {float[] source;int axis,pixels;TreadKey(float[] s,int a,int p){source=s;axis=a;pixels=p;}public int hashCode(){return System.identityHashCode(source)*31+axis*17+pixels;}public boolean equals(Object o){if(!(o instanceof TreadKey))return false;TreadKey k=(TreadKey)o;return source==k.source&&axis==k.axis&&pixels==k.pixels;}}
    private static final ThreadLocal<TreadKey> TREAD_PROBE=ThreadLocal.withInitial(()->new TreadKey(null,0,0));
    static void clearTreads(){TREADS.invalidateAll();TREAD_PROBE.remove();}
    static int treadBytes(){int bytes=0;for(java.util.Map.Entry<TreadKey,float[]> e:TREADS.asMap().entrySet())bytes+=128+e.getValue().length*4+e.getKey().source.length*4;return bytes;}
    private static final ThreadLocal<double[]> TREAD_POSE=ThreadLocal.withInitial(()->new double[6]);
    void drawSection(BufferBuilder buffer,double x,double y,double z,double[] pose,int rotation,int light,int alpha){
        boolean normals=buffer.getVertexFormat().hasNormal(),tread=pose.length>=14&&pose[12]<16;double[] out=SECTION_VERTEX.get(),stripPose=tread?TREAD_POSE.get():null;float[] source=vertices;
        if(tread){TreadKey key=TREAD_PROBE.get();key.source=vertices;key.axis=pose[11]<2?1:0;key.pixels=(int)pose[12];source=TREADS.getIfPresent(key);if(source==null){source=com.vandorlabs.segmented.SegmentedTreads.split(vertices,key.axis,key.pixels);TREADS.put(new TreadKey(vertices,key.axis,key.pixels),source);}}
        for(int i=0;i<source.length;i+=8){
            if(tread&&i%32==0)com.vandorlabs.segmented.SegmentedPanelTransform.treadPose(source,i,pose,stripPose);
            com.vandorlabs.segmented.SegmentedPanelTransform.vertex(source,i,tread?stripPose:pose,rotation,x,y,z,out);
            buffer.pos(out[0],out[1],out[2]).color(255,255,255,alpha).tex(source[i+3],source[i+4]).lightmap(light>>>16,light&65535);
            if(normals)buffer.normal((float)out[3],(float)out[4],(float)out[5]);buffer.endVertex();
        }
    }
    void draw(BufferBuilder buffer,int lightmapA,int lightmapB) {
        for(int i=0;i<vertices.length;i+=8)
            buffer.pos(vertices[i],vertices[i+1],vertices[i+2]).color(255,255,255,255)
                    .tex(vertices[i+3],vertices[i+4]).lightmap(lightmapA,lightmapB)
                    .normal(vertices[i+5],vertices[i+6],vertices[i+7]).endVertex();
    }
    void drawColored(BufferBuilder buffer,int lightmapA,int lightmapB,float r,float g,float b,float a) {
        for(int i=0;i<vertices.length;i+=8)
            buffer.pos(vertices[i],vertices[i+1],vertices[i+2]).color(r,g,b,a)
                    .tex(vertices[i+3],vertices[i+4]).lightmap(lightmapA,lightmapB)
                    .normal(vertices[i+5],vertices[i+6],vertices[i+7]).endVertex();
    }

    /** Rigid blade motion clipped against the doorway after rotating around the rim. */
    StaticSurfaceMesh irisPose(int panel,boolean right,int step){
        if(step==0)return this;
        if(step==31)return EMPTY_IRIS;
        IrisPose key=new IrisPose(this,panel,right,step);
        StaticSurfaceMesh cached=IRIS_POSES.getIfPresent(key);
        if(cached!=null)return cached;
        com.vandorlabs.render.DoorPanelSplit iris=com.vandorlabs.render.DoorPanelSplit.IRIS;
        double t=step/31D,px=iris.pivotX(panel),py=iris.pivotY(panel),angle=Math.toRadians(iris.twist(t));
        double c=Math.cos(angle),s=Math.sin(angle),hand=right?1:0;
        float[] posed=vertices.clone();
        for(int i=0;i<posed.length;i+=8){
            double x=vertices[i]+hand-px,y=vertices[i+1]-py;
            posed[i]=(float)(px-hand+c*x-s*y+(px-1)*1.8*t);
            posed[i+1]=(float)(py+s*x+c*y+(py-1)*1.8*t);
            posed[i+5]=(float)(c*vertices[i+5]-s*vertices[i+6]);
            posed[i+6]=(float)(s*vertices[i+5]+c*vertices[i+6]);
        }
        cached=new StaticSurfaceMesh(posed).box(-hand,0,-2,2-hand,2,2,false);
        IRIS_POSES.put(key,cached);
        return cached;
    }
    private static final StaticSurfaceMesh EMPTY_IRIS=new StaticSurfaceMesh(new float[0]);
    private static final com.google.common.cache.Cache<IrisPose,StaticSurfaceMesh> IRIS_POSES=
            com.google.common.cache.CacheBuilder.newBuilder().maximumWeight(4*1024*1024)
            .weigher((IrisPose k,StaticSurfaceMesh v)->64+4*(v.vertices.length+k.mesh.vertices.length)).build();
    private static final class IrisPose {
        final StaticSurfaceMesh mesh;final int panel,step;final boolean right;
        IrisPose(StaticSurfaceMesh mesh,int panel,boolean right,int step){this.mesh=mesh;this.panel=panel;this.right=right;this.step=step;}
        public int hashCode(){return 31*(31*System.identityHashCode(mesh)+panel)+2*step+(right?1:0);}
        public boolean equals(Object o){if(!(o instanceof IrisPose))return false;IrisPose k=(IrisPose)o;return k.mesh==mesh&&k.panel==panel&&k.step==step&&k.right==right;}
    }

    /** Transform atlas UVs at emission time without copying the cached mesh. */
    void drawColoredMapped(BufferBuilder buffer,int sky,int block,float alpha,net.minecraft.client.renderer.texture.TextureAtlasSprite source,double[] uv){
        double us=(uv[3]-uv[2])/(source.getMaxU()-source.getMinU()),vs=(uv[1]-uv[0])/(source.getMaxV()-source.getMinV());
        for(int i=0;i<vertices.length;i+=8)buffer.pos(vertices[i],vertices[i+1],vertices[i+2]).color(1F,1F,1F,alpha)
            .tex(uv[2]+(vertices[i+3]-source.getMinU())*us,uv[0]+(vertices[i+4]-source.getMinV())*vs).lightmap(sky,block).normal(vertices[i+5],vertices[i+6],vertices[i+7]).endVertex();
    }

    /** Split source quads once, retaining atlas coordinates across the cuts. */
    StaticSurfaceMesh[] xPanels(int hand,boolean caps) {
        return splitPanels(com.vandorlabs.render.DoorPanelSplit.DIAGONAL,hand,caps);
    }
    StaticSurfaceMesh[] splitPanels(com.vandorlabs.render.DoorPanelSplit split,int hand,boolean caps) {
        StaticSurfaceMesh[] panels=new StaticSurfaceMesh[split.panelCount()];
        for(int panel=0;panel<panels.length;panel++) {
            Capture capture=capture();
            for(int offset=0;offset<vertices.length;offset+=32) {
                java.util.List<float[]> polygon=new java.util.ArrayList<>();
                for(int v=0;v<4;v++)polygon.add(Arrays.copyOfRange(vertices,offset+v*8,offset+(v+1)*8));
                polygon=split.clip(polygon,hand,panel);
                for(int v=1;v+1<polygon.size();v++) {
                    emit(capture,polygon.get(0));emit(capture,polygon.get(v));emit(capture,polygon.get(v+1));emit(capture,polygon.get(v+1));
                }
                if(caps&&vertices[offset+7]>.5F&&Math.abs(vertices[offset+2]-9F/16)<1e-6) {
                    for(int v=0;v<polygon.size();v++)for(int plane=0;plane<split.planeCount(panel);plane++){
                        float[][] cap=split.cap(hand,panel,plane,polygon.get(v),polygon.get((v+1)%polygon.size()));
                        if(cap!=null)for(float[] point:cap)emit(capture,point);
                    }
                }
            }
            panels[panel]=capture.finish();
        }
        return panels;
    }


    private static void emit(Capture capture,float[] v) {
        capture.pos(v[0],v[1],v[2]).color(255,255,255,255).tex(v[3],v[4]).normal(v[5],v[6],v[7]).endVertex();
    }

    private static final ThreadLocal<Capture> CAPTURE=ThreadLocal.withInitial(Capture::new);
    static Capture capture() { Capture result=CAPTURE.get();result.used=0;return result; }
    /** Nested mesh emitters must not reset a caller's thread-local capture. */
    static Capture independentCapture() { return new Capture(); }

    /** Captures existing geometry emitters without packing a shader-dependent vertex layout. */
    static final class Capture extends BufferBuilder {
        private float[] data=new float[1024];
        private int used;
        private float x,y,z,u,v,nx,ny,nz;
        private Capture() { super(16); }
        @Override public BufferBuilder pos(double x,double y,double z) { this.x=(float)x;this.y=(float)y;this.z=(float)z;return this; }
        @Override public BufferBuilder tex(double u,double v) { this.u=(float)u;this.v=(float)v;return this; }
        @Override public BufferBuilder normal(float x,float y,float z) { nx=x;ny=y;nz=z;return this; }
        @Override public BufferBuilder color(int r,int g,int b,int a) {
            if(r!=255 || g!=255 || b!=255 || a!=255)throw new IllegalArgumentException("Static surface must use white vertex color");
            return this;
        }
        @Override public BufferBuilder lightmap(int a,int b) { return this; }
        @Override public void endVertex() {
            if(used+8>data.length)data=Arrays.copyOf(data,data.length*2);
            data[used++]=x;data[used++]=y;data[used++]=z;data[used++]=u;data[used++]=v;
            data[used++]=nx;data[used++]=ny;data[used++]=nz;
        }
        StaticSurfaceMesh finish() {
            if((used/8)%4!=0)throw new IllegalStateException("Incomplete static surface quad");
            return new StaticSurfaceMesh(Arrays.copyOf(data,used));
        }
    }
}
