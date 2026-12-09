package com.vandorlabs.exhibits;

import com.vandorlabs.machines.BlockRecipeData;
import com.vandorlabs.programmer.CatalogChipData;
import com.vandorlabs.vehicle.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import java.util.List;
import java.util.Collections;

public final class PlacedTokenTile extends TileEntity {
    private ItemStack token = ItemStack.EMPTY;
    private ItemStack appearance = ItemStack.EMPTY;
    private List<String> designs = Collections.emptyList();
    private com.vandorlabs.circuit.CircuitDesign circuit;
    public com.vandorlabs.circuit.CircuitDesign circuit() { return circuit; }
    private boolean vehicle, projecting;
    private float angle;
    private boolean sendAppearance;
    public float angle() { return angle; }
    public boolean projecting() { return projecting; }
    @Override @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public boolean shouldRenderInPass(int pass) { return pass == 0 || (pass == 1 && projecting); }
    public ItemStack appearance() { return appearance; }
    public List<String> designs() { return designs; }
    public boolean canProject() { return vehicle || !designs.isEmpty() || circuit != null; }
    public void setToken(ItemStack held, float angle) {
        token = held.copy();
        token.setCount(1);
        this.angle = angle;
        refresh();
        sendAppearance = true;
        changed();
    }
    /** Chunk packets contain only the information needed to draw this particular item. */
    private void refresh() {
        appearance = token.isEmpty() ? ItemStack.EMPTY : new ItemStack(token.getItem(), 1, token.getMetadata());
        if (!token.hasTagCompound()) { classify(); return; }
        NBTTagCompound source = token.getTagCompound(), display = new NBTTagCompound();
        display.setString("ChipType", source.getString("ChipType"));
        if (VehicleChip.isVehicle(token)) {
            if (source.hasKey("VehicleShape",11)) display.setTag("VehicleShape",source.getTag("VehicleShape").copy());
            if (source.hasKey("VehicleDesign",7)) {
                try { display.merge(VehiclePreview.of(VehicleChip.design(token))); }
                catch (java.io.IOException | IllegalArgumentException invalid) { /* Legacy silhouette remains available. */ }
            }
        } else if (com.vandorlabs.circuit.CircuitDesign.chip(token)) {
            String key = com.vandorlabs.circuit.CircuitDesign.KEY;
            if (source.hasKey(key,10)) {
                // Cell states are sufficient to project the first visible layer.
                net.minecraft.nbt.NBTTagList cells = source.getCompoundTag(key).getTagList("Cells",10);
                net.minecraft.nbt.NBTTagList visual = new net.minecraft.nbt.NBTTagList();
                for (int i=0; i<Math.min(cells.tagCount(),256); i++) {
                    NBTTagCompound cell=cells.getCompoundTagAt(i), face=new NBTTagCompound();
                    face.setByte("Pixel",cell.getByte("Pixel"));
                    face.setString("Name",cell.getString("Name"));
                    if (cell.hasKey("Properties",10)) face.setTag("Properties",cell.getTag("Properties").copy());
                    visual.appendTag(face);
                }
                NBTTagCompound board=new NBTTagCompound();
                board.setTag("Cells",visual);
                display.setTag(key,board);
            }
        } else if (CatalogChipData.catalog(token)) {
            if (source.hasKey("Catalog",10)) display.setTag("Catalog",source.getTag("Catalog").copy());
            if (!BlockRecipeData.read(token).isEmpty()) display.setTag("CatalogBlock",source.getTag("CatalogBlock").copy());
        }
        appearance.setTagCompound(display);
        classify();
    }
    private void classify() {
        vehicle = VehicleChip.isVehicle(appearance) && appearance.getTagCompound().getIntArray("VehicleShape").length == VehicleShape.WORDS;
        designs = CatalogChipData.designs(appearance);
        circuit = null;
        if (com.vandorlabs.circuit.CircuitDesign.chip(appearance)) {
            com.vandorlabs.circuit.CircuitDesign design = new com.vandorlabs.circuit.CircuitDesign();
            design.read(appearance.getTagCompound().getCompoundTag(com.vandorlabs.circuit.CircuitDesign.KEY));
            if (!design.empty()) circuit = design;
        }
        if (!canProject()) projecting = false;
    }
    private void changed() {
        markDirty();
        if (world != null) world.notifyBlockUpdate(pos, world.getBlockState(pos), world.getBlockState(pos), 2);
    }
    public void toggle() { projecting = !projecting; changed(); }
    ItemStack take() { ItemStack result = token; token = ItemStack.EMPTY; return result; }
    private NBTTagCompound write(NBTTagCompound tag, ItemStack stack) {
        super.writeToNBT(tag);
        if (!stack.isEmpty()) tag.setTag("Token",stack.writeToNBT(new NBTTagCompound()));
        tag.setBoolean("Projecting",projecting);
        tag.setFloat("Angle",angle);
        return tag;
    }
    public NBTTagCompound writeToNBT(NBTTagCompound tag) { return write(tag,token); }
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        token = new ItemStack(tag.getCompoundTag("Token"));
        angle = tag.getFloat("Angle");
        projecting = tag.getBoolean("Projecting");
        refresh();
    }
    public NBTTagCompound getUpdateTag() { return write(new NBTTagCompound(),appearance); }
    public SPacketUpdateTileEntity getUpdatePacket() {
        if (sendAppearance) {
            sendAppearance = false;
            return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
        }
        NBTTagCompound update = new NBTTagCompound();
        update.setBoolean("Projecting", projecting);
        return new SPacketUpdateTileEntity(pos, 0, update);
    }
    public void handleUpdateTag(NBTTagCompound tag) {
        super.readFromNBT(tag);
        angle = tag.getFloat("Angle");
        projecting = tag.getBoolean("Projecting");
        appearance = new ItemStack(tag.getCompoundTag("Token"));
        classify();
    }
    public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
        NBTTagCompound update = packet.getNbtCompound();
        if (update.hasKey("Token",10)) handleUpdateTag(update);
        else projecting = canProject() && update.getBoolean("Projecting");
    }
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(pos).grow(.25, .7, .25); }
}
