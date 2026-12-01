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

    private Items() {}

    static void init(EventsPlugin plugin) {
        KIT = new NamespacedKey(plugin, "kit");
        TOOL = new NamespacedKey(plugin, "tool");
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

    // ------------------------------------------------------------ kits

    static final String[] TIER_NAMES = {"Iron", "Diamond", "Netherite"};

    /** PvP kit. tier 0 iron, 1 diamond, 2 netherite. team colour = dyed helmet. */
    static void pvp(Player p, int tier, Color team) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        Material[] armor = switch (tier) {
            case 0 -> new Material[]{Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS};
            case 2 -> new Material[]{Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS};
            default -> new Material[]{Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS};
        };
        Material sword = tier == 0 ? Material.IRON_SWORD : tier == 2 ? Material.NETHERITE_SWORD : Material.DIAMOND_SWORD;
        int prot = tier + 1;
        inv.setHelmet(team != null ? dyed(Material.LEATHER_HELMET, team, Math.min(4, prot + 1)) : kit(armor[0], 1, Enchantment.PROTECTION, prot));
        inv.setChestplate(kit(armor[1], 1, Enchantment.PROTECTION, prot));
        inv.setLeggings(kit(armor[2], 1, Enchantment.PROTECTION, prot));
        inv.setBoots(kit(armor[3], 1, Enchantment.PROTECTION, prot, Enchantment.FEATHER_FALLING, 2));
        inv.setItem(0, kit(sword, 1, Enchantment.SHARPNESS, tier + 1));
        inv.setItem(1, tier == 0 ? kit(Material.BOW, 1) : kit(Material.BOW, 1, Enchantment.POWER, tier));
        inv.setItem(2, kit(Material.GOLDEN_APPLE, 3 + tier * 2));
        inv.setItem(8, kit(Material.ARROW, 12 + tier * 6));
        inv.setItemInOffHand(kit(Material.SHIELD, 1));
        inv.setHeldItemSlot(0);
    }
}
