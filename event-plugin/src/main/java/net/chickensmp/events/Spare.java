package net.chickensmp.events;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.World;

/**
 * A spare vanilla world for the next PvP event, made while nobody is fighting:
 * created, a land spot found and the area generated in small batches, so the next
 * Team Fight / FFA on a vanilla world opens in a few seconds instead of generating terrain then.
 */
final class Spare {
    private final EventsPlugin plugin;
    private World world;
    private int x, z;
    private boolean ready, busy;
    private int task = -1;

    Spare(EventsPlugin plugin) {
        this.plugin = plugin;
    }

    boolean enabled() {
        return plugin.getConfig().getBoolean("spare-world.enabled", true);
    }

    String status() {
        return ready ? "ready (" + world.getName() + " at " + x + " " + z + ")" : busy ? "being prepared" : "none";
    }

    void schedule(long ticks) {
        if (!enabled() || task != -1) return;
        task = Bukkit.getScheduler().runTaskLater(plugin, () -> { task = -1; prepare(); }, ticks).getTaskId();
    }

    private void prepare() {
        if (ready || busy || !plugin.isEnabled() || !enabled()) return;
        if (plugin.current != null) { schedule(20L * 30); return; } // never while an event runs
        busy = true;
        String name = Worlds.PREFIX + "s" + Long.toString(System.currentTimeMillis(), 36);
        World w = Worlds.createNatural(name);
        if (w == null) { busy = false; return; }
        world = w;
        plugin.getLogger().info("Preparing a spare world for the next PvP event: " + name);
        var sp = w.getSpawnLocation();
        int step = 130 * 3;
        int[][] offs = {{0, 0}, {step, 0}, {-step, 0}, {0, step}, {0, -step}, {step, step}, {-step, -step}, {step, -step}};
        candidate(sp.getBlockX(), sp.getBlockZ(), offs, 0);
    }

    private boolean alive() {
        return busy && world != null && Bukkit.getWorld(world.getName()) != null;
    }

    private void candidate(int bx, int bz, int[][] offs, int i) {
        int cx = bx + offs[i][0], cz = bz + offs[i][1];
        int d = (int) (130 * 0.6);
        int[][] pts = {{0, 0}, {d, 0}, {-d, 0}, {0, d}, {0, -d}, {d, d}, {-d, -d}, {d, -d}, {-d, d}};
        int[] left = {pts.length};
        for (int[] p : pts) {
            world.getChunkAtAsync((cx + p[0]) >> 4, (cz + p[1]) >> 4, true).whenComplete((c, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (--left[0] > 0 || !alive()) return;
                int wet = 0;
                for (int[] q : pts) if (FightMode.bad(world.getHighestBlockAt(cx + q[0], cz + q[1], HeightMap.MOTION_BLOCKING_NO_LEAVES))) wet++;
                if (wet <= 2 || i + 1 >= offs.length) generate(cx, cz);
                else candidate(bx, bz, offs, i + 1);
            }));
        }
    }

    /** Generates the largest possible arena area (border radius 130 + 16), a few chunks at a time. */
    private void generate(int cx, int cz) {
        x = cx;
        z = cz;
        int pad = 146;
        int c0x = (cx - pad) >> 4, c1x = (cx + pad) >> 4, c0z = (cz - pad) >> 4, c1z = (cz + pad) >> 4;
        java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
        for (int a = c0x; a <= c1x; a++) for (int b = c0z; b <= c1z; b++) todo.add(new int[]{a, b});
        int total = todo.size();
        long t0 = System.currentTimeMillis();
        batch(todo, total, t0);
    }

    private void batch(java.util.ArrayDeque<int[]> todo, int total, long t0) {
        if (!alive()) return;
        if (plugin.current != null && plugin.current.state == EventGame.State.RUNNING) { // pause while people fight
            Bukkit.getScheduler().runTaskLater(plugin, () -> batch(todo, total, t0), 100L);
            return;
        }
        if (todo.isEmpty()) {
            busy = false;
            ready = true;
            plugin.getLogger().info(String.format("Spare world %s ready (%d chunks in %.0f s, arena at %d %d).", world.getName(), total, (System.currentTimeMillis() - t0) / 1000.0, x, z));
            return;
        }
        int n = Math.min(12, todo.size());
        int[] left = {n};
        for (int k = 0; k < n; k++) {
            int[] c = todo.poll();
            world.getChunkAtAsync(c[0], c[1], true).whenComplete((ch, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (--left[0] == 0) Bukkit.getScheduler().runTaskLater(plugin, () -> batch(todo, total, t0), 2L);
            }));
        }
    }

    /** Hands the ready world to a new event (null if none is ready). spot() gives its land spot. */
    World take() {
        if (!ready || world == null || Bukkit.getWorld(world.getName()) == null) return null;
        World w = world;
        world = null;
        ready = false;
        return w;
    }

    int[] spot() {
        return new int[]{x, z};
    }

    /** Server stop: the unused spare world is unloaded and deleted (also cleaned up at the next start). */
    void discard() {
        if (task != -1) Bukkit.getScheduler().cancelTask(task);
        if (world == null) return;
        World w = world;
        world = null;
        ready = busy = false;
        String name = w.getName();
        if (Bukkit.unloadWorld(w, false)) Worlds.deleteFolder(Worlds.folder(name));
    }
}
