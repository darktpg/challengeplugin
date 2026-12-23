package de.challengeplugin.core;

import com.google.gson.*;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Blueprint;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.event.entity.EntityDamageEvent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Vorlagen: Ziel, Challenges, Regeln und alle Einstellungen zusammen speichern, laden und als Code teilen. */
public final class Presets {
    private static final String HEAD = "CP1.";
    private static final int MAX_JSON = 512 * 1024;

    /** @param builtin mitgeliefert, lässt sich nicht löschen */
    public record Preset(String id, String name, String code, boolean builtin) {}

    private final ChallengePlugin plugin;
    private final List<Preset> builtin = new ArrayList<>();

    public Presets(ChallengePlugin plugin) {
        this.plugin = plugin;
        builtin("std_klassisch", "Klassisch: Enderdrache", "ziel_enderdrache", "tod_ende tod_zuschauer pausenschutz schadenslog herzen_tab", "");
        builtin("std_mobs", "All Mobs entspannt", "ziel_mobs", "pausenschutz herzen_tab cutclean timber keep_inventory sofort_respawn rucksack", "ziel_mobs.reihenfolge=1");
        builtin("std_battle", "Force Item Battle, 1 Stunde", "battle_item", "pausenschutz cutclean timber rucksack keep_inventory sofort_respawn", "battle_item.dauer=60 battle_item.joker=3");
        builtin("std_randomizer", "Randomizer-Chaos", "ziel_enderdrache", "rnd_bloecke rnd_rezepte rnd_mobdrops rnd_kisten pausenschutz tod_ende tod_zuschauer herzen_tab", "");
        builtin("std_hart", "Harte Runde", "ziel_enderdrache", "geteilte_herzen uhc boden_lava ampel amboss_regen tod_ende tod_zuschauer pausenschutz schadenslog", "amboss_regen.abstand=20");
    }

    private void builtin(String id, String name, String goal, String on, String settings) {
        JsonObject o = new JsonObject(), s = new JsonObject();
        o.addProperty("z", goal);
        JsonArray a = new JsonArray();
        for (String x : on.split(" ")) a.add(x);
        o.add("a", a);
        for (String x : settings.split(" ")) {
            if (x.isEmpty()) continue;
            String[] p = x.split("[.=]");
            if (!s.has(p[0])) s.add(p[0], new JsonObject());
            s.getAsJsonObject(p[0]).addProperty(p[1], Integer.parseInt(p[2]));
        }
        o.add("s", s);
        builtin.add(new Preset(id, name, encode(o), true));
    }

    // ---- Code ----

