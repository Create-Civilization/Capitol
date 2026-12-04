package com.createcivilization.capitol.client.gui.screen;

import com.createcivilization.capitol.Capitol;
import com.createcivilization.capitol.client.gui.base.Asset;
import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import com.createcivilization.capitol.client.gui.base.SmartScreen;
import com.createcivilization.capitol.client.gui.interactables.TextInputInteractable;
import com.createcivilization.capitol.client.networking.ClientManagerState;
import com.createcivilization.capitol.client.networking.ClientMailCache;
import com.createcivilization.capitol.client.networking.ClientSubClaimCache;
import com.createcivilization.capitol.client.networking.ClientTeamDirectoryCache;
import com.createcivilization.capitol.common.data.MailLimits;
import com.createcivilization.capitol.common.data.MailSummary;
import com.createcivilization.capitol.common.data.MailTargetKind;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.SubClaimPlayerPermission;
import com.createcivilization.capitol.common.data.SubClaimSummary;
import com.createcivilization.capitol.common.data.TeamRole;
import com.createcivilization.capitol.common.data.TeamSubTab;
import com.createcivilization.capitol.common.managers.RoleRules;
import com.createcivilization.capitol.common.networking.packets.C2SAddSubClaimPlayer;
import com.createcivilization.capitol.common.networking.packets.C2SAssignRole;
import com.createcivilization.capitol.common.networking.packets.C2SCreateRole;
import com.createcivilization.capitol.common.networking.packets.C2SCreateSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteRole;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SEditRole;
import com.createcivilization.capitol.common.networking.packets.C2SMailAction;
import com.createcivilization.capitol.common.networking.packets.C2SMoveRole;
import com.createcivilization.capitol.common.networking.packets.C2SOpenMail;
import com.createcivilization.capitol.common.networking.packets.C2SRequestInbox;
import com.createcivilization.capitol.common.networking.packets.C2SRenameSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SRenameSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SRemoveSubClaimPlayer;
import com.createcivilization.capitol.common.networking.packets.C2SRequestSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.C2SRequestSubClaims;
import com.createcivilization.capitol.common.networking.packets.C2SRequestTeamDirectory;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimPermissions;
import com.createcivilization.capitol.common.networking.packets.C2SSendMail;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimPlayerPermission;
import com.createcivilization.capitol.common.networking.packets.C2STransferSubClaim;
import com.createcivilization.capitol.common.networking.packets.S2CInboxPage;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimsPage;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/**
 * The per-player Manager GUI, opened by {@code /capitol menu} and the open-menu keybind
 * rather than by a capitol block. Everything the Manager GUI is built from lives in this one
 * file: the slices of {@code manager_layout.png} it draws, the sections and their ribbons, the
 * ribbon row along the page's top edge, and the team section's contents.
 */
public class CapitolManagerMenu extends SmartScreen {

	// The page's top-left corner, centred on the screen as the sheet's own size
	private int leftPos, topPos;

	//the sheet

	public static final Asset SHEET = new Asset(
		ResourceLocation.fromNamespaceAndPath(Capitol.MOD_ID, "textures/gui/manager_layout.png"), 256, 256);

	private static final int PAGE_WIDTH = 149;
	private static final int PAGE_HEIGHT = 241;

	// P - the tall page, its own tight box on the sheet.
	private static final Asset.Blit PAGE = SHEET.blit(1, 1, PAGE_WIDTH, PAGE_HEIGHT);

	//The page's own border lines sit 2px in, so content starts just inside them.
	private static final int PAGE_INSET = 5;

	// the sheet's colours, indexed 0..4

	// one index per colour for whole sheet: verticals at column 151+19i and horizontal
	// bars on row 130+15i
	private static final int COLOUR_COLUMN = 151;
	private static final int COLOUR_PITCH = 19;
	private static final int BAR_U = 151;
	private static final int BAR_V = 130;
	private static final int BAR_PITCH = 15;
	private static final int BAR_HEIGHT = 14;

	// the (vertical?) hanging ribbons from the top of the page

	private static final int RIBBON_WIDTH = 18;
	private static final int SMALL_V = 75;
	private static final int SMALL_H = 31;
	private static final int LARGE_V = 1;
	private static final int LARGE_H = 73;
	private static final int RIBBON_PITCH = 22;

	/**
	 * This is how far (when player's mouse hovers over a ribbon) it extends. 
	 * The art is not re-cut: the same blit is drawn 3px longer from there, so a
	 * hanging ribbon grows downward and a horizontal one grows to the right.
	 */
	private static final int HOVER_DROP = 3;

	private static final int LABEL_INK = 0xFFFFFF;

	//A ribbon, small while its section is closed and large while it is the open one.
	private static Asset.Blit ribbon(int colour, boolean large) {
		int column = COLOUR_COLUMN + COLOUR_PITCH * colour;
		return large
			? SHEET.blit(column, LARGE_V, RIBBON_WIDTH, LARGE_H)
			: SHEET.blit(column, SMALL_V, RIBBON_WIDTH, SMALL_H);
	}

	//horizontal ribbons

	private static final int FACE = 8;
	private static final int ROW_GAP = 4;
	private static final int BAR_WIDTH = 65; // The horizontal ribbon art is cut, so that the forked bit is to its right.
	private static final int ROW_WIDTH = 105; 	//How wide a horizontal ribbon is, drawn stretched to this width.
	private static final int ROW_LEFT = -1; // how far the horizontal ribbons should start from the left of the page.

	// search field colour customisation

	// The page's parchment, a shade lighter, so the field reads as a recess in the paper
	private static final int SEARCH_FILL = 0xFFF5E7C8;

	// The dark ink the page's frame is drawn in
	private static final int SEARCH_EDGE = 0xFF4C4940;

	// Near-black paper ink for what has been typed
	private static final int SEARCH_INK = 0xFF3B3630;

	// Pale ink for a row the viewer may read but not act on
	private static final int MUTED_INK = 0xFF8A8578;

	// The green a picked box fills with, so a ticked row reads at a glance
	private static final int TICK_GREEN = 0xFF4E9A3C;

	// A clear 105x14 patch of the sheet: the field draws its own face, this is only its hit-box
	private static final int BLANK_U = 1;
	private static final int BLANK_V = 242;

	//how the horizontal ribbon is cut from the texture sheet
	private static Asset.Blit bar(int colour) {
		return SHEET.blit(BAR_U, BAR_V + BAR_PITCH * colour, BAR_WIDTH, BAR_HEIGHT)
			.stretchedTo(ROW_WIDTH, BAR_HEIGHT);
	}

	// in screen coordinates of the horizontal ribbons and the search field.
	private int rowLeft() {
		return this.leftPos + ROW_LEFT;
	}

	// How the ribbon extends when the mouse is hovering over it.
	private static void rowBlit(GuiGraphics guiGraphics, int x, int y, boolean hovered, int colour) {
		Asset.Blit bar = bar(colour);
		if (hovered) bar.renderBlit(guiGraphics, x, y, ROW_WIDTH + HOVER_DROP, BAR_HEIGHT);
		else bar.renderBlit(guiGraphics, x, y);
	}

	//the Team section's sub-tabs

	// The corner piece, cut once per colour.
	private static final int CAP_U = 217;
	private static final int CAP_V = 130;
	private static final int CAP_ART_W = 20;
	private static final int CAP_ART_PITCH = 14;
	private static final int CAP_WIDTH = 29;
	private static final int CAP_HEIGHT = 13;
	private static final int CAP_STEP = 22;		// How far apart two tabs start.
	private static final int CAP_LIFT = 3;		// How far an open tab extends
	// The Sub-claim section's two default tabs, black for team's and gold for your own.
	private static final int SUBTAB_ALL = 0;
	private static final int SUBTAB_MINE = 1;
	private static final int CAP_BLACK = 3;
	private static final int CAP_YELLOW = 4;
	// The Team section's own three tabs, shown only to viewers who may edit the team.
	private static final int TEAM_TAB_MEMBERS = 0;
	private static final int TEAM_TAB_TEAM = 1;
	private static final int TEAM_TAB_CLAIMS = 2;
	// The Mail section's two fixed tabs; fixed for everyone.
	private static final int MAIL_TAB_INBOX = 0;
	private static final int MAIL_TAB_SEND = 1;
	private static final int PLUS_WIDTH = 13;		// The add button at the edge of the ribbon.
	private static final int PLUS_GAP = 8;

	// the open sub-claim's detail panel

	// Where the panel starts, measured from the page's left edge
	private static final int DETAIL_LEFT = 18;
	private static final int DETAIL_RIGHT = PAGE_WIDTH - 7;

	// The tip a tucked row is cut back to
	private static final int TONGUE_SRC = 9;
	private static final int TONGUE_WIDTH = 15;

	// The panel's first content row, under the sub-tab row, and where its own tabs and list sit
	private static final int DETAIL_TOP = LARGE_H + 7 + CAP_HEIGHT + ROW_GAP;
	private static final int DETAIL_TABS_Y = DETAIL_TOP + 40;
	private static final int DETAIL_LIST_Y = DETAIL_TABS_Y + CAP_HEIGHT + ROW_GAP + 1;

	// One toggle row: its height, and the gap that separates it from the next
	private static final int TOGGLE_HEIGHT = 11;
	private static final int TOGGLE_PITCH = 13;

	// The line of controls a tab can carry above its rows: one chip tall, just under its tab row
	private static final int CONTROL_HEIGHT = 14;
	private static final int CONTROL_Y = DETAIL_TABS_Y + CAP_HEIGHT + 1;

	// The caps the panel's prompts type under, matched to the ones the server re-checks
	private static final int SUB_CLAIM_NAME_MAX = 32;
	private static final int PLAYER_NAME_MAX = 16;

	// The switch at the right of a toggle row: green when it is set, red when it is not
	private static final int SWITCH_WIDTH = 11;
	private static final int SWITCH_HEIGHT = 7;
	private static final int SWITCH_ON = 0xFF4F9D4A;
	private static final int SWITCH_OFF = 0xFFAE4A42;

	// How big another owner's face is drawn inside the round ribbon the header leads with
	private static final int OWNER_FACE = 10;

	// the round ribbon: the sheet's rounded banner piece, one per colour

	// The banner's own row on the sheet; its column is the same one the verticals use
	private static final int ROUND_V = 107;
	private static final int ROUND_WIDTH = 18;
	private static final int ROUND_HEIGHT = 22;

	// A round ribbon of one colour, cut at its own size rather than stretched
	private static Asset.Blit roundRibbon(int colour) {
		return SHEET.blit(COLOUR_COLUMN + COLOUR_PITCH * colour, ROUND_V, ROUND_WIDTH, ROUND_HEIGHT);
	}

	// The panel prompt's own layout: one text row under the title, then the two buttons
	private static final int PROMPT_ROW_Y = 20;
	private static final int PROMPT_LINE_PITCH = 10;
	private static final int PROMPT_BUTTON_GAP = 10;
	private static final int PROMPT_BOTTOM_PAD = 8;

	// The scroll bar: a recessed track at the list's right edge and the thumb that rides it
	private static final int SCROLLBAR_WIDTH = 3;

	// The panel's own three tabs, all in the sheet's yellow, none of them editable
	private static final int DETAIL_TAB_PERMISSIONS = 0;
	private static final int DETAIL_TAB_PLAYERS = 1;
	private static final int DETAIL_TAB_OTHER = 2;

	// The Other tab's two faces: its three buttons, or the member picker it swaps in
	private static final int OTHER_BUTTONS = 0;
	private static final int OTHER_TRANSFER = 1;

	// What the panel's modal is asking for: a username, a new name, or a confirmation
	private enum Prompt {
		ADD_PLAYER, RENAME_CLAIM, DELETE_CLAIM, REMOVE_PLAYER;

		// The two prompts that type into a field; the other two only ask once more
		private boolean asksForText() {
			return this == ADD_PLAYER || this == RENAME_CLAIM;
		}

		private String titleKey() {
			return "screen.capitol.manager.panel." + name().toLowerCase(Locale.ROOT) + "_title";
		}
	}

	// The forked tip of a row's bar
	private static Asset.Blit tip(int colour) {
		return SHEET.blit(BAR_U + BAR_WIDTH - TONGUE_SRC, BAR_V + BAR_PITCH * colour, TONGUE_SRC, BAR_HEIGHT)
			.stretchedTo(TONGUE_WIDTH, BAR_HEIGHT);
	}

	// the add-sub-tab dialog

	private static final int DIALOG_WIDTH = 121;
	private static final int DIALOG_HEIGHT = 102;
	private static final int DIALOG_TOP = 62;		// Just above centre, so its a page of its own laid over the manager
	private static final int DIALOG_HEIGHT_EDIT = 120; //for Edit/Delete buttons on the dialog box pop-up.
	private static final int SWATCH_STEP = 23;
	private static final int BUTTON_HEIGHT = 14;
	private static final int DIALOG_DIM = 0x80000000;	// aesthetic dimming of the manager behind the dialog panel, to keep it in focus

	// the Mail section's two pages

	// The row under the mail tabs: the inbox boxes start here and fill the page
	private static final int MAIL_TOP = LARGE_H + 7 + CAP_HEIGHT + ROW_GAP;

	// The inbox's boxes: one per mail, filling the page inside its border under the tabs
	private static final int INBOX_LEFT = PAGE_INSET;
	private static final int INBOX_RIGHT = PAGE_WIDTH - PAGE_INSET;
	private static final int INBOX_WIDTH = INBOX_RIGHT - INBOX_LEFT;
	private static final int INBOX_GAP = 2;
	private static final int INBOX_BOX_COUNT = MailLimits.INBOX_CAPACITY;
	private static final int INBOX_SPAN = PAGE_HEIGHT - PAGE_INSET - MAIL_TOP;
	private static final int INBOX_BOX_HEIGHT =
		(INBOX_SPAN - (INBOX_BOX_COUNT - 1) * INBOX_GAP) / INBOX_BOX_COUNT;

	// The Send page, top to bottom: the kind tabs, their targets, subject, message, then Send
	private static final int MAIL_TARGET_Y = MAIL_TOP + CAP_HEIGHT + ROW_GAP;
	private static final int MAIL_SUBJECT_Y = 151;
	private static final int MAIL_BODY_Y = 169;
	private static final int MAIL_BODY_HEIGHT = 49;
	private static final int MAIL_TARGET_BOTTOM = MAIL_SUBJECT_Y - ROW_GAP;
	private static final int MAIL_SEND_Y = PAGE_HEIGHT - PAGE_INSET - BUTTON_HEIGHT;

	// The reader's frame, laid over the list while a mail is open
	private static final int MAIL_PANEL_LEFT = 1;
	private static final int MAIL_PANEL_RIGHT = PAGE_WIDTH - 3;

	// The compose fields, the same width as a team row and set in the middle of the page
	private static final int MAIL_FIELD_WIDTH = ROW_WIDTH - 2;
	private static final int MAIL_FIELD_LEFT = (PAGE_WIDTH - MAIL_FIELD_WIDTH) / 2;
	private static final int MAIL_PANEL_TOP = MAIL_TOP - 4;
	private static final int MAIL_PANEL_BOTTOM = PAGE_HEIGHT - PAGE_INSET;
	private static final int MAIL_READER_TOP = MAIL_PANEL_TOP + 50;
	private static final int MAIL_READER_BOTTOM = MAIL_PANEL_BOTTOM - BUTTON_HEIGHT - 6;
	private static final int MAIL_READER_WIDTH = MAIL_PANEL_RIGHT - MAIL_PANEL_LEFT - 14;

	// The unread dot and the tick a picked target wears, both measured inside a row
	private static final int MAIL_UNREAD = 3;
	private static final int MAIL_TICK = 5;

	private static final DateTimeFormatter MAIL_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	// How many target rows fit between the kind tabs and the subject field
	private static int mailTargetRows() {
		return (MAIL_TARGET_BOTTOM - MAIL_TARGET_Y) / BAR_PITCH;
	}

	// the Roles section

	// The role list starts under the open ribbon, since the page carries no field of its own
	private static final int ROLE_TOP = LARGE_H + 7;

	// Where the role page's content stops, leaving its scroll bar its own column
	private static final int ROLE_RIGHT = PAGE_WIDTH - PAGE_INSET - SCROLLBAR_WIDTH - 1;

	// The role page, top to bottom: its title, its name field, its colour chips, then its switches
	private static final int ROLE_TITLE_Y = ROLE_TOP + CONTROL_HEIGHT + 5;
	private static final int ROLE_NAME_Y = ROLE_TITLE_Y + 10;
	private static final int ROLE_SWATCH_Y = ROLE_NAME_Y + BAR_HEIGHT + 5;
	private static final int ROLE_TOGGLES_Y = ROLE_SWATCH_Y + CAP_HEIGHT + 5;

	// The bottom line, where the role's member picker and its delete chip sit
	private static final int ROLE_BUTTON_Y = PAGE_HEIGHT - PAGE_INSET - CONTROL_HEIGHT;
	private static final int ROLE_TOGGLES_BOTTOM = ROLE_BUTTON_Y - 3;

	// The picker's rows start a control line under the page's top
	private static final int ROLE_PICK_Y = ROLE_TOP + CONTROL_HEIGHT + 5;

	// How big a role's own colour is drawn in its list row
	private static final int ROLE_SWATCH = 6;

	// The five role colours, the same inks the sheet cuts its ribbons and caps in
	private static final int[] ROLE_COLOURS = {0x5F1E1A, 0x263F2F, 0x1F3751, 0x413E3D, 0x61501C};

	// A cap piece of one colour, drawn at the given width
	private static Asset.Blit cap(int colour, int width) {
		return SHEET.blit(CAP_U, CAP_V + CAP_ART_PITCH * colour, CAP_ART_W, CAP_HEIGHT)
			.stretchedTo(width, CAP_HEIGHT);
	}

	//the sections

	/**
	 * One hanging ribbon. Declaration order is the column order, which puts the "Team" in the middle
	 * with "Members" and "Roles" to its left. {@code needed} is what the viewer must hold to see all 
	 * ribbons, so nobody sees a section they cannot use.
	 */
	private enum Section {

		MEMBERS("members", 0, Permission.KICK_MEMBERS, Permission.ASSIGN_ROLES, Permission.MANAGE_ROLES, Permission.INVITE_MEMBERS),
		ROLES("roles", 2, Permission.MANAGE_ROLES),
		TEAM("team", 1),
		MAIL("mail", 3),
		SUBCLAIMS("subclaims", 4);

