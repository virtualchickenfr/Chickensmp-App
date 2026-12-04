package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

/** Menu icons and the event kits. Every kit item carries a tag so it can never leave an event. */
final class Items {
    static NamespacedKey KIT;
    static NamespacedKey TOOL;
    static NamespacedKey KSLOT;

    private Items() {}

    static void init(EventsPlugin plugin) {
        KIT = new NamespacedKey(plugin, "kit");
        TOOL = new NamespacedKey(plugin, "tool");
        KSLOT = new NamespacedKey(plugin, "kslot");
    }

    static ItemStack icon(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.c(name));
        List<net.kyori.adventure.text.Component> l = new ArrayList<>();
        for (String s : lore) l.add(Text.c(s));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack icon(Material m, String name, String... lore) {
        return icon(m, name, Arrays.asList(lore));
    }

    static ItemStack glow(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack pane(Material m) {
        return icon(m, " ");
    }

    static ItemStack head(OfflinePlayer p, String name, List<String> lore) {
        ItemStack it = icon(Material.PLAYER_HEAD, name, lore);
        SkullMeta meta = (SkullMeta) it.getItemMeta();
        try {
            meta.setOwningPlayer(p);
        } catch (Throwable ignored) {
        }
        it.setItemMeta(meta);
        return it;
    }

    // ------------------------------------------------------------ kit items

    static ItemStack kit(Material m, int amount, Object... enchants) {
        ItemStack it = new ItemStack(m, amount);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        for (int i = 0; i + 1 < enchants.length; i += 2) meta.addEnchant((Enchantment) enchants[i], (Integer) enchants[i + 1], true);
        if (it.getType().getMaxDurability() > 0) meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        meta.getPersistentDataContainer().set(KIT, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    /** A kit item with a name, used for the event tools (leave, checkpoint, guide). */
    static ItemStack tool(Material m, String id, String name, String... lore) {
        ItemStack it = icon(m, name, lore);
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(KIT, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(TOOL, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    static String toolId(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(TOOL, PersistentDataType.STRING);
    }

    static boolean isKit(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(KIT, PersistentDataType.BYTE);
    }

    static ItemStack dyed(Material leather, Color c, int prot) {
        ItemStack it = kit(leather, 1, Enchantment.PROTECTION, prot);
        LeatherArmorMeta meta = (LeatherArmorMeta) it.getItemMeta();
        meta.setColor(c);
        meta.addItemFlags(ItemFlag.HIDE_DYE);
        it.setItemMeta(meta);
        return it;
    }

    /** Removes every event item from a player (inventory, cursor). */
    static int strip(Player p) {
        int n = 0;
        PlayerInventory inv = p.getInventory();
        ItemStack[] c = inv.getContents();
        for (int i = 0; i < c.length; i++) {
            if (isKit(c[i])) { c[i] = null; n++; }
        }
        if (n > 0) inv.setContents(c);
        if (isKit(p.getItemOnCursor())) { p.setItemOnCursor(null); n++; }
        return n;
    }

    /** Marks an item as an event item (e.g. the empty bucket after placing water). */
    static ItemStack tag(ItemStack it) {
        if (it == null || it.getType().isAir()) return it;
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.getPersistentDataContainer().set(KIT, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }
}
