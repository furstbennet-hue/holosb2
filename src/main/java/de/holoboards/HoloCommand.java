package de.holoboards;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** /hologram (alias /holo, /hb): create and edit holograms and leaderboards. */
final class HoloCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("help", "list", "board", "create", "delete", "tp", "movehere",
            "offset", "rotate", "info", "addline", "setline", "insertline", "removeline", "title", "subtitle", "footer",
            "format", "emptyformat", "gradient", "entries", "scale", "width", "background", "opacity", "shadow",
            "seethrough", "align", "billboard", "range", "brightness", "menu", "refresh", "reload");
    private static final List<String> BOARDS = List.of("kills", "deaths", "playtime");

    private final HoloBoards plugin;
    private final HologramManager holos;
    private final MenuAdmin menuAdmin;

    HoloCommand(HoloBoards plugin) {
        this.plugin = plugin;
        this.holos = plugin.holograms();
        this.menuAdmin = new MenuAdmin(plugin);
    }

    // ------------------------------------------------------------------ Output helpers

    private void say(CommandSender s, String template, String... kv) {
        TagResolver[] r = new TagResolver[kv.length / 2];
        for (int i = 0; i + 1 < kv.length; i += 2) r[i / 2] = Placeholder.unparsed(kv[i], kv[i + 1]);
        s.sendMessage(plugin.prefix().append(Texts.parse(template, r)));
    }

    private void usage(CommandSender s, String usage) {
        say(s, "<red>Usage: <white><u>", "u", usage);
    }

    private static String rest(String[] a, int from) {
        return from >= a.length ? "" : String.join(" ", Arrays.copyOfRange(a, from, a.length));
    }

    private static Double num(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer integer(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean bool(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "on", "true", "yes" -> true;
            case "off", "false", "no" -> false;
            default -> null;
        };
    }

    private Hologram find(CommandSender s, String[] a) {
        if (a.length < 2) return null;
        Hologram h = holos.get(a[1]);
        if (h == null) say(s, "<red>No hologram with the id <white><id><red>.", "id", a[1]);
        return h;
    }

    private void change(CommandSender s, Hologram h, Consumer<Hologram> edit, String done) {
        edit.accept(h);
        holos.save();
        holos.update(h);
        say(s, done, "id", h.id);
    }

    // ------------------------------------------------------------------ Command

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!sender.hasPermission("holoboards.admin")) {
            say(sender, "<red>You do not have permission.");
            return true;
        }
        if (a.length == 0) {
            help(sender);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> help(sender);
            case "list" -> list(sender);
            case "refresh" -> {
                plugin.stats().refresh(holos::refreshAll);
                say(sender, "<green>Refreshing the leaderboards...");
            }
            case "reload" -> {
                plugin.reloadAll();
                say(sender, "<green>Reloaded config and holograms.");
            }
            case "menu" -> menuAdmin.handle(sender, a);
            case "board" -> createBoard(sender, a);
            case "create" -> createCustom(sender, a);
            case "delete" -> {
                Hologram h = find(sender, a);
                if (h == null) {
                    if (a.length < 2) usage(sender, "/holo delete <id>");
                    return true;
                }
                holos.remove(h);
                plugin.menus().removeAuto(h.id);
                say(sender, "<green>Deleted <white><id><green>.", "id", h.id);
            }
            case "tp" -> {
                Hologram h = find(sender, a);
                if (h == null) {
                    if (a.length < 2) usage(sender, "/holo tp <id>");
                    return true;
                }
                if (!(sender instanceof Player p) || org.bukkit.Bukkit.getWorld(h.world) == null) {
                    say(sender, "<red>Only players can do that (and the world must be loaded).");
                    return true;
                }
                p.teleport(new Location(org.bukkit.Bukkit.getWorld(h.world), h.x, h.y - 1.5, h.z));
            }
            case "movehere" -> {
                Hologram h = find(sender, a);
                if (h == null) {
                    if (a.length < 2) usage(sender, "/holo movehere <id>");
                    return true;
                }
                if (!(sender instanceof Player p)) {
                    say(sender, "<red>Only players can do that.");
                    return true;
                }
                Location l = spawnSpot(p);
                change(sender, h, x -> {
                    x.world = l.getWorld().getName();
                    x.x = l.getX();
                    x.y = l.getY();
                    x.z = l.getZ();
                    x.yaw = l.getYaw();
                }, "<green>Moved <white><id><green> to your position.");
            }
            case "offset" -> {
                Hologram h = find(sender, a);
                Double dx = a.length > 4 ? num(a[2]) : null, dy = a.length > 4 ? num(a[3]) : null, dz = a.length > 4 ? num(a[4]) : null;
                if (h == null || dx == null || dy == null || dz == null) {
                    if (h != null || a.length < 2) usage(sender, "/holo offset <id> <dx> <dy> <dz>");
                    return true;
                }
                change(sender, h, x -> {
                    x.x += dx;
                    x.y += dy;
                    x.z += dz;
                }, "<green>Moved <white><id><green>.");
            }
            case "rotate" -> {
                Hologram h = find(sender, a);
                Double yaw = a.length > 2 ? num(a[2]) : null;
                Double pitch = a.length > 3 ? num(a[3]) : Double.valueOf(0);
                if (h == null || yaw == null || pitch == null) {
                    if (h != null || a.length < 2) usage(sender, "/holo rotate <id> <yaw> [pitch]");
                    return true;
                }
                change(sender, h, x -> {
                    x.yaw = yaw.floatValue();
                    x.pitch = pitch.floatValue();
                }, "<green>Rotated <white><id><green>. <gray>(Visible when billboard is fixed or vertical.)");
            }
            case "info" -> info(sender, find(sender, a), a);
            case "addline", "setline", "insertline", "removeline" -> lineCommands(sender, a, sub);
            case "title", "subtitle", "footer", "format", "emptyformat", "entries", "gradient" -> boardCommands(sender, a, sub);
            default -> lookCommands(sender, a, sub);
        }
        return true;
    }

    // ------------------------------------------------------------------ Creating

    private Location spawnSpot(Player p) {
        Location l = p.getLocation();
        Vector dir = l.getDirection().setY(0);
        if (dir.lengthSquared() < 0.0001) dir = new Vector(0, 0, 1);
        Location spot = l.clone().add(dir.normalize().multiply(2)).add(0, 2.0, 0);
        spot.setYaw(l.getYaw() + 180f);
        spot.setPitch(0f);
        return spot;
    }

    private void createBoard(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            say(s, "<red>Only players can do that.");
            return;
        }
        if (a.length < 2 || !BOARDS.contains(a[1].toLowerCase(Locale.ROOT))) {
            usage(s, "/holo board <kills|deaths|playtime> [id]");
            return;
        }
        String typeName = a[1].toLowerCase(Locale.ROOT);
        String id = a.length > 2 ? a[2] : typeName;
        if (holos.get(id) != null) {
            say(s, "<red>A hologram with the id <white><id><red> already exists.", "id", id);
            return;
        }
        Hologram h = new Hologram(id, Hologram.Type.valueOf(typeName.toUpperCase(Locale.ROOT)));
        Location l = spawnSpot(p);
        h.world = l.getWorld().getName();
        h.x = l.getX();
        h.y = l.getY();
        h.z = l.getZ();
        h.yaw = l.getYaw();

        FileConfiguration cfg = plugin.getConfig();
        String base = "defaults." + typeName + ".";
        h.title = cfg.getString(base + "title", "<bold>TOP " + typeName.toUpperCase(Locale.ROOT));
        h.subtitle = cfg.getString(base + "subtitle", "");
        h.footer = cfg.getString(base + "footer", "");
        h.format = cfg.getString(base + "format", "<rankcolor>#<rank> <white><name> <dark_gray>- <yellow><value>");
        h.emptyFormat = cfg.getString(base + "empty-format", "<dark_gray>#<rank> ---");
        h.scale = (float) cfg.getDouble("look.scale", 0.85);
        h.lineWidth = cfg.getInt("look.line-width", 140);
        h.background = cfg.getString("look.background", "default");
        h.shadow = cfg.getBoolean("look.shadow", false);
        h.billboard = cfg.getString("look.billboard", "center");

        holos.add(h);
        say(s, "<green>Created the <white><type><green> leaderboard <white><id><green>. Tweak it with <white>/holo help<green>.",
                "type", typeName, "id", id);
    }

    private void createCustom(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            say(s, "<red>Only players can do that.");
            return;
        }
        if (a.length < 2) {
            usage(s, "/holo create <id> [text]");
            return;
        }
        if (holos.get(a[1]) != null) {
            say(s, "<red>A hologram with the id <white><id><red> already exists.", "id", a[1]);
            return;
        }
        Hologram h = new Hologram(a[1], Hologram.Type.CUSTOM);
        Location l = spawnSpot(p);
        h.world = l.getWorld().getName();
        h.x = l.getX();
        h.y = l.getY();
        h.z = l.getZ();
        h.yaw = l.getYaw();
        h.lines.add(a.length > 2 ? rest(a, 2) : "<white>New hologram");
        h.scale = (float) plugin.getConfig().getDouble("look.scale", 0.85);
        h.lineWidth = plugin.getConfig().getInt("look.line-width", 140);
        h.background = plugin.getConfig().getString("look.background", "default");
        holos.add(h);
        plugin.menus().createAuto(h);
        say(s, "<green>Created hologram <white><id><green> (players can open its GUI with <white>/menu <id><green>). Add text with <white>/holo addline <id> <text><green>.", "id", a[1]);
    }

    // ------------------------------------------------------------------ Info / list / help

    private void list(CommandSender s) {
        if (holos.all().isEmpty()) {
            say(s, "<gray>No holograms yet. Try <white>/holo board kills<gray>.");
            return;
        }
        say(s, "<gold>Holograms (<count>):", "count", String.valueOf(holos.all().size()));
        for (Hologram h : holos.all()) {
            say(s, "<gray> - <white><id> <dark_gray>(<type>, <world> <x> <y> <z>)", "id", h.id,
                    "type", h.type.name().toLowerCase(Locale.ROOT), "world", h.world,
                    "x", String.valueOf(Math.round(h.x)), "y", String.valueOf(Math.round(h.y)), "z", String.valueOf(Math.round(h.z)));
        }
    }

    private void info(CommandSender s, Hologram h, String[] a) {
        if (h == null) {
            if (a.length < 2) usage(s, "/holo info <id>");
            return;
        }
        say(s, "<gold>Hologram <white><id> <gray>(<type>)", "id", h.id, "type", h.type.name().toLowerCase(Locale.ROOT));
        say(s, "<gray>Position: <white><p>", "p", h.world + " " + Math.round(h.x) + " " + Math.round(h.y) + " " + Math.round(h.z));
        say(s, "<gray>Scale: <white><a> <gray>Width: <white><b>px <gray>Align: <white><c> <gray>Billboard: <white><d>",
                "a", String.valueOf(h.scale), "b", String.valueOf(h.lineWidth), "c", h.align, "d", h.billboard);
        say(s, "<gray>Background: <white><a> <gray>Opacity: <white><b> <gray>Shadow: <white><c> <gray>See-through: <white><d>",
                "a", h.background, "b", String.valueOf(h.opacity), "c", String.valueOf(h.shadow), "d", String.valueOf(h.seeThrough));
        say(s, "<gray>View range: <white><a> blocks <gray>Brightness: <white><b>", "a", String.valueOf(h.range),
                "b", h.brightness < 0 ? "auto" : String.valueOf(h.brightness));
        if (h.type.board()) {
            say(s, "<gray>Entries: <white><n>", "n", String.valueOf(h.entries));
            say(s, "<gray>Title: <white><t>", "t", h.title);
        } else {
            for (int i = 0; i < h.lines.size(); i++) {
                say(s, "<gray><n>. <white><t>", "n", String.valueOf(i + 1), "t", h.lines.get(i));
            }
        }
    }

    private void help(CommandSender s) {
        say(s, "<gold>Hologram commands <gray>(/holo, /hb)");
        String[][] cmds = {
                {"board <kills|deaths|playtime> [id]", "Create a leaderboard where you stand"},
                {"create <id> [text]", "Create a custom hologram"},
                {"delete / tp / movehere <id>", "Delete, teleport to, or move to you"},
                {"offset <id> <dx> <dy> <dz>", "Nudge the position"},
                {"rotate <id> <yaw> [pitch]", "Rotation (for fixed/vertical billboard)"},
                {"addline|setline|insertline|removeline", "Edit lines of a custom hologram"},
                {"title|subtitle|footer <id> <text>", "Leaderboard texts (MiniMessage)"},
                {"gradient <id> <color1> <color2> ...", "Bold gradient title, e.g. #ff0000 gold #ffff00"},
                {"format|emptyformat <id> <text>", "Row layout: <rank> <rankcolor> <name> <value>"},
                {"entries <id> <1-50>", "How many players are shown"},
                {"scale <id> <size>", "Size of the whole hologram"},
                {"width <id> <pixels>", "Line width (about 40 px per block at scale 1)"},
                {"background <id> <on|off|#RRGGBB|#AARRGGBB>", "Background on/off or colored"},
                {"opacity / shadow / seethrough / align / billboard / range / brightness", "Look options"},
                {"menu <sub> ...", "Create custom GUIs with own items (see /holo menu)"},
                {"info <id> / list / refresh / reload", "Inspect and reload"},
        };
        for (String[] c : cmds) say(s, "<white>/holo <c> <dark_gray>- <gray><d>", "c", c[0], "d", c[1]);
    }

    // ------------------------------------------------------------------ Custom hologram lines

    private void lineCommands(CommandSender s, String[] a, String sub) {
        Hologram h = find(s, a);
        if (h == null) {
            if (a.length < 2) usage(s, "/holo " + sub + " <id> ...");
            return;
        }
        if (h.type.board()) {
            say(s, "<red>Leaderboards have no free lines. Use <white>/holo title<red>, <white>subtitle<red>, <white>footer<red> or <white>format<red>.");
            return;
        }
        switch (sub) {
            case "addline" -> {
                if (a.length < 3) {
                    usage(s, "/holo addline <id> <text>");
                    return;
                }
                change(s, h, x -> x.lines.add(rest(a, 2)), "<green>Line added to <white><id><green>.");
            }
            case "setline", "insertline" -> {
                Integer n = a.length > 2 ? integer(a[2]) : null;
                if (n == null || a.length < 4) {
                    usage(s, "/holo " + sub + " <id> <line> <text>");
                    return;
                }
                boolean set = sub.equals("setline");
                if (n < 1 || n > h.lines.size() + (set ? 0 : 1)) {
                    say(s, "<red>Line must be between 1 and <max>.", "max", String.valueOf(h.lines.size() + (set ? 0 : 1)));
                    return;
                }
                if (set) change(s, h, x -> x.lines.set(n - 1, rest(a, 3)), "<green>Line changed on <white><id><green>.");
                else change(s, h, x -> x.lines.add(n - 1, rest(a, 3)), "<green>Line inserted into <white><id><green>.");
            }
            default -> {
                Integer n = a.length > 2 ? integer(a[2]) : null;
                if (n == null) {
                    usage(s, "/holo removeline <id> <line>");
                    return;
                }
                if (n < 1 || n > h.lines.size()) {
                    say(s, "<red>Line must be between 1 and <max>.", "max", String.valueOf(h.lines.size()));
                    return;
                }
                change(s, h, x -> x.lines.remove(n - 1), "<green>Line removed from <white><id><green>.");
            }
        }
    }

    // ------------------------------------------------------------------ Leaderboard texts

    private static boolean validColor(String c) {
        return c.matches("#[0-9a-fA-F]{6}") || NamedTextColor.NAMES.value(c.toLowerCase(Locale.ROOT)) != null;
    }

    private void boardCommands(CommandSender s, String[] a, String sub) {
        Hologram h = find(s, a);
        if (h == null) {
            if (a.length < 2) usage(s, "/holo " + sub + " <id> ...");
            return;
        }
        if (!h.type.board()) {
            say(s, "<red>That only works on leaderboards. Custom holograms use <white>/holo setline<red>.");
            return;
        }
        if (a.length < 3) {
            usage(s, "/holo " + sub + " <id> <value>");
            return;
        }
        String text = rest(a, 2);
        switch (sub) {
            case "title" -> change(s, h, x -> x.title = text, "<green>Title of <white><id><green> changed.");
            case "subtitle" -> change(s, h, x -> x.subtitle = text.equalsIgnoreCase("none") ? "" : text, "<green>Subtitle of <white><id><green> changed.");
            case "footer" -> change(s, h, x -> x.footer = text.equalsIgnoreCase("none") ? "" : text, "<green>Footer of <white><id><green> changed.");
            case "format" -> change(s, h, x -> x.format = text, "<green>Row format of <white><id><green> changed.");
            case "emptyformat" -> change(s, h, x -> x.emptyFormat = text, "<green>Empty-row format of <white><id><green> changed.");
            case "entries" -> {
                Integer n = integer(a[2]);
                if (n == null || n < 1 || n > 50) {
                    say(s, "<red>Enter a number from 1 to 50.");
                    return;
                }
                change(s, h, x -> x.entries = n, "<green>Showing <white><n><green> entries on <white><id><green>.".replace("<n>", String.valueOf(n)));
            }
            default -> { // gradient
                List<String> colors = new ArrayList<>();
                for (int i = 2; i < a.length; i++) {
                    if (!validColor(a[i])) {
                        say(s, "<red>Unknown color <white><c><red>. Use #RRGGBB or a color name like gold.", "c", a[i]);
                        return;
                    }
                    colors.add(a[i].toLowerCase(Locale.ROOT));
                }
                if (colors.size() < 2) {
                    usage(s, "/holo gradient <id> <color1> <color2> [color3...]");
                    return;
                }
                String plain = Texts.stripTags(h.title);
                String title = "<bold><gradient:" + String.join(":", colors) + ">" + plain + "</gradient></bold>";
                change(s, h, x -> x.title = title, "<green>Title gradient of <white><id><green> changed.");
            }
        }
    }

    // ------------------------------------------------------------------ Look options

    private void lookCommands(CommandSender s, String[] a, String sub) {
        if (!SUBS.contains(sub)) {
            say(s, "<red>Unknown subcommand. Use <white>/holo help<red>.");
            return;
        }
        Hologram h = find(s, a);
        if (h == null) {
            if (a.length < 2) usage(s, "/holo " + sub + " <id> <value>");
            return;
        }
        if (a.length < 3) {
            usage(s, "/holo " + sub + " <id> <value>");
            return;
        }
        String v = a[2];
        switch (sub) {
            case "scale" -> {
                Double d = num(v);
                if (d == null || d < 0.1 || d > 20) {
                    say(s, "<red>Scale must be between 0.1 and 20.");
                    return;
                }
                change(s, h, x -> x.scale = d.floatValue(), "<green>Scale of <white><id><green> changed.");
            }
            case "width" -> {
                Integer n = integer(v);
                if (n == null || n < 20 || n > 1000) {
                    say(s, "<red>Width must be between 20 and 1000 pixels.");
                    return;
                }
                change(s, h, x -> x.lineWidth = n, "<green>Line width of <white><id><green> changed.");
            }
            case "background" -> {
                String bg;
                if (v.equalsIgnoreCase("on")) bg = "default";
                else if (v.equalsIgnoreCase("off")) bg = "none";
                else if (v.matches("#[0-9a-fA-F]{6}")) bg = "#80" + v.substring(1);
                else if (v.matches("#[0-9a-fA-F]{8}")) bg = v;
                else {
                    usage(s, "/holo background <id> <on|off|#RRGGBB|#AARRGGBB>");
                    return;
                }
                String finalBg = bg;
                change(s, h, x -> x.background = finalBg, "<green>Background of <white><id><green> changed.");
            }
            case "opacity" -> {
                Integer n = integer(v);
                if (n == null || n < 0 || n > 255) {
                    say(s, "<red>Opacity must be between 0 and 255.");
                    return;
                }
                change(s, h, x -> x.opacity = n, "<green>Text opacity of <white><id><green> changed.");
            }
            case "shadow", "seethrough" -> {
                Boolean b = bool(v);
                if (b == null) {
                    usage(s, "/holo " + sub + " <id> <on|off>");
                    return;
                }
                if (sub.equals("shadow")) change(s, h, x -> x.shadow = b, "<green>Text shadow of <white><id><green> changed.");
                else change(s, h, x -> x.seeThrough = b, "<green>See-through of <white><id><green> changed.");
            }
            case "align" -> {
                String al = v.toLowerCase(Locale.ROOT);
                if (!List.of("left", "center", "right").contains(al)) {
                    usage(s, "/holo align <id> <left|center|right>");
                    return;
                }
                change(s, h, x -> x.align = al, "<green>Alignment of <white><id><green> changed.");
            }
            case "billboard" -> {
                String bb = v.toLowerCase(Locale.ROOT);
                if (!List.of("fixed", "vertical", "horizontal", "center").contains(bb)) {
                    usage(s, "/holo billboard <id> <fixed|vertical|horizontal|center>");
                    return;
                }
                change(s, h, x -> x.billboard = bb, "<green>Billboard of <white><id><green> changed.");
            }
            case "range" -> {
                Double d = num(v);
                if (d == null || d < 1 || d > 512) {
                    say(s, "<red>View range must be between 1 and 512 blocks.");
                    return;
                }
                change(s, h, x -> x.range = d.floatValue(), "<green>View range of <white><id><green> changed.");
            }
            case "brightness" -> {
                if (v.equalsIgnoreCase("auto")) {
                    change(s, h, x -> x.brightness = -1, "<green>Brightness of <white><id><green> set to automatic.");
                    return;
                }
                Integer n = integer(v);
                if (n == null || n < 0 || n > 15) {
                    say(s, "<red>Brightness must be 0-15 or auto.");
                    return;
                }
                change(s, h, x -> x.brightness = n, "<green>Brightness of <white><id><green> changed.");
            }
            default -> say(s, "<red>Unknown subcommand. Use <white>/holo help<red>.");
        }
    }

    // ------------------------------------------------------------------ Tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);

        if (a.length == 1) {
            out.addAll(SUBS);
        } else if (a[0].equalsIgnoreCase("menu")) {
            return menuAdmin.complete(a);
        } else {
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (a.length == 2) {
                if (sub.equals("board")) out.addAll(BOARDS);
                else if (!List.of("help", "list", "create", "refresh", "reload").contains(sub)) {
                    for (Hologram h : holos.all()) out.add(h.id);
                }
            } else if (a.length == 3) {
                switch (sub) {
                    case "background" -> out.addAll(List.of("on", "off", "#000000", "#80000000"));
                    case "shadow", "seethrough" -> out.addAll(List.of("on", "off"));
                    case "align" -> out.addAll(List.of("left", "center", "right"));
                    case "billboard" -> out.addAll(List.of("fixed", "vertical", "horizontal", "center"));
                    case "brightness" -> out.addAll(List.of("auto", "15", "10", "5"));
                    case "scale" -> out.addAll(List.of("0.7", "0.85", "1", "1.5"));
                    case "width" -> out.addAll(List.of("100", "140", "180"));
                    case "entries" -> out.addAll(List.of("3", "5", "10", "15"));
                    case "gradient" -> out.addAll(colorNames());
                    default -> { }
                }
            } else if (sub.equals("gradient")) {
                out.addAll(colorNames());
            }
        }
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }

    private static List<String> colorNames() {
        List<String> l = new ArrayList<>(NamedTextColor.NAMES.keys());
        l.add("#ff0000");
        l.add("#00aaff");
        return l;
    }
}