		private final String id;
		private final int colour;
		private final Permission[] needed;

		Section(String id, int colour, Permission... needed) {
			this.id = id;
			this.colour = colour;
			this.needed = needed;
		}

		private int colour() {
			return colour;
		}

		// The column this section owns. Fixed, so hiding a gated ribbon cannot shuffle the row
		private int column() {
			return ordinal();
		}

		// Ungated sections are for everyone in the team; the rest need certain permissions.
		private boolean visible(long permissions) {
			if (needed.length == 0) return true;
			for (Permission permission : needed) {
				if (permission.hasPermission(permissions)) return true;
			}
			return false;
		}

		private Component title() {
			return Component.translatable("screen.capitol.manager.tab." + id);
		}
	}

	//the screen

	// The section the Manager GUI reopens on, kept as the section so hiding a ribbon can't pick the wrong one
	private static Section lastOpen = Section.TEAM;

	private final List<Section> sections;
	private final PaperField search = new PaperField("screen.capitol.manager.search", 64,
		this::rowLeft, () -> topPos + searchY(), ROW_WIDTH);
	private final PaperField subClaimSearch = new PaperField("screen.capitol.manager.search_subclaims", 64,
		this::rowLeft, () -> topPos + searchY(), ROW_WIDTH);
	private Section selected;
	private boolean membersRequested;
	private int openSubTab = -1; //which sub-tab is open, or -1 for member list. 0 is team's sub-claims, 1 is player's own, and 2 upwards are custom tabs.
	private int teamSubTab = TEAM_TAB_MEMBERS;	// Which of the Team section's own three tabs is open; always one, and the member list by default.
	private int mailSubTab = MAIL_TAB_INBOX;	// Which of the Mail section's two fixed tabs is open, or -1 for none

	// The box the list last asked for, so one open of the tab asks once
	@Nullable
	private String requestedMailBox;
	// The unread count the Mail tabs were built with, so a pushed change can refresh their tooltip
	private int builtMailUnread = -1;
	// The inbox page the boxes were built from, so a landed page rebuilds them even if unread is unchanged
	@Nullable
	private S2CInboxPage shownMailPage;
	// The mail whose reader is open, or null while the list shows
	@Nullable
	private MailSummary openMail;
	// Which kind of target the Send page addresses; the first one the viewer may use is picked for them
	private MailTargetKind mailKind = MailTargetKind.WHOLE_TEAM;
	private final Set<UUID> mailRecipients = new LinkedHashSet<>();
	private final Set<Integer> mailRoleIds = new LinkedHashSet<>();
	private final Scroll mailTargetScroll = new Scroll();
	private final Scroll mailBodyScroll = new Scroll();
	private final PaperField mailTeam = new PaperField("screen.capitol.manager.mail.team_name", 24,
		() -> this.leftPos + MAIL_FIELD_LEFT, () -> topPos + MAIL_TARGET_Y, MAIL_FIELD_WIDTH);
	private final PaperField mailSubject = new PaperField("screen.capitol.manager.mail.subject",
		Math.max(1, ClientManagerState.mailSubjectMax()), () -> this.leftPos + MAIL_FIELD_LEFT,
		() -> topPos + MAIL_SUBJECT_Y, MAIL_FIELD_WIDTH);
	private final PaperField mailBody = new PaperField("screen.capitol.manager.mail.body",
		Math.max(1, ClientManagerState.mailBodyMax()), () -> this.leftPos + MAIL_FIELD_LEFT,
		() -> topPos + MAIL_BODY_Y, MAIL_FIELD_WIDTH, MAIL_BODY_HEIGHT, 5);
	/**
	 * The list the open tab last asked the server for, as "who|name filter": the team's list and the
	 * player's own are two different reads, and a custom tab narrows the team's by its name. Will change later.
	 */
	@Nullable
	private String requestedSubClaimList;
	// How many custom tabs the row was built for, so one arriving from the server can add itself.
	private int builtTabCount = -1;
	private boolean dialogOpen;
	private int dialogColour = CAP_BLACK;
	/** The custom tab the dialog edits, or null while it is making a new one. */
	@Nullable
	private TeamSubTab dialogTab;
	/** True once the dialog has been asked to delete, so its buttons become the confirmation. */
	private boolean deleteConfirm;
	@Nullable
	private PaperField dialogName;
	// The field to focus once the click that opened its dialog has finished handing itself over
	@Nullable
	private Interactable pendingFocus;

	// the open sub-claim's detail panel

	// The sub-claim the panel is open on, or null while the page shows its list alone
	@Nullable
	private SubClaimSummary openSubClaim;
	// The panel's copy of that sub-claim's bits, remembered so a fresh one can raise a rebuild
	@Nullable
	private S2CSubClaimDetail detailShown;
	// Which of the panel's own three tabs is open
	private int detailTab = DETAIL_TAB_PERMISSIONS;
	// The player whose own set the Players tab has opened, or null while it lists them
	@Nullable
	private UUID detailPlayer;
	// Which face the Other tab shows: its three buttons, or the member picker it swaps in
	private int otherStep = OTHER_BUTTONS;
	// The modal the panel has raised, or null while none is up
	@Nullable
	private Prompt prompt;
	// The field that modal types into, for the two prompts that ask for text
	@Nullable
	private PaperField promptField;
	// each list's scroll position

	private final Scroll teamScroll = new Scroll();
	private final Scroll subClaimScroll = new Scroll();
	private final Scroll detailScroll = new Scroll();
	private final Scroll roleScroll = new Scroll();
	private final Scroll rolePermScroll = new Scroll();
	private final Scroll rolePickScroll = new Scroll();

	// the Roles section's own state

	// The role whose page is open, or null while the section shows its list
	@Nullable
	private Integer openRoleId;
	// True while the open role's member picker is up, so the page hands that over instead
	private boolean rolePicking;
	// The members ticked in the picker, seeded from who already holds the role
	private final Set<UUID> rolePicks = new LinkedHashSet<>();
	// The role-create dialog's own state, kept apart from the sub-tab dialog's
	private boolean roleDialogOpen;
	private int roleDialogColour;
	@Nullable
	private PaperField roleDialogName;
	// The open role's rename field, and whether Delete has asked once already
	@Nullable
	private PaperField roleName;
	private boolean roleDeleteArmed;

	public CapitolManagerMenu() {
		super(Component.translatable("screen.capitol.manager.title"));
		long permissions = ClientManagerState.permissions();
		this.sections = ClientManagerState.hasTeam()
			? Arrays.stream(Section.values())
				.filter(section -> section.visible(permissions))
				// mail is a server switch: with it off the section would only offer refusals
				.filter(section -> section != Section.MAIL || ClientManagerState.mailEnabled())
				.toList()
			: List.of();
		this.selected = sections.contains(lastOpen) ? lastOpen : sections.isEmpty() ? null : sections.getFirst();
		// the sub-claim section opens on the team's own list, so it is never a bare page on the first open
		if (this.selected == Section.SUBCLAIMS) this.openSubTab = SUBTAB_ALL;
		// Enter in either message field sends, the way a chat line does
		mailSubject.onEnter(this::sendMail);
		mailBody.onEnter(this::sendMail);
	}

	/*
	 * Where the row starts, measured over every section rather than the visible ones: the row
	 * stays centred on the page and a hidden ribbon leaves its column empty.
	 */
	private int rowInset() {
		int count = Section.values().length;
		int rowWidth = count * RIBBON_WIDTH + (count - 1) * (RIBBON_PITCH - RIBBON_WIDTH);
		return (PAGE_WIDTH - rowWidth) / 2;
	}

	@Override
	protected Asset.Blit getBackgroundBlit() {
		return PAGE;
	}

	@Override
	protected void init() {
		this.leftPos = (this.width - PAGE_WIDTH) / 2;
		this.topPos = (this.height - PAGE_HEIGHT) / 2;
		super.init();
		// a fresh screen asks for the member snapshot it draws; a resize reuses the one it has
		if (ClientManagerState.hasTeam() && !membersRequested) {
			membersRequested = true;
			PacketDistributor.sendToServer(new C2SRequestTeamDirectory());
		}
		rebuild();
	}

	// Keeps the interactables in step with the open section: the rows of tabs, plus the search field.
	private void rebuild() {
		getInteractableList().clear();
		for (Section section : sections) addInteractable(new RibbonTab(section));

		if (selected == Section.MAIL) {
			addMailTabs();
			addMailPage();
			return;
		}

		if (selected == Section.SUBCLAIMS) {
			builtTabCount = subTabs().size();
			addSubTabs();
			requestSubClaims();
			if (dialogOpen) {
				// the dialog is modal while it is up, so nothing else on the page takes a click. The field
				// steps out for the delete confirmation, where only the two buttons belong.
				addInteractable(new SubTabDialog());
				if (dialogName != null && !deleteConfirm) {
					dialogName.init(this);
					addInteractable(dialogName);
				}
				return;
			}
			// an open sub-claim takes over the right of the page
			if (openSubClaim != null) {
				addPanel();
				return;
			}
			addInteractable(railScrollbar(subClaimScroll, () -> subClaims().size()));
		} else if (selected == Section.ROLES) {
			addRolePage();
			return;
		} else if (selected == Section.TEAM) {
			if (teamHasTabs()) {
				addTeamTabs();
				// only the member list holds rows and a field, so the other two tabs stop here
				if (teamSubTab != TEAM_TAB_MEMBERS) return;
			}
			addInteractable(railScrollbar(teamScroll, () -> members().size()));
		} else {
			return;
		}

		addField(searchField());
	}

	// The panel's own controls, all that answers a click
	private void addPanel() {
		if (prompt != null) {
			// the modal covers the panel, so nothing behind it takes a click and its field stands alone
			addInteractable(new DetailDialog(prompt));
			if (promptField != null) {
				promptField.init(this);
				addInteractable(promptField);
			}
			return;
		}

		// a viewer who may not read this sub-claim gets its gated panel
		if (!canViewOpenSubClaim()) return;

		List<CornerTab> tabs = new ArrayList<>();
		tabs.add(panelTab(DETAIL_TAB_PERMISSIONS, "screen.capitol.manager.panel.permissions",
			detailTab == DETAIL_TAB_PERMISSIONS, () -> selectDetailTab(DETAIL_TAB_PERMISSIONS)));
		tabs.add(panelTab(DETAIL_TAB_PLAYERS, "screen.capitol.manager.panel.players",
			detailTab == DETAIL_TAB_PLAYERS, () -> selectDetailTab(DETAIL_TAB_PLAYERS)));
		if (canManageOpenSubClaim()) {
			tabs.add(panelTab(DETAIL_TAB_OTHER, "screen.capitol.manager.panel.other",
				detailTab == DETAIL_TAB_OTHER, () -> selectDetailTab(DETAIL_TAB_OTHER)));
		}
		addTabRow(tabs);

		int controlX = this.leftPos + DETAIL_LEFT + 2;
		int controlY = this.topPos + CONTROL_Y;
		// Back is navigation, so a read-only view keeps it
		boolean mayManage = canManageOpenSubClaim();
		if (detailTab == DETAIL_TAB_PLAYERS) {
			if (detailPlayer == null) {
				if (mayManage) addInteractable(control(controlX, controlY, "screen.capitol.manager.panel.add", this::openAddPlayer));
			} else {
				int back = controlX + chipWidth("screen.capitol.manager.panel.back");
				addInteractable(control(controlX, controlY, "screen.capitol.manager.panel.back", () -> selectPlayer(null)));
				if (mayManage) addInteractable(control(back + 3, controlY, "screen.capitol.manager.panel.remove", this::openRemovePlayer));
			}
		} else if (mayManage && detailTab == DETAIL_TAB_OTHER) {
			addOtherTab();
		}

		// the bar draws itself only when the tab's rows outgrow the panel, so it is always handed over
		addInteractable(new Scrollbar(detailScroll, this::detailRowCount,
			this.leftPos + DETAIL_RIGHT - SCROLLBAR_WIDTH - 1,
			this.topPos + detailListY(), this.topPos + PAGE_HEIGHT - PAGE_INSET, detailPitch()));
	}

	// Whether the viewer may read the open sub-claim's details at all
	private boolean canViewOpenSubClaim() {
		SubClaimSummary row = openSubClaim;
		UUID self = selfUuid();
		if (row == null || self == null) return false;
		if (self.equals(row.ownerUuid())) return true;
		if (isTeamOwner(self)) return true;
		long permissions = ClientManagerState.permissions();
		return Permission.VIEW_ALL_SUB_CLAIMS.hasPermission(permissions)
			|| Permission.MANAGE_SUB_CLAIMS_OTHERS.hasPermission(permissions);
	}

	// The Other tab: its three chips stacked in the panel, or the member picker the Transfer chip swaps in
	private void addOtherTab() {
		if (otherStep == OTHER_TRANSFER) {
			addInteractable(control(this.leftPos + DETAIL_LEFT + 2, this.topPos + CONTROL_Y,
				"screen.capitol.manager.panel.back", this::closeTransfer));
			return;
		}
		int x = this.leftPos + DETAIL_LEFT + 2;
		int width = DETAIL_RIGHT - DETAIL_LEFT - SCROLLBAR_WIDTH - 6;
		int y = this.topPos + detailListY() + 2;
		addInteractable(new PanelChip(x, y, width, "screen.capitol.manager.panel.delete_claim", this::openDeleteClaim));
		addInteractable(new PanelChip(x, y + CONTROL_HEIGHT + 4, width, "screen.capitol.manager.panel.transfer_claim", this::openTransfer));
		addInteractable(new PanelChip(x, y + 2 * (CONTROL_HEIGHT + 4), width, "screen.capitol.manager.panel.rename_claim", this::openRenameClaim));
	}

	// One chip of the panel's control line, as wide as its own label needs
	private PanelChip control(int x, int y, String labelKey, Runnable action) {
		return new PanelChip(x, y, chipWidth(labelKey), labelKey, action);
	}

	private int chipWidth(String labelKey) {
		return this.font.width(Component.translatable(labelKey)) + 8;
	}

	// Where the panel's rows start; a control line above them pushes them a line down
	private int detailListY() {
		return DETAIL_LIST_Y + (panelHasControls() ? CONTROL_HEIGHT + 2 : 0);
	}

	// Whether the panel's open tab draws a control line above its rows
	private boolean panelHasControls() {
		return detailTab == DETAIL_TAB_PLAYERS || (detailTab == DETAIL_TAB_OTHER && otherStep == OTHER_TRANSFER);
	}

	// One ink-ringed paper chip with a centred label; a chip out of season is left pale
	private void drawDialogButton(GuiGraphics guiGraphics, int x, int y, int width, Component label, boolean live) {
		guiGraphics.fill(x, y, x + width, y + BUTTON_HEIGHT, SEARCH_EDGE);
		guiGraphics.fill(x + 1, y + 1, x + width - 1, y + BUTTON_HEIGHT - 1, live ? SEARCH_FILL : 0xFFE4D9BE);
		guiGraphics.drawString(font, label, x + (width - font.width(label)) / 2,
			y + (BUTTON_HEIGHT - font.lineHeight) / 2 + 1, live ? SEARCH_INK : MUTED_INK, false);
	}

	// the Players tab

	// Opens or closes one player's own set inside the Players tab; null returns to the list
	private void selectPlayer(@Nullable UUID player) {
		detailPlayer = player;
		detailScroll.offset = 0;
		rebuild();
	}

	private void openAddPlayer() {
		openPrompt(Prompt.ADD_PLAYER);
	}

	private void openRemovePlayer() {
		openPrompt(Prompt.REMOVE_PLAYER);
	}

	// the Other tab

	private void openDeleteClaim() {
		openPrompt(Prompt.DELETE_CLAIM);
	}

	private void openRenameClaim() {
		openPrompt(Prompt.RENAME_CLAIM);
	}

	// Swaps the Other tab's three chips for the team's member list, the same rows the Team tab draws
	private void openTransfer() {
		otherStep = OTHER_TRANSFER;
		detailScroll.offset = 0;
		rebuild();
	}

	private void closeTransfer() {
		otherStep = OTHER_BUTTONS;
		detailScroll.offset = 0;
		rebuild();
	}

	// Hands the open sub-claim to one team-mate, which the picker's rows are for
	private void handOver(UUID newOwner) {
		if (openSubClaim == null) return;
		PacketDistributor.sendToServer(new C2STransferSubClaim(openSubClaim.id(), newOwner));
		closeDetail();
		refreshSubClaims();
		rebuild();
	}

	// the panel's one modal

	// Raises the panel's modal, prefilled where it repeats something already known
	private void openPrompt(Prompt which) {
		prompt = which;
		detailScroll.offset = 0;
		promptField = switch (which) {
			case ADD_PLAYER -> {
				// a name can be typed and sent in one go: Enter answers the prompt like its Add chip
				PaperField field = dialogField("screen.capitol.manager.panel.add_name", PLAYER_NAME_MAX);
				field.onEnter(this::submitPrompt);
				yield field;
			}
			case RENAME_CLAIM -> {
				PaperField field = dialogField("screen.capitol.manager.panel.rename_name", SUB_CLAIM_NAME_MAX);
				field.setValue(openSubClaim == null ? "" : openSubClaim.name());
				field.onEnter(this::submitPrompt);
				yield field;
			}
			default -> null;
		};
		rebuild();
		pendingFocus = promptField;
	}

	private void closePrompt() {
		prompt = null;
		promptField = null;
		lastClick = null;
		pendingFocus = null;
		rebuild();
	}

	// Sends whatever the modal was asking for; the server re-checks every one of these
	private void submitPrompt() {
		Prompt asking = prompt;
		if (asking == null || openSubClaim == null) return;
		String text = promptField == null ? "" : promptField.getValue().trim();
		if (asking.asksForText() && text.isEmpty()) return;

		UUID id = openSubClaim.id();
		switch (asking) {
			case ADD_PLAYER -> PacketDistributor.sendToServer(new C2SAddSubClaimPlayer(id, text));
			case RENAME_CLAIM -> {
				PacketDistributor.sendToServer(new C2SRenameSubClaim(id, text));
				refreshSubClaims();
			}
			case REMOVE_PLAYER -> {
				if (detailPlayer != null) PacketDistributor.sendToServer(new C2SRemoveSubClaimPlayer(id, detailPlayer));
			}
			case DELETE_CLAIM -> PacketDistributor.sendToServer(new C2SDeleteSubClaim(id));
		}

		closePrompt();
		if (asking == Prompt.DELETE_CLAIM) {
			// the row is gone, so the panel goes with it and the list is asked for again
			closeDetail();
			refreshSubClaims();
			rebuild();
		} else if (asking == Prompt.REMOVE_PLAYER) {
			selectPlayer(null);
		}
	}

