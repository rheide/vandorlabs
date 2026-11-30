package com.vandorlabs.screen;

import com.vandorlabs.navigation.NavigationMap;

/** Vehicle Status panels on glass: saved choices, both faces, and click mapping to panel pixels. */
public final class GlassVehicleDisplayTest {
    public static void main(String[] args) {
        need(GlassVehicleDisplay.clamp(0) == GlassVehicleDisplay.NONE && GlassVehicleDisplay.clamp(5) == GlassVehicleDisplay.NONE
                && GlassVehicleDisplay.clamp(VehicleInstrument.STATUS.choice) == VehicleInstrument.STATUS.choice, "legacy display choices");
        need(GlassVehicleDisplay.clamp(NavigationMap.SURFACE) == NavigationMap.SURFACE
                && GlassVehicleDisplay.shown(NavigationMap.SURFACE), "Navigation remains a visible glass display");
        need(GlassVehicleDisplay.clamp(-6) == GlassVehicleDisplay.NONE, "unknown display remains hidden");
        need(!GlassVehicleDisplay.shown(GlassVehicleDisplay.NONE) && GlassVehicleDisplay.shown(VehicleInstrument.HUD.choice), "none hides the panel");

        double[] front = GlassVehicleDisplay.flatFaces(false)[0];
        // Looking straight at the near face (from -z): the viewer's left is +x, the panel's left edge.
        double[] hit = GlassVehicleDisplay.hit(front, new double[]{12, 12, -20}, new double[]{12, 12, 20});
        need(hit != null && near(hit[0], 32) && near(hit[1], 32), "near face maps the viewer's upper left to panel upper left");
        need(GlassVehicleDisplay.hit(front, new double[]{12, 12, 30}, new double[]{12, 12, -10}) == null, "near face ignores a ray from behind");
        double[] back = GlassVehicleDisplay.flatFaces(false)[1];
        double[] from = GlassVehicleDisplay.turned(new double[]{4, 12, 30}), to = GlassVehicleDisplay.turned(new double[]{4, 12, -10});
        hit = GlassVehicleDisplay.hit(back, from, to);
        need(hit != null && near(hit[0], 32) && near(hit[1], 32), "far face reads correctly from behind: viewer's left is -x");
        need(GlassVehicleDisplay.hit(front, new double[]{12, 12, -20}, new double[]{12, 12, -10}) == null, "out of reach");

        double[][] slope = GlassVehicleDisplay.diagonalFaces(false, 16, false);
        // From above the front of a rising slope, straight down onto its middle.
        hit = GlassVehicleDisplay.hit(slope[0], new double[]{8, 30, 4}, new double[]{8, -10, 4});
        need(hit != null && near(hit[0], 64) && hit[1] > 0 && hit[1] < 128, "front of the slope faces up");
        need(GlassVehicleDisplay.hit(slope[0], new double[]{8, -10, 4}, new double[]{8, 30, 4}) == null, "slope front ignores rays from below");
        hit = GlassVehicleDisplay.hit(slope[1], GlassVehicleDisplay.turned(new double[]{8, -10, 12}), GlassVehicleDisplay.turned(new double[]{8, 30, 12}));
        need(hit != null, "underside of the slope is a panel too");
        double[][] inverted = GlassVehicleDisplay.diagonalFaces(true, 16, false);
        need(GlassVehicleDisplay.hit(inverted[0], new double[]{8, -10, 4}, new double[]{8, 30, 4}) != null, "inverted slope front faces down");
        for(boolean flipped:new boolean[]{false,true}){
            double[][] wide=GlassVehicleDisplay.wideHalfFaces(flipped,true);
            for(int side=0;side<2;side++){
                double y=flipped?12:4, mid=y+(side==(flipped?1:0)?1:-1)*(2+GlassVehicleDisplay.LIFT);
                double direction=mid>y?1:-1;
                hit=GlassVehicleDisplay.hit(wide[side],new double[]{8,mid+direction*16,8},new double[]{8,mid-direction*16,8});
                need(hit!=null && near(hit[0],64) && near(hit[1],64),"wide slope button center, both faces and mounting directions");
            }
        }
        System.out.println("GlassVehicleDisplayTest PASS");
    }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-6; }
    private static void need(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
