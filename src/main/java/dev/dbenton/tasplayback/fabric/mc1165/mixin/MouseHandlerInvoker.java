package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseHandlerInvoker {
    @Invoker("onPress") void tasp$onButton(long window, int button, int action, int mods);
    @Invoker("onScroll") void tasp$onScroll(long window, double dx, double dy);
    @Invoker("onMove") void tasp$onMove(long window, double x, double y);
}
