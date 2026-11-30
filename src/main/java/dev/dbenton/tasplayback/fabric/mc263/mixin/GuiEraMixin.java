package dev.dbenton.tasplayback.fabric.mc263.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.dbenton.tasplayback.fabric.mc263.TaspHooks;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cursor / status overlay, extracted last into this frame's GUI (26.x builds the GUI as render state). */
@Mixin(Gui.class)
abstract class GuiEraMixin {
    /** Recording: which screen the client switches to (26.x moved setScreen from Minecraft to Gui). */
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void tasp$setScreen(net.minecraft.client.gui.screens.Screen screen, CallbackInfo ci) {
        dev.dbenton.tasplayback.fabric.mc263.GuiRecorder.onSetScreen(screen);
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;applyCursor(Lcom/mojang/blaze3d/platform/Window;)V"))
    private void tasp$overlay(DeltaTracker deltaTracker, boolean shouldRenderLevel, boolean resourcesLoaded, CallbackInfo ci,
                              @Local GuiGraphicsExtractor graphics) {
        TaspHooks.overlay(graphics);
    }
}
