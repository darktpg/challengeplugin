package de.challengeplugin.web;

import com.google.gson.*;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.Compat;
import de.challengeplugin.core.Lang;
import de.challengeplugin.core.Perm;
import org.bukkit.Bukkit;

import java.io.IOException;
import java.io.InputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Level;

/** Weboberfläche und OBS-Quellen. Alles, was den Server berührt, läuft über den Hauptthread. */
public final class WebServer {
    private static final int MAX_JSON = 512 * 1024, MAX_UPLOAD = 20 * 1024 * 1024;
    private static final Map<String, String> TYPES = Map.of("html", "text/html; charset=utf-8", "js", "text/javascript; charset=utf-8", "css", "text/css; charset=utf-8", "svg", "image/svg+xml",
            "png", "image/png", "jpg", "image/jpeg", "woff2", "font/woff2", "json", "application/json");
    private static final Map<String, String> MEDIA = Map.of("png", "image/png", "jpg", "image/jpeg", "gif", "image/gif", "webp", "image/webp", "mp3", "audio/mpeg", "ogg", "audio/ogg", "wav", "audio/wav");

    static final class HttpError extends RuntimeException {
        final int code;

        HttpError(int code, String msg) {
            super(msg, null, false, false);
            this.code = code;
        }
    }

    private final ChallengePlugin plugin;
    private final Gson gson = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
    public final Auth auth;
    final Assets assets;
    private final Api api;
    private HttpServer http;
    private ExecutorService pool;
    private int port;

    public WebServer(ChallengePlugin plugin) {
        this.plugin = plugin;
        this.auth = new Auth(plugin.store.state);
        this.assets = new Assets(plugin);
        this.api = new Api(plugin, this);
    }

    public boolean running() { return http != null; }

