package com.vandorlabs.ui;

import com.vandorlabs.rack.ModuleRackGeometry;
import com.vandorlabs.rack.ModuleRackPolicy;
import com.vandorlabs.rack.ModuleRackTabs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Source Module Rack notebook, transmitter bank and per-module route editor. */
public final class ModuleRackDialog {
    public static final int HOUSING = 100, REDSTONE = 101, MODULE = 102, GENERAL_MODULE = 200, REDSTONE_MODULE = 201;
    public static final int EMIT = 0, DONE = 1, ACTIVATION = 2, POWER = 8, TRANSMITTER = 90;
    public static final int FIELD_X = 12, PICKER_Y = 64, CHANNEL_Y = 100, SAMPLE_Y = 138;
    public static final int HOUSING_LABEL_Y = 54, MODULE_LABEL_Y = 84;
    public static final int MARKER_Y = 102, MARKER_LABEL_X = 36, MARKER_DETAIL_Y = 113, MARKER_LABEL_MARGIN = 52;
    public static final int ROUTE_HINT_Y = 180, REDSTONE_HINT_Y = 170;
    public static final String TITLE = "Module Rack", WALL_TEXTURE = "Wall texture";
    public static final String ROUTE_MARKER = "Route marker block", RECEIVE_CHANNELS = "Receive channels";
    public static final String SINGLE_MODULE = "Only one Autonavigation Module per craft.";
    public static final String ROUTE_HINT = "A pulse runs until the next waypoint.";

    public static final class Layout {
        public final int left, top, width, height, fullWidth, pickerRows;

        public Layout(int screenWidth, int screenHeight) {
            width = Math.min(348, screenWidth - 12);
            height = Math.min(250, screenHeight - 12);
            left = (screenWidth - width) / 2;
            top = (screenHeight - height) / 2;
            fullWidth = width - FIELD_X * 2;
            pickerRows = Math.max(2, (height - 110) / ProgrammableDialogLayout.ROW_HEIGHT);
        }

        public int sampleX() { return left + (width - InventorySampleLayout.HOTBAR_WIDTH) / 2; }
        public int markerLabelWidth() { return width - MARKER_LABEL_MARGIN; }

        public List<Control> controls(int kinds, int page, int modulePage, int activation, boolean emit, boolean powerOut) {
            List<Control> result = new ArrayList<>();
            int modules = ModuleRackPolicy.autopilots(kinds);
            mainTab(result, HOUSING, modules, 0, page, "Housing");
            mainTab(result, REDSTONE, modules, 1, page, "Redstone");
            int index = 2;
            for (int slot = 0; slot < ModuleRackGeometry.SLOTS; slot++) {
                if (ModuleRackPolicy.slotKind(kinds, slot) != ModuleRackPolicy.AUTOPILOT) continue;
                mainTab(result, MODULE + slot, modules, index++, page, ModuleRackTabs.moduleLabel(slot));
            }
            if (page == 1) {
                result.add(setting(EMIT, 64, "Emit Redstone: " + (emit ? "On" : "Off")));
                result.add(setting(TRANSMITTER, 92, "Transmitter..."));
                result.add(setting(POWER, 174, "Power Port: " + (powerOut ? "Out" : "In")));
            } else if (page >= 2) {
                int half = (width - 28) / 2;
                result.add(new Control(GENERAL_MODULE, left + FIELD_X, top + 58, half, "General", true, modulePage != 0));
                result.add(new Control(REDSTONE_MODULE, left + 16 + half, top + 58, half, "Redstone", true, modulePage != 1));
                if (modulePage == 1) result.add(setting(ACTIVATION, 130, "Activation: " + RedstoneActivation.label(activation)));
            }
            result.add(setting(DONE, height - 30, "Done"));
            return Collections.unmodifiableList(result);
        }

        private void mainTab(List<Control> result, int id, int modules, int index, int page, String label) {
            int offset = ModuleRackTabs.offset(fullWidth, modules, index);
            int width = ModuleRackTabs.width(fullWidth, modules, index);
            result.add(new Control(id, left + FIELD_X + offset, top + 32, width, label, true, id != HOUSING + page));
        }

        private Control setting(int id, int y, String label) {
            return new Control(id, left + FIELD_X, top + y, fullWidth, label, false, true);
        }
    }

    public static final class Control extends DialogControl {
        private Control(int id, int x, int y, int width, String label, boolean tab, boolean enabled) {
            super(id, x, y, width, 20, label, tab, enabled);
        }
    }

    public static String markerDetail(String marker, int metadata) { return marker + " : " + metadata; }

    private ModuleRackDialog() {}
}
