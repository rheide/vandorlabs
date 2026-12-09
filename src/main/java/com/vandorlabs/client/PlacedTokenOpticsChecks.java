package com.vandorlabs.client;

import com.vandorlabs.exhibits.PlacedTokenTile;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.machines.BlockRecipeData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;
import java.awt.image.BufferedImage;

/** Compare fixed-pose model fragments against an opaque control and two backgrounds. */
final class PlacedTokenOpticsChecks {
    private static final int SIZE = 192;
    static void run(Minecraft mc, BlockPos origin) {
        check(mc,(PlacedTokenTile)mc.world.getTileEntity(origin),"vehicle");
        check(mc,(PlacedTokenTile)mc.world.getTileEntity(origin.east()),"catalog structure");
        check(mc,(PlacedTokenTile)mc.world.getTileEntity(origin.east(2)),"circuit");
        ItemStack chip=new ItemStack(ModItems.DATA_CHIP);
        BlockRecipeData.write(chip,new ItemStack(Blocks.QUARTZ_BLOCK));
        PlacedTokenTile sample=new PlacedTokenTile();
        sample.setToken(chip,0);
        check(mc,sample,"digitized block");
    }
    private static void check(Minecraft mc,PlacedTokenTile tile,String kind) {
        BufferedImage solid=image(mc,tile,false,0),black=image(mc,tile,true,0),white=image(mc,tile,true,1);
        int visible=0, translucent=0, measured=0;
        double red=0,blue=0;
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
            int src=solid.getRGB(x,y),dark=black.getRGB(x,y),light=white.getRGB(x,y);
            if ((src&0xffffff)==0) continue;
            visible++;
            int delta=((light>>>8)&255)-((dark>>>8)&255);
            if(delta>=3 && delta<=65)translucent++;
            int r=(src>>>16)&255,b=src&255;
            if(r>25 && b>25 && delta>=3 && delta<=65) {
                red+=(double)((dark>>>16)&255)/r;
                blue+=(double)(dark&255)/b;
                measured++;
            }
        }
        if(visible<20 || translucent<visible/20 || measured<5 || blue-red<.025*measured)
            throw new IllegalStateException(kind+" projection optics: visible="+visible+", translucent="+translucent+
                    ", color samples="+measured+", red and blue throughput="+red/Math.max(1,measured)+"/"+blue/Math.max(1,measured));
        System.out.println("[vandorlabs] placed token optics "+kind+" pixels="+visible+" translucent="+translucent+
                " red="+red/measured+" blue="+blue/measured);
    }
    private static BufferedImage image(Minecraft mc,PlacedTokenTile tile,boolean projected,float background) {
        Framebuffer frame=new Framebuffer(SIZE,SIZE,true);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(-.68,.68,-.68,.68,-4,4);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        try(TurntableRenderState state=new TurntableRenderState()){
            frame.bindFramebuffer(true);
            GlStateManager.loadIdentity();
            GlStateManager.clearColor(background,background,background,1);
            GlStateManager.depthMask(true);
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT|GL11.GL_DEPTH_BUFFER_BIT);
            GlStateManager.enableDepth();GlStateManager.disableFog();GlStateManager.disableLighting();GlStateManager.disableBlend();
            GlStateManager.rotate(32,1,0,0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
            if(projected)PlacedTokenRenderer.projectionBlend();
            PlacedTokenRenderer.model(tile,16);
            return ScreenShotHelper.createScreenshot(SIZE,SIZE,frame);
        }finally{
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_PROJECTION);GlStateManager.popMatrix();GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            frame.deleteFramebuffer();mc.getFramebuffer().bindFramebuffer(true);
        }
    }
}
