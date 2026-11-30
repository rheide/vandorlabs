package com.vandorlabs.neoforge.seating;

import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Real rider, collision and retracted ownership across four loaded chunks and a dedicated restart. */
@EventBusSubscriber(modid = "vandorlabs")
public final class NativeCockpitSlideChecks {
    private static final BlockPos ROOT = new BlockPos(15, 96, 15);
    private static final BlockPos REAR = ROOT.south();
    private static final BlockPos ACK = ROOT.offset(-3, 0, 1);
    private static final Vec3 OUTSIDE = Vec3.atBottomCenterOf(ROOT.north(3));
    private static final String MARKER = "[vandorlabs][cockpit-slide-player]";
    private static int serverStage, coldTicks;
    private static ServerPlayer rider;
    private static boolean sawIntermediate;
    private static net.minecraft.world.level.block.state.BlockState oldRear;
    private static boolean enabled() { return Boolean.getBoolean("vandorlabs.cockpitSlideCheck"); }
    private static boolean cold() { return Boolean.getBoolean("vandorlabs.cockpitSlideCold"); }

    public static void withdrawForVehicle(NativeChairEntity chair,ServerPlayer player){
        need(chair.pressSeat(player),"withdraw through the actual native cockpit mechanism");
    }

    public static void configureVehicleThrottle(NativeChairEntity chair,int channel,boolean single){
        need(chair.armrest(NativeChairArmrest.LEFT).configure(com.vandorlabs.redstone.ChannelList.of(channel),5,15),
                "configure the real Cockpit throttle");
        if(single)need(chair.setThrottleCount(1),"switch to a single centered throttle");
    }

    public static Vec3 vehicleThrottleTarget(int step,boolean withdrawn,Direction facing){
        int count=withdrawn?2:1;
        float angle=(float)Math.toRadians(NativeCockpitThrottle.angle(0,step,count));
        var grip=NativeCockpitThrottle.pivot(0,count).add(0,0,withdrawn?1:0).add(new Vec3(0,.25,0).xRot(-angle));
        return NativeAdvancedChairGeometry.turn(grip,facing);
    }

    private static void need(boolean ok, String reason) {
        if (!ok) throw new AssertionError("Cockpit seat slide " + reason);
    }

