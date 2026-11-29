package dev.dbenton.tasplayback.fabric.mc263.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface LocalPlayerAccessor {
    @Accessor("startedUsingItem") boolean tasp$startedUsingItem();
    @Accessor("startedUsingItem") void tasp$setStartedUsingItem(boolean b);
    /** Nausea/portal screen wobble (26.x keeps it on the player). */
    @Accessor("spinningEffectTime") float tasp$spinTime();
    @Accessor("spinningEffectTime") void tasp$setSpinTime(float f);
    @Accessor("spinningEffectSpeed") float tasp$spinSpeed();
    @Accessor("spinningEffectSpeed") void tasp$setSpinSpeed(float f);
    @Accessor("usingItemHand") void tasp$setUsingItemHand(net.minecraft.world.InteractionHand h);
}
