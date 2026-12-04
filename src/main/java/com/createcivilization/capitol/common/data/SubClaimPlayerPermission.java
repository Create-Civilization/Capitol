package com.createcivilization.capitol.common.data;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/**
 * One player's custom permission set on a sub-claim, with the name already resolved for the
 * Manager GUI's Players list. These bits are exact: while a player has an entry they are granted
 * precisely what it holds, whatever the sub-claim grants its members and whatever the team
 * grants its roles.
 */
public record SubClaimPlayerPermission(UUID uuid, String name, long permissions) {

	public static final StreamCodec<ByteBuf, SubClaimPlayerPermission> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public SubClaimPlayerPermission decode(ByteBuf buffer) {
			return new SubClaimPlayerPermission(
				UUID.fromString(ByteBufCodecs.STRING_UTF8.decode(buffer)),
				ByteBufCodecs.STRING_UTF8.decode(buffer),
				ByteBufCodecs.VAR_LONG.decode(buffer));
		}

		@Override
		public void encode(ByteBuf buffer, SubClaimPlayerPermission value) {
			ByteBufCodecs.STRING_UTF8.encode(buffer, value.uuid().toString());
			ByteBufCodecs.STRING_UTF8.encode(buffer, value.name());
			ByteBufCodecs.VAR_LONG.encode(buffer, value.permissions());
		}
	};
}
