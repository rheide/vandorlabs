package com.vandorlabs.screen;

/** Layout and units of the same full- and half-height resource display on both loaders. */
public final class VehicleReservesPanel {
    public interface Rectangles {
        void rectangle(int left,int top,int right,int bottom,double depth,int color);
    }
    public interface Labels {
        void text(String text,int x,int y,int width,int color);
    }
    public static class Reading {
        public long fuel,tankCapacity,charge,batteryCapacity;
        public int drives,racks;
        public boolean complete=true;
        public void drive(long stored,long capacity){drives++;fuel+=stored;tankCapacity+=capacity;}
        public void rack(long stored,long capacity){racks++;charge+=stored;batteryCapacity+=capacity;}
    }
    public static void background(Rectangles canvas,Reading value,int height,boolean opaque){
        if(opaque)canvas.rectangle(0,0,128,height,0,0xff12212b);
        bar(canvas,height<=64?14:35,value.fuel,value.tankCapacity,0xffe5a344);
        bar(canvas,height<=64?45:87,value.charge,value.batteryCapacity,0xff54d4b0);
    }
    private static void bar(Rectangles canvas,int top,long stored,long capacity,int color){
        canvas.rectangle(6,top,122,top+6,.01,0xff32444f);
        int filled=capacity>0?(int)Math.min(116,Math.round(116D*stored/capacity)):0;
        if(filled>0)canvas.rectangle(6,top,6+filled,top+6,.02,color);
    }
    public static void labels(Labels canvas,Reading value,int height){
        boolean small=height<=64;
        if(!small)canvas.text(value.complete?"VEHICLE RESERVES":"PARTIAL RESERVES",6,5,116,0xd7e6ec);
        label(canvas,"Fuel",value.drives,"drive",value.fuel,value.tankCapacity,"mB",small?3:24,small&&!value.complete);
        label(canvas,"Battery",value.racks,"rack",value.charge,value.batteryCapacity,"RF",small?34:76,small&&!value.complete);
    }
    private static void label(Labels canvas,String label,int count,String source,long stored,long capacity,String unit,int y,boolean partial){
        String percent=capacity>0?Math.round(100D*stored/capacity)+"%":"—";
        canvas.text(label+"  "+percent+(partial?" *":""),6,y,74,0xffffff);
        canvas.text(count+" "+source+(count==1?"":"s"),82,y,40,0xb4c6cf);
        canvas.text(stored+" / "+capacity+" "+unit,6,y+19,116,0xd7e6ec);
    }
    private VehicleReservesPanel(){}
}