    private static String encode(JsonObject o) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DeflaterOutputStream d = new DeflaterOutputStream(b, new Deflater(9))) {
            d.write(o.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return HEAD + Base64.getUrlEncoder().withoutPadding().encodeToString(b.toByteArray());
    }

    private static JsonObject decode(String code) {
        String c = code.replaceAll("\\s", "");
        if (!c.startsWith(HEAD) || c.length() > 200_000) throw new IllegalArgumentException(Lang.t("Das ist kein gültiger Vorlagen-Code"));
        try (InflaterInputStream in = new InflaterInputStream(new java.io.ByteArrayInputStream(Base64.getUrlDecoder().decode(c.substring(HEAD.length()))))) {
            // Begrenzt lesen, damit ein präparierter Code den Speicher nicht füllt.
            byte[] b = in.readNBytes(MAX_JSON + 1);
            if (b.length > MAX_JSON) throw new IllegalArgumentException(Lang.t("Das ist kein gültiger Vorlagen-Code"));
            return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException(Lang.t("Das ist kein gültiger Vorlagen-Code"));
        }
    }

    // ---- Aufnehmen ----

    private static JsonArray array(Collection<String> l) {
        JsonArray a = new JsonArray();
        l.forEach(a::add);
        return a;
    }

    /** Der aktuelle Stand als Code; gespeichert werden nur Abweichungen vom Standard. */
    public String capture() {
        JsonObject o = new JsonObject(), settings = new JsonObject(), without = new JsonObject(), own = new JsonObject();
        List<Challenge> on = new ArrayList<>(plugin.challenges.all().stream().filter(c -> c.enabled() && !(c instanceof Goal)).toList());
        o.addProperty("z", plugin.challenges.goal().id);
        o.add("a", array(on.stream().map(c -> c.id).toList()));
        on.add(plugin.challenges.goal());
        for (Challenge c : on) {
            JsonObject s = new JsonObject();
            for (Setting x : c.settings) if (x.get() != x.def) s.addProperty(x.key, x.get());
            if (s.size() > 0) settings.add(c.id, s);
            if (!c.without().isEmpty()) without.add(c.id, array(c.without()));
            if (c.category == Category.EIGENE) {
                ConfigurationSection b = plugin.store.custom.getConfigurationSection("challenges." + c.id.substring(7));
                if (b != null) own.add(c.id.substring(7), new Gson().toJsonTree(b.getValues(false)));
            }
        }
        o.add("s", settings);
        if (without.size() > 0) o.add("o", without);
        if (own.size() > 0) o.add("e", own);
        List<String> items = plugin.store.settings.getStringList("gesperrte-items"), dmg = plugin.store.settings.getStringList("gesperrter-schaden");
        if (!items.isEmpty()) o.add("i", array(items));
        if (!dmg.isEmpty()) o.add("d", array(dmg));
        return encode(o);
    }

    // ---- Anwenden ----

    private static List<String> strings(JsonObject o, String k) {
        List<String> l = new ArrayList<>();
        if (o.has(k)) for (JsonElement e : o.getAsJsonArray(k)) l.add(e.getAsString());
        return l;
    }

    /** Stellt alles genau wie in der Vorlage ein. @return was dieser Server nicht kennt */
    public List<String> apply(String code) {
        try {
            return apply(decode(code));
        } catch (ClassCastException | NumberFormatException | UnsupportedOperationException | IllegalStateException e) {
            throw new IllegalArgumentException(Lang.t("Das ist kein gültiger Vorlagen-Code"));
        }
    }

    private List<String> apply(JsonObject o) {
        // Zuerst alles lesen und prüfen, danach erst ändern: Ein kaputter Code hinterlässt keinen halben Stand.
        List<String> on = strings(o, "a"), missing = new ArrayList<>();
        String goal = o.get("z") == null ? "" : o.get("z").getAsString();
        List<String> items = strings(o, "i").stream().filter(x -> Material.getMaterial(x) != null).toList();
        List<String> dmg = strings(o, "d").stream().filter(x -> Arrays.stream(EntityDamageEvent.DamageCause.values()).anyMatch(c -> c.name().equals(x))).toList();
        Map<String, Map<String, Integer>> settings = new HashMap<>();
        if (o.has("s")) for (var e : o.getAsJsonObject("s").entrySet()) {
            Map<String, Integer> m = new HashMap<>();
            for (var x : e.getValue().getAsJsonObject().entrySet()) m.put(x.getKey(), x.getValue().getAsInt());
            settings.put(e.getKey(), m);
        }
        Map<String, List<String>> without = new HashMap<>();
        if (o.has("o")) for (String k : o.getAsJsonObject("o").keySet()) without.put(k, strings(o.getAsJsonObject("o"), k));

        if (o.has("e")) for (var e : o.getAsJsonObject("e").entrySet()) {
            String id = e.getKey();
            if (!id.matches("[a-z0-9]{1,30}") || plugin.challenges.get("eigene_" + id) != null) continue;
            MemoryConfiguration s = new MemoryConfiguration();
            Map<?, ?> values = new Gson().fromJson(e.getValue(), Map.class);
            values.forEach((k, v) -> s.set(String.valueOf(k), whole(v)));
            // build() prüft alle Bausteine und wirft bei unbekannten.
            Challenge c = Blueprint.build(Category.EIGENE, "eigene_" + id, s);
            ConfigurationSection saved = plugin.store.custom.createSection("challenges." + id);
            s.getValues(false).forEach(saved::set);
            plugin.challenges.register(c);
        }

        Set<String> want = new LinkedHashSet<>(on);
        for (Challenge c : List.copyOf(plugin.challenges.all())) {
            boolean goalHit = c instanceof Goal && c.id.equals(goal);
            if (want.contains(c.id) || goalHit) {
                Map<String, Integer> s = settings.getOrDefault(c.id, Map.of());
                for (Setting x : c.settings) x.set(s.getOrDefault(x.key, x.def));
                c.without(List.copyOf(c.without()), false);
                if (without.containsKey(c.id)) c.without(without.get(c.id), true);
            }
            if (!(c instanceof Goal)) plugin.challenges.quiet(c, want.contains(c.id));
        }
        for (String id : want) if (plugin.challenges.get(id) == null) missing.add(id);
        if (plugin.challenges.get(goal) instanceof Goal g) plugin.challenges.select(g);
        else missing.add(goal);
        plugin.store.settings.set("gesperrte-items", items.isEmpty() ? null : items);
        plugin.store.settings.set("gesperrter-schaden", dmg.isEmpty() ? null : dmg);
        return missing;
    }

    /** Gson liest Zahlen als double; die Bausteine erwarten ganze Zahlen. */
    private static Object whole(Object v) {
        if (v instanceof Double d) return d.intValue();
        if (v instanceof List<?> l) return l.stream().map(Presets::whole).toList();
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> r = new LinkedHashMap<>();
            m.forEach((k, x) -> r.put(String.valueOf(k), whole(x)));
            return r;
        }
        return v;
    }

    // ---- Verwalten ----

    public List<Preset> all() {
        List<Preset> l = new ArrayList<>();
        ConfigurationSection s = plugin.store.custom.getConfigurationSection("vorlagen");
        if (s != null) for (String k : s.getKeys(false)) l.add(new Preset(k, s.getString(k + ".name", k), s.getString(k + ".code", ""), false));
        l.sort(Comparator.comparing(p -> p.name.toLowerCase(Locale.ROOT)));
        for (Preset p : builtin) l.add(new Preset(p.id, Lang.t(p.name), p.code, true));
        return l;
    }

    /** Sucht nach ID oder Name. */
    public Preset find(String key) { return all().stream().filter(p -> p.id.equals(key) || p.name.equalsIgnoreCase(key)).findFirst().orElse(null); }

    /** Speichert den Code unter einem Namen; gleicher Name überschreibt. */
    public Preset save(String name, String code) {
        String clean = name.replaceAll("[<>\\\\]", "").trim();
        if (clean.isEmpty()) throw new IllegalArgumentException(Lang.t("Die Vorlage braucht einen Namen"));
        if (clean.length() > 50) clean = clean.substring(0, 50);
        decode(code);
        Preset old = find(clean);
        String id = old != null && !old.builtin ? old.id : Long.toString(System.currentTimeMillis(), 36);
        plugin.store.custom.set("vorlagen." + id + ".name", clean);
        plugin.store.custom.set("vorlagen." + id + ".code", code.replaceAll("\\s", ""));
        return new Preset(id, clean, code, false);
    }

    public void delete(String id) { if (id.matches("[a-z0-9]{1,30}")) plugin.store.custom.set("vorlagen." + id, null); }

    public void load(Preset p) {
        List<String> missing = apply(p.code);
        Util.say("Vorlage geladen: <gold>{0}", p.name);
        if (!missing.isEmpty()) Util.say("<yellow>Auf diesem Server nicht verfügbar:</yellow> {0}", String.join(", ", missing));
    }
}
