package com.vandorlabs.client;

import com.vandorlabs.render.IrisDoorMesh;
import com.vandorlabs.render.IrisDoorMesh.Artwork;
import com.vandorlabs.tiles.ScreenHousingTextures;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Forge rendering for the common iris blade and casting mesh. */
final class IrisDoorArtwork {
    private static final ResourceLocation FRAME=texture("shutter_frame");
    private static final ResourceLocation[][] LEAF_SKINS=new ResourceLocation[Artwork.values().length][5];
    private static final IrisDoorMesh MESH=new IrisDoorMesh();
    private static final Writer WRITER=new Writer();
    static {
        for(Artwork artwork:Artwork.values())if(artwork!=Artwork.DOOR)
            for(int count=4;count<=8;count++)
                LEAF_SKINS[artwork.ordinal()][count-4]=texture(artwork.texture(count));
    }

    private static ResourceLocation texture(String name){return new ResourceLocation("vandorlabs","textures/iris/"+name+".png");}

    static void draw(TileEntitySpaceDoor tile,float progress,boolean right,boolean paired,int light,double halfWidth,double halfHeight){
        int choice=tile.getFaceTexture(),count=tile.irisBlades();
        Artwork artwork=ScreenHousingTextures.irisArtwork(choice)
                ?Artwork.fromChoice(ScreenHousingTextures.IDS[ScreenHousingTextures.canonicalChoice(choice)]):Artwork.DOOR;
        boolean full=tile.fullIris();
        prepare(right,paired,full,light,halfWidth,halfHeight,0);
        if(!full)drawHousing(tile,false);
        if(artwork==Artwork.DOOR){
            boolean missingFile=choice>=com.vandorlabs.tiles.FilesystemTextures.ID_BASE&&ScreenHousingTextures.localIndex(choice)==0;
            int fallback=ScreenHousingTextures.doorIndex(tile.getDesign(),tile.getDetail());
            TextureMap atlas=Minecraft.getMinecraft().getTextureMapBlocks();
            TextureAtlasSprite sprite=atlas.getAtlasSprite(ScreenHousingTextures.fullTexture(choice<0||missingFile?fallback:choice));
            if(sprite==atlas.getMissingSprite())sprite=atlas.getAtlasSprite(ScreenHousingTextures.fullTexture(fallback));
            WRITER.begin(TextureMap.LOCATION_BLOCKS_TEXTURE,sprite);
        }else WRITER.begin(LEAF_SKINS[artwork.ordinal()][count-4],null);
        MESH.blades(artwork,count,progress,WRITER);
        Tessellator.getInstance().draw();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
    }

    static void drawDiagonalFrame(TileEntitySpaceDoor tile,boolean right,boolean paired,int light,double halfWidth,double halfHeight){
        prepare(right,paired,false,light,halfWidth,halfHeight,tile.isSliding()?0:5.24/16);
        drawHousing(tile,true);
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
    }

    private static void prepare(boolean right,boolean paired,boolean full,int light,double halfWidth,double halfHeight,double depth){
        MESH.configure((paired?2:1)*halfWidth,2*halfHeight,paired,right,full);
        double scale=MESH.blockPerPixel();
        GlStateManager.translate(paired?(right?0:1):.5,1,depth);
        GlStateManager.scale(scale/halfWidth,scale/halfHeight,1);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.color(1,1,1,1);
        WRITER.light=light;
    }

    private static void drawHousing(TileEntitySpaceDoor tile,boolean extendRails){
        drawFrameFaces(false,extendRails,tile.frameAppearance.front>=0?tile.frameAppearance.rail(""):null);
        drawFrameFaces(true,extendRails,tile.frameAppearance.interior>=0?tile.frameAppearance.interior(""):null);
    }

    private static void drawFrameFaces(boolean wall,boolean extendRails,String spriteName){
        TextureAtlasSprite sprite=spriteName==null?null:Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(spriteName);
        WRITER.begin(sprite==null?FRAME:TextureMap.LOCATION_BLOCKS_TEXTURE,sprite);
        MESH.frame(wall,extendRails,sprite!=null,WRITER);
        Tessellator.getInstance().draw();
    }

    private static final class Writer implements IrisDoorMesh.VertexSink {
        final BufferBuilder buffer=Tessellator.getInstance().getBuffer();
        int light;
        TextureAtlasSprite sprite;

        void begin(ResourceLocation skin,TextureAtlasSprite sprite){
            this.sprite=sprite;
            Minecraft.getMinecraft().getTextureManager().bindTexture(skin);
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
            buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        }

        @Override public void vertex(double x,double y,double z,double u,double v,int shade,float nx,float ny,float nz){
            buffer.pos(x,y,z).color(shade,shade,shade,255)
                    .tex(sprite==null?u:sprite.getInterpolatedU(u*16),sprite==null?v:sprite.getInterpolatedV(v*16))
                    .lightmap(light>>>16,light&65535).normal(nx,ny,nz).endVertex();
        }
    }

    private IrisDoorArtwork(){}
}
