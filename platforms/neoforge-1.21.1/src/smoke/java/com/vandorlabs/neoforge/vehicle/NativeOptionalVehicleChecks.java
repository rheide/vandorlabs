package com.vandorlabs.neoforge.vehicle;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.neoforge.compat.NativeOptionalTransferSamples;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeCellTransactions;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeOptionalVehicleChecks {
    private static final BlockPos ROOT = new BlockPos(15, 91, 8);
    private static final BlockPos PARK = ROOT.east(9);
    private static final UUID OWNER = new UUID(0, 3131);
    private static final Map<BlockPos, NativeOptionalTransferSamples.Sample> samples = new LinkedHashMap<>();
    private static ServerLevel world;
    private static FakePlayer player;
    private static NativeGroundVehicle craft;
    private static int stage, ticks;

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        if (!System.getProperty("vandorlabs.optionalMovement", "").equals("vehicle")) return;
        try {
            world = event.getServer().overworld();
            for (int x = 0; x <= 1; x++) {
                world.setChunkForced(x, 0, true);
                world.getChunk(x, 0);
            }
            for (var cursor : BlockPos.betweenClosed(ROOT.offset(-3, -2, -4), PARK.offset(4, 4, 4))) {
                world.setBlock(cursor.immutable(), cursor.getY() == ROOT.getY() - 2
                        ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
            }
            var deck = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                world.setBlock(ROOT.offset(x, -1, z), deck, Block.UPDATE_KNOWN_SHAPE);
            }
            world.setBlock(ROOT, NativeVehicleBindings.CONTROLLER.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
            ((NativeVehicleControllerEntity) world.getBlockEntity(ROOT)).placedBy(OWNER);
            var seat = NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT)
                    .defaultBlockState().setValue(NativeSeatBlock.FACING, Direction.EAST);
            world.setBlock(ROOT.east(), seat, Block.UPDATE_KNOWN_SHAPE);
            world.setBlock(ROOT.east().above(), seat.setValue(NativeSeatBlock.UPPER, true), Block.UPDATE_KNOWN_SHAPE);
            ((NativeChairEntity) world.getBlockEntity(ROOT.east())).placed();
            var inputs = NativeOptionalTransferSamples.states();
            var locations = new BlockPos[]{ROOT.south(), ROOT.south(2), ROOT.offset(1, 0, 1),
                    ROOT.offset(1, 0, 2), ROOT.east(2), ROOT.offset(2, 0, 1), ROOT.offset(2, 0, 2)};
            for (int index = 0; index < locations.length; index++) {
                samples.put(locations[index], inputs.get(index));
                world.setBlock(locations[index], inputs.get(index).original(), Block.UPDATE_KNOWN_SHAPE);
            }
            player = new FakePlayer(world, new GameProfile(OWNER, "OptionalHull"));
            player.setGameMode(GameType.SURVIVAL);
            movePlayer(ROOT);
        } catch (Throwable bad) { fail(event.getServer(), bad); }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (world == null) return;
        try {
            need(++ticks < 500, "bounded asynchronous assembly and parking");
            if (ticks < 10) return;
            if (stage == 0) {
                var refused = ROOT.west();
                for (String id : new String[]{"securitycraft:reinforced_crystal_quartz_block", "industrialrenewal:energy_cable_lv",
                        "carpentersblocks:carpenters_door"}) {
                    var state = NativeOptionalTransferSamples.state(id);
                    world.setBlock(refused, state, Block.UPDATE_KNOWN_SHAPE);
                    NativeVehicleTransfer.assemble(player, ROOT);
                    need(!busy(ROOT) && world.getBlockState(refused) == state, "untouched unsupported attached block " + id);
                    world.setBlock(refused, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
                }
                NativeVehicleTransfer.assemble(player, ROOT);
                need(busy(ROOT), "native assembly admitted reviewed decorations");
                stage++;
            } else if (stage == 1 && !busy(ROOT)) {
                var actors = world.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(12));
                need(actors.size() == 1 && !NativeTransferHolds.active(world), "one durable carried owner");
                craft = actors.getFirst();
                var contents = craft.snapshot().cells();
                samples.forEach((pos, sample) -> need(world.isEmptyBlock(pos) && contents.stream().anyMatch(
                        cell -> cell.pos.equals(pos.subtract(ROOT)) && cell.state == sample.original() && !cell.hasTile()),
                        "carried state matches original " + pos));
                craft.setYRot(90);
                craft.setPos(PARK.getX() + .5, PARK.getY(), PARK.getZ() + .5);
                movePlayer(PARK);
                stage++;
            } else if (stage == 2 && craft.canPark() && !NativeVehicleTransfer.escrowed(craft)) {
                NativeVehicleTransfer.park(player, craft);
                need(busy(PARK), "native parking admitted rotated decorations");
                stage++;
            } else if (stage == 3 && !busy(PARK)) {
                need(craft.isRemoved() && !NativeTransferHolds.active(world), "one native owner after parking");
                samples.forEach((pos, sample) -> {
                    var target = PARK.offset(pos.subtract(ROOT).rotate(Rotation.CLOCKWISE_90));
                    need(world.getBlockState(target) == sample.clockwise(), "rotated state at " + target + ": " + world.getBlockState(target));
                });
                System.out.println("[vandorlabs][optional-movement] vehicle PASS " + samples.size()
                        + " exact states, secure and unsupported families refused");
                world = null;
                event.getServer().halt(false);
            }
        } catch (Throwable bad) { fail(event.getServer(), bad); }
    }

    private static boolean busy(BlockPos pos) { return NativeCellTransactions.busy(world, pos, OWNER); }
    private static void movePlayer(BlockPos anchor) { player.setPos(anchor.getX() + .5, anchor.getY(), anchor.getZ() - 2.5); }
    private static void need(boolean ok, String description) {
        if (!ok) throw new AssertionError("Optional Vehicle stage=" + stage + " tick=" + ticks + ": " + description);
    }
    private static void fail(net.minecraft.server.MinecraftServer server, Throwable error) {
        error.printStackTrace();
        world = null;
        server.halt(false);
    }
    private NativeOptionalVehicleChecks() {}
}
