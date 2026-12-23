package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.*;
import de.challengeplugin.menu.Menu;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.*;

/** Geheime Rollen: Saboteure verhindern unerkannt, dass die anderen das Ziel schaffen. */
public final class Roles {
    private static final List<String> SABOTAGE = List.of("creeper", "monster", "blindheit", "mischen", "hunger", "blitz", "hochwerfen", "langsam", "fallenlassen", "schreck");
    private static Challenge c;
    private static Setting cooldown;
    private static Map<UUID, UUID> votes;
    private static Map<UUID, Integer> ready;

    private Roles() {}

    private static ChallengePlugin pl() { return ChallengePlugin.get(); }

    private static String role(UUID id) { return c.state().getString("rolle." + id, ""); }

    private static boolean out(UUID id) { return c.state().getStringList("raus").contains(id.toString()); }

    private static boolean dealt() { return c.enabled() && c.state().contains("rolle"); }

    private static List<Player> alive() { return Bukkit.getOnlinePlayers().stream().map(p -> (Player) p).filter(p -> !out(p.getUniqueId()) && p.getGameMode() != GameMode.SPECTATOR && !role(p.getUniqueId()).isEmpty()).toList(); }

    public static void register(ChallengeManager m) {
        m.add(Category.SONSTIGE, "saboteur", "Geheime Rollen: Saboteur", Material.SPYGLASS, "Einer von euch ist Saboteur und will heimlich verhindern, dass ihr das Ziel schafft. Ab drei Spielern", ch -> {
            c = ch;
            Setting count = c.num("anzahl", "Saboteure", 1, 1, 5, 1, "");
            Setting limit = c.num("zeitlimit", "Zeitlimit für die Crew", 120, 0, 1440, 10, " min (0 = ohne)");
            cooldown = c.num("abklingzeit", "Pause zwischen Sabotagen", 90, 5, 1800, 15, " s");
            Setting voting = c.bool("abstimmung", "Verdächtige lassen sich herauswählen", true);
            votes = c.map();
            ready = c.map();
            c.onEnable(() -> {
                pl().game.ownDeaths.put(c.id, Roles::dealt);
                pl().game.endHooks.put(c.id, Roles::reveal);
            });
            c.onDisable(() -> {
                pl().game.ownDeaths.remove(c.id);
                pl().game.endHooks.remove(c.id);
            });
            c.every(20, () -> {
                List<Player> all = c.players();
                if (!dealt()) {
                    if (all.size() < 3) {
                        for (Player p : all) p.sendActionBar(Util.mm("<yellow>Geheime Rollen brauchen mindestens drei Spieler"));
                        return;
                    }
                    List<Player> mix = new ArrayList<>(all);
                    Collections.shuffle(mix);
                    // Die Crew ist immer in der Überzahl.
                    int n = Math.min(count.get(), (mix.size() - 1) / 2);
                    for (int i = 0; i < mix.size(); i++) c.state().set("rolle." + mix.get(i).getUniqueId(), i < n ? "S" : "C");
                    if (limit.get() > 0 && pl().challenges.goal().duration.getAsInt() == 0) {
                        pl().timer.set(limit.get() * 60L);
                        pl().timer.direction(true);
                    }
                    mix.forEach(Roles::show);
                    Util.say("Die Rollen sind verteilt. Deine siehst du mit <gold>/rolle</gold>.");
                    if (voting.on()) Util.say("Verdacht? <gold>/abstimmen Name</gold> - die Mehrheit entscheidet.");
                    return;
                }
                for (Player p : all) if (role(p.getUniqueId()).isEmpty()) { c.state().set("rolle." + p.getUniqueId(), "C"); show(p); }
            });
            c.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> { if (dealt()) Util.later(1, () -> remove(e.getPlayer().getUniqueId())); });
            c.always(PlayerRespawnEvent.class, e -> { if (c.state().getStringList("raus").contains(e.getPlayer().getUniqueId().toString())) Util.later(2, () -> { if (c.enabled() && pl().timer.started()) pl().game.spectate(e.getPlayer()); }); });
        });
    }

    private static void remove(UUID id) {
        List<String> l = c.state().getStringList("raus");
        if (l.contains(id.toString()) || !pl().timer.started()) return;
        l.add(id.toString());
        c.state().set("raus", l);
        votes.remove(id);
        votes.values().removeIf(id::equals);
        var roles = c.state().getConfigurationSection("rolle");
        if (roles == null) return;
        boolean crew = roles.getKeys(false).stream().anyMatch(k -> "C".equals(roles.getString(k)) && !l.contains(k));
        boolean sab = roles.getKeys(false).stream().anyMatch(k -> "S".equals(roles.getString(k)) && !l.contains(k));
        if (!crew) pl().game.lose(Lang.t("Die Saboteure haben alle ausgeschaltet"));
        else if (!sab && !c.state().getBoolean("frei")) {
            c.state().set("frei", true);
            Util.say("<green>Es gibt keinen Saboteur mehr!</green> Schafft jetzt noch euer Ziel.");
        }
    }

    /** Am Ende erfahren alle, wer es war. */
    private static void reveal(boolean won) {
        if (!dealt()) return;
        var roles = c.state().getConfigurationSection("rolle");
        List<String> l = roles.getKeys(false).stream().filter(k -> "S".equals(roles.getString(k))).map(k -> Objects.requireNonNullElse(Bukkit.getOfflinePlayer(UUID.fromString(k)).getName(), "?")).toList();
        Util.say(won ? "<green>Die Crew gewinnt!</green> Saboteur war: <red>{0}" : "<red>Die Saboteure gewinnen!</red> Es war: <red>{0}", String.join(", ", l));
    }

    // ---- Befehle ----

    public static void show(Player p) {
        String r = c == null || !dealt() ? "" : role(p.getUniqueId());
        if (r.isEmpty()) { Util.tell(p, "<red>Gerade sind keine Rollen verteilt."); return; }
        boolean s = r.equals("S");
        Util.title(p, s ? "<red><bold>Saboteur" : "<green><bold>Crew", s ? "<gray>Verhindere das Ziel, ohne aufzufallen" : "<gray>Schafft das Ziel und findet den Saboteur", 5);
        Util.tell(p, s ? "Du bist <red>Saboteur</red>. Mit <gold>/sabotage</gold> störst du heimlich die anderen." : "Du gehörst zur <green>Crew</green>.");
        if (!s) return;
        var roles = c.state().getConfigurationSection("rolle");
        List<String> mates = roles.getKeys(false).stream().filter(k -> "S".equals(roles.getString(k)) && !k.equals(p.getUniqueId().toString())).map(k -> Objects.requireNonNullElse(Bukkit.getOfflinePlayer(UUID.fromString(k)).getName(), "?")).toList();
        if (!mates.isEmpty()) Util.tell(p, "Deine Mitverschwörer: <red>{0}", String.join(", ", mates));
    }

    public static void sabotage(Player p) {
        // Dieselbe Antwort für Crew und Unbeteiligte: Der Befehl darf niemanden verraten.
        if (c == null || !dealt() || !role(p.getUniqueId()).equals("S") || !c.active(p) || out(p.getUniqueId())) { Util.tell(p, "<red>Das kann nur ein Saboteur."); return; }
        new Sabotage(p).open();
    }

    public static void vote(Player p, String name) {
        if (c == null || !dealt() || c.settings.stream().noneMatch(s -> s.key.equals("abstimmung") && s.on())) { Util.tell(p, "<red>Gerade kann nicht abgestimmt werden."); return; }
        List<Player> alive = alive();
        if (!alive.contains(p)) { Util.tell(p, "<red>Du bist nicht mehr dabei."); return; }
        Player t = alive.stream().filter(x -> x.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (t == null || t == p) { Util.tell(p, "<red>Nenne einen Mitspieler: {0}", String.join(", ", alive.stream().filter(x -> x != p).map(Player::getName).toList())); return; }
        votes.put(p.getUniqueId(), t.getUniqueId());
        long n = votes.entrySet().stream().filter(v -> v.getValue().equals(t.getUniqueId()) && alive.stream().anyMatch(a -> a.getUniqueId().equals(v.getKey()))).count();
        int need = alive.size() / 2 + 1;
        Util.say("<white>{0}</white> verdächtigt <gold>{1}</gold> ({2}/{3})", p.getName(), t.getName(), n, need);
        if (n < need) return;
        votes.clear();
        boolean s = role(t.getUniqueId()).equals("S");
        Util.say(s ? "<green>{0} wurde herausgewählt und war Saboteur!" : "<red>{0} wurde herausgewählt und war unschuldig.", t.getName());
        for (Player x : Bukkit.getOnlinePlayers()) Util.sound(x, s ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_WITHER_DEATH, 1);
        pl().game.spectate(t);
        remove(t.getUniqueId());
    }

    public static List<String> names() { return c == null || !dealt() ? List.of() : alive().stream().map(Player::getName).toList(); }

    private static final class Sabotage extends Menu {
        Sabotage(Player p) { super(p, 3, Util.mm("<dark_gray>Sabotage")); }

        @Override protected void draw() {
            int left = (ready.getOrDefault(player.getUniqueId(), 0) - Bukkit.getCurrentTick()) / 20;
            int slot = 9;
            for (String id : SABOTAGE) {
                Actions.Action a = Actions.get(id);
                set(slot++, item(a.icon(), Util.mm("<red>{0}", Lang.t(a.name())), Util.mm("<gray>Trifft einen zufälligen Mitspieler"), left > 0 ? Util.mm("<yellow>Bereit in {0}s", left) : Util.mm("<green>Bereit")), k -> {
                    if (Bukkit.getCurrentTick() < ready.getOrDefault(player.getUniqueId(), 0) || !dealt() || !c.active(player)) { refresh(); return; }
                    List<Player> crew = c.players().stream().filter(x -> role(x.getUniqueId()).equals("C") && !out(x.getUniqueId())).toList();
                    if (crew.isEmpty()) return;
                    ready.put(player.getUniqueId(), Bukkit.getCurrentTick() + cooldown.get() * 20);
                    Player t = Util.pick(crew);
                    a.run().run(t, a.def());
                    player.closeInventory();
                    player.sendActionBar(Util.mm("<red>{0} getroffen", t.getName()));
                });
            }
        }
    }
}
