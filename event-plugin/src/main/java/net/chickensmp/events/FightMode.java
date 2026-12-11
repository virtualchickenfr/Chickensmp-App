package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;

/**
 * Free For All and Team Fight on fresh vanilla terrain: a new random world for every event,
 * a world border around a land spot that shrinks during the game, the chosen PvP kit.
 */
final class FightMode extends Mode {
    static final String[] TEAM_NAMES = {"Red", "Blue", "Green", "Yellow"};
    static final String[] TEAM_COLORS = {Text.RED, Text.BLUE, Text.GREEN, Text.YELLOW};

    private final boolean teams;
    /** Built arena (Arena.java) instead of vanilla terrain. */
    final boolean arena;
    private final int floorR;
    private Build built;
    private final int r;
    private int teamCount;
    private final Random rnd = new Random();
    int cx, cz;
    private boolean shrinking;

    FightMode(EventGame g) {
        super(g);
        teams = g.s.type == GameType.TEAMS;
        arena = g.s.arena;
        floorR = Arena.radius(g.s.size);
        r = arena ? floorR + 1 : new int[]{55, 85, 120}[Math.max(0, Math.min(2, g.s.size))] + (teams ? 10 : 0);
        teamCount = Math.max(2, Math.min(4, g.s.teams));
        voidY = arena ? Arena.Y - 40 : -80;
    }

    @Override
    boolean natural() {
        return !arena;
    }

    @Override
    Kit kit() {
        Kit[] k = Kit.values();
        return k[Math.max(0, Math.min(k.length - 1, g.s.kit))];
    }

    int teamCount() {
        return teamCount;
    }

    static String teamName(int t) {
        return t < 0 ? "?" : TEAM_COLORS[t] + "&l" + TEAM_NAMES[t].toUpperCase();
    }

    @Override
    void build(Build b) {
        if (!arena) return; // the arena is the generated terrain
        built = b;
        Arena.build(b, floorR, teams ? teamCount : 4, Deco.seed(g));
        cx = 0;
        cz = 0;
        spectate = look(0.5, Arena.Y + 26, -(floorR + 8), 0.5, Arena.Y + 1, 0.5);
    }

    // ------------------------------------------------------------ terrain

    /** Finds a land spot (not ocean) near the world spawn, loads it off the main thread, sets the border. */
    @Override
    void prepareTerrain(Runnable done) {
        if (arena) { done.run(); return; }
        if (g.presetSpot != null) {
            g.plugin.getLogger().info("Event arena at " + g.presetSpot[0] + " " + g.presetSpot[1] + " (spare world, already generated), loading the area...");
            loadArea(g.presetSpot[0], g.presetSpot[1], done);
            return;
        }
        Location sp = g.world.getSpawnLocation();
        int step = r * 3;
        int[][] offs = {{0, 0}, {step, 0}, {-step, 0}, {0, step}, {0, -step}, {step, step}, {-step, -step}, {step, -step}};
        tryCandidate(sp.getBlockX(), sp.getBlockZ(), offs, 0, done);
    }

    private void tryCandidate(int bx, int bz, int[][] offs, int i, Runnable done) {
        int x = bx + offs[i][0], z = bz + offs[i][1];
        int d = (int) (r * 0.6);
        int[][] pts = {{0, 0}, {d, 0}, {-d, 0}, {0, d}, {0, -d}, {d, d}, {-d, -d}, {d, -d}, {-d, d}};
        int[] left = {pts.length};
        for (int[] p : pts) {
            int px = x + p[0], pz = z + p[1];
            g.world.getChunkAtAsync(px >> 4, pz >> 4, true).whenComplete((c, err) -> Bukkit.getScheduler().runTask(g.plugin, () -> {
                if (--left[0] > 0 || g.state != EventGame.State.BUILDING) return;
                int wet = 0;
                for (int[] q : pts) if (bad(g.world.getHighestBlockAt(x + q[0], z + q[1], HeightMap.MOTION_BLOCKING_NO_LEAVES))) wet++;
                if (wet <= 2 || i + 1 >= offs.length) {
                    g.plugin.getLogger().info("Event arena at " + x + " " + z + " (" + wet + "/9 water samples), loading the area...");
                    loadArea(x, z, done);
                } else tryCandidate(bx, bz, offs, i + 1, done);
            }));
        }
    }

