package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Der Timer besitzt als Einziger die Actionbar. Challenges wirken nur, solange er läuft. */
public final class GameTimer {
    private final ChallengePlugin plugin;
    private long seconds, total;
    private boolean running, down;
    private int partial;
    private BossBar bar;
    private String colorRun, colorPause, textPause;
    private BossBar.Color barColor;

    public GameTimer(ChallengePlugin plugin) {
        this.plugin = plugin;
        loadColors();
        var s = plugin.store.state;
        seconds = s.getLong("timer.sekunden");
        total = s.getLong("timer.gesamt");
        down = s.getBoolean("timer.runter");
        running = s.getBoolean("timer.läuft");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20, 5);
    }

    public void loadColors() {
        var c = plugin.getConfig();
        colorRun = c.getString("timer.farbe-laufend", "<gold><bold>");
        colorPause = c.getString("timer.farbe-pausiert", "<gray><italic>");
        textPause = c.getString("timer.text-pausiert", "Timer pausiert");
        BossBar.Color b = BossBar.Color.NAMES.value(c.getString("timer.bossbar-farbe", "YELLOW").toLowerCase());
        barColor = b == null ? BossBar.Color.YELLOW : b;
    }

    /** Läuft der Timer und ist jemand da? Ohne Spieler wartet die Challenge von selbst. */
    public boolean running() { return running && !Bukkit.getOnlinePlayers().isEmpty(); }

    public boolean started() { return running; }

    public long total() { return total; }

    public boolean down() { return down; }

    public long seconds() { return seconds; }

    private void tick() {
        boolean run = running();
        if (run && ++partial >= 4) {
            partial = 0;
            seconds += down ? -1 : 1;
            if (down && seconds <= 0) {
                seconds = 0;
                save();
                plugin.game.timeUp();
                run = running();
            } else if (down && (seconds <= 5 || seconds == 60 || seconds == 300 || seconds == 600)) {
                for (Player p : Bukkit.getOnlinePlayers()) Util.sound(p, Sound.BLOCK_NOTE_BLOCK_PLING, seconds <= 5 ? 1.5f : 1);
                if (seconds >= 60) Util.say("Noch <gold>{0}</gold>!", Util.time(seconds));
            }
            save();
        }
        show(run);
    }

    private void save() {
        var s = plugin.store.state;
        s.set("timer.sekunden", seconds);
        s.set("timer.gesamt", total);
        s.set("timer.runter", down);
        s.set("timer.läuft", running);
    }

    public Component text() {
        // Die Farben kommen aus der config.yml und werden nicht übersetzt.
        String t = running ? colorRun + Util.time(seconds)
                : colorPause + (seconds == 0 ? Lang.t(textPause) : Lang.t(textPause) + " · " + Util.time(seconds));
        return MiniMessage.miniMessage().deserialize(t);
    }

    private void show(boolean run) {
        int mode = plugin.store.settings.getInt("timer.anzeige", 0);
        Component t = text();
        boolean useBar = mode >= 1 && (running || seconds > 0);
        if (useBar) {
            float f = down && total > 0 ? Compat.clamp((float) seconds / total, 0f, 1f) : 1f;
            if (bar == null) bar = BossBar.bossBar(t, f, barColor, BossBar.Overlay.PROGRESS);
            bar.name(t).progress(f).color(barColor);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (mode != 1) p.sendActionBar(plugin.game.actionBar(p, t));
            if (useBar) p.showBossBar(bar);
            else if (bar != null) p.hideBossBar(bar);
        }
    }

    public void start() {
        if (running) return;
        running = true;
        partial = 0;
        plugin.game.started();
        save();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Util.title(p, "<green><bold>Los geht's!", "<gray>Der Timer läuft", 2);
            Util.sound(p, Sound.BLOCK_BEACON_ACTIVATE, 1.2f);
        }
    }

    public void pause() {
        if (!running) return;
        running = false;
        plugin.challenges.all().forEach(Challenge::hideBars);
        save();
        Util.say("Timer <yellow>pausiert</yellow> bei <gold>{0}</gold>.", Util.time(seconds));
    }

    /** Hält ohne Meldung an, z. B. nach dem Ende einer Runde. */
    void stop() {
        running = false;
        plugin.challenges.all().forEach(Challenge::hideBars);
        save();
    }

    public void set(long s) {
        seconds = Math.max(0, s);
        total = Math.max(1, seconds);
        save();
    }

    public void direction(boolean down) {
        this.down = down;
        total = Math.max(1, seconds);
        save();
    }

    public void zero() {
        running = false;
        down = false;
        seconds = 0;
        total = 0;
        save();
    }

    /** Spieler, die durch das Rundenende zu Zuschauern wurden. */
    static final class Spectators {
        private final ChallengePlugin plugin;

        Spectators(ChallengePlugin plugin) { this.plugin = plugin; }

        private Set<String> ids() { return new HashSet<>(plugin.store.state.getStringList("zuschauer")); }

        void add(Player p) {
            Set<String> s = ids();
            s.add(p.getUniqueId().toString());
            plugin.store.state.set("zuschauer", List.copyOf(s));
            p.setGameMode(GameMode.SPECTATOR);
        }

        boolean has(UUID id) { return ids().contains(id.toString()); }

        void release(Player p) {
            Set<String> s = ids();
            if (!s.remove(p.getUniqueId().toString())) return;
            plugin.store.state.set("zuschauer", List.copyOf(s));
            if (p.getGameMode() == GameMode.SPECTATOR) {
                p.setGameMode(GameMode.SURVIVAL);
                if (Compat.respawn(p) != null) p.teleport(Compat.respawn(p));
                else p.teleport(plugin.worlds.spawn());
            }
        }
    }
}
