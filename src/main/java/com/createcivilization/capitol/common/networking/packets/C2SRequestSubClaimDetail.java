package com.createcivilization.capitol.common.networking.packets;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

// Asks for one sub-claim's permission set and its per-player overrides.

public record C2SRequestSubClaimDetail(UUID id) implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<C2SRequestSubClaimDetail> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "c2s_request_sub_claim_detail"));

	public static final StreamCodec<ByteBuf, C2SRequestSubClaimDetail> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8,
		value -> value.id().toString(),
		id -> new C2SRequestSubClaimDetail(UUID.fromString(id))
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
