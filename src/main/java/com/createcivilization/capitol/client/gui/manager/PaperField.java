package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.interactables.TextInputInteractable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.util.function.IntSupplier;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// A paper recess in the page, used by every field the Manager GUI has
final class PaperField extends TextInputInteractable {
	final CapitolManagerMenu m;

	final IntSupplier x;
	final IntSupplier y;
	final int width;
	final int height;
	final int lines;
	final Component placeholder;

	PaperField(CapitolManagerMenu m, String placeholderKey, int maxLength, IntSupplier x, IntSupplier y, int width) {
		this(m, placeholderKey, maxLength, x, y, width, BAR_HEIGHT, 1);
	}

	PaperField(CapitolManagerMenu m, String placeholderKey, int maxLength, IntSupplier x, IntSupplier y,
					   int width, int height, int lines) {
		super(SHEET.blit(BLANK_U, BLANK_V, ROW_WIDTH, BAR_HEIGHT).stretchedTo(width, height),
			Component.translatable(placeholderKey), 0, 0, null, SEARCH_INK, true);
		this.m = m;
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		this.lines = lines;
		this.placeholder = Component.translatable(placeholderKey);
		maxLength(maxLength);
	}

	@Override
	public int getX() {
		return x.getAsInt();
	}

	@Override
	public int getY() {
		return y.getAsInt();
	}

	@Override
	public void setX(int x) {
	}

	@Override
	public void setY(int y) {
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		int fieldX = getX();
		int fieldY = getY();
		// a one-pixel ink frame around a lighter parchment, so it sits in the page's theme
		guiGraphics.fill(fieldX, fieldY, fieldX + width, fieldY + height, SEARCH_EDGE);
		guiGraphics.fill(fieldX + 1, fieldY + 1, fieldX + width - 1, fieldY + height - 1, SEARCH_FILL);
		if (lines == 1) {
			super.render(guiGraphics);
			return;
		}
		renderWrapped(guiGraphics, fieldX + 3, fieldY + 3);
	}

	// A multi-line field draws whole wrapped lines and parks its caret at the end of them
	void renderWrapped(GuiGraphics guiGraphics, int textX, int lineY) {
		String value = getValue();
		boolean active = isActive();
		boolean blink = active && (System.currentTimeMillis() / 500) % 2 == 0;
		if (value.isEmpty()) {
			guiGraphics.drawString(font(), placeholder, textX, lineY, gray, true);
			if (blink) guiGraphics.drawString(font(), "_", textX, lineY, SEARCH_INK, true);
			return;
		}
		var rows = font().split(Component.literal(value), width - 6);
		int first = Math.max(0, rows.size() - lines);
		for (int i = first; i < rows.size(); i++, lineY += font().lineHeight) {
			guiGraphics.drawString(font(), rows.get(i), textX, lineY, SEARCH_INK, true);
		}
		if (blink) {
			guiGraphics.drawString(font(), "_", textX + font().width(rows.getLast()),
				lineY - font().lineHeight, SEARCH_INK, true);
		}
	}
}
