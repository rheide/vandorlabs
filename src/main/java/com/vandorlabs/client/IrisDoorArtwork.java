package com.vandorlabs.client;

import com.vandorlabs.tiles.ScreenHousingTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import java.util.HashMap;
import java.util.Map;

/** Both leaves sample the same mechanical pose, including the fixed inset corners. */
final class IrisDoorArtwork {
    private static final Map<Integer,ResourceLocation> SHEETS=new HashMap<>();
    static void draw(int choice,float progress,boolean right,boolean paired,int light){
        int frame=Math.round(Math.max(0,Math.min(1,progress))*31);
        double u=(frame%8+(paired&&right?.5:0))/8D, v=(frame/8)/4D;
        double du=(paired?.5:1)/8, dv=.25;
        Minecraft.getMinecraft().getTextureManager().bindTexture(SHEETS.computeIfAbsent(choice,
                c->new ResourceLocation("vandorlabs","textures/iris/"+ScreenHousingTextures.IDS[c]+".png")));
        GlStateManager.color(1,1,1,1);GlStateManager.enableAlpha();GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
        GlStateManager.disableLighting();
        BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        for(int side=0;side<2;side++){
            for(int i=0;i<4;i++){
                int corner=side==0?i:3-i;
                boolean high=corner==1||corner==2,east=corner>=2;
                b.pos(east?1:0,high?2:0,(side==0?7:9)/16D).color(255,255,255,255)
                    .tex(east?u+du:u,high?v:v+dv).lightmap(light>>>16,light&65535).normal(0,0,side==0?-1:1).endVertex();
            }
        }
        Tessellator.getInstance().draw();GlStateManager.enableLighting();
    }
    private IrisDoorArtwork(){}
}
