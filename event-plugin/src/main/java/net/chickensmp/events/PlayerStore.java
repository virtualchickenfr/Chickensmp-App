package net.chickensmp.events;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * Saves everything about a player before an event (items, armour, offhand, XP, health, food, effects,
 * game mode, flight, location) to plugins/ChickenSMPEvents/saves/<uuid>.yml and puts it back afterwards.
 * The file is written before anything is changed and only deleted after a successful restore,
 * so a crash or a quit can never lose items: the next join restores it.
 */
final class PlayerStore {
    private final EventsPlugin plugin;
    private final File dir;

    PlayerStore(EventsPlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "saves");
        dir.mkdirs();
    }

    File file(UUID id) {
        return new File(dir, id + ".yml");
    }

    boolean has(UUID id) {
        return file(id).isFile();
    }

    List<UUID> all() {
        List<UUID> out = new ArrayList<>();
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (fs == null) return out;
        for (File f : fs) {
            try {
                out.add(UUID.fromString(f.getName().substring(0, f.getName().length() - 4)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return out;
    }

    /** Writes the snapshot. Returns false if it could not be written (then the player must not join). */
    boolean save(Player p) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", p.getName());
        y.set("time", System.currentTimeMillis());
        y.set("items", Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(p.getInventory().getContents())));
        Location l = p.getLocation();
        y.set("loc.world", l.getWorld().getName());
        y.set("loc.x", l.getX());
        y.set("loc.y", l.getY());
        y.set("loc.z", l.getZ());
        y.set("loc.yaw", (double) l.getYaw());
        y.set("loc.pitch", (double) l.getPitch());
        y.set("level", p.getLevel());
        y.set("exp", (double) p.getExp());
        y.set("health", p.getHealth());
        y.set("absorption", p.getAbsorptionAmount());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("exhaustion", (double) p.getExhaustion());
        y.set("fire", p.getFireTicks());
        y.set("air", p.getRemainingAir());
        y.set("gamemode", p.getGameMode().name());
        y.set("allow-flight", p.getAllowFlight());
        y.set("flying", p.isFlying());
        y.set("effects", new ArrayList<>(p.getActivePotionEffects()));
        File f = file(p.getUniqueId());
        File tmp = new File(dir, p.getUniqueId() + ".tmp");
        try {
            y.save(tmp);
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            plugin.getLogger().info("Saved " + p.getName() + " (" + countItems(p.getInventory().getContents()) + " stacks) before the event.");
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save " + p.getName() + " before the event: " + e);
            tmp.delete();
            return false;
        }
    }

    /**
     * Puts the snapshot back. teleport=false keeps the player where they are.
     * deleteFile=false keeps the file (used on quit: the next join restores again, which is harmless).
     */
    boolean restore(Player p, boolean teleport, boolean deleteFile) {
        File f = file(p.getUniqueId());
        if (!f.isFile()) return false;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        String items = y.getString("items");
        if (items == null) {
            plugin.getLogger().severe("Broken save file for " + p.getName() + " (" + f.getName() + ") - kept, nothing restored.");
            return false;
        }
        ItemStack[] contents;
        try {
            contents = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(items));
        } catch (Throwable e) {
            plugin.getLogger().severe("Could not read the items of " + p.getName() + " (" + e + ") - file kept: " + f.getName());
            return false;
        }
        p.closeInventory();
        p.setItemOnCursor(null);
        if (p.isInsideVehicle()) p.leaveVehicle();
        p.getInventory().clear();
        ItemStack[] fit = new ItemStack[p.getInventory().getSize()];
        System.arraycopy(contents, 0, fit, 0, Math.min(contents.length, fit.length));
        p.getInventory().setContents(fit);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        List<?> effects = y.getList("effects");
        if (effects != null) for (Object o : effects) if (o instanceof PotionEffect pe) p.addPotionEffect(pe);
        p.setGameMode(parseMode(y.getString("gamemode")));
        p.setLevel(y.getInt("level"));
        p.setExp((float) Math.max(0, Math.min(0.9999, y.getDouble("exp"))));
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double mh = max == null ? 20 : max.getValue();
        p.setHealth(Math.max(1, Math.min(mh, y.getDouble("health", 20))));
        p.setAbsorptionAmount(Math.max(0, y.getDouble("absorption")));
        p.setFoodLevel(y.getInt("food", 20));
        p.setSaturation((float) y.getDouble("saturation", 5));
        p.setExhaustion((float) y.getDouble("exhaustion"));
        p.setFireTicks(Math.max(0, y.getInt("fire")));
        p.setRemainingAir(y.getInt("air", p.getMaximumAir()));
        p.setFallDistance(0);
        boolean allowFlight = y.getBoolean("allow-flight") || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR;
        p.setAllowFlight(allowFlight);
        if (allowFlight) p.setFlying(y.getBoolean("flying"));
        Items.strip(p);
        if (teleport) {
            Location to = location(y);
            plugin.allowTeleport(p, to);
        }
        if (deleteFile) f.delete();
        p.updateInventory();
        plugin.getLogger().info("Restored " + p.getName() + " (" + countItems(fit) + " stacks" + (teleport ? ", sent back" : "") + (deleteFile ? "" : ", file kept") + ").");
        return true;
    }

    private Location location(YamlConfiguration y) {
        World w = Bukkit.getWorld(y.getString("loc.world", ""));
        if (w == null || plugin.isEventWorld(w)) return plugin.fallbackSpawn();
        return new Location(w, y.getDouble("loc.x"), y.getDouble("loc.y"), y.getDouble("loc.z"),
            (float) y.getDouble("loc.yaw"), (float) y.getDouble("loc.pitch"));
    }

    private static int countItems(ItemStack[] items) {
        int n = 0;
        for (ItemStack it : items) if (it != null && !it.getType().isAir()) n++;
        return n;
    }

    private static GameMode parseMode(String s) {
        try {
            return GameMode.valueOf(s);
        } catch (Exception e) {
            return GameMode.SURVIVAL;
        }
    }
}
