package com.vandorlabs.client;

import com.vandorlabs.blocks.*;
import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.tiles.*;
import com.vandorlabs.vehicle.*;
import java.util.Collections;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fml.common.*;
import net.minecraftforge.fml.common.registry.*;

/** Raw old tile tags enter the actual snapshot reader without first being rewritten by a tile. */
public final class VehicleLegacyTileChecks {
    private static final BlockPos POS = new BlockPos(8, 10, 8);
    private static int checks;

    private static void require(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        java.lang.reflect.Field environment = net.minecraftforge.fml.relauncher.CoreModManager.class.getDeclaredField("deobfuscatedEnvironment");
        environment.setAccessible(true); environment.setBoolean(null, true);
        net.minecraft.init.Bootstrap.register();
        com.vandorlabs.VandorLabs.proxy = new com.vandorlabs.CommonProxy();
        ModMetadata metadata = new ModMetadata(); metadata.modId = "vandorlabs"; metadata.name = "Vandor Labs";
        Loader loader = Loader.instance();
        java.lang.reflect.Field controller = Loader.class.getDeclaredField("modController");
        controller.setAccessible(true);
        if (controller.get(loader) == null) controller.set(loader, new LoadController(loader));
        loader.setActiveModContainer(new DummyModContainer(metadata));
        GameRegistry.registerTileEntity(TileEntitySpaceDoor.class, new ResourceLocation("vandorlabs:programmable_door"));
        GameRegistry.registerTileEntity(TileEntityLargeProgrammableDoor.class, new ResourceLocation("vandorlabs:large_programmable_door"));
        GameRegistry.registerTileEntity(TileEntityCockpit.class, new ResourceLocation("vandorlabs:cockpit"));
        GameRegistry.registerTileEntity(TileEntityConstructor.class, new ResourceLocation("vandorlabs:constructor"));
        GameRegistry.registerTileEntity(TileEntityTokenSlot.class, new ResourceLocation("vandorlabs:token_slot"));
        GameRegistry.registerTileEntity(TileEntityAnimatedScreenSelector.class, new ResourceLocation("vandorlabs:programmable_viewscreen"));
        GameRegistry.registerTileEntity(com.vandorlabs.gear.GearTileEntity.class, new ResourceLocation("vandorlabs:modular_gear"));
        Fluid fuel = FluidRegistry.getFluid("ethanol");
        if (fuel == null) {
            ResourceLocation texture = new ResourceLocation("minecraft:blocks/water_still");
            FluidRegistry.registerFluid(new Fluid("ethanol", texture, texture));
            fuel = FluidRegistry.getFluid("ethanol");
        }
        Block[] blocks = {catalogBlock("programmable_door"), catalogBlock("large_programmable_door"),
                new BlockCockpit("cockpit"), new BlockCockpitPeripheral("yoke_screen"),
                new BlockConstructorCore(MaxwellEngine.DESIGN, 3, 3), new BlockProgrammableBlock()};
        net.minecraftforge.registries.ForgeRegistry<Block> registry =
                (net.minecraftforge.registries.ForgeRegistry<Block>) ForgeRegistries.BLOCKS;
        boolean locked = registry.isLocked(); registry.unfreeze();
        for (Block block : blocks) registry.register(block);
        registry.register(com.vandorlabs.gear.GearRegistry.GEAR_EXTENDER);
        if (locked) registry.freeze();
        for (Block block : blocks) for (boolean capabilities : new boolean[]{false, true}) {
            int[] burns = block instanceof BlockConstructorCore ? new int[]{0, 1, 1500, 2999} : new int[]{0};
            for (int burn : burns) verify(block, capabilities, burn, fuel);
        }
        System.out.println("Vehicle legacy tiles PASS " + checks
                + " checks: raw 3.0 door/cockpit/Maxwell and 2.12 redstone-row snapshots, native matches, fuel fractions,"
                + " two nested arm payloads, opaque envelopes, source immutability and strict unknown/changed-field refusal");
    }

    private static Block catalogBlock(String name) {
        for (Block block : ModBlocks.BLOCKS) if (block.getRegistryName().getResourcePath().equals(name)) return block;
        throw new AssertionError("Missing authored block fixture: " + name);
    }

