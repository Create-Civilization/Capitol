package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.networking.ClientManagerState;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.networking.packets.C2SEditTeam;
import com.createcivilization.capitol.common.networking.packets.C2SLeaveTeam;
import com.createcivilization.capitol.common.networking.packets.C2SOpenManagerGui;
import com.createcivilization.capitol.common.networking.packets.C2SRequestDisband;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;

// The Team section, open to every member: the member list, the team's details (editable with Manage Team, with
// Leave and Disband beside them), and how much of its claim allowance is used.
final class TeamSection extends ManagerSection {

	// the tab the screen is reopened on, since saving the details reopens it for a fresh snapshot
	private static int lastSubTab = TEAM_TAB_MEMBERS;

	// a form row is its label, then its field
	private static final int LABEL_HEIGHT = 9;
	private static final int FORM_STEP = LABEL_HEIGHT + BAR_HEIGHT + ROW_GAP;
	private static final int DESCRIPTION_MAX = 128;

	final Scroll scroll = new Scroll();
	// Which of the section's own three tabs is open; always one
	int subTab = lastSubTab;

	private final PaperField name = formField("screen.capitol.manager.team.name", Team.NAME_MAX_LENGTH, 0);
	private final PaperField tag = formField("screen.capitol.manager.team.tag", Team.TAG_MAX_LENGTH, 1);
	private final PaperField description = formField("screen.capitol.manager.team.description", DESCRIPTION_MAX, 2);
	private boolean filled;

	TeamSection(CapitolManagerMenu m) {
		super(m);
	}

	private PaperField formField(String placeholderKey, int max, int row) {
		return new PaperField(m, placeholderKey, max, m::rowLeft,
			() -> m.topPos + m.searchY() + row * FORM_STEP + LABEL_HEIGHT, ROW_WIDTH);
	}

	// every member gets the tabs: details and claims are worth reading, and editing them is gated below
	boolean hasTabs() {
		return m.selected == Section.TEAM;
	}

	private boolean canEdit() {
		return Permission.MANAGE_TEAM.hasPermission(ClientManagerState.permissions());
	}

	@Override
	void addPage() {
		addTabs();
		if (subTab == TEAM_TAB_TEAM) addDetails();
		if (subTab != TEAM_TAB_MEMBERS) return;
		m.addList("team", m.railScrollbar(scroll, () -> members().size()), m.rowLeft(), BAR_HEIGHT);
		m.addField(m.searchField());
	}

	@Override
	Scroll scrollAt(int x, int y) {
		return subTab == TEAM_TAB_MEMBERS && m.overList(x, y) ? scroll : null;
	}

	// The three tabs, all in the Team ribbon's colour, none of them editable
	void addTabs() {
		m.addTabRow(List.of(
			m.tab(TEAM_TAB_MEMBERS, Section.TEAM.colour(), "screen.capitol.manager.team_tab.members",
				subTab == TEAM_TAB_MEMBERS, () -> select(TEAM_TAB_MEMBERS)),
			m.tab(TEAM_TAB_TEAM, Section.TEAM.colour(), "screen.capitol.manager.team_tab.team",
				subTab == TEAM_TAB_TEAM, () -> select(TEAM_TAB_TEAM)),
			m.tab(TEAM_TAB_CLAIMS, Section.TEAM.colour(), "screen.capitol.manager.team_tab.claims",
				subTab == TEAM_TAB_CLAIMS, () -> select(TEAM_TAB_CLAIMS))));
	}

	// The tabs never close: one is always open
	void select(int index) {
		if (subTab == index) return;
		subTab = lastSubTab = index;
		m.rebuild();
	}

	// Everyone in the team, alphabetical and narrowed by whatever is typed in the search bar
	List<S2CTeamDirectory.MemberRow> members() {
		String query = m.searchField().getValue().trim().toLowerCase(Locale.ROOT);
		return m.directoryMembers().stream()
			.filter(member -> query.isEmpty() || member.name().toLowerCase(Locale.ROOT).contains(query))
			.toList();
	}

