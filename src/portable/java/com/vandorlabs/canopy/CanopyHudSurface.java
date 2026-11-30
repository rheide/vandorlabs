package com.vandorlabs.canopy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One continuous set of display coordinates across the main glazing. */
public final class CanopyHudSurface {
    private CanopyHudSurface() {}

    public static List<CanopyFace> project(List<CanopyFace> source,boolean separateRoof) {
        return project(source,separateRoof,false,0);
    }

    public static List<CanopyFace> projectFront(List<CanopyFace> source) {
        double minY=Double.POSITIVE_INFINITY,maxY=Double.NEGATIVE_INFINITY;
        for(CanopyFace face:source)if(face.baseMaterial.equals("glass")){
            for(int i=0;i<face.points();i++){
                double y=face.vertex(i).y;
                minY=Math.min(minY,y);maxY=Math.max(maxY,y);
            }
        }
        return project(source,false,true,(minY+maxY)/2);
    }

    private static List<CanopyFace> project(List<CanopyFace> source,boolean separateRoof,boolean front,double centerY) {
        double minX=Double.POSITIVE_INFINITY,maxX=Double.NEGATIVE_INFINITY;
        double minV=minX,maxV=maxX;
        List<CanopyFace> panes=new ArrayList<>();
        for(CanopyFace face:source){
            if(!mainPane(face,separateRoof))continue;
            panes.add(face);
            for(int i=0;i<face.points();i++){
                CanopyPoint p=face.vertex(i);
                minX=Math.min(minX,p.x);maxX=Math.max(maxX,p.x);
                double v=vertical(p.y,p.z,front,centerY);
                minV=Math.min(minV,v);maxV=Math.max(maxV,v);
            }
        }
        if(maxX-minX<1e-8||maxV-minV<1e-8)return Collections.emptyList();
        List<CanopyFace> projected=new ArrayList<>(panes.size());
        for(CanopyFace face:panes){
            double[][] uv=new double[face.points()][2];
            for(int i=0;i<face.points();i++){
                CanopyPoint p=face.vertex(i);
                uv[i][0]=(p.x-minX)/(maxX-minX);
                uv[i][1]=(vertical(p.y,p.z,front,centerY)-minV)/(maxV-minV);
            }
            projected.add(face.geometryOwned(face.vertices,uv,false));
        }
        return projected;
    }

    public static double vertical(double y,double z,boolean front,double centerY){
        return front?y+(y-centerY)*z*.12:z+y;
    }

    private static boolean mainPane(CanopyFace face,boolean separateRoof){
        if(!face.baseMaterial.equals("glass"))return false;
        for(int i=1;i+1<face.points();i++){
            CanopyPoint normal=face.vertex(i).subtract(face.vertex(0)).crossProduct(face.vertex(i+1).subtract(face.vertex(0)));
            if(normal.lengthSquared()>1e-16){
                if(separateRoof&&Math.abs(normal.z)<1e-8&&Math.abs(normal.x)<1e-8)return false;
                return Math.abs(normal.x)<=Math.max(Math.abs(normal.y),Math.abs(normal.z));
            }
        }
        return false;
    }
}
