package de.challengeplugin.content;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import de.challengeplugin.core.*;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

import static de.challengeplugin.core.Category.BEWEGUNG;

public final class MoveChallenges {
    private MoveChallenges() {}

    private static boolean horizontal(PlayerMoveEvent e) { return e.getFrom().getBlockX() != e.getTo().getBlockX() || e.getFrom().getBlockZ() != e.getTo().getBlockZ(); }

    /** Zählt gelaufene Blöcke neustartfest und löst alle n Blöcke aus. */
    static void distance(Challenge c, Setting every, java.util.function.Consumer<Player> run) {
        c.onStep(e -> {
            if (!horizontal(e)) return;
            String k = "weg." + e.getPlayer().getUniqueId();
            int n = c.state().getInt(k) + 1;
            if (n >= every.get()) { n = 0; run.accept(e.getPlayer()); }
            c.state().set(k, n);
        });
    }

    public static void register(ChallengeManager m) {
        m.add(BEWEGUNG, "nicht_stehen", "Nicht stehen bleiben", Material.GOLDEN_BOOTS, "Wer zu lange stillsteht, bekommt Schaden", c -> {
            Setting grace = c.num("zeit", "Erlaubte Pause", 3, 1, 60, 1, " s");
            Setting dmg = c.num("schaden", "Schaden pro Sekunde", 4, 1, 40, 1, " halbe Herzen");
            Map<UUID, Location> last = c.map();
            Map<UUID, Integer> t = c.map();
            c.everyPlayer(10, p -> {
                Location o = last.put(p.getUniqueId(), p.getLocation());
                if (o == null || o.getWorld() != p.getWorld() || o.distanceSquared(p.getLocation()) > 0.1) { t.remove(p.getUniqueId()); c.hideBar(p); return; }
                int n = t.merge(p.getUniqueId(), 1, Integer::sum), max = grace.get() * 2;
                c.bar(p, Util.mm("<red><bold>Beweg dich!"), 1 - (double) n / max, BossBar.Color.RED);
                if (n >= max && (n - max) % 2 == 0) Util.hurt(p, dmg.get(), "Stehen geblieben");
            });
        });
        m.add(BEWEGUNG, "ampel", "Ampel", Material.REDSTONE_LAMP, "Bei Rot darfst du dich nicht bewegen. Gelb warnt dich vor", c -> {
            Setting gmin = c.num("gruen_min", "Grün mindestens", 20, 3, 600, 5, " s");
            Setting gmax = c.num("gruen_max", "Grün höchstens", 90, 3, 600, 5, " s");
            Setting yellow = c.num("gelb", "Gelb", 2, 1, 20, 1, " s");
            Setting red = c.num("rot", "Rot", 5, 1, 60, 1, " s");
            Setting dmg = c.choice("strafe", "Strafe", 0, "Tod", "5 Herzen");
            int[] s = {0, 30, 30};
            Map<UUID, Location> pos = c.map();
            c.onEnable(() -> { s[0] = 0; s[1] = s[2] = Util.rnd(gmin.get(), gmax.get()) * 4; });
            c.every(5, () -> {
                if (--s[1] <= 0) {
                    s[0] = (s[0] + 1) % 3;
                    s[1] = s[2] = (s[0] == 0 ? Util.rnd(gmin.get(), gmax.get()) : s[0] == 1 ? yellow.get() : red.get()) * 4;
                    pos.clear();
                    for (Player p : c.players()) Util.sound(p, Sound.BLOCK_NOTE_BLOCK_PLING, s[0] == 0 ? 2 : s[0] == 1 ? 1 : 0.5f);
                }
                for (Player p : c.players()) {
                    // Die Restzeit bei Grün wird nicht verraten.
                    c.bar(p, Util.mm(s[0] == 0 ? "<green><bold>⬤ GRÜN" : s[0] == 1 ? "<yellow><bold>⬤ GELB" : "<red><bold>⬤ ROT - STEHEN BLEIBEN"), s[0] == 0 ? 1 : (double) s[1] / s[2], s[0] == 0 ? BossBar.Color.GREEN : s[0] == 1 ? BossBar.Color.YELLOW : BossBar.Color.RED);
                    if (s[0] != 2 || s[2] - s[1] < 2) continue;
                    Location o = pos.putIfAbsent(p.getUniqueId(), p.getLocation());
                    if (o == null) continue;
                    if (o.getWorld() == p.getWorld() && Math.hypot(o.getX() - p.getLocation().getX(), o.getZ() - p.getLocation().getZ()) < 0.3) continue;
                    pos.put(p.getUniqueId(), p.getLocation());
                    if (dmg.on()) Util.hurt(p, 10, "Bei Rot gelaufen");
                    else Util.kill(p, "Bei Rot gelaufen");
                }
            });
        });
        m.add(BEWEGUNG, "nur_erde", "Erde verlassen ist tödlich", Material.DIRT, "Du darfst nur auf der eingestellten Blockart stehen", c -> {
            Setting kind = c.choice("block", "Erlaubt", 0, "Erde und Gras", "Stein", "Holz", "Sand");
            Setting grace = c.num("schonfrist", "Schonfrist nach dem Start", 30, 0, 600, 5, " s");
            String[] re = {"DIRT|GRASS_BLOCK|COARSE_DIRT|ROOTED_DIRT|PODZOL|MYCELIUM|FARMLAND|DIRT_PATH|MUD", ".*STONE.*|.*DEEPSLATE.*|GRANITE|DIORITE|ANDESITE|TUFF|CALCITE|.*_ORE", ".*(_LOG|_WOOD|PLANKS|_STEM|_HYPHAE)", ".*SAND.*|GRAVEL"};
            c.every(20, () -> c.state().set("t", c.state().getInt("t") + 1));
            c.everyPlayer(2, p -> {
                Block b = Util.ground(p);
                if (c.state().getInt("t") < grace.get() || !p.isOnGround() || !b.isSolid() || b.getType().name().matches(re[kind.get()])) return;
                // An Kanten steht man oft halb auf dem Nachbarblock.
                for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) if (p.getLocation().add(x * 0.31, -0.2, z * 0.31).getBlock().getType().name().matches(re[kind.get()])) return;
                Util.kill(p, "Den falschen Block betreten");
            });
        });
        m.add(BEWEGUNG, "strecke_stack", "Alle 500 Blöcke ein Stack", Material.CHEST_MINECART, "Laufen lohnt sich: regelmäßig gibt es einen zufälligen Stack", c -> {
            Setting n = c.num("strecke", "Strecke", 500, 10, 5000, 50, " Blöcke");
            distance(c, n, p -> { var i = Pools.randomItem(2, true); Util.give(p, i); Util.tell(p, "<green>{0} Blöcke gelaufen:</green> {1}× <white>{2}", n.get(), i.getAmount(), net.kyori.adventure.text.Component.translatable(i.getType())); });
            c.everyPlayer(20, p -> { int w = c.state().getInt("weg." + p.getUniqueId()); c.bar(p, Util.mm("<gray>Nächster Stack: <gold>{0}/{1}", w, n.get()), (double) w / n.get(), BossBar.Color.YELLOW); });
        });
        m.add(BEWEGUNG, "strecke_mob", "Alle 100 Blöcke ein Mob", Material.ZOMBIE_HEAD, "Laufen ist gefährlich: regelmäßig taucht ein Monster auf", c -> distance(c, c.num("strecke", "Strecke", 100, 5, 5000, 10, " Blöcke"), p -> Actions.spawn(Actions.near(p, 3, 7), Util.pick(Pools.spawnableMonsters()))));
        m.add(BEWEGUNG, "hoeher_springen", "Jeder Sprung höher", Material.SLIME_BLOCK, "Mit jedem Sprung springst du ein kleines Stück höher", c -> {
            Compat.need(Compat.JUMP_STRENGTH);
            Setting per = c.num("zuwachs", "Zuwachs pro Sprung", 2, 1, 50, 1, " %");
            Setting fall = c.bool("fallschaden", "Fallschaden durch Sprünge", true);
            c.on(PlayerJumpEvent.class, e -> { String k = "s." + e.getPlayer().getUniqueId(); c.state().set(k, c.state().getInt(k) + 1); });
            c.everyPlayer(5, p -> { int n = c.state().getInt("s." + p.getUniqueId()); double v = Math.min(8, 0.42 * n * per.get() / 100.0); c.mod(p, Compat.JUMP_STRENGTH, v); c.mod(p, Compat.SAFE_FALL_DISTANCE, fall.on() ? 0 : 1000 * Math.min(1, v)); });
        });
        m.add(BEWEGUNG, "immer_schneller", "Immer schneller", Material.SUGAR, "Je weiter du läufst, desto schneller wirst du", c -> {
            Setting per = c.num("zuwachs", "Zuwachs pro 100 Blöcke", 5, 1, 100, 1, " %");
            c.onStep(e -> { if (horizontal(e)) { String k = "w." + e.getPlayer().getUniqueId(); c.state().set(k, c.state().getInt(k) + 1); } });
            c.everyPlayer(20, p -> c.mod(p, Compat.MOVEMENT_SPEED, Math.min(0.9, 0.1 * c.state().getInt("w." + p.getUniqueId()) / 100.0 * per.get() / 100.0)));
        });
        m.add(BEWEGUNG, "nie_zweimal", "Nie zweimal denselben Block", Material.CRACKED_STONE_BRICKS, "Betrittst du einen Block ein zweites Mal, bekommst du Schaden", c -> {
            Setting dmg = c.num("schaden", "Schaden", 4, 1, 40, 1, " halbe Herzen");
            Set<Block> seen = c.set();
            Map<UUID, Block> on = c.map();
            c.everyPlayer(1, p -> { Block b = Util.ground(p); if (!b.isSolid() || b.equals(on.put(p.getUniqueId(), b))) return; if (!seen.add(b)) Util.hurt(p, dmg.get(), "Einen Block zweimal betreten"); });
        });
        m.add(BEWEGUNG, "zusammen", "Zusammenbleiben", Material.LEAD, "Entfernt ihr euch zu weit voneinander, bekommt ihr Schaden", c -> {
            Setting d = c.num("abstand", "Höchstabstand", 20, 2, 500, 5, " Blöcke");
            c.everyPlayer(20, p -> { for (Player o : c.players()) if (o != p && (o.getWorld() != p.getWorld() || o.getLocation().distance(p.getLocation()) > d.get())) { p.sendActionBar(Util.mm("<red>Zu weit von {0} entfernt!", o.getName())); Util.hurt(p, 2, "Zu weit von den anderen entfernt"); return; } });
        });
        m.add(BEWEGUNG, "abstand", "Abstand halten", Material.COMPARATOR, "Kommt ihr euch zu nahe, bekommt ihr Schaden", c -> {
            Setting d = c.num("abstand", "Mindestabstand", 10, 1, 200, 1, " Blöcke");
            c.everyPlayer(20, p -> { for (Player o : c.players()) if (o != p && o.getWorld() == p.getWorld() && o.getLocation().distance(p.getLocation()) < d.get()) { Util.hurt(p, 2, "Anderen zu nahe gekommen"); return; } });
        });
        m.add(BEWEGUNG, "kein_springen", "Nicht springen", Material.RABBIT_HIDE, "Springen ist nicht möglich", c -> c.on(PlayerJumpEvent.class, e -> { e.setCancelled(true); }));
        m.add(BEWEGUNG, "nur_schleichen", "Nur schleichen", Material.LEATHER_LEGGINGS, "Bewegst du dich ohne zu schleichen, bekommst du Schaden", c -> c.onStep(e -> { if (horizontal(e) && !e.getPlayer().isSneaking() && e.getPlayer().isOnGround()) Util.hurt(e.getPlayer(), 1, "Nicht geschlichen"); }));
        m.add(BEWEGUNG, "kein_sprinten", "Nicht sprinten", Material.CHAINMAIL_BOOTS, "Sprinten macht dich kurz stocksteif", c -> c.on(PlayerToggleSprintEvent.class, e -> { if (e.isSprinting()) e.getPlayer().addPotionEffect(new PotionEffect(Compat.SLOWNESS, 30, 6)); }));
        m.add(BEWEGUNG, "keine_richtung", "Verbotene Richtung", Material.COMPASS, "In eine Himmelsrichtung darfst du nie laufen", c -> {
            Setting dir = c.choice("richtung", "Verboten", 0, "Norden", "Osten", "Süden", "Westen", "Wechselt jede Minute");
            c.every(1200, () -> { c.state().set("r", Util.rnd(0, 3)); if (dir.get() == 4) Util.say("Verbotene Richtung: <red>{0}", Lang.t(dir.choices[c.state().getInt("r")])); });
            c.onStep(e -> {
                int d = dir.get() == 4 ? c.state().getInt("r") : dir.get(), dx = e.getTo().getBlockX() - e.getFrom().getBlockX(), dz = e.getTo().getBlockZ() - e.getFrom().getBlockZ();
                if (d == 0 && dz < 0 || d == 1 && dx > 0 || d == 2 && dz > 0 || d == 3 && dx < 0) Util.hurt(e.getPlayer(), 2, "In die verbotene Richtung gelaufen");
            });
        });
        m.add(BEWEGUNG, "nur_hoch", "Nur nach oben", Material.LADDER, "Kommst du unter deinen höchsten Punkt, bekommst du Schaden", c -> {
            Setting tol = c.num("toleranz", "Toleranz", 5, 0, 100, 1, " Blöcke");
            Map<UUID, Integer> top = c.map();
            c.everyPlayer(20, p -> { int y = p.getLocation().getBlockY(), t = Math.max(y, top.getOrDefault(p.getUniqueId(), y)); top.put(p.getUniqueId(), t); if (y < t - tol.get()) Util.hurt(p, 2, "Zu tief gefallen"); });
            c.always(PlayerRespawnEvent.class, e -> top.remove(e.getPlayer().getUniqueId()));
            c.always(PlayerChangedWorldEvent.class, e -> top.remove(e.getPlayer().getUniqueId()));
        });
        m.add(BEWEGUNG, "runter_tot", "Runter ist tödlich", Material.CHAINMAIL_BOOTS, "Wer auch nur einen Block tiefer steht als vorher, stirbt", c -> {
            Setting tol = c.num("toleranz", "Erlaubte Tiefe", 0, 0, 20, 1, " Blöcke");
            Map<UUID, Double> last = c.map();
            c.everyPlayer(1, p -> {
                if (!p.isOnGround()) return;
                double y = p.getLocation().getY(), o = last.getOrDefault(p.getUniqueId(), y);
                // Stufen und Teppiche sind kein ganzer Block.
                if (y <= o - 0.9 - tol.get()) { last.remove(p.getUniqueId()); Util.kill(p, "Nach unten gegangen"); } else if (y > o || y < o - 0.9) last.put(p.getUniqueId(), y); else last.putIfAbsent(p.getUniqueId(), y);
            });
            c.always(PlayerRespawnEvent.class, e -> last.remove(e.getPlayer().getUniqueId()));
            c.always(PlayerTeleportEvent.class, e -> last.remove(e.getPlayer().getUniqueId()));
        });
        m.add(BEWEGUNG, "nur_minecart", "Nur im Minecart", Material.MINECART, "Fortbewegen darfst du dich nur im Minecart, zu Fuß gibt es Schaden", c -> {
            Setting steps = c.num("schritte", "Erlaubte Schritte zu Fuß", 3, 0, 100, 1, " Blöcke");
            Setting dmg = c.num("schaden", "Schaden pro Schritt", 4, 1, 40, 1, " halbe Herzen");
            Setting kit = c.bool("paket", "Startpaket mit Minecart und Schienen", true);
            Map<UUID, Integer> foot = c.map();
            c.everyPlayer(20, p -> {
                if (p.getVehicle() instanceof org.bukkit.entity.Minecart) foot.remove(p.getUniqueId());
                List<String> got = c.state().getStringList("paket");
                if (!kit.on() || got.contains(p.getUniqueId().toString())) return;
                got.add(p.getUniqueId().toString());
                c.state().set("paket", got);
                Util.give(p, new org.bukkit.inventory.ItemStack(Material.MINECART), new org.bukkit.inventory.ItemStack(Material.RAIL, 64), new org.bukkit.inventory.ItemStack(Material.POWERED_RAIL, 32), new org.bukkit.inventory.ItemStack(Material.REDSTONE_TORCH, 16));
            });
            c.onStep(e -> {
                Player p = e.getPlayer();
                if (!horizontal(e) || p.isInsideVehicle()) return;
                int n = foot.merge(p.getUniqueId(), 1, Integer::sum);
                if (n > steps.get()) Util.hurt(p, dmg.get(), "Zu Fuß gegangen");
                else p.sendActionBar(Util.mm("<yellow>Noch {0} Schritte zu Fuß", steps.get() - n));
            });
        });
        m.add(BEWEGUNG, "level_teleport", "Level = Teleport", Material.ENCHANTING_TABLE, "Jedes neue Level teleportiert dich an einen zufälligen Ort", c -> {
            Setting r = c.num("radius", "Radius", 300, 5, 10000, 50, " Blöcke");
            Triggers.install(Triggers.get("level"), c, () -> 1, p -> Util.randomTeleport(p, r.get()));
        });
        m.add(BEWEGUNG, "schaden_teleport", "Schaden = Teleport", Material.CHORUS_FRUIT, "Jeder Treffer teleportiert dich an einen zufälligen Ort", c -> {
            Setting r = c.num("radius", "Radius", 200, 5, 10000, 50, " Blöcke");
            Triggers.install(Triggers.get("schaden"), c, () -> 1, p -> Util.randomTeleport(p, r.get()));
        });
        m.add(BEWEGUNG, "rutschig", "Alles ist rutschig", Material.BLUE_ICE, "Du rutschst auf jedem Boden weiter", c -> c.on(PlayerMoveEvent.class, e -> {
            Player p = e.getPlayer();
            if (!p.isOnGround() || p.isSneaking() || !e.hasChangedPosition()) return;
            Vector v = e.getTo().toVector().subtract(e.getFrom().toVector()).setY(0);
            if (v.lengthSquared() > 0.001 && v.lengthSquared() < 0.6) p.setVelocity(v.multiply(1.12).setY(p.getVelocity().getY()));
        }));
        m.add(BEWEGUNG, "schleich_teleport", "Schleich-Teleport", Material.ENDER_PEARL, "Jedes Schleichen teleportiert dich irgendwohin in der Nähe", c -> { Setting r = c.num("radius", "Radius", 30, 3, 1000, 10, " Blöcke"); c.on(PlayerToggleSneakEvent.class, e -> { if (e.isSneaking()) Util.randomTeleport(e.getPlayer(), r.get()); }); });
        m.add(BEWEGUNG, "immer_springen", "Dauerspringer", Material.RABBIT_FOOT, "Sobald du den Boden berührst, springst du wieder", c -> c.everyPlayer(2, p -> { if (p.isOnGround() && !p.isSneaking()) p.setVelocity(p.getVelocity().setY(0.42)); }));
        m.add(BEWEGUNG, "windstoss", "Windstöße", Compat.material("WIND_CHARGE", Material.FEATHER), "Der Wind schubst dich immer wieder in eine zufällige Richtung", c -> { Setting s = c.num("staerke", "Stärke", 6, 1, 30, 1, ""); c.intervalPlayer(15, 1, 600, p -> Actions.get("schubsen").run().run(p, s.get())); });
        m.add(BEWEGUNG, "kein_wasser", "Wasserscheu", Material.WATER_BUCKET, "Wasser zu berühren ist tödlich, auch Regen tut weh", c -> c.everyPlayer(10, p -> { if (p.isInWater()) Util.kill(p, "Wasser berührt"); else if (p.isInRain()) Util.hurt(p, 1, "Im Regen gestanden"); }));
        m.add(BEWEGUNG, "hoehenangst", "Höhenlimit", Material.FEATHER, "Außerhalb des erlaubten Höhenbereichs bekommst du Schaden", c -> {
            Setting lo = c.num("min", "Tiefster Punkt", 50, -64, 320, 5, ""), hi = c.num("max", "Höchster Punkt", 100, -64, 320, 5, "");
            c.everyPlayer(20, p -> { if (p.getLocation().getY() < lo.get() || p.getLocation().getY() > hi.get()) { p.sendActionBar(Util.mm("<red>Erlaubt ist nur Y {0} bis {1}", lo.get(), hi.get())); Util.hurt(p, 2, "Den Höhenbereich verlassen"); } });
        });
        m.add(BEWEGUNG, "drehverbot", "Schwindel", Material.RECOVERY_COMPASS, "Wer sich zu schnell umschaut, dem wird schlecht", c -> {
            Setting max = c.num("grenze", "Drehung pro Sekunde", 270, 45, 2000, 45, "°");
            Map<UUID, Float> sum = c.map();
            c.on(PlayerMoveEvent.class, e -> { float d = Math.abs(e.getTo().getYaw() - e.getFrom().getYaw()) % 360; sum.merge(e.getPlayer().getUniqueId(), Math.min(d, 360 - d), Float::sum); });
            c.everyPlayer(20, p -> { Float d = sum.remove(p.getUniqueId()); if (d != null && d > max.get()) { p.addPotionEffect(new PotionEffect(Compat.NAUSEA, 160, 0)); Util.hurt(p, 1, "Zu schnell gedreht"); } });
        });
        m.add(BEWEGUNG, "simon", "Simon sagt", Material.GOAT_HORN, "Immer wieder ein Kommando: springen, schleichen, stillstehen, hoch- oder runterschauen", c -> {
            Setting time = c.num("zeit", "Zeit zum Reagieren", 5, 2, 30, 1, " s");
            String[] cmd = {"SPRINGEN!", "SCHLEICHEN!", "NICHT BEWEGEN!", "NACH OBEN SCHAUEN!", "NACH UNTEN SCHAUEN!"};
            int[] s = {-1, 0};
            Set<UUID> ok = c.set();
            c.onDisable(() -> s[0] = -1);
            c.interval(60, 10, 1800, () -> { s[0] = Util.rnd(0, 4); s[1] = time.get() * 10; ok.clear(); if (s[0] == 2) c.players().forEach(p -> ok.add(p.getUniqueId())); for (Player p : c.players()) { Util.title(p, "<gold>Simon sagt", cmd[s[0]], 2); Util.sound(p, Sound.BLOCK_NOTE_BLOCK_BELL, 1); } });
            c.on(PlayerJumpEvent.class, e -> { if (s[0] == 0) ok.add(e.getPlayer().getUniqueId()); });
            // Eine Sekunde Reaktionszeit, bevor "Nicht bewegen" zählt.
            c.on(PlayerMoveEvent.class, e -> { if (s[0] == 2 && s[1] < time.get() * 10 - 10 && e.getFrom().distanceSquared(e.getTo()) > 0.002) ok.remove(e.getPlayer().getUniqueId()); });
            c.every(2, () -> {
                if (s[0] < 0) return;
                for (Player p : c.players()) {
                    if (s[0] == 1 && p.isSneaking() || s[0] == 3 && p.getLocation().getPitch() < -70 || s[0] == 4 && p.getLocation().getPitch() > 70) ok.add(p.getUniqueId());
                    c.bar(p, Util.mm("<gold>{0}", Lang.t(cmd[s[0]])), s[1] / (time.get() * 10.0), ok.contains(p.getUniqueId()) ? BossBar.Color.GREEN : BossBar.Color.RED);
                }
                if (--s[1] > 0) return;
                s[0] = -1;
                c.hideBars();
                for (Player p : c.players()) if (!ok.contains(p.getUniqueId())) Util.kill(p, "Nicht auf Simon gehört");
            });
        });
    }

}
