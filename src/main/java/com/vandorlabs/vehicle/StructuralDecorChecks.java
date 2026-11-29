package com.vandorlabs.vehicle;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import com.vandorlabs.machines.BlockRecipeData;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;

/** Runs with independently installed Forge jars in the optional-decor client focus. */
public final class StructuralDecorChecks {
    private StructuralDecorChecks() {}

    private static void require(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException("Structural decor fixture: " + detail);
    }

    public static void verify(World world) {
        Set<String> classes = new HashSet<>();
        Map<String,Integer> counts = new HashMap<>();
        if (Loader.isModLoaded("architect")) verifyBlueprintCargo(world);
        for (Block block : Block.REGISTRY) {
            String domain = block.getRegistryName().getResourceDomain();
            if (!StructuralDecorCompat.domain(domain)) continue;
            String type = block.getClass().getName();
            if (classes.contains(type)) continue;
            IBlockState state = block.getDefaultState();
            if (!StructuralDecorCompat.chipSafe(state) && !StructuralDecorCompat.vehicleOnly(state)
                    && !(block instanceof BlockDoor && domain.equals("rebornmod"))) continue;
            classes.add(type);
            verifyBlockItem(block);
            int cases = 0;
            if (type.endsWith(".BlockShape")) {
                for (int side = 0; side < 6; side++) for (int turn = 0; turn < 4; turn++) {
                    NBTTagCompound nbt = tileData(world,state);
                    if (side != 0) nbt.setByte("side",(byte)side);
                    if (turn != 0) nbt.setByte("turn",(byte)turn);
                    nbt.setInteger("Disconnected",1 << EnumFacing.NORTH.getIndex());
                    nbt.setByte("offsetX",(byte)2);
                    verifyCycle(world,state,nbt);
                    cases++;
                }
            } else if (domain.equals("carpentersblockport")) {
                boolean hatch = type.endsWith("Hatch");
                for (int i = 0; i < (hatch ? 4 : 7); i++) {
                    NBTTagCompound nbt = tileData(world,state);
                    nbt.setInteger("cbMetadata",hatch ? (i << 5) | 17 : i);
                    nbt.setString("cbChiselDesign_2","overlay");
                    NBTTagList attributes = new NBTTagList();
                    for (int slot : new int[]{2,11,17}) {
                        NBTTagCompound item = new ItemStack(Blocks.STONE).writeToNBT(new NBTTagCompound());
                        item.setByte("cbAttribute",(byte)slot);
                        item.setString("cbUniqueId","minecraft:stone");
                        attributes.appendTag(item);
                    }
                    nbt.setTag("cbAttrList",attributes);
                    verifyCycle(world,state,nbt);
                    cases++;
                }
            } else {
                Set<IBlockState> seen = new HashSet<>();
                for (int meta = 0; meta < 16; meta++) {
                    IBlockState variant;
                    try { variant = block.getStateFromMeta(meta); }
                    catch (IllegalArgumentException | IndexOutOfBoundsException invalid) { continue; }
                    if (!seen.add(variant)) continue;
                    if (type.endsWith("JSGDecorPropBlock") && block.getMetaFromState(variant) > 2) break;
                    verifyCycle(world,variant,variant.getBlock().hasTileEntity(variant) ? tileData(world,variant) : null);
                    cases++;
                }
            }
            counts.merge(domain,cases,Integer::sum);
        }
        for (String domain : new String[]{"architecturecraft","carpentersblockport","avp","chisel","jsg","rebornmod","immersiveengineering"})
            if (Loader.isModLoaded(domain)) require(counts.getOrDefault(domain,0)>0,"missing installed fixtures for "+domain);
        System.out.println("[vandorlabs] structural-decor native cases="+counts);
    }

    private static void verifyBlueprintCargo(World world) {
        Item blueprint = Item.getByNameOrId("architect:blueprint");
        require(blueprint != null,"Architect blueprint item");
        ItemStack stack = new ItemStack(blueprint);
        stack.setStackDisplayName("Retained blueprint");
        stack.getTagCompound().setIntArray("FixtureSelection", new int[]{5, 8, 13});
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(17,stack.copy());
        VehicleStructure original = VehicleStructure.display(Collections.singletonList(new VehicleStructure.Cell(
                BlockPos.ORIGIN,Blocks.CHEST.getDefaultState(),chest.writeToNBT(new NBTTagCompound()))));
        VehicleStructure loaded = VehicleStructure.readDisplay(original.write());
        VehicleWorld view = new VehicleWorld(world,loaded);
        MovingBlockSupport.validate(loaded,view);
        VehicleStructure turned = VehicleRotation.rotate(loaded,view,1);
        TileEntityChest restored = (TileEntityChest)new VehicleWorld(world,turned).getTileEntity(BlockPos.ORIGIN);
        require(ItemStack.areItemStacksEqual(stack,restored.getStackInSlot(17)), "tagged Architect blueprint in chest slot 17");
    }