	// Forgets the list it last asked for, so the server's fresh page is fetched again
	private void refreshSubClaims() {
		requestedSubClaimList = null;
		requestSubClaims();
	}

	// Re-points the open panel at the list's fresh copy of its row, or closes it when it is gone
	private void syncOpenSubClaim() {
		if (openSubClaim == null) return;
		for (SubClaimSummary row : subClaims()) {
			if (row.id().equals(openSubClaim.id())) {
				openSubClaim = row;
				return;
			}
		}
		closeDetail();
	}

	// Closes the panel and forgets the sub-claim it was showing
	private void closeDetail() {
		openSubClaim = null;
	}

	// Opens the panel on one of the listed sub-claims
	private void toggleDetail(SubClaimSummary row) {
		if (openSubClaim != null && openSubClaim.id().equals(row.id())) {
			closeDetail();
			rebuild();
			return;
		}
		openSubClaim = row;
		detailTab = DETAIL_TAB_PERMISSIONS;
		detailScroll.offset = 0;
		// the row's own bits show until the server's copy lands, so the panel is never blank
		if (canViewOpenSubClaim()) PacketDistributor.sendToServer(new C2SRequestSubClaimDetail(row.id()));
		rebuild();
	}

	// Switches the panel's own tab, which also drops the list the last one was showing
	private void selectDetailTab(int index) {
		if (detailTab == index) return;
		detailTab = index;
		detailScroll.offset = 0;
		rebuild();
	}

	// Whether the viewer may act on the open sub-claim: its owner, the team's, or a sub-claim editor
	private boolean canManageOpenSubClaim() {
		SubClaimSummary row = openSubClaim;
		UUID self = selfUuid();
		if (row == null || self == null) return false;
		if (self.equals(row.ownerUuid())) return true;
		if (isTeamOwner(self)) return true;
		return Permission.MANAGE_SUB_CLAIMS_OTHERS.hasPermission(ClientManagerState.permissions());
	}

	// Whether the open sub-claim belongs to the viewer, which is what its plain header is for
	private boolean isOwnSubClaim(SubClaimSummary row) {
		UUID self = selfUuid();
		return self != null && self.equals(row.ownerUuid());
	}

	// Whether a dialog or the panel's own prompt is covering the page, which makes the page modal
	private boolean modalOpen() {
		return dialogOpen || roleDialogOpen || prompt != null;
	}