    private static void verify(Block block, boolean capabilities, int burn, Fluid fuel) {
        IBlockState state = block.getDefaultState();
        NonRenderingChecks.MemoryWorld parent = new NonRenderingChecks.MemoryWorld(false);
        parent.setBlockState(POS, state, 2);
        TileEntity originalTile = parent.getTileEntity(POS);
        if (originalTile instanceof TileEntityAnimatedScreenSelector) {
            for (int slot = 0; slot < 2; slot++) {
                NBTTagCompound controls = new NBTTagCompound(), row = new NBTTagCompound();
                controls.setBoolean("Enabled", true); controls.setString("Title", "Legacy controls");
                row.setString("Label", "Saved output");
                row.setBoolean("Status", false);
                com.vandorlabs.redstone.ChannelData.write(row, com.vandorlabs.redstone.ChannelList.of(17 + slot));
                row.setInteger("Min", 5); row.setInteger("Max", 15);
                NBTTagList rows = new NBTTagList(); rows.appendTag(row); controls.setTag("Rows", rows);
                ((TileEntityAnimatedScreenSelector)originalTile).redstoneScreen(slot).readFromNBT(controls);
            }
        }
        NBTTagCompound old = originalTile.writeToNBT(new NBTTagCompound());
        NBTTagCompound current = old.copy();
        TileEntity currentReload = TileEntity.create(null, current.copy());
        require(currentReload != null && currentReload.writeToNBT(new NBTTagCompound()).equals(current),
                "Explicit current-version defaults changed during reload");
        // These are the only writer changes in the tag-to-master diff for the tested fields.
        // Keep unchanged inherited fields, then reconstruct the exact released representation.
        if (originalTile instanceof TileEntitySpaceDoor) old.removeTag("IrisBlades");
        if (originalTile instanceof TileEntityCockpit) {
            NBTTagList displays = old.getTagList("CockpitDisplays", 10);
            require(displays.tagCount() > 0, "Cockpit fixture must contain authored displays");
            for (int i = 0; i < displays.tagCount(); i++) displays.getCompoundTagAt(i).removeTag("BottomRows");
        }
        if (originalTile instanceof TileEntityConstructor) {
            old.setTag("MaxwellFuel", new FluidStack(fuel, 1000).writeToNBT(new NBTTagCompound()));
            old.removeTag("MaxwellBurnMicro");
            if (burn != 0) old.setInteger("MaxwellBurnUnits", burn);
        }
        if (originalTile instanceof TileEntityAnimatedScreenSelector) for (int slot = 0; slot < 2; slot++) {
            NBTTagList rows = old.getCompoundTag(TileEntityAnimatedScreenSelector.redstoneTag(slot)).getTagList("Rows", 10);
            require(rows.tagCount() == 1, "Stable-release screen fixture must retain its row");
            rows.getCompoundTagAt(0).removeTag("Status");
        }
        NBTTagCompound opaque = new NBTTagCompound();
        opaque.setInteger("IrisBlades", 73); opaque.setInteger("MaxwellBurnUnits", 1942);
        opaque.setByteArray("UnrecognizedPayload", new byte[]{1, -1, 7, 0});
        if (capabilities) old.setTag("ForgeCaps", opaque.copy());
        NBTTagCompound extra = new NBTTagCompound(); extra.setTag("UnrelatedProvider", opaque.copy());
        old.setTag("ForgeData", extra);
        NBTTagCompound original = old.copy();
        NBTTagCompound rawSnapshot = VehicleStructure.display(Collections.singletonList(
                new VehicleStructure.Cell(POS, state, null))).write();
        rawSnapshot.getTagList("Blocks", 10).getCompoundTagAt(0).setTag("Tile", old.copy());
        NBTTagCompound rawBefore = rawSnapshot.copy();
        VehicleStructure loaded = VehicleStructure.readDisplay(rawSnapshot);
        VehicleStructure.Cell cell = loaded.at(POS);
        VehicleWorld view = new VehicleWorld(parent, loaded);
        TileEntity live = view.getTileEntity(POS);
        require(live != null && live.getClass() == originalTile.getClass(), "Legacy snapshot lost tile factory");
        MovingBlockSupport.requireExactTileData(cell, live);
        require(old.equals(original) && rawSnapshot.equals(rawBefore), "Migration edited original save/journal NBT");
        require(cell.tileData().getCompoundTag("ForgeData").equals(extra), "Migration changed unrelated ForgeData");
        if (capabilities) require(cell.tileData().getCompoundTag("ForgeCaps").equals(opaque), "Migration changed opaque capabilities");
        require(loaded.sameSnapshot(VehicleStructure.readDisplay(loaded.write())), "Migrated snapshot is not idempotent");
        if (live instanceof TileEntityConstructor) {
            require(((TileEntityConstructor)live).maxwellFuel() == 1000, "Upgrade lost over-capacity legacy fuel");
            require(cell.tileInteger("MaxwellBurnUnits") == burn && !cell.hasTileKey("MaxwellBurnMicro"),
                    "Unchanged legacy burn encoding no longer matches its journal");
            com.vandorlabs.drives.MaxwellTank tank = new com.vandorlabs.drives.MaxwellTank(() -> {}, () -> 250);
            tank.read(old);
            require(tank.remainingMicroUnits() == 1_000_000_000L - MaxwellEngine.legacyBurnToMicro(burn),
                    "Legacy fuel fraction was not converted for runtime consumption");
            tank.burn(1); NBTTagCompound consumed = old.copy(); tank.write(consumed);
            require(!consumed.hasKey("MaxwellBurnUnits")
                    && consumed.getInteger("MaxwellBurnMicro") == MaxwellEngine.legacyBurnToMicro(burn) + 1,
                    "First real consumption did not persist the current micro-unit counter");
        }
        NBTTagCompound nested = rawSnapshot;
        for (int depth = 1; depth <= 2; depth++) {
            nested = wrap(nested); NBTTagCompound nestedBefore = nested.copy();
            VehicleStructure restored = VehicleStructure.readDisplay(nested);
            checkNested(parent, restored, depth);
            require(restored.write().equals(nestedBefore) && nested.equals(nestedBefore),
                    "Nested raw attachment save changed at depth " + depth);
        }
        NBTTagCompound malformed = wrap(rawSnapshot);
        NBTTagCompound retainedPayload = malformed.getTagList("Blocks", 10).getCompoundTagAt(0).getCompoundTag("Tile").getCompoundTag("ArmPayload");
        retainedPayload.setString("GridTileMapping", "unsupported future mapping");
        NBTTagCompound malformedBefore = malformed.copy();
        VehicleStructure quarantined = VehicleStructure.readDisplay(malformed);
        TileEntity retainedTile = new VehicleWorld(parent, quarantined).getTileEntity(POS);
        require(retainedTile instanceof com.vandorlabs.gear.GearTileEntity
                        && ((com.vandorlabs.gear.GearTileEntity)retainedTile).payload() == null
                        && retainedTile.writeToNBT(new NBTTagCompound()).getCompoundTag("ArmPayload").equals(retainedPayload)
                        && !MovingBlockSupport.supported(quarantined.at(POS), retainedTile) && malformed.equals(malformedBefore),
                "Malformed attachment must remain inert with its original raw payload");
        if (!capabilities) {
            // Simulate an old native tile loading independently of its still-old recovery journal.
            TileEntity nativeTile = TileEntity.create(parent, old.copy());
            require(nativeTile != null, "Legacy native tile factory"); parent.tiles.put(POS, nativeTile);
            require(loaded.matches(parent, BlockPos.ORIGIN) && loaded.matchesExact(parent, BlockPos.ORIGIN),
                    "Current native tile no longer matches its old snapshot/journal");
        }
        NBTTagCompound unknown = old.copy(); unknown.setString("FutureOwnField", "must survive");
        VehicleStructure.Cell retained = new VehicleStructure.Cell(POS, state, unknown);
        require(retained.tileString("FutureOwnField").equals("must survive"), "Migration discarded unknown own fields");
        refused(retained, live, "Unknown own data loss was accepted");
        NBTTagCompound changed = cell.tileData();
        if (live instanceof TileEntitySpaceDoor) changed.setInteger("IrisBlades", 6);
        else if (live instanceof TileEntityCockpit) changed.getTagList("CockpitDisplays", 10).getCompoundTagAt(0).setInteger("BottomRows", 2);
        else if (live instanceof TileEntityAnimatedScreenSelector) changed.getCompoundTag("RedstonePrimary").getTagList("Rows", 10).getCompoundTagAt(0).setBoolean("Status", true);
        else changed.setInteger("MaxwellBurnMicro", MaxwellEngine.legacyBurnToMicro(burn) + 1);
        refused(new VehicleStructure.Cell(POS, state, changed), live, "Changed own data was hidden by migration");
        NBTTagCompound foreign = old.copy(); foreign.setString("id", "othermod:tile");
        require(new VehicleStructure.Cell(POS, state, foreign).tileData().equals(foreign), "Migration rewrote a foreign tile ID");
        if (live instanceof TileEntitySpaceDoor) {
            ((TileEntitySpaceDoor)live).setIrisBlades(6);
            require(live.writeToNBT(new NBTTagCompound()).getInteger("IrisBlades") == 6, "Edited iris setting not saved");
        } else if (live instanceof TileEntityCockpit) {
            ((TileEntityCockpit)live).displays.get(0).bottomRows = 2;
            require(live.writeToNBT(new NBTTagCompound()).getTagList("CockpitDisplays", 10).getCompoundTagAt(0).getInteger("BottomRows") == 2,
                    "Edited cockpit setting not saved");
        } else if (live instanceof TileEntityAnimatedScreenSelector) {
            ((TileEntityAnimatedScreenSelector)live).redstoneScreen(0).rows().get(0).status = true;
            require(live.writeToNBT(new NBTTagCompound()).getCompoundTag("RedstonePrimary").getTagList("Rows", 10).getCompoundTagAt(0).getBoolean("Status"),
                    "Edited row setting not saved");
        }
    }

