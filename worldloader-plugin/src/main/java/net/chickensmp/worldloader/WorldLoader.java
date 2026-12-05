package net.chickensmp.worldloader;

import java.io.File;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.plugin.java.JavaPlugin;

/** Loads existing extra worlds early (before EconomyCore and Multiverse) so locations stored in them resolve. */
public final class WorldLoader extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        File container = Bukkit.getWorldContainer();
        for (String name : getConfig().getStringList("worlds")) {
            if (Bukkit.getWorld(name) != null) continue;
            File folder = new File(container, name);
            if (!new File(folder, "level.dat").isFile()) {
                getLogger().warning("World folder '" + name + "' not found - skipped.");
                continue;
            }
            long t = System.currentTimeMillis();
            try {
                World w = new WorldCreator(name).createWorld(); // settings (seed, generator, flat layers) come from its level.dat
                getLogger().info(w == null ? "Could not load " + name + "." : "Loaded " + name + " early (" + (System.currentTimeMillis() - t) + " ms).");
            } catch (Exception e) {
                getLogger().warning("Could not load " + name + ": " + e);
            }
        }
    }
}
