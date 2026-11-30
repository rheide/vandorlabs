package com.vandorlabs.neoforge.transfer;

import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Immutable snapshot mechanics shared by Copy and Turntable. Contains no publication or ownership authority. */
public final class NativeTransferSnapshot {
    public record Limits(int cells,int tileBytes,int bytes,int retainedBytes,boolean paletteForLargeHulls){
        public Limits(int cells,int tileBytes,int bytes,int retainedBytes) {
            this(cells,tileBytes,bytes,retainedBytes,false);
        }
        public Limits {if(cells<1||cells>32768||tileBytes<1||tileBytes>8*1024*1024||bytes<1||bytes>16*1024*1024||retainedBytes<1||retainedBytes>64*1024*1024)throw new IllegalArgumentException("Transfer snapshot limits");}
    }
    private final List<NativeRawCell> cells;
    public final int retainedBytes,decodedBytes;
    private final Limits limits;
    public NativeTransferSnapshot(Collection<NativeRawCell> cells,Limits limits){
        this.limits=Objects.requireNonNull(limits);if(cells.isEmpty()||cells.size()>limits.cells)throw new IllegalArgumentException("Transfer snapshot cell bound");
        var seen=new HashSet<BlockPos>();var stable=new ArrayList<NativeRawCell>(cells.size());long weight=256;
        for(var cell:cells){Objects.requireNonNull(cell);if(!seen.add(cell.pos))throw new IllegalArgumentException("Duplicate transfer snapshot cell");var raw=cell.tile();if(raw!=null&&raw.sizeInBytes()>limits.tileBytes)throw new IllegalArgumentException("Transfer tile byte bound");weight=Math.addExact(weight,512L+(raw==null?0:4L*raw.sizeInBytes()));if(weight>limits.retainedBytes)throw new IllegalArgumentException("Transfer retained byte bound");stable.add(cell);}
        this.cells=List.copyOf(stable);retainedBytes=Math.toIntExact(weight);decodedBytes=write().sizeInBytes();
    }
    public List<NativeRawCell> cells(){return cells;}
    public CompoundTag write(){
        if (limits.paletteForLargeHulls && cells.size() > 2048) return writePalette();
        var result=new CompoundTag();result.putInt("Schema",1);var list=new ListTag();for(var cell:cells){var entry=new CompoundTag();entry.putLong("Pos",cell.pos.asLong());entry.put("State",NbtUtils.writeBlockState(cell.state));if(cell.hasTile())entry.put("Tile",cell.tile());list.add(entry);}result.put("Cells",list);if(result.sizeInBytes()>limits.bytes)throw new IllegalArgumentException("Transfer snapshot byte bound");return result;
    }
    public static NativeTransferSnapshot read(HolderLookup.Provider registries,CompoundTag input,Limits limits,Function<CompoundTag,Map<String,String>> missingProperties){
        if (limits.paletteForLargeHulls && input.getInt("Schema") == 2)
            return readPalette(registries,input,limits,missingProperties);
        if(input.sizeInBytes()>limits.bytes||!input.getAllKeys().equals(Set.of("Schema","Cells"))||!input.contains("Schema",Tag.TAG_INT)||input.getInt("Schema")!=1||!(input.get("Cells") instanceof ListTag list)||list.isEmpty()||list.size()>limits.cells||list.getElementType()!=Tag.TAG_COMPOUND)throw new IllegalArgumentException("Transfer snapshot envelope");
        var cells=new ArrayList<NativeRawCell>(list.size());for(Tag value:list){var entry=(CompoundTag)value;boolean tile=entry.contains("Tile");if(!entry.getAllKeys().equals(tile?Set.of("Pos","State","Tile"):Set.of("Pos","State"))||!entry.contains("Pos",Tag.TAG_LONG)||!entry.contains("State",Tag.TAG_COMPOUND)||tile&&!entry.contains("Tile",Tag.TAG_COMPOUND))throw new IllegalArgumentException("Transfer snapshot cell schema");var stateTag=entry.getCompound("State");var state=NativeRawCell.decodePalette(registries,stateTag,missingProperties.apply(stateTag.copy()));var position=BlockPos.of(entry.getLong("Pos"));var raw=NativeMatterMigration.tile(stateTag,tile?entry.getCompound("Tile"):null,position,registries);cells.add(new NativeRawCell(position,state,raw,limits.tileBytes));}return new NativeTransferSnapshot(cells,limits);
    }
    /** Large hulls repeat the same few states. Keep the journal and its before/after images bounded. */
    private CompoundTag writePalette() {
        var ids = new LinkedHashMap<net.minecraft.world.level.block.state.BlockState, Integer>();
        var palette = new ListTag();
        var tiles = new ListTag();
        long[] positions = new long[cells.size()];
        int[] states = new int[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            positions[i] = cell.pos.asLong();
            states[i] = ids.computeIfAbsent(cell.state, state -> {
                palette.add(NbtUtils.writeBlockState(state));
                return palette.size() - 1;
            });
            if (cell.hasTile()) {
                var entry = new CompoundTag();
                entry.putInt("Index", i);
                entry.put("Tile", cell.tile());
                tiles.add(entry);
            }
        }
        var result = new CompoundTag();
        result.putInt("Schema", 2);
        result.put("Palette", palette);
        result.putLongArray("Positions", positions);
        result.putIntArray("States", states);
        result.put("Tiles", tiles);
        if (result.sizeInBytes() > limits.bytes) throw new IllegalArgumentException("Transfer snapshot byte bound");
        return result;
    }

