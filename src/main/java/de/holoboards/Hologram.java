package de.holoboards;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One hologram: either a custom text hologram or a leaderboard. */
final class Hologram {
    enum Type {
        CUSTOM, KILLS, DEATHS, PLAYTIME;

        boolean board() {
            return this != CUSTOM;
        }
    }

    final String id;
    Type type;

    String world;
    double x, y, z;
    float yaw, pitch;

    // custom hologram
    final List<String> lines = new ArrayList<>();

    // leaderboard
    String title = "";
    String subtitle = "";
    String footer = "";
    String format = "";
    String emptyFormat = "";
    int entries = 10;

    // look
    float scale = 0.85f;
    int lineWidth = 140;
    String background = "default";   // default | none | #AARRGGBB
    int opacity = 255;
    boolean shadow = false;
    boolean seeThrough = false;
    String align = "center";
    String billboard = "center";
    float range = 64f;                // blocks
    int brightness = -1;              // -1 = automatic

    // runtime only
    UUID entityId;
    net.kyori.adventure.text.Component lastText;

    Hologram(String id, Type type) {
        this.id = id;
        this.type = type;
    }

    void save(ConfigurationSection s) {
        s.set("type", type.name());
        s.set("world", world);
        s.set("x", x);
        s.set("y", y);
        s.set("z", z);
        s.set("yaw", yaw);
        s.set("pitch", pitch);
        s.set("lines", lines);
        s.set("title", title);
        s.set("subtitle", subtitle);
        s.set("footer", footer);
        s.set("format", format);
        s.set("empty-format", emptyFormat);
        s.set("entries", entries);
        s.set("scale", scale);
        s.set("line-width", lineWidth);
        s.set("background", background);
        s.set("text-opacity", opacity);
        s.set("shadow", shadow);
        s.set("see-through", seeThrough);
        s.set("align", align);
        s.set("billboard", billboard);
        s.set("view-range", range);
        s.set("brightness", brightness);
    }

    static Hologram load(String id, ConfigurationSection s) {
        Type type;
        try {
            type = Type.valueOf(s.getString("type", "CUSTOM").toUpperCase());
        } catch (IllegalArgumentException e) {
            type = Type.CUSTOM;
        }
        Hologram h = new Hologram(id, type);
        h.world = s.getString("world", "world");
        h.x = s.getDouble("x");
        h.y = s.getDouble("y");
        h.z = s.getDouble("z");
        h.yaw = (float) s.getDouble("yaw");
        h.pitch = (float) s.getDouble("pitch");
        h.lines.addAll(s.getStringList("lines"));
        h.title = s.getString("title", "");
        h.subtitle = s.getString("subtitle", "");
        h.footer = s.getString("footer", "");
        h.format = s.getString("format", "");
        h.emptyFormat = s.getString("empty-format", "");
        h.entries = Math.max(1, Math.min(50, s.getInt("entries", 10)));
        h.scale = (float) s.getDouble("scale", 0.85);
        h.lineWidth = s.getInt("line-width", 140);
        h.background = s.getString("background", "default");
        h.opacity = s.getInt("text-opacity", 255);
        h.shadow = s.getBoolean("shadow", false);
        h.seeThrough = s.getBoolean("see-through", false);
        h.align = s.getString("align", "center");
        h.billboard = s.getString("billboard", "center");
        h.range = (float) s.getDouble("view-range", 64);
        h.brightness = s.getInt("brightness", -1);
        return h;
    }
}
