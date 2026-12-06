package net.chickensmp.events;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;

/** Keeps the event isolated from the rest of the server: no items in or out, no teleports out, no outside damage. */
final class Guard implements Listener {
    private final EventsPlugin plugin;

    Guard(EventsPlugin plugin) {
        this.plugin = plugin;
    }

    private EventGame game() {
        return plugin.current;
    }

    private boolean eventWorld(World w) {
        return plugin.isEventWorld(w);
    }

    private boolean session(Player p) {
        EventGame g = game();
        return g != null && g.inSession(p.getUniqueId());
    }

    // ------------------------------------------------------------ join / quit

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        EventGame g = game();
        if (g != null) g.showJoinBar(p);
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            EventGame cur = game();
            if (cur != null && cur.inSession(id)) return;
            if (plugin.store.has(id)) {
                if (plugin.store.restore(p, true, true)) Text.msg(p, "Your items from the event are back.");
            } else if (eventWorld(p.getWorld())) {
                plugin.allowTeleport(p, plugin.fallbackSpawn());
            }
            if (Items.strip(p) > 0) plugin.getLogger().warning("Removed leftover event items from " + p.getName());
        }, 3L);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent e) {
        EventGame g = game();
        if (g != null && session(e.getPlayer())) g.leave(e.getPlayer(), true, false);
    }

    // ------------------------------------------------------------ damage and death

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !eventWorld(p.getWorld())) return;
        EventGame g = game();
        if (g == null || !p.getWorld().equals(g.world)) {
            e.setCancelled(true);
            return;
        }
        g.onDamage(p, e);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        if (!eventWorld(e.getEntity().getWorld())) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.deathMessage(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        EventGame g = game();
        if (g == null || !session(p)) return;
        e.setRespawnLocation(g.respawnPoint());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            EventGame cur = game();
            if (cur != null && p.isOnline()) cur.afterDeath(p);
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && (session(p) || eventWorld(p.getWorld()))) {
            e.setCancelled(true);
            p.setFoodLevel(20);
        }
    }

    // ------------------------------------------------------------ blocks and world

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent e) {
        if (!eventWorld(e.getBlock().getWorld())) return;
        EventGame g = game();
        Participant pa = g == null ? null : g.players.get(e.getPlayer().getUniqueId());
        if (g != null && pa != null && !pa.left && pa.alive && g.state == EventGame.State.RUNNING && !g.paused && g.mode.canBreak(pa, e.getBlock())) {
            e.setCancelled(false);
            e.setDropItems(false);
            e.setExpToDrop(0);
            return;
        }
        e.setCancelled(true);
    }

    /** Alive player in a running, unpaused game. */
    private Participant playing(Player p) {
        EventGame g = game();
        if (g == null || g.state != EventGame.State.RUNNING || g.paused) return null;
        Participant pa = g.players.get(p.getUniqueId());
        return pa != null && !pa.left && pa.alive && p.getWorld().equals(g.world) && !g.frozen(pa) ? pa : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        if (!eventWorld(e.getBlock().getWorld())) return;
        Participant pa = playing(e.getPlayer());
        if (pa != null && game().mode.canPlace(pa, e.getBlock())) {
            e.setCancelled(false);
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBucket(org.bukkit.event.player.PlayerBucketEmptyEvent e) {
        if (!eventWorld(e.getPlayer().getWorld()) && !session(e.getPlayer())) return;
        Participant pa = playing(e.getPlayer());
        if (pa == null || !game().mode.canPlace(pa, e.getBlock())) { e.setCancelled(true); return; }
        e.setCancelled(false);
        e.setItemStack(Items.tag(e.getItemStack()));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFill(org.bukkit.event.player.PlayerBucketFillEvent e) {
        if (!eventWorld(e.getPlayer().getWorld()) && !session(e.getPlayer())) return;
        Participant pa = playing(e.getPlayer());
        if (pa == null || !game().mode.canBreak(pa, e.getBlock())) { e.setCancelled(true); return; }
        e.setCancelled(false);
        e.setItemStack(Items.tag(e.getItemStack()));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(org.bukkit.event.block.BlockExplodeEvent e) {
        if (eventWorld(e.getBlock().getWorld())) { explosion(e.blockList()); e.setYield(0f); }
    }

    // ------------------------------------------------------------ kit items only work while the game runs

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onConsume(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        if (session(e.getPlayer()) && playing(e.getPlayer()) == null) { e.setCancelled(true); return; }
        if (Kit.isGoldenHead(e.getItem())) {
            Player p = e.getPlayer();
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.REGENERATION, 9 * 20, 1));
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 10 * 20, 0));
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLaunch(org.bukkit.event.entity.ProjectileLaunchEvent e) {
        if (e.getEntity().getShooter() instanceof Player p && session(p) && playing(p) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBow(org.bukkit.event.entity.EntityShootBowEvent e) {
        if (e.getEntity() instanceof Player p && session(p) && playing(p) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpear(org.bukkit.event.entity.EntityPlaceEvent e) {
        if (e.getPlayer() != null && session(e.getPlayer()) && playing(e.getPlayer()) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(org.bukkit.event.inventory.CraftItemEvent e) {
        if (e.getWhoClicked() instanceof Player p && (session(p) || eventWorld(p.getWorld()))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(org.bukkit.event.inventory.PrepareItemCraftEvent e) {
        if (e.getView().getPlayer() instanceof Player p && (session(p) || eventWorld(p.getWorld()))) e.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onIgnite(BlockIgniteEvent e) {
        if (eventWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBurn(BlockBurnEvent e) {
        if (eventWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    /** Explosions break blocks only while the game runs and only where the mode allows it. No drops. */
    private void explosion(java.util.List<org.bukkit.block.Block> blocks) {
        EventGame g = game();
        if (g == null || g.state != EventGame.State.RUNNING || g.mode == null) { blocks.clear(); return; }
        blocks.removeIf(b -> !g.mode.explodable(b));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent e) {
        if (eventWorld(e.getLocation().getWorld())) { explosion(e.blockList()); e.setYield(0f); }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(CreatureSpawnEvent e) {
        if (eventWorld(e.getLocation().getWorld()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onProjectile(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball) || e.getHitBlock() == null || !eventWorld(e.getEntity().getWorld())) return;
        EventGame g = game();
        if (g != null && g.state == EventGame.State.RUNNING && !g.paused && g.mode instanceof SpleefMode sp) sp.snowball(e.getHitBlock());
    }

    // ------------------------------------------------------------ items

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (session(e.getPlayer()) || eventWorld(e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (eventWorld(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL || !session(e.getPlayer())) return;
        String tool = Items.toolId(e.getItem());
        if (tool == null) {
            // kit items (food, pearls, crystals, buckets, wind charges, ...) only while playing
            if (playing(e.getPlayer()) == null && (e.getItem() != null || e.getAction() == Action.RIGHT_CLICK_BLOCK)) e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        EventGame g = game();
        Player p = e.getPlayer();
        switch (tool) {
            case "leave" -> g.leave(p, false, false);
            case "guide" -> g.guide(p);
            case "checkpoint" -> {
                Participant pa = g.players.get(p.getUniqueId());
                if (pa != null && g.mode instanceof ParkourMode pm && g.state == EventGame.State.RUNNING) pm.back(pa);
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !session(p)) return;
        if (e.getInventory().getHolder() instanceof Gui) return;
        EventGame g = game();
        // kit armour stays on, no crafting
        if (g.mode != null && g.mode.kit() != null && e.getSlotType() == InventoryType.SlotType.ARMOR) e.setCancelled(true);
        if (e.getSlotType() == InventoryType.SlotType.RESULT) e.setCancelled(true);
        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING && e.getView().getTopInventory().getType() != InventoryType.PLAYER) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !session(p)) return;
        if (e.getInventory().getHolder() instanceof Gui) return;
        InventoryType t = e.getInventory().getType();
        if (t != InventoryType.CRAFTING && t != InventoryType.PLAYER) e.setCancelled(true);
    }

    // ------------------------------------------------------------ no progress from event kits

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancement(com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent e) {
        if (session(e.getPlayer()) || eventWorld(e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRecipe(org.bukkit.event.player.PlayerRecipeDiscoverEvent e) {
        if (session(e.getPlayer()) || eventWorld(e.getPlayer().getWorld())) e.setCancelled(true);
    }

    // ------------------------------------------------------------ commands and movement

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!session(e.getPlayer())) return;
        String msg = e.getMessage();
        String label = msg.length() > 1 ? msg.substring(1).split(" ")[0].toLowerCase(Locale.ROOT) : "";
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        List<String> allowed = plugin.getConfig().getStringList("allowed-commands");
        if (allowed.contains(label)) return;
        e.setCancelled(true);
        Text.msg(e.getPlayer(), "You can't use that during an event. Leave with " + Text.YELLOW + "/event leave&f.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedPosition()) return;
        EventGame g = game();
        if (g == null) return;
        Participant pa = g.players.get(e.getPlayer().getUniqueId());
        if (pa == null || !g.frozen(pa)) return;
        org.bukkit.Location from = e.getFrom(), to = e.getTo();
        if (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY()) {
            org.bukkit.Location l = from.clone();
            l.setYaw(to.getYaw());
            l.setPitch(to.getPitch());
            e.setTo(l);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (plugin.teleportAllowed(p.getUniqueId())) {
            e.setCancelled(false);
            return;
        }
        if (e.getTo() == null) return;
        World from = e.getFrom().getWorld(), to = e.getTo().getWorld();
        if (session(p)) {
            if (!to.equals(from) || !eventWorld(to)) {
                e.setCancelled(true);
                Text.msg(p, "Leave the event first with " + Text.YELLOW + "/event leave&f.");
            }
            return;
        }
        if (eventWorld(to) && !eventWorld(from) && !p.hasPermission("chickensmp.events.host")) {
            e.setCancelled(true);
            Text.msg(p, "Use " + Text.YELLOW + "/event join &for " + Text.YELLOW + "/event spectate&f.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        EventGame g = game();
        if (g != null && session(p) && !p.getWorld().equals(g.world)) {
            plugin.getLogger().warning(p.getName() + " left the event world without /event leave - restoring.");
            g.leave(p, false, false);
            return;
        }
        if (!eventWorld(p.getWorld()) && Items.strip(p) > 0) plugin.getLogger().warning("Removed leftover event items from " + p.getName());
    }
}
