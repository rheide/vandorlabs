package com.vandorlabs.canopy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One continuous set of display coordinates across the sloping front glass of an opening canopy. */
public final class CanopyHudSurface {
    private CanopyHudSurface() {}

    public static List<CanopyFace> project(List<CanopyFace> source,boolean separateRoof) {
        double minX=Double.POSITIVE_INFINITY,maxX=Double.NEGATIVE_INFINITY;
        double minV=minX,maxV=maxX;
        List<CanopyFace> panes=new ArrayList<>();
        for(CanopyFace face:source){
            if(!mainPane(face,separateRoof))continue;
            panes.add(face);
            for(int i=0;i<face.points();i++){
                CanopyPoint p=face.vertex(i);
                minX=Math.min(minX,p.x);maxX=Math.max(maxX,p.x);
                minV=Math.min(minV,p.y+p.z);maxV=Math.max(maxV,p.y+p.z);
            }
        }
        if(maxX-minX<1e-8||maxV-minV<1e-8)return Collections.emptyList();
        List<CanopyFace> projected=new ArrayList<>(panes.size());
        for(CanopyFace face:panes){
            double[][] uv=new double[face.points()][2];
            for(int i=0;i<face.points();i++){
                CanopyPoint p=face.vertex(i);
                uv[i][0]=(p.x-minX)/(maxX-minX);
                uv[i][1]=(p.y+p.z-minV)/(maxV-minV);
            }
            projected.add(face.geometryOwned(face.vertices,uv,false));
        }
        return projected;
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
