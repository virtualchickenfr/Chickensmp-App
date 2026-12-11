package net.chickensmp.nick;

import java.util.UUID;

/** One player's nickname: the plain name plus its style. */
final class Nick {
    enum Mode { NONE, SOLID, GRADIENT, CUSTOM }

    final UUID uuid;
    String real;          // real Minecraft name (last seen)
    String plain;         // plain nickname, null = no nickname (style applies to the real name)
    Mode mode = Mode.NONE;
    String a, b;          // colours (#RRGGBB) for SOLID / GRADIENT
    String raw;           // typed legacy text for CUSTOM
    boolean bold, italic;
    long changed;         // last name change (ms)

    Nick(UUID uuid, String real) { this.uuid = uuid; this.real = real; }

    String shown() { return plain != null ? plain : real; }

    boolean active() { return plain != null || mode != Mode.NONE || bold || italic; }

    /** Legacy text with &#RRGGBB colours, without the marker. */
    String legacy() {
        String name = shown();
        String fmt = (bold ? "&l" : "") + (italic ? "&o" : "");
        switch (mode) {
            case SOLID: return "&" + a + fmt + name;
            case GRADIENT: {
                StringBuilder sb = new StringBuilder();
                int n = name.length();
                for (int i = 0; i < n; i++) {
                    double t = n == 1 ? 0 : (double) i / (n - 1);
                    sb.append('&').append(mix(a, b, t)).append(fmt).append(name.charAt(i));
                }
                return sb.toString();
            }
            case CUSTOM: return raw;
            default: return fmt.isEmpty() ? name : fmt + name;
        }
    }

    static String mix(String a, String b, double t) {
        int x = Integer.parseInt(a.substring(1), 16), y = Integer.parseInt(b.substring(1), 16);
        int r = (int) Math.round(((x >> 16) & 255) * (1 - t) + ((y >> 16) & 255) * t);
        int g = (int) Math.round(((x >> 8) & 255) * (1 - t) + ((y >> 8) & 255) * t);
        int bl = (int) Math.round((x & 255) * (1 - t) + (y & 255) * t);
        return String.format("#%02X%02X%02X", r, g, bl);
    }
}
