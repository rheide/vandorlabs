package com.vandorlabs.display;

import com.vandorlabs.display.DisplayArmGeometry.Vec;

/** View-relative drag math shared by the Forge and NeoForge Alignifier items. */
public final class AlignifierMotion {
    public static final int POSITION = 0, AIM = 1, DEPTH_ROLL = 2;
    public static final int MODES = 3;
    public static final int MAX_OFFSET = 12;
    private static final String[] LABELS = {"Position", "Aim", "Depth / Roll"};

    private AlignifierMotion() {}

    public static int mode(int value) { return Math.max(0, Math.min(MODES - 1, value)); }
    public static String label(int mode) { return LABELS[mode(mode)]; }

    public static final class Drag {
        private final Vec startEye;
        private final double distance;
        private final DisplayArmSettings start;
        private final float yaw, pitch;
        private final int mode;

        public Drag(Vec eye, double distance, DisplayArmSettings start, float yaw, float pitch, int mode) {
            this.startEye = eye;
            this.distance = distance;
            this.start = start;
            this.yaw = yaw;
            this.pitch = pitch;
            this.mode = mode(mode);
        }

        public DisplayArmSettings adjust(DisplayArmSettings pose, Vec eye, Vec front, float yaw, float pitch) {
            int right = pose.right, height = pose.height, forward = pose.forward;
            int heading = pose.yaw, tilt = pose.pitch, roll = pose.roll;
            double up = this.pitch - pitch;
            int horizontal = Math.round(wrap(yaw - this.yaw) * 2);
            switch (mode) {
                case POSITION:
                    Vec walk = eye.subtract(startEye);
                    double oldYaw = Math.toRadians(this.yaw), newYaw = Math.toRadians(yaw);
                    double reach = distance * Math.cos(Math.toRadians(this.pitch));
                    double alongX = walk.x + reach * (Math.sin(oldYaw) - Math.sin(newYaw));
                    double alongZ = walk.z + reach * (Math.cos(newYaw) - Math.cos(oldYaw));
                    right = offset(start.right, 16 * (alongX * front.z - alongZ * front.x));
                    height = offset(start.height, 16 * (walk.y + distance * Math.toRadians(up)));
                    forward = offset(start.forward, 16 * walk.dot(front));
                    break;
                case AIM:
                    heading = start.yaw + horizontal;
                    tilt = start.pitch + (int) Math.round(up * 2);
                    break;
                case DEPTH_ROLL:
                    forward = offset(start.forward, up / 2);
                    roll = start.roll + horizontal;
                    break;
                default:
                    throw new IllegalStateException("Invalid alignment mode");
            }
            return new DisplayArmSettings(pose.half, pose.input, right, height, forward, heading, tilt, roll);
        }
    }

    private static int offset(int original, double change) {
        return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, original + (int) Math.round(change)));
    }

    private static float wrap(float degrees) {
        float result = degrees % 360;
        if (result >= 180) result -= 360;
        if (result < -180) result += 360;
        return result;
    }
}
