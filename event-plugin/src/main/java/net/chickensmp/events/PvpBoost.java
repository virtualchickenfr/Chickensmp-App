package net.chickensmp.events;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * PvP optimizer for running PvP events (Team Fight, FFA, Sumo):
 * - knockback sync: a hit on a player who is about to land counts as a ground hit (what the client sees),
 * - hit registration: fighters' positions are sent every tick instead of every 2nd tick,
 * - fast crystals / anchors: the attacker sees a hit crystal (or an exploding anchor) vanish at once,
 *   without waiting for the next server tick (needs PacketEvents; the server stays authoritative and resyncs).
 */
final class PvpBoost implements Listener {
    final EventsPlugin plugin;
    boolean kbSync, hitReg, crystals, anchors;
    int pingOffset, maxPing;
    double crystalReach;
    boolean debug;

    /** Players fighting in a running PvP event right now (read from the netty thread). */
    final Set<UUID> fighters = ConcurrentHashMap.newKeySet();
    /** uuid -> world name, eye x, eye y, eye z (snapshot of the last tick, for the netty thread). */
    final Map<UUID, Object[]> fighterPos = new ConcurrentHashMap<>();
    /** uuid -> hand snapshot: [0..8] hotbar is glowstone, [9] off hand glowstone, [10] sneaking, [11] any item in hands */
    final Map<UUID, boolean[]> hands = new ConcurrentHashMap<>();
    /** uuid -> held hotbar slot, kept up to date from the packets. */
    final Map<UUID, Integer> slots = new ConcurrentHashMap<>();
    /** crystal entity id -> world name + x y z (event worlds only). */
    final Map<Integer, Object[]> crystalPos = new ConcurrentHashMap<>();
    private final Map<Integer, EnderCrystal> crystalById = new HashMap<>();
    /** "world|x|y|z" -> anchor charge (event worlds only). */
    final Map<String, Integer> anchorCharge = new ConcurrentHashMap<>();

    /** Work the netty thread hands to the main thread: resync what we predicted. */
    final Queue<Object[]> resync = new ConcurrentLinkedQueue<>();
    private final Queue<Object[]> due = new ArrayDeque<>();

    private final Map<UUID, double[]> heights = new HashMap<>(); // uuid -> {previous y, y}
    private final Map<UUID, Integer> hurtAt = new HashMap<>();
    private final Map<UUID, Integer> intervals = new HashMap<>(); // original tracker interval
    private Object peHook;
    private boolean reflectFailed;

    PvpBoost(EventsPlugin plugin) {
        this.plugin = plugin;
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        if ((crystals || anchors) && Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            try {
                peHook = PvpPackets.register(this);
            } catch (Throwable t) {
                plugin.getLogger().warning("PvP optimizer: PacketEvents hook failed (" + t + ") - fast crystals/anchors off.");
            }
        } else if (crystals || anchors) {
            plugin.getLogger().info("PvP optimizer: PacketEvents not found - fast crystals/anchors off.");
        }
    }

    void reload() {
        var c = plugin.getConfig();
        kbSync = c.getBoolean("pvp-optimizer.knockback-sync", true);
        hitReg = c.getBoolean("pvp-optimizer.hit-registration", true);
        crystals = c.getBoolean("pvp-optimizer.fast-crystals", true);
        anchors = c.getBoolean("pvp-optimizer.fast-anchors", true);
        pingOffset = c.getInt("pvp-optimizer.ping-offset-ms", 25);
        maxPing = c.getInt("pvp-optimizer.max-ping-ms", 350);
        crystalReach = c.getDouble("pvp-optimizer.crystal-reach", 6.0);
        debug = c.getBoolean("pvp-optimizer.debug", false);
    }

    void disable() {
        if (peHook != null) {
            try {
                PvpPackets.unregister(peHook);
            } catch (Throwable ignored) {
            }
        }
        for (UUID id : new HashSet<>(intervals.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) setInterval(p, intervals.get(id));
        }
        intervals.clear();
    }

    String status() {
        return "knockback sync " + on(kbSync) + ", hit registration " + on(hitReg) + ", fast crystals " + on(crystals && peHook != null)
            + ", fast anchors " + on(anchors && peHook != null) + " &7(" + fighters.size() + " fighting)";
    }

