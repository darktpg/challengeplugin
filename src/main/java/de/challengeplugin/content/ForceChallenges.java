package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Targets.Target;
import de.challengeplugin.content.Targets.Type;
import de.challengeplugin.core.*;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.*;

/** Zwischenziele: In zufälligen Abständen kommt eine Aufgabe mit Countdown. Wer sie nicht schafft, stirbt. */
public final class ForceChallenges {
    private ForceChallenges() {}

    public static void register(ChallengeManager m) {
        force(m, "force_hoehe", "Force Höhe", Material.FEATHER, "Sei am Ende des Countdowns auf der vorgegebenen Höhe", 120, true, Type.HOEHE);
        force(m, "force_block", "Force Block", Material.GRASS_BLOCK, "Stehe am Ende des Countdowns auf dem vorgegebenen Block", 180, true, Type.BLOCK);
        force(m, "force_koordinaten", "Force Koordinaten", Material.COMPASS, "Erreiche rechtzeitig die vorgegebenen Koordinaten", 180, false, Type.KOORDINATEN);
        force(m, "force_biom", "Force Biom", Material.CHERRY_SAPLING, "Erreiche rechtzeitig das vorgegebene Biom", 480, false, Type.BIOM);
        force(m, "force_mob", "Force Mob", Material.ZOMBIE_HEAD, "Töte rechtzeitig den vorgegebenen Mob", 360, false, Type.MOB);
        force(m, "force_item", "Force Item", Material.DIAMOND, "Besorge rechtzeitig das vorgegebene Item", 360, false, Type.ITEM);
        force(m, "force_advancement", "Force Advancement", Material.KNOWLEDGE_BOOK, "Schaffe rechtzeitig das vorgegebene Advancement", 600, false, Type.ADVANCEMENT);
        force(m, "force_essen", "Force Food", Material.COOKED_BEEF, "Iss rechtzeitig das vorgegebene Essen", 360, false, Type.ESSEN);
        force(m, "force_craften", "Force Crafting", Material.CRAFTING_TABLE, "Crafte rechtzeitig das vorgegebene Item", 300, false, Type.CRAFTEN);
        force(m, "force_struktur", "Force Struktur", Material.BELL, "Finde rechtzeitig das vorgegebene Bauwerk", 900, false, Type.STRUKTUR);
        force(m, "force_schaden", "Force Schaden", Material.REDSTONE, "Erleide rechtzeitig die vorgegebene Menge Schaden auf einmal", 120, false, Type.SCHADEN);
        force(m, "force_alles", "Force Alles", Material.NETHER_STAR, "Bei jeder Runde eine andere Art von Aufgabe", 360, false, Type.values());
    }

    /** @param atEnd true: es zählt nur der Moment, in dem der Countdown abläuft */
    private static void force(ChallengeManager m, String id, String name, Material icon, String desc, int seconds, boolean atEnd, Type... types) {
        m.add(Category.FORCE, id, name, icon, desc, c -> {
            Setting min = c.num("pause_min", "Pause mindestens", 120, 5, 3600, 15, " s");
            Setting max = c.num("pause_max", "Pause höchstens", 360, 5, 3600, 15, " s");
            Setting time = c.num("zeit", "Zeit für die Aufgabe", seconds, 10, 3600, 15, " s");
            Setting diff = c.choice("stufe", "Schwierigkeit", 0, "Leicht", "Mittel", "Alles");
            Setting who = c.choice("wer", "Wer muss es schaffen", 0, "Jeder für sich", "Einer reicht");
            if (types.length > 1 || !Targets.options(2, types).isEmpty()) c.options = () -> Targets.options(diff.get(), types);
            Set<UUID> done = c.set();

            Runnable next = () -> {
                Location at = Util.players().isEmpty() ? ChallengePlugin.get().worlds.spawn() : Util.pick(Util.players()).getLocation();
                Target t = null;
                for (int i = 0; i < 50; i++) {
                    t = Targets.random(types, diff.get(), new Random(), at, c.without());
                    Target x = t;
                    if (Util.players().stream().noneMatch(p -> Targets.met(x, p))) break;
                }
                done.clear();
                c.state().set("ziel", t.toString());
                c.state().set("rest", time.get());
                for (Player p : Util.players()) {
                    Util.title(p, Util.mm("<gold>{0}", t.name()), t.task(), 3);
                    Util.sound(p, Sound.BLOCK_NOTE_BLOCK_BELL, 1);
                }
                Util.say(Util.mm("{0} <gray>· {1}", t.task(), Util.time(time.get())));
            };
            c.trigger = next;
            java.util.function.BiConsumer<Player, Target> success = (p, t) -> {
                if (!done.add(p.getUniqueId())) return;
                c.plugin.stats.event(RoundStats.Kind.GESCHAFFT, t.name(), t.entry().image(), net.kyori.adventure.text.Component.text(p.getName()), c.plugin.teams.unit(p));
                Util.say("<green>✔ {0}</green> hat es geschafft: <white>{1}", p.getName(), t.name());
                Util.sound(p, Sound.ENTITY_PLAYER_LEVELUP, 1);
            };
            Targets.listen(c, (p, got) -> {
                String s = c.state().getString("ziel");
                if (s != null && Targets.matches(Target.parse(s), got)) success.accept(p, Target.parse(s));
            });
            c.every(20, () -> {
                String s = c.state().getString("ziel");
                int rest = c.state().getInt("rest", -1) - 1;
                if (rest < -1) rest = Util.rnd(min.get(), max.get());
                if (s == null) {
                    // Pause: die Zeit bis zur nächsten Aufgabe bleibt geheim.
                    c.hideBars();
                    if (rest <= 0) next.run();
                    else c.state().set("rest", rest);
                    return;
                }
                Target t = Target.parse(s);
                boolean exact = atEnd || t.type() == Type.HOEHE || t.type() == Type.BLOCK;
                List<Player> all = Util.players();
                if (exact) {
                    done.clear();
                    for (Player p : all) if (Targets.met(t, p)) done.add(p.getUniqueId());
                } else for (Player p : all) if (Targets.met(t, p)) success.accept(p, t);
                boolean team = who.on() && !done.isEmpty();
                for (Player p : all) {
                    boolean ok = team || done.contains(p.getUniqueId());
                    c.bar(p, Util.mm(ok ? "<green>✔</green> {0} <gray>· {1}" : "{0} <gray>· <red>{1}", t.task(), Util.time(Math.max(0, rest))), (double) rest / time.get(), ok ? BossBar.Color.GREEN : BossBar.Color.RED);
                    if (rest <= 5 && rest > 0) Util.sound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 1.5f);
                }
                boolean finished = !exact && (team || all.stream().allMatch(p -> done.contains(p.getUniqueId())));
                if (rest <= 0 || finished) {
                    c.state().set("ziel", null);
                    c.state().set("rest", Util.rnd(min.get(), max.get()));
                    c.hideBars();
                    for (Player p : all) if (!team && !done.contains(p.getUniqueId())) Util.kill(p, Lang.t("Zwischenziel verpasst: {0}", t.name()));
                    if (rest <= 0 && (team || all.stream().allMatch(p -> done.contains(p.getUniqueId())))) Util.say("<green>Zwischenziel geschafft!");
                    done.clear();
                    return;
                }
                c.state().set("rest", rest);
            });
        });
    }
}
