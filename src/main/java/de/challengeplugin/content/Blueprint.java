package de.challengeplugin.content;

import de.challengeplugin.core.*;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;

import java.util.*;

/** Baut aus Auslösern und Aktionen eine Challenge. Benutzt vom Baukasten im Menü und von YAML-Erweiterungen. */
public final class Blueprint {
    public static final List<String> TARGETS = List.of("ausloeser", "alle", "andere", "zufall");

    private Blueprint() {}

    public static Challenge build(Category cat, String id, ConfigurationSection s) {
        Material icon = Material.matchMaterial(s.getString("icon", "PAPER"));
        if (icon == null || !icon.isItem()) throw new IllegalArgumentException("Unbekanntes Icon: " + s.getString("icon"));
        List<Triggers.Trigger> triggers = new ArrayList<>();
        List<String> ids = s.isList("ausloeser") ? s.getStringList("ausloeser") : List.of(s.getString("ausloeser", ""));
        for (String t : ids) {
            Triggers.Trigger x = Triggers.get(t);
            if (x == null) throw new IllegalArgumentException("Unbekannter Auslöser: '" + t + "'");
            triggers.add(x);
        }
        record Step(Actions.Action action, Setting value, String target, int chance) {}
        List<Map<?, ?>> raw = s.getMapList("aktionen");
        if (triggers.isEmpty() || raw.isEmpty()) throw new IllegalArgumentException("Mindestens ein Auslöser und eine Aktion sind nötig");

        Challenge c = new Challenge(cat, id, s.getString("name", id), icon, s.getString("beschreibung", "Eigene Challenge"));
        Setting every = c.num("menge", "Jedes n-te Mal", s.getInt("menge", triggers.get(0).every()), 1, 10_000, 1, "×");
        Setting chance = c.num("chance", "Chance", s.getInt("chance", 100), 1, 100, 5, " %");
        List<Step> steps = new ArrayList<>();
        for (Map<?, ?> m : raw) {
            MemoryConfiguration a = new MemoryConfiguration();
            m.forEach((k, v) -> a.set(String.valueOf(k), v));
            Actions.Action act = Actions.get(a.getString("typ", ""));
            if (act == null) throw new IllegalArgumentException("Unbekannte Aktion: '" + a.getString("typ") + "'");
            String target = a.getString("ziel", "ausloeser");
            if (!TARGETS.contains(target)) throw new IllegalArgumentException("Unbekanntes Ziel: '" + target + "', erlaubt: " + TARGETS);
            Setting v = act.unit() == null ? null
                    : c.num("wert" + steps.size(), Lang.t(act.name()) + ": " + Lang.t(act.unit()), a.getInt("wert", act.def()), 1, 10_000, 1, "");
            steps.add(new Step(act, v, target, a.getInt("chance", 100)));
        }
        java.util.function.Consumer<Player> run = p -> {
            if (!Util.chance(chance.get())) return;
            for (Step st : steps) {
                if (!Util.chance(st.chance)) continue;
                for (Player t : targets(p, st.target)) if (Util.active(t)) st.action.run().run(t, st.value == null ? 0 : st.value.get());
            }
        };
        for (Triggers.Trigger t : triggers) Triggers.install(t, c, every::get, run);
        c.trigger = () -> Util.players().forEach(run);
        return c;
    }

    /** Speichert eine neue eigene Challenge und schaltet sie ein; wirft bei ungültigen Bausteinen. */
    public static Challenge create(String title, List<String> triggers, List<Map<String, Object>> actions, int every, int chance) {
        var pl = de.challengeplugin.ChallengePlugin.get();
        String id = Long.toString(System.currentTimeMillis(), 36), clean = title.replaceAll("[<>\\\\]", "").trim();
        MemoryConfiguration s = new MemoryConfiguration();
        s.set("ausloeser", triggers);
        s.set("aktionen", actions);
        s.set("menge", every);
        s.set("chance", chance);
        build(Category.EIGENE, "eigene_" + id, s);
        String when = String.join(", ", triggers.stream().map(t -> Lang.t(Triggers.get(t).name())).toList());
        String then = String.join(", ", actions.stream().map(a -> Lang.t(Actions.get(String.valueOf(a.get("typ"))).name())).toList());
        Actions.Action first = Actions.get(String.valueOf(actions.get(0).get("typ")));
        s.set("name", clean.isEmpty() ? when + " → " + then : clean.substring(0, Math.min(60, clean.length())));
        s.set("icon", first.icon().isItem() ? first.icon().name() : "PAPER");
        s.set("beschreibung", Lang.t("Wenn: {0} · Dann: {1}", when, then));
        ConfigurationSection saved = pl.store.custom.createSection("challenges." + id);
        s.getValues(false).forEach(saved::set);
        Challenge c = pl.challenges.register(build(Category.EIGENE, "eigene_" + id, s));
        pl.challenges.set(c, true);
        return c;
    }

    public static void delete(Challenge c) {
        var pl = de.challengeplugin.ChallengePlugin.get();
        pl.challenges.unregister(c);
        pl.store.custom.set("challenges." + c.id.substring("eigene_".length()), null);
        pl.store.settings.set("challenges." + c.id, null);
    }

    private static List<Player> targets(Player p, String target) {
        List<Player> all = Util.players();
        return switch (target) {
            case "alle" -> all;
            case "andere" -> { all.remove(p); yield all; }
            case "zufall" -> all.isEmpty() ? all : List.of(Util.pick(all));
            default -> List.of(p);
        };
    }
}
