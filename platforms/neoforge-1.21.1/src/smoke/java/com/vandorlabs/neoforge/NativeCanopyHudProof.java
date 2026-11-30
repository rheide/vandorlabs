package com.vandorlabs.neoforge;

import com.mojang.blaze3d.platform.NativeImage;
import com.vandorlabs.neoforge.canopy.NativeCanopyRenderSnapshot;
import com.vandorlabs.neoforge.canopy.NativeCanopySettings;
import com.vandorlabs.screen.VehicleInstrument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public final class NativeCanopyHudProof {
    public static Vec3 center(NativeCanopyRenderSnapshot visual, float progress) {
        var draw = NativeCanopyRenderer.currentBake().draw(visual, progress);
        if (draw.hud.isEmpty()) throw new AssertionError("No HUD geometry in the selected pose");
        var sum = Vec3.ZERO;
        for (var triangle : draw.hud) sum = sum.add(triangle.a().x + triangle.b().x + triangle.c().x,
                triangle.a().y + triangle.b().y + triangle.c().y, triangle.a().z + triangle.b().z + triangle.c().z);
        return sum.scale(1D / (3 * draw.hud.size()));
    }

    public static int centeredInk(NativeImage image) {
        int count = 0;
        int width = image.getWidth(), height = image.getHeight();
        // Count cyan-green HUD ink around the aiming point, along both bright and shaded panes.
        for (int y = height / 3; y < height * 2 / 3; y++) for (int x = width * 2 / 5; x < width * 3 / 5; x++) {
            int color = image.getPixelRGBA(x, y);
            int r = color & 255, g = color >> 8 & 255, b = color >> 16 & 255;
            if (g > 50 && g - r > 12 && g - b > 9 && b > r + 4) count++;
        }
        return count;
    }

    public static void verify(NativeCanopyRenderSnapshot visual) {
        var bake = NativeCanopyRenderer.currentBake();
        if (bake == null) throw new AssertionError("Canonical native Canopy bake unavailable");
        for (var view : new VehicleInstrument[]{VehicleInstrument.HUD, VehicleInstrument.HUD_LARGE}) {
            var raw = new CompoundTag();
            visual.settings().write(raw);
            raw.putInt("CanopyMaterial", view.choice);
            var selected = new NativeCanopyRenderSnapshot(visual.kind(), visual.facing(), visual.width(), visual.mask(),
                    visual.roof(), visual.centered(), NativeCanopySettings.read(raw));
            var closed = bake.draw(selected, 0).hud;
            var open = bake.draw(selected, 1).hud;
            if (closed.isEmpty() || open.isEmpty() || closed.equals(open)) {
                throw new AssertionError("Missing or static main HUD " + visual.kind() + " " + view);
            }
            for (var triangle : open) {
                var face = triangle.face();
                if (!face.baseMaterial.equals("glass")) throw new AssertionError("HUD attached outside its glazing");
                for (int index = 0; index < face.points(); index++) {
                    if (!(face.u(index) >= -1e-6 && face.u(index) <= 1.000001
                            && face.v(index) >= -1e-6 && face.v(index) <= 1.000001)) {
                        throw new AssertionError("HUD coordinates outside the selected main pane");
                    }
                }
            }
        }
        System.out.println("[vandorlabs][canopy-main-hud] " + visual.kind() + " PASS both HUD sizes emit posed main glazing");
    }

    public static void verifySplit(NativeCanopyRenderSnapshot visual) {
        var bake=NativeCanopyRenderer.currentBake();
        var closed=bake.draw(visual,0);
        var open=bake.draw(visual,1);
        if(closed.hud.isEmpty()||closed.sideDisplay.isEmpty()||open.hud.isEmpty()||open.sideDisplay.isEmpty()
                ||closed.hud.equals(open.hud)||closed.sideDisplay.equals(open.sideDisplay))
            throw new AssertionError("Both instruments must follow the Long Canopy opening pose");
        if(closed.hud.stream().anyMatch(t->com.vandorlabs.canopy.CanopyGlazing.side(t.face(),true))
                ||closed.sideDisplay.stream().anyMatch(t->!com.vandorlabs.canopy.CanopyGlazing.side(t.face(),true))
                ||closed.sideDisplay.stream().noneMatch(t->com.vandorlabs.canopy.CanopyGlazing.roof(t.face())))
            throw new AssertionError("A display crossed the Long Angled windshield and roof boundary");
        System.out.println("[vandorlabs][canopy-split-instruments] PASS independently configured HUD and Compass follow pose and pane boundaries");
    }

    private NativeCanopyHudProof() {}
}
