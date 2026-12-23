package de.challengeplugin.content;

import de.challengeplugin.core.*;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.function.Function;

import static de.challengeplugin.core.Category.EFFEKTE;

public final class EffectChallenges {
    private EffectChallenges() {}

    /** Derselbe Schlüssel ergibt in einer Runde immer denselben Effekt. */
    private static PotionEffectType fixed(Challenge c, String key) {
        List<PotionEffectType> l = Pools.effects();
        return l.get(new Random(Randomizers.seed(c) ^ key.hashCode() * 2654435761L).nextInt(l.size()));
    }

    private static void linked(ChallengeManager m, String id, String name, Material icon, String desc, Function<Player, String> key) {
        m.add(EFFEKTE, id, name, icon, desc, c -> {
            Setting lvl = c.num("stufe", "Stufe", 2, 1, 10, 1, "");
            c.everyPlayer(10, p -> { String k = key.apply(p); if (k != null) p.addPotionEffect(new PotionEffect(fixed(c, k), 60, lvl.get() - 1, true, false)); });
        });
    }

    private static void triggered(ChallengeManager m, String trigger, String name, String desc) {
        Triggers.Trigger t = Triggers.get(trigger);
        m.add(EFFEKTE, "effekt_" + trigger, name, t.icon(), desc, c -> {
            Setting every = c.num("menge", "Jedes n-te Mal", 1, 1, 1000, 1, "×"), dur = c.num("dauer", "Dauer", 15, 1, 600, 5, " s"), lvl = c.num("stufe", "Höchste Stufe", 3, 1, 20, 1, "");
            Triggers.install(t, c, every::get, p -> p.addPotionEffect(Pools.randomEffect(dur.get(), lvl.get())));
        });
    }

