package de.challengeplugin.core;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

import java.util.*;

/**
 * Rechte als Baum: Wer ein Recht hat, hat alles darunter. Angemeldet wird im Code statt in der plugin.yml,
 * damit neue Kategorien automatisch ihr eigenes Recht bekommen.
 */
public final class Perm {
    private static final String ROOT = "challenges.";
    /** Recht ohne "challenges." → Beschreibung. */
    private static final Map<String, String> MANAGE = new LinkedHashMap<>(), USE = new LinkedHashMap<>();
    private static final List<String> OWN = new ArrayList<>();

    static {
        USE.put("use.menu", "Menü ansehen");
        USE.put("use.overview", "Übersicht mit /overview");
        USE.put("use.joker", "Joker in Force Battles");
        USE.put("use.backpack", "Rucksack öffnen");
        USE.put("use.teams", "Eigenes Team wählen");
        USE.put("use.position", "Positionen speichern und ansehen");
        USE.put("use.roles", "Rolle ansehen, abstimmen und sabotieren");

        MANAGE.put("manage.challenges", "Alle Challenges schalten und einstellen");
        MANAGE.put("manage.rules", "Alle Regeln schalten und einstellen");
        MANAGE.put("manage.goal", "Ziel wählen und einstellen");
        MANAGE.put("manage.timer", "Timer starten, pausieren und stellen");
        MANAGE.put("manage.round", "Runde zurücksetzen");
        MANAGE.put("manage.skip", "Aktuelles Ziel überspringen");
        MANAGE.put("manage.trigger", "Challenges sofort auslösen");
        MANAGE.put("manage.teams", "Teams verteilen und auflösen");
        MANAGE.put("manage.items", "Items und Schadensarten sperren");
        MANAGE.put("manage.custom", "Eigene Challenges bauen und löschen");
        MANAGE.put("manage.presets", "Vorlagen speichern, laden und teilen");
        MANAGE.put("manage.overlays", "OBS-Quellen bearbeiten");
        MANAGE.put("manage.worlds", "Welten erzeugen und wechseln");
        MANAGE.put("manage.worldreset", "Alle Welten löschen");
        MANAGE.put("manage.extensions", "Erweiterungen installieren und löschen");
        MANAGE.put("manage.config", "Sprache, Timerfarben und Neuladen");
    }

    private Perm() {}

    private static String part(Category c) {
        return c.isRule() ? "manage.rules." + c.name().substring(2).toLowerCase(Locale.ROOT) : "manage.challenges." + c.name().toLowerCase(Locale.ROOT);
    }

    public static String of(Challenge c) { return c instanceof Goal ? "manage.goal" : part(c.category); }

    /** Alle Einzelrechte für die Weboberfläche. */
    public static List<String> manage() {
        List<String> l = new ArrayList<>(MANAGE.keySet());
        for (Category c : Category.values()) if (c != Category.ZIEL) l.add(part(c));
        return l;
    }

    public static boolean has(CommandSender s, String right) { return s.hasPermission(ROOT + right); }

    /** Wie {@link #has}, sagt aber Bescheid, wenn das Recht fehlt. */
    public static boolean check(CommandSender s, String right) {
        if (has(s, right)) return true;
        Util.tell(s, "<red>Dafür brauchst du das Recht <white>{0}</white>.", ROOT + right);
        return false;
    }

    private static void add(String name, String text, PermissionDefault def, Collection<String> children) {
        Map<String, Boolean> m = new LinkedHashMap<>();
        for (String c : children) m.put(ROOT + c, true);
        var pm = Bukkit.getPluginManager();
        if (pm.getPermission(ROOT + name) != null) pm.removePermission(ROOT + name);
        pm.addPermission(new Permission(ROOT + name, text, def, m));
        OWN.add(ROOT + name);
    }

    public static void register() {
        USE.forEach((k, v) -> add(k, v, PermissionDefault.TRUE, List.of()));
        add("use", "Alles, was Mitspieler brauchen", PermissionDefault.TRUE, USE.keySet());
        List<String> challenges = new ArrayList<>(), rules = new ArrayList<>();
        for (Category c : Category.values()) {
            if (c == Category.ZIEL) continue;
            add(part(c), "Nur diese Kategorie: " + c.title, PermissionDefault.OP, List.of());
            (c.isRule() ? rules : challenges).add(part(c));
        }
        MANAGE.forEach((k, v) -> add(k, v, PermissionDefault.OP, k.equals("manage.challenges") ? challenges : k.equals("manage.rules") ? rules : List.of()));
        add("manage", "Alles verwalten", PermissionDefault.OP, MANAGE.keySet());
        add("web", "Weboberfläche benutzen", PermissionDefault.OP, List.of());

        // Fertige Pakete zum Vergeben an Gruppen.
        List<String> mod = List.of("use", "web", "manage.timer", "manage.round", "manage.goal", "manage.challenges", "manage.rules", "manage.teams", "manage.skip", "manage.trigger");
        add("role.moderator", "Leitet Runden: Timer, Ziele, Challenges, Regeln, Teams", PermissionDefault.FALSE, mod);
        List<String> host = new ArrayList<>(List.of("role.moderator", "manage.items", "manage.custom", "manage.presets", "manage.overlays", "manage.worlds", "manage.config"));
        add("role.host", "Wie Moderator, dazu Vorlagen, Baukasten, OBS und Welten", PermissionDefault.FALSE, host);
        add("role.streamer", "Nur OBS-Quellen im Browser", PermissionDefault.FALSE, List.of("use", "web", "manage.overlays"));
        add("admin", "Alle Rechte des Plugins", PermissionDefault.OP, List.of("use", "manage", "web"));
    }

    public static void unregister() {
        OWN.forEach(Bukkit.getPluginManager()::removePermission);
        OWN.clear();
    }
}
