package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;

/** 1v1 rounds on a small ring; everyone else waits on a platform next to it. Hits only knock back. */
final class SumoMode extends Mode {
    private final double rr;
    private final int waitZ;
    private Participant a, b;
    private int phase;      // 0 between rounds, 1 countdown, 2 fight
    private int phaseTicks;
    private int fightTicks;
    private int round;
    private final java.util.Map<java.util.UUID, Long> lastKnock = new java.util.HashMap<>();

    SumoMode(EventGame g) {
        super(g);
        rr = new double[]{5, 6, 7}[g.s.size];
        waitZ = (int) rr + 13;
        voidY = 59;
    }

    @Override
    void build(Build bd) {
        int y = 64;
        bd.disk(y, rr + 0.5, (p, d) -> {
            if (d > rr - 0.5) return Material.RED_CONCRETE;
            if (d > rr - 1.5) return Material.WHITE_CONCRETE;
            if (d < 1.5) return Material.PINK_CONCRETE;
            return Material.SMOOTH_SANDSTONE;
        });
        bd.underside(y, rr + 0.5, Material.SANDSTONE, Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE);
        Deco.island(bd, 0, y - 1, 0, rr - 1, (int) rr + 2, Deco.STONE_ROCK, null, Deco.seed(g));
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2 + Math.PI / 4;
            int px = (int) Math.round(Math.cos(ang) * (rr + 3)), pz = (int) Math.round(Math.sin(ang) * (rr + 3));
            Deco.pylon(bd, px, pz, y - 1, y + 4, Material.DARK_OAK_LOG, Material.STRIPPED_DARK_OAK_LOG, Material.SHROOMLIGHT, Material.PINK_STAINED_GLASS);
            Deco.island(bd, px, y - 1, pz, 1.6, 3, Deco.STONE_ROCK, null, Deco.seed(g) + i);
        }
        // waiting platform
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= 4.5) bd.set(x, y, waitZ + z, d > 3.6 ? Material.PINK_CONCRETE : Material.POLISHED_ANDESITE);
        }
        bd.ring(0, waitZ, 4.5, 5.6, y + 1, y + 1, Material.PINK_STAINED_GLASS);
        bd.ring(0, waitZ, 4.5, 5.6, y + 2, y + 4, Material.BARRIER);
        bd.label(0.5, y + 4.2, waitZ + 0.5, Text.PINK + "&lSUMO\n&fWait for your round", 1.4f);
        Deco.island(bd, 0, y, waitZ, 4.6, 5, Deco.STONE_ROCK, Material.MOSS_BLOCK, Deco.seed(g) + 9);
        spectate = look(0.5, y + 8, -rr - 9, 0.5, y, 0.5);
    }

    private Location waitSpot() {
        double a = Math.random() * Math.PI * 2, d = Math.random() * 2.5;
        return look(0.5 + Math.cos(a) * d, 65, waitZ + 0.5 + Math.sin(a) * d, 0.5, 65, 0.5);
    }

    @Override
    void place(List<Participant> alive) {
        for (Participant pa : alive) {
            Player p = pa.player();
            if (p == null) continue;
            g.toGame(p, waitSpot());
            kit(p, pa);
        }
    }

    @Override
    void begin() {
        phase = 0;
        phaseTicks = 30;
    }

    @Override
    void tick() {
        if (phase == 0) {
            if (--phaseTicks <= 0) next();
            return;
        }
        Player pa = a == null ? null : a.player(), pb = b == null ? null : b.player();
        if (phase == 1) {
            if (phaseTicks % 20 == 0 && phaseTicks > 0) {
                int n = phaseTicks / 20;
                for (Player p : new Player[]{pa, pb}) if (p != null) {
                    p.showTitle(Title.title(Text.c(Text.PINK + "&l" + n), Text.c("&fGet ready!"), Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(900), java.time.Duration.ZERO)));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.2f);
                }
            }
            if (--phaseTicks <= 0) {
                phase = 2;
                fightTicks = 0;
                for (Player p : new Player[]{pa, pb}) if (p != null) {
                    p.showTitle(Title.title(Text.c(Text.GREEN + "&lFIGHT!"), Text.c(""), Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(700), java.time.Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1f);
                }
            }
            return;
        }
        // fight
        fightTicks++;
        if (pa == null || !a.alive) { win(b); return; }
        if (pb == null || !b.alive) { win(a); return; }
        if (pa.getLocation().getY() < voidY + 2.5) { lose(a, b); return; }
        if (pb.getLocation().getY() < voidY + 2.5) { lose(b, a); return; }
        int limit = g.plugin.getConfig().getInt("sumo-round-seconds", 60) * 20;
        if (fightTicks >= limit) {
            double da = pa.getLocation().toVector().setY(0).distance(new org.bukkit.util.Vector(0.5, 0, 0.5));
            double db = pb.getLocation().toVector().setY(0).distance(new org.bukkit.util.Vector(0.5, 0, 0.5));
            g.toEvent(p -> Text.msg(p, "Time is up - the player closer to the middle wins the round."));
            if (da <= db) lose(b, a); else lose(a, b);
        }
    }

    private void next() {
        List<Participant> pool = new ArrayList<>(g.alive());
        if (pool.size() < 2) return;
        Collections.shuffle(pool);
        pool.sort(Comparator.comparingInt(p -> p.fights));
        a = pool.get(0);
        b = pool.get(1);
        a.fights++;
        b.fights++;
        round++;
        Player pa = a.player(), pb = b.player();
        if (pa == null || pb == null) { phase = 0; phaseTicks = 10; return; }
        g.toGame(pa, look(-1.5, 65, 0.5, 0.5, 65, 0.5));
        g.toGame(pb, look(2.5, 65, 0.5, 0.5, 65, 0.5));
        pa.setHealth(maxHealth(pa));
        pb.setHealth(maxHealth(pb));
        phase = 1;
        phaseTicks = 60;
        g.toEvent(p -> Text.msg(p, "Round " + Text.YELLOW + round + " &7- " + Text.PINK + a.name + " &7vs " + Text.PINK + b.name));
        g.plugin.getLogger().info("Sumo round " + round + " - " + a.name + " vs " + b.name);
        g.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
    }

    private static double maxHealth(Player p) {
        var at = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        return at == null ? 20 : at.getValue();
    }

    private void lose(Participant loser, Participant winner) {
        a = null;
        b = null;
        phase = 0;
        phaseTicks = 50;
        Player w = winner.player();
        g.eliminate(loser, w, "knocked off the ring");
        if (w != null && winner.alive && g.state == EventGame.State.RUNNING) {
            g.toGame(w, waitSpot());
            w.showTitle(Title.title(Text.c(Text.GREEN + "&lROUND WON"), Text.c("&fYou beat " + Text.PINK + loser.name)));
            w.playSound(w.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        }
    }

    /** The opponent disappeared (quit, kicked): the other one wins without a knock-out. */
    private void win(Participant winner) {
        a = null;
        b = null;
        phase = 0;
        phaseTicks = 40;
        if (winner != null && winner.alive) {
            Player w = winner.player();
            if (w != null) g.toGame(w, waitSpot());
        }
    }

    @Override
    void out(Participant pa) {
        if (pa == a) win(b);
        else if (pa == b) win(a);
    }

    @Override
    boolean frozen(Participant pa) {
        return phase == 1 && (pa == a || pa == b);
    }

    /** Hits never do damage; we push the victim ourselves (vanilla skips knockback for 0 damage). */
    @Override
    boolean damage(Participant victim, Participant attacker, EntityDamageEvent e) {
        if (phase != 2 || attacker == null) return false;
        boolean pair = (victim == a && attacker == b) || (victim == b && attacker == a);
        if (!pair || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return false;
        Player vp = victim.player(), ap = attacker.player();
        if (vp == null || ap == null) return false;
        Long last = lastKnock.get(attacker.id);
        if (last != null && g.tick - last < 9) return false;
        lastKnock.put(attacker.id, g.tick);
        org.bukkit.util.Vector dir = vp.getLocation().toVector().subtract(ap.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 1.0E-4) dir = ap.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-4) dir = new org.bukkit.util.Vector(1, 0, 0);
        dir.normalize().multiply(0.55 + (ap.isSprinting() ? 0.3 : 0));
        dir.setY(0.38);
        org.bukkit.util.Vector push = dir;
        // next tick, outside the attack handling (a cancelled hit would otherwise drop the push)
        org.bukkit.Bukkit.getScheduler().runTask(g.plugin, () -> {
            if (vp.isOnline() && phase == 2) vp.setVelocity(push);
        });
        try {
            vp.playHurtAnimation(0);
        } catch (Throwable ignored) {
        }
        g.world.playSound(vp.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 1f);
        g.world.spawnParticle(org.bukkit.Particle.CRIT, vp.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.1);
        g.lastHitBy.put(victim.id, attacker.id);
        g.lastHitAt.put(victim.id, g.tick);
        return false;
    }

    @Override
    Location revivePoint(Participant pa) {
        return waitSpot();
    }

    @Override
    String bar(Participant pa) {
        if (phase >= 1 && a != null && b != null) {
            int left = Math.max(0, g.plugin.getConfig().getInt("sumo-round-seconds", 60) - fightTicks / 20);
            return g.s.type.title() + " &7• &fRound " + round + " &7• " + Text.PINK + a.name + " &7vs " + Text.PINK + b.name + " &7• " + Text.YELLOW + Text.time(left);
        }
        return g.s.type.title() + " &7• &f" + g.alive().size() + " left &7• &fnext round soon";
    }

    @Override
    List<Participant> timeUp() {
        List<Participant> alive = new ArrayList<>(g.alive());
        alive.sort(Comparator.comparingInt(p -> -p.kills));
        return alive;
    }
}