    private static String on(boolean b) {
        return b ? "&#00FC00on&f" : "&#FC0000off&f";
    }

    // ------------------------------------------------------------ every tick

    private EventGame fight() {
        EventGame g = plugin.current;
        if (g == null || g.state != EventGame.State.RUNNING || g.paused || g.world == null) return null;
        GameType t = g.s.type;
        return t.pvp || t == GameType.SUMO ? g : null;
    }

    private void tick() {
        EventGame g = fight();
        Set<UUID> now = new HashSet<>();
        if (g != null) {
            for (Participant pa : g.players.values()) {
                if (!pa.alive || pa.left) continue;
                Player p = pa.player();
                if (p == null || !p.isOnline() || !p.getWorld().equals(g.world)) continue;
                now.add(p.getUniqueId());
            }
        }
        // players who stopped fighting
        for (Iterator<UUID> it = fighters.iterator(); it.hasNext();) {
            UUID id = it.next();
            if (now.contains(id)) continue;
            it.remove();
            fighterPos.remove(id);
            hands.remove(id);
            heights.remove(id);
            hurtAt.remove(id);
            Integer old = intervals.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (old != null && p != null) setInterval(p, old);
        }
        for (UUID id : now) {
            Player p = Bukkit.getPlayer(id);
            fighters.add(id);
            Location l = p.getLocation();
            double[] h = heights.computeIfAbsent(id, k -> new double[] {l.getY(), l.getY()});
            h[0] = h[1];
            h[1] = l.getY();
            Location eye = p.getEyeLocation();
            fighterPos.put(id, new Object[] {p.getWorld().getName(), eye.getX(), eye.getY(), eye.getZ(), p.getWorld().getEnvironment() == World.Environment.NETHER});
            if (anchors) hands.put(id, handSnapshot(p));
            slots.putIfAbsent(id, p.getInventory().getHeldItemSlot());
            if (hitReg && !reflectFailed) {
                Integer cur = interval(p);
                if (cur != null && cur != 1) {
                    if (debug) plugin.getLogger().info("[pvp] tracker interval " + p.getName() + " " + cur + " -> 1");
                    intervals.putIfAbsent(id, cur);
                    setInterval(p, 1);
                }
            }
        }
        // predictions from the netty thread: check them a few ticks later
        int tick = Bukkit.getCurrentTick();
        Object[] r;
        while ((r = resync.poll()) != null) {
            r[0] = tick + ((Integer) r[0]);
            due.add(r);
        }
        for (int n = due.size(); n > 0; n--) {
            Object[] d = due.poll();
            if ((Integer) d[0] > tick) {
                due.add(d);
                continue;
            }
            Player p = Bukkit.getPlayer((UUID) d[1]);
            if (p == null) continue;
            if ("crystal".equals(d[2])) {
                EnderCrystal c = crystalById.get((Integer) d[3]);
                if (c != null && c.isValid() && !c.isDead()) { // the hit did not count: show it again
                    if (debug) plugin.getLogger().info("[pvp] crystal " + d[3] + " resent to " + p.getName());
                    p.hideEntity(plugin, c);
                    p.showEntity(plugin, c);
                }
            } else {
                World w = Bukkit.getWorld((String) d[3]);
                if (w != null && p.getWorld().equals(w)) {
                    Block b = w.getBlockAt((Integer) d[4], (Integer) d[5], (Integer) d[6]);
                    p.sendBlockChange(b.getLocation(), b.getBlockData());
                    refreshAnchor(b);
                }
            }
        }
    }

    private static boolean glow(ItemStack i) {
        return i != null && i.getType() == Material.GLOWSTONE;
    }

    private static boolean[] handSnapshot(Player p) {
        PlayerInventory inv = p.getInventory();
        boolean[] s = new boolean[12];
        for (int i = 0; i < 9; i++) s[i] = glow(inv.getItem(i));
        s[9] = glow(inv.getItemInOffHand());
        s[10] = p.isSneaking();
        s[11] = !inv.getItemInMainHand().getType().isAir() || !inv.getItemInOffHand().getType().isAir();
        return s;
    }

