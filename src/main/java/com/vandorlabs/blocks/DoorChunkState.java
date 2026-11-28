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
    public final Object mesh;
    private volatile long emittedNanos;

    public DoorChunkState(IBlockState actual,int panelSide,Object mesh){
        open=actual.getValue(BlockVandorDoor.OPEN);
        rightHinge=actual.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.RIGHT;
        paired=actual.getValue(BlockConnectingDetailedDoor.PAIRED);
        facing=actual.getValue(BlockVandorDoor.FACING);
        this.panelSide=panelSide;this.mesh=mesh;
    }
    /** True while the actual lower-half state is the one this geometry was prepared for. */
    public boolean matches(IBlockState actual){
        return actual.getValue(BlockVandorDoor.HALF)==BlockDoor.EnumDoorHalf.LOWER
                &&actual.getValue(BlockVandorDoor.OPEN)==open
                &&(actual.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.RIGHT)==rightHinge
                &&actual.getValue(BlockConnectingDetailedDoor.PAIRED)==paired
                &&actual.getValue(BlockVandorDoor.FACING)==facing;
    }
    /** Called by the chunk builder when this geometry is placed in a section build. */
    public void emitted(){if(emittedNanos==0)emittedNanos=System.nanoTime();}
    /** The section holding this geometry has been built long enough ago to be on screen. */
    public boolean settled(){long at=emittedNanos;return at!=0&&System.nanoTime()-at>HANDOFF_NANOS;}
}