    private static void verifyBlockItem(Block block) {
        Item item = Item.getItemFromBlock(block);
        if (!(item instanceof ItemBlock)) return;
        IBlockState state = block.getDefaultState();
        ItemStack stack = new ItemStack(item,1,block.getMetaFromState(state));
        if (Block.getBlockFromItem(item) != block) return;
        boolean expected = StructuralDecorCompat.chipSafe(BlockRecipeData.state(stack));
        require(BlockRecipeData.eligible(stack) == expected,"digitizer eligibility " + block.getRegistryName());
        NBTTagCompound configured = new NBTTagCompound();
        configured.setTag("BlockEntityTag",new NBTTagCompound());
        stack.setTagCompound(configured);
        require(!BlockRecipeData.eligible(stack),"digitizer accepted tile data for " + block.getRegistryName());
    }

    private static NBTTagCompound tileData(World world, IBlockState state) {
        TileEntity tile = state.getBlock().createTileEntity(world,state);
        require(tile != null, "native tile missing for " + state);
        tile.setWorld(world);
        tile.setPos(BlockPos.ORIGIN);
        return tile.writeToNBT(new NBTTagCompound());
    }

    private static void verifyCycle(World world,IBlockState state,NBTTagCompound nbt) {
        List<VehicleStructure.Cell> cells = new ArrayList<>();
        BlockPos at = BlockPos.ORIGIN;
        if (state.getBlock() instanceof BlockDoor) {
            at = state.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER ? at.up() : at;
            boolean upper = !at.equals(BlockPos.ORIGIN);
            cells.add(new VehicleStructure.Cell(upper ? at.down() : at.up(),state.withProperty(BlockDoor.HALF,
                    upper ? BlockDoor.EnumDoorHalf.LOWER : BlockDoor.EnumDoorHalf.UPPER),null));
        }
        cells.add(new VehicleStructure.Cell(at,state,nbt));
        VehicleStructure original = VehicleStructure.display(cells), current = original;
        for (int turn=0; turn<4; turn++) {
            VehicleWorld view = new VehicleWorld(world,current);
            VehicleStructure.Cell cell = current.at(at);
            require(StructuralDecorCompat.supported(cell,view.getTileEntity(at)),"adapter refused " + state);
            MovingBlockSupport.validate(current,view);
            VehicleStructure next = VehicleRotation.rotate(current,view,1);
            if (turn == 0 && nbt != null) {
                TileEntity before = view.getTileEntity(at);
                TileEntity after = new VehicleWorld(world,next).getTileEntity(at);
                NBTTagCompound turned = next.at(at).tileData();
                if (state.getBlock().getClass().getSimpleName().equals("BlockShape")) {
                    require(turned.getInteger("Disconnected") == 1 << EnumFacing.EAST.getIndex(),"shape edge");
                    verifyShapeFaces(before,after);
                } else if (nbt.hasKey("cbAttrList")) {
                    require("overlay".equals(turned.getString("cbChiselDesign_5")),"east-facing chisel design");
                    Set<Byte> slots = new HashSet<>();
                    NBTTagList list = turned.getTagList("cbAttrList",10);
                    for (int i=0;i<list.tagCount();i++) slots.add(list.getCompoundTagAt(i).getByte("cbAttribute"));
                    require(slots.contains((byte)5) && slots.contains((byte)9) && slots.contains((byte)18),"rotated cover/dye/overlay slots");
                }
            }
            current = next;
        }
        require(current.write().equals(original.write()),"four quarter turns changed " + state);
    }

    private static void verifyShapeFaces(TileEntity before,TileEntity after) {
        try {
            MethodHandle global = MethodHandles.publicLookup().findVirtual(before.getClass(),"globalFace",MethodType.methodType(EnumFacing.class,EnumFacing.class));
            for (EnumFacing local : EnumFacing.VALUES) {
                EnumFacing original = (EnumFacing)global.invoke(before,local);
                require(global.invoke(after,local) == Rotation.CLOCKWISE_90.rotate(original),"native ArchitectureCraft basis for "+local);
            }
        } catch (Throwable error) {
            throw new IllegalStateException("Cannot verify ArchitectureCraft mount orientation",error);
        }
    }
}
