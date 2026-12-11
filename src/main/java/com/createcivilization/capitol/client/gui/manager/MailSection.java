package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.networking.ClientManagerState;
import com.createcivilization.capitol.client.networking.ClientMailCache;
import com.createcivilization.capitol.client.networking.ClientTeamDirectoryCache;
import com.createcivilization.capitol.common.data.MailSummary;
import com.createcivilization.capitol.common.data.MailTargetKind;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.networking.packets.C2SMailAction;
import com.createcivilization.capitol.common.networking.packets.C2SOpenMail;
import com.createcivilization.capitol.common.networking.packets.C2SRequestInbox;
import com.createcivilization.capitol.common.networking.packets.C2SSendMail;
import com.createcivilization.capitol.common.networking.packets.S2CInboxPage;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

final class MailSection extends ManagerSection {

	MailSection(CapitolManagerMenu m) {
		super(m);
		// Enter in either message field sends, the way a chat line does
		mailSubject.onEnter(this::sendMail);
		mailBody.onEnter(this::sendMail);
	}

	static final DateTimeFormatter MAIL_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	// How many target rows fit between the kind tabs and the subject field
	static int mailTargetRows() {
		return (MAIL_TARGET_BOTTOM - MAIL_TARGET_Y) / BAR_PITCH;
	}
	int mailSubTab = MAIL_TAB_INBOX;	// Which of the Mail section's two fixed tabs is open, or -1 for none

	// The box the list last asked for, so one open of the tab asks once
	@Nullable
	String requestedMailBox;
	// The unread count the Mail tabs were built with, so a pushed change can refresh their tooltip
	int builtMailUnread = -1;
	// The inbox page the boxes were built from, so a landed page rebuilds them even if unread is unchanged
	@Nullable
	S2CInboxPage shownMailPage;
	// The mail whose reader is open, or null while the list shows
	@Nullable
	MailSummary openMail;
	// Which kind of target the Send page addresses; the first one the viewer may use is picked for them
	MailTargetKind mailKind = MailTargetKind.WHOLE_TEAM;
	final Set<UUID> mailRecipients = new LinkedHashSet<>();
	final Set<Integer> mailRoleIds = new LinkedHashSet<>();
	final Scroll mailTargetScroll = new Scroll();
	final Scroll mailBodyScroll = new Scroll();
	final PaperField mailTeam = new PaperField(m, "screen.capitol.manager.mail.team_name", 24,
		() -> m.leftPos + MAIL_FIELD_LEFT, () -> m.topPos + MAIL_TARGET_Y, MAIL_FIELD_WIDTH);
	final PaperField mailSubject = new PaperField(m, "screen.capitol.manager.mail.subject",
		Math.max(1, ClientManagerState.mailSubjectMax()), () -> m.leftPos + MAIL_FIELD_LEFT,
		() -> m.topPos + MAIL_SUBJECT_Y, MAIL_FIELD_WIDTH);
	final PaperField mailBody = new PaperField(m, "screen.capitol.manager.mail.body",
		Math.max(1, ClientManagerState.mailBodyMax()), () -> m.leftPos + MAIL_FIELD_LEFT,
		() -> m.topPos + MAIL_BODY_Y, MAIL_FIELD_WIDTH, MAIL_BODY_HEIGHT, 5);

	// The Mail section's two fixed tabs neither of them editable.
	void addMailTabs() {
		builtMailUnread = ClientMailCache.unread();
		m.addTabRow(List.of(
			m.tab(MAIL_TAB_INBOX, CAP_BLACK, mailInboxLabel(),
				mailSubTab == MAIL_TAB_INBOX, () -> selectMailSubTab(MAIL_TAB_INBOX)),
			m.tab(MAIL_TAB_SEND, CAP_BLACK, "screen.capitol.manager.mail_tab.send",
				mailSubTab == MAIL_TAB_SEND, () -> selectMailSubTab(MAIL_TAB_SEND))));
	}

	// The inbox tab's tooltip carries the unread count, which is the only place the Manager GUI shows it
	static Component mailInboxLabel() {
		Component label = Component.translatable("screen.capitol.manager.mail_tab.inbox");
		int unread = ClientMailCache.unread();
		return unread == 0 ? label : Component.empty().append(label).append(" (" + unread + ")");
	}

