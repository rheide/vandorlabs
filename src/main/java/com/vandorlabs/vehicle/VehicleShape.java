package com.vandorlabs.vehicle;

import net.minecraft.nbt.NBTTagCompound;

/** Fixed 12-cube occupancy grid: 216 bytes, independent of hull size and tile contents. */
public final class VehicleShape {
    public static final int SIZE=VehiclePreviewShape.SIZE,WORDS=VehiclePreviewShape.WORDS;
    public final int[] bits;
    public final float centerX,centerY,centerZ;
    private final VehiclePreviewShape shape;
    private VehicleShape(int[] bits) {
        this.bits=bits;
        shape=new VehiclePreviewShape(bits);
        centerX=shape.centerX; centerY=shape.centerY; centerZ=shape.centerZ;
    }
    public static VehicleShape read(NBTTagCompound tag){int[] bits=tag.getIntArray("VehicleShape");return bits.length==WORDS?new VehicleShape(bits):null;}
    public void write(NBTTagCompound tag){tag.setIntArray("VehicleShape",bits);}
    public boolean occupied(int x,int y,int z){return shape.occupied(x,y,z);}
    public static VehicleShape of(VehicleStructure structure){
        int[] bits=new int[WORDS];
        for(VehicleStructure.Cell cell:structure.cells)
            VehiclePreviewShape.addCell(bits,cell.pos.getX(),cell.pos.getY(),cell.pos.getZ(),
                    (int)structure.bounds.maxX,(int)structure.bounds.maxY,(int)structure.bounds.maxZ);
        return new VehicleShape(bits);
    }
}
