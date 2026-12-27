package dev.dbenton.tasplayback.fabric.mc263.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseHandlerInvoker {
    @Invoker("onButton") void tasp$onButton(long window, MouseButtonInfo info, int action);
    @Invoker("onScroll") void tasp$onScroll(long window, double dx, double dy);
    /** 26.x (SDL3) adds the relative motion, used only while the mouse is grabbed. */
    @Invoker("onMove") void tasp$onMove(long window, double x, double y, double xrel, double yrel);
}
