package com.vandorlabs.ui;

/** Source artwork placement in GUI pixels, shared by both rendering backends. */
public final class DialogButtonSkin {
    public static final String TEXTURE = "vandorlabs:textures/gui/source_buttons.png";
    public interface Blit {
        void draw(int x, int y, int width, int height, int u, int v, int sourceWidth, int sourceHeight);
    }

    public static void draw(Blit blit, int x, int y, int width, int height, boolean enabled, boolean hovered) {
        int row = !enabled ? 0 : hovered ? 40 : 20;
        if (width <= 200 && height <= 20) {
            int left = width / 2;
            int right = width - left;
            blit.draw(x,y,left,height,0,row,left,height);
            blit.draw(x+left,y,right,height,200-right,row,right,height);
        } else {
            int cap = Math.min(3,width/2);
            blit.draw(x,y,cap,height,0,row,cap,20);
            blit.draw(x+cap,y,width-2*cap,height,cap,row,200-2*cap,20);
            blit.draw(x+width-cap,y,cap,height,200-cap,row,cap,20);
        }
    }
    public static int textColor(boolean enabled, boolean hovered) {
        return !enabled ? 0xa0a0a0 : hovered ? 0xffffa0 : 0xe0e0e0;
    }
    private DialogButtonSkin() {}
}
