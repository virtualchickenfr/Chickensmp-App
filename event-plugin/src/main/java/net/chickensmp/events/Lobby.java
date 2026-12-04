package net.chickensmp.events;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/** Event lobby world: /event brings players there, falling off brings them back,
 *  and everyone waiting there joins automatically when an event opens. */
final class Lobby implements Listener {
    private final EventsPlugin plugin;

    Lobby(EventsPlugin plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection cfg() {
        return plugin.getConfig().getConfigurationSection("event-lobby");
    }

    boolean enabled() {
        ConfigurationSection c = cfg();
        return c != null && c.getBoolean("enabled", true) && world() != null;
    }

    World world() {
        ConfigurationSection c = cfg();
        return c == null ? null : Bukkit.getWorld(c.getString("world", "event_lobby"));
    }

    boolean in(Player p) {
        World w = world();
        return w != null && p.getWorld().equals(w);
    }

    Location spot() {
        ConfigurationSection c = cfg();
        World w = world();
        if (c == null || w == null) return null;
        return new Location(w, c.getDouble("x"), c.getDouble("y"), c.getDouble("z"), (float) c.getDouble("yaw"), (float) c.getDouble("pitch"));
    }

    /** /event for players. */
    void send(Player p) {
        Location l = spot();
        if (l == null) { plugin.menus.player(p); return; }
        if (plugin.inLimbo(p)) { Text.msg(p, "Log in first."); return; }
        if (!p.teleport(l)) { Text.msg(p, "You can't go to the event lobby right now."); return; }
        p.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
        EventGame g = plugin.current;
        if (g != null && g.state == EventGame.State.OPEN && autoJoin()) {
            String err = g.join(p);
            if (err != null) Text.msg(p, err);
        } else {
            Text.msg(p, "Welcome to the event lobby! You join the next event automatically when it opens.");
        }
    }

    private boolean autoJoin() {
        ConfigurationSection c = cfg();
        return c == null || c.getBoolean("auto-join", true);
    }

    /** Called when an event opens: everyone in the lobby joins. */
    void eventOpened(EventGame g) {
        if (!enabled() || !autoJoin()) return;
        int n = 0;
        for (Player p : world().getPlayers()) {
            if (g.isPlaying(p.getUniqueId())) continue;
            String err = g.join(p);
            if (err == null) n++; else Text.msg(p, err);
        }
        if (n > 0) plugin.getLogger().info("Moved " + n + " player(s) from the event lobby into the event.");
    }

    private boolean builder(Player p) {
        return p.hasPermission("chickensmp.events.lobby.build");
    }

    // ------------------------------------------------------------ world rules

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !in(e.getPlayer())) return;
        double limit = cfg() == null ? -70 : cfg().getDouble("void-y", -70);
        if (e.getTo().getY() > limit) return;
        Player p = e.getPlayer();
        Location l = spot();
        if (l == null) return;
        p.setFallDistance(0);
        p.setVelocity(new org.bukkit.util.Vector());
        e.setTo(l);
        p.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !in(p)) return;
        e.setCancelled(true);
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
            Location l = spot();
            if (l != null) { p.setFallDistance(0); p.teleport(l); }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && in(p) && e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (in(e.getPlayer()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (in(e.getPlayer()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onArrive(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (!in(p)) return;
        if (!builder(p) && p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) p.setGameMode(GameMode.ADVENTURE);
        EventGame g = plugin.current;
        if (g == null || g.state != EventGame.State.OPEN || !autoJoin() || g.isPlaying(p.getUniqueId())) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            EventGame cur = plugin.current;
            if (cur == g && p.isOnline() && in(p) && cur.state == EventGame.State.OPEN && !cur.isPlaying(p.getUniqueId())) {
                String err = cur.join(p);
                if (err != null) Text.msg(p, err);
            }
        }, 5L);
    }
}
