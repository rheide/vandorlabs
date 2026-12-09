package com.vandorlabs.client;

import com.vandorlabs.exhibits.PlacedTokenTile;

import com.vandorlabs.client.constructors.BuilderRecipePreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

@net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class PlacedTokenRenderer extends TileEntitySpecialRenderer<PlacedTokenTile> {
    // The model floats about eleven pixels above its emitter. Keep its size independent of the throw.
    private static final double HEIGHT = 11 / 16.0;
    private static final float OPACITY = .84f;

    @Override public void render(PlacedTokenTile tile, double x, double y, double z, float partial, int stage, float alpha) {
        ItemStack stack = tile.appearance();
        if (stack.isEmpty()) return;
        GlStateManager.pushMatrix();
        try (TurntableRenderState state = new TurntableRenderState()) {
            GlStateManager.translate(x + .5, y + .026, z + .5);
            int pass = net.minecraftforge.client.MinecraftForgeClient.getRenderPass();
            if (pass != 1) {
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.rotate(tile.angle(), 0, 1, 0);
                    GlStateManager.rotate(-90, 1, 0, 0);
                    GlStateManager.scale(.65,.65,.5);
                    Minecraft.getMinecraft().getRenderItem().renderItem(stack,ItemCameraTransforms.TransformType.NONE);
                } finally { GlStateManager.popMatrix(); }
            }
            if (pass == 0 || !tile.projecting()) return;
            double ticks = VehicleShapeRenderer.ticks();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
            beam(ticks);
            GlStateManager.translate(0, HEIGHT + .018 * Math.sin(ticks * .09), 0);
            projectionBlend();
            model(tile,ticks);
        } finally { GlStateManager.popMatrix(); }
    }

    static void projectionBlend() {
        // Vertex colors and atlas textures belong to the original model. The source factor
        // cools those colors, while the independently weighted scene remains visible through it.
        GlStateManager.enableBlend();
        GL14.glBlendColor(OPACITY * .88f, OPACITY * .95f, OPACITY, OPACITY);
        GlStateManager.tryBlendFuncSeparate(GL11.GL_CONSTANT_COLOR,
                GL11.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_CONSTANT_ALPHA,
                GL11.GL_ONE_MINUS_CONSTANT_ALPHA);
    }

    static void model(PlacedTokenTile tile,double ticks) {
        ItemStack stack = tile.appearance();
        float yaw = (float) (ticks * 1.4 % 360);
        if (tile.circuit()!=null) {
            GlStateManager.rotate(yaw,0,1,0);
            GlStateManager.translate(-.5,0,-.5);
            Minecraft.getMinecraft().getTextureManager().bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
            com.vandorlabs.circuit.CircuitRenderer.renderCells(tile.circuit());
        } else if (tile.designs().isEmpty()) {
            VehicleShapeRenderer.project(VehicleShapeRenderer.shape(stack.getTagCompound()), .85f, yaw, stack.getMetadata());
        } else {
            int page = (int) Math.floorMod((long)(ticks / 100), (long)tile.designs().size());
            String design = tile.designs().get(page);
            double scale = .95 / BuilderRecipePreview.extent(design, stack);
            GlStateManager.scale(scale,scale,scale);
            BuilderRecipePreview.project(design,stack,yaw);
        }
    }
    private static void beam(double ticks) {
        GlStateManager.disableLighting();
        RedstoneScreenRenderer.bindWhite();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.depthMask(false);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.setTranslation(0,0,0);
        b.begin(7,BlockSurfaceFormat.get());
        double phase = ticks * .065;
        double scan = (ticks % 46) / 46;
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16, c = (i + 1) * Math.PI / 16;
            int brightness = (int)(95 + 38 * Math.cos(a * 3 - phase));
            vertex(b,a,.045,.032,brightness);
            vertex(b,c,.045,.032,brightness);
            vertex(b,c,.34,HEIGHT * .8,27);
            vertex(b,a,.34,HEIGHT * .8,27);
            ring(b,a,c,.11,.017,.041,220);
            if (i % 8 < 6) {
                ring(b,a+phase,c+phase,.34,.014,HEIGHT * .52,180);
                ring(b,a-phase,c-phase,.37,.01,HEIGHT * (.67 + .54 * scan),(int)(175 * Math.sin(Math.PI * scan)));
            }
        }
        Tessellator.getInstance().draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
    }
    private static void ring(BufferBuilder b,double a,double c,double radius,double width,double y,int alpha) {
        vertex(b,a,radius-width,y,alpha);
        vertex(b,c,radius-width,y,alpha);
        vertex(b,c,radius,y,alpha);
        vertex(b,a,radius,y,alpha);
    }
    private static void vertex(BufferBuilder b,double angle,double radius,double height,int alpha) {
        b.pos(Math.cos(angle)*radius,height,Math.sin(angle)*radius).color(16,190,228,alpha).tex(.5,.5).lightmap(240,240).normal(0,1,0).endVertex();
    }
}
