package dev.dbenton.tasplayback.legacy;

import dev.dbenton.tasplayback.core.event.EventRecord;
import dev.dbenton.tasplayback.core.replay.SoundReport;
import dev.dbenton.tasplayback.core.sound.SoundEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;

import java.util.HashMap;
import java.util.Map;

/**
 * Live sound playback on 1.12.2: recorded PLAY/UPDATE/STOP events drive {@link LegacyReplaySound}s, and
 * every sound the replayed world tries to play itself is dropped (and noted in the {@link SoundReport}).
 */
final class LegacySoundReplay {
    private final Minecraft mc;
    private final Map<Long, LegacyReplaySound> playing = new HashMap<>();
    final SoundReport report = new SoundReport();
    long tick;
    private boolean paused;

    /** False during video export: the sound track comes from the offline mix, nothing plays live. */
    private final boolean audible;

    LegacySoundReplay(Minecraft mc, boolean audible) { this.mc = mc; this.audible = audible; }

    void apply(EventRecord r) {
        if (!audible) return;
        SoundEvent e = SoundEvent.from(r);
        switch (e.type) {
            case SoundEvent.PLAY: {
                LegacyReplaySound s = new LegacyReplaySound(e);
                mc.getSoundHandler().playSound(s);
                report.recordedPlay(r.key.tick, e.eventId, ((dev.dbenton.tasplayback.legacy.mixin.SoundManagerAccessor)
                        ((dev.dbenton.tasplayback.legacy.mixin.SoundHandlerAccessor) mc.getSoundHandler()).tasp$manager()).tasp$sources().containsKey(s));
                LegacyReplaySound old = playing.put(e.instanceId, s);
                if (old != null) mc.getSoundHandler().stopSound(old);
                break;
            }
            case SoundEvent.UPDATE: {
                LegacyReplaySound s = playing.get(e.instanceId);
                if (s != null) s.update(e);
                break;
            }
            case SoundEvent.STOP: {
                LegacyReplaySound s = playing.remove(e.instanceId);
                if (s != null) { s.stopped = true; mc.getSoundHandler().stopSound(s); }
                break;
            }
            case SoundEvent.STOP_ALL:
                stopAll();
                break;
            default:
                break;
        }
    }

    void onLiveSound(ISound instance) {
        report.liveSound(tick, instance.getSoundLocation().toString());
    }

    void setPaused(boolean p) {
        if (p == paused) return;
        paused = p;
        if (p) mc.getSoundHandler().pauseSounds();
        else mc.getSoundHandler().resumeSounds();
    }

    void stopAll() {
        for (LegacyReplaySound s : playing.values()) { s.stopped = true; mc.getSoundHandler().stopSound(s); }
        playing.clear();
    }
}
