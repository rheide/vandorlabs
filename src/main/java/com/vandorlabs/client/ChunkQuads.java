package com.vandorlabs.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;

/**
 * Converts block-local vertex records (position, colour, UV, unused) into unshaded baked
 * quads for chunk emission. Tile renderers draw these surfaces with GL lighting disabled, so
 * the quads skip diffuse face shading; the chunk builder supplies world light per block.
 */
final class ChunkQuads {
    /** Vanilla item record layout; OptiFine widens 28-int quad data itself when shaders are active. */
    static final VertexFormat RECORD=new VertexFormat()
            .addElement(DefaultVertexFormats.POSITION_3F).addElement(DefaultVertexFormats.COLOR_4UB)
            .addElement(DefaultVertexFormats.TEX_2F).addElement(DefaultVertexFormats.NORMAL_3B).addElement(DefaultVertexFormats.PADDING_1B);

    /**
     * True when every block-local vertex lies inside the chunk section holding {@code pos}.
     * Geometry crossing into another section could be culled with its own section.
     */
    static boolean contained(int[] records,net.minecraft.util.math.BlockPos pos){
        double ox=pos.getX()&15,oy=pos.getY()&15,oz=pos.getZ()&15,e=1e-4;
        for(int v=0;v+2<records.length;v+=7){
            double x=ox+Float.intBitsToFloat(records[v]),y=oy+Float.intBitsToFloat(records[v+1]),z=oz+Float.intBitsToFloat(records[v+2]);
            if(x<-e||x>16+e||y<-e||y>16+e||z<-e||z>16+e)return false;
        }
        return true;
    }
    /** @return immutable quads, or null when the records do not form whole quads. */
    static List<BakedQuad> fromRecords(int[] records){return fromRecords(records,false);}
    /**
     * @param doubleSided also emit each quad with reversed winding, for surfaces whose tile
     *        renderer draws with face culling disabled; the reversed copy is culled from the front.
     */
    static List<BakedQuad> fromRecords(int[] records,boolean doubleSided){
        if(records.length==0||records.length%28!=0)return null;
        TextureAtlasSprite sprite=Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        List<BakedQuad> quads=new ArrayList<>(records.length/28);
        for(int q=0;q<records.length;q+=28){
            int[] data=Arrays.copyOfRange(records,q,q+28);
            float[] n=normal(data);
            int packed=((int)(n[0]*127)&255)|((int)(n[1]*127)&255)<<8|((int)(n[2]*127)&255)<<16;
            for(int v=0;v<4;v++)data[v*7+6]=packed;
            quads.add(new BakedQuad(data,-1,EnumFacing.getFacingFromVector(n[0],n[1],n[2]),sprite,false,RECORD));
            if(doubleSided){
                int[] back=new int[28];int packedBack=((int)(-n[0]*127)&255)|((int)(-n[1]*127)&255)<<8|((int)(-n[2]*127)&255)<<16;
                for(int v=0;v<4;v++){System.arraycopy(data,((4-v)%4)*7,back,v*7,7);back[v*7+6]=packedBack;}
                quads.add(new BakedQuad(back,-1,EnumFacing.getFacingFromVector(-n[0],-n[1],-n[2]),sprite,false,RECORD));
            }
        }
        return Collections.unmodifiableList(quads);
    }
    private static float[] normal(int[] d){
        float ax=f(d,14)-f(d,0),ay=f(d,15)-f(d,1),az=f(d,16)-f(d,2),bx=f(d,21)-f(d,7),by=f(d,22)-f(d,8),bz=f(d,23)-f(d,9);
        float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx,l=(float)Math.sqrt(x*x+y*y+z*z);
        return l<1e-9F?new float[]{0,1,0}:new float[]{x/l,y/l,z/l};
    }
    private static float f(int[] d,int i){return Float.intBitsToFloat(d[i]);}
    private ChunkQuads(){}
}
