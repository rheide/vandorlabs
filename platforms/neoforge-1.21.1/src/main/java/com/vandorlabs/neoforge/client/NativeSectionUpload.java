package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.mixin.SegmentedLevelRendererAccessor;
import com.vandorlabs.neoforge.mixin.SegmentedViewAreaInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;

/** Tracks the actual section upload after a mechanism changes its terrain mesh. */
public final class NativeSectionUpload implements AutoCloseable {
    private final BlockPos origin;
    private SectionRenderDispatcher.RenderSection section;
    private Object compiled;
    private Object task;
    private boolean requested;
    private NativeSegmentedSectionUploads.Observation observation;

    public NativeSectionUpload(BlockPos pos) {
        origin = new BlockPos(pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
        bind();
    }

    private void bind() {
        var renderer = (SegmentedLevelRendererAccessor) Minecraft.getInstance().levelRenderer;
        var view = renderer.vandorlabs$segmentedViewArea();
        var candidate = view == null ? null : ((SegmentedViewAreaInvoker) view).vandorlabs$segmentedSection(origin);
        if (candidate != null && !candidate.getOrigin().equals(origin)) candidate = null;
        if (candidate == section) return;
        close();
        section = candidate;
        requested = false;
        if (section != null) {
            var tracked = (NativeSegmentedSectionUploads.Section) section;
            observation = NativeSegmentedSectionUploads.observe(tracked);
            compiled = section.getCompiled();
            task = tracked.vandorlabs$terrainTask();
        }
    }

    @Override public void close() {
        if (observation != null) observation.close();
        observation = null;
    }

    public void dirty() {
        if (section != null) section.setDirty(false);
    }

    public boolean uploaded() {
        bind();
        return section != null && NativeSegmentedSectionUploads.observedUpload(
                (NativeSegmentedSectionUploads.Section) section, compiled, task);
    }

    public void submit() {
        bind();
        if (section == null || requested) return;
        var renderer = (SegmentedLevelRendererAccessor) Minecraft.getInstance().levelRenderer;
        var dispatcher = renderer.vandorlabs$segmentedDispatcher();
        if (dispatcher == null) return;
        section.setDirty(false);
        section.rebuildSectionAsync(dispatcher, new RenderRegionCache());
        section.setNotDirty();
        requested = true;
    }
}
