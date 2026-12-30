package com.suteambag;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

public class TeamBagListener implements Listener {

    private final SuTeamBag plugin;
    private final TeamManager teamManager;
    private final TeamLogger teamLogger;

    public TeamBagListener(SuTeamBag plugin, TeamManager teamManager, TeamLogger teamLogger) {
        this.plugin = plugin;
        this.teamManager = teamManager;
        this.teamLogger = teamLogger;
    }

    private String getTeamByInventory(Inventory inv) {
        for (String teamName : teamManager.getAllTeamNames()) {
            if (teamManager.getTeamInventory(teamName).equals(inv)) {
                return teamName;
            }
        }
        return null;
    }

    private void logItem(Player player, String teamName, String action, ItemStack item) {
        if (item == null || item.getType().isAir()) return;
        String name = item.getType().name().toLowerCase().replace("_", " ");
        teamLogger.log(teamName, player.getName(), action, name, item.getAmount());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory topInv = event.getView().getTopInventory();
        String teamName = getTeamByInventory(topInv);
        if (teamName == null) return;

        int rawSlot = event.getRawSlot();
        if (rawSlot >= topInv.getSize()) return;

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        // Shift点击放入团队背包
        if (event.isShiftClick() && event.getClickedInventory() != topInv) {
            if (current != null && !current.getType().isAir()) {
                plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                        logItem(player, teamName, "放入", current), 1L);
            }
            return;
        }

        // 点击团队背包
        if (event.getClickedInventory() == topInv) {
            if (current != null && !current.getType().isAir()) {
                // 手里有物品 → 交换：取出当前格 + 放入手里的
                if (cursor != null && !cursor.getType().isAir()) {
                    logItem(player, teamName, "取出", current);
                    logItem(player, teamName, "放入", cursor);
                } else {
                    // 手里没东西 → 拿起（取出）
                    logItem(player, teamName, "取出", current);
                }
            } else if (cursor != null && !cursor.getType().isAir()) {
                // 空格子放入手里的物品
                logItem(player, teamName, "放入", cursor);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory topInv = event.getView().getTopInventory();
        String teamName = getTeamByInventory(topInv);
        if (teamName == null) return;

        boolean toTeam = false;
        for (int slot : event.getRawSlots()) {
            if (slot < topInv.getSize()) {
                toTeam = true;
                break;
            }
        }

        if (toTeam) {
            ItemStack cursor = event.getOldCursor();
            logItem(player, teamName, "放入", cursor);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        String teamName = teamManager.getPlayerTeam(player.getUniqueId());
        if (teamName == null) return;

        Inventory closedInv = event.getInventory();
        Inventory teamInv = teamManager.getTeamInventory(teamName);

        if (closedInv.equals(teamInv)) {
            teamManager.save();
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // 发送离线通知
        List<String> notifications = teamManager.getAndClearNotifications(player.getUniqueId());
        if (!notifications.isEmpty()) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                player.sendMessage(Component.text("--- 离线期间的团队通知 ---").color(NamedTextColor.GOLD));
                for (String msg : notifications) {
                    player.sendMessage(Component.text(msg));
                }
            }, 20L);
        }

        // 队长上线检查待审批申请
        String teamName = teamManager.getPlayerTeam(player.getUniqueId());
        if (teamName == null) return;
        if (!teamManager.isLeader(player.getUniqueId(), teamName)) return;

        List<UUID> requests = teamManager.getPendingRequests(teamName);
        if (requests.isEmpty()) return;

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;

            int count = requests.size();
            player.sendMessage(Component.text("你有 " + count + " 个待审批的加入申请!").color(NamedTextColor.GOLD));

            for (UUID uuid : requests) {
                Player applicant = plugin.getServer().getPlayer(uuid);
                String name = applicant != null ? applicant.getName() : uuid.toString();

                var acceptBtn = Component.text("[接受] ")
                        .color(NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/stbag accept " + name))
                        .hoverEvent(HoverEvent.showText(
                                Component.text("点击批准 " + name + " 加入团队", NamedTextColor.GREEN)));

                var denyBtn = Component.text("[拒绝]")
                        .color(NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/stbag deny " + name))
                        .hoverEvent(HoverEvent.showText(
                                Component.text("点击拒绝 " + name + " 的申请", NamedTextColor.RED)));

                var line = Component.text("")
                        .append(Component.text(name + " ", NamedTextColor.YELLOW))
                        .append(Component.text("- ", NamedTextColor.GRAY))
                        .append(acceptBtn)
                        .append(denyBtn);

                player.sendMessage(line);
            }
        }, 25L); // 稍微延迟，确保离线通知先显示
    }
}