    record Advance(int operation) implements CustomPacketPayload {
        static final Type<Advance> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:cockpit_slide_fixture"));
        static final StreamCodec<RegistryFriendlyByteBuf, Advance> CODEC = new StreamCodec<>() {
            @Override public Advance decode(RegistryFriendlyByteBuf buffer) { return new Advance(buffer.readUnsignedByte()); }
            @Override public void encode(RegistryFriendlyByteBuf buffer, Advance message) { buffer.writeByte(message.operation); }
        };
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            if (enabled()) event.registrar("1").playToServer(Advance.TYPE, Advance.CODEC,
                    (message, context) -> context.enqueueWork(() -> advance((ServerPlayer) context.player(), message.operation())));
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        rider = player;
        var level = player.serverLevel();
        for (var cursor : BlockPos.betweenClosed(ROOT.offset(-4, -1, -5), ROOT.offset(5, 3, 5)))
            level.setBlock(cursor, (cursor.getY() == ROOT.getY() - 1 ? Blocks.SMOOTH_STONE : Blocks.AIR).defaultBlockState(), 3);
        player.setGameMode(GameType.SURVIVAL);
        player.setYRot(180);
        var stack = new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.COCKPIT));
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var support = ROOT.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, .5, 0), Direction.UP, support, false);
        // Facing comes from the actual item context and the player's yaw.
        need(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "real Survival placement");
        var owner = owner(level);
        need(owner.getBlockState().getValue(NativeSeatBlock.FACING) == Direction.NORTH, "native north facing");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(-2, 0, 0, ItemStack.EMPTY));
        player.inventoryMenu.broadcastChanges();
        level.setBlock(REAR, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        player.connection.teleport(OUTSIDE.x, OUTSIDE.y, OUTSIDE.z, 0, 0);
    }

    private static NativeChairEntity owner(ServerLevel level) {
        var tile = level.getBlockEntity(ROOT);
        need(tile instanceof NativeChairEntity, "installed anchor");
        return (NativeChairEntity) tile;
    }

    private static void advance(ServerPlayer player, int op) {
        need(player == rider && serverStage == op && player.getVehicle() instanceof NativeChairMount, "server stage and genuine rider " + op);
        var level = player.serverLevel();
        var owner = owner(level);
        switch (op) {
            case 0 -> {
                need(owner.seatPosition() == 0 && rearCount(level) == 0 && level.getBlockState(REAR).is(Blocks.GOLD_BLOCK),
                        "blocked first press preserved the rear obstruction and left no partial reservations");
                level.removeBlock(REAR, false);
            }
            case 1 -> {
                need(owner.seatPosition() == 1 && rearCount(level) == 4 && sawIntermediate
                        && rider.getZ() > ROOT.getZ() + 1.5, "withdrawn rider, intermediate motion and all four rear cells");
                level.setBlock(ACK, Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
            }
            case 2 -> {
                need(owner.seatPosition() == 0 && rearCount(level) == 0 && rider.getZ() < ROOT.getZ() + .7,
                        "returned cushion, rider and released rear clearance");
                level.setBlock(ACK, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            }
            case 3 -> {
                need(owner.seatPosition() == 1 && rearCount(level) == 4, "saved pose holds exactly four rear cells again");
                level.setBlock(ACK, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
                System.out.println(MARKER + " server PASS real blocked click, moving rider, return and saved rear ownership");
            }
            default -> throw new AssertionError("Unknown fixture operation");
        }
        serverStage++;
    }

    private static int rearCount(ServerLevel level) {
        int count = 0;
        for (int part = NativeCockpitGeometry.CELLS; part < NativeCockpitGeometry.WITH_REAR; part++) {
            var pos = ROOT.offset(NativeCockpitGeometry.offset(part, Direction.NORTH));
            if (NativeSeatBlock.owner(level, pos) != null) count++;
        }
        return count;
    }

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        if (!cold()) return;
        var level = event.getServer().overworld();
        for (int x = 0; x <= 1; x++) for (int z = 0; z <= 1; z++) {
            level.setChunkForced(x, z, true);
            level.getChunk(x, z);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (enabled() && rider != null && serverStage > 0 && serverStage < 4) {
            var world = rider.serverLevel();
            var owner = owner(world);
            double seat = owner.seatPosition();
            if (seat > .05 && seat < .95 && rider.getVehicle() instanceof NativeChairMount mount) {
                need(rearCount(world) == 4, "all rear cells were held through the move");
                need(Math.abs(mount.getZ() - ROOT.getZ() - .58125 - seat) < .06, "real rider mount follows the seat throughout travel");
                sawIntermediate = true;
            }
        }
        if (!cold()) return;
        var world = event.getServer().overworld();
        int tick = ++coldTicks;
        if (tick == 10) {
            var owner = owner(world);
            need(owner.seatPosition() == 1 && rearCount(world) == 4, "dedicated restart restores seat and four rear owners");
            var actor = new FakePlayer(world, new GameProfile(new UUID(13, 31), "CockpitSlideCold"));
            actor.setPos(OUTSIDE);
            need(owner.pressSeat(actor), "open owner can return after restart");
        }
        if (tick == 22) {
            var owner = owner(world);
            var actor = new FakePlayer(world, new GameProfile(new UUID(13, 32), "CockpitSlideReverse"));
            actor.setPos(OUTSIDE);
            double before = owner.seatPosition();
            need(before > 0 && before < 1 && rearCount(world) == 4 && owner.pressSeat(actor),
                    "reverse partway through the native return");
            need(owner.seatPosition() == before, "reversal does not jump from the current pose");
        }
        if (tick == 57) {
            need(owner(world).seatPosition() == 1 && rearCount(world) == 4, "reversed slide settles withdrawn");
            var guard = REAR.south();
            world.setBlock(guard, Blocks.IRON_BLOCK.defaultBlockState(), 3);
            oldRear = world.getBlockState(REAR);
            world.removeBlock(REAR, false);
            need(world.isEmptyBlock(ROOT) && rearCount(world) == 0 && world.getBlockState(guard).is(Blocks.IRON_BLOCK),
                    "breaking a rear reservation retires the exact remaining assembly only");
            world.setBlock(REAR, oldRear, 3);
        }
        if (tick == 70) {
            need(world.isEmptyBlock(REAR) && world.isEmptyBlock(ROOT), "a previously saved rear owner removes itself after its anchor is gone");
            System.out.println("[vandorlabs][cockpit-slide-cold] PASS saved owner/reversal/atomic cleanup");
            event.getServer().halt(false);
        }
    }

    @EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
    public static final class Client {
        private static int stage, ticks, aimAt=-1;
        private static boolean capture;
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            if (!enabled()) return;
            var game = Minecraft.getInstance();
            if (game.player == null || game.level == null || game.gameMode == null || game.getOverlay() != null
                    || !(game.level.getBlockEntity(ROOT) instanceof NativeChairEntity tile)) return;
            var actor = game.player;
            need(++ticks < 500, "client timeout stage=" + stage + " seat=" + tile.seatPosition()
                    + " mode=" + game.gameMode.getPlayerMode() + " held=" + actor.getMainHandItem()
                    + " rider=" + actor.getVehicle() + " pos=" + actor.position());
            switch (stage) {
                case 0 -> {
                    if (game.gameMode.getPlayerMode() != GameType.SURVIVAL || !actor.getMainHandItem().isEmpty()
                            || actor.position().distanceTo(OUTSIDE) > .15 || !game.level.getBlockState(REAR).is(Blocks.GOLD_BLOCK)) return;
                    game.gameMode.useItemOn(actor, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(ROOT), Direction.NORTH, ROOT, false));
                    stage++;
                }
                case 1 -> {
                    if (!(actor.getVehicle() instanceof NativeChairMount)) return;
                    if (!press(game, tile, 0)) return;
                    PacketDistributor.sendToServer(new Advance(0));
                    stage++;
                }
                case 2 -> {
                    if (!game.level.isEmptyBlock(REAR)) return;
                    if (!press(game, tile, 0)) return;
                    stage++;
                }
                case 3 -> {
                    if (tile.seatPosition() < .999 || actor.getZ() < ROOT.getZ() + 1.54) return;
                    var face = tile.cockpitTouch().surface(Direction.NORTH, NativeCockpitTouch.TOUCH, 0, tile.seatPosition());
                    need(face.topLeft().z - NativeCockpitTouch.face(Direction.NORTH).topLeft().z > .99,
                            "armrest keyboard uses the live rendered seat transform");
                    capture = true;
                    PacketDistributor.sendToServer(new Advance(1));
                    stage++;
                }
                case 4 -> {
                    if (capture || !game.level.getBlockState(ACK).is(Blocks.EMERALD_BLOCK)) return;
                    if (!press(game, tile, 1)) return;
                    stage++;
                }
                case 5 -> {
                    if (tile.seatPosition() > .001 || !game.level.isEmptyBlock(REAR) || actor.getZ() > ROOT.getZ() + .65) return;
                    PacketDistributor.sendToServer(new Advance(2));
                    stage++;
                }
                case 6 -> {
                    if (!game.level.getBlockState(ACK).is(Blocks.DIAMOND_BLOCK)) return;
                    if (!press(game, tile, 0)) return;
                    stage++;
                }
                case 7 -> {
                    if (tile.seatPosition() < .999 || actor.getZ() < ROOT.getZ() + 1.54) return;
                    PacketDistributor.sendToServer(new Advance(3));
                    stage++;
                }
                case 8 -> {
                    if (!game.level.getBlockState(ACK).is(Blocks.GOLD_BLOCK)) return;
                    System.out.println(MARKER + " client PASS real button in both positions and riding translation");
                    game.stop();
                    stage++;
                }
            }
        }

        private static boolean press(Minecraft game, NativeChairEntity owner, int expected) {
            var actor = game.player;
            Vec3 eye = actor.getEyePosition();
            Vec3 delta = Vec3.atLowerCornerOf(ROOT).add(.246875, .682, .646875 + owner.seatPosition()).subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
            if (aimAt < 0) {
                actor.setYRot(yaw);
                actor.setYHeadRot(yaw);
                actor.setXRot(pitch);
                actor.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, actor.onGround()));
                aimAt = ticks;
                return false;
            }
            if (ticks < aimAt + 5) return false;
            var end = eye.add(actor.getViewVector(1).scale(4));
            var hit = game.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, actor));
            var cell = ROOT.south(expected);
            var button = NativeCockpitGeometry.button(ROOT, Direction.NORTH, cell, eye, end, owner.seatPosition());
            need(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(cell)
                    && button != null && button.slide(), "camera picks the authored slide button at " + cell + " from " + eye + " hit " + hit.getLocation());
            game.gameMode.useItemOn(actor, InteractionHand.MAIN_HAND, hit);
            aimAt = -1;
            return true;
        }

        @SubscribeEvent public static void capture(RenderFrameEvent.Post event) throws IOException {
            if (!enabled() || !capture) return;
            var game = Minecraft.getInstance();
            try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                image.writeToFile(game.gameDirectory.toPath().resolve("cockpit-seat-withdrawn.png"));
            }
            capture = false;
        }
    }
}
