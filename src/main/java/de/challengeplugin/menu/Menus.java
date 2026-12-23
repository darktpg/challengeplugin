package de.challengeplugin.menu;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Actions;
import de.challengeplugin.content.Blueprint;
import de.challengeplugin.content.Goals;
import de.challengeplugin.content.Triggers;
import de.challengeplugin.core.*;
import de.challengeplugin.world.Generators;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Alle Menüs hinter /challenges. */
public final class Menus {
    private Menus() {}

    private static ChallengePlugin pl() { return ChallengePlugin.get(); }

    private static Component name(String color, String text) { return Util.mm(color + "{0}", Lang.t(text)); }

    // ---- Startseite ----

    public static final class Main extends Menu {
        public Main(Player p) { super(p, 6, Util.mm("<dark_gray>Challenges")); }

        @Override protected void draw() {
            var c = pl().challenges;
            Goal g = c.goal();
            set(4, item(g.icon, Util.mm("<gold><bold>Ziel: {0}", g.name()), lore(g.desc(), "<yellow>Klick:</yellow> <gray>Ziel oder Battle wählen")), k -> new GoalGroups(player).open());
            set(2, item(Material.CLOCK, Util.mm("<gold><bold>Timer"), pl().timer.text(), Util.mm("<yellow>Klick:</yellow> <gray>Timer steuern")), k -> new TimerMenu(player).open());
            set(6, item(Material.COMPARATOR, Util.mm("<gold><bold>Einstellungen"), Util.mm("<gray>Regeln, Anzeigen, gesperrte Items"), Util.mm("<gray>Aktiv: <white>{0}", c.all().stream().filter(x -> x.category.isRule() && x.enabled()).count())), k -> new Settings(player).open());
            int[] slots = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32};
            int i = 0;
            for (Category cat : Category.values()) {
                if (cat.isRule() || cat == Category.ZIEL) continue;
                List<Challenge> l = c.in(cat);
                long on = l.stream().filter(Challenge::enabled).count();
                List<Component> lore = new ArrayList<>(wrap("<gray>", Lang.t(cat.desc)));
                lore.add(Component.empty());
                lore.add(Util.mm("<gray>Aktiv: <white>{0} von {1}", on, l.size()));
                set(slots[i++], glow(item(cat.icon, name("<yellow><bold>", cat.title), lore), on > 0), k -> new Listing(player, cat).open());
            }
            set(33, item(Material.GRASS_BLOCK, Util.mm("<yellow><bold>Weltgenerator"), lore(Lang.t("Spiele in einer Welt, die anders generiert wird"), "<gray>{0}", Generators.all().size() + " " + Lang.t("Welten"))), k -> new WorldMenu(player).open());
            set(34, item(Material.WHITE_BANNER, Util.mm("<yellow><bold>Teams"), Util.mm("<gray>Für Battles und Wettrennen")), k -> new TeamMenu(player).open());
            set(47, item(Material.WRITABLE_BOOK, Util.mm("<yellow><bold>Vorlagen"), Util.mm("<gray>Ganze Runden speichern und laden")), k -> new PresetMenu(player).open());
            set(46, item(Material.NETHER_STAR, Util.mm("<light_purple>Zufällige Challenge"), Util.mm("<yellow>Links:</yellow> <gray>eine einschalten"), Util.mm("<yellow>Rechts:</yellow> <gray>drei einschalten")), k -> { if (may("manage.challenges")) { c.random(k.isRightClick() ? 3 : 1); refresh(); } });
            List<Component> active = new ArrayList<>();
            c.all().stream().filter(x -> x.enabled() && !(x instanceof Goal) && !x.category.isRule()).limit(20).forEach(x -> active.add(Util.mm("<gray>• <white>{0}", x.name())));
            if (active.isEmpty()) active.add(Util.mm("<gray>Noch keine"));
            set(49, item(Material.BOOK, Util.mm("<green>Aktive Challenges"), active), k -> new Active(player).open());
            set(52, item(Material.BARRIER, Util.mm("<red>Alle Challenges aus"), Util.mm("<gray>Regeln und Ziel bleiben unverändert")), k -> { if (may("manage.challenges")) { c.allOff(); refresh(); } });
            if (!pl().extensions.all().isEmpty()) set(53, item(Material.PISTON, Util.mm("<aqua>Erweiterungen"), pl().extensions.all().stream().map(e -> Util.mm(e.error() == null ? "<green>✔ {0} <gray>{1}" : "<red>✘ {0}", e.name(), e.version())).toList()), null);
        }

