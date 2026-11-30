package com.vandorlabs.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Source Wireless Transmitter and Receiver editors and the held transmitter's channel panel. */
public final class WirelessDialog {
    public static final int GENERAL = 100, REDSTONE = 101, TRANSMITTER = 90;
    public static final int SIGNAL = 1, PORT = 2, ON = 3, OFF = 4, DONE = 5;
    public static final int FIELD_X = 12, CHANNEL_Y = 72, CHANNEL_HEIGHT = 18;
    public static final int RECEIVE_LABEL_Y = 60, ANALOG_HINT_Y = 180;
    public static final String RECEIVE_LABEL = "Receive channels";
    public static final String ANALOG_HINT = "On level follows received signal";
    public static final String ON_PREFIX = "On level: ", OFF_PREFIX = "Off level: ";
    private static final String[] FACES = {"down", "up", "north", "south", "west", "east"};

    public static final class Layout {
        public final int left, top, width, height, fieldWidth;
        public final boolean transmitter;

        public Layout(int screenWidth, int screenHeight, boolean transmitter) {
            this.transmitter=transmitter;
            width=Math.min(280,screenWidth-12);
            height=Math.min(transmitter?218:248,screenHeight-8);
            left=(screenWidth-width)/2;
            top=(screenHeight-height)/2;
            fieldWidth=width-2*FIELD_X;
        }

        public List<Control> controls(int page, int face, boolean analog, int on, int off) {
            List<Control> result=new ArrayList<>();
            result.add(new Control(GENERAL,left+12,top+32,112,"General",true,page!=0));
            result.add(new Control(REDSTONE,left+128,top+32,140,"Redstone",true,page!=1));
            if (page==0) {
                result.add(control(PORT,66,(transmitter?"Input":"Output")+" port: "+FACES[face],true));
            } else {
                if (transmitter) result.add(control(TRANSMITTER,70,"Redstone Transmitter...",true));
                result.add(control(SIGNAL,transmitter?140:102,"Signal: "+(analog?"Analog":"Digital"),true));
                if (!transmitter) {
                    result.add(control(ON,128,ON_PREFIX+on,!analog));
                    result.add(control(OFF,154,OFF_PREFIX+off,true));
                }
            }
            result.add(control(DONE,height-30,"Done",true));
            return Collections.unmodifiableList(result);
        }

        private Control control(int id,int y,String label,boolean enabled) {
            return new Control(id,left+FIELD_X,top+y,fieldWidth,label,false,enabled);
        }
    }

    public static final class Control extends DialogControl {
        private Control(int id,int x,int y,int width,String label,boolean tab,boolean enabled) {
            super(id,x,y,width,20,label,tab,enabled);
        }
    }

    public static final class Item {
        public static final int WIDTH=280, HEIGHT=100, FIELD_X=12, FIELD_Y=36, FIELD_WIDTH=WIDTH-24, FIELD_HEIGHT=18;
        public static final String TITLE="Transmitter Channels";

        public static Control done(int left,int top,boolean loaded) {
            return new Control(1,left+FIELD_X,top+66,FIELD_WIDTH,"Done",false,loaded);
        }

        private Item() {}
    }

    public static String title(boolean transmitter) {
        return transmitter?"Redstone Transmitter Block":"Redstone Receiver Block";
    }

    public static int faces() { return FACES.length; }

    private WirelessDialog() {}
}