	// Breaks text into as many lines as it needs
	private List<String> wrapAll(String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (word.isEmpty()) continue;
			String remaining = word;
			// a word wider than a line is broken across lines, not cut: a mail body keeps every character
			while (this.font.width(remaining) > width) {
				String part = this.font.plainSubstrByWidth(remaining, width);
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
			if (!line.isEmpty() && this.font.width(candidate) > width) {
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
	private List<String> wrap(String text, int width) {
		List<String> lines = wrapAll(text, width);
		if (lines.size() <= 3) return lines;
		List<String> capped = new ArrayList<>(lines.subList(0, 3));
		capped.set(2, this.font.plainSubstrByWidth(capped.get(2), width - this.font.width("...")) + "...");
		return capped;
	}

	// Whether the viewer leads the team, which the snapshot's own member rows carry
	private boolean isTeamOwner(UUID self) {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		if (directory == null) return false;
		for (S2CTeamDirectory.MemberRow member : directory.members()) {
			if (member.uuid().equals(self)) return member.owner();
		}
		return false;
	}

	@Nullable
	private static UUID selfUuid() {
		return Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
	}

	// The sub-claim's shared bits: the panel's own copy once it lands, the row's until then
	private long currentPermissions() {
		if (openSubClaim == null) return 0L;
		S2CSubClaimDetail detail = ClientSubClaimCache.lastDetail();
		if (detail != null && detail.id().equals(openSubClaim.id())) return detail.permissions();
		return openSubClaim.permissions();
	}

	// The players holding their own permission set on the open sub-claim
	private List<SubClaimPlayerPermission> detailPlayers() {
		if (openSubClaim == null) return List.of();
		S2CSubClaimDetail detail = ClientSubClaimCache.lastDetail();
		if (detail == null || !detail.id().equals(openSubClaim.id())) return List.of();
		return detail.players();
	}

	// The bits the open tab's switches act on: the sub-claim's shared set on the Permissions tab
	@Nullable
	private Long toggleBits() {
		if (detailTab == DETAIL_TAB_PERMISSIONS) return currentPermissions();
		if (detailTab != DETAIL_TAB_PLAYERS || detailPlayer == null) return null;
		for (SubClaimPlayerPermission row : detailPlayers()) {
			if (row.uuid().equals(detailPlayer)) return row.permissions();
		}
		return null;
	}

	// How many rows the panel's open tab lists, which is what its wheel and scroll bar walk
	private int detailRowCount() {
		if (detailTab == DETAIL_TAB_PERMISSIONS) return PERMISSIONS.size();
		if (detailTab == DETAIL_TAB_PLAYERS) {
			return detailPlayer == null ? detailPlayers().size() : PERMISSIONS.size();
		}
		if (detailTab == DETAIL_TAB_OTHER && otherStep == OTHER_TRANSFER)
			return canManageOpenSubClaim() ? members().size() : 0;
		return 0;
	}

	// The name of the player the Players tab has open, for the confirmation that asks about them
	private String detailPlayerName() {
		for (SubClaimPlayerPermission row : detailPlayers()) {
			if (row.uuid().equals(detailPlayer)) return row.name();
		}
		return "?";
	}

	// Every permission a sub-claim may grant, in declaration order
	private static final List<Permission> PERMISSIONS = Permission.subClaimPermissions();

	// A permission's label: its name in words, so the toggles need no lang key each
	private static Component permissionLabel(Permission permission) {
		StringBuilder label = new StringBuilder();
		for (String word : permission.name().toLowerCase(Locale.ROOT).split("_")) {
			if (word.isEmpty()) continue;
			if (!label.isEmpty()) label.append(' ');
			label.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return Component.literal(label.toString());
	}

	// How many rows of a list that starts at listY fit before the page's bottom edge
	private int visibleRows(int listY, int pitch) {
		return visibleRows(listY, pitch, PAGE_HEIGHT - PAGE_INSET);
	}

	// The same for a list with something under it: its rows may not run past bottomY
	private int visibleRows(int listY, int pitch, int bottomY) {
		int bottom = this.topPos + bottomY;
		return Math.max(1, (bottom - (this.topPos + listY)) / pitch);
	}

	// The row of corner tabs: the two defaults, the team's customs, then the chip that adds one
	private void addSubTabs() {
		List<TeamSubTab> customs = subTabs();
		List<Interactable> row = new ArrayList<>();
		if (plusIndex() >= 0) row.add(new TabPlus(plusIndex()));
		for (int i = 0; i < customs.size(); i++) {
			int index = 2 + i;
			TeamSubTab tab = customs.get(i);
			// a custom tab is the only editable kind, so it is the only one with a right-click action
			row.add(new CornerTab(index, rowLeft(), this.topPos + subTabY(), subTabColour(index),
				Component.literal(tab.name()), index == openSubTab,
				() -> selectSubTab(index), () -> openEditDialog(index)));
		}
		row.add(new CornerTab(SUBTAB_MINE, rowLeft(), this.topPos + subTabY(), subTabColour(SUBTAB_MINE),
			Component.translatable("screen.capitol.manager.subtab.mine"), SUBTAB_MINE == openSubTab,
			() -> selectSubTab(SUBTAB_MINE), null));
		row.add(new CornerTab(SUBTAB_ALL, rowLeft(), this.topPos + subTabY(), subTabColour(SUBTAB_ALL),
			Component.translatable("screen.capitol.manager.subtab.all"), SUBTAB_ALL == openSubTab,
			() -> selectSubTab(SUBTAB_ALL), null));
		// left-most last, so no piece can end up drawn over the tab to its right
		row.sort(Comparator.comparingInt(Interactable::getX).reversed());
		row.forEach(this::addInteractable);
	}

	// The Mail section's two fixed tabs neither of them editable.
	private void addMailTabs() {
		builtMailUnread = ClientMailCache.unread();
		addTabRow(List.of(
			tab(MAIL_TAB_INBOX, CAP_BLACK, mailInboxLabel(),
				mailSubTab == MAIL_TAB_INBOX, () -> selectMailSubTab(MAIL_TAB_INBOX)),
			tab(MAIL_TAB_SEND, CAP_BLACK, "screen.capitol.manager.mail_tab.send",
				mailSubTab == MAIL_TAB_SEND, () -> selectMailSubTab(MAIL_TAB_SEND))));
	}

	// The inbox tab's tooltip carries the unread count, which is the only place the Manager GUI shows it
	private static Component mailInboxLabel() {
		Component label = Component.translatable("screen.capitol.manager.mail_tab.inbox");
		int unread = ClientMailCache.unread();
		return unread == 0 ? label : Component.empty().append(label).append(" (" + unread + ")");
	}

	// The page under those tabs: the inbox and its reader, or the compose form
	private void addMailPage() {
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
			addInteractable(mailTargetBar());
		} else if (mailKind == MailTargetKind.EXTERNAL) {
			addField(mailTeam);
		}
		addField(mailSubject);
		addField(mailBody);
		int sendWidth = chipWidth("screen.capitol.manager.mail.send");
		addInteractable(new PanelChip(this.leftPos + (PAGE_WIDTH - sendWidth) / 2, this.topPos + MAIL_SEND_Y,
			sendWidth, "screen.capitol.manager.mail.send",
			this::sendMail, this::mailSendReady));
	}

	// A paper field, handed the screen so it can draw its caret, then the page so it can be clicked
	private void addField(PaperField field) {
		field.init(this);
		addInteractable(field);
	}

	// The Send page's kind tabs, all in the Mail ribbon's black with their full names as tooltips
	private void addMailKindTabs(List<MailTargetKind> kinds) {
		List<CornerTab> row = new ArrayList<>(kinds.size());
		for (int i = 0; i < kinds.size(); i++) {
			MailTargetKind kind = kinds.get(i);
			row.add(new CornerTab(i, rowLeft(), this.topPos + MAIL_TOP, CAP_BLACK,
				Component.translatable(kind.labelKey()), kind == mailKind, () -> selectMailKind(kind), null));
		}
		addTabRow(row);
	}

	// One clickable box per inbox mail; the page shows at most #INBOX_BOX_COUNT at once
	private void addInboxBoxes() {
		List<MailSummary> rows = inboxMails();
		for (int i = 0; i < rows.size() && i < INBOX_BOX_COUNT; i++) {
			addInteractable(new MailBox(i, rows.get(i)));
		}
	}

	// The inbox asks for its first page when the tab opens, and once per open after that
	private void requestInbox() {
		String box = S2CInboxPage.BOX_INBOX;
		if (box.equals(requestedMailBox)) return;
		requestedMailBox = box;
		PacketDistributor.sendToServer(new C2SRequestInbox(box, 0));
	}

	// Forgets the page it asked for, so the next rebuild fetches the inbox again
	private void refreshInbox() {
		requestedMailBox = null;
		requestInbox();
	}

	// The reader's own two chips, on the page's bottom line under the message, and its scroll bar
	private void addMailReader() {
		addInteractable(new MailReader());
		int x = this.leftPos + MAIL_PANEL_LEFT + 4;
		int y = this.topPos + MAIL_PANEL_BOTTOM - BUTTON_HEIGHT - 3;
		addInteractable(control(x, y, "screen.capitol.manager.panel.back", this::closeMail));
		addInteractable(control(x + chipWidth("screen.capitol.manager.panel.back") + 4, y,
			"screen.capitol.manager.dialog.delete", this::deleteOpenMail));
		addInteractable(new Scrollbar(mailBodyScroll, this::mailReaderLineCount,
			this.leftPos + MAIL_PANEL_RIGHT - SCROLLBAR_WIDTH - 2,
			this.topPos + MAIL_READER_TOP, this.topPos + MAIL_READER_BOTTOM, PROMPT_LINE_PITCH));
	}

	private Scrollbar mailTargetBar() {
		return new Scrollbar(mailTargetScroll, this::mailTargetCount,
			rowLeft() + ROW_WIDTH + 2, this.topPos + MAIL_TARGET_Y,
			this.topPos + MAIL_TARGET_BOTTOM, BAR_PITCH);
	}

	private void selectMailKind(MailTargetKind kind) {
		if (mailKind == kind) return;
		mailKind = kind;
		mailTargetScroll.offset = 0;
		lastClick = null;
		rebuild();
	}

	// Opens a mail's reader, or closes it when the same one is clicked again
	private void toggleMail(MailSummary mail) {
		if (openMail != null && openMail.id() == mail.id()) {
			closeMail();
			return;
		}
		openMail = mail;
		mailBodyScroll.offset = 0;
		// opening it marks it read on the server; the cache does the same now so the list agrees
		ClientMailCache.markRead(mail.id());
		PacketDistributor.sendToServer(new C2SOpenMail(mail.id()));
		lastClick = null;
		rebuild();
	}

	private void closeMail() {
		openMail = null;
		mailBodyScroll.offset = 0;
		lastClick = null;
		rebuild();
	}

	private void deleteOpenMail() {
		if (openMail == null) return;
		PacketDistributor.sendToServer(new C2SMailAction(openMail.id(), C2SMailAction.ACTION_DELETE));
		openMail = null;
		mailBodyScroll.offset = 0;
		lastClick = null;
		// the row is gone, so the page is asked for again rather than leaving it on screen
		refreshInbox();
		rebuild();
	}

	// Every kind the viewer may address, in the order the Send page's tabs show them
	private static List<MailTargetKind> mailKinds() {
		long permissions = ClientManagerState.permissions();
		List<MailTargetKind> kinds = new ArrayList<>(MailTargetKind.values().length);
		if (Permission.SEND_MAIL_MEMBERS.hasPermission(permissions)) kinds.add(MailTargetKind.MEMBERS);
		if (Permission.SEND_MAIL_ROLES.hasPermission(permissions)) kinds.add(MailTargetKind.ROLES);
		if (Permission.SEND_MAIL_TEAM_WIDE.hasPermission(permissions)) kinds.add(MailTargetKind.WHOLE_TEAM);
		if (ClientManagerState.mailExternal() && Permission.SEND_MAIL_EXTERNAL.hasPermission(permissions))
			kinds.add(MailTargetKind.EXTERNAL);
		return kinds;
	}

	private int mailTargetCount() {
		return switch (mailKind) {
			case MEMBERS -> mailMembers().size();
			case ROLES -> mailRoles().size();
			default -> 0;
		};
	}

	// The team's members, ignoring the other pages' filters and leaving out the sender
	private List<S2CTeamDirectory.MemberRow> mailMembers() {
		UUID self = selfUuid();
		return directoryMembers().stream()
			.filter(member -> self == null || !self.equals(member.uuid()))
			.toList();
	}

	// Only the roles a message may be addressed to, which is what the server allows as a group
	private List<S2CTeamDirectory.RoleRow> mailRoles() {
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
	private boolean mailSendReady() {
		if (mailSubject.getValue().trim().isEmpty()) return false;
		return switch (mailKind) {
			case MEMBERS -> !mailRecipients.isEmpty();
			case ROLES -> !mailRoleIds.isEmpty();
			case WHOLE_TEAM -> true;
			case EXTERNAL -> !mailTeam.getValue().trim().isEmpty();
		};
	}

	// Sends what the form holds
	private void sendMail() {
		if (!mailSendReady()) return;
		List<UUID> recipients = mailKind == MailTargetKind.MEMBERS ? List.copyOf(mailRecipients) : List.of();
		List<Integer> roles = mailKind == MailTargetKind.ROLES ? List.copyOf(mailRoleIds) : List.of();
		String external = mailKind == MailTargetKind.EXTERNAL ? mailTeam.getValue().trim() : "";
		PacketDistributor.sendToServer(new C2SSendMail(mailKind.name(), recipients, roles, external,
			mailSubject.getValue().trim(), mailBody.getValue().trim()));
	}

	// The cached inbox page, which is the only box this page asks for
	private List<MailSummary> inboxMails() {
		S2CInboxPage page = ClientMailCache.lastPage();
		if (page == null || !S2CInboxPage.BOX_INBOX.equalsIgnoreCase(page.box())) return List.of();
		return page.mails();
	}

	// The open mail's body, split to the reader's width; empty until the server's copy lands
	private List<String> mailReaderLines() {
		MailSummary row = openMail;
		if (row == null) return List.of();
		S2CMailBody body = ClientMailCache.openMail();
		if (body == null || body.id() != row.id()) return List.of();
		return wrapAll(body.body().replace('\n', ' ').replace('\t', ' '), MAIL_READER_WIDTH);
	}

	private int mailReaderLineCount() {
		return mailReaderLines().size();
	}

	// The Team section's own three tabs, all in the Team ribbon's colour, none of them editable
	private void addTeamTabs() {
		addTabRow(List.of(
			tab(TEAM_TAB_MEMBERS, Section.TEAM.colour(), "screen.capitol.manager.team_tab.members",
				teamSubTab == TEAM_TAB_MEMBERS, () -> selectTeamSubTab(TEAM_TAB_MEMBERS)),
			tab(TEAM_TAB_TEAM, Section.TEAM.colour(), "screen.capitol.manager.team_tab.team",
				teamSubTab == TEAM_TAB_TEAM, () -> selectTeamSubTab(TEAM_TAB_TEAM)),
			tab(TEAM_TAB_CLAIMS, Section.TEAM.colour(), "screen.capitol.manager.team_tab.claims",
				teamSubTab == TEAM_TAB_CLAIMS, () -> selectTeamSubTab(TEAM_TAB_CLAIMS))));
	}

	private CornerTab tab(int index, int colour, String labelKey, boolean open, Runnable onClick) {
		return tab(index, colour, Component.translatable(labelKey), open, onClick);
	}

	private CornerTab tab(int index, int colour, Component label, boolean open, Runnable onClick) {
		return new CornerTab(index, rowLeft(), this.topPos + subTabY(), colour, label, open, onClick, null);
	}

	// One tab of the panel's own row, which starts inside the page rather than on its edge
	private CornerTab panelTab(int index, String labelKey, boolean open, Runnable onClick) {
		return new CornerTab(index, leftPos + DETAIL_LEFT, this.topPos + DETAIL_TABS_Y, CAP_YELLOW,
			Component.translatable(labelKey), open, onClick, null);
	}

	private void addTabRow(List<CornerTab> tabs) {
		List<Interactable> row = new ArrayList<>(tabs);
		row.sort(Comparator.comparingInt(Interactable::getX).reversed());
		row.forEach(this::addInteractable);
	}

	
	// opens a sub-tab, or closes it when it is the one already open
	private void selectSubTab(int index) {
		openSubTab = openSubTab == index ? -1 : index;
		// a filter typed for one list must not thin the next one out
		search.setValue("");
		subClaimSearch.setValue("");
		// the rows behind the panel are a different list now, so the panel closes with them
		closeDetail();
		rebuild();
	}

	// The Team tabs never close: one is always open, and the member list is the default.
	private void selectTeamSubTab(int index) {
		if (teamSubTab == index) return;
		teamSubTab = index;
		rebuild();
	}

	// The Mail tabs toggle between the two
	private void selectMailSubTab(int index) {
		mailSubTab = mailSubTab == index ? -1 : index;
		openMail = null;
		mailBodyScroll.offset = 0;
		mailTargetScroll.offset = 0;
		lastClick = null;
		// reopening the inbox asks for a fresh page, so mail that arrived since is in it
		if (mailSubTab == MAIL_TAB_INBOX) requestedMailBox = null;
		rebuild();
	}

	// The field filtering whichever list the open section shows, so a placeholder can name it
	private PaperField searchField() {
		return selected == Section.SUBCLAIMS ? subClaimSearch : search;
	}

	// The add button on the ribbon, or -1 while they still have all three customs.
	private int plusIndex() {
		int customs = subTabs().size();
		return customs < TeamSubTab.MAX_PER_PLAYER ? customs + 2 : -1;
	}


	private void openDialog() {
		dialogOpen = true;
		dialogTab = null;
		deleteConfirm = false;
		dialogColour = CAP_BLACK;
		dialogName = dialogField("screen.capitol.manager.subtab.dialog.name", TeamSubTab.MAX_NAME);
		dialogName.onEnter(this::submitDialog);
		rebuild();
		pendingFocus = dialogName;
	}

	/** Opens the same dialog on an existing custom tab, prefilled so it can be renamed or deleted. */
	private void openEditDialog(int index) {
		TeamSubTab tab = customTab(index);
		if (tab == null) return;
		dialogOpen = true;
		dialogTab = tab;
		deleteConfirm = false;
		dialogColour = tab.colour();
		dialogName = dialogField("screen.capitol.manager.subtab.dialog.name", TeamSubTab.MAX_NAME);
		dialogName.setValue(tab.name());
		dialogName.onEnter(this::submitDialog);
		rebuild();
		pendingFocus = dialogName;
	}

	private void closeDialog() {
		dialogOpen = false;
		dialogTab = null;
		deleteConfirm = false;
		dialogName = null;
		lastClick = null;
		pendingFocus = null;
		rebuild();
	}

	// Add sends the new tab, Save renames the edited one; the server re-checks both
	private void submitDialog() {
		if (dialogName == null || dialogName.getValue().trim().isEmpty()) return;
		String name = dialogName.getValue().trim();
		if (dialogTab != null) {
			PacketDistributor.sendToServer(new C2SRenameSubTab(dialogTab.id(), name, dialogColour));
		} else {
			// the server re-cuts the name, the colour and the player's three-tab cap before it stores any
			PacketDistributor.sendToServer(new C2SCreateSubTab(name, dialogColour));
		}
		closeDialog();
	}

	// Asks the server for the sub-claims the open tab lists
	private void requestSubClaims() {
		if (openSubTab < 0) return;
		TeamSubTab custom = customTab(openSubTab);
		boolean mine = openSubTab == SUBTAB_MINE || custom != null;
		String query = custom == null ? "" : custom.name();
		String key = (mine ? "mine|" : "team|") + query;
		if (key.equals(requestedSubClaimList)) return;
		requestedSubClaimList = key;
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		if (mine && self == null) return;
		PacketDistributor.sendToServer(new C2SRequestSubClaims(0, !mine, mine ? self.toString() : "", query));
	}

	private void select(Section section) {
		if (section == selected) return;
		this.selected = section;
		lastOpen = section;
		// a panel belongs to the list it was opened from, so leaving the section closes it
		closeDetail();
		detailScroll.offset = 0;
		// the mail reader covers its page the same way, so it closes with it
		if (section != Section.MAIL) {
			openMail = null;
			mailBodyScroll.offset = 0;
		}
		// the sub-claim section lands on the team's list rather than a bare page of tabs
		if (section == Section.SUBCLAIMS && openSubTab < 0) openSubTab = SUBTAB_ALL;
		if (section != Section.ROLES) {
			openRoleId = null;
			rolePicking = false;
			roleDeleteArmed = false;
			roleDialogOpen = false;
			roleDialogName = null;
			roleName = null;
		}
		rebuild();
	}

	// Escape answers whatever modal is up first
	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			if (roleDialogOpen) {
				closeRoleDialog();
				return true;
			}
			if (selected == Section.ROLES && rolePicking) {
				closeRolePicks();
				return true;
			}
			if (dialogOpen) {
				closeDialog();
				return true;
			}
			if (prompt != null) {
				closePrompt();
				return true;
			}
			if (openMail != null) {
				// the reader is a page of its own, so Escape leaves it rather than the whole Manager GUI
				closeMail();
				return true;
			}
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		super.render(guiGraphics, mouseX, mouseY, partialTick);
		// a dialog's field takes focus here rather than in the click handler that opened it
		if (pendingFocus != null) {
			lastClick = pendingFocus;
			pendingFocus = null;
		}
		if (sections.isEmpty()) {
			// no team, so no ribbons either: say why the page is bare
			Component note = Component.translatable("screen.capitol.manager.no_team");
			guiGraphics.drawString(this.font, note, this.leftPos + (PAGE_WIDTH - this.font.width(note)) / 2,
				this.topPos + PAGE_HEIGHT / 2, LABEL_INK, true);
		} else if (selected == Section.TEAM) {
			// only the member list has rows to draw; the Team and Claims tabs hold nothing yet, and a
			// page with nothing on it is left bare rather than written on
			if (teamHasTabs() && teamSubTab != TEAM_TAB_MEMBERS) return;
			renderMembers(guiGraphics, rowAt(mouseX, mouseY));
		} else if (selected == Section.SUBCLAIMS) {
			// a new tab arrives from the server, so the row follows the directory
			if (subTabs().size() != builtTabCount) rebuild();
			// a dialog or the panel's own prompt is modal
			if (modalOpen()) return;
			// the panel's own copy of a sub-claim's bits arrives after the row is clicked and it carries the per-player rows, so the panel is rebuilt once it lands
			if (detailArrived()) rebuild();
			renderSubClaims(guiGraphics, rowAt(mouseX, mouseY));
			if (openSubClaim != null) renderPanel(guiGraphics, mouseX, mouseY);
		} else if (selected == Section.ROLES) {
			// the dialog dims the page and draws itself, so the list behind it is left bare
			if (roleDialogOpen) return;
			renderRoles(guiGraphics, mouseX, mouseY);
		} else if (selected == Section.MAIL) {
			// a pushed count belongs in the Inbox tab's tooltip, and a landed page belongs in the boxes
			S2CInboxPage page = ClientMailCache.lastPage();
			if (ClientMailCache.unread() != builtMailUnread || page != shownMailPage) {
				shownMailPage = page;
				rebuild();
			}
			renderMail(guiGraphics, rowAt(mouseX, mouseY));
		}
	}

	// True once, when the server's copy of the open sub-claim's own bits has just landed
	private boolean detailArrived() {
		if (openSubClaim == null) return false;
		S2CSubClaimDetail detail = ClientSubClaimCache.lastDetail();
		if (detail == null || !detail.id().equals(openSubClaim.id()) || detail == detailShown) return false;
		detailShown = detail;
		return true;
	}

	// the team section

	// clear of the longest ribbon; the search bar and rows start just under the sub-tabs
	private static int subTabY() {
		return LARGE_H + 7;
	}

	// The Team section has no tab row above its field, so its bar and rows sit a row higher
	private static int teamSearchY() {
		return LARGE_H + 7;
	}

	private static int teamListY() {
		return teamSearchY() + BAR_HEIGHT + ROW_GAP + 1;
	}

	// The field and rows of any section that carries a corner-tab row
	private static int tabbedSearchY() {
		return subTabY() + CAP_HEIGHT + ROW_GAP;
	}

	private static int tabbedListY() {
		return tabbedSearchY() + BAR_HEIGHT + ROW_GAP + 1;
	}

	// Whether the open section draws a row of corner tabs, which pushes its content a row down
	private boolean hasTabRow() {
		return selected == Section.SUBCLAIMS || selected == Section.MAIL || teamHasTabs();
	}

	// Whether the Team section shows its own three tabs
	private boolean teamHasTabs() {
		return selected == Section.TEAM && Permission.MANAGE_TEAM.hasPermission(ClientManagerState.permissions());
	}

	// Where the open section's field sits, and where its rows start
	private int searchY() {
		return hasTabRow() ? tabbedSearchY() : teamSearchY();
	}

	private int listY() {
		return hasTabRow() ? tabbedListY() : teamListY();
	}

	// Which row of the open section's list the mouse is on
	private int rowAt(double mouseX, double mouseY) {
		if (selected == Section.MAIL) return mailRowAt(mouseX, mouseY);
		boolean subs = selected == Section.SUBCLAIMS;
		return listRowAt(mouseX, mouseY, rowCount(), subs ? subClaimScroll : teamScroll, listY(), rowWidth());
	}

	// The index of the scrolled row under the mouse in one list, or -1 when it is on none
	private int listRowAt(double mouseX, double mouseY, int total, Scroll scroll, int listY, int width) {
		return listRowAt(mouseX, mouseY, total, scroll, listY, width, PAGE_HEIGHT - PAGE_INSET);
	}

	private int listRowAt(double mouseX, double mouseY, int total, Scroll scroll, int listY, int width,
						  int bottomY) {
		int x = rowLeft();
		if (mouseX < x || mouseX >= x + width + HOVER_DROP) return -1;
		int visible = visibleRows(listY, BAR_PITCH, bottomY);
		scroll.clamp(total, visible);
		int y = this.topPos + listY;
		for (int i = 0; i < visible && scroll.offset + i < total; i++, y += BAR_PITCH) {
			if (mouseY >= y && mouseY < y + BAR_HEIGHT) return scroll.offset + i;
		}
		return -1;
	}

	// The Send page's target row under the mouse, or -1; the inbox boxes answer for themselves
	private int mailRowAt(double mouseX, double mouseY) {
		return mailTargetRowAt(mouseX, mouseY);
	}

	private int mailTargetRowAt(double mouseX, double mouseY) {
		if (mailSubTab != MAIL_TAB_SEND) return -1;
		if (mailKind != MailTargetKind.MEMBERS && mailKind != MailTargetKind.ROLES) return -1;
		return listRowAt(mouseX, mouseY, mailTargetCount(), mailTargetScroll,
			MAIL_TARGET_Y, ROW_WIDTH, MAIL_TARGET_BOTTOM);
	}

	// How wide the open section's rows are drawn: a mere tip while a sub-claim's panel is up
	private int rowWidth() {
		return selected == Section.SUBCLAIMS && openSubClaim != null ? TONGUE_WIDTH : ROW_WIDTH;
	}

	// Whether the mouse is over the open section's list rather than the panel or the ribbons
	private boolean overList(int x, int y) {
		if (selected == Section.MAIL) return overMailTargets(x, y);
		return x >= rowLeft() && x < rowLeft() + rowWidth() + HOVER_DROP
			&& y >= this.topPos + listY() && y < this.topPos + PAGE_HEIGHT - PAGE_INSET;
	}

	// The Send page's target band, which is the only mail list that can outgrow its space
	private boolean overMailTargets(int x, int y) {
		if (mailSubTab != MAIL_TAB_SEND) return false;
		if (mailKind != MailTargetKind.MEMBERS && mailKind != MailTargetKind.ROLES) return false;
		return x >= rowLeft() && x < rowLeft() + ROW_WIDTH + HOVER_DROP
			&& y >= this.topPos + MAIL_TARGET_Y && y < this.topPos + MAIL_TARGET_BOTTOM;
	}

	// The reader's message area, where its wheel scrolls the body
	private boolean overMailReader(int x, int y) {
		return openMail != null
			&& x >= this.leftPos + MAIL_PANEL_LEFT && x < this.leftPos + MAIL_PANEL_RIGHT
			&& y >= this.topPos + MAIL_READER_TOP && y < this.topPos + MAIL_READER_BOTTOM;
	}

	// Whether the mouse is over the panel's own list, where its wheel scrolls and its rows answer
	private boolean overPanelList(int x, int y) {
		return openSubClaim != null && x >= this.leftPos + DETAIL_LEFT && x < this.leftPos + DETAIL_RIGHT
			&& y >= this.topPos + detailListY() && y < this.topPos + PAGE_HEIGHT - PAGE_INSET;
	}

	// The row of the panel's list the mouse is on, or -1 while the panel shows no rows
	private int panelRowAt(double mouseX, double mouseY) {
		int total = detailRowCount();
		int pitch = detailPitch();
		int height = detailRowHeight();
		if (total == 0 || !overPanelList((int) mouseX, (int) mouseY)) return -1;
		int visible = visibleRows(detailListY(), pitch);
		detailScroll.clamp(total, visible);
		int y = this.topPos + detailListY();
		for (int i = 0; i < visible && detailScroll.offset + i < total; i++, y += pitch) {
			if (mouseY >= y && mouseY < y + height) return detailScroll.offset + i;
		}
		return -1;
	}

	// Whether the panel's open tab lists switches, which are drawn at their own tighter pitch
	private boolean detailShowsToggles() {
		if (detailTab == DETAIL_TAB_PERMISSIONS) return true;
		// one player's own set is the same switches, over that player's bits
		return detailTab == DETAIL_TAB_PLAYERS && detailPlayer != null;
	}

	private int detailPitch() {
		return detailShowsToggles() ? TOGGLE_PITCH : BAR_PITCH;
	}

	private int detailRowHeight() {
		return detailShowsToggles() ? TOGGLE_HEIGHT : BAR_HEIGHT;
	}

	// the open sub-claim's panel

	// The panel: its ink frame, then either the header with the open tab's rows, or
	private void renderPanel(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		// the list is refreshed now and then, so the panel re-reads its own row before drawing it
		syncOpenSubClaim();
		SubClaimSummary row = openSubClaim;
		if (row == null) return;

		int left = this.leftPos + DETAIL_LEFT;
		int right = this.leftPos + DETAIL_RIGHT;
		int top = this.topPos + DETAIL_TOP - 2;
		int bottom = this.topPos + PAGE_HEIGHT - PAGE_INSET;
		// a thin ink frame, set wide enough to clear the panel's own row of tabs
		guiGraphics.fill(left - 2, top, right, top + 1, SEARCH_EDGE);
		guiGraphics.fill(left - 2, bottom - 1, right, bottom, SEARCH_EDGE);
		guiGraphics.fill(left - 2, top, left - 1, bottom, SEARCH_EDGE);
		guiGraphics.fill(right - 1, top, right, bottom, SEARCH_EDGE);

		if (!canViewOpenSubClaim()) {
			renderGatedPanel(guiGraphics, left, right, top);
			return;
		}
		renderPanelHeader(guiGraphics, row, left, this.topPos + DETAIL_TOP + 3);
		renderPanelRows(guiGraphics, mouseX, mouseY);
	}

	// What a viewer who may not read a team-mate's sub-claim gets
	private void renderGatedPanel(GuiGraphics guiGraphics, int left, int right, int top) {
		roundRibbon(CAP_YELLOW).renderBlit(guiGraphics, (left + right - ROUND_WIDTH) / 2, top + 24);
		Component note = Component.translatable("screen.capitol.manager.panel.gated");
		int lineY = top + 24 + ROUND_HEIGHT + 10;
		for (String line : wrap(note.getString(), right - left - 10)) {
			guiGraphics.drawString(this.font, line,
				left + (right - left - this.font.width(line)) / 2, lineY, SEARCH_INK, false);
			lineY += PROMPT_LINE_PITCH;
		}
	}

	// The header: whoever owns the sub-claim, its name, and how many blocks it covers
	private void renderPanelHeader(GuiGraphics guiGraphics, SubClaimSummary row, int left, int top) {
		boolean own = isOwnSubClaim(row);
		int textX = left + 2;
		if (!own) {
			// another player's sub-claim leads with their face on a round ribbon
			roundRibbon(CAP_YELLOW).renderBlit(guiGraphics, left, top - 2);
			renderFace(guiGraphics, row.ownerUuid(),
				left + (ROUND_WIDTH - OWNER_FACE) / 2, top - 2 + (ROUND_HEIGHT - OWNER_FACE) / 2, OWNER_FACE);
			textX = left + ROUND_WIDTH + 4;
		}

		int room = this.leftPos + DETAIL_RIGHT - textX - 3;
		Component name = Component.translatable("screen.capitol.manager.panel.name", row.name());
		guiGraphics.drawString(this.font, this.font.plainSubstrByWidth(name.getString(), room), textX, top, SEARCH_INK, false);

		int lineY = top + 10;
		if (!own) {
			Component owner = Component.translatable("screen.capitol.manager.panel.owner",
				row.ownerName() == null ? "?" : row.ownerName());
			guiGraphics.drawString(this.font, this.font.plainSubstrByWidth(owner.getString(), room), textX, lineY, SEARCH_INK, false);
			lineY += 10;
		}
		guiGraphics.drawString(this.font, this.font.plainSubstrByWidth(sizeLine(row), room), textX, lineY, SEARCH_INK, false);
	}

	// A sub-claim's size in blocks: its length along x, its depth along z and its height
	private static String sizeLine(SubClaimSummary row) {
		return Component.translatable("screen.capitol.manager.panel.size",
			row.maxX() - row.minX() + 1, row.maxZ() - row.minZ() + 1, row.maxY() - row.minY() + 1).getString();
	}

	// The open tab's rows, scrolled to the window its own bar has parked them at
	private void renderPanelRows(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		int total = detailRowCount();
		if (total == 0) return;

		boolean toggles = detailShowsToggles();
		boolean editable = canManageOpenSubClaim();
		Long bits = toggleBits();
		List<SubClaimPlayerPermission> players = toggles || detailTab != DETAIL_TAB_PLAYERS ? List.of() : detailPlayers();
		List<S2CTeamDirectory.MemberRow> team = detailTab == DETAIL_TAB_OTHER && canManageOpenSubClaim()
			? members() : List.of();
		int left = this.leftPos + DETAIL_LEFT + 1;
		int right = this.leftPos + DETAIL_RIGHT - SCROLLBAR_WIDTH - 3;
		int pitch = detailPitch();
		int hovered = panelRowAt(mouseX, mouseY);
		int visible = visibleRows(detailListY(), pitch);
		detailScroll.clamp(total, visible);
		int y = this.topPos + detailListY();

		for (int i = 0; i < visible && detailScroll.offset + i < total; i++, y += pitch) {
			int index = detailScroll.offset + i;
			boolean hover = index == hovered;
			if (toggles) {
				renderToggleRow(guiGraphics, PERMISSIONS.get(index), bits == null ? 0L : bits, editable, hover, y, left, right);
			} else if (detailTab == DETAIL_TAB_PLAYERS) {
				SubClaimPlayerPermission player = players.get(index);
				renderPanelRow(guiGraphics, player.uuid(), player.name(), hover, y, left, right - left);
			} else {
				S2CTeamDirectory.MemberRow member = team.get(index);
				renderPanelRow(guiGraphics, member.uuid(), member.name(), hover, y, left, right - left);
			}
		}
	}

	// One switch row: the permission's name, and the switch at the row's end that reads red or green
	private void renderToggleRow(GuiGraphics guiGraphics, Permission permission, long bits, boolean editable,
								 boolean hovered, int y, int left, int right) {
		if (hovered) guiGraphics.fill(left, y, right, y + TOGGLE_HEIGHT, 0x22000000);
		String text = this.font.plainSubstrByWidth(permissionLabel(permission).getString(),
			right - left - SWITCH_WIDTH - 8);
		guiGraphics.drawString(this.font, text, left + 2,
			y + (TOGGLE_HEIGHT - this.font.lineHeight) / 2 + 1, editable ? SEARCH_INK : MUTED_INK, false);

		boolean on = permission.hasPermission(bits);
		int switchX = right - SWITCH_WIDTH - 2;
		int switchY = y + (TOGGLE_HEIGHT - SWITCH_HEIGHT) / 2;
		guiGraphics.fill(switchX, switchY, switchX + SWITCH_WIDTH, switchY + SWITCH_HEIGHT,
			editable ? SEARCH_EDGE : MUTED_INK);
		guiGraphics.fill(switchX + 1, switchY + 1, switchX + SWITCH_WIDTH - 1, switchY + SWITCH_HEIGHT - 1,
			on ? SWITCH_ON : SWITCH_OFF);
		// the knob sits at the end the switch is set to, so its state reads without the colour alone
		int knobX = on ? switchX + SWITCH_WIDTH - 4 : switchX + 2;
		guiGraphics.fill(knobX, switchY + 1, knobX + 2, switchY + SWITCH_HEIGHT - 1, 0xFFFFFFFF);
	}

	// One face row of the panel: the same bar art the lists use, stretched to the panel's width
	private void renderPanelRow(GuiGraphics guiGraphics, @Nullable UUID player, String name, boolean hovered,
								int y, int x, int width) {
		Asset.Blit bar = panelBar(width);
		if (hovered) bar.renderBlit(guiGraphics, x, y, width + HOVER_DROP, BAR_HEIGHT);
		else bar.renderBlit(guiGraphics, x, y);
		renderFaceRow(guiGraphics, player, name, x, y, width);
	}

	// The bar art at the panel's width: its own colour is fixed, so only the width ever moves
	private static Asset.Blit panelBar(int width) {
		return SHEET.blit(BAR_U, BAR_V + BAR_PITCH * CAP_YELLOW, BAR_WIDTH, BAR_HEIGHT)
			.stretchedTo(width, BAR_HEIGHT);
	}

	// A list's scroll bar, parked against the right of the page's own row band
	private Scrollbar railScrollbar(Scroll scroll, IntSupplier total) {
		return new Scrollbar(scroll, total, rowLeft() + ROW_WIDTH + 2,
			this.topPos + listY(), this.topPos + PAGE_HEIGHT - PAGE_INSET, BAR_PITCH);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0 && !modalOpen() && clickPageRows((int) mouseX, (int) mouseY)) return true;
		return super.mouseClicked(mouseX, mouseY, button);
	}

	// Answers a click on one of the page's own rows
	private boolean clickPageRows(int x, int y) {
		if (selected == Section.MAIL) return clickMailRows(x, y);
		if (selected == Section.ROLES) return clickRoleRows(x, y);
		if (selected != Section.SUBCLAIMS) return false;
		if (openSubClaim != null && canViewOpenSubClaim() && overPanelList(x, y)) {
			int row = panelRowAt(x, y);
			if (row >= 0) {
				Long bits = toggleBits();
				if (bits != null) {
					togglePermission(PERMISSIONS.get(row), bits);
					return true;
				}
				if (detailTab == DETAIL_TAB_PLAYERS && row < detailPlayers().size()) {
					selectPlayer(detailPlayers().get(row).uuid());
					return true;
				}
				if (detailTab == DETAIL_TAB_OTHER && otherStep == OTHER_TRANSFER && row < members().size()) {
					handOver(members().get(row).uuid());
					return true;
				}
			}
		}
		int rail = rowAt(x, y);
		if (rail >= 0 && rail < subClaims().size()) {
			toggleDetail(subClaims().get(rail));
			return true;
		}
		return false;
	}

	// Answers a click on the Send page's tick-list
	private boolean clickMailRows(int x, int y) {
		if (mailSubTab != MAIL_TAB_SEND) return false;
		int row = mailTargetRowAt(x, y);
		if (row < 0 || row >= mailTargetCount()) return false;
		if (mailKind == MailTargetKind.MEMBERS) {
			S2CTeamDirectory.MemberRow member = mailMembers().get(row);
			if (!mailRecipients.remove(member.uuid())) mailRecipients.add(member.uuid());
			lastClick = null;
			return true;
		}
		S2CTeamDirectory.RoleRow role = mailRoles().get(row);
		if (!mailRoleIds.remove(role.id())) mailRoleIds.add(role.id());
		lastClick = null;
		return true;
	}

	// Flips one bit of whatever set the open tab shows
	private void togglePermission(Permission permission, long bits) {
		if (openSubClaim == null || !canManageOpenSubClaim()) return;
		long next = permission.toggle(bits);
		if (detailTab == DETAIL_TAB_PLAYERS && detailPlayer != null) {
			PacketDistributor.sendToServer(new C2SSetSubClaimPlayerPermission(openSubClaim.id(), detailPlayer, next));
		} else {
			PacketDistributor.sendToServer(new C2SSetSubClaimPermissions(openSubClaim.id(), next));
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		Scroll scroll = scrollY == 0 ? null : scrollAt((int) mouseX, (int) mouseY);
		if (scroll != null) scroll.offset -= (int) Math.signum(scrollY);
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	// The list the cursor is over, so the wheel moves the one being pointed at
	@Nullable
	private Scroll scrollAt(int x, int y) {
		if (selected == Section.ROLES) return roleScrollAt(x, y);
		if (selected == Section.MAIL) {
			if (overMailReader(x, y)) return mailBodyScroll;
			return overMailTargets(x, y) ? mailTargetScroll : null;
		}
		if (canViewOpenSubClaim() && overPanelList(x, y)) return detailScroll;
		if (!overList(x, y)) return null;
		return selected == Section.SUBCLAIMS ? subClaimScroll : selected == Section.TEAM ? teamScroll : null;
	}

	// scrolling

	// One list's window: how many of its rows are parked above what the page shows
	private static final class Scroll {

		private int offset;

		// Parks the window inside the list once its length or the window's own size has moved
		private void clamp(int total, int visible) {
			offset = Math.max(0, Math.min(offset, Math.max(0, total - visible)));
		}
	}

	// A list's scroll bar: a recessed track with a thumb that rides it
	private final class Scrollbar implements Interactable {

		private final Scroll scroll;
		private final IntSupplier totalRows;
		private final int trackX, trackTop, trackBottom, pitch;
		private boolean dragging;

		private Scrollbar(Scroll scroll, IntSupplier totalRows, int trackX, int trackTop, int trackBottom, int pitch) {
			this.scroll = scroll;
			this.totalRows = totalRows;
			this.trackX = trackX;
			this.trackTop = trackTop;
			this.trackBottom = trackBottom;
			this.pitch = pitch;
		}

		private int visible() {
			return Math.max(1, (trackBottom - trackTop) / pitch);
		}

		// A bar with nothing to scroll is not drawn and takes no clicks, so lists stay untouched
		private boolean needed() {
			return totalRows.getAsInt() > visible();
		}

		private int thumbHeight() {
			int span = trackBottom - trackTop;
			return Math.max(6, (int) ((long) span * visible() / Math.max(1, totalRows.getAsInt())));
		}

		private int thumbY() {
			// the offset is clamped here as well, so the very first frame can never overrun the track
			scroll.clamp(totalRows.getAsInt(), visible());
			int travel = (trackBottom - trackTop) - thumbHeight();
			int maxOffset = Math.max(1, totalRows.getAsInt() - visible());
			return trackTop + (int) ((long) travel * scroll.offset / maxOffset);
		}

		@Override
		public int getX() {
			return trackX;
		}

		@Override
		public int getY() {
			return trackTop;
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
			if (!needed()) return new BoundingBox(0, 0, 0, 0);
			// the whole track answers, so a press anywhere on it parks the thumb under the cursor
			return new BoundingBox(trackX - 1, trackTop, trackX + SCROLLBAR_WIDTH + 1, trackBottom);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			if (!needed()) return;
			guiGraphics.fill(trackX, trackTop, trackX + SCROLLBAR_WIDTH, trackBottom, SEARCH_EDGE);
			guiGraphics.fill(trackX + 1, trackTop + 1, trackX + SCROLLBAR_WIDTH - 1, trackBottom - 1, SEARCH_FILL);
			int thumb = thumbHeight();
			guiGraphics.fill(trackX, thumbY(), trackX + SCROLLBAR_WIDTH, thumbY() + thumb, SEARCH_INK);
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (!needed()) return null;
			dragging = true;
			drag(x, y);
			return this;
		}

		@Override
		public void drag(int x, int y) {
			if (!dragging) return;
			int travel = (trackBottom - trackTop) - thumbHeight();
			int maxOffset = Math.max(0, totalRows.getAsInt() - visible());
			if (travel <= 0 || maxOffset <= 0) {
				scroll.offset = 0;
				return;
			}
			int parked = Math.min(travel, Math.max(0, y - trackTop - thumbHeight() / 2));
			scroll.offset = (int) Math.round((double) parked * maxOffset / travel);
		}

		@Override
		public void clickRelease(int x, int y) {
			dragging = false;
		}
	}

	// Everyone in the team, alphabetical and narrowed by whatever is typed in the search bar
	private List<S2CTeamDirectory.MemberRow> members() {
		String query = searchField().getValue().trim().toLowerCase(Locale.ROOT);
		return directoryMembers().stream()
			.filter(member -> query.isEmpty() || member.name().toLowerCase(Locale.ROOT).contains(query))
			.toList();
	}

	// The team's roles in hierarchy order, top first, exactly as the directory lists them
	private List<S2CTeamDirectory.RoleRow> directoryRoles() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		return directory == null ? List.of() : directory.roles();
	}

	// The team's members in name order, before any page's own filter is applied
	private List<S2CTeamDirectory.MemberRow> directoryMembers() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		if (directory == null) return List.of();
		return directory.members().stream()
			.sorted(Comparator.comparing(member -> member.name().toLowerCase(Locale.ROOT)))
			.toList();
	}

	// the team's custom sub-tabs, in the server's order
	private List<TeamSubTab> subTabs() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		return directory == null ? List.of() : directory.subTabs();
	}

	// the custom tab an index names, or null for the two defaults
	@Nullable
	private TeamSubTab customTab(int index) {
		List<TeamSubTab> tabs = subTabs();
		int custom = index - 2;
		return custom >= 0 && custom < tabs.size() ? tabs.get(custom) : null;
	}

	// A role's rank in the team: its place in the hierarchy, which is what Move up and down shift
	private int roleRank(S2CTeamDirectory.RoleRow role) {
		List<S2CTeamDirectory.RoleRow> roles = directoryRoles();
		for (int i = 0; i < roles.size(); i++) {
			if (roles.get(i).id() == role.id()) return i + 1;
		}
		return 0;
	}

	// The colour a sub-tab wears: the sheet's black for the team's list, its gold for the player's
	private int subTabColour(int index) {
		if (index == SUBTAB_ALL) return CAP_BLACK;
		if (index == SUBTAB_MINE) return CAP_YELLOW;
		TeamSubTab tab = customTab(index);
		return tab == null ? CAP_BLACK : tab.colour();
	}

	// the open tab's rows, held to the page's scope and narrowed like the members
	private List<SubClaimSummary> subClaims() {
		// no tab open: the section shows its row of tabs and nothing else
		if (openSubTab < 0) return List.of();
		S2CSubClaimsPage page = ClientSubClaimCache.lastPage();
		if (page == null) return List.of();
		List<SubClaimSummary> scoped = page.subClaims();
		if (openSubTab == SUBTAB_MINE) {
			UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
			scoped = scoped.stream().filter(row -> self != null && self.equals(row.ownerUuid())).toList();
		} else if (customTab(openSubTab) instanceof TeamSubTab tab) {
			scoped = scoped.stream().filter(row -> tab.matches(row.name())).toList();
		}

		String query = searchField().getValue().trim().toLowerCase(Locale.ROOT);
		return scoped.stream()
			.filter(row -> query.isEmpty() || row.name().toLowerCase(Locale.ROOT).contains(query))
			.sorted(Comparator.comparing(row -> row.name().toLowerCase(Locale.ROOT)))
			.toList();
	}

	// how many rows the open list has
	private int rowCount() {
		return selected == Section.SUBCLAIMS ? subClaims().size() : members().size();
	}

	// The Team section's member list, and any other full-width list of people
	private void renderMembers(GuiGraphics guiGraphics, int hovered) {
		List<S2CTeamDirectory.MemberRow> rows = members();
		int x = rowLeft();
		int visible = visibleRows(listY(), BAR_PITCH);
		teamScroll.clamp(rows.size(), visible);
		int y = this.topPos + listY();
		for (int i = 0; i < visible && teamScroll.offset + i < rows.size(); i++, y += BAR_PITCH) {
			int index = teamScroll.offset + i;
			rowBlit(guiGraphics, x, y, index == hovered, Section.TEAM.colour());
			renderFaceRow(guiGraphics, rows.get(index).uuid(), rows.get(index).name(), x, y, ROW_WIDTH);
		}
	}

	// A sub-claim tab's list: the member rows' geometry
	private void renderSubClaims(GuiGraphics guiGraphics, int hovered) {
		List<SubClaimSummary> rows = subClaims();
		int x = rowLeft();
		boolean tucked = openSubClaim != null;
		int visible = visibleRows(listY(), BAR_PITCH);
		subClaimScroll.clamp(rows.size(), visible);
		int y = this.topPos + listY();

		if (rows.isEmpty()) {
			// a tucked list says nothing: the note would land across the panel the tip made room for
			if (tucked) return;
			Component note = Component.translatable("screen.capitol.manager.subtab.empty");
			guiGraphics.drawString(this.font, note, x + (ROW_WIDTH - this.font.width(note)) / 2,
				y, SEARCH_INK, false);
			return;
		}

		for (int i = 0; i < visible && subClaimScroll.offset + i < rows.size(); i++, y += BAR_PITCH) {
			int index = subClaimScroll.offset + i;
			SubClaimSummary row = rows.get(index);
			if (tucked) {
				// tucked away: the tip of the bar is all a row shows, and its face and name stay hidden
				tip(subTabColour(openSubTab)).renderBlit(guiGraphics, x, y);
				continue;
			}
			rowBlit(guiGraphics, x, y, index == hovered, subTabColour(openSubTab));
			renderFaceRow(guiGraphics, row.ownerUuid(), row.name(), x, y, ROW_WIDTH);
		}
	}

	// A list row with a face: the player's skin, then the name, centred inside the bar
	private void renderFaceRow(GuiGraphics guiGraphics, @Nullable UUID player, String name, int x, int y, int width) {
		// centred on the resting row, so the 3px the row reaches into on hover moves the bar only
		String label = this.font.plainSubstrByWidth(name, width - FACE - 2 * ROW_GAP - 8);
		int content = FACE + ROW_GAP + this.font.width(label);
		int faceX = x + (width - content) / 2;
		int textY = y + (BAR_HEIGHT - this.font.lineHeight) / 2 + 1;

		renderFace(guiGraphics, player, faceX, y + (BAR_HEIGHT - FACE) / 2, FACE);
		guiGraphics.drawString(this.font, label, faceX + FACE + ROW_GAP, textY, LABEL_INK, true);
	}

	// A player's skin, or a blank black square when the client cannot fetch it
	private static void renderFace(GuiGraphics guiGraphics, @Nullable UUID player, int x, int y, int size) {
		PlayerInfo info = player == null || Minecraft.getInstance().getConnection() == null
			? null
			: Minecraft.getInstance().getConnection().getPlayerInfo(player);
		ResourceLocation skin = info == null ? null : info.getSkin().texture();
		if (skin == null) {
			guiGraphics.fill(x, y, x + size, y + size, 0xFF000000);
			return;
		}
		guiGraphics.blit(skin, x, y, size, size, (float) FACE, (float) FACE, FACE, FACE, 64, 64);
	}

	// the mail section

	// The Mail page: the inbox boxes or the compose form, with the bare row of tabs between them
	private void renderMail(GuiGraphics guiGraphics, int hovered) {
		if (mailSubTab < 0) return;
		if (mailSubTab == MAIL_TAB_INBOX) renderInbox(guiGraphics);
		else renderCompose(guiGraphics, hovered);
	}

	// The inbox's boxes draw themselves; only the empty note belongs to the page
	private void renderInbox(GuiGraphics guiGraphics) {
		if (openMail == null && inboxMails().isEmpty()) {
			mailNote(guiGraphics, "screen.capitol.manager.mail.empty", MAIL_TOP);
		}
	}

	// The Send page: the open kind's name beside its tabs, then the targets its kind asks for
	private void renderCompose(GuiGraphics guiGraphics, int hovered) {
		List<MailTargetKind> kinds = mailKinds();
		if (kinds.isEmpty()) {
			mailNote(guiGraphics, "screen.capitol.manager.mail.no_kinds", MAIL_TOP);
			return;
		}
		guiGraphics.drawString(this.font, Component.translatable(mailKind.labelKey()),
			rowLeft() + kinds.size() * CAP_STEP + 9, this.topPos + MAIL_TOP + 3, SEARCH_INK, false);

		if (mailKind == MailTargetKind.MEMBERS || mailKind == MailTargetKind.ROLES) {
			renderMailTargets(guiGraphics, hovered);
			if (mailTargetCount() == 0) mailNote(guiGraphics, "screen.capitol.manager.mail.no_targets", MAIL_TARGET_Y);
		} else if (mailKind == MailTargetKind.WHOLE_TEAM) {
			mailNote(guiGraphics, "screen.capitol.manager.mail.whole_team", MAIL_TARGET_Y);
		}
	}

	// The Send page's tick-list: a face or a role name, and the tick that marks it as picked
	private void renderMailTargets(GuiGraphics guiGraphics, int hovered) {
		int total = mailTargetCount();
		if (total == 0) return;
		int x = rowLeft();
		int y = this.topPos + MAIL_TARGET_Y;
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
	private void renderMailMember(GuiGraphics guiGraphics, S2CTeamDirectory.MemberRow member, int x, int y) {
		// the tick owns the row's lead, so the face starts just past it
		int faceX = x + 4 + MAIL_TICK + 4;
		renderFace(guiGraphics, member.uuid(), faceX, y + (BAR_HEIGHT - FACE) / 2, FACE);
		int textX = faceX + FACE + ROW_GAP;
		String name = this.font.plainSubstrByWidth(member.name(), x + ROW_WIDTH - 6 - textX);
		guiGraphics.drawString(this.font, name, textX, y + (BAR_HEIGHT - this.font.lineHeight) / 2 + 1,
			LABEL_INK, true);
	}

	// A role target: its name, and how many members the group would reach
	private void renderMailRole(GuiGraphics guiGraphics, S2CTeamDirectory.RoleRow role, int x, int y) {
		int textY = y + (BAR_HEIGHT - this.font.lineHeight) / 2 + 1;
		// the tick sits before the rank, so a picked role reads at a glance
		String rank = "#" + roleRank(role);
		int rankX = x + 4 + MAIL_TICK + 4;
		guiGraphics.drawString(this.font, rank, rankX, textY, LABEL_INK, false);
		int nameX = rankX + this.font.width(rank) + 4;
		String count = String.valueOf(role.memberCount());
		int countX = x + ROW_WIDTH - 6 - this.font.width(count);
		String name = this.font.plainSubstrByWidth(role.name(), countX - nameX - 4);
		guiGraphics.drawString(this.font, name, nameX, textY, LABEL_INK, true);
		guiGraphics.drawString(this.font, count, countX, textY, LABEL_INK, false);
	}

	// A box whose inside fills green once its target is picked, so a ticked row reads at a glance
	private void renderMailTick(GuiGraphics guiGraphics, int x, int y, boolean on) {
		int top = y + (BAR_HEIGHT - MAIL_TICK) / 2;
		// the frame stays the same ink either way, so a ticked box is the same size as an empty one
		guiGraphics.fill(x, top, x + MAIL_TICK + 1, top + MAIL_TICK + 1, LABEL_INK);
		guiGraphics.fill(x + 1, top + 1, x + MAIL_TICK, top + MAIL_TICK, on ? TICK_GREEN : 0xFF1E1B18);
	}

	// A line of the page's own ink, used for every mail page that has nothing to list
	private void mailNote(GuiGraphics guiGraphics, String key, int y) {
		Component note = Component.translatable(key);
		String text = this.font.plainSubstrByWidth(note.getString(), ROW_WIDTH - 6);
		guiGraphics.drawString(this.font, text, rowLeft() + 3, this.topPos + y + 3, SEARCH_INK, false);
	}

	// The name a mail box's tooltip shows: its sender, or their team for system mail
	private static String mailSender(MailSummary mail) {
		return mail.senderName() != null ? mail.senderName()
			: mail.teamName() != null ? mail.teamName() : "-";
	}

	// One inbox message: a rounded paper box carrying its subject and unread dot
	private final class MailBox implements Interactable {

		private final int index;
		private final MailSummary mail;
		private boolean hovered;

		private MailBox(int index, MailSummary mail) {
			this.index = index;
			this.mail = mail;
		}

		@Override
		public int getX() {
			return leftPos + INBOX_LEFT;
		}

		@Override
		public int getY() {
			return topPos + MAIL_TOP + index * (INBOX_BOX_HEIGHT + INBOX_GAP);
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
			int textY = y + (INBOX_BOX_HEIGHT - font.lineHeight) / 2 + 1;
			String subject = font.plainSubstrByWidth(mail.subject(), Math.max(8, right - textX - 4));
			guiGraphics.drawString(font, subject, textX, textY, SEARCH_INK, !mail.read());
		}

		@Override
		public void hovered(int x, int y) {
			if (modalOpen()) return;
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (modalOpen()) return null;
			toggleMail(mail);
			return this;
		}

		@Override
		public @Nullable Component tooltip() {
			return modalOpen() ? null
				: Component.translatable("screen.capitol.manager.mail.from", mailSender(mail));
		}
	}

	// The reader: a parchment sheet over the list with the subject
	private final class MailReader implements Interactable {

		@Override
		public int getX() {
			return leftPos + MAIL_PANEL_LEFT;
		}

		@Override
		public int getY() {
			return topPos + MAIL_PANEL_TOP;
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
				leftPos + MAIL_PANEL_RIGHT, topPos + MAIL_PANEL_BOTTOM);
		}

		@Override
		public Interactable clickStart(int x, int y) {
			return this;
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			MailSummary row = openMail;
			if (row == null) return;
			int left = leftPos + MAIL_PANEL_LEFT;
			int right = leftPos + MAIL_PANEL_RIGHT;
			int top = topPos + MAIL_PANEL_TOP;
			int bottom = topPos + MAIL_PANEL_BOTTOM;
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
				guiGraphics.drawString(font, title.get(i), textX, lineY, SEARCH_INK, false);
			}

			S2CMailBody body = ClientMailCache.openMail();
			boolean landed = body != null && body.id() == row.id();
			String from = landed ? body.senderName() : row.senderName();
			String team = landed ? body.teamName() : row.teamName();
			String who = from == null ? (team == null ? "-" : team)
				: team == null ? from : from + " (" + team + ")";
			Component date = Component.literal(MAIL_DATE.format(
				Instant.ofEpochMilli(row.sentAt()).atZone(ZoneId.systemDefault())));
			int metaY = top + 5 + 2 * PROMPT_LINE_PITCH;
			Component fromLine = Component.translatable("screen.capitol.manager.mail.from", who);
			guiGraphics.drawString(font, font.plainSubstrByWidth(fromLine.getString(), MAIL_READER_WIDTH),
				textX, metaY, SEARCH_INK, false);
			// the date gets its own line, so a long sender (and their team) is not squeezed against it
			guiGraphics.drawString(font, date, textX, metaY + PROMPT_LINE_PITCH, MUTED_INK, false);

			if (!landed) {
				guiGraphics.drawString(font, Component.translatable("screen.capitol.manager.mail.loading"),
					textX, topPos + MAIL_READER_TOP, MUTED_INK, false);
				return;
			}
			List<String> lines = mailReaderLines();
			int visible = visibleRows(MAIL_READER_TOP, PROMPT_LINE_PITCH, MAIL_READER_BOTTOM);
			mailBodyScroll.clamp(lines.size(), visible);
			int y = topPos + MAIL_READER_TOP;
			for (int i = 0; i < visible && mailBodyScroll.offset + i < lines.size(); i++, y += PROMPT_LINE_PITCH) {
				guiGraphics.drawString(font, lines.get(mailBodyScroll.offset + i), textX, y, SEARCH_INK, false);
			}
		}
	}