    // ------------------------------------------------------------ hit registration (tracker interval)

    private static Method getHandle, getTracked;
    private static Field serverEntity, updateInterval;

    private Object serverEntity(Player p) throws ReflectiveOperationException {
        if (getHandle == null) getHandle = p.getClass().getMethod("getHandle");
        Object handle = getHandle.invoke(p);
        if (getTracked == null) getTracked = handle.getClass().getMethod("moonrise$getTrackedEntity");
        Object tracked = getTracked.invoke(handle);
        if (tracked == null) {
            if (debug) plugin.getLogger().info("[pvp] no tracker entry for " + p.getName());
            return null;
        }
        if (serverEntity == null) serverEntity = tracked.getClass().getField("serverEntity");
        Object se = serverEntity.get(tracked);
        if (se != null && updateInterval == null) {
            updateInterval = se.getClass().getDeclaredField("updateInterval");
            updateInterval.setAccessible(true);
        }
        return se;
    }

    private Integer interval(Player p) {
        try {
            Object se = serverEntity(p);
            return se == null ? null : updateInterval.getInt(se);
        } catch (Throwable t) {
            failed(t);
            return null;
        }
    }

    private void setInterval(Player p, int v) {
        if (reflectFailed) return;
        try {
            Object se = serverEntity(p);
            if (se != null) updateInterval.setInt(se, v);
        } catch (Throwable t) {
            failed(t);
        }
    }

    private void failed(Throwable t) {
        if (reflectFailed) return;
        reflectFailed = true;
        plugin.getLogger().warning("PvP optimizer: hit registration boost not available on this server version (" + t + ").");
    }

