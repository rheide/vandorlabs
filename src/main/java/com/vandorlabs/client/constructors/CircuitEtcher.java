package com.vandorlabs.client.constructors;

import com.vandorlabs.circuit.CircuitWorkbench;
import com.vandorlabs.gear.core.GearMotion;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.WeakHashMap;

/** A rail-mounted carriage, nested square tubes and a permanently attached laser head. */
final class CircuitEtcher {
    private static final ResourceLocation SOCKET=new ResourceLocation("vandorlabs","textures/machines/etch_socket.png");
    private static final WeakHashMap<TileEntityConstructor,CircuitEtcher> instances=new WeakHashMap<>();
    private double progress,from,target,changed,last=Double.NaN,x=1.5,z=1.04;
    private BufferBuilder buffer;
    private TextureAtlasSprite white;

    static void render(TileEntityConstructor tile){
        instances.computeIfAbsent(tile,k->new CircuitEtcher()).draw(tile,MachineVisualMotion.now());
    }

    private void draw(TileEntityConstructor tile,double now){
        int[] path=tile.circuitBoard.etchPath();
        boolean active=tile.processing()&&path.length>0,cutting=active&&tile.working();
        double elapsed=Double.isNaN(last)?0:Math.max(0,now-last);
        last=now;
        // Server progress is normally published every five ticks. Follow it on the pause-aware clock.
        if(active){
            if(tile.buildProgress()!=target){
                from=progress;target=tile.buildProgress();changed=now;
            }
            progress=from+(target-from)*Math.min(1,Math.max(0,now-changed)/5);
        }else from=target=progress=0;
        double gx=1.5,gz=1.04;
        if(active){
            double travel=Math.max(0,(progress-.04)/.90);
            double cursor=travel<.8?travel/.8*path.length:path.length+(travel-.8)*20;
            int i=Math.min(path.length+3,(int)cursor);
            double t=GearMotion.smoothstep(cursor-i);
            double col=coordinate(path,i,true)*(1-t)+coordinate(path,i+1,true)*t;
            double row=coordinate(path,i,false)*(1-t)+coordinate(path,i+1,false)*t;
            gx=CircuitWorkbench.X+col*CircuitWorkbench.CELL;
            gz=CircuitWorkbench.Z+row*CircuitWorkbench.CELL;
        }
        double distance=Math.hypot(gx-x,gz-z);
        double step=Math.min(1-Math.exp(-elapsed*.85),.19*elapsed/Math.max(.00001,distance));
        x+=(gx-x)*step;z+=(gz-z)*step;
        Minecraft mc=Minecraft.getMinecraft();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        white=mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/concrete_white");
        buffer=Tessellator.getInstance().getBuffer();
        buffer.setTranslation(0,0,0);buffer.begin(GL11.GL_QUADS,DefaultVertexFormats.BLOCK);
        // Keep the cell boundaries aligned to the editing coordinates at every texture resolution.
        for(int line=0;line<=16;line++){
            double offset=line*CircuitWorkbench.CELL;
            double half=line%4==0?.005:.0037;
            int ink=line%4==0?0x6e491d:0x976a27;
            double x0=CircuitWorkbench.X,z0=CircuitWorkbench.Z,size=CircuitWorkbench.WIDTH;
            trace(x0+offset-half,z0,x0+offset+half,z0+size,ink);
            trace(x0,z0+offset-half,x0+size,z0+offset+half,ink);
        }
        int steel=0x96a7b2,dark=0x293644,light=cutting?0x52eadb:active?0xf1ad47:0x446679;
        box(1.5,1.70,.779,2.85,.36,.064,dark);
        for(int sign:new int[]{-1,1}){
            box(1.5,1.70+sign*.126,.82,2.78,.042,.055,steel);
            box(1.5+sign*1.35,1.70,.838,.09,.38,.08,0x4e5966);
            box(1.5+sign*1.35,1.70,.882,.038,.19,.012,light);
        }
        box(x,1.70,.86,.48,.46,.155,0x344251);
        double span=z-.93;
        for(int i=0;i<3;i++){
            double size=.183-i*.039;
            box(x,1.70,.93+span*(i+.5)/3,size,size,span/3+.018,i==1?steel:0x647889);
            box(x,1.70,.93+span*(i+1)/3,size+.023,size+.023,.036,dark);
        }
        box(x,1.69,z,.214,.215,.18,dark);
        box(x,1.73,z,.229,.027,.193,light);
        box(x,1.55,z,.147,.102,.144,steel);
        box(x,1.477,z,.092,.054,.094,0xba8045);
        if(cutting&&progress>.015){
            double surface=1+CircuitWorkbench.CELL+.003;
            box(x,(surface+1.45)/2,z,.013,1.45-surface,.013,light);
            box(x,surface,z,.053,.006,.053,0xccfff9);
        }
        panels(now,cutting,light);
        for(int side=0;side<4;side++)for(int pin=0;pin<tile.circuitBoard.pins(side);pin++){
            int i=side+4*pin;
            double bx=CircuitWorkbench.buttonX(tile.circuitBoard,side,pin),bz=CircuitWorkbench.buttonZ(tile.circuitBoard,side,pin);
            int lamp=tile.circuitTest.powered(i)?0xffb948:tile.circuitTest.pressed(i)?0x48eed5:0x475360;
            box(bx+(i%2==0?(tile.circuitBoard.mux(side)?.083:.126):0),1.009,bz+(i%2==1?(tile.circuitBoard.mux(side)?.083:.126):0),.041,.017,.041,lamp);
        }
        Tessellator.getInstance().draw();
        mc.getTextureManager().bindTexture(SOCKET);
        buffer.begin(GL11.GL_QUADS,DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x-.21,1.49,.94).tex(0,1).endVertex();
        buffer.pos(x+.21,1.49,.94).tex(1,1).endVertex();
        buffer.pos(x+.21,1.91,.94).tex(1,0).endVertex();
        buffer.pos(x-.21,1.91,.94).tex(0,0).endVertex();
        Tessellator.getInstance().draw();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
    }

