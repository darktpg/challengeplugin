package de.challengeplugin.web;

import com.google.gson.*;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.*;
import de.challengeplugin.core.*;
import de.challengeplugin.web.WebServer.HttpError;
import de.challengeplugin.world.Generators;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

/** Die JSON-Schnittstelle. get/post laufen auf dem Hauptthread, live kommt aus einem Schnappschuss. */
final class Api {
    private final ChallengePlugin plugin;
    private final WebServer web;
    private volatile Map<String, Object> live = Map.of();
    private volatile Map<String, String> overlays = Map.of();
    private volatile long lastUse;
    private final de.challengeplugin.api.Packages packages;

    Api(ChallengePlugin plugin, WebServer web) {
        this.plugin = plugin;
        this.web = web;
        this.packages = new de.challengeplugin.api.Packages(plugin);
        loadOverlays();
    }

    // ---- Livedaten ----

    /** Alle halbe Sekunde, aber nur wenn gerade jemand zuschaut. */
    void refresh() { if (System.currentTimeMillis() - lastUse < 10_000) live = snapshot(); }

    private Map<String, Object> live() {
        boolean cold = live.isEmpty() || System.currentTimeMillis() - lastUse > 10_000;
        lastUse = System.currentTimeMillis();
        return cold ? live = web.sync(this::snapshot) : live;
    }

    private Map<String, Object> entry(Goal.Entry e) { return e == null ? null : Map.of("name", web.assets.text(e.name()), "bild", e.image()); }

