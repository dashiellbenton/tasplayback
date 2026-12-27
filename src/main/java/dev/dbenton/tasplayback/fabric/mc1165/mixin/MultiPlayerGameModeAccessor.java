package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
    @Accessor("destroyBlockPos") BlockPos tasp$destroyPos();
    @Accessor("destroyProgress") float tasp$destroyProgress();
}
