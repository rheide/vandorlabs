package com.vandorlabs.ui;

import com.vandorlabs.programmer.JournalText;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Source Card / Chip Programmer inventory and Journal view. */
public final class ProgrammerDialog {
    public static final int WIDTH=252, SHORT_HEIGHT=228, TALL_HEIGHT=264, MACHINE_SLOTS=3;
    public static final int TYPE=0, PREVIOUS=1, NEXT=2, PROGRAM=4, INVENTORY=5, JOURNAL=6, DONE=7, COPY=8;
    public static final int TITLE_X=49, TITLE_Y=104, TITLE_WIDTH=188, TITLE_HEIGHT=18;
    public static final int PAPER_TOP=126, PAPER_BOTTOM=164, PAPER_WIDTH=202, PAPER_TEXT_X=20;
    public static final int PAPER_LEFT=15, PAPER_SCROLL_LEFT=230, PAPER_SCROLL_RIGHT=236, LINE_HEIGHT=9;
    public static final int FOOTER_X=15, FOOTER_Y=190, FOOTER_WIDTH=222;
    public static final int DEBOUNCE=8;
    public static final String TITLE="Card / Chip Programmer";
    public static final String TITLE_LABEL="Title:";
    private static final String[] SLOT_LABELS={"Master","Input","Output"};

    public static int height(int viewportHeight) { return viewportHeight>=TALL_HEIGHT?TALL_HEIGHT:SHORT_HEIGHT; }
    public static int extra(int panelHeight) { return panelHeight-SHORT_HEIGHT; }
    public static int paperBottom(int panelHeight) { return PAPER_BOTTOM+extra(panelHeight); }
    public static int visibleLines(int panelHeight) { return (paperBottom(panelHeight)-PAPER_TOP-2)/LINE_HEIGHT; }

    public static int slotX(int slot) { return slot<MACHINE_SLOTS?18+slot*90:44+(slot-MACHINE_SLOTS)%9*18; }
    public static int slotY(int slot) {
        if(slot<MACHINE_SLOTS)return 38;
        int index=slot-MACHINE_SLOTS;
        return index<27?104+(index/9)*18:166;
    }
    public static int slotLabelX(int slot) { return slotX(slot)-3; }
    public static String slotLabel(int slot) { return SLOT_LABELS[slot]; }

    public static String paperText(boolean chip,boolean journal,String page) {
        if(!chip)return "Insert a Journal Chip in Input to view or edit its pages.";
        return journal?page:"Master chips authorize company readers.";
    }
    public static String pageLabel(int page) { return "Page "+(page+1)+" / "+JournalText.MAX_ENTRIES; }
    public static String footer(String problem,boolean copy,boolean vehicle) {
        if(!problem.isEmpty())return problem;
        return copy?"Ready to copy saved Input data":vehicle?"Program creates a blank Vehicle Chip":"Ready to program Input";
    }

    public static List<Control> controls(int left,int top,int height,int page,boolean journalPage,boolean chip,
                                         boolean vehicle,boolean journal,boolean canProgram,boolean canCopy) {
        int extra=extra(height);
        boolean secondary=vehicle||journal;
        boolean paper=journalPage&&!vehicle;
        return Collections.unmodifiableList(Arrays.asList(
                new Control(INVENTORY,left+15,top+80,72,18,"Inventory",true,journalPage,true),
                new Control(JOURNAL,left+90,top+80,72,18,vehicle?"Vehicle":"Journal",true,!journalPage,secondary),
                new Control(TYPE,left+76,top+57,160,20,"Type: "+(vehicle?"Vehicle":journal?"Journal":"Master"),false,chip,true),
                new Control(PREVIOUS,left+15,top+166+extra,24,18,"<",false,page>0,paper),
                new Control(NEXT,left+213,top+166+extra,24,18,">",false,page<JournalText.MAX_ENTRIES-1,paper),
                new Control(DONE,left+165,top+205+extra,72,20,"Done",false,true,true),
                new Control(PROGRAM,left+15,top+205+extra,72,20,"Program",false,canProgram,true),
                new Control(COPY,left+90,top+205+extra,72,20,"Copy",false,canCopy,true)));
    }

    public static final class Control extends DialogControl {
        public final boolean visible;
        private Control(int id,int x,int y,int width,int height,String label,boolean tab,boolean enabled,boolean visible) {
            super(id,x,y,width,height,label,tab,enabled);
            this.visible=visible;
        }
    }

    @FunctionalInterface public interface Fill {
        void rect(int x,int y,int right,int bottom,int color);
    }

    public static void frame(Fill fill,int height) {
        int bottom=185+extra(height);
        fill.rect(13,99,239,100,0xff506878);
        fill.rect(13,100,14,bottom,0xff506878);
        fill.rect(238,100,239,bottom,0xff506878);
        fill.rect(13,bottom-1,239,bottom,0xff506878);
    }

    public static void paper(Fill fill,int height,boolean editing,boolean selected,int thumb,int thumbHeight,boolean scrollable) {
        int bottom=paperBottom(height);
        fill.rect(PAPER_LEFT-1,PAPER_TOP-1,238,bottom+1,editing?0xff506070:0xff777777);
        fill.rect(PAPER_LEFT,PAPER_TOP,237,bottom,selected?0xff385570:0xff101820);
        fill.rect(PAPER_SCROLL_LEFT,PAPER_TOP,PAPER_SCROLL_RIGHT,bottom,0xff303840);
        fill.rect(PAPER_SCROLL_LEFT,thumb,PAPER_SCROLL_RIGHT,thumb+thumbHeight,scrollable?0xff8baec0:0xff536674);
    }

    public static void slot(Fill fill,int x,int y) {
        fill.rect(x-1,y-1,x+17,y+17,0xff555555);
        fill.rect(x,y,x+16,y+16,0xff8b8b8b);
    }

    private ProgrammerDialog() {}
}
