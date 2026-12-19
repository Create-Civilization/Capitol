package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import com.createcivilization.capitol.client.networking.ClientManagerState;
import net.minecraft.client.gui.GuiGraphics;
import java.util.List;
import java.util.Locale;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// The Team section: the member list, and for those who manage the team its own row of three tabs.
final class TeamSection extends ManagerSection {

	final Scroll scroll = new Scroll();
	// Which of the section's own three tabs is open; always one, and the member list by default
	int subTab = TEAM_TAB_MEMBERS;

	TeamSection(CapitolManagerMenu m) {
		super(m);
	}

	// Whether the section shows its own three tabs
	boolean hasTabs() {
		return m.selected == Section.TEAM && Permission.MANAGE_TEAM.hasPermission(ClientManagerState.permissions());
	}

	// Adds the tabs and the member list; false when the open tab holds no rows or field, so the page stops there
	boolean addPage() {
		if (hasTabs()) {
			addTabs();
			if (subTab != TEAM_TAB_MEMBERS) return false;
		}
		m.addList("team", m.railScrollbar(scroll, () -> members().size()), m.rowLeft(), BAR_HEIGHT);
		return true;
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
		subTab = index;
		m.rebuild();
	}

	private final Cached<List<S2CTeamDirectory.MemberRow>> filtered = new Cached<>();

	// Everyone in the team, alphabetical and narrowed by whatever is typed in the search bar
	List<S2CTeamDirectory.MemberRow> members() {
		return filtered.get(() -> {
			String query = m.searchField().getValue().trim().toLowerCase(Locale.ROOT);
			return m.directoryMembers().stream()
				.filter(member -> query.isEmpty() || member.name().toLowerCase(Locale.ROOT).contains(query))
				.toList();
		}, m.directoryMembers(), m.searchField().getValue());
	}

	// Only the member list has rows to draw; the other two tabs hold nothing yet and are left bare
	void render(GuiGraphics guiGraphics, int mouseRow) {
		if (hasTabs() && subTab != TEAM_TAB_MEMBERS) return;
		int hovered = scroll.shown(mouseRow);
		List<S2CTeamDirectory.MemberRow> rows = members();
		int x = m.rowLeft();
		RowList.visit(scroll, rows.size(), m.visibleRows(m.listY(), BAR_PITCH), m.topPos + m.listY(), BAR_PITCH, (index, y) -> {
			rowBlit(guiGraphics, x, y, index == hovered, Section.TEAM.colour());
			m.renderFaceRow(guiGraphics, rows.get(index).uuid(), rows.get(index).name(), x, y, ROW_WIDTH);
		});
	}
}
