package de.challengeplugin.content;

import de.challengeplugin.core.*;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

import java.util.Map;
import java.util.UUID;

import static de.challengeplugin.core.Category.SCHADEN;

public final class DamageChallenges {
    private DamageChallenges() {}

    public static void register(ChallengeManager m) {
        // Für jeden Auslöser eine "Schaden für ..."-Challenge; Schaden selbst wäre eine Endlosschleife.
        for (Triggers.Trigger t : Triggers.all()) {
            if (t.id().equals("schaden") || t.id().equals("respawn")) continue;
            m.add(SCHADEN, "schaden_" + t.id(), "Schaden " + t.verb(), t.icon(), "Auslöser: " + t.name(), c -> {
                Setting dmg = c.num("schaden", "Schaden", t.id().equals("advancement") ? 10 : 1, 1, 40, 1, " halbe Herzen");
                Setting every = c.num("menge", "Jedes n-te Mal", t.every(), 1, 1000, 1, "×");
                Triggers.install(t, c, every::get, p -> Util.hurt(p, dmg.get(), "Schaden " + t.verb()));
            });
        }
        m.add(SCHADEN, "schaden_alle", "Geteiltes Leid", Material.LEAD, "Bekommt einer Schaden, bekommen ihn alle", c -> c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> {
            if (Util.inner || !(e.getEntity() instanceof Player p) || !c.active(p) || e.getFinalDamage() <= 0) return;
            double d = e.getFinalDamage();
            Util.later(1, () -> { for (Player o : c.players()) if (o != p) Util.hurt(o, d, "Geteiltes Leid"); });
        }));
        m.add(SCHADEN, "sofort_tot", "Jeder Schaden ist tödlich", Material.WITHER_ROSE, "Ein einziger Treffer beendet dein Leben", c -> kill(c, null, "Schaden bekommen"));
        m.add(SCHADEN, "fallschaden_tot", "Kein Fallschaden!", Material.FEATHER, "Fallschaden ist sofort tödlich", c -> kill(c, DamageCause.FALL, "Fallschaden bekommen"));
        m.add(SCHADEN, "feuer_tot", "Nicht verbrennen!", Material.CAMPFIRE, "Feuer und Lava töten sofort", c -> { kill(c, DamageCause.FIRE_TICK, "Verbrannt"); kill(c, DamageCause.LAVA, "Verbrannt"); kill(c, DamageCause.FIRE, "Verbrannt"); });
        m.add(SCHADEN, "fallschaden_faktor", "Fallschaden vervielfacht", Material.POINTED_DRIPSTONE, "Stürze tun viel mehr weh", c -> { Setting f = c.num("faktor", "Faktor", 3, 2, 20, 1, "×"); c.on(EntityDamageEvent.class, e -> { if (e.getEntity() instanceof Player && e.getCause() == DamageCause.FALL) e.setDamage(e.getDamage() * f.get()); }); });
        m.add(SCHADEN, "herzen_verlieren", "Schaden kostet Herzen", Material.REDSTONE_BLOCK, "Jeder Treffer nimmt dir dauerhaft maximale Herzen", c -> {
            Setting n = c.num("menge", "Verlust pro Treffer", 1, 1, 10, 1, " halbe Herzen");
            c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> {
                if (Util.inner || !(e.getEntity() instanceof Player p) || !c.active(p) || e.getFinalDamage() <= 0) return;
                String k = "weg." + p.getUniqueId();
                c.state().set(k, c.state().getInt(k) + n.get());
            });
            c.everyPlayer(5, p -> {
                int lost = c.state().getInt("weg." + p.getUniqueId());
                if (lost >= 20) { c.state().set("weg." + p.getUniqueId(), null); Util.kill(p, "Alle Herzen verloren"); } else c.mod(p, Compat.MAX_HEALTH, -lost);
            });
        });
        m.add(SCHADEN, "spiegel", "Spiegel", Material.GLASS_PANE, "Schaden, den du austeilst, bekommst du selbst ab", c -> {
            Setting pct = c.num("anteil", "Anteil", 50, 5, 200, 5, " %");
            c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> { if (EntityChallenges.source(e.getDamager()) instanceof Player p && p != e.getEntity() && e.getEntity() instanceof LivingEntity && c.active(p)) { double d = e.getFinalDamage() * pct.get() / 100; Util.later(1, () -> Util.hurt(p, d, "Vom eigenen Angriff getroffen")); } });
        });
        m.add(SCHADEN, "blutung", "Blutung", Material.RED_DYE, "Nach jedem Treffer blutest du weiter", c -> {
            Setting s = c.num("dauer", "Dauer", 4, 1, 30, 1, " s");
            Map<UUID, Integer> left = c.map();
            c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> { if (!Util.inner && e.getEntity() instanceof Player p && e.getFinalDamage() > 0) left.put(p.getUniqueId(), s.get()); });
            c.everyPlayer(20, p -> { Integer n = left.get(p.getUniqueId()); if (n == null) return; Util.hurt(p, 1, "Verblutet"); if (n <= 1) left.remove(p.getUniqueId()); else left.put(p.getUniqueId(), n - 1); });
        });
        m.add(SCHADEN, "verzoegert", "Verspäteter Schaden", Material.CLOCK, "Schaden kommt erst Sekunden später an - dafür doppelt", c -> {
            Setting s = c.num("dauer", "Verspätung", 10, 1, 120, 1, " s");
            c.on(EntityDamageEvent.class, e -> {
                if (Util.inner || !(e.getEntity() instanceof Player p) || !c.active(p) || e.getCause() == DamageCause.VOID || e.getCause() == DamageCause.KILL) return;
                double d = e.getFinalDamage() * 2;
                if (d <= 0 || p.getNoDamageTicks() > p.getMaximumNoDamageTicks() / 2) return;
                e.setDamage(0);
                Util.later(s.get() * 20, () -> { if (c.enabled()) Util.hurt(p, d, "Der verspätete Schaden"); });
            });
        });
        m.add(SCHADEN, "schaden_wuerfel", "Würfelschaden", Material.QUARTZ, "Bei jedem Treffer wird gewürfelt: nichts, normal, doppelt oder dreifach", c -> c.on(EntityDamageEvent.class, e -> {
            if (Util.inner || !(e.getEntity() instanceof Player p) || !c.active(p)) return;
            int f = Util.rnd(0, 3);
            e.setDamage(e.getDamage() * f);
            Util.tell(p, "Gewürfelt: <gold>{0}×</gold> Schaden", f);
        }));
    }

    private static void kill(Challenge c, DamageCause cause, String why) {
        c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> { if (!Util.inner && e.getEntity() instanceof Player p && c.active(p) && e.getFinalDamage() > 0 && (cause == null || e.getCause() == cause)) Util.later(1, () -> Util.kill(p, why)); });
    }
}
