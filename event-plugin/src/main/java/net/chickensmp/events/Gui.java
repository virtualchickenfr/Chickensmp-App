package net.chickensmp.events;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** A chest menu: every click is cancelled, slots can have an action. refresh() runs every second while open. */
final class Gui implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
    Runnable refresh;

    Gui(int rows, String title) {
        inv = Bukkit.createInventory(this, rows * 9, Text.c("&8" + Text.caps(title)));
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    int size() {
        return inv.getSize();
    }

    void set(int slot, ItemStack it, Consumer<InventoryClickEvent> action) {
        inv.setItem(slot, it);
        if (action == null) actions.remove(slot); else actions.put(slot, action);
    }

    void set(int slot, ItemStack it) {
        set(slot, it, null);
    }

    void clearActions() {
        actions.clear();
    }

    /** Black glass border with orange corners. */
    void frame() {
        int rows = inv.getSize() / 9;
        ItemStack black = Items.pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack corner = Items.pane(Material.ORANGE_STAINED_GLASS_PANE);
        for (int i = 0; i < inv.getSize(); i++) {
            int r = i / 9, c = i % 9;
            if (r == 0 || r == rows - 1 || c == 0 || c == 8) inv.setItem(i, black);
        }
        for (int i : new int[]{0, 8, inv.getSize() - 9, inv.getSize() - 1}) inv.setItem(i, corner);
    }

    /** Every slot dark glass - buttons are placed on top. */
    void bg() {
        ItemStack black = Items.pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, black);
        actions.clear();
    }

    /** A coloured pane used as a section label. */
    void label(int slot, Material pane, String name, String... lore) {
        inv.setItem(slot, Items.icon(pane, name, lore));
        actions.remove(slot);
    }

    /** Inner slots stay empty so the buttons stand out. */
    void fill() {
    }

    void open(Player p) {
        p.openInventory(inv);
    }

    void click(InventoryClickEvent e) {
        Consumer<InventoryClickEvent> a = actions.get(e.getRawSlot());
        if (a != null) a.accept(e);
    }
}