	// the details tab

	// where the controls under the three form rows start
	private int controlsY() {
		return m.topPos + m.searchY() + 3 * FORM_STEP;
	}

	private void addDetails() {
		Team team = ClientManagerState.team();
		if (team == null) return;
		int x = m.rowLeft();
		int y = controlsY();
		if (canEdit()) {
			if (!filled) {
				name.setValue(team.getName());
				tag.setValue(team.getTag());
				description.setValue(team.getDescription());
				filled = true;
			}
			for (PaperField field : List.of(name, tag, description)) m.addField(field);
			m.addInteractable(chip(x, y, "screen.capitol.manager.team.save", this::save, this::formValid));
			y += CONTROL_HEIGHT + ROW_GAP;
		}
		boolean owner = isOwner();
		m.addInteractable(chip(x, y, "screen.capitol.manager.team.leave", this::leave, () -> !owner));
		if (Permission.DISBAND_TEAM.hasPermission(ClientManagerState.permissions())) {
			m.addInteractable(chip(x + m.chipWidth("screen.capitol.manager.team.leave") + 3, y,
				"screen.capitol.manager.team.disband", this::disband, () -> true));
		}
	}

	private PanelChip chip(int x, int y, String labelKey, Runnable action, BooleanSupplier ready) {
		return new PanelChip(m, x, y, m.chipWidth(labelKey), labelKey, action, ready);
	}

	private boolean isOwner() {
		UUID self = selfUuid();
		return self != null && m.isTeamOwner(self);
	}

	private boolean formValid() {
		return Team.isValidName(name.getValue().trim()) && Team.isValidTag(tag.getValue().trim());
	}

	// The server re-checks the name, tag and length. The screen is reopened after, so it shows what was kept.
	private void save() {
		Team team = ClientManagerState.team();
		if (team == null || !formValid()) return;
		PacketDistributor.sendToServer(new C2SEditTeam(name.getValue().trim(), tag.getValue().trim(),
			description.getValue().trim(), team.getColor().getRGB() & 0xFFFFFF));
		PacketDistributor.sendToServer(new C2SOpenManagerGui());
	}

	private void leave() {
		m.openConfirm(new ConfirmDialog(m, "screen.capitol.manager.team.leave.title",
			Component.translatable("screen.capitol.manager.team.leave.body"), null,
			"screen.capitol.manager.team.leave", () -> true, () -> {
				PacketDistributor.sendToServer(new C2SLeaveTeam(false, new UUID(0L, 0L)));
				m.onClose();
			}));
	}

	// typing the team's name is the confirmation; leaders who must approve are asked by the server first
	private void disband() {
		Team team = ClientManagerState.team();
		if (team == null) return;
		PaperField confirmName = m.dialogField("screen.capitol.manager.team.disband.type_name", Team.NAME_MAX_LENGTH, 58);
		m.openConfirm(new ConfirmDialog(m, "screen.capitol.manager.team.disband.title",
			Component.translatable("screen.capitol.manager.team.disband.body"), confirmName,
			"screen.capitol.manager.team.disband", () -> confirmName.getValue().equals(team.getName()), () -> {
				PacketDistributor.sendToServer(new C2SRequestDisband(confirmName.getValue()));
				m.onClose();
			}));
	}

	// drawing

