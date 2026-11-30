package dev.dbenton.tasplayback.fabric.mc1165;

import dev.dbenton.tasplayback.core.audio.DistanceModel;
import dev.dbenton.tasplayback.core.audio.PcmBuffer;
import dev.dbenton.tasplayback.core.audio.RecordingMix;
import dev.dbenton.tasplayback.core.audio.SoundSchedule;
import dev.dbenton.tasplayback.core.format.TaspArchive;
import dev.dbenton.tasplayback.fabric.TASPlaybackFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import com.mojang.blaze3d.audio.OggAudioStream;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * Offline sound track of a recording (the audio half of the M5 exporter). The OGGs come from the game's
 * resource manager, so the selected resource packs apply, and are decoded with the game's own decoder.
 * Category volumes are the viewer's current settings, as in live playback.
 */
final class SoundExport {
    /** 1.20.1 sets AL_LINEAR_DISTANCE_CLAMPED, reference distance 0, rolloff 1 per source (Channel.linearAttenuation). */
    static final DistanceModel DISTANCE = new DistanceModel(0, 1, true);

    private SoundExport() {}

    static PcmBuffer load(Minecraft mc, String soundPath) {
        ResourceLocation file = new Sound(soundPath, 1f, 1f, 1, Sound.Type.FILE, false, false, 16).getPath();
        try (InputStream in = mc.getResourceManager().getResource(file).getInputStream(); OggAudioStream s = new OggAudioStream(in)) {
            java.nio.ShortBuffer pcm = s.readAll().order(java.nio.ByteOrder.nativeOrder()).asShortBuffer();
            float[] data = new float[pcm.remaining()];
            for (int i = 0; i < data.length; i++) data[i] = pcm.get(i) / 32768f;
            return new PcmBuffer((int) s.getFormat().getSampleRate(), s.getFormat().getChannels(), data);
        } catch (IOException | RuntimeException e) {
            TASPlaybackFabric.LOGGER.warn("Sound export: cannot load {}: {}", soundPath, e.toString());
            return null;
        }
    }

    /** Writes {@code <recording>.wav} (game time), or {@code <recording>.wall.wav} on the recorded wall clock. */
    /** 1.20.1 applies the master volume as listener gain and the category volume per source. */
    static float gain(Minecraft mc, String category) {
        net.minecraft.sounds.SoundSource s = ReplaySound.source(category);
        float master = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
        return s == net.minecraft.sounds.SoundSource.MASTER ? master : master * mc.options.getSoundSourceVolume(s);
    }

    static Path export(Minecraft mc, Path recording, boolean wallClock) throws IOException {
        String name = recording.getFileName().toString().replaceFirst("\\.tasp$", "");
        Path out = recording.resolveSibling(name + (wallClock ? ".wall.wav" : ".wav"));
        long t0 = System.nanoTime();
        SoundSchedule s = RecordingMix.renderWav(TaspArchive.open(recording), p -> load(mc, p),
                c -> gain(mc, c), DISTANCE, out, 2.0, wallClock,
                !wallClock && Boolean.getBoolean("tasplayback.exportSyncTest"));
        TASPlaybackFabric.LOGGER.info("Sound export: {} plays, {} updates, {} stops, {} missing -> {} ({} ms)", s.plays, s.updates,
                s.stops, s.missing, out, (System.nanoTime() - t0) / 1_000_000);
        return out;
    }
}
