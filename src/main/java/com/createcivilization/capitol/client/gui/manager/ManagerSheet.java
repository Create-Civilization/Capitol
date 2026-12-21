package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.Capitol;
import com.createcivilization.capitol.client.gui.base.Asset;
import com.createcivilization.capitol.common.data.MailLimits;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import static com.createcivilization.capitol.client.gui.manager.ManagerLayout.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

// The Manager's art: where every piece sits on manager_layout.png, the inks and the sizes the screen is laid out with.
// The sheet's positions can be overridden in assets/capitol/manager_sheet.json, so a re-cut of the art needs no recompile.
// This class knows nothing about the screen, so it is always ready before the screen asks for it.
public final class ManagerSheet {

	private ManagerSheet() {}

	// the numbers from the json, or empty if it can't be read (the defaults below then stay)
	private static final class Overrides {
		static final JsonObject VALUES = load();

		private static JsonObject load() {
			try (InputStream in = ManagerSheet.class.getResourceAsStream("/assets/capitol/manager_sheet.json")) {
				if (in == null) return new JsonObject();
				return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			} catch (Exception e) {
				Capitol.LOGGER.warn("Could not read manager_sheet.json, using the built-in sheet positions", e);
				return new JsonObject();
			}
		}
	}

	private static int art(String key, int fallback) {
		try {
			return Overrides.VALUES.has(key) ? Overrides.VALUES.get(key).getAsInt() : fallback;
		} catch (Exception e) {
			return fallback;
		}
	}

	//the sheet

	public static final Asset SHEET = new Asset(
		ResourceLocation.fromNamespaceAndPath(Capitol.MOD_ID, "textures/gui/manager_layout.png"), 256, 256);

	public static final int PAGE_WIDTH = art("PAGE_WIDTH", 149);
	public static final int PAGE_HEIGHT = art("PAGE_HEIGHT", 241);

	// P - the tall page, its own tight box on the sheet.
	public static final Asset.Blit PAGE = SHEET.blit(1, 1, PAGE_WIDTH, PAGE_HEIGHT);

	//The page's own border lines sit 2px in, so content starts just inside them.
	public static final int PAGE_INSET = 5;

	// Where a page's content starts: just under the open ribbon; and where it starts under a row of corner tabs

	// How far in from a row's left edge the page's own text starts, so it clears the page's border line
	public static final int TEXT_INSET = 3;

	// The least gap left between the page and the screen's edge before the page is drawn smaller
	public static final int SCREEN_MARGIN = 2;

	// the sheet's colours, indexed 0..4

	// one index per colour for whole sheet: verticals at column 151+19i and horizontal
	// bars on row 130+15i
	public static final int COLOUR_COLUMN = art("COLOUR_COLUMN", 151);
	public static final int COLOUR_PITCH = art("COLOUR_PITCH", 19);
	public static final int BAR_U = art("BAR_U", 151);
	public static final int BAR_V = art("BAR_V", 130);
	public static final int BAR_PITCH = art("BAR_PITCH", 15);
	public static final int BAR_HEIGHT = art("BAR_HEIGHT", 14);

	// the (vertical?) hanging ribbons from the top of the page

	public static final int RIBBON_WIDTH = art("RIBBON_WIDTH", 18);
	public static final int SMALL_V = art("SMALL_V", 75);
	public static final int SMALL_H = art("SMALL_H", 31);
	public static final int LARGE_V = art("LARGE_V", 1);
	public static final int LARGE_H = art("LARGE_H", 73);
	public static final int RIBBON_PITCH = 22;

	/**
	 * This is how far (when player's mouse hovers over a ribbon) it extends. 
	 * The art is not re-cut: the same blit is drawn 3px longer from there, so a
	 * hanging ribbon grows downward and a horizontal one grows to the right.
	 */
	public static final int HOVER_DROP = 3;

	// Where a page's content starts: just under the open ribbon, and under a row of corner tabs after that.
	public static final int PAGE_TOP = LARGE_H + 7;

	public static final int LABEL_INK = 0xFFFFFF;

	//A ribbon, small while its section is closed and large while it is the open one.
	public static Asset.Blit ribbon(int colour, boolean large) {
		int column = COLOUR_COLUMN + COLOUR_PITCH * colour;
		return large
			? SHEET.blit(column, LARGE_V, RIBBON_WIDTH, LARGE_H)
			: SHEET.blit(column, SMALL_V, RIBBON_WIDTH, SMALL_H);
	}

	//horizontal ribbons