    private void loadArea(int x, int z, Runnable done) {
        cx = x;
        cz = z;
        int pad = r + 16;
        int c0x = (x - pad) >> 4, c1x = (x + pad) >> 4, c0z = (z - pad) >> 4, c1z = (z + pad) >> 4;
        int[] left = {(c1x - c0x + 1) * (c1z - c0z + 1)};
        for (int a = c0x; a <= c1x; a++) for (int b = c0z; b <= c1z; b++) {
            int ca = a, cb = b;
            g.world.getChunkAtAsync(ca, cb, true).whenComplete((c, err) -> Bukkit.getScheduler().runTask(g.plugin, () -> {
                if (g.world.equals(Bukkit.getWorld(g.world.getName()))) g.world.addPluginChunkTicket(ca, cb, g.plugin);
                if (--left[0] == 0 && g.state == EventGame.State.BUILDING) ready(done);
            }));
        }
    }

    /** The border goes up when the game starts (the waiting lobby is somewhere else in this world). */
    private void border() {
        WorldBorder wb = g.world.getWorldBorder();
        wb.setCenter(cx + 0.5, cz + 0.5);
        wb.setSize(r * 2);
        wb.setDamageBuffer(0);
        wb.setDamageAmount(1.0);
        wb.setWarningDistance(10);
    }

