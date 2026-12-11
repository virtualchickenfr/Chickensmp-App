package net.chickensmp.events;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/** One running event: its world, players, phases (build → join → countdown → play → end) and staff tools. */
final class EventGame {
    enum State { BUILDING, OPEN, COUNTDOWN, RUNNING, ENDING, DONE }

    final EventsPlugin plugin;
    final Settings s;
    final String host;
    /** Player who created it; set for rank hosts, who are charged one monthly event when the countdown starts. */
    UUID hostId;
    boolean rankHost;
    private boolean charged;
    World world;
    /** Land spot of a spare world (already generated), or null. */
    int[] presetSpot;
    Mode mode;
    State state = State.BUILDING;
    Intro intro;
    final Map<UUID, Participant> players = new LinkedHashMap<>();
    final Set<UUID> watchers = new LinkedHashSet<>();
    final Set<UUID> banned = new HashSet<>();
    final List<Participant> outOrder = new ArrayList<>();
    final List<Participant> finishers = new ArrayList<>();
    final Map<UUID, UUID> lastHitBy = new HashMap<>();
    final Map<UUID, Long> lastHitAt = new HashMap<>();
    final Set<UUID> winners = new HashSet<>();
    boolean locked;
    boolean paused;
    int joinLeft;
    int countdown;
    long tick;
    long runTicks;
    long maxTicks;
    int endTicks;
    private int errors;
    private BossBar joinBar;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private Build build;
    private boolean chunksReady;
    private String endLine = "";
    private BukkitTask task;
    private Location lobby;
    private int lobbyY = 120;

    EventGame(EventsPlugin plugin, Settings s, String host) {
        this.plugin = plugin;
        this.s = s;
        this.host = host;
    }

    // ------------------------------------------------------------ setup

    boolean create() {
        String name = Worlds.PREFIX + Long.toString(System.currentTimeMillis(), 36);
        long t0 = System.nanoTime();
        boolean natural = (s.type == GameType.TEAMS || s.type == GameType.FFA) && !s.arena;
        if (natural) {
            World spare = plugin.spare.take();
            if (spare != null) {
                world = spare;
                name = spare.getName();
                presetSpot = plugin.spare.spot();
            } else world = Worlds.createNatural(name);
        } else world = Worlds.create(name);
        if (natural) lobbyY = 300;
        if (world == null) return false;
        long t1 = System.nanoTime();
        mode = Mode.of(this);
        build = new Build();
        buildLobby(build);
        mode.build(build);
        long t2 = System.nanoTime();
        build.loadAsync(world, plugin, () -> mode.prepareTerrain(() -> chunksReady = true));
        plugin.getLogger().info(String.format("Event world ready in %.0f ms (plan %.0f ms), loading %d chunks...", (t1 - t0) / 1e6, (t2 - t1) / 1e6, build.chunks().size()));
        lobby = new Location(world, 0.5, lobbyY + 1, 0.5);
        maxTicks = plugin.getConfig().getInt("max-minutes." + s.type.id, 10) * 1200L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        plugin.getLogger().info("Event " + s.type.id + " created by " + host + " in world " + name + " (" + build.size() + " blocks).");
        return true;
    }