	public static final int FACE = 8;
	public static final int ROW_GAP = 4;
	public static final int BAR_WIDTH = art("BAR_WIDTH", 65); // The horizontal ribbon art is cut, so that the forked bit is to its right.
	public static final int ROW_WIDTH = 105; 	//How wide a horizontal ribbon is, drawn stretched to this width.
	public static final int ROW_LEFT = -1; // how far the horizontal ribbons should start from the left of the page.

	// search field colour customisation

	// The page's parchment, a shade lighter, so the field reads as a recess in the paper
	public static final int SEARCH_FILL = 0xFFF5E7C8;

	// The dark ink the page's frame is drawn in
	public static final int SEARCH_EDGE = 0xFF4C4940;

	// Near-black paper ink for what has been typed
	public static final int SEARCH_INK = 0xFF3B3630;

	// Pale ink for a row the viewer may read but not act on
	public static final int MUTED_INK = 0xFF8A8578;

	// The paper tints: a chip that is not ready, and one the mouse is resting on
	public static final int PAPER_DIM = 0xFFE4D9BE;
	public static final int PAPER_WARM = 0xFFFFF6DD;

	// An ink-ringed box with a face of the given paper
	public static void paperBox(GuiGraphics guiGraphics, int x, int y, int width, int height, int face) {
		guiGraphics.fill(x, y, x + width, y + height, SEARCH_EDGE);
		guiGraphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, face);
	}

	// A one-pixel ink frame just inside the box, leaving what is inside it alone
	public static void inkFrame(GuiGraphics guiGraphics, int left, int top, int right, int bottom) {
		guiGraphics.fill(left, top, right, top + 1, SEARCH_EDGE);
		guiGraphics.fill(left, bottom - 1, right, bottom, SEARCH_EDGE);
		guiGraphics.fill(left, top, left + 1, bottom, SEARCH_EDGE);
		guiGraphics.fill(right - 1, top, right, bottom, SEARCH_EDGE);
	}

	// The green a picked box fills with, so a ticked row reads at a glance
	public static final int TICK_GREEN = 0xFF4E9A3C;

	// A clear 105x14 patch of the sheet: the field draws its own face, this is only its hit-box
	public static final int BLANK_U = art("BLANK_U", 1);
	public static final int BLANK_V = art("BLANK_V", 242);

	//how the horizontal ribbon is cut from the texture sheet
	public static Asset.Blit bar(int colour) {
		return SHEET.blit(BAR_U, BAR_V + BAR_PITCH * colour, BAR_WIDTH, BAR_HEIGHT)
			.stretchedTo(ROW_WIDTH, BAR_HEIGHT);
	}

	// How the ribbon extends when the mouse is hovering over it.
	public static void rowBlit(GuiGraphics guiGraphics, int x, int y, boolean hovered, int colour) {
		Asset.Blit bar = bar(colour);
		if (hovered) bar.renderBlit(guiGraphics, x, y, ROW_WIDTH + HOVER_DROP, BAR_HEIGHT);
		else bar.renderBlit(guiGraphics, x, y);
	}

	//the Team section's sub-tabs

	// The corner piece, cut once per colour.
	public static final int CAP_U = art("CAP_U", 217);
	public static final int CAP_V = art("CAP_V", 130);
	public static final int CAP_ART_W = art("CAP_ART_W", 20);
	public static final int CAP_ART_PITCH = art("CAP_ART_PITCH", 14);
	public static final int CAP_WIDTH = art("CAP_WIDTH", 29);
	public static final int CAP_HEIGHT = art("CAP_HEIGHT", 13);
	public static final int TAB_ROW_BOTTOM = PAGE_TOP + CAP_HEIGHT + ROW_GAP;
	public static final int CAP_STEP = 22;		// How far apart two tabs start.
	public static final int CAP_LIFT = 3;		// How far an open tab extends
	// The Sub-claim section's two default tabs, black for team's and gold for your own.
	public static final int SUBTAB_ALL = 0;
	public static final int SUBTAB_MINE = 1;
	public static final int CAP_BLACK = 3;
	public static final int CAP_YELLOW = 4;
	// The Team section's own three tabs, shown only to viewers who may edit the team.
	public static final int TEAM_TAB_MEMBERS = 0;
	public static final int TEAM_TAB_TEAM = 1;
	public static final int TEAM_TAB_CLAIMS = 2;
	// The Members section's two tabs: the people, and the invitations waiting on an answer.
	public static final int MEMBERS_TAB_MEMBERS = 0;
	public static final int MEMBERS_TAB_INVITES = 1;
	// The Mail section's two fixed tabs; fixed for everyone.
	public static final int MAIL_TAB_INBOX = 0;
	public static final int MAIL_TAB_SEND = 1;
	public static final int PLUS_WIDTH = 13;		// The add button at the edge of the ribbon.
	public static final int PLUS_GAP = 8;

	// the open sub-claim's detail panel

	// Where the panel starts, measured from the page's left edge
	public static final int DETAIL_LEFT = 18;
	public static final int DETAIL_RIGHT = PAGE_WIDTH - 7;

	// The tip a tucked row is cut back to
	public static final int TONGUE_SRC = art("TONGUE_SRC", 9);
	public static final int TONGUE_WIDTH = art("TONGUE_WIDTH", 15);

	// The panel's first content row, under the sub-tab row, and where its own tabs and list sit
	public static final int DETAIL_TOP = TAB_ROW_BOTTOM;
	public static final int DETAIL_TABS_Y = DETAIL_TOP + 40;
	public static final int DETAIL_LIST_Y = DETAIL_TABS_Y + CAP_HEIGHT + ROW_GAP + 1;

	// One toggle row: its height, and the gap that separates it from the next
	public static final int TOGGLE_HEIGHT = 11;
	public static final int TOGGLE_PITCH = 13;

	// The line of controls a tab can carry above its rows: one chip tall, just under its tab row
	public static final int CONTROL_HEIGHT = 14;
	public static final int CONTROL_Y = DETAIL_TABS_Y + CAP_HEIGHT + 1;

	// The caps the panel's prompts type under, matched to the ones the server re-checks
	public static final int SUB_CLAIM_NAME_MAX = 32;
	public static final int PLAYER_NAME_MAX = 16;

	// The switch at the right of a toggle row: green when it is set, red when it is not
	public static final int SWITCH_WIDTH = 11;
	public static final int SWITCH_HEIGHT = 7;
	public static final int SWITCH_ON = 0xFF4F9D4A;
	public static final int SWITCH_OFF = 0xFFAE4A42;

	// How big another owner's face is drawn inside the round ribbon the header leads with
	public static final int OWNER_FACE = 10;

	// the round ribbon: the sheet's rounded banner piece, one per colour

	// The banner's own row on the sheet; its column is the same one the verticals use
	public static final int ROUND_V = art("ROUND_V", 107);
	public static final int ROUND_WIDTH = art("ROUND_WIDTH", 18);
	public static final int ROUND_HEIGHT = art("ROUND_HEIGHT", 22);

	// A round ribbon of one colour, cut at its own size rather than stretched
	public static Asset.Blit roundRibbon(int colour) {
		return SHEET.blit(COLOUR_COLUMN + COLOUR_PITCH * colour, ROUND_V, ROUND_WIDTH, ROUND_HEIGHT);
	}

	// The panel prompt's own layout: one text row under the title, then the two buttons
	public static final int PROMPT_ROW_Y = 20;
	public static final int PROMPT_LINE_PITCH = 10;
	public static final int PROMPT_BUTTON_GAP = 10;
	public static final int PROMPT_BOTTOM_PAD = 8;

	// The scroll bar: a recessed track at the list's right edge and the thumb that rides it
	public static final int SCROLLBAR_WIDTH = 3;

	// The panel's own three tabs, all in the sheet's yellow, none of them editable
	public static final int DETAIL_TAB_PERMISSIONS = 0;
	public static final int DETAIL_TAB_PLAYERS = 1;
	public static final int DETAIL_TAB_OTHER = 2;

	// The Other tab's two faces: its three buttons, or the member picker it swaps in
	public static final int OTHER_BUTTONS = 0;
	public static final int OTHER_TRANSFER = 1;

	// The forked tip of a row's bar
	public static Asset.Blit tip(int colour) {
		return SHEET.blit(BAR_U + BAR_WIDTH - TONGUE_SRC, BAR_V + BAR_PITCH * colour, TONGUE_SRC, BAR_HEIGHT)
			.stretchedTo(TONGUE_WIDTH, BAR_HEIGHT);
	}

	// the add-sub-tab dialog

	public static final int DIALOG_WIDTH = 121;
	public static final int DIALOG_HEIGHT = 102;
	public static final int DIALOG_TOP = 62;		// Just above centre, so its a page of its own laid over the manager
	public static final int DIALOG_HEIGHT_EDIT = 120; //for Edit/Delete buttons on the dialog box pop-up.
	public static final int SWATCH_STEP = 23;
	public static final int BUTTON_HEIGHT = 14;
	public static final int DIALOG_DIM = 0x80000000;	// aesthetic dimming of the manager behind the dialog panel, to keep it in focus

	// the Mail section's two pages

	// The row under the mail tabs: the inbox boxes start here and fill the page
	public static final int MAIL_TOP = TAB_ROW_BOTTOM;

	// The inbox's boxes: one per mail, filling the page inside its border under the tabs
	public static final int INBOX_LEFT = PAGE_INSET;
	public static final int INBOX_RIGHT = PAGE_WIDTH - PAGE_INSET;
	public static final int INBOX_WIDTH = INBOX_RIGHT - INBOX_LEFT;
	public static final int INBOX_GAP = 2;
	public static final int INBOX_BOX_COUNT = MailLimits.INBOX_CAPACITY;
	public static final int INBOX_SPAN = PAGE_HEIGHT - PAGE_INSET - MAIL_TOP;
	public static final int INBOX_BOX_HEIGHT =
		(INBOX_SPAN - (INBOX_BOX_COUNT - 1) * INBOX_GAP) / INBOX_BOX_COUNT;

	// The Send page, top to bottom: the kind tabs, their targets, subject, message, then Send
	public static final int MAIL_TARGET_Y = below(MAIL_TOP, CAP_HEIGHT, ROW_GAP);
	public static final int MAIL_BODY_HEIGHT = 49;
	// the Send button sits on the page's bottom line, the message above it and the subject above that
	public static final int MAIL_SEND_Y = above(PAGE_HEIGHT - PAGE_INSET, 0, BUTTON_HEIGHT);
	public static final int MAIL_BODY_Y = above(MAIL_SEND_Y, ROW_GAP, MAIL_BODY_HEIGHT);
	public static final int MAIL_SUBJECT_Y = above(MAIL_BODY_Y, ROW_GAP, BAR_HEIGHT);
	public static final int MAIL_TARGET_BOTTOM = MAIL_SUBJECT_Y - ROW_GAP;

	// The reader's frame, laid over the list while a mail is open
	public static final int MAIL_PANEL_LEFT = 1;
	public static final int MAIL_PANEL_RIGHT = PAGE_WIDTH - 3;

	// The compose fields, the same width as a team row and set in the middle of the page
	public static final int MAIL_FIELD_WIDTH = ROW_WIDTH - 2;
	public static final int MAIL_FIELD_LEFT = centred(PAGE_WIDTH, MAIL_FIELD_WIDTH);
	public static final int MAIL_PANEL_TOP = MAIL_TOP - 4;
	public static final int MAIL_PANEL_BOTTOM = PAGE_HEIGHT - PAGE_INSET;
	public static final int MAIL_READER_TOP = MAIL_PANEL_TOP + 50;
	public static final int MAIL_READER_BOTTOM = MAIL_PANEL_BOTTOM - BUTTON_HEIGHT - 6;
	public static final int MAIL_READER_WIDTH = MAIL_PANEL_RIGHT - MAIL_PANEL_LEFT - 14;

	// The unread dot and the tick a picked target wears, both measured inside a row
	public static final int MAIL_UNREAD = 3;
	public static final int MAIL_TICK = 5;

	// the Roles section

	// The role list starts under the open ribbon, since the page carries no field of its own
	public static final int ROLE_TOP = PAGE_TOP;

	// Where the role page's content stops, leaving its scroll bar its own column
	public static final int ROLE_RIGHT = PAGE_WIDTH - PAGE_INSET - SCROLLBAR_WIDTH - 1;

	// The role page, top to bottom: its title, its name field, its colour chips, then its switches
	public static final int ROLE_TITLE_Y = below(ROLE_TOP, CONTROL_HEIGHT, 5);
	public static final int ROLE_NAME_Y = below(ROLE_TITLE_Y, 10, 0);
	public static final int ROLE_SWATCH_Y = below(ROLE_NAME_Y, BAR_HEIGHT, 5);
	public static final int ROLE_TOGGLES_Y = below(ROLE_SWATCH_Y, CAP_HEIGHT, 5);

	// The bottom line, where the role's member picker and its delete chip sit
	public static final int ROLE_BUTTON_Y = above(PAGE_HEIGHT - PAGE_INSET, 0, CONTROL_HEIGHT);
	public static final int ROLE_TOGGLES_BOTTOM = ROLE_BUTTON_Y - 3;

	// The picker's rows start a control line under the page's top
	public static final int ROLE_PICK_Y = below(ROLE_TOP, CONTROL_HEIGHT, 5);

	// How big a role's own colour is drawn in its list row
	public static final int ROLE_SWATCH = 6;

	// The five role colours, the same inks the sheet cuts its ribbons and caps in
	public static final int[] ROLE_COLOURS = {0x5F1E1A, 0x263F2F, 0x1F3751, 0x413E3D, 0x61501C};

	// A cap piece of one colour, drawn at the given width
	public static Asset.Blit cap(int colour, int width) {
		return SHEET.blit(CAP_U, CAP_V + CAP_ART_PITCH * colour, CAP_ART_W, CAP_HEIGHT)
			.stretchedTo(width, CAP_HEIGHT);
	}
}
