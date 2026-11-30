package com.vandorlabs.canopy;

import com.vandorlabs.screen.VehicleInstrument;

/** Glazing selection rules used by both canopy editors and renderers. */
public final class CanopyGlazing {
    private CanopyGlazing() {}

    public static boolean supportsDisplays(String kind) {
        return "canopy".equals(kind) || "long_canopy".equals(kind) || "regular_canopy_glass".equals(kind)
                || "front_canopy_glass".equals(kind) || "large_front_canopy_glass".equals(kind);
    }

    public static boolean separateRoof(String kind, int angle) {
        return "long_canopy".equals(kind) && angle == 2;
    }

    public static boolean sideNormal(double x, double y, double z) {
        return Math.abs(x) > Math.max(Math.abs(y), Math.abs(z));
    }

    public static boolean roof(CanopyFace face) {
        double y = face.vertex(0).y;
        for (int i = 1; i < face.points(); i++) {
            if (Math.abs(face.vertex(i).y - y) > 1e-6) return false;
        }
        return true;
    }

    public static boolean side(CanopyFace face, boolean separateRoof) {
        if (!"glass".equals(face.baseMaterial)) return false;
        if (separateRoof && roof(face)) return true;
        for (int i = 1; i + 1 < face.points(); i++) {
            CanopyPoint normal = face.vertex(i).subtract(face.vertex(0)).crossProduct(face.vertex(i + 1).subtract(face.vertex(0)));
            if (normal.lengthSquared() > 1e-16) return sideNormal(normal.x, normal.y, normal.z);
        }
        return false;
    }

    public static int initialSideMaterial(int mainMaterial) {
        return VehicleInstrument.includes(mainMaterial) ? -1 : mainMaterial;
    }

    public static int displayHeight(boolean side) {
        return side ? 64 : 128;
    }
}
