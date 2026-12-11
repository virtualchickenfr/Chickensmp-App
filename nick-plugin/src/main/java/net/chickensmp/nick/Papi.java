package net.chickensmp.nick;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** %chickennick_name% (styled), %chickennick_plain%, %chickennick_real%, %chickennick_has%. */
final class Papi extends PlaceholderExpansion {
    private final NickPlugin pl;

    Papi(NickPlugin pl) { this.pl = pl; }

    @Override public String getIdentifier() { return "chickennick"; }
    @Override public String getAuthor() { return "ChickenSMP"; }
    @Override public String getVersion() { return pl.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer op, String id) {
        if (op == null) return "";
        Nick n = pl.get(op.getUniqueId());
        String real = op.getName() != null ? op.getName() : (n != null ? n.real : "");
        switch (id.toLowerCase()) {
            case "name":
                if (op instanceof Player p) return pl.legacyName(p);
                if (n == null || !n.active()) return real;
                return (n.plain != null ? pl.marker() : "") + n.legacy();
            case "plain": return n != null && n.plain != null ? n.plain : real;
            case "real": return real;
            case "has": return n != null && n.plain != null ? "yes" : "no";
            default: return null;
        }
    }
}