    public void start() {
        var c = plugin.getConfig();
        if (!c.getBoolean("web.aktiv", true)) return;
        // Hängende Verbindungen sollen keine Threads auf Dauer belegen.
        if (System.getProperty("sun.net.httpserver.maxReqTime") == null) System.setProperty("sun.net.httpserver.maxReqTime", "60");
        int want = c.getInt("web.port", 8100);
        List<Integer> tries = new ArrayList<>();
        // Zuerst der Port vom letzten Mal, damit eingerichtete OBS-Quellen weiter funktionieren.
        if (plugin.store.state.getInt("web.wunsch") == want && plugin.store.state.contains("web.port")) tries.add(plugin.store.state.getInt("web.port"));
        for (int i = 0; i < 50; i++) tries.add(want + i);
        for (int p : tries) {
            try {
                http = HttpServer.create(new InetSocketAddress(c.getString("web.bind", "0.0.0.0"), p), 50);
                port = p;
                break;
            } catch (IOException | IllegalArgumentException e) {
                http = null;
            }
        }
        if (http == null) {
            plugin.getLogger().warning("Weboberfläche: kein freier Port ab " + want + " gefunden.");
            return;
        }
        plugin.store.state.set("web.port", port);
        plugin.store.state.set("web.wunsch", want);
        pool = Compat.threads();
        http.setExecutor(pool);
        http.createContext("/", this::handle);
        http.start();
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            auth.sync(this::rightsOf);
            auth.persist();
            api.refresh();
        }, 20, 10);
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> assets.loadNames(Lang.current()), 1, 100);
        plugin.getLogger().info("Weboberfläche: " + base() + " - anmelden mit /challenges web");
    }

    public void stop() {
        if (http == null) return;
        http.stop(0);
        pool.shutdownNow();
        auth.persist();
        http = null;
    }

    String base() {
        String a = plugin.getConfig().getString("web.adresse", "");
        if (a != null && !a.isBlank()) return a.startsWith("http") ? a.replaceAll("/+$", "") : "http://" + a + (a.contains(":") ? "" : ":" + port);
        return "http://" + address() + ":" + port;
    }

    private String address() {
        String bind = plugin.getConfig().getString("web.bind", "0.0.0.0");
        if (!bind.equals("0.0.0.0")) return bind;
        // Die Adresse, über die der Rechner nach außen geht; verschickt wird dabei nichts.
        try (DatagramSocket s = new DatagramSocket()) {
            s.connect(InetAddress.getByAddress(new byte[]{(byte) 192, 0, 2, 1}), 9);
            if (s.getLocalAddress() instanceof Inet4Address a && !a.isAnyLocalAddress()) return a.getHostAddress();
        } catch (IOException | java.io.UncheckedIOException e) {
            // Ohne Netzwerk bleibt localhost.
        }
        return "127.0.0.1";
    }

    /** Link für einen Spieler oder die Konsole; die Sitzung hat genau dessen Rechte. */
    public String loginLink(org.bukkit.command.CommandSender s) {
        String owner = s instanceof org.bukkit.entity.Player p ? p.getUniqueId().toString() : Auth.CONSOLE;
        return base() + "/#/login/" + auth.newCode(owner, rights(s));
    }

    String loginLink(Auth.Session s) { return base() + "/#/login/" + auth.newCode(s.owner(), s.rights()); }

    private static Set<String> rights(org.bukkit.command.CommandSender s) {
        Set<String> l = new LinkedHashSet<>();
        l.add("web");
        for (String r : Perm.manage()) if (Perm.has(s, r)) l.add(r);
        return l;
    }

    /** null heißt: offline, die zuletzt bekannten Rechte gelten weiter. */
    private Set<String> rightsOf(String owner) {
        if (owner.equals(Auth.CONSOLE)) return rights(Bukkit.getConsoleSender());
        org.bukkit.entity.Player p = Bukkit.getPlayer(UUID.fromString(owner));
        return p == null ? null : Perm.has(p, "web") ? rights(p) : Set.of();
    }

    /** Reiner Text mit aufgelösten Spielnamen. */
    public String text(net.kyori.adventure.text.Component c) { return assets.text(c); }

    <T> T sync(Callable<T> c) {
        // Nicht callSyncMethod: Das verschluckt fehlende Methoden (LinkageError) und liefert dann einfach null.
        CompletableFuture<T> f = new CompletableFuture<>();
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    f.complete(c.call());
                } catch (Throwable t) {
                    f.completeExceptionally(t);
                }
            });
            return f.get(15, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof HttpError h) throw h;
            if (e.getCause() instanceof IllegalArgumentException x) throw new HttpError(400, x.getMessage());
            throw new IllegalStateException(e.getCause());
        } catch (TimeoutException | CancellationException | org.bukkit.plugin.IllegalPluginAccessException e) {
            throw new HttpError(503, "Der Server ist gerade beschäftigt");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HttpError(503, "Der Server fährt herunter");
        }
    }

    private void handle(HttpExchange x) throws IOException {
        try (x) {
            var h = x.getResponseHeaders();
            h.set("X-Content-Type-Options", "nosniff");
            h.set("Referrer-Policy", "no-referrer");
            h.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; font-src 'self' data:; media-src 'self'; frame-ancestors 'self'; base-uri 'none'; form-action 'none'");
            try {
                route(x);
            } catch (HttpError e) {
                json(x, e.code, Map.of("fehler", String.valueOf(e.getMessage())));
            } catch (JsonParseException | ClassCastException | NullPointerException | NumberFormatException | UnsupportedOperationException e) {
                json(x, 400, Map.of("fehler", "Ungültige Anfrage"));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Fehler in der Weboberfläche: " + x.getRequestURI().getPath(), e);
                json(x, 500, Map.of("fehler", "Interner Fehler, Details stehen in der Konsole"));
            }
        } catch (IOException e) {
            // Browser hat die Verbindung geschlossen.
        }
    }

    private void route(HttpExchange x) throws IOException {
        String path = x.getRequestURI().getPath(), method = x.getRequestMethod();
        if (path.startsWith("/bild/")) { image(x, path.substring(6)); return; }
        if (path.startsWith("/api/obs/") && method.equals("GET")) { json(x, 200, api.overlay(path.substring(9))); return; }
        if (!path.startsWith("/api/")) { file(x, path); return; }
        // Ein eigener Header lässt sich von fremden Webseiten aus nicht setzen (Schutz vor CSRF).
        if (!method.equals("GET") && x.getRequestHeaders().getFirst("X-Challenge") == null) throw new HttpError(403, "Header fehlt");
        String route = path.substring(5);
        if (route.equals("login") && method.equals("POST")) {
            String token = auth.login(body(x).get("code").getAsString());
            if (token == null) throw new HttpError(401, "Der Link ist abgelaufen oder wurde schon benutzt");
            x.getResponseHeaders().add("Set-Cookie", "sitzung=" + token + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=2592000");
            json(x, 200, Map.of("ok", true));
            return;
        }
        String token = cookie(x);
        Auth.Session me = auth.session(token);
        if (me == null) throw new HttpError(401, "Nicht angemeldet");
        if (route.equals("logout") && method.equals("POST")) {
            auth.logout(token);
            json(x, 200, Map.of("ok", true));
        } else if (route.equals("erweiterung") && method.equals("POST")) {
            Api.need(me, "manage.extensions");
            json(x, 200, api.uploadExtension(query(x, "name"), bytes(x, MAX_UPLOAD)));
        } else if (route.equals("paket") && method.equals("POST")) {
            Api.need(me, "manage.extensions");
            json(x, 200, api.installPackage(body(x).get("id").getAsString()));
        } else if (route.equals("bild") && method.equals("POST")) {
            Api.need(me, "manage.overlays");
            try {
                json(x, 200, Map.of("bild", assets.upload(bytes(x, 8 * 1024 * 1024), auth.token())));
            } catch (IllegalArgumentException e) {
                throw new HttpError(400, e.getMessage());
            }
        } else if (method.equals("GET")) json(x, 200, api.get(route, me));
        else if (method.equals("POST")) json(x, 200, api.post(route, body(x), me));
        else throw new HttpError(405, "Methode nicht erlaubt");
    }

    private static String cookie(HttpExchange x) {
        for (String c : x.getRequestHeaders().getOrDefault("Cookie", List.of())) for (String p : c.split(";\\s*")) if (p.startsWith("sitzung=")) return p.substring(8);
        return null;
    }

    private static String query(HttpExchange x, String key) {
        String q = x.getRequestURI().getRawQuery();
        if (q != null) for (String p : q.split("&")) if (p.startsWith(key + "=")) return URLDecoder.decode(p.substring(key.length() + 1), StandardCharsets.UTF_8);
        throw new HttpError(400, "Parameter fehlt: " + key);
    }

    private static byte[] bytes(HttpExchange x, int max) throws IOException {
        byte[] b = x.getRequestBody().readNBytes(max + 1);
        if (b.length > max) throw new HttpError(413, "Die Datei ist zu groß");
        return b;
    }

    private static JsonObject body(HttpExchange x) throws IOException { return JsonParser.parseString(new String(bytes(x, MAX_JSON), StandardCharsets.UTF_8)).getAsJsonObject(); }

    private void json(HttpExchange x, int code, Object o) throws IOException {
        x.getResponseHeaders().set("Cache-Control", "no-store");
        send(x, code, "application/json", (o instanceof String s ? s : gson.toJson(o)).getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange x, int code, String type, byte[] b) throws IOException {
        x.getResponseHeaders().set("Content-Type", type);
        x.sendResponseHeaders(code, b.length == 0 ? -1 : b.length);
        if (b.length > 0) x.getResponseBody().write(b);
    }

    private void image(HttpExchange x, String rest) throws IOException {
        // Strenges Muster: kein Weg aus dem Bilderordner heraus.
        if (!rest.matches("(item|mob)/[A-Z0-9_]{2,60}\\.png|eigene/[A-Za-z0-9_-]{10,60}\\.(png|jpg|gif|webp|mp3|ogg|wav)")) throw new HttpError(404, "Bild nicht gefunden");
        String kind = rest.substring(0, rest.indexOf('/')), name = rest.substring(kind.length() + 1);
        byte[] b = assets.image(kind, kind.equals("eigene") ? name : name.substring(0, name.length() - 4));
        if (b == null) throw new HttpError(404, "Bild nicht gefunden");
        x.getResponseHeaders().set("Cache-Control", "public, max-age=86400");
        send(x, 200, MEDIA.get(name.substring(name.lastIndexOf('.') + 1)), b);
    }

    private void file(HttpExchange x, String path) throws IOException {
        if (path.equals("/") || !path.matches("(/[A-Za-z0-9_-]+)*/[A-Za-z0-9._-]+\\.[a-z0-9]+")) path = "/index.html";
        try (InputStream in = plugin.getClass().getResourceAsStream("/web" + path)) {
            if (in == null) throw new HttpError(404, "Nicht gefunden");
            // Dateien unter /assets tragen einen Hash im Namen.
            x.getResponseHeaders().set("Cache-Control", path.startsWith("/assets/") ? "public, max-age=31536000, immutable" : "no-cache");
            send(x, 200, TYPES.getOrDefault(path.substring(path.lastIndexOf('.') + 1), "application/octet-stream"), in.readAllBytes());
        }
    }
}
