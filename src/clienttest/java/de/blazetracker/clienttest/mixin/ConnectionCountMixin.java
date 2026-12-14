package de.blazetracker.clienttest.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nur Client-Test: zählt Chat-Nachrichten und Befehle, die der Client an den Server schickt (muss 0 bleiben). */
@Mixin(Connection.class)
public abstract class ConnectionCountMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"))
	private void lenzoqolTest$count(Packet<?> packet, io.netty.channel.ChannelFutureListener l, boolean flush, CallbackInfo ci) {
		if (packet instanceof ServerboundChatPacket || packet instanceof ServerboundChatCommandPacket
				|| packet instanceof ServerboundChatCommandSignedPacket) {
			de.blazetracker.clienttest.PacketCounter.CHAT_PACKETS.incrementAndGet();
			System.out.println("[CLIENTTEST] Chat-/Befehls-Paket an den Server: " + packet.getClass().getSimpleName());
		}
	}
}