    public static void register(ChallengeManager m) {
        m.add(EFFEKTE, "effekt_zufall", "Zufällige Effekte", Material.BREWING_STAND, "Regelmäßig bekommt jeder einen zufälligen Effekt", c -> {
            Setting dur = c.num("dauer", "Dauer", 30, 1, 600, 5, " s"), lvl = c.num("stufe", "Höchste Stufe", 3, 1, 20, 1, "");
            Setting same = c.bool("alle", "Alle bekommen denselben", false);
            c.interval(30, 1, 3600, () -> { PotionEffect e = Pools.randomEffect(dur.get(), lvl.get()); for (Player p : c.players()) p.addPotionEffect(same.on() ? e : Pools.randomEffect(dur.get(), lvl.get())); });
        });
        linked(m, "effekt_je_chunk", "Effekt je Chunk", Material.MAP, "Jeder Chunk hat seinen eigenen Effekt", p -> p.getWorld().getName() + p.getChunk().getChunkKey());
        linked(m, "effekt_je_block", "Effekt je Block", Material.GRASS_BLOCK, "Jede Blockart unter deinen Füßen hat ihren eigenen Effekt", p -> { Material x = Util.ground(p).getType(); return x.isAir() ? null : x.name(); });
        linked(m, "effekt_je_biom", "Effekt je Biom", Material.CHERRY_SAPLING, "Jedes Biom hat seinen eigenen Effekt", p -> p.getLocation().getBlock().getBiome().getKey().toString());
        linked(m, "effekt_je_hoehe", "Effekt je Höhe", Material.FEATHER, "Alle zehn Höhenblöcke wechselt der Effekt", p -> "y" + Math.floorDiv(p.getLocation().getBlockY(), 10));
        linked(m, "effekt_je_item", "Effekt je Item", Material.STICK, "Das Item in deiner Hand bestimmt deinen Effekt", p -> Util.empty(p.getInventory().getItemInMainHand()) ? null : p.getInventory().getItemInMainHand().getType().name());
        m.add(EFFEKTE, "effekt_je_mob", "Effekt je Mob", Material.ZOMBIE_HEAD, "Jede Mobart gibt dir beim Kampf ihren eigenen Effekt", c -> {
            Setting dur = c.num("dauer", "Dauer", 15, 1, 600, 5, " s");
            c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> {
                Player p = e.getDamager() instanceof Player a ? a : e.getEntity() instanceof Player b ? b : null;
                var other = p == e.getDamager() ? e.getEntity() : EntityChallenges.source(e.getDamager());
                if (p != null && c.active(p) && other instanceof LivingEntity && other != p) p.addPotionEffect(new PotionEffect(fixed(c, other.getType().name()), dur.get() * 20, 1));
            });
        });
        triggered(m, "schaden", "Effekt bei Schaden", "Jeder Treffer gibt dir einen zufälligen Effekt");
        triggered(m, "springen", "Effekt beim Springen", "Jeder Sprung gibt dir einen zufälligen Effekt");
        triggered(m, "abbauen", "Effekt beim Abbauen", "Jeder abgebaute Block gibt dir einen zufälligen Effekt");
        triggered(m, "aufheben", "Effekt beim Aufheben", "Jedes aufgehobene Item gibt dir einen zufälligen Effekt");
        triggered(m, "toeten", "Effekt beim Töten", "Jeder getötete Mob gibt dir einen zufälligen Effekt");
        m.add(EFFEKTE, "effekt_dauerhaft", "Effekte stapeln sich", Material.DRAGON_BREATH, "Jeder neue Effekt bleibt für immer und wird immer stärker", c -> {
            c.intervalPlayer(300, 10, 3600, p -> { String k = "e." + p.getUniqueId() + "." + Util.pick(Pools.effects()).getKey().getKey(); c.state().set(k, c.state().getInt(k) + 1); });
            c.everyPlayer(20, p -> {
                var s = c.state().getConfigurationSection("e." + p.getUniqueId());
                if (s == null) return;
                for (String k : s.getKeys(false)) { PotionEffectType t = PotionEffectType.getByKey(NamespacedKey.minecraft(k)); if (t != null) p.addPotionEffect(new PotionEffect(t, 300, Math.min(s.getInt(k) - 1, 9), true, false)); }
            });
        });
        constant(m, "immer_blind", "Dauerhaft blind", Material.INK_SAC, "Du siehst nur wenige Blöcke weit", PotionEffectType.BLINDNESS, 0);
        constant(m, "immer_dunkel", "Wächter-Dunkelheit", Material.SCULK, "Pulsierende Dunkelheit umgibt dich", PotionEffectType.DARKNESS, 0);
        constant(m, "immer_langsam", "Schwere Beine", Material.SOUL_SAND, "Du bist dauerhaft langsam", Compat.SLOWNESS, 1);
        constant(m, "immer_schnell", "Turbo", Material.SUGAR, "Du bist dauerhaft extrem schnell", PotionEffectType.SPEED, 9);
        constant(m, "immer_muede", "Müde Arme", Material.WOODEN_PICKAXE, "Abbauen dauert ewig", Compat.MINING_FATIGUE, 0);
        constant(m, "immer_sprung", "Känguru", Material.RABBIT_FOOT, "Du springst dauerhaft sehr hoch", Compat.JUMP_BOOST, 7);
        constant(m, "immer_uebel", "Seekrank", Material.PUFFERFISH, "Alles dreht sich", Compat.NAUSEA, 0);
        m.add(EFFEKTE, "schwebe_schaden", "Schaden lässt schweben", Material.SHULKER_SHELL, "Nach jedem Treffer schwebst du davon", c -> { Setting d = c.num("dauer", "Dauer", 5, 1, 60, 1, " s"); Triggers.install(Triggers.get("schaden"), c, () -> 1, p -> p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, d.get() * 20, 2))); });
        m.add(EFFEKTE, "ansteckung", "Ansteckend", Material.SLIME_BALL, "Effekte springen auf Spieler in deiner Nähe über", c -> c.everyPlayer(20, p -> { for (Player o : c.players()) if (o != p && o.getWorld() == p.getWorld() && o.getLocation().distanceSquared(p.getLocation()) < 16) p.getActivePotionEffects().forEach(e -> { if (!o.hasPotionEffect(e.getType())) o.addPotionEffect(e); }); }));
    }

    private static void constant(ChallengeManager m, String id, String name, Material icon, String desc, PotionEffectType t, int def) {
        m.add(EFFEKTE, id, name, icon, desc, c -> {
            Setting lvl = c.num("stufe", "Stufe", def + 1, 1, 20, 1, "");
            c.everyPlayer(20, p -> p.addPotionEffect(new PotionEffect(t, 260, lvl.get() - 1, true, false)));
            c.onDisable(() -> org.bukkit.Bukkit.getOnlinePlayers().forEach(p -> p.removePotionEffect(t)));
        });
    }
}
