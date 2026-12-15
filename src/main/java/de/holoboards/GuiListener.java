package de.holoboards;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Makes all HoloBoards GUIs read-only and handles the page arrows of the rankings. */
final class GuiListener implements Listener {
    private final HoloBoards plugin;

    GuiListener(HoloBoards plugin) {
        this.plugin = plugin;
    }

    private static InventoryHolder holder(Inventory top) {
        return top.getType() == InventoryType.CHEST ? top.getHolder(false) : null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryHolder h = holder(top);
        if (!(h instanceof LeaderGui.Holder) && !(h instanceof MenuManager.Holder)) return;
        e.setCancelled(true);

        if (h instanceof LeaderGui.Holder lh && e.getWhoClicked() instanceof Player p
                && e.getRawSlot() >= 0 && e.getRawSlot() < top.getSize()
                && e.getCurrentItem() != null && e.getCurrentItem().getType() == Material.ARROW) {
            int target = -1;
            if (e.getRawSlot() == LeaderGui.PREV_SLOT) target = lh.page - 1;
            else if (e.getRawSlot() == LeaderGui.NEXT_SLOT) target = lh.page + 1;
            if (target >= 0) {
                int page = target;
                Bukkit.getScheduler().runTask(plugin, () -> plugin.leaderGui().open(p, lh.type, page));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder h = holder(e.getView().getTopInventory());
        if (h instanceof LeaderGui.Holder || h instanceof MenuManager.Holder) e.setCancelled(true);
    }
}
