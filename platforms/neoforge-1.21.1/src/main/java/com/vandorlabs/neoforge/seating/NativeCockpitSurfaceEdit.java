package com.vandorlabs.neoforge.seating;

import com.vandorlabs.redstone.ChannelList;
import java.util.Objects;
import com.vandorlabs.screen.VehicleInstrument;

/** A cockpit face's independent artwork, playback and receive bank. */
public record NativeCockpitSurfaceEdit(int artwork, int playback, int speed, int activation, ChannelList channels) {
    public static final int ORIGINAL = -1, REDSTONE = -2, BLACK = -3;

    // Existing native cockpits saved -3 for Black. Only Status needs a distinct wire/save ID.
    private static final int STATUS_ARTWORK = -30;

    public static int choice(VehicleInstrument instrument) {
        return instrument == VehicleInstrument.STATUS ? STATUS_ARTWORK : instrument.choice;
    }

    public static VehicleInstrument instrument(int artwork) {
        if (artwork == STATUS_ARTWORK) return VehicleInstrument.STATUS;
        return artwork == BLACK ? null : VehicleInstrument.forChoice(artwork);
    }

    public VehicleInstrument instrument() { return instrument(artwork); }

    public NativeCockpitSurfaceEdit {
        Objects.requireNonNull(channels);
        if ((artwork < BLACK && instrument(artwork) == null) || playback < 0 || playback > 2 || speed < 0 || speed > 2 || activation < 0 || activation > 2)
            throw new IllegalArgumentException("Cockpit surface options");
    }
}
