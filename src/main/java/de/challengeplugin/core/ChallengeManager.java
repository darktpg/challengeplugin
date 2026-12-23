package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import org.bukkit.Material;

import java.util.*;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class ChallengeManager {
    private static final String DEFAULT_GOAL = "ziel_enderdrache";
    private final ChallengePlugin plugin;
    private final Map<String, Challenge> byId = new LinkedHashMap<>();
    /** Challenges, die diese Minecraft-Version technisch nicht hergibt. */
    public final List<String> skipped = new ArrayList<>();
    private Goal goal;
    private boolean loaded;

    public ChallengeManager(ChallengePlugin plugin) { this.plugin = plugin; }

    /** Kurzform für die mitgelieferten Inhalte. */
    public Challenge add(Category cat, String id, String name, Material icon, String desc, Consumer<Challenge> setup) {
        Challenge c = new Challenge(cat, id, name, icon, desc);
        try {
            setup.accept(c);
        } catch (Compat.Unsupported e) {
            skipped.add(name);
            return c;
        }
        return register(c);
    }

    public <T extends Challenge> T register(T c) {
        if (!c.id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("Ungültige ID: " + c.id);
        if (byId.putIfAbsent(c.id, c) != null) throw new IllegalArgumentException("ID doppelt vergeben: " + c.id);
        if (loaded && !(c instanceof Goal) && wanted(c)) safeEnable(c);
        if (loaded && c instanceof Goal g && c.id.equals(plugin.store.settings.getString("ziel"))) select(g);
        return c;
    }

    public void unregister(Challenge c) {
        // Die gespeicherte Auswahl bleibt erhalten, damit ein Neuladen sie wieder aktiviert.
        c.disable();
        byId.remove(c.id, c);
        if (c == goal) {
            goal = (Goal) byId.get(DEFAULT_GOAL);
            goal.enable();
        }
    }

    private boolean wanted(Challenge c) { return plugin.store.settings.getBoolean("challenges." + c.id + ".an", c.defaultOn); }

    public void loadAll() {
        loaded = true;
        for (Challenge c : List.copyOf(byId.values())) if (!(c instanceof Goal) && wanted(c)) safeEnable(c);
        Challenge g = byId.get(plugin.store.settings.getString("ziel", DEFAULT_GOAL));
        goal = g instanceof Goal x ? x : (Goal) byId.get(DEFAULT_GOAL);
        safeEnable(goal);
    }

    private void safeEnable(Challenge c) {
        try {
            c.enable();
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.SEVERE, "Challenge '" + c.id + "' konnte nicht starten", e);
            c.disable();
        }
    }

    public Collection<Challenge> all() { return byId.values(); }

    public Challenge get(String id) { return byId.get(id); }

    public boolean isOn(String id) {
        Challenge c = byId.get(id);
        return c != null && c.enabled();
    }

    public List<Challenge> in(Category cat) { return byId.values().stream().filter(c -> c.category == cat).toList(); }

    public List<Goal> goals(Goal.Group g) {
        return byId.values().stream().filter(c -> c instanceof Goal x && x.group == g).map(c -> (Goal) c).toList();
    }

    public Goal goal() { return goal; }

    public void toggle(Challenge c) { set(c, !c.enabled()); }

    public void set(Challenge c, boolean on) {
        if (c instanceof Goal g) {
            if (on) select(g);
            return;
        }
        if (on == c.enabled()) return;
        quiet(c, on);
        Util.say(on ? "<white>{0}</white> ist jetzt <green>an</green>." : "<white>{0}</white> ist jetzt <red>aus</red>.", c.name());
    }

    /** Schaltet ohne Chatmeldung. */
    void quiet(Challenge c, boolean on) {
        if (on == c.enabled()) return;
        plugin.store.settings.set("challenges." + c.id + ".an", on);
        if (on) safeEnable(c);
        else c.disable();
    }

    public void select(Goal g) {
        if (g == goal) return;
        boolean timed = goal != null && goal.duration.getAsInt() > 0;
        if (goal != null) goal.disable();
        goal = g;
        plugin.store.settings.set("ziel", g.id);
        safeEnable(g);
        Util.say("Neues Ziel: <gold>{0}", g.name());
        int min = g.duration.getAsInt();
        if (plugin.timer.started() && min > 0) {
            plugin.timer.set(min * 60L);
            plugin.timer.direction(true);
        } else if (timed && min == 0 && plugin.timer.down()) {
            // Der Countdown des alten Ziels würde das neue sonst irgendwann als verloren werten.
            plugin.timer.set(0);
            plugin.timer.direction(false);
        }
    }

    public void allOff() {
        for (Challenge c : byId.values()) {
            if (c instanceof Goal || c.category.isRule() || !c.enabled()) continue;
            plugin.store.settings.set("challenges." + c.id + ".an", false);
            c.disable();
        }
        Util.say("Alle Challenges sind jetzt <red>aus</red>. Regeln und Ziel bleiben.");
    }

    /** Schaltet zufällige Challenges ein, die gerade aus sind. */
    public List<Challenge> random(int n) {
        List<Challenge> l = new ArrayList<>(byId.values().stream()
                .filter(c -> !(c instanceof Goal) && !c.category.isRule() && !c.enabled()).toList());
        Collections.shuffle(l);
        l = l.subList(0, Math.min(n, l.size()));
        l.forEach(c -> set(c, true));
        return l;
    }

    public void disableAll() { byId.values().forEach(Challenge::disable); }
}
