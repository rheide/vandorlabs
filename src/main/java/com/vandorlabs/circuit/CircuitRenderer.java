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
    private static final Map<CircuitDesign,Image> images=new LinkedHashMap<>(32,.75f,true);
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    private static final class Image {
        final DynamicTexture pixels=new DynamicTexture(128,128);
        final ResourceLocation id=Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("circuit",pixels);
        long revision=-1;
    }
    private static int[] raster(CircuitDesign design,int size) {
        int[] result=new int[size*size];Arrays.fill(result,0xff244331);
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
        if(size>=16)for(int pixel=size*7/16;pixel<size*9/16;pixel++){
            result[pixel]=result[(size-1)*size+pixel]=result[pixel*size]=result[pixel*size+size-1]=0xffbc392e;
        }
        return result;
    }
    private static void bind(CircuitDesign design){
        Image image=images.get(design);
        if(image==null){
            if(images.size()>=64){Iterator<Image> it=images.values().iterator();Minecraft.getMinecraft().getTextureManager().deleteTexture(it.next().id);it.remove();}
            image=new Image();images.put(design,image);
        }
        if(image.revision!=design.revision()){
            int[] pixels=raster(design,128);
            System.arraycopy(pixels,0,image.pixels.getTextureData(),0,pixels.length);
            image.pixels.updateDynamicTexture();image.revision=design.revision();
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(image.id);
    }
    private static final Map<net.minecraft.item.ItemStack,CircuitDesign> items=new WeakHashMap<>();
    public static void clear(){
        for(Image image:images.values())Minecraft.getMinecraft().getTextureManager().deleteTexture(image.id);
        images.clear();items.clear();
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
            }finally{GlStateManager.popMatrix();}
        }
    }
    public static void board(TileEntityConstructor tile){
        GlStateManager.pushMatrix();
        GlStateManager.translate(CircuitWorkbench.X,1,CircuitWorkbench.Z);
        GlStateManager.scale(CircuitWorkbench.WIDTH,CircuitWorkbench.WIDTH,CircuitWorkbench.WIDTH);
        renderCells(tile.circuitBoard);
        GlStateManager.popMatrix();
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
    }
}
