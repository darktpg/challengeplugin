package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Targets.Target;
import de.challengeplugin.content.Targets.Type;
import de.challengeplugin.core.*;
import de.challengeplugin.core.Goal.Entry;
import de.challengeplugin.core.Goal.Group;
import de.challengeplugin.menu.Menu;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

/** Ziele mit eigener Rundenlogik: Manhunt und K.-o.-Battle. */
public final class SpecialGoals {
    private SpecialGoals() {}

    private static ChallengePlugin pl() { return ChallengePlugin.get(); }

    public static void register(ChallengeManager m) {
        manhunt(m);
        knockout(m);
    }

    // ---- Manhunt ----

    private static void manhunt(ChallengeManager m) {
        Goal g = new Goal(Group.SONSTIGE, "ziel_manhunt", "Manhunt", Material.COMPASS, "Speedrunner müssen den Enderdrachen töten, Jäger mit Kompass müssen sie vorher erwischen");
        Setting who = g.choice("auswahl", "Speedrunner sind", 0, "Zufällige Spieler", "Alle in Team Blau");
        Setting count = g.num("anzahl", "Anzahl zufälliger Speedrunner", 1, 1, 20, 1, "");
        Setting head = g.num("vorsprung", "Vorsprung", 30, 0, 600, 5, " s");
        Setting track = g.choice("ortung", "Kompass", 0, "Zeigt die Richtung", "Zeigt Richtung und Entfernung");
        g.deathEnds = false;
        NamespacedKey key = new NamespacedKey(pl(), "jagdkompass");
        // Letzter bekannter Ort je Welt: Im Nether zeigt der Kompass so auf das Portal in der Oberwelt.
        Map<String, Location> seen = g.map();

        java.util.function.Predicate<Player> runner = p -> "R".equals(g.state().getString("rolle." + p.getUniqueId()));
        java.util.function.Predicate<Player> out = p -> g.state().getStringList("raus").contains(p.getUniqueId().toString());
        java.util.function.Predicate<ItemStack> isCompass = i -> !Util.empty(i) && i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
        java.util.function.Consumer<Player> tell = p -> {
            boolean r = runner.test(p);
            Util.title(p, Util.mm(r ? "<aqua><bold>Speedrunner" : "<red><bold>Jäger"), Util.mm(r ? "<gray>Töte den Enderdrachen" : "<gray>Fang die Speedrunner"), 4);
        };

        g.every(20, () -> {
            List<Player> all = g.players();
            if (all.isEmpty()) return;
            if (!g.state().contains("rolle")) {
                if (all.size() < 2) {
                    all.forEach(p -> g.bar(p, Util.mm("<yellow>Manhunt braucht mindestens zwei Spieler"), 1, BossBar.Color.YELLOW));
                    return;
                }
                List<Player> mix = new ArrayList<>(all);
                Collections.shuffle(mix);
                List<Player> run = who.on() ? mix.stream().filter(p -> pl().teams.of(p.getUniqueId()) == Teams.Color.BLAU).toList() : mix.subList(0, Math.min(count.get(), mix.size() - 1));
                if (run.isEmpty() || run.size() == mix.size()) {
                    all.forEach(p -> g.bar(p, Util.mm("<yellow>Team Blau braucht Spieler, und mindestens einer muss jagen"), 1, BossBar.Color.YELLOW));
                    return;
                }
                for (Player p : mix) g.state().set("rolle." + p.getUniqueId(), run.contains(p) ? "R" : "J");
                g.state().set("vorsprung", head.get());
                mix.forEach(tell);
                Util.say("Speedrunner: <aqua>{0}", String.join(", ", run.stream().map(Player::getName).toList()));
            }
            int left = Math.max(0, g.state().getInt("vorsprung") - 1);
            g.state().set("vorsprung", left);
            List<Player> alive = all.stream().filter(runner).filter(p -> !out.test(p)).toList();
            for (Player p : alive) seen.put(p.getUniqueId() + p.getWorld().getName(), p.getLocation());
            for (Player p : all) {
                // Wer später dazukommt, jagt mit.
                if (!g.state().contains("rolle." + p.getUniqueId())) { g.state().set("rolle." + p.getUniqueId(), "J"); tell.accept(p); }
                if (left > 0) g.bar(p, Util.mm(runner.test(p) ? "<aqua>Lauf! Die Jäger starten in <white>{0}s" : "<red>Start in <white>{0}s", left), head.get() == 0 ? 0 : (double) left / head.get(), BossBar.Color.RED);
                else g.hideBar(p);
                if (runner.test(p)) continue;
                if (left > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, false));
                Player near = alive.stream().min(Comparator.comparingDouble(r -> r.getWorld() == p.getWorld() ? r.getLocation().distanceSquared(p.getLocation()) : Double.MAX_VALUE)).orElse(null);
                Location to = near == null ? null : near.getWorld() == p.getWorld() ? near.getLocation() : seen.get(near.getUniqueId() + p.getWorld().getName());
                boolean has = false;
                for (int i = 0; i < p.getInventory().getSize(); i++) {
                    ItemStack c = p.getInventory().getItem(i);
                    if (!isCompass.test(c)) continue;
                    has = true;
                    if (to != null) c.editMeta(CompassMeta.class, x -> { x.setLodestoneTracked(false); x.setLodestone(to); });
                }
                if (!has) {
                    ItemStack c = Menu.item(Material.COMPASS, Util.mm("<red>Jagdkompass"), Util.mm("<gray>Zeigt zum nächsten Speedrunner"));
                    c.editMeta(x -> x.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1));
                    Util.give(p, c);
                }
                if (track.on() && near != null && left == 0) p.sendActionBar(near.getWorld() == p.getWorld() ? Util.mm("<red>{0}</red> <gray>· {1} Blöcke", near.getName(), (int) near.getLocation().distance(p.getLocation())) : Util.mm("<red>{0}</red> <gray>· andere Dimension", near.getName()));
            }
        });
        g.on(PlayerMoveEvent.class, e -> {
            if (g.state().getInt("vorsprung") <= 0 || runner.test(e.getPlayer()) || !g.state().contains("rolle") || !e.hasChangedPosition()) return;
            Location to = e.getFrom().clone();
            if (e.getTo().getY() < e.getFrom().getY()) to.setY(e.getTo().getY());
            to.setYaw(e.getTo().getYaw());
            to.setPitch(e.getTo().getPitch());
            e.setTo(to);
        });
        g.on(EntityDamageByEntityEvent.class, e -> { if (g.state().getInt("vorsprung") > 0 && EntityChallenges.source(e.getDamager()) instanceof Player a && !runner.test(a) && e.getEntity() instanceof Player) e.setCancelled(true); });
        g.on(PlayerDropItemEvent.class, e -> { if (isCompass.test(e.getItemDrop().getItemStack())) e.setCancelled(true); });
        g.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> {
            e.getDrops().removeIf(isCompass);
            Player p = e.getPlayer();
            if (!runner.test(p) || out.test(p)) return;
            List<String> l = g.state().getStringList("raus");
            l.add(p.getUniqueId().toString());
            g.state().set("raus", l);
            Util.say("<aqua>{0}</aqua> wurde erwischt!", p.getName());
            var roles = g.state().getConfigurationSection("rolle");
            if (roles != null && roles.getKeys(false).stream().noneMatch(k -> "R".equals(roles.getString(k)) && !l.contains(k))) Util.later(1, () -> g.win(Util.mm("<red>Die Jäger")));
        });
        g.always(PlayerRespawnEvent.class, e -> { if (out.test(e.getPlayer())) Util.later(2, () -> { if (g.enabled() && pl().timer.started()) pl().game.spectate(e.getPlayer()); }); });
        g.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> { if (e.getEntityType() == EntityType.ENDER_DRAGON) g.win(Util.mm("<aqua>Die Speedrunner")); });
        g.entries = () -> Bukkit.getOnlinePlayers().stream().filter(p -> g.state().contains("rolle." + p.getUniqueId())).map(p -> new Entry(runner.test(p) ? Material.LIGHT_BLUE_WOOL : Material.RED_WOOL, Component.text(p.getName()),
                List.of(Util.mm(out.test(p) ? "<gray>Erwischt" : runner.test(p) ? "<aqua>Speedrunner" : "<red>Jäger")), false)).toList();
        m.register(g);
    }

    // ---- K.-o.-Battle ----

    private static final Type[][] KINDS = {{Type.ITEM}, {Type.BLOCK}, {Type.MOB}, {Type.BIOM}, {Type.ESSEN}, {Type.CRAFTEN}, {Type.STRUKTUR}, {Type.ITEM, Type.BLOCK, Type.MOB, Type.BIOM, Type.ESSEN, Type.CRAFTEN, Type.HOEHE}};

    private static void knockout(ChallengeManager m) {
        Goal g = new Goal(Group.BATTLE, "battle_ko", "K.-o.-Battle", Material.IRON_AXE, "Alle bekommen dieselbe Aufgabe. Der Langsamste jeder Runde scheidet aus, bis nur einer übrig ist");
        Setting kind = g.choice("art", "Aufgaben", 0, "Items", "Blöcke", "Mobs", "Biome", "Essen", "Crafting", "Strukturen", "Alles gemischt");
        Setting diff = g.choice("stufe", "Schwierigkeit", 0, "Leicht", "Mittel", "Alles");
        Setting time = g.num("rundenzeit", "Zeit pro Runde", 300, 15, 3600, 15, " s");
        Setting pause = g.num("pause", "Pause zwischen den Runden", 10, 3, 120, 1, " s");
        Setting pvp = g.bool("zuschauer", "Ausgeschiedene schauen zu", true);
        g.deathEnds = false;
        g.options = () -> Targets.options(diff.get(), KINDS[kind.get()]);

        class Round {
            List<String> in() { return g.state().getStringList("dabei"); }

            List<String> done() { return g.state().getStringList("fertig"); }

            Target task() { return g.state().getString("jetzt") == null ? null : Target.parse(g.state().getString("jetzt")); }

            void finish(Player p) {
                String u = pl().teams.unit(p);
                List<String> d = done();
                Target t = task();
                if (t == null || !in().contains(u) || d.contains(u)) return;
                d.add(u);
                g.state().set("fertig", d);
                pl().stats.event(RoundStats.Kind.GESCHAFFT, t.name(), t.entry().image(), pl().teams.name(u), u);
                Util.say("<green>✔ {0}</green> <gray>ist weiter ({1}/{2})", pl().teams.name(u), d.size(), in().size() - 1);
                for (Player x : pl().teams.members(u)) Util.sound(x, Sound.ENTITY_PLAYER_LEVELUP, 1.3f);
                if (d.size() >= in().size() - 1) end();
            }

            /** Wer jetzt nicht fertig ist, scheidet aus; hat es niemand geschafft, gibt es eine neue Aufgabe. */
            void end() {
                List<String> d = done(), in = in();
                g.state().set("jetzt", null);
                g.state().set("fertig", null);
                g.state().set("rest", pause.get());
                if (d.isEmpty()) {
                    Util.say("<yellow>Niemand hat es geschafft.</yellow> Es gibt eine neue Aufgabe.");
                    return;
                }
                for (String u : in) {
                    if (d.contains(u)) { g.state().set("runden." + u, g.state().getInt("runden." + u) + 1); continue; }
                    Util.say("<red>{0}</red> scheidet aus!", pl().teams.name(u));
                    for (Player x : pl().teams.members(u)) {
                        Util.title(x, "<red><bold>Ausgeschieden!", "", 3);
                        if (pvp.on()) pl().game.spectate(x);
                    }
                }
                g.state().set("dabei", d);
                if (d.size() == 1) Util.later(1, () -> g.win(pl().teams.name(d.get(0))));
            }
        }
        Round r = new Round();

        g.every(20, () -> {
            List<Player> all = g.players();
            if (all.isEmpty()) return;
            if (r.in().isEmpty()) {
                List<String> units = new ArrayList<>(new LinkedHashSet<>(all.stream().map(pl().teams::unit).toList()));
                if (units.size() < 2) {
                    all.forEach(p -> g.bar(p, Util.mm("<yellow>Das K.-o.-Battle braucht mindestens zwei Spieler oder Teams"), 1, BossBar.Color.YELLOW));
                    return;
                }
                g.state().set("dabei", units);
                g.state().set("rest", pause.get());
            }
            int left = g.state().getInt("rest") - 1;
            g.state().set("rest", left);
            Target t = r.task();
            if (t == null) {
                for (Player p : all) g.bar(p, Util.mm("<gold>Nächste Runde in <white>{0}s</white> <gray>· noch {1} dabei", Math.max(0, left), r.in().size()), Math.max(0, (double) left / pause.get()), BossBar.Color.YELLOW);
                if (left > 0) return;
                Location at = Util.pick(all).getLocation();
                for (int i = 0; i < 100; i++) {
                    t = Targets.random(KINDS[kind.get()], diff.get(), new Random(), at, g.without());
                    Target x = t;
                    // Fair ist nur, was noch keiner hat.
                    if (all.stream().noneMatch(p -> Targets.met(x, p))) break;
                }
                g.state().set("jetzt", t.toString());
                g.state().set("rest", time.get());
                for (Player p : all) { Util.title(p, Util.mm("<gold>{0}", t.name()), t.task(), 3); Util.sound(p, Sound.BLOCK_NOTE_BLOCK_BELL, 1); }
                Util.say(Util.mm("Neue Aufgabe - {0}", t.task()));
                return;
            }
            for (Player p : all) {
                boolean ok = r.done().contains(pl().teams.unit(p));
                g.bar(p, Util.mm(ok ? "<green>✔</green> {0} <gray>· {1}" : "{0} <gray>· <red>{1}", t.task(), Util.time(Math.max(0, left))), (double) left / time.get(), ok ? BossBar.Color.GREEN : BossBar.Color.RED);
                if (left <= 5 && left > 0) Util.sound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 1.5f);
            }
            if (left <= 0) r.end();
        });
        g.everyPlayer(5, p -> { Target t = r.task(); if (t != null && Targets.met(t, p)) r.finish(p); });
        Targets.listen(g, (p, got) -> { Target t = r.task(); if (t != null && Targets.matches(t, got)) r.finish(p); });
        g.skip = () -> { if (r.task() != null) { g.state().set("jetzt", null); g.state().set("fertig", null); g.state().set("rest", pause.get()); Util.say("Die Aufgabe wird <yellow>übersprungen</yellow>."); } };
        g.units = () -> {
            Set<String> l = new LinkedHashSet<>(r.in());
            var s = g.state().getConfigurationSection("runden");
            if (s != null) l.addAll(s.getKeys(false));
            for (Player p : Bukkit.getOnlinePlayers()) l.add(pl().teams.unit(p));
            return l;
        };
        g.view = u -> {
            int n = g.state().getInt("runden." + u);
            Target t = r.in().contains(u) && !r.done().contains(u) ? r.task() : null;
            return new Goal.View(n, 0, n, -1, t == null ? null : t.entry(), true, List.of(), List.of(), List.of());
        };
        g.entries = () -> g.units.get().stream().map(u -> new Entry(Material.PLAYER_HEAD, pl().teams.name(u), List.of(Util.mm(r.in().isEmpty() || r.in().contains(u) ? "<green>Dabei" : "<red>Ausgeschieden"), Util.mm("<gold>{0} Runden", g.state().getInt("runden." + u))), false)).toList();
        m.register(g);
    }
}
