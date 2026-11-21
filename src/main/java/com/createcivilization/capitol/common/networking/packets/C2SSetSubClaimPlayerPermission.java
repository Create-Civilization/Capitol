package com.createcivilization.capitol.common.networking.packets;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

// Full permission bitfield for one player on one sub-claim.

public record C2SSetSubClaimPlayerPermission(UUID id, UUID player, long permissions) implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<C2SSetSubClaimPlayerPermission> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "c2s_set_sub_claim_player_permission"));

	public static final StreamCodec<ByteBuf, C2SSetSubClaimPlayerPermission> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8,
		value -> value.id().toString(),
		ByteBufCodecs.STRING_UTF8,
		value -> value.player().toString(),
		ByteBufCodecs.VAR_LONG,
		C2SSetSubClaimPlayerPermission::permissions,
		(id, player, permissions) -> new C2SSetSubClaimPlayerPermission(UUID.fromString(id), UUID.fromString(player), permissions)
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
