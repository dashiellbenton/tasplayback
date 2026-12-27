package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import dev.dbenton.tasplayback.fabric.mc1165.TaspClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks the client's own block-breaking and placing, during which it changes blocks before the server confirms. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeEraMixin {
    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void tasp$destroyStart(CallbackInfoReturnable<Boolean> cir) { TaspClient.get().beginLocalAction(); }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void tasp$destroyEnd(CallbackInfoReturnable<Boolean> cir) { TaspClient.get().endLocalAction(); }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void tasp$useStart(CallbackInfoReturnable<?> cir) { TaspClient.get().beginLocalAction(); }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void tasp$useEnd(CallbackInfoReturnable<?> cir) { TaspClient.get().endLocalAction(); }
}
