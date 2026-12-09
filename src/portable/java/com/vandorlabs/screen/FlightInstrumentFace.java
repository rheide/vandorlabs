package com.vandorlabs.screen;

import java.util.Locale;

/** Pixel geometry and labels shared by the projected HUD and full or half instrument displays. */
public final class FlightInstrumentFace {
    public interface Canvas {
        void begin();
        void end();
        void background(int height,int color);
        default boolean bezel(double x,double y,double radius){return false;}
        void vertex(double x,double y,double z,int color);
        void label(String text,double x,double y,double width,float scale,int color);
        void pushHud(float scale,double x,double y,double originX,double originY);
        void popHud();
    }
    private FlightInstrumentFace(){}
    private static final int EDGE = 0xff6d8796, FACE = 0xff19232d, MARK = 0xffcadddf, POINTER = 0xffffbb52;
    private static final int STEPS = 32;
    private static final double TAU = Math.PI * 2;

    public static void draw(Canvas canvas,VehicleInstrument instrument,int height,double pitch,double bank,double heading,
                                 double altitude,double speed,double projectedMax,boolean frontGlass,boolean longSlope,boolean longCanopy){
        if(instrument.isHud()){
            float scale=instrument==VehicleInstrument.HUD?(longCanopy?.24F:.48F):(longCanopy?.48F:.72F);
            canvas.pushHud(scale,64,height*(longSlope?LONG_SLOPE_HUD_CENTER:.5),64,height*(frontGlass?.48:.40));
            try{drawHud(canvas,height,pitch,bank,heading,altitude,speed,frontGlass,longSlope,longCanopy);}
            finally{canvas.popHud();}
            return;
        }
        boolean compact = height < 96;
        double x = compact ? 96 : 64;
        double y = compact ? height / 2D : height / 2D + 1;
        double radius = compact ? Math.min(29,height / 2D - 3) : Math.min(45,height / 2D - 15);
        if (radius < 2) return;
        double airspeedRange = Math.max(30, Math.ceil(projectedMax/10)*10);
        canvas.begin();
        canvas.background(height,0xff101a22);
        boolean engraved=canvas.bezel(x,y,radius);
        if(!engraved){
            arcDisc(canvas,x,y,radius,.01,EDGE,0,TAU,x,y);
            arcDisc(canvas,x,y,radius-1.4,.015,FACE,0,TAU,x,y);
        }
        switch (instrument) {
            case ATTITUDE:
                attitude(canvas,x,y,engraved?radius*.78:radius-3,pitch,bank,engraved?1.1:.65);
                break;
            case COMPASS:
                marks(canvas,x,y,radius,12,360,0);
                needle(canvas,x,y,radius*.68,heading,.035,POINTER);
                break;
            case ALTIMETER:
                marks(canvas,x,y,radius,20,360,0);
                needle(canvas,x,y,radius*.44,altitude*.036,.03,MARK);
                needle(canvas,x,y,radius*.72,altitude*.36,.035,POINTER);
                break;
            case AIRSPEED:
                marks(canvas,x,y,radius,20,270,-135);
                needle(canvas,x,y,radius*.72,-135+270*Math.min(1,speed/airspeedRange),.035,POINTER);
                break;
            default:
                break;
        }
        canvas.end();

        String title, value, unit;
        switch (instrument) {
            case ATTITUDE:
                title = "ATTITUDE";
                value = String.format(Locale.ROOT,"%+.0f° pitch",pitch);
                unit = String.format(Locale.ROOT,"%+.0f° bank",bank);
                break;
            case COMPASS:
                title = "COMPASS";
                value = String.format(Locale.ROOT,"%03d°",Math.floorMod(Math.round(heading),360L));
                unit = "";
                compassLabels(canvas,x,y,radius,compact);
                break;
            case ALTIMETER:
                title = "ALTIMETER";
                value = String.format(Locale.ROOT,"%,.0f m",altitude);
                unit = "";
                scaleLabels(canvas,x,y,radius,compact,0,360,new String[]{"0","2","4","6","8"});
                break;
            case AIRSPEED:
                title = "AIRSPEED";
                value = String.format(Locale.ROOT,"%,.1f kb/h",speed);
                unit = projectedMax > 0 ? String.format(Locale.ROOT,"MAX %,.1f",projectedMax) : "";
                scaleLabels(canvas,x,y,radius,compact,-135,270,new String[]{"0",Long.toString(Math.round(airspeedRange/2)),Long.toString(Math.round(airspeedRange))});
                break;
            default:
                title = value = unit = "";
        }
        if (compact) {
            canvas.label(title,35,y-14,64,.86F,0xcadddf);
            canvas.label(value,35,y-3,64,1,0xffffff);
            canvas.label(unit,35,y+8,64,.82F,0xa7bbca);
        } else {
            canvas.label(title,x,4,120,1,0xcadddf);
            canvas.label(value + (unit.isEmpty() ? "" : "   " + unit),x,height-9,120,.86F,0xffffff);
        }
    }

