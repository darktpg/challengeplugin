package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Targets.Target;
import de.challengeplugin.content.Targets.Type;
import de.challengeplugin.core.*;
import de.challengeplugin.core.Goal.Entry;
import de.challengeplugin.core.Goal.Group;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Jeder arbeitet auf Zeit zufällige Aufgaben ab, bekommt nach jeder eine neue und hat begrenzt Joker. */
public final class ForceBattles {
    private ForceBattles() {}

    private static ChallengePlugin pl() { return ChallengePlugin.get(); }

    public static void register(ChallengeManager m) {
        battle(m, "battle_item", "Force Item Battle", Material.DIAMOND, "Besorge das vorgeschlagene Item, dann kommt sofort das nächste", 0, Type.ITEM);
        battle(m, "battle_block", "Force Block Battle", Material.GRASS_BLOCK, "Stelle dich auf den vorgeschlagenen Block", 0, Type.BLOCK);
        battle(m, "battle_mob", "Force Mob Battle", Material.ZOMBIE_HEAD, "Töte den vorgeschlagenen Mob", 0, Type.MOB);
        battle(m, "battle_biom", "Force Biom Battle", Material.CHERRY_SAPLING, "Erreiche das vorgeschlagene Biom", 0, Type.BIOM);
        battle(m, "battle_advancement", "Force Advancement Battle", Material.KNOWLEDGE_BOOK, "Schaffe das vorgeschlagene Advancement", 0, Type.ADVANCEMENT);
        battle(m, "battle_hoehe", "Force Höhen Battle", Material.FEATHER, "Erreiche genau die vorgeschlagene Höhe", 0, Type.HOEHE);
        battle(m, "battle_koordinaten", "Force Koordinaten Battle", Material.COMPASS, "Laufe zu den vorgeschlagenen Koordinaten", 0, Type.KOORDINATEN);
        battle(m, "battle_essen", "Force Food Battle", Material.COOKED_BEEF, "Iss das vorgeschlagene Essen", 0, Type.ESSEN);
        battle(m, "battle_craften", "Force Crafting Battle", Material.CRAFTING_TABLE, "Crafte das vorgeschlagene Item", 0, Type.CRAFTEN);
        battle(m, "battle_struktur", "Force Struktur Battle", Material.BELL, "Finde das vorgeschlagene Bauwerk, zum Beispiel ein Dorf oder Schiffswrack", 0, Type.STRUKTUR);
        battle(m, "battle_schaden", "Force Damage Battle", Material.REDSTONE, "Erleide die vorgeschlagene Menge Schaden auf einmal", 0, Type.SCHADEN);
        battle(m, "battle_extrem", "Extreme Force Battle", Material.NETHER_STAR, "Alles gemischt: Items, Blöcke, Mobs, Biome, Advancements, Höhen, Koordinaten, Essen, Crafting, Strukturen und Schaden", 1, Type.values());
        bingo(m);
    }

