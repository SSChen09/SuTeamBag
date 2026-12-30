package com.suteambag;

import org.bukkit.plugin.java.JavaPlugin;

public class SuTeamBag extends JavaPlugin {

    private TeamManager teamManager;
    private TeamLogger teamLogger;

    @Override
    public void onEnable() {
        teamManager = new TeamManager(this);
        teamManager.load();
        teamLogger = new TeamLogger(this);

        TeamBagCommand executor = new TeamBagCommand(this, teamManager, teamLogger);
        getCommand("stbag").setExecutor(executor);
        getCommand("stbag").setTabCompleter(new TeamBagTabCompleter(this, teamManager));
        getServer().getPluginManager().registerEvents(new TeamBagListener(this, teamManager, teamLogger), this);

        getLogger().info("SuTeamBag 已启用!");
    }

    @Override
    public void onDisable() {
        if (teamManager != null) {
            teamManager.save();
        }
        getLogger().info("SuTeamBag 已禁用!");
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public TeamLogger getTeamLogger() {
        return teamLogger;
    }
}
