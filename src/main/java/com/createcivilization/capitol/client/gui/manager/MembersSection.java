package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.networking.ClientTeamDirectoryCache;
import com.createcivilization.capitol.common.networking.packets.C2SInvitePlayer;
import com.createcivilization.capitol.common.networking.packets.C2SKickMember;
import com.createcivilization.capitol.common.networking.packets.C2SRevokeInvite;
import com.createcivilization.capitol.common.networking.packets.C2STransferLeadership;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;

// The Members section, for those who may kick, invite or hand out roles: the team's people (pick one to remove them
// or hand them the team) and the invitations still waiting for an answer. The server re-checks every action.
final class MembersSection extends ManagerSection {

	private static final int NAME_MAX = 16;

	final Scroll scroll = new Scroll();
	private final Scroll inviteScroll = new Scroll();
	private int subTab = MEMBERS_TAB_MEMBERS;
	// the member whose page is open in place of the list
	@Nullable
	private UUID open;

	private final PaperField inviteName = new PaperField(m, "screen.capitol.manager.members.invite_name", NAME_MAX,
		m::rowLeft, () -> m.topPos + m.searchY(), ROW_WIDTH - inviteChipWidth() - 3);

	MembersSection(CapitolManagerMenu m) {
		super(m);
		inviteName.onEnter(this::invite);
	}

	private int inviteChipWidth() {
		// read before the screen is laid out, so it measures with the game's own font
		return font().width(Component.translatable("screen.capitol.manager.members.invite")) + 8;
	}

	private int colour() {
		return Section.MEMBERS.colour();
	}

	@Nullable
	private S2CTeamDirectory directory() {
		return ClientTeamDirectoryCache.directory();
	}

	// the screen leaves the section, so the next visit starts on the list
	@Override
	void reset() {
		open = null;
	}

	// open member's row from the directory, so it follows kicks and role changes; null once they are gone
	@Nullable
	private S2CTeamDirectory.MemberRow openMember() {
		return open == null ? null : m.directoryMembers().stream().filter(row -> row.uuid().equals(open)).findFirst().orElse(null);
	}

	private List<S2CTeamDirectory.InviteRow> invites() {
		S2CTeamDirectory directory = directory();
		if (directory == null) return List.of();
		return directory.invites().stream().sorted(Comparator.comparing(row -> row.name().toLowerCase())).toList();
	}

	// building the page

	@Override
	void addPage() {
		m.addTabRow(List.of(
			m.tab(MEMBERS_TAB_MEMBERS, colour(), "screen.capitol.manager.members_tab.members", subTab == MEMBERS_TAB_MEMBERS, () -> openTab(MEMBERS_TAB_MEMBERS)),
			m.tab(MEMBERS_TAB_INVITES, colour(), "screen.capitol.manager.members_tab.invites", subTab == MEMBERS_TAB_INVITES, () -> openTab(MEMBERS_TAB_INVITES))));

		if (subTab == MEMBERS_TAB_INVITES) {
			m.addField(inviteName);
			boolean mayInvite = directory() != null && directory().canInvite();
			m.addInteractable(new PanelChip(m, m.rowLeft() + ROW_WIDTH - inviteChipWidth(), m.topPos + m.searchY(), inviteChipWidth(),
				"screen.capitol.manager.members.invite", this::invite,
				() -> mayInvite && !inviteName.getValue().trim().isEmpty()));
			m.addList("invites", m.railScrollbar(inviteScroll, () -> invites().size()), m.rowLeft(), BAR_HEIGHT);
			return;
		}
		if (openMember() != null) {
			addMemberControls();
			return;
		}
		m.addList("members", m.railScrollbar(scroll, () -> m.teamSection.members().size()), m.rowLeft(), BAR_HEIGHT);
		m.addField(m.searchField());
	}

	private void openTab(int tab) {
		if (subTab == tab) return;
		subTab = tab;
		open = null;
		m.rebuild();
	}

	// Back, Kick and Make leader, in a row under the tabs
	private void addMemberControls() {
		S2CTeamDirectory.MemberRow member = openMember();
		S2CTeamDirectory directory = directory();
		UUID self = selfUuid();
		boolean other = member != null && !member.uuid().equals(self);
		boolean mayKick = other && !member.owner() && directory != null && directory.canKick();
		boolean mayHandOver = other && self != null && m.isTeamOwner(self);

		int x = m.rowLeft();
		int y = m.topPos + m.searchY();
		m.addInteractable(m.control(x, y, "screen.capitol.manager.panel.back", () -> {
			open = null;
			m.rebuild();
		}));
		x += m.chipWidth("screen.capitol.manager.panel.back") + 3;
		m.addInteractable(new PanelChip(m, x, y, m.chipWidth("screen.capitol.manager.members.kick"),
			"screen.capitol.manager.members.kick", this::kick, () -> mayKick));
		x += m.chipWidth("screen.capitol.manager.members.kick") + 3;
		m.addInteractable(new PanelChip(m, x, y, m.chipWidth("screen.capitol.manager.members.make_leader"),
			"screen.capitol.manager.members.make_leader", this::makeLeader, () -> mayHandOver));
	}

	// actions