    /** Transparent flight symbology. The centre stays clear at the horizon. */
    public static final double LONG_SLOPE_HUD_CENTER=.33;

    private static void drawHud(Canvas canvas,int height,double pitch,double bank,double heading,double altitude,double speed,boolean frontGlass,boolean longSlope,boolean longCanopy){
        final int green=0xff8dffbf;
        double x=frontGlass?45:64,y=height*(frontGlass?.35:.38),angle=Math.toRadians(bank),nx=Math.sin(angle),ny=Math.cos(angle);
        canvas.begin();
        for(int mark=-90;mark<=90;mark+=10){
            double offset=(pitch-mark)*height/(frontGlass?130:120);
            // Rungs above a long slope's horizon would be magnified just over the pilot's head.
            if(Math.abs(offset)>height*(frontGlass?.09:longSlope?.07:.13))continue;
            double cx=x+nx*offset,cy=y+ny*offset,span=mark==0?(frontGlass?12:22):7;
            line(canvas,cx-ny*span,cy+nx*span,cx-ny*3,cy+nx*3,1,.03,green);
            line(canvas,cx+ny*3,cy-nx*3,cx+ny*span,cy-nx*span,1,.03,green);
        }
        line(canvas,x-7,y,x-2,y,1,.04,POINTER);
        line(canvas,x-2,y,x,y+2,1,.04,POINTER);
        line(canvas,x,y+2,x+2,y,1,.04,POINTER);
        line(canvas,x+2,y,x+7,y,1,.04,POINTER);
        canvas.end();
        // On a long slope the heading sits under the pitch readout instead of above the horizon.
        double headingX=frontGlass?83:64,headingY=height*(frontGlass?.29:longSlope?.62:.26);
        double speedX=frontGlass||longSlope?44:28,altX=frontGlass||longSlope?84:100;
        double valueY=height*(frontGlass?.66:.43);
        hudLabel(canvas,String.format(Locale.ROOT,"%03d°",Math.floorMod(Math.round(heading),360L)),headingX,headingY,34,1,green);
        if(longCanopy){
            hudLabel(canvas,Long.toString(Math.round(speed)),speedX,valueY,34,1,green);
            hudLabel(canvas,Long.toString(Math.round(altitude)),altX,valueY,34,1,green);
            return;
        }
        hudLabel(canvas,"SPD",speedX,valueY-9,32,.8F,green);
        hudLabel(canvas,String.format(Locale.ROOT,"%.1f kb/h",speed),speedX,valueY,34,1,green);
        hudLabel(canvas,"ALT",altX,valueY-9,32,.8F,green);
        hudLabel(canvas,Math.round(altitude)+" m",altX,valueY,34,1,green);
        hudLabel(canvas,String.format(Locale.ROOT,"%+.0f°",pitch),headingX,height*(frontGlass?.38:.54),32,.85F,green);
    }

    private static void hudLabel(Canvas canvas,String text,double x,double y,double width,float scale,int color){
        // A one-pixel keyline keeps the projected text readable against snow and bright cloud.
        final int shadow=0xff18362a;
        canvas.label(text,x-.65,y,width,scale,shadow);
        canvas.label(text,x+.65,y,width,scale,shadow);
        canvas.label(text,x,y-.65,width,scale,shadow);
        canvas.label(text,x,y+.65,width,scale,shadow);
        canvas.label(text,x,y,width,scale,color);
    }

