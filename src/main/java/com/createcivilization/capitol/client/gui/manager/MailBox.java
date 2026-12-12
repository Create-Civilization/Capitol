package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import com.createcivilization.capitol.common.data.MailSummary;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// One inbox message: a rounded paper box carrying its subject and unread dot
final class MailBox implements Interactable {
	final CapitolManagerMenu m;

	final int index;
	final MailSummary mail;
	boolean hovered;

	MailBox(CapitolManagerMenu m, int index, MailSummary mail) {
		this.m = m;
		this.index = index;
		this.mail = mail;
	}

	@Override
	public int getX() {
		return m.leftPos + INBOX_LEFT;
	}

	@Override
	public int getY() {
		return m.topPos + MAIL_TOP + index * (INBOX_BOX_HEIGHT + INBOX_GAP);
	}

	@Override
	public void setX(int x) {
	}

	@Override
	public void setY(int y) {
	}

	// the page is rebuilt around the cache, so the boxes have no hidden state to keep
	@Override
	public void hide() {
	}

	@Override
	public void show() {
	}

	@Override
	public boolean isHidden() {
		return false;
	}

	@Override
	public BoundingBox getBoundingBox() {
		int x = getX();
		int y = getY();
		return new BoundingBox(x, y, x + INBOX_WIDTH, y + INBOX_BOX_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		int x = getX();
		int y = getY();
		int right = x + INBOX_WIDTH;
		int bottom = y + INBOX_BOX_HEIGHT;
		int fill = hovered ? 0xFFFFF6DD : SEARCH_FILL;
		int edge = hovered ? SEARCH_INK : SEARCH_EDGE;

		// the paper is inset at the corners, so the rim reads as a curved outline
		guiGraphics.fill(x + 2, y + 1, right - 2, bottom - 1, fill);
		guiGraphics.fill(x + 1, y + 2, right - 1, bottom - 2, fill);
		guiGraphics.fill(x + 2, y, right - 2, y + 1, edge);
		guiGraphics.fill(x + 2, bottom - 1, right - 2, bottom, edge);
		guiGraphics.fill(x, y + 2, x + 1, bottom - 2, edge);
		guiGraphics.fill(right - 1, y + 2, right, bottom - 2, edge);
		guiGraphics.fill(x + 1, y + 1, x + 2, y + 2, edge);
		guiGraphics.fill(right - 2, y + 1, right - 1, y + 2, edge);
		guiGraphics.fill(x + 1, bottom - 2, x + 2, bottom - 1, edge);
		guiGraphics.fill(right - 2, bottom - 2, right - 1, bottom - 1, edge);

		int textX = x + 7;
		if (!mail.read()) {
			int dotY = y + (INBOX_BOX_HEIGHT - MAIL_UNREAD) / 2;
			guiGraphics.fill(textX, dotY, textX + MAIL_UNREAD, dotY + MAIL_UNREAD, SEARCH_EDGE);
			textX += MAIL_UNREAD + 3;
		}
		int textY = y + (INBOX_BOX_HEIGHT - font().lineHeight) / 2 + 1;
		String subject = fit(mail.subject(), Math.max(8, right - textX - 4));
		guiGraphics.drawString(font(), subject, textX, textY, SEARCH_INK, !mail.read());
	}

	@Override
	public void hovered(int x, int y) {
		if (m.modalOpen()) return;
		hovered = true;
	}

	@Override
	public void hoverLeave(int x, int y) {
		hovered = false;
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (m.modalOpen()) return null;
		m.mailSection.toggleMail(mail);
		return this;
	}

	@Override
	public @Nullable Component tooltip() {
		return m.modalOpen() ? null
			: Component.translatable("screen.capitol.manager.mail.from", m.mailSection.mailSender(mail));
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public @Nullable Component narration() {
		return Component.literal(mail.subject());
	}
}