	// A paper recess in the page, used by every field the Manager GUI has
	private final class PaperField extends TextInputInteractable {

		private final IntSupplier x;
		private final IntSupplier y;
		private final int width;
		private final int height;
		private final int lines;
		private final Component placeholder;

		private PaperField(String placeholderKey, int maxLength, IntSupplier x, IntSupplier y, int width) {
			this(placeholderKey, maxLength, x, y, width, BAR_HEIGHT, 1);
		}

		private PaperField(String placeholderKey, int maxLength, IntSupplier x, IntSupplier y,
						   int width, int height, int lines) {
			super(SHEET.blit(BLANK_U, BLANK_V, ROW_WIDTH, BAR_HEIGHT).stretchedTo(width, height),
				Component.translatable(placeholderKey), 0, 0, null, SEARCH_INK, true);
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
		private void renderWrapped(GuiGraphics guiGraphics, int textX, int lineY) {
			String value = getValue();
			boolean active = isActive();
			boolean blink = active && (System.currentTimeMillis() / 500) % 2 == 0;
			if (value.isEmpty()) {
				guiGraphics.drawString(font, placeholder, textX, lineY, gray, true);
				if (blink) guiGraphics.drawString(font, "_", textX, lineY, SEARCH_INK, true);
				return;
			}
			var rows = font.split(Component.literal(value), width - 6);
			int first = Math.max(0, rows.size() - lines);
			for (int i = first; i < rows.size(); i++, lineY += font.lineHeight) {
				guiGraphics.drawString(font, rows.get(i), textX, lineY, SEARCH_INK, true);
			}
			if (blink) {
				guiGraphics.drawString(font, "_", textX + font.width(rows.getLast()),
					lineY - font.lineHeight, SEARCH_INK, true);
			}
		}
	}

