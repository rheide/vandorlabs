package com.vandorlabs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

/** Metal trim sampled from the corresponding Programmable Screen bridge artwork. */
enum VehiclePanelSkin {
    COOL("cool",0xff74cada), GOLD("gold",0xffefc26c);

    final int accent;
    private final ResourceLocation full,half,dial;

    VehiclePanelSkin(String style,int accent){
        String name="vandorlabs:textures/gui/vehicle/"+style+"_";
        full=new ResourceLocation(name+"128.png");
        half=new ResourceLocation(name+"64.png");
        dial=new ResourceLocation(name+"dial.png");
        this.accent=accent;
    }

    void backdrop(int height){
        if(!RedstoneScreenRenderer.opaquePanel())return;
        RedstoneScreenRenderer.bindWhite();
        Minecraft.getMinecraft().getTextureManager().bindTexture(height<96?half:full);
        BufferBuilder buffer=Tessellator.getInstance().getBuffer();
        buffer.begin(7,BlockSurfaceFormat.get());
        textured(buffer,0,height,0,0,1);textured(buffer,128,height,0,1,1);
        textured(buffer,128,0,0,1,0);textured(buffer,0,0,0,0,0);
        Tessellator.getInstance().draw();
    }
    void dial(double x,double y,double radius){
        Minecraft.getMinecraft().getTextureManager().bindTexture(dial);
        BufferBuilder buffer=Tessellator.getInstance().getBuffer();
        buffer.begin(7,BlockSurfaceFormat.get());
        textured(buffer,x-radius,y+radius,.015,0,1);textured(buffer,x+radius,y+radius,.015,1,1);
        textured(buffer,x+radius,y-radius,.015,1,0);textured(buffer,x-radius,y-radius,.015,0,0);
        Tessellator.getInstance().draw();
    }
    void scan(BufferBuilder buffer,int height,boolean carried){
        // Block-mode panels hold their home position. The travelling lights use the paused-game clock aboard a craft.
        int index=carried?(int)((long)(VehicleShapeRenderer.ticks()/3)%18):0;
        int x=8+index*6;
        RedstoneScreenRenderer.rect(buffer,x,height-3,x+4,height-2,.006,accent);
        RedstoneScreenRenderer.rect(buffer,124-x,2,128-x,3,.006,accent);
    }
    private static void textured(BufferBuilder buffer,double x,double y,double z,int u,int v){
        buffer.pos(x,y,z).color(255,255,255,RedstoneScreenRenderer.alpha(255)).tex(u,v).lightmap(240,240).normal(0,0,1).endVertex();
    }
    int color(int source){
        if(this==COOL)return source;
        int rgb=source&0xffffff,alpha=source&0xff000000;
        // Keep caution red and the blue/brown halves of an aircraft horizon recognizable.
        switch(rgb){
            case 0x883c41:case 0xFFD19B:case 0x3c7199:case 0x845d40:return source;
            case 0x8dffbf:return alpha|0xffda80;
            case 0x18362a:return alpha|0x3b260e;
            case 0x37d8ad:case 0x54d4b0:return alpha|0xecc16d;
            case 0x072d24:return alpha|0x312008;
            case 0x333b41:return alpha|0x39332d;
            case 0x495c69:case 0x345d74:return alpha|0x6c5432;
            case 0xffffff:return source;
            default:
                int value=((rgb>>16)*54+((rgb>>8)&255)*183+(rgb&255)*19)>>8;
                return alpha|(Math.min(255,value*5/4)<<16)|(Math.min(255,value*21/20)<<8)|(value*7/10);
        }
    }
}
