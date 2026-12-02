package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockAnimatedScreenSelector;
import com.vandorlabs.blocks.BlockProgrammableSlab;
import com.vandorlabs.render.ScreenHousingMesh;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableLight;
import com.vandorlabs.tiles.ProgrammableLightTextures;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;

/** Emits atlas geometry into Forge's shared buffer without changing GL state. */
final class ProgrammableSolidRenderer {
    private static final EnumFacing[] MESH_FACES={EnumFacing.UP,EnumFacing.DOWN,
            EnumFacing.WEST,EnumFacing.EAST,EnumFacing.NORTH,EnumFacing.SOUTH};
    private ProgrammableSolidRenderer() { }
    /** Retained vehicle batches are drawn from every angle: emit all visible faces, not only those facing the camera. */
    static boolean retained;

    static void emit(TileEntityAnimatedScreenSelector tile, double x, double y, double z,
            BufferBuilder buffer) {
        if (tile.getWorld() == null || !tile.hasFastRenderer()) return;
        buffer.setTranslation(0, 0, 0);
        IBlockState state = tile.getWorld().getBlockState(tile.getPos());
        EnumFacing facing = state.getValue(BlockAnimatedScreenSelector.FACING);
        boolean light = tile instanceof TileEntityProgrammableLight;
        // Non-light solids historically use the horizontal transform even for vertical metadata.
        int rotation = light && !facing.getAxis().isHorizontal()
                ? (facing == EnumFacing.UP ? 4 : 5)
                : ((int)(180-facing.getHorizontalAngle())/90)&3;
        int brightness = TEAnimatedScreenSelector.neighborLight(tile);
        TextureAtlasSprite housing = TEAnimatedScreenSelector.wallSprite(tile);
        ScreenHousingMesh mesh = state.getBlock() instanceof BlockProgrammableSlab
                ? ScreenHousingMesh.slab(state.getValue(BlockProgrammableSlab.HALF)
                        == BlockSlab.EnumBlockHalf.TOP, true)
                : ScreenHousingMesh.cube();
        mesh=mesh.textureLayout(tile.getMainTextureLayout(),UnifiedTextureSprites.aspect(housing));
        int visible=light ? TEAnimatedScreenSelector.lightVisibleFaces(tile,facing)
                & (retained ? 63 : cameraFaces(facing,x,y,z)) : 63;
        for (int i=0;i<mesh.quads.length;i++) {
            // The artwork IS the front face. Never submit housing underneath.
            if(light && (MESH_FACES[i]==EnumFacing.NORTH
                    || (visible & (1 << MESH_FACES[i].getIndex()))==0))continue;
            ScreenHousingMesh.Face face=mesh.quads[i];
            for(int j=0;j<4;j++) {
                ScreenHousingMesh.Vertex vertex=face.vertices[(4-j)&3];
                vertex(buffer,housing,rotation,brightness,x,y,z,
                        vertex.x,vertex.y,vertex.z,vertex.u,vertex.v,face.nx,face.ny,face.nz);
            }
        }
        if (light && (visible & (1 << EnumFacing.NORTH.getIndex()))!=0) {
            TileEntityProgrammableLight lamp = (TileEntityProgrammableLight) tile;
            TextureAtlasSprite face = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(
                    lamp.activeFaceTexture());
            TEAnimatedScreenSelector.LightGroup group = TEAnimatedScreenSelector.lightGroup(lamp,state);
            double left=group.left(tile.getPos()), right=group.right(tile.getPos());
            double top=group.top(tile.getPos()), bottom=group.bottom(tile.getPos());
            vertex(buffer,face,rotation,brightness,x,y,z,16,16,0,right,top,0,0,-1);
            vertex(buffer,face,rotation,brightness,x,y,z,16,0,0,right,bottom,0,0,-1);
            vertex(buffer,face,rotation,brightness,x,y,z,0,0,0,left,bottom,0,0,-1);
            vertex(buffer,face,rotation,brightness,x,y,z,0,16,0,left,top,0,0,-1);
        }
    }

    /** Forge disables GL culling for the shared batch, so omit back faces here.
     * x/y/z and ActiveRenderInfo's camera are in the same view-relative space,
     * including eye height and third-person camera displacement. */
    private static int cameraFaces(EnumFacing facing,double x,double y,double z) {
        net.minecraft.util.math.Vec3d camera=net.minecraft.client.renderer.ActiveRenderInfo.getCameraPosition();
        int visible=0;
        for(EnumFacing local:MESH_FACES) {
            EnumFacing side=TEAnimatedScreenSelector.lightWorldSide(facing,local);
            double distance=(camera.x-x-.5)*side.getFrontOffsetX()
                    +(camera.y-y-.5)*side.getFrontOffsetY()+(camera.z-z-.5)*side.getFrontOffsetZ();
            if(distance>.5)visible |= 1 << local.getIndex();
        }
        return visible;
    }

    private static void vertex(BufferBuilder buffer, TextureAtlasSprite sprite, int rotation,
            int light, double x, double y, double z, double px, double py, double pz,
            double u, double v,float nx,float ny,float nz) {
        double a=px/16, b=py/16, c=pz/16;
        double rx=a, ry=b, rz=c;
        switch (rotation) {
            case 1: rx=c; rz=1-a; break;
            case 2: rx=1-a; rz=1-c; break;
            case 3: rx=1-c; rz=a; break;
            case 4: ry=1-c; rz=b; break;
            case 5: ry=c; rz=1-b; break;
            default: break;
        }
        float fx=nx,fy=ny,fz=nz;
        switch(rotation) {
            case 1:fx=nz;fz=-nx;break;
            case 2:fx=-nx;fz=-nz;break;
            case 3:fx=-nz;fz=nx;break;
            case 4:fy=-nz;fz=ny;break;
            case 5:fy=nz;fz=-ny;break;
            default:break;
        }
        buffer.pos(x+rx,y+ry,z+rz).color(255,255,255,255)
                .tex(sprite.getInterpolatedU(u),sprite.getInterpolatedV(v))
                .lightmap(light >>> 16,light & 65535);
        // Forge's normal buffer is 28 bytes; OptiFine adds a normal element.
        if(buffer.getVertexFormat().hasNormal())buffer.normal(fx,fy,fz);
        buffer.endVertex();
    }
}
