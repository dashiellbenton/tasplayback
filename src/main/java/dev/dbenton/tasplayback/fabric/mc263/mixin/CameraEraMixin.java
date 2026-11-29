package dev.dbenton.tasplayback.fabric.mc263.mixin;

import dev.dbenton.tasplayback.fabric.mc263.TaspClient;
import dev.dbenton.tasplayback.fabric.mc263.TaspHooks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.x computes the camera pose, both FOVs and the culling frustum in {@code Camera.update}. Playback: the pose
 * comes from the recording right after the camera aligned with its entity (so culling uses it too).
 * Recording remembers the FOVs; playback replaces them, before the frustum and projection are built.
 */
@Mixin(Camera.class)
abstract class CameraEraMixin {
    @Shadow private float fov;
    @Shadow private float hudFov;

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void tasp$overrideCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
        TaspHooks.overrideCamera((Camera) (Object) this);
    }

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;prepareCullFrustum"))
    private void tasp$fov(DeltaTracker deltaTracker, CallbackInfo ci) {
        fov = TaspClient.get().fov(true, fov);
        hudFov = TaspClient.get().fov(false, hudFov);
    }
}
