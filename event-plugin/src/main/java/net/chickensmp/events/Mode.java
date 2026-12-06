package net.chickensmp.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;

/** One kind of game. EventGame runs the flow (join, countdown, end), the mode builds the arena and plays. */
abstract class Mode {
    final EventGame g;
    /** Below this height a player is out (or sent back in parkour). */
    double voidY = 40;
    Location spectate;
    /** What the spectate view looks at (arena middle), set by look(). */
    Location lookAt;

    Mode(EventGame g) {
        this.g = g;
    }

    static Mode of(EventGame g) {
        return switch (g.s.type) {
            case TEAMS, FFA -> new FightMode(g);
            case SPLEEF -> new SpleefMode(g);
            case SUMO -> new SumoMode(g);
            case TNTRUN -> new TntRunMode(g);
            case PARKOUR -> new ParkourMode(g);
        };
    }

    /** Adds the arena blocks (around 0/64/0). Must set spectate. */
    abstract void build(Build b);

    /** Countdown begins: teleport everyone to their start and give the kit. */
    abstract void place(List<Participant> alive);

    /** GO! */
    void begin() {}

    /** Every tick while running (not paused). */
    void tick() {}

    /** Damage between event players. Return false to cancel. May change the damage. */
    boolean damage(Participant victim, Participant attacker, EntityDamageEvent e) {
        return false;
    }

    boolean canBreak(Participant p, Block b) {
        return false;
    }

    boolean canPlace(Participant p, Block b) {
        return false;
    }

    /** Blocks that explosions (crystals, anchors, TNT) may destroy while the game runs. */
    boolean explodable(Block b) {
        return b.getY() < 110; // never the waiting lobby (y 120 / 300)
    }

    /** Fresh vanilla terrain instead of a built arena. */
    boolean natural() {
        return false;
    }

    /** Natural modes: find and load the arena, then run done (main thread). */
    void prepareTerrain(Runnable done) {
        done.run();
    }

    /** The PvP kit of this game, or null (no kit sorting in the lobby). */
    Kit kit() {
        return null;
    }

    /** Kit for a player who is (back) in the game. */
    void kit(Player p, Participant pa) {
        p.getInventory().clear();
    }

    GameMode gameMode() {
        return GameMode.ADVENTURE;
    }

    /** Where a revived player goes. */
    abstract Location revivePoint(Participant pa);

    /** Called after a player is knocked out or leaves. */
    void out(Participant pa) {}

    /** Race modes (parkour) end by finishing, not by knocking out. */
    boolean race() {
        return false;
    }

    /** Whether this player may move right now (sumo countdown). */
    boolean frozen(Participant pa) {
        return false;
    }

    /** Boss bar line while running. */
    String bar(Participant pa) {
        return g.s.type.title() + " &7• &f" + g.alive().size() + " alive &7• " + Text.YELLOW + Text.time(g.secondsLeft());
    }

    /** Result when the time runs out: best first. Default: alive players, highest up first. */
    List<Participant> timeUp() {
        List<Participant> alive = new ArrayList<>(g.alive());
        alive.sort(Comparator.comparingDouble((Participant p) -> {
            Player pl = p.player();
            return pl == null ? -999 : -pl.getLocation().getY();
        }));
        return alive;
    }

    // ------------------------------------------------------------ helpers

    Location at(double x, double y, double z) {
        return new Location(g.world, x, y, z);
    }

    /** Location at x/y/z looking at tx/ty/tz. */
    Location look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        lookAt = new Location(g.world, tx, ty, tz);
        return new Location(g.world, x, y, z, yaw, pitch);
    }

    /** n points on a circle (block centres) facing the middle. */
    List<Location> circle(int n, double r, double y, double startAngle) {
        List<Location> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double a = startAngle + i * Math.PI * 2 / Math.max(1, n);
            double x = Math.cos(a) * r, z = Math.sin(a) * r;
            out.add(look(Math.floor(x) + 0.5, y, Math.floor(z) + 0.5, 0.5, y, 0.5));
        }
        return out;
    }
}
