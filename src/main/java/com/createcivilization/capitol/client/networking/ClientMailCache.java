package com.createcivilization.capitol.client.networking;

import com.createcivilization.capitol.common.data.MailSummary;
import com.createcivilization.capitol.common.networking.packets.S2CInboxPage;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Client-side mirror of what the server last told us about mail, so the Manager GUI
 * can render an unread badge without re-asking on every screen open.
 */
public final class ClientMailCache {

	private static int unread = 0;
	@Nullable
	private static S2CInboxPage lastPage;
	@Nullable
	private static S2CMailBody openMail;

	private ClientMailCache() {}

	public static int unread() {
		return unread;
	}

	public static void setUnread(int count) {
		unread = Math.max(0, count);
	}

	@Nullable
	public static S2CInboxPage lastPage() {
		return lastPage;
	}

	@Nullable
	public static S2CMailBody openMail() {
		return openMail;
	}

	public static void setPage(S2CInboxPage page) {
		lastPage = page;
	}

	public static void setOpenMail(S2CMailBody mail) {
		openMail = mail;
	}

	// Marks one cached row read, which is what opening it does on the server
	public static void markRead(long id) {
		S2CInboxPage page = lastPage;
		if (page == null) return;
		List<MailSummary> rows = new ArrayList<>(page.mails().size());
		boolean changed = false;
		for (MailSummary mail : page.mails()) {
			boolean wasUnread = mail.id() == id && !mail.read();
			if (wasUnread) changed = true;
			rows.add(wasUnread
				? new MailSummary(mail.id(), mail.senderName(), mail.teamName(), mail.subject(),
					mail.sentAt(), true, mail.external(), mail.recipients())
				: mail);
		}
		if (!changed) return;
		lastPage = new S2CInboxPage(page.box(), page.page(), Math.max(0, page.unread() - 1), rows);
		unread = Math.max(0, unread - 1);
	}

	/** Called on logout so a new session never shows stale mail. */
	public static void clear() {
		unread = 0;
		lastPage = null;
		openMail = null;
	}
}