    private static NBTTagCompound wrap(NBTTagCompound child) {
        com.vandorlabs.gear.GearTileEntity gear = new com.vandorlabs.gear.GearTileEntity(); gear.setPos(POS);
        NBTTagCompound data = gear.writeToNBT(new NBTTagCompound()), payload = new NBTTagCompound();
        payload.setTag("Blocks", child.copy()); payload.setLong("Offset", 0); payload.setLong("PlacedOffset", 0);
        payload.setBoolean("Materialized", true);
        NBTTagCompound opaque = new NBTTagCompound(); opaque.setString("ArmPayload", "opaque provider bytes");
        opaque.setInteger("IrisBlades", 73); payload.setTag("UnknownHeader", opaque);
        data.setTag("ArmPayload", payload);
        NBTTagCompound outer = VehicleStructure.display(Collections.singletonList(new VehicleStructure.Cell(POS,
                com.vandorlabs.gear.GearRegistry.GEAR_EXTENDER.getDefaultState(), null))).write();
        outer.getTagList("Blocks", 10).getCompoundTagAt(0).setTag("Tile", data);
        return outer;
    }

    private static void checkNested(NonRenderingChecks.MemoryWorld parent, VehicleStructure structure, int depth) {
        VehicleWorld view = new VehicleWorld(parent, structure);
        TileEntity tile = view.getTileEntity(POS);
        require(tile != null, "Nested tile not restored");
        MovingBlockSupport.requireExactTileData(structure.at(POS), tile);
        if (depth > 0) {
            require(tile instanceof com.vandorlabs.gear.GearTileEntity, "Nested owner is not an arm");
            com.vandorlabs.gear.ArmPayload payload = ((com.vandorlabs.gear.GearTileEntity)tile).payload();
            require(payload != null, "Legacy arm payload quarantined");
            checkNested(parent, payload.blocks, depth - 1);
        }
    }

    private static void refused(VehicleStructure.Cell cell, TileEntity tile, String message) {
        boolean rejected = false;
        try { MovingBlockSupport.requireExactTileData(cell, tile); }
        catch (IllegalArgumentException expected) { rejected = true; }
        require(rejected, message);
    }

    private VehicleLegacyTileChecks() {}
}
