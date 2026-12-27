package dev.dbenton.tasplayback.fabric.mc12111;

import dev.dbenton.tasplayback.core.audio.DistanceModel;
import dev.dbenton.tasplayback.core.audio.PcmBuffer;
import dev.dbenton.tasplayback.core.audio.RecordingMix;
import dev.dbenton.tasplayback.core.audio.SoundSchedule;
import dev.dbenton.tasplayback.core.format.TaspArchive;
import dev.dbenton.tasplayback.fabric.TASPlaybackFabric;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * Offline sound track of a recording (the audio half of the M5 exporter). The OGGs come from the game's
 * resource manager, so the selected resource packs apply, and are decoded with the game's own decoder.
 * Category volumes are the viewer's current settings, as in live playback.
 */
final class SoundExport {
    /** 1.21.11 sets AL_LINEAR_DISTANCE_CLAMPED, reference distance 0, rolloff 1 per source (Channel.linearAttenuation). */
    static final DistanceModel DISTANCE = new DistanceModel(0, 1, true);

    private SoundExport() {}

    static PcmBuffer load(Minecraft mc, String soundPath) {
        Identifier file = Sound.SOUND_LISTER.idToFile(Identifier.parse(soundPath));
        try (InputStream in = mc.getResourceManager().open(file); JOrbisAudioStream s = new JOrbisAudioStream(in)) {
            FloatArrayList data = new FloatArrayList();
            while (s.readChunk(v -> data.add(v))) { }
            return new PcmBuffer((int) s.getFormat().getSampleRate(), s.getFormat().getChannels(), data.toFloatArray());
        } catch (IOException | RuntimeException e) {
            TASPlaybackFabric.LOGGER.warn("Sound export: cannot load {}: {}", soundPath, e.toString());
            return null;
        }
    }

    /** Writes {@code <recording>.wav} (game time), or {@code <recording>.wall.wav} on the recorded wall clock. */
    static Path export(Minecraft mc, Path recording, boolean wallClock) throws IOException {
        String name = recording.getFileName().toString().replaceFirst("\\.tasp$", "");
        Path out = recording.resolveSibling(name + (wallClock ? ".wall.wav" : ".wav"));
        long t0 = System.nanoTime();
        SoundSchedule s = RecordingMix.renderWav(TaspArchive.open(recording), p -> load(mc, p),
                c -> mc.options.getFinalSoundSourceVolume(ReplaySound.source(c)), DISTANCE, out, 2.0, wallClock,
                !wallClock && Boolean.getBoolean("tasplayback.exportSyncTest"));
        TASPlaybackFabric.LOGGER.info("Sound export: {} plays, {} updates, {} stops, {} missing -> {} ({} ms)", s.plays, s.updates,
                s.stops, s.missing, out, (System.nanoTime() - t0) / 1_000_000);
        return out;
    }
}
