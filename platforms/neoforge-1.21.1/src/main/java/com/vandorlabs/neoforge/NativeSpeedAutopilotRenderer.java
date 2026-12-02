package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.render.ScreenSurface;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import java.util.LinkedHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Draws the speed hold buttons on the same pixel grid used by screens and both sides of glass. */
final class NativeSpeedAutopilotRenderer {
    private record Reading(int height, boolean installed, boolean ready, int selected, int airspeed, int heading, int compass) {}
    private final NativeOverlayCanvas canvas;
    private final LinkedHashMap<Reading, NativeOverlayCanvas.Mesh> labels = new LinkedHashMap<>(16, .75F, true);
    private final Matrix4f matrix = new Matrix4f();
    private final Matrix4f ui = new Matrix4f();

    NativeSpeedAutopilotRenderer(Font font) { canvas = new NativeOverlayCanvas(font); }

    void draw(NativeGroundVehicle craft, int height, ScreenSurface.Quad content, Matrix4fc transform,
              PoseStack poses, MultiBufferSource buffers) {
        NativeOverlayCanvas.uiMatrix(content, 128, height, ui);
        draw(craft, height, matrix.set(poses.last().pose()).mul(transform).mul(ui), buffers, 1);
    }

    void draw(NativeGroundVehicle craft, int height, Matrix4fc surface, MultiBufferSource buffers, float opacity) {
        boolean installed = craft != null && craft.hasSpeedModule();
        boolean ready = installed && craft.canHoldSpeed();
        int selected = installed ? craft.speedHoldSetting() : 0;
        int airspeed = height >= 96 && craft != null ? Math.round(Math.abs(craft.driveSpeed()) * 720) : -1;
        var reading = new Reading(height, installed, ready, selected, airspeed, installed?craft.headingHoldSetting():0,
                height>=96 && craft!=null?Math.round(craft.compassHeading())%360:-1);
        var sink = NativeOverlayCanvas.solid(buffers, opacity == 1);
        if (opacity == 1) NativeOverlayCanvas.rectangle(sink, surface, 0, 0, 128, height, 0, 0xff14212e);
        for (int action = SpeedAutopilotPanel.TOGGLE; action <= SpeedAutopilotPanel.HEADING_INCREASE; action++) {
            int color = !ready ? 0xff3c4148 : (action == SpeedAutopilotPanel.TOGGLE && selected > 0 || action == SpeedAutopilotPanel.HEADING_TOGGLE && reading.heading > 0) ? 0xff26886c : 0xff345d74;
            NativeOverlayCanvas.rectangle(sink, surface, SpeedAutopilotPanel.left(action), SpeedAutopilotPanel.top(action, height),
                    SpeedAutopilotPanel.right(action), SpeedAutopilotPanel.bottom(action, height), .01,
                    NativeOverlayCanvas.opacity(color, opacity));
        }
        var glyphs = labels.get(reading);
        if (glyphs == null) {
            glyphs = canvas.build(text -> text(reading, text));
            if (labels.size() >= 32) labels.pollFirstEntry();
            labels.put(reading, glyphs);
        }
        NativeOverlayCanvas.draw(glyphs, surface, buffers, LightTexture.FULL_BRIGHT, opacity);
    }

    private static void text(Reading value, NativeOverlayCanvas.Text text) {
        String status = !value.installed ? "Autopilot Module required" : "Powered Flight required";
        text.fitted(value.ready?SpeedAutopilotPanel.target(false,value.selected):status,4,3,120,0x9cf8df);
        int row=SpeedAutopilotPanel.row(true,value.height);
        text.fitted(SpeedAutopilotPanel.target(true,value.heading),4,row+3,120,0x9cf8df);
        if(value.airspeed>=0){
            text.fitted("Current  "+speed(value.airspeed)+" kb/h",4,16,120,0xe1eeff);
            text.fitted("Current  "+value.compass+"°",4,row+16,120,0xe1eeff);
        }
        for (int action = SpeedAutopilotPanel.TOGGLE; action <= SpeedAutopilotPanel.HEADING_INCREASE; action++) {
            String label=SpeedAutopilotPanel.label(action,(SpeedAutopilotPanel.heading(action)?value.heading:value.selected)>0);
            int x = (SpeedAutopilotPanel.left(action) + SpeedAutopilotPanel.right(action)) / 2;
            int y = (SpeedAutopilotPanel.top(action, value.height) + SpeedAutopilotPanel.bottom(action, value.height)) / 2 - 4;
            text.centered(label, x, y, value.ready ? 0xffffff : 0x9aa9af);
        }
    }

    private static String speed(int value) { return (value / 10) + "." + (value % 10); }
}
