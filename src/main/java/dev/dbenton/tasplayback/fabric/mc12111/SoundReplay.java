package dev.dbenton.tasplayback.fabric.mc12111;

import dev.dbenton.tasplayback.core.event.EventRecord;
import dev.dbenton.tasplayback.core.replay.SoundReport;
import dev.dbenton.tasplayback.core.sound.SoundEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

import java.util.HashMap;
import java.util.Map;

/**
 * Live sound playback (PLAN.md §6.4): recorded PLAY/UPDATE/STOP events are applied to {@link ReplaySound}s
 * when the replay reaches them, while every sound the replayed world tries to play itself is dropped (see
 * {@link TaspHooks#suppressSound}). The dropped sounds are kept in the {@link SoundReport} as a check that
 * the replayed world produced the same sounds at the same ticks.
 */
final class SoundReplay {
    private final Minecraft mc;
    private final Map<Long, ReplaySound> playing = new HashMap<>();
    final SoundReport report = new SoundReport();
    private long tick;
    private boolean paused;
    /** False during video export: the sound track comes from the offline mix, nothing plays live. */
    private final boolean audible;

    SoundReplay(Minecraft mc, boolean audible) { this.mc = mc; this.audible = audible; }

    void setTick(long tick) { this.tick = tick; }

    void apply(EventRecord r) {
        if (!audible) return;
        SoundEvent e = SoundEvent.from(r);
        switch (e.type) {
            case SoundEvent.PLAY: {
                ReplaySound s = new ReplaySound(e);
                SoundEngine.PlayResult res = mc.getSoundManager().play(s);
                report.recordedPlay(r.key.tick, e.eventId, res != SoundEngine.PlayResult.NOT_STARTED);
                ReplaySound old = playing.put(e.instanceId, s);
                if (old != null) mc.getSoundManager().stop(old);
                break;
            }
            case SoundEvent.UPDATE: {
                ReplaySound s = playing.get(e.instanceId);
                if (s != null) s.update(e);
                break;
            }
            case SoundEvent.STOP: {
                ReplaySound s = playing.remove(e.instanceId);
                if (s != null) { s.stopped = true; mc.getSoundManager().stop(s); }
                break;
            }
            case SoundEvent.STOP_ALL:
                stopAll();
                break;
            default:
                break;
        }
    }

    void onLiveSound(SoundInstance instance) {
        report.liveSound(tick, instance.getIdentifier().toString());
    }

    void setPaused(boolean p) {
        if (p == paused) return;
        paused = p;
        if (p) mc.getSoundManager().pauseAllExcept();
        else mc.getSoundManager().resume();
    }

    void stopAll() {
        for (ReplaySound s : playing.values()) { s.stopped = true; mc.getSoundManager().stop(s); }
        playing.clear();
    }
}
