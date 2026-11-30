package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;

/** Logical widget declarations for the Forge and NeoForge cockpit editors. */
public final class CockpitDialogLayout {
    public static final int WIDTH = 580, HEIGHT = 280, MARGIN = 12;
    public static final int HEADER = 28, TAB_HEIGHT = 20, CHILD_Y = 50, CHILD_HEIGHT = 18;
    public static final int SURFACE_TAB_Y = 74, CONTENT_Y = 100, DONE_WIDTH = 84, DONE_Y = 26;
    public static final int DISPLAYS = 0, TOUCH = 1, THROTTLE = 2, PILOT = 3, CASING = 4, REDSTONE = 5;
    public static final int ARTWORK = 0, RECEIVE = 1, ROWS = 2, CONTROLS = 3;
    public static final String CONTROL_ARTWORK_CATEGORY = "Controls/Classic";
    private static final int[] SURFACE_ORDER = {ARTWORK, CONTROLS, ROWS, RECEIVE};
    private static final String[] SURFACE_LABEL = {"Displays", "Redstone", "Rows", "Controls"};

    public static boolean isArtworkPage(int page) {
        return page == ARTWORK || page == CONTROLS;
    }

    public static boolean inputArtwork(int page, boolean touch) {
        return page == CONTROLS || touch;
    }
    public static final String DEFAULT_CHANNELS_LABEL = "Default channels";
    public static int buttonOutline(boolean hovered) { return hovered ? 0xff64879d : 0xff3c5363; }
    public static int buttonBody(boolean hovered) { return hovered ? 0xff344e60 : 0xff243642; }
    public static int buttonText(boolean enabled) { return enabled ? 0xffffff : 0x8b969d; }

    private static final String[] LABELS = {"Displays", "Touch", "Throttle", "Pilot", "Casing", "Redstone"};

    public final int width, height, left, top;

    public CockpitDialogLayout(int screenWidth, int screenHeight) {
        width = Math.min(WIDTH, screenWidth - MARGIN);
        height = Math.min(HEIGHT, screenHeight - MARGIN);
        left = (screenWidth - width) / 2;
        top = (screenHeight - height) / 2;
    }

