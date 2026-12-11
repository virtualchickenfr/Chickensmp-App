package net.chickensmp.events;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

/** A list of blocks to place, spread over several ticks so building an arena never lags the server. */
final class Build {
    private final Map<Long, Material> blocks = new LinkedHashMap<>();
    private final List<long[]> order = new ArrayList<>();
    private final List<Object[]> labels = new ArrayList<>();
    /** Optional block states ("minecraft:oak_stairs[facing=north]") for some positions. */
    private final Map<Long, String> data = new java.util.HashMap<>();
    private int cursor;

    static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    void set(int x, int y, int z, Material m) {
        long k = key(x, y, z);
        data.remove(k);
        if (blocks.put(k, m) == null) order.add(new long[]{x, y, z});
    }

    /** Block with a state, e.g. data(x, y, z, "minecraft:lantern[hanging=true]"). */
    void data(int x, int y, int z, String state) {
        org.bukkit.block.data.BlockData bd = org.bukkit.Bukkit.createBlockData(state);
        set(x, y, z, bd.getMaterial());
        data.put(key(x, y, z), state);
    }

    /** Filled circle at height y. pick(x,z)/r → material or null to skip. */
    void disk(int y, double r, BiFunction<int[], Double, Material> pick) {
        int R = (int) Math.ceil(r);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > r) continue;
            Material m = pick.apply(new int[]{x, z}, d);
            if (m != null) set(x, y, z, m);
        }
    }

    /** Ring between r1 and r2 from y1 to y2 (inclusive), centre cx/cz. */
    void ring(int cx, int cz, double r1, double r2, int y1, int y2, Material m) {
        int R = (int) Math.ceil(r2);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= r1 || d > r2) continue;
            for (int y = y1; y <= y2; y++) set(cx + x, y, cz + z, m);
        }
    }

    /** Invisible light blocks on a grid (lights the floors under other floors). */
    void lights(int y, double r, int step) {
        int R = (int) Math.floor(r);
        for (int x = -R; x <= R; x += step) for (int z = -R; z <= R; z += step) {
            if (Math.sqrt(x * x + z * z) <= r) set(x, y, z, Material.LIGHT);
        }
    }

    /** Rocky underside so arenas look like floating islands. */
    void underside(int topY, double r, Material... mats) {
        java.util.Random rnd = new java.util.Random(7);
        for (int k = 0; k < 6; k++) {
            double rr = r * (1 - k * 0.17);
            if (rr < 1) break;
            int y = topY - 1 - k;
            int R = (int) Math.ceil(rr);
            for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > rr - rnd.nextDouble() * 1.2) continue;
                if (at(x, y, z) == null) set(x, y, z, mats[rnd.nextInt(mats.length)]);
            }
        }
    }

    void label(double x, double y, double z, String text, float scale) {
        labels.add(new Object[]{x, y, z, text, scale});
    }

    int size() {
        return order.size();
    }

    Material at(int x, int y, int z) {
        return blocks.get(key(x, y, z));
    }

    /** Chunks the build touches, as {cx, cz}. */
    List<int[]> chunks() {
        Set<Long> done = new HashSet<>();
        List<int[]> out = new ArrayList<>();
        for (long[] b : order) {
            int cx = (int) b[0] >> 4, cz = (int) b[2] >> 4;
            long k = ((long) cx << 32) ^ (cz & 0xffffffffL);
            if (done.add(k)) out.add(new int[]{cx, cz});
        }
        return out;
    }

    /**
     * Loads every chunk off the main thread, then keeps it loaded for the whole event (plugin ticket).
     * done runs on the main thread when all chunks are ready.
     */
    void loadAsync(World w, Plugin plugin, Runnable done) {
        List<int[]> cs = chunks();
        int[] left = {cs.size()};
        if (cs.isEmpty()) { done.run(); return; }
        for (int[] c : cs) {
            w.getChunkAtAsync(c[0], c[1], true).whenComplete((chunk, err) -> org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                if (w.equals(org.bukkit.Bukkit.getWorld(w.getName()))) w.addPluginChunkTicket(c[0], c[1], plugin);
                if (--left[0] == 0) done.run();
            }));
        }
    }

    /** Places up to max blocks. Returns true when everything is placed. */
    boolean place(World w, int max) {
        int end = Math.min(order.size(), cursor + max);
        for (; cursor < end; cursor++) {
            long[] b = order.get(cursor);
            long k = key((int) b[0], (int) b[1], (int) b[2]);
            String st = data.get(k);
            org.bukkit.block.Block blk = w.getBlockAt((int) b[0], (int) b[1], (int) b[2]);
            if (st != null) blk.setBlockData(org.bukkit.Bukkit.createBlockData(st), false);
            else blk.setType(blocks.get(k), false);
        }
        if (cursor < order.size()) return false;
        for (Object[] l : labels) {
            w.spawn(new Location(w, (double) l[0], (double) l[1], (double) l[2]), TextDisplay.class, d -> {
                d.setPersistent(false);
                d.text(Text.c((String) l[3]));
                d.setBillboard(Display.Billboard.CENTER);
                d.setShadowed(true);
                d.setBackgroundColor(org.bukkit.Color.fromARGB(120, 10, 12, 16));
                d.setBrightness(new Display.Brightness(15, 15));
                float s = (float) l[4];
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(s, s, s), new org.joml.Quaternionf()));
            });
        }
        labels.clear();
        return true;
    }
}
