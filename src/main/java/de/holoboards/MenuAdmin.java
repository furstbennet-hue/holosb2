package de.holoboards;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;

/** /holo menu ... : create and edit custom GUIs. Slots are 1-based (1 = top-left). */
final class MenuAdmin {
    static final List<String> SUBS = List.of("create", "delete", "list", "info", "open", "title", "rows", "filler",
            "mirror", "setitem", "name", "addlore", "setlore", "removelore", "clearlore", "glow", "amount", "removeitem");

    private final HoloBoards plugin;

    MenuAdmin(HoloBoards plugin) {
        this.plugin = plugin;
    }

    private void say(CommandSender s, String template, String... kv) {
        TagResolver[] r = new TagResolver[kv.length / 2];
        for (int i = 0; i + 1 < kv.length; i += 2) r[i / 2] = Placeholder.unparsed(kv[i], kv[i + 1]);
        s.sendMessage(plugin.prefix().append(Texts.parse(template, r)));
    }

    private void usage(CommandSender s, String u) {
        say(s, "<red>Usage: <white><u>", "u", u);
    }

    private static String rest(String[] a, int from) {
        return from >= a.length ? "" : String.join(" ", Arrays.copyOfRange(a, from, a.length));
    }

    private static Integer integer(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private MenuManager.Item item(CommandSender s, MenuManager.Menu m, String slotArg, boolean create) {
        Integer slot = integer(slotArg);
        if (slot == null || slot < 1 || slot > m.rows * 9) {
            say(s, "<red>Slot must be between 1 and <max> (1 = top-left).", "max", String.valueOf(m.rows * 9));
            return null;
        }
        MenuManager.Item it = m.items.get(slot);
        if (it == null) {
            if (!create) {
                say(s, "<red>There is no item in slot <slot>. Use <white>/holo menu setitem<red> first.", "slot", String.valueOf(slot));
                return null;
            }
            it = new MenuManager.Item();
            m.items.put(slot, it);
        }
        return it;
    }

    // a = ["menu", sub, id, ...]
    void handle(CommandSender s, String[] a) {
        if (a.length < 2 || !SUBS.contains(a[1].toLowerCase(Locale.ROOT))) {
            say(s, "<gold>Menu commands: <white>/holo menu <subs>", "subs", String.join("|", SUBS));
            say(s, "<gray>Players open menus with <white>/menu <id><gray>. Every custom hologram gets one automatically.");
            say(s, "<gray>Placeholders in names/lore: <white><list>", "list",
                    "<player> <kills> <deaths> <playtime> <rank-kills> <rank-deaths> <rank-playtime> <online> <max>");
            return;
        }
        String sub = a[1].toLowerCase(Locale.ROOT);
        MenuManager menus = plugin.menus();

        if (sub.equals("list")) {
            if (menus.all().isEmpty()) {
                say(s, "<gray>No menus yet. Try <white>/holo menu create <id>");
                return;
            }
            for (MenuManager.Menu m : menus.all()) {
                say(s, "<gray> - <white><id> <dark_gray>(<rows> rows, <items> items<mirror>)", "id", m.id,
                        "rows", String.valueOf(m.rows), "items", String.valueOf(m.items.size()),
                        "mirror", m.mirror.isEmpty() ? "" : ", shows hologram " + m.mirror);
            }
            return;
        }
        if (a.length < 3) {
            usage(s, "/holo menu " + sub + " <id> ...");
            return;
        }

        if (sub.equals("create")) {
            if (menus.get(a[2]) != null) {
                say(s, "<red>A menu with the id <white><id><red> already exists.", "id", a[2]);
                return;
            }
            Integer rows = a.length > 3 ? integer(a[3]) : Integer.valueOf(3);
            if (rows == null || rows < 1 || rows > 6) {
                usage(s, "/holo menu create <id> [rows 1-6] [title]");
                return;
            }
            String title = a.length > 4 ? rest(a, 4) : "<gold><bold>" + a[2];
            menus.create(a[2], title, rows);
            say(s, "<green>Created menu <white><id><green>. Add items with <white>/holo menu setitem <id> <slot> <material> [name]<green>.", "id", a[2]);
            return;
        }

        MenuManager.Menu m = menus.get(a[2]);
        if (m == null) {
            say(s, "<red>No menu with the id <white><id><red>.", "id", a[2]);
            return;
        }

        switch (sub) {
            case "delete" -> {
                menus.delete(m);
                say(s, "<green>Deleted menu <white><id><green>.", "id", m.id);
            }
            case "open" -> {
                if (s instanceof Player p) menus.open(p, m);
                else say(s, "<red>Only players can do that.");
            }
            case "info" -> {
                say(s, "<gold>Menu <white><id>", "id", m.id);
                say(s, "<gray>Title: <white><t>", "t", m.title);
                say(s, "<gray>Rows: <white><r> <gray>Filler: <white><f> <gray>Shows hologram: <white><h>", "r", String.valueOf(m.rows),
                        "f", m.filler, "h", m.mirror.isEmpty() ? "none" : m.mirror + " (slot " + m.mirrorSlot + ")");
                for (Map.Entry<Integer, MenuManager.Item> e : m.items.entrySet()) {
                    say(s, "<gray>Slot <white><n><gray>: <white><mat> <gray>\"<name>\" <dark_gray>(<l> lore lines<glow>)",
                            "n", String.valueOf(e.getKey()), "mat", e.getValue().material, "name", e.getValue().name,
                            "l", String.valueOf(e.getValue().lore.size()), "glow", e.getValue().glow ? ", glowing" : "");
                }
            }
            case "title" -> {
                if (a.length < 4) {
                    usage(s, "/holo menu title <id> <text>");
                    return;
                }
                m.title = rest(a, 3);
                done(s, m, "title");
            }
            case "rows" -> {
                Integer r = a.length > 3 ? integer(a[3]) : null;
                if (r == null || r < 1 || r > 6) {
                    usage(s, "/holo menu rows <id> <1-6>");
                    return;
                }
                m.rows = r;
                m.items.keySet().removeIf(k -> k > m.rows * 9);
                done(s, m, "size");
            }
            case "filler" -> {
                if (a.length < 4) {
                    usage(s, "/holo menu filler <id> <material|none>");
                    return;
                }
                if (!a[3].equalsIgnoreCase("none") && !MenuManager.validMaterial(a[3])) {
                    say(s, "<red>Unknown item <white><m><red>.", "m", a[3]);
                    return;
                }
                m.filler = a[3];
                done(s, m, "filler");
            }
            case "mirror" -> {
                if (a.length < 4) {
                    usage(s, "/holo menu mirror <id> <hologram|none> [slot]");
                    return;
                }
                if (a[3].equalsIgnoreCase("none")) {
                    m.mirror = "";
                } else {
                    Hologram h = plugin.holograms().get(a[3]);
                    if (h == null || h.type.board()) {
                        say(s, "<red>That needs the id of a custom hologram.");
                        return;
                    }
                    m.mirror = h.id;
                    if (a.length > 4) {
                        Integer slot = integer(a[4]);
                        if (slot == null || slot < 1 || slot > m.rows * 9) {
                            say(s, "<red>Slot must be between 1 and <max>.", "max", String.valueOf(m.rows * 9));
                            return;
                        }
                        m.mirrorSlot = slot;
                    }
                }
                done(s, m, "linked hologram");
            }
            case "setitem" -> {
                if (a.length < 5) {
                    usage(s, "/holo menu setitem <id> <slot> <material> [name]");
                    return;
                }
                if (!MenuManager.validMaterial(a[4])) {
                    say(s, "<red>Unknown item <white><m><red>. Use a material like DIAMOND_SWORD, or head:viewer / head:<playername>.", "m", a[4]);
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], true);
                if (it == null) return;
                it.material = a[4];
                if (a.length > 5) it.name = rest(a, 5);
                done(s, m, "item");
            }
            case "name" -> {
                if (a.length < 5) {
                    usage(s, "/holo menu name <id> <slot> <text>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                it.name = rest(a, 4);
                done(s, m, "item name");
            }
            case "addlore" -> {
                if (a.length < 5) {
                    usage(s, "/holo menu addlore <id> <slot> <text>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                it.lore.add(rest(a, 4));
                done(s, m, "description");
            }
            case "setlore" -> {
                Integer line = a.length > 4 ? integer(a[4]) : null;
                if (line == null || a.length < 6) {
                    usage(s, "/holo menu setlore <id> <slot> <line> <text>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                if (line < 1 || line > it.lore.size()) {
                    say(s, "<red>Line must be between 1 and <max>.", "max", String.valueOf(it.lore.size()));
                    return;
                }
                it.lore.set(line - 1, rest(a, 5));
                done(s, m, "description");
            }
            case "removelore" -> {
                Integer line = a.length > 4 ? integer(a[4]) : null;
                if (line == null) {
                    usage(s, "/holo menu removelore <id> <slot> <line>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                if (line < 1 || line > it.lore.size()) {
                    say(s, "<red>Line must be between 1 and <max>.", "max", String.valueOf(it.lore.size()));
                    return;
                }
                it.lore.remove(line - 1);
                done(s, m, "description");
            }
            case "clearlore" -> {
                if (a.length < 4) {
                    usage(s, "/holo menu clearlore <id> <slot>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                it.lore.clear();
                done(s, m, "description");
            }
            case "glow" -> {
                if (a.length < 5 || !(a[4].equalsIgnoreCase("on") || a[4].equalsIgnoreCase("off"))) {
                    usage(s, "/holo menu glow <id> <slot> <on|off>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                it.glow = a[4].equalsIgnoreCase("on");
                done(s, m, "glow");
            }
            case "amount" -> {
                Integer n = a.length > 4 ? integer(a[4]) : null;
                if (n == null || n < 1 || n > 64) {
                    usage(s, "/holo menu amount <id> <slot> <1-64>");
                    return;
                }
                MenuManager.Item it = item(s, m, a[3], false);
                if (it == null) return;
                it.amount = n;
                done(s, m, "amount");
            }
            case "removeitem" -> {
                if (a.length < 4) {
                    usage(s, "/holo menu removeitem <id> <slot>");
                    return;
                }
                Integer slot = integer(a[3]);
                if (slot == null || m.items.remove(slot) == null) {
                    say(s, "<red>There is no item in that slot.");
                    return;
                }
                done(s, m, "items");
            }
            default -> usage(s, "/holo menu <sub> <id> ...");
        }
    }

    private void done(CommandSender s, MenuManager.Menu m, String what) {
        plugin.menus().save();
        say(s, "<green>Updated the <what> of menu <white><id><green>. Preview with <white>/holo menu open <id><green>.",
                "what", what, "id", m.id);
    }

    List<String> complete(String[] a) {
        List<String> out = new ArrayList<>();
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 2) {
            out.addAll(SUBS);
        } else if (a.length == 3 && !a[1].equalsIgnoreCase("create") && !a[1].equalsIgnoreCase("list")) {
            for (MenuManager.Menu m : plugin.menus().all()) out.add(m.id);
        } else if (a.length == 4) {
            switch (a[1].toLowerCase(Locale.ROOT)) {
                case "filler" -> {
                    out.add("none");
                    out.addAll(List.of("BLACK_STAINED_GLASS_PANE", "GRAY_STAINED_GLASS_PANE"));
                }
                case "mirror" -> {
                    out.add("none");
                    for (Hologram h : plugin.holograms().all()) if (!h.type.board()) out.add(h.id);
                }
                case "rows" -> out.addAll(List.of("1", "2", "3", "4", "5", "6"));
                case "setitem", "name", "addlore", "setlore", "removelore", "clearlore", "glow", "amount", "removeitem" ->
                        out.addAll(List.of("1", "5", "10", "14", "19", "27"));
                default -> { }
            }
        } else if (a.length == 5) {
            switch (a[1].toLowerCase(Locale.ROOT)) {
                case "setitem" -> {
                    out.addAll(List.of("head:viewer", "PAPER", "BOOK", "DIAMOND_SWORD", "NETHER_STAR", "GOLDEN_APPLE"));
                    if (last.length() >= 2) {
                        for (Material mat : Material.values()) {
                            if (mat.isItem() && !mat.isAir() && mat.name().toLowerCase(Locale.ROOT).startsWith(last)) out.add(mat.name());
                        }
                    }
                }
                case "glow" -> out.addAll(List.of("on", "off"));
                default -> { }
            }
        }
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out.size() > 60 ? out.subList(0, 60) : out;
    }
}