    private static void attitude(Canvas canvas,double x,double y,double r,double pitch,double bank,double rungWidth) {
        double radians = Math.toRadians(bank);
        double nx = Math.sin(radians), ny = Math.cos(radians);
        double offset = Math.max(-r,Math.min(r,pitch*r/50));
        double groundAngle = Math.atan2(ny,nx);
        double half = Math.acos(offset/r);
        arcDisc(canvas,x,y,r,.02,0xff3c7199,0,TAU,x,y);
        if (half > 0) {
            arcDisc(canvas,x,y,r,.025,0xff845d40,groundAngle-half,groundAngle+half,x+nx*offset,y+ny*offset);
        }
        for (int degrees=-20; degrees<=20; degrees+=10) {
            double d = offset + degrees*r/50;
            if (Math.abs(d)>=r) continue;
            double length = Math.sqrt(r*r-d*d);
            if (degrees!=0) length = Math.min(length,r*(Math.abs(degrees)==10?.22:.32));
            double cx=x+nx*d, cy=y+ny*d;
            line(canvas,cx-ny*length,cy+nx*length,cx+ny*length,cy-nx*length,degrees==0?1.3:rungWidth,.028,MARK);
        }
        double wing=r*.58;
        line(canvas,x-wing,y,x-r*.12,y,1.5,.035,POINTER);
        line(canvas,x+r*.12,y,x+wing,y,1.5,.035,POINTER);
        line(canvas,x-1,y,x+1,y,1.5,.035,POINTER);
    }

    private static void marks(Canvas canvas,double x,double y,double r,int count,double sweep,double start) {
        int end = sweep==360 ? count-1 : count;
        for (int i=0;i<=end;i++) {
            double angle = Math.toRadians(start+i*sweep/count-90);
            double dx = Math.cos(angle), dy = Math.sin(angle);
            double inner = r * (i%(count==12?3:4)==0?.82:.90);
            line(canvas,x+dx*inner,y+dy*inner,x+dx*(r-2),y+dy*(r-2),.7,.025,MARK);
        }
    }

    private static void needle(Canvas canvas,double x,double y,double length,double degrees,double z,int color) {
        double angle = Math.toRadians(degrees-90);
        double dx = Math.cos(angle), dy = Math.sin(angle);
        line(canvas,x-dx*3,y-dy*3,x+dx*length,y+dy*length,1.5,z,color);
        arcDisc(canvas,x,y,2.1,z+.001,EDGE,0,TAU,x,y);
    }

    private static void compassLabels(Canvas canvas,double x,double y,double r,boolean compact) {
        scaleLabels(canvas,x,y,r,compact,0,360,new String[]{"N","E","S","W"});
    }

    private static void scaleLabels(Canvas canvas,double x,double y,double r,boolean compact,double start,double sweep,String[] values) {
        double distance = r * .66;
        for (int i=0;i<values.length;i++) {
            double angle = Math.toRadians(start+i*sweep/(sweep==360?values.length:values.length-1)-90);
            canvas.label(values[i],x+distance*Math.cos(angle),y+distance*Math.sin(angle)-3,r*.56,compact?.62F:.76F,0xcadddf);
        }
    }

    private static void arcDisc(Canvas canvas,double x,double y,double radius,double z,int color,double start,double end,double cx,double cy) {
        for (int i=0;i<STEPS;i++) {
            double a=start+(end-start)*i/STEPS, d=start+(end-start)*(i+1)/STEPS;
            canvas.vertex(cx,cy,z,color);
            canvas.vertex(x+Math.cos(d)*radius,y+Math.sin(d)*radius,z,color);
            canvas.vertex(x+Math.cos(a)*radius,y+Math.sin(a)*radius,z,color);
            canvas.vertex(x+Math.cos(a)*radius,y+Math.sin(a)*radius,z,color);
        }
    }

    private static void line(Canvas canvas,double x1,double y1,double x2,double y2,double width,double z,int color) {
        double scale = width / (2 * Math.hypot(x2-x1,y2-y1));
        double nx = (y2-y1)*scale, ny = (x1-x2)*scale;
        canvas.vertex(x1+nx,y1+ny,z,color);
        canvas.vertex(x2+nx,y2+ny,z,color);
        canvas.vertex(x2-nx,y2-ny,z,color);
        canvas.vertex(x1-nx,y1-ny,z,color);
    }

}
