package dev.dbenton.tasplayback.core.audio;

import dev.dbenton.tasplayback.core.event.EventRecord;
import dev.dbenton.tasplayback.core.frame.FrameRecord;
import dev.dbenton.tasplayback.core.sound.SoundEvent;
import dev.dbenton.tasplayback.core.timeline.PlaybackClock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the recorded SOUNDS stream into {@link ScheduledSound}s on the output timeline of a
 * {@link PlaybackClock}, and the recorded camera frames into the matching {@link ListenerTrack}
 * (PLAN.md §6.4).
 *
 * <p>The events must already be on the canonical timeline (see {@code Resolution.filter}). Volume and
 * pitch are clamped the way every supported sound engine clamps them (volume to [0, 1], pitch to
 * [0.5, 2]). A looping sound with a start delay is looped by the game itself, which plays it again after
 * each pass; each pass is its own PLAY in the recording, so such sounds are scheduled without looping.
 */
public final class SoundSchedule {
    /** Decoded audio for a recorded sound path ("minecraft:mob/cow/say1"), or null when it is unavailable. */
    public interface PcmSource {
        PcmBuffer load(String soundPath);
    }

    /** Volume multiplier for a sound category ("master" is applied separately by the caller if wanted). */
    public interface CategoryGain {
        float gain(String category);

        CategoryGain UNITY = new CategoryGain() {
            @Override public float gain(String category) { return 1f; }
        };
    }

    public final List<ScheduledSound> sounds = new ArrayList<>();
    /** Sound paths that could not be loaded, with how often each was skipped. */
    public final Map<String, Integer> missing = new LinkedHashMap<>();
    public int plays, updates, stops;

    private SoundSchedule() {}

    public static float clampVolume(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    public static float clampPitch(float p) { return p < 0.5f ? 0.5f : (p > 2f ? 2f : p); }

    /** True when the sound engine loops this sound in the audio device (not by replaying it). */
    public static boolean loopsInDevice(SoundEvent play) { return play.looping && play.delayTicks <= 0; }

    public static SoundSchedule build(List<EventRecord> canonicalSoundEvents, PlaybackClock clock, int sampleRate,
                                      PcmSource pcm, CategoryGain categories) {
        SoundSchedule out = new SoundSchedule();
        Map<Long, ScheduledSound> live = new HashMap<>();
        Map<String, PcmBuffer> cache = new HashMap<>();
        for (EventRecord r : canonicalSoundEvents) {
            SoundEvent e = SoundEvent.from(r);
            long sample = OfflineMixer.toSample(clock.timeOf(r.key), sampleRate);
            switch (e.type) {
                case SoundEvent.PLAY: {
                    out.plays++;
                    PcmBuffer buf;
                    if (cache.containsKey(e.soundPath)) {
                        buf = cache.get(e.soundPath);
                    } else {
                        buf = pcm.load(e.soundPath);
                        cache.put(e.soundPath, buf);
                    }
                    if (buf == null) {
                        Integer n = out.missing.get(e.soundPath);
                        out.missing.put(e.soundPath, n == null ? 1 : n + 1);
                        live.remove(e.instanceId);
                        break;
                    }
                    ScheduledSound s = new ScheduledSound(buf, sample).at(e.x, e.y, e.z, e.relative);
                    s.looping = loopsInDevice(e);
                    s.volume = clampVolume(e.volume);
                    s.pitch = clampPitch(e.pitch);
                    s.attenuated = e.attenuation == SoundEvent.ATTENUATION_LINEAR;
                    s.maxDistance = e.attenuationDistance;
                    s.gainMultiplier = categories.gain(e.category);
                    out.sounds.add(s);
                    live.put(e.instanceId, s);
                    break;
                }
                case SoundEvent.UPDATE: {
                    ScheduledSound s = live.get(e.instanceId);
                    if (s == null) break;
                    out.updates++;
                    s.addUpdate(new ScheduledSound.Update(Math.max(sample, s.startSample), clampVolume(e.volume),
                            clampPitch(e.pitch), e.x, e.y, e.z));
                    break;
                }
                case SoundEvent.STOP: {
                    ScheduledSound s = live.remove(e.instanceId);
                    if (s == null) break;
                    out.stops++;
                    if (s.stopSample < 0) s.stopSample = Math.max(sample, s.startSample);
                    break;
                }
                case SoundEvent.STOP_ALL:
                    for (ScheduledSound s : live.values()) if (s.stopSample < 0) s.stopSample = Math.max(sample, s.startSample);
                    live.clear();
                    break;
                default:
                    break;
            }
        }
        return out;
    }

    /** Adds every scheduled sound to {@code mixer} (which must not have rendered anything yet). */
    public void addTo(OfflineMixer mixer) {
        for (ScheduledSound s : sounds) mixer.add(s);
    }

    /**
     * The listener follows the recorded camera: the pose of the last canonical frame shown at each output
     * sample (no interpolation, matching what live playback hands to the sound engine once per frame).
     */
    public static ListenerTrack listener(final List<FrameRecord> canonicalFrames, final PlaybackClock clock, final int sampleRate) {
        final int n = canonicalFrames.size();
        final long[] start = new long[n];
        final ListenerPose[] pose = new ListenerPose[n];
        for (int i = 0; i < n; i++) {
            FrameRecord f = canonicalFrames.get(i);
            start[i] = OfflineMixer.toSample(clock.frameTime(i), sampleRate);
            pose[i] = new ListenerPose(f.eyeX, f.eyeY, f.eyeZ, f.yaw, f.pitch);
        }
        return new ListenerTrack() {
            @Override public ListenerPose poseAt(long sample) {
                int lo = 0, hi = n - 1, ans = 0;
                while (lo <= hi) {
                    int mid = (lo + hi) >>> 1;
                    if (start[mid] <= sample) { ans = mid; lo = mid + 1; } else hi = mid - 1;
                }
                return n == 0 ? ListenerPose.ORIGIN : pose[ans];
            }
        };
    }
}
