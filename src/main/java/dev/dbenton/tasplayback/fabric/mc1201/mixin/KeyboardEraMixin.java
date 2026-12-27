package dev.dbenton.tasplayback.fabric.mc1201.mixin;

import dev.dbenton.tasplayback.fabric.mc1201.GuiRecorder;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Raw keyboard input: recorded while a screen is open; blocked for the viewer during playback. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardEraMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void tasp$key(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        if (GuiRecorder.blockLiveInput()) { ci.cancel(); return; }
        GuiRecorder.onKey(key, scancode, mods, action);
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void tasp$char(long window, int codepoint, int mods, CallbackInfo ci) {
        if (GuiRecorder.blockLiveInput()) { ci.cancel(); return; }
        GuiRecorder.onChar(codepoint, mods);
    }
}