    /** Waiting lobby: a floating plaza with a stage, tip boards and a live board (see openBoard). */
    private void buildLobby(Build b) {
        int y = lobbyY;
        double R = 11.5;
        // floor: dark tiles, quartz rings, glowing centre emblem, lamps set into the floor
        b.disk(y, R, (p, d) -> {
            int x = p[0], z = p[1];
            if (d < 1.2) return Material.OCHRE_FROGLIGHT;
            if (d < 2.3) return Material.ORANGE_CONCRETE;
            if (d < 3.0) return Material.SMOOTH_QUARTZ;
            if (d > 6.7 && d < 7.5) return Material.SMOOTH_QUARTZ;
            if (d > 10.4) return Material.POLISHED_BLACKSTONE_BRICKS;
            if (Math.abs(d - 8.9) < 0.5 && (x == 0 || z == 0 || Math.abs(x) == Math.abs(z))) return Material.SEA_LANTERN;
            if (x == 0 || z == 0 || Math.abs(x) == Math.abs(z)) return Material.POLISHED_DEEPSLATE;
            return ((x + z) & 1) == 0 ? Material.DEEPSLATE_TILES : Material.POLISHED_DEEPSLATE;
        });
        Deco.island(b, 0, y, 0, R, 11, Deco.DARK_ROCK, Material.POLISHED_BLACKSTONE, 31L);
        // low rail around the edge
        b.ring(0, 0, 10.4, R, y + 1, y + 1, Material.POLISHED_BLACKSTONE_SLAB);
        // pillars with lanterns, leaving the stage side (north) open
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8 + i * Math.PI / 4;
            int px = (int) Math.round(Math.sin(a) * 9.6), pz = (int) Math.round(Math.cos(a) * 9.6);
            if (pz < -6) continue;
            for (int k = 1; k <= 4; k++) b.set(px, y + k, pz, k == 3 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
            b.set(px, y + 5, pz, Material.GILDED_BLACKSTONE);
            b.set(px, y + 6, pz, Material.LANTERN);
            int ox = px > 0 ? -1 : 1;
            if (b.at(px + ox, y + 1, pz) == null) b.set(px + ox, y + 1, pz, Material.FLOWERING_AZALEA);
        }
        // stage backdrop on the north edge
        for (int x = -5; x <= 5; x++) for (int k = 1; k <= 6; k++) {
            boolean edge = Math.abs(x) == 5 || k == 6;
            boolean glow = !edge && k >= 2 && k <= 5 && Math.abs(x) <= 3 && (k == 2 || k == 5 || Math.abs(x) == 3);
            b.set(x, y + k, -10, edge ? Material.POLISHED_BLACKSTONE_BRICKS : glow ? Material.OCHRE_FROGLIGHT : Material.BLACKSTONE);
            if (edge || k == 1) b.set(x, y + k, -11, Material.POLISHED_BLACKSTONE_BRICKS);
        }
        for (int x = -5; x <= 5; x++) b.set(x, y + 7, -10, Math.abs(x) % 2 == 1 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE_SLAB);
        b.set(-5, y + 8, -10, Material.LANTERN);
        b.set(5, y + 8, -10, Material.LANTERN);
        for (int x = -4; x <= 4; x++) for (int z = -9; z <= -8; z++) b.set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
        // invisible walls and roof so nobody falls or gets out
        b.ring(0, 0, R, R + 1.3, y + 1, y + 9, Material.BARRIER);
        b.disk(y + 10, R + 1.3, (p, d) -> Material.BARRIER);
        // boards
        b.label(0.5, y + 3.9, -8.4, Text.ORANGE + "&lEVENT\n" + s.type.title() + "\n&7" + s.type.about.get(0), 1.6f);
        String tips;
        if (mode.kit() != null) {
            tips = Text.YELLOW + "&lKIT: &f" + mode.kit().title()
                + "\n\n&fSort your inventory now" + "\n&7Your order is saved for this kit"
                + "\n&7and used for every revive and rekit." + "\n\n&7Items work once the game starts.";
        } else {
            List<String> how = s.type.howTo;
            StringBuilder sb = new StringBuilder(Text.YELLOW + "&lHOW TO PLAY");
            for (int i = 0; i < Math.min(4, how.size()); i++) sb.append("\n&f").append(how.get(i));
            tips = sb.toString();
        }
        b.label(-6.5, y + 2.4, -5.5, tips, 1.0f);
        String rules = Text.YELLOW + "&lRULES\n" + (s.type == GameType.FFA ? "\n&fNo teaming" : "") + "\n&fNo leaving to dodge a loss\n&7You get all your items back"
            + "\n&7when the event ends." + (s.prize ? "\n\n" + Text.YELLOW + "&lPRIZE &f" + plugin.getConfig().getString("prize-text", "yes") : "");
        b.label(7.5, y + 2.4, -5.5, rules, 1.0f);
    }

    private org.bukkit.entity.TextDisplay board;

