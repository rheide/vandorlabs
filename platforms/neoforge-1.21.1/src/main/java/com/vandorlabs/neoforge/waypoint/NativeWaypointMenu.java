package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public final class NativeWaypointMenu extends AbstractContainerMenu {
    public final BlockPos position;
    public final NativeWaypointSettings initial;
    private final NativeWaypointEntity tile;

    NativeWaypointMenu(int window, NativeWaypointEntity tile) {
        super(NativeWaypointBindings.MENU, window);
        this.tile = tile;
        position = tile.getBlockPos();
        initial = tile.settings();
    }

    NativeWaypointMenu(int window, Inventory inventory, RegistryFriendlyByteBuf data) {
        super(NativeWaypointBindings.MENU, window);
        position = data.readBlockPos();
        initial = NativeWaypointBindings.read(data);
        tile = inventory.player.level().getBlockEntity(position) instanceof NativeWaypointEntity owner ? owner : null;
    }

    @Override public ItemStack quickMoveStack(Player actor, int slot) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player actor) {
        return tile == null ? actor.level().isClientSide && actor.distanceToSqr(position.getCenter()) <= 64
                : NativeConfigurationAccess.canEditDialog(actor, tile);
    }

    void edit(Player actor, NativeWaypointSettings settings) {
        if (tile != null && !actor.level().isClientSide && stillValid(actor)) tile.configure(settings);
    }
}
