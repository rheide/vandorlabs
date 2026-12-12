package com.vandorlabs.circuit;

import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.util.*;
import net.minecraft.util.math.Vec3i;
import java.util.*;

@net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class CircuitRenderer extends TileEntitySpecialRenderer<CircuitTile> {
    private static final Map<CircuitDesign,Binding> bindings=new WeakHashMap<>();
    private static final Map<Artwork,Image> images=new LinkedHashMap<>(32,.75f,true);
    private static long frame;
    private static final class Artwork {
        final int[] pixels;
        final int hash;
        Artwork(int[] pixels){this.pixels=pixels;hash=Arrays.hashCode(pixels);}
        @Override public int hashCode(){return hash;}
        @Override public boolean equals(Object other){return other instanceof Artwork && Arrays.equals(pixels,((Artwork)other).pixels);}
    }
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    private static final class Binding {
        final long revision;
        final Image image;
        Binding(long revision,Image image){this.revision=revision;this.image=image;}
    }
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    private static final class Image {
        final ResourceLocation id;
        long used;
        boolean disposed;
        Image(Artwork art){
            DynamicTexture texture=new DynamicTexture(128,128);
            System.arraycopy(art.pixels,0,texture.getTextureData(),0,art.pixels.length);
            id=Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("circuit",texture);
            texture.updateDynamicTexture();
        }
        void dispose(){
            Minecraft.getMinecraft().getTextureManager().deleteTexture(id);
            disposed=true;
        }
    }
    public static void beginFrame(){
        frame++;
        if(images.size()<=64)return;
        Iterator<Image> it=images.values().iterator();
        while(it.hasNext() && images.size()>64){
            Image image=it.next();
            if(image.used<frame-1){image.dispose();it.remove();}
        }
    }
    private static int[] raster(CircuitDesign design,int size) {
        int[] result=new int[size*size];
        for(int y=0;y<size;y++)for(int x=0;x<size;x++){
            int band=x+y;
            result[y*size+x]=band>size*3/4&&band<size*5/4?0xffbb8121:0xffd6a538;
        }
        int stampSize=Math.max(1,size/16);
        CircuitBoardAccess access=new CircuitBoardAccess(design);
        Map<IBlockState,int[]> stamps=new IdentityHashMap<>();
        for(int row=0;row<16;row++)for(int col=0;col<16;col++){
            int i=row*16+col;
            IBlockState state=access.appearance(i);if(state.getBlock()==Blocks.AIR)continue;
            int[] stamp;int turns=0;
            if(stampSize>1 && design.nested(i)!=null){
                CircuitDesign child=new CircuitDesign();child.read(design.nested(i));stamp=raster(child,stampSize);
                turns=(design.top(i).getHorizontalIndex()-EnumFacing.NORTH.getHorizontalIndex()+4)%4;
            }else stamp=stamps.computeIfAbsent(state,key->com.vandorlabs.client.constructors.BuilderItemGeometry.topView(key,stampSize));
            for(int y=0;y<stampSize;y++)for(int x=0;x<stampSize;x++){
                int u=x,v=y;
                for(int turn=0;turn<turns;turn++){int old=u;u=v;v=stampSize-1-old;}
                int color=stamp[v*stampSize+u];
                if((color>>>24)>63)result[(row*size/16+y)*size+col*size/16+x]=color;
            }
        }
        if(size>=8){
            int width=Math.max(1,size/8),start=(size-width)/2;
            for(int pixel=start;pixel<start+width;pixel++)for(int inset=0;inset<Math.max(1,size/32);inset++){
                result[inset*size+pixel]=0xff000000|design.port(0).color;
                result[pixel*size+size-1-inset]=0xff000000|design.port(1).color;
                result[(size-1-inset)*size+pixel]=0xff000000|design.port(2).color;
                result[pixel*size+inset]=0xff000000|design.port(3).color;
            }
        }
        return result;
    }
    private static void bind(CircuitDesign design){
        Binding binding=bindings.get(design);
        if(binding==null || binding.revision!=design.revision() || binding.image.disposed){
            Artwork art=new Artwork(raster(design,128));
            Image image=images.get(art);
            if(image==null){image=new Image(art);images.put(art,image);}
            binding=new Binding(design.revision(),image);
            bindings.put(design,binding);
        }
        binding.image.used=frame;
        Minecraft.getMinecraft().getTextureManager().bindTexture(binding.image.id);
    }
    public static void checkWorkingSet(){
        clear();
        CircuitDesign[] plates=new CircuitDesign[66];
        for(int i=0;i<plates.length;i++){
            plates[i]=new CircuitDesign();
            plates[i].put(Math.min(i,64),Blocks.DIRT.getDefaultState(),net.minecraft.item.ItemStack.EMPTY);
            bind(plates[i]);
        }
        if(images.size()!=65)throw new IllegalStateException("Identical circuit artwork was not shared");
        Binding first=bindings.get(plates[0]);
        for(int frame=0;frame<3;frame++){beginFrame();for(CircuitDesign plate:plates)bind(plate);}
        if(first.image.disposed||bindings.get(plates[0])!=first)throw new IllegalStateException("Visible circuit textures were evicted");
        beginFrame();beginFrame();
        if(images.size()!=64)throw new IllegalStateException("Idle circuit textures were retained");
        clear();
    }
    private static final Map<net.minecraft.item.ItemStack,CircuitDesign> items=new WeakHashMap<>();
    public static void clear(){
        for(Image image:images.values())image.dispose();
        images.clear();bindings.clear();items.clear();
    }
    public static void installItem(){
        net.minecraft.item.Item item=net.minecraft.item.Item.getByNameOrId("vandorlabs:circuit");
        item.setTileEntityItemStackRenderer(new ItemRenderer());
    }
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    private static final class ItemRenderer extends net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer {
        @Override public void renderByItem(net.minecraft.item.ItemStack stack,float partial){
            Minecraft mc=Minecraft.getMinecraft();
            CircuitDesign design=items.get(stack);
            if(design==null){design=new CircuitDesign();if(stack.hasTagCompound())design.read(stack.getTagCompound().getCompoundTag(CircuitDesign.KEY));items.put(stack,design);}
            GlStateManager.pushMatrix();
            try{
                mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
                GlStateManager.pushMatrix();GlStateManager.rotate(-90,0,1,0);
                mc.getBlockRendererDispatcher().renderBlockBrightness(net.minecraft.block.Block.getBlockFromItem(stack.getItem()).getDefaultState(),1);
                GlStateManager.popMatrix();GlStateManager.translate(0,.126,0);renderPreview(design);
                contacts(design,EnumFacing.UP,EnumFacing.NORTH,.5,0,.5,0,false,15728880);
            }finally{GlStateManager.popMatrix();}
        }
    }
    public static void board(TileEntityConstructor tile){
        GlStateManager.pushMatrix();
        GlStateManager.translate(CircuitWorkbench.X,1,CircuitWorkbench.Z);
        GlStateManager.scale(CircuitWorkbench.WIDTH,CircuitWorkbench.WIDTH,CircuitWorkbench.WIDTH);
        renderCells(tile.circuitTest.display(tile.circuitBoard));
        contacts(tile.circuitBoard,EnumFacing.UP,EnumFacing.NORTH,.5,.001,.5,1./24,true,15728880);
        GlStateManager.popMatrix();
        BlockRendererDispatcher dispatcher=Minecraft.getMinecraft().getBlockRendererDispatcher();
        net.minecraft.block.Block button=net.minecraft.block.Block.getBlockFromName("vandorlabs:push_button");
        for(int i=0;i<4;i++){
            IBlockState state=button.getDefaultState().withProperty(com.vandorlabs.blocks.BlockVandorSwitch.FACING,EnumFacing.UP)
                    .withProperty(com.vandorlabs.blocks.BlockVandorSwitch.ON,tile.circuitTest.pressed(i));
            GlStateManager.pushMatrix();
            GlStateManager.translate(CircuitWorkbench.buttonX(i),1.002,CircuitWorkbench.buttonZ(i));
            GlStateManager.scale(.5,.5,.5);GlStateManager.translate(-.5,0,-.5);
            dispatcher.getBlockModelRenderer().renderModelBrightnessColor(state,dispatcher.getModelForState(state),1,1,1,1);
            GlStateManager.popMatrix();
        }
    }
    public static void renderCells(CircuitDesign design){
        GlStateManager.pushMatrix();
        GlStateManager.scale(1/16f,1/16f,1/16f);
        CircuitBoardAccess access=new CircuitBoardAccess(design);
        for(int i=0;i<256;i++){
            IBlockState state=access.appearance(i);
            if(state.getBlock()==Blocks.AIR)continue;
            GlStateManager.pushMatrix();GlStateManager.translate(i%16,0,i/16);GlStateManager.rotate(-90,0,1,0);
            Minecraft.getMinecraft().getBlockRendererDispatcher().renderBlockBrightness(state,1);
            GlStateManager.popMatrix();
            if(design.nested(i)!=null){
                bind(design);int x=i%16,z=i/16;
                BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(7,com.vandorlabs.client.BlockSurfaceFormat.get());
                for(int k=0;k<4;k++){int u=k>=2?1:0,v=k==1||k==2?1:0;vertex(b,x+u,.13,z+v,(x+u)/16d,(z+v)/16d,EnumFacing.UP,15728880);}
                Tessellator.getInstance().draw();Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            }
        }
        GlStateManager.popMatrix();
    }
    public static void renderPreview(CircuitDesign design){
        bind(design);GlStateManager.color(1,1,1,1);
        BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(7,com.vandorlabs.client.BlockSurfaceFormat.get());
        vertex(b,0,.001,0,0,0,EnumFacing.UP,15728880);vertex(b,0,.001,1,0,1,EnumFacing.UP,15728880);
        vertex(b,1,.001,1,1,1,EnumFacing.UP,15728880);vertex(b,1,.001,0,1,0,EnumFacing.UP,15728880);
        Tessellator.getInstance().draw();
    }
    private static void vertex(BufferBuilder buffer,double x,double y,double z,double u,double v,EnumFacing normal,int light){
        buffer.pos(x,y,z).color(255,255,255,255).tex(u,v).lightmap(light&65535,light>>>16)
                .normal(normal.getFrontOffsetX(),normal.getFrontOffsetY(),normal.getFrontOffsetZ()).endVertex();
    }
    /** Face-local coordinates keep the artwork and the relief aligned on all six mounts. */
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    private static final class Relief {
        final BufferBuilder b;
        final EnumFacing normal,top,right;
        final double x,y,z;
        final int light;
        static final double PIXEL=1./16;
        Relief(BufferBuilder b,EnumFacing normal,EnumFacing top,double x,double y,double z,int light){
            this.b=b;this.normal=normal;this.top=top;right=CircuitTile.rightEdge(normal,top);
            this.x=x;this.y=y;this.z=z;this.light=light;
        }
        void point(double u,double v,double depth,double texU,double texV,EnumFacing face){
            vertex(b,x+(u-.5)*right.getFrontOffsetX()+(.5-v)*top.getFrontOffsetX()+depth*normal.getFrontOffsetX(),
                    y+(u-.5)*right.getFrontOffsetY()+(.5-v)*top.getFrontOffsetY()+depth*normal.getFrontOffsetY(),
                    z+(u-.5)*right.getFrontOffsetZ()+(.5-v)*top.getFrontOffsetZ()+depth*normal.getFrontOffsetZ(),
                    texU,texV,face,light);
        }
        void wall(double u,double v,double endU,double endV,EnumFacing face){
            double a=(u+endU)/2-(face==right?1:face==right.getOpposite()?-1:0)/256.,
                    c=(v+endV)/2+(face==top?1:face==top.getOpposite()?-1:0)/256.;
            point(u,v,0,a,c,face);point(endU,endV,0,a,c,face);
            point(endU,endV,PIXEL,a,c,face);point(u,v,PIXEL,a,c,face);
        }
        void pad(double u,double v,double w,double h){
            point(u,v,PIXEL,u,v,normal);point(u,v+h,PIXEL,u,v+h,normal);
            point(u+w,v+h,PIXEL,u+w,v+h,normal);point(u+w,v,PIXEL,u+w,v,normal);
            wall(u,v,u,v+h,right.getOpposite());wall(u,v+h,u+w,v+h,top.getOpposite());
            wall(u+w,v+h,u+w,v,right);wall(u+w,v,u,v,top);
        }
        void draw(CircuitDesign design){
            // An insert includes any contact artwork beneath it. Children remain part of its flat raster.
            for(int cell:design.etchPath())if(design.nested(cell)!=null)
                pad((cell%16)*PIXEL,(cell/16)*PIXEL,PIXEL,PIXEL);
            for(int i=7;i<=8;i++){
                if(design.nested(i)==null)pad(i*PIXEL,0,PIXEL,PIXEL/2);
                if(design.nested(240+i)==null)pad(i*PIXEL,1-PIXEL/2,PIXEL,PIXEL/2);
                if(design.nested(i*16)==null)pad(0,i*PIXEL,PIXEL/2,PIXEL);
                if(design.nested(i*16+15)==null)pad(1-PIXEL/2,i*PIXEL,PIXEL/2,PIXEL);
            }
        }
    }

    /** Sample the same colored edge texel as the face, including on walls and in the item renderer. */
    private static void contacts(CircuitDesign design,EnumFacing normal,EnumFacing top,double cx,double cy,double cz,
                                 double extension,boolean board,int light){
        bind(design);
        EnumFacing right=CircuitTile.rightEdge(normal,top);
        EnumFacing[] edges={top,right,top.getOpposite(),right.getOpposite()};
        BufferBuilder b=Tessellator.getInstance().getBuffer();
        b.begin(7,com.vandorlabs.client.BlockSurfaceFormat.get());
        if(!board)new Relief(b,normal,top,cx,cy,cz,light).draw(design);
        for(int side=0;side<4;side++){
            EnumFacing edge=edges[side],tangent=edges[(side+1)%4];
            double u=side==1?127.5/128:side==3?.5/128:.5;
            double v=side==0?.5/128:side==2?127.5/128:.5;
            for(int k=0;k<4;k++){
                double across=(k==0||k==1?-.0625:.0625);
                boolean inner=k==1||k==2;
                double radius=board?.5+(inner?0:extension):.5004;
                double height=board?0:(inner?0:-.125);
                vertex(b,cx+radius*edge.getFrontOffsetX()+across*tangent.getFrontOffsetX()+height*normal.getFrontOffsetX(),
                        cy+radius*edge.getFrontOffsetY()+across*tangent.getFrontOffsetY()+height*normal.getFrontOffsetY(),
                        cz+radius*edge.getFrontOffsetZ()+across*tangent.getFrontOffsetZ()+height*normal.getFrontOffsetZ(),
                        u,v,board?normal:edge,light);
            }
        }
        Tessellator.getInstance().draw();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
    }
    public void render(CircuitTile tile,double x,double y,double z,float partial,int stage,float alpha){
        EnumFacing normal=tile.normal(),up=tile.edge(0),right=tile.edge(1);
        Vec3i n=normal.getDirectionVec(),r=right.getDirectionVec(),t=up.getDirectionVec();
        double cx=x+.5-.374*n.getX(),cy=y+.5-.374*n.getY(),cz=z+.5-.374*n.getZ();
        int light=tile.getWorld().getCombinedLight(tile.getPos(),0);
        bind(tile.design);
        BufferBuilder b=Tessellator.getInstance().getBuffer();
        b.begin(7,com.vandorlabs.client.BlockSurfaceFormat.get());
        for(int i=0;i<4;i++){
            double u=i>=2?1:0,v=i==1||i==2?1:0;
            vertex(b,cx+(u-.5)*r.getX()+(.5-v)*t.getX(),cy+(u-.5)*r.getY()+(.5-v)*t.getY(),cz+(u-.5)*r.getZ()+(.5-v)*t.getZ(),u,v,normal,light);
        }
        Tessellator.getInstance().draw();
        contacts(tile.design,normal,up,cx,cy,cz,0,false,light);
    }
}
