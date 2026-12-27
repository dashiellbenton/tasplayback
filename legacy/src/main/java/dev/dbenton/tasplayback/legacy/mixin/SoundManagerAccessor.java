package dev.dbenton.tasplayback.legacy.mixin;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(SoundManager.class)
public interface SoundManagerAccessor {
    /** Sounds that got a source (playSound returns nothing). */
    @Accessor("invPlayingSounds") Map<ISound, String> tasp$sources();
}
