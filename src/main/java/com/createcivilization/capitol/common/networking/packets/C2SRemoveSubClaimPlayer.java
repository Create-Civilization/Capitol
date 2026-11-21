package com.createcivilization.capitol.common.networking.packets;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

// Drops one player's custom permissions from a sub-claim, so they fall back to its shared bits.

public record C2SRemoveSubClaimPlayer(UUID id, UUID player) implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<C2SRemoveSubClaimPlayer> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "c2s_remove_sub_claim_player"));

	public static final StreamCodec<ByteBuf, C2SRemoveSubClaimPlayer> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8,
		value -> value.id().toString(),
		ByteBufCodecs.STRING_UTF8,
		value -> value.player().toString(),
		(id, player) -> new C2SRemoveSubClaimPlayer(UUID.fromString(id), UUID.fromString(player))
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
