package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;

/** Free For All and Team Fight: round arena with cover, PvP kit, last player / team standing. */
final class FightMode extends Mode {
    static final String[] TEAM_NAMES = {"Red", "Blue", "Green", "Yellow"};
    static final String[] TEAM_COLORS = {Text.RED, Text.BLUE, Text.GREEN, Text.YELLOW};
    static final Color[] TEAM_RGB = {Color.fromRGB(0xFC0000), Color.fromRGB(0x00A4FC), Color.fromRGB(0x00FC00), Color.fromRGB(0xFCE300)};
    static final Material[] TEAM_FLOOR = {Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE};

    private final boolean teams;
    private final double r;
    private int teamCount;

    FightMode(EventGame g) {
        super(g);
        teams = g.s.type == GameType.TEAMS;
        r = new double[]{14, 20, 26}[g.s.size] + (teams ? 2 : 0);
        teamCount = Math.max(2, Math.min(4, g.s.teams));
        voidY = 54;
    }

    int teamCount() {
        return teamCount;
    }

    static String teamName(int t) {
        return t < 0 ? "?" : TEAM_COLORS[t] + "&l" + TEAM_NAMES[t].toUpperCase();
    }

    private int sector(int x, int z) {
        double a = Math.atan2(z, x);
        if (a < 0) a += Math.PI * 2;
        return (int) Math.round(a / (Math.PI * 2 / teamCount)) % teamCount;
    }

    @Override
    void build(Build b) {
        int y = 64;
        b.disk(y, r + 0.5, (p, d) -> {
            int x = p[0], z = p[1];
            if (d > r - 1.5) return Material.POLISHED_BLACKSTONE_BRICKS;
            if (d < 1.5) return Material.SHROOMLIGHT;
            if (d < 3.5) return Material.ORANGE_CONCRETE;
            if (Math.abs(d - r * 0.5) < 0.6) return Material.ORANGE_CONCRETE;
            if (teams && d > r * 0.62) return TEAM_FLOOR[sector(x, z)];
            if (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 && d < r - 3) return Material.SEA_LANTERN;
            return ((x + z) & 1) == 0 ? Material.POLISHED_DEEPSLATE : Material.DEEPSLATE_TILES;
        });
        // wall + invisible fence
        b.ring(0, 0, r + 0.5, r + 1.6, y, y + 2, Material.DEEPSLATE_BRICKS);
        b.ring(0, 0, r + 0.5, r + 1.6, y + 3, y + 3, Material.ORANGE_STAINED_GLASS);
        b.ring(0, 0, r + 0.5, r + 1.6, y + 4, y + 9, Material.BARRIER);
        // cover pillars
        int pillars = g.s.size == 0 ? 4 : 6;
        for (int i = 0; i < pillars; i++) {
            double a = Math.PI / pillars + i * Math.PI * 2 / pillars;
            int px = (int) Math.round(Math.cos(a) * r * 0.55), pz = (int) Math.round(Math.sin(a) * r * 0.55);
            for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) {
                for (int h = 1; h <= 3; h++) b.set(px + dx, y + h, pz + dz, h == 3 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE);
            }
        }
        // floating island with a rock rim and glowing pylons around the wall
        Deco.island(b, 0, y, 0, r + 4.5, (int) (r * 0.6) + 5, Deco.DARK_ROCK, Material.POLISHED_BLACKSTONE, Deco.seed(g));
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + Math.PI / 8;
            int px = (int) Math.round(Math.cos(ang) * (r + 3.2)), pz = (int) Math.round(Math.sin(ang) * (r + 3.2));
            Material glass = teams ? teamGlass(sectorAt(px, pz)) : Material.ORANGE_STAINED_GLASS;
            Deco.pylon(b, px, pz, y, y + 6, Material.POLISHED_BLACKSTONE_BRICKS, Material.CHISELED_POLISHED_BLACKSTONE, Material.SHROOMLIGHT, glass);
        }
        spectate = look(0.5, y + r * 0.7, -r - 1, 0.5, y, 0.5);
    }

    private int sectorAt(int x, int z) {
        return sector(x, z);
    }

    private static Material teamGlass(int t) {
        return switch (t) {
            case 0 -> Material.RED_STAINED_GLASS;
            case 1 -> Material.BLUE_STAINED_GLASS;
            case 2 -> Material.LIME_STAINED_GLASS;
            default -> Material.YELLOW_STAINED_GLASS;
        };
    }

    @Override
    void place(List<Participant> alive) {
        List<Participant> list = new ArrayList<>(alive);
        Collections.shuffle(list);
        if (teams) {
            teamCount = Math.max(2, Math.min(teamCount, list.size()));
            for (int i = 0; i < list.size(); i++) list.get(i).team = i % teamCount;
            for (int t = 0; t < teamCount; t++) {
                List<Participant> members = new ArrayList<>();
                for (Participant p : list) if (p.team == t) members.add(p);
                double base = t * Math.PI * 2 / teamCount;
                for (int k = 0; k < members.size(); k++) {
                    double spread = (k - (members.size() - 1) / 2.0) * 0.12;
                    Location l = spot(base + spread, r - 3.5);
                    send(members.get(k), l);
                }
            }
        } else {
            List<Location> spots = circle(list.size(), r - 3, 65, Math.random() * Math.PI * 2);
            for (int i = 0; i < list.size(); i++) send(list.get(i), spots.get(i));
        }
    }

    private Location spot(double angle, double rad) {
        double x = Math.cos(angle) * rad, z = Math.sin(angle) * rad;
        return look(Math.floor(x) + 0.5, 65, Math.floor(z) + 0.5, 0.5, 65, 0.5);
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
        Items.pvp(p, g.s.kit, teams && pa.team >= 0 ? TEAM_RGB[pa.team] : null);
        p.setSaturation(0);
    }

    @Override
    boolean damage(Participant victim, Participant attacker, EntityDamageEvent e) {
        if (teams && attacker != null && attacker != victim && attacker.team == victim.team) return false;
        return true;
    }

    @Override
    Location revivePoint(Participant pa) {
        if (teams && pa.team >= 0) return spot(pa.team * Math.PI * 2 / teamCount, r - 3.5);
        return spot(Math.random() * Math.PI * 2, r - 3);
    }

    @Override
    void tick() {
        if (g.tick % 20 != 0 || !teams) return;
        for (Participant pa : g.alive()) {
            Player p = pa.player();
            if (p == null) continue;
            int mates = 0;
            for (Participant o : g.alive()) if (o.team == pa.team) mates++;
            p.sendActionBar(Text.c("&fTeam " + teamName(pa.team) + " &7• &f" + mates + " alive &7• &fKills " + Text.YELLOW + pa.kills));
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
