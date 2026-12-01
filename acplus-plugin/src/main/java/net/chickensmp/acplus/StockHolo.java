package net.chickensmp.acplus;

import java.lang.reflect.Field;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Floating board that cycles through every ore of ChickenSMPStocks: spinning ore item on top,
 * name, price, last move, a small chart and page dots. Prices are read from the Stocks plugin
 * in memory (reflection, it has no API), so it always shows the live price.
 * /stockholo set [world x y z] | remove | reload. Location in config stock-hologram.location.
 */
final class StockHolo implements CommandExecutor {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
    private static final String BARS = "▁▂▃▄▅▆▇█";
    private static final String TAG = "csmp_stockholo";

    private record Ore(String name, String ticker, Material material, double price, double change, List<Double> history) {}

    private final SusPlugin plugin;
    private TextDisplay text;
    private ItemDisplay item;
    private BukkitTask task;
    private int page;
    private int tick;
    private float spin;

    StockHolo(SusPlugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        stop();
        if (!plugin.getConfig().getBoolean("stock-hologram.enabled", true)) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::step, 40L, 1L);
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
        despawn();
    }

    private Location location() {
        String w = plugin.getConfig().getString("stock-hologram.location.world", "");
        World world = w.isEmpty() ? null : Bukkit.getWorld(w);
        if (world == null) return null;
        return new Location(world, plugin.getConfig().getDouble("stock-hologram.location.x"),
            plugin.getConfig().getDouble("stock-hologram.location.y"), plugin.getConfig().getDouble("stock-hologram.location.z"));
    }

    private int seconds() { return Math.max(3, plugin.getConfig().getInt("stock-hologram.seconds", 6)); }

    private void despawn() {
        if (text != null) text.remove();
        if (item != null) item.remove();
        text = null;
        item = null;
    }

    /** Removes leftovers from a crash (the entities are not saved, but just in case). */
    private void sweep(Location at) {
        for (Entity e : at.getWorld().getNearbyEntities(at, 4, 6, 4)) {
            if (e.getScoreboardTags().contains(TAG) && e != text && e != item) e.remove();
        }
    }

    private void step() {
        Location at = location();
        if (at == null || !at.isChunkLoaded()) { despawn(); return; }
        if (text == null || !text.isValid() || item == null || !item.isValid()) {
            despawn();
            sweep(at);
            spawn(at);
            tick = 0;
        }
        List<Ore> ores = ores();
        if (ores.isEmpty()) {
            if (tick % 20 == 0) text.text(LEGACY.deserialize("&#FCE300&l⬢ ORE MARKET ⬢\n\n&7The market is closed.\n&7Come back soon!"));
            tick++;
            return;
        }
        int len = seconds() * 20;
        int t = tick % len;
        if (t == 0 && tick > 0) page = (page + 1) % ores.size();
        page = Math.floorMod(page, ores.size());
        Ore ore = ores.get(page);

        // page flip: squash (len-5 .. len-1), swap at 0, grow back
        if (t == len - 5) scale(text, 1f, 0.02f, 4);
        if (t == 0) {
            text.text(render(ore, ores.size()));
            item.setItemStack(new ItemStack(ore.material()));
            scale(text, 1f, 1f, 5);
            pop();
        } else if (t % 20 == 10) {
            text.text(render(ore, ores.size())); // live price
        }
        // ore keeps turning
        if (tick % 20 == 0) {
            spin += (float) (Math.PI * 2 / 3);
            Transformation tr = item.getTransformation();
            item.setTransformation(new Transformation(tr.getTranslation(), new AxisAngle4f(spin, 0, 1, 0), tr.getScale(), new Quaternionf()));
            item.setInterpolationDelay(0);
            item.setInterpolationDuration(20);
        }
        tick++;
    }

    private void pop() {
        Transformation tr = item.getTransformation();
        item.setTransformation(new Transformation(tr.getTranslation(), tr.getLeftRotation(), new Vector3f(1.25f), new Quaternionf()));
        item.setInterpolationDelay(0);
        item.setInterpolationDuration(4);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (item == null || !item.isValid()) return;
            Transformation t2 = item.getTransformation();
            item.setTransformation(new Transformation(t2.getTranslation(), t2.getLeftRotation(), new Vector3f(0.9f), new Quaternionf()));
            item.setInterpolationDelay(0);
            item.setInterpolationDuration(8);
        }, 5L);
    }

    private static void scale(Display d, float x, float y, int ticks) {
        Transformation tr = d.getTransformation();
        d.setTransformation(new Transformation(tr.getTranslation(), tr.getLeftRotation(), new Vector3f(x, y, 1f), tr.getRightRotation()));
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
    }

    private void spawn(Location at) {
        Location base = at.clone();
        base.setYaw(0);
        base.setPitch(0);
        text = base.getWorld().spawn(base, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setLineWidth(220);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(150, 12, 14, 20));
            d.setViewRange(0.6f);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1f), new Quaternionf()));
            d.text(LEGACY.deserialize("&#FCE300&l⬢ ORE MARKET ⬢"));
        });
        item = base.getWorld().spawn(base.clone().add(0, 2.8, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setItemStack(new ItemStack(Material.EMERALD));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.6f);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.9f), new Quaternionf()));
        });
    }

    private Component render(Ore o, int count) {
        StringBuilder s = new StringBuilder();
        s.append("&#FCE300&l⬢ ORE MARKET ⬢\n\n");
        s.append(o.name()).append(" &7").append(o.ticker()).append("\n");
        s.append("&f&l$").append(MONEY.format(o.price())).append("\n");
        boolean up = o.change() >= 0;
        s.append(up ? "&#00FC00▲ +" : "&#FC0000▼ ").append(String.format(Locale.US, "%.2f", o.change())).append("%")
            .append(" &7last move\n");
        s.append(spark(o.history())).append("\n\n");
        for (int i = 0; i < count; i++) s.append(i == page ? "&#00A4FC● " : "&8● ");
        s.setLength(s.length() - 1);
        s.append("\n&7Trade with &#FCE300/stocks");
        return LEGACY.deserialize(s.toString());
    }

    private static String spark(List<Double> h) {
        if (h.size() < 2) return "&8" + "▄".repeat(12);
        List<Double> v = h.subList(Math.max(0, h.size() - 16), h.size());
        double min = v.stream().mapToDouble(Double::doubleValue).min().orElse(0);
        double max = v.stream().mapToDouble(Double::doubleValue).max().orElse(1);
        StringBuilder s = new StringBuilder();
        String last = "";
        for (int i = 0; i < v.size(); i++) {
            double x = v.get(i);
            int idx = max - min < 1e-9 ? 3 : (int) Math.round((x - min) / (max - min) * (BARS.length() - 1));
            String col = i == 0 ? "&7" : x >= v.get(i - 1) ? "&#00FC00" : "&#FC0000";
            if (!col.equals(last)) { s.append(col); last = col; }
            s.append(BARS.charAt(idx));
        }
        return s.toString();
    }

    /** Live ores from ChickenSMPStocks (field companies -> Company{name,ticker,material,price,lastChange,history}). */
    @SuppressWarnings("unchecked")
    private List<Ore> ores() {
        List<Ore> out = new ArrayList<>();
        Plugin p = Bukkit.getPluginManager().getPlugin("ChickenSMPStocks");
        if (p == null || !p.isEnabled()) return out;
        try {
            Field f = p.getClass().getDeclaredField("companies");
            f.setAccessible(true);
            Map<String, Object> map = (Map<String, Object>) f.get(p);
            for (Object c : map.values()) {
                Class<?> k = c.getClass();
                String name = (String) get(k, c, "name");
                String ticker = (String) get(k, c, "ticker");
                Material mat = (Material) get(k, c, "material");
                double price = ((Number) get(k, c, "price")).doubleValue();
                double change = ((Number) get(k, c, "lastChange")).doubleValue();
                List<Double> hist = new ArrayList<>((List<Double>) get(k, c, "history"));
                out.add(new Ore(name == null ? "?" : name, ticker == null ? "" : ticker, mat == null ? Material.STONE : mat, price, change, hist));
            }
        } catch (Throwable e) {
            if (tick % 6000 == 0) plugin.getLogger().warning("Stock hologram: could not read ChickenSMPStocks (" + e + ")");
        }
        return out;
    }

    private static Object get(Class<?> k, Object o, String field) throws ReflectiveOperationException {
        Field f = k.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(o);
    }

    // ------------------------------------------------------------ command

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String pre = "&#FCE300&lSTOCKS &r&7» &f";
        if (a.length == 0) {
            s.sendMessage(LEGACY.deserialize(pre + "&f/" + label + " set &7[world x y z] &f| remove | reload"));
            return true;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "set" -> {
                Location at;
                if (a.length >= 5) {
                    World w = Bukkit.getWorld(a[1]);
                    if (w == null) { s.sendMessage(LEGACY.deserialize(pre + "&#FC0000Unknown world.")); return true; }
                    try {
                        at = new Location(w, Double.parseDouble(a[2]), Double.parseDouble(a[3]), Double.parseDouble(a[4]));
                    } catch (NumberFormatException e) {
                        s.sendMessage(LEGACY.deserialize(pre + "&#FC0000x y z must be numbers."));
                        return true;
                    }
                } else if (s instanceof Player p) {
                    at = p.getLocation();
                } else {
                    s.sendMessage(LEGACY.deserialize(pre + "&f/" + label + " set <world> <x> <y> <z>"));
                    return true;
                }
                plugin.getConfig().set("stock-hologram.enabled", true);
                plugin.getConfig().set("stock-hologram.location.world", at.getWorld().getName());
                plugin.getConfig().set("stock-hologram.location.x", Math.round(at.getX() * 100) / 100.0);
                plugin.getConfig().set("stock-hologram.location.y", Math.round(at.getY() * 100) / 100.0);
                plugin.getConfig().set("stock-hologram.location.z", Math.round(at.getZ() * 100) / 100.0);
                plugin.saveConfig();
                start();
                s.sendMessage(LEGACY.deserialize(pre + "Stock hologram placed at &#FCE300" + at.getWorld().getName() + " "
                    + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ() + "&f."));
            }
            case "remove" -> {
                plugin.getConfig().set("stock-hologram.location.world", "");
                plugin.saveConfig();
                stop();
                s.sendMessage(LEGACY.deserialize(pre + "Stock hologram removed."));
            }
            case "reload" -> {
                plugin.reloadConfig();
                start();
                s.sendMessage(LEGACY.deserialize(pre + "Stock hologram reloaded (" + ores().size() + " ores)."));
            }
            default -> s.sendMessage(LEGACY.deserialize(pre + "&f/" + label + " set &7[world x y z] &f| remove | reload"));
        }
        return true;
    }
}
