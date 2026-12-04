package com.createcivilization.capitol.client.networking;

import com.createcivilization.capitol.client.events.ChunkEvents;
import com.createcivilization.capitol.client.journeymap.ClientJMClaims;
import com.createcivilization.capitol.common.CapitolClientHooks;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.networking.packets.S2CActionResult;
import com.createcivilization.capitol.common.networking.packets.S2CChunkData;
import com.createcivilization.capitol.common.networking.packets.S2CChunkRemove;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimData;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimRemove;
import com.createcivilization.capitol.common.networking.packets.S2COpenCapitolNamingScreen;
import com.createcivilization.capitol.common.networking.packets.S2COpenCapitolScreen;
import com.createcivilization.capitol.common.networking.packets.S2CSyncWars;
import com.createcivilization.capitol.common.networking.packets.S2CInboxPage;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import com.createcivilization.capitol.common.networking.packets.S2CMailUnread;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimsPage;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import com.createcivilization.capitol.common.networking.packets.S2COpenManagerGui;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClientPayloadHandler {

	public static void chunkDataHandler(final S2CChunkData chunkData, final IPayloadContext context) {
		ChunkPos chunkPos = new ChunkPos(chunkData.packedChunkPos());
		Team team = chunkData.team();
		Long blockId = chunkData.capitolBlockId().orElse(null);
		ClientClaimCache.addClaim(chunkPos, team, blockId);
		ClientJMClaims.instance().upsert(chunkPos, team, blockId);
		ClientJMClaims.instance().flush();
		ChunkEvents.onClaimInfoUpdated(chunkPos);
	}

	public static void chunkRemoveHandler(final S2CChunkRemove chunkData, final IPayloadContext context) {
		ChunkPos chunkPos = new ChunkPos(chunkData.packedChunkPos());
		ClientClaimCache.removeClaim(chunkPos);
		ClientJMClaims.instance().remove(chunkPos);
		ClientJMClaims.instance().flush();
		ChunkEvents.onClaimInfoUpdated(chunkPos);
	}

	public static void subClaimDataHandler(final S2CSubClaimData packet, final IPayloadContext context) {
		ClientSubClaimCache.add(packet.id(), new SubClaimRenderData(
			packet.id(), packet.dimension(),
			packet.minX(), packet.minY(), packet.minZ(),
			packet.maxX(), packet.maxY(), packet.maxZ()
		));
	}

	public static void subClaimRemoveHandler(final S2CSubClaimRemove packet, final IPayloadContext context) {
		ClientSubClaimCache.remove(packet.id());
	}

	public static void openCapitolScreenHandler(final S2COpenCapitolScreen payload, final IPayloadContext context) {
		CapitolClientHooks.openCapitolBook.open(payload);
	}

	public static void openCapitolNamingScreenHandler(final S2COpenCapitolNamingScreen payload, final IPayloadContext context) {
		CapitolClientHooks.openCapitolNaming.open(payload);
	}

	public static void openManagerGuiHandler(final S2COpenManagerGui payload, final IPayloadContext context) {
		ClientManagerState.apply(payload);
		CapitolClientHooks.openManagerGui.open(payload);
	}

	public static void syncWarsHandler(final S2CSyncWars payload, final IPayloadContext context) {
		ClientWarCache.setWars(payload.wars());
	}

	public static void actionResultHandler(final S2CActionResult payload, final IPayloadContext context) {
		// most successes are silent; one that names a key has a receipt to show (sending mail does)
		if (payload.success()) {
			if (payload.langKey() != null) {
				context.player().displayClientMessage(Component.translatable(payload.langKey(),
					payload.args().toArray()).withStyle(ChatFormatting.GRAY), false);
			}
			return;
		}
		context.player().displayClientMessage(
			Component.translatable(payload.langKey(), payload.args().toArray()).withStyle(ChatFormatting.RED), false);
	}

	public static void inboxPageHandler(final S2CInboxPage payload, final IPayloadContext context) {
		ClientMailCache.setPage(payload);
		ClientMailCache.setUnread(payload.unread());
	}

	public static void mailBodyHandler(final S2CMailBody payload, final IPayloadContext context) {
		ClientMailCache.setOpenMail(payload);
	}

	public static void mailUnreadHandler(final S2CMailUnread payload, final IPayloadContext context) {
		ClientMailCache.setUnread(payload.count());
	}

	public static void subClaimsPageHandler(final S2CSubClaimsPage payload, final IPayloadContext context) {
		ClientSubClaimCache.setPage(payload);
	}

	public static void subClaimDetailHandler(final S2CSubClaimDetail payload, final IPayloadContext context) {
		ClientSubClaimCache.setDetail(payload);
	}

	public static void teamDirectoryHandler(final S2CTeamDirectory payload, final IPayloadContext context) {
		ClientTeamDirectoryCache.set(payload);
	}
}
