package de.challengeplugin.content;

import de.challengeplugin.core.*;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.function.Function;

import static de.challengeplugin.core.Category.LIMIT;

/** Zeitkonten: Jeder Ort (oder jedes Item) hat nur begrenzt Zeit, danach stirbt man dort. */
public final class LimitChallenges {
    private LimitChallenges() {}

    public static void register(ChallengeManager m) {
        budget(m, "limit_biom", "Zeit pro Biom", Material.CHERRY_SAPLING, "In jedem Biom darfst du nur begrenzt Zeit verbringen", 300, p -> p.getLocation().getBlock().getBiome().getKey().toString(), Targets::biomeName);
        budget(m, "limit_hoehe", "Zeit pro Höhenstufe", Material.LADDER, "Jede Höhe hat ihren eigenen Countdown", 60, p -> String.valueOf(p.getLocation().getBlockY()), k -> Component.text("Y = " + k));
        budget(m, "limit_chunk", "Zeit pro Chunk", Material.MAP, "In jedem Chunk darfst du nur begrenzt Zeit verbringen", 60, p -> p.getWorld().getName().replace('.', '_') + "," + p.getLocation().getChunk().getX() + "," + p.getLocation().getChunk().getZ(), k -> Component.text("Chunk " + k.substring(k.indexOf(',') + 1)));
        budget(m, "limit_dimension", "Zeit pro Dimension", Material.OBSIDIAN, "Jede Dimension hat ein festes Zeitkonto", 3600, p -> p.getWorld().getEnvironment().name(), k -> Util.mm(switch (k) { case "NETHER" -> "Nether"; case "THE_END" -> "Ende"; default -> "Oberwelt"; }));
        budget(m, "limit_block", "Zeit pro Blockart", Material.GRASS_BLOCK, "Auf jeder Blockart darfst du nur begrenzt lange stehen", 120, p -> { Material x = Util.ground(p).getType(); return x.isAir() ? null : x.name(); }, k -> Component.translatable(Material.valueOf(k)));
        budget(m, "limit_item", "Zeit pro Item", Material.DIAMOND_PICKAXE, "Jedes Item darfst du nur begrenzt lange in der Hand halten", 120, p -> Util.empty(p.getInventory().getItemInMainHand()) ? null : p.getInventory().getItemInMainHand().getType().name(), k -> Component.translatable(Material.valueOf(k)));
        budget(m, "limit_tag", "Begrenztes Tageslicht", Material.SUNFLOWER, "Unter freiem Himmel läuft dein Zeitkonto ab", 600, p -> p.getEyeLocation().getBlock().getLightFromSky() == 15 && p.getWorld().isDayTime() ? "sonne" : null, k -> Util.mm("Tageslicht"));
        budget(m, "limit_schleichen", "Begrenztes Stehen", Material.ARMOR_STAND, "Nur beim Schleichen steht dein Countdown still", 1800, p -> p.isSneaking() ? null : "aufrecht", k -> Util.mm("Aufrecht"));

        renew(m, "frist_mob", "Töte regelmäßig", Material.IRON_SWORD, "Ohne getöteten Mob läuft deine Zeit ab", 120, "toeten", "Töte einen Mob");
        renew(m, "frist_block", "Baue ständig ab", Material.IRON_PICKAXE, "Ohne abgebauten Block läuft deine Zeit ab", 20, "abbauen", "Baue einen Block ab");
        renew(m, "frist_craften", "Crafte regelmäßig", Material.CRAFTING_TABLE, "Ohne gecraftetes Item läuft deine Zeit ab", 180, "craften", "Crafte etwas");
        renew(m, "frist_essen", "Iss regelmäßig", Material.BREAD, "Ohne Essen läuft deine Zeit ab", 300, "essen", "Iss etwas");
        renew(m, "frist_schaden", "Schaden hält dich am Leben", Material.CACTUS, "Ohne Schaden läuft deine Zeit ab", 90, "schaden", "Nimm Schaden");
        renew(m, "frist_chunk", "Immer weiter", Material.LEATHER_BOOTS, "Ohne neuen Chunk läuft deine Zeit ab", 30, "chunk", "Wechsle den Chunk");
        renew(m, "frist_xp", "XP ist Lebenszeit", Material.EXPERIENCE_BOTTLE, "Ohne eingesammelte XP läuft deine Zeit ab", 120, "xp", "Sammle XP");
        renew(m, "frist_springen", "Spring!", Material.SLIME_BALL, "Ohne Sprung läuft deine Zeit ab", 5, "springen", "Springe");
    }

    private static void budget(ChallengeManager m, String id, String name, Material icon, String desc, int def, Function<Player, String> key, Function<String, Component> label) {
        m.add(LIMIT, id, name, icon, desc, c -> {
            Setting max = c.num("zeit", "Zeit", def, 5, 36000, def >= 600 ? 60 : 10, " s");
            Setting shared = c.choice("konto", "Zeitkonto", 0, "Gemeinsam für alle", "Jeder für sich");
            java.util.Set<String> counted = new java.util.HashSet<>();
            c.every(20, () -> {
                counted.clear();
                for (Player p : c.players()) {
                    String k = key.apply(p);
                    if (k == null) { c.hideBar(p); continue; }
                    String path = "z." + (shared.on() ? p.getUniqueId() : "alle") + "." + k;
                    // Ein gemeinsames Konto läuft pro Sekunde nur einmal ab, egal wie viele dort sind.
                    if (counted.add(path)) c.state().set(path, c.state().getInt(path) + 1);
                    int left = max.get() - c.state().getInt(path);
                    c.bar(p, Util.mm("<white>{0} <gray>· {1}", label.apply(k), Util.time(Math.max(0, left))), (double) left / max.get(), left <= 10 ? BossBar.Color.RED : BossBar.Color.GREEN);
                    if (left <= 5 && left > 0) Util.sound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 1.5f);
                    if (left <= 0) Util.kill(p, Lang.t("Die Zeit hier ist abgelaufen: {0}", label.apply(k)));
                }
            });
        });
    }

    private static void renew(ChallengeManager m, String id, String name, Material icon, String desc, int def, String trigger, String task) {
        m.add(LIMIT, id, name, icon, desc, c -> {
            Setting max = c.num("zeit", "Zeit", def, 2, 3600, def >= 60 ? 10 : 1, " s");
            Triggers.install(Triggers.get(trigger), c, () -> 1, p -> c.state().set("z." + p.getUniqueId(), 0));
            c.always(PlayerRespawnEvent.class, e -> c.state().set("z." + e.getPlayer().getUniqueId(), 0));
            c.everyPlayer(20, p -> {
                int n = c.state().getInt("z." + p.getUniqueId()) + 1, left = max.get() - n;
                c.state().set("z." + p.getUniqueId(), n);
                c.bar(p, Util.mm("<white>{0} <gray>· {1}", Lang.t(task), Util.time(Math.max(0, left))), (double) left / max.get(), left <= 5 ? BossBar.Color.RED : BossBar.Color.YELLOW);
                if (left <= 0) Util.kill(p, Lang.t("Zu spät: {0}", Lang.t(task)));
            });
        });
    }
}
