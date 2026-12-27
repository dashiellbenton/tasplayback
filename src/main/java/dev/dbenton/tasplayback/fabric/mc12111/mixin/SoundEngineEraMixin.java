package dev.dbenton.tasplayback.fabric.mc12111.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dbenton.tasplayback.fabric.mc12111.TaspHooks;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Recording: captures each sound after the engine resolved its variant, volume and pitch (those draw from
 * the instance's own random source; the hooks only read the results), plus the per-tick updates of
 * tickable sounds and stops. Playback: only the recorded sounds play.
 */
@Mixin(SoundEngine.class)
abstract class SoundEngineEraMixin {
    @Shadow private boolean loaded;
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;
    @Unique private float tasp$rawVolume;

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void tasp$replayOnly(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (TaspHooks.suppressSound(instance)) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }

    @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
    private void tasp$replayOnlyDelayed(SoundInstance instance, int delay, CallbackInfo ci) {
        if (TaspHooks.suppressSound(instance)) ci.cancel();
    }

    @Inject(method = "queueTickingSound", at = @At("HEAD"), cancellable = true)
    private void tasp$replayOnlyQueued(TickableSoundInstance instance, CallbackInfo ci) {
        if (TaspHooks.suppressSound(instance)) ci.cancel();
    }

    /** Right after the pitch is resolved: variant, volume and pitch are final; nothing below draws randomness. */
    @ModifyExpressionValue(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundEngine;calculatePitch(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"))
    private float tasp$recordPlay(float pitch, @Local(argsOnly = true) SoundInstance instance, @Local Sound sound,
                                  @Local(ordinal = 0) float volume) {
        TaspHooks.soundPlay(instance, sound, volume, pitch);
        return pitch;
    }

    @ModifyExpressionValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"))
    private float tasp$rawVolume(float volume) {
        tasp$rawVolume = volume;
        return volume;
    }

    /** After a tickable sound computed this tick's volume and pitch, before they go to its channel. */
    @Inject(method = "tickInGameSound", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 0))
    private void tasp$recordUpdate(CallbackInfo ci, @Local TickableSoundInstance instance, @Local(ordinal = 1) float pitch) {
        TaspHooks.soundUpdate(instance, tasp$rawVolume, pitch);
    }

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void tasp$recordStop(SoundInstance instance, CallbackInfo ci) {
        if (loaded && instanceToChannel.containsKey(instance)) TaspHooks.soundStop(instance);
    }

    @Inject(method = "stopAll", at = @At("HEAD"))
    private void tasp$recordStopAll(CallbackInfo ci) {
        if (loaded) TaspHooks.soundStopAll();
    }
}
