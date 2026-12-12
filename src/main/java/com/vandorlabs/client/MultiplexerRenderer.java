package com.vandorlabs.client;

import com.vandorlabs.circuit.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;

/** Stepped contacts in pixel units. The local origin is the centre of the board surface. */
public final class MultiplexerRenderer extends TileEntitySpecialRenderer<MultiplexerTile> {
    public static final class Contacts {
        private final BufferBuilder b=Tessellator.getInstance().getBuffer();
        private final TextureAtlasSprite metal;
        private final double x,y,z;
        private final int light;
        private final EnumFacing normal;
        private EnumFacing across,out;
        public Contacts(double x,double y,double z,EnumFacing normal,int light){
            this.x=x;this.y=y;this.z=z;this.normal=normal;this.light=light;
            Minecraft mc=Minecraft.getMinecraft();
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            metal=mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/iron_block");
            b.begin(7,BlockSurfaceFormat.get());
        }
        public void edge(EnumFacing edge){out=edge;across=MultiplexerTile.right(normal,out);}
        private void point(double a,double h,double r,EnumFacing face,int color,int brightness,int corner){
            b.pos(x+(a*across.getFrontOffsetX()+h*normal.getFrontOffsetX()+r*out.getFrontOffsetX())/16,
                  y+(a*across.getFrontOffsetY()+h*normal.getFrontOffsetY()+r*out.getFrontOffsetY())/16,
                  z+(a*across.getFrontOffsetZ()+h*normal.getFrontOffsetZ()+r*out.getFrontOffsetZ())/16)
                .color(color>>16&255,color>>8&255,color&255,255)
                .tex(metal.getInterpolatedU(corner<2?2:14),metal.getInterpolatedV(corner==0||corner==3?2:14))
                .lightmap(brightness&65535,brightness>>>16)
                .normal(face.getFrontOffsetX(),face.getFrontOffsetY(),face.getFrontOffsetZ()).endVertex();
        }
        // Vertex bits select across, height and outward maxima respectively.
        private static final int[][] FACES={{0,1,3,2},{4,6,7,5},{0,2,6,4},{1,5,7,3},{2,3,7,6},{0,4,5,1}};
        private void box(double a,double w,double h,double height,double r,double end,int color,int brightness){
            EnumFacing[] normals={out.getOpposite(),out,across.getOpposite(),across,normal,normal.getOpposite()};
            for(int f=0;f<6;f++)for(int k=0;k<4;k++){
                int v=FACES[f][k];
                point(a+((v&1)==0?-.5:.5)*w,h+((v&2)==0?0:height),(v&4)==0?r:end,normals[f],color,brightness,k);
            }
        }
        public void leg(double a,double w,int color,int brightness){
            box(a,w,-.87,.61,6.85,7.6,0xd9aa58,light);
            box(a,w,-1.68,.82,7.24,7.6,0xbb8038,light);
            box(a,w,-1.98,.32,7.24,8,0xffdb83,light);
            box(a,w*.82,-.27,.39,6.8,7.43,color,brightness);
        }
        public void finish(){Tessellator.getInstance().draw();}
    }
    @Override public void render(MultiplexerTile tile,double x,double y,double z,float partial,int stage,float alpha){
        EnumFacing n=tile.normal();
        int light=tile.getWorld().getCombinedLight(tile.getPos(),0);
        Contacts c=new Contacts(x+.5-.375*n.getFrontOffsetX(),y+.5-.375*n.getFrontOffsetY(),z+.5-.375*n.getFrontOffsetZ(),n,light);
        c.edge(tile.settings.top);
        for(int i=0;i<8;i++){
            double a=6.125-1.75*i;
            int value=tile.level(i);
            int color=tile.settings.mode[i]==0?0x52606c:tile.settings.mode[i]==MultiplexerTile.OUT?0xffb448:0x53e5e1;
            int brightness=value==0?light:15728880;
            c.leg(a,.94,color,light);
            c.box(a,.48,.01,.09,3.91,6.87,0xd7ae70,light);
            c.box(a,1.2,.1,.32,4.55,5.94,0x222938,light);
            c.box(a,.9,.42,.1,4.72,5.76,value==0?0x474154:color,brightness);
            if(value>0)c.box(a,.54,.11,.12,6.04,6.04+.72*value/15,0xff6550,brightness);
        }
        c.box(2.4,.7,.81,.1,2.05,2.75,0xffffff,light);
        c.box(0,3,.81,.1,-.35,.35,tile.linked?0xac78ff:0x483552,tile.linked?15728880:light);
        c.finish();
    }
}
