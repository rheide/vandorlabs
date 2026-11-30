package com.vandorlabs.neoforge.builders.client;

import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.drives.MaxwellSoundSynth;
import com.vandorlabs.neoforge.builders.NativeBuilderBindings;
import com.vandorlabs.neoforge.builders.NativeBuilderEntity;
import com.vandorlabs.neoforge.builders.NativeDriveSettings.Engine;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Mixes the nearest four active Maxwell engines through Minecraft's positional streaming sources. */
@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeMaxwellSound {
    private static final ResourceLocation ID = ResourceLocation.parse("vandorlabs:maxwell_engine");
    private static final int MAX_VOICES = 4;
    private static final double SEARCH_RADIUS = MaxwellSoundSynth.fadeDistance(java.util.Arrays.stream(MaxwellEngine.widths()).max().orElseThrow());
    private static final Set<NativeBuilderEntity> PLACED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<Object, Voice> VOICES = new HashMap<>();
    private static net.minecraft.client.multiplayer.ClientLevel level;

    private record Carried(NativeGroundVehicle craft, BlockPos core) {}
    private record Candidate(Object key, Engine settings, int width, Vec3 position, double level, double distance, boolean preview) {}
    private record Parameters(int tone, int rumble, double level) {}

    static void track(NativeBuilderEntity tile) { PLACED.add(tile); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!NativeBuilderBindings.enabled()) return;
        var mc = Minecraft.getInstance();
        var sounds = mc.getSoundManager();
        if (level != mc.level || mc.isPaused() || mc.getCameraEntity() == null
                || mc.options.getSoundSourceVolume(SoundSource.BLOCKS) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) {
            for (var voice : VOICES.values()) sounds.stop(voice);
            VOICES.clear();
            PLACED.clear();
            level = mc.level;
            return;
        }
        if (level == null) return;

        var listener = mc.gameRenderer.getMainCamera().isInitialized() ? mc.gameRenderer.getMainCamera().getPosition()
                : mc.getCameraEntity().getEyePosition();
        var screen = mc.screen instanceof NativeDriveScreen drive ? drive : null;
        var previewSettings = screen == null ? null : screen.previewSettings();
        Object preview = null;
        if (previewSettings != null) {
            var menu = screen.getMenu();
            preview = menu.craft() == null ? menu.tile : new Carried(menu.craft(), menu.root());
        }

        var candidates = new ArrayList<Candidate>();
        for (var tile : PLACED) {
            if (tile.getLevel() != level || tile.isRemoved()) continue;
            var layout = tile.layout();
            var pos = tile.getBlockPos();
            var center = new Vec3(pos.getX() - layout.pivotX() + layout.extentX() * .5, pos.getY() + layout.height * .5,
                    pos.getZ() - layout.pivotZ() + layout.extentZ() * .5);
            var settings = tile.driveSettings();
            consider(candidates, listener, tile, settings.engine(), layout.width, center,
                    MaxwellSoundSynth.engineLevel(tile.driveLevel(), tile.maxwellFuel() > 0, settings.redstone()), preview, previewSettings);
        }
        PLACED.clear();
        for (var craft : level.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(listener, listener).inflate(SEARCH_RADIUS))) {
            var visual = craft.visual();
            if (!craft.admitted() || visual == null) continue;
            for (var engine : visual.maxwellEngines()) {
                var settings = craft.maxwellSettings(engine.core());
                int gauge = Math.max(0, craft.maxwellGauge(engine.core()));
                var position = craft.position().add(craft.rotateLocalDirection(engine.center(), craft.getYRot(), craft.hullPitch()));
                consider(candidates, listener, new Carried(craft, engine.core()), settings.engine(), engine.width(), position,
                        MaxwellSoundSynth.engineLevel(gauge & 15, gauge >>> 4 > 0, settings.redstone()), preview, previewSettings);
            }
        }
        candidates.sort(Comparator.comparing(Candidate::preview).reversed().thenComparingDouble(Candidate::distance));
        var kept = new HashSet<Object>();
        for (int i = 0; i < candidates.size() && i < MAX_VOICES; i++) {
            var candidate = candidates.get(i);
            var current = VOICES.get(candidate.key);
            if (current != null && (!current.matches(candidate) || !sounds.isActive(current))) {
                sounds.stop(current);
                VOICES.remove(candidate.key);
                current = null;
            }
            if (candidate.level == 0 && (current == null || current.stream.finished())) continue;
            kept.add(candidate.key);
            if (current == null) {
                current = new Voice(candidate);
                VOICES.put(candidate.key, current);
                sounds.play(current);
            } else current.update(candidate);
        }
        VOICES.entrySet().removeIf(entry -> {
            if (kept.contains(entry.getKey())) return false;
            sounds.stop(entry.getValue());
            return true;
        });
    }

    private static void consider(ArrayList<Candidate> candidates, Vec3 listener, Object key, Engine settings, int width, Vec3 position,
                                 double level, Object preview, Engine previewSettings) {
        boolean listening = key.equals(preview);
        if (listening) {
            settings = previewSettings;
            position = Vec3.ZERO;
            level = 1;
        }
        if (settings.sound() == MaxwellSoundSynth.OFF || settings.volume() == 0 || level == 0 && !VOICES.containsKey(key)) return;
        double distance = listening ? 0 : listener.distanceToSqr(position);
        double radius = MaxwellSoundSynth.fadeDistance(width);
        if (distance < radius * radius) candidates.add(new Candidate(key, settings, width, position, level, distance, listening));
    }

    private static final class Voice extends AbstractTickableSoundInstance {
        private final EngineStream stream;
        private final int width, variant;
        private final WeighedSoundEvents event = new WeighedSoundEvents(ID, null);

        Voice(Candidate candidate) {
            super(SoundEvent.createVariableRangeEvent(ID), SoundSource.BLOCKS, RandomSource.create());
            width = candidate.width;
            variant = candidate.settings.sound();
            relative = candidate.preview;
            attenuation = relative ? Attenuation.NONE : Attenuation.LINEAR;
            var unity = ConstantFloat.of(1);
            sound = new Sound(ID, unity, unity, 1, Sound.Type.FILE, true, false, (int) MaxwellSoundSynth.fadeDistance(width));
            event.addSound(sound);
            stream = new EngineStream(variant, width, random.nextLong());
            update(candidate);
        }

        boolean matches(Candidate candidate) {
            return width == candidate.width && variant == candidate.settings.sound() && relative == candidate.preview;
        }

        void update(Candidate candidate) {
            var settings = candidate.settings;
            stream.parameters = new Parameters(settings.tone(), settings.rumble(), candidate.level);
            volume = (float) Math.min(1, Math.sqrt(settings.volume() / 15D) * MaxwellSoundSynth.sizeGain(width));
            x = candidate.position.x;
            y = candidate.position.y;
            z = candidate.position.z;
        }

        @Override public WeighedSoundEvents resolve(SoundManager manager) { return event; }
        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.completedFuture(stream);
        }
        @Override public void tick() {}
    }

    /** Minecraft queues four buffers. A short chunk keeps live controls responsive at a 200 ms lead. */
    private static final class EngineStream implements AudioStream {
        private static final int CHUNK_BYTES = 2 * (int) (MaxwellSoundSynth.RATE / 20);
        private static final AudioFormat FORMAT = new AudioFormat(MaxwellSoundSynth.RATE, 16, 1, true, false);
        private final ByteBuffer pcm = ByteBuffer.allocateDirect(CHUNK_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        private final MaxwellSoundSynth synth;
        private volatile Parameters parameters;
        private volatile long silentAt;

        EngineStream(int variant, int width, long seed) { synth = new MaxwellSoundSynth(variant, width, seed); }

        boolean finished() { return silentAt != 0 && System.nanoTime() - silentAt >= 200_000_000; }

        @Override public AudioFormat getFormat() { return FORMAT; }
        @Override public ByteBuffer read(int bytes) {
            var current = parameters;
            synth.shape(current.tone, current.rumble);
            synth.throttle(current.level);
            pcm.clear();
            pcm.limit(Math.min(CHUNK_BYTES, bytes) & ~1);
            while (pcm.hasRemaining()) pcm.putShort((short) Math.round(synth.next() * 32767));
            if (!synth.silent()) silentAt = 0;
            else if (silentAt == 0) silentAt = System.nanoTime();
            return pcm.flip();
        }
        @Override public void close() {}
    }

    private NativeMaxwellSound() {}
}
