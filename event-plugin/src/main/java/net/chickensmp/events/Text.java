package net.chickensmp.events;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;

/** Colours and text helpers in the EconomyCore style used everywhere on ChickenSMP. */
final class Text {
    static final LegacyComponentSerializer L = LegacyComponentSerializer.builder().character('&').hexColors().build();

    static final String ORANGE = "&#F97603";
    static final String YELLOW = "&#FCE300";
    static final String RED = "&#FC0000";
    static final String GREEN = "&#00FC00";
    static final String BLUE = "&#00A4FC";
    static final String PURPLE = "&#A303F9";
    static final String PINK = "&#FC00E3";
    static final String PREFIX = ORANGE + "&lEVENT &r&7» &f";

    private static final String FROM = "abcdefghijklmnopqrstuvwxyz";
    private static final String TO = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private Text() {}

    static Component c(String legacy) {
        return L.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    static void msg(CommandSender s, String m) {
        s.sendMessage(c(PREFIX + m));
    }

    static String plain(String legacy) {
        return PlainTextComponentSerializer.plainText().serialize(L.deserialize(legacy));
    }

    /** "events" → "ᴇᴠᴇɴᴛꜱ" for menu titles. */
    static String caps(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toLowerCase().toCharArray()) {
            int i = FROM.indexOf(ch);
            b.append(i < 0 ? ch : TO.charAt(i));
        }
        return b.toString();
    }

    static String time(int seconds) {
        seconds = Math.max(0, seconds);
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    static String place(int n) {
        return switch (n) {
            case 1 -> YELLOW + "&l1ST";
            case 2 -> "&#D9D9D9&l2ND";
            case 3 -> "&#E3A06B&l3RD";
            default -> "&7" + n + "TH";
        };
    }
}
