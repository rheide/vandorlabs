package com.vandorlabs.neoforge;

import com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import com.vandorlabs.neoforge.shape.PanelPlayback;
import com.vandorlabs.persistence.PanelGlassSettings;
import com.vandorlabs.render.TextureLayoutMode;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.GlassTextures;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Installs actual world panels and compares the model and tile paths in the connected client. */
@EventBusSubscriber(modid = "vandorlabs")
public final class NativeDiagonalGlassTerrainChecks {
    private static final BlockPos ROOT = new BlockPos(6, 84, 7);
    private static final BlockPos MARK = ROOT.above(4);
    private static final List<Case> CASES = List.of(
            new Case(0, 0, 0, 0, false, PanelPlayback.DEFAULT, 0, true),
            new Case(1, 0, 1, 2, false, PanelPlayback.DEFAULT, 0, true),
            new Case(2, 0, 0, GlassTextures.OPAQUE, false, PanelPlayback.DEFAULT, 0, true),
            new Case(3, 0, 1, 1, true, PanelPlayback.DEFAULT, 0, true),
            new Case(4, 0, 1, 1, true, PanelPlayback.DEFAULT, 0, true),
            new Case(5, 0, 0, 1, true, new PanelPlayback(2, 1), 0, false),
            new Case(6, 0, 0, 0, false, PanelPlayback.DEFAULT, VehicleInstrument.STATUS.choice, false),
            new Case(7, 0, 0, 1, true, new PanelPlayback(0, 1), 0, false),
            new Case(9, 0, 1, 1, false, PanelPlayback.DEFAULT, 0, false),
            new Case(0, 1, 2, 1, false, PanelPlayback.DEFAULT, 0, true),
            new Case(1, 1, 2, 1, false, PanelPlayback.DEFAULT, 0, true));
    private record Case(int x, int y, int mode, int tint, boolean media, PanelPlayback playback, int instrument, boolean baked) {
        BlockPos position() { return ROOT.offset(x, y, 0); }
    }
    private static int ticks;

