package dev.dbenton.tasplayback.fabric.mc12111.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.dbenton.tasplayback.fabric.mc12111.TaspClient;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/**
 * Recording: every singleplayer connection gets a pipeline tee (read-only copy of inbound frames). The channel is
 * taken from the completed connect future: {@code Connection.channel} is only set in {@code channelActive} on the
 * netty thread, which may run after {@code connectToLocalServer} has returned.
 */
@Mixin(Connection.class)
abstract class ConnectionMixin {
    @Unique private static final ThreadLocal<Channel> tasp$localChannel = new ThreadLocal<>();

    @ModifyExpressionValue(method = "connectToLocalServer", at = @At(value = "INVOKE",
            target = "Lio/netty/channel/ChannelFuture;syncUninterruptibly()Lio/netty/channel/ChannelFuture;"))
    private static ChannelFuture tasp$connected(ChannelFuture future) {
        tasp$localChannel.set(future.channel());
        return future;
    }

    @Inject(method = "connectToLocalServer", at = @At("RETURN"))
    private static void tasp$afterLocalConnect(SocketAddress address, CallbackInfoReturnable<Connection> cir) {
        Channel channel = tasp$localChannel.get();
        tasp$localChannel.remove();
        if (channel != null) TaspClient.get().onLocalConnection(cir.getReturnValue(), channel);
    }
}
