package com.createcivilization.capitol.common.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public class CapitolConfig {

	public static final ModConfigSpec SPEC;

	// Claims
	public static final ModConfigSpec.IntValue MAX_TEAM_CLAIMS;
	public static final ModConfigSpec.IntValue CLAIM_RADIUS;
	public static final ModConfigSpec.EnumValue<ListType> CLAIMABLE_DIMENSIONS_LIST_TYPE;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> CLAIMABLE_DIMENSIONS;
	public static final ModConfigSpec.BooleanValue SUBLEVEL_CLAIM_OVERLAP;
	public static final ModConfigSpec.DoubleValue AUTO_CLAIM_COOLDOWN;

	// Teams
	public static final ModConfigSpec.IntValue MAX_TEAM_MEMBERS;
	public static final ModConfigSpec.IntValue INVITE_EXPIRY_SECONDS;
	public static final ModConfigSpec.BooleanValue DISPLAY_TAGS_IN_CHAT;
	public static final ModConfigSpec.BooleanValue DISPLAY_TAGS_IN_TAB_LIST;
	public static final ModConfigSpec.ConfigValue<String> TEAM_TAG_CHAT_FORMAT;
	public static final ModConfigSpec.ConfigValue<String> TEAM_TAG_LIST_FORMAT;

	// Roles
	public static final ModConfigSpec.IntValue MAX_ROLES_PER_TEAM;
	public static final ModConfigSpec.IntValue MAX_EXTRA_ROLES_PER_MEMBER;
	public static final ModConfigSpec.BooleanValue ALLOW_PLAYER_ROLE_COLOURS;

	// Sub-claims
	public static final ModConfigSpec.IntValue MAX_SUB_CLAIMS_PER_PLAYER;

	// Mayors
	public static final ModConfigSpec.BooleanValue ENFORCE_CAPITOL_TIER_CLAIM_LIMITS;

	// Disband
	public static final ModConfigSpec.IntValue DISBAND_APPROVAL_HOURS;
	public static final ModConfigSpec.IntValue DISBAND_PROTECTION_LOCK_HOURS;

	// Mail
	public static final ModConfigSpec.BooleanValue MAIL_ENABLED;
	public static final ModConfigSpec.BooleanValue MAIL_ALLOW_EXTERNAL;
	public static final ModConfigSpec.IntValue MAIL_SUBJECT_MAX;
	public static final ModConfigSpec.IntValue MAIL_BODY_MAX;
	public static final ModConfigSpec.IntValue MAIL_MAX_RECIPIENTS;
	public static final ModConfigSpec.IntValue MAIL_RETENTION_DAYS;
	public static final ModConfigSpec.IntValue MAIL_SEND_COOLDOWN_SECONDS;
	public static final ModConfigSpec.IntValue MAIL_EXTERNAL_COOLDOWN_SECONDS;

	// Capitol block tiers
	public static final ModConfigSpec.IntValue CAPITOL_VILLAGE_MAX_CLAIMS;
	public static final ModConfigSpec.IntValue CAPITOL_TOWN_MAX_CLAIMS;
	public static final ModConfigSpec.IntValue CAPITOL_CITY_MAX_CLAIMS;
	public static final ModConfigSpec.IntValue CAPITOL_VILLAGE_UPKEEP;
	public static final ModConfigSpec.IntValue CAPITOL_TOWN_UPKEEP;
	public static final ModConfigSpec.IntValue CAPITOL_CITY_UPKEEP;

	// Forceloading
	public static final ModConfigSpec.BooleanValue FORCELOAD_ENABLED;
	public static final ModConfigSpec.IntValue FORCELOAD_MAX_PER_TEAM;

	// War
	public static final ModConfigSpec.DoubleValue WAR_DECAY_MULTIPLIER;
	public static final ModConfigSpec.IntValue WAR_TAKEOVER_INCREMENT;
	public static final ModConfigSpec.IntValue WAR_TAKEOVER_DECREMENT;
	public static final ModConfigSpec.IntValue MAX_WAR_TAKEOVER_AMOUNT;
	public static final ModConfigSpec.DoubleValue CAPITOL_CONQUER_PERCENT;

	// Server-wide protection toggles
	public static final ModConfigSpec.BooleanValue PROTECT_FIRE_SPREAD;
	public static final ModConfigSpec.BooleanValue PROTECT_PISTONS;
	public static final ModConfigSpec.BooleanValue PROTECT_FLUID_FLOW;
	public static final ModConfigSpec.BooleanValue PROTECT_CROP_TRAMPLING;

	// Team-level protection defaults
	public static final ModConfigSpec.BooleanValue DEFAULT_EXPLOSION;
	public static final ModConfigSpec.BooleanValue DEFAULT_MOB_GRIEFING;
	public static final ModConfigSpec.BooleanValue DEFAULT_FIRE;
	public static final ModConfigSpec.BooleanValue DEFAULT_PISTON;
	public static final ModConfigSpec.BooleanValue DEFAULT_FLUID_FLOW;
	public static final ModConfigSpec.BooleanValue DEFAULT_DISPENSER;
	public static final ModConfigSpec.BooleanValue DEFAULT_CROP_TRAMPLING;
	public static final ModConfigSpec.BooleanValue DEFAULT_SCULK;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> TEAM_CONFIGURABLE_PROTECTIONS;

	// Entity lists
	public static final ModConfigSpec.ConfigValue<List<? extends String>> ENTITIES_ALLOWED_TO_GRIEF;
	public static final ModConfigSpec.EnumValue<ListType> ENTITY_PROTECTION_LIST_TYPE;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> PROTECTED_ENTITIES;

	// Exceptions
	public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCK_INTERACTION_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCK_BREAK_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCK_PLACE_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> ITEM_USE_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> OPEN_CONTAINER_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> REDSTONE_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> ENTITY_INTERACT_EXCEPTIONS;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> ANY_ACTION_EXCEPTIONS;

	public enum ListType {
		ONLY,
		ALL_BUT
	}

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

		builder.comment("Claim settings").push("claims");

		MAX_TEAM_CLAIMS = builder
			.comment("Maximum chunks a team can claim.")
			.defineInRange("maxTeamClaims", 1000, 1, Integer.MAX_VALUE);

		CLAIM_RADIUS = builder
			.comment("Max chunk radius from the player for claim/unclaim actions.")
			.defineInRange("claimRadius", 8, 0, Integer.MAX_VALUE);

		CLAIMABLE_DIMENSIONS_LIST_TYPE = builder
			.comment("ONLY = only listed dimensions are claimable. ALL_BUT = all except listed.")
			.defineEnum("claimableDimensionsListType", ListType.ALL_BUT);

		CLAIMABLE_DIMENSIONS = builder
			.comment("Dimensions to include/exclude depending on list type above.")
			.defineListAllowEmpty("claimableDimensions", List.of(), () -> "", o -> o instanceof String);

		SUBLEVEL_CLAIM_OVERLAP = builder
			.comment("When true makes it so when a sub-level enters someone's claim they gain permission to it as well.",
				"This is good to use if you are worried about players being able to grief with sub-levels,",
				"or don't want a looming airship over your base you can't do anything about")
				.define("sublevelClaimOverlap", true);

		AUTO_CLAIM_COOLDOWN = builder
			.comment("How long a player must wait before being able to claim the next chunk while autoclaiming.",
				"Given in seconds.")
				.defineInRange("autoClaimCooldown", 1.0, 0, Integer.MAX_VALUE);

		builder.pop();

		builder.comment("Team settings.").push("teams");

		MAX_TEAM_MEMBERS = builder
			.comment("Maximum members a team can have. 0 = unlimited.")
			.defineInRange("maxMembers", 50, 0, Integer.MAX_VALUE);

		INVITE_EXPIRY_SECONDS = builder
			.comment("How long a team invite stays valid, in seconds.")
			.defineInRange("inviteExpirySeconds", 120, 1, Integer.MAX_VALUE);

		DISPLAY_TAGS_IN_CHAT = builder
			.comment("Whether chat messages show the sender's team tag.")
			.define("displayTagsInChat", true);

		DISPLAY_TAGS_IN_TAB_LIST = builder
			.comment("Whether the tab list shows each player's team tag.")
			.define("displayTagsInTabList", true);

		TEAM_TAG_CHAT_FORMAT = builder
			.comment("Chat name format. %t = team tag, %p = player name.")
			.define("teamTagChatFormat", "<[%t] %p>");

		TEAM_TAG_LIST_FORMAT = builder
			.comment("Tab list name format. %t = team tag, %p = player name.")
			.define("teamTagListFormat", "[%t] %p");

		builder.pop();

		builder.comment("Role management caps.").push("roles");

		MAX_ROLES_PER_TEAM = builder
			.comment("Maximum roles a team can have, including system roles. 0 = unlimited.")
			.defineInRange("maxRolesPerTeam", 20, 0, Integer.MAX_VALUE);

		MAX_EXTRA_ROLES_PER_MEMBER = builder
			.comment("Maximum extra roles a member can hold on top of their base role. 0 = unlimited.")
			.defineInRange("maxExtraRolesPerMember", 5, 0, Integer.MAX_VALUE);

		ALLOW_PLAYER_ROLE_COLOURS = builder
			.comment("Let a member's role colour override the team colour on their tag. Falls back to the team colour.")
			.define("allowPlayerRoleColours", true);

		builder.pop();

		builder.comment("Sub-claim limits.").push("subclaims");

		MAX_SUB_CLAIMS_PER_PLAYER = builder
			.comment("Maximum sub-claims a player can own. 0 = unlimited.")
			.defineInRange("maxSubClaimsPerPlayer", 0, 0, Integer.MAX_VALUE);

		builder.pop();

		builder.comment("Mayor settings.").push("mayors");

		ENFORCE_CAPITOL_TIER_CLAIM_LIMITS = builder
			.comment("Cap the chunks a capitol block controls at its tier's maxClaims.")
			.define("enforceCapitolTierClaimLimits", false);

		builder.pop();		builder.comment("Disband approval flow.").push("disband");

		DISBAND_APPROVAL_HOURS = builder
			.comment("How long a pending disband request stays valid, in hours.")
			.defineInRange("approvalHours", 48, 1, Integer.MAX_VALUE);

		DISBAND_PROTECTION_LOCK_HOURS = builder
			.comment("After the approver set changes, how long before a new disband can start, in hours.")
			.defineInRange("protectionLockHours", 24, 0, Integer.MAX_VALUE);

		builder.pop();

		builder.comment("In-team mail and its limits.").push("mail");

		MAIL_ENABLED = builder.comment("Whether mail is enabled at all.").define("enabled", true);
		MAIL_ALLOW_EXTERNAL = builder.comment("Whether teams can mail other teams.").define("allowExternal", true);
		MAIL_SUBJECT_MAX = builder.comment("Max subject length.").defineInRange("subjectMax", 48, 1, 512);
		MAIL_BODY_MAX = builder.comment("Max body length.").defineInRange("bodyMax", 512, 1, 8192);
		MAIL_MAX_RECIPIENTS = builder.comment("Max recipients per message.").defineInRange("maxRecipients", 50, 1, 1000);
		MAIL_RETENTION_DAYS = builder.comment("How many days mail is kept before it is purged.").defineInRange("retentionDays", 30, 1, Integer.MAX_VALUE);
		MAIL_SEND_COOLDOWN_SECONDS = builder.comment("Seconds between sends.").defineInRange("sendCooldownSeconds", 5, 0, Integer.MAX_VALUE);
		MAIL_EXTERNAL_COOLDOWN_SECONDS = builder.comment("Seconds between external sends.").defineInRange("externalCooldownSeconds", 60, 0, Integer.MAX_VALUE);

		builder.pop();

		builder.comment("Capitol block tiers (Village -> Town -> City).",
			"Max claims + upkeep per tier. Not enforced yet - per-block claims/upkeep payment are future work."
		).push("capitolBlockTiers");

		CAPITOL_VILLAGE_MAX_CLAIMS = builder
			.comment("Max claims a Village capitol block controls.")
			.defineInRange("villageMaxClaims", 100, 1, Integer.MAX_VALUE);

		CAPITOL_TOWN_MAX_CLAIMS = builder
			.comment("Max claims a Town capitol block controls.")
			.defineInRange("townMaxClaims", 300, 1, Integer.MAX_VALUE);

		CAPITOL_CITY_MAX_CLAIMS = builder
			.comment("Max claims a City capitol block controls.")
			.defineInRange("cityMaxClaims", 600, 1, Integer.MAX_VALUE);

		CAPITOL_VILLAGE_UPKEEP = builder
			.comment("Upkeep for a Village capitol block (not charged yet).")
			.defineInRange("villageUpkeep", 5, 0, Integer.MAX_VALUE);

		CAPITOL_TOWN_UPKEEP = builder
			.comment("Upkeep for a Town capitol block (not charged yet).")
			.defineInRange("townUpkeep", 15, 0, Integer.MAX_VALUE);

		CAPITOL_CITY_UPKEEP = builder
			.comment("Upkeep for a City capitol block (not charged yet).")
			.defineInRange("cityUpkeep", 40, 0, Integer.MAX_VALUE);

		builder.pop();

		builder.comment("Chunk forceloading settings.").push("forceloading");

		FORCELOAD_ENABLED = builder
			.comment("Whether chunk forceloading is enabled.")
			.define("enabled", true);

		FORCELOAD_MAX_PER_TEAM = builder
			.comment("Max forceloaded chunks per team. 0 = unlimited.")
			.defineInRange("maxPerTeam", 10, 0, Integer.MAX_VALUE);

		builder.pop();

		builder.comment("War settings for the chunk takeover system.").push("war");

		WAR_DECAY_MULTIPLIER = builder
			.comment("Multiplier applied to the takeover decrement when nobody is contesting a chunk.")
			.defineInRange("warDecayMultiplier", 0.5d, 0d, 100d);

		WAR_TAKEOVER_INCREMENT = builder
			.comment("The int increase per tick for war takeover progress (per enemy player in the chunk).")
			.defineInRange("warTakeoverIncrement", 1, 0, Integer.MAX_VALUE);

		WAR_TAKEOVER_DECREMENT = builder
			.comment("The int decrease per tick for war takeover progress (per defending player in the chunk).")
			.defineInRange("warTakeoverDecrement", 1, 0, Integer.MAX_VALUE);

		MAX_WAR_TAKEOVER_AMOUNT = builder
			.comment("The maximum amount of war takeover progress (divide value by 20 to get time in seconds).")
			.defineInRange("maxWarTakeoverAmount", 600, 1, Integer.MAX_VALUE);

		CAPITOL_CONQUER_PERCENT = builder
			.comment("Fraction of a team's capitol blocks that must fall before its claims can be taken (not enforced yet).")
			.defineInRange("capitolConquerPercent", 0.6d, 0d, 100d);

		builder.pop();

		builder.comment("Server-wide protection toggles for claimed chunks.").push("protection");

		PROTECT_FIRE_SPREAD = builder.comment("Prevent fire spread in claims.").define("fireSpread", true);
		PROTECT_PISTONS = builder.comment("Prevent pistons pushing/pulling across claim boundaries.").define("pistons", true);
		PROTECT_FLUID_FLOW = builder.comment("Prevent fluid flowing across claim boundaries.").define("fluidFlow", true);
		PROTECT_CROP_TRAMPLING = builder.comment("Prevent non-player crop trampling in claims.").define("cropTrampling", true);

		builder.comment(
			"Default protection values for new teams. true = protection enabled (event blocked).",
			"Teams can toggle these if listed in teamConfigurableProtections."
		).push("teamDefaults");

		DEFAULT_EXPLOSION = builder.define("defaultExplosion", true);
		DEFAULT_MOB_GRIEFING = builder.define("defaultMobGriefing", true);
		DEFAULT_FIRE = builder.define("defaultFire", true);
		DEFAULT_PISTON = builder.define("defaultPiston", true);
		DEFAULT_FLUID_FLOW = builder.define("defaultFluidFlow", true);
		DEFAULT_DISPENSER = builder.define("defaultDispenser", true);
		DEFAULT_CROP_TRAMPLING = builder.define("defaultCropTrampling", true);
		DEFAULT_SCULK = builder.define("defaultSculk", false);

		TEAM_CONFIGURABLE_PROTECTIONS = builder
			.comment("Which protections teams can toggle. Keys: explosion, mob_griefing, fire, piston, fluid_flow, dispenser, crop_trampling, sculk")
			.defineListAllowEmpty("teamConfigurableProtections", List.of(
				"explosion", "mob_griefing", "fire"
			), () -> "", o -> o instanceof String);

		builder.pop();
		builder.pop();

		builder.comment(
			"Entity griefing lists. Supports resource locations, #tags, *wildcards, and (a|b) grouping."
		).push("entityLists");

		ENTITIES_ALLOWED_TO_GRIEF = builder
			.comment("Entities always allowed to grief blocks in claims.")
			.defineListAllowEmpty("entitiesAllowedToGrief", List.of("minecraft:sheep"), () -> "", o -> o instanceof String);

		ENTITY_PROTECTION_LIST_TYPE = builder
			.comment("ONLY = only listed entities are protected. ALL_BUT = all except listed.")
			.defineEnum("protectedEntitiesListType", ListType.ALL_BUT);

		PROTECTED_ENTITIES = builder
			.comment("Entities affected by kill/interact protection. Interpretation depends on list type above.")
			.defineListAllowEmpty("protectedEntities", List.of(), () -> "", o -> o instanceof String);

		builder.pop();

		builder.comment("Global exception lists that always apply regardless of team settings.").push("exceptions");

		BLOCK_INTERACTION_EXCEPTIONS = builder
			.comment("Blocks anyone can interact with in claims. Supports #tags and *wildcards.")
			.defineListAllowEmpty("blockInteractionExceptions", List.of(
				"minecraft:crafting_table", "minecraft:ender_chest"
			), () -> "", o -> o instanceof String);

		BLOCK_BREAK_EXCEPTIONS = builder
			.comment("Blocks anyone can break in claims.")
			.defineListAllowEmpty("blockBreakExceptions", List.of(), () -> "", o -> o instanceof String);

		BLOCK_PLACE_EXCEPTIONS = builder
			.comment("Blocks anyone can place in claims.")
			.defineListAllowEmpty("blockPlaceExceptions", List.of(), () -> "", o -> o instanceof String);

		ITEM_USE_EXCEPTIONS = builder
			.comment("Items anyone can use in claims.")
			.defineListAllowEmpty("itemUseExceptions", List.of(), () -> "", o -> o instanceof String);

		OPEN_CONTAINER_EXCEPTIONS = builder
			.comment("Containers anyone can open in claims, regardless of team settings.")
			.defineListAllowEmpty("openContainerExceptions", List.of(), () -> "", o -> o instanceof String);

		REDSTONE_EXCEPTIONS = builder
			.comment("Redstone components anyone can trigger in claims.")
			.defineListAllowEmpty("redstoneExceptions", List.of(), () -> "", o -> o instanceof String);

		ENTITY_INTERACT_EXCEPTIONS = builder
			.comment("Entities anyone can interact with in claims (villagers, item frames, ...). Does not allow attacking them.")
			.defineListAllowEmpty("entityInteractExceptions", List.of(), () -> "", o -> o instanceof String);

		ANY_ACTION_EXCEPTIONS = builder
			.comment("Blocks exempt from ALL actions (break + place + interact + use) at once.")
			.defineListAllowEmpty("anyActionExceptions", List.of(), () -> "", o -> o instanceof String);

		builder.pop();

		SPEC = builder.build();
	}
}
