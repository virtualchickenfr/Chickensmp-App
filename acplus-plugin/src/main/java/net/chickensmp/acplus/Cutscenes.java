package net.chickensmp.acplus;

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

/**
 * Cutscenes: the player's camera is put on an invisible armor stand that flies along a path
 * (spectator mode), state is restored afterwards (also after a quit or crash: PDC "aura_return").
 *  - event [text]         : every camera dives in from the sky to the sender, fireworks, EVENT title
 *  - join                 : welcome flight over the spawn for new players (automatic, see config)
 */
public final class Cutscenes implements Listener, CommandExecutor, TabCompleter {
    private static final String LIMBO = "chickenauth_limbo";
    private static final LegacyComponentSerializer LEGACY =
        LegacyComponentSerializer.builder().character('&').hexCharacter('#').hexColors().build();

    private final SusPlugin plugin;
    private final NamespacedKey key;
    private final Set<Scene> active = new HashSet<>();
    private final Map<UUID, Scene> watching = new HashMap<>();
    private final Set<UUID> packLoaded = new HashSet<>();
    private final Map<UUID, BukkitTask> waiting = new HashMap<>();

    public Cutscenes(SusPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "aura_return");
    }

    static Component c(String s) { return LEGACY.deserialize(s); }

    /** True while the player watches a cutscene or waits for the join flight. */
    public boolean busy(Player p) { return watching.containsKey(p.getUniqueId()) || waiting.containsKey(p.getUniqueId()); }

    // ------------------------------------------------------------------ command
    @Override
    public boolean onCommand(CommandSender s0, Command cmd, String label, String[] a) {
        CommandSender s = s0;
        if (s instanceof org.bukkit.command.ProxiedCommandSender px && px.getCallee() instanceof Player cp) s = cp;   // execute as <player>
        return run(s, a);
    }

    private boolean run(CommandSender s, String[] a) {
        String P = "&#A303F9&lCUTSCENE &r&7» ";
        if (a.length == 0) {
            s.sendMessage(c(P + "&f/cutscene event [text] &7| &f/cutscene join [player] &7| &f/cutscene stop"));
            return true;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "stop" -> {
                if (active.isEmpty()) { s.sendMessage(c(P + "&fNothing is playing.")); return true; }
                for (Scene sc : new ArrayList<>(active)) sc.end();
                s.sendMessage(c(P + "&fStopped."));
            }
            case "event" -> {
                if (!(s instanceof Player pl)) { s.sendMessage(c(P + "&#FC0000Run it in game, the camera flies to you.")); return true; }
                if (active.stream().anyMatch(x -> !(x instanceof Join))) { s.sendMessage(c(P + "&#FC0000Another cutscene is playing.")); return true; }
                String text = a.length > 1 ? String.join(" ", Arrays.copyOfRange(a, 1, a.length))
                    : plugin.getConfig().getString("cutscene.event.default-text", "Starting now! Type /event to join");
                List<Player> v = viewers(p -> true);
                new EventScene(pl.getLocation(), text, v).start();
                s.sendMessage(c(P + "&fEvent cutscene playing for &#FCE300" + v.size() + " &fplayers."));
            }
            case "join" -> {
                Player p = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player pl ? pl : null;
                if (p == null) { s.sendMessage(c(P + "&#FC0000Player not online.")); return true; }
                if (busy(p) || blocked(p) || bedrock(p)) { s.sendMessage(c(P + "&#FC0000That player can't watch a cutscene right now.")); return true; }
                new Join(p).start();
            }
            default -> s.sendMessage(c(P + "&#FC0000Unknown cutscene."));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 1) return filter(List.of("event", "join", "stop"), a[0]);
        if (a.length == 2 && a[0].equalsIgnoreCase("join")) {
            List<String> n = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) n.add(p.getName());
            return filter(n, a[1]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> l, String pre) {
        List<String> o = new ArrayList<>();
        for (String x : l) if (x.toLowerCase(Locale.ROOT).startsWith(pre.toLowerCase(Locale.ROOT))) o.add(x);
        return o;
    }

    private List<Player> viewers(java.util.function.Predicate<Player> ok) {
        List<Player> v = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers())
            if (ok.test(p) && !blocked(p) && !bedrock(p) && !watching.containsKey(p.getUniqueId())) v.add(p);
        return v;
    }

    private static boolean blocked(Player p) {
        String w = p.getWorld().getName();
        return w.startsWith("chickensmp_event_") || w.startsWith(LIMBO) || p.isDead();
    }

    private static boolean bedrock(Player p) {
        return p.getUniqueId().getMostSignificantBits() == 0L; // Floodgate UUIDs start with zeros
    }

    public void shutdown() {
        for (Scene sc : new ArrayList<>(active)) sc.end();
        for (BukkitTask t : waiting.values()) t.cancel();
        waiting.clear();
    }

    // ------------------------------------------------------------------ join flight
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.getPersistentDataContainer().has(key, PersistentDataType.STRING))
            Bukkit.getScheduler().runTaskLater(plugin, () -> restoreFromPdc(p), 5L);
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("cutscene.join.enabled", true) || bedrock(p)) return;
        if (cfg.getBoolean("cutscene.join.first-join-only", true) && p.hasPlayedBefore()) return;
        UUID u = p.getUniqueId();
        long started = System.currentTimeMillis();
        int fallback = cfg.getInt("join-menu.fallback-delay-ticks", 100);
        BukkitTask old = waiting.remove(u);
        if (old != null) old.cancel();
        long[] ready = {-1};
        waiting.put(u, Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long waited = (System.currentTimeMillis() - started) / 50;
            if (!p.isOnline() || waited > 20L * 60 * 5) { stopWaiting(u); return; }
            if (p.getWorld().getName().equals(LIMBO)) return;                 // still logging in
            if (!packLoaded.contains(u) && waited < fallback) return;         // resource pack still loading
            if (waited < 20) return;                                          // let the spawn teleport happen
            if (ready[0] < 0) { ready[0] = waited; return; }
            if (waited - ready[0] < 20L * cfg.getInt("cutscene.join.delay-seconds", 3)) return;
            stopWaiting(u);
            if (!blocked(p) && !watching.containsKey(u)) new Join(p).start();
        }, 20L, 10L));
    }

    private void stopWaiting(UUID u) {
        BukkitTask t = waiting.remove(u);
        if (t != null) t.cancel();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPack(PlayerResourcePackStatusEvent e) {
        if (e.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) packLoaded.add(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ safety
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        stopWaiting(p.getUniqueId());
        packLoaded.remove(p.getUniqueId());
        Scene sc = watching.get(p.getUniqueId());
        if (sc != null) sc.leave(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTp(PlayerTeleportEvent e) {
        // Spectators may not leave the camera with the hotbar teleport menu.
        if (watching.containsKey(e.getPlayer().getUniqueId()) && e.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE)
            e.setCancelled(true);
    }

    @EventHandler
    public void onStopSpectating(PlayerStopSpectatingEntityEvent e) {
        Scene sc = watching.get(e.getPlayer().getUniqueId());
        if (sc == null || e.getSpectatorTarget() != sc.cam) return;
        if (sc.skippable) Bukkit.getScheduler().runTask(plugin, () -> sc.leave(e.getPlayer()));   // sneak = skip
        else e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFireworkHit(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework f && f.getScoreboardTags().contains("cutscene")) e.setCancelled(true);
    }

    private void restoreFromPdc(Player p) {
        String v = p.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        p.getPersistentDataContainer().remove(key);
        if (v == null) return;
        try {
            String[] f = v.split(";");
            World w = Bukkit.getWorld(f[0]);
            if (w != null) p.teleport(new Location(w, Double.parseDouble(f[1]), Double.parseDouble(f[2]), Double.parseDouble(f[3]),
                Float.parseFloat(f[4]), Float.parseFloat(f[5])));
            p.setGameMode(GameMode.valueOf(f[6]));
            if (f.length > 7) { p.setAllowFlight(Boolean.parseBoolean(f[7])); p.setFlying(Boolean.parseBoolean(f[8])); }
            p.resetPlayerTime();
        } catch (Exception ex) {
            plugin.getLogger().warning("Cutscene restore failed for " + p.getName() + ": " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------ base scene
    private abstract class Scene {
        final List<Player> viewers;
        final Set<Player> hidden = new HashSet<>();
        final World w;
        int len, outro;
        boolean skippable;
        long time = -1;              // player time while watching (-1 = keep)
        ArmorStand cam;
        BukkitTask task;
        int t;

        Scene(World w, List<Player> viewers, int len, int outro) {
            this.w = w; this.viewers = new ArrayList<>(viewers); this.len = len; this.outro = outro;
        }

        abstract Location camLoc(int tick);
        /** Point the camera looks at; when set, the camera climbs over trees/buildings that block the view. */
        Location focus(int tick) { return null; }
        double lift;
        void begin() { }
        void fx() { }
        void finish() { }
        boolean ok() { return true; }

        void start() {
            active.add(this);
            begin();
            cam = w.spawn(camLoc(0), ArmorStand.class, a -> {
                a.setPersistent(false);
                a.setInvisible(true);
                a.setMarker(true);
                a.setGravity(false);
                a.setSilent(true);
                a.setInvulnerable(true);
                a.setSmall(true);
            });
            if (viewers.size() > 1)
                for (Player p : viewers) for (Player o : viewers) if (p != o && p.canSee(o)) { p.hidePlayer(plugin, o); hidden.add(p); }
            for (Player p : viewers) {
                Location l = p.getLocation();
                String v = l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch()
                    + ";" + p.getGameMode().name() + ";" + p.getAllowFlight() + ";" + p.isFlying();
                p.getPersistentDataContainer().set(key, PersistentDataType.STRING, v);
                watching.put(p.getUniqueId(), this);
                p.closeInventory();
                p.setGameMode(GameMode.SPECTATOR);
                p.teleport(cam.getLocation());
                if (time >= 0) p.setPlayerTime(time, false);
            }
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }

        double eyeH() { return cam != null ? cam.getEyeHeight() : 0.4; }

        boolean clear(Location eye, Location fo) {
            if (!eye.getBlock().isPassable() || !eye.clone().add(0, 0.6, 0).getBlock().isPassable()) return false;
            org.bukkit.util.Vector d = fo.toVector().subtract(eye.toVector());
            double dist = d.length();
            if (dist < 1.5) return true;
            var hit = w.rayTraceBlocks(eye, d.normalize(), dist - 1.0, FluidCollisionMode.NEVER, true);
            return hit == null;
        }

        /** Camera at eye position {@code eye}, looking at {@code look}. */
        Location aim(Location eye, Location look) {
            Location at = eye.clone().subtract(0, eyeH(), 0);
            at.setDirection(look.toVector().subtract(eye.toVector()));
            return at;
        }

        void tick() {
            if (t >= len + outro || viewers.isEmpty() || !ok()) { end(); return; }
            if (t < len) {
                Location cl = camLoc(t);
                Location fo = focus(t);
                if (fo != null) {
                    double need = 0;
                    for (int k = 0; k <= 16; k++) {
                        Location eye = cl.clone().add(0, eyeH() + k, 0);
                        if (clear(eye, fo)) { need = k; break; }
                        need = k;
                    }
                    lift += (need - lift) * (need > lift ? 0.25 : 0.06);
                    if (lift > 0.02) {
                        Location eye = cl.clone().add(0, eyeH() + lift, 0);
                        cl = aim(eye, fo);
                    }
                }
                cam.teleport(cl);
                cam.setRotation(cl.getYaw(), cl.getPitch());
                cam.setHeadPose(new org.bukkit.util.EulerAngle(Math.toRadians(cl.getPitch()), 0, 0));
                for (Player p : viewers) {
                    if (!p.isOnline()) continue;
                    if (p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
                    if (p.getSpectatorTarget() != cam) {
                        if (p.getWorld() != w || p.getLocation().distanceSquared(cl) > 4) p.teleport(cl);
                        p.setSpectatorTarget(cam);
                    }
                }
            }
            fx();
            t++;
        }

        void sound(Sound s, float vol, float pitch) {
            for (Player p : viewers) if (p.isOnline()) p.playSound(p.getLocation(), s, SoundCategory.MASTER, vol, pitch);
        }

        void title(String top, String sub, int stayMs) {
            for (Player p : viewers) if (p.isOnline())
                p.showTitle(Title.title(c(top), c(sub), Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(stayMs), Duration.ofMillis(500))));
        }

        /** One player leaves (quit, skip or end). */
        void leave(Player p) {
            if (!viewers.remove(p)) return;
            watching.remove(p.getUniqueId());
            for (Player o : viewers) { if (hidden.contains(p)) p.showPlayer(plugin, o); if (hidden.contains(o)) o.showPlayer(plugin, p); }
            if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
            if (p.isOnline()) restoreFromPdc(p);
            left(p);
            if (viewers.isEmpty()) end();
        }

        void left(Player p) { }

        void end() {
            if (!active.remove(this)) return;
            if (task != null) task.cancel();
            for (Player p : new ArrayList<>(viewers)) {
                viewers.remove(p);
                watching.remove(p.getUniqueId());
                for (Player o : viewers) { if (hidden.contains(p)) p.showPlayer(plugin, o); if (hidden.contains(o)) o.showPlayer(plugin, p); }
                if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
                if (p.isOnline()) restoreFromPdc(p);
                left(p);
            }
            if (cam != null) cam.remove();
            finish();
        }

        Firework firework(Location l, int power, Color... cols) {
            return w.spawn(l, Firework.class, f -> {
                f.addScoreboardTag("cutscene");
                FireworkMeta m = f.getFireworkMeta();
                m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.values()[(int) (Math.random() * 3)])
                    .withColor(cols).withFade(Color.WHITE).trail(true).flicker(Math.random() < 0.5).build());
                m.setPower(power);
                f.setFireworkMeta(m);
            });
        }
    }

    // ------------------------------------------------------------------ event announcement
    private final class EventScene extends Scene {
        final Location center;
        final String text;
        final double face;
        static final Color[] COLS = {Color.fromRGB(0xFCE300), Color.fromRGB(0x00A4FC), Color.fromRGB(0xA303F9), Color.fromRGB(0xFC00E3), Color.fromRGB(0x00FC00)};

        EventScene(Location at, String text, List<Player> viewers) {
            super(at.getWorld(), viewers, 210, 60);
            this.center = at.clone();
            this.text = text;
            this.face = at.getYaw();
        }

        @Override Location camLoc(int tick) {
            double ang, r, h;
            if (tick < 150) {                       // dive from the sky in a wide spiral
                double u = ease(tick / 150.0);
                ang = lerp(-200, 25, u); r = lerp(46, 10, u); h = lerp(38, 7, u);
            } else {                                // slow push while the fireworks go off
                double u = ease((tick - 150) / 60.0);
                ang = lerp(25, 35, u); r = lerp(10, 8, u); h = lerp(7, 4.5, u);
            }
            double yaw = Math.toRadians(face + ang);
            return aim(center.clone().add(-Math.sin(yaw) * r, h, Math.cos(yaw) * r), center.clone().add(0, 1.4, 0));
        }

        @Override Location focus(int tick) { return center.clone().add(0, 1.4, 0); }

        @Override void begin() {
            sound(Sound.EVENT_RAID_HORN, 1.6f, 1.0f);
            title("", "&7&oSomething is happening...", 2500);
        }

        @Override void fx() {
            if (t == 60 || t == 70 || t == 80) sound(Sound.BLOCK_BELL_USE, 1.4f, 0.8f + (t - 60) / 40f);
            if (t == 110) sound(Sound.EVENT_RAID_HORN, 1.2f, 1.2f);
            if (t % 3 == 0 && t < 200)
                w.spawnParticle(Particle.END_ROD, center.clone().add(0, 0.3, 0), 2, 1.2, 0.1, 1.2, 0.03, null, true);
            if (t >= 120 && t < 240 && t % 7 == 0) {
                double a = Math.random() * Math.PI * 2, d = 4 + Math.random() * 7;
                Firework f = firework(center.clone().add(Math.cos(a) * d, 0.5, Math.sin(a) * d), 1,
                    COLS[(int) (Math.random() * COLS.length)], COLS[(int) (Math.random() * COLS.length)]);
                Bukkit.getScheduler().runTaskLater(plugin, () -> { if (f.isValid()) f.detonate(); }, 14L + (long) (Math.random() * 10));
            }
            if (t == 165) {
                title("&#FCE300&l⚑ EVENT ⚑", "&f" + text, 3500);
                sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.1f, 1.0f);
                sound(Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2f, 1.0f);
            }
        }
    }

    // ------------------------------------------------------------------ welcome flight
    /** Spawn tour for new players: overview, then every place in config cutscene.join.stops, then into their own view. */
    private final class Join extends Scene {
        record Key(int t, org.bukkit.util.Vector pos, org.bukkit.util.Vector focus) { }
        record Stop(String name, String text, Location at) { }
        static final int OVER = 50, PER = 55, GLIDE = 22, FINAL = 45;
        final Player p;
        final Location center, end;
        final List<Stop> stops = new ArrayList<>();
        final List<Key> keys = new ArrayList<>();

        Join(Player p) {
            super(p.getWorld(), List.of(p), 10, 0);
            this.p = p;
            this.skippable = true;
            this.end = p.getEyeLocation();
            var cfg = plugin.getConfig();
            var cs = cfg.getConfigurationSection("cutscene.join.center");
            Location c0 = null;
            if (cs != null && Bukkit.getWorld(cs.getString("world", "")) == p.getWorld())
                c0 = new Location(p.getWorld(), cs.getDouble("x"), cs.getDouble("y"), cs.getDouble("z"));
            boolean atSpawn = c0 != null && c0.distanceSquared(p.getLocation()) < 150 * 150;
            this.center = atSpawn ? c0 : p.getLocation();
            if (atSpawn)
                for (Map<?, ?> m : cfg.getMapList("cutscene.join.stops")) {
                    try {
                        stops.add(new Stop(String.valueOf(m.get("name")), String.valueOf(m.get("text")),
                            new Location(w, num(m.get("x")), num(m.get("y")), num(m.get("z")))));
                    } catch (Exception ignored) { }
                }
            build();
        }

        static double num(Object o) { return o instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(o)); }

        org.bukkit.util.Vector orbit(double angDeg, double r, double h) {
            double yaw = Math.toRadians(end.getYaw() + 150 + angDeg);
            return center.toVector().add(new org.bukkit.util.Vector(-Math.sin(yaw) * r, h, Math.cos(yaw) * r));
        }

        void build() {
            org.bukkit.util.Vector cf = center.toVector().add(new org.bukkit.util.Vector(0, 2, 0));
            keys.add(new Key(0, orbit(0, 34, 26), cf));
            keys.add(new Key(OVER, orbit(70, 28, 20), cf));
            int t0 = OVER;
            for (Stop st : stops) {
                org.bukkit.util.Vector f = st.at.toVector().add(new org.bukkit.util.Vector(0, 1.3, 0));
                // look at the place from the spawn centre's side, a bit above
                org.bukkit.util.Vector out = center.toVector().subtract(st.at.toVector()).setY(0);
                if (out.lengthSquared() < 1) out = new org.bukkit.util.Vector(0, 0, 1);
                out.normalize();
                org.bukkit.util.Vector side = new org.bukkit.util.Vector(-out.getZ(), 0, out.getX());
                org.bukkit.util.Vector a1 = f.clone().add(out.clone().multiply(5)).add(side.clone().multiply(-1.4)).add(new org.bukkit.util.Vector(0, 1.0, 0));
                org.bukkit.util.Vector a2 = f.clone().add(out.clone().multiply(4.2)).add(side.clone().multiply(1.4)).add(new org.bukkit.util.Vector(0, 0.6, 0));
                keys.add(new Key(t0 + GLIDE, a1, f));
                keys.add(new Key(t0 + PER, a2, f));
                t0 += PER;
            }
            org.bukkit.util.Vector ef = end.toVector().add(end.getDirection().multiply(6));
            keys.add(new Key(t0 + FINAL, end.toVector(), ef));
        }

        int total() { return keys.get(keys.size() - 1).t(); }

        Key[] seg(int tick) {
            for (int i = 1; i < keys.size(); i++) if (tick <= keys.get(i).t()) return new Key[]{keys.get(i - 1), keys.get(i)};
            Key l = keys.get(keys.size() - 1);
            return new Key[]{l, l};
        }

        @Override Location camLoc(int tick) {
            Key[] k = seg(tick);
            double u = k[1].t() == k[0].t() ? 1 : ease((tick - k[0].t()) / (double) (k[1].t() - k[0].t()));
            org.bukkit.util.Vector pos = k[0].pos().clone().multiply(1 - u).add(k[1].pos().clone().multiply(u));
            org.bukkit.util.Vector fo = k[0].focus().clone().multiply(1 - u).add(k[1].focus().clone().multiply(u));
            Location at = aim(pos.toLocation(w), fo.toLocation(w));
            if (tick >= total() - 1) { at = end.clone().subtract(0, eyeH(), 0); }
            return at;
        }

        @Override Location focus(int tick) {
            if (tick > total() - FINAL) return null;          // final glide: no lifting, land exactly in the player's view
            Key[] k = seg(tick);
            double u = k[1].t() == k[0].t() ? 1 : ease((tick - k[0].t()) / (double) (k[1].t() - k[0].t()));
            return k[0].focus().clone().multiply(1 - u).add(k[1].focus().clone().multiply(u)).toLocation(w);
        }

        @Override void start() {
            len = total();             // length depends on the number of stops
            super.start();
        }

        @Override boolean ok() { return true; }

        @Override void begin() {
            p.sendActionBar(c("&7Sneak to skip"));
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.MASTER, 0.8f, 1.4f);
        }

        @Override void fx() {
            if (t == 8) {
                title("&#FCE300&lWELCOME", "&fto &#00A4FC&lChickenSMP", 2200);
                sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 1.0f);
            }
            for (int i = 0; i < stops.size(); i++) {
                int arrive = OVER + i * PER + 8;
                if (t == arrive) {
                    Stop st = stops.get(i);
                    title("&#FCE300&l" + st.name(), "&f" + st.text(), 2000);
                    sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.9f, 1.0f + i * 0.08f);
                }
            }
            int fin = total() - FINAL + 5;
            if (t == fin) title("", "&fType &#FCE300/help &fto get started", 2500);
            if (t == total() - 2) sound(Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        }
    }

    static double lerpAngle(double a, double b, double u) {
        double d = ((b - a) % 360 + 540) % 360 - 180;
        return a + d * u;
    }

    // ------------------------------------------------------------------ math
    static double lerp(double a, double b, double u) { return a + (b - a) * u; }
    static double ease(double u) { u = Math.max(0, Math.min(1, u)); return u * u * (3 - 2 * u); }
    static org.bukkit.util.Vector dir(double yaw, double pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new org.bukkit.util.Vector(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }
}
