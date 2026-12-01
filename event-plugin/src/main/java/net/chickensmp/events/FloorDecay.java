package net.chickensmp.events;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Blocks under players turn to a warning block and then disappear (TNT Run, spleef sudden death). */
final class FloorDecay {
    private final World world;
    private final Set<Material> floor;
    private final Material warn;
    private final int warnTicks;
    private final int goneTicks;
    private final Map<Long, long[]> pending = new HashMap<>();

    FloorDecay(World world, Set<Material> floor, Material warn, int warnTicks, int goneTicks) {
        this.world = world;
        this.floor = floor;
        this.warn = warn;
        this.warnTicks = warnTicks;
        this.goneTicks = goneTicks;
    }

    /** Marks the blocks under the player (all four corners of the feet). */
    void step(Player p, long now) {
        double x = p.getLocation().getX(), y = p.getLocation().getY(), z = p.getLocation().getZ();
        int by = (int) Math.floor(y - 0.05);
        for (double ox : new double[]{-0.3, 0.3}) for (double oz : new double[]{-0.3, 0.3}) {
            int bx = (int) Math.floor(x + ox), bz = (int) Math.floor(z + oz);
            long k = Build.key(bx, by, bz);
            if (pending.containsKey(k)) continue;
            Block b = world.getBlockAt(bx, by, bz);
            if (!floor.contains(b.getType())) continue;
            pending.put(k, new long[]{bx, by, bz, now, 0});
        }
    }

    void tick(long now) {
        Iterator<long[]> it = pending.values().iterator();
        while (it.hasNext()) {
            long[] e = it.next();
            Block b = world.getBlockAt((int) e[0], (int) e[1], (int) e[2]);
            long age = now - e[3];
            if (e[4] == 0 && age >= warnTicks) {
                if (b.getType() != Material.AIR) b.setType(warn, false);
                e[4] = 1;
            }
            if (age >= goneTicks) {
                if (b.getType() != Material.AIR) {
                    b.setType(Material.AIR, false);
                    world.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3, warn.createBlockData());
                    if ((now & 3) == 0) world.playSound(b.getLocation(), Sound.BLOCK_WOOL_BREAK, 0.4f, 1.4f);
                }
                it.remove();
            }
        }
    }
}
