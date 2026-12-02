package net.chickensmp.events;

import java.util.Random;
import org.bukkit.Material;

/** Decoration shared by the arenas: floating rock islands, pylons and gates. */
final class Deco {
    static final Material[] DARK_ROCK = {Material.DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.TUFF, Material.BLACKSTONE, Material.DEEPSLATE};
    static final Material[] STONE_ROCK = {Material.STONE, Material.ANDESITE, Material.COBBLESTONE, Material.TUFF, Material.STONE};
    static final Material[] ICE_ROCK = {Material.PACKED_ICE, Material.SNOW_BLOCK, Material.PACKED_ICE, Material.BLUE_ICE, Material.CALCITE};

    private Deco() {}

    /**
     * Rocky underside below a platform whose top is at y (blocks y-1 and down), shaped like an upside-down cone.
     * Only fills empty spots, never the arena itself.
     */
    static void island(Build b, int cx, int y, int cz, double r, int depth, Material[] rock, Material rim, long seed) {
        Random rnd = new Random(seed);
        int R = (int) Math.ceil(r);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + z * z) / r;
            if (d > 1) continue;
            int h = (int) Math.round(depth * (1 - Math.pow(d, 1.5))) + rnd.nextInt(2);
            h = Math.max(1, h);
            for (int k = 1; k <= h; k++) {
                int yy = y - k;
                if (b.at(cx + x, yy, cz + z) != null) continue;
                Material m = k == 1 && rim != null && d > 0.82 ? rim : rock[rnd.nextInt(rock.length)];
                b.set(cx + x, yy, cz + z, m);
            }
        }
    }

    /** A pylon: body from y1 to y2, a glowing cap and a glass crown on top. */
    static void pylon(Build b, int x, int z, int y1, int y2, Material body, Material band, Material light, Material glass) {
        for (int y = y1; y <= y2; y++) b.set(x, y, z, (y - y1) % 4 == 3 ? band : body);
        b.set(x, y2 + 1, z, light);
        b.set(x, y2 + 2, z, glass);
    }

    /** A gate across the x axis at x, spanning z from -half to +half, height h. */
    static void gate(Build b, int x, int y, int half, int h, Material post, Material beam, Material light) {
        for (int k = 1; k <= h; k++) {
            b.set(x, y + k, -half, post);
            b.set(x, y + k, half, post);
        }
        for (int z = -half; z <= half; z++) b.set(x, y + h + 1, z, z == 0 ? light : beam);
    }

    static long seed(EventGame g) {
        return g.world == null ? 1 : g.world.getName().hashCode();
    }
}
