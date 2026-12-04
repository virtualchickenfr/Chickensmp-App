package net.chickensmp.events;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;

/**
 * The PvP kits (tier-list style). Slot numbers are player inventory indexes:
 * 0-8 hotbar, 9-35 inventory, 36 boots, 37 leggings, 38 chestplate, 39 helmet, 40 off hand.
 * Every item remembers its kit slot ("kslot") so the player's own sorting can be saved.
 */
enum Kit {
    UHC("uhc", "UHC", Material.LAVA_BUCKET, Text.ORANGE, "Diamond gear, bow, crossbow,", "blocks, buckets and cobwebs."),
    CRYSTAL("crystal", "Vanilla (Crystal)", Material.END_CRYSTAL, Text.PURPLE, "Netherite gear, crystals,", "anchors and totems."),
    SWORD("sword", "Sword", Material.DIAMOND_SWORD, Text.BLUE, "Diamond armour and sword", "plus 10 golden apples."),
    SMP("smp", "Diamond SMP", Material.DIAMOND_CHESTPLATE, Text.GREEN, "Diamond gear, shield,", "pearls and potions."),
    MACE("mace", "Mace", Material.MACE, Text.YELLOW, "Netherite gear, two maces", "and wind charges."),
    SPEAR_MACE("spearmace", "Spear Mace", Material.NETHERITE_SPEAR, Text.PINK, "Netherite spear with Lunge,", "mace and wind charges.");

    static final int BOOTS = 36, LEGS = 37, CHEST = 38, HELMET = 39, OFFHAND = 40;

    final String id;
    final String display;
    final Material icon;
    final String color;
    final String[] about;

    Kit(String id, String display, Material icon, String color, String... about) {
        this.id = id;
        this.display = display;
        this.icon = icon;
        this.color = color;
        this.about = about;
    }

    String title() {
        return color + "&l" + display.toUpperCase();
    }

    static Kit of(String s) {
        if (s == null) return null;
        for (Kit k : values()) if (k.id.equalsIgnoreCase(s) || k.name().equalsIgnoreCase(s)) return k;
        return null;
    }