	// The page under those tabs: the inbox and its reader, or the compose form
	void addMailPage() {
		if (mailSubTab < 0) return;
		if (mailSubTab == MAIL_TAB_INBOX) {
			requestInbox();
			if (openMail != null) addMailReader();
			else addInboxBoxes();
			return;
		}

		List<MailTargetKind> kinds = mailKinds();
		if (kinds.isEmpty()) return;
		if (!kinds.contains(mailKind)) mailKind = kinds.getFirst();
		addMailKindTabs(kinds);
		if (mailKind == MailTargetKind.MEMBERS || mailKind == MailTargetKind.ROLES) {
			m.addInteractable(mailTargetBar());
		} else if (mailKind == MailTargetKind.EXTERNAL) {
			m.addField(mailTeam);
		}
		m.addField(mailSubject);
		m.addField(mailBody);
		int sendWidth = m.chipWidth("screen.capitol.manager.mail.send");
		m.addInteractable(new PanelChip(m, m.leftPos + (PAGE_WIDTH - sendWidth) / 2, m.topPos + MAIL_SEND_Y,
			sendWidth, "screen.capitol.manager.mail.send",
			this::sendMail, this::mailSendReady));
	}

	// The Send page's kind tabs, all in the Mail ribbon's black with their full names as tooltips
	void addMailKindTabs(List<MailTargetKind> kinds) {
		List<CornerTab> row = new ArrayList<>(kinds.size());
		for (int i = 0; i < kinds.size(); i++) {
			MailTargetKind kind = kinds.get(i);
			row.add(new CornerTab(m, i, m.rowLeft(), m.topPos + MAIL_TOP, CAP_BLACK,
				Component.translatable(kind.labelKey()), kind == mailKind, () -> selectMailKind(kind), null));
		}
		m.addTabRow(row);
	}

	// One clickable box per inbox mail; the page shows at most #INBOX_BOX_COUNT at once
	void addInboxBoxes() {
		List<MailSummary> rows = inboxMails();
		for (int i = 0; i < rows.size() && i < INBOX_BOX_COUNT; i++) {
			m.addInteractable(new MailBox(m, i, rows.get(i)));
		}
	}

	// The inbox asks for its first page when the tab opens, and once per open after that
	void requestInbox() {
		String box = S2CInboxPage.BOX_INBOX;
		if (box.equals(requestedMailBox)) return;
		requestedMailBox = box;
		PacketDistributor.sendToServer(new C2SRequestInbox(box, 0));
	}

	// Forgets the page it asked for, so the next rebuild fetches the inbox again
	void refreshInbox() {
		requestedMailBox = null;
		requestInbox();
	}

	// The reader's own two chips, on the page's bottom line under the message, and its scroll bar
	void addMailReader() {
		m.addInteractable(new MailReader(m));
		int x = m.leftPos + MAIL_PANEL_LEFT + 4;
		int y = m.topPos + MAIL_PANEL_BOTTOM - BUTTON_HEIGHT - 3;
		m.addInteractable(m.control(x, y, "screen.capitol.manager.panel.back", this::closeMail));
		m.addInteractable(m.control(x + m.chipWidth("screen.capitol.manager.panel.back") + 4, y,
			"screen.capitol.manager.dialog.delete", this::deleteOpenMail));
		m.addInteractable(new Scrollbar(m, mailBodyScroll, this::mailReaderLineCount,
			m.leftPos + MAIL_PANEL_RIGHT - SCROLLBAR_WIDTH - 2,
			m.topPos + MAIL_READER_TOP, m.topPos + MAIL_READER_BOTTOM, PROMPT_LINE_PITCH));
	}

	Scrollbar mailTargetBar() {
		return new Scrollbar(m, mailTargetScroll, this::mailTargetCount,
			m.rowLeft() + ROW_WIDTH + 2, m.topPos + MAIL_TARGET_Y,
			m.topPos + MAIL_TARGET_BOTTOM, BAR_PITCH);
	}

	void selectMailKind(MailTargetKind kind) {
		if (mailKind == kind) return;
		mailKind = kind;
		mailTargetScroll.offset = 0;
		m.lastClick = null;
		m.rebuild();
	}

	// Opens a mail's reader, or closes it when the same one is clicked again
	void toggleMail(MailSummary mail) {
		if (openMail != null && openMail.id() == mail.id()) {
			closeMail();
			return;
		}
		openMail = mail;
		mailBodyScroll.offset = 0;
		// opening it marks it read on the server; the cache does the same now so the list agrees
		ClientMailCache.markRead(mail.id());
		PacketDistributor.sendToServer(new C2SOpenMail(mail.id()));
		m.lastClick = null;
		m.rebuild();
	}

