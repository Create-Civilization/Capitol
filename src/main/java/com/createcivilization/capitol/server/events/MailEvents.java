package com.createcivilization.capitol.server.events;

import com.createcivilization.capitol.Capitol;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = Capitol.MOD_ID)
public class MailEvents {

	// only speak up when there is something waiting, so an empty box stays quiet
	@SubscribeEvent
	public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		int unread = DatabaseManager.database.countUnreadMail(player.getUUID());
		if (unread <= 0) return;
		player.sendSystemMessage(Component.translatable("commands.capitol.mail.login_notice", unread)
			.withStyle(ChatFormatting.GOLD));
	}
}
