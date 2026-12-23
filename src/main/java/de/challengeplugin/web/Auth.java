package de.challengeplugin.web;

import org.bukkit.configuration.file.FileConfiguration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Function;

/** Einmal-Codes aus dem Spiel und daraus entstehende Sitzungen. Gespeichert werden nur Hashes. */
public final class Auth {
    private static final long CODE_MILLIS = 5 * 60_000L, SESSION_MILLIS = 30L * 86_400_000L;
    static final String CONSOLE = "konsole";

    /** @param owner Spieler-UUID oder "konsole"; rights sind die Rechte beim letzten Mal, als der Spieler online war */
    record Session(long until, String owner, Set<String> rights) {}

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> codes = new HashMap<>(), sessions = new HashMap<>();
    private final FileConfiguration state;
    private boolean dirty;

    Auth(FileConfiguration state) {
        this.state = state;
        for (String s : state.getStringList("web.sitzungen")) {
            String[] p = s.split(" ", -1);
            // Sitzungen aus Versionen ohne Einzelrechte gelten nicht weiter.
            if (p.length == 4) sessions.put(p[0], new Session(Long.parseLong(p[1]), p[2], p[3].isEmpty() ? Set.of() : Set.of(p[3].split(","))));
        }
    }

    String token() {
        byte[] b = new byte[24];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String hash(String s) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    synchronized String newCode(String owner, Set<String> rights) {
        codes.values().removeIf(t -> t.until < System.currentTimeMillis());
        String c = token();
        codes.put(hash(c), new Session(System.currentTimeMillis() + CODE_MILLIS, owner, Set.copyOf(rights)));
        return c;
    }

    /** Tauscht einen gültigen Code genau einmal gegen eine Sitzung; sonst null. */
    synchronized String login(String code) {
        Session c = codes.remove(hash(code));
        if (c == null || c.until < System.currentTimeMillis()) return null;
        String t = token();
        sessions.put(hash(t), new Session(System.currentTimeMillis() + SESSION_MILLIS, c.owner, c.rights));
        dirty = true;
        return t;
    }

    /** Die gültige Sitzung zu einem Cookie oder null. */
    synchronized Session session(String token) {
        Session s = token == null ? null : sessions.get(hash(token));
        return s != null && s.until > System.currentTimeMillis() ? s : null;
    }

    synchronized void logout(String token) { if (token != null) dirty |= sessions.remove(hash(token)) != null; }

    public synchronized void revokeAll() {
        sessions.clear();
        codes.clear();
        dirty = true;
    }

    /** Gleicht die Rechte mit dem Spiel ab. rights liefert null für Spieler, die offline sind, und eine leere Menge für entzogenen Zugang. */
    synchronized void sync(Function<String, Set<String>> rights) {
        for (var e : List.copyOf(sessions.entrySet())) {
            Set<String> now = rights.apply(e.getValue().owner);
            if (now == null || now.equals(e.getValue().rights)) continue;
            dirty = true;
            if (now.isEmpty()) sessions.remove(e.getKey());
            else sessions.put(e.getKey(), new Session(e.getValue().until, e.getValue().owner, Set.copyOf(now)));
        }
    }

    /** Nur vom Hauptthread, weil der Spielstand nicht threadsicher ist. */
    synchronized void persist() {
        if (!dirty) return;
        dirty = false;
        long now = System.currentTimeMillis();
        sessions.values().removeIf(t -> t.until < now);
        state.set("web.sitzungen", sessions.entrySet().stream().map(e -> e.getKey() + " " + e.getValue().until + " " + e.getValue().owner + " " + String.join(",", e.getValue().rights)).toList());
    }
}
