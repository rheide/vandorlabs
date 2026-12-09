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
    private boolean vehicle, projecting;
    private float angle;
    public float angle() { return angle; }
    public boolean projecting() { return projecting; }
    public ItemStack appearance() { return appearance; }
    public List<String> designs() { return designs; }
    public boolean canProject() { return vehicle || !designs.isEmpty(); }
    public void setToken(ItemStack held, float angle) {
        token = held.copy();
        token.setCount(1);
        this.angle = angle;
        refresh();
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
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    public void handleUpdateTag(NBTTagCompound tag) {
        super.readFromNBT(tag);
        angle = tag.getFloat("Angle");
        projecting = tag.getBoolean("Projecting");
        appearance = new ItemStack(tag.getCompoundTag("Token"));
        classify();
    }
    public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) { handleUpdateTag(packet.getNbtCompound()); }
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(pos).grow(.25, .7, .25); }
}
