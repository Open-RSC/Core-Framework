package com.openrsc.server.plugins.authentic.commands;

import com.openrsc.server.database.GameDatabaseException;
import com.openrsc.server.database.impl.mysql.queries.logging.StaffLog;
import com.openrsc.server.database.struct.LinkedPlayer;
import com.openrsc.server.database.struct.PlayerIps;
import com.openrsc.server.event.DelayedEvent;
import com.openrsc.server.event.rsc.ImmediateEvent;
import com.openrsc.server.login.CharacterCreateRequest;
import com.openrsc.server.login.LoginRequest;
import com.openrsc.server.login.ValidatedLogin;
import com.openrsc.server.model.Point;
import com.openrsc.server.model.entity.UnregisterForcefulness;
import com.openrsc.server.model.entity.player.Player;
import com.openrsc.server.net.rsc.ActionSender;
import com.openrsc.server.plugins.QuestInterface;
import com.openrsc.server.plugins.shared.constants.Quests;
import com.openrsc.server.plugins.triggers.CommandTrigger;
import com.openrsc.server.util.rsc.DataConversions;
import com.openrsc.server.util.rsc.MessageType;
import com.openrsc.server.util.rsc.StringUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.text.DateFormat;
import java.util.*;
import java.util.stream.Collectors;

import static com.openrsc.server.plugins.Functions.config;

public final class SuperModerator implements CommandTrigger {
	private static final Logger LOGGER = LogManager.getLogger(SuperModerator.class);

	public static String messagePrefix = null;
	public static String badSyntaxPrefix = null;

	public boolean blockCommand(Player player, String command, String[] args) {
		return player.isSuperMod();
	}

	@Override
	public void onCommand(Player player, String command, String[] args) {
		if(messagePrefix == null) {
			messagePrefix = config().MESSAGE_PREFIX;
		}
		if(badSyntaxPrefix == null) {
			badSyntaxPrefix = config().BAD_SYNTAX_PREFIX;
		}

		if (command.equalsIgnoreCase("setcache") || command.equalsIgnoreCase("scache") || command.equalsIgnoreCase("storecache")) {
			setCache(player, command, args);
		} else if (command.equalsIgnoreCase("deletecache") || command.equalsIgnoreCase("dcache") || command.equalsIgnoreCase("removecache") || command.equalsIgnoreCase("rcache")) {
			removeCache(player, command, args);
		} else if (command.equalsIgnoreCase("setquest") || command.equalsIgnoreCase("queststage") || command.equalsIgnoreCase("setqueststage") || command.equalsIgnoreCase("resetquest") || command.equalsIgnoreCase("resetq")) {
			setQuest(player, command, args);
		} else if (command.equalsIgnoreCase("questcomplete") || command.equalsIgnoreCase("questcom")) {
			setQuestComplete(player, command, args);
		} else if (command.equalsIgnoreCase("completeallquests")) {
			completeAllQuests(player);
		} else if (command.equalsIgnoreCase("viewipbans")) {
			queryIPBans(player, command, args);
		} else if (command.equalsIgnoreCase("unbanall")) {
			unbanPlayersByRelatedIps(player, command, args);
		} else if (command.equalsIgnoreCase("banall")) {
			banPlayersByRelatedIps(player, command, args);
		} else if (command.equalsIgnoreCase("ipban") || command.equalsIgnoreCase("banip")) {
			banPlayerIP(player, command, args);
		} else if (command.equalsIgnoreCase("syncipbans") || command.equalsIgnoreCase("sip")) {
			syncIPBans(player, command, args);
		} else if (command.equalsIgnoreCase("viewipmutes")) {
			queryIPMutes(player, command, args);
		} else if (command.equalsIgnoreCase("ipmute") || command.equalsIgnoreCase("muteip")) {
			mutePlayerIP(player, command, args);
		} else if (command.equalsIgnoreCase("syncipmutes") || command.equalsIgnoreCase("sipm")) {
			syncIPMutes(player, command, args);
		} else if (command.equalsIgnoreCase("ipcount")) {
			countOnlineByIP(player, command, args);
		} else if (command.equalsIgnoreCase("simlogin")) {
			simulateLoginResponse(player, command, args);
		} else if (command.equalsIgnoreCase("simregister")) {
			simulateRegisterResponse(player, command, args);
		} else if (command.equalsIgnoreCase("cleanidle") || command.equalsIgnoreCase("cleanidleconns") || command.equalsIgnoreCase("cleanidleconnections")) {
			cleanIdleConnections(player, command, args);
		}
	}