    /** slot -> item, default layout. */
    ItemStack[] contents() {
        ItemStack[] c = new ItemStack[41];
        Enchantment P = Enchantment.PROTECTION, U = Enchantment.UNBREAKING, S = Enchantment.SHARPNESS;
        switch (this) {
            case UHC -> {
                c[HELMET] = it(Material.DIAMOND_HELMET, 1, P, 3, U, 3);
                c[CHEST] = it(Material.DIAMOND_CHESTPLATE, 1, P, 2, U, 3);
                c[LEGS] = it(Material.DIAMOND_LEGGINGS, 1, P, 3, U, 3);
                c[BOOTS] = it(Material.DIAMOND_BOOTS, 1, P, 2, U, 3);
                c[0] = it(Material.DIAMOND_SWORD, 1, S, 4, U, 3);
                c[1] = it(Material.DIAMOND_AXE, 1, S, 1, U, 3);
                c[2] = it(Material.BOW, 1, Enchantment.POWER, 1, U, 3);
                c[3] = it(Material.CROSSBOW, 1, Enchantment.PIERCING, 1, U, 3);
                c[4] = it(Material.GOLDEN_APPLE, 6);
                c[5] = it(Material.WATER_BUCKET, 1);
                c[6] = it(Material.LAVA_BUCKET, 1);
                c[7] = it(Material.COBBLESTONE, 64);
                c[8] = it(Material.OAK_PLANKS, 64);
                c[9] = it(Material.ARROW, 16);
                c[10] = it(Material.GOLDEN_APPLE, 3);
                c[14] = it(Material.WATER_BUCKET, 1);
                c[15] = it(Material.LAVA_BUCKET, 1);
                c[16] = it(Material.COBWEB, 8);
                c[17] = it(Material.OAK_PLANKS, 64);
                c[18] = it(Material.DIAMOND_PICKAXE, 1, Enchantment.EFFICIENCY, 3, U, 3);
                c[26] = it(Material.COBBLESTONE, 64);
                c[OFFHAND] = it(Material.SHIELD, 1, U, 3);
            }
            case CRYSTAL -> {
                c[HELMET] = it(Material.NETHERITE_HELMET, 1, P, 4, U, 3);
                c[CHEST] = it(Material.NETHERITE_CHESTPLATE, 1, P, 4, U, 3);
                c[LEGS] = it(Material.NETHERITE_LEGGINGS, 1, Enchantment.BLAST_PROTECTION, 4, U, 3);
                c[BOOTS] = it(Material.NETHERITE_BOOTS, 1, P, 4, Enchantment.FEATHER_FALLING, 4, U, 3);
                c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3);
                c[1] = it(Material.END_CRYSTAL, 64);
                c[2] = it(Material.OBSIDIAN, 64);
                c[3] = it(Material.RESPAWN_ANCHOR, 64);
                c[4] = it(Material.GLOWSTONE, 64);
                c[5] = it(Material.GOLDEN_APPLE, 64);
                c[6] = it(Material.ENDER_PEARL, 16);
                c[7] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[8] = it(Material.TOTEM_OF_UNDYING, 1);
                c[9] = it(Material.NETHERITE_PICKAXE, 1, Enchantment.EFFICIENCY, 5, U, 3);
                c[10] = it(Material.END_CRYSTAL, 64);
                c[11] = it(Material.OBSIDIAN, 64);
                c[12] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[13] = potion(PotionType.STRONG_STRENGTH);
                c[14] = potion(PotionType.STRONG_SWIFTNESS);
                c[15] = potion(PotionType.STRONG_STRENGTH);
                c[16] = potion(PotionType.STRONG_SWIFTNESS);
                for (int i = 18; i <= 26; i++) c[i] = it(Material.TOTEM_OF_UNDYING, 1);
                c[OFFHAND] = it(Material.TOTEM_OF_UNDYING, 1);
            }
            case SWORD -> {
                c[HELMET] = it(Material.DIAMOND_HELMET, 1);
                c[CHEST] = it(Material.DIAMOND_CHESTPLATE, 1);
                c[LEGS] = it(Material.DIAMOND_LEGGINGS, 1);
                c[BOOTS] = it(Material.DIAMOND_BOOTS, 1);
                c[0] = it(Material.DIAMOND_SWORD, 1);
                c[1] = it(Material.GOLDEN_APPLE, 10);
            }
            case SMP -> {
                c[HELMET] = it(Material.DIAMOND_HELMET, 1, P, 4, U, 3);
                c[CHEST] = it(Material.DIAMOND_CHESTPLATE, 1, P, 4, U, 3);
                c[LEGS] = it(Material.DIAMOND_LEGGINGS, 1, P, 4, U, 3);
                c[BOOTS] = it(Material.DIAMOND_BOOTS, 1, P, 4, Enchantment.FEATHER_FALLING, 4, U, 3);
                c[0] = it(Material.DIAMOND_SWORD, 1, S, 5, U, 3);
                c[1] = it(Material.DIAMOND_AXE, 1, S, 5, U, 3);
                c[2] = it(Material.GOLDEN_APPLE, 16);
                c[3] = it(Material.ENDER_PEARL, 16);
                c[4] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[5] = potion(PotionType.STRONG_STRENGTH);
                c[6] = potion(PotionType.STRONG_SWIFTNESS);
                c[7] = it(Material.COBWEB, 16);
                c[8] = it(Material.WATER_BUCKET, 1);
                c[OFFHAND] = it(Material.SHIELD, 1, U, 3);
            }
            case MACE, SPEAR_MACE -> {
                c[HELMET] = it(Material.NETHERITE_HELMET, 1, P, 4, U, 3);
                c[CHEST] = it(Material.NETHERITE_CHESTPLATE, 1, P, 4, U, 3);
                c[LEGS] = it(Material.NETHERITE_LEGGINGS, 1, P, 4, U, 3);
                c[BOOTS] = it(Material.NETHERITE_BOOTS, 1, P, 4, Enchantment.FEATHER_FALLING, 4, U, 3);
                if (this == SPEAR_MACE) {
                    c[0] = it(Material.NETHERITE_SPEAR, 1, Enchantment.LUNGE, 3, S, 5, U, 3);
                    c[5] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3);
                } else {
                    c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3);
                    c[5] = it(Material.NETHERITE_AXE, 1, S, 5, U, 3);
                }
                c[1] = it(Material.MACE, 1, Enchantment.DENSITY, 5, Enchantment.WIND_BURST, 1, U, 3);
                c[2] = it(Material.WIND_CHARGE, 64);
                c[3] = it(Material.ENDER_PEARL, 16);
                c[4] = it(Material.GOLDEN_APPLE, 64);
                c[6] = it(Material.MACE, 1, Enchantment.BREACH, 4, U, 3);
                c[7] = it(Material.TOTEM_OF_UNDYING, 1);
                c[8] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[9] = it(Material.SHIELD, 1, U, 3);
                c[10] = it(Material.WIND_CHARGE, 64);
                for (int i = 18; i <= 22; i++) c[i] = it(Material.TOTEM_OF_UNDYING, 1);
                c[OFFHAND] = it(Material.TOTEM_OF_UNDYING, 1);
            }
        }
        for (int i = 0; i < c.length; i++) if (c[i] != null) tagSlot(c[i], i);
        return c;
    }

    /** Short lines for menus: the main items. */
    List<String> summary() {
        List<String> out = new ArrayList<>();
        ItemStack[] c = contents();
        for (int i = 0; i < 9; i++) if (c[i] != null) out.add("&8• &f" + name(c[i]));
        int rest = 0;
        for (int i = 9; i < 36; i++) if (c[i] != null) rest++;
        if (rest > 0) out.add("&8• &7+" + rest + " more stacks");
        return out;
    }

    static String name(ItemStack it) {
        String n = it.getType().name().toLowerCase().replace('_', ' ');
        n = Character.toUpperCase(n.charAt(0)) + n.substring(1);
        return (it.getAmount() > 1 ? it.getAmount() + "x " : "") + n;
    }

    // ------------------------------------------------------------ item helpers

    private static ItemStack it(Material m, int amount, Object... enchants) {
        return Items.kit(m, amount, enchants);
    }

    private static ItemStack potion(PotionType type) {
        ItemStack it = Items.kit(Material.SPLASH_POTION, 1);
        PotionMeta meta = (PotionMeta) it.getItemMeta();
        meta.setBasePotionType(type);
        it.setItemMeta(meta);
        return it;
    }

    private static void tagSlot(ItemStack it, int slot) {
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(Items.KSLOT, PersistentDataType.INTEGER, slot);
        it.setItemMeta(meta);
    }

    static int kslot(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return -1;
        Integer v = it.getItemMeta().getPersistentDataContainer().get(Items.KSLOT, PersistentDataType.INTEGER);
        return v == null ? -1 : v;
    }
}
