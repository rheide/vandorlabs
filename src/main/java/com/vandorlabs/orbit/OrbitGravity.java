package com.vandorlabs.orbit;

import net.minecraft.entity.Entity;

/** Local radial acceleration in a frame rotating with a circular geostationary reference orbit. */
public final class OrbitGravity {
    private static final double REFERENCE_RADIUS = 42_164_000;
    private static final double EARTH_GM = 3.986004418e14;
    private static final double SURFACE_RADIUS = 6_378_000;

    public static double downward(double offsetMetres) {
        double r = Math.max(SURFACE_RADIUS, REFERENCE_RADIUS + offsetMetres);
        double ratio = r / REFERENCE_RADIUS;
        return (EARTH_GM / (REFERENCE_RADIUS * REFERENCE_RADIUS)) * (1 / (ratio * ratio) - ratio) / 400;
    }

    /** Called only at a vanilla movement gravity branch. Keep NoGravity item data and flags intact. */
    public static boolean apply(Entity entity) {
        if (entity.hasNoGravity()) return true;
        if (!(entity.world.provider instanceof OrbitProvider)) return false;
        entity.motionY -= downward(entity.posY - OrbitPlanet.mapping(entity.world).entry);
        return true;
    }

    private OrbitGravity() {}
}
