package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** A freshly generated jump course with checkpoints. First three at the gold finish win. */
final class ParkourMode extends Mode {
    private static final Material[] COLORS = {Material.CYAN_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE,
        Material.PURPLE_CONCRETE, Material.MAGENTA_CONCRETE, Material.PINK_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE};
    private final int jumps;
    private final Map<Long, Integer> checkpointBlocks = new HashMap<>();
    private final List<Location> checkpoints = new ArrayList<>();
    private final Set<Long> finishBlocks = new HashSet<>();
    private Location start;
    Location finish;

    ParkourMode(EventGame g) {
        super(g);
        jumps = new int[]{20, 30, 42}[g.s.size];
        voidY = -64; // handled per player (checkpoint height)
    }

    int checkpointCount() {
        return checkpoints.size();
    }

    @Override
    void build(Build b) {
        Random rnd = new Random();
        int y0 = 64;
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) b.set(x, y0, z, x == 3 ? Material.ORANGE_CONCRETE : Material.LIGHT_GRAY_CONCRETE);
        b.label(0.5, y0 + 3.6, 0.5, Text.GREEN + "&lPARKOUR RACE\n&fRun to the gold finish!", 1.4f);
        Deco.gate(b, 3, y0, 3, 4, Material.POLISHED_BLACKSTONE_BRICKS, Material.ORANGE_CONCRETE, Material.SHROOMLIGHT);
        Deco.island(b, 0, y0, 0, 4.6, 6, Deco.STONE_ROCK, Material.MOSS_BLOCK, Deco.seed(g));
        start = at(0.5, y0 + 1, 0.5);
        int cx = 3, cy = y0, cz = 0, cpY = y0;
        int every = 8, section = 0;
        for (int i = 1; i <= jumps; i++) {
            int dy;
            int rel = cy - cpY;
            int roll = rnd.nextInt(4);
            if (rel <= -3) dy = roll < 2 ? 0 : 1;
            else if (rel >= 6) dy = roll < 2 ? -1 : 0;
            else dy = roll == 0 ? -1 : roll == 3 ? 1 : 0;
            int dz = rnd.nextInt(5) - 2;
            if (cz + dz > 6 || cz + dz < -6) dz = -dz;
            double maxD = dy == 1 ? 3.2 : dy == 0 ? 4.2 : 4.6;
            int dx = 2;
            for (int t = 0; t < 10; t++) {
                int cand = 2 + rnd.nextInt(3);
                double d = Math.sqrt(cand * cand + dz * dz);
                if (d <= maxD && d >= 2.3) { dx = cand; break; }
            }
            if (Math.sqrt(dx * dx + dz * dz) > maxD) dz = 0;
            cx += dx;
            cy += dy;
            cz += dz;
            boolean cp = i % every == 0 && i < jumps;
            if (cp) {
                section++;
                int n = checkpoints.size() + 1;
                cx += 1; // jump lands on the near edge of the 3x3 platform
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                    b.set(cx + x, cy, cz + z, Material.LIME_CONCRETE);
                    checkpointBlocks.put(Build.key(cx + x, cy, cz + z), n);
                }
                b.label(cx + 0.5, cy + 2.4, cz + 0.5, Text.GREEN + "&lCHECKPOINT " + n, 1.1f);
                Deco.island(b, cx, cy, cz, 1.9, 3, Deco.STONE_ROCK, Material.MOSS_BLOCK, Deco.seed(g) + n);
                checkpoints.add(look(cx + 0.5, cy + 1, cz + 0.5, cx + 10.5, cy + 1, cz + 0.5));
                cx += 1;
                cpY = cy;
            } else {
                b.set(cx, cy, cz, COLORS[section % COLORS.length]);
            }
        }
        int fx = cx + 4;
        finish = at(fx + 0.5, cy + 1, cz + 0.5);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            b.set(fx + x, cy, cz + z, Math.abs(x) == 2 || Math.abs(z) == 2 ? Material.GOLD_BLOCK : Material.RAW_GOLD_BLOCK);
            finishBlocks.add(Build.key(fx + x, cy, cz + z));
        }
        b.label(fx + 0.5, cy + 6.4, cz + 0.5, Text.YELLOW + "&lFINISH", 1.8f);
        for (int k = 1; k <= 4; k++) {
            b.set(fx - 2, cy + k, cz - 2, Material.GOLD_BLOCK);
            b.set(fx - 2, cy + k, cz + 2, Material.GOLD_BLOCK);
        }
        for (int z = -2; z <= 2; z++) b.set(fx - 2, cy + 5, cz + z, z == 0 ? Material.SHROOMLIGHT : Material.YELLOW_CONCRETE);
        Deco.island(b, fx, cy, cz, 3.2, 5, Deco.STONE_ROCK, Material.MOSS_BLOCK, Deco.seed(g) + 99);
        spectate = look(-6.5, y0 + 10, 0.5, 12.5, y0, 0.5);
    }

    @Override
    void place(List<Participant> alive) {
        List<Participant> list = new ArrayList<>(alive);
        Collections.shuffle(list);
        for (int i = 0; i < list.size(); i++) {
            Participant pa = list.get(i);
            pa.cp = start;
            pa.checkpoint = 0;
            Player p = pa.player();
            if (p == null) continue;
            double x = -2.5 + (i % 4) * 1.5, z = -2.5 + ((i / 4) % 4) * 1.5;
            g.toGame(p, look(x + 0.5, 65, z + 0.5, 40, 65, z + 0.5));
            kit(p, pa);
        }
    }

    @Override
    void kit(Player p, Participant pa) {
        p.getInventory().clear();
        p.getInventory().setItem(0, Items.tool(Material.HEART_OF_THE_SEA, "checkpoint", Text.GREEN + "&lBACK TO CHECKPOINT", "&7Right-click to go back", "&7to your last checkpoint."));
        p.getInventory().setItem(8, Items.tool(Material.RED_DYE, "leave", Text.RED + "&lLEAVE EVENT", "&7Right-click to leave."));
    }

    @Override
    boolean race() {
        return true;
    }

    void back(Participant pa) {
        Player p = pa.player();
        if (p == null || pa.finishedAt >= 0) return;
        Location to = pa.cp == null ? start : pa.cp;
        g.tp(p, to);
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
    }

    @Override
    void tick() {
        int need = Math.min(3, (int) g.players.values().stream().filter(p -> !p.left).count());
        for (Participant pa : g.alive()) {
            if (pa.finishedAt >= 0) continue;
            Player p = pa.player();
            if (p == null) continue;
            Location l = p.getLocation();
            Location cp = pa.cp == null ? start : pa.cp;
            if (l.getY() < cp.getY() - 7) {
                back(pa);
                continue;
            }
            if (!p.isOnGround()) continue;
            long k = Build.key(l.getBlockX(), (int) Math.floor(l.getY() - 0.05), l.getBlockZ());
            Integer n = checkpointBlocks.get(k);
            if (n != null && n > pa.checkpoint) {
                pa.checkpoint = n;
                pa.cp = checkpoints.get(n - 1);
                p.showTitle(Title.title(Text.c(""), Text.c(Text.GREEN + "Checkpoint " + n + "/" + checkpoints.size()),
                    Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(900), java.time.Duration.ofMillis(300))));
                p.playSound(l, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
                g.world.spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 0.5, 0), 12, 0.6, 0.4, 0.6, 0);
            }
            if (finishBlocks.contains(k)) {
                pa.finishedAt = g.tick;
                g.finishers.add(pa);
                int place = g.finishers.size();
                String time = Text.time((int) (g.runTicks / 20));
                g.toEvent(o -> Text.msg(o, Text.YELLOW + pa.name + " &ffinished " + Text.place(place) + " &7(" + time + ")"));
                g.plugin.getLogger().info(pa.name + " finished #" + place + " (" + time + ")");
                p.showTitle(Title.title(Text.c(Text.place(place) + " &fPLACE"), Text.c("&fTime: " + Text.YELLOW + time)));
                p.playSound(l, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                g.firework(l);
                p.getInventory().clear();
                if (g.finishers.size() >= need) {
                    g.endRanking(timeUp(), "");
                    return;
                }
            }
        }
    }

    @Override
    Location revivePoint(Participant pa) {
        return pa.cp == null ? start : pa.cp;
    }

    @Override
    String bar(Participant pa) {
        String cp = pa.finishedAt >= 0 ? Text.GREEN + "Finished!" : "&fCheckpoint " + pa.checkpoint + "/" + checkpoints.size();
        return g.s.type.title() + " &7• " + cp + " &7• &f" + g.finishers.size() + " finished &7• " + Text.YELLOW + Text.time(g.secondsLeft());
    }

    /** Finishers in order, then everyone else by checkpoint and distance. */
    @Override
    List<Participant> timeUp() {
        List<Participant> out = new ArrayList<>(g.finishers);
        List<Participant> rest = new ArrayList<>();
        for (Participant p : g.alive()) if (p.finishedAt < 0) rest.add(p);
        rest.sort(Comparator.comparingInt((Participant p) -> -p.checkpoint).thenComparingDouble(p -> {
            Player pl = p.player();
            return pl == null ? 0 : -pl.getLocation().getX();
        }));
        out.addAll(rest);
        return out;
    }
}
