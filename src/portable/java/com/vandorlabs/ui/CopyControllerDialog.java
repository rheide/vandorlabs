package com.vandorlabs.ui;

import com.vandorlabs.redstone.ChannelRange;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Source Copy Controller actions, fields and status panel. */
public final class CopyControllerDialog {
    public static final int ACTIVATION = 0, COPY = 1, CHECK = 2, DONE = 3, HEIGHT = 10, SOURCE = 11;
    public static final int MIN_HEIGHT = 1, MAX_HEIGHT = 16;
    public static final int TITLE_X = 12, TITLE_Y = 8, FIELD_X = 12;
    public static final int INCREMENT_LABEL_Y = 65, INCREMENT_Y = 78, CHANNEL_LABEL_Y = 131, CHANNEL_Y = 144, FIELD_HEIGHT = 18;
    public static final int STATUS_X = 10, STATUS_Y = 172, STATUS_HEIGHT = 24, STATUS_TEXT_X = 14, STATUS_TEXT_Y = 175;
    public static final int STATUS_LINE_HEIGHT = 9, STATUS_LINES = 2;
    public static final String TITLE = "Copy Controller";
    public static final String MOUNT_HINT = "Attach a Data Chip Mount to copy from a Vehicle Chip.";
    public static final String INCREMENT_LABEL = "Redstone Channel Increment On Copy";
    public static final String CHANNEL_LABEL = "Receive channels (blank = local)";
    public static final String HEIGHT_PREFIX = "Height: ";
    public static final String INCREMENT_ERROR = "Channel increment must be -" + ChannelRange.MAX_INCREMENT + " to " + ChannelRange.MAX_INCREMENT;

    public static final class Layout {
        public final int left, top, width, height = 228, fieldWidth;

        public Layout(int viewWidth, int viewHeight) {
            width = Math.min(400, viewWidth - 12);
            fieldWidth = width - FIELD_X * 2;
            left = (viewWidth - width) / 2;
            top = (viewHeight - height) / 2;
        }

        public DialogControl field(boolean increment,String value) {
            return new DialogControl(increment?1:2,DialogControl.Kind.FIELD,left+FIELD_X,
                    top+(increment?INCREMENT_Y:CHANNEL_Y),fieldWidth,FIELD_HEIGHT,value,true);
        }

        public List<Control> controls(int activation, int scanHeight, boolean chip, boolean mount, boolean busy) {
            int buttonWidth = (width - 28) / 3;
            return Collections.unmodifiableList(Arrays.asList(
                    control(ACTIVATION, FIELD_X, 104, fieldWidth, 20, activationLabel(activation), busy, true),
                    control(COPY, FIELD_X, 202, buttonWidth, 20, "Copy", busy, true),
                    control(CHECK, FIELD_X + buttonWidth + 2, 202, buttonWidth, 20, "Check areas", busy, true),
                    control(DONE, FIELD_X + (buttonWidth + 2) * 2, 202, buttonWidth, 20, "Done", busy, true),
                    control(HEIGHT, FIELD_X, 22, fieldWidth, 20, heightLabel(scanHeight), busy, true),
                    control(SOURCE, FIELD_X, 46, fieldWidth, 18, sourceLabel(chip, mount), busy, chip || mount)));
        }

        private Control control(int id, int x, int y, int width, int height, String label, boolean busy, boolean visible) {
            return new Control(id, left + x, top + y, width, height, label, id == DONE || !busy, visible);
        }
    }

    public static final class Control extends DialogControl {
        public final boolean visible;
        private Control(int id, int x, int y, int width, int height, String label, boolean enabled, boolean visible) {
            super(id, id==ACTIVATION?Kind.ACTIVATION:id==HEIGHT?Kind.SLIDER:Kind.BUTTON, x, y, width, height, label, enabled);
            this.visible = visible;
        }
    }

    public static String sourceLabel(boolean chip, boolean mount) {
        return "Source: " + (chip ? mount ? "Vehicle Chip" : "Vehicle Chip (attach Data Chip Mount)" : "Input Surface");
    }

    public static String activationLabel(int activation) { return "Activation: " + RedstoneActivation.label(activation); }
    public static String heightLabel(int height) { return HEIGHT_PREFIX + height; }
    public static int mountHintY() { return 46; }
    public static String status(String text) { return "Status: " + text; }

    private CopyControllerDialog() {}
}
