package com.createcivilization.capitol.common.networking.packets;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Asks the server to open the per-player Manager GUI (the keybind sends this)
public record C2SOpenManagerGui() implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<C2SOpenManagerGui> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "c2s_open_manager_gui"));

	public static final StreamCodec<ByteBuf, C2SOpenManagerGui> STREAM_CODEC = StreamCodec.unit(new C2SOpenManagerGui());

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
