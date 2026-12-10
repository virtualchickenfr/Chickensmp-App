package net.chickensmp.acplus;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Players only see the commands they can actually use (chat suggestions / tab list of commands).
 * Bukkit already hides commands whose permission the player lacks; this also hides
 * plugin:command duplicates and commands from the hide list (commands without a permission
 * node that only staff can really use). Players with the bypass permission see everything.
 */
public final class CommandFilter implements Listener, CommandExecutor {
    private final SusPlugin plugin;
    private boolean enabled, hideNamespaced;
    private String bypass;
    private final Set<String> hide = new HashSet<>();
    private final Set<String> keep = new HashSet<>();
    private final Set<String> block = new HashSet<>();
    private final Set<String> staffOnly = new HashSet<>();
    private String staffPerm = "chickensmp.app.codeonly";
    private String blockMsg;

    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer LEGACY =
        net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('&').hexCharacter('#').hexColors().build();
    static net.kyori.adventure.text.Component msg(String s) { return LEGACY.deserialize(s); }

    public CommandFilter(SusPlugin plugin) { this.plugin = plugin; load(); }

    public void load() {
        var c = plugin.getConfig();
        enabled = c.getBoolean("command-filter.enabled", true);
        hideNamespaced = c.getBoolean("command-filter.hide-namespaced", true);
        bypass = c.getString("command-filter.bypass-permission", "chickensmp.acplus.commands.all");
        hide.clear();
        for (String s : c.getStringList("command-filter.hide")) hide.add(s.toLowerCase(Locale.ROOT));
        block.clear();
        for (String b : c.getStringList("command-filter.block")) block.add(b.toLowerCase(Locale.ROOT));
        blockMsg = c.getString("command-filter.block-message", "&#FC0000Unknown command. &fType &#FCE300/help &ffor help.");
        keep.clear();
        for (String s : c.getStringList("command-filter.always-show")) keep.add(s.toLowerCase(Locale.ROOT));
        staffOnly.clear();
        for (String s : c.getStringList("command-filter.staff-only")) staffOnly.add(s.toLowerCase(Locale.ROOT));
        staffPerm = c.getString("command-filter.staff-permission", "chickensmp.app.codeonly");
    }

    boolean hidden(String label, Player p) {
        String l = label.toLowerCase(Locale.ROOT);
        String base = l.contains(":") ? l.substring(l.indexOf(':') + 1) : l;
        if (hideNamespaced && l.contains(":")) return true;
        if (keep.contains(base)) return false;
        if (hide.contains(base) || block.contains(base)) return true;
        if (staffOnly.contains(base) && !p.hasPermission(staffPerm)) return true;
        Command cmd = Bukkit.getCommandMap().getCommand(l);
        return cmd != null && !cmd.testPermissionSilent(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSend(PlayerCommandSendEvent e) {
        if (!enabled || e.getPlayer().hasPermission(bypass)) return;
        Player p = e.getPlayer();
        e.getCommands().removeIf(l -> hidden(l, p));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRun(org.bukkit.event.player.PlayerCommandPreprocessEvent e) {
        if (!enabled || block.isEmpty() || e.getPlayer().hasPermission(bypass)) return;
        String l = e.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (l.contains(":")) l = l.substring(l.indexOf(':') + 1);
        if (block.contains(l)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(msg(blockMsg));
        }
    }

    /** Refresh everyone's command list (after reload / rank changes). */
    public void refreshAll() { for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands(); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "reload" -> {
                plugin.reloadConfig(); load(); refreshAll();
                s.sendMessage(msg("&#00A4FC&lCOMMANDS &r&7» &fFilter reloaded, &#FCE300" + hide.size() + " &fhidden commands."));
            }
            case "dump" -> {
                String group = a.length > 1 ? a[1] : "default";
                File f = new File(plugin.getDataFolder(), "commands-" + group + ".txt");
                try {
                    Files.writeString(f.toPath(), dump(group), StandardCharsets.UTF_8);
                    s.sendMessage(msg("&#00A4FC&lCOMMANDS &r&7» &fWritten to &#FCE300" + f.getPath()));
                } catch (IOException ex) {
                    s.sendMessage("Could not write: " + ex.getMessage());
                }
            }
            case "test" -> {
                Player p = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (p == null) { s.sendMessage("Player not online."); return true; }
                TreeSet<String> seen = new TreeSet<>();
                for (String l : Bukkit.getCommandMap().getKnownCommands().keySet()) {
                    Command c = Bukkit.getCommandMap().getCommand(l);
                    if (c != null && c.testPermissionSilent(p) && (p.hasPermission(bypass) || !hidden(l, p))) seen.add(l);
                }
                s.sendMessage(msg("&#00A4FC&lCOMMANDS &r&7» &f" + p.getName() + " sees &#FCE300" + seen.size() + "&f: &7" + String.join(", ", seen)));
            }
            default -> s.sendMessage(msg("&#00A4FC&lCOMMANDS &r&7» &f/cmdfilter reload | dump [group] | test <player>"));
        }
        return true;
    }

    /** One line per command: what a member of the LuckPerms group would see. */
    private String dump(String group) {
        Map<Command, TreeSet<String>> labels = new LinkedHashMap<>();
        for (var en : Bukkit.getCommandMap().getKnownCommands().entrySet())
            labels.computeIfAbsent(en.getValue(), k -> new TreeSet<>()).add(en.getKey());
        List<String> rows = new ArrayList<>();
        for (var en : labels.entrySet()) {
            Command c = en.getKey();
            String owner = c instanceof PluginIdentifiableCommand pc ? pc.getPlugin().getName() : "server";
            String perm = c.getPermission();
            String can = perm == null ? "NOPERM" : (groupHas(group, perm) ? "yes" : "no");
            List<String> visible = new ArrayList<>();
            for (String l : en.getValue()) if (!l.contains(":") && !hide.contains(l) && !block.contains(l) || keep.contains(l)) visible.add(l);
            rows.add(String.format("%-6s %-22s %-40s %s | perm=%s | hidden-by-filter=%s",
                can, owner, c.getName(), visible, perm, hide.contains(c.getName().toLowerCase(Locale.ROOT)) || block.contains(c.getName().toLowerCase(Locale.ROOT))));
        }
        Collections.sort(rows);
        return String.join("\n", rows) + "\n";
    }

    private boolean groupHas(String group, String perms) {
        for (String perm : perms.split(";")) if (groupHas1(group, perm.trim())) return true;
        return false;
    }

    private boolean groupHas1(String group, String perm) {
        try {
            var lp = net.luckperms.api.LuckPermsProvider.get();
            var g = lp.getGroupManager().getGroup(group);
            if (g != null) {
                var t = g.getCachedData().getPermissionData().checkPermission(perm);
                if (t != net.luckperms.api.util.Tristate.UNDEFINED) return t.asBoolean();
            }
        } catch (Throwable ignored) { }
        Permission p = Bukkit.getPluginManager().getPermission(perm);
        PermissionDefault d = p == null ? Permission.DEFAULT_PERMISSION : p.getDefault();
        return d == PermissionDefault.TRUE || d == PermissionDefault.NOT_OP;
    }
}
