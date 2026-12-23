package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.logging.Level;

/**
 * Baustein für Challenges, Regeln und Ziele. Verhalten wird deklarativ angemeldet
 * ({@link #on}, {@link #every}, ...) und beim Ausschalten vollständig wieder entfernt.
 */
public class Challenge implements Listener {
    private record Reg<E extends Event>(Class<E> type, EventPriority prio, boolean always, Consumer<E> run) {}

    private static final class Task {
        IntSupplier period;
        boolean always;
        Runnable run;
        int count;
    }

    public final ChallengePlugin plugin = ChallengePlugin.get();
    public final String id, name, desc;
    public final Material icon;
    public final Category category;
    public final List<Setting> settings = new ArrayList<>();
    /** Löst die Challenge sofort aus (/challenges trigger). */
    public Runnable trigger;
    public boolean defaultOn;

    private final List<Reg<?>> regs = new ArrayList<>();
    private final List<Task> tasks = new ArrayList<>();
    private final List<Runnable> onEnable = new ArrayList<>(), onDisable = new ArrayList<>(), onReset = new ArrayList<>();
    private final List<Runnable> memory = new ArrayList<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Set<Attribute> mods = new HashSet<>();
    private final Map<String, AttributeModifier> active = new HashMap<>();
    private boolean enabled;
    private BukkitTask ticker;

    public Challenge(Category category, String id, String name, Material icon, String desc) {
        this.category = category;
        this.id = id;
        this.name = name;
        this.icon = icon;
        this.desc = desc;
    }

    public String name() { return Lang.t(name); }

    public String desc() { return Lang.t(desc); }

    // ---- Abwählbare Einträge ----

    /** Ein Mob, Item, Biom ..., das sich einzeln abwählen lässt. */
    public record Option(String key, Goal.Entry entry) {}

    /** Alles, was abgewählt werden kann; null, wenn es hier nichts auszuwählen gibt. */
    public java.util.function.Supplier<List<Option>> options;
    private Set<String> without;

    /** Schlüssel der abgewählten Einträge. */
    public Set<String> without() {
        if (without == null) without = Set.copyOf(plugin.store.settings.getStringList("challenges." + id + ".ohne"));
        return without;
    }

    public void without(Collection<String> keys, boolean off) {
        Set<String> s = new LinkedHashSet<>(without());
        if (off) s.addAll(keys);
        else s.removeAll(keys);
        plugin.store.settings.set("challenges." + id + ".ohne", s.isEmpty() ? null : List.copyOf(s));
        without = Set.copyOf(s);
    }

    // ---- Einstellungen ----

    public Setting num(String key, String name, int def, int min, int max, int step, String unit) {
        return add(new Setting(this, key, name, def, min, max, step, unit, null));
    }

    public Setting choice(String key, String name, int def, String... options) {
        return add(new Setting(this, key, name, def, 0, options.length - 1, 1, "", options));
    }

    public Setting bool(String key, String name, boolean def) { return choice(key, name, def ? 1 : 0, "Aus", "An"); }

    private Setting add(Setting s) {
        settings.add(s);
        return s;
    }

    void settingChanged() {}

    // ---- Verhalten ----

    /** Läuft nur bei laufendem Timer; Spieler-Events nur für aktive Spieler. */
    public <E extends Event> void on(Class<E> type, Consumer<E> run) { regs.add(new Reg<>(type, EventPriority.HIGH, false, run)); }

    public <E extends Event> void on(Class<E> type, EventPriority prio, Consumer<E> run) { regs.add(new Reg<>(type, prio, false, run)); }

    /** Läuft auch bei pausiertem Timer. */
    public <E extends Event> void always(Class<E> type, Consumer<E> run) { regs.add(new Reg<>(type, EventPriority.HIGH, true, run)); }

    /** Nur echte Blockwechsel, keine Kopfdrehungen. */
    public void onStep(Consumer<PlayerMoveEvent> run) {
        on(PlayerMoveEvent.class, EventPriority.MONITOR, e -> { if (e.hasChangedBlock()) run.accept(e); });
    }

    public void every(IntSupplier ticks, Runnable run) { task(ticks, false, run); }

    public void every(int ticks, Runnable run) { task(() -> ticks, false, run); }

    public void everyAlways(int ticks, Runnable run) { task(() -> ticks, true, run); }

    public void everyPlayer(int ticks, Consumer<Player> run) { every(ticks, () -> players().forEach(run)); }

    /** Wiederkehrendes Ereignis mit einstellbarem Abstand in Sekunden. */
    public Setting interval(int def, int min, int max, Runnable run) {
        Setting s = num("abstand", "Abstand", def, min, max, def >= 60 ? 30 : def >= 10 ? 5 : 1, " s");
        every(() -> s.get() * 20, run);
        trigger = run;
        return s;
    }

    public Setting intervalPlayer(int def, int min, int max, Consumer<Player> run) {
        return interval(def, min, max, () -> players().forEach(run));
    }

    private void task(IntSupplier period, boolean always, Runnable run) {
        Task t = new Task();
        t.period = period;
        t.always = always;
        t.run = run;
        tasks.add(t);
    }

    public void onEnable(Runnable r) { onEnable.add(r); }

    public void onDisable(Runnable r) { onDisable.add(r); }

