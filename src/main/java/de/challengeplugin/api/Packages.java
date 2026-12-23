package de.challengeplugin.api;

import com.google.gson.*;
import de.challengeplugin.ChallengePlugin;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;

/** Die öffentliche Paketliste. Installiert wird nur, was dort steht und zur angegebenen Prüfsumme passt. */
public final class Packages {
    private static final int MAX_LIST = 1024 * 1024, MAX_FILE = 20 * 1024 * 1024;

    public record Entry(String id, String name, String text, String author, String version, String file, String url, String sha256, String page) {}

    private final ChallengePlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private List<Entry> cache = List.of();
    private long loaded;

    public Packages(ChallengePlugin plugin) { this.plugin = plugin; }

    private byte[] get(String url, int max) throws IOException {
        URI u = URI.create(url);
        if (!"https".equals(u.getScheme())) throw new IOException("Nur https-Adressen sind erlaubt");
        try {
            HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(u).timeout(Duration.ofSeconds(30)).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = r.body()) {
                if (r.statusCode() != 200) throw new IOException("Antwort " + r.statusCode());
                byte[] b = in.readNBytes(max + 1);
                if (b.length > max) throw new IOException("Datei zu groß");
                return b;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Abgebrochen");
        }
    }

    private static String str(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : ""; }

    /** Nicht auf dem Hauptthread aufrufen. Das Ergebnis gilt fünf Minuten. */
    public synchronized List<Entry> list() throws IOException {
        if (System.currentTimeMillis() - loaded < 300_000) return cache;
        // Ohne eigenen Standardwert, damit bei alten config.yml der Wert aus der Jar gilt.
        String url = plugin.getConfig().getString("web.paketliste");
        if (url == null || url.isBlank()) return List.of();
        List<Entry> l = new ArrayList<>();
        try {
            for (JsonElement e : JsonParser.parseString(new String(get(url, MAX_LIST), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("pakete")) {
                JsonObject o = e.getAsJsonObject();
                Entry x = new Entry(str(o, "id"), str(o, "name"), str(o, "beschreibung"), str(o, "autor"), str(o, "version"), str(o, "datei"), str(o, "url"), str(o, "sha256").toLowerCase(Locale.ROOT), str(o, "seite"));
                // Fehlerhafte Einträge überspringen, statt die ganze Liste zu verwerfen.
                if (o.get("api") != null && o.get("api").getAsInt() == Extensions.API && x.id.matches("[a-z][a-z0-9]{1,30}") && x.file.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,60}\\.(jar|yml)")
                        && x.url.startsWith("https://") && x.sha256.matches("[0-9a-f]{64}")) l.add(x);
            }
        } catch (JsonParseException | IllegalStateException | NullPointerException | ClassCastException e) {
            throw new IOException("Die Paketliste ist fehlerhaft");
        }
        cache = List.copyOf(l);
        loaded = System.currentTimeMillis();
        return cache;
    }

    public Entry find(String id) throws IOException { return list().stream().filter(e -> e.id.equals(id)).findFirst().orElse(null); }

    /** Lädt ein Paket und prüft es gegen die Prüfsumme aus der Liste. */
    public byte[] download(Entry e) throws IOException {
        byte[] b = get(e.url, MAX_FILE);
        try {
            String sum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
            if (!sum.equals(e.sha256)) throw new IOException("Die Prüfsumme stimmt nicht, die Datei wurde verändert");
        } catch (NoSuchAlgorithmException x) {
            throw new IllegalStateException(x);
        }
        return b;
    }
}
