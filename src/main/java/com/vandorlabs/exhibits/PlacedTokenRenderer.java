package com.vandorlabs.exhibits;

import com.vandorlabs.client.TurntableRenderState;
import com.vandorlabs.client.VehicleShapeRenderer;
import com.vandorlabs.client.constructors.BuilderRecipePreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;

@net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class PlacedTokenRenderer extends TileEntitySpecialRenderer<PlacedTokenTile> {
    @Override public void render(PlacedTokenTile tile, double x, double y, double z, float partial, int stage, float alpha) {
        ItemStack stack = tile.appearance();
        if (stack.isEmpty()) return;
        GlStateManager.pushMatrix();
        try (TurntableRenderState state = new TurntableRenderState()) {
            GlStateManager.translate(x + .5, y + .026, z + .5);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.rotate(tile.angle(), 0, 1, 0);
                GlStateManager.rotate(-90, 1, 0, 0);
                GlStateManager.scale(.65,.65,.5);
                Minecraft.getMinecraft().getRenderItem().renderItem(stack,ItemCameraTransforms.TransformType.NONE);
            } finally { GlStateManager.popMatrix(); }
            if (!tile.projecting()) return;
            double ticks = VehicleShapeRenderer.ticks();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
            beam(ticks);
            GlStateManager.translate(0, .62 + .024 * Math.sin(ticks * .09), 0);
            float yaw = (float) (ticks * 1.4 % 360);
            if (tile.circuit()!=null) {
                GlStateManager.rotate(yaw,0,1,0);
                GlStateManager.translate(-.5,0,-.5);
                com.vandorlabs.circuit.CircuitRenderer.renderCells(tile.circuit());
            } else if (tile.designs().isEmpty()) {
                VehicleShapeRenderer.project(VehicleShapeRenderer.shape(stack.getTagCompound()), .85f, yaw, stack.getMetadata());
            } else {
                int page = (int) Math.floorMod((long)(ticks / 100), (long)tile.designs().size());
                String design = tile.designs().get(page);
                double scale = .95 / BuilderRecipePreview.extent(design, stack);
                GlStateManager.scale(scale,scale,scale);
                BuilderRecipePreview.render(design,stack,yaw);
            }
        } finally { GlStateManager.popMatrix(); }
    }
    private static void beam(double ticks) {
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 1, 1, 0);
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.depthMask(false);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.setTranslation(0,0,0);
        b.begin(7,DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, c = (i + 1) * Math.PI / 12;
            int brightness = (int)(64 + 32 * Math.cos(a * 3 - ticks * .08));
            vertex(b,a,.045,.016,brightness);
            vertex(b,c,.045,.016,brightness);
            vertex(b,c,.33,.54,3);
            vertex(b,a,.33,.54,3);
        }
        Tessellator.getInstance().draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
    }
    private static void vertex(BufferBuilder b,double angle,double radius,double height,int alpha) {
        b.pos(Math.cos(angle)*radius,height,Math.sin(angle)*radius).color(63,204,255,alpha).endVertex();
    }
}
