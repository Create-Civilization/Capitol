package com.createcivilization.capitol.server.events;

import com.createcivilization.capitol.Capitol;
import com.createcivilization.capitol.common.config.CapitolConfig;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.data.TeamRole;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/// Attaches each player's team tag, coloured by role or team, to chat and the tab list.
@EventBusSubscriber(modid = Capitol.MOD_ID, value = Dist.DEDICATED_SERVER)
public class NameFormatEvents {

	// system roles seed to white, so treat white as no custom colour and fall back to the team's
	private static final int DEFAULT_ROLE_COLOR = 0xFFFFFF;

	@SubscribeEvent
	public static void onNameFormat(PlayerEvent.NameFormat event) {
		if (!CapitolConfig.DISPLAY_TAGS_IN_CHAT.get()) return;

		Team team = DatabaseManager.database.getPlayerTeam(event.getEntity().getUUID());
		if (team == null) return;

		Component tag = getTag(team, DatabaseManager.database.getPlayerRole(event.getEntity(), team));
		event.setDisplayname(format(CapitolConfig.TEAM_TAG_CHAT_FORMAT.get(), tag, event.getDisplayname()));
	}

	@SubscribeEvent
	public static void onTabListNameFormat(PlayerEvent.TabListNameFormat event) {
		if (!CapitolConfig.DISPLAY_TAGS_IN_TAB_LIST.get()) return;

		Team team = DatabaseManager.database.getPlayerTeam(event.getEntity().getUUID());
		if (team == null) return;

		Component tag = getTag(team, DatabaseManager.database.getPlayerRole(event.getEntity(), team));
		event.setDisplayName(format(CapitolConfig.TEAM_TAG_LIST_FORMAT.get(), tag, event.getEntity().getName()));
	}

	// role colour wins only when enabled and set away from the white default, otherwise the team colour
	private static Component getTag(Team team, TeamRole role) {
		boolean useRoleColor = CapitolConfig.ALLOW_PLAYER_ROLE_COLOURS.get()
			&& role != null && role.color() != DEFAULT_ROLE_COLOR;
		int rgb = (useRoleColor ? role.color() : team.getColor().getRGB()) & 0xFFFFFF;
		return Component.literal(team.getTag()).withStyle(style -> style.withColor(TextColor.fromRgb(rgb)));
	}

	// splices the tag and name into the pattern at %t and %p; everything else stays literal (%% = literal %)
	private static Component format(String pattern, Component tag, Component name) {
		MutableComponent out = Component.empty();
		StringBuilder literal = new StringBuilder();
		for (int i = 0; i < pattern.length(); i++) {
			char c = pattern.charAt(i);
			if (c == '%' && i + 1 < pattern.length()) {
				char next = pattern.charAt(i + 1);
				if (next == 't' || next == 'p' || next == '%') {
					if (!literal.isEmpty()) {
						out.append(Component.literal(literal.toString()));
						literal.setLength(0);
					}
					if (next == 't') out.append(tag);
					else if (next == 'p') out.append(name);
					else literal.append('%');
					i++;
					continue;
				}
			}
			literal.append(c);
		}
		if (!literal.isEmpty()) out.append(Component.literal(literal.toString()));
		return out;
	}
}