    // ------------------------------------------------------------ knockback sync

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v) || !fighters.contains(v.getUniqueId())) return;
        Entity d = e.getDamager();
        if (d instanceof Player || d instanceof org.bukkit.entity.Projectile) hurtAt.put(v.getUniqueId(), Bukkit.getCurrentTick());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent e) {
        if (!kbSync) return;
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!fighters.contains(id)) return;
        Integer at = hurtAt.get(id);
        if (at == null || Bukkit.getCurrentTick() - at > 1) return;
        if (p.isOnGround() || p.isFlying() || p.isGliding() || p.isInWater() || p.isClimbing() || p.isInsideVehicle()) return;
        double[] h = heights.get(id);
        if (h == null) return;
        double dist = groundBelow(p, 3.0);
        if (dist < 0) return;
        int ping = Math.min(Math.max(p.getPing(), 0), maxPing) + pingOffset;
        int ticks = (int) Math.ceil(ping / 50.0);
        double vy = h[1] - h[0], fall = 0;
        boolean lands = dist <= 0.03;
        for (int t = 0; t < ticks && !lands; t++) {
            vy = (vy - 0.08) * 0.98;
            fall -= vy;
            if (fall >= dist) lands = true;
        }
        if (!lands) return;
        double res = 0;
        AttributeInstance a = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (a != null) res = Math.max(0, Math.min(1, a.getValue()));
        double groundY = Math.min(0.4, -0.0784 / 2 + 0.4 * (1 - res));
        Vector vel = e.getVelocity();
        if (vel.getY() < groundY) {
            if (debug) plugin.getLogger().info("[pvp] knockback sync " + p.getName() + " y " + String.format("%.3f", vel.getY()) + " -> " + String.format("%.3f", groundY) + " (ground " + String.format("%.2f", dist) + ", ping " + ping + ")");
            vel.setY(groundY);
            e.setVelocity(vel);
        }
    }

    /** Distance from the feet down to the first solid block (checks the 4 corners), or -1 if more than max. */
    private static double groundBelow(Player p, double max) {
        Location l = p.getLocation();
        World w = p.getWorld();
        double best = -1;
        Vector down = new Vector(0, -1, 0);
        for (double dx : new double[] {-0.299, 0.299}) {
            for (double dz : new double[] {-0.299, 0.299}) {
                Location from = new Location(w, l.getX() + dx, l.getY() + 0.01, l.getZ() + dz);
                RayTraceResult r = w.rayTraceBlocks(from, down, max, FluidCollisionMode.NEVER, true);
                if (r == null) continue;
                double d = from.getY() - r.getHitPosition().getY() - 0.01;
                if (best < 0 || d < best) best = Math.max(0, d);
            }
        }
        return best;
    }

    // ------------------------------------------------------------ crystal + anchor bookkeeping (main thread)

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAdd(EntityAddToWorldEvent e) {
        if (e.getEntity() instanceof EnderCrystal c && plugin.isEventWorld(c.getWorld())) {
            crystalById.put(c.getEntityId(), c);
            Location l = c.getLocation();
            crystalPos.put(c.getEntityId(), new Object[] {c.getWorld().getName(), l.getX(), l.getY() + 1.0, l.getZ()});
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveFromWorldEvent e) {
        if (e.getEntity() instanceof EnderCrystal c) {
            crystalById.remove(c.getEntityId());
            crystalPos.remove(c.getEntityId());
        }
    }

    static String key(String world, int x, int y, int z) {
        return world + '|' + x + '|' + y + '|' + z;
    }

    private void refreshAnchor(Block b) {
        if (!plugin.isEventWorld(b.getWorld())) return;
        String k = key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (b.getBlockData() instanceof RespawnAnchor ra) anchorCharge.put(k, ra.getCharges());
        else anchorCharge.remove(k);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() == Material.RESPAWN_ANCHOR) refreshAnchor(e.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (e.getBlock().getType() == Material.RESPAWN_ANCHOR) {
            Block b = e.getBlock();
            anchorCharge.remove(key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || b == null || b.getType() != Material.RESPAWN_ANCHOR) return;
        Bukkit.getScheduler().runTask(plugin, () -> refreshAnchor(b));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockExplode(BlockExplodeEvent e) {
        forget(e.getBlock());
        for (Block b : e.blockList()) forget(b);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityExplode(EntityExplodeEvent e) {
        for (Block b : e.blockList()) forget(b);
    }

    private void forget(Block b) {
        if (!anchorCharge.isEmpty()) anchorCharge.remove(key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()));
    }

    // ------------------------------------------------------------ called from the netty thread (PvpPackets)

    /** True if the attacker should see this crystal vanish right now. */
    boolean predictCrystal(UUID attacker, int entityId) {
        if (!crystals || !fighters.contains(attacker)) return false;
        Object[] c = crystalPos.get(entityId);
        Object[] f = fighterPos.get(attacker);
        if (c == null || f == null || !c[0].equals(f[0])) return false;
        double dx = (double) c[1] - (double) f[1], dy = (double) c[2] - (double) f[2], dz = (double) c[3] - (double) f[3];
        if (dx * dx + dy * dy + dz * dz > crystalReach * crystalReach) return false;
        resync.add(new Object[] {3, attacker, "crystal", entityId});
        if (debug) plugin.getLogger().info("[pvp] crystal " + entityId + " hidden for " + attacker);
        return true;
    }

    /** True if this click will blow the anchor up (overworld rules), so the clicker can see it gone at once. */
    boolean predictAnchor(UUID player, int x, int y, int z, boolean mainHand) {
        if (!anchors || !fighters.contains(player)) return false;
        Object[] f = fighterPos.get(player);
        boolean[] h = hands.get(player);
        if (f == null || h == null) return false;
        String world = (String) f[0];
        Integer charge = anchorCharge.get(key(world, x, y, z));
        if (charge == null || charge <= 0) return false;
        if (h[10] && h[11]) return false; // sneaking with an item: no block use
        int slot = slots.getOrDefault(player, 0);
        boolean holdsGlow = mainHand ? h[Math.max(0, Math.min(8, slot))] : h[9];
        if (mainHand && !holdsGlow && h[9]) return false; // the off hand charges it instead
        if (holdsGlow && charge < 4) return false; // charges it
        if ((Boolean) f[4]) return false; // nether: the anchor sets the spawn
        resync.add(new Object[] {2, player, "anchor", world, x, y, z});
        if (debug) plugin.getLogger().info("[pvp] anchor " + x + " " + y + " " + z + " hidden for " + player);
        return true;
    }
}
