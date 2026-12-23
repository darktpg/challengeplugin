package de.challengeplugin.web;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.Compat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Bilder und Namen für Web und OBS. Die Spielgrafiken gehören Mojang und liegen nicht im Plugin;
 * sie werden bei Bedarf einmal geladen und danach aus dem Ordner "bilder" bedient.
 * Eigene Dateien dort (z. B. bilder/mob/ZOMBIE.png) haben Vorrang.
 */
final class Assets {
    private static final String VERSION = "1.21.11";
    private static final String TEXTURES = "https://assets.mcasset.cloud/" + VERSION + "/assets/minecraft/";
    private static final String ICONS = "https://mc.nerothe.com/img/" + VERSION + "/minecraft_";
    private static final int MAX = 4 * 1024 * 1024;

    private record Face(String path, int x, int y, int w, int h) {}

    private final ChallengePlugin plugin;
    private final Path dir;
    private final boolean online;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private final Map<String, Face> faces = new HashMap<>();
    /** Fehlgeschlagene Downloads erst nach einer Weile erneut versuchen. */
    private final Map<String, Long> failed = new ConcurrentHashMap<>();
    private final Map<String, Object> locks = new ConcurrentHashMap<>();
    private volatile Map<String, String> names = Map.of();
    private volatile String namesLang = "";

