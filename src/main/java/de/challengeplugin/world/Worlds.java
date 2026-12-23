package de.challengeplugin.world;

import de.challengeplugin.core.Compat;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.Util;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Erzeugte Spielwelten samt eigenem Nether und End sowie der komplette Welt-Reset. */
public final class Worlds implements Listener {
    private static final String NETHER = "_nether", END = "_the_end";
    private final ChallengePlugin plugin;
    private boolean resetPending;

    public Worlds(ChallengePlugin plugin) { this.plugin = plugin; }

    public void loadAll() {
        var s = plugin.store.state.getConfigurationSection("welten");
        if (s == null) return;
        for (String name : s.getKeys(false)) {
            Generators.Type t = Generators.get(s.getString(name));
            if (t == null) plugin.getLogger().warning("Welt " + name + " braucht den unbekannten Generator '" + s.getString(name) + "' und bleibt ungeladen.");
            else open(name, t);
        }
    }

    private World open(String name, Generators.Type t) {
        WorldCreator c = new WorldCreator(name);
        t.setup().accept(c);
        var g = t.gen().get();
        if (g != null) c.generator(g);
        World w = c.createWorld();
        new WorldCreator(name + NETHER).environment(World.Environment.NETHER).createWorld();
        new WorldCreator(name + END).environment(World.Environment.THE_END).createWorld();
        return w;
    }

    /** Die Welt, in der gerade gespielt wird. */
    private World current() {
        World w = Bukkit.getWorld(plugin.store.state.getString("welt", ""));
        return w != null ? w : Bukkit.getWorlds().get(0);
    }

    public Location spawn() { return current().getSpawnLocation().add(0.5, 0, 0.5); }

