package com.vandorlabs.ui;

import com.vandorlabs.redstone.TransmissionSettings;

/** Range, local output and channel-field placement for a Source transmitter anchor. */
public final class InlineTransmissionDialog {
    public static final int ROW = 22, CONTROL_HEIGHT = 20, CHANNEL_HEIGHT = 18;
    public static final int CHANNEL_X = 100, CHANNEL_LABEL_OFFSET = 5;
    public static final String CHANNEL_LABEL = "Transmit channels";

    public static int width(int panelWidth) { return Math.min(400, panelWidth - 24); }
    public static int x(int panelLeft, int panelWidth) { return panelLeft + (panelWidth - width(panelWidth)) / 2; }
    public static int channelY(boolean localHidden) { return localHidden ? ROW : ROW * 2; }
    public static String rangeLabel(int index) { return "Range: " + TransmissionSettings.RANGES[index] + " blocks"; }
    public static String localLabel(boolean enabled) { return "Local Redstone: " + (enabled ? "On" : "Off"); }

    private InlineTransmissionDialog() {}
}