	void closeMail() {
		openMail = null;
		mailBodyScroll.offset = 0;
		m.lastClick = null;
		m.rebuild();
	}

	void deleteOpenMail() {
		if (openMail == null) return;
		PacketDistributor.sendToServer(new C2SMailAction(openMail.id(), C2SMailAction.ACTION_DELETE));
		openMail = null;
		mailBodyScroll.offset = 0;
		m.lastClick = null;
		// the row is gone, so the page is asked for again rather than leaving it on screen
		refreshInbox();
		m.rebuild();
	}

	// Every kind the viewer may address, in the order the Send page's tabs show them
	static List<MailTargetKind> mailKinds() {
		long permissions = ClientManagerState.permissions();
		List<MailTargetKind> kinds = new ArrayList<>(MailTargetKind.values().length);
		if (Permission.SEND_MAIL_MEMBERS.hasPermission(permissions)) kinds.add(MailTargetKind.MEMBERS);
		if (Permission.SEND_MAIL_ROLES.hasPermission(permissions)) kinds.add(MailTargetKind.ROLES);
		if (Permission.SEND_MAIL_TEAM_WIDE.hasPermission(permissions)) kinds.add(MailTargetKind.WHOLE_TEAM);
		if (ClientManagerState.mailExternal() && Permission.SEND_MAIL_EXTERNAL.hasPermission(permissions))
			kinds.add(MailTargetKind.EXTERNAL);
		return kinds;
	}

	int mailTargetCount() {
		return switch (mailKind) {
			case MEMBERS -> mailMembers().size();
			case ROLES -> mailRoles().size();
			default -> 0;
		};
	}

	// The team's members, ignoring the other pages' filters and leaving out the sender
	List<S2CTeamDirectory.MemberRow> mailMembers() {
		UUID self = selfUuid();
		return m.directoryMembers().stream()
			.filter(member -> self == null || !self.equals(member.uuid()))
			.toList();
	}

