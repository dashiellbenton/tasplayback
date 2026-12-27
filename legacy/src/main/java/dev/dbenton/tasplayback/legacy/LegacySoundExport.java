package dev.dbenton.tasplayback.legacy;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.Page;
import com.jcraft.jogg.StreamState;
import com.jcraft.jogg.SyncState;
import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;
import dev.dbenton.tasplayback.core.audio.DistanceModel;
import dev.dbenton.tasplayback.core.audio.PcmBuffer;
import dev.dbenton.tasplayback.core.audio.RecordingMix;
import dev.dbenton.tasplayback.core.audio.SoundSchedule;
import dev.dbenton.tasplayback.core.format.TaspArchive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.Sound;
import net.minecraft.util.SoundCategory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Offline sound track of a recording on 1.12.2. The OGGs come from the game's resource manager and are
 * decoded with the JOrbis library the game ships for paulscode. Category volumes are the viewer's current
 * settings, as in live playback.
 */
final class LegacySoundExport {
    /** paulscode's linear attenuation: gain 1 - distance / attenuationDistance, clamped to [0, 1]. */
    static final DistanceModel DISTANCE = new DistanceModel(0, 1, true);

    private LegacySoundExport() {}

    static PcmBuffer load(Minecraft mc, String soundPath) {
        Sound sound = new Sound(soundPath, 1f, 1f, 1, Sound.Type.FILE, false);
        try (InputStream in = mc.getResourceManager().getResource(sound.getSoundAsOggLocation()).getInputStream()) {
            return decode(in);
        } catch (IOException | RuntimeException e) {
            TASPlaybackLegacy.LOGGER.warn("Sound export: cannot load {}: {}", soundPath, e.toString());
            return null;
        }
    }

    /** Decodes a single-stream Ogg Vorbis file to interleaved floats. */
    static PcmBuffer decode(InputStream in) throws IOException {
        SyncState sync = new SyncState();
        StreamState stream = new StreamState();
        Page page = new Page();
        Packet packet = new Packet();
        Info info = new Info();
        Comment comment = new Comment();
        DspState dsp = new DspState();
        Block block = new Block(dsp);
        sync.init();
        info.init();
        comment.init();
        float[][][] pcm = new float[1][][];
        int[] index = null;
        float[] out = new float[1 << 16];
        int size = 0, headers = 0;
        boolean eos = false;
        while (!eos) {
            int off = sync.buffer(4096);
            int n = in.read(sync.data, off, 4096);
            if (n <= 0) break;
            sync.wrote(n);
            while (!eos && sync.pageout(page) == 1) {
                if (headers == 0) stream.init(page.serialno());
                stream.pagein(page);
                int r;
                while ((r = stream.packetout(packet)) != 0) {
                    if (r < 0) continue; // a gap in the stream
                    if (headers < 3) {
                        if (info.synthesis_headerin(comment, packet) < 0) throw new IOException("not a Vorbis stream");
                        if (++headers == 3) {
                            dsp.synthesis_init(info);
                            block.init(dsp);
                            index = new int[info.channels];
                        }
                        continue;
                    }
                    if (block.synthesis(packet) == 0) dsp.synthesis_blockin(block);
                    int samples;
                    while ((samples = dsp.synthesis_pcmout(pcm, index)) > 0) {
                        int ch = info.channels;
                        if (size + samples * ch > out.length) out = Arrays.copyOf(out, Math.max(out.length * 2, size + samples * ch));
                        for (int i = 0; i < samples; i++) {
                            for (int c = 0; c < ch; c++) out[size++] = pcm[0][c][index[c] + i];
                        }
                        dsp.synthesis_read(samples);
                    }
                }
                if (page.eos() != 0) eos = true;
            }
        }
        sync.clear();
        if (headers < 3) throw new IOException("incomplete Vorbis headers");
        if (info.channels != 1 && info.channels != 2) throw new IOException(info.channels + " channels");
        return new PcmBuffer(info.rate, info.channels, Arrays.copyOf(out, size));
    }

    /** paulscode applies the master volume to everything; the manager multiplies in the category volume. */
    static float gain(Minecraft mc, String category) {
        SoundCategory c = SoundCategory.getByName(category);
        float master = mc.gameSettings.getSoundLevel(SoundCategory.MASTER);
        return c == null || c == SoundCategory.MASTER ? master : master * mc.gameSettings.getSoundLevel(c);
    }

    /** Writes {@code <recording>.wav} (game time), or {@code <recording>.wall.wav} on the recorded wall clock. */
    static Path export(Minecraft mc, Path recording, boolean wallClock) throws IOException {
        String name = recording.getFileName().toString().replaceFirst("\\.tasp$", "");
        Path out = recording.resolveSibling(name + (wallClock ? ".wall.wav" : ".wav"));
        long t0 = System.nanoTime();
        SoundSchedule s = RecordingMix.renderWav(TaspArchive.open(recording), p -> load(mc, p), c -> gain(mc, c), DISTANCE, out, 2.0, wallClock,
                !wallClock && Boolean.getBoolean("tasplayback.exportSyncTest"));
        TASPlaybackLegacy.LOGGER.info("Sound export: {} plays, {} updates, {} stops, {} missing -> {} ({} ms)", s.plays, s.updates,
                s.stops, s.missing, out, (System.nanoTime() - t0) / 1_000_000);
        return out;
    }
}
