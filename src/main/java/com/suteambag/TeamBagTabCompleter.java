package com.suteambag;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class TeamBagTabCompleter implements TabCompleter {

    private final SuTeamBag plugin;
    private final TeamManager teamManager;

    private static final List<String> SUB_COMMANDS = List.of(
            "create", "join", "accept", "deny", "requests", "code", "rename", "kick", "delete", "leave", "list",
            "open", "forcedelete", "backup", "backups", "restore"
    );

    public TeamBagTabCompleter(SuTeamBag plugin, TeamManager teamManager) {
        this.plugin = plugin;
        this.teamManager = teamManager;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) {
            return List.of();
        }

        if (args.length == 1) {
            return filterStartsWith(SUB_COMMANDS, args[0]);
        }

        String sub = args[0].toLowerCase();
        return switch (sub) {
            case "join" -> List.of();
            case "accept", "deny" -> {
                if (args.length == 2) {
                    String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                    if (teamName != null && teamManager.isLeader(player.getUniqueId(), teamName)) {
                        List<String> names = new ArrayList<>();
                        for (UUID uuid : teamManager.getPendingRequests(teamName)) {
                            Player p = plugin.getServer().getPlayer(uuid);
                            if (p != null) {
                                names.add(p.getName());
                            }
                        }
                        yield names;
                    }
                }
                yield List.of();
            }
            case "kick" -> {
                if (args.length == 2 && teamManager.isLeader(player.getUniqueId(), teamManager.getPlayerTeam(player.getUniqueId()))) {
                    String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                    if (teamName != null) {
                        List<String> names = new ArrayList<>();
                        for (UUID uuid : teamManager.getTeamMembers(teamName)) {
                            if (uuid.equals(player.getUniqueId())) continue;
                            Player p = plugin.getServer().getPlayer(uuid);
                            if (p != null) {
                                names.add(p.getName());
                            }
                        }
                        yield names;
                    }
                }
                yield List.of();
            }
            case "forcedelete" -> List.of();
            case "restore" -> {
                if (args.length == 2 && player.hasPermission("suteambag.admin")) {
                    File backupsDir = new File(plugin.getDataFolder(), "backups");
                    File[] files = backupsDir.listFiles((dir, name) -> name.endsWith(".zip"));
                    if (files != null) {
                        List<String> names = new ArrayList<>();
                        for (File f : files) {
                            names.add(f.getName());
                        }
                        yield names;
                    }
                }
                yield List.of();
            }
            default -> List.of();
        };
    }

    private List<String> filterStartsWith(List<String> options, String input) {
        String lower = input.toLowerCase();
        List<String> result = new ArrayList<>();
        for (String s : options) {
            if (s.startsWith(lower)) {
                result.add(s);
            }
        }
        return result;
    }
}
