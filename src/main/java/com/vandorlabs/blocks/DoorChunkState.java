package com.vandorlabs.blocks;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.property.IUnlistedProperty;

/**
 * Immutable rest-pose geometry of a Configurable Space Door, prepared on the client thread
 * and emitted into its chunk section while the door stays at rest. The mesh is opaque to
 * common code; only the client model reads it. The chunk builder emits it only while the
 * actual block state still matches the state it was prepared for.
 */
public final class DoorChunkState {
    public static final IUnlistedProperty<DoorChunkState> PROPERTY=new IUnlistedProperty<DoorChunkState>() {
        public String getName(){return "door_chunk_mesh";}
        public boolean isValid(DoorChunkState value){return value!=null;}
        public Class<DoorChunkState> getType(){return DoorChunkState.class;}
        public String valueToString(DoorChunkState value){return "door chunk mesh";}
    };
    /** The tile renderer keeps drawing until the rebuilt section has had time to upload. */
    private static final long HANDOFF_NANOS=300_000_000L;

    public final boolean open,rightHinge,paired;
    public final EnumFacing facing;
    public final int panelSide;
    /** Opaque frame and leaf, and translucent glass for the translucent layer (or null). */
    public final Object mesh,translucent;
    private volatile long emittedNanos;
    /** The door's own light for this section build, like the tile renderer; see {@link #lit}. */
    public final int light;
    private final DoorChunkState prepared;

    public DoorChunkState(IBlockState actual,int panelSide,Object mesh,Object translucent){
        open=actual.getValue(BlockVandorDoor.OPEN);
        rightHinge=actual.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.RIGHT;
        paired=actual.getValue(BlockConnectingDetailedDoor.PAIRED);
        facing=actual.getValue(BlockVandorDoor.FACING);
        this.panelSide=panelSide;this.mesh=mesh;this.translucent=translucent;light=-1;prepared=this;
    }
    private DoorChunkState(DoorChunkState prepared,int light){
        open=prepared.open;rightHinge=prepared.rightHinge;paired=prepared.paired;facing=prepared.facing;panelSide=prepared.panelSide;
        mesh=prepared.mesh;translucent=prepared.translucent;this.light=light;this.prepared=prepared;
    }
    /** A per-build copy lit from the door's own position rather than its neighbours. */
    public DoorChunkState lit(int light){return new DoorChunkState(prepared,light);}
    /** True while the actual lower-half state is the one this geometry was prepared for. */
    public boolean matches(IBlockState actual){
        return actual.getValue(BlockVandorDoor.HALF)==BlockDoor.EnumDoorHalf.LOWER
                &&actual.getValue(BlockVandorDoor.OPEN)==open
                &&(actual.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.RIGHT)==rightHinge
                &&actual.getValue(BlockConnectingDetailedDoor.PAIRED)==paired
                &&actual.getValue(BlockVandorDoor.FACING)==facing;
    }
    /** Called by the chunk builder when this geometry is placed in a section build. */
    public void emitted(){if(prepared!=this){prepared.emitted();return;}if(emittedNanos==0)emittedNanos=System.nanoTime();}
    /** The section holding this geometry has been built long enough ago to be on screen. */
    public boolean settled(){long at=emittedNanos;return at!=0&&System.nanoTime()-at>HANDOFF_NANOS;}
}
