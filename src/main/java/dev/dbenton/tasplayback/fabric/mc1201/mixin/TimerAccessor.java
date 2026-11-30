package dev.dbenton.tasplayback.fabric.mc1201.mixin;

import net.minecraft.client.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Timer.class)
public interface TimerAccessor {
    @Accessor("lastMs") void tasp$setLastMs(long ms);
}
