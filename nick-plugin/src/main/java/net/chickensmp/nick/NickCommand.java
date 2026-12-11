package net.chickensmp.nick;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

final class NickCommand implements TabExecutor {
    private final NickPlugin pl;

    NickCommand(NickPlugin pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("realname")) return realname(s, a);

        if (a.length == 0) {
            if (s instanceof Player p) pl.menu.open(p);
            else pl.msg(s, "Usage: &#FCE300/nick <player> <name|off>");
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);

        if (sub.equals("reload") && a.length == 1 && s.hasPermission("chickensmp.nick.admin")) {
            pl.reloadConfig();
            for (Player p : Bukkit.getOnlinePlayers()) pl.apply(p);
            pl.msg(s, "Config reloaded.");
            return true;
        }
        if (sub.equals("list") && a.length == 1 && s.hasPermission("chickensmp.nick.others")) {
            List<Nick> list = new ArrayList<>();
            for (Nick n : pl.nicks.values()) if (n.plain != null) list.add(n);
            list.sort(Comparator.comparing(n -> n.real.toLowerCase(Locale.ROOT)));
            pl.msg(s, "&#FCE300" + list.size() + " &fnicknames:");
            for (Nick n : list)
                s.sendMessage(NickPlugin.LEGACY.deserialize("&7 • &f" + n.real + " &7→ &r" + n.legacy()));
            return true;
        }
        if (sub.equals("help") && a.length == 1) { help(s); return true; }

        // /nick <player> <name|off>  (staff)
        if (a.length == 2 && s.hasPermission("chickensmp.nick.others")) {
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t == null) {
                OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(a[0]);
                if (off != null && a[1].equalsIgnoreCase("off") && pl.get(off.getUniqueId()) != null) {
                    pl.reset(off.getUniqueId());
                    pl.msg(s, "Removed the nickname of &#FCE300" + off.getName() + "&f.");
                } else pl.msg(s, "&#FC0000That player is not online.");
                return true;
            }
            if (a[1].equalsIgnoreCase("off")) {
                pl.reset(t.getUniqueId());
                pl.msg(s, "Removed the nickname of &#FCE300" + t.getName() + "&f.");
                if (t != s) pl.msg(t, "Your nickname was removed by staff.");
                return true;
            }
            String why = pl.check(t, a[1], true);
            if (why != null) { pl.msg(s, why); return true; }
            pl.setName(t, a[1]);
            pl.msg(s, "Nickname of &#FCE300" + t.getName() + " &fis now &r" + pl.legacyName(t) + "&f.");
            if (t != s) pl.msg(t, "Staff set your nickname to &r" + pl.legacyName(t) + "&f.");
            return true;
        }

        if (!(s instanceof Player p)) { pl.msg(s, "Usage: &#FCE300/nick <player> <name|off>"); return true; }

        if (sub.equals("off") || sub.equals("reset") || sub.equals("remove")) {
            Nick n = pl.get(p.getUniqueId());
            if (n == null || !n.active()) { pl.msg(p, "You don't have a nickname."); return true; }
            pl.reset(p.getUniqueId());
            pl.msg(p, "Nickname removed. You are &#FCE300" + p.getName() + " &fagain.");
            return true;
        }
        if (a.length > 1) { help(p); return true; }

        long left = pl.cooldownLeft(p);
        if (left > 0) {
            pl.msg(p, "&#FC0000You can change your nickname again in &#FCE300" + time(left) + "&#FC0000.");
            return true;
        }
        String why = pl.check(p, a[0], p.hasPermission("chickensmp.nick.bypass"));
        if (why != null) { pl.msg(p, why); return true; }
        pl.setName(p, a[0]);
        pl.msg(p, "Your nickname is now &r" + pl.legacyName(p) + "&f. Style it with &#FCE300/nick&f.");
        return true;
    }

    private boolean realname(CommandSender s, String[] a) {
        if (a.length != 1) { pl.msg(s, "Usage: &#FCE300/realname <nick>"); return true; }
        List<Nick> hits = pl.findByNick(a[0]);
        if (hits.isEmpty()) { pl.msg(s, "&#FC0000Nobody has a nickname like &#FCE300" + a[0] + "&#FC0000."); return true; }
        hits.sort(Comparator.comparing(n -> Bukkit.getPlayer(n.uuid) == null));
        int shown = 0;
        for (Nick n : hits) {
            if (shown++ == 8) break;
            boolean on = Bukkit.getPlayer(n.uuid) != null;
            pl.msg(s, "&r" + n.legacy() + " &7is &#FCE300" + n.real + (on ? " &#00FC00●" : " &7(offline)"));
        }
        return true;
    }

    private void help(CommandSender s) {
        pl.msg(s, "&#FCE300/nick &f- open the style menu");
        pl.msg(s, "&#FCE300/nick <name> &f- set your nickname");
        pl.msg(s, "&#FCE300/nick off &f- remove it");
        pl.msg(s, "&#FCE300/realname <nick> &f- who is behind a nickname");
    }

    private static String time(long ms) {
        long sec = (ms + 999) / 1000;
        return sec >= 60 ? (sec / 60) + "m " + (sec % 60) + "s" : sec + "s";
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (cmd.getName().equalsIgnoreCase("realname")) {
            if (a.length == 1) for (Nick n : pl.nicks.values())
                if (n.plain != null && Bukkit.getPlayer(n.uuid) != null) out.add(n.plain);
        } else if (a.length == 1) {
            out.add("off");
            out.add("help");
            if (s.hasPermission("chickensmp.nick.others")) {
                out.add("list");
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            }
            if (s.hasPermission("chickensmp.nick.admin")) out.add("reload");
        } else if (a.length == 2 && s.hasPermission("chickensmp.nick.others")) out.add("off");
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
