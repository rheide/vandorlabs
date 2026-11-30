package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockGlassWall;
import com.vandorlabs.blocks.BlockProgrammableWall;
import com.vandorlabs.render.ScreenSurface;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.MinecraftForgeClient;

/**
 * Vehicle Status panels on Programmable Glass and straight, full-height Programmable Diagonal Glass. The panel
 * is drawn just in front of the pane in the pass selected by its tint, so the glass itself still renders around
 * and behind it. Each face reads correctly from its own side.
 */
final class GlassVehicleDisplayRenderer {
    private static final java.util.Map<String,ScreenSurface.Quad> QUADS=new java.util.HashMap<>();

    private GlassVehicleDisplayRenderer(){}

    private static boolean pass(int tint){
        int pass=MinecraftForgeClient.getRenderPass();
        return (pass<0||pass==(com.vandorlabs.render.GlassRenderPolicy.opaque(tint)?0:1))&&!VehicleRenderPass.shadow();
    }

    static void flat(TileEntityProgrammableGlass tile,IBlockState state,double x,double y,double z){
        if(!tile.showsVehicleDisplay()||!pass(tile.getTint())||!(state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableGlass)
                ||state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableCornerGlass)return;
        VehicleInstrument instrument=VehicleInstrument.forChoice(tile.getVehicleDisplay());
        double[][] faces=GlassVehicleDisplay.flatFaces(tile.isFramed());
        ScreenSurface.Quad quad=quad(faces[0]);
        GlStateManager.pushMatrix();
        try(TurntableRenderState saved=new TurntableRenderState()){
            GlStateManager.translate(x,y,z);
            if(state.getValue(BlockGlassWall.ROTATED)){GlStateManager.translate(.5,0,.5);GlStateManager.rotate(-90,0,1,0);GlStateManager.translate(-.5,0,-.5);}
            GlStateManager.translate(0,0,com.vandorlabs.blocks.PanelDepth.offset(state.getValue(BlockGlassWall.DEPTH))/16D);
            GlStateManager.scale(1F/16,1F/16,1F/16);
            both(tile.getWorld(),tile.getPos(),quad,quad,instrument,tile.getTint());
        }finally{GlStateManager.popMatrix();}
    }


    static void diagonal(TileEntityAnimatedScreenSelector tile,IBlockState state,double x,double y,double z){
        if(!tile.showsGlassVehicleDisplay()||!pass(tile.getGlassTint())||!com.vandorlabs.blocks.GlassVehicleDisplayHit.diagonalSupported(tile,state))return;
        VehicleInstrument instrument=VehicleInstrument.forChoice(tile.getGlassVehicleDisplay());
        boolean inverted=state.getValue(BlockProgrammableWall.INVERTED);
        double span=BlockProgrammableWall.diagonalSpan(tile.getWorld(),tile.getPos());
        double[][] faces=GlassVehicleDisplay.diagonalFaces(inverted,span,tile.isGlassFramed());
        ScreenSurface.Quad front=quad(faces[0]),back=quad(faces[1]);
        EnumFacing facing=state.getValue(BlockProgrammableWall.FACING);
        GlStateManager.pushMatrix();
        try(TurntableRenderState saved=new TurntableRenderState()){
            GlStateManager.translate(x+.5,y+.5,z+.5);GlStateManager.rotate(180F-facing.getHorizontalAngle(),0,1,0);GlStateManager.translate(-.5,-.5,-.5);
            GlStateManager.scale(1F/16,1F/16,1F/16);
            both(tile.getWorld(),tile.getPos(),front,back,instrument,tile.getGlassTint());
        }finally{GlStateManager.popMatrix();}
    }

    private static void both(net.minecraft.world.World world,net.minecraft.util.math.BlockPos pos,ScreenSurface.Quad front,ScreenSurface.Quad back,VehicleInstrument instrument,int tint){
        float block=net.minecraft.client.renderer.OpenGlHelper.lastBrightnessX,sky=net.minecraft.client.renderer.OpenGlHelper.lastBrightnessY;
        GlStateManager.disableLighting();GlStateManager.disableCull();GlStateManager.color(1,1,1,1);
        GlStateManager.enableDepth();
        float alpha=com.vandorlabs.render.GlassRenderPolicy.opacity(0,tint);
        GlStateManager.depthMask(alpha==1);
        if(alpha==1||visibleFace(front))RedstoneScreenRenderer.drawVehicle(world,pos,front,GlassVehicleDisplay.HEIGHT,instrument,alpha);
        GlStateManager.translate(8,0,8);GlStateManager.rotate(180,0,1,0);GlStateManager.translate(-8,0,-8);
        if(alpha==1||visibleFace(back))RedstoneScreenRenderer.drawVehicle(world,pos,back,GlassVehicleDisplay.HEIGHT,instrument,alpha);
        net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit,block,sky);
        GlStateManager.color(1,1,1,1);
    }

    private static final java.nio.FloatBuffer MODEL=org.lwjgl.BufferUtils.createFloatBuffer(16);
    private static final org.lwjgl.util.vector.Matrix4f INVERSE=new org.lwjgl.util.vector.Matrix4f();
    /** The viewer in pane space also accounts for banked and pitched vehicles. */
    private static boolean visibleFace(ScreenSurface.Quad q){
        MODEL.clear();org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX,MODEL);
        INVERSE.load(MODEL);if(INVERSE.invert()==null)return false;
        double dy=q.topLeft.y-q.bottomLeft.y,dz=q.topLeft.z-q.bottomLeft.z;
        return (INVERSE.m31-q.bottomLeft.y)*dz-(INVERSE.m32-q.bottomLeft.z)*dy>=0;
    }

    /** Quads are cached by value so the screen renderer's per-quad matrix cache stays bounded. */
    private static ScreenSurface.Quad quad(double[] f){
        double x0=f[0],x1=f[1],bottomY=f[2],bottomZ=f[3],topY=f[4],topZ=f[5];
        String key=x0+","+x1+","+bottomY+","+bottomZ+","+topY+","+topZ;
        synchronized(QUADS){
            ScreenSurface.Quad q=QUADS.get(key);
            if(q==null){q=ScreenSurface.quad(x0,x1,bottomY,bottomZ,topY,topZ);QUADS.put(key,q);}
            return q;
        }
    }
}
