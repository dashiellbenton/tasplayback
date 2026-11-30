package dev.dbenton.tasplayback.fabric.mc1201;

import dev.dbenton.tasplayback.core.audio.SoundSchedule;
import dev.dbenton.tasplayback.core.sound.SoundEvent;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/**
 * A recorded sound played back through the real sound engine. It carries the exact variant the game chose
 * while recording, so nothing is re-rolled; its volume, pitch and position change only through recorded
 * UPDATE events (the engine copies them to the channel every tick).
 */
final class ReplaySound implements TickableSoundInstance {
    private final ResourceLocation event;
    private final Sound sound;
    private final SoundSource source;
    private final boolean looping, relative;
    private final Attenuation attenuation;
    float volume, pitch;
    double x, y, z;
    boolean stopped;

    ReplaySound(SoundEvent e) {
        this.event = new ResourceLocation(e.eventId);
        this.source = source(e.category);
        this.looping = SoundSchedule.loopsInDevice(e);
        this.relative = e.relative;
        this.attenuation = e.attenuation == SoundEvent.ATTENUATION_LINEAR ? Attenuation.LINEAR : Attenuation.NONE;
        this.volume = e.volume;
        this.pitch = e.pitch;
        this.x = e.x; this.y = e.y; this.z = e.z;
        // the engine multiplies the attenuation distance by max(volume, 1) again
        int distance = Math.round(e.attenuationDistance / Math.max(e.volume, 1f));
        this.sound = new Sound(e.soundPath, ConstantFloat.of(1f), ConstantFloat.of(1f), 1, Sound.Type.FILE,
                e.streaming, false, distance);
    }

    static SoundSource source(String name) {
        for (SoundSource s : SoundSource.values()) if (s.getName().equals(name)) return s;
        return SoundSource.MASTER;
    }

    void update(SoundEvent e) {
        volume = e.volume; pitch = e.pitch; x = e.x; y = e.y; z = e.z;
    }

    @Override public ResourceLocation getLocation() { return event; }

    /** No randomness: the event (for subtitles) is looked up, the variant is the recorded one. */
    @Override public WeighedSoundEvents resolve(SoundManager soundManager) {
        WeighedSoundEvents w = soundManager.getSoundEvent(event);
        return w != null ? w : new WeighedSoundEvents(event, null);
    }

    @Override public Sound getSound() { return sound; }
    @Override public SoundSource getSource() { return source; }
    @Override public boolean isLooping() { return looping; }
    @Override public boolean isRelative() { return relative; }
    @Override public int getDelay() { return 0; }
    @Override public float getVolume() { return volume; }
    @Override public float getPitch() { return pitch; }
    @Override public double getX() { return x; }
    @Override public double getY() { return y; }
    @Override public double getZ() { return z; }
    @Override public Attenuation getAttenuation() { return attenuation; }
    /** A recorded sound may start at volume 0 and fade in through updates. */
    @Override public boolean canStartSilent() { return true; }
    @Override public boolean isStopped() { return stopped; }
    @Override public void tick() {}
}
