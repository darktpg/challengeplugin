package de.challengeplugin.web;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.nio.charset.StandardCharsets;

import org.bukkit.configuration.file.FileConfiguration;

/** Einmal-Codes aus dem Spiel und daraus entstehende Sitzungen. Gespeichert werden nur Hashes. */
public final class Auth {
    private static final long CODE_MILLIS = 5 * 60_000L, SESSION_MILLIS = 30L * 86_400_000L;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> codes = new HashMap<>(), sessions = new HashMap<>();
    private final FileConfiguration state;
    private boolean dirty;

    Auth(FileConfiguration state) {
        this.state = state;
        for (String s : state.getStringList("web.sitzungen")) {
            int i = s.indexOf(' ');
            sessions.put(s.substring(0, i), Long.parseLong(s.substring(i + 1)));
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

    synchronized String newCode() {
        codes.values().removeIf(t -> t < System.currentTimeMillis());
        String c = token();
        codes.put(hash(c), System.currentTimeMillis() + CODE_MILLIS);
        return c;
    }

    /** Tauscht einen gültigen Code genau einmal gegen eine Sitzung; sonst null. */
    synchronized String login(String code) {
        Long until = codes.remove(hash(code));
        if (until == null || until < System.currentTimeMillis()) return null;
        String t = token();
        sessions.put(hash(t), System.currentTimeMillis() + SESSION_MILLIS);
        dirty = true;
        return t;
    }

    synchronized boolean valid(String token) {
        if (token == null) return false;
        Long until = sessions.get(hash(token));
        return until != null && until > System.currentTimeMillis();
    }

    synchronized void logout(String token) { if (token != null) dirty |= sessions.remove(hash(token)) != null; }

    public synchronized void revokeAll() {
        sessions.clear();
        codes.clear();
        dirty = true;
    }

    /** Nur vom Hauptthread, weil der Spielstand nicht threadsicher ist. */
    synchronized void persist() {
        if (!dirty) return;
        dirty = false;
        long now = System.currentTimeMillis();
        sessions.values().removeIf(t -> t < now);
        List<String> l = sessions.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList();
        state.set("web.sitzungen", l);
    }
}
