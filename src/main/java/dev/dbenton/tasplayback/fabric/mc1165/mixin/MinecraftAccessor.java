package dev.dbenton.tasplayback.fabric.mc1165.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("pendingConnection") Connection tasp$getPendingConnection();
    @Accessor("pendingConnection") void tasp$setPendingConnection(Connection c);
    @Accessor("timer") net.minecraft.client.Timer tasp$getTimer();
    @Accessor("pausePartialTick") void tasp$setPausePartialTick(float f);
    @Accessor("pause") boolean tasp$isPauseFlag();
}
