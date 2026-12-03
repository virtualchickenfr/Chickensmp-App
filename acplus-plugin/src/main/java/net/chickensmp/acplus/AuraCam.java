package net.chickensmp.acplus;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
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
 * "Aura farming" cutscene: every online player's camera flies around one player
 * (a mannequin copy with his real skin and gear) while the aura builds up and explodes.
 * Viewers are put in spectator mode on one shared camera entity and restored afterwards
 * (also after a quit or a crash: return point stored in the player's PDC).
 */
public final class AuraCam implements Listener, CommandExecutor {
    private static final int LEN = 250;          // ticks of camera work
    private static final int OUTRO = 50;         // ticks of title after the camera stops
    private static final LegacyComponentSerializer LEGACY =
        LegacyComponentSerializer.builder().character('&').hexCharacter('#').hexColors().build();

    private final SusPlugin plugin;
    private final NamespacedKey key;
    private Show show;

    public AuraCam(SusPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "aura_return");
    }

    static Component c(String s) { return LEGACY.deserialize(s); }

    // ------------------------------------------------------------------ command
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            s.sendMessage(c("&#A303F9&lAURA &r&7» &f/aura <player> [me] &7| &f/aura stop"));
            return true;
        }
        if (a[0].equalsIgnoreCase("stop")) {
            if (show != null) { show.end(); s.sendMessage(c("&#A303F9&lAURA &r&7» &fStopped.")); }
            else s.sendMessage(c("&#A303F9&lAURA &r&7» &fNothing is playing."));
            return true;
        }
        if (show != null) { s.sendMessage(c("&#A303F9&lAURA &r&7» &#FC0000Already playing.")); return true; }
        Player target = Bukkit.getPlayerExact(a[0]);
        if (target == null) { s.sendMessage(c("&#A303F9&lAURA &r&7» &#FC0000Player not online.")); return true; }
        if (blocked(target)) { s.sendMessage(c("&#A303F9&lAURA &r&7» &#FC0000That player can't be filmed right now.")); return true; }
        List<Player> viewers = new ArrayList<>();
        boolean onlyMe = a.length > 1 && a[1].equalsIgnoreCase("me") && s instanceof Player;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (onlyMe && p != s && p != target) continue;
            if (blocked(p) || bedrock(p)) continue;
            viewers.add(p);
        }
        show = new Show(target, viewers);
        show.start();
        s.sendMessage(c("&#A303F9&lAURA &r&7» &fPlaying for &#FCE300" + viewers.size() + " &fplayers."));
        return true;
    }

    private static boolean blocked(Player p) {
        String w = p.getWorld().getName();
        return w.startsWith("chickensmp_event_") || w.startsWith("chickenauth_limbo") || p.isDead();
    }

    private static boolean bedrock(Player p) {
        return p.getUniqueId().getMostSignificantBits() == 0L; // Floodgate UUIDs start with zeros
    }

    public void shutdown() { if (show != null) show.end(); }

    // ------------------------------------------------------------------ safety
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (show != null && show.viewers.contains(e.getPlayer())) show.restore(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.getPersistentDataContainer().has(key, PersistentDataType.STRING))
            Bukkit.getScheduler().runTaskLater(plugin, () -> restoreFromPdc(p), 5L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTp(PlayerTeleportEvent e) {
        // Spectators may not leave the camera with the hotbar teleport menu.
        if (show != null && show.viewers.contains(e.getPlayer()) && e.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE)
            e.setCancelled(true);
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
            plugin.getLogger().warning("Aura restore failed for " + p.getName() + ": " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------ the show
    private final class Show {
        final Player target;
        final String name;
        final List<Player> viewers;
        final Map<Player, String> back = new HashMap<>();
        final World w;
        final Location base;      // feet of the actor
        final double face;        // actor yaw in degrees
        Mannequin actor;
        ArmorStand cam;
        TextDisplay word;
        BukkitTask task;
        int t;

        Show(Player target, List<Player> viewers) {
            this.target = target;
            this.name = target.getName();
            this.viewers = new ArrayList<>(viewers);
            Location l = target.getLocation();
            this.w = l.getWorld();
            this.base = new Location(w, l.getBlockX() + 0.5, l.getY(), l.getBlockZ() + 0.5);
            this.face = l.getYaw();
        }

        final List<Location> lights = new ArrayList<>();

        void light(boolean on) {
            if (on && lights.isEmpty()) {
                org.bukkit.util.Vector f = dir(face, 0);
                for (Location l : new Location[]{base.clone().add(0, 2.2, 0), base.clone().add(f.getX() * 1.6, 1.4, f.getZ() * 1.6),
                        base.clone().add(-f.getX() * 1.6, 1.0, -f.getZ() * 1.6)})
                    if (l.getBlock().getType().isAir()) lights.add(l.getBlock().getLocation());
            }
            var data = Material.LIGHT.createBlockData(b -> ((org.bukkit.block.data.Levelled) b).setLevel(13));
            for (Player p : viewers) if (p.isOnline())
                for (Location l : lights) p.sendBlockChange(l, on ? data : l.getBlock().getBlockData());
        }

        void start() {
            actor = w.spawn(base.clone().setDirection(dir(face, 0)), Mannequin.class, m -> {
                m.setPersistent(false);
                m.setInvulnerable(true);
                m.setSilent(true);
                m.setGravity(false);
                m.setCollidable(false);
                m.setImmovable(true);
                m.setCustomNameVisible(false);
                try { m.setDescription(null); } catch (Exception ignored) { }
                try { m.setProfile(ResolvableProfile.resolvableProfile(target.getPlayerProfile())); } catch (Exception ignored) { }
                EntityEquipment from = target.getEquipment(), to = m.getEquipment();
                if (from != null && to != null)
                    for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND})
                        to.setItem(s, from.getItem(s));
                m.setBodyYaw((float) face);
            });
            if (!target.getPlayerProfile().hasTextures()) {
                final Mannequin m = actor;
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    var prof = Bukkit.createProfile(target.getName());
                    boolean ok = false;
                    try { ok = prof.complete(true, true); } catch (Throwable ex) { plugin.getLogger().info("Aura skin lookup failed: " + ex); }
                    plugin.getLogger().info("Aura skin lookup for " + target.getName() + ": " + ok + " textures=" + prof.hasTextures());
                    if (!prof.hasTextures()) mojangSkin(prof, target.getName());
                    if (prof.hasTextures())
                        Bukkit.getScheduler().runTask(plugin, () -> { if (m.isValid()) m.setProfile(ResolvableProfile.resolvableProfile(prof)); });
                });
            }
            cam = w.spawn(camLoc(0), ArmorStand.class, a -> {
                a.setPersistent(false);
                a.setInvisible(true);
                a.setMarker(true);
                a.setGravity(false);
                a.setSilent(true);
                a.setInvulnerable(true);
                a.setSmall(true);
            });
            for (Player p : viewers) for (Player o : viewers) if (p != o) p.hidePlayer(plugin, o);
            for (Player p : viewers) {
                Location l = p.getLocation();
                String v = l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch()
                    + ";" + p.getGameMode().name() + ";" + p.getAllowFlight() + ";" + p.isFlying();
                back.put(p, v);
                p.getPersistentDataContainer().set(key, PersistentDataType.STRING, v);
                p.closeInventory();
                p.setGameMode(GameMode.SPECTATOR);
                p.teleport(cam.getLocation());
                p.setPlayerTime(17800, false);
                p.showTitle(Title.title(Component.empty(), c("&7&o" + name + " is locking in..."),
                    Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(1800), Duration.ofMillis(600))));
            }
            sound(Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 0.6f);
            sound(Sound.AMBIENT_SOUL_SAND_VALLEY_MOOD, 2f, 0.7f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> light(true), 3L);
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }

        // ---- camera path (relative to the actor) ----
        Location camLoc(int tick) {
            double ang, r, h, lookH;
            if (tick < 60) {                      // low-angle close-up, rising from the feet to the face
                double u = ease(tick / 60.0);
                ang = lerp(-50, -25, u); r = lerp(2.0, 2.7, u); h = lerp(0.25, 1.35, u); lookH = lerp(0.9, 1.6, u);
            } else if (tick < 175) {              // full orbit, slowly climbing
                double u = ease((tick - 60) / 115.0);
                ang = lerp(-25, 335, u); r = lerp(2.7, 4.3, u); h = lerp(1.35, 2.7, u); lookH = 1.55;
            } else if (tick < 215) {              // push in to the face
                double u = ease((tick - 175) / 40.0);
                ang = lerp(335, 360, u); r = lerp(4.3, 1.55, u); h = lerp(2.7, 1.62, u); lookH = lerp(1.55, 1.62, u);
            } else {                              // climax: snap back and up
                double u = 1 - Math.pow(1 - Math.min(1, (tick - 215) / 35.0), 3);
                ang = 360 + 25 * u; r = lerp(1.55, 5.2, u); h = lerp(1.62, 3.4, u); lookH = lerp(1.62, 1.3, u);
            }
            double yaw = Math.toRadians(face + ang);
            // Minecraft: direction of yaw y is (-sin y, cos y); the camera sits in front of the actor at ang = 0
            double x = -Math.sin(yaw) * r, z = Math.cos(yaw) * r;
            Location eye = base.clone().add(x, h, z);
            Location look = base.clone().add(0, lookH, 0);
            Location at = eye.clone().subtract(0, eyeH(), 0);
            at.setDirection(look.toVector().subtract(eye.toVector()));
            return at;
        }

        double eyeH() { return cam != null ? cam.getEyeHeight() : 0.4; }

        void tick() {
            if (t >= LEN + OUTRO) { end(); return; }
            if (!actor.isValid()) { end(); return; }
            if (t < LEN) {
                Location cl = camLoc(t);
                cam.teleport(cl);
                cam.setRotation(cl.getYaw(), cl.getPitch());
                cam.setHeadPose(new org.bukkit.util.EulerAngle(Math.toRadians(cl.getPitch()), 0, 0));
                for (Player p : viewers) {
                    if (!p.isOnline()) continue;
                    if (p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
                    if (p.getSpectatorTarget() != cam) {
                        if (p.getLocation().distanceSquared(cl) > 4) p.teleport(cl);
                        p.setSpectatorTarget(cam);
                    }
                }
            }
            actorAnim();
            effects();
            t++;
        }

        void actorAnim() {
            // head slightly down while the aura builds, lifts at the push-in
            float pitch = t < 175 ? 12f : t < 215 ? (float) lerp(12, -6, ease((t - 175) / 40.0)) : -6f;
            float yaw = (float) face;
            Location l = base.clone();
            l.setYaw(yaw); l.setPitch(pitch);
            actor.teleport(l);
            actor.setRotation(yaw, pitch);
        }

        Color aura() {
            if (t < 120) return Color.fromRGB(0x00A4FC);
            if (t < 215) return Color.fromRGB(0xA303F9);
            return Color.fromRGB(0xFCE300);
        }

        void effects() {
            if (t >= LEN + 10) return;
            double power = t < 60 ? 0.6 : t < 120 ? 1.0 : t < 175 ? 1.4 : t < 215 ? 2.0 : 1.2;
            Color col = aura();
            // thin aura flames rising around the body (kept off the face)
            for (int k = 0; k < 3; k++) {
                double ph = t * 0.21 + k * Math.PI * 2 / 3;
                for (int j = 0; j < 2; j++) {
                    double y = (t * 0.075 + k * 0.7 + j * 1.05) % 2.1;
                    if (t >= 178 && t < 222 || t >= 165 && y > 1.1 && t < 222) continue;   // keep the face clear while the camera is close
                    double rr = 0.62 - 0.12 * (y / 2.1) + 0.06 * Math.sin(t * 0.13 + k);
                    w.spawnParticle(Particle.DUST_COLOR_TRANSITION, base.clone().add(Math.cos(ph + j) * rr, y, Math.sin(ph + j) * rr), 1, 0, 0, 0, 0,
                        new Particle.DustTransition(col, Color.WHITE, (float) (0.7 + 0.25 * power)), true);
                }
            }
            if (t % 3 == 0) w.spawnParticle(Particle.SOUL, base.clone().add(0, 0.2, 0), 1, 0.5, 0.1, 0.5, 0.03, null, true);
            if (t % 2 == 0) w.spawnParticle(Particle.DUST, base.clone().add(0, 0.9, 0), (int) (2 * power), 0.55, 0.7, 0.55, 0,
                new Particle.DustOptions(col, 0.45f), true);
            // flame ring on the floor
            if (t % 3 == 0) {
                int n = (int) (12 + 6 * power);
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n + t * 0.05;
                    w.spawnParticle(t >= 120 ? Particle.SOUL_FIRE_FLAME : Particle.FLAME,
                        base.clone().add(Math.cos(a) * 1.25, 0.05, Math.sin(a) * 1.25), 1, 0, 0.02, 0, 0.004, null, true);
                }
            }
            // wind: ash blowing sideways, small gusts, a few fireflies
            if (t % 2 == 0) w.spawnParticle(Particle.WHITE_ASH, base.clone().add(0, 1.2, 0), (int) (4 * power), 3.0, 1.2, 3.0, 0.02, null, true);
            if (t % 12 == 0) w.spawnParticle(Particle.SMALL_GUST, base.clone().add(0, 0.3, 0), 1, 1.6, 0.1, 1.6, 0, null, true);
            if (t % 4 == 0) w.spawnParticle(Particle.FIREFLY, base.clone().add(0, 1.3, 0), 1, 2.2, 1.0, 2.2, 0, null, true);
            // glyphs pulled into him
            if (t % 2 == 0) w.spawnParticle(Particle.ENCHANT, base.clone().add(0, 1.2, 0), (int) (5 * power), 0.2, 0.4, 0.2, 2.0, null, true);
            if (t >= 175 && t < 215 && t % 2 == 0) w.spawnParticle(Particle.ELECTRIC_SPARK, base.clone().add(0, 0.6, 0), 3, 0.5, 0.4, 0.5, 0.05, null, true);

            // heartbeat while it builds
            if (t < 175 && t % 20 == 0) sound(Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.9f + (float) (t / 400.0));
            if (t == 60) { pulse(2.5, col); sound(Sound.BLOCK_BELL_RESONATE, 1.6f, 0.7f); }
            if (t == 120) { pulse(3.5, col); sound(Sound.ITEM_TRIDENT_THUNDER, 1.4f, 0.6f); sound(Sound.BLOCK_BEACON_POWER_SELECT, 1.5f, 0.5f); }
            if (t == 175) sound(Sound.BLOCK_PORTAL_TRIGGER, 0.9f, 1.6f);
            if (t == 213) sound(Sound.ENTITY_WARDEN_SONIC_CHARGE, 1.5f, 1.2f);
            if (t == 215) climax();
            if (t > 215 && t < 225) ring(1.0 + (t - 215) * 0.7, Color.fromRGB(0xFCE300), 40);
            if (t == LEN) outro();
        }

        void climax() {
            w.strikeLightningEffect(base.clone().subtract(dir(face, 0).multiply(2.5)));
            w.spawnParticle(Particle.FLASH, base.clone().add(0, 1.2, 0), 2, 0, 0, 0, 0, Color.WHITE, true);
            Bukkit.getScheduler().runTaskLater(plugin, () -> w.spawnParticle(Particle.TOTEM_OF_UNDYING, base.clone().add(0, 1.1, 0), 90, 0.3, 0.6, 0.3, 0.8, null, true), 6L);
            w.spawnParticle(Particle.SONIC_BOOM, base.clone().add(0, 1.0, 0), 1, 0, 0, 0, 0, null, true);
            Bukkit.getScheduler().runTaskLater(plugin, () -> w.spawnParticle(Particle.EXPLOSION, base.clone().add(0, 0.4, 0), 5, 1.4, 0.2, 1.4, 0, null, true), 7L);
            sound(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.4f, 0.8f);
            sound(Sound.ITEM_TOTEM_USE, 1.2f, 1.0f);
            sound(Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.4f);
            word = w.spawn(base.clone().add(0, 2.55, 0), TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setShadowed(true);
                d.setSeeThrough(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.text(c("&#FCE300&l∞ &#FFFFFF&lA&#FFF3A6&lU&#FCE300&lR&#F9B800&lA &#FCE300&l∞"));
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.01f), new AxisAngle4f()));
            });
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (word == null || !word.isValid()) return;
                word.setInterpolationDelay(0);
                word.setInterpolationDuration(8);
                word.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.4f), new AxisAngle4f()));
            }, 2L);
            for (Player p : viewers)
                if (p.isOnline()) p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 1, 0, false, false, false));
        }

        void outro() {
            for (Player p : viewers) {
                if (!p.isOnline()) continue;
                p.showTitle(Title.title(c("&#FCE300&l" + name.toUpperCase(Locale.ROOT)), c("&f+&#FCE300&l1,000,000 &f&lAURA"),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2200), Duration.ofMillis(500))));
            }
            sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.1f, 1.0f);
        }

        void pulse(double radius, Color col) {
            for (int i = 0; i < 6; i++) {
                final int k = i;
                Bukkit.getScheduler().runTaskLater(plugin, () -> ring(0.6 + radius * (k + 1) / 6.0, col, 30), i);
            }
            Material floor = base.clone().add(0, -0.5, 0).getBlock().getType();
            if (floor.isSolid())
                w.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.1, 0), 40, 1.2, 0.05, 1.2, 0.2, floor.createBlockData(), true);
        }

        void ring(double r, Color col, int n) {
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                w.spawnParticle(Particle.DUST, base.clone().add(Math.cos(a) * r, 0.15, Math.sin(a) * r), 1, 0, 0, 0, 0,
                    new Particle.DustOptions(col, 1.6f), true);
            }
        }

        void sound(Sound s, float vol, float pitch) {
            for (Player p : viewers) if (p.isOnline()) p.playSound(p.getLocation(), s, SoundCategory.MASTER, vol, pitch);
        }

        void restore(Player p) {
            String v = back.remove(p);
            if (v == null) return;
            for (Player o : Bukkit.getOnlinePlayers()) { if (o != p) { p.showPlayer(plugin, o); o.showPlayer(plugin, p); } }
            if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
            restoreFromPdc(p);
        }

        void end() {
            if (task != null) task.cancel();
            light(false);
            for (Player p : new ArrayList<>(viewers)) if (p.isOnline()) restore(p);
            if (actor != null) actor.remove();
            if (cam != null) cam.remove();
            if (word != null) word.remove();
            show = null;
        }
    }

    /** Fallback when Paper can't complete the profile (offline-mode server): ask Mojang directly. */
    private void mojangSkin(com.destroystokyo.paper.profile.PlayerProfile prof, String name) {
        try {
            var http = java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            var r1 = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
                .timeout(Duration.ofSeconds(5)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (r1.statusCode() != 200) return;
            String id = com.google.gson.JsonParser.parseString(r1.body()).getAsJsonObject().get("id").getAsString();
            var r2 = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false"))
                .timeout(Duration.ofSeconds(5)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (r2.statusCode() != 200) return;
            for (var e : com.google.gson.JsonParser.parseString(r2.body()).getAsJsonObject().getAsJsonArray("properties")) {
                var o = e.getAsJsonObject();
                if (o.get("name").getAsString().equals("textures"))
                    prof.setProperty(new com.destroystokyo.paper.profile.ProfileProperty("textures", o.get("value").getAsString(),
                        o.has("signature") ? o.get("signature").getAsString() : null));
            }
        } catch (Exception ex) {
            plugin.getLogger().info("Aura skin from Mojang failed: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------ math
    static double lerp(double a, double b, double u) { return a + (b - a) * u; }
    static double ease(double u) { u = Math.max(0, Math.min(1, u)); return u * u * (3 - 2 * u); }
    static org.bukkit.util.Vector dir(double yaw, double pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new org.bukkit.util.Vector(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }
}
