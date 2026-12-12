package com.createcivilization.capitol.common.networking.packets;

import com.createcivilization.capitol.common.data.SubClaimPlayerPermission;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One sub-claim's editable state: the bits every team-mate shares, plus the players whose own
 * sets override them. Re-sent whenever any of it changes, so the open panel never drifts.
 */

public record S2CSubClaimDetail(UUID id, long permissions, List<SubClaimPlayerPermission> players) implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<S2CSubClaimDetail> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "s2c_sub_claim_detail"));

	public static final StreamCodec<ByteBuf, S2CSubClaimDetail> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public S2CSubClaimDetail decode(ByteBuf buffer) {
			UUID id = UUID.fromString(ByteBufCodecs.STRING_UTF8.decode(buffer));
			long permissions = ByteBufCodecs.VAR_LONG.decode(buffer);
			int count = ByteBufCodecs.VAR_INT.decode(buffer);
			List<SubClaimPlayerPermission> players = new ArrayList<>(count);
			for (int i = 0; i < count; i++) players.add(SubClaimPlayerPermission.STREAM_CODEC.decode(buffer));
			return new S2CSubClaimDetail(id, permissions, players);
		}

		@Override
		public void encode(ByteBuf buffer, S2CSubClaimDetail value) {
			ByteBufCodecs.STRING_UTF8.encode(buffer, value.id().toString());
			ByteBufCodecs.VAR_LONG.encode(buffer, value.permissions());
			ByteBufCodecs.VAR_INT.encode(buffer, value.players().size());
			for (SubClaimPlayerPermission row : value.players()) SubClaimPlayerPermission.STREAM_CODEC.encode(buffer, row);
		}
	};

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
