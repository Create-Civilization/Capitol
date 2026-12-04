package com.createcivilization.capitol.server.commands.mail;

import com.createcivilization.capitol.common.data.MailBody;
import com.createcivilization.capitol.common.data.MailHeader;
import com.createcivilization.capitol.common.data.MailLimits;
import com.createcivilization.capitol.common.data.MailSummary;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.data.TeamRole;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import com.createcivilization.capitol.common.managers.MailManager;
import com.createcivilization.capitol.common.managers.RoleManager;
import com.createcivilization.capitol.common.networking.packets.C2SMailAction;
import com.createcivilization.capitol.common.networking.packets.S2CInboxPage;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Text-side mail front end, mainly for testing and console use; the Manager GUI
 * drives the same {@link MailManager} calls through packets.
 */

public class MailCommand {

	public static LiteralArgumentBuilder<CommandSourceStack> register() {
		return Commands.literal("mail")
			.then(Commands.literal("send")
				.then(Commands.literal("team")
					.then(Commands.argument("subject", StringArgumentType.string())
						.then(Commands.argument("body", StringArgumentType.greedyString())
							.executes(MailCommand::sendTeam))))
				.then(Commands.literal("role")
					.then(Commands.argument("role", StringArgumentType.word())
						.suggests((context, builder) -> {
							Team team = teamOf(context);
							if (team == null) return builder.buildFuture();
							for (TeamRole role : DatabaseManager.database.getTeamRoles(team)) builder.suggest(role.name());
							return builder.buildFuture();
						})
						.then(Commands.argument("subject", StringArgumentType.string())
							.then(Commands.argument("body", StringArgumentType.greedyString())
								.executes(context -> sendRole(context))))))
				.then(Commands.literal("member")
					.then(Commands.argument("player", StringArgumentType.string())
						.then(Commands.argument("subject", StringArgumentType.string())
							.then(Commands.argument("body", StringArgumentType.greedyString())
								.executes(context -> sendMember(context))))))
				.then(Commands.literal("external")
					.then(Commands.argument("team", StringArgumentType.string())
						.then(Commands.argument("subject", StringArgumentType.string())
							.then(Commands.argument("body", StringArgumentType.greedyString())
								.executes(context -> sendExternal(context)))))))
			// ops only: read anyone's inbox in chat, one clickable line per message
			.then(Commands.literal("peek")
				.requires(source -> source.hasPermission(4))
				.then(Commands.argument("player", StringArgumentType.word())
					.suggests((context, builder) -> {
						for (ServerPlayer online : context.getSource().getServer().getPlayerList().getPlayers()) {
							builder.suggest(online.getGameProfile().getName());
						}
						return builder.buildFuture();
					})
					.executes(MailCommand::peekInbox)
					.then(Commands.argument("id", LongArgumentType.longArg(1))
						.executes(MailCommand::peekMail))))
			.then(Commands.literal("inbox")
				.executes(context -> inbox(context, 0))
				.then(Commands.argument("page", IntegerArgumentType.integer(0))
					.executes(context -> inbox(context, IntegerArgumentType.getInteger(context, "page")))))
			.then(Commands.literal("sent")
				.executes(context -> sent(context, 0))
				.then(Commands.argument("page", IntegerArgumentType.integer(0))
					.executes(context -> sent(context, IntegerArgumentType.getInteger(context, "page")))))
			.then(Commands.literal("read")
				.then(Commands.argument("id", LongArgumentType.longArg(1))
					.executes(MailCommand::read)))
			.then(Commands.literal("delete")
				.then(Commands.argument("id", LongArgumentType.longArg(1))
					.executes(MailCommand::delete)));
	}

	private static int sendMember(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		Team team = teamOf(context);
		if (player == null || team == null) return notInTeam(context);

		String name = StringArgumentType.getString(context, "player");
		Optional<GameProfile> profile = context.getSource().getServer().getProfileCache().get(name);
		if (profile.isEmpty() || !DatabaseManager.database.isPlayerInTeam(profile.get().getId(), team)) {
			return fail(context, "commands.capitol.team.member.not_found");
		}
		MailManager.Target target = new MailManager.Target(Set.of(profile.get().getId()), Set.of(), false, null);
		return deliver(context, player, team, target);
	}

	private static int sendRole(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		Team team = teamOf(context);
		if (player == null || team == null) return notInTeam(context);

		String name = StringArgumentType.getString(context, "role");
		TeamRole role = DatabaseManager.database.getRoleByName(team, name);
		if (role == null) return fail(context, "commands.capitol.team.role.not_found");
		MailManager.Target target = new MailManager.Target(Set.of(), Set.of(role.id()), false, null);
		return deliver(context, player, team, target);
	}

	private static int sendExternal(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		Team team = teamOf(context);
		if (player == null || team == null) return notInTeam(context);

		Team target = DatabaseManager.database.getTeamByName(StringArgumentType.getString(context, "team"));
		if (target == null) return fail(context, "commands.capitol.mail.external_not_found");
		MailManager.Target mailTarget = new MailManager.Target(Set.of(), Set.of(), false, target.getId());
		return deliver(context, player, team, mailTarget);
	}

	private static int sendTeam(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		Team team = teamOf(context);
		if (player == null || team == null) return notInTeam(context);
		MailManager.Target target = new MailManager.Target(Set.of(), Set.of(), true, null);
		return deliver(context, player, team, target);
	}

