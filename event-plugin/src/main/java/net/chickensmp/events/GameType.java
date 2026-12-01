package net.chickensmp.events;

import java.util.List;
import org.bukkit.Material;

enum GameType {
    TEAMS("teams", "Team Fight", Material.RED_BANNER, Text.RED, true,
        List.of("Fight together with your team.", "The last team standing wins."),
        List.of("Stay with your team - friendly fire is off.", "Your team colour is on your helmet.", "Golden apples heal you, use them wisely.")),
    FFA("ffa", "Free For All", Material.DIAMOND_SWORD, Text.YELLOW, true,
        List.of("Everyone for themselves.", "The last player standing wins."),
        List.of("Everyone is your enemy.", "Use the pillars as cover.", "Golden apples heal you, use them wisely.")),
    SPLEEF("spleef", "Spleef", Material.DIAMOND_SHOVEL, Text.BLUE, false,
        List.of("Break the snow under the others.", "Fall through and you are out."),
        List.of("Your shovel breaks snow instantly.", "Every block gives you a snowball - throw it at snow to break it.", "After a while the floor starts melting.")),
    SUMO("sumo", "Sumo", Material.SLIME_BALL, Text.PINK, false,
        List.of("1v1 rounds on a small ring.", "Knock your opponent off the edge."),
        List.of("Two players fight at a time.", "Hits do no damage, only knockback.", "Fall off the ring and you are out.")),
    TNTRUN("tntrun", "TNT Run", Material.TNT, Text.ORANGE, false,
        List.of("The floor vanishes under your feet.", "Keep moving - the last one up wins."),
        List.of("Blocks disappear a moment after you step on them.", "There are three floors - fall through all and you are out.", "Never stop running!")),
    PARKOUR("parkour", "Parkour Race", Material.FEATHER, Text.GREEN, false,
        List.of("Race over a fresh course.", "The first three at the finish win."),
        List.of("Jump from block to block to the gold finish.", "Green platforms are checkpoints.", "Fell down? You go back to your checkpoint."));

    final String id;
    final String display;
    final Material icon;
    final String color;
    final boolean pvp;
    final List<String> about;
    final List<String> howTo;

    GameType(String id, String display, Material icon, String color, boolean pvp, List<String> about, List<String> howTo) {
        this.id = id;
        this.display = display;
        this.icon = icon;
        this.color = color;
        this.pvp = pvp;
        this.about = about;
        this.howTo = howTo;
    }

    String title() {
        return color + "&l" + display.toUpperCase();
    }

    static GameType of(String s) {
        if (s == null) return null;
        for (GameType t : values()) if (t.id.equalsIgnoreCase(s) || t.name().equalsIgnoreCase(s)) return t;
        return null;
    }
}
