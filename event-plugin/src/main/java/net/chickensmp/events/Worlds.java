package net.chickensmp.events;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/**
 * Event worlds: empty void worlds named chickensmp_event_<n> with a marker file.
 * Only folders with that name AND the marker are ever deleted.
 */
final class Worlds {
    static final String PREFIX = "chickensmp_event_";
    static final String MARKER = "chickensmp-event.marker";

    private Worlds() {}

    static final class Void extends ChunkGenerator {
        @Override public boolean shouldGenerateNoise() { return false; }
        @Override public boolean shouldGenerateSurface() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateStructures() { return false; }
        @Override public Location getFixedSpawnLocation(World world, Random random) { return new Location(world, 0.5, 121, 0.5); }
    }

    static final class Plains extends BiomeProvider {
        @Override public Biome getBiome(WorldInfo info, int x, int y, int z) { return Biome.PLAINS; }
        @Override public List<Biome> getBiomes(WorldInfo info) { return List.of(Biome.PLAINS); }
    }

    static boolean isEventName(String name) {
        return name != null && name.startsWith(PREFIX);
    }

    static World create(String name) {
        World w = new WorldCreator(name)
            .generator(new Void())
            .biomeProvider(new Plains())
            .environment(World.Environment.NORMAL)
            .generateStructures(false)
            .keepSpawnLoaded(TriState.FALSE)
            .createWorld();
        if (w == null) return null;
        try {
            Files.writeString(new File(w.getWorldFolder(), MARKER).toPath(), "Temporary ChickenSMP event world - deleted automatically.\n");
        } catch (IOException ignored) {
        }
        settings(w);
        return w;
    }

    /** A normal vanilla world with a random seed (no structures) for the PvP events. */
    static World createNatural(String name) {
        World w = new WorldCreator(name)
            .environment(World.Environment.NORMAL)
            .type(org.bukkit.WorldType.NORMAL)
            .seed(new Random().nextLong())
            .generateStructures(false)
            .keepSpawnLoaded(TriState.FALSE)
            .createWorld();
        if (w == null) return null;
        try {
            Files.writeString(new File(w.getWorldFolder(), MARKER).toPath(), "Temporary ChickenSMP event world - deleted automatically.\n");
        } catch (IOException ignored) {
        }
        settings(w);
        return w;
    }

    private static void settings(World w) {
        w.setAutoSave(false);
        w.setDifficulty(Difficulty.NORMAL);
        w.setPVP(true);
        w.setTime(6000);
        w.setStorm(false);
        w.setThundering(false);
        w.setClearWeatherDuration(Integer.MAX_VALUE / 2);
        rule(w, GameRules.ADVANCE_TIME, false);
        rule(w, GameRules.ADVANCE_WEATHER, false);
        rule(w, GameRules.KEEP_INVENTORY, true);
        rule(w, GameRules.IMMEDIATE_RESPAWN, true);
        rule(w, GameRules.SHOW_DEATH_MESSAGES, false);
        rule(w, GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        rule(w, GameRules.SPAWN_MOBS, false);
        rule(w, GameRules.SPAWN_MONSTERS, false);
        rule(w, GameRules.SPAWN_PHANTOMS, false);
        rule(w, GameRules.SPAWN_PATROLS, false);
        rule(w, GameRules.SPAWN_WANDERING_TRADERS, false);
        rule(w, GameRules.SPAWN_WARDENS, false);
        rule(w, GameRules.MOB_GRIEFING, false);
        rule(w, GameRules.BLOCK_DROPS, false);
        rule(w, GameRules.ENTITY_DROPS, false);
        rule(w, GameRules.MOB_DROPS, false);
        rule(w, GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        rule(w, GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
    }

    private static <T> void rule(World w, org.bukkit.GameRule<T> r, T v) {
        try {
            w.setGameRule(r, v);
        } catch (Throwable ignored) {
        }
    }

    /** Folder of a world that is not loaded (or the loaded world's folder). */
    static File folder(String name) {
        return new File(Bukkit.getWorldContainer(), name);
    }

    /** Deletes an unloaded event world folder. Refuses anything that is not ours. */
    static boolean deleteFolder(File dir) {
        if (dir == null || !dir.isDirectory() || !isEventName(dir.getName())) return false;
        if (!new File(dir, MARKER).isFile()) return false;
        if (Bukkit.getWorld(dir.getName()) != null) return false;
        Path root = dir.toPath().toAbsolutePath().normalize();
        Path container = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
        if (!root.getParent().equals(container)) return false;
        try (Stream<Path> s = Files.walk(root)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException e) {
            return false;
        }
        return !dir.exists();
    }

    /** Event worlds left over from a crash. */
    static int cleanup() {
        File[] dirs = Bukkit.getWorldContainer().listFiles(f -> f.isDirectory() && isEventName(f.getName()));
        int n = 0;
        if (dirs == null) return 0;
        for (File d : dirs) if (deleteFolder(d)) n++;
        return n;
    }
}
