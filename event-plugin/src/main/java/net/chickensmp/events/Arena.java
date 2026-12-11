package net.chickensmp.events;

import java.util.Random;
import org.bukkit.Material;

/**
 * The PvP arena: a floating colosseum around 0/Y/0.
 * Floor radius R with a raised centre, ruined columns and low walls as cover, a 5 block wall with
 * team gates, 12 rows of stands, an outer facade with windows and battlements, on a rock island.
 */
final class Arena {
    static final int Y = 64;
    static final int[] RADIUS = {30, 40, 52};
    static final Material[] TEAM_CONCRETE = {Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE};
    static final Material[] TEAM_GLASS = {Material.RED_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS};
    static final int ROWS = 12;

    private Arena() {}

    static int radius(int size) {
        return RADIUS[Math.max(0, Math.min(2, size))];
    }

    /** Angle of gate i of n (radians). */
    static double gateAngle(int i, int n) {
        return -Math.PI / 2 + i * Math.PI * 2 / n;
    }

    static String outward(int x, int z) {
        if (Math.abs(x) > Math.abs(z)) return x > 0 ? "east" : "west";
        return z > 0 ? "south" : "north";
    }

    static void build(Build b, int R, int gates, long seed) {
        Random rnd = new Random(seed);
        final int y = Y;
        double wallIn = R + 0.5, wallOut = R + 2.0;
        double standsOut = wallOut + ROWS;            // last seat row
        double rimOut = standsOut + 1.5;              // walkway on top
        double facadeOut = rimOut + 1.2;
        int top = y + 6 + ROWS - 1;                   // height of the last seat row
        int RO = (int) Math.ceil(facadeOut);

        for (int x = -RO; x <= RO; x++) for (int z = -RO; z <= RO; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > facadeOut) continue;
            double ang = Math.atan2(z, x);
            // base slab under everything
            b.set(x, y - 1, z, d > wallIn ? Material.DEEPSLATE_BRICKS : Material.POLISHED_DEEPSLATE);
            if (d <= wallIn) {
                b.set(x, y, z, floor(x, z, d, R));
            } else if (d <= wallOut) {
                // arena wall
                for (int k = 0; k <= 5; k++) b.set(x, y + k, z, k == 0 ? Material.POLISHED_BLACKSTONE : k == 2 ? Material.CHISELED_POLISHED_BLACKSTONE : k == 5 ? Material.ORANGE_TERRACOTTA : Material.POLISHED_BLACKSTONE_BRICKS);
                b.data(x, y + 6, z, "minecraft:polished_blackstone_brick_slab[type=bottom]");
            } else if (d <= standsOut) {
                int row = (int) Math.floor(d - wallOut);
                int h = y + 6 + row;
                double arcPos = Math.abs(angDiffNearest(ang, Math.PI / 12)) * d; // aisle every 30 degrees
                boolean aisle = arcPos < 1.0;
                String face = outward(x, z);
                if (aisle) b.data(x, h, z, "minecraft:quartz_stairs[facing=" + face + "]");
                else if (row % 4 == 3) b.set(x, h, z, Material.POLISHED_TUFF);
                else b.data(x, h, z, (sector(ang) % 2 == 0 ? "minecraft:polished_deepslate_stairs" : "minecraft:tuff_brick_stairs") + "[facing=" + face + "]");
                b.set(x, h - 1, z, aisle ? Material.QUARTZ_BRICKS : row % 4 == 3 ? Material.ORANGE_TERRACOTTA : Material.DEEPSLATE_BRICKS);
                b.set(x, h - 2, z, Material.DEEPSLATE_BRICKS);
            } else if (d <= rimOut) {
                b.set(x, top, z, Material.POLISHED_BLACKSTONE_BRICKS);
                b.set(x, top - 1, z, Material.DEEPSLATE_BRICKS);
            } else {
                // outer facade with pillars, bands, windows and battlements
                double seg = Math.PI * 2 / 32;
                double off = Math.abs(angDiffNearest(ang, seg)) * d; // distance (blocks) to the nearest pillar line
                boolean pillar = off < 1.0;
                for (int yy = y - 2; yy <= top + 2; yy++) {
                    Material m;
                    if (pillar) m = (yy - y) % 6 == 0 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS;
                    else if (yy == y + 4 || yy == top - 1) m = Material.POLISHED_BLACKSTONE;
                    else if (yy >= y + 7 && yy <= y + 12 && off > 2.2 && off < seg * d / 2 - 0.6) m = Material.GRAY_STAINED_GLASS;
                    else m = (yy & 3) == 0 ? Material.DEEPSLATE_TILES : Material.DEEPSLATE_BRICKS;
                    b.set(x, yy, z, m);
                }
                if (pillar || ((x + z) & 1) == 0) b.set(x, top + 3, z, pillar ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        // lamps on the walkway
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            int x = (int) Math.round(Math.cos(a) * (standsOut + 0.8)), z = (int) Math.round(Math.sin(a) * (standsOut + 0.8));
            b.set(x, top + 1, z, Material.POLISHED_BLACKSTONE_WALL);
            b.set(x, top + 2, z, Material.LANTERN);
        }
        // light strip in the wall top so the edge reads from far away
        for (int i = 0; i < 64; i++) {
            double a = i * Math.PI * 2 / 64;
            b.set((int) Math.round(Math.cos(a) * (wallIn + 0.8)), y + 4, (int) Math.round(Math.sin(a) * (wallIn + 0.8)), Material.SEA_LANTERN);
        }
        centre(b, y);
        cover(b, R, y, rnd);
        for (int t = 0; t < gates; t++) gate(b, R, y, gateAngle(t, gates), t, top);
        Deco.island(b, 0, y - 1, 0, facadeOut + 0.5, (int) (facadeOut / 2.2), Deco.DARK_ROCK, Material.POLISHED_BLACKSTONE, seed);
    }

    private static int sector(double ang) {
        return (int) Math.floor((ang + Math.PI) / (Math.PI / 6));
    }

    /** Signed angle from a to the nearest multiple of step (offset by half a step). */
    private static double angDiffNearest(double a, double step) {
        double t = (a + Math.PI) / step;
        return (t - Math.round(t)) * step;
    }

    private static Material floor(int x, int z, double d, int R) {
        boolean spoke = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
        // 8-point star around the centre
        double ang = Math.atan2(z, x);
        double star = 9 + 5 * Math.pow(Math.abs(Math.cos(ang * 4)), 6);
        if (d > 7.5 && d < star) return Math.abs(d - star) < 1.0 ? Material.SMOOTH_QUARTZ : Material.ORANGE_TERRACOTTA;
        if (d >= star && d < star + 0.9) return Material.POLISHED_BLACKSTONE_BRICKS;
        if (d > R - 1.5) return Material.POLISHED_BLACKSTONE_BRICKS;
        if (Math.abs(d - R * 0.82) < 0.5 || Math.abs(d - R * 0.46) < 0.5) return Material.SMOOTH_QUARTZ;
        if (spoke && d > 8) return ((int) d) % 7 == 0 ? Material.SEA_LANTERN : Material.POLISHED_DEEPSLATE;
        if (d > R * 0.46 && d < R * 0.82) return ((x + z) & 1) == 0 ? Material.POLISHED_TUFF : Material.TUFF_BRICKS;
        return ((x + z) & 1) == 0 ? Material.DEEPSLATE_TILES : Material.POLISHED_DEEPSLATE;
    }

    /** Raised centre with the glowing emblem and a half-step rim. */
    private static void centre(Build b, int y) {
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > 7.5) continue;
            if (d > 6.3) { b.data(x, y + 1, z, "minecraft:polished_deepslate_slab[type=bottom]"); continue; }
            Material m = d < 1.5 ? Material.OCHRE_FROGLIGHT : d < 3.0 ? Material.ORANGE_CONCRETE : d < 3.8 ? Material.SMOOTH_QUARTZ
                : (x == 0 || z == 0 || Math.abs(x) == Math.abs(z)) ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_DEEPSLATE;
            b.set(x, y + 1, z, m);
        }
    }

    /** Ruined columns and low walls to fight around. */
    private static void cover(Build b, int R, int y, Random rnd) {
        int cols = R >= 50 ? 12 : 8;
        for (int i = 0; i < cols; i++) {
            double a = Math.PI / cols + i * Math.PI * 2 / cols;
            int cx = (int) Math.round(Math.cos(a) * R * 0.62), cz = (int) Math.round(Math.sin(a) * R * 0.62);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 && dz != 0) b.data(cx + dx, y + 1, cz + dz, "minecraft:polished_blackstone_brick_slab[type=bottom]");
                else b.set(cx + dx, y + 1, cz + dz, Material.POLISHED_BLACKSTONE_BRICKS);
            }
            int h = 3 + rnd.nextInt(5);
            for (int k = 2; k <= h + 1; k++) b.data(cx, y + k, cz, "minecraft:quartz_pillar[axis=y]");
            if (h >= 6) {
                b.set(cx, y + h + 2, cz, Material.CHISELED_QUARTZ_BLOCK);
                b.data(cx, y + h + 3, cz, "minecraft:lantern[hanging=false]");
            } else {
                b.data(cx, y + h + 2, cz, "minecraft:quartz_slab[type=bottom]");
                // broken piece lying next to it
                double out = rnd.nextDouble() * Math.PI * 2;
                int px = cx + (int) Math.round(Math.cos(out) * 2), pz = cz + (int) Math.round(Math.sin(out) * 2);
                b.data(px, y + 1, pz, "minecraft:quartz_pillar[axis=" + (Math.abs(Math.cos(out)) > 0.7 ? "x" : "z") + "]");
            }
        }
        int walls = R >= 50 ? 8 : 6;
        for (int i = 0; i < walls; i++) {
            double a = i * Math.PI * 2 / walls;
            double r = R * (i % 2 == 0 ? 0.33 : 0.8);
            double tx = -Math.sin(a), tz = Math.cos(a);
            for (int s = -3; s <= 3; s++) {
                int x = (int) Math.round(Math.cos(a) * r + tx * s), z = (int) Math.round(Math.sin(a) * r + tz * s);
                b.set(x, y + 1, z, Math.abs(s) == 3 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_DEEPSLATE);
                if (Math.abs(s) <= 1) b.data(x, y + 2, z, "minecraft:polished_deepslate_slab[type=bottom]");
                else b.set(x, y + 2, z, Math.abs(s) == 3 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_DEEPSLATE);
            }
        }
    }

    /** A gate in team colours: opening in the wall, an alcove under the stands, a coloured banner above. */
    private static void gate(Build b, int R, int y, double a, int team, int top) {
        double ux = Math.cos(a), uz = Math.sin(a);
        Material col = TEAM_CONCRETE[team % 4], glass = TEAM_GLASS[team % 4];
        int RO = R + 10;
        for (int x = -RO; x <= RO; x++) for (int z = -RO; z <= RO; z++) {
            double along = x * ux + z * uz, side = -x * uz + z * ux;
            if (along < R - 1 || along > R + 7.5 || Math.abs(side) > 4.5) continue;
            double as = Math.abs(side);
            if (along <= R + 0.4) continue; // arena floor stays
            boolean back = along > R + 6.5;
            boolean wall = as > 3.5;
            for (int k = 0; k <= 6; k++) {
                int yy = y + k;
                Material m;
                if (k == 0) m = wall || back ? Material.POLISHED_BLACKSTONE_BRICKS : (as < 1.5 ? col : Material.POLISHED_DEEPSLATE);
                else if (k == 6) m = wall ? Material.POLISHED_BLACKSTONE_BRICKS : col;
                else if (back) m = as < 1.5 ? (k == 3 ? Material.OCHRE_FROGLIGHT : glass) : col;
                else if (wall) m = k == 5 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS;
                else m = Material.AIR;
                b.set(x, yy, z, m);
            }
            // keep the seat rows above the alcove solid
            b.set(x, y + 7, z, Material.DEEPSLATE_BRICKS);
        }
        // lanterns at the gate and a coloured banner panel on the facade top above it
        for (int s : new int[]{-5, 5}) {
            int x = (int) Math.round(ux * (R + 0.3) - uz * s), z = (int) Math.round(uz * (R + 0.3) + ux * s);
            b.data(x, y + 7, z, "minecraft:lantern[hanging=false]");
        }
        for (int s = -2; s <= 2; s++) for (int k = 1; k <= 4; k++) {
            double r = R + 2.0 + ROWS + 1.6;
            int x = (int) Math.round(ux * r - uz * s), z = (int) Math.round(uz * r + ux * s);
            b.set(x, top + k, z, Math.abs(s) == 2 || k == 4 ? Material.POLISHED_BLACKSTONE_BRICKS : (k == 2 && s == 0 ? Material.OCHRE_FROGLIGHT : col));
        }
    }
}
