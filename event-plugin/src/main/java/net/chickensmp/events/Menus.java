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
    private static final int[] GAME_SLOTS = {20, 22, 24, 29, 31, 33};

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

    void host(Player p) {
        Gui gui = new Gui(6, "Events");
        gui.refresh = () -> renderHost(gui, p);
        renderHost(gui, p);
        gui.open(p);
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.5f, 1.3f);
    }

    private void renderHost(Gui gui, Player p) {
        gui.clearActions();
        gui.frame();
        EventGame g = plugin.current;
        List<String> head = new ArrayList<>(List.of("&7Host a game for the whole server.", "&7A fresh arena is built for every", "&7event and removed afterwards.", ""));
        head.add(g == null ? Text.GREEN + "● &fNo event running" : Text.ORANGE + "● &f" + g.s.type.display + " &7- " + stateText(g));
        gui.set(4, Items.glow(Items.icon(Material.NETHER_STAR, Text.ORANGE + "&lEVENTS", head)));
        GameType[] types = GameType.values();
        for (int i = 0; i < types.length; i++) {
            GameType t = types[i];
            List<String> lore = new ArrayList<>();
            for (String a : t.about) lore.add("&7" + a);
            lore.add("");
            lore.add("&7Players: &f2+" + (t == GameType.SUMO ? " &7(1v1 rounds)" : ""));
            if (t.pvp) lore.add("&7Kit: &fIron, Diamond or Netherite");
            lore.add("");
            lore.add(g == null ? Text.YELLOW + "▶ CLICK &7to set up" : Text.RED + "An event is already running.");
            ItemStack icon = Items.icon(t.icon, t.title(), lore);
            gui.set(GAME_SLOTS[i], icon, e -> {
                if (plugin.current != null) { deny(p, "An event is already running."); return; }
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
        if (g != null) {
            gui.set(49, Items.glow(Items.icon(Material.CLOCK, Text.ORANGE + "&lMANAGE EVENT", "&7Start, revive, rekit, kick,", "&7pause or end the running event.", "", Text.YELLOW + "▶ CLICK &7to open")), e -> {
                click(p);
                manage(p);
            });
        } else {
            gui.set(49, Items.icon(Material.BARRIER, Text.RED + "&lCLOSE"), e -> p.closeInventory());
        }
        gui.fill();
    }

    // ------------------------------------------------------------ host: setup

    void setup(Player p, Settings st) {
        Gui gui = new Gui(5, st.type.display + " setup");
        renderSetup(gui, p, st);
        gui.open(p);
    }

    private void renderSetup(Gui gui, Player p, Settings st) {
        gui.clearActions();
        gui.frame();
        GameType t = st.type;
        List<String> about = new ArrayList<>();
        for (String a : t.about) about.add("&7" + a);
        about.add("");
        for (String h : t.howTo) about.add("&8• &7" + h);
        gui.set(4, Items.glow(Items.icon(t.icon, t.title(), about)));

        List<Object[]> opts = new ArrayList<>(); // {item, action(dir)}
        if (t.pvp) {
            Material[] ic = {Material.IRON_CHESTPLATE, Material.DIAMOND_CHESTPLATE, Material.NETHERITE_CHESTPLATE};
            opts.add(new Object[]{option(ic[st.kit], "KIT", Items.TIER_NAMES, st.kit, "&7Armour, sword, bow, arrows,", "&7golden apples and a shield."),
                (java.util.function.IntConsumer) d -> st.kit = Math.floorMod(st.kit + d, 3)});
        }
        if (t == GameType.TEAMS) {
            String[] names = {"2 teams", "3 teams", "4 teams"};
            ItemStack it = option(Material.WHITE_BANNER, "TEAMS", names, st.teams - 2, "&7Players are split evenly.");
            it.setAmount(st.teams);
            opts.add(new Object[]{it, (java.util.function.IntConsumer) d -> st.teams = 2 + Math.floorMod(st.teams - 2 + d, 3)});
        }
        String[] sizes = t == GameType.PARKOUR ? new String[]{"Short", "Medium", "Long"} : Settings.SIZES;
        opts.add(new Object[]{option(Material.MAP, t == GameType.PARKOUR ? "COURSE LENGTH" : "ARENA SIZE", sizes, st.size, "&7Pick a size that fits", "&7the number of players."),
            (java.util.function.IntConsumer) d -> st.size = Math.floorMod(st.size + d, 3)});
        String[] joins = new String[Settings.JOIN_TIMES.length];
        int ji = 0;
        for (int i = 0; i < joins.length; i++) { joins[i] = Settings.JOIN_TIMES[i] + " seconds"; if (Settings.JOIN_TIMES[i] == st.join) ji = i; }
        opts.add(new Object[]{option(Material.CLOCK, "JOIN TIME", joins, ji, "&7How long players can join", "&7before the game starts."),
            (java.util.function.IntConsumer) d -> st.join = Settings.cycle(Settings.JOIN_TIMES, st.join, d)});
        String[] max = new String[Settings.MAX_PLAYERS.length];
        int mi = 0;
        for (int i = 0; i < max.length; i++) { max[i] = Settings.MAX_PLAYERS[i] == 0 ? "No limit" : Settings.MAX_PLAYERS[i] + " players"; if (Settings.MAX_PLAYERS[i] == st.maxPlayers) mi = i; }
        opts.add(new Object[]{option(Material.ARMOR_STAND, "MAX PLAYERS", max, mi, "&7Joining closes when full."),
            (java.util.function.IntConsumer) d -> st.maxPlayers = Settings.cycle(Settings.MAX_PLAYERS, st.maxPlayers, d)});
        ItemStack prize = option(st.prize ? Material.GOLD_INGOT : Material.IRON_NUGGET, "PRIZE", new String[]{"On", "Off"}, st.prize ? 0 : 1,
            "&7Prize: " + plugin.getConfig().getString("prize-text", "&fyes"));
        opts.add(new Object[]{prize, (java.util.function.IntConsumer) d -> st.prize = !st.prize});

        int n = opts.size();
        int[] slots = n <= 4 ? new int[]{20, 22, 24, 21, 23}
            : n == 5 ? new int[]{20, 21, 22, 23, 24} : new int[]{19, 20, 21, 23, 24, 25};
        if (n == 3) slots = new int[]{20, 22, 24};
        if (n == 4) slots = new int[]{19, 21, 23, 25};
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
        if (t.pvp) sum.add("&7Kit: &f" + Items.TIER_NAMES[st.kit]);
        if (t == GameType.TEAMS) sum.add("&7Teams: &f" + st.teams);
        sum.add("&7" + (t == GameType.PARKOUR ? "Course" : "Arena") + ": &f" + sizes[st.size]);
        sum.add("&7Join time: &f" + st.join + "s");
        sum.add("&7Max players: &f" + (st.maxPlayers == 0 ? "No limit" : st.maxPlayers));
        sum.add("&7Prize: &f" + (st.prize ? "On" : "Off"));
        sum.add("");
        sum.add("&7Builds a fresh arena and");
        sum.add("&7announces the event to everyone.");
        sum.add("");
        sum.add(Text.GREEN + "▶ CLICK &7to start");
        gui.set(40, Items.glow(Items.icon(Material.EMERALD_BLOCK, Text.GREEN + "&l▶ START EVENT", sum)), e -> {
            if (plugin.current != null) { deny(p, "An event is already running."); return; }
            p.closeInventory();
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);
            plugin.create(p, st);
        });
        gui.set(36, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); host(p); });
        gui.fill();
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
            case BUILDING -> "building the arena";
            case OPEN -> "joining (" + g.joinLeft + "s, " + g.countPlaying() + " players)";
            case COUNTDOWN -> "starting";
            case RUNNING -> (g.paused ? "paused" : "running") + " (" + g.alive().size() + " alive, " + Text.time(g.secondsLeft()) + " left)";
            case ENDING -> "finished";
            case DONE -> "closed";
        };
    }

    void manage(Player p) {
        Gui gui = new Gui(6, "Manage event");
        gui.refresh = () -> renderManage(gui, p);
        renderManage(gui, p);
        gui.open(p);
    }

    private void renderManage(Gui gui, Player p) {
        gui.clearActions();
        gui.frame();
        EventGame g = plugin.current;
        if (g == null) {
            gui.set(22, Items.icon(Material.BARRIER, Text.RED + "&lNO EVENT", "&7The event has ended."));
            gui.set(49, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); host(p); });
            gui.fill();
            return;
        }
        boolean open = g.state == EventGame.State.OPEN, running = g.state == EventGame.State.RUNNING;
        int out = 0;
        for (Participant pa : g.players.values()) if (!pa.alive && !pa.left) out++;
        gui.set(4, Items.glow(Items.icon(g.s.type.icon, g.s.type.title(),
            "&7State: &f" + stateText(g),
            "&7Players: &f" + g.countPlaying() + (g.s.maxPlayers > 0 ? "/" + g.s.maxPlayers : ""),
            "&7Alive: &f" + g.alive().size() + " &7• Out: &f" + out,
            "&7Watching: &f" + g.watchers.size(),
            "&7Joining: " + (g.locked ? Text.RED + "locked" : Text.GREEN + "open"),
            "&7Host: &f" + g.host)));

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
        gui.set(23, button(g.paused ? Material.MAGMA_CREAM : Material.BLUE_ICE, g.paused ? Text.GREEN + "&lRESUME" : Text.BLUE + "&lPAUSE", running,
            g.paused ? "&7Continue the game." : "&7Freezes all players and the timer."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            g.setPaused(!g.paused);
            renderManage(gui, p);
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

        gui.set(28, button(Material.TOTEM_OF_UNDYING, Text.GREEN + "&lREVIVE PLAYER", running && !g.mode.race(), "&7Bring someone back into the game."), e -> {
            if (!running || g.mode.race()) { deny(p, "Only while a knock-out game is running."); return; }
            click(p);
            list(p, "Revive", pa -> !pa.left && !pa.alive, (h, pa) -> {
                if (g.revive(pa)) Text.msg(h, "Revived " + pa.name + "."); else deny(h, pa.name + " can't be revived.");
            });
        });
        gui.set(29, button(Material.BEACON, Text.GREEN + "&lREVIVE ALL", running && !g.mode.race(), "&7Everyone who is out comes back."), e -> {
            if (!running || g.mode.race()) { deny(p, "Only while a knock-out game is running."); return; }
            click(p);
            int n = 0;
            for (Participant pa : new ArrayList<>(g.players.values())) if (g.revive(pa)) n++;
            Text.msg(p, "Revived " + n + " players.");
        });
        gui.set(30, button(Material.ENDER_CHEST, Text.BLUE + "&lREKIT PLAYER", running, "&7Give one player a fresh kit."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            list(p, "Rekit", pa -> !pa.left && pa.alive, (h, pa) -> {
                if (g.rekit(pa)) Text.msg(h, "New kit for " + pa.name + "."); else deny(h, pa.name + " is not playing.");
            });
        });
        gui.set(31, button(Material.CHEST, Text.BLUE + "&lREKIT ALL", running, "&7Fresh kit for everyone alive."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            int n = 0;
            for (Participant pa : g.alive()) if (g.rekit(pa)) n++;
            Text.msg(p, "Gave " + n + " players a new kit.");
        });
        gui.set(32, button(Material.GOLDEN_APPLE, Text.YELLOW + "&lHEAL ALL", running, "&7Full health for everyone alive."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            g.healAll();
        });
        gui.set(33, button(Material.IRON_BOOTS, Text.RED + "&lKICK PLAYER", true, "&7Remove someone from the event.", "&7They get their items back."), e -> {
            click(p);
            list(p, "Kick", pa -> !pa.left, (h, pa) -> {
                Player t = pa.player();
                if (t == null) { deny(h, pa.name + " is offline."); return; }
                g.kick(t);
                Text.msg(h, "Removed " + pa.name + ".");
            });
        });
        gui.set(34, button(Material.WITHER_ROSE, Text.RED + "&lKNOCK OUT", running, "&7Put a player out of the game", "&7(they can still watch)."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            click(p);
            list(p, "Knock out", pa -> !pa.left && pa.alive, (h, pa) -> g.eliminate(pa, null, "removed by staff"));
        });

        gui.set(39, button(Material.GOLD_BLOCK, Text.YELLOW + "&lEND NOW", running, "&7Ends the game now -", "&7the best players win and get the prize."), e -> {
            if (!running) { deny(p, "The game is not running."); return; }
            if (!confirmed(p, "end")) { deny(p, "Click again to end the game now."); return; }
            click(p);
            g.timeUp();
        });
        gui.set(41, button(Material.BARRIER, Text.RED + "&lCANCEL EVENT", true, "&7Stops everything, no prize.", "&7Everyone gets their items back."), e -> {
            if (!confirmed(p, "cancel")) { deny(p, "Click again to cancel the event."); return; }
            p.closeInventory();
            g.cancel("Cancelled by " + p.getName() + ".");
        });
        gui.set(49, Items.icon(Material.ARROW, "&f&lBACK"), e -> { click(p); host(p); });
        gui.fill();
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
        return Items.icon(m, name, lore);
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
