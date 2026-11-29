package com.vandorlabs.client;

import net.minecraft.client.renderer.vertex.VertexFormat;

/** Allocation-free vertex format comparison for per-frame cache checks. */
final class VertexFormats {
    /** The same result as {@link VertexFormat#equals}, without its list iterators. */
    static boolean same(VertexFormat a,VertexFormat b){
        if(a==b)return true;
        if(a==null||b==null||a.getNextOffset()!=b.getNextOffset()||a.getElementCount()!=b.getElementCount())return false;
        for(int i=0;i<a.getElementCount();i++)if(!a.getElement(i).equals(b.getElement(i))||a.getOffset(i)!=b.getOffset(i))return false;
        return true;
    }
    private VertexFormats(){}
}
