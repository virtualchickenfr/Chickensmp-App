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
    SWORD("sword", "Sword", Material.DIAMOND_SWORD, Text.BLUE, "Diamond armour and a", "diamond sword. Pure skill."),
    AXE("axe", "Axe", Material.DIAMOND_AXE, Text.BLUE, "Diamond gear, shield,", "axe, bow and crossbow."),
    UHC("uhc", "UHC", Material.LAVA_BUCKET, Text.ORANGE, "Diamond gear, buckets, blocks,", "cobwebs, golden apples and heads."),
    CRYSTAL("crystal", "Vanilla (Crystal)", Material.END_CRYSTAL, Text.PURPLE, "Netherite gear, crystals,", "anchors, pearls and totems."),
    SMP("smp", "SMP", Material.NETHERITE_CHESTPLATE, Text.GREEN, "Netherite gear, shield,", "pearls, gapples and potions."),
    POT("pot", "Pot", Material.SPLASH_POTION, Text.RED, "Diamond gear and a full", "inventory of healing potions."),
    NETH_OP("nethop", "Netherite OP", Material.NETHERITE_SWORD, Text.PINK, "Netherite gear, healing,", "strength, speed and totems."),
    MACE("mace", "Mace", Material.MACE, Text.YELLOW, "Netherite gear, maces, elytra,", "wind charges and pearls."),
    SPEAR_MACE("spearmace", "Spear Mace", Material.NETHERITE_SPEAR, Text.YELLOW, "Netherite spear, mace,", "wind charges and totems.");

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
        // Same items and default order as the PvP Club (mcpvp.club) kits.
        Enchantment M = Enchantment.MENDING;
        PotionType STR = PotionType.STRONG_STRENGTH, SPD = PotionType.STRONG_SWIFTNESS, HEAL = PotionType.STRONG_HEALING;
        switch (this) {
            case SWORD -> {
                diamondArmor(c);
                c[0] = it(Material.DIAMOND_SWORD, 1, S, 5, U, 3);
            }
            case AXE -> {
                diamondArmor(c);
                c[0] = it(Material.DIAMOND_SWORD, 1, S, 5, U, 3);
                c[1] = it(Material.DIAMOND_AXE, 1, S, 5, U, 3);
                c[2] = it(Material.BOW, 1, Enchantment.POWER, 5, U, 3);
                c[3] = it(Material.CROSSBOW, 1, Enchantment.QUICK_CHARGE, 3, U, 3);
                c[8] = it(Material.ARROW, 6);
                c[OFFHAND] = it(Material.SHIELD, 1, U, 3);
            }
            case UHC -> {
                c[HELMET] = it(Material.DIAMOND_HELMET, 1, P, 3, U, 3);
                c[CHEST] = it(Material.DIAMOND_CHESTPLATE, 1, P, 2, U, 3);
                c[LEGS] = it(Material.DIAMOND_LEGGINGS, 1, P, 3, U, 3);
                c[BOOTS] = it(Material.DIAMOND_BOOTS, 1, P, 2, U, 3);
                c[0] = it(Material.DIAMOND_SWORD, 1, S, 4, U, 3);
                c[1] = it(Material.DIAMOND_AXE, 1, S, 1, Enchantment.EFFICIENCY, 3, U, 3);
                c[2] = it(Material.GOLDEN_APPLE, 8);
                c[3] = goldenHead(2);
                c[4] = it(Material.OAK_PLANKS, 64);
                c[5] = it(Material.WATER_BUCKET, 1);
                c[6] = it(Material.LAVA_BUCKET, 1);
                c[7] = it(Material.CROSSBOW, 1, Enchantment.PIERCING, 1, U, 3);
                c[8] = it(Material.COBWEB, 8);
                c[12] = it(Material.WATER_BUCKET, 1);
                c[13] = it(Material.WATER_BUCKET, 1);
                c[14] = it(Material.WATER_BUCKET, 1);
                c[17] = it(Material.ARROW, 10);
                c[22] = it(Material.LAVA_BUCKET, 1);
                c[26] = it(Material.BOW, 1, Enchantment.POWER, 1, U, 3);
                c[31] = it(Material.DIAMOND_PICKAXE, 1, Enchantment.EFFICIENCY, 3, U, 3);
                c[35] = it(Material.OAK_PLANKS, 64);
                c[OFFHAND] = it(Material.SHIELD, 1, U, 3);
            }
            case CRYSTAL -> {
                c[HELMET] = it(Material.NETHERITE_HELMET, 1, P, 4, U, 3, M, 1);
                c[CHEST] = it(Material.NETHERITE_CHESTPLATE, 1, P, 4, U, 3, M, 1);
                c[LEGS] = it(Material.NETHERITE_LEGGINGS, 1, Enchantment.BLAST_PROTECTION, 4, U, 3, M, 1);
                c[BOOTS] = it(Material.NETHERITE_BOOTS, 1, P, 4, Enchantment.FEATHER_FALLING, 4, U, 3, M, 1);
                c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, Enchantment.KNOCKBACK, 1, U, 3, M, 1);
                c[1] = it(Material.ENDER_PEARL, 16);
                c[2] = it(Material.GOLDEN_APPLE, 64);
                c[3] = it(Material.OBSIDIAN, 64);
                c[4] = it(Material.END_CRYSTAL, 64);
                c[5] = it(Material.RESPAWN_ANCHOR, 64);
                c[6] = it(Material.GLOWSTONE, 64);
                c[7] = it(Material.CROSSBOW, 1, Enchantment.QUICK_CHARGE, 3, U, 3);
                c[8] = it(Material.TOTEM_OF_UNDYING, 1);
                for (int r = 0; r < 3; r++) { c[9 + r * 9] = it(Material.ENDER_PEARL, 16); c[10 + r * 9] = it(Material.ENDER_PEARL, 16); }
                for (int i = 11; i <= 16; i++) { c[i] = it(Material.TOTEM_OF_UNDYING, 1); c[i + 9] = it(Material.TOTEM_OF_UNDYING, 1); }
                c[17] = it(Material.NETHERITE_AXE, 1, S, 5, U, 3);
                c[26] = it(Material.NETHERITE_PICKAXE, 1, Enchantment.EFFICIENCY, 5, U, 3);
                c[29] = it(Material.GOLDEN_APPLE, 64);
                c[30] = it(Material.OBSIDIAN, 64);
                c[31] = it(Material.END_CRYSTAL, 64);
                c[32] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[33] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[34] = it(Material.ARROW, 64);
                c[35] = it(Material.SHIELD, 1, U, 3);
                c[OFFHAND] = it(Material.TOTEM_OF_UNDYING, 1);
            }
            case SMP -> {
                netheriteArmor(c);
                c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3, M, 1);
                c[1] = it(Material.ENDER_PEARL, 16);
                c[2] = it(Material.GOLDEN_APPLE, 64);
                c[3] = it(Material.NETHERITE_AXE, 1, S, 5, U, 3, M, 1);
                c[4] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[5] = potion(STR);
                c[6] = potion(SPD);
                c[7] = potion(PotionType.LONG_FIRE_RESISTANCE);
                c[8] = it(Material.TOTEM_OF_UNDYING, 1);
                for (int i = 9; i <= 17; i++) { c[i] = potion(STR); c[i + 9] = potion(SPD); }
                c[27] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3, M, 1);
                c[28] = it(Material.ENDER_PEARL, 16);
                c[29] = it(Material.GOLDEN_APPLE, 64);
                c[30] = potion(STR);
                c[31] = potion(STR);
                c[32] = potion(SPD);
                c[33] = potion(SPD);
                c[34] = potion(PotionType.LONG_FIRE_RESISTANCE);
                c[35] = it(Material.TOTEM_OF_UNDYING, 1);
                c[OFFHAND] = it(Material.SHIELD, 1, U, 3);
            }
            case POT -> {
                diamondArmor(c);
                c[0] = it(Material.DIAMOND_SWORD, 1, S, 5, U, 3);
                for (int i = 1; i <= 8; i++) c[i] = potion(HEAL);
                for (int r = 0; r < 3; r++) for (int k = 0; k < 9; k++) c[9 + r * 9 + k] = potion(k == 6 ? SPD : HEAL);
                c[OFFHAND] = it(Material.COOKED_BEEF, 5);
            }
            case NETH_OP -> {
                netheriteArmor(c);
                c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3, M, 1);
                for (int i = 1; i <= 5; i++) c[i] = potion(HEAL);
                c[6] = potion(STR);
                c[7] = potion(SPD);
                c[8] = it(Material.TOTEM_OF_UNDYING, 1);
                for (int i = 9; i <= 12; i++) { c[i] = potion(HEAL); c[i + 9] = potion(HEAL); }
                for (int i = 13; i <= 17; i++) { c[i] = potion(STR); c[i + 9] = potion(SPD); }
                for (int i = 27; i <= 31; i++) c[i] = potion(HEAL);
                c[32] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[33] = it(Material.EXPERIENCE_BOTTLE, 64);
                c[34] = it(Material.TOTEM_OF_UNDYING, 1);
                c[35] = it(Material.TOTEM_OF_UNDYING, 1);
                c[OFFHAND] = it(Material.GOLDEN_APPLE, 64);
            }
            case MACE -> {
                netheriteArmor(c);
                c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3, M, 1);
                c[1] = it(Material.WIND_CHARGE, 64);
                c[2] = it(Material.ELYTRA, 1, U, 3, M, 1);
                c[3] = it(Material.NETHERITE_AXE, 1, S, 5, U, 3, M, 1);
                c[4] = it(Material.MACE, 1, Enchantment.DENSITY, 5, Enchantment.WIND_BURST, 1, U, 3, M, 1);
                c[5] = it(Material.MACE, 1, Enchantment.BREACH, 4, U, 3, M, 1);
                c[6] = it(Material.ENDER_PEARL, 16);
                c[7] = it(Material.SHIELD, 1, U, 3);
                c[8] = it(Material.GOLDEN_APPLE, 64);
                c[9] = it(Material.WIND_CHARGE, 64);
                for (int i = 10; i <= 16; i++) c[i] = potion(STR);
                c[18] = it(Material.ENDER_PEARL, 16);
                for (int i = 19; i <= 25; i++) c[i] = potion(SPD);
                c[26] = it(Material.GOLDEN_APPLE, 64);
                c[27] = it(Material.ENDER_PEARL, 16);
                for (int i = 28; i <= 34; i++) c[i] = potion(i <= 31 ? STR : SPD);
                c[35] = it(Material.TOTEM_OF_UNDYING, 1);
                c[OFFHAND] = it(Material.TOTEM_OF_UNDYING, 1);
            }
            case SPEAR_MACE -> {
                netheriteArmor(c);
                c[0] = it(Material.NETHERITE_SWORD, 1, S, 5, U, 3, M, 1);
                c[1] = it(Material.NETHERITE_AXE, 1, S, 5, U, 3, M, 1);
                c[2] = it(Material.NETHERITE_SPEAR, 1, Enchantment.LUNGE, 3, S, 5, U, 3, M, 1);
                c[3] = it(Material.MACE, 1, Enchantment.DENSITY, 5, Enchantment.WIND_BURST, 1, U, 3, M, 1);
                c[4] = it(Material.COOKED_BEEF, 64);
                c[5] = it(Material.GOLDEN_APPLE, 64);
                c[6] = it(Material.ENDER_PEARL, 16);
                c[7] = it(Material.WIND_CHARGE, 64);
                c[8] = it(Material.SHIELD, 1, U, 3);
                for (int i = 9; i <= 14; i++) c[i] = potion(STR);
                c[15] = it(Material.ENDER_PEARL, 16);
                c[16] = it(Material.TOTEM_OF_UNDYING, 1);
                c[17] = potion(STR);
                for (int i = 18; i <= 23; i++) c[i] = potion(i <= 20 ? STR : SPD);
                c[24] = it(Material.ENDER_PEARL, 16);
                c[25] = it(Material.WIND_CHARGE, 64);
                c[26] = potion(SPD);
                for (int i = 27; i <= 32; i++) c[i] = potion(SPD);
                c[33] = it(Material.ENDER_PEARL, 16);
                c[34] = it(Material.WIND_CHARGE, 64);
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

    private static void diamondArmor(ItemStack[] c) {
        Enchantment P = Enchantment.PROTECTION, U = Enchantment.UNBREAKING;
        c[HELMET] = it(Material.DIAMOND_HELMET, 1, P, 4, U, 3);
        c[CHEST] = it(Material.DIAMOND_CHESTPLATE, 1, P, 4, U, 3);
        c[LEGS] = it(Material.DIAMOND_LEGGINGS, 1, P, 4, U, 3);
        c[BOOTS] = it(Material.DIAMOND_BOOTS, 1, P, 4, U, 3);
    }

    private static void netheriteArmor(ItemStack[] c) {
        Enchantment P = Enchantment.PROTECTION, U = Enchantment.UNBREAKING, M = Enchantment.MENDING;
        c[HELMET] = it(Material.NETHERITE_HELMET, 1, P, 4, U, 3, M, 1);
        c[CHEST] = it(Material.NETHERITE_CHESTPLATE, 1, P, 4, U, 3, M, 1);
        c[LEGS] = it(Material.NETHERITE_LEGGINGS, 1, P, 4, U, 3, M, 1);
        c[BOOTS] = it(Material.NETHERITE_BOOTS, 1, P, 4, Enchantment.FEATHER_FALLING, 4, U, 3, M, 1);
    }

    /** UHC golden head: a golden apple that heals more (see Guard). */
    static final String HEAD_NAME = "Golden Head";

    private static ItemStack goldenHead(int n) {
        ItemStack it = Items.kit(Material.GOLDEN_APPLE, n);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.c("&#FCE300&l" + HEAD_NAME).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    static boolean isGoldenHead(ItemStack it) {
        return it != null && it.getType() == Material.GOLDEN_APPLE && it.hasItemMeta() && it.getItemMeta().hasEnchantmentGlintOverride();
    }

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
