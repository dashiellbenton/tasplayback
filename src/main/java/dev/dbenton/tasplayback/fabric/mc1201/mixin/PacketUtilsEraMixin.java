package dev.dbenton.tasplayback.fabric.mc1201.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.dbenton.tasplayback.fabric.mc1201.TaspClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Recording: notes the moment the client main thread handles a packet. The task a network thread schedules
 * for the main thread is wrapped; the wrapper reports the packet first, then runs the task unchanged.
 */
@Mixin(PacketUtils.class)
abstract class PacketUtilsEraMixin {
    @ModifyArg(method = "ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/BlockableEventLoop;executeIfPossible(Ljava/lang/Runnable;)V"))
    private static Runnable tasp$noteHandled(Runnable task, @Local(argsOnly = true) Packet<?> packet,
                                             @Local(argsOnly = true) PacketListener listener) {
        if (!(listener instanceof ClientPacketListener)) return task;
        return () -> {
            if (listener.isAcceptingMessages()) TaspClient.get().onMainThreadPacket(packet);
            task.run();
        };
    }
}
