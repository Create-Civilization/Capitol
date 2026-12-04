package com.createcivilization.capitol.common.networking.packets;

import com.createcivilization.capitol.common.data.Team;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

// Opens the Manager GUI, which unlike the capitol-block book is not tied to a block
public record S2COpenManagerGui(@Nullable Team team, long playerPermissions,
								  boolean mailEnabled, boolean mailExternal,
								  int mailSubjectMax, int mailBodyMax) implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<S2COpenManagerGui> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("capitol", "s2c_open_manager_gui"));

	// the team is only on the wire when there is one, so hand-roll the codec instead of composite()
	public static final StreamCodec<ByteBuf, S2COpenManagerGui> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public S2COpenManagerGui decode(ByteBuf buffer) {
			boolean hasTeam = ByteBufCodecs.BOOL.decode(buffer);
			Team team = hasTeam ? Team.STREAM_CODEC.decode(buffer) : null;
			long permissions = ByteBufCodecs.VAR_LONG.decode(buffer);
			boolean mailEnabled = ByteBufCodecs.BOOL.decode(buffer);
			boolean mailExternal = ByteBufCodecs.BOOL.decode(buffer);
			int mailSubjectMax = ByteBufCodecs.VAR_INT.decode(buffer);
			int mailBodyMax = ByteBufCodecs.VAR_INT.decode(buffer);
			return new S2COpenManagerGui(team, permissions, mailEnabled, mailExternal, mailSubjectMax, mailBodyMax);
		}

		@Override
		public void encode(ByteBuf buffer, S2COpenManagerGui value) {
			ByteBufCodecs.BOOL.encode(buffer, value.team() != null);
			if (value.team() != null) Team.STREAM_CODEC.encode(buffer, value.team());
			ByteBufCodecs.VAR_LONG.encode(buffer, value.playerPermissions());
			ByteBufCodecs.BOOL.encode(buffer, value.mailEnabled());
			ByteBufCodecs.BOOL.encode(buffer, value.mailExternal());
			ByteBufCodecs.VAR_INT.encode(buffer, value.mailSubjectMax());
			ByteBufCodecs.VAR_INT.encode(buffer, value.mailBodyMax());
		}
	};

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
