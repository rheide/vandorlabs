package com.vandorlabs.neoforge.turntable;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.HangingSignEditScreen;
import net.minecraft.client.gui.screens.inventory.SignEditScreen;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.neoforged.neoforge.network.PacketDistributor;

/** The vanilla editor draws a detached copy from the public Turntable appearance. */
final class NativeTurntableSignClient {
    private final NativeTurntableSign.Open packet;
    private SignText text;

    private NativeTurntableSignClient(NativeTurntableSign.Open packet) { this.packet = packet; }

    static void open(NativeTurntableSign.Open packet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.level.hasChunkAt(packet.root())
                || !(mc.level.getBlockEntity(packet.root()) instanceof NativeTurntableEntity owner)
                || !packet.capture().equals(owner.interactionId()) || owner.visual() == null) return;

        var offset = packet.source().subtract(packet.root());
        for (var cell : owner.visual().cells()) {
            if (!cell.offset().equals(offset) || !(cell.state().getBlock() instanceof SignBlock)) continue;
            var preview = new NativeTurntableSignClient(packet);
            boolean filtered = mc.player.isTextFilteringEnabled();
            if (cell.state().getBlock() instanceof CeilingHangingSignBlock || cell.state().getBlock() instanceof WallHangingSignBlock) {
                var sign = new HangingSignBlockEntity(packet.source(), cell.state()) {
                    @Override public boolean setText(SignText text, boolean front) { preview.text = text; return true; }
                    @Override public boolean playerIsTooFarAwayToEdit(UUID actor) { return !preview.available(); }
                };
                sign.loadWithComponents(cell.appearance(), mc.level.registryAccess());
                mc.setScreen(new HangingSignEditScreen(sign, packet.front(), filtered) {
                    @Override public void removed() { preview.finish(sign, filtered); }
                });
            } else {
                var sign = new SignBlockEntity(packet.source(), cell.state()) {
                    @Override public boolean setText(SignText text, boolean front) { preview.text = text; return true; }
                    @Override public boolean playerIsTooFarAwayToEdit(UUID actor) { return !preview.available(); }
                };
                sign.loadWithComponents(cell.appearance(), mc.level.registryAccess());
                mc.setScreen(new SignEditScreen(sign, packet.front(), filtered) {
                    @Override public void removed() { preview.finish(sign, filtered); }
                });
            }
            return;
        }
    }

    private boolean available() {
        var mc = Minecraft.getInstance();
        return mc.level != null && mc.player != null && mc.level.hasChunkAt(packet.root())
                && mc.level.getBlockEntity(packet.root()) instanceof NativeTurntableEntity owner
                && packet.capture().equals(owner.interactionId()) && !owner.busy();
    }

    private void finish(SignBlockEntity sign, boolean filtered) {
        if (!available() || Minecraft.getInstance().getConnection() == null) return;
        var result = text == null ? sign.getText(packet.front()) : text;
        var lines = java.util.Arrays.stream(result.getMessages(filtered)).map(net.minecraft.network.chat.Component::getString).toList();
        if (lines.stream().anyMatch(line -> line.length() > NativeTurntableSign.MAX_LINE)) return;
        PacketDistributor.sendToServer(new NativeTurntableSign.Commit(packet.token(),
                lines.get(0), lines.get(1), lines.get(2), lines.get(3)));
    }
}
