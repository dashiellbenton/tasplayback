package dev.dbenton.tasplayback.core.audio;

import dev.dbenton.tasplayback.core.branch.CanonicalResolver;
import dev.dbenton.tasplayback.core.event.EventCodec;
import dev.dbenton.tasplayback.core.event.EventRecord;
import dev.dbenton.tasplayback.core.format.StreamId;
import dev.dbenton.tasplayback.core.format.TaspArchive;
import dev.dbenton.tasplayback.core.frame.FrameCodec;
import dev.dbenton.tasplayback.core.frame.FrameRecord;
import dev.dbenton.tasplayback.core.time.TimeKey;
import dev.dbenton.tasplayback.core.timeline.PlaybackClock;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline sound track of a whole recording: the canonical sound events scheduled on the real-time
 * {@link PlaybackClock} (20 TPS, frozen spans collapsed), mixed at 48 kHz and written as a WAV file.
 * Sample 0 is the first canonical frame, so the file lines up with a video of the same clock.
 */
public final class RecordingMix {
    private RecordingMix() {}

    /**
     * @param wallClock false: the export timeline (game time at 20 TPS, frozen spans collapsed); true: the recorded
     *                  wall-clock time of each frame, to compare against what the game played while recording
     */
    public static SoundSchedule renderWav(TaspArchive.Recording rec, SoundSchedule.PcmSource pcm, SoundSchedule.CategoryGain gain,
                                          DistanceModel distance, Path out, double tailSeconds, boolean wallClock) throws IOException {
        CanonicalResolver.Resolution res = CanonicalResolver.resolve(rec.segments);
        List<FrameRecord> frames = res.filter(rec.stream(StreamId.FRAMES).decodeAll(new FrameCodec()), f -> f.key);
        List<TimeKey> keys = new ArrayList<>(frames.size());
        long[] wall = new long[frames.size()];
        for (int i = 0; i < frames.size(); i++) { keys.add(frames.get(i).key); wall[i] = frames.get(i).wallNanos; }
        PlaybackClock clock = wallClock ? PlaybackClock.wallClock(keys, wall) : PlaybackClock.realTime(keys);
        List<EventRecord> events = res.filter(rec.stream(StreamId.SOUNDS).decodeAll(new EventCodec()), e -> e.key);
        int rate = OfflineMixer.DEFAULT_RATE;
        SoundSchedule schedule = SoundSchedule.build(events, clock, rate, pcm, gain);
        OfflineMixer mixer = new OfflineMixer(rate, SoundSchedule.listener(frames, clock, rate), distance);
        schedule.addTo(mixer);
        long total = OfflineMixer.toSample(clock.duration() + tailSeconds, rate);
        float[] buf = new float[4096 * 2];
        try (WavWriter w = new WavWriter(out, rate, 2, WavWriter.Format.PCM16)) {
            for (long done = 0; done < total; ) {
                int n = (int) Math.min(4096, total - done);
                mixer.renderNext(buf, n);
                w.write(buf, n);
                done += n;
            }
        }
        return schedule;
    }
}
