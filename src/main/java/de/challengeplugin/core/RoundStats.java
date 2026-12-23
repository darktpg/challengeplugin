package de.challengeplugin.core;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import de.challengeplugin.ChallengePlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.projectiles.ProjectileSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Level;

/** Zählt mit, was in der Runde passiert: für die Auswertung, den Todeszähler und die Einblendungen in OBS. */
public final class RoundStats implements Listener {
    public enum Kind { START, GESCHAFFT, JOKER, TOD, SIEG, VERLOREN }

    /** @param who Spieler oder Team, sonst leer; unit ist der Schlüssel dazu */
    public record Event(long id, Kind kind, String name, String image, String who, String unit) {}

    private static final class Counter {
        String name = "?";
        int deaths, kills, broken, placed, walked, eaten;
        double taken, dealt;
    }

    private static final int MAX_LINES = 3000, MAX_ROUNDS = 50;
    private final ChallengePlugin plugin;
    private final Path dir;
    private final Map<UUID, Counter> players = new LinkedHashMap<>();
    private final List<String> lines = new ArrayList<>();
    private final ArrayDeque<Event> recent = new ArrayDeque<>();
    // Mit der Uhrzeit beginnen: So sind Nummern nach einem Neustart garantiert höher als vorher.
    private long nextId = System.currentTimeMillis(), seconds;

