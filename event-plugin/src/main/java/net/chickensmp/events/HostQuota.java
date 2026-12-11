package net.chickensmp.events;

import java.io.File;
import java.io.IOException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * Monthly event allowance for ranks: chickensmp.events.host.monthly.&lt;n&gt; (highest wins) lets a player host
 * n events per calendar month (Europe/Berlin). An event only counts once its countdown starts, so an event
 * that never gets enough players is free. Staff with chickensmp.events.host are not limited.
 */
final class HostQuota {
    static final String PREFIX = "chickensmp.events.host.monthly.";
    private final EventsPlugin plugin;
    private final File file;
    private YamlConfiguration data;

    HostQuota(EventsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "hosted.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    static String month() {
        return YearMonth.now(ZoneId.of("Europe/Berlin")).toString();
    }

    /** Events per month this player may host (0 = not a rank host). */
    int limit(Player p) {
        int best = 0;
        for (PermissionAttachmentInfo i : p.getEffectivePermissions()) {
            if (!i.getValue()) continue;
            String perm = i.getPermission().toLowerCase();
            if (!perm.startsWith(PREFIX)) continue;
            try {
                best = Math.max(best, Integer.parseInt(perm.substring(PREFIX.length())));
            } catch (NumberFormatException ignored) {
            }
        }
        return Math.min(best, 100);
    }

    int used(UUID id) {
        String m = data.getString(id + ".month");
        return month().equals(m) ? data.getInt(id + ".used") : 0;
    }

    int left(Player p) {
        return Math.max(0, limit(p) - used(p.getUniqueId()));
    }

    void charge(UUID id, String name) {
        int n = used(id) + 1;
        data.set(id + ".month", month());
        data.set(id + ".used", n);
        data.set(id + ".name", name);
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save hosted.yml: " + e.getMessage());
        }
        plugin.getLogger().info(name + " hosted a rank event (" + n + " this month).");
    }
}
