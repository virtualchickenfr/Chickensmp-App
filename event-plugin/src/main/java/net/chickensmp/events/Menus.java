package net.chickensmp.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

/** All /event menus: game picker, setup, live control panel, player lists and the player view. */
final class Menus implements Listener {
    private final EventsPlugin plugin;
    private final Map<UUID, Settings> drafts = new HashMap<>();
    private final Map<UUID, Long> confirm = new HashMap<>();

    Menus(EventsPlugin plugin) {
        this.plugin = plugin;
    }

    private static void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    private static void deny(Player p, String msg) {
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
        Text.msg(p, msg);
    }

    // ------------------------------------------------------------ host: pick a game

    private static final int[] PVP_SLOTS = {10, 11};
    private static final int[] MINI_SLOTS = {13, 14, 15, 16};

    void host(Player p) {
        Gui gui = new Gui(5, "Event host");
        gui.refresh = () -> renderHost(gui, p);
        renderHost(gui, p);
        gui.open(p);
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.5f, 1.3f);
    }

    private void renderHost(Gui gui, Player p) {
        gui.bg();
        EventGame g = plugin.current;
        for (int i : new int[]{1, 2, 19, 20}) gui.label(i, Material.RED_STAINED_GLASS_PANE, Text.RED + "&l⚔ PVP BATTLES", "&7Fresh vanilla world every time,", "&7pick one of the tier kits.");
        for (int i : new int[]{4, 5, 6, 7, 22, 23, 24, 25}) gui.label(i, Material.LIME_STAINED_GLASS_PANE, Text.GREEN + "&l✦ MINIGAMES", "&7Built arenas, no kit needed.");
        GameType[] pvp = {GameType.TEAMS, GameType.FFA};
        GameType[] mini = {GameType.SPLEEF, GameType.SUMO, GameType.TNTRUN, GameType.PARKOUR};
        for (int i = 0; i < pvp.length; i++) gameCard(gui, p, PVP_SLOTS[i], pvp[i], g);
        for (int i = 0; i < mini.length; i++) gameCard(gui, p, MINI_SLOTS[i], mini[i], g);

        Kit[] kits = Kit.values();
        for (int i = 0; i < kits.length; i++) {
            Kit k = kits[i];
            List<String> lore = new ArrayList<>();
            for (String a : k.about) lore.add("&7" + a);
            lore.add("");
            lore.addAll(k.summary());
            lore.add("");
            lore.add(Text.YELLOW + "▶ CLICK &7to preview");
            gui.set(27 + i, Items.icon(k.icon, k.title(), lore), e -> { click(p); preview(p, k, () -> host(p)); });
        }

        if (!plugin.host(p)) {
            int lim = plugin.quota.limit(p), left = plugin.quota.left(p);
            gui.set(36, Items.icon(Material.NAME_TAG, Text.ORANGE + "&lYOUR EVENTS", "&7Your rank lets you host", Text.YELLOW + lim + " &7events per month.", "",
                "&7Left this month: " + (left > 0 ? Text.GREEN : Text.RED) + left, "&7An event counts when it starts.", "&7Rank events have no prize."));
        }
        gui.set(38, Items.icon(Material.ENDER_PEARL, Text.BLUE + "&lEVENT LOBBY", "&7Teleport to the event lobby.", "", Text.YELLOW + "▶ CLICK"), e -> {
            click(p);
            p.closeInventory();
            plugin.lobby.send(p);
        });
        List<String> st = new ArrayList<>();
        if (g == null) {
            st.add(Text.GREEN + "● &fNo event running");
            st.add("");
            st.add("&7Pick a game above to set one up.");
            gui.set(40, Items.icon(Material.NETHER_STAR, Text.ORANGE + "&lEVENTS", st));
        } else {
            st.add(Text.ORANGE + "● &f" + g.s.type.display + " &7- " + stateText(g));
            if (g.mode != null && g.mode.kit() != null) st.add("&7Kit: " + g.mode.kit().title());
            st.add("&7Players: &f" + g.countPlaying() + " &7• Watching: &f" + g.watchers.size());
            st.add("");
            if (plugin.canManage(p, g)) {
                st.add(Text.YELLOW + "▶ CLICK &7to manage");
                gui.set(40, Items.glow(Items.icon(Material.CLOCK, Text.ORANGE + "&lMANAGE EVENT", st)), e -> { click(p); manage(p); });
            } else {
                st.add("&7Host: &f" + g.host);
                gui.set(40, Items.icon(Material.CLOCK, Text.ORANGE + "&lEVENT RUNNING", st));
            }
        }
        gui.set(42, Items.icon(Material.BARRIER, Text.RED + "&lCLOSE"), e -> p.closeInventory());
    }

    private void gameCard(Gui gui, Player p, int slot, GameType t, EventGame g) {
        List<String> lore = new ArrayList<>();
        for (String a : t.about) lore.add("&7" + a);
        lore.add("");
        if (t.pvp) {
            lore.add("&8• &7Map: &fnew vanilla world");
            lore.add("&8• &7Border shrinks during the game");
            lore.add("&8• &7Kit: &f9 PvP Club kits to choose");
        } else {
            lore.add("&8• &7Map: &fbuilt arena");
        }
        lore.add("&8• &7Players: &f2+" + (t == GameType.SUMO ? " &7(1v1 rounds)" : ""));
        lore.add("");
        lore.add(g == null ? Text.YELLOW + "▶ CLICK &7to set up" : Text.RED + "An event is already running.");
        gui.set(slot, Items.icon(t.icon, t.title(), lore), e -> {
            if (plugin.current != null) { deny(p, "An event is already running."); return; }
            if (!plugin.host(p) && plugin.quota.left(p) <= 0) { deny(p, "You have no events left this month."); return; }
            click(p);
            Settings st = drafts.get(p.getUniqueId());
            if (st == null || st.type != t) {
                st = new Settings(t);
                st.join = plugin.getConfig().getInt("default-join-seconds", 60);
                drafts.put(p.getUniqueId(), st);
            }
            setup(p, st);
        });
    }

    // ------------------------------------------------------------ kit preview

    void preview(Player p, Kit k, Runnable back) {
        Gui gui = new Gui(6, k.display + " kit");
        gui.bg();
        ItemStack[] c = k.contents();
        for (int i = 9; i < 36; i++) gui.set(i - 9, c[i] == null ? null : c[i].clone());
        for (int i = 0; i < 9; i++) gui.set(27 + i, c[i] == null ? null : c[i].clone());
        gui.label(36, Material.GRAY_STAINED_GLASS_PANE, "&7&lARMOUR &8→");
        int[] armor = {Kit.HELMET, Kit.CHEST, Kit.LEGS, Kit.BOOTS};
        for (int i = 0; i < 4; i++) gui.set(37 + i, c[armor[i]] == null ? null : c[armor[i]].clone());
        gui.label(42, Material.GRAY_STAINED_GLASS_PANE, "&7&lOFF HAND &8→");
        gui.set(43, c[Kit.OFFHAND] == null ? null : c[Kit.OFFHAND].clone());
        gui.set(45, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); back.run(); });
        List<String> lore = new ArrayList<>();
        for (String a : k.about) lore.add("&7" + a);
        lore.add("");
        lore.add("&7Rows 1-3: inventory, row 4: hotbar.");
        lore.add("&7Players sort it in the event lobby -");
        lore.add("&7their order is saved for next time.");
        gui.set(49, Items.glow(Items.icon(k.icon, k.title(), lore)));
        gui.open(p);
    }

    // ------------------------------------------------------------ host: setup

    void setup(Player p, Settings st) {
        Gui gui = new Gui(6, st.type.display + " setup");
        renderSetup(gui, p, st);
        gui.open(p);
    }

    private void renderSetup(Gui gui, Player p, Settings st) {
        gui.bg();
        GameType t = st.type;
        List<String> about = new ArrayList<>();
        for (String a : t.about) about.add("&7" + a);
        about.add("");
        for (String h : t.howTo) about.add("&8• &7" + h);
        gui.set(4, Items.glow(Items.icon(t.icon, t.title(), about)));

        if (t.pvp) {
            Kit[] kits = Kit.values();
            for (int i = 0; i < kits.length; i++) {
                Kit k = kits[i];
                boolean sel = st.kit == i;
                List<String> lore = new ArrayList<>();
                for (String a : k.about) lore.add("&7" + a);
                lore.add("");
                lore.addAll(k.summary());
                lore.add("");
                lore.add(sel ? Text.GREEN + "✔ SELECTED &8• " + Text.YELLOW + "RIGHT-CLICK &7preview" : Text.YELLOW + "LEFT-CLICK &7select &8• " + Text.YELLOW + "RIGHT-CLICK &7preview");
                ItemStack icon = Items.icon(k.icon, (sel ? Text.GREEN + "&l✔ " : "") + k.title(), lore);
                if (sel) Items.glow(icon);
                int idx = i;
                gui.set(9 + i, icon, e -> {
                    click(p);
                    if (e.isRightClick()) { preview(p, k, () -> setup(p, st)); return; }
                    st.kit = idx;
                    renderSetup(gui, p, st);
                });
                gui.label(18 + i, sel ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE, sel ? Text.GREEN + "&l▲ SELECTED" : " ");
            }
        } else {
            List<String> how = new ArrayList<>();
            for (String h : t.howTo) how.add("&8• &7" + h);
            gui.set(13, Items.icon(Material.BOOK, Text.ORANGE + "&lHOW IT WORKS", how));
        }

        gui.label(27, Material.LIGHT_BLUE_STAINED_GLASS_PANE, Text.BLUE + "&lSETTINGS &8→", "&7Left-click next, right-click back.");
        List<Object[]> opts = new ArrayList<>();
        if (t == GameType.TEAMS) {
            String[] names = {"2 teams", "3 teams", "4 teams"};
            ItemStack it = option(Material.WHITE_BANNER, "TEAMS", names, st.teams - 2, "&7Players are split evenly.");
            it.setAmount(st.teams);
            opts.add(new Object[]{it, (java.util.function.IntConsumer) d -> st.teams = 2 + Math.floorMod(st.teams - 2 + d, 3)});
        }
        if (t.pvp) {
            ItemStack map = option(st.arena ? Material.CHISELED_POLISHED_BLACKSTONE : Material.GRASS_BLOCK, "MAP", new String[]{"Vanilla world", "Arena"}, st.arena ? 1 : 0,
                "&7Vanilla world: a fresh random world,", "&7build and dig anywhere in the border.", "&7Arena: the ChickenSMP colosseum,", "&7only your own blocks can break.");
            opts.add(new Object[]{map, (java.util.function.IntConsumer) d -> st.arena = !st.arena});
        }
        String[] sizes = t == GameType.PARKOUR ? new String[]{"Short", "Medium", "Long"}
            : t.pvp && st.arena ? new String[]{"Small (60 blocks)", "Medium (80 blocks)", "Large (104 blocks)"}
            : t.pvp ? new String[]{"Small (110 blocks)", "Medium (170 blocks)", "Large (240 blocks)"} : Settings.SIZES;
        opts.add(new Object[]{option(t.pvp ? Material.FILLED_MAP : Material.MAP, t == GameType.PARKOUR ? "COURSE LENGTH" : t.pvp && st.arena ? "ARENA SIZE" : t.pvp ? "BORDER SIZE" : "ARENA SIZE", sizes, st.size,
            t.pvp ? "&7Start size of the " + (st.arena ? "arena floor." : "world border.") : "&7Pick a size that fits", t.pvp ? "&7The border shrinks during the game." : "&7the number of players."),
            (java.util.function.IntConsumer) d -> st.size = Math.floorMod(st.size + d, 3)});
        String[] joins = new String[Settings.JOIN_TIMES.length];
        int ji = 0;
        for (int i = 0; i < joins.length; i++) { joins[i] = Settings.JOIN_TIMES[i] + " seconds"; if (Settings.JOIN_TIMES[i] == st.join) ji = i; }
        opts.add(new Object[]{option(Material.CLOCK, "JOIN TIME", joins, ji, "&7How long players can join", t.pvp ? "&7and sort their kit." : "&7before the game starts."),
            (java.util.function.IntConsumer) d -> st.join = Settings.cycle(Settings.JOIN_TIMES, st.join, d)});
        String[] max = new String[Settings.MAX_PLAYERS.length];
        int mi = 0;
        for (int i = 0; i < max.length; i++) { max[i] = Settings.MAX_PLAYERS[i] == 0 ? "No limit" : Settings.MAX_PLAYERS[i] + " players"; if (Settings.MAX_PLAYERS[i] == st.maxPlayers) mi = i; }
        opts.add(new Object[]{option(Material.ARMOR_STAND, "MAX PLAYERS", max, mi, "&7Joining closes when full."),
            (java.util.function.IntConsumer) d -> st.maxPlayers = Settings.cycle(Settings.MAX_PLAYERS, st.maxPlayers, d)});
        boolean staff = plugin.host(p);
        if (!staff) st.prize = false;
        ItemStack prize = staff ? option(st.prize ? Material.GOLD_INGOT : Material.IRON_NUGGET, "PRIZE", new String[]{"On", "Off"}, st.prize ? 0 : 1,
            "&7Prize: " + plugin.getConfig().getString("prize-text", "&fyes"))
            : Items.icon(Material.IRON_NUGGET, Text.ORANGE + "&lPRIZE &7» &fOff", "&7Only staff events have prizes.", "&7Your event is just for fun.");
        opts.add(new Object[]{prize, (java.util.function.IntConsumer) d -> { if (staff) st.prize = !st.prize; }});
        int n = opts.size();
        int[] slots = n == 6 ? new int[]{29, 30, 31, 32, 33, 34} : n == 5 ? new int[]{29, 30, 31, 32, 33} : new int[]{29, 31, 33, 30, 32};
        if (n == 4) slots = new int[]{29, 30, 32, 33};
        for (int i = 0; i < n; i++) {
            Object[] o = opts.get(i);
            java.util.function.IntConsumer act = (java.util.function.IntConsumer) o[1];
            gui.set(slots[i], (ItemStack) o[0], e -> {
                click(p);
                act.accept(e.isRightClick() ? -1 : 1);
                renderSetup(gui, p, st);
            });
        }

        List<String> sum = new ArrayList<>();
        sum.add("&7Game: " + t.title());
        if (t.pvp) sum.add("&7Kit: " + Kit.values()[st.kit].title());
        if (t.pvp) sum.add("&7Map: &f" + (st.arena ? "Arena" : "new vanilla world"));
        if (t == GameType.TEAMS) sum.add("&7Teams: &f" + st.teams);
        sum.add("&7" + (t == GameType.PARKOUR ? "Course" : t.pvp && !st.arena ? "Border" : "Arena") + ": &f" + sizes[st.size]);
        sum.add("&7Join time: &f" + st.join + "s");
        sum.add("&7Max players: &f" + (st.maxPlayers == 0 ? "No limit" : st.maxPlayers));
        sum.add("&7Prize: &f" + (st.prize ? "On" : "Off"));
        sum.add("");
        sum.add("&7Everyone in the event lobby");
        sum.add("&7joins automatically.");
        sum.add("");
        sum.add(Text.GREEN + "▶ CLICK &7to start");
        if (!staff) { sum.add(""); sum.add("&7Uses 1 of your " + Text.YELLOW + plugin.quota.left(p) + " &7events left"); sum.add("&7this month (when it starts)."); }
        gui.set(49, Items.glow(Items.icon(Material.EMERALD_BLOCK, Text.GREEN + "&l▶ START EVENT", sum)), e -> {
            if (plugin.current != null) { deny(p, "An event is already running."); return; }
            if (!staff && plugin.quota.left(p) <= 0) { deny(p, "You have no events left this month."); return; }
            p.closeInventory();
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);
            plugin.create(p, st);
        });
        gui.set(45, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); host(p); });
        gui.set(53, Items.icon(Material.BARRIER, Text.RED + "&lCLOSE"), e -> p.closeInventory());
    }

    private static ItemStack option(Material m, String title, String[] values, int current, String... info) {
        List<String> lore = new ArrayList<>();
        for (String i : info) lore.add(i);
        lore.add("");
        for (int i = 0; i < values.length; i++) lore.add(i == current ? Text.YELLOW + "▶ " + values[i] : "&8  " + values[i]);
        lore.add("");
        lore.add(Text.YELLOW + "LEFT-CLICK &7next  " + Text.YELLOW + "RIGHT-CLICK &7back");
        return Items.icon(m, Text.ORANGE + "&l" + title + " &7» &f" + values[Math.max(0, Math.min(values.length - 1, current))], lore);
    }

    // ------------------------------------------------------------ host: control panel

    static String stateText(EventGame g) {
        return switch (g.state) {
            case BUILDING -> "preparing the map";
            case OPEN -> "joining (" + g.joinLeft + "s, " + g.countPlaying() + " players)";
            case COUNTDOWN -> "starting";
            case RUNNING -> (g.paused ? "paused" : "running") + " (" + g.alive().size() + " alive, " + Text.time(g.secondsLeft()) + " left)";
            case ENDING -> "finished";
            case DONE -> "closed";
        };
    }

    void manage(Player p) {
        if (!plugin.canManage(p, plugin.current)) { deny(p, "Only the host can manage this event."); return; }
        Gui gui = new Gui(6, "Manage event");
        gui.refresh = () -> renderManage(gui, p);
        renderManage(gui, p);
        gui.open(p);
    }

    private void renderManage(Gui gui, Player p) {
        gui.bg();
        EventGame g = plugin.current;
        if (g == null) {
            gui.set(22, Items.icon(Material.BARRIER, Text.RED + "&lNO EVENT", "&7The event has ended."));
            gui.set(49, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); host(p); });
            return;
        }
        boolean open = g.state == EventGame.State.OPEN, running = g.state == EventGame.State.RUNNING;
        int out = 0;
        for (Participant pa : g.players.values()) if (!pa.alive && !pa.left) out++;
        List<String> head = new ArrayList<>();
        head.add("&7State: &f" + stateText(g));
        if (g.mode != null && g.mode.kit() != null) head.add("&7Kit: " + g.mode.kit().title());
        head.add("&7Players: &f" + g.countPlaying() + (g.s.maxPlayers > 0 ? "/" + g.s.maxPlayers : ""));
        head.add("&7Alive: &f" + g.alive().size() + " &7• Out: &f" + out);
        head.add("&7Watching: &f" + g.watchers.size());
        head.add("&7Joining: " + (g.locked ? Text.RED + "locked" : Text.GREEN + "open"));
        head.add("&7Host: &f" + g.host);
        gui.set(4, Items.glow(Items.icon(g.s.type.icon, g.s.type.title(), head)));

        gui.label(18, Material.YELLOW_STAINED_GLASS_PANE, Text.YELLOW + "&lJOINING &8→");
        gui.label(27, Material.LIGHT_BLUE_STAINED_GLASS_PANE, Text.BLUE + "&lGAME &8→");
        gui.label(36, Material.LIME_STAINED_GLASS_PANE, Text.GREEN + "&lPLAYERS &8→");

        gui.set(19, button(Material.LIME_DYE, Text.GREEN + "&lSTART NOW", open, "&7Skip the rest of the join time."), e -> {
            if (!open) { deny(p, "Only while players are joining."); return; }
            if (g.countPlaying() < g.minPlayers()) { deny(p, "At least " + g.minPlayers() + " players are needed."); return; }
            click(p);
            g.startCountdown();
        });
        gui.set(20, button(Material.CLOCK, Text.YELLOW + "&l+30 SECONDS", open, "&7More time to join."), e -> {
            if (!open) { deny(p, "Only while players are joining."); return; }
            click(p);
            g.joinLeft += 30;
        });
        gui.set(21, button(g.locked ? Material.IRON_DOOR : Material.OAK_DOOR, g.locked ? Text.GREEN + "&lOPEN JOINING" : Text.RED + "&lCLOSE JOINING", open,
            g.locked ? "&7Let players join again." : "&7Nobody else can join."), e -> {
            click(p);
            g.locked = !g.locked;
            renderManage(gui, p);
        });
        gui.set(22, button(Material.BELL, Text.ORANGE + "&lANNOUNCE AGAIN", open, "&7Sends the join message again."), e -> {
            if (!open) { deny(p, "Only while players are joining."); return; }
            click(p);
            g.announce(false);
        });
        boolean inside = g.inSession(p.getUniqueId());
        gui.set(24, button(inside ? Material.RED_DYE : Material.ENDER_EYE, inside ? Text.RED + "&lLEAVE EVENT" : Text.PURPLE + "&lSPECTATE",
            g.state != EventGame.State.BUILDING, inside ? "&7Back with your items." : "&7Fly around the arena.", "&7Your items are saved."), e -> {
            click(p);
            p.closeInventory();
            if (g.inSession(p.getUniqueId())) g.leave(p, false, false);
            else {
                String err = g.spectate(p);
                if (err != null) Text.msg(p, err);
            }
        });
        gui.set(25, button(Material.PLAYER_HEAD, "&f&lPLAYERS", true, "&7Everyone in the event."), e -> {
            click(p);
            list(p, "Players", pa -> !pa.left, null);
        });

        gui.set(28, button(g.paused ? Material.MAGMA_CREAM : Material.BLUE_ICE, g.paused ? Text.GREEN + "&lRESUME" : Text.BLUE + "&lPAUSE", running,
            g.paused ? "&7Continue the game." : "&7Freezes all players and the timer."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            g.setPaused(!g.paused);
            renderManage(gui, p);
        });
        gui.set(29, button(Material.GOLDEN_APPLE, Text.YELLOW + "&lHEAL ALL", running, "&7Full health for everyone alive."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            g.healAll();
        });
        gui.set(30, button(Material.CHEST, Text.BLUE + "&lREKIT ALL", running, "&7Fresh kit for everyone alive."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            int n = 0;
            for (Participant pa : g.alive()) if (g.rekit(pa)) n++;
            Text.msg(p, "Gave " + n + " players a new kit.");
        });
        gui.set(31, button(Material.BEACON, Text.GREEN + "&lREVIVE ALL", running && !g.mode.race(), "&7Everyone who is out comes back."), e -> {
            if (!running || g.mode.race()) { deny(p, "Only while a knock-out game is running."); return; }
            click(p);
            int n = 0;
            for (Participant pa : new ArrayList<>(g.players.values())) if (g.revive(pa)) n++;
            Text.msg(p, "Revived " + n + " players.");
        });
        gui.set(33, button(Material.GOLD_BLOCK, Text.YELLOW + "&lEND NOW", running, "&7Ends the game now -", "&7the best players win and get the prize.", "&8Click twice."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            if (!confirmed(p, "end")) { deny(p, "Click again to end the game now."); return; }
            click(p);
            g.timeUp();
        });
        gui.set(34, button(Material.BARRIER, Text.RED + "&lCANCEL EVENT", true, "&7Stops everything, no prize.", "&7Everyone gets their items back.", "&8Click twice."), e -> {
            if (!confirmed(p, "cancel")) { deny(p, "Click again to cancel the event."); return; }
            p.closeInventory();
            g.cancel("Cancelled by " + p.getName() + ".");
        });

        gui.set(37, button(Material.TOTEM_OF_UNDYING, Text.GREEN + "&lREVIVE PLAYER", running && !g.mode.race(), "&7Bring someone back into the game."), e -> {
            if (!running || g.mode.race()) { deny(p, "Only while a knock-out game is running."); return; }
            click(p);
            list(p, "Revive", pa -> !pa.left && !pa.alive, (h, pa) -> {
                if (g.revive(pa)) Text.msg(h, "Revived " + pa.name + "."); else deny(h, pa.name + " can't be revived.");
            });
        });
        gui.set(38, button(Material.ENDER_CHEST, Text.BLUE + "&lREKIT PLAYER", running, "&7Give one player a fresh kit."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            list(p, "Rekit", pa -> !pa.left && pa.alive, (h, pa) -> {
                if (g.rekit(pa)) Text.msg(h, "New kit for " + pa.name + "."); else deny(h, pa.name + " is not playing.");
            });
        });
        gui.set(39, button(Material.IRON_BOOTS, Text.RED + "&lKICK PLAYER", true, "&7Remove someone from the event.", "&7They get their items back."), e -> {
            click(p);
            list(p, "Kick", pa -> !pa.left, (h, pa) -> {
                Player t = pa.player();
                if (t == null) { deny(h, pa.name + " is offline."); return; }
                g.kick(t);
                Text.msg(h, "Removed " + pa.name + ".");
            });
        });
        gui.set(40, button(Material.WITHER_ROSE, Text.RED + "&lKNOCK OUT", running, "&7Put a player out of the game", "&7(they can still watch)."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            list(p, "Knock out", pa -> !pa.left && pa.alive, (h, pa) -> g.eliminate(pa, null, "removed by staff"));
        });
        gui.set(49, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); host(p); });
        if (!plugin.host(p)) {
            // rank hosts run their own event but can't change the fight itself
            for (int slot : new int[]{28, 29, 30, 31, 37, 38, 40})
                gui.label(slot, Material.GRAY_STAINED_GLASS_PANE, "&7&lSTAFF ONLY", "&7Only staff can use this.");
        }
    }

    private boolean confirmed(Player p, String what) {
        String key = p.getUniqueId() + what;
        Long t = confirm.get(UUID.nameUUIDFromBytes(key.getBytes()));
        long now = System.currentTimeMillis();
        if (t != null && now - t < 5000) {
            confirm.remove(UUID.nameUUIDFromBytes(key.getBytes()));
            return true;
        }
        confirm.put(UUID.nameUUIDFromBytes(key.getBytes()), now);
        return false;
    }

    private static ItemStack button(Material m, String name, boolean available, String... info) {
        List<String> lore = new ArrayList<>();
        for (String i : info) lore.add(i);
        lore.add("");
        lore.add(available ? Text.YELLOW + "▶ CLICK" : "&8Not available right now");
        return Items.icon(available ? m : Material.GRAY_DYE, available ? name : "&8&l" + Text.plain(name), lore);
    }

    /** A list of event players (heads). action null = just show. */
    void list(Player p, String title, Predicate<Participant> filter, BiConsumer<Player, Participant> action) {
        Gui gui = new Gui(6, title);
        gui.refresh = () -> renderList(gui, p, filter, action);
        renderList(gui, p, filter, action);
        gui.open(p);
    }

    private void renderList(Gui gui, Player p, Predicate<Participant> filter, BiConsumer<Player, Participant> action) {
        gui.clearActions();
        for (int i = 0; i < gui.size(); i++) gui.set(i, null);
        gui.frame();
        EventGame g = plugin.current;
        int slot = 10;
        if (g != null) {
            for (Participant pa : g.players.values()) {
                if (!filter.test(pa)) continue;
                while (slot < 44 && (slot % 9 == 0 || slot % 9 == 8)) slot++;
                if (slot >= 44) break;
                List<String> lore = new ArrayList<>();
                lore.add("&7Status: " + (pa.alive ? Text.GREEN + "playing" : Text.RED + "out"));
                if (pa.team >= 0) lore.add("&7Team: " + FightMode.teamName(pa.team));
                if (g.s.type.pvp) lore.add("&7Kills: &f" + pa.kills);
                if (g.s.type == GameType.PARKOUR) lore.add("&7Checkpoint: &f" + pa.checkpoint);
                if (action != null) { lore.add(""); lore.add(Text.YELLOW + "▶ CLICK"); }
                Player online = pa.player();
                ItemStack head = Items.head(online != null ? online : Bukkit.getOfflinePlayer(pa.id), (pa.alive ? Text.GREEN : Text.RED) + "&l" + pa.name, lore);
                gui.set(slot, head, action == null ? null : e -> {
                    click(p);
                    action.accept(p, pa);
                    renderList(gui, p, filter, action);
                });
                slot++;
            }
        }
        if (slot == 10) gui.set(22, Items.icon(Material.GRAY_DYE, "&7&lNOBODY HERE", "&7No player fits right now."));
        gui.set(49, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); manage(p); });
    }

    // ------------------------------------------------------------ players

    void player(Player p) {
        Gui gui = new Gui(3, "Events");
        gui.refresh = () -> renderPlayer(gui, p);
        renderPlayer(gui, p);
        gui.open(p);
    }

    private void renderPlayer(Gui gui, Player p) {
        gui.clearActions();
        for (int i = 0; i < gui.size(); i++) gui.set(i, null);
        gui.frame();
        EventGame g = plugin.current;
        if (g == null) {
            gui.set(13, Items.icon(Material.BARRIER, Text.RED + "&lNO EVENT RIGHT NOW", "&7Events are announced in chat.", "&7Keep an eye out!"));
            gui.fill();
            return;
        }
        List<String> lore = new ArrayList<>();
        for (String a : g.s.type.about) lore.add("&7" + a);
        lore.add("");
        lore.add("&7Status: &f" + stateText(g));
        if (g.s.prize) lore.add("&7Prize: " + plugin.getConfig().getString("prize-text", "&fyes"));
        gui.set(4, Items.glow(Items.icon(g.s.type.icon, g.s.type.title(), lore)));
        boolean inside = g.inSession(p.getUniqueId());
        if (inside) {
            gui.set(13, Items.icon(Material.RED_DYE, Text.RED + "&lLEAVE EVENT", "&7You get your items back.", "", Text.YELLOW + "▶ CLICK"), e -> {
                p.closeInventory();
                g.leave(p, false, false);
            });
        } else if (g.state == EventGame.State.OPEN) {
            gui.set(11, Items.glow(Items.icon(Material.EMERALD, Text.GREEN + "&lJOIN", "&7Your items are kept safe", "&7and come back after the event.", "", Text.YELLOW + "▶ CLICK")), e -> {
                p.closeInventory();
                String err = g.join(p);
                if (err != null) deny(p, err);
            });
            gui.set(15, Items.icon(Material.ENDER_EYE, Text.PURPLE + "&lSPECTATE", "&7Watch without playing.", "", Text.YELLOW + "▶ CLICK"), e -> {
                p.closeInventory();
                String err = g.spectate(p);
                if (err != null) deny(p, err);
            });
        } else {
            gui.set(13, Items.icon(Material.ENDER_EYE, Text.PURPLE + "&lSPECTATE", "&7The game has started -", "&7you can still watch.", "", Text.YELLOW + "▶ CLICK"), e -> {
                p.closeInventory();
                String err = g.spectate(p);
                if (err != null) deny(p, err);
            });
        }
        gui.fill();
    }

    // ------------------------------------------------------------ plumbing

    void refreshOpen() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui gui && gui.refresh != null) {
                try {
                    gui.refresh.run();
                } catch (Throwable t) {
                    plugin.getLogger().warning("Menu refresh failed: " + t);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Gui gui)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player)) return;
        try {
            gui.click(e);
        } catch (Throwable t) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Menu click failed", t);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true);
    }
}