    Assets(ChallengePlugin plugin) {
        this.plugin = plugin;
        this.dir = plugin.getDataFolder().toPath().resolve("bilder");
        this.online = plugin.getConfig().getBoolean("web.bilder-laden", true);
        try (var r = new BufferedReader(new InputStreamReader(plugin.getResource("mobgesichter.txt"), StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] s = l.trim().split(" ");
                if (s.length == 6) faces.put(s[0], new Face(s[1], Integer.parseInt(s[2]), Integer.parseInt(s[3]), Integer.parseInt(s[4]), Integer.parseInt(s[5])));
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Mob-Porträts nicht lesbar", e);
        }
    }

    /** Läuft in einem Web-Thread. kind: item, mob oder eigene. */
    byte[] image(String kind, String name) throws IOException {
        Path file = dir.resolve(kind).resolve(name + (kind.equals("eigene") ? "" : ".png"));
        if (Files.exists(file)) return Files.readAllBytes(file);
        String key = kind + "/" + name;
        if (kind.equals("eigene") || !online || failed.getOrDefault(key, 0L) > System.currentTimeMillis()) return null;
        synchronized (locks.computeIfAbsent(key, k -> new Object())) {
            if (Files.exists(file)) return Files.readAllBytes(file);
            byte[] data = kind.equals("mob") ? mob(name) : item(name.toLowerCase());
            if (data == null || data.length < 8 || data[1] != 'P' || data[2] != 'N' || data[3] != 'G') {
                failed.put(key, System.currentTimeMillis() + 600_000);
                return null;
            }
            write(file, data);
            return data;
        }
    }

    /** Fertiges Icon, sonst die flache Textur, sonst die des Grundmaterials (etwa Bretter für Stufen). */
    private byte[] item(String n) {
        List<String> l = new ArrayList<>(List.of(ICONS + n + ".png", TEXTURES + "textures/item/" + n + ".png", TEXTURES + "textures/block/" + n + ".png"));
        String base = n.replaceFirst("_(slab|stairs|fence_gate|fence|button|pressure_plate|wall|carpet|wood|hyphae)$", "");
        if (!base.equals(n)) for (String b : List.of(base + "_planks", base, base + "s", base + "_wool", base + "_log", base + "_stem")) l.add(TEXTURES + "textures/block/" + b + ".png");
        // Items, die erst nach der festen Bildversion dazukamen.
        l.add(ICONS.replace(VERSION, org.bukkit.Bukkit.getMinecraftVersion()) + n + ".png");
        for (String url : l) {
            byte[] b = get(url);
            if (b != null) return b;
        }
        return null;
    }

    private byte[] mob(String name) throws IOException {
        Face f = faces.get(name);
        if (f != null) {
            byte[] tex = get(TEXTURES + "textures/entity/" + f.path + ".png");
            BufferedImage src = tex == null ? null : ImageIO.read(new ByteArrayInputStream(tex));
            if (src != null && f.x + f.w <= src.getWidth() && f.y + f.h <= src.getHeight()) {
                int k = Math.max(1, 256 / Math.max(f.w, f.h));
                BufferedImage out = new BufferedImage(f.w * k, f.h * k, BufferedImage.TYPE_INT_ARGB);
                for (int x = 0; x < out.getWidth(); x++) for (int y = 0; y < out.getHeight(); y++) out.setRGB(x, y, src.getRGB(f.x + x / k, f.y + y / k));
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                ImageIO.write(out, "png", b);
                return b.toByteArray();
            }
        }
        return item(name.toLowerCase() + "_spawn_egg");
    }

    private static void write(Path file, byte[] data) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(), "neu", ".tmp");
        Files.write(tmp, data);
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private byte[] get(String url) {
        try {
            HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = r.body()) {
                byte[] b = in.readNBytes(MAX + 1);
                return r.statusCode() == 200 && b.length <= MAX ? b : null;
            }
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** Speichert ein hochgeladenes Bild; der Typ wird am Inhalt erkannt, nicht am Namen. */
    String upload(byte[] b, String id) throws IOException {
        String ext = b.length > 12 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G' ? "png" : b.length > 12 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 ? "jpg"
                : b.length > 12 && (b[0] == 'I' && b[1] == 'D' && b[2] == '3' || (b[0] & 0xff) == 0xff && (b[1] & 0xe0) == 0xe0) ? "mp3"
                : b.length > 12 && b[0] == 'O' && b[1] == 'g' && b[2] == 'g' ? "ogg" : b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'A' ? "wav"
                : b.length > 12 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' ? "gif" : b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'E' ? "webp" : null;
        if (ext == null) throw new IllegalArgumentException("Erlaubt sind PNG, JPG, GIF und WebP sowie MP3, OGG und WAV");
        write(dir.resolve("eigene").resolve(id + "." + ext), b);
        return "eigene/" + id + "." + ext;
    }

    /** Lädt die Übersetzungen der Spielnamen passend zur Plugin-Sprache. */
    void loadNames(String lang) {
        if (lang.equals(namesLang)) return;
        String file = switch (lang) { case "de" -> "de_de"; case "en" -> "en_us"; default -> lang + "_" + lang; };
        Path p = dir.resolve("namen-" + file + ".json");
        try {
            if (!Files.exists(p) && online) {
                byte[] b = get(TEXTURES + "lang/" + file + ".json");
                if (b != null) write(p, b);
            }
            names = Files.exists(p) ? new Gson().fromJson(Files.readString(p), new TypeToken<Map<String, String>>() {}.getType()) : Map.of();
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Spielnamen konnten nicht geladen werden", e);
            names = Map.of();
        }
        namesLang = lang;
    }

    /** Reiner Text eines Components, mit aufgelösten Spielnamen. */
    String text(Component c) {
        StringBuilder b = new StringBuilder();
        append(c, b);
        return b.toString();
    }

    private void append(Component c, StringBuilder b) {
        if (c instanceof TextComponent t) b.append(t.content());
        else if (c instanceof TranslatableComponent t) {
            String s = names.get(t.key());
            if (s == null) {
                // Ohne Namensdatei: aus "item.minecraft.iron_sword" wird "Iron sword".
                String k = t.key().substring(t.key().lastIndexOf('.') + 1).replace('_', ' ');
                s = k.isEmpty() ? k : Character.toUpperCase(k.charAt(0)) + k.substring(1);
            }
            var args = Compat.arguments(t);
            for (int i = 0; i < args.size(); i++) {
                String a = text(args.get(i));
                s = s.replace("%" + (i + 1) + "$s", a).replaceFirst("%s", java.util.regex.Matcher.quoteReplacement(a));
            }
            b.append(s);
        }
        c.children().forEach(x -> append(x, b));
    }
}
