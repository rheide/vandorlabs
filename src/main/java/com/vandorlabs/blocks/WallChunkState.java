package com.vandorlabs.blocks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.property.IUnlistedProperty;

/**
 * Immutable chunk geometry of a plain flat Programmable Wall, prepared on the client thread
 * from the same cached surface mesh its tile renderer draws. Opaque to common code; the client
 * sweep compares {@link #source} with the current cached mesh to notice neighbour changes.
 */
public final class WallChunkState {
    public static final IUnlistedProperty<WallChunkState> PROPERTY=new IUnlistedProperty<WallChunkState>() {
        public String getName(){return "wall_chunk_mesh";}
        public boolean isValid(WallChunkState value){return value!=null;}
        public Class<WallChunkState> getType(){return WallChunkState.class;}
        public String valueToString(WallChunkState value){return "wall chunk mesh";}
    };
    private static final long HANDOFF_NANOS=300_000_000L;
    public final EnumFacing facing;
    public final int depth,meta;
    public final long revision;
    /** Opaque geometry, and translucent glazing for the translucent layer (or null). */
    public final Object mesh,translucent,source;
    private volatile long emittedNanos;
    public final long preparedNanos=System.nanoTime();
    /** Bounds re-preparation of one wall, so a changing input cannot cause a rebuild storm. */
    public boolean recent(){return System.nanoTime()-preparedNanos<1_000_000_000L;}

    public WallChunkState(IBlockState state,long revision,Object mesh,Object source){this(state,revision,mesh,null,source);}
    public WallChunkState(IBlockState state,long revision,Object mesh,Object translucent,Object source){
        facing=state.getValue(BlockProgrammableWall.FACING);depth=state.getValue(BlockProgrammableWall.DEPTH);
        meta=state.getBlock().getMetaFromState(state);
        this.revision=revision;this.mesh=mesh;this.translucent=translucent;this.source=source;
    }
    public boolean matches(IBlockState state){
        return state.getValue(BlockProgrammableWall.FACING)==facing&&state.getValue(BlockProgrammableWall.DEPTH)==depth;
    }
    public void emitted(){if(emittedNanos==0)emittedNanos=System.nanoTime();}
    public boolean settled(){long at=emittedNanos;return at!=0&&System.nanoTime()-at>HANDOFF_NANOS;}
}
