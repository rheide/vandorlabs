package com.vandorlabs.neoforge.turntable;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.neoforge.compat.NativeOptionalTransferSamples;
import com.vandorlabs.neoforge.surface.NativeSurfaceBindings;
import com.vandorlabs.neoforge.surface.NativeSurfaceBlock;
import com.vandorlabs.neoforge.transfer.NativeCellTransactions;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.turntable.TurntableGeometry;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeOptionalTurntableChecks {
    private static final BlockPos SEED = new BlockPos(15, 130, 6);
    private static final BlockPos ROOT = SEED.west();
    private static final Map<BlockPos, NativeOptionalTransferSamples.Sample> samples = new LinkedHashMap<>();
    private static ServerLevel world;
    private static FakePlayer player;
    private static NativeCellTransactions.Request request;
    private static NativeCellTransactions.Operation<?> operation;
    private static int stage, ticks;

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        if (!System.getProperty("vandorlabs.optionalMovement", "").equals("turntable")) return;
        try {
            world = event.getServer().overworld();
            for (int x = 0; x <= 1; x++) {
                world.setChunkForced(x, 0, true);
                world.getChunk(x, 0);
            }
            world.setBlock(ROOT, NativeTurntableBindings.block.defaultBlockState()
                    .setValue(NativeTurntableBlock.FACING, Direction.EAST), Block.UPDATE_KNOWN_SHAPE);
            var surface = NativeSurfaceBindings.BLOCK.defaultBlockState().setValue(NativeSurfaceBlock.FACING, Direction.UP);
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
                world.setBlock(SEED.offset(x, 0, z), surface, Block.UPDATE_ALL);
            }
            player = new FakePlayer(world, new GameProfile(new UUID(0, 3141), "OptionalTurntable"));
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(ROOT.getX() - 1, ROOT.getY() + 1, ROOT.getZ());
            var inputs = NativeOptionalTransferSamples.states();
            for (int index = 0; index < inputs.size(); index++) {
                place(SEED.offset(index % 4, 1, index / 4), inputs.get(index));
            }
            int column = 0;
            for (var door : NativeOptionalTransferSamples.doors()) {
                var pos = SEED.offset(column++, 1, 3);
                place(pos, door);
                place(pos.above(), NativeOptionalTransferSamples.upper(door));
            }
            need(owner().setHeight(2), "scan includes both door halves");
            boolean refused = false;
            try {
                var directional = inputs.get(NativeOptionalTransferSamples.yuushya() ? 1 : 0);
                NativeTurntableCapture.requireSupported(directional.original(), Direction.NORTH);
            } catch (IllegalArgumentException expected) {
                refused = expected.getMessage().contains("sideways");
            }
            need(refused, "wall-mounted capture refuses unsupported sideways decoration");
            NativeTurntableCapture.requireSupported(NativeOptionalTransferSamples.state(NativeOptionalTransferSamples.yuushya()
                            ? "yuushya:asphalt" : "scpfr:white_tile_floor"),
                    Direction.NORTH);
        } catch (Throwable bad) { fail(event.getServer(), bad); }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (world == null) return;
        try {
            need(++ticks < 500, "bounded mounted scan, turn and restoration");
            if (ticks < 10) return;
            if (stage == 0 && request == null) {
                var top = SEED.offset(0, 2, 3);
                var original = world.getBlockState(top);
                world.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
                boolean incompleteRefused = false;
                try {
                    NativeTurntableTransfers.prepare(owner(), player, false, 0);
                } catch (IllegalArgumentException expected) {
                    incompleteRefused = expected.getMessage().contains("both matching halves");
                }
                need(incompleteRefused && owner().capture() == null && world.isEmptyBlock(top),
                        "Turntable refuses an incomplete door without mutation");
                world.setBlock(top, original, Block.UPDATE_KNOWN_SHAPE);
                var at = SEED.offset(2, 1, 2);
                var previous = world.getBlockState(at);
                for (String id : NativeOptionalTransferSamples.refusedBlocks()) {
                    var state = NativeOptionalTransferSamples.state(id);
                    world.setBlock(at, state, Block.UPDATE_KNOWN_SHAPE);
                    boolean refused = false;
                    try {
                        NativeTurntableTransfers.prepare(owner(), player, false, 0);
                    } catch (IllegalArgumentException expected) {
                        refused = expected.getMessage().contains(id);
                    }
                    need(refused && owner().capture() == null && world.getBlockState(at) == state,
                            "unsupported block and data retained " + id);
                    world.setBlock(at, previous, Block.UPDATE_KNOWN_SHAPE);
                }
                request = NativeTurntableTransfers.prepare(owner(), player, false, 0);
            }
            if (stage == 1) {
                if (owner().moving()) return;
                need(owner().positionAngle() == 90, "real Turntable reaches the selected quarter turn");
                request = NativeTurntableTransfers.prepare(owner(), player, true, 1);
                stage++;
            }
            if (operation == null) {
                operation = NativeTurntableTransfers.submit(world, player, request);
                return;
            }
            need(operation.status() != NativeCellTransactions.Status.FAILED, "journal progress " + operation.error());
            if (operation.status() != NativeCellTransactions.Status.DONE) return;
            need(operation.error().isEmpty(), "durable publication " + operation.error());
            if (stage == 0) {
                var capture = owner().capture();
                need(capture != null && !NativeTransferHolds.active(world), "one captured owner");
                for (var pos : samples.keySet()) need(world.isEmptyBlock(pos), "native source removed " + pos);
                need(owner().setSpeed(20) && owner().turn(1), "real turn starts");
                stage++;
                operation = null;
                return;
            }
            need(owner().capture() == null && !NativeTransferHolds.active(world), "restored one native owner and released holds");
            var layout = com.vandorlabs.neoforge.surface.NativeSurfaceLayout.connected(world, SEED, pos -> true, true);
            var geometry = new com.vandorlabs.neoforge.surface.NativeSurfaceLayout(layout, Direction.UP, false).geometry;
            samples.forEach((pos, sample) -> {
                var coordinates = TurntableGeometry.rotateCell(pos.getX(), pos.getY(), pos.getZ(),
                        geometry.pivotX, geometry.pivotY, geometry.pivotZ, geometry.face, 1);
                var target = new BlockPos(coordinates[0], coordinates[1], coordinates[2]);
                need(world.getBlockState(target) == sample.clockwise(), "rotated native state " + target + ": " + world.getBlockState(target));
            });
            System.out.println("[vandorlabs][optional-movement] turntable PASS " + samples.size()
                    + " exact states, unsafe and unsupported sideways capture refused");
            world = null;
            event.getServer().halt(false);
        } catch (Throwable bad) { fail(event.getServer(), bad); }
    }

    private static void place(BlockPos pos, NativeOptionalTransferSamples.Sample sample) {
        samples.put(pos, sample);
        world.setBlock(pos, sample.original(), Block.UPDATE_KNOWN_SHAPE);
    }

    private static NativeTurntableEntity owner() { return (NativeTurntableEntity) world.getBlockEntity(ROOT); }
    private static void need(boolean ok, String description) {
        if (!ok) throw new AssertionError("Optional Turntable stage=" + stage + " tick=" + ticks + ": " + description);
    }
    private static void fail(MinecraftServer server, Throwable error) {
        error.printStackTrace();
        world = null;
        server.halt(false);
    }
    private NativeOptionalTurntableChecks() {}
}