    private void ready(Runnable done) {
        int top = g.world.getHighestBlockYAt(cx, cz, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        spectate = look(cx + 0.5, top + 38, cz - r * 0.55, cx + 0.5, top, cz + 0.5);
        done.run();
    }

    static boolean bad(Block b) {
        Material m = b.getType();
        return b.isLiquid() || m == Material.WATER || m == Material.LAVA || m == Material.ICE || m == Material.PACKED_ICE
            || m == Material.BLUE_ICE || m == Material.KELP || m == Material.SEAGRASS || m == Material.TALL_SEAGRASS || m == Material.BUBBLE_COLUMN;
    }

    private static boolean unsafe(Block b) {
        Material m = b.getType();
        return bad(b) || m == Material.CACTUS || m == Material.MAGMA_BLOCK || m == Material.POWDER_SNOW || m == Material.FIRE
            || m == Material.CAMPFIRE || m == Material.SWEET_BERRY_BUSH || m == Material.POINTED_DRIPSTONE || Tag(m);
    }

    private static boolean Tag(Material m) {
        return org.bukkit.Tag.LEAVES.isTagged(m);
    }

    /** A safe standing spot on the surface near angle/radius around the centre, looking at the centre. */
    Location safeSpot(double angle, double rad) {
        if (arena) return arenaSpot(angle, rad);
        double bs = g.world.getWorldBorder().getSize();
        double max = Math.max(4, Math.min(r, bs / 2) - 4);
        rad = Math.min(rad, max);
        for (int t = 0; t < 60; t++) {
            double a = t == 0 ? angle : angle + (rnd.nextDouble() - 0.5) * (0.3 + t * 0.03);
            double rr = t == 0 ? rad : rad * (0.4 + rnd.nextDouble() * 0.6);
            int x = (int) Math.floor(cx + 0.5 + Math.cos(a) * rr), z = (int) Math.floor(cz + 0.5 + Math.sin(a) * rr);
            Block b = g.world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (unsafe(b)) continue;
            Block up = b.getRelative(0, 1, 0), up2 = b.getRelative(0, 2, 0);
            if (!up.isPassable() || !up2.isPassable() || up.isLiquid()) continue;
            return look(x + 0.5, b.getY() + 1, z + 0.5, cx + 0.5, b.getY() + 1.6, cz + 0.5);
        }
        int y = g.world.getHighestBlockYAt(cx, cz, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
        return look(cx + 0.5, y, cz + 0.5, cx + 3.5, y, cz + 0.5);
    }

    // ------------------------------------------------------------ game

    @Override
    void place(List<Participant> alive) {
        border();
        List<Participant> list = new ArrayList<>(alive);
        Collections.shuffle(list);
        double rad = arena ? floorR * 0.72 : r * 0.62;
        double start = rnd.nextDouble() * Math.PI * 2;
        if (teams) {
            teamCount = Math.max(2, Math.min(teamCount, list.size()));
            for (int i = 0; i < list.size(); i++) list.get(i).team = i % teamCount;
            for (int t = 0; t < teamCount; t++) {
                double base = arena ? Arena.gateAngle(t, teamCount) : start + t * Math.PI * 2 / teamCount;
                Location home = safeSpot(base, arena ? floorR - 4 : rad);
                for (Participant p : list) if (p.team == t) send(p, nearby(home));
            }
        } else {
            for (int i = 0; i < list.size(); i++) send(list.get(i), safeSpot(start + i * Math.PI * 2 / Math.max(1, list.size()), rad));
        }
    }

    /** A free spot on the arena floor (2 blocks of air), looking at the middle. */
    private Location arenaSpot(double angle, double rad) {
        double bs = g.world.getWorldBorder().getSize();
        rad = Math.max(2, Math.min(rad, Math.min(floorR - 2, bs / 2 - 2)));
        for (int t = 0; t < 80; t++) {
            double a = t == 0 ? angle : angle + (rnd.nextDouble() - 0.5) * (0.2 + t * 0.03);
            double rr = t == 0 ? rad : Math.max(2, rad * (0.5 + rnd.nextDouble() * 0.5));
            int x = (int) Math.floor(Math.cos(a) * rr + 0.5), z = (int) Math.floor(Math.sin(a) * rr + 0.5);
            for (int y = Arena.Y + 1; y <= Arena.Y + 2; y++) {
                Block feet = g.world.getBlockAt(x, y, z);
                Block below = feet.getRelative(0, -1, 0);
                if (!below.getType().isSolid() || below.isPassable()) continue;
                if (!feet.isEmpty() || !feet.getRelative(0, 1, 0).isEmpty()) continue;
                return look(x + 0.5, y, z + 0.5, 0.5, Arena.Y + 1.6, 0.5);
            }
        }
        return look(0.5, Arena.Y + 2, 0.5, 3.5, Arena.Y + 2, 0.5);
    }

    /** A spot a few blocks from home (team members stand together). */
    private Location nearby(Location home) {
        if (arena) {
            for (int t = 0; t < 20; t++) {
                int x = home.getBlockX() + rnd.nextInt(5) - 2, z = home.getBlockZ() + rnd.nextInt(5) - 2;
                Block feet = g.world.getBlockAt(x, home.getBlockY(), z);
                if (!feet.isEmpty() || !feet.getRelative(0, 1, 0).isEmpty() || feet.getRelative(0, -1, 0).isPassable()) continue;
                return look(x + 0.5, home.getBlockY(), z + 0.5, 0.5, Arena.Y + 1.6, 0.5);
            }
            return home.clone();
        }
        for (int t = 0; t < 20; t++) {
            int x = home.getBlockX() + rnd.nextInt(7) - 3, z = home.getBlockZ() + rnd.nextInt(7) - 3;
            Block b = g.world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (unsafe(b) || Math.abs(b.getY() + 1 - home.getY()) > 3) continue;
            if (!b.getRelative(0, 1, 0).isPassable() || !b.getRelative(0, 2, 0).isPassable()) continue;
            return look(x + 0.5, b.getY() + 1, z + 0.5, cx + 0.5, b.getY() + 1.6, cz + 0.5);
        }
        return home.clone();
    }

    private void send(Participant pa, Location l) {
        Player p = pa.player();
        if (p == null) return;
        g.toGame(p, l);
        kit(p, pa);
        if (teams) {
            p.showTitle(net.kyori.adventure.title.Title.title(Text.c(teamName(pa.team)), Text.c("&fYou are on team " + teamName(pa.team))));
            Text.msg(p, "You are on team " + teamName(pa.team) + "&f. Friendly fire is off.");
        }
    }

    @Override
    void kit(Player p, Participant pa) {
        g.plugin.layouts.give(p, kit());
        p.setSaturation(5);
    }

    @Override
    org.bukkit.GameMode gameMode() {
        return org.bukkit.GameMode.SURVIVAL;
    }

    @Override
    boolean damage(Participant victim, Participant attacker, EntityDamageEvent e) {
        return !(teams && attacker != null && attacker != victim && attacker.team == victim.team);
    }

    private boolean inside(Block b) {
        if (arena && (b.getY() <= Arena.Y || b.getY() > Arena.Y + 30)) return false;
        return g.world.getWorldBorder().isInside(b.getLocation()) && b.getY() > g.world.getMinHeight() && b.getY() < 260;
    }

    /** Arena blocks can never be broken or blown up - only what players placed. */
    private boolean ours(Block b) {
        return arena && built != null && built.at(b.getX(), b.getY(), b.getZ()) != null;
    }

    @Override
    boolean canBreak(Participant p, Block b) {
        return inside(b) && !ours(b);
    }

    @Override
    boolean canPlace(Participant p, Block b) {
        return inside(b) && !ours(b);
    }

    @Override
    boolean explodable(Block b) {
        return inside(b) && !ours(b);
    }

    @Override
    Location revivePoint(Participant pa) {
        return safeSpot(rnd.nextDouble() * Math.PI * 2, r * 0.5);
    }

    @Override
    void tick() {
        long shrinkAt = (long) (g.maxTicks * 0.3);
        if (!shrinking && g.runTicks >= shrinkAt) {
            shrinking = true;
            long ticks = Math.max(200, (long) (g.maxTicks * 0.6));
            g.world.getWorldBorder().changeSize(24, ticks);
            g.toEvent(p -> {
                p.showTitle(net.kyori.adventure.title.Title.title(Text.c(Text.RED + "&lBORDER"), Text.c("&fThe border is shrinking!")));
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 0.7f);
            });
        }
        if (g.tick % 20 != 0) return;
        for (Participant pa : g.alive()) {
            Player p = pa.player();
            if (p == null) continue;
            String border = "&7Border &f" + (int) g.world.getWorldBorder().getSize();
            if (teams) {
                int mates = 0;
                for (Participant o : g.alive()) if (o.team == pa.team) mates++;
                p.sendActionBar(Text.c("&fTeam " + teamName(pa.team) + " &7• &f" + mates + " alive &7• &fKills " + Text.YELLOW + pa.kills + " &7• " + border));
            } else {
                p.sendActionBar(Text.c("&fKills " + Text.YELLOW + pa.kills + " &7• " + border));
            }
        }
    }

    @Override
    String bar(Participant pa) {
        if (!teams) return super.bar(pa);
        StringBuilder s = new StringBuilder(g.s.type.title() + " ");
        for (int t = 0; t < teamCount; t++) {
            int n = 0;
            for (Participant o : g.alive()) if (o.team == t) n++;
            s.append("&7• ").append(TEAM_COLORS[t]).append(TEAM_NAMES[t]).append(" &f").append(n).append(" ");
        }
        return s + "&7• " + Text.YELLOW + Text.time(g.secondsLeft());
    }

    @Override
    List<Participant> timeUp() {
        List<Participant> alive = new ArrayList<>(g.alive());
        alive.sort(Comparator.comparingInt((Participant p) -> -p.kills).thenComparingDouble(p -> {
            Player pl = p.player();
            return pl == null ? 0 : -pl.getHealth();
        }));
        return alive;
    }

    /** Team with the most players alive (then most kills) when the time is up. */
    int bestTeam() {
        int best = -1;
        long bestScore = Long.MIN_VALUE;
        for (int t = 0; t < teamCount; t++) {
            long alive = 0, kills = 0;
            for (Participant p : g.players.values()) if (p.team == t) { if (p.alive) alive++; kills += p.kills; }
            long score = alive * 10000 + kills;
            if (score > bestScore) { bestScore = score; best = t; }
        }
        return best;
    }
}