	// Only the roles a message may be addressed to, which is what the server allows as a group
	List<S2CTeamDirectory.RoleRow> mailRoles() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		if (directory == null) return List.of();
		return directory.roles().stream()
			.filter(S2CTeamDirectory.RoleRow::mailable)
			// a role nobody holds would only ever come back as "no valid recipients"
			.filter(role -> role.memberCount() > 0)
			.sorted(Comparator.comparing(role -> role.name().toLowerCase(Locale.ROOT)))
			.toList();
	}

	// Whether the compose form has what the server needs: a subject and something to address
	boolean mailSendReady() {
		if (mailSubject.getValue().trim().isEmpty()) return false;
		return switch (mailKind) {
			case MEMBERS -> !mailRecipients.isEmpty();
			case ROLES -> !mailRoleIds.isEmpty();
			case WHOLE_TEAM -> true;
			case EXTERNAL -> !mailTeam.getValue().trim().isEmpty();
		};
	}

	// Sends what the form holds
	void sendMail() {
		if (!mailSendReady()) return;
		List<UUID> recipients = mailKind == MailTargetKind.MEMBERS ? List.copyOf(mailRecipients) : List.of();
		List<Integer> roles = mailKind == MailTargetKind.ROLES ? List.copyOf(mailRoleIds) : List.of();
		String external = mailKind == MailTargetKind.EXTERNAL ? mailTeam.getValue().trim() : "";
		PacketDistributor.sendToServer(new C2SSendMail(mailKind.name(), recipients, roles, external,
			mailSubject.getValue().trim(), mailBody.getValue().trim()));
	}

	// The cached inbox page, which is the only box m page asks for
	List<MailSummary> inboxMails() {
		S2CInboxPage page = ClientMailCache.lastPage();
		if (page == null || !S2CInboxPage.BOX_INBOX.equalsIgnoreCase(page.box())) return List.of();
		return page.mails();
	}

	// The open mail's body, split to the reader's width; empty until the server's copy lands
	List<String> mailReaderLines() {
		MailSummary row = openMail;
		if (row == null) return List.of();
		S2CMailBody body = ClientMailCache.openMail();
		if (body == null || body.id() != row.id()) return List.of();
		return wrapAll(body.body().replace('\n', ' ').replace('\t', ' '), MAIL_READER_WIDTH);
	}

	int mailReaderLineCount() {
		return mailReaderLines().size();
	}

	// The Mail tabs toggle between the two
	void selectMailSubTab(int index) {
		mailSubTab = mailSubTab == index ? -1 : index;
		openMail = null;
		mailBodyScroll.offset = 0;
		mailTargetScroll.offset = 0;
		m.lastClick = null;
		// reopening the inbox asks for a fresh page, so mail that arrived since is in it
		if (mailSubTab == MAIL_TAB_INBOX) requestedMailBox = null;
		m.rebuild();
	}

	// The Send page's target row under the mouse, or -1; the inbox boxes answer for themselves
	int mailRowAt(double mouseX, double mouseY) {
		return mailTargetRowAt(mouseX, mouseY);
	}

	int mailTargetRowAt(double mouseX, double mouseY) {
		if (mailSubTab != MAIL_TAB_SEND) return -1;
		if (mailKind != MailTargetKind.MEMBERS && mailKind != MailTargetKind.ROLES) return -1;
		return m.listRowAt(mouseX, mouseY, mailTargetCount(), mailTargetScroll,
			MAIL_TARGET_Y, ROW_WIDTH, MAIL_TARGET_BOTTOM);
	}

	// The Send page's target band, which is the only mail list that can outgrow its space
	boolean overMailTargets(int x, int y) {
		if (mailSubTab != MAIL_TAB_SEND) return false;
		if (mailKind != MailTargetKind.MEMBERS && mailKind != MailTargetKind.ROLES) return false;
		return x >= m.rowLeft() && x < m.rowLeft() + ROW_WIDTH + HOVER_DROP
			&& y >= m.topPos + MAIL_TARGET_Y && y < m.topPos + MAIL_TARGET_BOTTOM;
	}

	// The reader's message area, where its wheel scrolls the body
	boolean overMailReader(int x, int y) {
		return openMail != null
			&& x >= m.leftPos + MAIL_PANEL_LEFT && x < m.leftPos + MAIL_PANEL_RIGHT
			&& y >= m.topPos + MAIL_READER_TOP && y < m.topPos + MAIL_READER_BOTTOM;
	}

	// Answers a click on the Send page's tick-list
	boolean clickMailRows(int x, int y) {
		if (mailSubTab != MAIL_TAB_SEND) return false;
		int row = mailTargetRowAt(x, y);
		if (row < 0 || row >= mailTargetCount()) return false;
		if (mailKind == MailTargetKind.MEMBERS) {
			S2CTeamDirectory.MemberRow member = mailMembers().get(row);
			if (!mailRecipients.remove(member.uuid())) mailRecipients.add(member.uuid());
			m.lastClick = null;
			return true;
		}
		S2CTeamDirectory.RoleRow role = mailRoles().get(row);
		if (!mailRoleIds.remove(role.id())) mailRoleIds.add(role.id());
		m.lastClick = null;
		return true;
	}

	// the mail section

	// The Mail page: the inbox boxes or the compose form, with the bare row of tabs between them
	void renderMail(GuiGraphics guiGraphics, int hovered) {
		if (mailSubTab < 0) return;
		if (mailSubTab == MAIL_TAB_INBOX) renderInbox(guiGraphics);
		else renderCompose(guiGraphics, hovered);
	}

	// The inbox's boxes draw themselves; only the empty note belongs to the page
	void renderInbox(GuiGraphics guiGraphics) {
		if (openMail == null && inboxMails().isEmpty()) {
			mailNote(guiGraphics, "screen.capitol.manager.mail.empty", MAIL_TOP);
		}
	}

	// The Send page: the open kind's name beside its tabs, then the targets its kind asks for
	void renderCompose(GuiGraphics guiGraphics, int hovered) {
		List<MailTargetKind> kinds = mailKinds();
		if (kinds.isEmpty()) {
			mailNote(guiGraphics, "screen.capitol.manager.mail.no_kinds", MAIL_TOP);
			return;
		}
		guiGraphics.drawString(font(), Component.translatable(mailKind.labelKey()),
			m.rowLeft() + kinds.size() * CAP_STEP + 9, m.topPos + MAIL_TOP + 3, SEARCH_INK, false);

		if (mailKind == MailTargetKind.MEMBERS || mailKind == MailTargetKind.ROLES) {
			renderMailTargets(guiGraphics, hovered);
			if (mailTargetCount() == 0) mailNote(guiGraphics, "screen.capitol.manager.mail.no_targets", MAIL_TARGET_Y);
		} else if (mailKind == MailTargetKind.WHOLE_TEAM) {
			mailNote(guiGraphics, "screen.capitol.manager.mail.whole_team", MAIL_TARGET_Y);
		}
	}

	// The Send page's tick-list: a face or a role name, and the tick that marks it as picked
	void renderMailTargets(GuiGraphics guiGraphics, int hovered) {
		int total = mailTargetCount();
		if (total == 0) return;
		int x = m.rowLeft();
		int y = m.topPos + MAIL_TARGET_Y;
		int visible = mailTargetRows();
		mailTargetScroll.clamp(total, visible);
		for (int i = 0; i < visible && mailTargetScroll.offset + i < total; i++, y += BAR_PITCH) {
			int index = mailTargetScroll.offset + i;
			rowBlit(guiGraphics, x, y, index == hovered, Section.MAIL.colour());
			if (mailKind == MailTargetKind.MEMBERS) {
				S2CTeamDirectory.MemberRow member = mailMembers().get(index);
				// the tick leads the row now, so the eye meets the control before the name
				renderMailTick(guiGraphics, x + 4, y, mailRecipients.contains(member.uuid()));
				renderMailMember(guiGraphics, member, x, y);
			} else {
				S2CTeamDirectory.RoleRow role = mailRoles().get(index);
				renderMailTick(guiGraphics, x + 4, y, mailRoleIds.contains(role.id()));
				renderMailRole(guiGraphics, role, x, y);
			}
		}
	}

	// A member target: the face the team list uses, then the name, with room left for the tick
	void renderMailMember(GuiGraphics guiGraphics, S2CTeamDirectory.MemberRow member, int x, int y) {
		// the tick owns the row's lead, so the face starts just past it
		int faceX = x + 4 + MAIL_TICK + 4;
		m.renderFace(guiGraphics, member.uuid(), faceX, y + (BAR_HEIGHT - FACE) / 2, FACE);
		int textX = faceX + FACE + ROW_GAP;
		String name = fit(member.name(), x + ROW_WIDTH - 6 - textX);
		guiGraphics.drawString(font(), name, textX, y + (BAR_HEIGHT - font().lineHeight) / 2 + 1,
			LABEL_INK, true);
	}

	// A role target: its name, and how many members the group would reach
	void renderMailRole(GuiGraphics guiGraphics, S2CTeamDirectory.RoleRow role, int x, int y) {
		int textY = y + (BAR_HEIGHT - font().lineHeight) / 2 + 1;
		// the tick sits before the rank, so a picked role reads at a glance
		String rank = "#" + m.rolesSection.roleRank(role);
		int rankX = x + 4 + MAIL_TICK + 4;
		guiGraphics.drawString(font(), rank, rankX, textY, LABEL_INK, false);
		int nameX = rankX + font().width(rank) + 4;
		String count = String.valueOf(role.memberCount());
		int countX = x + ROW_WIDTH - 6 - font().width(count);
		String name = fit(role.name(), countX - nameX - 4);
		guiGraphics.drawString(font(), name, nameX, textY, LABEL_INK, true);
		guiGraphics.drawString(font(), count, countX, textY, LABEL_INK, false);
	}

	// A box whose inside fills green once its target is picked, so a ticked row reads at a glance
	void renderMailTick(GuiGraphics guiGraphics, int x, int y, boolean on) {
		int top = y + (BAR_HEIGHT - MAIL_TICK) / 2;
		// the frame stays the same ink either way, so a ticked box is the same size as an empty one
		guiGraphics.fill(x, top, x + MAIL_TICK + 1, top + MAIL_TICK + 1, LABEL_INK);
		guiGraphics.fill(x + 1, top + 1, x + MAIL_TICK, top + MAIL_TICK, on ? TICK_GREEN : 0xFF1E1B18);
	}

	// A line of the page's own ink, used for every mail page that has nothing to list
	void mailNote(GuiGraphics guiGraphics, String key, int y) {
		Component note = Component.translatable(key);
		String text = fit(note.getString(), ROW_WIDTH - 6);
		guiGraphics.drawString(font(), text, m.rowLeft() + 3, m.topPos + y + 3, SEARCH_INK, false);
	}

	// The name a mail box's tooltip shows: its sender, or their team for system mail
	static String mailSender(MailSummary mail) {
		return mail.senderName() != null ? mail.senderName()
			: mail.teamName() != null ? mail.teamName() : "-";
	}
}
