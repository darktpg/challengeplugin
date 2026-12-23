package de.challengeplugin.world;

import de.challengeplugin.core.Compat;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.Util;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import java.util.logging.Level;

/** Separate Leere für Minispiele. Der Spieler wird vorher komplett auf Platte gesichert und danach wiederhergestellt. */
public final class ExtraWorld implements Listener {
    public static final String NAME = "challenge_extra";
    private static final int SPACING = 256, Y = 100;

    /** Ein laufendes Minispiel eines Spielers. */
    public abstract static class Game {
        protected Player p;
        protected World w;
        /** Mittelpunkt der Arena; unterhalb der Arena ist Leere. */
        protected Location base;
        protected int ticks, limit = 60 * 20;
        protected boolean deadly = true, timeoutWins;
        private final Set<Block> placed = new HashSet<>();
        private final List<Entity> entities = new ArrayList<>();
        private Consumer<Boolean> end;
        private BossBar bar;
        private int slot;
        private ExtraWorld extra;

        protected abstract Location start();
        protected void tick() {}
        protected void move(PlayerMoveEvent e) {}
        protected void hit(Block b) {}
        protected boolean canBuild() { return false; }
        protected abstract Component text();

        protected void block(int x, int y, int z, Material m) { block(base.getBlock().getRelative(x, y, z), m); }

        protected void block(Block b, Material m) {
            b.setType(m, false);
            placed.add(b);
        }

        protected <T extends Entity> T spawn(Location l, Class<T> type, Consumer<T> setup) {
            T e = w.spawn(l, type, setup::accept);
            entities.add(e);
            return e;
        }

        protected boolean entitiesDead() { return entities.stream().allMatch(e -> e.isDead() || !e.isValid()); }

        protected void finish(boolean win) { extra.finish(this, win); }
    }

    private final ChallengePlugin plugin;
    private final Map<UUID, Game> games = new HashMap<>();
    /** Alle Minispiele, für das Roulette. */
    public final Map<String, java.util.function.Supplier<Game>> types = new LinkedHashMap<>();

