package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import dev.dbenton.tasplayback.fabric.mc1165.TaspClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Recording: block changes the client makes itself while breaking or placing (1.16.5 has no prediction
 * handler; {@link MultiPlayerGameModeEraMixin} marks those actions). Packets alone would show them a few
 * ticks late. Read-only observation of the result.
 */
@Mixin(Level.class)
abstract class ClientLevelEraMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void tasp$predicted(BlockPos pos, BlockState state, int flags, int depth, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && (Object) this instanceof ClientLevel && TaspClient.get().inLocalAction()) {
            TaspClient.get().onPredictedBlock(pos, state, flags, depth);
        }
    }
}
