package de.challengeplugin.api;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Blueprint;
import de.challengeplugin.core.Category;
import de.challengeplugin.core.Lang;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.logging.Level;

/** Lädt alles aus plugins/ChallengePlugin/erweiterungen: *.jar (Java) und *.yml (ohne Programmieren). */
public final class Extensions {
    /** Steigt nur, wenn alte Erweiterungen nicht mehr laufen würden. */
    public static final int API = 1;

    public record Loaded(String id, String name, String version, String author, String file, int count, String error) {}

    private record Handle(ExtensionContext ctx, ChallengeExtension ext, URLClassLoader loader) {}

    private final ChallengePlugin plugin;
    private final List<Handle> handles = new ArrayList<>();
    private final List<Loaded> loaded = new ArrayList<>();

    public Extensions(ChallengePlugin plugin) { this.plugin = plugin; }

    public List<Loaded> all() { return List.copyOf(loaded); }

    public void load() {
        File dir = new File(plugin.getDataFolder(), "erweiterungen");
        if (!dir.exists()) {
            dir.mkdirs();
            // Endung ".beispiel", damit die Datei erst nach dem Umbenennen aktiv wird.
            try (var in = plugin.getResource("erweiterungen/beispiel.yml")) {
                if (in != null) Files.copy(in, dir.toPath().resolve("beispiel.yml.beispiel"));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Beispiel konnte nicht angelegt werden", e);
            }
        }
        File[] files = dir.listFiles(f -> f.isFile() && (f.getName().endsWith(".jar") || f.getName().endsWith(".yml")));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparing((File f) -> f.getName().endsWith(".yml")).thenComparing(File::getName));
        Set<String> ids = new HashSet<>();
        for (File f : files) {
            try {
                if (f.getName().endsWith(".jar")) jar(f, ids);
                else yaml(f, ids);
            } catch (Exception | LinkageError e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                loaded.add(new Loaded(f.getName(), f.getName(), "-", "-", f.getName(), 0, msg));
                plugin.getLogger().log(Level.SEVERE, "Erweiterung " + f.getName() + " konnte nicht geladen werden: " + msg, e instanceof IllegalArgumentException ? null : e);
            }
        }
        if (!loaded.isEmpty()) plugin.getLogger().info(loaded.stream().filter(l -> l.error == null).count() + " Erweiterung(en) geladen.");
    }

    public void unload() {
        for (Handle h : de.challengeplugin.core.Compat.reversed(handles)) {
            try {
                if (h.ext != null) h.ext.onUnload();
            } catch (Exception | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "Fehler beim Entladen von " + h.ctx.id(""), e);
            }
            h.ctx.undoAll();
            close(h.loader);
        }
        handles.clear();
        loaded.clear();
        Lang.clearExtensions();
    }

    private void close(URLClassLoader l) {
        try { if (l != null) l.close(); } catch (Exception e) { plugin.getLogger().log(Level.WARNING, "Jar konnte nicht geschlossen werden", e); }
    }

    private static String checkId(String id, Set<String> ids) {
        if (id == null || !id.matches("[a-z][a-z0-9]{1,30}")) throw new IllegalArgumentException("'id' fehlt oder ist ungültig (nur a-z und 0-9, Beispiel: meinpaket)");
        if (!ids.add(id)) throw new IllegalArgumentException("Die id '" + id + "' benutzt schon eine andere Erweiterung");
        return id;
    }

    private static void checkApi(ConfigurationSection y) {
        int api = y.getInt("api", 0);
        if (api != API) throw new IllegalArgumentException("'api: " + API + "' wird erwartet, gefunden: " + api);
    }

    private void jar(File f, Set<String> ids) throws Exception {
        URLClassLoader cl = new URLClassLoader(new URL[]{f.toURI().toURL()}, plugin.getClass().getClassLoader());
        ExtensionContext ctx = null;
        try {
            URL url = cl.findResource("erweiterung.yml");
            if (url == null) throw new IllegalArgumentException("Die Jar enthält keine erweiterung.yml");
            YamlConfiguration y = new YamlConfiguration();
            // Ohne Cache, sonst hält Java die Jar offen und Neuladen liest alte Inhalte.
            var con = url.openConnection();
            con.setUseCaches(false);
            try (var in = con.getInputStream()) { y.load(new InputStreamReader(in, StandardCharsets.UTF_8)); }
            checkApi(y);
            String id = checkId(y.getString("id"), ids), main = y.getString("main");
            if (main == null) throw new IllegalArgumentException("'main' fehlt in der erweiterung.yml");
            Object o = cl.loadClass(main).getDeclaredConstructor().newInstance();
            if (!(o instanceof ChallengeExtension ext)) throw new IllegalArgumentException(main + " implementiert ChallengeExtension nicht");
            ctx = new ExtensionContext(id);
            ext.onLoad(ctx);
            handles.add(new Handle(ctx, ext, cl));
            loaded.add(new Loaded(id, y.getString("name", id), y.getString("version", "1.0"), y.getString("autor", "-"), f.getName(), ctx.count(), null));
        } catch (Exception | LinkageError e) {
            if (ctx != null) ctx.undoAll();
            close(cl);
            throw e;
        }
    }

    private void yaml(File f, Set<String> ids) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(f);
        checkApi(y);
        String id = checkId(y.getString("id"), ids);
        ExtensionContext ctx = new ExtensionContext(id);
        try {
            ConfigurationSection list = y.getConfigurationSection("challenges");
            if (list == null) throw new IllegalArgumentException("Der Abschnitt 'challenges' fehlt");
            for (String key : list.getKeys(false)) {
                ConfigurationSection s = list.getConfigurationSection(key);
                if (s == null) throw new IllegalArgumentException("challenges." + key + " ist kein Abschnitt");
                try {
                    ctx.add(Blueprint.build(category(s.getString("kategorie", "SONSTIGE")), ctx.id(key), s));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("challenges." + key + ": " + e.getMessage());
                }
            }
            ConfigurationSection langs = y.getConfigurationSection("sprachen");
            if (langs != null) for (String l : langs.getKeys(false)) {
                Map<String, String> m = new HashMap<>();
                for (Map<?, ?> e : langs.getMapList(l)) m.put(String.valueOf(e.get("de")), String.valueOf(e.get("text")));
                ctx.translations(l, m);
            }
        } catch (Exception e) {
            ctx.undoAll();
            throw e;
        }
        handles.add(new Handle(ctx, null, null));
        loaded.add(new Loaded(id, y.getString("name", id), y.getString("version", "1.0"), y.getString("autor", "-"), f.getName(), ctx.count(), null));
    }

    private static Category category(String s) {
        try {
            Category c = Category.valueOf(s.toUpperCase());
            if (c != Category.ZIEL) return c;
        } catch (IllegalArgumentException ignored) {
            // Fällt unten in dieselbe Meldung.
        }
        throw new IllegalArgumentException("Unbekannte Kategorie: '" + s + "'");
    }
}
