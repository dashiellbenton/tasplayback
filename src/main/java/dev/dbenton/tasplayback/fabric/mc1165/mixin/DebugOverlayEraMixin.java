package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.dbenton.tasplayback.fabric.mc1165.DebugText;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * F3 text. Recording: the lines as shown (read-only). Playback: the recorded lines replace the viewer's live
 * values (their FPS, memory, server name), so the overlay shows what the TASer saw.
 */
@Mixin(DebugScreenOverlay.class)
abstract class DebugOverlayEraMixin {
    @ModifyExpressionValue(method = "drawGameInformation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;getGameInformation()Ljava/util/List;"))
    private List<String> tasp$left(List<String> lines) {
        DebugText.onLines(lines, true);
        return lines;
    }

    @ModifyExpressionValue(method = "drawSystemInformation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;getSystemInformation()Ljava/util/List;"))
    private List<String> tasp$right(List<String> lines) {
        DebugText.onLines(lines, false);
        return lines;
    }
}
