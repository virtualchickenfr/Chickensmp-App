package net.chickensmp.events;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Each player's own sorting of every kit (plugins/ChickenSMPEvents/layouts/<uuid>.yml). Only slot numbers are stored, never items. */
final class Layouts {
    private final EventsPlugin plugin;
    private final File dir;

    Layouts(EventsPlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "layouts");
        dir.mkdirs();
    }

    /** Kits got new contents (PvP Club kits, v2), so older sortings are ignored. */
    private static String key(Kit kit) {
        return kit.id + "_v2";
    }

    private File file(UUID id) {
        return new File(dir, id + ".yml");
    }

    /** kit slot -> chosen slot */
    Map<Integer, Integer> get(UUID id, Kit kit) {
        Map<Integer, Integer> out = new HashMap<>();
        File f = file(id);
        if (!f.isFile()) return out;
        ConfigurationSection s = YamlConfiguration.loadConfiguration(f).getConfigurationSection(key(kit));
        if (s == null) return out;
        for (String k : s.getKeys(false)) {
            try {
                int from = Integer.parseInt(k), to = s.getInt(k, -1);
                if (from >= 0 && from <= 40 && to >= 0 && to <= 40) out.put(from, to);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /** Reads where the player put the kit items and saves it. Armour always stays on. */
    void capture(Player p, Kit kit) {
        PlayerInventory inv = p.getInventory();
        Map<Integer, Integer> map = new HashMap<>();
        for (int i = 0; i <= 40; i++) {
            if (i >= Kit.BOOTS && i <= Kit.HELMET) continue;
            ItemStack it = inv.getItem(i);
            if (!Items.isKit(it)) continue;
            int ks = Kit.kslot(it);
            if (ks < 0 || (ks >= Kit.BOOTS && ks <= Kit.HELMET) || map.containsKey(ks)) continue;
            map.put(ks, i);
        }
        if (map.isEmpty()) return;
        File f = file(p.getUniqueId());
        YamlConfiguration y = f.isFile() ? YamlConfiguration.loadConfiguration(f) : new YamlConfiguration();
        y.set(key(kit), null);
        for (Map.Entry<Integer, Integer> e : map.entrySet()) y.set(key(kit) + "." + e.getKey(), e.getValue());
        try {
            y.save(f);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save the kit layout of " + p.getName() + ": " + e.getMessage());
        }
    }

    /** Clears the inventory and gives the kit in the player's saved order. */
    void give(Player p, Kit kit) {
        ItemStack[] def = kit.contents();
        Map<Integer, Integer> lay = get(p.getUniqueId(), kit);
        ItemStack[] out = new ItemStack[41];
        java.util.Set<Integer> reserved = new java.util.HashSet<>(lay.values());
        java.util.List<Integer> later = new java.util.ArrayList<>();
        for (int ks = 0; ks <= 40; ks++) {
            if (def[ks] == null) continue;
            if (ks >= Kit.BOOTS && ks <= Kit.HELMET) { out[ks] = def[ks]; continue; }
            Integer to = lay.get(ks);
            if (to != null && (to < Kit.BOOTS || to == Kit.OFFHAND) && out[to] == null) out[to] = def[ks];
            else later.add(ks);
        }
        for (int ks : later) {
            int slot = out[ks] == null && !reserved.contains(ks) ? ks : -1;
            if (slot < 0) for (int i = 0; i < 36; i++) if (out[i] == null && !reserved.contains(i)) { slot = i; break; }
            if (slot < 0) for (int i = 0; i < 36; i++) if (out[i] == null) { slot = i; break; }
            if (slot >= 0) out[slot] = def[ks];
        }
        PlayerInventory inv = p.getInventory();
        p.setItemOnCursor(null);
        inv.clear();
        inv.setContents(out);
        inv.setHeldItemSlot(0);
        p.updateInventory();
    }
}