	// A dialog's one field: the page's paper recess, sized to the panel it sits in
	private PaperField dialogField(String placeholderKey, int maxLength) {
		return new PaperField(placeholderKey, maxLength,
			() -> leftPos + (PAGE_WIDTH - DIALOG_WIDTH) / 2 + 4,
			() -> topPos + DIALOG_TOP + PROMPT_ROW_Y,
			DIALOG_WIDTH - 8);
	}

	// the Roles section

	// The role whose page is open, looked up fresh so a server update never leaves a stale copy
	@Nullable
	private S2CTeamDirectory.RoleRow openRole() {
		if (openRoleId == null) return null;
		for (S2CTeamDirectory.RoleRow role : directoryRoles()) {
			if (role.id() == openRoleId) return role;
		}
		return null;
	}

	// Whether this viewer may change roles at all; the server has the final say on every action
	private boolean canManageRoles() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		return directory != null && directory.canManageRoles();
	}

	// The owner role is fixed for everyone, ops included, so its fields are never offered
	private boolean roleEditable(S2CTeamDirectory.RoleRow role) {
		return canManageRoles() && !TeamRole.OWNER_SYSTEM_KEY.equals(role.systemKey());
	}

	// The members the picker offers: everyone but the owner, whose roles cannot be touched
	private List<S2CTeamDirectory.MemberRow> pickableMembers() {
		return directoryMembers().stream().filter(member -> !member.owner()).toList();
	}

	private static boolean holdsRole(S2CTeamDirectory.MemberRow member, int roleId) {
		for (S2CTeamDirectory.RoleChip chip : member.roles()) {
			if (chip.id() == roleId) return true;
		}
		return false;
	}

	// The rename field's width: the page, less its ink margin and the Save chip beside it
	private int roleFieldWidth() {
		return ROLE_RIGHT - (PAGE_INSET + 1) - chipWidth("screen.capitol.manager.roles.save") - 5;
	}

	// The Roles section: its list with the chip that makes a role
	private void addRolePage() {
		if (roleDialogOpen) {
			addInteractable(new RoleDialog());
			if (roleDialogName != null) {
				roleDialogName.init(this);
				addInteractable(roleDialogName);
			}
			return;
		}

		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) {
			addInteractable(new RolePlus());
			addInteractable(new Scrollbar(roleScroll, () -> directoryRoles().size(),
				this.leftPos + ROLE_RIGHT + 1, this.topPos + ROLE_TOP,
				this.topPos + PAGE_HEIGHT - PAGE_INSET, BAR_PITCH));
			return;
		}

		int x = this.leftPos + PAGE_INSET;
		int y = this.topPos + ROLE_TOP;
		if (rolePicking) {
			addInteractable(control(x, y, "screen.capitol.manager.roles.back", this::closeRolePicks));
			int addX = x + chipWidth("screen.capitol.manager.roles.back") + 3;
			addInteractable(new PanelChip(addX, y, chipWidth("screen.capitol.manager.roles.add_players"),
				"screen.capitol.manager.roles.add_players", this::applyRolePicks, () -> !rolePicks.isEmpty()));
			addInteractable(new Scrollbar(rolePickScroll, () -> pickableMembers().size(),
				this.leftPos + ROLE_RIGHT + 1, this.topPos + ROLE_PICK_Y,
				this.topPos + PAGE_HEIGHT - PAGE_INSET, BAR_PITCH));
			return;
		}

		addInteractable(control(x, y, "screen.capitol.manager.roles.back", this::closeRole));
		boolean custom = role.systemKey() == null;
		if (custom) {
			int upX = x + chipWidth("screen.capitol.manager.roles.back") + 3;
			addInteractable(control(upX, y, "screen.capitol.manager.roles.up", () -> moveRole(role, 1)));
			int downX = upX + chipWidth("screen.capitol.manager.roles.up") + 3;
			addInteractable(control(downX, y, "screen.capitol.manager.roles.down", () -> moveRole(role, -1)));
		}
		String deleteKey = roleDeleteArmed
			? "screen.capitol.manager.roles.delete_ask"
			: "screen.capitol.manager.roles.delete";
		addInteractable(new PanelChip(this.leftPos + ROLE_RIGHT - chipWidth(deleteKey), y,
			chipWidth(deleteKey), deleteKey, this::pressDelete));

		if (roleEditable(role) && roleName != null) {
			addField(roleName);
			addInteractable(control(this.leftPos + ROLE_RIGHT - chipWidth("screen.capitol.manager.roles.save"),
				this.topPos + ROLE_NAME_Y, "screen.capitol.manager.roles.save", this::renameRole));
			for (int i = 0; i < ROLE_COLOURS.length; i++) addInteractable(new RoleSwatch(i, role));
		}

		if (custom) addInteractable(control(x, this.topPos + ROLE_BUTTON_Y,
			"screen.capitol.manager.roles.members", this::openRolePicks));