    public void onReset(Runnable r) { onReset.add(r); }

    /** Laufzeitspeicher, der beim Ausschalten und Zurücksetzen geleert wird. */
    public <K, V> Map<K, V> map() {
        Map<K, V> m = new HashMap<>();
        memory.add(m::clear);
        return m;
    }

    public <T> Set<T> set() {
        Set<T> s = new HashSet<>();
        memory.add(s::clear);
        return s;
    }

    /** Fortschritt, der Neustarts übersteht und mit dem Timer zurückgesetzt wird. */
    public ConfigurationSection state() {
        var st = plugin.store.state;
        ConfigurationSection s = st.getConfigurationSection("c." + id);
        return s != null ? s : st.createSection("c." + id);
    }

    // ---- Status ----

    public boolean enabled() { return enabled; }

    public void enable() {
        if (enabled) return;
        enabled = true;
        for (Reg<?> r : regs) register(r);
        ticker = tasks.isEmpty() ? null : Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        onEnable.forEach(Runnable::run);
    }

    public void disable() {
        if (!enabled) return;
        enabled = false;
        HandlerList.unregisterAll(this);
        if (ticker != null) ticker.cancel();
        tasks.forEach(t -> t.count = 0);
        plugin.queue.clear(this);
        onDisable.forEach(Runnable::run);
        memory.forEach(Runnable::run);
        hideBars();
        for (Player p : Bukkit.getOnlinePlayers()) for (Attribute a : mods) unmod(p, a);
        mods.clear();
    }

    /** Wird bei /timer reset aufgerufen, nachdem der gespeicherte Fortschritt gelöscht wurde. */
    public void reset() {
        plugin.queue.clear(this);
        memory.forEach(Runnable::run);
        tasks.forEach(t -> t.count = 0);
        onReset.forEach(Runnable::run);
        hideBars();
    }

    private <E extends Event> void register(Reg<E> r) {
        boolean ignoreCancelled = r.type != PlayerInteractEvent.class;
        Bukkit.getPluginManager().registerEvent(r.type, this, r.prio, (l, ev) -> {
            // Unterklassen teilen sich eine HandlerList, daher die Typprüfung.
            if (!r.type.isInstance(ev)) return;
            if (!r.always && (!plugin.timer.running() || ev instanceof PlayerEvent pe && !active(pe.getPlayer()))) return;
            r.run.accept(r.type.cast(ev));
        }, plugin, ignoreCancelled);
    }

    private void tick() {
        for (Task t : tasks) {
            if (!t.always && !plugin.timer.running()) continue;
            if (++t.count < Math.max(1, t.period.getAsInt())) continue;
            t.count = 0;
            try {
                t.run.run();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Fehler in Challenge '" + id + "'", e);
            }
            if (!enabled) return;
        }
    }

    // ---- Spieler ----

    public boolean active(Player p) { return Util.active(p); }

    public List<Player> players() { return Util.players(); }

    /** Setzt einen flüchtigen Attribut-Modifikator; er verschwindet mit der Challenge. */
    public void mod(Player p, Attribute a, double amount, AttributeModifier.Operation op) {
        // Manche Attribute gibt es in älteren Versionen nicht.
        AttributeInstance i = a == null ? null : p.getAttribute(a);
        if (i == null) return;
        mods.add(a);
        String k = p.getUniqueId() + a.getKey().getKey();
        AttributeModifier old = active.get(k);
        // Nach einem Respawn ist der alte Modifikator weg und muss neu gesetzt werden.
        boolean there = old != null && i.getModifiers().contains(old);
        if (there && old.getAmount() == amount && old.getOperation() == op) return;
        if (there) i.removeModifier(old);
        if (amount != 0) {
            AttributeModifier n = Compat.modifier(modKey(a), amount, op);
            i.addTransientModifier(n);
            active.put(k, n);
        } else active.remove(k);
        if (a == Compat.MAX_HEALTH && !p.isDead() && p.getHealth() > i.getValue()) p.setHealth(i.getValue());
    }

    public void mod(Player p, Attribute a, double amount) { mod(p, a, amount, AttributeModifier.Operation.ADD_NUMBER); }

    private void unmod(Player p, Attribute a) {
        AttributeInstance i = p.getAttribute(a);
        AttributeModifier old = active.remove(p.getUniqueId() + a.getKey().getKey());
        if (i != null && old != null) i.removeModifier(old);
    }

    private NamespacedKey modKey(Attribute a) { return new NamespacedKey(plugin, id + "_" + a.getKey().getKey().replace('.', '_')); }

    public void bar(Player p, Component text, double progress, BossBar.Color color) {
        float f = (float) Compat.clamp(progress, 0.0, 1.0);
        BossBar b = bars.computeIfAbsent(p.getUniqueId(), k -> BossBar.bossBar(text, f, color, BossBar.Overlay.PROGRESS));
        b.name(text).progress(f).color(color);
        p.showBossBar(b);
    }

    public void hideBar(Player p) {
        BossBar b = bars.remove(p.getUniqueId());
        if (b != null) p.hideBossBar(b);
    }

    public void hideBars() {
        for (var en : bars.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) p.hideBossBar(en.getValue());
        }
        bars.clear();
    }
}
