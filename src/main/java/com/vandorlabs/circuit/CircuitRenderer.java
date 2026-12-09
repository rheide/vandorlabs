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
        int[] result=new int[size*size];
        Map<Integer,int[]> children=new HashMap<>();
        for(int y=0;y<size;y++)for(int x=0;x<size;x++){
            int col=x*16/size,row=y*16/size,index=row*16+col;
            int cellSize=Math.max(1,size/16),u=x%cellSize,v=y%cellSize;
            IBlockState state=design.state(index);
            int color=0xff244331;
            if(state.getBlock()!=Blocks.AIR){
                if(cellSize>=2 && design.nested(index)!=null){
                    int[] child=children.get(index);
                    if(child==null){CircuitDesign nested=new CircuitDesign();nested.read(design.nested(index));child=raster(nested,cellSize);children.put(index,child);}
                    color=child[v*cellSize+u];
                }else{
                    IBakedModel model=Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(state);
                    List<BakedQuad> faces=model.getQuads(state,EnumFacing.UP,0);
                    TextureAtlasSprite sprite=faces.isEmpty()?model.getParticleTexture():faces.get(0).getSprite();
                    if(sprite.getFrameCount()>0){
                        int w=sprite.getIconWidth(),h=sprite.getIconHeight();
                        int pixel=sprite.getFrameTextureData(0)[0][(v*h/cellSize)*w+u*w/cellSize];
                        if((pixel>>>24)>96)color=pixel|0xff000000;
                    }
                }
            }
            result[y*size+x]=color;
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
    public static void board(TileEntityConstructor tile){
        GlStateManager.pushMatrix();
        GlStateManager.translate(1,1,1);
        renderCells(tile.circuitBoard);
        GlStateManager.popMatrix();
    }
    public static void renderCells(CircuitDesign design){
        GlStateManager.pushMatrix();
        GlStateManager.scale(1/16f,1/16f,1/16f);
        for(int i=0;i<256;i++){
            IBlockState state=design.state(i);
            if(state.getBlock()==Blocks.AIR)continue;
            GlStateManager.pushMatrix();GlStateManager.translate(i%16,0,i/16);GlStateManager.rotate(-90,0,1,0);
            Minecraft.getMinecraft().getBlockRendererDispatcher().renderBlockBrightness(state,1);
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
    }
    public static void renderPreview(CircuitDesign design){
        bind(design);GlStateManager.color(1,1,1,1);
        BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(7,DefaultVertexFormats.POSITION_TEX);
        b.pos(0,.001,0).tex(0,0).endVertex();b.pos(0,.001,1).tex(0,1).endVertex();
        b.pos(1,.001,1).tex(1,1).endVertex();b.pos(1,.001,0).tex(1,0).endVertex();
        Tessellator.getInstance().draw();
    }
    public void render(CircuitTile tile,double x,double y,double z,float partial,int stage,float alpha){
        EnumFacing normal=tile.normal(),up=tile.edge(0),right=tile.edge(1);
        Vec3i n=normal.getDirectionVec(),r=right.getDirectionVec(),t=up.getDirectionVec();
        double cx=x+.5-.374*n.getX(),cy=y+.5-.374*n.getY(),cz=z+.5-.374*n.getZ();
        bind(tile.design);
        BufferBuilder b=Tessellator.getInstance().getBuffer();
        b.begin(7,DefaultVertexFormats.POSITION_TEX);
        for(int i=0;i<4;i++){
            double u=i>=2?1:0,v=i==1||i==2?1:0;
            b.pos(cx+(u-.5)*r.getX()+(.5-v)*t.getX(),cy+(u-.5)*r.getY()+(.5-v)*t.getY(),cz+(u-.5)*r.getZ()+(.5-v)*t.getZ()).tex(u,v).endVertex();
        }
        Tessellator.getInstance().draw();
    }
}
