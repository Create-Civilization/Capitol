package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import com.createcivilization.capitol.client.networking.ClientMailCache;
import com.createcivilization.capitol.common.data.MailSummary;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// The reader: a parchment sheet over the list with the subject
final class MailReader implements Interactable {
	final CapitolManagerMenu m;

	MailReader(CapitolManagerMenu m) {
		this.m = m;
	}

	@Override
	public int getX() {
		return m.leftPos + MAIL_PANEL_LEFT;
	}

	@Override
	public int getY() {
		return m.topPos + MAIL_PANEL_TOP;
	}

	@Override
	public void setX(int x) {
	}

	@Override
	public void setY(int y) {
	}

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
		return new BoundingBox(getX(), getY(),
			m.leftPos + MAIL_PANEL_RIGHT, m.topPos + MAIL_PANEL_BOTTOM);
	}

	@Override
	public Interactable clickStart(int x, int y) {
		return this;
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		MailSummary row = m.mailSection.openMail;
		if (row == null) return;
		int left = m.leftPos + MAIL_PANEL_LEFT;
		int right = m.leftPos + MAIL_PANEL_RIGHT;
		int top = m.topPos + MAIL_PANEL_TOP;
		int bottom = m.topPos + MAIL_PANEL_BOTTOM;
		guiGraphics.fill(left, top, right, bottom, SEARCH_FILL);
		guiGraphics.fill(left, top, right, top + 1, SEARCH_EDGE);
		guiGraphics.fill(left, bottom - 1, right, bottom, SEARCH_EDGE);
		guiGraphics.fill(left, top, left + 1, bottom, SEARCH_EDGE);
		guiGraphics.fill(right - 1, top, right, bottom, SEARCH_EDGE);

		int textX = left + 5;
		int lineY = top + 5;
		// a long subject takes two lines at most, so the from/date line keeps its place above the body
		List<String> title = wrap(row.subject(), MAIL_READER_WIDTH);
		for (int i = 0; i < Math.min(2, title.size()); i++, lineY += PROMPT_LINE_PITCH) {
			guiGraphics.drawString(font(), title.get(i), textX, lineY, SEARCH_INK, false);
		}

		S2CMailBody body = ClientMailCache.openMail();
		boolean landed = body != null && body.id() == row.id();
		String from = landed ? body.senderName() : row.senderName();
		String team = landed ? body.teamName() : row.teamName();
		String who = from == null ? (team == null ? "-" : team)
			: team == null ? from : from + " (" + team + ")";
		Component date = Component.literal(m.mailSection.MAIL_DATE.format(
			Instant.ofEpochMilli(row.sentAt()).atZone(ZoneId.systemDefault())));
		int metaY = top + 5 + 2 * PROMPT_LINE_PITCH;
		Component fromLine = Component.translatable("screen.capitol.manager.mail.from", who);
		guiGraphics.drawString(font(), fit(fromLine.getString(), MAIL_READER_WIDTH),
			textX, metaY, SEARCH_INK, false);
		// the date gets its own line, so a long sender (and their team) is not squeezed against it
		guiGraphics.drawString(font(), date, textX, metaY + PROMPT_LINE_PITCH, MUTED_INK, false);

		if (!landed) {
			guiGraphics.drawString(font(), Component.translatable("screen.capitol.manager.mail.loading"),
				textX, m.topPos + MAIL_READER_TOP, MUTED_INK, false);
			return;
		}
		List<String> lines = m.mailSection.mailReaderLines();
		int visible = m.visibleRows(MAIL_READER_TOP, PROMPT_LINE_PITCH, MAIL_READER_BOTTOM);
		m.mailSection.mailBodyScroll.clamp(lines.size(), visible);
		int y = m.topPos + MAIL_READER_TOP;
		for (int i = 0; i < visible && m.mailSection.mailBodyScroll.offset + i < lines.size(); i++, y += PROMPT_LINE_PITCH) {
			guiGraphics.drawString(font(), lines.get(m.mailSection.mailBodyScroll.offset + i), textX, y, SEARCH_INK, false);
		}
	}
}
