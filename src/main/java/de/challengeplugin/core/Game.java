package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.meta.FireworkMeta;

import java.util.List;
import java.util.Map;

/** Rundenlogik: Start, Ende, Tod, Zurücksetzen. */
public final class Game implements Listener {
    private final ChallengePlugin plugin;
    private final GameTimer.Spectators spectators;
    /** Zusätze zur Actionbar, z. B. Koordinaten. */
    public final Map<String, java.util.function.Function<Player, Component>> actionBarParts = new java.util.LinkedHashMap<>();
    /** Werden am Rundenende aufgerufen; true bei erreichtem Ziel. */
    public final Map<String, java.util.function.Consumer<Boolean>> endHooks = new java.util.LinkedHashMap<>();
    /** Challenges mit eigener Todeslogik (Rollen) melden hier, dass ein Tod die Runde nicht beendet. */
    public final Map<String, java.util.function.BooleanSupplier> ownDeaths = new java.util.HashMap<>();

    public boolean deathEnds() { return plugin.challenges.goal().deathEnds && ownDeaths.values().stream().noneMatch(java.util.function.BooleanSupplier::getAsBoolean); }

    public Game(ChallengePlugin plugin) {
        this.plugin = plugin;
        this.spectators = new GameTimer.Spectators(plugin);
    }

    Component actionBar(Player p, Component timer) {
        Component c = timer;
        for (var f : actionBarParts.values()) c = c.append(Component.text("  ")).append(f.apply(p));
        return c;
    }

    void started() {
        plugin.store.state.set("beendet", null);
        plugin.store.state.set("verloren", null);
        for (Player p : Bukkit.getOnlinePlayers()) spectators.release(p);
        Goal g = plugin.challenges.goal();
        int min = g.duration.getAsInt();
        // Nur beim ersten Start einer Runde den Countdown stellen, nicht beim Fortsetzen.
        if (min > 0 && !plugin.store.state.getBoolean("runde.gestartet")) {
            plugin.timer.set(min * 60L);
            plugin.timer.direction(true);
        }
        if (!plugin.store.state.getBoolean("runde.gestartet")) {
            plugin.store.state.set("runde.id", System.currentTimeMillis());
            plugin.stats.event(RoundStats.Kind.START, Component.text(g.name()), "item/" + g.icon.name(), null, null);
        }
        plugin.store.state.set("runde.gestartet", true);
    }

    void timeUp() {
        Goal g = plugin.challenges.goal();
        if (g.timeUp != null) g.timeUp.run();
        else lose(Lang.t("Die Zeit ist abgelaufen"));
        if (plugin.timer.started()) plugin.timer.stop();
    }

    public void win(Goal g, Component winner) {
        if (!plugin.timer.started()) return;
        plugin.timer.stop();
        plugin.store.state.set("beendet", true);
        Component head = winner == null ? Util.mm("<green><bold>Geschafft!") : Util.mm("<green>Gewinner: <white>{0}", winner);
        Component line = Util.mm("<gray>{0}", g.name());
        Util.say(Util.mm("<green><bold>Ziel erreicht:</bold> <white>{0}", g.name()));
        if (winner != null) Util.say(head);
        if (!plugin.timer.down()) Util.say("Zeit: <gold>{0}", Util.time(plugin.timer.seconds()));
        plugin.stats.event(RoundStats.Kind.SIEG, Component.text(g.name()), "item/" + g.icon.name(), winner, null);
        ended(true, "gewonnen", winner == null ? "" : plugin.web.text(winner));
        for (Player p : Bukkit.getOnlinePlayers()) {
            Util.title(p, head, line, 5);
            Util.sound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1);
            Firework f = p.getWorld().spawn(p.getLocation(), Firework.class);
            FireworkMeta m = f.getFireworkMeta();
            m.addEffect(FireworkEffect.builder().withColor(org.bukkit.Color.ORANGE, org.bukkit.Color.YELLOW).with(FireworkEffect.Type.BALL_LARGE).build());
            f.setFireworkMeta(m);
        }
    }

    public void lose(String reason) {
        if (!plugin.timer.started()) return;
        plugin.timer.stop();
        plugin.store.state.set("beendet", true);
        plugin.store.state.set("verloren", true);
        Util.say("<red><bold>Challenge verloren!</bold> <gray>{0}", reason);
        Util.say("Zeit: <gold>{0}</gold> · Seed: <gold><click:copy_to_clipboard:'{1}'>{1}</click></gold>", Util.time(plugin.timer.seconds()), plugin.worlds.spawn().getWorld().getSeed());
        Util.say("Weiterspielen: <gold>/timer resume</gold> · Neue Runde: <gold>/timer reset");
        plugin.stats.event(RoundStats.Kind.VERLOREN, Util.mm(reason), "item/WITHER_SKELETON_SKULL", null, null);
        ended(false, "verloren", plugin.web.text(Util.mm(reason)));
        boolean spec = plugin.challenges.isOn("tod_zuschauer");
        for (Player p : Bukkit.getOnlinePlayers()) {
            Util.title(p, Util.mm("<red><bold>Verloren!"), Util.mm("<gray>{0}", reason), 5);
            Util.sound(p, Sound.ENTITY_WITHER_DEATH, 1);
            if (spec && !p.isDead()) spectators.add(p);
        }
    }

    private void ended(boolean won, String result, String reason) {
        List.copyOf(endHooks.values()).forEach(h -> h.accept(won));
        plugin.stats.archive(result, reason);
        if (plugin.web.running()) Util.say("Die Auswertung der Runde findest du im Browser unter <gold>Auswertung</gold>.");
    }

    public void spectate(Player p) { spectators.add(p); }

    /** Setzt Timer und Fortschritt zurück; aktivierte Challenges bleiben an. */
    public void reset() {
        // Eine begonnene, aber nicht beendete Runde trotzdem aufheben.
        if (plugin.store.state.getBoolean("runde.gestartet") && !plugin.store.state.getBoolean("beendet")) plugin.stats.archive("abgebrochen", "");
        plugin.timer.zero();
        plugin.stats.reset();
        plugin.store.state.set("runde", null);
        plugin.store.state.set("beendet", null);
        plugin.store.state.set("verloren", null);
        plugin.store.state.set("c", null);
        plugin.queue.clear(null);
        plugin.challenges.all().forEach(Challenge::reset);
        for (Player p : Bukkit.getOnlinePlayers()) spectators.release(p);
        Util.say("Timer und Fortschritt wurden <yellow>zurückgesetzt</yellow>.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        String why = Util.reasons.get(e.getPlayer().getUniqueId());
        if (why != null) e.deathMessage(Util.mm(Util.PREFIX + "<red>{0}</red> ist gestorben: <white>{1}", e.getPlayer().getName(), Lang.t(why)));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (plugin.timer.started() && spectators.has(p.getUniqueId()) && !plugin.challenges.isOn("ein_leben")) spectators.release(p);
        if (!p.hasPlayedBefore()) p.teleport(plugin.worlds.spawn());
        if (!plugin.timer.started() && Perm.has(p, "manage.timer"))
            Util.tell(p, "Mit <gold><click:run_command:'/challenges'>/challenges</click></gold> stellst du alles ein, <gold><click:suggest_command:'/timer start'>/timer start</click></gold> legt los.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { plugin.challenges.all().forEach(c -> c.hideBar(e.getPlayer())); }
}
