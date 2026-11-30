package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.neoforge.transfer.NativeRawCell;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

/** Vanilla 27-slot menu over the controller's captured inventory. The barrel stays detached. */
final class NativeTurntableBarrelMenu extends ChestMenu {
    private static final int SLOTS = 27;
    private final NativeTurntableTargets.Hit hit;
    private final UUID capture;
    private final SimpleContainer contents;
    private NativeRawCell mirrored;

    private NativeTurntableBarrelMenu(int id, Inventory inventory, NativeTurntableTargets.Hit hit, UUID capture) {
        super(MenuType.GENERIC_9x3, id, inventory, new SimpleContainer(SLOTS), 3);
        this.hit = hit;
        this.capture = capture;
        contents = (SimpleContainer) getContainer();
        refresh();
    }

    static boolean open(ServerPlayer actor, NativeTurntableTargets.Hit hit, BarrelBlockEntity barrel) {
        var capture = hit.owner().interactionId();
        return actor.openMenu(new SimpleMenuProvider((id, inventory, player) -> {
            if (!NativeTurntableInteraction.available(player, hit, capture)) return null;
            return new NativeTurntableBarrelMenu(id, inventory, hit, capture);
        }, barrel.getDisplayName())).isPresent();
    }

    @Override public boolean stillValid(Player actor) {
        return NativeTurntableInteraction.available(actor, hit, capture);
    }

    @Override public void broadcastChanges() {
        if (capture.equals(hit.owner().interactionId()) && !hit.owner().busy() && !hit.owner().isRemoved()) refresh();
        super.broadcastChanges();
    }

    private void refresh() {
        var owner = hit.owner();
        var source = owner.capture().blocks().cells().get(hit.cell().index());
        if (mirrored == source) return;
        var items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(source.tile(), items, owner.getLevel().registryAccess());
        for (int slot = 0; slot < SLOTS; slot++) contents.setItem(slot, items.get(slot));
        mirrored = source;
    }

    @Override public void clicked(int slot, int button, ClickType type, Player actor) {
        if (!stillValid(actor)) return;
        refresh();
        var previous = snapshot();
        var inventory = actor.getInventory();
        var playerItems = new ItemStack[inventory.getContainerSize()];
        for (int index = 0; index < playerItems.length; index++) playerItems[index] = inventory.getItem(index).copy();
        var cursor = getCarried().copy();
        super.clicked(slot, button, type, actor);
        var items = snapshot();
        if (ItemStack.listMatches(previous, items)) return;

        try {
            var owner = hit.owner();
            if (!stillValid(actor) || owner.capture().blocks().cells().get(hit.cell().index()) != mirrored) {
                throw new IllegalStateException("Captured barrel changed during inventory interaction");
            }
            var raw = ContainerHelper.saveAllItems(mirrored.tile(), items, actor.registryAccess());
            owner.replaceTile(hit.cell().index(), raw, false);
            mirrored = owner.capture().blocks().cells().get(hit.cell().index());
        } catch (IllegalArgumentException | IllegalStateException refused) {
            // The vanilla click may swap between the player, the cursor and the barrel.
            // A capture size refusal must roll back all three inventories.
            for (int index = 0; index < playerItems.length; index++) inventory.setItem(index, playerItems[index]);
            for (int index = 0; index < SLOTS; index++) contents.setItem(index, previous.get(index));
            setCarried(cursor);
        }
    }

    private NonNullList<ItemStack> snapshot() {
        var items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        for (int slot = 0; slot < SLOTS; slot++) items.set(slot, contents.getItem(slot).copy());
        return items;
    }
}