    public ExtraWorld(ChallengePlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    public boolean inside(Player p) { return games.containsKey(p.getUniqueId()) || p.getWorld().getName().equals(NAME); }

    private World world() {
        World w = Bukkit.getWorld(NAME);
        if (w != null) return w;
        w = new WorldCreator(NAME).generator(new Generators.Empty()).generateStructures(false).createWorld();
        w.setGameRule(Compat.<Boolean>rule("spawn_mobs", "doMobSpawning"), false);
        w.setGameRule(Compat.<Boolean>rule("advance_time", "doDaylightCycle"), false);
        w.setGameRule(Compat.<Boolean>rule("advance_weather", "doWeatherCycle"), false);
        w.setTime(6000);
        w.setAutoSave(false);
        return w;
    }

    private File file(UUID id) { return new File(plugin.getDataFolder(), "spieler/" + id + ".yml"); }

    /** Startet ein Minispiel; end bekommt true bei Erfolg. Läuft bereits eins, passiert nichts. */
    public boolean play(Player p, Game g, Consumer<Boolean> end) {
        if (inside(p) || !p.isOnline() || p.isDead()) return false;
        World w = world();
        try {
            save(p);
        } catch (IOException e) {
            // Ohne Sicherung kein Minispiel: das Inventar wäre sonst bei einem Absturz weg.
            plugin.getLogger().log(Level.SEVERE, "Spieler konnte nicht gesichert werden", e);
            return false;
        }
        Set<Integer> used = new HashSet<>();
        games.values().forEach(x -> used.add(x.slot));
        while (used.contains(g.slot)) g.slot++;
        g.p = p;
        g.w = w;
        g.extra = this;
        g.end = end;
        g.base = new Location(w, g.slot * SPACING + 0.5, Y, 0.5);
        games.put(p.getUniqueId(), g);
        p.leaveVehicle();
        p.closeInventory();
        p.getInventory().clear();
        p.setItemOnCursor(null);
        Compat.clearEffects(p);
        p.setFireTicks(0);
        p.setHealth(Compat.maxHealth(p));
        p.setFoodLevel(20);
        Location s = g.start();
        p.setFallDistance(0);
        p.setVelocity(new Vector());
        p.teleport(s);
        p.setGameMode(GameMode.SURVIVAL);
        return true;
    }

    /** Startet irgendein Minispiel; Scheitern kostet 5 Herzen. */
    public void random(Player p) {
        play(p, Util.pick(List.copyOf(types.values())).get(), ok -> { if (!ok) Util.hurt(p, 10, "Minispiel nicht geschafft"); });
    }

    private void tick() {
        for (Game g : List.copyOf(games.values())) {
            g.ticks++;
            if (g.p.isDead() || g.p.getWorld() != g.w) { finish(g, false); continue; }
            if (g.p.getLocation().getY() < Y - 30) { finish(g, false); continue; }
            if (g.ticks >= g.limit) { finish(g, g.timeoutWins); continue; }
            if (g.ticks % 5 == 1) {
                float f = 1 - (float) g.ticks / g.limit;
                if (g.bar == null) {
                    g.bar = BossBar.bossBar(g.text(), f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
                    g.p.showBossBar(g.bar);
                }
                g.bar.name(g.text().append(Component.text("  " + (g.limit - g.ticks) / 20 + "s"))).progress(f);
            }
            g.tick();
        }
    }

    private void finish(Game g, boolean win) {
        if (games.get(g.p.getUniqueId()) != g) return;
        cleanup(g);
        restore(g.p);
        games.remove(g.p.getUniqueId());
        Util.title(g.p, win ? "<green><bold>Geschafft!" : "<red><bold>Gescheitert!", "", 2);
        Util.sound(g.p, win ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 1);
        // Einen Tick warten, damit die Rückkehr vollständig verarbeitet ist.
        Util.later(2, () -> { if (g.end != null) g.end.accept(win); });
    }

    private void cleanup(Game g) {
        g.entities.forEach(Entity::remove);
        for (Block b : g.placed) b.setType(Material.AIR, false);
        for (Entity e : g.w.getNearbyEntities(g.base, 60, 250, 60)) if (!(e instanceof Player)) e.remove();
        // Vom Spieler gesetzte Flüssigkeiten und Blöcke rund um den Arenaboden.
        Block c = g.base.getBlock();
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) for (int y = -4; y <= 6; y++) {
            Block b = c.getRelative(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        if (g.bar != null) g.p.hideBossBar(g.bar);
    }

    private void save(Player p) throws IOException {
        YamlConfiguration y = new YamlConfiguration();
        Location l = p.getLocation();
        y.set("welt", l.getWorld().getName());
        y.set("pos", List.of(l.getX(), l.getY(), l.getZ(), (double) l.getYaw(), (double) l.getPitch()));
        y.set("items", Compat.pack(p.getInventory().getContents()));
        if (!Util.empty(p.getItemOnCursor())) y.set("cursor", Base64.getEncoder().encodeToString(p.getItemOnCursor().serializeAsBytes()));
        y.set("leben", p.getHealth());
        y.set("hunger", p.getFoodLevel());
        y.set("saettigung", (double) p.getSaturation());
        y.set("level", p.getLevel());
        y.set("xp", (double) p.getExp());
        y.set("feuer", p.getFireTicks());
        y.set("fall", (double) p.getFallDistance());
        y.set("modus", p.getGameMode().name());
        y.set("effekte", new ArrayList<>(p.getActivePotionEffects()));
        File f = file(p.getUniqueId());
        f.getParentFile().mkdirs();
        y.save(f);
    }

    private void restore(Player p) {
        File f = file(p.getUniqueId());
        if (!f.exists()) {
            if (p.getWorld().getName().equals(NAME)) p.teleport(plugin.worlds.spawn());
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        World w = Bukkit.getWorld(y.getString("welt", ""));
        List<Double> pos = y.getDoubleList("pos");
        Location to = w == null || pos.size() < 5 ? plugin.worlds.spawn()
                : new Location(w, pos.get(0), pos.get(1), pos.get(2), pos.get(3).floatValue(), pos.get(4).floatValue());
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        p.teleport(to);
        Compat.clearEffects(p);
        ItemStack[] items = Compat.unpack(y.getString("items", ""));
        p.getInventory().setContents(items);
        p.setItemOnCursor(null);
        if (y.contains("cursor")) Util.give(p, ItemStack.deserializeBytes(Base64.getDecoder().decode(y.getString("cursor"))));
        if (!p.isDead()) p.setHealth(Compat.clamp(y.getDouble("leben"), 0.5, Compat.maxHealth(p)));
        p.setFoodLevel(y.getInt("hunger"));
        p.setSaturation((float) y.getDouble("saettigung"));
        p.setLevel(y.getInt("level"));
        p.setExp((float) Compat.clamp(y.getDouble("xp"), 0.0, 1.0));
        p.setFireTicks(y.getInt("feuer"));
        p.setFallDistance((float) y.getDouble("fall"));
        p.setGameMode(GameMode.valueOf(y.getString("modus", "SURVIVAL")));
        for (Object o : y.getList("effekte", List.of())) if (o instanceof PotionEffect e) p.addPotionEffect(e);
        // Erst den wiederhergestellten Stand sichern: Ein Autosave während des Minispiels hätte sonst das leere Inventar behalten.
        p.saveData();
        if (!f.delete()) plugin.getLogger().warning("Sicherung konnte nicht gelöscht werden: " + f);
    }

    /** Beim Herunterfahren alle zurückholen, ohne Strafe. */
    public void close() {
        for (Game g : List.copyOf(games.values())) {
            cleanup(g);
            restore(g.p);
        }
        games.clear();
    }

    private Game game(Entity e) { return e instanceof Player p ? games.get(p.getUniqueId()) : null; }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // Nach einem Absturz liegt die Sicherung noch da.
        if (file(p.getUniqueId()).exists() || p.getWorld().getName().equals(NAME)) restore(p);
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        Game g = game(e.getPlayer());
        if (g == null) return;
        // Ausloggen zählt als gescheitert, sonst wäre es ein kostenloser Ausweg.
        cleanup(g);
        restore(g.p);
        games.remove(g.p.getUniqueId());
        if (g.end != null) g.end.accept(false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void damage(EntityDamageEvent e) {
        Game g = game(e.getEntity());
        if (g == null) return;
        if (g.deadly) {
            e.setCancelled(true);
            Util.later(1, () -> finish(g, false));
        } else if (e.getFinalDamage() >= g.p.getHealth()) {
            e.setCancelled(true);
            Util.later(1, () -> finish(g, false));
        }
    }

    @EventHandler
    public void move(PlayerMoveEvent e) {
        Game g = game(e.getPlayer());
        if (g != null) g.move(e);
    }

    @EventHandler
    public void projectile(ProjectileHitEvent e) {
        if (e.getHitBlock() != null && e.getEntity().getShooter() instanceof Player p && game(p) != null) game(p).hit(e.getHitBlock());
    }

    @EventHandler public void breakBlock(BlockBreakEvent e) { if (game(e.getPlayer()) != null) e.setCancelled(true); }

    /** Beim MLG darf gebaut werden, sonst nicht. */
    @EventHandler public void place(org.bukkit.event.block.BlockPlaceEvent e) { Game g = game(e.getPlayer()); if (g != null && !g.canBuild()) e.setCancelled(true); }

    @EventHandler public void drop(PlayerDropItemEvent e) { if (game(e.getPlayer()) != null) e.setCancelled(true); }

    @EventHandler public void loot(EntityDeathEvent e) {
        if (e.getEntity().getWorld().getName().equals(NAME) && !(e.getEntity() instanceof Player)) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent e) {
        // Enderperlen und Chorusfrüchte sind kein Ausweg.
        if (game(e.getPlayer()) != null && e.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN) e.setCancelled(true);
    }
}