    /** Erstellt eine neue Welt und bringt alle Spieler hin. */
    public void create(Generators.Type t) {
        Util.say("Die Welt <gold>{0}</gold> wird erstellt, das dauert einen Moment ...", de.challengeplugin.core.Lang.t(t.name()));
        Util.later(5, () -> {
            int n = plugin.store.state.getInt("welt-nummer") + 1;
            plugin.store.state.set("welt-nummer", n);
            String name = "challenge_" + t.id() + "_" + n;
            World w = open(name, t);
            plugin.store.state.set("welten." + name, t.id());
            plugin.store.state.set("welt", name);
            if (t.platform()) platform(w);
            else if (t.id().equals("hoehlen")) cave(w);
            else w.setSpawnLocation(Objects.requireNonNullElseGet(Util.safe(w, 4, 4), w::getSpawnLocation));
            for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.extra.inside(p)) {
                p.teleport(spawn());
                Compat.clearRespawn(p);
            }
            Util.say("Willkommen in <gold>{0}</gold>!", de.challengeplugin.core.Lang.t(t.name()));
        });
    }

    private void cave(World w) {
        Block b = w.getBlockAt(0, 30, 0);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = -1; y <= 3; y++) b.getRelative(x, y, z).setType(y == -1 ? Material.STONE : Material.AIR);
        b.getRelative(2, 0, 2).setType(Material.TORCH);
        w.setSpawnLocation(0, 30, 0);
    }

    /** Startinsel mit Baum und Kiste, damit man auch aus der Leere weiterkommt. */
    private void platform(World w) {
        int y = Math.max(100, w.getHighestBlockYAt(0, 0) + 3);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            w.getBlockAt(x, y, z).setType(Material.GRASS_BLOCK);
            w.getBlockAt(x, y - 1, z).setType(Material.DIRT);
        }
        w.generateTree(new Location(w, -2, y + 1, -2), TreeType.TREE);
        Block c = w.getBlockAt(2, y + 1, 2);
        c.setType(Material.CHEST);
        if (c.getState(false) instanceof Chest chest) chest.getInventory().addItem(new ItemStack(Material.LAVA_BUCKET), new ItemStack(Material.ICE, 2), new ItemStack(Material.OAK_SAPLING, 2),
                new ItemStack(Material.BONE_MEAL, 8), new ItemStack(Material.BREAD, 8), new ItemStack(Material.SUGAR_CANE), new ItemStack(Material.MELON_SEEDS), new ItemStack(Material.SAND, 4));
        w.setSpawnLocation(0, y + 1, 0);
    }

    public void home() {
        plugin.store.state.set("welt", null);
        for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.extra.inside(p)) p.teleport(spawn());
        Util.say("Zurück in der <gold>Hauptwelt</gold>.");
    }

    // ---- Portale der erzeugten Welten ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void portal(PlayerPortalEvent e) {
        World from = e.getFrom().getWorld();
        String name = from.getName(), root = name.endsWith(NETHER) ? name.substring(0, name.length() - NETHER.length())
                : name.endsWith(END) ? name.substring(0, name.length() - END.length()) : name;
        if (!plugin.store.state.contains("welten." + root)) return;
        World over = Bukkit.getWorld(root), nether = Bukkit.getWorld(root + NETHER), end = Bukkit.getWorld(root + END);
        if (over == null || nether == null || end == null) return;
        Location l = e.getFrom().clone();
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL) {
            boolean up = from == nether;
            double f = up ? 8 : 1 / 8.0;
            World to = up ? over : nether;
            e.setTo(new Location(to, l.getX() * f, Compat.clamp(l.getY(), to.getMinHeight() + 5, to.getLogicalHeight() - 10), l.getZ() * f, l.getYaw(), l.getPitch()));
            e.setSearchRadius(up ? 128 : 16);
        } else if (e.getCause() == PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            if (from == end) {
                e.setTo(Objects.requireNonNullElseGet(Compat.respawn(e.getPlayer()), this::spawn));
                return;
            }
            Location to = new Location(end, 100.5, 49, 0.5, 90, 0);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y <= 2; y++)
                end.getBlockAt(100 + x, 49 + y, z).setType(y == -1 ? Material.OBSIDIAN : Material.AIR);
            e.setTo(to);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void respawn(PlayerRespawnEvent e) {
        if (!e.isBedSpawn() && !e.isAnchorSpawn() && plugin.store.state.contains("welt")) e.setRespawnLocation(spawn());
    }

    // ---- Welt-Reset ----

    /** Beim nächsten Start wird eine frische Hauptwelt mit neuem Seed benutzt und die alte gelöscht. */
    public void reset() {
        resetPending = true;
        for (Player p : Bukkit.getOnlinePlayers()) p.kick(Util.mm("<gold>Die Welt wird zurückgesetzt.\n<gray>Bitte gleich wieder verbinden."));
        Compat.restart();
    }

    /** Erst ganz am Ende: vorher würde der Server seine Dateien wieder überschreiben. */
    public void onShutdown() {
        if (!resetPending) return;
        try {
            Path props = Path.of("server.properties");
            Properties pr = new Properties();
            try (var r = Files.newBufferedReader(props)) { pr.load(r); }
            String old = pr.getProperty("level-name", "world");
            String base = old.replaceAll("_r\\d+$", "");
            String next = base + "_r" + System.currentTimeMillis() / 1000;
            List<String> del = new ArrayList<>(List.of(old, old + NETHER, old + END, ExtraWorld.NAME));
            var s = plugin.store.state.getConfigurationSection("welten");
            if (s != null) for (String n : s.getKeys(false)) del.addAll(List.of(n, n + NETHER, n + END));
            Path container = Bukkit.getWorldContainer().toPath();
            // Datenpakete ziehen mit um.
            Path packs = container.resolve(old).resolve("datapacks");
            if (Files.isDirectory(packs)) copy(packs, container.resolve(next).resolve("datapacks"));
            List<String> lines = new ArrayList<>(Files.readAllLines(props));
            lines.replaceAll(l -> l.startsWith("level-name=") ? "level-name=" + next : l);
            Files.write(props, lines);
            Files.write(marker(plugin.getDataFolder()), del, StandardCharsets.UTF_8);
            for (String k : List.of("welten", "welt", "timer", "runde", "beendet", "verloren", "c", "zuschauer")) plugin.store.state.set(k, null);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Welt-Reset fehlgeschlagen, die alte Welt bleibt erhalten", e);
        }
    }

    private static Path marker(File data) { return data.toPath().resolve("welten-loeschen.txt"); }

    private static void copy(Path from, Path to) throws IOException {
        try (var st = Files.walk(from)) {
            for (Path p : (Iterable<Path>) st::iterator) {
                Path t = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t);
                else Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** Löscht die beim letzten Reset vorgemerkten Weltordner, bevor Welten geladen werden. */
    public static void deletePending(File data, File container, Logger log) {
        Path m = marker(data);
        if (!Files.exists(m)) return;
        try {
            Properties pr = new Properties();
            try (var r = Files.newBufferedReader(Path.of("server.properties"))) { pr.load(r); }
            String live = pr.getProperty("level-name", "world");
            Path root = container.toPath().toAbsolutePath().normalize();
            for (String n : Files.readAllLines(m)) {
                Path dir = root.resolve(n).normalize();
                // Nur echte Weltordner direkt im Weltverzeichnis, niemals die aktive Welt.
                if (n.isBlank() || n.equals(live) || !root.equals(dir.getParent()) || !Files.isDirectory(dir)) continue;
                if (!Files.exists(dir.resolve("level.dat")) && !Files.exists(dir.resolve("paper-world.yml")) && !Files.exists(dir.resolve("uid.dat"))) continue;
                try (var st = Files.walk(dir)) {
                    for (Path p : st.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
                }
                log.info("Alte Welt gelöscht: " + n);
            }
            Files.delete(m);
        } catch (IOException e) {
            log.log(Level.WARNING, "Alte Welten konnten nicht vollständig gelöscht werden", e);
        }
    }
}
