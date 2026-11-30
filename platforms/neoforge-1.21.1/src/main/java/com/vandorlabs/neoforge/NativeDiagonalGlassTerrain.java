package com.vandorlabs.neoforge;

import com.vandorlabs.neoforge.client.NativeSectionUpload;
import com.vandorlabs.neoforge.fluid.NativeFluidEvents;
import com.vandorlabs.neoforge.fluid.NativeFluidWorld;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Hold the previously visible owner until the updated section reaches the terrain renderer. */
@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeDiagonalGlassTerrain {
    private static final Map<NativeWallEntity, Boolean> visible = new WeakHashMap<>();
    private static final Map<Long, Batch> pending = new HashMap<>();
    private static NativeFlatWallModel.Bake atlas;

    private static final class Batch {
        final Map<NativeWallEntity, Boolean> targets = new IdentityHashMap<>();
        private NativeSectionUpload upload;

        void restart(NativeWallEntity wall) {
            close();
            upload = new NativeSectionUpload(wall.getBlockPos());
            upload.dirty();
        }

        void close() {
            if (upload != null) upload.close();
        }
    }

    static boolean baked(NativeWallEntity wall) { return visible.containsKey(wall); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void changed(NativeFluidEvents.Updated event) {
        if (!event.modelChanged || !(event.host instanceof NativeWallEntity wall) || !wall.isGlass()
                || wall.getLevel() != Minecraft.getInstance().level || !NativeFluidWorld.installed(wall)) return;
        var current = NativePanelPlaybackRenderer.currentBake();
        if (current != null) refresh(current, wall);
    }

    private static void refresh(NativeFlatWallModel.Bake bake, NativeWallEntity wall) {
        boolean target = bake.terrainGlass(wall.wallAppearance()).baked();
        long section = SectionPos.asLong(wall.getBlockPos());
        var batch = pending.get(section);
        Boolean previous = batch == null ? null : batch.targets.get(wall);
        if (previous != null && previous == target || previous == null && target == baked(wall)) return;
        if (batch == null) {
            batch = new Batch();
            pending.put(section, batch);
        }
        batch.targets.put(wall, target);
        batch.restart(wall);
    }

    @SubscribeEvent public static void remove(NativeFluidEvents.Removed event) {
        if (!(event.host instanceof NativeWallEntity wall) || !wall.isGlass()) return;
        visible.remove(wall);
        long section = SectionPos.asLong(wall.getBlockPos());
        var batch = pending.get(section);
        if (batch != null && batch.targets.remove(wall) != null && batch.targets.isEmpty()) {
            batch.close();
            pending.remove(section);
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        pending.values().forEach(Batch::close);
        pending.clear();
        visible.clear();
        atlas = null;
    }

    @SubscribeEvent public static void advance(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        var current = NativePanelPlaybackRenderer.currentBake();
        if (current == null) return;
        if (atlas != current) {
            atlas = current;
            for (var wall : List.copyOf(visible.keySet())) if (NativeFluidWorld.installed(wall)) refresh(current, wall);
        }
        var iterator = pending.values().iterator();
        while (iterator.hasNext()) {
            var batch = iterator.next();
            if (!batch.upload.uploaded()) continue;
            batch.targets.forEach((wall, target) -> {
                if (target && NativeFluidWorld.installed(wall)) visible.put(wall, Boolean.TRUE);
                else visible.remove(wall);
            });
            batch.close();
            iterator.remove();
        }
    }

    private NativeDiagonalGlassTerrain() {}
}