    private static void battle(ChallengeManager m, String id, String name, Material icon, String desc, int level, Type... types) {
        Goal g = new Goal(Group.BATTLE, id, name, icon, desc);
        Setting time = g.num("dauer", "Dauer", 60, 5, 1440, 5, " min");
        Setting jokers = g.num("joker", "Joker pro Spieler oder Team", 3, 0, 50, 1, "");
        Setting diff = g.choice("stufe", "Schwierigkeit", level, "Leicht", "Mittel", "Alles");
        Setting same = g.choice("aufgaben", "Aufgaben", 0, "Für jeden andere", "Für alle dieselben");
        Setting heads = g.bool("anzeige", "Aufgabe über dem Kopf zeigen", true);
        Setting jokerItem = g.bool("jokeritem", "Joker gibt das Item", true);
        Map<UUID, ItemDisplay> displays = g.map();
        g.duration = time::get;
        g.deathEnds = false;
        // Höhen, Koordinaten und Schaden allein haben nichts Einzelnes zum Abwählen.
        if (types.length > 1 || !Targets.options(2, types).isEmpty()) g.options = () -> Targets.options(diff.get(), types);

        class State {
            String base(Player p) { return "u." + pl().teams.unit(p); }

            Target current(Player p) {
                String k = base(p) + ".jetzt", s = g.state().getString(k);
                if (s != null) return Target.parse(s);
                Target t = next(p);
                g.state().set(k, t.toString());
                for (Player x : pl().teams.members(pl().teams.unit(p))) {
                    Util.title(x, Util.mm("<gold>{0}", t.name()), t.task(), 3);
                    x.sendMessage(Util.mm(Util.PREFIX).append(Util.mm("Neue Aufgabe - {0}", t.task())));
                }
                return t;
            }

            private Target next(Player p) {
                List<String> done = g.state().getStringList(base(p) + ".fertig");
                Set<String> seen = new HashSet<>();
                done.forEach(s -> seen.add(s.substring(s.indexOf('~') + 1)));
                Random r = new Random();
                Location around = p.getLocation();
                if (same.on()) {
                    if (!g.state().contains("seed")) g.state().set("seed", r.nextLong());
                    r = new Random(g.state().getLong("seed") + done.size() * 7919L);
                    around = pl().worlds.spawn();
                }
                Target t = null;
                // Keine Wiederholung und nichts, was sofort erledigt wäre; nach 200 Versuchen ist der Pool erschöpft.
                for (int i = 0; i < 200; i++) {
                    t = Targets.random(types, diff.get(), r, around, g.without());
                    if (!seen.contains(t.toString()) && (same.on() || !Targets.met(t, p))) break;
                }
                return t;
            }

            /** Vor dem Eintrag steht "1~" für geschafft und "J~" für einen Joker. */
            void complete(Player p, boolean joker) {
                String b = base(p);
                Target t = current(p);
                List<String> done = g.state().getStringList(b + ".fertig");
                done.add((joker ? "J~" : "1~") + t);
                g.state().set(b + ".fertig", done);
                g.state().set(b + ".jetzt", null);
                if (!joker) g.state().set(b + ".punkte", g.state().getInt(b + ".punkte") + 1);
                Component who = pl().teams.name(pl().teams.unit(p));
                pl().stats.event(joker ? RoundStats.Kind.JOKER : RoundStats.Kind.GESCHAFFT, t.name(), t.entry().image(), who, pl().teams.unit(p));
                Util.say(joker ? Util.mm("{0} <gray>überspringt <yellow>{1}", who, t.name())
                        : Util.mm("<green>✔ {0}<gray>: <white>{1} <gray>· <gold>{2} Punkte", who, t.name(), g.state().getInt(b + ".punkte")));
                for (Player x : pl().teams.members(pl().teams.unit(p))) Util.sound(x, joker ? Sound.ITEM_CHORUS_FRUIT_TELEPORT : Sound.ENTITY_PLAYER_LEVELUP, 1.3f);
                current(p);
            }

            int jokersLeft(Player p) { return jokers.get() - g.state().getInt(base(p) + ".joker"); }

            Map<String, Integer> points() {
                Map<String, Integer> r = new HashMap<>();
                ConfigurationSection s = g.state().getConfigurationSection("u");
                if (s != null) for (String u : s.getKeys(false)) r.put(u, s.getInt(u + ".punkte"));
                return r;
            }
        }
        State st = new State();

        g.everyPlayer(5, p -> { if (Targets.met(st.current(p), p)) st.complete(p, false); });
        Targets.listen(g, (p, got) -> { if (Targets.matches(st.current(p), got)) st.complete(p, false); });
        g.everyPlayer(10, p -> g.bar(p, Util.mm("{0} <dark_gray>|</dark_gray> <gold>{1} Punkte</gold> <dark_gray>|</dark_gray> <aqua>{2} Joker", st.current(p).task(),
                g.state().getInt(st.base(p) + ".punkte"), st.jokersLeft(p)), 1, BossBar.Color.YELLOW));

        g.joker = p -> {
            if (!g.active(p)) return false;
            if (st.jokersLeft(p) <= 0) {
                Util.tell(p, "<red>Keine Joker mehr übrig.");
                return false;
            }
            Target t = st.current(p);
            g.state().set(st.base(p) + ".joker", g.state().getInt(st.base(p) + ".joker") + 1);
            st.complete(p, true);
            if (jokerItem.on() && (t.type() == Type.ITEM || t.type() == Type.BLOCK || t.type() == Type.ESSEN)) Util.give(p, new ItemStack(Material.valueOf(t.key())));
            return true;
        };
        // Schleichen + F als schneller Joker, ohne einen Platz im Inventar zu belegen.
        g.on(PlayerSwapHandItemsEvent.class, e -> {
            if (!e.getPlayer().isSneaking()) return;
            e.setCancelled(true);
            g.joker.test(e.getPlayer());
        });
        g.skip = () -> {
            Set<String> units = new HashSet<>();
            for (Player p : Util.players()) if (units.add(pl().teams.unit(p))) st.complete(p, true);
        };

        // Schwebendes Icon: bewusst kein Passagier, denn damit ließen sich keine Portale benutzen.
        g.every(1, () -> {
            if (!heads.on()) {
                clear(displays);
                return;
            }
            for (Player p : Util.players()) {
                ItemDisplay d = displays.get(p.getUniqueId());
                Location l = p.getLocation().add(0, p.getHeight() + 0.7, 0);
                l.setPitch(0);
                if (d == null || !d.isValid() || d.getWorld() != p.getWorld()) {
                    if (d != null) d.remove();
                    d = p.getWorld().spawn(l, ItemDisplay.class, x -> {
                        x.setPersistent(false);
                        Compat.teleportDuration(x, 2);
                        x.setBillboard(Display.Billboard.VERTICAL);
                        x.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                    });
                    p.hideEntity(pl(), d);
                    displays.put(p.getUniqueId(), d);
                }
                d.teleport(l);
                Target t = st.current(p);
                if (d.getItemStack().getType() != t.icon()) d.setItemStack(Targets.display(t));
            }
            displays.entrySet().removeIf(e -> {
                Player p = Bukkit.getPlayer(e.getKey());
                if (p != null && g.active(p)) return false;
                e.getValue().remove();
                return true;
            });
        });
        g.onDisable(() -> clear(displays));
        g.always(PlayerQuitEvent.class, e -> { ItemDisplay d = displays.remove(e.getPlayer().getUniqueId()); if (d != null) d.remove(); });

        g.status = p -> Util.mm("<gold>{0} Punkte", g.state().getInt(st.base(p) + ".punkte"));
        g.timeUp = () -> {
            clear(displays);
            Goals.announce(g, st.points());
        };
        g.units = () -> {
            Set<String> l = new LinkedHashSet<>(st.points().keySet());
            for (Player p : Bukkit.getOnlinePlayers()) l.add(pl().teams.unit(p));
            return l;
        };
        g.view = u -> {
            String cur = g.state().getString("u." + u + ".jetzt");
            List<String> done = g.state().getStringList("u." + u + ".fertig");
            int points = g.state().getInt("u." + u + ".punkte");
            return new Goal.View(points, 0, points, jokers.get() - g.state().getInt("u." + u + ".joker"), cur == null ? null : Target.parse(cur).entry(), true,
                    Goals.last(done, 24).stream().map(s -> Target.parse(s.substring(2)).entry()).toList(), List.of(), List.of());
        };
        g.entries = () -> {
            List<Entry> l = new ArrayList<>();
            for (var e : Goals.ranking(st.points())) {
                Component who = pl().teams.name(e.getKey());
                l.add(new Entry(Material.PLAYER_HEAD, who, List.of(Util.mm("<gold>{0} Punkte", e.getValue())), false));
                String cur = g.state().getString("u." + e.getKey() + ".jetzt");
                if (cur != null) l.add(Target.parse(cur).entry().with(List.of(), true));
                for (String s : g.state().getStringList("u." + e.getKey() + ".fertig")) {
                    Target t = Target.parse(s.substring(2));
                    l.add(t.entry().with(List.of(s.startsWith("J") ? Util.mm("{0} <aqua>(Joker)", who) : who), false));
                }
            }
            return l;
        };
        m.register(g);
    }

