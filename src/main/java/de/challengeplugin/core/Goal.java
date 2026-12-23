package de.challengeplugin.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Ein Ziel bestimmt, wann die Runde endet und wer gewonnen hat. Es ist immer genau eines aktiv. */
public class Goal extends Challenge {
    public enum Group {
        TOETEN("Entity töten", Material.DIAMOND_SWORD), PUNKTE("Punkte sammeln", Material.EXPERIENCE_BOTTLE),
        SCHNELL("Schnellste Zeit", Material.GOLDEN_BOOTS), SAMMELN("Alles sammeln", Material.BUNDLE),
        BATTLE("Force Battles", Material.CROSSBOW), SONSTIGE("Sonstige", Material.NETHER_STAR);

        public final String title;
        public final Material icon;

        Group(String title, Material icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    /** Eine Zeile in /goal. who ist leer, solange der Eintrag offen ist. */
    public record Entry(Material icon, Component name, List<Component> who, boolean current, String image) {
        public Entry(Material icon, Component name, List<Component> who, boolean current) { this(icon, name, who, current, "item/" + icon.name()); }

        public Entry with(List<Component> who, boolean current) { return new Entry(icon, name, who, current, image); }
    }

    /**
     * Stand einer Wertungseinheit für Weboberfläche und OBS.
     * @param jokers verbleibende Joker, -1 ohne Joker
     * @param current das vorgegebene Ziel; null bei freier Wahl, denn dann gibt es keins
     * @param open    noch offene Einträge ohne current, höchstens 40
     * @param all     alle Einträge für Rasteranzeigen (who nicht leer = geschafft); leer bei sehr langen Listen
     */
    public record View(int done, int total, int points, int jokers, Entry current, boolean fixed, List<Entry> recent, List<Entry> open, List<Entry> all) {}

    /** Stand je Wertungseinheit; null, wenn das Ziel keinen Fortschritt kennt. */
    public java.util.function.Function<String, View> view;
    /** Alle Einheiten mit einem Stand; bei gemeinsamer Wertung nur "alle". */
    public Supplier<java.util.Collection<String>> units = List::of;
    public final Group group;
    /** Beendet ein Tod die Runde? Bei Battles und Wettrennen nicht. */
    public boolean deathEnds = true;
    /** Dauer in Minuten; 0 bedeutet: ohne Zeitlimit. */
    public IntSupplier duration = () -> 0;
    public Supplier<List<Entry>> entries = List::of;
    /** Wird bei abgelaufener Zeit aufgerufen; ohne eigenen Code zählt das als verloren. */
    public Runnable timeUp;
    /** Joker: true, wenn einer eingesetzt wurde. */
    public java.util.function.Predicate<Player> joker;
    /** Admin-Skip für alle ohne Joker. */
    public Runnable skip;
    public java.util.function.Function<Player, Component> status;

    public Goal(Group group, String id, String name, Material icon, String desc) {
        super(Category.ZIEL, id, name, icon, desc);
        this.group = group;
    }

    public void win(Component winner) { plugin.game.win(this, winner); }
}
