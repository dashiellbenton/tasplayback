package dev.dbenton.tasplayback.fabric.mc1201.mixin;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(KeyboardHandler.class)
public interface KeyboardHandlerInvoker {
    @Invoker("keyPress") void tasp$keyPress(long window, int key, int scancode, int action, int mods);
    @Invoker("charTyped") void tasp$charTyped(long window, int codepoint, int mods);
}
