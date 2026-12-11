package net.chickensmp.nick;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/** /nick style menu: preview, colours, gradients, bold/italic, reset. */
final class Menu implements Listener {
    private static final int[] COLOR_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    private static final int[] GRAD_SLOTS = {28, 29, 30, 31, 32, 33, 34};
    private static final int PREVIEW = 4, INFO = 36, BOLD = 38, ITALIC = 39, CLEAR = 40, OFF = 42, CLOSE = 44;

    private final NickPlugin pl;

    Menu(NickPlugin pl) { this.pl = pl; }

    static final class Holder implements InventoryHolder {
        final Map<Integer, String> actions = new HashMap<>();
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    void open(Player p) {
        Holder h = new Holder();
        Inventory inv = Bukkit.createInventory(h, 45, NickPlugin.LEGACY.deserialize("&8ɴɪᴄᴋɴᴀᴍᴇ"));
        h.inv = inv;
        fill(p, h);
        p.openInventory(inv);
    }

    private void fill(Player p, Holder h) {
        Inventory inv = h.inv;
        inv.clear();
        h.actions.clear();
        ItemStack pane = item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        ItemStack corner = item(Material.LIGHT_BLUE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 45; i++) inv.setItem(i, pane);
        for (int i : new int[]{0, 8, 36, 44}) inv.setItem(i, corner);

        Nick n = pl.get(p.getUniqueId());
        boolean has = n != null && n.active();
        String shown = has ? pl.legacyName(p) : p.getName();
        inv.setItem(PREVIEW, item(Material.NAME_TAG, "&r" + shown, List.of(
                "&7How your name looks",
                "",
                "&#00A4FC&lInformation",
                "&f⚑ Real name: &#FCE300" + p.getName(),
                "&f⚑ Nickname: " + (n != null && n.plain != null ? "&#FCE300" + n.plain : "&7none"),
                "",
                "&fSet a name with &#FCE300/nick <name>")));

        boolean color = p.hasPermission("chickensmp.nick.color");
        boolean grad = p.hasPermission("chickensmp.nick.gradient");
        boolean fmt = p.hasPermission("chickensmp.nick.format");
        String base = n != null ? n.shown() : p.getName();

        ConfigurationSection cs = pl.getConfig().getConfigurationSection("colors");
        int i = 0;
        if (cs != null) for (String id : cs.getKeys(false)) {
            if (i >= COLOR_SLOTS.length) break;
            String hex = cs.getString(id + ".hex", "#FFFFFF");
            if (!NickPlugin.validHex(hex)) continue;
            boolean sel = n != null && n.mode == Nick.Mode.SOLID && hex.equalsIgnoreCase(n.a);
            List<String> lore = new ArrayList<>();
            lore.add("&7Colour");
            lore.add("");
            lore.add("&fPreview: &" + hex + base);
            lore.add("");
            lore.add(color ? (sel ? "&#00FC00✔ Selected" : "&" + hex + "&l▶ &n&lCLICK&r &" + hex + "&lto use")
                    : "&#FC0000✖ Needs &#00FC00&lTITAN &#FC0000or higher");
            ItemStack it = item(mat(cs.getString(id + ".item"), Material.WHITE_DYE),
                    "&" + hex + "&l" + cs.getString(id + ".name", id).toUpperCase(Locale.ROOT), lore);
            if (sel) glow(it);
            inv.setItem(COLOR_SLOTS[i], it);
            h.actions.put(COLOR_SLOTS[i], color ? "color:" + hex : "locked:color");
            i++;
        }

        ConfigurationSection gs = pl.getConfig().getConfigurationSection("gradients");
        i = 0;
        if (gs != null) for (String id : gs.getKeys(false)) {
            if (i >= GRAD_SLOTS.length) break;
            String a = gs.getString(id + ".from"), b = gs.getString(id + ".to");
            if (!NickPlugin.validHex(a) || !NickPlugin.validHex(b)) continue;
            boolean sel = n != null && n.mode == Nick.Mode.GRADIENT && a.equalsIgnoreCase(n.a) && b.equalsIgnoreCase(n.b);
            Nick demo = new Nick(p.getUniqueId(), p.getName());
            demo.plain = base; demo.mode = Nick.Mode.GRADIENT; demo.a = a; demo.b = b;
            Nick title = new Nick(p.getUniqueId(), p.getName());
            title.plain = gs.getString(id + ".name", id).toUpperCase(Locale.ROOT);
            title.mode = Nick.Mode.GRADIENT; title.a = a; title.b = b; title.bold = true;
            List<String> lore = new ArrayList<>();
            lore.add("&7Gradient");
            lore.add("");
            lore.add("&fPreview: " + demo.legacy());
            lore.add("");
            lore.add(grad ? (sel ? "&#00FC00✔ Selected" : "&" + a + "&l▶ &n&lCLICK&r &" + a + "&lto use")
                    : "&#FC0000✖ Needs &#A303F9&lMYTHIC &#FC0000or higher");
            ItemStack it = item(mat(gs.getString(id + ".item"), Material.WHITE_STAINED_GLASS), title.legacy(), lore);
            if (sel) glow(it);
            inv.setItem(GRAD_SLOTS[i], it);
            h.actions.put(GRAD_SLOTS[i], grad ? "grad:" + a + ":" + b : "locked:gradient");
            i++;
        }

        boolean bold = n != null && n.bold, italic = n != null && n.italic;
        inv.setItem(BOLD, toggle(Material.ANVIL, "&f&lBOLD", bold, fmt));
        h.actions.put(BOLD, fmt ? "bold" : "locked:format");
        inv.setItem(ITALIC, toggle(Material.FEATHER, "&f&oITALIC", italic, fmt));
        h.actions.put(ITALIC, fmt ? "italic" : "locked:format");

        inv.setItem(CLEAR, item(Material.WATER_BUCKET, "&#1EB8E9&lCLEAR STYLE", List.of(
                "&7Keep the name, remove colours", "", "&#1EB8E9&l▶ &n&lCLICK&r &#1EB8E9&lto clear")));
        h.actions.put(CLEAR, "clear");
        inv.setItem(OFF, item(Material.BARRIER, "&#FC0000&lREMOVE NICKNAME", List.of(
                "&7Go back to &#FCE300" + p.getName(), "", "&#FC0000&l▶ &n&lCLICK&r &#FC0000&lto remove")));
        h.actions.put(OFF, "off");
        inv.setItem(INFO, item(Material.WRITABLE_BOOK, "&#FCE300&lHOW IT WORKS", List.of(
                "&7Nicknames",
                "",
                "&f⚑ &#FCE300/nick <name> &fsets a name",
                "&f⚑ &#FCE300/nick off &fremoves it",
                "&f⚑ &#FCE300/realname <nick> &fshows who it is",
                "",
                "&#00A4FC&lHero&7: name   &#00FC00&lTitan&7: colours",
                "&#A303F9&lMythic&7: gradients   &#F97603&lImmortal&7: bold")));
        inv.setItem(CLOSE, item(Material.OAK_DOOR, "&#FC0000&lCLOSE", List.of()));
        h.actions.put(CLOSE, "close");
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        String act = h.actions.get(e.getRawSlot());
        if (act == null) return;
        if (act.equals("close")) { p.closeInventory(); return; }
        if (act.startsWith("locked:")) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
            return;
        }
        Nick n = pl.of(p);
        switch (act.split(":")[0]) {
            case "color" -> { n.mode = Nick.Mode.SOLID; n.a = act.substring(6); n.b = null; n.raw = null; }
            case "grad" -> { String[] x = act.split(":"); n.mode = Nick.Mode.GRADIENT; n.a = x[1]; n.b = x[2]; n.raw = null; }
            case "bold" -> { unCustom(n); n.bold = !n.bold; }
            case "italic" -> { unCustom(n); n.italic = !n.italic; }
            case "clear" -> { n.mode = Nick.Mode.NONE; n.a = n.b = n.raw = null; n.bold = n.italic = false; }
            case "off" -> {
                pl.reset(p.getUniqueId());
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.8f);
                pl.msg(p, "Nickname removed. You are &#FCE300" + p.getName() + " &fagain.");
                fill(p, h);
                return;
            }
            default -> { return; }
        }
        pl.save();
        pl.apply(p);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
        fill(p, h);
    }

    /** A typed custom style can't be combined with menu toggles; start from its plain colour-less form. */
    private static void unCustom(Nick n) {
        if (n.mode == Nick.Mode.CUSTOM) { n.mode = Nick.Mode.NONE; n.raw = null; }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private static Material mat(String name, Material def) {
        Material m = name == null ? null : Material.matchMaterial(name);
        return m == null ? def : m;
    }

    private static ItemStack toggle(Material m, String name, boolean on, boolean allowed) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Style");
        lore.add("");
        lore.add("&fStatus: " + (on ? "&#00FC00ON" : "&#FC0000OFF"));
        lore.add("");
        lore.add(allowed ? "&#FCE300&l▶ &n&lCLICK&r &#FCE300&lto toggle" : "&#FC0000✖ Needs &#F97603&lIMMORTAL");
        ItemStack it = item(m, name, lore);
        if (on) glow(it);
        return it;
    }

    private static void glow(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        m.setEnchantmentGlintOverride(true);
        it.setItemMeta(m);
    }

    static ItemStack item(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(NickPlugin.LEGACY.deserialize(name).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(NickPlugin.LEGACY.deserialize(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }
}
