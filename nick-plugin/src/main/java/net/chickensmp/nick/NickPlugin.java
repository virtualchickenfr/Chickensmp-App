package net.chickensmp.nick;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

public final class NickPlugin extends JavaPlugin implements Listener {

    static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&').hexCharacter('#').hexColors().build();
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+");
    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");
    private static final Pattern CODE = Pattern.compile("(?i)&(#[0-9a-f]{6}|[0-9a-fk-or])");

    final Map<UUID, Nick> nicks = new HashMap<>();
    private File dataFile;
    Menu menu;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "nicks.yml");
        load();
        menu = new Menu(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(menu, this);
        NickCommand cmd = new NickCommand(this);
        Objects.requireNonNull(getCommand("nick")).setExecutor(cmd);
        Objects.requireNonNull(getCommand("nick")).setTabCompleter(cmd);
        Objects.requireNonNull(getCommand("realname")).setExecutor(cmd);
        Objects.requireNonNull(getCommand("realname")).setTabCompleter(cmd);
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new Papi(this).register();
            getLogger().info("PlaceholderAPI: %chickennick_name% registered.");
        }
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
        getLogger().info("ChickenSMPNick ready (" + nicks.size() + " saved).");
    }

    // ---------- data ----------

    private void load() {
        nicks.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        for (String k : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(k);
            if (s == null) continue;
            try {
                Nick n = new Nick(UUID.fromString(k), s.getString("real", "?"));
                n.plain = s.getString("nick");
                n.mode = Nick.Mode.valueOf(s.getString("mode", "NONE"));
                n.a = s.getString("a");
                n.b = s.getString("b");
                n.raw = s.getString("raw");
                n.bold = s.getBoolean("bold");
                n.italic = s.getBoolean("italic");
                n.changed = s.getLong("changed");
                nicks.put(n.uuid, n);
            } catch (Exception e) {
                getLogger().warning("Bad entry " + k + ": " + e.getMessage());
            }
        }
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Nick n : nicks.values()) {
            if (!n.active() && n.changed == 0) continue;
            String k = n.uuid.toString();
            y.set(k + ".real", n.real);
            y.set(k + ".nick", n.plain);
            y.set(k + ".mode", n.mode.name());
            y.set(k + ".a", n.a);
            y.set(k + ".b", n.b);
            y.set(k + ".raw", n.raw);
            y.set(k + ".bold", n.bold);
            y.set(k + ".italic", n.italic);
            y.set(k + ".changed", n.changed);
        }
        try {
            File tmp = new File(getDataFolder(), "nicks.yml.tmp");
            y.save(tmp);
            if (!tmp.renameTo(dataFile)) { y.save(dataFile); tmp.delete(); }
        } catch (IOException e) {
            getLogger().warning("Could not save nicks.yml: " + e.getMessage());
        }
    }

    Nick of(Player p) {
        Nick n = nicks.computeIfAbsent(p.getUniqueId(), u -> new Nick(u, p.getName()));
        n.real = p.getName();
        return n;
    }

    Nick get(UUID u) { return nicks.get(u); }

    // ---------- display ----------

    String marker() { return getConfig().getString("marker", ""); }

    /** Legacy text for placeholders (marker + styled nick), or the real name. */
    String legacyName(Player p) {
        Nick n = nicks.get(p.getUniqueId());
        if (n == null || !n.active()) return p.getName();
        return (n.plain != null ? marker() : "") + n.legacy();
    }

    Component component(Nick n) {
        return LEGACY.deserialize((n.plain != null ? marker() : "") + n.legacy());
    }

    void apply(Player p) {
        Nick n = nicks.get(p.getUniqueId());
        if (n == null || !n.active()) p.displayName(null);
        else p.displayName(component(n));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Nick n = nicks.get(p.getUniqueId());
        if (n != null && !p.getName().equals(n.real)) { n.real = p.getName(); save(); }
        apply(p);
    }

    /** Swap the sender's real name in the finished chat line for the nickname. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Nick n = nicks.get(p.getUniqueId());
        if (n == null || !n.active()) return;
        final String real = p.getName();
        Component nick = component(n);
        if (getConfig().getBoolean("chat-hover", true) && n.plain != null)
            nick = nick.hoverEvent(HoverEvent.showText(LEGACY.deserialize("&7Real name: &#FCE300" + real)));
        final Component replacement = nick;
        final TextReplacementConfig cfg = TextReplacementConfig.builder()
                .matchLiteral(real).once().replacement(replacement).build();
        final io.papermc.paper.chat.ChatRenderer inner = e.renderer();
        e.renderer((source, displayName, message, viewer) ->
                inner.render(source, displayName, message, viewer).replaceText(cfg));
    }

    // ---------- rules ----------

    String prefix() { return getConfig().getString("prefix", "&#00A4FC&lNICK &r&7» &f"); }

    void msg(CommandSender s, String text) { s.sendMessage(LEGACY.deserialize(prefix() + text)); }

    static String strip(String s) { return CODE.matcher(s).replaceAll(""); }

    static boolean validHex(String s) { return s != null && HEX.matcher(s).matches(); }

    /** null = ok, otherwise the reason (with colour codes). */
    String check(Player p, String input, boolean bypass) {
        String plain = strip(input);
        int min = getConfig().getInt("min-length", 3), max = getConfig().getInt("max-length", 16);
        if (plain.length() < min || plain.length() > max)
            return "&#FC0000Nicknames must be &#FCE300" + min + "-" + max + " &#FC0000characters.";
        if (!NAME.matcher(plain).matches())
            return "&#FC0000Only letters, numbers and &#FCE300_ &#FC0000are allowed.";
        if (!plain.equals(input)) {
            boolean hex = input.matches("(?s).*&#[0-9A-Fa-f]{6}.*"), color = input.matches("(?is).*&[0-9a-f].*");
            boolean fmt = input.matches("(?is).*&[lmno].*");
            if (input.matches("(?is).*&k.*")) return "&#FC0000Magic text (&k) is not allowed.";
            if ((hex || color) && !p.hasPermission("chickensmp.nick.color"))
                return "&#FC0000Colours need the &#00FC00&lTITAN &#FC0000rank or higher.";
            if (fmt && !p.hasPermission("chickensmp.nick.format"))
                return "&#FC0000Bold / italic need the &#F97603&lIMMORTAL &#FC0000rank.";
        }
        if (bypass) return null;
        String low = plain.toLowerCase(Locale.ROOT);
        String norm = low.replace("_", "").replace('0', 'o').replace('1', 'i').replace('3', 'e')
                .replace('4', 'a').replace('5', 's').replace('7', 't').replace('$', 's');
        for (String w : getConfig().getStringList("blocked-words"))
            if (!w.isBlank() && norm.contains(w.toLowerCase(Locale.ROOT)))
                return "&#FC0000That nickname is not allowed.";
        if (low.equals(p.getName().toLowerCase(Locale.ROOT))) return null;
        for (Player o : Bukkit.getOnlinePlayers())
            if (o != p && o.getName().equalsIgnoreCase(plain))
                return "&#FC0000That is another player's name.";
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(plain);
        if (off != null && !off.getUniqueId().equals(p.getUniqueId()))
            return "&#FC0000That is another player's name.";
        for (Nick n : nicks.values())
            if (!n.uuid.equals(p.getUniqueId()) && n.plain != null && n.plain.equalsIgnoreCase(plain))
                return "&#FC0000Someone else already uses that nickname.";
        return null;
    }

    long cooldownLeft(Player p) {
        if (p.hasPermission("chickensmp.nick.bypass")) return 0;
        Nick n = nicks.get(p.getUniqueId());
        if (n == null) return 0;
        long left = n.changed + getConfig().getLong("cooldown-seconds", 300) * 1000L - System.currentTimeMillis();
        return Math.max(0, left);
    }

    /** Sets the name part; typed colour codes become a CUSTOM style. */
    void setName(Player p, String input) {
        Nick n = of(p);
        String plain = strip(input);
        n.plain = plain.equals(p.getName()) ? null : plain;
        if (!plain.equals(input)) {
            n.mode = Nick.Mode.CUSTOM;
            n.raw = input;
            n.bold = false;
            n.italic = false;
        } else if (n.mode == Nick.Mode.CUSTOM) {
            n.mode = Nick.Mode.NONE;
            n.raw = null;
        }
        n.changed = System.currentTimeMillis();
        save();
        apply(p);
    }

    void reset(UUID u) {
        Nick n = nicks.remove(u);
        if (n != null) {
            Nick keep = new Nick(u, n.real);
            keep.changed = n.changed;
            nicks.put(u, keep);
        }
        save();
        Player p = Bukkit.getPlayer(u);
        if (p != null) apply(p);
    }

    List<Nick> findByNick(String q) {
        String low = strip(q).toLowerCase(Locale.ROOT);
        List<Nick> out = new ArrayList<>();
        for (Nick n : nicks.values())
            if (n.plain != null && n.plain.toLowerCase(Locale.ROOT).contains(low)) out.add(n);
        return out;
    }
}
