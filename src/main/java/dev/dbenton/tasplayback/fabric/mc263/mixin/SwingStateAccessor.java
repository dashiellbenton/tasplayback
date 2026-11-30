package dev.dbenton.tasplayback.fabric.mc263.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.x keeps the arm-swing animation in {@code LivingEntity.SwingState}. */
@Mixin(LivingEntity.SwingState.class)
public interface SwingStateAccessor {
    @Accessor("currentSwing") LivingEntity.SwingDescription tasp$current();
    @Accessor("currentSwing") void tasp$setCurrent(LivingEntity.SwingDescription d);
    @Accessor("ticks") int tasp$ticks();
    @Accessor("ticks") void tasp$setTicks(int t);
    @Accessor("oldAnimation") float tasp$old();
    @Accessor("oldAnimation") void tasp$setOld(float f);
    @Accessor("animation") float tasp$anim();
    @Accessor("animation") void tasp$setAnim(float f);
}