    private static double coordinate(int[] path,int i,boolean horizontal){
        if(i<path.length)return (horizontal?path[i]%16:path[i]/16)+.5;
        int edge=Math.min(i-path.length,3);
        if(horizontal)return edge==1?16.25:edge==3?-.25:8;
        return edge==0?-.25:edge==2?16.25:8;
    }

    private void trace(double x0,double z0,double x1,double z1,int rgb){
        for(int i=0;i<4;i++)
            buffer.pos(i<2?x0:x1,1.0005,i==0||i==3?z0:z1).color(rgb>>16,(rgb>>8)&255,rgb&255,255)
                .tex(white.getInterpolatedU(8),white.getInterpolatedV(8)).lightmap(240,240).endVertex();
    }

    private void panels(double now,boolean running,int lamp){
        for(int side:new int[]{-1,1}){
            double center=1.5+side;
            box(center,1.25,.777,.82,.35,.061,0x556373);
            box(center,1.25,.816,.77,.30,.025,0x162432);
            for(int i=0;i<8;i++){
                double bar=running?.055+.074*(1+Math.sin(now*.45+i*.88+side)):.046;
                box(center-.31+i*.048,1.15+bar/2,.837,.031,bar,.012,running?lamp:0x335060);
            }
            for(int row=0;row<2;row++)for(int key=0;key<3;key++){
                int color=running&&((int)(now/3)+key+row*3)%6==0?lamp:row==0?0x9aaab4:0x9d673e;
                box(center+.13+key*.084,1.20+row*.10,.849,.061,.062,.044,color);
            }
        }
        box(1.5,1.255,.788,.86,.21,.08,0x192634);
        for(int i=0;i<12;i++)box(1.17+i*.06,1.255,.837,.045,.108,.02,i<progress*12?lamp:0x354657);
    }

    private static final int[][] FACES={{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6},{0,4,6,2},{1,3,7,5}};
    private static final int[] SHADE={125,255,160,221,181,202};
    private void box(double cx,double cy,double cz,double w,double h,double d,int rgb){
        for(int f=0;f<6;f++){
            int shade=SHADE[f];
            for(int v:FACES[f]){
                buffer.pos(cx+((v&1)==0?-w:w)*.5,cy+((v&2)==0?-h:h)*.5,cz+((v&4)==0?-d:d)*.5)
                    .color((rgb>>16)*shade/255,((rgb>>8)&255)*shade/255,(rgb&255)*shade/255,255)
                    .tex(white.getInterpolatedU(8),white.getInterpolatedV(8)).lightmap(240,240).endVertex();
            }
        }
    }
}
