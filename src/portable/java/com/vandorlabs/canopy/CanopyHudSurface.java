package com.vandorlabs.canopy;

import java.util.ArrayList;
import java.util.List;

/** Continuous display coordinates across the windshield, roof and each physical side pane. */
public final class CanopyHudSurface {
    private CanopyHudSurface() {}

    public static List<CanopyFace> project(List<CanopyFace> source,boolean separateRoof) {
        return new Projection(source,separateRoof,false).faces(source,false);
    }

    public static List<CanopyFace> projectFront(List<CanopyFace> source) {
        return new Projection(source,false,true).faces(source,false);
    }

    public static double vertical(double y,double z,boolean front,double centerY) {
        return front ? y+(y-centerY)*z*.12 : z+y;
    }

    public static final class Projection {
        private final Pane[] panes={new Pane(),new Pane(),new Pane()};
        private final Pane[] tallSide={new Pane(),new Pane(),new Pane()};
        private final Pane roof=new Pane();
        private final boolean separateRoof,front;
        private final double centerX,centerY;

        public Projection(List<CanopyFace> source,boolean separateRoof,boolean front) {
            this.separateRoof=separateRoof; this.front=front;
            Pane bounds=new Pane();
            for(CanopyFace face:source)if(isGlass(face)){
                for(CanopyPoint point:face.vertices)bounds.include(point.x,point.y);
            }
            centerX=(bounds.minU+bounds.maxU)*.5;centerY=(bounds.minV+bounds.maxV)*.5;
            for(CanopyFace face:source)if(isGlass(face)){
                if(isRoof(face)){
                    for(CanopyPoint point:face.vertices)roof.include(point.x,point.z);
                    continue;
                }
                boolean side=CanopyGlazing.side(face,separateRoof);
                Pane pane=panes[paneIndex(face,side)];
                for(CanopyPoint point:face.vertices)pane.include(u(point,side),v(point,side));
            }
            // Keep the readable region of a tapered side display near the upper edge.
            for(CanopyFace face:source)if(isGlass(face)&&!isRoof(face)&&CanopyGlazing.side(face,separateRoof)){
                int index=paneIndex(face,true);
                Pane pane=panes[index];
                double top=pane.minV+(pane.maxV-pane.minV)*.75;
                for(CanopyPoint point:face.vertices)if(point.y>=top)tallSide[index].include(u(point,true),point.y);
            }
        }

        public List<CanopyFace> faces(List<CanopyFace> source,boolean side) {
            List<CanopyFace> result=new ArrayList<>();
            for(CanopyFace face:source){
                if(isGlass(face)&&CanopyGlazing.side(face,separateRoof)==side)
                    result.add(face.geometryOwned(face.vertices,coordinates(face,side),false));
            }
            return result;
        }

        public double[][] coordinates(CanopyFace face,boolean side) {
            if(isRoof(face)){
                double[][] uv=new double[face.points()][2];
                for(int i=0;i<uv.length;i++){
                    CanopyPoint point=face.vertex(i);
                    uv[i][0]=(point.x-roof.minU)/(roof.maxU-roof.minU);
                    uv[i][1]=(point.z-roof.minV)/(roof.maxV-roof.minV);
                }
                return uv;
            }
            int index=paneIndex(face,side);
            Pane pane=panes[index],upper=tallSide[index];
            double width=pane.maxU-pane.minU;
            if(width<1e-9||pane.maxV-pane.minV<1e-9)return CanopySurfaceUv.coordinates(face,false);
            boolean tapered=side&&upper.maxU-upper.minU>=width*.25;
            double left=tapered?upper.minU:pane.minU;
            double span=tapered?upper.maxU-upper.minU:width;
            double[][] result=new double[face.points()][2];
            for(int i=0;i<result.length;i++){
                CanopyPoint point=face.vertex(i);
                result[i][0]=Math.max(0,Math.min(1,(u(point,side)-left)/span));
                result[i][1]=(v(point,side)-pane.minV)/(pane.maxV-pane.minV);
            }
            return result;
        }

        private boolean isRoof(CanopyFace face){return separateRoof&&CanopyGlazing.roof(face);}
        private static boolean isGlass(CanopyFace face){return face.baseMaterial.equals("glass");}
        private int paneIndex(CanopyFace face,boolean side){
            if(!side)return 0;
            double x=0;
            for(CanopyPoint point:face.vertices)x+=point.x;
            return x<face.points()*centerX?1:2;
        }
        private static double u(CanopyPoint point,boolean side){return side?-point.z:point.x;}
        private double v(CanopyPoint point,boolean side){return side?point.y:vertical(point.y,point.z,front,centerY);}
    }

    private static final class Pane {
        double minU=Double.POSITIVE_INFINITY,minV=minU,maxU=-minU,maxV=-minU;
        void include(double u,double v){
            minU=Math.min(minU,u);maxU=Math.max(maxU,u);
            minV=Math.min(minV,v);maxV=Math.max(maxV,v);
        }
    }
}
