package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vandorlabs.animation.VisualClock;
import com.vandorlabs.machines.BuilderRecipeCatalog;
import com.vandorlabs.neoforge.builders.NativeBlockRecipeData;
import com.vandorlabs.neoforge.builders.NativeDriveDesign;
import com.vandorlabs.neoforge.builders.client.NativeBlockRecipePreview;
import com.vandorlabs.neoforge.builders.client.NativeBuilderModelCache;
import com.vandorlabs.neoforge.builders.client.NativeDriveRenderer;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverDesigns;
import com.vandorlabs.neoforge.navigation.observer.client.NativeObserverRenderer;
import com.vandorlabs.neoforge.programmer.NativeProgrammerCatalog;
import com.vandorlabs.programmer.JournalOverlay;
import java.util.Arrays;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;

/** Renders the selected blueprint using loaded native models and a single safe learned template. */
final class NativeProgrammerCatalogRenderer {
    private static final float SIZE = 64;
    private static final int LIGHT = 0xf000f0;
    private static final VisualClock CLOCK = new VisualClock();
    private record Model(String builder, NativeDriveDesign drive, NativeObserverDesigns.Design observer,
                         ItemStack item, float span, NativeOverlayCanvas.Mesh caption) {}

    private final NativeOverlayCanvas canvas;
    private final LinkedHashMap<String, Model> stock = new LinkedHashMap<>(32, .75F, true);
    private final NativeOverlayCanvas.Selectors<NativeProgrammerCatalog, Model> learned =
            new NativeOverlayCanvas.Selectors<>(512 * 1024, model -> (int)model.caption.bytes() + 18000);
    private final PoseStack poses = new PoseStack();

    NativeProgrammerCatalogRenderer(Font font) { canvas = new NativeOverlayCanvas(font); }

    void render(NativeProgrammerCatalog catalog, int page, Matrix4fc frame, MultiBufferSource buffers) {
        String id = catalog.designs.get(page);
        boolean template = NativeBlockRecipeData.ID.equals(id);
        Model model = template ? learned.get(catalog) : stock.get(id);
        if (model == null) {
            model = prepare(id, template ? catalog.recipe() : stockItem(id), template);
            if (template) learned.put(catalog, model);
            else {
                stock.put(id, model);
                if (stock.size() > 48) stock.pollFirstEntry();
            }
        }
        NativeOverlayCanvas.draw(model.caption, frame, buffers, LIGHT);
        var mc = Minecraft.getInstance();
        poses.last().pose().set(frame);
        poses.last().normal().identity();
        float scale = SIZE / model.span;
        poses.pushPose();
        try {
            poses.translate(160, 66, .24);
            poses.scale(1, 1, .004F);
            poses.scale(scale, -scale, scale);
            poses.mulPose(Axis.XP.rotationDegrees(17));
            poses.mulPose(Axis.YP.rotationDegrees((float)(CLOCK.sample(System.nanoTime(), mc.isPaused()) * 1.2)));
            if (model.builder != null) NativeBuilderModelCache.preview(model.builder, poses, buffers, LIGHT);
            else if (model.drive != null) NativeDriveRenderer.preview(model.drive, poses, buffers, LIGHT);
            else if (model.observer != null) NativeObserverRenderer.preview(model.observer, poses, buffers, LIGHT);
            else if (template) {
                poses.translate(-.5, -.5, -.5);
                NativeBlockRecipePreview.render(model.item, poses, buffers, LIGHT, OverlayTexture.NO_OVERLAY, 1);
            } else if (!model.item.isEmpty()) {
                mc.getItemRenderer().renderStatic(model.item, ItemDisplayContext.FIXED, LIGHT,
                        OverlayTexture.NO_OVERLAY, poses, buffers, mc.level, 0);
            }
        } finally {
            poses.popPose();
        }
    }

    private Model prepare(String id, ItemStack item, boolean template) {
        String core = id.endsWith("_core") ? id.substring(0, id.length() - 5) : "";
        String builder = NativeBuilderModelCache.IDS.contains(core) ? core : null;
        NativeDriveDesign drive = null;
        for (var design : NativeDriveDesign.SUPPORTED) if (!item.isEmpty() && design.block.equals(id)) drive = design;
        NativeObserverDesigns.Design observer = null;
        for (var design : NativeObserverDesigns.ALL) if (!item.isEmpty() && design.id().equals(core)) observer = design;

        float span = 1.5F;
        if (builder != null) span = extent(NativeBuilderModelCache.width(builder), NativeBuilderModelCache.height(builder), 3);
        else if (drive != null) span = extent(drive.width, drive.height, drive.depth);
        else if (observer != null) span = extent(observer.width(), observer.height(), observer.depth());

        String title = item.isEmpty() ? template ? "Unavailable block recipe" : "Unavailable model" : item.getHoverName().getString();
        var caption = canvas.build(ink -> ink.fitted(title, 8, JournalOverlay.MIN_HEIGHT - 31, 304, 0xe2edf5));
        return new Model(builder, drive, observer, item, span, caption);
    }

    private static ItemStack stockItem(String id) {
        if (Arrays.stream(com.vandorlabs.credentials.CatalogChipPolicy.MACHINES)
                .noneMatch(machine -> BuilderRecipeCatalog.known(machine).contains(id))) return ItemStack.EMPTY;
        var location = ResourceLocation.fromNamespaceAndPath("vandorlabs", id);
        return BuiltInRegistries.ITEM.containsKey(location) ? new ItemStack(BuiltInRegistries.ITEM.get(location)) : ItemStack.EMPTY;
    }

    private static float extent(int width, int height, int depth) {
        return (float)Math.sqrt(width * width + height * height + depth * depth);
    }
}
