package de.challengeplugin.core;

import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.logging.Level;

/**
 * Übersetzungen. Der deutsche Text ist zugleich der Schlüssel; fehlt eine Übersetzung, bleibt er stehen.
 * Reihenfolge: mitgelieferte Datei, dann Erweiterungen, dann sprachen/&lt;kürzel&gt;.yml im Plugin-Ordner.
 */
public final class Lang {
    private static final Map<String, String> TEXTS = new HashMap<>();
    private static final Map<String, Map<String, String>> EXTENSIONS = new HashMap<>();
    private static String current = "de";

    private Lang() {}

    public static String current() { return current; }

    public static String t(String s, Object... args) {
        String r = TEXTS.getOrDefault(s, s);
        for (int i = 0; i < args.length; i++) {
            String v = args[i] instanceof Component c ? Util.serialize(c) : String.valueOf(args[i]);
            r = r.replace("{" + i + "}", v);
        }
        return r;
    }

    public static void addExtension(String lang, Map<String, String> texts) {
        EXTENSIONS.computeIfAbsent(lang, k -> new HashMap<>()).putAll(texts);
        if (lang.equals(current)) texts.forEach(TEXTS::putIfAbsent);
    }

    public static void clearExtensions() { EXTENSIONS.clear(); }

    /** @return false, wenn es zu dem Kürzel keine Datei gibt */
    public static boolean load(JavaPlugin plugin, String lang) {
        if (!lang.matches("[a-zA-Z_-]{2,10}")) return false;
        Map<String, String> m = new HashMap<>();
        boolean found = lang.equals("de");
        try (var in = plugin.getResource("sprachen/" + lang + ".yml")) {
            if (in != null) {
                found = true;
                YamlConfiguration y = yaml();
                y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                copy(y, m);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Sprachdatei " + lang + " ist fehlerhaft", e);
        }
        m.putAll(EXTENSIONS.getOrDefault(lang, Map.of()));
        File f = new File(plugin.getDataFolder(), "sprachen/" + lang + ".yml");
        if (f.exists()) {
            found = true;
            try {
                YamlConfiguration y = yaml();
                y.load(f);
                copy(y, m);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Sprachdatei " + f + " ist fehlerhaft", e);
            }
        }
        if (!found) return false;
        TEXTS.clear();
        TEXTS.putAll(m);
        current = lang;
        return true;
    }

    /** Legt sprachen/vorlage.yml mit allen deutschen Texten an. */
    public static void writeTemplate(JavaPlugin plugin, Collection<String> extra) {
        try (var in = plugin.getResource("sprachen/en.yml")) {
            YamlConfiguration out = yaml();
            TreeSet<String> keys = new TreeSet<>(extra);
            if (in != null) keys.addAll(keysOf(in));
            for (String k : keys) if (!k.isBlank()) out.set(k, k);
            out.options().setHeader(List.of("Vorlage: als <kürzel>.yml kopieren, z. B. fr.yml, und nur die rechte Seite übersetzen.",
                    "Platzhalter wie {0} und Farben wie <red> stehen lassen. Fehlende Zeilen bleiben deutsch.",
                    "Template: copy to <code>.yml, e.g. fr.yml, and translate only the right-hand side."));
            out.save(new File(plugin.getDataFolder(), "sprachen/vorlage.yml"));
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Sprachvorlage konnte nicht geschrieben werden", e);
        }
    }

    private static Set<String> keysOf(java.io.InputStream in) throws IOException, org.bukkit.configuration.InvalidConfigurationException {
        YamlConfiguration y = yaml();
        y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        return y.getKeys(false);
    }

    private static YamlConfiguration yaml() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator('\u0000').width(10_000);
        return y;
    }

    private static void copy(YamlConfiguration y, Map<String, String> to) {
        for (String k : y.getKeys(false)) if (y.isString(k)) to.put(k, y.getString(k));
    }
}
