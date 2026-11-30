package com.vandorlabs.ui;

import com.vandorlabs.credentials.CredentialCatalog;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Source credential reader Security and Redstone pages. */
public final class CredentialReaderDialog {
    public static final int REDSTONE = 100, SECURITY = 101, TRANSMITTER = 90;
    public static final int BEHAVIOR = 1, DONE = 3, HEIGHT = 4, TILT = 5, DIRECTION = 6;
    public static final int FIELD_X = 12, LEGACY_CHANNEL_Y = 76, LEGACY_CHANNEL_HEIGHT = 18;
    public static final int CREDENTIAL_LABEL_Y = 68, CREDENTIAL_Y = 82, ACCESS_HINT_Y = 144;
    public static final String CREDENTIAL_LABEL = "Accepted credential";
    public static final String ACCESS_HINT = "Vehicle access requires the card to stay inserted.";
    private static final String[] DIRECTIONS = {"Forward", "Right", "Backward", "Left"};

    public static final class Layout {
        public final int left, top, width, height = 224, fieldWidth;

        public Layout(int screenWidth, int screenHeight) {
            width = Math.min(308, screenWidth - 12);
            left = (screenWidth - width) / 2;
            top = (screenHeight - height) / 2;
            fieldWidth = width - FIELD_X * 2;
        }

        public List<Control> controls(int page, boolean standalone, boolean vehicleAccess, int behavior,
                                      int mountHeight, int tilt, int direction) {
            List<Control> result = new ArrayList<>();
            result.add(new Control(SECURITY, left + 12, top + 34, 138, "Security", true, page != 1));
            result.add(new Control(REDSTONE, left + 154, top + 34, Math.min(142, width - 166), "Redstone", true, page != 0));
            if (page == 0) {
                result.add(setting(TRANSMITTER, 74, "Redstone Transmitter..."));
                if (!vehicleAccess) result.add(setting(BEHAVIOR, 144, CredentialCatalog.behaviorName(behavior)));
            } else if (standalone) {
                int half = (width - 28) / 2;
                result.add(setting(HEIGHT, 114, heightLabel(mountHeight)));
                result.add(new Control(TILT, left + FIELD_X, top + 138, half, tiltLabel(tilt), false, true));
                result.add(new Control(DIRECTION, left + 16 + half, top + 138, width - 28 - half,
                        directionLabel(direction), false, true));
            }
            result.add(setting(DONE, height - 30, "Done"));
            return Collections.unmodifiableList(result);
        }

        private Control setting(int id, int y, String label) {
            return new Control(id, left + FIELD_X, top + y, fieldWidth, label, false, true);
        }
    }

    public static final class Control extends DialogControl {
        private Control(int id, int x, int y, int width, String label, boolean tab, boolean enabled) {
            super(id, x, y, width, 20, label, tab, enabled);
        }
    }

    public static String heightLabel(int height) { return "Base height: " + (height == 0 ? "Standard" : "+" + height * 2 + " px"); }
    public static String tiltLabel(int tilt) { return "Tilt: " + (tilt == 0 ? "Flat" : tilt * 15 + " deg"); }
    public static String directionLabel(int direction) { return DIRECTIONS[direction]; }

    private CredentialReaderDialog() {}
}