	private void setCache(Player player, String command, String[] args) {
		if (args.length < 2) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " (name) [cache_key] [cache_value]");
			return;
		}

		int keyArg = args.length >= 3 ? 1 : 0;
		int valArg = args.length >= 3 ? 2 : 1;

		Player targetPlayer = args.length >= 3 ?
			player.getWorld().getPlayer(DataConversions.usernameToHash(args[0])) :
			player;

		if (targetPlayer == null) {
			player.message(messagePrefix + "Invalid name or player is not online");
			return;
		}

		if (!targetPlayer.isDefaultUser() && targetPlayer.getUsernameHash() != player.getUsernameHash() && player.getGroupID() >= targetPlayer.getGroupID()) {
			player.message(messagePrefix + "You can not modify cache of a staff member of equal or greater rank.");
			return;
		}

		if (args[keyArg].equals("invisible")) {
			player.message(messagePrefix + "Can not change that cache value. Use ::invisible instead.");
			return;
		}

		if (args[keyArg].equals("invulnerable")) {
			player.message(messagePrefix + "Can not change that cache value. Use ::invulnerable instead.");
			return;
		}

		if (targetPlayer.getCache().hasKey(args[keyArg])) {
			player.message(messagePrefix + targetPlayer.getUsername() + " already has that setting set.");
			return;
		}


		try {
			int value = Integer.parseInt(args[valArg]);
			targetPlayer.getCache().store(args[keyArg], value);
		} catch (NumberFormatException e) {
			try {
				boolean value = DataConversions.parseBoolean(args[valArg]);
				targetPlayer.getCache().store(args[keyArg], value);
			} catch (NumberFormatException ex) {
				targetPlayer.getCache().store(args[keyArg], args[valArg]);
			}
		}

		player.message(messagePrefix + "Added " + args[keyArg] + " with value " + args[valArg] + " to " + targetPlayer.getUsername() + "'s cache");
	}

	private void removeCache(Player player, String command, String[] args) {
		if (args.length < 2) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " (name) [cache_key]");
			return;
		}

		int keyArg = args.length >= 2 ? 1 : 0;

		Player targetPlayer = args.length >= 2 ?
			player.getWorld().getPlayer(DataConversions.usernameToHash(args[0])) :
			player;

		if (targetPlayer == null) {
			player.message(messagePrefix + "Invalid name or player is not online");
			return;
		}

		if (!targetPlayer.isDefaultUser() && targetPlayer.getUsernameHash() != player.getUsernameHash() && player.getGroupID() >= targetPlayer.getGroupID()) {
			player.message(messagePrefix + "You can not modify cache of a staff member of equal or greater rank.");
			return;
		}

		if (!targetPlayer.getCache().hasKey(args[keyArg])) {
			player.message(messagePrefix + targetPlayer.getUsername() + " does not have the cache key " + args[keyArg] + " set");
			return;
		}

		targetPlayer.getCache().remove(args[keyArg]);
		player.message(messagePrefix + "Removed " + targetPlayer.getUsername() + "'s cache key " + args[keyArg]);
	}

	private void setQuest(Player player, String command, String[] args) {
		if (args.length < 3) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [player] [questId] (stage)");
			return;
		}

		Player targetPlayer = player.getWorld().getPlayer(DataConversions.usernameToHash(args[0]));

		if (targetPlayer == null) {
			player.message(messagePrefix + "Invalid name or player is not online");
			return;
		}

		if (!targetPlayer.isDefaultUser() && targetPlayer.getUsernameHash() != player.getUsernameHash() && player.getGroupID() >= targetPlayer.getGroupID()) {
			player.message(messagePrefix + "You can not modify quests of a staff member of equal or greater rank.");
			return;
		}

		int quest;
		try {
			quest = Integer.parseInt(args[1]);
		} catch (NumberFormatException ex) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [player] [questId] (stage)");
			return;
		}

		int stage;
		if (args.length >= 3) {
			try {
				stage = Integer.parseInt(args[2]);
			} catch (NumberFormatException ex) {
				player.message(badSyntaxPrefix + command.toUpperCase() + " [player] [questId] (stage)");
				return;
			}
		} else {
			stage = 0;
		}

		targetPlayer.updateQuestStage(quest, stage);
		if (targetPlayer.getUsernameHash() != player.getUsernameHash() && !player.isInvisibleTo(targetPlayer)) {
			targetPlayer.message(messagePrefix + "A staff member has changed your quest stage for QuestID " + quest + " to stage " + stage);
		}
		player.message(messagePrefix + "You have changed " + targetPlayer.getUsername() + "'s QuestID: " + quest + " to Stage: " + stage + ".");
	}

	private void setQuestComplete(Player player, String command, String[] args) {
		if (args.length < 2) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [player] [questId]");
			return;
		}

		Player targetPlayer = player.getWorld().getPlayer(DataConversions.usernameToHash(args[0]));

		if (targetPlayer == null) {
			player.message(messagePrefix + "Invalid name or player is not online");
			return;
		}

		if (!targetPlayer.isDefaultUser() && targetPlayer.getUsernameHash() != player.getUsernameHash() && player.getGroupID() >= targetPlayer.getGroupID()) {
			player.message(messagePrefix + "You can not modify quests of a staff member of equal or greater rank.");
			return;
		}

		int quest;
		try {
			quest = Integer.parseInt(args[1]);
		} catch (NumberFormatException ex) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [player] [questId]");
			return;
		}

		targetPlayer.sendQuestComplete(quest);
		if (targetPlayer.getUsernameHash() != player.getUsernameHash() && !player.isInvisibleTo(targetPlayer)) {
			targetPlayer.message(messagePrefix + "A staff member has changed your quest to completed for QuestID " + quest);
		}
		player.message(messagePrefix + "You have completed Quest ID " + quest + " for " + targetPlayer.getUsername());
	}

	private void completeAllQuests(Player player) {
		for (QuestInterface quest : player.getWorld().getQuests()) {
			setQuestComplete(player, "questcomplete", new String[]{player.getUsername(), String.valueOf(quest.getQuestId())});
		}
	}

	private String stripPort(String ip) {
		// Sometimes we have slashes in IPs that need to be removed
		ip = ip.replaceAll("/","");

		// IPv4
		if (ip.contains(".") && ip.contains(":")) {
			return ip.substring(0, ip.lastIndexOf(":"));
		}
		return ip;
	}

	// Decides whether a ban/mute is redundant for a player who already has one. The stored value is 0 (none),
	// -1 (permanent), or an epoch-millis expiry for a temp restriction. When lifting (unban/unmute) we only act
	// on players who have something stored. When applying, we skip players already covered by an equal-or-longer
	// restriction, but never skip a temp restriction when upgrading to permanent.
	private boolean isRestrictionRedundant(long existing, long newExpiry, long now, boolean lifting) {
		if (lifting) {
			return existing == 0;
		}
		if (existing == -1) {
			return true;
		}
		if (newExpiry == -1) {
			return false;
		}
		return existing > now && existing >= newExpiry;
	}

	// Resolves an offline (or online) player's username to the single IP address we should ipban/ipmute.
	// Returns null and messages the issuer with the reason if the username does not exist or only ever
	// connected from localhost (webclient-only). Follows the same login/creation IP preference as ::banall.
	private String resolveIpFromUsername(Player player, String username) throws GameDatabaseException {
		PlayerIps playerIps = player.getWorld().getServer().getDatabase().playerIps(username);
		if (playerIps == null) {
			player.message(messagePrefix + "No player found with the username " + username + ".");
			return null;
		}
		playerIps.creationIp = stripPort(playerIps.creationIp);
		playerIps.loginIp = stripPort(playerIps.loginIp);
		boolean localCreationIp = playerIps.creationIp.equals("127.0.0.1");
		boolean localLoginIp = playerIps.loginIp.equals("127.0.0.1");
		boolean neverLoggedIn = playerIps.loginIp.equals("0.0.0.0");

		if ((localCreationIp && localLoginIp) || (localCreationIp && neverLoggedIn)) {
			player.message(messagePrefix + username + " was a webclient-only player.");
			return null;
		} else if (localCreationIp) {
			return playerIps.loginIp;
		} else if (localLoginIp || neverLoggedIn) {
			return playerIps.creationIp;
		}
		return playerIps.loginIp;
	}

	private void unbanPlayersByRelatedIps(Player player, String command, String[] args) {
		if (args.length < 1) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [username]");
			return;
		}
		banPlayersByRelatedIps(player, command, new String[]{ args[0], "0" });
	}

	private void banPlayersByRelatedIps(Player player, String command, String[] args) {
		if (args.length < 1) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [username] [time in minutes, -1 for permanent, 0 to unban]");
			return;
		}

		String targetPlayerUsername = args[0].replace('.', ' ');
		int minutes;

		// Parse duration
		if (args.length >= 2) {
			try {
				minutes = Integer.parseInt(args[1]);
			} catch (NumberFormatException ex) {
				player.message(badSyntaxPrefix + command.toUpperCase() + " [username] (time in minutes, -1 for permanent, 0 to unban)");
				return;
			}
		} else {
			minutes = player.isAdmin() ? -1 : 60;
		}
		try {
			if (minutes == 0 && !player.isSuperMod()) {
				player.message(messagePrefix + "You are not allowed to unban users.");
				return;
			}

			if (minutes == -1 && !player.isSuperMod()) {
				player.message(messagePrefix + "You are not allowed to permanently ban users.");
				return;
			}

			if (minutes > 1440 && !player.isSuperMod()) {
				player.message(messagePrefix + "You are not allowed to ban for more than a day.");
				return;
			}

			PlayerIps playerIps = player.getWorld().getServer().getDatabase().playerIps(targetPlayerUsername);
			playerIps.creationIp = stripPort(playerIps.creationIp);
			playerIps.loginIp = stripPort(playerIps.loginIp);
			boolean localCreationIp = playerIps.creationIp.equals("127.0.0.1");
			boolean localLoginIp = playerIps.loginIp.equals("127.0.0.1");
			boolean neverLoggedIn = playerIps.loginIp.equals("0.0.0.0");
			final String targetPlayerUsernameLambda = targetPlayerUsername;

			if ((localCreationIp && localLoginIp) || (localCreationIp && neverLoggedIn)) {
				player.getWorld().getServer().getGameEventHandler().add(new ImmediateEvent(player.getWorld(), "BanAll Localhost Check") {
					@Override
					public void action() {
						player.message(messagePrefix + targetPlayerUsernameLambda + " was a webclient-only player.");
					}
				});
				return;
			} else if (localCreationIp) {
				playerIps.creationIp = playerIps.loginIp;
			} else if (localLoginIp || neverLoggedIn) {
				playerIps.loginIp = playerIps.creationIp;
			}

			List<LinkedPlayer> linkedPlayers = new ArrayList<>(Arrays.asList(
				player.getWorld().getServer().getDatabase().linkedPlayers(playerIps.loginIp, playerIps.creationIp)
			));

			// Decide who actually needs the ban applied. We skip accounts that are already covered by an
			// equal-or-stronger ban so we do not ban them twice, but temp bans are still upgraded to the new
			// (e.g. permanent) ban rather than being skipped, otherwise they would eventually expire (unban).
			long now = System.currentTimeMillis();
			long newBanUntil = (minutes == -1) ? -1 : (System.currentTimeMillis() + minutes * 60000L);
			List<String> usernamesToBan = new ArrayList<>();
			List<String> skippedUsernames = new ArrayList<>();
			List<String> skippedStaffUsernames = new ArrayList<>();
			// linkedPlayers can return the same account more than once (it matches against both the login and
			// creation IP), so de-duplicate by username to avoid banning or listing the same player twice.
			Set<String> seenUsernames = new HashSet<>();
			for (LinkedPlayer lp : linkedPlayers) {
				if (!seenUsernames.add(lp.username.toLowerCase())) {
					continue;
				}
				// Never action a staff account that outranks the issuer (a lower group_id is a higher rank).
				if (lp.group_id < player.getGroupID()) {
					skippedStaffUsernames.add(lp.username);
					continue;
				}
				if (isRestrictionRedundant(lp.banned, newBanUntil, now, minutes == 0)) {
					skippedUsernames.add(lp.username);
				} else {
					usernamesToBan.add(lp.username);
				}
			}

			player.getWorld().getServer().getDatabase().banPlayersByUsernames(usernamesToBan, player, minutes);

			String action = (minutes == 0) ? "unbanned" : "banned";
			String duration = (minutes == -1) ? " permanently." : (minutes == 0 ? "." : " for " + minutes + " minutes.");

			// Send message to the moderator
			player.message(messagePrefix + usernamesToBan.size() + " account(s) related to " + targetPlayerUsername + " have been " + action + duration
				+ (skippedUsernames.isEmpty() ? "" : " (" + skippedUsernames.size() + " skipped)")
				+ (skippedStaffUsernames.isEmpty() ? "" : " (" + skippedStaffUsernames.size() + " staff skipped)"));

			// Log the full list to the console/file
			LOGGER.info("[BANALL] " + player.getUsername() + " " + action + " all related to " + targetPlayerUsername + duration
				+ " Affected (" + usernamesToBan.size() + "): " + usernamesToBan
				+ (skippedUsernames.isEmpty() ? "" : " Skipped already " + action + " (" + skippedUsernames.size() + "): " + skippedUsernames)
				+ (skippedStaffUsernames.isEmpty() ? "" : " Skipped staff of greater rank (" + skippedStaffUsernames.size() + "): " + skippedStaffUsernames));

			// Log the full affected list to the staff commands Discord channel.
			String discordMsg = action + " " + usernamesToBan.size() + " account(s) related to " + targetPlayerUsername + duration
				+ (usernamesToBan.isEmpty() ? "" : " Affected: " + String.join(", ", usernamesToBan))
				+ (skippedUsernames.isEmpty() ? "" : " | Skipped already " + action + ": " + String.join(", ", skippedUsernames))
				+ (skippedStaffUsernames.isEmpty() ? "" : " | Skipped staff: " + String.join(", ", skippedStaffUsernames));
			if (player.getWorld().getServer().getDiscordService() != null) {
				player.getWorld().getServer().getDiscordService().staffActionLog(player, discordMsg);
			}

			//Database row per player could get laggy, except we run the queries on the database logger thread so it should be fine.
			for (String username : usernamesToBan) {
				String logAction = (minutes == 0)
					? "was unbanned by"
					: "was banned by";
				String logDuration = (minutes == -1)
					? " permanently"
					: (minutes == 0 ? "" : " for " + minutes + " minutes");

				player.getWorld().getServer().getGameLogger().addQuery(new StaffLog(player, 11, null,
					username + " " + logAction + " " + player.getUsername() + logDuration));
			}

			boolean noBox = !player.getClientLimitations().supportsMessageBox;

			StringBuilder builder = new StringBuilder();
			builder.append((minutes == 0 ? "@gre@Unbanned:@whi@ " : "@red@Banned:@whi@ "));

			for (int i = 0; i < usernamesToBan.size(); i++) {
				String name = usernamesToBan.get(i);
				builder.append(name);
				if (i != usernamesToBan.size() - 1) {
					builder.append("@whi@, ");
				}
				final String msg = builder.toString();
				if (noBox) {
					player.getWorld().getServer().getGameEventHandler().add(new ImmediateEvent(player.getWorld(), "BanAll Player List") {
						@Override
						public void action() {
							player.playerServerMessage(MessageType.QUEST, msg);
						}
					});
					builder.setLength(0);
				}
			}

			if (!noBox) {
				player.getWorld().getServer().getGameEventHandler().add(new ImmediateEvent(player.getWorld(), "BanAll Box") {
					@Override
					public void action() {
						ActionSender.sendBox(player, builder.toString(), usernamesToBan.size() >= 8);
					}
				});
			}

		} catch (GameDatabaseException ex) {
			player.message(messagePrefix + "A database error occurred while banning related accounts.");
			LOGGER.catching(ex);
		}
	}

	private void queryIPBans(Player player, String command, String[] args) {
		Map<String, Long> bannedIPs = player.getWorld().getServer().getPacketFilter().getIpBans();
		if (player.getClientLimitations().supportsMessageBox) {
			StringBuilder bans = new StringBuilder(String.format("Banned IPs (%d)", bannedIPs.size()) +" % %");
			for (Map.Entry<String, Long> entry : bannedIPs.entrySet()) {
				bans.append("IP: ").append(entry.getKey()).append(" - Unban Date: ").append((entry.getValue() == -1) ? "Never" : DateFormat.getInstance().format(entry.getValue())).append("%");
			}
			ActionSender.sendBox(player, bans.toString(), true);
		} else {
			player.playerServerMessage(MessageType.QUEST, String.format("Banned IPs (%d)", bannedIPs.size()));
			for (Map.Entry<String, Long> entry : bannedIPs.entrySet()) {
				player.playerServerMessage(MessageType.QUEST, String.format("IP: %s - Unban Date: %s", entry.getKey(), ((entry.getValue() == -1) ? "Never" : DateFormat.getInstance().format(entry.getValue()))));
			}
		}
	}

	private void banPlayerIP(Player player, String command, String[] args) {
		if (args.length < 1) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [ip or username] [time in minutes, -1 for permanent, 0 to unban]");
			return;
		}

		long userToBan = DataConversions.usernameToHash(args[0]);
		Player targetPlayer = player.getWorld().getPlayer(userToBan);
		String ipToBan = (targetPlayer != null) ? targetPlayer.getCurrentIP() : "";
		int time;
		if (StringUtil.isIPv4Address(args[0]) || StringUtil.isIPv6Address(args[0])) {
			ipToBan = args[0];
		} else if (ipToBan.equals("")) {
			// Not a literal IP and not an online player, so resolve an offline player's username to their IP.
			try {
				ipToBan = resolveIpFromUsername(player, args[0].replace('.', ' '));
			} catch (GameDatabaseException ex) {
				player.message(messagePrefix + "A database error occurred while looking up that player's IP.");
				LOGGER.catching(ex);
				return;
			}
			if (ipToBan == null) {
				// resolveIpFromUsername already messaged the issuer with the reason.
				return;
			}
		}
		if (ipToBan.equals("")) {
			player.message(messagePrefix + "You must enter an IP address or username to ban.");
			return;
		}
		if (args.length >= 2) {
			try {
				time = Integer.parseInt(args[1]);
			} catch (NumberFormatException ex) {
				player.message(badSyntaxPrefix + command.toUpperCase() + " [ip or username] (time in minutes, -1 for permanent, 0 to unban)");
				return;
			}
		} else {
			time = player.isAdmin() ? -1 : 60;
		}

		if (time == 0 && !player.isSuperMod()) {
			player.message(messagePrefix + "You are not allowed to unban users.");
			return;
		}

		if (time == -1 && !player.isSuperMod()) {
			player.message(messagePrefix + "You are not allowed to permanently ban users.");
			return;
		}

		if (time > 1440 && !player.isSuperMod()) {
			player.message(messagePrefix + "You are not allowed to ban for more than a day.");
			return;
		}

		if (targetPlayer != null && !targetPlayer.isDefaultUser() && targetPlayer.getUsernameHash() != player.getUsernameHash() && player.getGroupID() >= targetPlayer.getGroupID()) {
			player.message(messagePrefix + "You can not ban a staff member of equal or greater rank.");
			return;
		}

		if (targetPlayer != null) {
			targetPlayer.unregister(UnregisterForcefulness.FORCED, "You have been banned by " + player.getUsername() + " " + (time == -1 ? "permanently" : " for " + time + " minutes"));

			final String userHash = args[0];
			DelayedEvent forceUnregister = new DelayedEvent(player.getWorld(), null, 1000, "Manual Unregister Player") {
				@Override
				public void run() {
					Player forcedPlayer = getWorld().getPlayer(DataConversions.usernameToHash(userHash));
					if (forcedPlayer != null) {
						getWorld().unregisterPlayer(forcedPlayer);
					}
					running = false;
				}
			};
			player.getWorld().getServer().getGameEventHandler().add(forceUnregister);
		}

		if (time == 0) {
			player.getWorld().getServer().getGameLogger().addQuery(
				new StaffLog(player, 11, targetPlayer, player.getUsername() + " was unbanned by " + player.getUsername()));
		} else {
			player.getWorld().getServer().getGameLogger().addQuery(
				new StaffLog(player, 11, targetPlayer, player.getUsername() + " was banned by " + player.getUsername() + " " + (time == -1 ? "permanently" : " for " + time + " minutes")));
		}


		//player.message(messagePrefix + player.getWorld().getServer().getLoginExecutor().getPlayerDatabase().banPlayer(usernameToBan, time));

		player.getWorld().getServer().getPacketFilter().ipBanHost(ipToBan, (time == -1 || time == 0) ? time : (System.currentTimeMillis() + (time * 60 * 1000)), "by ipban command");
		if (time == 0) {
			player.message("IP " + ipToBan + " has been unbanned.");
		} else {
			player.message("IP " + ipToBan + " has been banned " + (time == -1 ? "permanently" : " for " + time + " minutes"));
		}
	}

	private void syncIPBans(Player player, String command, String[] args) {
		player.getWorld().getServer().getPacketFilter().reloadIpBans();
		player.message("IP bans reloaded!");
	}

	private void mutePlayerIP(Player player, String command, String[] args) {
		if (args.length < 1) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [ip or username] [time in minutes, -1 for permanent, 0 to unmute]");
			return;
		}

		long userToMute = DataConversions.usernameToHash(args[0]);
		Player targetPlayer = player.getWorld().getPlayer(userToMute);
		String ipToMute = (targetPlayer != null) ? targetPlayer.getCurrentIP() : "";
		int time;

		if (StringUtil.isIPv4Address(args[0]) || StringUtil.isIPv6Address(args[0])) {
			ipToMute = args[0];
		} else if (ipToMute.equals("")) {
			// Not a literal IP and not an online player, so resolve an offline player's username to their IP.
			try {
				ipToMute = resolveIpFromUsername(player, args[0].replace('.', ' '));
			} catch (GameDatabaseException ex) {
				player.message(messagePrefix + "A database error occurred while looking up that player's IP.");
				LOGGER.catching(ex);
				return;
			}
			if (ipToMute == null) {
				// resolveIpFromUsername already messaged the issuer with the reason.
				return;
			}
		}
		if (ipToMute.equals("")) {
			player.message(messagePrefix + "You must enter an IP address or username to mute.");
			return;
		}

		if (args.length >= 2) {
			try {
				time = Integer.parseInt(args[1]);
			} catch (NumberFormatException ex) {
				player.message(badSyntaxPrefix + command.toUpperCase() + " [ip or username] (time in minutes, -1 for permanent, 0 to unmute)");
				return;
			}
		} else {
			time = player.isAdmin() ? -1 : 60;
		}

		if (time == 0 && !player.isAdmin()) {
			player.message(messagePrefix + "You are not allowed to unmute users.");
			return;
		}
		if (time == -1 && !player.isAdmin()) {
			player.message(messagePrefix + "You are not allowed to permanently mute users.");
			return;
		}
		if (time > 1440 && !player.isAdmin()) {
			player.message(messagePrefix + "You are not allowed to mute for more than a day.");
			return;
		}

		if (targetPlayer != null && !targetPlayer.isDefaultUser() && targetPlayer.getUsernameHash() != player.getUsernameHash() && player.getGroupID() >= targetPlayer.getGroupID()) {
			player.message(messagePrefix + "You can not mute a staff member of equal or greater rank.");
			return;
		}

		if (time == 0) {
			player.getWorld().getServer().getGameLogger().addQuery(
				new StaffLog(player, 12, targetPlayer, player.getUsername() + " unmuted IP " + ipToMute));
			player.getWorld().getServer().getPacketFilter().ipMuteHost(ipToMute, 0, "by ipmute command");
			player.getWorld().getPlayers().forEach(p -> {
				p.setMuteExpires(0);
			});
			String message = player.getWorld().getServer().getDatabase().unmutePlayersByLoginIp(ipToMute);
			player.message("IP " + ipToMute + " has been unmuted: " + message);
		} else {
			player.getWorld().getServer().getGameLogger().addQuery(
				new StaffLog(player, 12, targetPlayer, player.getUsername() + " muted IP " + ipToMute + " " + (time == -1 ? "permanently" : " for " + time + " minutes")));
			player.getWorld().getServer().getPacketFilter().ipMuteHost(ipToMute, (time == -1) ? -1 : (System.currentTimeMillis() + (time * 60 * 1000)), "by ipmute command");
			player.message("IP " + ipToMute + " has been muted " + (time == -1 ? "permanently" : " for " + time + " minutes"));
		}
	}

	private void queryIPMutes(Player player, String command, String[] args) {
		Map<String, Long> mutedIPs = player.getWorld().getServer().getPacketFilter().getIpMutes();
		if (player.getClientLimitations().supportsMessageBox) {
			StringBuilder mutes = new StringBuilder(String.format("Muted IPs (%d)", mutedIPs.size()) + " % %");
			for (Map.Entry<String, Long> entry : mutedIPs.entrySet()) {
				mutes.append("IP: ").append(entry.getKey())
					.append(" - Unmute Date: ").append((entry.getValue() == -1) ? "Never" : DateFormat.getInstance().format(entry.getValue()))
					.append("%");
			}
			ActionSender.sendBox(player, mutes.toString(), true);
		} else {
			player.playerServerMessage(MessageType.QUEST, String.format("Muted IPs (%d)", mutedIPs.size()));
			for (Map.Entry<String, Long> entry : mutedIPs.entrySet()) {
				player.playerServerMessage(MessageType.QUEST,
					String.format("IP: %s - Unmute Date: %s", entry.getKey(),
						((entry.getValue() == -1) ? "Never" : DateFormat.getInstance().format(entry.getValue()))));
			}
		}
	}

	private void syncIPMutes(Player player, String command, String[] args) {
		player.getWorld().getServer().getPacketFilter().reloadIpMutes();
		player.message("IP mutes reloaded!");
	}

	private void countOnlineByIP(Player player, String command, String[] args) {
		Player targetPlayer = args.length > 0 ?
			player.getWorld().getPlayer(DataConversions.usernameToHash(args[0])) :
			player;

		if (targetPlayer == null) {
			player.message(messagePrefix + "Invalid name or player is not online");
			return;
		}

		int count = 0;
		for (Player worldPlayer : player.getWorld().getPlayers()) {
			if (worldPlayer.getCurrentIP().equals(targetPlayer.getCurrentIP()))
				count++;
		}

		player.message(messagePrefix + targetPlayer.getUsername() + " IP address: " + targetPlayer.getCurrentIP() + " has " + count + " connections");
	}

	private void simulateLoginResponse(Player player, String command, String[] args) {
		if (args.length < 1) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [name] [ip]");
			return;
		}

		String playerName = args[0];
		String ip = args.length >= 2 && (StringUtil.isIPv4Address(args[1]) || StringUtil.isIPv6Address(args[1])) ? args[1] : "1.1.1.1";

		final LoginRequest request = new LoginRequest(player.getWorld().getServer(), playerName, ip, 235) {
			@Override
			public void loginValidated(int response) {}

			@Override
			public void loadingComplete(Player loadedPlayer) {}
		};
		ValidatedLogin vl = request.validateLogin();
		int code = vl.responseCode;

		player.message("Simulated login for " + playerName + " (" + ip + ") returned response code: " + code);
	}

	private void simulateRegisterResponse(Player player, String command, String[] args) {
		if (args.length < 1) {
			player.message(badSyntaxPrefix + command.toUpperCase() + " [name] [ip]");
			return;
		}

		String playerName = args[0];
		String ip = args.length >= 2 && (StringUtil.isIPv4Address(args[1]) || StringUtil.isIPv6Address(args[1])) ? args[1] : "1.1.1.1";

		final CharacterCreateRequest request = new CharacterCreateRequest(player.getWorld().getServer(), playerName, ip, 235);
		int code = request.validateRegister();

		player.message("Simulated register for " + playerName + " (" + ip + ") returned response code: " + code);
	}

	private void cleanIdleConnections(Player player, String command, String[] args) {
		//This command causes networking issues like appearance issues after logging in, let's turn this command off for now as of Feb 2024.
		if (true) {
			player.message("This command has been temporarily disabled.");
			return;
		}
		if (args.length < 1 || !(StringUtil.isIPv4Address(args[0]) || StringUtil.isIPv6Address(args[0]))) {
			int numCleared = player.getWorld().getServer().getPacketFilter().cleanIdleConnections();
			player.message(messagePrefix + "Cleaned " + numCleared + " connections not associated to players online");
		} else {
			String ip = args[0];
			int numCleared = player.getWorld().getServer().getPacketFilter().cleanIdleConnections(ip);
			player.message(messagePrefix + "Cleaned " + numCleared + " connections for " + ip + " not associated to players online");
		}
	}
}