    public DialogPage categories(int selected, IntPredicate visible, ToIntFunction<String> measure) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12;
        for (int i = DISPLAYS; i <= REDSTONE; i++) {
            if (!visible.test(i)) continue;
            String label = LABELS[i];
            int w = measure.applyAsInt(label) + 7;
            result.add(200 + i, Kind.TAB, x, top + HEADER, w, TAB_HEIGHT, label, selected != i);
            x += w + 2;
        }
        return result.build();
    }

    public DialogPage children(int[] ids, String[] labels, int selected) {
        DialogPage.Builder result = new DialogPage.Builder();
        if (ids.length < 2) return result.build();
        int w = Math.min(110, (width - 24) / ids.length);
        for (int i = 0; i < ids.length; i++) result.add(300 + ids[i], Kind.TAB,
            left + 12 + i * w, top + CHILD_Y, w - 2, CHILD_HEIGHT, labels[i], ids[i] != selected);
        return result.build();
    }

    public DialogPage surfaceTabs(int selected) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12;
        int step = Math.min(80, (width - 24) / SURFACE_ORDER.length);
        for (int page : SURFACE_ORDER) {
            result.add(400 + page, Kind.TAB, x, top + SURFACE_TAB_Y, step - 2, 18,
                SURFACE_LABEL[page], page != selected);
            x += step;
        }
        return result.build();
    }

    public DialogPage artwork(boolean monitor, boolean split, boolean bottom, boolean animated, String speed) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, controlWidth = Math.min(154, (width - 30) / 2), right = left + width - controlWidth - 12;
        int spacing = split ? Math.min(24, Math.max(18, (height - DONE_Y - 104 - 20) / 4)) : 24;
        int controlHeight = Math.min(20, spacing - 1);
        result.add(0, Kind.PICKER, x, top + CONTENT_Y, right - x - 10, height - CONTENT_Y - 34, "", true);
        result.add(30, Kind.BUTTON, right, top + 104, controlWidth, controlHeight, "Animation: " + (animated ? "On" : "Off"), true);
        result.add(31, Kind.BUTTON, right, top + 104 + spacing, controlWidth, controlHeight, "Speed: " + speed, true);
        result.add(33, Kind.BUTTON, right, top + 104 + spacing * 2, controlWidth, controlHeight, "Blank surface", true);
        if (monitor) {
            result.add(35, Kind.BUTTON, right, top + 104 + spacing * 3, controlWidth, 18, "Split display: " + (split ? "On" : "Off"), true);
            if (split) result.add(36, Kind.BUTTON, right, top + 104 + spacing * 4, controlWidth, 18, "Editing: " + (bottom ? "Bottom" : "Top"), true);
        }
        return result.build();
    }

    public DialogPage receive(int activation) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, width = Math.min(240, this.width - 24), y = top + 104;
        result.add(100, Kind.LABEL, x, y, width, 8, "Receive channels (blank = local)", true);
        result.add(40, Kind.FIELD, x, y + 12, width, 18, "Receive channels", true);
        result.add(32, Kind.BUTTON, x, y + 42, width, 20, activation(activation), true);
        return result.build();
    }

    private static String activation(int mode) { return "Activation: " + RedstoneActivation.label(mode); }

    public DialogPage casing(boolean throttles, int count, boolean heightControl, int heightPixels, boolean editable) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, body = width - 24, y = top + 76;
        if (throttles) result.add(13, Kind.BUTTON, x, y, body, 20, "Throttles: " + (count == 1 ? "Single" : "Twin"), editable);
        if (heightControl) result.add(12, Kind.BUTTON, x, y, body, 20, "Height: +" + heightPixels + "px", editable);
        int content = throttles || heightControl ? CONTENT_Y : 76;
        result.add(0, Kind.PICKER, x, top + content, body - 8, height - content - 34, "", true);
        result.add(34, Kind.BUTTON, x, doneY(), 110, 20, "Default casing", editable);
        return result.build();
    }

    public DialogPage throttle(String label, String channels, int low, int high, String operation, boolean editable) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, y = top + 76, w = width - 24;
        outputFields(result,x,y,w,label,channels,editable);
        result.add(42, Kind.BUTTON, x, y + 84, w / 2 - 2, 20, "Low: " + low, editable);
        result.add(43, Kind.BUTTON, x + w / 2 + 2, y + 84, w / 2 - 2, 20, "High: " + high, editable);
        result.add(41, Kind.BUTTON, x, Math.min(y + 106, doneY() - 20), w, 20, operation, editable);
        if(height>=270)result.add(102,Kind.LABEL,x,top+230,w,8,"Off 0 / Medium "+((low+high+1)/2)+" - four positions",true);
        return result.build();
    }

    public DialogPage armrest(String label,String channels,int kind,int low,int high,int level,boolean editableKind) {
        DialogPage.Builder result=new DialogPage.Builder();
        int x=left+12,y=top+76,w=width-24;
        outputFields(result,x,y,w,label,channels,true);
        String[] types={"Toggle","Slider","Pulse (1 second)"};
        result.add(40,Kind.BUTTON,x,y+74,w,18,"Control: "+types[Math.max(0,Math.min(2,kind))],editableKind);
        result.add(42,Kind.BUTTON,x,y+94,w/2-2,18,"Low: "+low,kind==1);
        result.add(43,Kind.BUTTON,x+w/2+2,y+94,w/2-2,18,"High: "+high,kind==1);
        result.add(41,Kind.BUTTON,x,Math.min(y+114,doneY()),w-90,18,"Output: "+level+" (operate)",true);
        return result.build();
    }

    private static void outputFields(DialogPage.Builder page,int x,int y,int w,String label,String channels,boolean editable){
        page.add(0,Kind.FIELD,x,y+12,w,18,label,editable);
        page.add(1,Kind.FIELD,x,y+52,w,18,channels,editable);
        page.add(100,Kind.LABEL,x,y,w,8,"Label",true);
        page.add(101,Kind.LABEL,x,y+40,w,8,"Target channels (blank = shared defaults)",true);
    }

    public DialogPage redstone() {
        return new DialogPage.Builder()
            .add(90,Kind.BUTTON,InlineTransmissionDialog.x(left,width),top+68,InlineTransmissionDialog.width(width),20,"Transmitter...",true)
            .add(91,Kind.LABEL,left+12,top+54,width-24,8,"Range for all cockpit controls",true)
            .add(92,Kind.LABEL,left+12,top+144,width-24,8,"Target channels are edited on each control page.",true)
            .add(93,Kind.LABEL,left+12,top+156,width-24,8,"Blank targets use the shared channel defaults.",true)
            .build();
    }

    public DialogPage pilot(boolean taxi, int activation, String[] banks) {
        DialogPage.Builder result=new DialogPage.Builder();
        int x=left+12,w=width-24,second=x+w/2+2;
        result.add(10,Kind.BUTTON,x,top+74,w/2-2,20,"Taxi on boarding: "+(taxi?"On":"Off"),true);
        result.add(11,Kind.BUTTON,second,top+74,w/2-2,20,activation(activation),true);
        String[] labels={"Trigger channels","Block channels","Taxi channels","Hover channels"};
        for(int i=0;i<4;i++){
            int start=x+(i%2)*(w/2+3), y=top+112+(i/2)*40;
            result.add(100+i,Kind.LABEL,start,y-11,w/2-3,8,labels[i],true);
            result.add(i,Kind.FIELD,start,y,w/2-3,18,banks[i],true);
        }
        String[] modes={"Park mode","Taxi mode","Hover mode"};
        for(int i=0;i<3;i++)result.add(20+i,Kind.BUTTON,x+i*w/3,top+height-50,w/3-2,20,modes[i],true);
        return result.build();
    }

    public DialogControl done() { return new DialogControl(2, Kind.BUTTON, doneX(), doneY(), DONE_WIDTH, 20, "Done", true); }
    public int doneX() { return left + width - DONE_WIDTH - 8; }
    public int doneY() { return top + height - DONE_Y; }
}
