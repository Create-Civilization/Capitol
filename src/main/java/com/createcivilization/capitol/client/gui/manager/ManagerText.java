package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.common.data.Permission;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

// Everything the Manager does with words: fitting them in a space, wrapping them, and naming permissions.
// Every name or label goes through here, so a long player name or a long translation is cut the same way everywhere.
public final class ManagerText {

	private static final String ELLIPSIS = "...";

	private ManagerText() {}

	public static Font font() {
		return Minecraft.getInstance().font;
	}

	// The text cut to fit the width, with "..." on the end when something had to go
	public static String fit(String text, int width) {
		if (font().width(text) <= width) return text;
		int room = width - font().width(ELLIPSIS);
		if (room <= 0) return font().plainSubstrByWidth(text, Math.max(0, width));
		return font().plainSubstrByWidth(text, room) + ELLIPSIS;
	}

	// Breaks text into as many lines as it needs
	public static List<String> wrapAll(String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (word.isEmpty()) continue;
			String remaining = word;
			// a word wider than a line is broken across lines, not cut: a mail body keeps every character
			while (font().width(remaining) > width) {
				String part = font().plainSubstrByWidth(remaining, width);
				if (part.isEmpty()) break;
				if (!line.isEmpty()) {
					lines.add(line.toString());
					line = new StringBuilder();
				}
				lines.add(part);
				remaining = remaining.substring(part.length());
			}
			if (remaining.isEmpty()) continue;
			String candidate = line.isEmpty() ? remaining : line + " " + remaining;
			if (!line.isEmpty() && font().width(candidate) > width) {
				lines.add(line.toString());
				line = new StringBuilder(remaining);
			} else {
				line = new StringBuilder(candidate);
			}
		}
		if (!line.isEmpty()) lines.add(line.toString());
		return lines;
	}

	// The same, capped at three lines, so a long name cannot grow a panel past the page it sits on
	public static List<String> wrap(String text, int width) {
		List<String> lines = wrapAll(text, width);
		if (lines.size() <= 3) return lines;
		List<String> capped = new ArrayList<>(lines.subList(0, 3));
		capped.set(2, font().plainSubstrByWidth(capped.get(2), width - font().width("...")) + "...");
		return capped;
	}

	@Nullable
	public static UUID selfUuid() {
		return Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
	}

	// A permission's label: its name in words, so the toggles need no lang key each
	public static Component permissionLabel(Permission permission) {
		StringBuilder label = new StringBuilder();
		for (String word : permission.name().toLowerCase(Locale.ROOT).split("_")) {
			if (word.isEmpty()) continue;
			if (!label.isEmpty()) label.append(' ');
			label.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return Component.literal(label.toString());
	}
}
