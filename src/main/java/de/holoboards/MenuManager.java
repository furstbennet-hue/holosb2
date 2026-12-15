package de.holoboards;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Custom info menus: own title, 1-6 rows, any items with long descriptions and placeholders.
 * A menu can mirror the lines of a custom hologram (that is how every new hologram gets its own GUI).
 * Slots are 1-based for the commands: slot 1 = top-left, slot 9 = top-right of the first row.
 */
final class MenuManager {
    static final class Item {
        String material = "PAPER";     // any item, or head:viewer / head:<playername>
        String name = "";
        final List<String> lore = new ArrayList<>();
        boolean glow = false;
        int amount = 1;
    }

    static final class Menu {
        final String id;
        String title;
        int rows = 3;
        String filler = "none";
        String mirror = "";            // id of a custom hologram whose lines are shown as an item
        int mirrorSlot = 14;           // 1-based
        boolean auto = false;          // created automatically together with a hologram
        final TreeMap<Integer, Item> items = new TreeMap<>();

        Menu(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    static final class Holder implements InventoryHolder {
        final String menuId;
        Inventory inventory;

        Holder(String menuId) {
            this.menuId = menuId;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final HoloBoards plugin;
    private final Map<String, Menu> menus = new LinkedHashMap<>();
    private final File file;

    MenuManager(HoloBoards plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "menus.yml");
    }

    // ------------------------------------------------------------------ Access

    Menu get(String id) {
        return id == null ? null : menus.get(id.toLowerCase(Locale.ROOT));
    }

    Collection<Menu> all() {
        return menus.values();
    }

    Menu create(String id, String title, int rows) {
        Menu m = new Menu(id, title);
        m.rows = Math.max(1, Math.min(6, rows));
        menus.put(id.toLowerCase(Locale.ROOT), m);
        save();
        return m;
    }

    /** Called when a custom hologram is created: gives it a matching menu showing all of its lines. */
    void createAuto(Hologram h) {
        if (get(h.id) != null) return;
        Menu m = new Menu(h.id, plugin.getConfig().getString("menu.default-title", "<gold><bold>Information"));
        m.rows = Math.max(1, Math.min(6, plugin.getConfig().getInt("menu.default-rows", 3)));
        m.mirror = h.id;
        m.mirrorSlot = (m.rows * 9) / 2 + 1;   // center
        m.auto = true;
        menus.put(h.id.toLowerCase(Locale.ROOT), m);
        save();
    }

    void removeAuto(String hologramId) {
        Menu m = get(hologramId);
        if (m != null && m.auto) {
            menus.remove(hologramId.toLowerCase(Locale.ROOT));
            save();
        }
    }

    void delete(Menu m) {
        menus.remove(m.id.toLowerCase(Locale.ROOT));
        save();
    }

    // ------------------------------------------------------------------ Persistence

    void load() {
        menus.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("menus");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Menu m = new Menu(id, s.getString("title", "<gold>" + id));
            m.rows = Math.max(1, Math.min(6, s.getInt("rows", 3)));
            m.filler = s.getString("filler", "none");
            m.mirror = s.getString("mirror", "");
            m.mirrorSlot = s.getInt("mirror-slot", 14);
            m.auto = s.getBoolean("auto", false);
            ConfigurationSection items = s.getConfigurationSection("items");
            if (items != null) {
                for (String slot : items.getKeys(false)) {
                    ConfigurationSection is = items.getConfigurationSection(slot);
                    Integer n = parseInt(slot);
                    if (is == null || n == null) continue;
                    Item it = new Item();
                    it.material = is.getString("material", "PAPER");
                    it.name = is.getString("name", "");
                    it.lore.addAll(is.getStringList("lore"));
                    it.glow = is.getBoolean("glow", false);
                    it.amount = Math.max(1, Math.min(64, is.getInt("amount", 1)));
                    m.items.put(n, it);
                }
            }
            menus.put(id.toLowerCase(Locale.ROOT), m);
        }
    }

    private static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Menu m : menus.values()) {
            String base = "menus." + m.id + ".";
            y.set(base + "title", m.title);
            y.set(base + "rows", m.rows);
            y.set(base + "filler", m.filler);
            y.set(base + "mirror", m.mirror);
            y.set(base + "mirror-slot", m.mirrorSlot);
            y.set(base + "auto", m.auto);
            for (Map.Entry<Integer, Item> e : m.items.entrySet()) {
                String ib = base + "items." + e.getKey() + ".";
                y.set(ib + "material", e.getValue().material);
                y.set(ib + "name", e.getValue().name);
                y.set(ib + "lore", e.getValue().lore);
                y.set(ib + "glow", e.getValue().glow);
                y.set(ib + "amount", e.getValue().amount);
            }
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save menus.yml: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ Opening

    /** Placeholders available in titles, item names and lore (per viewer). */
    TagResolver[] resolvers(Player p) {
        StatsService st = plugin.stats();
        StatsService.Own k = st.own(p, Hologram.Type.KILLS);
        StatsService.Own d = st.own(p, Hologram.Type.DEATHS);
        StatsService.Own t = st.own(p, Hologram.Type.PLAYTIME);
        return new TagResolver[]{
                Placeholder.unparsed("player", p.getName()),
                Placeholder.unparsed("online", String.valueOf(Bukkit.getOnlinePlayers().size())),
                Placeholder.unparsed("max", String.valueOf(Bukkit.getMaxPlayers())),
                Placeholder.unparsed("kills", st.formatValue(Hologram.Type.KILLS, k.value(), true)),
                Placeholder.unparsed("deaths", st.formatValue(Hologram.Type.DEATHS, d.value(), true)),
                Placeholder.unparsed("playtime", st.formatValue(Hologram.Type.PLAYTIME, t.value(), true)),
                Placeholder.unparsed("rank-kills", k.ranked() ? "#" + k.rank() : "-"),
                Placeholder.unparsed("rank-deaths", d.ranked() ? "#" + d.rank() : "-"),
                Placeholder.unparsed("rank-playtime", t.ranked() ? "#" + t.rank() : "-"),
                Placeholder.unparsed("seconds", String.valueOf(plugin.getConfig().getInt("refresh-seconds", 60)))
        };
    }

    void open(Player p, Menu m) {
        TagResolver[] res = resolvers(p);
        Holder holder = new Holder(m.id);
        int size = m.rows * 9;
        Inventory inv = Bukkit.createInventory(holder, size, Texts.parse(m.title, res));
        holder.inventory = inv;

        if (!m.filler.equalsIgnoreCase("none")) {
            Material fm = Material.matchMaterial(m.filler);
            if (fm != null && fm.isItem() && !fm.isAir()) {
                ItemStack pane = new ItemStack(fm);
                ItemMeta meta = pane.getItemMeta();
                meta.displayName(Component.text(" "));
                pane.setItemMeta(meta);
                for (int i = 0; i < size; i++) inv.setItem(i, pane);
            }
        }

        // linked hologram: all of its lines as one long description
        Hologram h = plugin.holograms().get(m.mirror);
        if (h != null && !h.type.board() && m.mirrorSlot >= 1 && m.mirrorSlot <= size) {
            ItemStack it = new ItemStack(parseMaterial(plugin.getConfig().getString("menu.mirror-material", "PAPER")));
            ItemMeta meta = it.getItemMeta();
            meta.displayName(Texts.noItalic(Texts.parse(m.title, res)));
            List<Component> lore = new ArrayList<>();
            for (String line : h.lines) lore.add(Texts.noItalic(Texts.parse(line, res)));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(m.mirrorSlot - 1, it);
        }

        for (Map.Entry<Integer, Item> e : m.items.entrySet()) {
            if (e.getKey() < 1 || e.getKey() > size) continue;
            inv.setItem(e.getKey() - 1, build(p, e.getValue(), res));
        }
        p.openInventory(inv);
    }

    static Material parseMaterial(String name) {
        Material m = Material.matchMaterial(name == null ? "" : name);
        return m != null && m.isItem() && !m.isAir() ? m : Material.PAPER;
    }

    /** true if the text is a usable item (material name or head:...). */
    static boolean validMaterial(String name) {
        if (name.toLowerCase(Locale.ROOT).startsWith("head:") && name.length() > 5) return true;
        Material m = Material.matchMaterial(name);
        return m != null && m.isItem() && !m.isAir();
    }

    private ItemStack build(Player viewer, Item it, TagResolver[] res) {
        ItemStack stack;
        if (it.material.toLowerCase(Locale.ROOT).startsWith("head:")) {
            stack = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) stack.getItemMeta();
            String who = it.material.substring(5);
            OfflinePlayer target = who.equalsIgnoreCase("viewer") ? viewer : Bukkit.getOfflinePlayer(who);
            sm.setOwningPlayer(target);
            stack.setItemMeta(sm);
        } else {
            stack = new ItemStack(parseMaterial(it.material));
        }
        stack.setAmount(Math.max(1, Math.min(64, it.amount)));

        ItemMeta meta = stack.getItemMeta();
        if (!it.name.isBlank()) meta.displayName(Texts.noItalic(Texts.parse(it.name, res)));
        if (!it.lore.isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String l : it.lore) lore.add(Texts.noItalic(Texts.parse(l, res)));
            meta.lore(lore);
        }
        if (it.glow) meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
    }
}
