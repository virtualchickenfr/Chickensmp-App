package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

/** Three snow floors over the void. Shovel breaks snow instantly; after a while the floor melts by itself. */
final class SpleefMode extends Mode {
    private final double r;
    private final int[] layers = {78, 71, 64};
    private FloorDecay decay;
    private boolean sudden;

    SpleefMode(EventGame g) {
        super(g);
        r = new double[]{12, 16, 20}[g.s.size];
        voidY = layers[layers.length - 1] - 6;
    }

    @Override
    void build(Build b) {
        for (int i = 0; i < layers.length; i++) {
            int y = layers[i];
            b.disk(y, r + 0.5, (p, d) -> Material.SNOW_BLOCK);
            if (i > 0) b.lights(y + 3, r - 1, 5);
            b.ring(0, 0, r + 0.5, r + 1.6, y + 1, y + 2, Material.LIGHT_BLUE_STAINED_GLASS);
            b.ring(0, 0, r + 0.5, r + 1.6, y + 3, y + 5, Material.BARRIER);
        }
        // ice pillars holding the floors, each standing on a small ice rock
        int bottom = layers[layers.length - 1];
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3 + Math.PI / 6;
            int px = (int) Math.round(Math.cos(ang) * (r + 3)), pz = (int) Math.round(Math.sin(ang) * (r + 3));
            Deco.pylon(b, px, pz, bottom - 2, layers[0] + 3, Material.PACKED_ICE, Material.BLUE_ICE, Material.SEA_LANTERN, Material.LIGHT_BLUE_STAINED_GLASS);
            Deco.island(b, px, bottom - 2, pz, 2.2, 4, Deco.ICE_ROCK, null, Deco.seed(g) + i);
        }
        spectate = look(0.5, layers[0] + 9, -r - 2, 0.5, layers[0], 0.5);
    }

    boolean inArena(Block b) {
        if (b.getType() != Material.SNOW_BLOCK) return false;
        int y = b.getY();
        boolean layer = false;
        for (int l : layers) if (l == y) layer = true;
        return layer && Math.sqrt(b.getX() * b.getX() + b.getZ() * b.getZ()) <= r + 0.5;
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
    void kit(Player p, Participant pa) {
        p.getInventory().clear();
        p.getInventory().setItem(0, Items.kit(Material.DIAMOND_SHOVEL, 1, Enchantment.EFFICIENCY, 5));
        p.getInventory().setHeldItemSlot(0);
    }

    @Override
    GameMode gameMode() {
        return GameMode.SURVIVAL;
    }

    @Override
    void begin() {
        decay = new FloorDecay(g.world, Set.of(Material.SNOW_BLOCK), Material.LIGHT_BLUE_CONCRETE, 6, 16);
    }

    @Override
    boolean canBreak(Participant p, Block b) {
        if (!inArena(b)) return false;
        Player pl = p.player();
        if (pl != null && count(pl) < 16) pl.getInventory().addItem(Items.kit(Material.SNOWBALL, 1));
        return true;
    }

    private static int count(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == Material.SNOWBALL) n += it.getAmount();
        return n;
    }

    /** A snowball hit a block. */
    void snowball(Block b) {
        if (!inArena(b)) return;
        b.setType(Material.AIR, false);
        g.world.spawnParticle(Particle.SNOWFLAKE, b.getLocation().add(0.5, 0.5, 0.5), 8, 0.3, 0.3, 0.3, 0.02);
        g.world.playSound(b.getLocation(), Sound.BLOCK_SNOW_BREAK, 0.8f, 1.2f);
    }

    @Override
    boolean damage(Participant victim, Participant attacker, EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.PROJECTILE) {
            e.setDamage(0);
            return true;
        }
        return false;
    }

    @Override
    void tick() {
        int sd = g.plugin.getConfig().getInt("spleef-melt-after-seconds", 150);
        if (!sudden && g.runTicks >= sd * 20L) {
            sudden = true;
            g.toEvent(p -> p.showTitle(net.kyori.adventure.title.Title.title(Text.c(Text.BLUE + "&lSUDDEN DEATH"), Text.c("&fThe snow starts melting!"))));
            g.sound(Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.6f, 1.2f);
        }
        if (sudden && decay != null) {
            for (Participant pa : g.alive()) {
                Player p = pa.player();
                if (p != null && p.isOnGround()) decay.step(p, g.tick);
            }
            decay.tick(g.tick);
        }
    }

    @Override
    Location revivePoint(Participant pa) {
        double a = Math.random() * Math.PI * 2;
        for (int y : layers) {
            for (double rr = 0; rr <= r - 1; rr += 1.5) {
                int x = (int) Math.round(Math.cos(a) * rr), z = (int) Math.round(Math.sin(a) * rr);
                if (g.world.getBlockAt(x, y, z).getType() == Material.SNOW_BLOCK) return look(x + 0.5, y + 1, z + 0.5, 0.5, y + 1, 0.5);
            }
        }
        g.world.getBlockAt(0, layers[0], 0).setType(Material.SNOW_BLOCK, false);
        return at(0.5, layers[0] + 1, 0.5);
    }
}
