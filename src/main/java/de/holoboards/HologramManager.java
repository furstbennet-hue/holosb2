package de.holoboards;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Owns all holograms: persistence, spawning of the TextDisplay entities, rendering. */
final class HologramManager implements Listener {
    private final HoloBoards plugin;
    private final StatsService stats;
    private final Map<String, Hologram> holos = new LinkedHashMap<>();
    private final NamespacedKey tagKey;
    private final File file;

    HologramManager(HoloBoards plugin, StatsService stats) {
        this.plugin = plugin;
        this.stats = stats;
        this.tagKey = new NamespacedKey(plugin, "hologram");
        this.file = new File(plugin.getDataFolder(), "holograms.yml");
    }

    // ------------------------------------------------------------------ Access

    Hologram get(String id) {
        return id == null ? null : holos.get(id.toLowerCase(Locale.ROOT));
    }

    Collection<Hologram> all() {
        return holos.values();
    }

    void add(Hologram h) {
        holos.put(h.id.toLowerCase(Locale.ROOT), h);
        save();
        update(h);
    }

    void remove(Hologram h) {
        despawn(h);
        holos.remove(h.id.toLowerCase(Locale.ROOT));
        save();
    }

    // ------------------------------------------------------------------ Persistence

    void load() {
        holos.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("holograms");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s != null) holos.put(id.toLowerCase(Locale.ROOT), Hologram.load(id, s));
        }
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Hologram h : holos.values()) h.save(y.createSection("holograms." + h.id));
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save holograms.yml: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ Rendering

    Component render(Hologram h) {
        List<Component> lines = new ArrayList<>();
        int padding = Math.max(0, plugin.getConfig().getInt("padding-lines", 1));

        if (h.type.board()) {
            for (int i = 0; i < padding; i++) lines.add(Component.empty());
            lines.add(Texts.parse(h.title));
            if (!h.subtitle.isEmpty()) lines.add(Texts.parse(h.subtitle));
            lines.add(Component.empty());

            List<StatsService.Row> rows = stats.top(h.type, h.entries);
            for (int i = 0; i < h.entries; i++) {
                int rank = i + 1;
                String color = switch (rank) {
                    case 1 -> "<#ffd700>";
                    case 2 -> "<#c0c0c0>";
                    case 3 -> "<#cd7f32>";
                    default -> "<gray>";
                };
                if (i < rows.size()) {
                    StatsService.Row r = rows.get(i);
                    lines.add(Texts.parse(h.format,
                            Placeholder.unparsed("rank", String.valueOf(rank)),
                            Placeholder.parsed("rankcolor", color),
                            Placeholder.unparsed("name", r.name()),
                            Placeholder.unparsed("value", stats.formatValue(h.type, r.value()))));
                } else {
                    lines.add(Texts.parse(h.emptyFormat,
                            Placeholder.unparsed("rank", String.valueOf(rank)),
                            Placeholder.parsed("rankcolor", color)));
                }
            }
            if (!h.footer.isEmpty()) {
                lines.add(Component.empty());
                lines.add(Texts.parse(h.footer, globals()));
            }
            for (int i = 0; i < padding; i++) lines.add(Component.empty());
        } else {
            for (String l : h.lines) lines.add(Texts.parse(l, globals()));
            if (lines.isEmpty()) lines.add(Component.empty());
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private TagResolver[] globals() {
        return new TagResolver[]{
                Placeholder.unparsed("online", String.valueOf(Bukkit.getOnlinePlayers().size())),
                Placeholder.unparsed("max", String.valueOf(Bukkit.getMaxPlayers())),
                Placeholder.unparsed("seconds", String.valueOf(plugin.getConfig().getInt("refresh-seconds", 60)))
        };
    }

    private void apply(Hologram h, TextDisplay td) {
        Component text = render(h);
        td.text(text);
        h.lastText = text;

        td.setBillboard(parse(Display.Billboard.class, h.billboard, Display.Billboard.CENTER));
        td.setAlignment(parse(TextDisplay.TextAlignment.class, h.align, TextDisplay.TextAlignment.CENTER));
        td.setLineWidth(h.lineWidth);
        td.setShadowed(h.shadow);
        td.setSeeThrough(h.seeThrough);
        td.setTextOpacity((byte) h.opacity);
        td.setDefaultBackground(false);
        td.setBackgroundColor(backgroundColor(h.background));
        td.setViewRange(Math.max(1f, h.range) / 64f);
        td.setBrightness(h.brightness < 0 ? null : new Display.Brightness(h.brightness, h.brightness));
        td.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(h.scale, h.scale, h.scale), new AxisAngle4f()));
        td.setRotation(h.yaw, h.pitch);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, E fallback) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    /** default = vanilla background (null), none = fully transparent, otherwise #AARRGGBB. */
    private static Color backgroundColor(String bg) {
        if (bg == null || bg.equalsIgnoreCase("default")) return null;
        if (bg.equalsIgnoreCase("none")) return Color.fromARGB(0, 0, 0, 0);
        try {
            long v = Long.parseLong(bg.replace("#", ""), 16);
            return Color.fromARGB((int) ((v >> 24) & 0xFF), (int) ((v >> 16) & 0xFF), (int) ((v >> 8) & 0xFF), (int) (v & 0xFF));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Entities

    private Location location(Hologram h) {
        World w = Bukkit.getWorld(h.world);
        return w == null ? null : new Location(w, h.x, h.y, h.z, h.yaw, h.pitch);
    }

    private TextDisplay entity(Hologram h) {
        if (h.entityId == null) return null;
        Entity e = Bukkit.getEntity(h.entityId);
        return e instanceof TextDisplay td && td.isValid() ? td : null;
    }

    /** Spawns the entity (if the chunk is loaded) or updates the existing one. */
    void update(Hologram h) {
        Location loc = location(h);
        if (loc == null || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;

        TextDisplay td = entity(h);
        if (td == null) {
            TextDisplay spawned = loc.getWorld().spawn(loc, TextDisplay.class, e -> {
                e.setPersistent(false);
                e.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, h.id);
                apply(h, e);
            });
            h.entityId = spawned.getUniqueId();
        } else {
            apply(h, td);
            if (td.getLocation().distanceSquared(loc) > 0.0001) td.teleport(loc);
        }
    }

    void despawn(Hologram h) {
        TextDisplay td = entity(h);
        if (td != null) td.remove();
        h.entityId = null;
    }

    void despawnAll() {
        for (Hologram h : holos.values()) despawn(h);
        // leftovers (e.g. after a plugin reload)
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay td : w.getEntitiesByClass(TextDisplay.class)) {
                if (td.getPersistentDataContainer().has(tagKey, PersistentDataType.STRING)) td.remove();
            }
        }
    }

    /** Re-renders every hologram (new stats, new placeholders). Only touches entities whose text changed. */
    void refreshAll() {
        for (Hologram h : holos.values()) {
            TextDisplay td = entity(h);
            if (td == null) {
                update(h);
            } else {
                Component text = render(h);
                if (!text.equals(h.lastText)) {
                    td.text(text);
                    h.lastText = text;
                }
            }
        }
    }

    /** Periodic safety net: respawns holograms whose chunk was unloaded and loaded again. */
    void tick() {
        for (Hologram h : holos.values()) {
            if (entity(h) == null) update(h);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        for (Hologram h : holos.values()) {
            if (!h.world.equals(e.getWorld().getName())) continue;
            if ((int) Math.floor(h.x) >> 4 == e.getChunk().getX() && (int) Math.floor(h.z) >> 4 == e.getChunk().getZ()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (entity(h) == null) update(h);
                });
            }
        }
    }
}
