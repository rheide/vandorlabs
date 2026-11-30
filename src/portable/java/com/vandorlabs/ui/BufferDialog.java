package com.vandorlabs.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Fuel Tank and legacy Battery status panel in Source logical pixels. */
public final class BufferDialog {
    public static final int GENERAL = 100, REDSTONE = 101, TRANSMITTER = 102;
    public static final int DONE = 0, SHAPE = 1, TEXTURE = 2;
    public static final int MIN_VIEW_WIDTH = 282, MIN_VIEW_HEIGHT = 238;
    public static final int CASING_X = 12, CASING_Y = 56, PICKER_Y = 68;
    public static final int GAUGE_Y = 68, GAUGE_WIDTH = 18, AMOUNT_Y = 68, PERCENT_Y = 90, CONTENTS_Y = 106;
    public static final String CASING = "Casing";
    public static final String BATTERY_CONTENTS = "Green port: RF input\nOrange port: RF output";
    public static final String EMPTY = "Empty", MIXED = "Mixed fluids";

    public static final class Layout {
        public final int left, top, width, height, settingsX, pickerWidth, pickerRows;
        public final int gaugeHeight, statusX, statusWidth;

        public Layout(int viewWidth, int viewHeight) {
            width = Math.min(354, viewWidth - 16);
            height = Math.min(238, viewHeight - 16);
            left = (viewWidth - width) / 2;
            top = (viewHeight - height) / 2;
            settingsX = width / 2 + 14;
            pickerWidth = width / 2 - 22;
            pickerRows = Math.max(1, (height - 92) / ProgrammableDialogLayout.ROW_HEIGHT);
            gaugeHeight = Math.max(18, Math.min(72, height - 170));
            statusX = settingsX + 28;
            statusWidth = width - statusX - 12;
        }

        public List<Control> controls(boolean redstone, boolean battery, boolean block, int texture) {
            List<Control> result = new ArrayList<>();
            result.add(new Control(GENERAL, left + 12, top + 27, width / 2 - 14, "General", true, redstone));
            result.add(new Control(REDSTONE, left + width / 2 + 2, top + 27, width / 2 - 14, "Redstone", true, !redstone));
            int settingsWidth = width - settingsX - 12;
            if (redstone) {
                result.add(new Control(TRANSMITTER, left + 12, top + 60, width - 24, "Transmitter", false, true));
            } else {
                result.add(new Control(SHAPE, left + settingsX, top + height - (battery ? 66 : 94),
                        settingsWidth, shapeLabel(block), false, true));
                if (!battery) result.add(new Control(TEXTURE, left + settingsX, top + height - 66,
                        settingsWidth, textureLabel(texture), false, true));
            }
            result.add(new Control(DONE, left + settingsX, top + height - 32, settingsWidth, "Done", false, true));
            return Collections.unmodifiableList(result);
        }
    }

    public static final class Control extends DialogControl {
        private Control(int id, int x, int y, int width, String label, boolean tab, boolean enabled) {
            super(id, x, y, width, 20, label, tab, enabled);
        }
    }

    public static String shapeLabel(boolean block) {
        return "Shape: " + (block ? "Block" : "Hexagon");
    }

    public static String textureLabel(int layout) {
        return "Texture: " + (layout == 1 ? "Tile" : "Fit (Aspect)");
    }

    public static String title(boolean battery) { return battery ? "Battery Block" : "Fuel Tank"; }

    public static String amount(int value, int capacity, boolean battery) {
        return value + " / " + capacity + (battery ? " RF" : " mB");
    }

    public static String percent(int value, int capacity) {
        return String.format(Locale.ROOT, "%.1f%% full", capacity <= 0 ? 0 : 100D * value / capacity);
    }

    public static int filled(int height, int value, int capacity) {
        return capacity <= 0 ? 0 : (int)Math.round(height * (double)value / capacity);
    }

    private BufferDialog() {}
}
