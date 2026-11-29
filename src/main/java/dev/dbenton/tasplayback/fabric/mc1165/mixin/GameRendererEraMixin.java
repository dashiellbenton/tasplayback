package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dbenton.tasplayback.fabric.mc1165.TaspClient;
import dev.dbenton.tasplayback.fabric.mc1165.TaspHooks;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class GameRendererEraMixin {
    /** Recording: remembers the final FOV. Playback: replaces it with the recorded one. */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void tasp$fov(Camera camera, float partial, boolean world, CallbackInfoReturnable<Double> cir) {
        double v = cir.getReturnValueD();
        float r = TaspClient.get().fov(world, (float) v);
        if (Float.floatToRawIntBits(r) != Float.floatToRawIntBits((float) v)) cir.setReturnValue((double) r);
    }

    /** Cursor / status overlay on top of the GUI (the GUI projection is still set), then the frame is complete. */
    @Inject(method = "render", at = @At("TAIL"))
    private void tasp$frameDone(float partial, long nanos, boolean renderLevel, CallbackInfo ci) {
        TaspHooks.overlay(new PoseStack());
        TaspClient.get().onFrameRendered();
    }
}
