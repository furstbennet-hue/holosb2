package de.holoboards;

import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Player commands: /kills, /deaths, /playtime and /menu [id]. */
final class GuiCommands implements CommandExecutor, TabCompleter {
    private final HoloBoards plugin;

    GuiCommands(HoloBoards plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("Only players can open GUIs."));
            return true;
        }
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "kills" -> plugin.leaderGui().open(p, Hologram.Type.KILLS, 0);
            case "deaths" -> plugin.leaderGui().open(p, Hologram.Type.DEATHS, 0);
            case "playtime" -> plugin.leaderGui().open(p, Hologram.Type.PLAYTIME, 0);
            default -> {
                if (args.length == 0) {
                    if (plugin.menus().all().isEmpty()) {
                        p.sendMessage(plugin.prefix().append(Texts.parse("<gray>There are no menus yet.")));
                    } else {
                        List<String> ids = new ArrayList<>();
                        for (MenuManager.Menu m : plugin.menus().all()) ids.add(m.id);
                        p.sendMessage(plugin.prefix().append(Texts.parse("<gray>Menus: <white><list>",
                                net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed("list", String.join(", ", ids)))));
                    }
                    return true;
                }
                MenuManager.Menu m = plugin.menus().get(args[0]);
                if (m == null) {
                    p.sendMessage(plugin.prefix().append(Texts.parse("<red>There is no menu with that name.")));
                    return true;
                }
                plugin.menus().open(p, m);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (cmd.getName().equalsIgnoreCase("menu") && args.length == 1) {
            for (MenuManager.Menu m : plugin.menus().all()) {
                if (m.id.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(m.id);
            }
        }
        return out;
    }
}
