package dev.dbenton.tasplayback.fabric.mc263.mixin;

import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.x: F1 ("hide GUI") is HUD state, no longer an option. */
@Mixin(Hud.class)
public interface HudAccessor {
    @Accessor("isHidden") void tasp$setHidden(boolean hidden);
}
