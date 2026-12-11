package net.chickensmp.events;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class EventsPlugin extends JavaPlugin {
    PlayerStore store;
    Menus menus;
    Lobby lobby;
    Layouts layouts;
    HostQuota quota;
    PvpBoost pvp;
    Spare spare;
    EventGame current;
    private final Set<UUID> teleportOk = new HashSet<>();
    private final Map<String, Integer> pendingDelete = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);
        store = new PlayerStore(this);
        layouts = new Layouts(this);
        quota = new HostQuota(this);
        menus = new Menus(this);
        int cleaned = Worlds.cleanup();
        if (cleaned > 0) getLogger().info("Deleted " + cleaned + " old event world(s) left over from a crash.");
        getServer().getPluginManager().registerEvents(new Guard(this), this);
        getServer().getPluginManager().registerEvents(menus, this);
        lobby = new Lobby(this);
        getServer().getPluginManager().registerEvents(lobby, this);
        pvp = new PvpBoost(this);
        spare = new Spare(this);
        spare.schedule(20L * 60);
        getServer().getPluginManager().registerEvents(pvp, this);
        // after a /reload: put back anyone who is still saved
        for (Player p : Bukkit.getOnlinePlayers()) if (store.has(p.getUniqueId())) {
            store.restore(p, true, true);
            Text.msg(p, "Your items from the last event are back.");
        }
        Bukkit.getScheduler().runTaskTimer(this, menus::refreshOpen, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::retryDeletes, 40L, 40L);
        getLogger().info("ChickenSMPEvents ready (" + store.all().size() + " pending restore(s)).");
    }

    @Override
    public void onDisable() {
        if (pvp != null) pvp.disable();
        if (spare != null) spare.discard();
        if (current != null) {
            EventGame g = current;
            g.cancel("The server is restarting.");
        }
        // last chance: unload + delete synchronously
        for (String name : new ArrayList<>(pendingDelete.keySet())) {
            World w = Bukkit.getWorld(name);
            if (w != null) Bukkit.unloadWorld(w, false);
            Worlds.deleteFolder(Worlds.folder(name));
        }
        pendingDelete.clear();
    }

    // ------------------------------------------------------------ shared helpers

    boolean isEventWorld(World w) {
        return w != null && Worlds.isEventName(w.getName());
    }

    Location fallbackSpawn() {
        for (String n : getConfig().getStringList("fallback-worlds")) {
            World w = Bukkit.getWorld(n);
            if (w != null) return w.getSpawnLocation();
        }
        for (World w : Bukkit.getWorlds()) if (!isEventWorld(w)) return w.getSpawnLocation();
        return Bukkit.getWorlds().get(0).getSpawnLocation();
    }

    boolean inLimbo(Player p) {
        return p.getWorld().getName().equalsIgnoreCase(getConfig().getString("auth-limbo-world", "chickenauth_limbo"));
    }

    boolean teleportAllowed(UUID id) {
        return teleportOk.contains(id);
    }

    /** Our own teleports pass the teleport guard (and win against other plugins). */
    void allowTeleport(Player p, Location l) {
        if (l == null) return;
        teleportOk.add(p.getUniqueId());
        try {
            if (p.isInsideVehicle()) p.leaveVehicle();
            p.teleport(l, PlayerTeleportEvent.TeleportCause.PLUGIN);
        } finally {
            teleportOk.remove(p.getUniqueId());
        }
    }

    void ended(EventGame g) {
        if (current == g) current = null;
        if (spare != null) spare.schedule(20L * 10); // make the next vanilla world right away
    }

    /** Moves everyone out, unloads the world and deletes its folder. */
    void closeWorld(World w) {
        if (w == null) return;
        Location safe = fallbackSpawn();
        for (Player p : new ArrayList<>(w.getPlayers())) {
            store.restore(p, true, true);
            if (p.getWorld().equals(w)) allowTeleport(p, safe);
        }
        pendingDelete.put(w.getName(), 0);
        tryDelete(w.getName());
    }

    private void tryDelete(String name) {
        World w = Bukkit.getWorld(name);
        if (w != null) {
            for (Player p : new ArrayList<>(w.getPlayers())) allowTeleport(p, fallbackSpawn());
            if (!Bukkit.unloadWorld(w, false)) return;
        }
        File dir = Worlds.folder(name);
        if (!isEnabled()) {
            Worlds.deleteFolder(dir);
            pendingDelete.remove(name);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            boolean ok = Worlds.deleteFolder(dir);
            Bukkit.getScheduler().runTask(this, () -> {
                if (ok || !dir.exists()) {
                    pendingDelete.remove(name);
                    getLogger().info("Event world " + name + " deleted.");
                }
            });
        });
    }

    private void retryDeletes() {
        for (String name : new ArrayList<>(pendingDelete.keySet())) {
            int tries = pendingDelete.merge(name, 1, Integer::sum);
            if (tries > 30) {
                getLogger().warning("Could not delete event world " + name + " - it will be removed on the next start.");
                pendingDelete.remove(name);
                continue;
            }
            tryDelete(name);
        }
    }

    // ------------------------------------------------------------ commands

    boolean host(CommandSender s) {
        return s.hasPermission("chickensmp.events.host");
    }

    /** A player whose rank lets them host a few events per month (not staff). */
    boolean rankHost(Player p) {
        return !host(p) && quota.limit(p) > 0;
    }

    /** True if this player may open the manage panel of the current event. */
    boolean canManage(Player p, EventGame g) {
        return host(p) || g != null && p.getUniqueId().equals(g.hostId);
    }

    void hostInfo(Player p) {
        Text.msg(p, "Hosting events is a rank perk:");
        Text.msg(p, getConfig().getString("rank-hosting-text", "&fPlus 1 &8• &fElite 2 &8• &fSupreme 3 &8• &fPrestige 5 &7events per month."));
        Text.msg(p, "Get a rank at " + Text.YELLOW + "store.chickensmp.net&f.");
    }


    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        Player p = s instanceof Player pl ? pl : null;
        if (a.length == 0) {
            if (p == null) { status(s); return true; }
            if (current != null && current.inSession(p.getUniqueId()) || !lobby.enabled()) { if (host(p) && !lobby.enabled()) menus.host(p); else menus.player(p); }
            else {
                lobby.send(p);
                if (host(p)) Text.msg(p, "Host menu: " + Text.YELLOW + "/event host");
            }
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        EventGame g = current;
        switch (sub) {
            case "join" -> {
                if (p == null) return true;
                if (g == null) { Text.msg(p, "There is no event right now."); return true; }
                String err = g.join(p);
                if (err != null) Text.msg(p, err);
            }
            case "spectate", "watch" -> {
                if (p == null) return true;
                if (g == null) { Text.msg(p, "There is no event right now."); return true; }
                String err = g.spectate(p);
                if (err != null) Text.msg(p, err);
            }
            case "leave", "quit" -> {
                if (p == null) return true;
                if (g == null || !g.leave(p, false, false)) Text.msg(p, "You are not in an event.");
            }
            case "status", "info" -> status(s);
            case "lobby", "spawn" -> {
                if (p == null) return true;
                if (g != null && g.inSession(p.getUniqueId())) { Text.msg(p, "Leave the event first with " + Text.YELLOW + "/event leave&f."); return true; }
                lobby.send(p);
            }
            case "menu" -> {
                if (p == null) return true;
                menus.player(p);
            }
            case "host", "panel" -> {
                if (p == null) return true;
                if (host(p)) { menus.host(p); return true; }
                int limit = quota.limit(p);
                if (limit <= 0) { hostInfo(p); return true; }
                if (quota.left(p) <= 0 && !(g != null && p.getUniqueId().equals(g.hostId))) {
                    Text.msg(p, "You hosted all " + Text.YELLOW + limit + " &fevents for this month. New ones on the " + Text.YELLOW + "1st&f.");
                    return true;
                }
                menus.host(p);
            }
            default -> {
                if (!host(s)) { Text.msg(s, "Use " + Text.YELLOW + "/event join&f, " + Text.YELLOW + "/event spectate &for " + Text.YELLOW + "/event leave&f."); return true; }
                hostCommand(s, sub, a, g);
            }
        }
        return true;
    }

    private void hostCommand(CommandSender s, String sub, String[] a, EventGame g) {
        switch (sub) {
            case "create" -> {
                GameType t = a.length > 1 ? GameType.of(a[1]) : null;
                if (t == null) { Text.msg(s, "Games: teams, ffa, spleef, sumo, tntrun, parkour"); return; }
                Settings st = new Settings(t);
                if (a.length > 2) st.join = clamp(a[2], 10, 600, 60);
                if (a.length > 3) st.size = clamp(a[3], 0, 2, 1);
                if (a.length > 4 && Kit.of(a[4]) != null) st.kit = Kit.of(a[4]).ordinal();
                if (a.length > 5) st.teams = clamp(a[5], 2, 4, 2);
                if (a.length > 6) st.prize = !a[6].equalsIgnoreCase("noprize");
                for (String x : a) if (x.equalsIgnoreCase("arena")) st.arena = true;
                create(s, st);
            }
            case "reload" -> {
                reloadConfig();
                if (pvp != null) pvp.reload();
                Text.msg(s, "Config reloaded.");
            }
            default -> {
                if (g == null) { Text.msg(s, "There is no event right now. Start one with " + Text.YELLOW + "/event host&f."); return; }
                Participant target = a.length > 1 ? find(g, a[1]) : null;
                switch (sub) {
                    case "start" -> {
                        if (g.state != EventGame.State.OPEN) { Text.msg(s, "The event is not waiting for players."); return; }
                        if (g.countPlaying() < g.minPlayers()) { Text.msg(s, "At least " + g.minPlayers() + " players are needed."); return; }
                        g.startCountdown();
                        Text.msg(s, "Starting now.");
                    }
                    case "stop", "cancel" -> {
                        g.cancel("Cancelled by " + s.getName() + ".");
                        Text.msg(s, "Event cancelled - everyone got their items back.");
                    }
                    case "end" -> {
                        if (g.state != EventGame.State.RUNNING) { Text.msg(s, "The event is not running."); return; }
                        g.timeUp();
                    }
                    case "pause" -> g.setPaused(true);
                    case "resume", "unpause" -> g.setPaused(false);
                    case "lock" -> { g.locked = true; Text.msg(s, "Joining closed."); }
                    case "unlock" -> { g.locked = false; Text.msg(s, "Joining open."); }
                    case "extend" -> {
                        if (g.state != EventGame.State.OPEN) { Text.msg(s, "Only while players are joining."); return; }
                        int add = a.length > 1 ? clamp(a[1], 5, 600, 30) : 30;
                        g.joinLeft += add;
                        Text.msg(s, "Join time +" + add + "s.");
                    }
                    case "announce" -> g.announce(false);
                    case "heal" -> Text.msg(s, "Healed " + g.healAll() + " players.");
                    case "revive" -> {
                        if (a.length > 1 && a[1].equalsIgnoreCase("all")) {
                            int n = 0;
                            for (Participant pa : new ArrayList<>(g.players.values())) if (g.revive(pa)) n++;
                            Text.msg(s, "Revived " + n + " players.");
                        } else if (target == null) Text.msg(s, "/event revive <player|all>");
                        else Text.msg(s, g.revive(target) ? "Revived " + target.name + "." : target.name + " can't be revived (not out, offline or not possible in this game).");
                    }
                    case "rekit" -> {
                        if (a.length > 1 && a[1].equalsIgnoreCase("all")) {
                            int n = 0;
                            for (Participant pa : g.alive()) if (g.rekit(pa)) n++;
                            Text.msg(s, "Gave " + n + " players a new kit.");
                        } else if (target == null) Text.msg(s, "/event rekit <player|all>");
                        else Text.msg(s, g.rekit(target) ? "New kit for " + target.name + "." : target.name + " is not playing.");
                    }
                    case "kick" -> {
                        Player tp = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                        if (tp == null || !g.inSession(tp.getUniqueId())) { Text.msg(s, "/event kick <player in the event>"); return; }
                        g.kick(tp);
                        Text.msg(s, "Removed " + tp.getName() + " from the event.");
                    }
                    case "eliminate", "out" -> {
                        if (target == null || !target.alive) { Text.msg(s, "/event out <player>"); return; }
                        g.eliminate(target, null, "removed by staff");
                    }
                    default -> Text.msg(s, "/event create|start|stop|end|pause|resume|lock|unlock|extend|announce|heal|revive|rekit|kick|out|status|reload");
                }
            }
        }
    }

    void create(CommandSender s, Settings st) {
        if (current != null) { Text.msg(s, "An event is already running."); return; }
        boolean rank = s instanceof Player rp && rankHost(rp);
        if (rank && quota.left((Player) s) <= 0) { Text.msg(s, "You have no events left this month."); return; }
        if (!host(s) && !rank) { Text.msg(s, "You can't host events."); return; }
        Settings use = st.copy();
        if (rank) use.prize = false;
        EventGame g = new EventGame(this, use, s.getName());
        if (s instanceof Player hp) g.hostId = hp.getUniqueId();
        g.rankHost = rank;
        current = g;
        if (!g.create()) {
            current = null;
            Text.msg(s, Text.RED + "Could not create the event world. See the console.");
            return;
        }
        Text.msg(s, "Building the " + st.type.title() + " &farena...");
    }

    private static Participant find(EventGame g, String name) {
        for (Participant p : g.players.values()) if (p.name.equalsIgnoreCase(name)) return p;
        return null;
    }

    private static int clamp(String v, int min, int max, int def) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(v)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private void status(CommandSender s) {
        EventGame g = current;
        if (pvp != null) Text.msg(s, "PvP optimizer: " + pvp.status());
        if (spare != null) Text.msg(s, "Spare world: &f" + spare.status());
        if (g == null) { Text.msg(s, "No event. Pending restores: " + store.all().size()); return; }
        Text.msg(s, "Event " + g.s.type.id + " state=" + g.state + " players=" + g.countPlaying() + " alive=" + g.alive().size()
            + " watchers=" + g.watchers.size() + " world=" + g.world.getName() + (g.paused ? " paused" : "") + (g.locked ? " locked" : "")
            + (g.mode instanceof ParkourMode pm && pm.finish != null ? " finish=" + pm.finish.getBlockX() + "," + pm.finish.getBlockY() + "," + pm.finish.getBlockZ() : ""));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            List<String> subs = new ArrayList<>(List.of("join", "leave", "spectate", "status", "lobby", "menu"));
            if (s instanceof Player tp && rankHost(tp)) subs.add("host");
            if (host(s)) subs.addAll(List.of("host", "create", "start", "stop", "end", "pause", "resume", "lock", "unlock", "extend", "announce", "heal", "revive", "rekit", "kick", "out", "reload"));
            for (String x : subs) if (x.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(x);
        } else if (a.length == 2 && host(s)) {
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (sub.equals("create")) for (GameType t : GameType.values()) out.add(t.id);
            else if (current != null && List.of("revive", "rekit", "kick", "out").contains(sub)) {
                if (!sub.equals("kick") && !sub.equals("out")) out.add("all");
                for (Participant p : current.players.values()) out.add(p.name);
            }
            out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT)));
        }
        return out;
    }
}
