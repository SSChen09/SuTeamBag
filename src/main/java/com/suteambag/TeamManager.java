package com.suteambag;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class TeamManager {

    private final SuTeamBag plugin;
    private final File teamsDir;

    // teamName -> set of player UUIDs
    private final Map<String, Set<UUID>> teams = new HashMap<>();
    // playerUUID -> teamName
    private final Map<UUID, String> playerTeam = new HashMap<>();
    // teamName -> shared inventory
    private final Map<String, Inventory> inventories = new HashMap<>();
    // teamName -> 5位编号 (a-z0-9)
    private final Map<String, String> teamCodes = new HashMap<>();
    // 编号 -> teamName (反向查找)
    private final Map<String, String> codeToTeam = new HashMap<>();
    // teamName -> 队长UUID
    private final Map<String, UUID> teamLeaders = new HashMap<>();
    // teamName -> 待审批的玩家UUID列表
    private final Map<String, List<UUID>> pendingRequests = new HashMap<>();
    // playerUUID -> 申请的团队名称 (防止重复申请)
    private final Map<UUID, String> playerPendingRequest = new HashMap<>();
    // playerUUID -> 待确认删除的团队名称
    private final Set<UUID> pendingDelete = new HashSet<>();
    // teamName -> 创建时间 (yyyy-MM-dd HH:mm:ss)
    private final Map<String, String> teamCreationTime = new HashMap<>();
    // playerUUID -> 离线通知消息队列
    private final Map<UUID, List<String>> pendingNotifications = new HashMap<>();

    private static final int BAG_SIZE = 54;
    private static final String CODE_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int CODE_LENGTH = 5;

    public TeamManager(SuTeamBag plugin) {
        this.plugin = plugin;
        this.teamsDir = new File(plugin.getDataFolder(), "teams");
    }

    private File getTeamFile(String teamName) {
        return new File(teamsDir, teamName + ".yml");
    }

    private Inventory createTeamInventory(String teamName) {
        return Bukkit.createInventory(null, BAG_SIZE,
                Component.text("组队背包 - " + teamName, NamedTextColor.GOLD));
    }

    public void load() {
        teamsDir.mkdirs();

        File[] teamFiles = teamsDir.listFiles((dir, name) -> name.endsWith(".yml"));
        if (teamFiles == null) return;

        for (File file : teamFiles) {
            String teamName = file.getName().replace(".yml", "");
            FileConfiguration config = YamlConfiguration.loadConfiguration(file);

            // 加载成员
            List<String> memberStrings = config.getStringList("members");
            Set<UUID> members = new HashSet<>();
            for (String s : memberStrings) {
                members.add(UUID.fromString(s));
            }
            teams.put(teamName, members);
            for (UUID uuid : members) {
                playerTeam.put(uuid, teamName);
            }

            // 加载队长
            String leaderStr = config.getString("leader", null);
            if (leaderStr != null) {
                teamLeaders.put(teamName, UUID.fromString(leaderStr));
            } else if (!members.isEmpty()) {
                teamLeaders.put(teamName, members.iterator().next());
            }

            // 加载编号
            String code = config.getString("code", null);
            if (code != null) {
                teamCodes.put(teamName, code);
                codeToTeam.put(code, teamName);
            }

            // 加载创建时间
            String createTime = config.getString("created", null);
            if (createTime != null) {
                teamCreationTime.put(teamName, createTime);
            }

            // 加载背包内容
            Inventory inv = createTeamInventory(teamName);
            if (config.contains("contents")) {
                List<?> contents = config.getList("contents");
                if (contents != null) {
                    inv.setContents(contents.toArray(new org.bukkit.inventory.ItemStack[0]));
                }
            }
            inventories.put(teamName, inv);
        }
    }

    public void save() {
        for (Map.Entry<String, Set<UUID>> entry : teams.entrySet()) {
            saveTeam(entry.getKey());
        }
    }

    private void saveTeam(String teamName) {
        FileConfiguration config = new YamlConfiguration();

        // 保存成员
        List<String> memberStrings = new ArrayList<>();
        for (UUID uuid : teams.get(teamName)) {
            memberStrings.add(uuid.toString());
        }
        config.set("members", memberStrings);

        // 保存队长
        UUID leader = teamLeaders.get(teamName);
        if (leader != null) {
            config.set("leader", leader.toString());
        }

        // 保存编号
        String code = teamCodes.get(teamName);
        if (code != null) {
            config.set("code", code);
        }

        // 保存创建时间
        String createTime = teamCreationTime.get(teamName);
        if (createTime != null) {
            config.set("created", createTime);
        }

        // 保存背包内容
        Inventory inv = inventories.get(teamName);
        if (inv != null) {
            config.set("contents", inv.getContents());
        }

        try {
            config.save(getTeamFile(teamName));
        } catch (IOException e) {
            plugin.getLogger().severe("无法保存团队 §e" + teamName + " §c的数据: " + e.getMessage());
        }
    }

    private void deleteTeamFile(String teamName) {
        File file = getTeamFile(teamName);
        if (file.exists()) {
            file.delete();
        }
    }

    private String generateCode() {
        Random random = new Random();
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    public String createTeam(String teamName, Player creator) {
        if (teams.containsKey(teamName)) {
            return null;
        }

        String code;
        do {
            code = generateCode();
        } while (codeToTeam.containsKey(code));

        Set<UUID> members = new HashSet<>();
        members.add(creator.getUniqueId());
        teams.put(teamName, members);
        playerTeam.put(creator.getUniqueId(), teamName);
        teamCodes.put(teamName, code);
        codeToTeam.put(code, teamName);
        teamLeaders.put(teamName, creator.getUniqueId());

        Inventory inv = createTeamInventory(teamName);
        inventories.put(teamName, inv);
        teamCreationTime.put(teamName, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));

        saveTeam(teamName);
        return code;
    }

    public String requestJoin(String code, Player player) {
        String teamName = codeToTeam.get(code);
        if (teamName == null) {
            return null;
        }
        if (playerTeam.containsKey(player.getUniqueId())) {
            return "ALREADY_IN_TEAM";
        }
        if (playerPendingRequest.containsKey(player.getUniqueId())) {
            return "ALREADY_PENDING";
        }

        List<UUID> requests = pendingRequests.computeIfAbsent(teamName, k -> new ArrayList<>());
        if (requests.contains(player.getUniqueId())) {
            return "ALREADY_PENDING";
        }
        requests.add(player.getUniqueId());
        playerPendingRequest.put(player.getUniqueId(), teamName);
        return teamName;
    }

    public String approveRequest(String teamName, UUID playerUUID) {
        List<UUID> requests = pendingRequests.get(teamName);
        if (requests == null || !requests.contains(playerUUID)) {
            return null;
        }

        if (playerTeam.containsKey(playerUUID)) {
            requests.remove(playerUUID);
            playerPendingRequest.remove(playerUUID);
            return "ALREADY_IN_TEAM";
        }

        requests.remove(playerUUID);
        playerPendingRequest.remove(playerUUID);

        teams.get(teamName).add(playerUUID);
        playerTeam.put(playerUUID, teamName);

        if (requests.isEmpty()) {
            pendingRequests.remove(teamName);
        }

        saveTeam(teamName);
        return teamName;
    }

    public boolean denyRequest(String teamName, UUID playerUUID) {
        List<UUID> requests = pendingRequests.get(teamName);
        if (requests == null || !requests.contains(playerUUID)) {
            return false;
        }

        requests.remove(playerUUID);
        playerPendingRequest.remove(playerUUID);

        if (requests.isEmpty()) {
            pendingRequests.remove(teamName);
        }
        return true;
    }

    public boolean leaveTeam(Player player) {
        String teamName = playerTeam.remove(player.getUniqueId());
        if (teamName == null) {
            return false;
        }

        Set<UUID> members = teams.get(teamName);
        if (members != null) {
            members.remove(player.getUniqueId());
            if (members.isEmpty()) {
                String code = teamCodes.remove(teamName);
                if (code != null) {
                    codeToTeam.remove(code);
                }
                teamLeaders.remove(teamName);
                pendingRequests.remove(teamName);
                pendingDelete.remove(player.getUniqueId());
                teams.remove(teamName);
                inventories.remove(teamName);
                teamCreationTime.remove(teamName);
                deleteTeamFile(teamName);
            } else {
                UUID leader = teamLeaders.get(teamName);
                if (leader != null && leader.equals(player.getUniqueId())) {
                    teamLeaders.put(teamName, members.iterator().next());
                }
                saveTeam(teamName);
            }
        }

        return true;
    }

    public boolean renameTeam(String teamName, String newName) {
        if (teams.containsKey(newName) || teamCodes.containsKey(newName)) {
            return false;
        }
        if (!teams.containsKey(teamName)) {
            return false;
        }

        // 迁移数据
        Set<UUID> members = teams.remove(teamName);
        teams.put(newName, members);
        for (UUID uuid : members) {
            playerTeam.put(uuid, newName);
        }

        UUID leader = teamLeaders.remove(teamName);
        if (leader != null) {
            teamLeaders.put(newName, leader);
        }

        String code = teamCodes.remove(teamName);
        if (code != null) {
            teamCodes.put(newName, code);
            codeToTeam.put(code, newName);
        }

        List<UUID> requests = pendingRequests.remove(teamName);
        if (requests != null) {
            pendingRequests.put(newName, requests);
            for (UUID uuid : requests) {
                playerPendingRequest.put(uuid, newName);
            }
        }

        Inventory oldInv = inventories.remove(teamName);
        Inventory newInv = createTeamInventory(newName);
        if (oldInv != null) {
            newInv.setContents(oldInv.getContents());
        }
        inventories.put(newName, newInv);

        // 删除旧文件，保存新文件
        deleteTeamFile(teamName);
        saveTeam(newName);
        return true;
    }

    public String getPlayerTeam(UUID playerUUID) {
        return playerTeam.get(playerUUID);
    }

    public String getTeamCode(String teamName) {
        return teamCodes.get(teamName);
    }

    public String getTeamByCode(String code) {
        return codeToTeam.get(code);
    }

    public UUID getTeamLeader(String teamName) {
        return teamLeaders.get(teamName);
    }

    public boolean isLeader(UUID playerUUID, String teamName) {
        UUID leader = teamLeaders.get(teamName);
        return leader != null && leader.equals(playerUUID);
    }

    public List<UUID> getPendingRequests(String teamName) {
        return pendingRequests.getOrDefault(teamName, Collections.emptyList());
    }

    public Set<UUID> getTeamMembers(String teamName) {
        return teams.getOrDefault(teamName, Collections.emptySet());
    }

    public Set<String> getAllTeamNames() {
        return teams.keySet();
    }

    public Inventory getTeamInventory(String teamName) {
        return inventories.get(teamName);
    }

    public String getTeamCreationTime(String teamName) {
        return teamCreationTime.get(teamName);
    }

    public void markPendingDelete(UUID playerUUID) {
        pendingDelete.add(playerUUID);
    }

    public boolean isPendingDelete(UUID playerUUID) {
        return pendingDelete.remove(playerUUID);
    }

    public void cancelPendingDelete(UUID playerUUID) {
        pendingDelete.remove(playerUUID);
    }

    public boolean deleteTeam(String teamName) {
        if (!teams.containsKey(teamName)) return false;

        Set<UUID> members = teams.remove(teamName);
        if (members != null) {
            for (UUID uuid : members) {
                playerTeam.remove(uuid);
            }
        }

        String code = teamCodes.remove(teamName);
        if (code != null) {
            codeToTeam.remove(code);
        }
        teamLeaders.remove(teamName);
        pendingRequests.remove(teamName);
        inventories.remove(teamName);
        teamCreationTime.remove(teamName);
        deleteTeamFile(teamName);
        return true;
    }

    public boolean kickMember(String teamName, UUID playerUUID) {
        Set<UUID> members = teams.get(teamName);
        if (members == null || !members.contains(playerUUID)) return false;
        if (teamLeaders.get(teamName).equals(playerUUID)) return false;

        members.remove(playerUUID);
        playerTeam.remove(playerUUID);
        pendingRequests.remove(teamName);
        saveTeam(teamName);
        return true;
    }

    public void addNotification(UUID playerUUID, String message) {
        pendingNotifications.computeIfAbsent(playerUUID, k -> new ArrayList<>()).add(message);
    }

    public List<String> getAndClearNotifications(UUID playerUUID) {
        List<String> msgs = pendingNotifications.remove(playerUUID);
        return msgs != null ? msgs : Collections.emptyList();
    }

    public void notifyTeamExcept(String teamName, String message, UUID except) {
        for (UUID memberId : teams.getOrDefault(teamName, Collections.emptySet())) {
            if (memberId.equals(except)) continue;
            Player member = plugin.getServer().getPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(message);
            } else {
                addNotification(memberId, message);
            }
        }
    }

    public void notifyTeam(String teamName, String message) {
        for (UUID memberId : teams.getOrDefault(teamName, Collections.emptySet())) {
            Player member = plugin.getServer().getPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(message);
            } else {
                addNotification(memberId, message);
            }
        }
    }
}