		addInteractable(new Scrollbar(rolePermScroll, () -> PERMISSIONS.size(),
			this.leftPos + ROLE_RIGHT + 1, this.topPos + ROLE_TOGGLES_Y,
			this.topPos + ROLE_TOGGLES_BOTTOM, TOGGLE_PITCH));
	}

	// The list's own row band, the picker's, and the switches' - the three the page can scroll
	private int roleListRowAt(double mouseX, double mouseY) {
		return listRowAt(mouseX, mouseY, directoryRoles().size(), roleScroll, ROLE_TOP, ROW_WIDTH,
			PAGE_HEIGHT - PAGE_INSET);
	}

	private int rolePickRowAt(double mouseX, double mouseY) {
		return listRowAt(mouseX, mouseY, pickableMembers().size(), rolePickScroll, ROLE_PICK_Y, ROW_WIDTH,
			PAGE_HEIGHT - PAGE_INSET);
	}

	private int roleToggleRowAt(double mouseX, double mouseY) {
		if (mouseX < this.leftPos + PAGE_INSET || mouseX >= this.leftPos + ROLE_RIGHT) return -1;
		if (mouseY < this.topPos + ROLE_TOGGLES_Y || mouseY >= this.topPos + ROLE_TOGGLES_BOTTOM) return -1;
		int visible = visibleRows(ROLE_TOGGLES_Y, TOGGLE_PITCH, ROLE_TOGGLES_BOTTOM);
		rolePermScroll.clamp(PERMISSIONS.size(), visible);
		int y = this.topPos + ROLE_TOGGLES_Y;
		for (int i = 0; i < visible && rolePermScroll.offset + i < PERMISSIONS.size(); i++, y += TOGGLE_PITCH) {
			if (mouseY >= y && mouseY < y + TOGGLE_HEIGHT) return rolePermScroll.offset + i;
		}
		return -1;
	}

	// The wheel's list on this page: its roles, the picker's members, or the open role's switches
	@Nullable
	private Scroll roleScrollAt(int x, int y) {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return overRoleBand(ROLE_TOP, x, y) ? roleScroll : null;
		if (rolePicking) return overRoleBand(ROLE_PICK_Y, x, y) ? rolePickScroll : null;
		if (x < this.leftPos + PAGE_INSET || x >= this.leftPos + ROLE_RIGHT) return null;
		if (y < this.topPos + ROLE_TOGGLES_Y || y >= this.topPos + ROLE_TOGGLES_BOTTOM) return null;
		return rolePermScroll;
	}

	private boolean overRoleBand(int topY, int x, int y) {
		return x >= rowLeft() && x < rowLeft() + ROW_WIDTH + HOVER_DROP
			&& y >= this.topPos + topY && y < this.topPos + PAGE_HEIGHT - PAGE_INSET;
	}

	// A click on a role row opens it; a click in the picker ticks or unticks that member
	private boolean clickRoleRows(int x, int y) {
		if (roleDialogOpen) return false;
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) {
			int row = roleListRowAt(x, y);
			if (row < 0 || row >= directoryRoles().size()) return false;
			showRole(directoryRoles().get(row));
			return true;
		}
		if (!rolePicking) return false;
		int row = rolePickRowAt(x, y);
		List<S2CTeamDirectory.MemberRow> picks = pickableMembers();
		if (row < 0 || row >= picks.size()) return false;
		UUID player = picks.get(row).uuid();
		if (!rolePicks.remove(player)) rolePicks.add(player);
		lastClick = null;
		return true;
	}

	// Opens a role's own page, with its name already in the field
	private void showRole(S2CTeamDirectory.RoleRow role) {
		openRoleId = role.id();
		rolePicking = false;
		roleDeleteArmed = false;
		rolePermScroll.offset = 0;
		rolePickScroll.offset = 0;
		roleName = new PaperField("screen.capitol.manager.roles.name", RoleRules.NAME_MAX_LENGTH,
			() -> this.leftPos + PAGE_INSET + 1, () -> this.topPos + ROLE_NAME_Y, roleFieldWidth());
		roleName.setValue(role.name());
		roleName.onEnter(this::renameRole);
		rebuild();
	}

	private void closeRole() {
		openRoleId = null;
		rolePicking = false;
		roleDeleteArmed = false;
		roleName = null;
		lastClick = null;
		rebuild();
	}

	// Swaps the role's page for the team's members, the ones already holding it ticked
	private void openRolePicks() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return;
		rolePicking = true;
		roleDeleteArmed = false;
		rolePicks.clear();
		for (S2CTeamDirectory.MemberRow member : pickableMembers()) {
			if (holdsRole(member, role.id())) rolePicks.add(member.uuid());
		}
		rolePickScroll.offset = 0;
		rebuild();
	}

	private void closeRolePicks() {
		rolePicking = false;
		lastClick = null;
		rebuild();
	}

	// Sends one assignment per member whose tick no longer matches what they hold
	private void applyRolePicks() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return;
		for (S2CTeamDirectory.MemberRow member : pickableMembers()) {
			boolean wanted = rolePicks.contains(member.uuid());
			if (wanted == holdsRole(member, role.id())) continue;
			PacketDistributor.sendToServer(new C2SAssignRole(member.uuid(), role.id(), wanted));
		}
		rolePicking = false;
		rebuild();
	}

	private void renameRole() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null || roleName == null) return;
		String name = roleName.getValue().trim();
		if (name.isEmpty() || name.equals(role.name())) return;
		PacketDistributor.sendToServer(new C2SEditRole(role.id(), name, 0, 0, C2SEditRole.MASK_NAME));
	}

	private void setRoleColour(S2CTeamDirectory.RoleRow role, int colour) {
		PacketDistributor.sendToServer(new C2SEditRole(role.id(), "", ROLE_COLOURS[colour], 0,
			C2SEditRole.MASK_COLOR));
	}

	private void moveRole(S2CTeamDirectory.RoleRow role, int delta) {
		PacketDistributor.sendToServer(new C2SMoveRole(role.id(), delta));
	}

	// Delete asks once more before it sends, and the chip's own label carries the question
	private void pressDelete() {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) return;
		if (!roleDeleteArmed) {
			roleDeleteArmed = true;
			rebuild();
			return;
		}
		PacketDistributor.sendToServer(new C2SDeleteRole(role.id()));
		closeRole();
	}

	private void openRoleDialog() {
		roleDialogOpen = true;
		roleDialogColour = 0;
		roleDialogName = dialogField("screen.capitol.manager.roles.dialog.name", RoleRules.NAME_MAX_LENGTH);
		roleDialogName.onEnter(this::submitRoleDialog);
		rebuild();
		pendingFocus = roleDialogName;
	}

	private void closeRoleDialog() {
		roleDialogOpen = false;
		roleDialogName = null;
		lastClick = null;
		rebuild();
	}

	// New roles start with no permissions, so nothing is handed out by accident
	private void submitRoleDialog() {
		if (roleDialogName == null) return;
		String name = roleDialogName.getValue().trim();
		if (name.isEmpty()) return;
		PacketDistributor.sendToServer(new C2SCreateRole(name, ROLE_COLOURS[roleDialogColour], 0));
		closeRoleDialog();
	}

	// The page under the ribbon: the list, the open role, or the open role's picker
	private void renderRoles(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		S2CTeamDirectory.RoleRow role = openRole();
		if (role == null) {
			renderRoleList(guiGraphics, roleListRowAt(mouseX, mouseY));
			return;
		}
		if (rolePicking) {
			renderRolePicks(guiGraphics, rolePickRowAt(mouseX, mouseY));
			return;
		}
		renderRoleDetail(guiGraphics, role, roleToggleRowAt(mouseX, mouseY));
	}

	// The team's roles, each with its rank, its own colour and how many members hold it
	private void renderRoleList(GuiGraphics guiGraphics, int hovered) {
		List<S2CTeamDirectory.RoleRow> rows = directoryRoles();
		int x = rowLeft();
		int visible = visibleRows(ROLE_TOP, BAR_PITCH);
		roleScroll.clamp(rows.size(), visible);
		if (rows.isEmpty()) {
			mailNote(guiGraphics, "screen.capitol.manager.roles.empty", ROLE_TOP);
			return;
		}
		int y = this.topPos + ROLE_TOP;
		for (int i = 0; i < visible && roleScroll.offset + i < rows.size(); i++, y += BAR_PITCH) {
			int index = roleScroll.offset + i;
			S2CTeamDirectory.RoleRow role = rows.get(index);
			rowBlit(guiGraphics, x, y, index == hovered, Section.ROLES.colour());
			renderRoleRow(guiGraphics, role, index + 1, x, y);
		}
	}

	// One role of the list: its rank, a chip of its own colour, its name and its member count
	private void renderRoleRow(GuiGraphics guiGraphics, S2CTeamDirectory.RoleRow role, int rank, int x, int y) {
		int textY = y + (BAR_HEIGHT - this.font.lineHeight) / 2 + 1;
		String rankText = rank + ".";
		guiGraphics.drawString(this.font, rankText, x + 4, textY, LABEL_INK, true);
		int swatchX = x + 4 + this.font.width(rankText) + 4;
		guiGraphics.fill(swatchX, y + (BAR_HEIGHT - ROLE_SWATCH) / 2,
			swatchX + ROLE_SWATCH, y + (BAR_HEIGHT + ROLE_SWATCH) / 2, 0xFF000000 | role.color());
		int nameX = swatchX + ROLE_SWATCH + 4;
		String count = String.valueOf(role.memberCount());
		int countX = x + ROW_WIDTH - 6 - this.font.width(count);
		String name = this.font.plainSubstrByWidth(role.name(), Math.max(8, countX - nameX - 4));
		guiGraphics.drawString(this.font, name, nameX, textY, LABEL_INK, true);
		guiGraphics.drawString(this.font, count, countX, textY, LABEL_INK, false);
	}

	// The picker: the team's members with the tick that adds each of them when Add is pressed
	private void renderRolePicks(GuiGraphics guiGraphics, int hovered) {
		List<S2CTeamDirectory.MemberRow> rows = pickableMembers();
		int x = rowLeft();
		int visible = visibleRows(ROLE_PICK_Y, BAR_PITCH);
		rolePickScroll.clamp(rows.size(), visible);
		if (rows.isEmpty()) {
			mailNote(guiGraphics, "screen.capitol.manager.roles.no_members", ROLE_PICK_Y);
			return;
		}
		int y = this.topPos + ROLE_PICK_Y;
		for (int i = 0; i < visible && rolePickScroll.offset + i < rows.size(); i++, y += BAR_PITCH) {
			int index = rolePickScroll.offset + i;
			S2CTeamDirectory.MemberRow member = rows.get(index);
			rowBlit(guiGraphics, x, y, index == hovered, Section.ROLES.colour());
			renderMailTick(guiGraphics, x + 4, y, rolePicks.contains(member.uuid()));
			renderMailMember(guiGraphics, member, x, y);
		}
	}

	// The open role: its title and rank, its name field, its colours, then all of its switches
	private void renderRoleDetail(GuiGraphics guiGraphics, S2CTeamDirectory.RoleRow role, int hovered) {
		int left = this.leftPos + PAGE_INSET;
		int right = this.leftPos + ROLE_RIGHT;

		Component title = Component.translatable("screen.capitol.manager.roles.detail", role.name());
		guiGraphics.drawString(this.font, this.font.plainSubstrByWidth(title.getString(), right - left - 54),
			left + 1, this.topPos + ROLE_TITLE_Y, SEARCH_INK, false);
		Component rank = Component.translatable("screen.capitol.manager.roles.rank",
			roleRank(role), directoryRoles().size());
		guiGraphics.drawString(this.font, rank, right - this.font.width(rank),
			this.topPos + ROLE_TITLE_Y, SEARCH_INK, false);

		if (roleName != null) {
			guiGraphics.fill(roleName.getX() - 1, roleName.getY() - 1,
				roleName.getX() + roleFieldWidth() + 1, roleName.getY() + BAR_HEIGHT + 1, SEARCH_EDGE);
		}

		boolean editable = roleEditable(role);
		int visible = visibleRows(ROLE_TOGGLES_Y, TOGGLE_PITCH, ROLE_TOGGLES_BOTTOM);
		rolePermScroll.clamp(PERMISSIONS.size(), visible);
		int y = this.topPos + ROLE_TOGGLES_Y;
		for (int i = 0; i < visible && rolePermScroll.offset + i < PERMISSIONS.size(); i++, y += TOGGLE_PITCH) {
			int index = rolePermScroll.offset + i;
			renderToggleRow(guiGraphics, PERMISSIONS.get(index), role.permissions(), editable,
				index == hovered, y, left, right);
		}
	}

	// The chip that adds a role: the sub-tab row's plus, on the Roles page's own top line
	private final class RolePlus implements Interactable {

		private boolean hovered;

		@Override
		public int getX() {
			return leftPos + PAGE_WIDTH - PAGE_INSET - PLUS_WIDTH;
		}

		@Override
		public int getY() {
			return topPos + ROLE_TOP - (hovered ? CAP_LIFT : 0);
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
			int x = getX();
			int y = topPos + ROLE_TOP;
			return new BoundingBox(x, y - CAP_LIFT, x + PLUS_WIDTH, y + CAP_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			int x = getX();
			int y = getY();
			guiGraphics.fill(x, y, x + PLUS_WIDTH, y + CAP_HEIGHT, SEARCH_EDGE);
			guiGraphics.fill(x + 1, y + 1, x + PLUS_WIDTH - 1, y + CAP_HEIGHT - 1, SEARCH_FILL);
			int centreX = x + PLUS_WIDTH / 2;
			int centreY = y + CAP_HEIGHT / 2;
			guiGraphics.fill(centreX - 3, centreY, centreX + 4, centreY + 1, SEARCH_INK);
			guiGraphics.fill(centreX, centreY - 3, centreX + 1, centreY + 4, SEARCH_INK);
		}

		@Override
		public void hovered(int x, int y) {
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (modalOpen()) return null;
			openRoleDialog();
			return this;
		}

		@Override
		public @Nullable Component tooltip() {
			return modalOpen() ? null : Component.translatable("screen.capitol.manager.roles.add");
		}
	}

	// One chip of a role's five colours; the chosen one is ringed and lifted, like the sub-tab dialog
	private final class RoleSwatch implements Interactable {

		private final int index;
		private final S2CTeamDirectory.RoleRow role;
		private boolean hovered;

		private RoleSwatch(int index, S2CTeamDirectory.RoleRow role) {
			this.index = index;
			this.role = role;
		}

		private boolean chosen() {
			return ROLE_COLOURS[index] == role.color();
		}

		@Override
		public int getX() {
			return leftPos + PAGE_INSET + 1 + index * SWATCH_STEP;
		}

		@Override
		public int getY() {
			return topPos + ROLE_SWATCH_Y - (chosen() || hovered ? CAP_LIFT : 0);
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
			int x = getX();
			int y = topPos + ROLE_SWATCH_Y;
			return new BoundingBox(x, y - CAP_LIFT, x + CAP_ART_W, y + CAP_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			int x = getX();
			int y = getY();
			if (chosen()) {
				guiGraphics.fill(x - 1, y - 1, x + CAP_ART_W + 1, y + CAP_HEIGHT + 1, SEARCH_INK);
			}
			cap(index, CAP_ART_W).renderBlit(guiGraphics, x, y);
		}

		@Override
		public void hovered(int x, int y) {
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (modalOpen()) return null;
			setRoleColour(role, index);
			return this;
		}

		@Override
		public @Nullable Component tooltip() {
			return Component.translatable("screen.capitol.manager.roles.colour." + index);
		}
	}

	// The dialog that makes a role: a name, one of five colours, and Add/Cancel over a dimmed page
	private final class RoleDialog implements Interactable {

		private int panelX() {
			return leftPos + (PAGE_WIDTH - DIALOG_WIDTH) / 2;
		}

		private int panelY() {
			return topPos + DIALOG_TOP;
		}

		private int swatchX(int colour) {
			return panelX() + 4 + colour * SWATCH_STEP;
		}

		private int swatchY() {
			return panelY() + 52;
		}

		private int buttonWidth() {
			return (DIALOG_WIDTH - 12) / 2;
		}

		private int buttonY() {
			return panelY() + 80;
		}

		private boolean ready() {
			return roleDialogName != null && !roleDialogName.getValue().trim().isEmpty();
		}

		@Override
		public int getX() {
			return leftPos;
		}

		@Override
		public int getY() {
			return topPos;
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
			return new BoundingBox(leftPos, topPos, leftPos + PAGE_WIDTH, topPos + PAGE_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			guiGraphics.fill(leftPos, topPos, leftPos + PAGE_WIDTH, topPos + PAGE_HEIGHT, DIALOG_DIM);
			int x = panelX();
			int y = panelY();
			guiGraphics.fill(x, y, x + DIALOG_WIDTH, y + DIALOG_HEIGHT, SEARCH_EDGE);
			guiGraphics.fill(x + 1, y + 1, x + DIALOG_WIDTH - 1, y + DIALOG_HEIGHT - 1, SEARCH_FILL);

			Component title = Component.translatable("screen.capitol.manager.roles.dialog.title");
			guiGraphics.drawString(font, title, x + (DIALOG_WIDTH - font.width(title)) / 2, y + 6, SEARCH_INK, false);

			if (roleDialogName != null) {
				guiGraphics.fill(roleDialogName.getX() - 1, roleDialogName.getY() - 1,
					roleDialogName.getX() + DIALOG_WIDTH - 8 + 1, roleDialogName.getY() + BAR_HEIGHT + 1, SEARCH_EDGE);
			}

			Component colourLabel = Component.translatable("screen.capitol.manager.roles.dialog.colour");
			guiGraphics.drawString(font, colourLabel, x + 4, y + 40, SEARCH_INK, false);

			for (int colour = 0; colour < ROLE_COLOURS.length; colour++) {
				int chipX = swatchX(colour);
				int chipY = swatchY();
				boolean chosen = colour == roleDialogColour;
				int top = chosen ? chipY - CAP_LIFT : chipY;
				if (chosen) guiGraphics.fill(chipX - 1, top - 1, chipX + CAP_ART_W + 1, chipY + CAP_HEIGHT + 1, SEARCH_INK);
				cap(colour, CAP_ART_W).renderBlit(guiGraphics, chipX, top);
			}

			drawDialogButton(guiGraphics, x + 4, buttonY(), buttonWidth(),
				Component.translatable("screen.capitol.manager.dialog.add"), ready());
			drawDialogButton(guiGraphics, x + 8 + buttonWidth(), buttonY(), buttonWidth(),
				Component.translatable("screen.capitol.manager.dialog.cancel"), true);
		}

		@Override
		public Interactable clickStart(int x, int y) {
			int px = panelX();
			int py = panelY();
			if (x < px || x >= px + DIALOG_WIDTH || y < py || y >= py + DIALOG_HEIGHT) {
				closeRoleDialog();
				return this;
			}
			for (int colour = 0; colour < ROLE_COLOURS.length; colour++) {
				if (x >= swatchX(colour) && x < swatchX(colour) + CAP_ART_W
					&& y >= swatchY() - CAP_LIFT && y < swatchY() + CAP_HEIGHT) {
					roleDialogColour = colour;
					return this;
				}
			}
			if (inside(x, y, px + 4, buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
				submitRoleDialog();
				return this;
			}
			if (inside(x, y, px + 8 + buttonWidth(), buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
				closeRoleDialog();
			}
			return this;
		}
	}

	// the corner sub-tabs

	// one sub tab, lifted while it is open or hovered
	private final class CornerTab implements Interactable {

		private final int index;
		// Where the row this tab belongs to starts; the Sub-Claims row and the panel's own row differ
		private final int originX;
		// The screen row the tab sits on, handed in so one class can serve every tab row
		private final int y;
		private final int colour;
		private final Component label;
		private final boolean open;
		private final Runnable onClick;
		@Nullable
		private final Runnable onRightClick;
		private boolean hovered;

		private CornerTab(int index, int originX, int y, int colour, Component label, boolean open, Runnable onClick,
						  @Nullable Runnable onRightClick) {
			this.index = index;
			this.originX = originX;
			this.y = y;
			this.colour = colour;
			this.label = label;
			this.open = open;
			this.onClick = onClick;
			this.onRightClick = onRightClick;
		}

		// the cap's flat end sits against the page, so it only reaches upward
		private boolean isLifted() {
			return open || hovered;
		}

		@Override
		public int getX() {
			return originX + index * CAP_STEP;
		}

		@Override
		public int getY() {
			return y;
		}

		@Override
		public void setX(int x) {
		}

		@Override
		public void setY(int y) {
		}

		// the row is rebuilt, never hidden, so there is no hidden state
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

		// tabs overlap by 7px, so the box stops at the lap and no pixel answers for two
		@Override
		public BoundingBox getBoundingBox() {
			int x = getX();
			int y = getY();
			int left = index == 0 ? x : x + (CAP_WIDTH - CAP_STEP);
			return new BoundingBox(left, y - CAP_LIFT, x + CAP_WIDTH, y + CAP_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			Asset.Blit art = cap(colour, CAP_WIDTH);
			if (isLifted()) art.renderBlit(guiGraphics, getX(), getY() - CAP_LIFT, CAP_WIDTH, CAP_HEIGHT + CAP_LIFT);
			else art.renderBlit(guiGraphics, getX(), getY());
		}

		@Override
		public void hovered(int x, int y) {
			if (modalOpen()) return;
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (modalOpen()) return null;
			onClick.run();
			return this;
		}

		@Override
		public void rightClickStart(int x, int y) {
			if (modalOpen() || onRightClick == null) return;
			onRightClick.run();
		}

		@Override
		public @Nullable Component tooltip() {
			return modalOpen() ? null : label;
		}
	}

	// the add chip at the row's end; it opens the add-sub-tab dialog
	private final class TabPlus implements Interactable {

		private final int index;
		private boolean hovered;

		private TabPlus(int index) {
			this.index = index;
		}

		@Override
		public int getX() {
			return rowLeft() + index * CAP_STEP + PLUS_GAP;
		}

		@Override
		public int getY() {
			return topPos + subTabY() + (hovered ? -CAP_LIFT : 0);
		}

		@Override
		public void setX(int x) {
		}

		@Override
		public void setY(int y) {
		}

		// the row is rebuilt, never hidden, so there is no hidden state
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

		// the box holds still while the chip lifts
		@Override
		public BoundingBox getBoundingBox() {
			int x = getX();
			int y = topPos + subTabY();
			return new BoundingBox(x, y - CAP_LIFT, x + PLUS_WIDTH, y + CAP_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			int x = getX();
			int y = getY();
			guiGraphics.fill(x, y, x + PLUS_WIDTH, y + CAP_HEIGHT, SEARCH_EDGE);
			guiGraphics.fill(x + 1, y + 1, x + PLUS_WIDTH - 1, y + CAP_HEIGHT - 1, SEARCH_FILL);
			// the plus itself: two ink bars crossing at the centre
			int centreX = x + PLUS_WIDTH / 2;
			int centreY = y + CAP_HEIGHT / 2;
			guiGraphics.fill(centreX - 3, centreY, centreX + 4, centreY + 1, SEARCH_INK);
			guiGraphics.fill(centreX, centreY - 3, centreX + 1, centreY + 4, SEARCH_INK);
		}

		@Override
		public void hovered(int x, int y) {
			if (modalOpen()) return;
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (modalOpen()) return null;
			openDialog();
			return this;
		}

		@Override
		public @Nullable Component tooltip() {
			return modalOpen() ? null : Component.translatable("screen.capitol.manager.subtab.add");
		}
	}

	//the "add-sub-tab" dialog

	// the add-sub-tab dialog; while it is up it covers the page and takes every click
	private final class SubTabDialog implements Interactable {

		// A tab is being ediTe
		private boolean editing() {
			return dialogTab != null;
		}

		private int dialogHeight() {
			return editing() ? DIALOG_HEIGHT_EDIT : DIALOG_HEIGHT;
		}

		private int panelX() {
			return leftPos + (PAGE_WIDTH - DIALOG_WIDTH) / 2;
		}

		private int panelY() {
			return topPos + DIALOG_TOP;
		}

		private int fieldX() {
			return panelX() + 4;
		}

		private int fieldY() {
			return panelY() + 20;
		}

		private int fieldWidth() {
			return DIALOG_WIDTH - 8;
		}

		private int swatchX(int colour) {
			return panelX() + 4 + colour * SWATCH_STEP;
		}

		private int swatchY() {
			return panelY() + 52;
		}

		private int buttonWidth() {
			return (DIALOG_WIDTH - 12) / 2;
		}

		private int buttonY() {
			return panelY() + 80;
		}

		// Delete
		private int dangerY() {
			return panelY() + 100;
		}

		// Add only goes live once a name is typed
		private boolean ready() {
			return dialogName != null && !dialogName.getValue().trim().isEmpty();
		}

		@Override
		public int getX() {
			return leftPos;
		}

		@Override
		public int getY() {
			return topPos;
		}

		@Override
		public void setX(int x) {
		}

		@Override
		public void setY(int y) {
		}

		// the dialog is added and dropped with its flag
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

		// the whole page, so a click off the panel cancels
		@Override
		public BoundingBox getBoundingBox() {
			return new BoundingBox(leftPos, topPos, leftPos + PAGE_WIDTH, topPos + PAGE_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			guiGraphics.fill(leftPos, topPos, leftPos + PAGE_WIDTH, topPos + PAGE_HEIGHT, DIALOG_DIM);
			int x = panelX();
			int y = panelY();
			int height = dialogHeight();
			guiGraphics.fill(x, y, x + DIALOG_WIDTH, y + height, SEARCH_EDGE);
			guiGraphics.fill(x + 1, y + 1, x + DIALOG_WIDTH - 1, y + height - 1, SEARCH_FILL);

			if (deleteConfirm) {
				renderDeleteConfirm(guiGraphics, x, y);
				return;
			}

			Component title = Component.translatable(editing()
				? "screen.capitol.manager.subtab.dialog.edit_title"
				: "screen.capitol.manager.subtab.dialog.title");
			guiGraphics.drawString(font, title, x + (DIALOG_WIDTH - font.width(title)) / 2, y + 6, SEARCH_INK, false);

			// the 1px ring framing the name field
			guiGraphics.fill(fieldX() - 1, fieldY() - 1, fieldX() + fieldWidth() + 1, fieldY() + BAR_HEIGHT + 1, SEARCH_EDGE);

			Component colourLabel = Component.translatable("screen.capitol.manager.subtab.dialog.colour");
			guiGraphics.drawString(font, colourLabel, x + 4, y + 40, SEARCH_INK, false);

			for (int colour = 0; colour < TeamSubTab.COLOURS; colour++) {
				int chipX = swatchX(colour);
				int chipY = swatchY();
				boolean chosen = colour == dialogColour;
				int top = chosen ? chipY - CAP_LIFT : chipY;
				// the chosen colour is ringed and lifted, so it reads as the live one
				if (chosen) guiGraphics.fill(chipX - 1, top - 1, chipX + CAP_ART_W + 1, chipY + CAP_HEIGHT + 1, SEARCH_INK);
				cap(colour, CAP_ART_W).renderBlit(guiGraphics, chipX, top);
			}

			drawDialogButton(guiGraphics, x + 4, buttonY(), buttonWidth(),
				Component.translatable(editing()
					? "screen.capitol.manager.dialog.save"
					: "screen.capitol.manager.dialog.add"), ready());
			drawDialogButton(guiGraphics, x + 8 + buttonWidth(), buttonY(), buttonWidth(),
				Component.translatable("screen.capitol.manager.dialog.cancel"), true);

			if (editing()) {
				drawDialogButton(guiGraphics, x + 4, dangerY(), DIALOG_WIDTH - 8,
					Component.translatable("screen.capitol.manager.dialog.delete"), true);
			}
		}

		/** The Delete step: the panel keeps its size but asks once more before the tab is removed. */
		private void renderDeleteConfirm(GuiGraphics guiGraphics, int x, int y) {
			Component title = Component.translatable("screen.capitol.manager.subtab.dialog.delete_title");
			guiGraphics.drawString(font, title, x + (DIALOG_WIDTH - font.width(title)) / 2, y + 6, SEARCH_INK, false);

			Component ask = Component.translatable("screen.capitol.manager.subtab.dialog.delete_confirm",
				dialogTab == null ? "" : dialogTab.name());
			guiGraphics.drawString(font, ask, x + (DIALOG_WIDTH - font.width(ask)) / 2, y + 30, SEARCH_INK, false);

			drawDialogButton(guiGraphics, x + 4, buttonY(), buttonWidth(),
				Component.translatable("screen.capitol.manager.dialog.delete"), true);
			drawDialogButton(guiGraphics, x + 8 + buttonWidth(), buttonY(), buttonWidth(),
				Component.translatable("screen.capitol.manager.dialog.cancel"), true);
		}

		private boolean inside(int x, int y, int boxX, int boxY, int width, int height) {
			return x >= boxX && x < boxX + width && y >= boxY && y < boxY + height;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			int px = panelX();
			int py = panelY();
			if (x < px || x >= px + DIALOG_WIDTH || y < py || y >= py + dialogHeight()) {
				// a click off the panel is a cancel
				closeDialog();
				return this;
			}
			if (deleteConfirm) {
				if (inside(x, y, px + 4, buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
					deleteSubTab();
					return this;
				}
				if (inside(x, y, px + 8 + buttonWidth(), buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
					closeDialog();
					return this;
				}
				return this;
			}
			for (int colour = 0; colour < TeamSubTab.COLOURS; colour++) {
				if (x >= swatchX(colour) && x < swatchX(colour) + CAP_ART_W
					&& y >= swatchY() - CAP_LIFT && y < swatchY() + CAP_HEIGHT) {
					dialogColour = colour;
					return this;
				}
			}
			if (inside(x, y, px + 4, buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
				submitDialog();
				return this;
			}
			if (inside(x, y, px + 8 + buttonWidth(), buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
				closeDialog();
				return this;
			}
			if (editing() && inside(x, y, px + 4, dangerY(), DIALOG_WIDTH - 8, BUTTON_HEIGHT)) {
				// the first press only asks; the confirmation's own Delete sends the request. The rebuild
				// takes the name field out so the confirmation reads as a panel of its own.
				deleteConfirm = true;
				rebuild();
				return this;
			}
			return this;  // on the panel but on nothing: the dialog keeps the click
		}

		private void deleteSubTab() {
			if (dialogTab == null) return;
			PacketDistributor.sendToServer(new C2SDeleteSubTab(dialogTab.id()));
			closeDialog();
		}
	}

	// A paper chip anywhere in the panel: hover warms its fill and a click runs its action
	private final class PanelChip implements Interactable {

		private final int x, y, width;
		private final Component label;
		private final Runnable action;
		// A chip that is not ready draws pale and ignores a click, so it cannot ask for the impossible
		private final BooleanSupplier ready;
		private boolean hovered;

		private PanelChip(int x, int y, int width, String labelKey, Runnable action) {
			this(x, y, width, labelKey, action, () -> true);
		}

		private PanelChip(int x, int y, int width, String labelKey, Runnable action, BooleanSupplier ready) {
			this.x = x;
			this.y = y;
			this.width = width;
			this.label = Component.translatable(labelKey);
			this.action = action;
			this.ready = ready;
		}

		@Override
		public int getX() {
			return x;
		}

		@Override
		public int getY() {
			return y;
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
			return new BoundingBox(x, y, x + width, y + CONTROL_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			boolean live = ready.getAsBoolean();
			guiGraphics.fill(x, y, x + width, y + CONTROL_HEIGHT, SEARCH_EDGE);
			guiGraphics.fill(x + 1, y + 1, x + width - 1, y + CONTROL_HEIGHT - 1,
				!live ? 0xFFE4D9BE : hovered ? 0xFFFFF6DD : SEARCH_FILL);
			String text = font.plainSubstrByWidth(label.getString(), width - 6);
			guiGraphics.drawString(font, text, x + (width - font.width(text)) / 2,
				y + (CONTROL_HEIGHT - font.lineHeight) / 2 + 1, live ? SEARCH_INK : MUTED_INK, false);
		}

		@Override
		public void hovered(int x, int y) {
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (ready.getAsBoolean()) action.run();
			return this;
		}
	}

	// The panel's one modal: a title, at most one field, and its two buttons over a dimmed page
	private final class DetailDialog implements Interactable {

		private final Prompt asking;

		private DetailDialog(Prompt asking) {
			this.asking = asking;
		}

		private int panelX() {
			return leftPos + (PAGE_WIDTH - DIALOG_WIDTH) / 2;
		}

		private int panelY() {
			return topPos + DIALOG_TOP;
		}

		// The panel is as tall as what it holds: a title, the field or the wrapped question, and the buttons
		private int dialogHeight() {
			return buttonY() - panelY() + BUTTON_HEIGHT + PROMPT_BOTTOM_PAD;
		}

		private int buttonY() {
			if (asking.asksForText()) return panelY() + PROMPT_ROW_Y + BAR_HEIGHT + PROMPT_BUTTON_GAP;
			return panelY() + PROMPT_ROW_Y + confirmLines().size() * PROMPT_LINE_PITCH + PROMPT_BUTTON_GAP;
		}

		// The question a confirmation asks, wrapped into lines that fit the panel
		private List<String> confirmLines() {
			boolean deleting = asking == Prompt.DELETE_CLAIM;
			Component ask = Component.translatable(
				"screen.capitol.manager.panel." + (deleting ? "delete_ask" : "remove_ask"),
				deleting ? (openSubClaim == null ? "" : openSubClaim.name()) : detailPlayerName());
			return wrap(ask.getString(), DIALOG_WIDTH - 8);
		}

		private int buttonWidth() {
			return (DIALOG_WIDTH - 12) / 2;
		}

		private String primaryKey() {
			return switch (asking) {
				case ADD_PLAYER -> "screen.capitol.manager.dialog.add";
				case RENAME_CLAIM -> "screen.capitol.manager.dialog.save";
				case DELETE_CLAIM -> "screen.capitol.manager.dialog.delete";
				case REMOVE_PLAYER -> "screen.capitol.manager.dialog.remove";
			};
		}

		// The primary chip is live as soon as there is something to send
		private boolean ready() {
			return !asking.asksForText() || (promptField != null && !promptField.getValue().trim().isEmpty());
		}

		@Override
		public int getX() {
			return leftPos;
		}

		@Override
		public int getY() {
			return topPos;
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

		// The whole page, so a click that misses the panel is a click off the dialog
		@Override
		public BoundingBox getBoundingBox() {
			return new BoundingBox(leftPos, topPos, leftPos + PAGE_WIDTH, topPos + PAGE_HEIGHT);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			guiGraphics.fill(leftPos, topPos, leftPos + PAGE_WIDTH, topPos + PAGE_HEIGHT, DIALOG_DIM);
			int x = panelX();
			int y = panelY();
			int height = dialogHeight();
			guiGraphics.fill(x, y, x + DIALOG_WIDTH, y + height, SEARCH_EDGE);
			guiGraphics.fill(x + 1, y + 1, x + DIALOG_WIDTH - 1, y + height - 1, SEARCH_FILL);

			Component title = Component.translatable(asking.titleKey());
			guiGraphics.drawString(font, title, x + (DIALOG_WIDTH - font.width(title)) / 2, y + 6, SEARCH_INK, false);
			if (asking.asksForText() && promptField != null) {
				// the field paints its own face; this is the 1px ink ring that frames it
				guiGraphics.fill(promptField.getX() - 1, promptField.getY() - 1,
					promptField.getX() + promptField.getBlit().getBlitWidth() + 1,
					promptField.getY() + BAR_HEIGHT + 1, SEARCH_EDGE);
			} else {
				// the question is wrapped and centred, so a long sub-claim name cannot run off the panel
				int lineY = y + PROMPT_ROW_Y;
				for (String line : confirmLines()) {
					guiGraphics.drawString(font, line, x + (DIALOG_WIDTH - font.width(line)) / 2, lineY, SEARCH_INK, false);
					lineY += PROMPT_LINE_PITCH;
				}
			}

			drawDialogButton(guiGraphics, x + 4, buttonY(), buttonWidth(),
				Component.translatable(primaryKey()), ready());
			drawDialogButton(guiGraphics, x + 8 + buttonWidth(), buttonY(), buttonWidth(),
				Component.translatable("screen.capitol.manager.dialog.cancel"), true);
		}

		@Override
		public Interactable clickStart(int x, int y) {
			int px = panelX();
			int py = panelY();
			if (x < px || x >= px + DIALOG_WIDTH || y < py || y >= py + dialogHeight()) {
				// a click that misses the panel is a cancel, the way a dialog usually closes
				closePrompt();
				return this;
			}
			if (inside(x, y, px + 4, buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
				submitPrompt();
				return this;
			}
			if (inside(x, y, px + 8 + buttonWidth(), buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
				closePrompt();
			}
			return this;  // on the panel but on nothing: the dialog keeps the click
		}
	}

	private static boolean inside(int x, int y, int boxX, int boxY, int width, int height) {
		return x >= boxX && x < boxX + width && y >= boxY && y < boxY + height;
	}

	// the ribbons

	// One ribbon of the row. Small when its section is closed, large when open
	private final class RibbonTab implements Interactable.BlitInteractable {

		private final Section section;
		private boolean hovered;
		private boolean hidden;

		private RibbonTab(Section section) {
			this.section = section;
		}

		// the open section is already pulled out, so it needs no tooltip
		private boolean isLarge() {
			return section == selected;
		}

		private boolean isLowered() {
			return hovered && !isLarge();
		}

		@Override
		public int getX() {
			return leftPos + rowInset() + section.column() * RIBBON_PITCH;
		}

		@Override
		public int getY() {
			return topPos;
		}

		@Override
		public void setX(int x) {}

		@Override
		public void setY(int y) {}

		@Override
		public Asset.Blit getBlit() {
			return ribbon(section.colour(), isLarge());
		}

		// the box never moves, so hovering the ribbon or its extra 3px cannot flicker it
		@Override
		public BoundingBox getBoundingBox() {
			int x = getX();
			int height = isLarge() ? LARGE_H : SMALL_H + HOVER_DROP;
			return new BoundingBox(x, topPos, x + RIBBON_WIDTH, topPos + height);
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			if (isHidden()) return;
			Asset.Blit blit = getBlit();
			if (isLowered()) {
				// the ribbon keeps its top and grows the 3px downward instead
				blit.renderBlit(guiGraphics, getX(), topPos, RIBBON_WIDTH, blit.getBlitHeight() + HOVER_DROP);
			} else {
				blit.renderBlit(guiGraphics, getX(), topPos);
			}
			if (isLarge()) renderLabel(guiGraphics);
		}

		// the section's name, rotated to run bottom to top
		private void renderLabel(GuiGraphics guiGraphics) {
			Component label = section.title();
			int width = font.width(label);

			guiGraphics.pose().pushPose();
			guiGraphics.pose().translate(getX() + RIBBON_WIDTH / 2f, topPos + LARGE_H / 2f, 0f);
			guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(-90f));
			guiGraphics.drawString(font, label, -width / 2, -font.lineHeight / 2, LABEL_INK, true);
			guiGraphics.pose().popPose();
		}

		@Override
		public void hovered(int x, int y) {
			if (isHidden()) return;
			hovered = true;
		}

		@Override
		public void hoverLeave(int x, int y) {
			hovered = false;
		}

		@Override
		public Interactable clickStart(int x, int y) {
			if (isHidden()) return null;
			// a dialog or the panel's prompt covers the page, so a ribbon behind one must not swap sections
			if (modalOpen()) return null;
			select(section);
			return this;
		}

		@Override
		public @Nullable Component tooltip() {
			return isLarge() || modalOpen() ? null : section.title();
		}

		@Override
		public boolean isHidden() {
			return hidden;
		}

		@Override
		public void show() {
			hidden = false;
		}

		@Override
		public void hide() {
			hidden = true;
		}
	}
}