        private List<Component> lore(String text, String hint, Object... a) {
            List<Component> l = new ArrayList<>(wrap("<gray>", text));
            l.add(Component.empty());
            l.add(Util.mm(hint, a));
            return l;
        }
    }

    static ItemStack icon(Challenge c) {
        List<Component> l = new ArrayList<>(Menu.wrap("<gray>", c.desc()));
        l.add(Component.empty());
        l.add(Util.mm(c.enabled() ? "<green>✔ Aktiv" : "<red>✘ Inaktiv"));
        for (Setting s : c.settings) l.add(Util.mm("<dark_gray>› <gray>{0}: <white>{1}", s.label(), s.text()));
        l.add(Component.empty());
        l.add(Util.mm(c instanceof Goal ? "<yellow>Links:</yellow> <gray>als Ziel wählen" : "<yellow>Links:</yellow> <gray>an / aus"));
        if (!c.settings.isEmpty()) l.add(Util.mm("<yellow>Rechts:</yellow> <gray>einstellen"));
        return Menu.glow(Menu.item(c.icon, Util.mm((c.enabled() ? "<green><bold>" : "<white><bold>") + "{0}", c.name()), l), c.enabled());
    }

    /** Eine Kategorie mit allen Challenges. */
    public static final class Listing extends Menu {
        private final Category cat;

        public Listing(Player p, Category cat) {
            super(p, 6, Util.mm("<dark_gray>{0}", Lang.t(cat.title)));
            this.cat = cat;
        }

        @Override protected void draw() {
            list(pl().challenges.in(cat), (slot, c) -> set(slot, icon(c), k -> {
                if (cat == Category.EIGENE && k == org.bukkit.event.inventory.ClickType.DROP) {
                    if (may("manage.custom")) new Confirm(player, Util.mm("<red>{0} löschen?", c.name()), () -> { Blueprint.delete(c); new Listing(player, cat).open(); }, this::open).open();
                } else if (k.isRightClick() && !c.settings.isEmpty()) new Edit(player, c, this).open();
                else if (may(Perm.of(c))) { pl().challenges.toggle(c); refresh(); }
            }));
            back(45, () -> (cat.isRule() ? new Settings(player) : new Main(player)).open());
            if (cat == Category.EIGENE) set(49, item(Material.LIME_DYE, Util.mm("<green><bold>Neue Challenge bauen"), Util.mm("<gray>Auslöser und Aktion kombinieren"), Util.mm("<gray>Löschen: <white>Q</white> auf einer Challenge")), k -> { if (may("manage.custom")) new Builder(player).open(); });
        }
    }

    public static final class Active extends Menu {
        public Active(Player p) { super(p, 6, Util.mm("<dark_gray>Aktive Challenges")); }

        @Override protected void draw() {
            list(pl().challenges.all().stream().filter(x -> x.enabled() && !(x instanceof Goal)).toList(), (slot, c) -> set(slot, icon(c), k -> {
                if (k.isRightClick() && !c.settings.isEmpty()) new Edit(player, c, this).open();
                else if (may(Perm.of(c))) { pl().challenges.toggle(c); refresh(); }
            }));
            back(45, () -> new Main(player).open());
        }
    }

    /** Einstellungen einer Challenge. */
    public static final class Edit extends Menu {
        private final Challenge c;
        private final Menu parent;

        public Edit(Player p, Challenge c, Menu parent) {
            super(p, 4, Util.mm("<dark_gray>{0}", c.name()));
            this.c = c;
            this.parent = parent;
        }

        @Override protected void draw() {
            set(4, icon(c), k -> { if (may(Perm.of(c))) { pl().challenges.toggle(c); refresh(); } });
            int slot = 9;
            for (Setting s : c.settings) {
                if (slot > 26) break;
                List<Component> l = new ArrayList<>();
                l.add(Util.mm("<gray>Wert: <gold>{0}", s.text()));
                l.add(Component.empty());
                if (s.choices != null) for (int i = 0; i < s.choices.length; i++) l.add(Util.mm(i == s.get() ? "<green>› {0}" : "<dark_gray>  {0}", Lang.t(s.choices[i])));
                else {
                    l.add(Util.mm("<yellow>Links / Rechts:</yellow> <gray>+{0} / -{0}", s.step));
                    l.add(Util.mm("<yellow>Mit Shift:</yellow> <gray>zehnfach"));
                    l.add(Util.mm("<yellow>Q:</yellow> <gray>Wert eintippen"));
                }
                Material m = s.choices == null ? Material.REPEATER : s.on() ? Material.LIME_DYE : Material.GRAY_DYE;
                set(slot++, item(m, Util.mm("<yellow>{0}", s.label()), l), k -> {
                    if (!may(Perm.of(c))) return;
                    if (k == org.bukkit.event.inventory.ClickType.DROP && s.choices == null) {
                        ChatInput.ask(player, Lang.t("Neuer Wert für <gold>{0}</gold> ({1} - {2}):", s.label(), s.min, s.max), t -> {
                            try { s.set(Integer.parseInt(t)); } catch (NumberFormatException e) { Util.tell(player, "<red>Das ist keine Zahl."); }
                            open();
                        });
                        return;
                    }
                    s.shift(k.isRightClick() ? -1 : 1, k.isShiftClick());
                    refresh();
                });
            }
            back(27, () -> parent.open());
            if (c.options != null) set(33, item(Material.HOPPER, Util.mm("<yellow>Einträge auswählen"), Util.mm("<gray>Einzelne Mobs, Items usw. weglassen"), Util.mm("<gray>Abgewählt: <white>{0}", c.without().size())), k -> new Options(player, c, this).open());
            set(31, item(Material.BUCKET, Util.mm("<yellow>Standardwerte")), k -> { if (may(Perm.of(c))) { c.settings.forEach(s -> s.set(s.def)); refresh(); } });
        }
    }

    /** Einzelne Mobs, Items, Biome ... einer Challenge abwählen. */
    public static final class Options extends Menu {
        private final Challenge c;
        private final Menu parent;
        private final List<Challenge.Option> all;
        private boolean onlyOff;

        public Options(Player p, Challenge c, Menu parent) {
            super(p, 6, Util.mm("<dark_gray>{0}", c.name()));
            this.c = c;
            this.parent = parent;
            this.all = c.options.get();
        }

        @Override protected void draw() {
            list(all.stream().filter(o -> !onlyOff || c.without().contains(o.key())).toList(), (slot, o) -> {
                boolean off = c.without().contains(o.key());
                set(slot, glow(item(off ? Material.GRAY_DYE : o.entry().icon(), Util.mm(off ? "<gray><strikethrough>{0}" : "<white>{0}", o.entry().name()), Util.mm(off ? "<red>✘ Zählt nicht" : "<green>✔ Zählt"), Util.mm("<gray>Klick zum Umschalten")), !off), k -> {
                    if (may(Perm.of(c))) { c.without(List.of(o.key()), !off); refresh(); }
                });
            });
            back(45, () -> parent.open());
            set(52, item(Material.REDSTONE_TORCH, Util.mm(onlyOff ? "<yellow>Alle zeigen" : "<yellow>Nur abgewählte zeigen")), k -> { onlyOff = !onlyOff; page = 0; refresh(); });
            set(53, item(Material.MILK_BUCKET, Util.mm("<yellow>Alle wieder auswählen")), k -> { if (may(Perm.of(c))) { c.without(List.copyOf(c.without()), false); refresh(); } });
        }
    }

    // ---- Ziele ----

    public static final class GoalGroups extends Menu {
        public GoalGroups(Player p) { super(p, 3, Util.mm("<dark_gray>Ziel wählen")); }

        @Override protected void draw() {
            int slot = 10;
            Goal cur = pl().challenges.goal();
            for (Goal.Group g : Goal.Group.values()) {
                set(slot, glow(item(g.icon, name("<gold><bold>", g.title), Util.mm("<gray>{0} Ziele", pl().challenges.goals(g).size()), cur.group == g ? Util.mm("<green>Aktiv: {0}", cur.name()) : Component.empty()), cur.group == g), k -> new GoalList(player, g).open());
                slot++;
            }
            set(16, item(Material.WRITTEN_BOOK, Util.mm("<yellow>Übersicht"), Util.mm("<gray>Wie /overview")), k -> new Entries(player).open());
            back(18, () -> new Main(player).open());
        }
    }

    public static final class GoalList extends Menu {
        private final Goal.Group group;

        public GoalList(Player p, Goal.Group g) {
            super(p, 6, Util.mm("<dark_gray>{0}", Lang.t(g.title)));
            group = g;
        }

        @Override protected void draw() {
            list(pl().challenges.goals(group), (slot, g) -> set(slot, icon(g), k -> {
                if (k.isRightClick() && !g.settings.isEmpty()) new Edit(player, g, this).open();
                else if (may("manage.goal")) { pl().challenges.select(g); refresh(); }
            }));
            back(45, () -> new GoalGroups(player).open());
        }
    }

    /** /goal: alle Einträge und wer sie schon hat. */
    public static final class Entries extends Menu {
        private List<Goal.Entry> entries;
        private final boolean bingo;
        private int filter;

        public Entries(Player p) {
            super(p, 6, Util.mm("<dark_gray>{0}", pl().challenges.goal().name()));
            entries = pl().challenges.goal().entries.get();
            bingo = pl().challenges.goal().id.equals("battle_bingo");
        }

        @Override protected void draw() {
            Goal g = pl().challenges.goal();
            entries = g.entries.get();
            if (bingo && entries.size() == 25) for (int i = 0; i < 25; i++) set(i / 5 * 9 + 2 + i % 5, entry(entries.get(i)), null);
            else {
                list(entries.stream().filter(e -> filter == 0 || filter == 1 == !e.who().isEmpty()).toList(), (slot, e) -> set(slot, entry(e), null));
                String[] names = {"Alles", "Geschafft", "Offen"};
                set(46, item(Material.HOPPER, Util.mm("<yellow>Anzeigen: <white>{0}", Lang.t(names[filter])), Util.mm("<gray>Klick: Alles, Geschafft, Offen")), k -> { filter = (filter + 1) % 3; page = 0; refresh(); });
            }
            Setting mode = g.options == null ? null : g.settings.stream().filter(s -> s.key.equals("reihenfolge")).findFirst().orElse(null);
            if (mode != null) set(52, item(mode.on() ? Material.COMPASS : Material.FEATHER, Util.mm("<yellow>Modus umschalten"), Util.mm(mode.on() ? "<dark_gray>  {0}" : "<green>› {0}", Lang.t(mode.choices[0])), Util.mm(mode.on() ? "<green>› {0}" : "<dark_gray>  {0}", Lang.t(mode.choices[1]))), k -> { if (may("manage.goal")) { mode.shift(1, false); refresh(); } });
            back(45, () -> new Main(player).open());
            long done = entries.stream().filter(e -> !e.who().isEmpty()).count();
            List<Component> l = new ArrayList<>(wrap("<gray>", g.desc()));
            if (g.status != null) l.add(g.status.apply(player));
            else if (!entries.isEmpty()) l.add(Util.mm("<gold>{0} von {1}", done, entries.size()));
            set(49, item(g.icon, Util.mm("<gold><bold>{0}", g.name()), l), null);
            if (entries.isEmpty()) set(22, item(Material.LIGHT_GRAY_DYE, Util.mm("<gray>Noch keine Einträge")), null);
        }

        private ItemStack entry(Goal.Entry e) {
            List<Component> l = new ArrayList<>();
            if (e.current()) l.add(Util.mm("<yellow>› Aktuell gesucht"));
            else if (e.who().isEmpty()) l.add(Util.mm("<red>✘ Offen"));
            e.who().forEach(w -> l.add(Util.mm("<green>✔ {0}", w)));
            return glow(item(e.icon(), Util.mm(e.current() ? "<yellow>{0}" : e.who().isEmpty() ? "<white>{0}" : "<green>{0}", e.name()), l), !e.who().isEmpty() || e.current());
        }
    }

    // ---- Timer ----

    public static final class TimerMenu extends Menu {
        public TimerMenu(Player p) { super(p, 4, Util.mm("<dark_gray>Timer")); }

        @Override protected void draw() {
            GameTimer t = pl().timer;
            set(4, item(Material.CLOCK, t.text(), Util.mm(t.down() ? "<gray>Zählt <white>runter" : "<gray>Zählt <white>hoch")), null);
            button(11, t.started() ? Material.ORANGE_DYE : Material.LIME_DYE, t.started() ? "<gold>Pausieren" : "<green>Starten", () -> { if (t.started()) t.pause(); else t.start(); });
            button(12, Material.HOPPER, "<yellow>Richtung wechseln", () -> t.direction(!t.down()));
            set(13, item(Material.NAME_TAG, Util.mm("<yellow>Zeit eintippen"), Util.mm("<gray>Zum Beispiel 1h30m oder 90m")), k -> {
                if (may("manage.timer")) ChatInput.ask(player, "Welche Zeit? Zum Beispiel <gold>1h30m</gold>:", s -> { long v = Util.parseTime(s); if (v < 0) Util.tell(player, "<red>Diese Zeit verstehe ich nicht."); else t.set(v); open(); });
            });
            String[] modes = {"Actionbar", "Bossbar", "Beides"};
            int m = Compat.clamp(pl().store.settings.getInt("timer.anzeige", 0), 0, 2);
            set(14, item(Material.PAINTING, Util.mm("<yellow>Anzeige: <white>{0}", Lang.t(modes[m]))), k -> { if (may("manage.timer")) { pl().store.settings.set("timer.anzeige", (m + 1) % 3); refresh(); } });
            set(15, item(Material.BARRIER, Util.mm("<red>Zurücksetzen"), Util.mm("<gray>Timer und Fortschritt auf Anfang")), k -> { if (may("manage.round")) new Confirm(player, Util.mm("<red>Timer und Fortschritt löschen?"), () -> { pl().game.reset(); new TimerMenu(player).open(); }, this::open).open(); });
            int[] step = {-3600, -600, -60, 60, 600, 3600};
            for (int i = 0; i < 6; i++) { int s = step[i]; button(i < 3 ? 19 + i : 20 + i, s < 0 ? Material.RED_CONCRETE : Material.GREEN_CONCRETE, (s < 0 ? "<red>- " : "<green>+ ") + Util.time(Math.abs(s)), () -> t.set(t.seconds() + s)); }
            back(27, () -> new Main(player).open());
        }

        private void button(int slot, Material m, String name, Runnable r) { set(slot, item(m, Util.mm(name)), k -> { if (may("manage.timer")) { r.run(); refresh(); } }); }
    }

    // ---- Einstellungen ----

    public static final class Settings extends Menu {
        public Settings(Player p) { super(p, 4, Util.mm("<dark_gray>Einstellungen")); }

        @Override protected void draw() {
            int[] slots = {10, 11, 12, 13, 14, 15, 16, 19};
            int i = 0;
            for (Category cat : Category.values()) {
                if (!cat.isRule()) continue;
                List<Challenge> l = pl().challenges.in(cat);
                set(slots[i++], item(cat.icon, name("<yellow><bold>", cat.title), Util.mm("<gray>{0}", Lang.t(cat.desc)), Util.mm("<gray>Aktiv: <white>{0} von {1}", l.stream().filter(Challenge::enabled).count(), l.size())), k -> new Listing(player, cat).open());
            }
            set(slots[i++], item(Material.DIAMOND_BLOCK, Util.mm("<yellow><bold>Items & Blöcke"), Util.mm("<gray>Nimm einzelne Items aus dem Spiel"), Util.mm("<gray>Gesperrt: <white>{0}", pl().store.settings.getStringList("gesperrte-items").size())), k -> new Items(player).open());
            set(slots[i], item(Material.CACTUS, Util.mm("<yellow><bold>Schaden"), Util.mm("<gray>Schalte einzelne Schadensarten ab"), Util.mm("<gray>Abgeschaltet: <white>{0}", pl().store.settings.getStringList("gesperrter-schaden").size())), k -> new DamageTypes(player).open());
            back(27, () -> new Main(player).open());
        }
    }

    private static void flip(String key, String value) {
        List<String> l = pl().store.settings.getStringList(key);
        if (!l.remove(value)) l.add(value);
        pl().store.settings.set(key, l);
    }

    public static final class Items extends Menu {
        private String filter = "";
        private boolean onlyBlocked;

        public Items(Player p) { super(p, 6, Util.mm("<dark_gray>Items & Blöcke")); }

        @Override protected void draw() {
            Set<String> no = new HashSet<>(pl().store.settings.getStringList("gesperrte-items"));
            List<Material> all = Arrays.stream(Material.values()).filter(m -> !m.isLegacy() && m.isItem() && !m.isAir()).filter(m -> m.name().contains(filter) && (!onlyBlocked || no.contains(m.name()))).toList();
            list(all, (slot, m) -> {
                boolean b = no.contains(m.name());
                ItemStack i = new ItemStack(m);
                i.editMeta(x -> { x.lore(List.of(Util.plain(b ? "<red>✘ Gesperrt" : "<green>✔ Erlaubt"), Util.plain("<gray>Klick zum Umschalten"))); if (b) Compat.glint(x); });
                set(slot, i, k -> { if (may("manage.items")) { flip("gesperrte-items", m.name()); refresh(); } });
            });
            back(45, () -> new Settings(player).open());
            set(46, item(Material.SPYGLASS, Util.mm("<yellow>Suchen"), Util.mm("<gray>Filter: <white>{0}", filter.isEmpty() ? "-" : filter)), k -> ChatInput.ask(player, "Wonach suchen? (englischer Item-Name, <gold>-</gold> für alles)", s -> { filter = s.equals("-") ? "" : s.toUpperCase().replace(' ', '_'); page = 0; open(); }));
            set(52, item(Material.REDSTONE_TORCH, Util.mm(onlyBlocked ? "<yellow>Alle zeigen" : "<yellow>Nur gesperrte zeigen")), k -> { onlyBlocked = !onlyBlocked; page = 0; refresh(); });
            set(53, item(Material.MILK_BUCKET, Util.mm("<yellow>Alle wieder erlauben")), k -> { if (may("manage.items")) { pl().store.settings.set("gesperrte-items", null); refresh(); } });
        }
    }

    public static final class DamageTypes extends Menu {
        public DamageTypes(Player p) { super(p, 6, Util.mm("<dark_gray>Schadensarten")); }

        @Override protected void draw() {
            List<String> no = pl().store.settings.getStringList("gesperrter-schaden");
            Map<EntityDamageEvent.DamageCause, String> names = Goals.deathNames();
            list(List.copyOf(names.keySet()), (slot, c) -> {
                boolean off = no.contains(c.name());
                set(slot, item(off ? Material.GRAY_DYE : Material.RED_DYE, Util.mm("<white>{0}", Lang.t(names.get(c))), Util.mm(off ? "<green>Macht keinen Schaden" : "<red>Macht Schaden")), k -> { if (may("manage.items")) { flip("gesperrter-schaden", c.name()); refresh(); } });
            });
            back(45, () -> new Settings(player).open());
        }
    }

    // ---- Welten, Teams, Bestätigung ----

    public static final class WorldMenu extends Menu {
        public WorldMenu(Player p) { super(p, 6, Util.mm("<dark_gray>Weltgenerator")); }

        @Override protected void draw() {
            list(List.copyOf(Generators.all()), (slot, t) -> {
                List<Component> l = new ArrayList<>(wrap("<gray>", Lang.t(t.desc())));
                l.add(Component.empty());
                l.add(Util.mm("<yellow>Klick:</yellow> <gray>erstellen und alle hinbringen"));
                set(slot, item(t.icon(), name("<green><bold>", t.name()), l), k -> { if (may("manage.worlds")) new Confirm(player, Util.mm("<green>Welt erstellen?"), () -> { player.closeInventory(); pl().worlds.create(t); }, this::open).open(); });
            });
            back(45, () -> new Main(player).open());
            set(49, item(Material.RED_BED, Util.mm("<yellow>Zurück zur Hauptwelt")), k -> { if (may("manage.worlds")) { player.closeInventory(); pl().worlds.home(); } });
            set(53, item(Material.TNT, Util.mm("<red><bold>Hauptwelt zurücksetzen"), Util.mm("<gray>Löscht alle Welten und startet den Server"), Util.mm("<gray>mit einem neuen Seed neu")), k -> { if (may("manage.worldreset")) new Confirm(player, Util.mm("<red>Wirklich ALLE Welten löschen?"), () -> pl().worlds.reset(), this::open).open(); });
        }
    }

    public static final class PresetMenu extends Menu {
        public PresetMenu(Player p) { super(p, 6, Util.mm("<dark_gray>Vorlagen")); }

        @Override protected void draw() {
            list(pl().presets.all(), (slot, v) -> {
                List<Component> l = new ArrayList<>();
                if (v.builtin()) l.add(Util.mm("<gray>Mitgeliefert"));
                l.add(Util.mm("<yellow>Links:</yellow> <gray>laden"));
                l.add(Util.mm("<yellow>Rechts:</yellow> <gray>Code zum Teilen"));
                if (!v.builtin()) l.add(Util.mm("<yellow>Q:</yellow> <gray>löschen"));
                set(slot, item(v.builtin() ? Material.BOOK : Material.WRITTEN_BOOK, Util.mm("<gold>{0}", v.name()), l), k -> {
                    if (!may("manage.presets")) return;
                    if (k == org.bukkit.event.inventory.ClickType.DROP) {
                        if (!v.builtin()) new Confirm(player, Util.mm("<red>{0} löschen?", v.name()), () -> { pl().presets.delete(v.id()); new PresetMenu(player).open(); }, this::open).open();
                    } else if (k.isRightClick()) {
                        player.closeInventory();
                        Util.tell(player, "Code für <gold>{0}</gold>: <click:copy_to_clipboard:'{1}'><yellow>[Klicken zum Kopieren]</click>", v.name(), v.code());
                    } else new Confirm(player, Util.mm("<yellow>{0} laden?", v.name()), () -> { player.closeInventory(); pl().presets.load(v); }, this::open).open();
                });
            });
            back(45, () -> new Main(player).open());
            set(49, item(Material.LIME_DYE, Util.mm("<green><bold>Aktuellen Stand speichern"), Util.mm("<gray>Ziel, Challenges, Regeln und Einstellungen")), k -> {
                if (may("manage.presets")) ChatInput.ask(player, "Wie soll die Vorlage heißen?", s -> {
                    try { Util.tell(player, "Vorlage gespeichert: <gold>{0}", pl().presets.save(s, pl().presets.capture()).name()); } catch (IllegalArgumentException e) { Util.tell(player, "<red>{0}", e.getMessage()); }
                    open();
                });
            });
        }
    }

    public static final class TeamMenu extends Menu {
        public TeamMenu(Player p) { super(p, 3, Util.mm("<dark_gray>Teams")); }

        @Override protected void draw() {
            Teams t = pl().teams;
            int slot = 9;
            for (Teams.Color c : Teams.Color.values()) {
                List<Component> l = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) if (t.of(p.getUniqueId()) == c) l.add(Util.mm("<gray>• <white>{0}", p.getName()));
                if (l.isEmpty()) l.add(Util.mm("<gray>Leer"));
                set(slot++, glow(item(c.wool, Util.mm("Team {0}", Lang.t(c.title)).color(c.color), l), t.of(player.getUniqueId()) == c), k -> { if (may("use.teams")) { t.set(player, c); refresh(); } });
            }
            set(17, item(Material.BARRIER, Util.mm("<yellow>Allein spielen")), k -> { if (may("use.teams")) { t.set(player, null); refresh(); } });
            back(18, () -> new Main(player).open());
            set(22, item(Material.ENDER_PEARL, Util.mm("<light_purple>Zufällig verteilen"), Util.mm("<yellow>Links:</yellow> <gray>zwei Teams"), Util.mm("<yellow>Rechts:</yellow> <gray>vier Teams")), k -> { if (may("manage.teams")) { t.shuffle(k.isRightClick() ? 4 : 2); refresh(); } });
            set(26, item(Material.LAVA_BUCKET, Util.mm("<red>Alle Teams auflösen")), k -> { if (may("manage.teams")) { pl().store.state.set("teams", null); refresh(); } });
        }
    }

    public static final class Confirm extends Menu {
        private final Component question;
        private final Runnable yes, no;

        public Confirm(Player p, Component question, Runnable yes, Runnable no) {
            super(p, 3, question);
            this.question = question;
            this.yes = yes;
            this.no = no;
        }

        @Override protected void draw() {
            set(11, item(Material.LIME_CONCRETE, Util.mm("<green><bold>Ja"), question), k -> yes.run());
            set(15, item(Material.RED_CONCRETE, Util.mm("<red><bold>Nein")), k -> no.run());
        }
    }

    // ---- Baukasten ----

    public static final class Builder extends Menu {
        private static final String[] TARGET_NAMES = {"Der Auslöser selbst", "Alle Spieler", "Alle anderen", "Ein zufälliger Spieler"};
        private String title = "";
        private Triggers.Trigger trigger;
        private Actions.Action action;
        private int target;

        public Builder(Player p) { super(p, 3, Util.mm("<dark_gray>Neue Challenge")); }

        @Override protected void draw() {
            set(10, item(Material.NAME_TAG, Util.mm("<yellow>Name: <white>{0}", title.isEmpty() ? "-" : title), Util.mm("<gray>Klick zum Eintippen")), k -> ChatInput.ask(player, "Wie soll die Challenge heißen?", s -> { title = s.replaceAll("[<>\\\\]", ""); if (title.length() > 40) title = title.substring(0, 40); open(); }));
            set(12, item(trigger == null ? Material.LIGHT_GRAY_DYE : trigger.icon(), Util.mm("<yellow>Wenn: <white>{0}", trigger == null ? "-" : Lang.t(trigger.name()))), k -> new Pick<>(player, "Auslöser wählen", List.copyOf(Triggers.all()), t -> item(t.icon(), name("<yellow>", t.name())), t -> { trigger = t; open(); }, this::open).open());
            set(13, item(action == null ? Material.LIGHT_GRAY_DYE : action.icon(), Util.mm("<yellow>Dann: <white>{0}", action == null ? "-" : Lang.t(action.name()))), k -> new Pick<>(player, "Aktion wählen", List.copyOf(Actions.all()), a -> item(a.icon(), name("<yellow>", a.name())), a -> { action = a; open(); }, this::open).open());
            set(14, item(Material.PLAYER_HEAD, Util.mm("<yellow>Trifft: <white>{0}", Lang.t(TARGET_NAMES[target]))), k -> { target = (target + 1) % TARGET_NAMES.length; refresh(); });
            boolean ready = trigger != null && action != null;
            set(16, item(ready ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE, Util.mm(ready ? "<green><bold>Speichern und einschalten" : "<gray>Erst Auslöser und Aktion wählen"), Util.mm("<gray>Menge, Chance und Werte danach per Rechtsklick")), k -> { if (ready && may("manage.custom")) save(); });
            back(18, () -> new Listing(player, Category.EIGENE).open());
        }

        private void save() {
            Blueprint.create(title, List.of(trigger.id()), List.of(Map.of("typ", action.id(), "wert", action.def(), "ziel", Blueprint.TARGETS.get(target))), trigger.every(), 100);
            new Listing(player, Category.EIGENE).open();
        }

    }

    static final class Pick<T> extends Menu {
        private final List<T> all;
        private final java.util.function.Function<T, ItemStack> icon;
        private final java.util.function.Consumer<T> chosen;
        private final Runnable cancel;

        Pick(Player p, String title, List<T> all, java.util.function.Function<T, ItemStack> icon, java.util.function.Consumer<T> chosen, Runnable cancel) {
            super(p, 6, Util.mm("<dark_gray>{0}", Lang.t(title)));
            this.all = all;
            this.icon = icon;
            this.chosen = chosen;
            this.cancel = cancel;
        }

        @Override protected void draw() {
            list(all, (slot, t) -> set(slot, icon.apply(t), k -> chosen.accept(t)));
            back(45, cancel);
        }
    }
}
