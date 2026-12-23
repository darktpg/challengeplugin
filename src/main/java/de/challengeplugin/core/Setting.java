package de.challengeplugin.core;

/** Eine Zahl, ein Schalter oder eine Auswahl. Gespeichert wird immer ein int. */
public final class Setting {
    public final String key, name, unit;
    public final int def, min, max, step;
    public final String[] choices;
    private final Challenge owner;

    Setting(Challenge owner, String key, String name, int def, int min, int max, int step, String unit, String[] choices) {
        this.owner = owner;
        this.key = key;
        this.name = name;
        this.def = def;
        this.min = min;
        this.max = max;
        this.step = step;
        this.unit = unit;
        this.choices = choices;
    }

    private String path() { return "challenges." + owner.id + ".settings." + key; }

    public int get() { return Compat.clamp(owner.plugin.store.settings.getInt(path(), def), min, max); }

    public boolean on() { return get() != 0; }

    public void set(int v) {
        owner.plugin.store.settings.set(path(), Compat.clamp(v, min, max));
        owner.settingChanged();
    }

    /** Auswahlen laufen im Kreis, Zahlen stoppen am Rand. */
    public void shift(int dir, boolean big) {
        if (choices != null) set(Math.floorMod(get() + dir, choices.length));
        else set(get() + dir * step * (big ? 10 : 1));
    }

    public String text() { return choices != null ? Lang.t(choices[get()]) : get() + Lang.t(unit); }

    public String label() { return Lang.t(name); }
}
