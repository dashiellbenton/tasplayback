package dev.dbenton.tasplayback.legacy;

import dev.dbenton.tasplayback.core.audio.SoundSchedule;
import dev.dbenton.tasplayback.core.sound.SoundEvent;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;

/**
 * A recorded sound played back through the real sound manager, with the exact variant chosen while
 * recording (no re-roll). Volume, pitch and position change only through recorded UPDATE events; the
 * manager copies them to the source every tick.
 */
final class LegacyReplaySound implements ITickableSound {
    private final ResourceLocation event;
    private final Sound sound;
    private final SoundCategory category;
    private final boolean looping;
    private final AttenuationType attenuation;
    float volume, pitch, x, y, z;
    boolean stopped;

    LegacyReplaySound(SoundEvent e) {
        this.event = new ResourceLocation(e.eventId);
        SoundCategory c = SoundCategory.getByName(e.category);
        this.category = c != null ? c : SoundCategory.MASTER;
        this.looping = SoundSchedule.loopsInDevice(e);
        this.attenuation = e.attenuation == SoundEvent.ATTENUATION_LINEAR ? AttenuationType.LINEAR : AttenuationType.NONE;
        this.volume = e.volume;
        this.pitch = e.pitch;
        this.x = (float) e.x; this.y = (float) e.y; this.z = (float) e.z;
        this.sound = new Sound(e.soundPath, 1f, 1f, 1, Sound.Type.FILE, e.streaming);
    }

    void update(SoundEvent e) {
        volume = e.volume; pitch = e.pitch; x = (float) e.x; y = (float) e.y; z = (float) e.z;
    }

    @Override public ResourceLocation getSoundLocation() { return event; }

    /** No randomness: the event (for subtitles) is looked up, the variant is the recorded one. */
    @Override public SoundEventAccessor createAccessor(SoundHandler handler) {
        SoundEventAccessor a = handler.getAccessor(event);
        return a != null ? a : new SoundEventAccessor(event, null);
    }

    @Override public Sound getSound() { return sound; }
    @Override public SoundCategory getCategory() { return category; }
    @Override public boolean canRepeat() { return looping; }
    @Override public int getRepeatDelay() { return 0; }
    @Override public float getVolume() { return volume; }
    @Override public float getPitch() { return pitch; }
    @Override public float getXPosF() { return x; }
    @Override public float getYPosF() { return y; }
    @Override public float getZPosF() { return z; }
    @Override public AttenuationType getAttenuationType() { return attenuation; }
    @Override public boolean isDonePlaying() { return stopped; }
    @Override public void update() {}
}