	@Override
	void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		switch (subTab) {
			case TEAM_TAB_MEMBERS -> renderRows(guiGraphics, scroll, members(), scroll.shown(m.rowAt(mouseX, mouseY)), Section.TEAM.colour());
			case TEAM_TAB_TEAM -> renderDetails(guiGraphics);
			default -> renderClaims(guiGraphics);
		}
	}

	// A list of people as bars with a face and a name, scrolled by the list's own bar
	void renderRows(GuiGraphics guiGraphics, Scroll window, List<S2CTeamDirectory.MemberRow> rows, int hovered, int colour) {
		int x = m.rowLeft();
		RowList.visit(window, rows.size(), m.visibleRows(m.listY(), BAR_PITCH), m.topPos + m.listY(), BAR_PITCH, (index, y) -> {
			rowBlit(guiGraphics, x, y, index == hovered, colour);
			m.renderFaceRow(guiGraphics, rows.get(index).uuid(), rows.get(index).name(), x, y, ROW_WIDTH);
		});
	}

	private void renderDetails(GuiGraphics guiGraphics) {
		Team team = ClientManagerState.team();
		if (team == null) return;
		boolean editable = canEdit();
		String[] labels = {"name", "tag", "description"};
		String[] values = {team.getName(), team.getTag(), team.getDescription()};
		int x = m.rowLeft();
		int top = m.topPos + m.searchY();
		for (int i = 0; i < labels.length; i++) {
			int y = top + i * FORM_STEP;
			guiGraphics.drawString(font(), Component.translatable("screen.capitol.manager.team." + labels[i]),
				x + TEXT_INSET, y, SEARCH_INK, false);
			if (!editable) guiGraphics.drawString(font(), fit(values[i], ROW_WIDTH - 2 * TEXT_INSET),
				x + TEXT_INSET, y + LABEL_HEIGHT + 3, LABEL_INK, true);
		}
		// the team's colour, beside its name
		guiGraphics.fill(x + ROW_WIDTH - 8 - TEXT_INSET, top, x + ROW_WIDTH - TEXT_INSET, top + 8, team.getColor().getRGB() | 0xFF000000);
		if (isOwner()) {
			int noteY = controlsY() - m.topPos + (editable ? CONTROL_HEIGHT + ROW_GAP : 0) + CONTROL_HEIGHT;
			m.note(guiGraphics, Component.translatable("screen.capitol.manager.team.owner_note"), noteY, MUTED_INK);
		}
	}

	// read-only: how much of the team's claim allowance is used, and where its capitol stands
	private void renderClaims(GuiGraphics guiGraphics) {
		Team team = ClientManagerState.team();
		if (team == null) return;
		int x = m.rowLeft();
		int top = m.topPos + m.searchY();
		int used = team.getCurrentClaims();
		int max = team.getMaxClaims();

		Component label = Component.translatable("screen.capitol.manager.team.claims_used");
		// a team with no limit of its own is held only to the server's, which the client is not told
		Component count = Component.literal(max > 0 ? used + " / " + max : String.valueOf(used));
		guiGraphics.drawString(font(), label, x + TEXT_INSET, top, SEARCH_INK, false);
		guiGraphics.drawString(font(), count, x + ROW_WIDTH - TEXT_INSET - font().width(count), top, SEARCH_INK, false);

		int y = top - m.topPos + LABEL_HEIGHT + 1;
		if (max > 0) {
			int barY = m.topPos + y;
			paperBox(guiGraphics, x, barY, ROW_WIDTH, 10, SEARCH_FILL);
			int filledWidth = (ROW_WIDTH - 2) * Math.min(used, max) / max;
			guiGraphics.fill(x + 1, barY + 1, x + 1 + filledWidth, barY + 9, used >= max ? SWITCH_OFF : TICK_GREEN);
			m.note(guiGraphics, Component.translatable("screen.capitol.manager.team.claims_left", Math.max(0, max - used)),
				y + 10, MUTED_INK);
			y += 28;
		} else {
			m.note(guiGraphics, Component.translatable("screen.capitol.manager.team.claims_no_limit"), y, MUTED_INK);
			y += 30;
		}

		BlockPos capitol = team.getCapitolPos();
		if (capitol != null) {
			m.note(guiGraphics, Component.translatable("screen.capitol.manager.team.capitol",
				capitol.getX(), capitol.getY(), capitol.getZ()), y, SEARCH_INK);
		}
	}
}
