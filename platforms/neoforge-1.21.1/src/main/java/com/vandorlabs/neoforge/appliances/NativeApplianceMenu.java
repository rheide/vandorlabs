package com.vandorlabs.neoforge.appliances;

import com.vandorlabs.ui.ApplianceDialog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Keep the owned chip, materials and output in their normal menu slots. */
public final class NativeApplianceMenu extends AbstractContainerMenu {
    public final NativeApplianceEntity tile;
    private final int machineSlots;

    public NativeApplianceMenu(int window, Inventory inventory, NativeApplianceEntity tile) {
        super(NativeApplianceBindings.MENU, window);
        this.tile = tile;
        var contents = tile.getLevel().isClientSide ? new SimpleContainer(tile.getContainerSize()) : tile;
        boolean scanner = tile.scanner();
        machineSlots = ApplianceDialog.machineSlots(scanner);
        for (int index = 0; index < machineSlots; index++) {
            int slot = index;
            addSlot(new Slot(contents, index, ApplianceDialog.slotX(scanner, index), ApplianceDialog.slotY(scanner, index)) {
                @Override public boolean mayPlace(ItemStack stack) { return tile.canPlaceInMenu(slot, stack); }
                @Override public int getMaxStackSize() { return scanner || slot == 0 || slot == machineSlots - 1 ? 1 : 64; }
            });
        }
        for (int index = 0; index < 36; index++) {
            int slot = machineSlots + index;
            addSlot(new Slot(inventory, (index + 9) % 36, ApplianceDialog.slotX(scanner, slot), ApplianceDialog.slotY(scanner, slot)));
        }
    }

    public NativeApplianceMenu(int window, Inventory inventory, BlockPos pos) {
        this(window, inventory, require(inventory.player, pos));
    }

    private static NativeApplianceEntity require(Player player, BlockPos pos) {
        if (!player.level().hasChunkAt(pos) || !(player.level().getBlockEntity(pos) instanceof NativeApplianceEntity tile))
            throw new IllegalArgumentException("Missing appliance");
        return tile;
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        return id == 0 && player instanceof ServerPlayer server && stillValid(player) && tile.activate(server);
    }

    @Override public boolean stillValid(Player player) { return tile.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        var source = slots.get(index);
        if (!source.hasItem()) return ItemStack.EMPTY;
        var stack = source.getItem();
        var original = stack.copy();
        if (index < machineSlots) {
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            int target = 0;
            while (target < machineSlots && !slots.get(target).mayPlace(stack)) target++;
            if (target == machineSlots || !moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY);
        else source.setChanged();
        return original;
    }
}
