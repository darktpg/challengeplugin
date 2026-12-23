package de.challengeplugin.content;

import de.challengeplugin.core.Challenge;

import java.util.*;

/** Erledigte Einträge je Wertungseinheit, neustartfest im Zustand der Challenge. */
final class Progress {
    private final Challenge c;
    private final Map<String, LinkedHashSet<String>> cache;

    Progress(Challenge c) {
        this.c = c;
        this.cache = c.map();
    }

    Set<String> of(String unit) { return cache.computeIfAbsent(unit, u -> new LinkedHashSet<>(c.state().getStringList("fertig." + u))); }

    boolean add(String unit, String key) {
        if (!of(unit).add(key)) return false;
        c.state().set("fertig." + unit, new ArrayList<>(of(unit)));
        return true;
    }

    Set<String> units() {
        var s = c.state().getConfigurationSection("fertig");
        return s == null ? Set.of() : s.getKeys(false);
    }
}
