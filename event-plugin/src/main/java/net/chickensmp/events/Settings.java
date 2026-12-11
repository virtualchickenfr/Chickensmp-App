package net.chickensmp.events;

/** What the host picked in the setup menu. */
final class Settings {
    static final int[] JOIN_TIMES = {30, 60, 90, 120, 180};
    static final int[] MAX_PLAYERS = {0, 8, 16, 24, 32, 50};
    static final String[] SIZES = {"Small", "Medium", "Large"};

    GameType type;
    int kit = Kit.SWORD.ordinal(); // index in Kit.values()
    int teams = 2;        // 2..4
    int join = 60;        // seconds
    int maxPlayers = 0;   // 0 = no limit
    int size = 1;         // 0 small, 1 medium, 2 large
    boolean prize = true;
    boolean arena = false;    // PvP: built arena instead of a vanilla world

    Settings(GameType type) {
        this.type = type;
    }

    Settings copy() {
        Settings s = new Settings(type);
        s.kit = kit;
        s.teams = teams;
        s.join = join;
        s.maxPlayers = maxPlayers;
        s.size = size;
        s.prize = prize;
        s.arena = arena;
        return s;
    }

    static int cycle(int[] values, int current, int dir) {
        int i = 0;
        for (int k = 0; k < values.length; k++) if (values[k] == current) i = k;
        return values[Math.floorMod(i + dir, values.length)];
    }
}
