package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockProgrammableWall;
import com.vandorlabs.blocks.PanelJoins;
import com.vandorlabs.blocks.ScreenChipSupport;
import com.vandorlabs.blocks.WallChunkState;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Plain flat Programmable Walls are chunk geometry once prepared. The tile renderer places
 * the same cached surface mesh it would draw, stores it on the tile and requests a section
 * rebuild; after that section has been built the tile leaves the opaque pass. T bars, chip
 * readers and wet walls keep their tile renderer. A periodic sweep returns walls whose mesh,
 * settings or eligibility changed, for example after a neighbour joined.
 */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class WallChunkBake {
    private static volatile boolean enabled=!Boolean.getBoolean("vandorlabs.wallChunkBakeOff");
    public static void clear(){
        PREPARED.forEach(tile->tile.dropWallChunk());
        PREPARED.clear();
    }
    private static final int SWEEP_TICKS=10;
    private static final Set<TileEntityAnimatedScreenSelector> PREPARED=Collections.newSetFromMap(new WeakHashMap<>());
    private static int ticks;
    static long prepared,returned,uncontained;
    static String diagnostics(){return "wall-chunk prepared="+prepared+" uncontained="+uncontained+" returned="+returned+" tracked="+PREPARED.size();}
    static void setEnabled(boolean value){
        enabled=value;
        if(!value){for(TileEntityAnimatedScreenSelector tile:new ArrayList<>(PREPARED))tile.dropWallChunk();PREPARED.clear();}
    }

    static boolean eligible(TileEntityAnimatedScreenSelector tile,IBlockState state){
        if(!enabled||tile.getWorld()!=Minecraft.getMinecraft().world||tile.fluids.any()||ScreenChipSupport.selected(tile))return false;
        if(state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass)return glazing(tile,state);
        if(state.getBlock().getClass()!=BlockProgrammableWall.class)return false;
        BlockProgrammableWall.Shape shape=((BlockProgrammableWall)state.getBlock()).getShape();
        if(shape==BlockProgrammableWall.Shape.PLAIN)return PanelJoins.flatBar(state,tile.getWorld(),tile.getPos())==null;
        // Default-layout diagonal walls are already terrain; others qualify when the section policy
        // keeps every overhang inside the wall's own section.
        return shape==BlockProgrammableWall.Shape.DIAGONAL&&tile.getMainTextureLayout()!=0
                &&com.vandorlabs.blocks.DiagonalWallState.baked(state.getBlock(),tile.getPos(),state.getBlock().getMetaFromState(state),
                        tile.isDiagonalHalfHeight(),tile.isDiagonalFullWidth());
    }
    /**
     * Atlas-backed diagonal glass whose geometry stays in its section: rails in the solid layer,
     * the pane in the translucent layer (or solid when its material is opaque), as with
     * Programmable Glass terrain. Animated display glazing, lit inserts and Vehicle Status panels
     * keep the tile renderer.
     */
    private static boolean glazing(TileEntityAnimatedScreenSelector tile,IBlockState state){
        // A Vehicle Status panel is drawn by the tile renderer, so that glass keeps it.
        if(((BlockProgrammableWall)state.getBlock()).getShape()!=BlockProgrammableWall.Shape.DIAGONAL||!GlazingDisplay.atlasStatic(tile)
                ||GlassInsertLighting.block(tile,0)!=0||tile.showsGlassVehicleDisplay())return false;
        return com.vandorlabs.render.DiagonalChunkPolicy.contained(tile.getPos().getX(),tile.getPos().getY(),tile.getPos().getZ(),
                state.getValue(BlockProgrammableWall.FACING).getIndex(),state.getValue(BlockProgrammableWall.INVERTED),
                tile.isDiagonalHalfHeight(),tile.isDiagonalFullWidth());
    }
    private static TextureAtlasSprite glass(TileEntityAnimatedScreenSelector tile){
        return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(com.vandorlabs.tiles.GlassMaterials.texture(tile.getGlassMaterial(),tile.getGlassShade(),1,tile.getGlassTint()));
    }
    private static StaticSurfaceMesh source(TileEntityAnimatedScreenSelector tile,IBlockState state){
        if(state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass){
            TextureAtlasSprite glass=glass(tile);
            StaticSurfaceMesh pane=DiagonalWallMeshCache.get(tile,state,glass,glass);
            if(tile.getGlassMaterial()>=0)pane=GlassSurfaceMapping.map(pane,glass,GlassSurfaceGroups.layout(tile),false,0,0,tile.getGlassTextureLayout());
            return pane;
        }
        TextureAtlasSprite wall=TEAnimatedScreenSelector.wallSprite(tile);
        TextureAtlasSprite metal=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(tile.frameAppearance.interior("vandorlabs:blocks/programmable_glass/metal_side"));
        StaticSurfaceMesh mesh=DiagonalWallMeshCache.get(tile,state,wall,metal,null);
        if(tile.getMainTextureLayout()!=0)mesh=GlassSurfaceMapping.map(mesh,wall,GlassSurfaceGroups.mainLayout(tile),false,0,0,tile.getMainTextureLayout());
        return mesh;
    }

    /** @return true when the section already shows this wall, so the tile may skip drawing. */
    static boolean covered(TileEntityAnimatedScreenSelector tile,IBlockState state){
        if(!eligible(tile,state)){tile.dropWallChunk();return false;}
        WallChunkState current=tile.wallChunk;
        StaticSurfaceMesh mesh=source(tile,state);
        if(current==null||!current.matches(state)||current.revision!=tile.getSettingsRevision()||(current.source!=mesh&&!mesh.sameGeometry((StaticSurfaceMesh)current.source))){
            if(current!=null&&current.recent())return false;
            List<BakedQuad> quads,translucent=null;
            if(state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass){
                int rotation=((int)(180-state.getValue(BlockProgrammableWall.FACING).getHorizontalAngle())/90)&3;
                StaticSurfaceMesh frame=tile.isGlassFramed()?DiagonalWallMeshCache.frame(tile,state,glass(tile)):null;
                boolean opaque=com.vandorlabs.tiles.GlassMaterials.opaque(tile.getGlassMaterial(),tile.getGlassTint());
                int[] pane=mesh.placedRecords(0,0,0,rotation,opaque?1F:com.vandorlabs.tiles.GlassMaterials.opacity(tile.getGlassMaterial(),tile.getGlassTint()));
                int[] rails=frame==null?new int[0]:frame.placedRecords(0,0,0,rotation);
                int[] solid=opaque?concat(rails,pane):rails;
                if(!ChunkQuads.contained(solid,tile.getPos())||!ChunkQuads.contained(pane,tile.getPos()))quads=null;
                else{
                    quads=solid.length==0?java.util.Collections.<BakedQuad>emptyList():ChunkQuads.fromRecords(solid,true);
                    if(!opaque)translucent=ChunkQuads.fromRecords(pane,true);
                    if(!opaque&&translucent==null)quads=null;
                }
            }else{int[] records=place(tile,state,mesh);quads=ChunkQuads.contained(records,tile.getPos())?ChunkQuads.fromRecords(records,true):null;}
            // Geometry leaving the wall's section keeps the tile renderer; the empty snapshot records that.
            tile.wallChunk=new WallChunkState(state,tile.getSettingsRevision(),quads,quads==null?null:translucent,mesh);
            if(quads!=null){PREPARED.add(tile);prepared++;}else uncontained++;
            if(quads!=null)SceneChunkUploads.published(tile.getPos(),tile.wallChunk::uploaded);
            else if(current!=null)tile.getWorld().markBlockRangeForRenderUpdate(tile.getPos(),tile.getPos());
            return false;
        }
        return current.mesh!=null&&current.settled();
    }
    /** The same placement as the diagonal-wall tile batch: rotation about the block centre, then panel depth. */
    private static int[] place(TileEntityAnimatedScreenSelector tile,IBlockState state,StaticSurfaceMesh mesh){
        int rotation=((int)(180-state.getValue(BlockProgrammableWall.FACING).getHorizontalAngle())/90)&3;
        double x=0,z=0;
        if(!((BlockProgrammableWall)state.getBlock()).isDiagonalShape()
                &&((BlockProgrammableWall)state.getBlock()).flatCorner(state,tile.getWorld(),tile.getPos())==null){
            double offset=com.vandorlabs.blocks.PanelDepth.offset(state.getValue(BlockProgrammableWall.DEPTH))/16D;
            switch(rotation){case 0:z+=offset;break;case 1:x+=offset;break;case 2:z-=offset;break;default:x-=offset;break;}
        }
        return mesh.placedRecords(x,0,z,rotation);
    }

    private static int[] concat(int[] a,int[] b){int[] out=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,out,a.length,b.length);return out;}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||++ticks%SWEEP_TICKS!=0||PREPARED.isEmpty())return;
        net.minecraft.world.World world=Minecraft.getMinecraft().world;
        Iterator<TileEntityAnimatedScreenSelector> it=PREPARED.iterator();
        while(it.hasNext()){
            TileEntityAnimatedScreenSelector tile=it.next();WallChunkState current=tile.wallChunk;
            if(current==null||tile.isInvalid()||tile.getWorld()!=world){it.remove();continue;}
            if(!world.isBlockLoaded(tile.getPos()))continue;
            IBlockState state=world.getBlockState(tile.getPos());
            if(!eligible(tile,state)||!current.matches(state)||current.revision!=tile.getSettingsRevision()||!source(tile,state).sameGeometry((StaticSurfaceMesh)current.source)){returned++;tile.dropWallChunk();it.remove();}
        }
    }
    private WallChunkBake(){}
}
