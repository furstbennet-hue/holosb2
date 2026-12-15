package de.holoboards;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** The 54-slot ranking GUI behind /kills, /deaths and /playtime. */
final class LeaderGui {
    static final int PAGE_SIZE = 45;     // slots 0-44: players, best first, top-left to bottom-right
    static final int PREV_SLOT = 45;
    static final int OWN_SLOT = 49;      // bottom middle: your own head
    static final int NEXT_SLOT = 53;

    static final class Holder implements InventoryHolder {
        final Hologram.Type type;
        final int page;
        Inventory inventory;

        Holder(Hologram.Type type, int page) {
            this.type = type;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final HoloBoards plugin;

    LeaderGui(HoloBoards plugin) {
        this.plugin = plugin;
    }

    void open(Player p, Hologram.Type type, int requestedPage) {
        FileConfiguration cfg = plugin.getConfig();
        StatsService stats = plugin.stats();
        String key = type.name().toLowerCase(Locale.ROOT);
        List<StatsService.Row> rows = stats.all(type);

        int pages = Math.max(1, (rows.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));

        Component title = Texts.parse(cfg.getString("gui.titles." + key, "<dark_gray>Top " + key + " <gray>(<page>/<pages>)"),
                Placeholder.unparsed("page", String.valueOf(page + 1)),
                Placeholder.unparsed("pages", String.valueOf(pages)));
        Holder holder = new Holder(type, page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.inventory = inv;

        String label = cfg.getString("gui.labels." + key, key);
        String valueColor = cfg.getString("gui.value-colors." + key, "<yellow>");

        // players
        int from = page * PAGE_SIZE;
        for (int i = from; i < Math.min(rows.size(), from + PAGE_SIZE); i++) {
            StatsService.Row r = rows.get(i);
            int rank = i + 1;
            TagResolver[] res = resolvers(label, valueColor, rank, r.name(), stats.formatValue(type, r.value(), true));
            inv.setItem(i - from, head(r.uuid(),
                    Texts.noItalic(Texts.parse(cfg.getString("gui.player-name", "<rankcolor>#<rank> <white><name>"), res)),
                    lore(cfg.getStringList("gui.player-lore"), "<gray><label>: <valuecolor><value>", res)));
        }

        // bottom row
        ItemStack filler = plain(parseMaterial(cfg.getString("gui.filler", "BLACK_STAINED_GLASS_PANE")), Component.text(" "), List.of());
        for (int s = PAGE_SIZE; s < 54; s++) inv.setItem(s, filler);
        if (page > 0) {
            inv.setItem(PREV_SLOT, plain(Material.ARROW,
                    Texts.noItalic(Texts.parse(cfg.getString("gui.prev-name", "<yellow>Previous page"))), List.of()));
        }
        if (page < pages - 1) {
            inv.setItem(NEXT_SLOT, plain(Material.ARROW,
                    Texts.noItalic(Texts.parse(cfg.getString("gui.next-name", "<yellow>Next page"))), List.of()));
        }

        // own head
        StatsService.Own own = stats.own(p, type);
        String value = stats.formatValue(type, own.value(), true);
        TagResolver[] res = resolvers(label, valueColor, Math.max(own.rank(), 0), p.getName(), value);
        List<Component> ownLore = new ArrayList<>();
        if (own.ranked()) {
            ownLore.addAll(lore(cfg.getStringList("gui.own-lore"), "<gray><label>: <valuecolor><value>", res));
        } else {
            ownLore.add(Texts.noItalic(Texts.parse(cfg.getString("gui.own-unranked", "<gray>Not ranked yet"), res)));
            ownLore.add(Texts.noItalic(Texts.parse("<gray><label>: <valuecolor><value>", res)));
        }
        inv.setItem(OWN_SLOT, head(p.getUniqueId(),
                Texts.noItalic(Texts.parse(cfg.getString("gui.own-name", "<yellow>Your position <dark_gray>- <rankcolor>#<rank>"), res)),
                ownLore));

        p.openInventory(inv);
    }

    // ------------------------------------------------------------------ Helpers

    private static TagResolver[] resolvers(String label, String valueColor, int rank, String name, String value) {
        String rankColor = switch (rank) {
            case 1 -> "<#ffd700>";
            case 2 -> "<#c0c0c0>";
            case 3 -> "<#cd7f32>";
            default -> "<gray>";
        };
        return new TagResolver[]{
                Placeholder.unparsed("label", label),
                Placeholder.parsed("valuecolor", valueColor),
                Placeholder.unparsed("rank", String.valueOf(rank)),
                Placeholder.parsed("rankcolor", rankColor),
                Placeholder.unparsed("name", name),
                Placeholder.unparsed("value", value)
        };
    }

    private static List<Component> lore(List<String> lines, String fallback, TagResolver[] res) {
        List<String> use = lines.isEmpty() ? List.of(fallback, "<gray>Rank: <rankcolor>#<rank>") : lines;
        List<Component> out = new ArrayList<>();
        for (String l : use) out.add(Texts.noItalic(Texts.parse(l, res)));
        return out;
    }

    private static ItemStack head(UUID uuid, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
        meta.displayName(name);
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack plain(Material m, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name);
        if (!lore.isEmpty()) meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    static Material parseMaterial(String name) {
        Material m = Material.matchMaterial(name == null ? "" : name);
        return m != null && m.isItem() && !m.isAir() ? m : Material.BLACK_STAINED_GLASS_PANE;
    }
}
