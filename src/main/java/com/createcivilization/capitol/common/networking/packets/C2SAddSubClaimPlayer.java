package com.createcivilization.capitol.common.networking.packets;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Adds a player to a sub-claim's override list by name, so anyone can be granted custom
 * permissions, team-mate or not, without the client ever having to resolve a UUID.
 */

public record C2SAddSubClaimPlayer(UUID id, String username) implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<C2SAddSubClaimPlayer> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "c2s_add_sub_claim_player"));

	public static final StreamCodec<ByteBuf, C2SAddSubClaimPlayer> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8,
		value -> value.id().toString(),
		ByteBufCodecs.STRING_UTF8,
		C2SAddSubClaimPlayer::username,
		(id, username) -> new C2SAddSubClaimPlayer(UUID.fromString(id), username)
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
