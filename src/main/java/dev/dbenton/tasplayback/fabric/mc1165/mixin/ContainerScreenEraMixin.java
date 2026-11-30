package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.dbenton.tasplayback.fabric.mc1165.GuiRecorder;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Double-click detection (1.20.1: in the container screen) uses the wall clock; replayed clicks use the recorded time. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenEraMixin {
    @ModifyExpressionValue(method = { "mouseClicked", "mouseDragged" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;getMillis()J"))
    private long tasp$clickClock(long original) {
        return GuiRecorder.eventMillis(original);
    }
}
