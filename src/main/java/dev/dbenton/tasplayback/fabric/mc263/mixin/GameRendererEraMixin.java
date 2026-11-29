package dev.dbenton.tasplayback.fabric.mc263.mixin;

import dev.dbenton.tasplayback.fabric.mc263.TaspClient;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererEraMixin {
    /** The frame (world and GUI) is in the main render target. */
    @Inject(method = "render", at = @At("TAIL"))
    private void tasp$frameDone(CallbackInfo ci) {
        TaspClient.get().onFrameRendered();
    }
}
