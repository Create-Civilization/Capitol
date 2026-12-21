package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.networking.ClientTeamDirectoryCache;
import com.createcivilization.capitol.common.data.TeamRole;
import com.createcivilization.capitol.common.managers.RoleRules;
import com.createcivilization.capitol.common.networking.packets.C2SAssignRole;
import com.createcivilization.capitol.common.networking.packets.C2SCreateRole;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteRole;
import com.createcivilization.capitol.common.networking.packets.C2SEditRole;
import com.createcivilization.capitol.common.networking.packets.C2SMoveRole;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class RolesSection extends ManagerSection {

	RolesSection(CapitolManagerMenu m) {
		super(m);
	}

	final Scroll roleScroll = new Scroll();
	final Scroll rolePermScroll = new Scroll();
	final Scroll rolePickScroll = new Scroll();

	// the Roles section's own state

	// The role whose page is open, or null while the section shows its list
	@Nullable
	Integer openRoleId;
	// True while the open role's member picker is up, so the page hands that over instead
	boolean rolePicking;
	// The members ticked in the picker, seeded from who already holds the role
	final Set<UUID> rolePicks = new LinkedHashSet<>();
	// The role-create dialog's own state, kept apart from the sub-tab dialog's
	boolean roleDialogOpen;
	int roleDialogColour;
	@Nullable
	PaperField roleDialogName;
	// The open role's rename field, and whether Delete has asked once already
	@Nullable
	PaperField roleName;
	boolean roleDeleteArmed;

	// A role's rank in the team: its place in the hierarchy, which is what Move up and down shift
	int roleRank(S2CTeamDirectory.RoleRow role) {
		List<S2CTeamDirectory.RoleRow> roles = m.directoryRoles();
		for (int i = 0; i < roles.size(); i++) {
			if (roles.get(i).id() == role.id()) return i + 1;
		}
		return 0;
	}

	// the Roles section

	// The role whose page is open, looked up fresh so a server update never leaves a stale copy
	@Nullable
	S2CTeamDirectory.RoleRow openRole() {
		if (openRoleId == null) return null;
		for (S2CTeamDirectory.RoleRow role : m.directoryRoles()) {
			if (role.id() == openRoleId) return role;
		}
		return null;
	}

	// Whether m viewer may change roles at all; the server has the final say on every action
	boolean canManageRoles() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		return directory != null && directory.canManageRoles();
	}

	// The owner role is fixed for everyone, ops included, so its fields are never offered
	boolean roleEditable(S2CTeamDirectory.RoleRow role) {
		return canManageRoles() && !TeamRole.OWNER_SYSTEM_KEY.equals(role.systemKey());
	}

	// The members the picker offers: everyone but the owner, whose roles cannot be touched
	List<S2CTeamDirectory.MemberRow> pickableMembers() {
		return m.directoryMembers().stream().filter(member -> !member.owner()).toList();
	}

	static boolean holdsRole(S2CTeamDirectory.MemberRow member, int roleId) {
		for (S2CTeamDirectory.RoleChip chip : member.roles()) {
			if (chip.id() == roleId) return true;
		}
		return false;
	}

	// The rename field's width: the page, less its ink margin and the Save chip beside it
	int roleFieldWidth() {
		return ROLE_RIGHT - (PAGE_INSET + 1) - m.chipWidth("screen.capitol.manager.roles.save") - 5;
	}

	// The Roles section: its list with the chip that makes a role
	@Override
	void addPage() {
		if (roleDialogOpen) {
			m.addInteractable(new RoleDialog(m));
			if (roleDialogName != null) {
				roleDialogName.init(m);
				m.addInteractable(roleDialogName);
			}
			return;
		}

		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) {
			m.addInteractable(new PlusChip(m, () -> m.leftPos + PAGE_WIDTH - PAGE_INSET - PLUS_WIDTH,
				() -> m.topPos + ROLE_TOP, "screen.capitol.manager.roles.add", this::openRoleDialog));
			m.addList("roles", new Scrollbar(m, roleScroll, () -> m.directoryRoles().size(),
				m.leftPos + ROLE_RIGHT + 1, m.topPos + ROLE_TOP,
				m.topPos + PAGE_HEIGHT - PAGE_INSET, BAR_PITCH), m.rowLeft(), BAR_HEIGHT);
			return;
		}

		int x = m.leftPos + PAGE_INSET;
		int y = m.topPos + ROLE_TOP;
		if (rolePicking) {
			m.addInteractable(m.control(x, y, "screen.capitol.manager.roles.back", this::closeRolePicks));
			int addX = x + m.chipWidth("screen.capitol.manager.roles.back") + 3;
			m.addInteractable(new PanelChip(m, addX, y, m.chipWidth("screen.capitol.manager.roles.add_players"),
				"screen.capitol.manager.roles.add_players", this::applyRolePicks, () -> !rolePicks.isEmpty()));
			m.addList("picks", new Scrollbar(m, rolePickScroll, () -> pickableMembers().size(),
				m.leftPos + ROLE_RIGHT + 1, m.topPos + ROLE_PICK_Y,
				m.topPos + PAGE_HEIGHT - PAGE_INSET, BAR_PITCH), m.rowLeft(), BAR_HEIGHT);
			return;
		}

		m.addInteractable(m.control(x, y, "screen.capitol.manager.roles.back", this::closeRole));
		boolean custom = role.systemKey() == null;
		if (custom) {
			int upX = x + m.chipWidth("screen.capitol.manager.roles.back") + 3;
			m.addInteractable(m.control(upX, y, "screen.capitol.manager.roles.up", () -> moveRole(role, 1)));
			int downX = upX + m.chipWidth("screen.capitol.manager.roles.up") + 3;
			m.addInteractable(m.control(downX, y, "screen.capitol.manager.roles.down", () -> moveRole(role, -1)));
		}
		String deleteKey = roleDeleteArmed
			? "screen.capitol.manager.roles.delete_ask"
			: "screen.capitol.manager.roles.delete";
		m.addInteractable(new PanelChip(m, m.leftPos + ROLE_RIGHT - m.chipWidth(deleteKey), y,
			m.chipWidth(deleteKey), deleteKey, this::pressDelete));

		if (roleEditable(role) && roleName != null) {
			m.addField(roleName);
			m.addInteractable(m.control(m.leftPos + ROLE_RIGHT - m.chipWidth("screen.capitol.manager.roles.save"),
				m.topPos + ROLE_NAME_Y, "screen.capitol.manager.roles.save", this::renameRole));
			for (int i = 0; i < ROLE_COLOURS.length; i++) m.addInteractable(new RoleSwatch(m, i, role));
		}

		if (custom) m.addInteractable(m.control(x, m.topPos + ROLE_BUTTON_Y,
			"screen.capitol.manager.roles.members", this::openRolePicks));

		m.addList("perms", new Scrollbar(m, rolePermScroll, () -> m.subClaimsSection.PERMISSIONS.size(),
			m.leftPos + ROLE_RIGHT + 1, m.topPos + ROLE_TOGGLES_Y,
			m.topPos + ROLE_TOGGLES_BOTTOM, TOGGLE_PITCH), m.leftPos + PAGE_INSET, TOGGLE_HEIGHT);
	}

	// The list's own row band, the picker's, and the switches' - the three the page can scroll
	int roleListRowAt(double mouseX, double mouseY) {
		return m.listRowAt(mouseX, mouseY, m.directoryRoles().size(), roleScroll, ROLE_TOP, ROW_WIDTH,
			PAGE_HEIGHT - PAGE_INSET);
	}

	int rolePickRowAt(double mouseX, double mouseY) {
		return m.listRowAt(mouseX, mouseY, pickableMembers().size(), rolePickScroll, ROLE_PICK_Y, ROW_WIDTH,
			PAGE_HEIGHT - PAGE_INSET);
	}

	int roleToggleRowAt(double mouseX, double mouseY) {
		if (mouseX < m.leftPos + PAGE_INSET || mouseX >= m.leftPos + ROLE_RIGHT) return -1;
		if (mouseY < m.topPos + ROLE_TOGGLES_Y || mouseY >= m.topPos + ROLE_TOGGLES_BOTTOM) return -1;
		int visible = m.visibleRows(ROLE_TOGGLES_Y, TOGGLE_PITCH, ROLE_TOGGLES_BOTTOM);
		return RowList.hit(rolePermScroll, m.subClaimsSection.PERMISSIONS.size(), visible, m.topPos + ROLE_TOGGLES_Y,
			TOGGLE_PITCH, TOGGLE_HEIGHT, mouseY);
	}

	// The wheel's list on m page: its roles, the picker's members, or the open role's switches
	@Nullable
	@Override
	Scroll scrollAt(int x, int y) {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return overRoleBand(ROLE_TOP, x, y) ? roleScroll : null;
		if (rolePicking) return overRoleBand(ROLE_PICK_Y, x, y) ? rolePickScroll : null;
		if (x < m.leftPos + PAGE_INSET || x >= m.leftPos + ROLE_RIGHT) return null;
		if (y < m.topPos + ROLE_TOGGLES_Y || y >= m.topPos + ROLE_TOGGLES_BOTTOM) return null;
		return rolePermScroll;
	}

	boolean overRoleBand(int topY, int x, int y) {
		return x >= m.rowLeft() && x < m.rowLeft() + ROW_WIDTH + HOVER_DROP
			&& y >= m.topPos + topY && y < m.topPos + PAGE_HEIGHT - PAGE_INSET;
	}

	// A click on a role row opens it; a click in the picker ticks or unticks that member
	@Override
	boolean clickRows(int x, int y) {
		if (roleDialogOpen) return false;
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) {
			int row = roleListRowAt(x, y);
			if (row < 0 || row >= m.directoryRoles().size()) return false;
			showRole(m.directoryRoles().get(row));
			return true;
		}
		if (!rolePicking) return false;
		int row = rolePickRowAt(x, y);
		List<S2CTeamDirectory.MemberRow> picks = pickableMembers();
		if (row < 0 || row >= picks.size()) return false;
		UUID player = picks.get(row).uuid();
		if (!rolePicks.remove(player)) rolePicks.add(player);
		m.lastClick = null;
		return true;
	}

	// Opens a role's own page, with its name already in the field
	void showRole(S2CTeamDirectory.RoleRow role) {
		openRoleId = role.id();
		rolePicking = false;
		roleDeleteArmed = false;
		rolePermScroll.offset = 0;
		rolePickScroll.offset = 0;
		roleName = new PaperField(m, "screen.capitol.manager.roles.name", RoleRules.NAME_MAX_LENGTH,
			() -> m.leftPos + PAGE_INSET + 1, () -> m.topPos + ROLE_NAME_Y, roleFieldWidth());
		roleName.setValue(role.name());
		roleName.onEnter(this::renameRole);
		m.rebuild();
	}

	@Override
	void reset() {
		openRoleId = null;
		rolePicking = false;
		roleDeleteArmed = false;
		roleDialogOpen = false;
		roleDialogName = null;
		roleName = null;
	}

	void closeRole() {
		openRoleId = null;
		rolePicking = false;
		roleDeleteArmed = false;
		roleName = null;
		m.lastClick = null;
		m.rebuild();
	}

	// Swaps the role's page for the team's members, the ones already holding it ticked
	void openRolePicks() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return;
		rolePicking = true;
		roleDeleteArmed = false;
		rolePicks.clear();
		for (S2CTeamDirectory.MemberRow member : pickableMembers()) {
			if (holdsRole(member, role.id())) rolePicks.add(member.uuid());
		}
		rolePickScroll.offset = 0;
		m.rebuild();
	}

	void closeRolePicks() {
		rolePicking = false;
		m.lastClick = null;
		m.rebuild();
	}

	// Sends one assignment per member whose tick no longer matches what they hold
	void applyRolePicks() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return;
		for (S2CTeamDirectory.MemberRow member : pickableMembers()) {
			boolean wanted = rolePicks.contains(member.uuid());
			if (wanted == holdsRole(member, role.id())) continue;
			PacketDistributor.sendToServer(new C2SAssignRole(member.uuid(), role.id(), wanted));
		}
		rolePicking = false;
		m.rebuild();
	}

	void renameRole() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null || roleName == null) return;
		String name = roleName.getValue().trim();
		if (name.isEmpty() || name.equals(role.name())) return;
		PacketDistributor.sendToServer(new C2SEditRole(role.id(), name, 0, 0, C2SEditRole.MASK_NAME));
	}

	void setRoleColour(S2CTeamDirectory.RoleRow role, int colour) {
		PacketDistributor.sendToServer(new C2SEditRole(role.id(), "", ROLE_COLOURS[colour], 0,
			C2SEditRole.MASK_COLOR));
	}

	void moveRole(S2CTeamDirectory.RoleRow role, int delta) {
		PacketDistributor.sendToServer(new C2SMoveRole(role.id(), delta));
	}

	// Delete asks once more before it sends, and the chip's own label carries the question
	void pressDelete() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return;
		if (!roleDeleteArmed) {
			roleDeleteArmed = true;
			m.rebuild();
			return;
		}
		PacketDistributor.sendToServer(new C2SDeleteRole(role.id()));
		closeRole();
	}

	void openRoleDialog() {
		roleDialogOpen = true;
		roleDialogColour = 0;
		roleDialogName = m.dialogField("screen.capitol.manager.roles.dialog.name", RoleRules.NAME_MAX_LENGTH);
		roleDialogName.onEnter(this::submitRoleDialog);
		m.rebuild();
		m.pendingFocus = roleDialogName;
	}

	void closeRoleDialog() {
		roleDialogOpen = false;
		roleDialogName = null;
		m.lastClick = null;
		m.rebuild();
	}

	// New roles start with no permissions, so nothing is handed out by accident
	void submitRoleDialog() {
		if (roleDialogName == null) return;
		String name = roleDialogName.getValue().trim();
		if (name.isEmpty()) return;
		PacketDistributor.sendToServer(new C2SCreateRole(name, ROLE_COLOURS[roleDialogColour], 0));
		closeRoleDialog();
	}

	// The page under the ribbon: the list, the open role, or the open role's picker
	@Override
	void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) {
			renderRoleList(guiGraphics, roleScroll.shown(roleListRowAt(mouseX, mouseY)));
			return;
		}
		if (rolePicking) {
			renderRolePicks(guiGraphics, rolePickScroll.shown(rolePickRowAt(mouseX, mouseY)));
			return;
		}
		renderRoleDetail(guiGraphics, role, rolePermScroll.shown(roleToggleRowAt(mouseX, mouseY)));
	}

	// The team's roles, each with its rank, its own colour and how many members hold it
	void renderRoleList(GuiGraphics guiGraphics, int hovered) {
		List<S2CTeamDirectory.RoleRow> rows = m.directoryRoles();
		int x = m.rowLeft();
		int visible = m.visibleRows(ROLE_TOP, BAR_PITCH);
		roleScroll.clamp(rows.size(), visible);
		if (rows.isEmpty()) {
			m.note(guiGraphics, "screen.capitol.manager.roles.empty", ROLE_TOP);
			return;
		}
		RowList.visit(roleScroll, rows.size(), visible, m.topPos + ROLE_TOP, BAR_PITCH, (index, y) -> {
			rowBlit(guiGraphics, x, y, index == hovered, Section.ROLES.colour());
			renderRoleRow(guiGraphics, rows.get(index), index + 1, x, y);
		});
	}

	// One role of the list: its rank, a chip of its own colour, its name and its member count
	void renderRoleRow(GuiGraphics guiGraphics, S2CTeamDirectory.RoleRow role, int rank, int x, int y) {
		int textY = y + (BAR_HEIGHT - font().lineHeight) / 2 + 1;
		String rankText = rank + ".";
		guiGraphics.drawString(font(), rankText, x + 4, textY, LABEL_INK, true);
		int swatchX = x + 4 + font().width(rankText) + 4;
		guiGraphics.fill(swatchX, y + (BAR_HEIGHT - ROLE_SWATCH) / 2,
			swatchX + ROLE_SWATCH, y + (BAR_HEIGHT + ROLE_SWATCH) / 2, 0xFF000000 | role.color());
		int nameX = swatchX + ROLE_SWATCH + 4;
		String count = String.valueOf(role.memberCount());
		int countX = x + ROW_WIDTH - 6 - font().width(count);
		String name = fit(role.name(), Math.max(8, countX - nameX - 4));
		guiGraphics.drawString(font(), name, nameX, textY, LABEL_INK, true);
		guiGraphics.drawString(font(), count, countX, textY, LABEL_INK, false);
	}

	// The picker: the team's members with the tick that adds each of them when Add is pressed
	void renderRolePicks(GuiGraphics guiGraphics, int hovered) {
		List<S2CTeamDirectory.MemberRow> rows = pickableMembers();
		int x = m.rowLeft();
		int visible = m.visibleRows(ROLE_PICK_Y, BAR_PITCH);
		rolePickScroll.clamp(rows.size(), visible);
		if (rows.isEmpty()) {
			m.note(guiGraphics, "screen.capitol.manager.roles.no_members", ROLE_PICK_Y);
			return;
		}
		RowList.visit(rolePickScroll, rows.size(), visible, m.topPos + ROLE_PICK_Y, BAR_PITCH, (index, y) -> {
			S2CTeamDirectory.MemberRow member = rows.get(index);
			rowBlit(guiGraphics, x, y, index == hovered, Section.ROLES.colour());
			m.mailSection.renderMailTick(guiGraphics, x + 4, y, rolePicks.contains(member.uuid()));
			m.mailSection.renderMailMember(guiGraphics, member, x, y);
		});
	}

	// The open role: its title and rank, its name field, its colours, then all of its switches
	void renderRoleDetail(GuiGraphics guiGraphics, S2CTeamDirectory.RoleRow role, int hovered) {
		int left = m.leftPos + PAGE_INSET;
		int right = m.leftPos + ROLE_RIGHT;

		Component title = Component.translatable("screen.capitol.manager.roles.detail", role.name());
		guiGraphics.drawString(font(), fit(title.getString(), right - left - 54),
			left + 1, m.topPos + ROLE_TITLE_Y, SEARCH_INK, false);
		Component rank = Component.translatable("screen.capitol.manager.roles.rank",
			roleRank(role), m.directoryRoles().size());
		guiGraphics.drawString(font(), rank, right - font().width(rank),
			m.topPos + ROLE_TITLE_Y, SEARCH_INK, false);

		if (roleName != null) {
			guiGraphics.fill(roleName.getX() - 1, roleName.getY() - 1,
				roleName.getX() + roleFieldWidth() + 1, roleName.getY() + BAR_HEIGHT + 1, SEARCH_EDGE);
		}

		boolean editable = roleEditable(role);
		int visible = m.visibleRows(ROLE_TOGGLES_Y, TOGGLE_PITCH, ROLE_TOGGLES_BOTTOM);
		rolePermScroll.clamp(m.subClaimsSection.PERMISSIONS.size(), visible);
		RowList.visit(rolePermScroll, m.subClaimsSection.PERMISSIONS.size(), visible, m.topPos + ROLE_TOGGLES_Y, TOGGLE_PITCH,
			(index, y) -> m.subClaimsSection.renderToggleRow(guiGraphics, m.subClaimsSection.PERMISSIONS.get(index), role.permissions(),
				editable, index == hovered, y, left, right));
	}
}