    private static void clear(Map<UUID, ItemDisplay> displays) {
        displays.values().forEach(ItemDisplay::remove);
        displays.clear();
    }

    private static void bingo(ChallengeManager m) {
        Goal g = new Goal(Group.BATTLE, "battle_bingo", "Bingo", Material.PAINTING, "Alle haben dieselbe Karte mit 25 Items. Wer zuerst genug Reihen voll hat, gewinnt. Karte: /goal");
        Setting rows = g.num("reihen", "Reihen zum Sieg", 1, 1, 12, 1, "");
        Setting diff = g.choice("stufe", "Schwierigkeit", 0, "Leicht", "Mittel", "Alles");
        Setting lock = g.choice("modus", "Modus", 0, "Normal", "Lockout: ein Feld zählt nur für den Ersten");
        g.deathEnds = false;
        g.options = () -> Targets.options(diff.get(), Type.ITEM);
        Progress done = new Progress(g);
        java.util.function.Supplier<List<String>> card = () -> {
            List<String> l = g.state().getStringList("karte");
            if (l.size() == 25) return l;
            List<Material> pool = new ArrayList<>(Pools.items(diff.get()));
            pool.removeIf(x -> g.without().contains("ITEM|" + x.name()));
            // Eine Karte braucht 25 Felder; notfalls mit abgewählten Items auffüllen.
            if (pool.size() < 25) pool = new ArrayList<>(Pools.items(diff.get()));
            Collections.shuffle(pool);
            l = pool.stream().limit(25).map(Enum::name).toList();
            g.state().set("karte", l);
            return l;
        };
        g.everyPlayer(10, p -> {
            String u = pl().teams.unit(p);
            List<String> c = card.get();
            for (ItemStack i : Util.items(p)) {
                String k = i.getType().name();
                if (!c.contains(k) || done.of(u).contains(k)) continue;
                if (lock.on() && done.units().stream().anyMatch(o -> done.of(o).contains(k))) continue;
                done.add(u, k);
                int n = lines(c, done.of(u));
                pl().stats.event(RoundStats.Kind.GESCHAFFT, Component.translatable(i.getType()), "item/" + k, pl().teams.name(u), u);
                Util.say("<green>✔ {0}<gray>: <white>{1} <gray>({2}/25, {3} Reihen)", pl().teams.name(u), Component.translatable(i.getType()), done.of(u).size(), n);
                Util.sound(p, Sound.ENTITY_PLAYER_LEVELUP, 1.3f);
                if (n >= rows.get() || lock.on() && done.of(u).size() >= 13) {
                    g.win(pl().teams.name(u));
                    return;
                }
            }
        });
        g.everyPlayer(20, p -> {
            Set<String> d = done.of(pl().teams.unit(p));
            g.bar(p, Util.mm("<gold>Bingo</gold> <gray>{0}/25 · {1} von {2} Reihen · /goal", d.size(), lines(card.get(), d), rows.get()), d.size() / 25.0, BossBar.Color.GREEN);
        });
        g.units = () -> {
            Set<String> l = new LinkedHashSet<>(done.units());
            for (Player p : Bukkit.getOnlinePlayers()) l.add(pl().teams.unit(p));
            return l;
        };
        java.util.function.Function<String, Entry> cell = k -> new Entry(Material.valueOf(k), Component.translatable(Material.valueOf(k)), List.of(), false);
        g.view = u -> {
            List<String> c = card.get();
            Set<String> d = done.of(u);
            return new Goal.View(d.size(), 25, lines(c, d), -1, null, false, Goals.last(d, 24).stream().map(cell).toList(), c.stream().filter(k -> !d.contains(k)).map(cell).toList(),
                    c.stream().map(k -> cell.apply(k).with(d.contains(k) ? List.of(Component.empty()) : List.of(), false)).toList());
        };
        g.entries = () -> card.get().stream().map(k -> new Entry(Material.valueOf(k), Component.translatable(Material.valueOf(k)),
                done.units().stream().filter(u -> done.of(u).contains(k)).map(pl().teams::name).toList(), false)).toList();
        m.register(g);
    }

    static int lines(List<String> c, Set<String> d) {
        int n = 0;
        boolean a = true, b = true;
        for (int i = 0; i < 5; i++) {
            boolean row = true, col = true;
            for (int j = 0; j < 5; j++) {
                row &= d.contains(c.get(i * 5 + j));
                col &= d.contains(c.get(j * 5 + i));
            }
            if (row) n++;
            if (col) n++;
            a &= d.contains(c.get(i * 6));
            b &= d.contains(c.get(i * 4 + 4));
        }
        return n + (a ? 1 : 0) + (b ? 1 : 0);
    }
}