    public RoundStats(ChallengePlugin plugin) {
        this.plugin = plugin;
        this.dir = plugin.getDataFolder().toPath().resolve("runden");
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (plugin.timer.running()) seconds++; }, 20, 20);
    }

    // ---- Zustand ----

    private void load() {
        var st = plugin.store.state;
        seconds = st.getLong("statistik.sekunden");
        lines.addAll(st.getStringList("statistik.verlauf"));
        ConfigurationSection s = st.getConfigurationSection("statistik.spieler");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection p = s.getConfigurationSection(k);
            Counter c = new Counter();
            c.name = p.getString("name", "?");
            c.deaths = p.getInt("tode");
            c.kills = p.getInt("kills");
            c.broken = p.getInt("abgebaut");
            c.placed = p.getInt("gesetzt");
            c.walked = p.getInt("strecke");
            c.eaten = p.getInt("gegessen");
            c.taken = p.getDouble("schaden");
            c.dealt = p.getDouble("ausgeteilt");
            players.put(UUID.fromString(k), c);
        }
    }

    /** Vor jedem Speichern aufrufen. */
    public void save() {
        var st = plugin.store.state;
        st.set("statistik", null);
        if (players.isEmpty() && lines.isEmpty() && seconds == 0) return;
        st.set("statistik.sekunden", seconds);
        st.set("statistik.verlauf", new ArrayList<>(lines));
        players.forEach((id, c) -> {
            ConfigurationSection s = st.createSection("statistik.spieler." + id);
            values(c).forEach(s::set);
        });
    }

    private static Map<String, Object> values(Counter c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", c.name);
        m.put("tode", c.deaths);
        m.put("kills", c.kills);
        m.put("abgebaut", c.broken);
        m.put("gesetzt", c.placed);
        m.put("strecke", c.walked);
        m.put("gegessen", c.eaten);
        m.put("schaden", Math.round(c.taken * 10) / 10.0);
        m.put("ausgeteilt", Math.round(c.dealt * 10) / 10.0);
        return m;
    }

    public void reset() {
        players.clear();
        lines.clear();
        seconds = 0;
        plugin.store.state.set("statistik", null);
    }

    private Counter of(Player p) {
        Counter c = players.computeIfAbsent(p.getUniqueId(), k -> new Counter());
        c.name = p.getName();
        return c;
    }

    // ---- Ereignisse ----

    public void event(Kind kind, Component name, String image, Component who, String unit) {
        String n = clean(plugin.web.text(name)), w = who == null ? "" : clean(plugin.web.text(who));
        recent.add(new Event(nextId++, kind, n, image, w, unit == null ? "" : unit));
        if (recent.size() > 25) recent.poll();
        if (lines.size() < MAX_LINES) lines.add(seconds + "\t" + kind + "\t" + n + "\t" + image + "\t" + w);
    }

    private static String clean(String s) { return s.replaceAll("[\\t\\n\\r]", " "); }

    public List<Event> recent() { return List.copyOf(recent); }

    public Map<UUID, Integer> deaths() {
        Map<UUID, Integer> m = new LinkedHashMap<>();
        players.forEach((k, c) -> m.put(k, c.deaths));
        return m;
    }

    public String name(UUID id) { return players.get(id).name; }

    // ---- Auswertung ----

    /** Die laufende oder gerade beendete Runde. */
    public Map<String, Object> current(String result, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        Goal g = plugin.challenges.goal();
        m.put("id", String.valueOf(plugin.store.state.getLong("runde.id")));
        m.put("ende", System.currentTimeMillis());
        m.put("ergebnis", result);
        m.put("grund", reason);
        m.put("ziel", g.name());
        m.put("bild", "item/" + g.icon.name());
        m.put("sekunden", seconds);
        m.put("seed", String.valueOf(plugin.worlds.spawn().getWorld().getSeed()));
        m.put("challenges", plugin.challenges.all().stream().filter(c -> c.enabled() && !(c instanceof Goal) && !c.category.isRule())
                .map(c -> Map.of("name", c.name(), "bild", "item/" + c.icon.name())).toList());
        List<Object> units = new ArrayList<>();
        if (g.view != null) for (String u : g.units.get()) {
            Goal.View v = g.view.apply(u);
            units.add(Map.of("name", u.equals("alle") ? Lang.t("Alle gemeinsam") : plugin.web.text(plugin.teams.name(u)), "fertig", v.done(), "gesamt", v.total(), "punkte", v.points()));
        }
        m.put("stand", units);
        m.put("spieler", players.entrySet().stream().map(e -> {
            Map<String, Object> x = values(e.getValue());
            x.put("id", e.getKey().toString());
            return x;
        }).toList());
        m.put("verlauf", lines.stream().map(l -> l.split("\t", -1)).filter(a -> a.length == 5)
                .map(a -> Map.of("sek", Long.parseLong(a[0]), "typ", a[1], "name", a[2], "bild", a[3], "wer", a[4])).toList());
        return m;
    }

    /** Legt die Runde als Datei ab. Wird sie fortgesetzt, überschreibt das nächste Ende dieselbe Datei. */
    void archive(String result, String reason) {
        if (seconds < 5) return;
        String id = String.valueOf(plugin.store.state.getLong("runde.id")), json = new Gson().toJson(current(result, reason));
        plugin.store.async(() -> {
            try {
                Files.createDirectories(dir);
                Files.writeString(dir.resolve(id + ".json"), json);
                List<Path> all = files();
                for (int i = MAX_ROUNDS; i < all.size(); i++) Files.deleteIfExists(all.get(i));
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Auswertung konnte nicht gespeichert werden", e);
            }
        });
    }

    private List<Path> files() throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (var s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().matches("\\d+\\.json")).sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
        }
    }

    /** Kurzfassung aller Runden, neueste zuerst. Liest Dateien, also nicht auf dem Hauptthread aufrufen. */
    public List<Object> rounds() throws IOException {
        List<Object> l = new ArrayList<>();
        for (Path p : files()) {
            try {
                JsonObject o = new Gson().fromJson(Files.readString(p), JsonObject.class);
                l.add(Map.of("id", o.get("id").getAsString(), "ende", o.get("ende").getAsLong(), "ergebnis", o.get("ergebnis").getAsString(), "ziel", o.get("ziel").getAsString(),
                        "bild", o.get("bild").getAsString(), "sekunden", o.get("sekunden").getAsLong()));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Auswertung nicht lesbar: " + p.getFileName());
            }
        }
        return l;
    }

    public String round(String id) throws IOException {
        Path p = dir.resolve(id + ".json");
        return id.matches("\\d{1,18}") && Files.exists(p) ? Files.readString(p) : null;
    }

    // ---- Zählen ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!plugin.timer.running() || plugin.extra.inside(p)) return;
        of(p).deaths++;
        event(Kind.TOD, e.deathMessage() == null ? Component.text(p.getName()) : e.deathMessage(), "item/SKELETON_SKULL", Component.text(p.getName()), plugin.teams.unit(p));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && Util.active(p)) of(p).taken += Math.min(e.getFinalDamage(), p.getHealth()) / 2; // /kill richtet rechnerisch unendlich viel an
        if (e instanceof EntityDamageByEntityEvent x) {
            Object src = x.getDamager() instanceof org.bukkit.entity.Projectile q ? (ProjectileSource) q.getShooter() : x.getDamager();
            if (src instanceof Player p && p != e.getEntity() && Util.active(p)) of(p).dealt += Math.min(e.getFinalDamage(), e.getEntity() instanceof org.bukkit.entity.LivingEntity l ? l.getHealth() : 0) / 2;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void kill(EntityDeathEvent e) {
        Player p = e.getEntity().getKiller();
        if (p != null && p != e.getEntity() && Util.active(p)) of(p).kills++;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mine(BlockBreakEvent e) { if (Util.active(e.getPlayer())) of(e.getPlayer()).broken++; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) { if (Util.active(e.getPlayer())) of(e.getPlayer()).placed++; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void eat(PlayerItemConsumeEvent e) { if (Util.active(e.getPlayer()) && e.getItem().getType().isEdible()) of(e.getPlayer()).eaten++; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void walk(PlayerMoveEvent e) {
        if ((e.getFrom().getBlockX() != e.getTo().getBlockX() || e.getFrom().getBlockZ() != e.getTo().getBlockZ()) && Util.active(e.getPlayer())) of(e.getPlayer()).walked++;
    }
}
