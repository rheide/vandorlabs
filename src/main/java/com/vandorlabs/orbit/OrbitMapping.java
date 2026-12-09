package com.vandorlabs.orbit;

import com.vandorlabs.physics.FlightEnvelope;

/** Position transforms in geographic (never projected cruise-anchor) coordinates. */
public final class OrbitMapping {
    public final double scale, entry;
    public OrbitMapping(double scale, double entry) {
        if (!Double.isFinite(scale) || scale <= 0 || !Double.isFinite(entry) || entry >= 0)
            throw new IllegalArgumentException("Invalid planetary coordinate mapping");
        this.scale = scale;
        this.entry = entry;
    }
    public double orbit(double ground) { return ground * scale; }
    public double ground(double orbit) { return orbit / scale; }
    public double orbitHeight(double altitude) { return entry + (altitude - FlightEnvelope.MAX_ALTITUDE); }
    public double altitude(double y) { return FlightEnvelope.MAX_ALTITUDE + (y - entry); }
}
