package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.coupler.CouplerInput;
import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.redstone.ChannelList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Carried heads receive the same local and wireless inputs as other onboard controls. */
final class NativeVehicleCouplerControls {
    private record Head(ChannelList channels, CouplerInput input, boolean inverted, boolean paired) {}

    private final Map<BlockPos, Head> heads = new LinkedHashMap<>();
    private long retryAt;

    NativeVehicleCouplerControls(NativeTransferSnapshot snapshot, Set<BlockPos> driven) {
        var states = new HashMap<BlockPos, BlockState>();
        for (var cell : snapshot.cells()) if (driven.contains(cell.pos) && cell.state.getBlock() instanceof NativeCouplerBlock)
            states.put(cell.pos, cell.state);
        for (var cell : snapshot.cells()) {
            if (!states.containsKey(cell.pos)) continue;
            var settings = cell.tile();
            var face = NativeCouplerBlock.facing(cell.state);
            var opposing = states.get(cell.pos.relative(face));
            heads.put(cell.pos, new Head(NativeCouplerEntity.readChannels(settings), NativeCouplerEntity.readInput(settings),
                    NativeCouplerEntity.inverted(settings), opposing != null && NativeCouplerBlock.pair(cell.state, opposing, face)));
        }
    }

    boolean requested(NativeGroundVehicle craft, BlockPos pos) {
        var head = heads.get(pos);
        return head != null && head.input.requested(powered(craft, craft.resources(), pos, head), head.inverted);
    }

    private static boolean powered(NativeGroundVehicle craft, NativeVehicleResources resources, BlockPos pos, Head head) {
        return resources.localLevel(pos) > 0 || resources.channelLevel(craft, pos, head.channels) > 0;
    }

    void tick(NativeGroundVehicle craft, NativeVehicleResources resources) {
        if (heads.isEmpty() || !(craft.level() instanceof ServerLevel world)) return;
        long now = world.getGameTime();
        boolean tryTransfer = now >= retryAt;
        ArrayList<BlockPos> changes = null;
        for (var entry : heads.entrySet()) {
            var pos = entry.getKey();
            var head = entry.getValue();
            boolean powered = powered(craft, resources, pos, head);
            boolean manual = head.input.overridden();
            boolean requested = head.input.sample(powered, head.inverted);
            if (manual && !head.input.overridden()) resources.expireCouplerOverride(pos);
            if (tryTransfer && requested != head.paired) {
                if (changes == null) changes = new ArrayList<>();
                changes.add(pos);
            }
        }
        if (changes == null || craft.owner() == null) return;
        retryAt = now + 10;
        var actor = world.getServer().getPlayerList().getPlayer(craft.owner());
        if (actor == null || actor.serverLevel() != world || actor.hasDisconnected()) return;
        // Complete the pending release before looking for a new section to attach.
        for (var head : changes) if (heads.get(head).paired && NativeVehicleTransfer.signalCoupler(actor, craft, head, false)) return;
        for (var head : changes) if (!heads.get(head).paired && NativeVehicleTransfer.signalCoupler(actor, craft, head, true)) return;
    }
}