    private static NativeTransferSnapshot readPalette(HolderLookup.Provider registries, CompoundTag input, Limits limits,
            Function<CompoundTag,Map<String,String>> missingProperties) {
        if (input.sizeInBytes() > limits.bytes || !input.getAllKeys().equals(Set.of("Schema","Palette","Positions","States","Tiles"))
                || !input.contains("Schema", Tag.TAG_INT) || !input.contains("Positions", Tag.TAG_LONG_ARRAY)
                || !input.contains("States", Tag.TAG_INT_ARRAY) || !(input.get("Palette") instanceof ListTag palette)
                || !(input.get("Tiles") instanceof ListTag tiles))
            throw new IllegalArgumentException("Transfer palette envelope");
        long[] positions = input.getLongArray("Positions");
        int[] ids = input.getIntArray("States");
        if (positions.length == 0 || positions.length > limits.cells || ids.length != positions.length
                || palette.isEmpty() || palette.size() > positions.length || palette.getElementType() != Tag.TAG_COMPOUND
                || tiles.size() > positions.length || !tiles.isEmpty() && tiles.getElementType() != Tag.TAG_COMPOUND)
            throw new IllegalArgumentException("Transfer palette bounds");
        var states = new ArrayList<net.minecraft.world.level.block.state.BlockState>(palette.size());
        for (var value : palette) {
            var entry = (CompoundTag)value;
            states.add(NativeRawCell.decodePalette(registries,entry,missingProperties.apply(entry.copy())));
        }
        var raw = new CompoundTag[positions.length];
        for (var value : tiles) {
            var entry = (CompoundTag)value;
            int i = entry.getInt("Index");
            if (!entry.getAllKeys().equals(Set.of("Index","Tile")) || !entry.contains("Index",Tag.TAG_INT)
                    || !entry.contains("Tile",Tag.TAG_COMPOUND) || i < 0 || i >= raw.length || raw[i] != null)
                throw new IllegalArgumentException("Transfer tile index");
            raw[i] = entry.getCompound("Tile");
        }
        var cells = new ArrayList<NativeRawCell>(positions.length);
        for (int i = 0; i < positions.length; i++) {
            int id = ids[i];
            if (id < 0 || id >= states.size()) throw new IllegalArgumentException("Transfer palette index");
            var pos = BlockPos.of(positions[i]);
            var tile = NativeMatterMigration.tile(palette.getCompound(id),raw[i],pos,registries);
            cells.add(new NativeRawCell(pos,states.get(id),tile,limits.tileBytes));
        }
        return new NativeTransferSnapshot(cells,limits);
    }

    public List<BlockEntity> stage(ServerLevel world,Predicate<BlockEntity> supported,BiPredicate<CompoundTag,CompoundTag> equivalent){
        thread(world);var tiles=new ArrayList<BlockEntity>(cells.size());for(var cell:cells){loaded(world,cell.pos);tiles.add(cell.stage(world,supported,equivalent));}return Collections.unmodifiableList(tiles);
    }
    public boolean matches(ServerLevel world,BiPredicate<CompoundTag,CompoundTag> equivalent){
        thread(world);for(var cell:cells){loaded(world,cell.pos);if(world.getBlockState(cell.pos)!=cell.state)return false;var tile=world.getBlockEntity(cell.pos);if((tile!=null)!=cell.hasTile())return false;if(tile!=null&&!equivalent.test(cell.tile(),tile.saveWithFullMetadata(world.registryAccess())))return false;}return true;
    }
    private static void loaded(ServerLevel world,BlockPos pos){if(world.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null)throw new IllegalArgumentException("Load the complete transfer volume first");}
    private static void thread(ServerLevel world){if(!world.getServer().isSameThread())throw new IllegalStateException("Transfer snapshot requires its server thread");}
}