	private static int deliver(CommandContext<CommandSourceStack> context, Player player, Team team, MailManager.Target target) {
		String subject = StringArgumentType.getString(context, "subject");
		String body = StringArgumentType.getString(context, "body");

		RoleManager.Check result = MailManager.send(player, team, target, subject, body);
		if (!result.ok()) return fail(context, result.langKey(), result.args());

		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.sent")
			.withStyle(ChatFormatting.GRAY), false);
		return 1;
	}

	private static int inbox(CommandContext<CommandSourceStack> context, int page) {
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;
		showPage(context, MailManager.buildPage(player, S2CInboxPage.BOX_INBOX, page));
		return 1;
	}

	private static int sent(CommandContext<CommandSourceStack> context, int page) {
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;
		showPage(context, MailManager.buildPage(player, S2CInboxPage.BOX_SENT, page));
		return 1;
	}

	private static int read(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;
		long id = LongArgumentType.getLong(context, "id");
		S2CMailBody mail = MailManager.open(player, id);
		if (mail == null) return fail(context, "commands.capitol.mail.not_found");
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.read.header",
			mail.subject(), mail.senderName() == null ? "-" : mail.senderName())
			.withStyle(ChatFormatting.GOLD), false);
		context.getSource().sendSuccess(() -> Component.literal(mail.body()).withStyle(ChatFormatting.GRAY), false);
		return 1;
	}

	private static int delete(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;
		MailManager.applyAction(player, LongArgumentType.getLong(context, "id"), C2SMailAction.ACTION_DELETE);
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.deleted")
			.withStyle(ChatFormatting.GRAY), false);
		return 1;
	}

	private static void showPage(CommandContext<CommandSourceStack> context, S2CInboxPage page) {
		List<MailSummary> mails = page.mails();
		if (mails.isEmpty()) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.empty")
				.withStyle(ChatFormatting.GRAY), false);
			return;
		}
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.list.header",
			page.box(), page.page() + 1, page.unread()).withStyle(ChatFormatting.GOLD), false);
		for (MailSummary mail : mails) {
			String tag = mail.read() ? " " : "*";
			String from = mail.senderName() == null ? (mail.teamName() == null ? "-" : mail.teamName()) : mail.senderName();
			context.getSource().sendSuccess(() -> Component.literal("#" + mail.id() + tag + " " + from + ": " + mail.subject())
				.withStyle(mail.read() ? ChatFormatting.GRAY : ChatFormatting.WHITE), false);
		}
	}

	// Lists another player's whole inbox in the operator's own chat, one line per message
	private static int peekInbox(CommandContext<CommandSourceStack> context) {
		GameProfile target = peekTarget(context);
		if (target == null) return 0;

		List<MailHeader> mails = DatabaseManager.database.getInboxPage(target.getId(), 0, MailLimits.INBOX_CAPACITY);
		if (mails.isEmpty()) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.peek.empty", target.getName())
				.withStyle(ChatFormatting.GRAY), false);
			return 1;
		}

		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.peek.header",
			target.getName(), mails.size()).withStyle(ChatFormatting.GOLD), false);
		for (MailHeader mail : mails) {
			String from = senderName(context, mail.senderUuid());
			String tag = mail.read() ? " " : "*";
			Component line = Component.translatable("commands.capitol.mail.peek.entry",
				"#" + mail.id(), tag, from, mail.subject())
				.withStyle(style -> style
					.withColor(mail.read() ? ChatFormatting.GRAY : ChatFormatting.WHITE)
					.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
						"/capitol mail peek " + target.getName() + " " + mail.id()))
					.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
						Component.translatable("commands.capitol.mail.peek.hover"))));
			context.getSource().sendSuccess(() -> line, false);
		}
		return 1;
	}

	// Prints one message of that inbox to the operator's chat, without marking it read
	private static int peekMail(CommandContext<CommandSourceStack> context) {
		GameProfile target = peekTarget(context);
		if (target == null) return 0;

		long id = LongArgumentType.getLong(context, "id");
		MailBody mail = DatabaseManager.database.getMailBody(id, target.getId());
		if (mail == null) return fail(context, "commands.capitol.mail.not_found");

		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.mail.read.header",
			mail.subject(), senderName(context, mail.senderUuid())).withStyle(ChatFormatting.GOLD), false);
		context.getSource().sendSuccess(() -> Component.literal(mail.body()).withStyle(ChatFormatting.GRAY), false);
		return 1;
	}

	// the inbox an op asked for, resolved through the profile cache so it works offline too
	@Nullable
	private static GameProfile peekTarget(CommandContext<CommandSourceStack> context) {
		String name = StringArgumentType.getString(context, "player");
		Optional<GameProfile> profile = context.getSource().getServer().getProfileCache().get(name);
		if (profile.isEmpty()) {
			fail(context, "commands.capitol.no_player_found", name);
			return null;
		}
		return profile.get();
	}

	private static String senderName(CommandContext<CommandSourceStack> context, @Nullable UUID sender) {
		if (sender == null) return "-";
		return context.getSource().getServer().getProfileCache().get(sender).map(GameProfile::getName).orElse("-");
	}

	private static Team teamOf(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		if (player == null) return null;
		return DatabaseManager.database.getPlayerTeam(player);
	}

	private static int notInTeam(CommandContext<CommandSourceStack> context) {
		return fail(context, "commands.capitol.not_in_team_error");
	}

	private static int fail(CommandContext<CommandSourceStack> context, String key, Object... args) {
		context.getSource().sendFailure(Component.translatable(key, args).withStyle(ChatFormatting.RED));
		return 0;
	}
}
