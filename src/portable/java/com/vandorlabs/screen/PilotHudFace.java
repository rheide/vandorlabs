package com.vandorlabs.screen;

/** Strokes in square units for the see-through flight HUD. */
public final class PilotHudFace {
    @FunctionalInterface
    public interface Strokes {
        void line(double x1, double y1, double x2, double y2, double width);
    }

    private static final int[] DIGITS = {0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f};
    private static final int[][] SEGMENTS = {
            {1, 0, 5, 0}, {6, 1, 6, 4}, {6, 6, 6, 9}, {1, 10, 5, 10},
            {0, 6, 0, 9}, {0, 1, 0, 4}, {1, 5, 5, 5}
    };

    public static void draw(Strokes out, double pitch, double bank, double heading, double altitude, double speed) {
        double thickness = 1.8;
        box(out, -15, -28, 15, -12, thickness);
        int course = (int) Math.floorMod(Math.round(heading), 360L);
        digits(out, Integer.toString(course + 1000).substring(1), 0, -25, 1);

        digits(out, Long.toString(Math.min(9999, Math.max(0, Math.round(speed)))), -46, -5, 1);
        digits(out, Long.toString(Math.min(99999, Math.max(-9999, Math.round(altitude)))), 46, -5, 1);
        out.line(-34, -9, -30, -9, thickness);
        out.line(-34, 9, -30, 9, thickness);
        out.line(30, -9, 34, -9, thickness);
        out.line(30, 9, 34, 9, thickness);

        double angle = Math.toRadians(bank), cos = Math.cos(angle), sin = Math.sin(angle);
        int nearestRung = (int) (Math.rint(pitch / 10) * 10);
        for (int rung = nearestRung - 10; rung <= nearestRung + 10; rung += 10) {
            double y = (pitch - rung) * 1.15;
            if (Math.abs(rung) > 90 || Math.abs(y) > 15) continue;
            double inner = rung == 0 ? 16 : 12;
            double outer = rung == 0 ? 27 : 18;
            for (int side = -1; side <= 1; side += 2) {
                double a = side * inner, b = side * outer;
                out.line(cos * a + sin * y, cos * y - sin * a,
                        cos * b + sin * y, cos * y - sin * b, thickness);
            }
        }
        out.line(-9, 0, -4, 0, thickness);
        out.line(-4, 0, -1, 3, thickness);
        out.line(1, 3, 4, 0, thickness);
        out.line(4, 0, 9, 0, thickness);
    }

    private static void digits(Strokes out, String value, double center, double y, double size) {
        double x = center - (8 * value.length() - 2) * size / 2;
        for (int index = 0; index < value.length(); index++, x += 8 * size) {
            char symbol = value.charAt(index);
            int mask = symbol == '-' ? 0x40 : DIGITS[symbol - '0'];
            for (int bit = 0; bit < SEGMENTS.length; bit++) {
                if ((mask & 1 << bit) == 0) continue;
                int[] line = SEGMENTS[bit];
                out.line(x + line[0] * size, y + line[1] * size, x + line[2] * size, y + line[3] * size, 1.8 * size);
            }
        }
    }

    private static void box(Strokes out, double left, double top, double right, double bottom, double thickness) {
        out.line(left, top, right, top, thickness);
        out.line(right, top, right, bottom, thickness);
        out.line(right, bottom, left, bottom, thickness);
        out.line(left, bottom, left, top, thickness);
    }

    private PilotHudFace() {}
}
