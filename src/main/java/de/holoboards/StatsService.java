package de.holoboards;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.util.*;

/**
 * Reads kills / deaths / playtime from the normal Minecraft statistics.
 * Offline players come from the stats files of the main world, online players are read live.
 */
final class StatsService {
    record Row(UUID uuid, String name, long value) {}

    record Own(int rank, long value) {
        boolean ranked() {
            return rank > 0;
        }
    }
    private static final Statistic PLAYTIME = findPlaytime();

    private final HoloBoards plugin;
    /** uuid -> {kills, deaths, playTicks}, read from disk */
    private volatile Map<UUID, long[]> disk = Map.of();
    private Map<UUID, long[]> merged = Map.of();
    private final Map<Hologram.Type, List<Row>> top = new EnumMap<>(Hologram.Type.class);
    private boolean warnedMissing = false;

    StatsService(HoloBoards plugin) {
        this.plugin = plugin;
    }

    private static Statistic findPlaytime() {
        for (String n : new String[]{"PLAY_ONE_MINUTE", "PLAY_TIME"}) {
            try {
                return Statistic.valueOf(n);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Public API

    List<Row> top(Hologram.Type type, int n) {
        List<Row> rows = top.getOrDefault(type, List.of());
        return rows.size() <= n ? rows : rows.subList(0, n);
    }

    /** The complete ranking (up to gui.max-players entries), best first. */
    List<Row> all(Hologram.Type type) {
        return top.getOrDefault(type, List.of());
    }

    private static int idx(Hologram.Type t) {
        return switch (t) {
            case KILLS -> 0;
            case DEATHS -> 1;
            default -> 2;
        };
    }

    /** Rank and current value of one online player. rank = -1 means "not ranked". */
    Own own(Player p, Hologram.Type type) {
        int i = idx(type);
        long value = live(p)[i];
        long min = plugin.getConfig().getLong("min-value", 1);
        if (value < min) return new Own(-1, value);
        List<Row> list = top.getOrDefault(type, List.of());
        for (int k = 0; k < list.size(); k++) {
            if (list.get(k).uuid().equals(p.getUniqueId())) return new Own(k + 1, value);
        }
        for (String n : plugin.getConfig().getStringList("excluded-players")) {
            if (n.equalsIgnoreCase(p.getName())) return new Own(-1, value);
        }
        int better = 0;
        for (long[] v : merged.values()) if (v[i] > value) better++;
        return new Own(better + 1, value);
    }

    /** Reads the stat files asynchronously, then rebuilds the rankings on the main thread. */
    void refresh(Runnable done) {
        File dir = findStatsDir();
        String killsSource = plugin.getConfig().getString("kills-source", "PLAYER");
        if (dir == null && !warnedMissing) {
            warnedMissing = true;
            plugin.getLogger().warning("Could not find the stats folder - only online players will be ranked.");
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<UUID, long[]> map = dir == null ? new HashMap<>() : readAll(dir, killsSource);
            Bukkit.getScheduler().runTask(plugin, () -> {
                disk = map;
                rebuild();
                if (done != null) done.run();
            });
        });
    }

    /** Recalculates the rankings from the last disk data + live stats of online players. */
    void rebuild() {
        Map<UUID, long[]> all = new HashMap<>(disk);
        for (Player p : Bukkit.getOnlinePlayers()) all.put(p.getUniqueId(), live(p));
        merged = all;

        long min = plugin.getConfig().getLong("min-value", 1);
        Set<String> excluded = new HashSet<>();
        for (String n : plugin.getConfig().getStringList("excluded-players")) excluded.add(n.toLowerCase(Locale.ROOT));

        top.put(Hologram.Type.KILLS, build(all, 0, min, excluded));
        top.put(Hologram.Type.DEATHS, build(all, 1, min, excluded));
        top.put(Hologram.Type.PLAYTIME, build(all, 2, min, excluded));
    }

    // ------------------------------------------------------------------ Ranking

    private List<Row> build(Map<UUID, long[]> all, int idx, long min, Set<String> excluded) {
        List<Map.Entry<UUID, long[]>> sorted = new ArrayList<>(all.entrySet());
        sorted.removeIf(e -> e.getValue()[idx] < min);
        sorted.sort((a, b) -> Long.compare(b.getValue()[idx], a.getValue()[idx]));

        int maxRows = Math.max(50, plugin.getConfig().getInt("gui.max-players", 500));
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<UUID, long[]> e : sorted) {
            if (rows.size() >= maxRows) break;
            OfflinePlayer op = Bukkit.getOfflinePlayer(e.getKey());
            String name = op.getName() == null ? "Unknown" : op.getName();
            if (excluded.contains(name.toLowerCase(Locale.ROOT))) continue;
            rows.add(new Row(e.getKey(), name, e.getValue()[idx]));
        }
        return rows;
    }

    private long[] live(Player p) {
        String mode = plugin.getConfig().getString("kills-source", "PLAYER").toUpperCase(Locale.ROOT);
        long players = p.getStatistic(Statistic.PLAYER_KILLS);
        long mobs = p.getStatistic(Statistic.MOB_KILLS);
        long kills = switch (mode) {
            case "MOB" -> mobs;
            case "ALL" -> players + mobs;
            default -> players;
        };
        long play = PLAYTIME == null ? 0 : p.getStatistic(PLAYTIME);
        return new long[]{kills, p.getStatistic(Statistic.DEATHS), play};
    }

    // ------------------------------------------------------------------ Disk

    private File findStatsDir() {
        File world = Bukkit.getWorlds().get(0).getWorldFolder();
        for (File c : new File[]{new File(world, "stats"), new File(world, "players/stats")}) {
            if (c.isDirectory()) return c;
        }
        return null;
    }

    private static Map<UUID, long[]> readAll(File dir, String killsSource) {
        Map<UUID, long[]> out = new HashMap<>();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (files == null) return out;
        String mode = killsSource == null ? "PLAYER" : killsSource.toUpperCase(Locale.ROOT);

        for (File f : files) {
            UUID id;
            try {
                id = UUID.fromString(f.getName().substring(0, f.getName().length() - 5));
            } catch (IllegalArgumentException e) {
                continue;
            }
            try (Reader r = Files.newBufferedReader(f.toPath())) {
                JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
                JsonObject stats = obj(root, "stats");
                JsonObject custom = stats == null ? null : obj(stats, "minecraft:custom");
                if (custom == null) continue;
                long playerKills = num(custom, "minecraft:player_kills");
                long mobKills = num(custom, "minecraft:mob_kills");
                long kills = switch (mode) {
                    case "MOB" -> mobKills;
                    case "ALL" -> playerKills + mobKills;
                    default -> playerKills;
                };
                long deaths = num(custom, "minecraft:deaths");
                long play = Math.max(num(custom, "minecraft:play_time"), num(custom, "minecraft:play_one_minute"));
                out.put(id, new long[]{kills, deaths, play});
            } catch (IOException | RuntimeException ignored) {
                // broken or half-written file: skip
            }
        }
        return out;
    }

    private static JsonObject obj(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static long num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsLong() : 0L;
    }

    // ------------------------------------------------------------------ Formatting

    String formatValue(Hologram.Type type, long value) {
        return formatValue(type, value, false);
    }

    /** detailed = the longer playtime format used in the GUIs. */
    String formatValue(Hologram.Type type, long value, boolean detailed) {
        if (type == Hologram.Type.PLAYTIME) {
            long seconds = value / 20L;
            long d = seconds / 86400, h = (seconds % 86400) / 3600, m = (seconds % 3600) / 60;
            String fmt = detailed
                    ? plugin.getConfig().getString("gui.playtime-format", "{d}d {h}h {m}m")
                    : plugin.getConfig().getString("playtime-format", "{d}d {h}h");
            return fmt
                    .replace("{d}", String.valueOf(d))
                    .replace("{h}", String.valueOf(h))
                    .replace("{m}", String.valueOf(m))
                    .replace("{th}", String.valueOf(seconds / 3600));
        }
        return String.format(Locale.US, "%,d", value);
    }
}
