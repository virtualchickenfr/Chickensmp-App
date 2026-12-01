package net.chickensmp.events;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** One player in an event. Stays in the list after being knocked out so placements can be worked out. */
final class Participant {
    final UUID id;
    final String name;
    boolean alive = true;
    boolean left;          // left the event / logged out
    int team = -1;
    int kills;
    int fights;            // sumo: rounds fought
    int checkpoint;        // parkour: last checkpoint (0 = start)
    Location cp;           // parkour: where to go back to
    long finishedAt = -1;  // parkour: tick of finishing

    Participant(Player p) {
        this.id = p.getUniqueId();
        this.name = p.getName();
    }

    Player player() {
        Player p = Bukkit.getPlayer(id);
        return p != null && p.isOnline() ? p : null;
    }
}
