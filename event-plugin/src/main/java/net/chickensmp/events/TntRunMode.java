package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Three coloured floors that vanish under the players' feet. */
final class TntRunMode extends Mode {
    private static final Material[] FLOORS = {Material.LIME_CONCRETE, Material.YELLOW_CONCRETE, Material.ORANGE_CONCRETE};
    private final double r;
    private final int[] layers = {80, 72, 64};
    private FloorDecay decay;

    TntRunMode(EventGame g) {
        super(g);
        r = new double[]{10, 14, 18}[g.s.size];
        voidY = layers[layers.length - 1] - 6;
    }

    @Override
    void build(Build b) {
        for (int i = 0; i < layers.length; i++) {
            int y = layers[i];
            Material m = FLOORS[i];
            b.disk(y, r + 0.5, (p, d) -> m);
            if (i > 0) b.lights(y + 3, r - 1, 5);
            b.ring(0, 0, r + 0.5, r + 1.6, y + 1, y + 2, Material.GLASS);
            b.ring(0, 0, r + 0.5, r + 1.6, y + 3, y + 5, Material.BARRIER);
        }
        int bottom = layers[layers.length - 1];
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3 + Math.PI / 6;
            int px = (int) Math.round(Math.cos(ang) * (r + 3)), pz = (int) Math.round(Math.sin(ang) * (r + 3));
            Deco.pylon(b, px, pz, bottom - 2, layers[0] + 3, Material.RED_NETHER_BRICKS, Material.TNT, Material.SHROOMLIGHT, Material.ORANGE_STAINED_GLASS);
            Deco.island(b, px, bottom - 2, pz, 2.2, 4, Deco.DARK_ROCK, null, Deco.seed(g) + i);
        }
        spectate = look(0.5, layers[0] + 9, -r - 2, 0.5, layers[0], 0.5);
    }

    @Override
    void place(List<Participant> alive) {
        List<Participant> list = new ArrayList<>(alive);
        Collections.shuffle(list);
        List<Location> spots = circle(list.size(), r * 0.6, layers[0] + 1, Math.random() * Math.PI * 2);
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i).player();
            if (p == null) continue;
            g.toGame(p, spots.get(i));
            kit(p, list.get(i));
        }
    }

    @Override
    void begin() {
        decay = new FloorDecay(g.world, Set.of(FLOORS), Material.RED_CONCRETE, 4, 9);
    }

    @Override
    void tick() {
        if (decay == null) return;
        if (g.runTicks > 40) {
            for (Participant pa : g.alive()) {
                Player p = pa.player();
                if (p != null && p.isOnGround()) decay.step(p, g.tick);
            }
        }
        decay.tick(g.tick);
    }

    @Override
    Location revivePoint(Participant pa) {
        for (int y : layers) {
            for (int tries = 0; tries < 40; tries++) {
                double a = Math.random() * Math.PI * 2, rr = Math.random() * (r - 1);
                int x = (int) Math.round(Math.cos(a) * rr), z = (int) Math.round(Math.sin(a) * rr);
                Material m = g.world.getBlockAt(x, y, z).getType();
                for (Material f : FLOORS) if (m == f) return look(x + 0.5, y + 1, z + 0.5, 0.5, y + 1, 0.5);
            }
        }
        g.world.getBlockAt(0, layers[layers.length - 1], 0).setType(FLOORS[FLOORS.length - 1], false);
        return at(0.5, layers[layers.length - 1] + 1, 0.5);
    }
}
