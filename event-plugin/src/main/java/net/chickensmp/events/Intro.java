package net.chickensmp.events;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Camera flight around the arena for everyone in the event, right before the countdown. */
final class Intro {
    private final EventGame g;
    private final Map<UUID, Location> backLoc = new HashMap<>();
    private final Map<UUID, GameMode> backMode = new HashMap<>();
    private final Location focus;
    private final double span, startYaw;
    final int len;
    private ArmorStand cam;
    private int t;
    boolean running;

    Intro(EventGame g, int seconds) {
        this.g = g;
        this.len = Math.max(60, seconds * 20);
        Location sp = g.mode.spectate;
        Location tg = g.mode.lookAt != null ? g.mode.lookAt : sp.clone().add(sp.getDirection().multiply(10));
        this.focus = tg.clone();
        double dx = sp.getX() - tg.getX(), dz = sp.getZ() - tg.getZ();
        this.span = Math.max(8, Math.sqrt(dx * dx + dz * dz));
        this.startYaw = Math.toDegrees(Math.atan2(dx, -dz)) + 180;
    }

    private static double ease(double u) { u = Math.max(0, Math.min(1, u)); return u * u * (3 - 2 * u); }
    private static double lerp(double a, double b, double u) { return a + (b - a) * u; }

    private Location camLoc(int tick) {
        double u = ease(tick / (double) len);
        double ang = lerp(-40, 220, u), r = lerp(span * 1.9 + 10, span * 1.15 + 4, u), h = lerp(span * 1.1 + 12, span * 0.45 + 3, u);
        double yaw = Math.toRadians(startYaw + ang);
        Location eye = focus.clone().add(-Math.sin(yaw) * r, h, Math.cos(yaw) * r);
        Location at = eye.clone().subtract(0, cam != null ? cam.getEyeHeight() : 0.4, 0);
        Vector d = focus.toVector().subtract(eye.toVector());
        at.setDirection(d);
        return at;
    }

    private List<Player> viewers() {
        List<Player> l = new ArrayList<>();
        for (UUID id : backLoc.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) l.add(p);
        }
        return l;
    }

    void start() {
        running = true;
        cam = g.world.spawn(camLoc(0), ArmorStand.class, a -> {
            a.setPersistent(false);
            a.setInvisible(true);
            a.setMarker(true);
            a.setGravity(false);
            a.setSilent(true);
            a.setInvulnerable(true);
            a.setSmall(true);
        });
        g.toEvent(p -> {
            backLoc.put(p.getUniqueId(), p.getLocation());
            backMode.put(p.getUniqueId(), p.getGameMode());
            p.setGameMode(GameMode.SPECTATOR);
            g.plugin.allowTeleport(p, cam.getLocation());
            p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, SoundCategory.MASTER, 1.2f, 1.1f);
            p.showTitle(Title.title(Text.c(Text.YELLOW + "&l" + g.s.type.display.toUpperCase()), Text.c("&fGet ready!"),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(500))));
        });
    }

    /** Called every tick by the event loop. Returns true while the flight runs. */
    boolean tick() {
        if (!running) return false;
        if (t >= len || viewers().isEmpty()) { stop(); return false; }
        Location cl = camLoc(t);
        cam.teleport(cl);
        cam.setRotation(cl.getYaw(), cl.getPitch());
        for (Player p : viewers()) {
            if (p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
            if (p.getSpectatorTarget() != cam) {
                if (p.getLocation().distanceSquared(cl) > 4) g.plugin.allowTeleport(p, cl);
                p.setSpectatorTarget(cam);
            }
        }
        if (t % 4 == 0) g.world.spawnParticle(Particle.END_ROD, focus, 3, span * 0.6, 2, span * 0.6, 0.01);
        if (t == len / 2) for (Player p : viewers())
            p.showTitle(Title.title(net.kyori.adventure.text.Component.empty(), Text.c("&7" + g.s.type.about.get(0)),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2000), Duration.ofMillis(400))));
        if (t == len - 10) for (Player p : viewers()) p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, SoundCategory.MASTER, 1f, 1.2f);
        t++;
        return true;
    }

    /** One player leaves the event during the flight. */
    void drop(Player p) {
        if (backLoc.remove(p.getUniqueId()) == null) return;
        backMode.remove(p.getUniqueId());
        if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
    }

    void stop() {
        if (!running) return;
        running = false;
        for (Player p : viewers()) {
            if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
            GameMode gm = backMode.get(p.getUniqueId());
            if (gm != null) p.setGameMode(gm);
            g.plugin.allowTeleport(p, backLoc.get(p.getUniqueId()));
        }
        backLoc.clear();
        backMode.clear();
        if (cam != null) cam.remove();
    }
}