	private void invite() {
		String player = inviteName.getValue().trim();
		if (player.isEmpty()) return;
		PacketDistributor.sendToServer(new C2SInvitePlayer(player));
		inviteName.setValue("");
	}

	private void kick() {
		S2CTeamDirectory.MemberRow member = openMember();
		if (member == null) return;
		m.openConfirm(new ConfirmDialog(m, "screen.capitol.manager.members.kick.title",
			Component.translatable("screen.capitol.manager.members.kick.body", member.name()), null,
			"screen.capitol.manager.members.kick", () -> true, () -> {
				PacketDistributor.sendToServer(new C2SKickMember(member.uuid()));
				open = null;
				m.rebuild();
			}));
	}

	private void makeLeader() {
		S2CTeamDirectory.MemberRow member = openMember();
		if (member == null) return;
		m.openConfirm(new ConfirmDialog(m, "screen.capitol.manager.members.leader.title",
			Component.translatable("screen.capitol.manager.members.leader.body", member.name()), null,
			"screen.capitol.manager.members.make_leader", () -> true,
			() -> PacketDistributor.sendToServer(new C2STransferLeadership(member.uuid()))));
	}

	private void revoke(S2CTeamDirectory.InviteRow invite) {
		m.openConfirm(new ConfirmDialog(m, "screen.capitol.manager.members.revoke.title",
			Component.translatable("screen.capitol.manager.members.revoke.body", invite.name()), null,
			"screen.capitol.manager.members.revoke", () -> true,
			() -> PacketDistributor.sendToServer(new C2SRevokeInvite(invite.uuid()))));
	}

	// clicks and the wheel

	@Override
	boolean clickRows(int x, int y) {
		if (subTab == MEMBERS_TAB_INVITES) {
			int row = m.listRowAt(x, y, invites().size(), inviteScroll, m.listY(), ROW_WIDTH);
			if (row < 0) return false;
			revoke(invites().get(row));
			return true;
		}
		if (openMember() != null) return false;
		List<S2CTeamDirectory.MemberRow> rows = m.teamSection.members();
		int row = m.listRowAt(x, y, rows.size(), scroll, m.listY(), ROW_WIDTH);
		if (row < 0) return false;
		open = rows.get(row).uuid();
		m.rebuild();
		return true;
	}

	@Nullable
	@Override
	Scroll scrollAt(int x, int y) {
		if (!m.overList(x, y)) return null;
		return subTab == MEMBERS_TAB_INVITES ? inviteScroll : openMember() == null ? scroll : null;
	}

	// drawing

	@Override
	void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (subTab == MEMBERS_TAB_INVITES) {
			renderInvites(guiGraphics, mouseX, mouseY);
			return;
		}
		S2CTeamDirectory.MemberRow member = openMember();
		if (member != null) {
			renderMember(guiGraphics, member);
			return;
		}
		List<S2CTeamDirectory.MemberRow> rows = m.teamSection.members();
		int hovered = scroll.shown(m.listRowAt(mouseX, mouseY, rows.size(), scroll, m.listY(), ROW_WIDTH));
		m.teamSection.renderRows(guiGraphics, scroll, rows, hovered, colour());
	}

	private void renderInvites(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		List<S2CTeamDirectory.InviteRow> rows = invites();
		if (rows.isEmpty()) {
			m.note(guiGraphics, "screen.capitol.manager.members.no_invites", m.listY());
			return;
		}
		int hovered = inviteScroll.shown(m.listRowAt(mouseX, mouseY, rows.size(), inviteScroll, m.listY(), ROW_WIDTH));
		int x = m.rowLeft();
		RowList.visit(inviteScroll, rows.size(), m.visibleRows(m.listY(), BAR_PITCH), m.topPos + m.listY(), BAR_PITCH, (index, y) -> {
			rowBlit(guiGraphics, x, y, index == hovered, colour());
			m.renderFaceRow(guiGraphics, rows.get(index).uuid(), rows.get(index).name(), x, y, ROW_WIDTH);
		});
	}

	// the open member: their bar, whether they are online or lead the team, and the roles they hold
	private void renderMember(GuiGraphics guiGraphics, S2CTeamDirectory.MemberRow member) {
		int x = m.rowLeft();
		int y = m.topPos + m.listY();
		rowBlit(guiGraphics, x, y, false, colour());
		m.renderFaceRow(guiGraphics, member.uuid(), member.name(), x, y, ROW_WIDTH);

		y += BAR_PITCH + 2;
		String status = Component.translatable(member.owner() ? "screen.capitol.manager.members.leader"
			: member.online() ? "screen.capitol.manager.members.online" : "screen.capitol.manager.members.offline").getString();
		guiGraphics.drawString(font(), status, x + 1, y, SEARCH_INK, false);

		y += PROMPT_LINE_PITCH + 2;
		guiGraphics.drawString(font(), Component.translatable("screen.capitol.manager.members.roles"), x + 1, y, MUTED_INK, false);
		String roles = member.roles().isEmpty() ? "-"
			: String.join(", ", member.roles().stream().map(S2CTeamDirectory.RoleChip::name).toList());
		for (String line : wrap(roles, ROW_WIDTH - 2)) {
			y += PROMPT_LINE_PITCH;
			guiGraphics.drawString(font(), line, x + 1, y, SEARCH_INK, false);
		}
	}
}