    private static boolean enabled() { return Boolean.getBoolean("vandorlabs.diagonalGlassTerrainFixture"); }
    private static boolean baseline() { return Boolean.getBoolean("vandorlabs.diagonalGlassTerrainOff"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.setDayTime(6000);
        level.setWeatherParameters(1200, 0, false, false);
        for (var cursor : BlockPos.betweenClosed(ROOT.offset(-2, -1, -7), ROOT.offset(11, 4, 5))) {
            var state = cursor.getY() == ROOT.getY() - 1 ? Blocks.POLISHED_ANDESITE : Blocks.AIR;
            if (cursor.getZ() == ROOT.getZ() + 4 && cursor.getY() < ROOT.getY() + 3)
                state = ((cursor.getX() + cursor.getY()) & 1) == 0 ? Blocks.WAXED_COPPER_BLOCK : Blocks.PRISMARINE_BRICKS;
            level.setBlock(cursor, state.defaultBlockState(), Block.UPDATE_ALL);
        }
        int display = ModernFinishCatalog.allChoices().stream()
                .filter(choice -> choice.entry().id().equals("screen_analysis_bare_gas_giant_static"))
                .findFirst().orElseThrow().choice();
        for (var item : CASES) {
            var pos = item.position();
            var block = VandorLabsBootstrap.PROGRAMMABLE_DIAGONAL_GLASS.get();
            level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
            var pane = (NativeWallEntity) level.getBlockEntity(pos);
            need(pane.configureDiagonal(item.mode, 0, 0, Direction.NORTH, item.y == 1 && item.x == 1), "fixture geometry");
            var appearance = new PanelGlassSettings(0, item.media ? display : -1, TextureLayoutMode.STRETCH,
                    true, item.tint, true, true);
            need(pane.configurePanelGlass(appearance, item.playback, false, 0), "fixture glass");
            need(pane.configureVehicleDisplay(item.instrument), "fixture instrument");
        }
        for(int layout : new int[]{TextureLayoutMode.TILE,TextureLayoutMode.FIT}){
            var pos=ROOT.offset(layout+2,2,0);
            level.setBlockAndUpdate(pos,VandorLabsBootstrap.PROGRAMMABLE_DIAGONAL_WALL.get().defaultBlockState());
            var wall=(NativeWallEntity)level.getBlockEntity(pos);
            var original=wall.appearance();
            var housing=new com.vandorlabs.ui.ProgrammableBlockDialog.State(display,layout,false,original.housing().faces(),-1);
            wall.configure(new com.vandorlabs.neoforge.shape.ProgrammableShapeEntity.Appearance(housing,original.sideTexture(),original.stairs()),wall.wallSettings(),wall.frameSettings());
        }
        player.setGameMode(GameType.SPECTATOR);
        player.connection.teleport(10.4, 84.4, 0.9, 0, 11);
        level.setBlock(MARK, Blocks.EMERALD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!enabled()) return;
        var world = event.getServer().overworld();
        if (!world.getBlockState(MARK).is(Blocks.EMERALD_BLOCK) || ++ticks < 80) return;
        var changing = (NativeWallEntity) world.getBlockEntity(CASES.get(3).position());
        var next = ticks == 80 ? new PanelPlayback(2, 1) : ticks == 140 ? PanelPlayback.DEFAULT : null;
        if (next != null) {
            need(changing.configurePanelGlass(changing.panelGlassSettings(), next, false, 0), "real playback edit");
            world.setBlock(MARK.east(ticks == 80 ? 1 : 2), Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        }
        if (ticks == 140) System.out.println("[vandorlabs][diagonal-glass-terrain-player] server PASS static/animated/static publication");
    }

    private static void need(boolean yes, String message) {
        if (!yes) throw new AssertionError("Native diagonal glass terrain " + message);
    }

    @EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
    public static final class Client {
        private static int stage, readyFrames, layers;
        @SubscribeEvent public static void frame(RenderFrameEvent.Post event) {
            if (!enabled()) return;
            var client = Minecraft.getInstance();
            if (client.level == null || client.player == null || client.screen != null || client.getOverlay() != null
                    || !client.player.isSpectator() || !client.level.getBlockState(MARK).is(Blocks.EMERALD_BLOCK)) return;
            client.options.hideGui = true;
            if (stage == 0) {
                if (++readyFrames < 25 || !ready(client)) return;
                measure(client);
                picture(client, "diagonal-glass-terrain.png");
                stage = 1;
            }
            if (stage == 1 && client.level.getBlockState(MARK.east()).is(Blocks.GOLD_BLOCK)) {
                if (!published(client, 2) || !settled(client, CASES.get(3), false)) return;
                verify(client, CASES.get(3), false);
                stage = 2;
            }
            if (stage == 2 && client.level.getBlockState(MARK.east(2)).is(Blocks.GOLD_BLOCK)) {
                if (!published(client, 1) || !settled(client, CASES.get(3), !baseline())) return;
                verify(client, CASES.get(3), !baseline());
                stage = 3;
                System.out.println("[vandorlabs][diagonal-glass-terrain-player] client PASS layers=" + layers
                        + " exact section models/opaque and translucent layers/interaction fallback/playback changes");
                client.stop();
            }
        }

        private static boolean ready(Minecraft client) {
            for (var wall : CASES) {
                if (!(client.level.getBlockEntity(wall.position()) instanceof NativeWallEntity owner)) return false;
                if (owner.wallAppearance().glass().tint != wall.tint || !settled(client, wall, !baseline() && wall.baked())) return false;
            }
            return published(client, 1);
        }

        private static boolean settled(Minecraft client, Case item, boolean expected) {
            var owner = (NativeWallEntity) client.level.getBlockEntity(item.position());
            return NativeDiagonalGlassTerrain.baked(owner) == expected;
        }

        private static boolean published(Minecraft client, int playback) {
            return client.level.getBlockEntity(CASES.get(3).position()) instanceof NativeWallEntity wall
                    && wall.panelPlayback().mode() == playback;
        }

        private static void measure(Minecraft client) {
            for(int layout : new int[]{TextureLayoutMode.TILE,TextureLayoutMode.FIT}){
                var wall=(NativeWallEntity)client.level.getBlockEntity(ROOT.offset(layout+2,2,0));
                var model=client.getBlockRenderer().getBlockModel(wall.getBlockState());
                var quads=model.getQuads(wall.getBlockState(),null,RandomSource.create(0),wall.getModelData(),RenderType.cutout());
                need(wall.wallAppearance().chunkBody() && wall.appearance().housing().layout==layout && !quads.isEmpty(),
                        "installed custom-layout diagonal wall emits its terrain mesh");
            }
            for (var wall : CASES) verify(client, wall, !baseline() && wall.baked());
        }

        private static void verify(Minecraft client, Case item, boolean baked) {
            var owner = (NativeWallEntity) client.level.getBlockEntity(item.position());
            var state = owner.getBlockState();
            var model = client.getBlockRenderer().getBlockModel(state);
            var random = RandomSource.create(42);
            var data = owner.getModelData();
            var active = model.getRenderTypes(state, random, data);
            var paneLayer = item.tint == GlassTextures.OPAQUE ? RenderType.solid() : RenderType.translucent();
            var pane = model.getQuads(state, null, random, data, paneLayer);
            var rails = model.getQuads(state, null, random, data, RenderType.cutout());
            need(baked == (!pane.isEmpty() && !rails.isEmpty() && active.contains(paneLayer)),
                    "wrong mesh owner at " + item.position() + " baked=" + baked);
            var renderer = client.getBlockEntityRenderDispatcher().getRenderer(owner);
            need(renderer != null && renderer.shouldRender(owner, Vec3.atCenterOf(item.position())) != baked,
                    "wrong tile renderer at " + item.position());
            if (!baked) return;
            layers += 2;
            var alpha = pane.getFirst().getVertices()[3] >>> 24;
            int expected = (int) (com.vandorlabs.render.GlassRenderPolicy.opacity(item.media ? 0 : -1, item.tint) * 255);
            need(alpha == expected, "texture and vertex opacity split: " + alpha + " != " + expected);
            var direct = NativePanelPlaybackRenderer.currentBake().paneProjection(owner.wallAppearance()).quads();
            need(pane.size() == direct.size(), "pane retained the emitted slope tessellation");
            for (int q = 0; q < pane.size(); q++) for (int v = 0; v < 4; v++) {
                int at = v * 8;
                for (int component : new int[]{0, 1, 2, 3, 7}) need(
                        pane.get(q).getVertices()[at + component] == direct.get(q).getVertices()[at + component],
                        "terrain changed baked position, color or normal");
            }
        }

        private static void picture(Minecraft client, String file) {
            try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
                image.writeToFile(client.gameDirectory.toPath().resolve(file));
            } catch (IOException error) {
                throw new IllegalStateException("Cannot capture Diagonal Glass", error);
            }
        }
    }
}
