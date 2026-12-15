package de.holoboards;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class HoloBoards extends JavaPlugin {
    private StatsService stats;
    private HologramManager holograms;
    private MenuManager menus;
    private LeaderGui leaderGui;
    private BukkitTask statsTask;
    private BukkitTask tickTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        stats = new StatsService(this);
        holograms = new HologramManager(this, stats);
        holograms.load();
        menus = new MenuManager(this);
        menus.load();
        leaderGui = new LeaderGui(this);
        getServer().getPluginManager().registerEvents(holograms, this);
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        GuiCommands guiCommands = new GuiCommands(this);
        for (String name : new String[]{"kills", "deaths", "playtime", "menu"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(guiCommands);
                c.setTabCompleter(guiCommands);
            }
        }

        PluginCommand cmd = getCommand("hologram");
        if (cmd != null) {
            HoloCommand handler = new HoloCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        startTasks();
        // first fill once the worlds are loaded
        Bukkit.getScheduler().runTaskLater(this, () -> {
            holograms.tick();
            stats.refresh(holograms::refreshAll);
        }, 20L);
    }

    @Override
    public void onDisable() {
        if (statsTask != null) statsTask.cancel();
        if (tickTask != null) tickTask.cancel();
        if (holograms != null) holograms.despawnAll();
    }

    void startTasks() {
        if (statsTask != null) statsTask.cancel();
        if (tickTask != null) tickTask.cancel();
        long every = Math.max(5, getConfig().getLong("refresh-seconds", 60)) * 20L;
        statsTask = Bukkit.getScheduler().runTaskTimer(this, () -> stats.refresh(holograms::refreshAll), every, every);
        tickTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            holograms.tick();
            holograms.refreshAll();
        }, 100L, 100L);
    }

    void reloadAll() {
        reloadConfig();
        holograms.despawnAll();
        holograms.load();
        menus.load();
        startTasks();
        holograms.tick();
        stats.refresh(holograms::refreshAll);
    }

    Component prefix() {
        return Texts.parse(getConfig().getString("prefix", "<dark_gray>[<aqua>Holo<dark_gray>] <gray>"));
    }

    StatsService stats() {
        return stats;
    }

    HologramManager holograms() {
        return holograms;
    }

    MenuManager menus() {
        return menus;
    }

    LeaderGui leaderGui() {
        return leaderGui;
    }
}
