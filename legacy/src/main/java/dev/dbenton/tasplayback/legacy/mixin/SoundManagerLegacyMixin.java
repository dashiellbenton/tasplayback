package dev.dbenton.tasplayback.legacy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dbenton.tasplayback.legacy.LegacyClient;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * Recording: captures each sound once the manager resolved its variant (the accessor's own random source
 * is used before this point; the hooks only read), the per-tick updates of tickable sounds, and stops.
 * Playback: only the recorded sounds play. All injection points exist in both the Forge-patched and the
 * vanilla (LegacyFabric) method bodies.
 */
@Mixin(SoundManager.class)
abstract class SoundManagerLegacyMixin {
    @Shadow private boolean loaded;
    @Shadow @Final private Map<ISound, String> invPlayingSounds;

    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private void tasp$replayOnly(ISound sound, CallbackInfo ci) {
        if (LegacyClient.get().suppressSound(sound)) ci.cancel();
    }

    @Inject(method = "playDelayedSound", at = @At("HEAD"), cancellable = true)
    private void tasp$replayOnlyDelayed(ISound sound, int delay, CallbackInfo ci) {
        if (LegacyClient.get().suppressSound(sound)) ci.cancel();
    }

    /** Volume and pitch are final here (volume in the first float local); nothing below draws randomness. */
    @ModifyExpressionValue(method = "playSound", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/audio/SoundManager;getClampedPitch(Lnet/minecraft/client/audio/ISound;)F"))
    private float tasp$recordPlay(float pitch, @Local(argsOnly = true) ISound instance, @Local Sound sound,
                                  @Local(ordinal = 0) float volume, @Local(ordinal = 1) float distance) {
        LegacyClient.get().onSoundPlay(instance, sound, volume, pitch, distance);
        return pitch;
    }

    /** A tickable sound after its update(), before its new volume, pitch and position go to its source. */
    @Inject(method = "updateAllSounds", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 0))
    private void tasp$recordUpdate(CallbackInfo ci, @Local ITickableSound instance) {
        LegacyClient.get().onSoundUpdate(instance);
    }

    @Inject(method = "stopSound", at = @At("HEAD"))
    private void tasp$recordStop(ISound sound, CallbackInfo ci) {
        if (loaded && invPlayingSounds.containsKey(sound)) LegacyClient.get().onSoundStop(sound);
    }

    @Inject(method = "stopAllSounds", at = @At("HEAD"))
    private void tasp$recordStopAll(CallbackInfo ci) {
        if (loaded) LegacyClient.get().onSoundStopAll();
    }
}
