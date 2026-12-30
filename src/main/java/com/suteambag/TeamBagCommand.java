package com.suteambag;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class TeamBagCommand implements CommandExecutor {

    private final SuTeamBag plugin;
    private final TeamManager teamManager;
    private final TeamLogger teamLogger;

    public TeamBagCommand(SuTeamBag plugin, TeamManager teamManager, TeamLogger teamLogger) {
        this.plugin = plugin;
        this.teamManager = teamManager;
        this.teamLogger = teamLogger;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c此命令只能由玩家执行!");
            return true;
        }

        if (args.length == 0) {
            String teamName = teamManager.getPlayerTeam(player.getUniqueId());
            if (teamName == null) {
                sendHelp(player);
                return true;
            }

            Inventory inv = teamManager.getTeamInventory(teamName);
            if (inv != null) {
                player.openInventory(inv);
            }
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "create" -> {
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag create <团队名称>");
                    return true;
                }
                if (teamManager.getPlayerTeam(player.getUniqueId()) != null) {
                    player.sendMessage("§c你已经在一个团队中了! 请先 /stbag leave 退出当前团队");
                    return true;
                }
                String teamName = args[1];
                String code = teamManager.createTeam(teamName, player);
                if (code != null) {
                    player.sendMessage("§a团队 §e" + teamName + " §a已创建! 你已成为队长!");
                    player.sendMessage("§6团队编号: §e" + code + " §7(分享此编号给队友加入)");
                } else {
                    player.sendMessage("§c团队 §e" + teamName + " §c已存在!");
                }
            }
            case "open" -> {
                if (!player.hasPermission("suteambag.admin")) {
                    player.sendMessage("§c只有管理员才能使用此命令!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag open <团队编号>");
                    return true;
                }
                String code = args[1].toLowerCase();
                String targetTeam = teamManager.getTeamByCode(code);
                if (targetTeam == null) {
                    player.sendMessage("§c编号 §e" + code + " §c无效!");
                    return true;
                }
                Inventory inv = teamManager.getTeamInventory(targetTeam);
                if (inv != null) {
                    player.openInventory(inv);
                }
                return true;
            }
            case "join" -> {
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag join <5位编号>");
                    return true;
                }
                if (teamManager.getPlayerTeam(player.getUniqueId()) != null) {
                    player.sendMessage("§c你已经在一个团队中了! 请先 /stbag leave 退出当前团队");
                    return true;
                }
                String code = args[1].toLowerCase();
                if (code.length() != 5 || !code.matches("[a-z0-9]+")) {
                    player.sendMessage("§c编号必须为5位，仅包含 a-z 和 0-9!");
                    return true;
                }
                String result = teamManager.requestJoin(code, player);
                if (result == null) {
                    player.sendMessage("§c编号 §e" + code + " §c无效!");
                } else if (result.equals("ALREADY_IN_TEAM")) {
                    player.sendMessage("§c你已经在一个团队中了!");
                } else if (result.equals("ALREADY_PENDING")) {
                    player.sendMessage("§c你已经有一个待审批的申请了，请等待队长处理!");
                } else {
                    // 通知队长
                    UUID leaderUUID = teamManager.getTeamLeader(result);
                    if (leaderUUID != null) {
                        Player leader = plugin.getServer().getPlayer(leaderUUID);
                        if (leader != null && leader.isOnline()) {
                            leader.sendMessage("§e" + player.getName() + " §6申请加入团队 §e" + result + "§6!");
                            // 发送可点击的接受/拒绝按钮
                            sendClickableApproval(leader, player.getName());
                        }
                    }
                    player.sendMessage("§a申请已发送给队长，请等待审批...");
                }
            }
            case "accept" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (!teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c只有队长才能审批申请!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag accept <玩家名>");
                    return true;
                }
                Player target = plugin.getServer().getPlayer(args[1]);
                if (target == null) {
                    player.sendMessage("§c玩家 §e" + args[1] + " §c不在线!");
                    return true;
                }
                String result = teamManager.approveRequest(teamName, target.getUniqueId());
                if (result == null) {
                    player.sendMessage("§c没有来自 §e" + target.getName() + " §c的申请!");
                } else if (result.equals("ALREADY_IN_TEAM")) {
                    player.sendMessage("§c" + target.getName() + " §c已经加入了其他团队!");
                } else {
                    player.sendMessage("§a已批准 §e" + target.getName() + " §a加入团队!");
                    target.sendMessage("§a你已被批准加入团队 §e" + teamName + "§a!");
                    teamManager.notifyTeamExcept(teamName, "§e" + target.getName() + " §a加入了团队!", target.getUniqueId());
                }
            }
            case "deny" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (!teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c只有队长才能审批申请!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag deny <玩家名>");
                    return true;
                }
                Player target = plugin.getServer().getPlayer(args[1]);
                if (target == null) {
                    player.sendMessage("§c玩家 §e" + args[1] + " §c不在线!");
                    return true;
                }
                if (teamManager.denyRequest(teamName, target.getUniqueId())) {
                    player.sendMessage("§c已拒绝 §e" + target.getName() + " §c的申请!");
                    target.sendMessage("§c你加入团队 §e" + teamName + " §c的申请被拒绝了!");
                } else {
                    player.sendMessage("§c没有来自 §e" + target.getName() + " §c的申请!");
                }
            }
            case "requests" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (!teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c只有队长才能查看申请!");
                    return true;
                }
                List<UUID> requests = teamManager.getPendingRequests(teamName);
                if (requests.isEmpty()) {
                    player.sendMessage("§e目前没有待审批的申请");
                    return true;
                }
                player.sendMessage("§6===== 待审批申请 =====");
                for (UUID uuid : requests) {
                    Player req = plugin.getServer().getPlayer(uuid);
                    String name = req != null ? req.getName() : uuid.toString();
                    player.sendMessage("§e" + name + (req != null && req.isOnline() ? " §a(在线)" : " §7(离线)"));
                }
            }
            case "kick" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (!teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c只有队长才能踢人!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag kick <玩家名>");
                    return true;
                }
                Player target = plugin.getServer().getPlayer(args[1]);
                if (target == null) {
                    player.sendMessage("§c玩家 §e" + args[1] + " §c不在线!");
                    return true;
                }
                if (target.getUniqueId().equals(player.getUniqueId())) {
                    player.sendMessage("§c不能踢自己! 请使用 §e/stbag delete §c解散团队");
                    return true;
                }
                if (teamManager.kickMember(teamName, target.getUniqueId())) {
                    target.sendMessage("§c你已被踢出团队 §e" + teamName + "§c!");
                    teamManager.notifyTeamExcept(teamName, "§e" + target.getName() + " §c被队长踢出了团队!", target.getUniqueId());
                } else {
                    player.sendMessage("§c无法踢出该玩家!");
                }
            }
            case "leave" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c你是队长，无法直接退队! 请使用 §e/stbag delete §c解散团队");
                    return true;
                }
                if (teamManager.leaveTeam(player)) {
                    player.sendMessage("§a你已离开团队 §e" + teamName + "§a!");
                    teamManager.notifyTeam(teamName, "§e" + player.getName() + " §c离开了团队!");
                }
            }
            case "delete" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (!teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c只有队长才能解散团队!");
                    return true;
                }
                if (args.length >= 2 && args[1].equalsIgnoreCase("confirm")) {
                    // 先通知所有成员（包括离线的）
                    teamManager.notifyTeamExcept(teamName, "§c团队 §e" + teamName + " §c已被队长解散!", player.getUniqueId());
                    if (teamManager.deleteTeam(teamName)) {
                        player.sendMessage("§c团队 §e" + teamName + " §c已被解散!");
                    }
                    return true;
                }
                teamManager.markPendingDelete(player.getUniqueId());
                player.sendMessage("§c确定要解散团队 §e" + teamName + " §c吗? 此操作不可撤销!");
                player.sendMessage("§7确定请输入 §e/stbag delete confirm");
            }
            case "list" -> {
                if (!player.hasPermission("suteambag.admin")) {
                    player.sendMessage("§c只有管理员才能查看全部团队!");
                    return true;
                }
                Set<String> allTeams = teamManager.getAllTeamNames();
                if (allTeams.isEmpty()) {
                    player.sendMessage("§e目前没有任何团队");
                    return true;
                }
                player.sendMessage("§6===== 团队列表 (" + allTeams.size() + ") =====");
                for (String teamName : allTeams) {
                    String code = teamManager.getTeamCode(teamName);
                    UUID leaderUUID = teamManager.getTeamLeader(teamName);
                    Player leader = leaderUUID != null ? plugin.getServer().getPlayer(leaderUUID) : null;
                    String leaderName;
                    if (leader != null && leader.isOnline()) {
                        leaderName = leader.getName();
                    } else if (leaderUUID != null) {
                        leaderName = plugin.getServer().getOfflinePlayer(leaderUUID).getName();
                        if (leaderName == null) leaderName = "未知";
                        leaderName += " §7(离线)";
                    } else {
                        leaderName = "未知";
                    }
                    Set<UUID> members = teamManager.getTeamMembers(teamName);
                    String createTime = teamManager.getTeamCreationTime(teamName);
                    Inventory teamInv = teamManager.getTeamInventory(teamName);
                    int used = 0;
                    if (teamInv != null) {
                        for (var item : teamInv.getContents()) {
                            if (item != null && !item.getType().isAir()) used++;
                        }
                    }
                    int remaining = 54 - used;
                    player.sendMessage("§e" + teamName + " §7[§b" + code + "§7]");
                    player.sendMessage("  §7队长: §f" + leaderName + " §7| 成员: §f" + members.size() + " §7| 剩余格: §f" + remaining + "/54");
                    if (createTime != null) {
                        player.sendMessage("  §7创建时间: §f" + createTime);
                    }
                }
            }
            case "code" -> {
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                String code = teamManager.getTeamCode(teamName);
                player.sendMessage("§6你的团队: §e" + teamName);
                player.sendMessage("§6团队编号: §e" + code + " §7(分享此编号给队友加入)");
            }
            case "rename" -> {
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag rename <新名称>");
                    return true;
                }
                String teamName = teamManager.getPlayerTeam(player.getUniqueId());
                if (teamName == null) {
                    player.sendMessage("§c你还没有加入任何团队!");
                    return true;
                }
                if (!teamManager.isLeader(player.getUniqueId(), teamName)) {
                    player.sendMessage("§c只有队长才能重命名团队!");
                    return true;
                }
                String newName = args[1];
                if (teamManager.renameTeam(teamName, newName)) {
                    teamManager.notifyTeam(newName, "§6团队已重命名为 §e" + newName);
                } else {
                    player.sendMessage("§c重命名失败! 名称 §e" + newName + " §c已被占用");
                }
            }
            case "forcedelete" -> {
                if (!player.hasPermission("suteambag.admin")) {
                    player.sendMessage("§c只有管理员才能使用此命令!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag forcedelete <团队编号>");
                    return true;
                }
                String code = args[1].toLowerCase();
                String targetTeam = teamManager.getTeamByCode(code);
                if (targetTeam == null) {
                    player.sendMessage("§c编号 §e" + code + " §c无效!");
                    return true;
                }
                if (args.length >= 3 && args[2].equalsIgnoreCase("confirm")) {
                    teamManager.notifyTeam(targetTeam, "§c团队 §e" + targetTeam + " §c已被管理员强制解散!");
                    teamManager.deleteTeam(targetTeam);
                    player.sendMessage("§a已强制删除团队 §e" + targetTeam + "§a!");
                    return true;
                }
                player.sendMessage("§c确定要强制删除团队 §e" + targetTeam + " §c吗? 此操作不可撤销!");
                player.sendMessage("§7确定请输入 §e/stbag forcedelete " + code + " confirm");
            }
            case "backup" -> {
                if (!player.hasPermission("suteambag.admin")) {
                    player.sendMessage("§c只有管理员才能使用此命令!");
                    return true;
                }
                File teamsDir = new File(plugin.getDataFolder(), "teams");
                String[] teamFileNames = teamsDir.list();
                if (!teamsDir.exists() || teamFileNames == null || teamFileNames.length == 0) {
                    player.sendMessage("§c没有团队数据可以备份!");
                    return true;
                }
                File backupsDir = new File(plugin.getDataFolder(), "backups");
                backupsDir.mkdirs();
                String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
                File backupFile = new File(backupsDir, "backup_" + timestamp + ".zip");
                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(backupFile))) {
                    File[] files = teamsDir.listFiles((dir, name) -> name.endsWith(".yml"));
                    if (files != null) {
                        for (File file : files) {
                            ZipEntry entry = new ZipEntry(file.getName());
                            zos.putNextEntry(entry);
                            Files.copy(file.toPath(), zos);
                            zos.closeEntry();
                        }
                    }
                    player.sendMessage("§a备份完成! §e" + backupFile.getName() + " §7(" + (files != null ? files.length : 0) + " 个团队)");
                } catch (IOException e) {
                    player.sendMessage("§c备份失败: " + e.getMessage());
                }
            }
            case "backups" -> {
                if (!player.hasPermission("suteambag.admin")) {
                    player.sendMessage("§c只有管理员才能使用此命令!");
                    return true;
                }
                File backupsDir = new File(plugin.getDataFolder(), "backups");
                File[] files = backupsDir.listFiles((dir, name) -> name.endsWith(".zip"));
                if (files == null || files.length == 0) {
                    player.sendMessage("§e目前没有备份");
                    return true;
                }
                Arrays.sort(files, Comparator.comparing(File::getName).reversed());
                player.sendMessage("§6===== 备份列表 =====");
                for (File file : files) {
                    long sizeKb = file.length() / 1024;
                    player.sendMessage("§e" + file.getName() + " §7(" + sizeKb + " KB)");
                }
            }
            case "restore" -> {
                if (!player.hasPermission("suteambag.admin")) {
                    player.sendMessage("§c只有管理员才能使用此命令!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法: /stbag restore <备份文件名>");
                    player.sendMessage("§7使用 §e/stbag backups §7查看可用备份");
                    return true;
                }
                File backupsDir = new File(plugin.getDataFolder(), "backups");
                File backupFile = new File(backupsDir, args[1]);
                if (!backupFile.exists()) {
                    player.sendMessage("§c备份文件 §e" + args[1] + " §c不存在!");
                    return true;
                }
                // 先保存当前数据
                teamManager.save();
                File teamsDir = new File(plugin.getDataFolder(), "teams");
                // 清空当前团队数据
                File[] oldFiles = teamsDir.listFiles((dir, name) -> name.endsWith(".yml"));
                if (oldFiles != null) {
                    for (File f : oldFiles) {
                        f.delete();
                    }
                }
                // 解压备份
                try (ZipInputStream zis = new ZipInputStream(new FileInputStream(backupFile))) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        File outFile = new File(teamsDir, entry.getName());
                        Files.copy(zis, outFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        zis.closeEntry();
                    }
                    // 重新加载数据
                    teamManager.load();
                    player.sendMessage("§a恢复完成! 已从 §e" + args[1] + " §a恢复数据");
                } catch (IOException e) {
                    player.sendMessage("§c恢复失败: " + e.getMessage());
                    // 尝试重新加载
                    teamManager.load();
                }
            }
            default -> {
                sendHelp(player);
            }
        }

        return true;
    }

    private void sendHelp(Player player) {
        player.sendMessage("§6===== SuTeamBag 帮助 =====");
        player.sendMessage("§e/stbag §7- 打开组队背包");
        player.sendMessage("§e/stbag create <名称> §7- 创建团队(自动生成编号)");
        player.sendMessage("§e/stbag join <编号> §7- 申请加入团队(需队长批准)");
        player.sendMessage("§e/stbag accept <玩家> §7- 批准申请(队长)");
        player.sendMessage("§e/stbag deny <玩家> §7- 拒绝申请(队长)");
        player.sendMessage("§e/stbag requests §7- 查看待审批申请(队长)");
        player.sendMessage("§e/stbag code §7- 查看你的团队编号");
        player.sendMessage("§e/stbag rename <名称> §7- 重命名团队(队长)");
        player.sendMessage("§e/stbag kick <玩家> §7- 踢出成员(队长)");
        player.sendMessage("§e/stbag delete §7- 解散团队(队长)");
        player.sendMessage("§e/stbag leave §7- 离开团队");
        if (player.hasPermission("suteambag.admin")) {
            player.sendMessage("§6--- 管理员 ---");
            player.sendMessage("§e/stbag list §7- 查看所有团队");
            player.sendMessage("§e/stbag open <编号> §7- 查看指定团队背包");
            player.sendMessage("§e/stbag forcedelete <编号> §7- 强制删除团队");
            player.sendMessage("§e/stbag backup §7- 备份所有团队数据");
            player.sendMessage("§e/stbag backups §7- 查看备份列表");
            player.sendMessage("§e/stbag restore <文件名> §7- 从备份恢复数据");
        }
    }

    private void sendClickableApproval(Player leader, String applicantName) {
        // 使用 Adventure API 发送可点击的文本
        var acceptComponent = net.kyori.adventure.text.Component.text()
                .content("[接受] ")
                .color(net.kyori.adventure.text.format.NamedTextColor.GREEN)
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/stbag accept " + applicantName))
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                        net.kyori.adventure.text.Component.text("点击批准 " + applicantName + " 加入团队", net.kyori.adventure.text.format.NamedTextColor.GREEN)))
                .build();

        var denyComponent = net.kyori.adventure.text.Component.text()
                .content("[拒绝]")
                .color(net.kyori.adventure.text.format.NamedTextColor.RED)
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/stbag deny " + applicantName))
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                        net.kyori.adventure.text.Component.text("点击拒绝 " + applicantName + " 的申请", net.kyori.adventure.text.format.NamedTextColor.RED)))
                .build();

        var prefix = net.kyori.adventure.text.Component.text("§7操作: ".replace("§7", "")).color(net.kyori.adventure.text.format.NamedTextColor.GRAY);
        leader.sendMessage(prefix.append(acceptComponent).append(denyComponent));
    }
}
