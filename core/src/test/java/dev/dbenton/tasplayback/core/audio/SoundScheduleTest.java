package dev.dbenton.tasplayback.core.audio;

import dev.dbenton.tasplayback.core.event.EventRecord;
import dev.dbenton.tasplayback.core.frame.FrameRecord;
import dev.dbenton.tasplayback.core.sound.SoundEvent;
import dev.dbenton.tasplayback.core.time.TimeKey;
import dev.dbenton.tasplayback.core.timeline.PlaybackClock;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SoundScheduleTest {
    static final int RATE = 48000;

    /** 60 fps frames at 20 TPS: 3 frames per tick. */
    static List<TimeKey> keys(int frames) {
        List<TimeKey> k = new ArrayList<>();
        for (int n = 0; n < frames; n++) k.add(new TimeKey(0, n / 3, (n % 3) / 3f, n));
        return k;
    }

    static PcmBuffer impulse() {
        float[] d = new float[4800];
        d[0] = 1f;
        return new PcmBuffer(RATE, 1, d);
    }

    static SoundEvent play(long id, String path, boolean looping, int delay) {
        SoundEvent e = SoundEvent.play(id, "minecraft:test", path, "blocks", 2f, 3f, 0, 0, 0, true);
        e.looping = looping;
        e.delayTicks = delay;
        return e;
    }

    @Test
    void tickSoundLandsOnItsTickAndParametersAreClamped() {
        List<TimeKey> keys = keys(120);
        PlaybackClock clock = PlaybackClock.realTime(keys);
        List<EventRecord> ev = new ArrayList<>();
        // played during tick 10 (partial 0), recorded next to frame 30
        ev.add(play(1, "minecraft:a", false, 0).toRecord(new TimeKey(0, 10, 0f, 30)));
        SoundSchedule s = SoundSchedule.build(ev, clock, RATE, p -> impulse(), SoundSchedule.CategoryGain.UNITY);
        assertEquals(1, s.sounds.size());
        ScheduledSound a = s.sounds.get(0);
        assertEquals(Math.round(10 / 20.0 * RATE), a.startSample);
        assertEquals(1f, a.volume);
        assertEquals(2f, a.pitch);
    }

    @Test
    void stopUpdateAndStopAll() {
        List<TimeKey> keys = keys(120);
        PlaybackClock clock = PlaybackClock.realTime(keys);
        List<EventRecord> ev = new ArrayList<>();
        ev.add(play(1, "minecraft:a", true, 0).toRecord(new TimeKey(0, 1, 0f, 3)));
        ev.add(play(2, "minecraft:b", true, 20).toRecord(new TimeKey(0, 1, 0f, 3)));
        ev.add(play(3, "minecraft:c", true, 0).toRecord(new TimeKey(0, 2, 0f, 6)));
        ev.add(SoundEvent.update(1, 0.5f, 1f, 4, 5, 6).toRecord(new TimeKey(0, 3, 0f, 9)));
        ev.add(SoundEvent.stop(1).toRecord(new TimeKey(0, 5, 0f, 15)));
        ev.add(SoundEvent.update(1, 0.25f, 1f, 0, 0, 0).toRecord(new TimeKey(0, 6, 0f, 18))); // after stop: ignored
        ev.add(SoundEvent.stopAll().toRecord(new TimeKey(0, 8, 0f, 24)));
        SoundSchedule s = SoundSchedule.build(ev, clock, RATE, p -> impulse(), SoundSchedule.CategoryGain.UNITY);
        assertEquals(3, s.sounds.size());
        ScheduledSound a = s.sounds.get(0), b = s.sounds.get(1), c = s.sounds.get(2);
        assertTrue(a.looping);
        assertFalse(b.looping, "delayed loops are re-played by the game, not looped by the device");
        assertEquals(1, a.updates.size());
        assertEquals(Math.round(3 / 20.0 * RATE), a.updates.get(0).sample);
        assertEquals(Math.round(5 / 20.0 * RATE), a.stopSample);
        assertEquals(Math.round(8 / 20.0 * RATE), b.stopSample);
        assertEquals(Math.round(8 / 20.0 * RATE), c.stopSample);
        assertEquals(1, s.updates);
    }

    @Test
    void missingSoundsAreCountedAndCategoryGainApplied() {
        PlaybackClock clock = PlaybackClock.realTime(keys(30));
        List<EventRecord> ev = new ArrayList<>();
        ev.add(play(1, "minecraft:missing", false, 0).toRecord(new TimeKey(0, 1, 0f, 3)));
        ev.add(play(2, "minecraft:missing", false, 0).toRecord(new TimeKey(0, 2, 0f, 6)));
        ev.add(play(3, "minecraft:ok", false, 0).toRecord(new TimeKey(0, 2, 0f, 6)));
        int[] loads = new int[1];
        SoundSchedule s = SoundSchedule.build(ev, clock, RATE, p -> { loads[0]++; return p.endsWith("ok") ? impulse() : null; },
                cat -> cat.equals("blocks") ? 0.5f : 1f);
        assertEquals(1, s.sounds.size());
        assertEquals(2, loads[0], "each path is loaded once");
        assertEquals(Integer.valueOf(2), s.missing.get("minecraft:missing"));
        assertEquals(0.5f, s.sounds.get(0).gainMultiplier);
    }

    @Test
    void scheduledSoundsMixAtTheirSamples() {
        List<TimeKey> keys = keys(120);
        PlaybackClock clock = PlaybackClock.realTime(keys);
        List<EventRecord> ev = new ArrayList<>();
        SoundEvent e = play(1, "minecraft:a", false, 0);
        e.volume = 1f; e.pitch = 1f;
        ev.add(e.toRecord(new TimeKey(0, 7, 0f, 21)));
        List<FrameRecord> frames = new ArrayList<>();
        for (TimeKey k : keys) { FrameRecord f = new FrameRecord(); f.key = k; frames.add(f); }
        SoundSchedule s = SoundSchedule.build(ev, clock, RATE, p -> impulse(), SoundSchedule.CategoryGain.UNITY);
        OfflineMixer m = new OfflineMixer(RATE, SoundSchedule.listener(frames, clock, RATE), DistanceModel.MINECRAFT_LINEAR);
        s.addTo(m);
        float[] out = m.render(RATE);
        assertEquals(Math.round(7 / 20.0 * RATE), OfflineMixerTest.firstNonZero(out));
    }

    @Test
    void listenerFollowsFrames() {
        List<TimeKey> keys = keys(6);
        PlaybackClock clock = PlaybackClock.realTime(keys);
        List<FrameRecord> frames = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            FrameRecord f = new FrameRecord();
            f.key = keys.get(i);
            f.eyeX = i;
            frames.add(f);
        }
        ListenerTrack t = SoundSchedule.listener(frames, clock, RATE);
        assertEquals(0, t.poseAt(0).x);
        long f3 = Math.round(clock.frameTime(3) * RATE);
        assertEquals(2, t.poseAt(f3 - 1).x);
        assertEquals(3, t.poseAt(f3).x);
        assertEquals(5, t.poseAt(10 * RATE).x);
    }
}
