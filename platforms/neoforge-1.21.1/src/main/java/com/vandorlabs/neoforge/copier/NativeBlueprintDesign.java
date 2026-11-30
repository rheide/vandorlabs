package com.vandorlabs.neoforge.copier;

import com.vandorlabs.copier.core.BlueprintCompression;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.programmer.JournalText;
import com.vandorlabs.vehicle.VehiclePreviewShape;
import java.util.zip.GZIPOutputStream;
import java.io.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;

/** Construction input only. Vehicle metadata never grants driving, spawning or operating authority. */
public final class NativeBlueprintDesign {
    public static final int MAX_CELLS=32768,MAX_AXIS=64;
    public static final class Cell {
        public final BlockPos offset;public final BlockState state;private final CompoundTag tile;
        private Cell(BlockPos offset,BlockState state,CompoundTag tile){this.offset=offset.immutable();this.state=state;this.tile=tile==null?null:tile.copy();}
        public CompoundTag tile(){return tile==null?null:tile.copy();}
    }
    public final List<Cell> cells;
    private NativeBlueprintDesign(List<Cell> cells){this.cells=List.copyOf(cells);}
    /** Authors a complete current construction payload before modifying the physical chip. */
    public static void write(ItemStack target, String name, CompoundTag design, HolderLookup.Provider registries) {
        if (!NativeChipJournal.vehicle(target) || target.getCount() != 1)
            throw new IllegalArgumentException("Insert one Vehicle Chip in the Controller's Data Chip Mount");
        if (design.sizeInBytes() > BlueprintCompression.MAX_DECODED_BYTES * 4L)
            throw new IllegalArgumentException("Vehicle design is too large for one chip");
        var decoded = read(design, registries);
        int width = 0, height = 0, depth = 0;
        for (var cell : decoded.cells) {
            width = Math.max(width, cell.offset.getX() + 1);
            height = Math.max(height, cell.offset.getY() + 1);
            depth = Math.max(depth, cell.offset.getZ() + 1);
        }
        var shape = new int[VehiclePreviewShape.WORDS];
        for (var cell : decoded.cells)
            VehiclePreviewShape.addCell(shape, cell.offset.getX(), cell.offset.getY(), cell.offset.getZ(), width, height, depth);
        byte[] payload;
        try {
            var bytes = new ByteArrayOutputStream();
            NbtIo.write(design, new DataOutputStream(bytes));
            if (bytes.size() > BlueprintCompression.MAX_DECODED_BYTES)
                throw new IllegalArgumentException("Vehicle design exceeds the chip's decoded capacity");
            var compressed = new ByteArrayOutputStream();
            try (var gzip = new GZIPOutputStream(compressed)) { bytes.writeTo(gzip); }
            if (compressed.size() > BlueprintCompression.MAX_STORED_BYTES)
                throw new IllegalArgumentException("Vehicle design exceeds the chip capacity (768 KiB compressed)");
            payload = compressed.toByteArray();
        } catch (IOException failed) {
            throw new IllegalArgumentException("Cannot encode Vehicle Chip construction data", failed);
        }
        NativeChipJournal.writeBlankVehicle(target);
        var data = target.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        data.putString("VehicleName", JournalText.bounded(name, 40));
        data.putInt("VehicleDesignCodec", 1);
        data.putByteArray("VehicleDesign", payload);
        data.putIntArray("VehicleShape", shape);
        target.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    public static NativeBlueprintDesign read(ItemStack stack,HolderLookup.Provider registries){
        try {
        if(!NativeChipJournal.vehicle(stack))throw new IllegalArgumentException("Insert a written Vehicle Chip");
        var current=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();var data=current.contains("ChipType")?current:current.getCompound(NativeCredentialItems.LEGACY_KEY).getCompound("tag");
        if(!data.contains("VehicleDesign",Tag.TAG_BYTE_ARRAY)||data.contains("VehicleDesignCodec")&&!data.contains("VehicleDesignCodec",Tag.TAG_INT))throw new IllegalArgumentException("Vehicle Chip construction data");
        byte[] decoded=BlueprintCompression.decode(data.getInt("VehicleDesignCodec"),data.getByteArray("VehicleDesign"));var bytes=new ByteArrayInputStream(decoded);var input=new DataInputStream(bytes);var design=NbtIo.read(input,NbtAccounter.create(BlueprintCompression.MAX_DECODED_BYTES*4L));if(bytes.available()!=0)throw new IllegalArgumentException("Trailing Vehicle Chip construction data");
        return read(design,registries);
        }catch(IOException failed){throw new IllegalArgumentException("Malformed Vehicle Chip construction data",failed);}
    }
    public static NativeBlueprintDesign read(CompoundTag design,HolderLookup.Provider registries){
        if(!design.contains("Schema",Tag.TAG_INT)||design.getInt("Schema")!=1||design.getBoolean("DisplayOnly"))throw new IllegalArgumentException("Unsupported construction design schema");
        if(!(design.get("Palette") instanceof ListTag palette)||palette.isEmpty()||palette.getElementType()!=Tag.TAG_COMPOUND||palette.size()>MAX_CELLS||!(design.get("Blocks") instanceof ListTag blocks)||blocks.isEmpty()||blocks.getElementType()!=Tag.TAG_COMPOUND||blocks.size()>MAX_CELLS)throw new IllegalArgumentException("Construction palette/cell bounds");
        var states=new ArrayList<BlockState>();for(Tag value:palette){var tag=(CompoundTag)value;var missing=tag.getString("Name").equals("vandorlabs:turntable_surface")?Map.of("formed","false"):Map.<String,String>of();states.add(NativeRawCell.decodePalette(registries,tag,missing));}
        var cells=new ArrayList<Cell>();var seen=new HashSet<BlockPos>();for(Tag value:blocks){var tag=(CompoundTag)value;if(!tag.getAllKeys().stream().allMatch(Set.of("Pos","State","Tile")::contains)||!tag.contains("Pos",Tag.TAG_LONG)||!tag.contains("State",Tag.TAG_INT)||tag.contains("Tile")&&!tag.contains("Tile",Tag.TAG_COMPOUND))throw new IllegalArgumentException("Construction cell fields");long packed=tag.getLong("Pos");var pos=new BlockPos(com.vandorlabs.persistence.LegacyBlockPosition.x(packed),com.vandorlabs.persistence.LegacyBlockPosition.y(packed),com.vandorlabs.persistence.LegacyBlockPosition.z(packed));int index=tag.getInt("State");if(index<0||index>=states.size()||pos.getX()<0||pos.getY()<0||pos.getZ()<0||pos.getX()>=MAX_AXIS||pos.getY()>=MAX_AXIS||pos.getZ()>=MAX_AXIS||!seen.add(pos))throw new IllegalArgumentException("Construction cell footprint");var state=states.get(index);var tile=com.vandorlabs.neoforge.transfer.NativeMatterMigration.tile(palette.getCompound(index),tag.contains("Tile")?tag.getCompound("Tile"):null,pos,registries);if(state.isAir()||state.hasBlockEntity()!=(tile!=null))throw new IllegalArgumentException("Construction tile/state mismatch");cells.add(new Cell(pos,state,tile));}
        return new NativeBlueprintDesign(cells);
    }
}
