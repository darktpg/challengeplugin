package de.challengeplugin.core;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.ReplaceOptions;
import org.bson.Document;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.*;
import java.util.logging.Level;

/** Hält alle Daten im Speicher und schreibt sie asynchron weg. */
public final class Store {
    private interface Backend extends AutoCloseable {
        String load(String key) throws Exception;
        void save(String key, String data) throws Exception;
        @Override default void close() throws Exception {}
    }

    private final JavaPlugin plugin;
    private final Backend files;
    private Backend shared;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> new Thread(r, "ChallengePlugin-Speicher"));
    private final Map<String, String> written = new ConcurrentHashMap<>();

    public YamlConfiguration settings, state, custom;

    public Store(JavaPlugin plugin) {
        this.plugin = plugin;
        this.files = new FileBackend(plugin.getDataFolder().toPath());
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("speicher");
        String type = c == null ? "file" : c.getString("typ", "file").toLowerCase();
        try {
            shared = switch (type) {
                case "mysql" -> new MySqlBackend(c);
                case "mongodb", "mongo" -> new MongoBackend(c);
                default -> files;
            };
            if (shared != files) {
                shared.load("settings");
                plugin.getLogger().info("Speicher: " + type);
            }
        } catch (Exception | LinkageError e) {
            plugin.getLogger().log(Level.SEVERE, "Speicher '" + type + "' ist nicht erreichbar, es werden lokale Dateien benutzt.", e);
            shared = files;
        }
        load();
    }

    public void load() {
        settings = read(shared, "settings");
        custom = read(shared, "custom");
        state = read(files, "state");
    }

    private YamlConfiguration read(Backend b, String key) {
        YamlConfiguration y = new YamlConfiguration();
        String s = null;
        try {
            s = b.load(key);
            if (s != null) y.loadFromString(s);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Konnte '" + key + "' nicht laden", e);
            if (s != null) {
                // Beschädigte Daten nicht überschreiben, sondern zur Seite legen.
                try { files.save(key + "-defekt-" + System.currentTimeMillis(), s); } catch (Exception ignored) {}
            }
        }
        written.put(key, y.saveToString());
        return y;
    }

    /** Schreibt nur Dokumente, die sich geändert haben. */
    public void flush() {
        write(shared, "settings", settings);
        write(shared, "custom", custom);
        write(files, "state", state);
    }

    private void write(Backend b, String key, YamlConfiguration y) {
        String s = y.saveToString();
        if (s.equals(written.get(key))) return;
        written.put(key, s);
        io.execute(() -> {
            try {
                b.save(key, s);
            } catch (Exception e) {
                written.remove(key);
                plugin.getLogger().log(Level.SEVERE, "Konnte '" + key + "' nicht speichern", e);
            }
        });
    }

    /** Führt Dateiarbeit auf dem Speicher-Thread aus; beim Beenden wird sie noch erledigt. */
    public void async(Runnable r) { io.execute(r); }

    public void close() {
        flush();
        io.shutdown();
        try {
            if (!io.awaitTermination(10, TimeUnit.SECONDS)) plugin.getLogger().warning("Speichern dauert zu lange, breche ab.");
            shared.close();
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Fehler beim Schließen des Speichers", e);
        }
    }

    private record FileBackend(Path dir) implements Backend {
        @Override public String load(String key) throws IOException {
            Path p = dir.resolve(key + ".yml");
            return Files.exists(p) ? Files.readString(p) : null;
        }

        @Override public void save(String key, String data) throws IOException {
            Files.createDirectories(dir);
            Path tmp = dir.resolve(key + ".yml.tmp");
            Files.writeString(tmp, data, StandardCharsets.UTF_8);
            // Erst fertig schreiben, dann tauschen: ein Absturz lässt nie eine halbe Datei zurück.
            Files.move(tmp, dir.resolve(key + ".yml"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
    }

    private static final class MySqlBackend implements Backend {
        private final String url, profile;
        private final Properties props = new Properties();
        private Connection con;

        MySqlBackend(ConfigurationSection c) throws SQLException {
            profile = c.getString("profil", "default");
            url = "jdbc:mysql://" + c.getString("mysql.host") + ":" + c.getInt("mysql.port", 3306) + "/" + c.getString("mysql.datenbank");
            props.setProperty("user", c.getString("mysql.benutzer", ""));
            props.setProperty("password", c.getString("mysql.passwort", ""));
            props.setProperty("connectTimeout", "5000");
            try (Statement s = con().createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS challengeplugin (profil VARCHAR(64) NOT NULL, name VARCHAR(64) NOT NULL, "
                        + "daten MEDIUMTEXT NOT NULL, PRIMARY KEY (profil, name)) DEFAULT CHARSET=utf8mb4");
            }
        }

        private synchronized Connection con() throws SQLException {
            if (con == null || !con.isValid(3)) con = DriverManager.getConnection(url, props);
            return con;
        }

        @Override public synchronized String load(String key) throws SQLException {
            try (PreparedStatement s = con().prepareStatement("SELECT daten FROM challengeplugin WHERE profil=? AND name=?")) {
                s.setString(1, profile);
                s.setString(2, key);
                try (ResultSet r = s.executeQuery()) { return r.next() ? r.getString(1) : null; }
            }
        }

        @Override public synchronized void save(String key, String data) throws SQLException {
            try (PreparedStatement s = con().prepareStatement("REPLACE INTO challengeplugin (profil, name, daten) VALUES (?,?,?)")) {
                s.setString(1, profile);
                s.setString(2, key);
                s.setString(3, data);
                s.executeUpdate();
            }
        }

        @Override public synchronized void close() throws SQLException { if (con != null) con.close(); }
    }

    private static final class MongoBackend implements Backend {
        private final MongoClient client;
        private final MongoCollection<Document> col;
        private final String profile;

        MongoBackend(ConfigurationSection c) {
            profile = c.getString("profil", "default");
            client = MongoClients.create(c.getString("mongodb.uri", "mongodb://localhost:27017"));
            col = client.getDatabase(c.getString("mongodb.datenbank", "challenges")).getCollection("challengeplugin");
        }

        @Override public String load(String key) {
            Document d = col.find(Filters.eq("_id", profile + "/" + key)).first();
            return d == null ? null : d.getString("daten");
        }

        @Override public void save(String key, String data) {
            String id = profile + "/" + key;
            col.replaceOne(Filters.eq("_id", id), new Document("_id", id).append("daten", data), new ReplaceOptions().upsert(true));
        }

        @Override public void close() { client.close(); }
    }
}