    private Map<String, Object> snapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        GameTimer t = plugin.timer;
        m.put("timer", Map.of("sekunden", t.seconds(), "text", Util.time(t.seconds()), "laeuft", t.started(), "aktiv", t.running(), "runter", t.down(), "gesamt", t.total()));
        Goal g = plugin.challenges.goal();
        List<Map<String, Object>> units = new ArrayList<>();
        if (g.view != null) for (String u : g.units.get()) {
            Goal.View v = g.view.apply(u);
            Map<String, Object> x = new LinkedHashMap<>();
            Teams.Color c = Arrays.stream(Teams.Color.values()).filter(k -> k.name().equals(u)).findFirst().orElse(null);
            x.put("id", u);
            x.put("name", u.equals("alle") ? Lang.t("Alle gemeinsam") : web.assets.text(plugin.teams.name(u)));
            x.put("farbe", c == null ? null : c.color.asHexString());
            x.put("fertig", v.done());
            x.put("gesamt", v.total());
            x.put("punkte", v.points());
            x.put("joker", v.jokers());
            x.put("aktuell", entry(v.current()));
            x.put("fest", v.fixed());
            x.put("zuletzt", v.recent().stream().map(this::entry).toList());
            x.put("offen", v.open().stream().map(this::entry).toList());
            x.put("alle", v.all().stream().map(e -> Map.of("name", web.assets.text(e.name()), "bild", e.image(), "ok", !e.who().isEmpty())).toList());
            units.add(x);
        }
        units.sort(Comparator.comparingInt((Map<String, Object> x) -> (int) x.get("punkte")).reversed());
        m.put("ziel", Map.of("id", g.id, "name", g.name(), "bild", "item/" + g.icon.name(), "stand", units));
        m.put("aktiv", plugin.challenges.all().stream().filter(c -> c.enabled() && !(c instanceof Goal) && !c.category.isRule())
                .map(c -> Map.of("id", c.id, "name", c.name(), "bild", "item/" + c.icon.name())).toList());
        m.put("ereignisse", plugin.stats.recent());
        m.put("tode", plugin.stats.deaths().entrySet().stream().map(e -> Map.of("id", e.getKey().toString(), "name", plugin.stats.name(e.getKey()), "zahl", e.getValue())).toList());
        Map<String, String> assigned = new HashMap<>();
        ConfigurationSection ts = plugin.store.state.getConfigurationSection("teams");
        if (ts != null) for (String id : ts.getKeys(false)) assigned.put(id, ts.getString(id));
        m.put("teams", assigned);
        List<Map<String, Object>> players = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Teams.Color c = plugin.teams.of(p.getUniqueId());
            var max = p.getAttribute(Compat.MAX_HEALTH);
            players.add(Map.of("id", p.getUniqueId().toString(), "name", p.getName(), "leben", Math.ceil(p.getHealth()) / 2, "max", max == null ? 10 : max.getValue() / 2, "hunger", p.getFoodLevel() / 2.0,
                    "team", c == null ? "" : c.name(), "einheit", plugin.teams.unit(p), "zuschauer", p.getGameMode() == GameMode.SPECTATOR));
        }
        m.put("spieler", players);
        return m;
    }

    // ---- OBS-Quellen ----

    private void loadOverlays() {
        ConfigurationSection s = plugin.store.custom.getConfigurationSection("overlays");
        Map<String, String> m = new LinkedHashMap<>();
        if (s != null) for (String k : s.getKeys(false)) m.put(k, s.getString(k));
        overlays = Map.copyOf(m);
    }

    /** Öffentlich lesbar, aber nur mit dem nicht erratbaren Schlüssel aus der Adresse. */
    Object overlay(String key) {
        String s = overlays.get(key);
        if (s == null) throw new HttpError(404, "Diese Quelle gibt es nicht");
        return Map.of("design", JsonParser.parseString(s), "live", live(), "sprache", Lang.current());
    }

    // ---- Lesen ----

    static void need(Auth.Session me, String right) {
        // Ein übergeordnetes Recht schließt die darunter ein: "manage.rules" gilt auch für "manage.rules.anzeigen".
        for (String x = right; x.contains("."); x = x.substring(0, x.lastIndexOf('.'))) if (me.rights().contains(x)) return;
        throw new HttpError(403, Lang.t("Dafür fehlt dir das Recht {0}", "challenges." + right));
    }

    Object get(String route, Auth.Session me) throws IOException {
        if (route.equals("alles")) {
            @SuppressWarnings("unchecked") Map<String, Object> all = (Map<String, Object>) web.sync(this::everything);
            all.put("rechte", me.rights());
            return all;
        }
        if (route.startsWith("runden/")) {
            String s = plugin.stats.round(route.substring(7));
            if (s == null) throw new HttpError(404, "Diese Runde gibt es nicht");
            return s;
        }
        if (route.startsWith("optionen/")) return web.sync(() -> {
                Challenge c = plugin.challenges.get(route.substring(9));
                if (c == null || c.options == null) throw new HttpError(404, "Hier gibt es nichts auszuwählen");
                return c.options.get().stream().map(o -> Map.of("key", o.key(), "name", web.assets.text(o.entry().name()), "bild", o.entry().image(), "ohne", c.without().contains(o.key()))).toList();
            });
        return switch (route) {
            case "live" -> live();
            case "runden" -> plugin.stats.rounds();
            case "runde" -> web.sync(() -> plugin.stats.current(plugin.timer.started() ? "laeuft" : "pausiert", ""));
            case "vorlagen" -> web.sync(() -> plugin.presets.all().stream().map(p -> Map.of("id", p.id(), "name", p.name(), "code", p.code(), "fest", p.builtin())).toList());
            case "pakete" -> {
                List<de.challengeplugin.api.Packages.Entry> list;
                try { list = packages.list(); } catch (IOException e) { throw new HttpError(502, Lang.t("Laden fehlgeschlagen: {0}", e.getMessage())); }
                Map<String, String> installed = web.sync(() -> { Map<String, String> m = new HashMap<>(); plugin.extensions.all().forEach(e -> m.put(e.id(), e.version())); return m; });
                yield list.stream().map(p -> Map.of("id", p.id(), "name", p.name(), "text", p.text(), "autor", p.author(), "version", p.version(), "datei", p.file(), "seite", p.page(), "installiert", installed.getOrDefault(p.id(), ""))).toList();
            }
            case "quellen" -> {
                List<Map<String, Object>> l = new ArrayList<>();
                overlays.forEach((k, v) -> l.add(Map.of("schluessel", k, "design", JsonParser.parseString(v), "url", web.base() + "/obs/" + k)));
                yield l;
            }
            case "eintraege" -> web.sync(() -> plugin.challenges.goal().entries.get().stream().map(e -> Map.of("name", web.assets.text(e.name()), "bild", e.image(),
                    "wer", e.who().stream().map(web.assets::text).toList(), "aktuell", e.current())).toList());
            case "items" -> web.sync(() -> {
                Set<String> no = new HashSet<>(plugin.store.settings.getStringList("gesperrte-items"));
                return Arrays.stream(Material.values()).filter(m -> !m.isLegacy() && m.isItem() && !m.isAir())
                        .map(m -> Map.of("id", m.name(), "name", web.assets.text(net.kyori.adventure.text.Component.translatable(m)), "gesperrt", no.contains(m.name()))).toList();
            });
            default -> throw new HttpError(404, "Nicht gefunden");
        };
    }

    private Map<String, Object> challenge(Challenge c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.id);
        m.put("name", c.name());
        m.put("text", c.desc());
        m.put("bild", "item/" + (c.icon.isItem() ? c.icon : Material.PAPER).name());
        m.put("an", c.enabled());
        m.put("ausloesbar", c.trigger != null);
        m.put("optionen", c.options != null);
        m.put("ohne", c.options == null ? 0 : c.without().size());
        m.put("einstellungen", c.settings.stream().map(s -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("key", s.key);
            x.put("name", s.label());
            x.put("wert", s.get());
            x.put("standard", s.def);
            x.put("min", s.min);
            x.put("max", s.max);
            x.put("schritt", s.step);
            x.put("einheit", Lang.t(s.unit));
            x.put("auswahl", s.choices == null ? null : Arrays.stream(s.choices).map(o -> Lang.t(o)).toList());
            return x;
        }).toList());
        return m;
    }

    private Object everything() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sprache", Lang.current());
        m.put("sprachen", languages());
        List<Object> cats = new ArrayList<>();
        for (Category c : Category.values()) if (c != Category.ZIEL)
            cats.add(Map.of("id", c.name(), "name", Lang.t(c.title), "text", Lang.t(c.desc), "bild", "item/" + c.icon.name(), "regel", c.isRule(), "challenges", plugin.challenges.in(c).stream().map(this::challenge).toList()));
        m.put("kategorien", cats);
        List<Object> goals = new ArrayList<>();
        for (Goal.Group g : Goal.Group.values()) goals.add(Map.of("id", g.name(), "name", Lang.t(g.title), "bild", "item/" + g.icon.name(), "ziele", plugin.challenges.goals(g).stream().map(this::challenge).toList()));
        m.put("ziele", goals);
        m.put("welten", Generators.all().stream().map(g -> Map.of("id", g.id(), "name", Lang.t(g.name()), "text", Lang.t(g.desc()), "bild", "item/" + g.icon().name())).toList());
        m.put("teams", Arrays.stream(Teams.Color.values()).map(c -> Map.of("id", c.name(), "name", Lang.t(c.title), "farbe", c.color.asHexString())).toList());
        List<String> off = plugin.store.settings.getStringList("gesperrter-schaden");
        m.put("schadensarten", Goals.deathNames().entrySet().stream().map(e -> Map.of("id", e.getKey().name(), "name", Lang.t(e.getValue()), "aus", off.contains(e.getKey().name()))).toList());
        m.put("ausloeser", Triggers.all().stream().map(t -> Map.of("id", t.id(), "name", Lang.t(t.name()), "bild", "item/" + t.icon().name(), "menge", t.every())).toList());
        m.put("aktionen", Actions.all().stream().map(a -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", a.id());
            x.put("name", Lang.t(a.name()));
            x.put("bild", "item/" + a.icon().name());
            x.put("einheit", a.unit() == null ? null : Lang.t(a.unit()));
            x.put("wert", a.def());
            return x;
        }).toList());
        m.put("erweiterungen", extensions());
        var c = plugin.getConfig();
        m.put("timer", Map.of("anzeige", plugin.store.settings.getInt("timer.anzeige", 0), "farbeLaufend", c.getString("timer.farbe-laufend", ""), "farbePausiert", c.getString("timer.farbe-pausiert", ""),
                "textPausiert", c.getString("timer.text-pausiert", ""), "bossbar", c.getString("timer.bossbar-farbe", "YELLOW")));
        m.put("version", plugin.getPluginMeta().getVersion());
        return m;
    }

    private List<String> languages() {
        Set<String> l = new TreeSet<>(List.of("de", "en"));
        String[] f = new java.io.File(plugin.getDataFolder(), "sprachen").list();
        if (f != null) for (String s : f) if (s.matches("[a-zA-Z_-]{2,10}\\.yml") && !s.equals("vorlage.yml")) l.add(s.substring(0, s.length() - 4));
        return List.copyOf(l);
    }

    private List<Object> extensions() {
        List<Object> l = new ArrayList<>();
        for (var e : plugin.extensions.all()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", e.id());
            x.put("name", e.name());
            x.put("version", e.version());
            x.put("autor", e.author());
            x.put("datei", e.file());
            x.put("inhalte", e.count());
            x.put("fehler", e.error());
            l.add(x);
        }
        return l;
    }

    // ---- Schreiben ----

    private static JsonElement need(JsonObject b, String k) {
        JsonElement e = b.get(k);
        if (e == null || e.isJsonNull()) throw new HttpError(400, "Angabe fehlt: " + k);
        return e;
    }

    private static String str(JsonObject b, String k) { return need(b, k).getAsString(); }

    private Challenge find(JsonObject b) {
        Challenge c = plugin.challenges.get(str(b, "id"));
        if (c == null) throw new HttpError(404, "Diese Challenge gibt es nicht");
        return c;
    }

    /** Welches Recht eine Änderung braucht. */
    private String right(String route, JsonObject b) {
        return switch (route) {
            case "challenge", "einstellung", "ohne", "standard" -> Perm.of(find(b));
            case "alleaus", "zufall" -> "manage.challenges";
            case "ausloesen" -> "manage.trigger";
            case "skip" -> "manage.skip";
            case "timer" -> str(b, "aktion").equals("reset") ? "manage.round" : "manage.timer";
            case "team", "teams" -> "manage.teams";
            case "item", "itemsfrei", "schaden" -> "manage.items";
            case "welt" -> "manage.worlds";
            case "weltreset" -> "manage.worldreset";
            case "eigene", "eigeneweg" -> "manage.custom";
            case "sprache", "timerfarben", "neuladen" -> "manage.config";
            case "erweiterungweg" -> "manage.extensions";
            case "quelleweg" -> "manage.overlays";
            case "vorlagespeichern", "vorlageladen", "vorlageweg" -> "manage.presets";
            case "link" -> null;
            default -> throw new HttpError(404, "Nicht gefunden");
        };
    }

    Object post(String route, JsonObject b, Auth.Session me) {
        if (route.equals("quelle")) {
            need(me, "manage.overlays");
            return saveOverlay(b);
        }
        Object r = web.sync(() -> {
            String right = right(route, b);
            if (right == null) return Map.of("url", web.loginLink(me));
            need(me, right);
            return write(route, b);
        });
        lastUse = 0;
        return r;
    }

    private Object write(String route, JsonObject b) throws Exception {
        var set = plugin.store.settings;
        switch (route) {
            case "challenge" -> plugin.challenges.set(find(b), need(b, "an").getAsBoolean());
            case "einstellung" -> {
                Challenge c = find(b);
                Setting s = c.settings.stream().filter(x -> x.key.equals(str(b, "key"))).findFirst().orElseThrow(() -> new HttpError(404, "Diese Einstellung gibt es nicht"));
                s.set(need(b, "wert").getAsInt());
                return Map.of("wert", s.get());
            }
            case "ohne" -> {
                Challenge c = find(b);
                if (c.options == null) throw new HttpError(400, "Hier gibt es nichts auszuwählen");
                Set<String> known = new HashSet<>();
                c.options.get().forEach(o -> known.add(o.key()));
                List<String> keys = new ArrayList<>();
                need(b, "keys").getAsJsonArray().forEach(e -> { if (known.contains(e.getAsString())) keys.add(e.getAsString()); });
                c.without(keys, need(b, "ohne").getAsBoolean());
            }
            case "standard" -> find(b).settings.forEach(s -> s.set(s.def));
            case "ausloesen" -> {
                Challenge c = find(b);
                if (c.trigger == null || !c.enabled() || !plugin.timer.running()) throw new HttpError(409, Lang.t("Dafür muss die Challenge an sein, der Timer laufen und jemand online sein"));
                c.trigger.run();
            }
            case "alleaus" -> plugin.challenges.allOff();
            case "zufall" -> plugin.challenges.random(Compat.clamp(need(b, "anzahl").getAsInt(), 1, 10));
            case "skip" -> {
                Goal g = plugin.challenges.goal();
                if (g.skip == null || !plugin.timer.running()) throw new HttpError(409, Lang.t("Hier gibt es gerade nichts zu überspringen."));
                g.skip.run();
            }
            case "timer" -> timer(b);
            case "team" -> {
                String t = str(b, "team");
                plugin.teams.set(UUID.fromString(str(b, "spieler")), t.isEmpty() ? null : Teams.Color.valueOf(t));
            }
            case "teams" -> { if (need(b, "anzahl").getAsInt() == 0) plugin.store.state.set("teams", null); else plugin.teams.shuffle(Compat.clamp(need(b, "anzahl").getAsInt(), 2, 8)); }
            case "item" -> flip("gesperrte-items", Material.valueOf(str(b, "id")).name(), need(b, "an").getAsBoolean());
            case "itemsfrei" -> set.set("gesperrte-items", null);
            case "schaden" -> flip("gesperrter-schaden", org.bukkit.event.entity.EntityDamageEvent.DamageCause.valueOf(str(b, "id")).name(), need(b, "an").getAsBoolean());
            case "welt" -> {
                if (str(b, "id").equals("haupt")) plugin.worlds.home();
                else {
                    Generators.Type g = Generators.get(str(b, "id"));
                    if (g == null) throw new HttpError(404, Lang.t("<red>Diese Welt gibt es nicht.").replace("<red>", ""));
                    plugin.worlds.create(g);
                }
            }
            case "weltreset" -> {
                if (!str(b, "bestaetigung").equals("LÖSCHEN")) throw new HttpError(400, "Bestätigung fehlt");
                // Erst antworten, dann neu starten.
                Util.later(20, () -> plugin.worlds.reset());
            }
            case "eigene" -> {
                List<String> tr = new ArrayList<>();
                b.getAsJsonArray("ausloeser").forEach(e -> tr.add(e.getAsString()));
                List<Map<String, Object>> ac = new ArrayList<>();
                b.getAsJsonArray("aktionen").forEach(e -> {
                    JsonObject o = e.getAsJsonObject();
                    ac.add(new LinkedHashMap<>(Map.of("typ", str(o, "typ"), "wert", need(o, "wert").getAsInt(), "ziel", str(o, "ziel"))));
                });
                return Map.of("id", Blueprint.create(str(b, "name"), tr, ac, need(b, "menge").getAsInt(), need(b, "chance").getAsInt()).id);
            }
            case "eigeneweg" -> {
                Challenge c = find(b);
                if (c.category != Category.EIGENE) throw new HttpError(400, "Nur eigene Challenges lassen sich löschen");
                Blueprint.delete(c);
            }
            case "sprache" -> {
                if (!Lang.load(plugin, str(b, "id"))) throw new HttpError(404, Lang.t("Diese Sprache gibt es nicht."));
                set.set("sprache", Lang.current());
            }
            case "timerfarben" -> {
                var c = plugin.getConfig();
                c.set("timer.farbe-laufend", str(b, "farbeLaufend"));
                c.set("timer.farbe-pausiert", str(b, "farbePausiert"));
                c.set("timer.text-pausiert", str(b, "textPausiert"));
                c.set("timer.bossbar-farbe", str(b, "bossbar"));
                plugin.saveConfig();
                plugin.timer.loadColors();
            }
            case "neuladen" -> plugin.reload();
            case "erweiterungweg" -> {
                Path f = extensionFile(str(b, "datei"));
                // Unter Windows ist eine geladene Jar gesperrt, darum zuerst entladen.
                plugin.extensions.unload();
                try { Files.deleteIfExists(f); } finally { plugin.reload(); }
            }
            case "quelleweg" -> {
                plugin.store.custom.set("overlays." + key(str(b, "schluessel")), null);
                loadOverlays();
            }
            case "vorlagespeichern" -> {
                Presets.Preset p = plugin.presets.save(str(b, "name"), b.has("code") && !b.get("code").getAsString().isBlank() ? str(b, "code") : plugin.presets.capture());
                return Map.of("id", p.id(), "code", p.code());
            }
            case "vorlageladen" -> {
                Presets.Preset p = b.has("code") ? new Presets.Preset("", Lang.t("Geteilte Vorlage"), str(b, "code"), false) : plugin.presets.find(str(b, "id"));
                if (p == null) throw new HttpError(404, Lang.t("Diese Vorlage gibt es nicht"));
                plugin.presets.load(p);
            }
            case "vorlageweg" -> plugin.presets.delete(str(b, "id"));
            default -> throw new HttpError(404, "Nicht gefunden");
        }
        return Map.of("ok", true);
    }

    private void timer(JsonObject b) {
        GameTimer t = plugin.timer;
        switch (str(b, "aktion")) {
            case "start" -> t.start();
            case "pause" -> t.pause();
            case "reset" -> plugin.game.reset();
            case "zeit" -> t.set(Compat.clamp(need(b, "sekunden").getAsLong(), 0, 100L * 86400));
            case "richtung" -> t.direction(need(b, "runter").getAsBoolean());
            case "anzeige" -> plugin.store.settings.set("timer.anzeige", Compat.clamp(need(b, "wert").getAsInt(), 0, 2));
            default -> throw new HttpError(400, "Unbekannte Aktion");
        }
    }

    private void flip(String key, String value, boolean on) {
        Set<String> l = new LinkedHashSet<>(plugin.store.settings.getStringList(key));
        if (on ? l.add(value) : l.remove(value)) plugin.store.settings.set(key, List.copyOf(l));
    }

    private static String key(String s) {
        if (!s.matches("[A-Za-z0-9_-]{20,60}")) throw new HttpError(400, "Ungültiger Schlüssel");
        return s;
    }

    private Object saveOverlay(JsonObject b) {
        String design = b.getAsJsonObject("design").toString();
        if (design.length() > 200_000) throw new HttpError(413, "Das Design ist zu groß");
        String k = b.has("schluessel") && !b.get("schluessel").isJsonNull() ? key(str(b, "schluessel")) : web.auth.token();
        return web.sync(() -> {
            plugin.store.custom.set("overlays." + k, design);
            loadOverlays();
            return Map.of("schluessel", k, "url", web.base() + "/obs/" + k);
        });
    }

    private Path extensionFile(String name) {
        if (!name.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,60}\\.(jar|yml)")) throw new HttpError(400, "Der Dateiname darf nur Buchstaben, Zahlen, Punkt, _ und - enthalten und muss auf .jar oder .yml enden");
        return plugin.getDataFolder().toPath().resolve("erweiterungen").resolve(name);
    }

    /** Läuft im Web-Thread, damit der Download den Server nicht anhält. */
    Object installPackage(String id) throws IOException {
        de.challengeplugin.api.Packages.Entry e;
        byte[] data;
        try {
            e = packages.find(id);
            if (e == null) throw new HttpError(404, Lang.t("Dieses Paket steht nicht in der Liste"));
            data = packages.download(e);
        } catch (IOException x) {
            throw new HttpError(502, Lang.t("Laden fehlgeschlagen: {0}", x.getMessage()));
        }
        return uploadExtension(e.file(), data);
    }

    Object uploadExtension(String name, byte[] data) throws IOException {
        Path f = extensionFile(name);
        Files.createDirectories(f.getParent());
        Path tmp = Files.createTempFile(f.getParent(), "neu", ".tmp");
        Files.write(tmp, data);
        try {
            return web.sync(() -> {
                plugin.extensions.unload();
                try { Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING); } finally { plugin.reload(); }
                return Map.of("erweiterungen", extensions());
            });
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