    /** Live board in the lobby: players joined and time left. */
    private void updateBoard() {
        if (world == null) return;
        if (state != State.OPEN) {
            if (board != null) { board.remove(); board = null; }
            return;
        }
        if (board == null || !board.isValid()) {
            board = world.spawn(new Location(world, 0.5, lobbyY + 2.2, -8.4), org.bukkit.entity.TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                d.setShadowed(true);
                d.setBackgroundColor(org.bukkit.Color.fromARGB(150, 10, 12, 16));
                d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(1.3f, 1.3f, 1.3f), new org.joml.Quaternionf()));
            });
        }
        String max = s.maxPlayers > 0 ? "&7/" + s.maxPlayers : "";
        board.text(Text.c("&f" + players.size() + max + " &7players  &8|  &fStarts in " + Text.YELLOW + Math.max(0, joinLeft) + "s"
            + (players.size() < minPlayers() ? "\n&7Needs " + Text.YELLOW + minPlayers() + " &7players" : "")));
    }

    // ------------------------------------------------------------ main loop

    private void tick() {
        tick++;
        try {
            switch (state) {
                case BUILDING -> {
                    if (chunksReady && build.place(world, 4000)) opened();
                    else if (!chunksReady && tick > 20L * (mode.natural() ? 240 : 60)) cancel("The arena could not be loaded.");
                }
                case OPEN -> {
                    if (tick % 20 == 0) {
                        joinLeft--;
                        if (joinLeft == 30 || joinLeft == 10) remind();
                        if (joinLeft <= 5 && joinLeft > 0) sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.6f);
                        if (joinLeft <= 0) {
                            if (players.size() >= minPlayers()) startCountdown();
                            else cancel("Not enough players joined (" + players.size() + "/" + minPlayers() + ").");
                        }
                    }
                    if (tick % 10 == 0) { updateBars(); updateBoard(); }
                }
                case COUNTDOWN -> {
                    if (board != null) updateBoard();
                    if (intro != null && intro.tick()) break;
                    if (tick % 20 == 0) {
                        if (countdown > 0) {
                            String c = countdown <= 3 ? Text.RED : Text.YELLOW;
                            int n = countdown;
                            toEvent(p -> p.showTitle(Title.title(Text.c(c + "&l" + n), Text.c("&f" + s.type.display + " starts!"),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(100)))));
                            sound(Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.8f + (5 - Math.min(5, n)) * 0.1f);
                            countdown--;
                        } else {
                            begin();
                        }
                    }
                    if (tick % 10 == 0) updateBars();
                }
                case RUNNING -> {
                    if (!paused) {
                        runTicks++;
                        mode.tick();
                        if (state == State.RUNNING) voidCheck();
                        if (state == State.RUNNING && runTicks >= maxTicks) timeUp();
                    }
                    if (tick % 10 == 0) updateBars();
                }
                case ENDING -> {
                    endTicks--;
                    if (endTicks % 10 == 0) updateBars();
                    if (endTicks > 60 && endTicks % 12 == 0) {
                        for (UUID id : winners) {
                            Player p = Bukkit.getPlayer(id);
                            if (p != null && p.getWorld().equals(world)) firework(p.getLocation());
                        }
                    }
                    if (endTicks <= 0) finish();
                }
                default -> {
                }
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Error in the event (" + s.type.id + ", " + state + ")", t);
            if (++errors >= 3 && state != State.DONE) cancel("Something went wrong - everyone gets their items back.");
        }
    }

    int minPlayers() {
        return Math.max(2, plugin.getConfig().getInt("min-players", 2));
    }

    int secondsLeft() {
        return (int) Math.max(0, (maxTicks - runTicks) / 20);
    }

    private void opened() {
        state = State.OPEN;
        joinLeft = s.join;
        joinBar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(joinBar);
        updateBars();
        announce(true);
        plugin.getLogger().info("Event " + s.type.id + " is open for joining (" + s.join + " s).");
        plugin.lobby.eventOpened(this);
    }

    void showJoinBar(Player p) {
        if (joinBar != null && state == State.OPEN) p.showBossBar(joinBar);
    }

    /** Chat + title for the whole server with a click-to-join button. */
    void announce(boolean title) {
        Component join = Text.c(Text.GREEN + "&l[ ▶ CLICK TO JOIN ]")
            .clickEvent(ClickEvent.runCommand("/event join"))
            .hoverEvent(HoverEvent.showText(Text.c("&fJoin the " + s.type.display + " event")));
        Component spec = Text.c("&7&l[ SPECTATE ]")
            .clickEvent(ClickEvent.runCommand("/event spectate"))
            .hoverEvent(HoverEvent.showText(Text.c("&fWatch the event")));
        List<Component> lines = new ArrayList<>();
        lines.add(Component.empty());
        lines.add(Text.c(Text.PREFIX + s.type.title() + " &fevent is starting!"));
        for (String a : s.type.about) lines.add(Text.c("&7  " + a));
        if (mode.kit() != null) lines.add(Text.c("&7  Kit: " + mode.kit().title() + (s.type == GameType.TEAMS ? " &7• Teams: &f" + s.teams : "")));
        if (mode.natural()) lines.add(Text.c("&7  Map: &fa fresh vanilla world"));
        else if (s.arena && s.type.pvp) lines.add(Text.c("&7  Map: &fthe arena"));
        if (s.prize) lines.add(Text.c("&7  Prize: " + plugin.getConfig().getString("prize-text", "&fyes")));
        lines.add(Text.c("&7  Starts in " + Text.YELLOW + joinLeft + "s &7• &f/event join"));
        lines.add(Text.c("  ").append(join).append(Text.c("  ")).append(spec));
        lines.add(Component.empty());
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (Component c : lines) p.sendMessage(c);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
            if (title && plugin.getConfig().getBoolean("announce-title", true) && !players.containsKey(p.getUniqueId())) {
                p.showTitle(Title.title(Text.c(Text.ORANGE + "&lEVENT"), Text.c(s.type.title() + " &7• &f/event join"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(500))));
            }
        }
        for (Component c : lines) Bukkit.getConsoleSender().sendMessage(c);
    }

    private void remind() {
        Component join = Text.c(Text.GREEN + "&l[ JOIN ]").clickEvent(ClickEvent.runCommand("/event join"))
            .hoverEvent(HoverEvent.showText(Text.c("&fJoin the " + s.type.display + " event")));
        Component msg = Text.c(Text.PREFIX + s.type.title() + " &fstarts in " + Text.YELLOW + joinLeft + "s &7(" + players.size() + " joined) ").append(join);
        for (Player p : Bukkit.getOnlinePlayers()) if (!inSession(p.getUniqueId())) p.sendMessage(msg);
    }

    // ------------------------------------------------------------ joining and leaving

    boolean inSession(UUID id) {
        if (state == State.DONE) return false;
        return players.containsKey(id) && !players.get(id).left || watchers.contains(id);
    }

    boolean isPlaying(UUID id) {
        Participant p = players.get(id);
        return state != State.DONE && p != null && !p.left;
    }

    String join(Player p) {
        UUID id = p.getUniqueId();
        if (isPlaying(id)) return "You are already in the event.";
        if (state == State.BUILDING) return "The event is still being set up - try again in a moment.";
        if (state != State.OPEN) return "The event has already started. Use " + Text.YELLOW + "/event spectate &fto watch.";
        if (locked) return "Joining is closed for this event.";
        if (banned.contains(id)) return "You were removed from this event.";
        if (s.maxPlayers > 0 && players.size() >= s.maxPlayers) return "The event is full (" + s.maxPlayers + " players).";
        if (plugin.inLimbo(p)) return "Log in first.";
        if (p.isDead()) return "You can't join while dead.";
        if (watchers.contains(id)) leave(p, false, true);
        if (plugin.store.has(id)) plugin.store.restore(p, false, true);
        if (!plugin.store.save(p)) return "Your items could not be saved, so you can't join right now. Tell a staff member.";
        Participant pa = new Participant(p);
        players.put(id, pa);
        prepare(p, GameMode.ADVENTURE);
        tp(p, lobbySpot());
        lobbyItems(p);
        if (mode.kit() != null) {
            Text.msg(p, "Sort your " + mode.kit().title() + " &fkit now! Your order is saved and used in every " + mode.kit().display + " event.");
            Text.msg(p, "Leave with " + Text.YELLOW + "/event leave&f.");
        }
        p.showTitle(Title.title(Text.c(Text.ORANGE + "&lJOINED"), Text.c(s.type.title() + " &fstarts soon"),
            Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1600), Duration.ofMillis(400))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
        for (String line : s.type.howTo) p.sendMessage(Text.c("&7 • &f" + line));
        toEvent(o -> o.sendMessage(Text.c(Text.GREEN + "+ &f" + p.getName() + " &7joined the event (" + players.size() + ")")));
        plugin.getLogger().info(p.getName() + " joined the event (" + players.size() + ")");
        updateBars();
        return null;
    }

    String spectate(Player p) {
        UUID id = p.getUniqueId();
        if (isPlaying(id)) return "You are already in the event.";
        if (watchers.contains(id)) return "You are already watching.";
        if (state == State.BUILDING || state == State.ENDING || state == State.DONE) return "There is nothing to watch right now.";
        if (plugin.inLimbo(p)) return "Log in first.";
        if (plugin.store.has(id)) plugin.store.restore(p, false, true);
        if (!plugin.store.save(p)) return "Your items could not be saved. Tell a staff member.";
        watchers.add(id);
        prepare(p, GameMode.SPECTATOR);
        tp(p, state == State.OPEN ? lobby : mode.spectate);
        Text.msg(p, "You are watching the event. Leave with " + Text.YELLOW + "/event leave&f.");
        if (state == State.OPEN) p.showBossBar(joinBar); else bar(p);
        return null;
    }

    /** Leave by choice, kick or logout. quitting=true keeps the save file for the next join. */
    boolean leave(Player p, boolean quitting, boolean silent) {
        UUID id = p.getUniqueId();
        if (intro != null) intro.drop(p);
        Participant pa = players.get(id);
        boolean watcher = watchers.remove(id);
        if ((pa == null || pa.left) && !watcher) return false;
        if (pa != null && !pa.left) {
            if (state == State.OPEN || state == State.BUILDING || state == State.COUNTDOWN) {
                players.remove(id);
                if (!silent) toEvent(o -> o.sendMessage(Text.c(Text.RED + "- &f" + p.getName() + " &7left the event (" + players.size() + ")")));
            } else {
                pa.left = true;
                if (pa.alive && state == State.RUNNING) eliminate(pa, null, "left the event");
            }
        }
        hideBar(p);
        if (joinBar != null) p.hideBossBar(joinBar);
        if (state == State.OPEN) p.showBossBar(joinBar);
        plugin.store.restore(p, true, !quitting);
        if (!quitting && !silent) Text.msg(p, "You left the event. Your items are back.");
        if (state == State.COUNTDOWN && countPlaying() < minPlayers()) cancel("Not enough players left.");
        else checkEnd();
        return true;
    }

    int countPlaying() {
        int n = 0;
        for (Participant p : players.values()) if (!p.left) n++;
        return n;
    }

    List<Participant> alive() {
        List<Participant> out = new ArrayList<>();
        for (Participant p : players.values()) if (p.alive && !p.left) out.add(p);
        return out;
    }

    // ------------------------------------------------------------ the game

    void startCountdown() {
        if (state != State.OPEN) return;
        state = State.COUNTDOWN;
        if (rankHost && !charged && hostId != null) { charged = true; plugin.quota.charge(hostId, host); }
        countdown = Math.max(3, plugin.getConfig().getInt("countdown-seconds", 5));
        if (joinBar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(joinBar);
        joinBar = null;
        List<Participant> list = new ArrayList<>();
        for (Participant pa : players.values()) if (!pa.left && pa.player() != null) list.add(pa);
        if (mode.kit() != null) for (Participant pa : list) {
            try {
                plugin.layouts.capture(pa.player(), mode.kit());
            } catch (Exception ex) {
                plugin.getLogger().warning("Could not read the kit order of " + pa.name + ": " + ex);
            }
        }
        mode.place(list);
        for (UUID id : watchers) {
            Player w = Bukkit.getPlayer(id);
            if (w != null) tp(w, mode.spectate);
        }
        toEvent(this::bar);
        if (plugin.getConfig().getBoolean("intro-cutscene", false)) {
            try {
                intro = new Intro(this, plugin.getConfig().getInt("intro-seconds", 7));
                intro.start();
            } catch (Exception ex) {
                plugin.getLogger().warning("Intro cutscene failed: " + ex);
                if (intro != null) intro.stop();
                intro = null;
            }
        }
        Bukkit.broadcast(Text.c(Text.PREFIX + s.type.title() + " &fhas started with " + Text.YELLOW + list.size() + " &fplayers. &7(/event spectate to watch)"));
    }

    private void begin() {
        state = State.RUNNING;
        runTicks = 0;
        toEvent(p -> p.showTitle(Title.title(Text.c(Text.GREEN + "&lGO!"), Text.c("&fGood luck!"),
            Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ofMillis(300)))));
        sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.4f);
        mode.begin();
        checkEnd();
    }

    private void voidCheck() {
        if (mode.race()) return;
        for (Participant pa : alive()) {
            Player p = pa.player();
            if (p == null) continue;
            if (!p.getWorld().equals(world)) {
                leave(p, false, false);
                continue;
            }
            if (p.getLocation().getY() < mode.voidY) eliminate(pa, recentAttacker(pa), "fell");
        }
    }

    Player recentAttacker(Participant pa) {
        UUID a = lastHitBy.get(pa.id);
        Long at = lastHitAt.get(pa.id);
        if (a == null || at == null || tick - at > 200) return null;
        Player p = Bukkit.getPlayer(a);
        return p != null && isPlaying(a) ? p : null;
    }

    void eliminate(Participant pa, Player killer, String how) {
        if (!pa.alive || state != State.RUNNING) return;
        pa.alive = false;
        outOrder.add(pa);
        Participant kp = killer == null ? null : players.get(killer.getUniqueId());
        if (kp != null && kp != pa) kp.kills++; else kp = null;
        Player p = pa.player();
        if (p != null && !pa.left) {
            Location l = p.getLocation();
            world.spawnParticle(Particle.CLOUD, l.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.05);
            world.spawnParticle(Particle.DUST, l.clone().add(0, 1, 0), 30, 0.4, 0.7, 0.4, 0, new Particle.DustOptions(Color.fromRGB(0xF97603), 1.4f));
            world.playSound(l, Sound.ENTITY_PLAYER_HURT, 1f, 0.8f);
            prepare(p, GameMode.SPECTATOR);
            tp(p, mode.spectate);
            String sub = kp != null ? "&fby " + Text.RED + killer.getName() : "&f" + how;
            p.showTitle(Title.title(Text.c(Text.RED + "&lELIMINATED"), Text.c(sub),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2200), Duration.ofMillis(600))));
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_HURT, 0.5f, 1.3f);
            p.sendMessage(Text.c(Text.PREFIX + "You are out - you can keep watching. ")
                .append(Text.c(Text.RED + "&l[ LEAVE ]").clickEvent(ClickEvent.runCommand("/event leave"))
                    .hoverEvent(HoverEvent.showText(Text.c("&fLeave and get your items back")))));
        }
        if (kp != null) {
            killer.sendActionBar(Text.c(Text.RED + "⚔ &f+1 kill &7• " + Text.YELLOW + pa.name));
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        }
        int left = alive().size();
        String by = kp != null ? " &7by " + Text.RED + killer.getName() : " &7(" + how + ")";
        if (!mode.race()) toEvent(o -> o.sendMessage(Text.c(Text.RED + "☠ &f" + pa.name + " &7is out" + by + " &7• " + Text.YELLOW + left + " &7left")));
        plugin.getLogger().info(pa.name + " is out (" + (kp != null ? "by " + killer.getName() : how) + "), " + left + " left");
        mode.out(pa);
        checkEnd();
    }

    boolean revive(Participant pa) {
        if (state != State.RUNNING || pa.alive || pa.left || mode.race()) return false;
        Player p = pa.player();
        if (p == null) return false;
        pa.alive = true;
        outOrder.remove(pa);
        prepare(p, mode.gameMode());
        tp(p, mode.revivePoint(pa));
        mode.kit(p, pa);
        p.showTitle(Title.title(Text.c(Text.GREEN + "&lREVIVED"), Text.c("&fYou are back in the game!")));
        p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.7f, 1.2f);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.3);
        toEvent(o -> o.sendMessage(Text.c(Text.GREEN + "✚ &f" + pa.name + " &7was revived")));
        plugin.getLogger().info(pa.name + " was revived");
        return true;
    }

    boolean rekit(Participant pa) {
        if (state != State.RUNNING || !pa.alive || pa.left) return false;
        Player p = pa.player();
        if (p == null) return false;
        p.setItemOnCursor(null);
        mode.kit(p, pa);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, 1f, 1f);
        Text.msg(p, "You got a fresh kit.");
        return true;
    }

    int healAll() {
        int n = 0;
        for (Participant pa : alive()) {
            Player p = pa.player();
            if (p == null) continue;
            p.setHealth(maxHealth(p));
            p.setFireTicks(0);
            for (PotionEffectType t : new PotionEffectType[]{PotionEffectType.POISON, PotionEffectType.WITHER, PotionEffectType.SLOWNESS, PotionEffectType.WEAKNESS, PotionEffectType.BLINDNESS})
                p.removePotionEffect(t);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
            n++;
        }
        toEvent(o -> Text.msg(o, "Everyone was healed."));
        return n;
    }

    void kick(Player p) {
        banned.add(p.getUniqueId());
        if (leave(p, false, true)) Text.msg(p, "You were removed from the event. Your items are back.");
        toEvent(o -> o.sendMessage(Text.c(Text.RED + "- &f" + p.getName() + " &7was removed from the event")));
    }

    void setPaused(boolean on) {
        if (state != State.RUNNING || paused == on) return;
        paused = on;
        toEvent(p -> p.showTitle(Title.title(Text.c(on ? Text.YELLOW + "&lPAUSED" : Text.GREEN + "&lRESUMED"),
            Text.c(on ? "&fA staff member paused the event" : "&fGo!"))));
        sound(on ? Sound.BLOCK_BEACON_DEACTIVATE : Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
    }

    boolean frozen(Participant pa) {
        if (pa == null || pa.left || !pa.alive) return false;
        if (intro != null && intro.running) return false;
        return state == State.COUNTDOWN || (state == State.RUNNING && (paused || mode.frozen(pa)));
    }

    // ------------------------------------------------------------ damage

    static Player attacker(org.bukkit.event.entity.EntityDamageEvent e) {
        try {
            if (e.getDamageSource().getCausingEntity() instanceof Player p) return p;
        } catch (Throwable ignored) {
        }
        if (e instanceof org.bukkit.event.entity.EntityDamageByEntityEvent ee) {
            org.bukkit.entity.Entity d = ee.getDamager();
            if (d instanceof Player p) return p;
            if (d instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player p) return p;
            if (d instanceof org.bukkit.entity.TNTPrimed t && t.getSource() instanceof Player p) return p;
        }
        return null;
    }

    private static String cause(org.bukkit.event.entity.EntityDamageEvent.DamageCause c) {
        return switch (c) {
            case FALL -> "fell too far";
            case VOID -> "fell into the void";
            case PROJECTILE -> "was shot";
            case FIRE, FIRE_TICK, LAVA -> "burned";
            case DROWNING -> "drowned";
            default -> "died";
        };
    }

    /** All damage to players in the event world goes through here. The event rules win over other plugins. */
    void onDamage(Player p, org.bukkit.event.entity.EntityDamageEvent e) {
        Participant v = players.get(p.getUniqueId());
        if (v == null || v.left || !v.alive || state != State.RUNNING || paused) {
            e.setCancelled(true);
            if (e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID) rescue(p);
            return;
        }
        Player ap = attacker(e);
        Participant a = ap == null ? null : players.get(ap.getUniqueId());
        if (ap != null && (a == null || a.left || !a.alive)) {
            e.setCancelled(true);
            return;
        }
        if (e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID) {
            e.setCancelled(true);
            if (mode.race()) ((ParkourMode) mode).back(v);
            else eliminate(v, recentAttacker(v), "fell into the void");
            return;
        }
        if (!mode.damage(v, a, e)) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        if (a != null && a != v) {
            lastHitBy.put(v.id, a.id);
            lastHitAt.put(v.id, tick);
        }
        if (e.getFinalDamage() >= p.getHealth() + p.getAbsorptionAmount()) {
            if (p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) return; // vanilla totem pop
            e.setCancelled(true);
            Player killer = ap != null && a != v ? ap : recentAttacker(v);
            eliminate(v, killer, cause(e.getCause()));
        }
    }

    /** Someone not playing fell out of the world: put them somewhere safe. */
    void rescue(Player p) {
        Participant pa = players.get(p.getUniqueId());
        if (state == State.OPEN || state == State.BUILDING) tp(p, lobbySpot());
        else if (pa != null && pa.alive && !pa.left && state == State.COUNTDOWN) tp(p, mode.revivePoint(pa));
        else tp(p, mode.spectate);
        p.setFallDistance(0);
    }

    /** A player died anyway (e.g. /kill): treat it like being knocked out. Called one tick after the respawn. */
    void afterDeath(Player p) {
        Participant pa = players.get(p.getUniqueId());
        if (pa != null && !pa.left && pa.alive && state == State.RUNNING) {
            eliminate(pa, recentAttacker(pa), "died");
            return;
        }
        if (pa != null && !pa.left && (state == State.OPEN || state == State.BUILDING)) {
            prepare(p, GameMode.ADVENTURE);
            tp(p, lobbySpot());
            lobbyItems(p);
            return;
        }
        if (pa != null && !pa.left && pa.alive && state == State.COUNTDOWN) {
            toGame(p, mode.revivePoint(pa));
            mode.kit(p, pa);
            return;
        }
        if (inSession(p.getUniqueId())) {
            prepare(p, GameMode.SPECTATOR);
            tp(p, state == State.OPEN ? lobby : mode.spectate);
        }
    }

    Location respawnPoint() {
        return state == State.OPEN || state == State.BUILDING ? lobby : mode.spectate;
    }

    // ------------------------------------------------------------ ending

    void checkEnd() {
        if (state != State.RUNNING) return;
        List<Participant> alive = alive();
        if (mode.race()) {
            if (alive.isEmpty()) endRanking(mode.timeUp(), "");
            return;
        }
        if (s.type == GameType.TEAMS) {
            Set<Integer> teams = new HashSet<>();
            for (Participant p : alive) teams.add(p.team);
            if (teams.size() <= 1) endTeam(teams.isEmpty() ? -1 : teams.iterator().next());
        } else if (alive.size() <= 1) {
            List<Participant> ranking = new ArrayList<>(alive);
            List<Participant> out = new ArrayList<>(outOrder);
            Collections.reverse(out);
            ranking.addAll(out);
            endRanking(ranking, "");
        }
    }

    /** Host pressed "end now" or the time ran out: best players win. */
    void timeUp() {
        if (state != State.RUNNING) return;
        toEvent(p -> p.showTitle(Title.title(Text.c(Text.YELLOW + "&lTIME UP"), Text.c(""))));
        if (s.type == GameType.TEAMS) {
            endTeam(((FightMode) mode).bestTeam());
            return;
        }
        List<Participant> ranking = mode.timeUp();
        if (!mode.race()) {
            List<Participant> out = new ArrayList<>(outOrder);
            Collections.reverse(out);
            ranking = new ArrayList<>(ranking);
            ranking.addAll(out);
        }
        endRanking(ranking, "");
    }

    private void endTeam(int team) {
        List<Participant> win = new ArrayList<>();
        if (team >= 0) for (Participant p : players.values()) if (p.team == team && !p.left) win.add(p);
        String headline = team < 0 ? "&fNobody won." : "&fTeam " + FightMode.teamName(team) + " &fwon!";
        finishGame(win, List.of(), headline);
    }

    void endRanking(List<Participant> ranking, String extra) {
        List<Participant> clean = new ArrayList<>();
        for (Participant p : ranking) if (!p.left && !clean.contains(p)) clean.add(p);
        List<Participant> first = clean.isEmpty() ? List.of() : List.of(clean.get(0));
        String headline = first.isEmpty() ? "&fNobody won." : Text.YELLOW + first.get(0).name + " &fwon!";
        finishGame(first, clean, headline);
    }

    private void finishGame(List<Participant> win, List<Participant> ranking, String headline) {
        if (state != State.RUNNING) return;
        state = State.ENDING;
        paused = false;
        endTicks = 20 * Math.max(5, plugin.getConfig().getInt("end-seconds", 9));
        for (Participant p : win) winners.add(p.id);
        endLine = headline;
        String winnerNames = String.join(", ", win.stream().map(p -> p.name).toList());
        toEvent(p -> {
            boolean w = winners.contains(p.getUniqueId());
            p.showTitle(Title.title(Text.c(w ? Text.YELLOW + "&lVICTORY!" : Text.RED + "&lGAME OVER"),
                Text.c(w ? "&fYou won the " + s.type.display + " event" : headline),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(3500), Duration.ofMillis(800))));
            p.playSound(p.getLocation(), w ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_NOTE_BLOCK_BASS, 1f, w ? 1f : 0.7f);
            if (p.getGameMode() != GameMode.SPECTATOR) {
                p.getInventory().clear();
                p.setGameMode(GameMode.ADVENTURE);
            }
        });
        // server-wide result
        List<Component> lines = new ArrayList<>();
        lines.add(Component.empty());
        lines.add(Text.c(Text.PREFIX + s.type.title() + " &fis over! " + headline));
        if (s.type == GameType.TEAMS) {
            if (!win.isEmpty()) lines.add(Text.c("&7  Winners: &f" + winnerNames));
        } else {
            for (int i = 0; i < Math.min(3, ranking.size()); i++) {
                Participant p = ranking.get(i);
                lines.add(Text.c("  " + Text.place(i + 1) + " &f" + p.name + (s.type.pvp ? " &7(" + p.kills + (p.kills == 1 ? " kill)" : " kills)") : "")));
            }
        }
        lines.add(Component.empty());
        for (Component c : lines) Bukkit.broadcast(c);
        if (s.prize) prizes(win, ranking);
        plugin.getLogger().info("Event " + s.type.id + " finished. Winner(s): " + (winnerNames.isEmpty() ? "-" : winnerNames));
    }

    private void prizes(List<Participant> win, List<Participant> ranking) {
        List<String> first = plugin.getConfig().getStringList("prize.first");
        List<String> second = plugin.getConfig().getStringList("prize.second");
        List<String> third = plugin.getConfig().getStringList("prize.third");
        List<String> everyone = plugin.getConfig().getStringList("prize.everyone");
        List<String[]> run = new ArrayList<>();
        for (Participant p : win) for (String c : first) run.add(new String[]{c, p.name});
        if (s.type != GameType.TEAMS) {
            if (ranking.size() > 1) for (String c : second) run.add(new String[]{c, ranking.get(1).name});
            if (ranking.size() > 2) for (String c : third) run.add(new String[]{c, ranking.get(2).name});
        }
        for (Participant p : players.values()) if (!p.left) for (String c : everyone) run.add(new String[]{c, p.name});
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (String[] r : run) {
                String cmd = r[0].replace("{player}", r[1]).replace("{event}", s.type.id);
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                try {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                    plugin.getLogger().info("Prize: " + cmd);
                } catch (Throwable t) {
                    plugin.getLogger().warning("Prize command failed: " + cmd + " (" + t + ")");
                }
            }
        }, 20L);
    }

    /** Cancel without winners (host, too few players, error, server stop). */
    void cancel(String why) {
        if (state == State.DONE) return;
        boolean announced = state != State.BUILDING;
        if (announced) Bukkit.broadcast(Text.c(Text.PREFIX + s.type.title() + " &fwas cancelled. &7" + why));
        plugin.getLogger().info("Event " + s.type.id + " cancelled: " + why);
        finish();
    }

    /** Everyone back with their items, world unloaded and deleted. */
    void finish() {
        if (state == State.DONE) return;
        if (intro != null) intro.stop();
        state = State.DONE;
        if (task != null) task.cancel();
        if (joinBar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(joinBar);
        List<UUID> ids = new ArrayList<>(players.keySet());
        ids.addAll(watchers);
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            Participant pa = players.get(id);
            if (p == null || (pa != null && pa.left && !watchers.contains(id))) continue;
            hideBar(p);
            try {
                plugin.store.restore(p, true, true);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Could not restore " + p.getName() + " - the save file is kept for the next join", t);
            }
        }
        players.clear();
        watchers.clear();
        for (BossBar b : bars.values()) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(b);
        bars.clear();
        plugin.closeWorld(world);
        plugin.ended(this);
    }

    // ------------------------------------------------------------ helpers

    /** Southern half of the lobby, looking at the sign on the north edge. */
    private Location lobbySpot() {
        double x = 0.5 + (Math.random() * 10 - 5), z = 0.5 + Math.random() * 6;
        return mode.look(x, lobbyY + 1, z, 0.5, lobbyY + 3.0, -8.4);
    }

    private void lobbyItems(Player p) {
        if (mode.kit() != null) {
            plugin.layouts.give(p, mode.kit());
            return;
        }
        p.getInventory().setItem(0, Items.tool(Material.BOOK, "guide", Text.ORANGE + "&lHOW TO PLAY", "&7Right-click to read the rules."));
        p.getInventory().setItem(8, Items.tool(Material.RED_DYE, "leave", Text.RED + "&lLEAVE EVENT", "&7Right-click to leave.", "&7You get your items back."));
    }

    void guide(Player p) {
        p.sendMessage(Text.c(Text.PREFIX + s.type.title()));
        for (String line : s.type.howTo) p.sendMessage(Text.c("&7 • &f" + line));
    }

    /** Clean player for the event: empty inventory, full health, no effects. */
    void prepare(Player p, GameMode gm) {
        p.closeInventory();
        p.setItemOnCursor(null);
        if (p.isInsideVehicle()) p.leaveVehicle();
        p.setGliding(false);
        p.getInventory().clear();
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setGameMode(gm);
        p.setAllowFlight(gm == GameMode.SPECTATOR);
        p.setFlying(gm == GameMode.SPECTATOR);
        p.setHealth(maxHealth(p));
        p.setAbsorptionAmount(0);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExhaustion(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setLevel(0);
        p.setExp(0);
        p.setRemainingAir(p.getMaximumAir());
    }

    static double maxHealth(Player p) {
        var at = p.getAttribute(Attribute.MAX_HEALTH);
        return at == null ? 20 : at.getValue();
    }

    /** Teleport inside the event (allowed by the teleport guard). */
    void tp(Player p, Location l) {
        plugin.allowTeleport(p, l);
    }

    /** Put a player into the game at l (clean, right game mode). Give the kit after this. */
    void toGame(Player p, Location l) {
        prepare(p, mode.gameMode());
        tp(p, l);
    }

    void toEvent(Consumer<Player> c) {
        for (Participant pa : players.values()) {
            if (pa.left) continue;
            Player p = pa.player();
            if (p != null) c.accept(p);
        }
        for (UUID id : watchers) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) c.accept(p);
        }
    }

    void sound(Sound s, float vol, float pitch) {
        toEvent(p -> p.playSound(p.getLocation(), s, vol, pitch));
    }

    void firework(Location l) {
        Firework fw = l.getWorld().spawn(l.clone().add(0, 1, 0), Firework.class, f -> {
            FireworkMeta m = f.getFireworkMeta();
            m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                .withColor(Color.fromRGB(0xF97603), Color.fromRGB(0xFCE300)).withFade(Color.WHITE).trail(true).flicker(true).build());
            m.setPower(1);
            f.setFireworkMeta(m);
            f.setPersistent(false);
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (fw.isValid()) fw.detonate(); }, 12L);
    }

    private BossBar.Color barColor() {
        return switch (s.type) {
            case TEAMS -> BossBar.Color.RED;
            case FFA, TNTRUN -> BossBar.Color.YELLOW;
            case SPLEEF -> BossBar.Color.BLUE;
            case SUMO -> BossBar.Color.PINK;
            case PARKOUR -> BossBar.Color.GREEN;
        };
    }

    private void bar(Player p) {
        BossBar b = bars.computeIfAbsent(p.getUniqueId(), k -> BossBar.bossBar(Component.empty(), 1f, barColor(), BossBar.Overlay.PROGRESS));
        p.showBossBar(b);
    }

    private void hideBar(Player p) {
        BossBar b = bars.remove(p.getUniqueId());
        if (b != null) p.hideBossBar(b);
    }

    private void updateBars() {
        if (state == State.OPEN && joinBar != null) {
            joinBar.name(Text.c(Text.ORANGE + "&lEVENT &7» " + s.type.title() + " &7• &f/event join &7• &f" + players.size()
                + (s.maxPlayers > 0 ? "/" + s.maxPlayers : "") + " joined &7• " + Text.YELLOW + joinLeft + "s" + (locked ? " &7• " + Text.RED + "LOCKED" : "")));
            joinBar.progress(Math.max(0f, Math.min(1f, joinLeft / (float) Math.max(1, s.join))));
            return;
        }
        if (state == State.ENDING) {
            String text = s.type.title() + " &7• " + endLine + " &7• &fback in " + Text.YELLOW + Math.max(0, endTicks / 20) + "s";
            float pr = Math.max(0f, Math.min(1f, endTicks / (20f * Math.max(5, plugin.getConfig().getInt("end-seconds", 9)))));
            for (Map.Entry<UUID, BossBar> e : bars.entrySet()) {
                e.getValue().name(Text.c(text));
                e.getValue().progress(pr);
            }
            return;
        }
        float progress = state == State.RUNNING ? Math.max(0f, Math.min(1f, 1f - runTicks / (float) Math.max(1, maxTicks))) : 1f;
        for (Participant pa : players.values()) {
            if (pa.left) continue;
            Player p = pa.player();
            if (p == null) continue;
            BossBar b = bars.get(pa.id);
            if (b == null) { bar(p); b = bars.get(pa.id); }
            String text = state == State.COUNTDOWN ? s.type.title() + " &7• &fstarting in " + Text.YELLOW + countdown + "s"
                : paused ? s.type.title() + " &7• " + Text.YELLOW + "&lPAUSED"
                : !pa.alive ? s.type.title() + " &7• " + Text.RED + "You are out &7• &f" + alive().size() + " alive &7• /event leave"
                : mode.bar(pa);
            b.name(Text.c(text));
            b.progress(progress);
        }
        for (UUID id : watchers) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            BossBar b = bars.get(id);
            if (b == null) { bar(p); b = bars.get(id); }
            b.name(Text.c(s.type.title() + " &7• &fWatching &7• &f" + alive().size() + " alive &7• /event leave"));
            b.progress(progress);
        }
    }
}
