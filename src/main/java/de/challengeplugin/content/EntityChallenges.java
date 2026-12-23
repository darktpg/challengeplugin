package de.challengeplugin.content;

import de.challengeplugin.core.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

import static de.challengeplugin.core.Category.ENTITIES;

public final class EntityChallenges {
    private static final String COPY = "cp_kopie";

    private EntityChallenges() {}

    private static void nearby(Challenge c, int ticks, double r, java.util.function.BiConsumer<Player, Mob> f) {
        c.everyPlayer(ticks, p -> { for (Mob e : p.getLocation().getNearbyEntitiesByType(Mob.class, r)) f.accept(p, e); });
    }

    private static boolean boss(Entity e) { return e instanceof EnderDragon || e instanceof Wither; }

    public static void register(ChallengeManager m) {
        m.add(ENTITIES, "mobs_verdoppeln", "Mobs vermehren sich", Material.SLIME_BALL, "Triffst du einen Mob, verdoppelt er sich", c -> {
            Setting when = c.choice("wann", "Wann", 0, "Beim Treffer", "Beim Tod");
            Setting max = c.num("max", "Höchstens in der Nähe", 60, 5, 300, 5, "");
            java.util.function.Consumer<LivingEntity> copy = e -> {
                if (e instanceof Player || boss(e) || e.getNearbyEntities(24, 24, 24).size() >= max.get()) return;
                Util.later(1, () -> e.getWorld().spawnEntity(e.getLocation(), e.getType()).addScoreboardTag(COPY));
            };
            c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> { if (!when.on() && e.getEntity() instanceof LivingEntity l && source(e.getDamager()) instanceof Player p && c.active(p)) copy.accept(l); });
            // Kopien teilen sich beim Tod nicht erneut, sonst käme man nie zum Ende.
            c.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> { if (when.on() && e.getEntity().getKiller() != null && !e.getEntity().getScoreboardTags().contains(COPY)) { copy.accept(e.getEntity()); copy.accept(e.getEntity()); } });
        });
        m.add(ENTITIES, "mobs_unsichtbar", "Unsichtbare Mobs", Material.GLASS_BOTTLE, "Alle Mobs in eurer Nähe sind unsichtbar", c -> nearby(c, 40, 64, (p, e) -> e.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 100, 0, false, false))));
        m.add(ENTITIES, "medusa", "Medusa", Material.ENDER_EYE, "Schaust du einem Mob in die Augen, versteinert einer von euch", c -> {
            Setting who = c.choice("wer", "Wer versteinert", 0, "Der Spieler", "Der Mob", "Beide");
            Setting time = c.num("dauer", "Dauer", 5, 1, 60, 1, " s");
            Map<UUID, Integer> stone = c.map();
            c.everyPlayer(2, p -> {
                Integer until = stone.get(p.getUniqueId());
                if (until != null) {
                    // Zwei Sekunden Schonfrist, um wegzuschauen.
                    if (until > Bukkit.getCurrentTick() - 40) return;
                    stone.remove(p.getUniqueId());
                }
                for (Mob e : p.getLocation().getNearbyEntitiesByType(Mob.class, 20)) {
                    if (!looks(p, e) || !p.hasLineOfSight(e)) continue;
                    if (who.get() != 1) {
                        stone.put(p.getUniqueId(), Bukkit.getCurrentTick() + time.get() * 20);
                        p.addPotionEffect(new PotionEffect(Compat.MINING_FATIGUE, time.get() * 20, 4));
                        Util.title(p, "<gray><bold>Versteinert!", "", 2);
                        Util.sound(p, Sound.BLOCK_STONE_PLACE, 0.5f);
                    }
                    if (who.get() != 0 && e.hasAI() && !boss(e)) {
                        e.setAI(false);
                        e.getWorld().playSound(e.getLocation(), Sound.BLOCK_STONE_PLACE, 1, 0.5f);
                        Util.later(time.get() * 20, () -> { if (e.isValid()) e.setAI(true); });
                    }
                    if (who.get() != 1) break;
                }
            });
            c.on(org.bukkit.event.player.PlayerMoveEvent.class, e -> {
                Integer until = stone.get(e.getPlayer().getUniqueId());
                if (until == null || until <= Bukkit.getCurrentTick() || !e.hasChangedPosition()) return;
                Location to = e.getFrom().clone();
                // Fallen bleibt erlaubt, sonst hängt man in der Luft fest.
                if (e.getTo().getY() < e.getFrom().getY()) to.setY(e.getTo().getY());
                to.setYaw(e.getTo().getYaw());
                to.setPitch(e.getTo().getPitch());
                e.setTo(to);
            });
        });
        m.add(ENTITIES, "nicht_ansehen", "Nicht ansehen!", Material.CARVED_PUMPKIN, "Einen Mob direkt anzusehen tut weh", c -> {
            Setting dmg = c.num("schaden", "Schaden pro Sekunde", 2, 1, 40, 1, " halbe Herzen");
            c.everyPlayer(20, p -> { for (Mob e : p.getLocation().getNearbyEntitiesByType(Mob.class, 24)) if (looks(p, e) && p.hasLineOfSight(e)) { Util.hurt(p, dmg.get(), "Einen Mob angesehen"); return; } });
        });
        m.add(ENTITIES, "chunk_mobs", "Neuer Chunk, neuer Mob", Material.MAP, "In jedem neu betretenen Chunk spawnt ein zufälliger Mob", c -> {
            Set<String> seen = c.set();
            Setting n = c.num("menge", "Mobs pro Chunk", 1, 1, 20, 1, "");
            Setting bosses = c.bool("bosse", "Auch Wither und Warden", false);
            c.everyPlayer(10, p -> {
                if (!seen.add(p.getWorld().getName() + p.getChunk().getChunkKey())) return;
                for (int i = 0; i < n.get(); i++) Actions.spawn(Actions.near(p, 3, 8), Util.pick(bosses.on() ? Pools.mobs(2).stream().filter(t -> t != EntityType.ENDER_DRAGON).toList() : Pools.spawnable()));
            });
        });
        m.add(ENTITIES, "geladene_creeper", "Geladene Creeper", Material.CREEPER_HEAD, "Alle Creeper sind geladen", c -> nearby(c, 20, 64, (p, e) -> { if (e instanceof Creeper x && !x.isPowered()) x.setPowered(true); }));
        m.add(ENTITIES, "riesen", "Riesige Mobs", Material.IRON_BLOCK, "Alle Mobs sind riesig", c -> scaled(c, 3, 2, 10));
        m.add(ENTITIES, "winzlinge", "Winzige Mobs", Material.IRON_NUGGET, "Alle Mobs sind winzig und schnell", c -> { resize(c, () -> 0.3); nearby(c, 60, 48, (p, e) -> e.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1, false, false))); });
        m.add(ENTITIES, "schnelle_mobs", "Schnelle Mobs", Material.SUGAR, "Mobs sind viel schneller", c -> { Setting l = c.num("stufe", "Stufe", 3, 1, 10, 1, ""); nearby(c, 40, 48, (p, e) -> e.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, l.get() - 1, false, false))); });
        m.add(ENTITIES, "starke_mobs", "Starke Mobs", Material.NETHERITE_SWORD, "Mobs machen viel mehr Schaden", c -> { Setting f = c.num("faktor", "Schaden", 3, 2, 20, 1, "×"); c.on(EntityDamageByEntityEvent.class, e -> { if (e.getEntity() instanceof Player && source(e.getDamager()) instanceof Mob) e.setDamage(e.getDamage() * f.get()); }); });
        m.add(ENTITIES, "todesexplosion", "Explosiver Tod", Material.GUNPOWDER, "Sterbende Mobs explodieren", c -> { Setting p = c.num("staerke", "Sprengkraft", 3, 1, 10, 1, ""); c.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> { if (!(e.getEntity() instanceof Player) && e.getEntity().getKiller() != null) { Location l = e.getEntity().getLocation(); Util.later(1, () -> l.createExplosion(p.get())); } }); });
        m.add(ENTITIES, "aggressiv", "Alle gegen dich", Material.BEEF, "Auch friedliche Tiere greifen an", c -> {
            Setting dmg = c.num("schaden", "Schaden", 2, 1, 20, 1, " halbe Herzen");
            nearby(c, 10, 16, (p, e) -> {
                if (e instanceof Enemy || e instanceof Tameable t && t.isTamed()) return;
                e.getPathfinder().moveTo(p, 1.6);
                if (e.getLocation().distanceSquared(p.getLocation()) < 3 && p.getNoDamageTicks() == 0) p.damage(dmg.get(), e);
            });
        });
        m.add(ENTITIES, "mob_turm", "Mob-Türme", Material.SADDLE, "Mobs spawnen als Reitertürme", c -> { Setting h = c.num("hoehe", "Höhe", 3, 2, 10, 1, ""); c.on(CreatureSpawnEvent.class, EventPriority.MONITOR, e -> {
            if (e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
            LivingEntity base = e.getEntity();
            Util.later(1, () -> { Entity b = base; for (int i = 1; i < h.get() && b.isValid(); i++) { Entity t = b.getWorld().spawnEntity(b.getLocation(), Util.pick(Pools.spawnableMonsters())); b.addPassenger(t); b = t; } });
        }); });
        m.add(ENTITIES, "block_mob", "Mobs in Blöcken", Material.INFESTED_STONE, "Aus abgebauten Blöcken springt manchmal ein Mob", c -> { Setting ch = c.num("chance", "Chance", 15, 1, 100, 1, " %"); c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> { if (c.active(e.getPlayer()) && Util.chance(ch.get())) Util.later(1, () -> Actions.spawn(e.getBlock().getLocation().toCenterLocation(), Util.pick(Pools.spawnable()))); }); });
        m.add(ENTITIES, "schaden_mob", "Schaden ruft Mobs", Material.BELL, "Jeder Schaden, den du bekommst, ruft ein Monster", c -> Triggers.install(Triggers.get("schaden"), c, () -> 1, p -> Actions.spawn(Actions.near(p, 3, 8), Util.pick(Pools.spawnableMonsters()))));
        m.add(ENTITIES, "verfolger", "Der Verfolger", Material.WITHER_SKELETON_SKULL, "Etwas Unsterbliches jagt dich ohne Pause. Berührt es dich, bist du tot", c -> {
            Setting speed = c.num("tempo", "Tempo", 10, 3, 30, 1, "");
            Setting dist = c.num("abstand", "Startabstand", 60, 10, 200, 10, " Blöcke");
            Map<UUID, ArmorStand> hunter = c.map();
            c.onDisable(() -> hunter.values().forEach(Entity::remove));
            c.onReset(() -> Bukkit.getWorlds().forEach(w -> w.getEntitiesByClass(ArmorStand.class).stream().filter(a -> a.getScoreboardTags().contains("cp_verfolger")).forEach(Entity::remove)));
            c.everyPlayer(2, p -> {
                ArmorStand a = hunter.get(p.getUniqueId());
                if (a == null || !a.isValid() || a.getWorld() != p.getWorld()) {
                    if (a != null) a.remove();
                    double w = Util.rnd(0, Math.PI * 2);
                    a = p.getWorld().spawn(p.getLocation().add(Math.cos(w) * dist.get(), 0, Math.sin(w) * dist.get()), ArmorStand.class, x -> {
                        x.setInvulnerable(true);
                        x.setGravity(false);
                        x.setBasePlate(false);
                        x.setArms(true);
                        x.setPersistent(false);
                        x.setGlowing(true);
                        x.addScoreboardTag("cp_verfolger");
                        x.getEquipment().setHelmet(new org.bukkit.inventory.ItemStack(Material.WITHER_SKELETON_SKULL));
                        x.getEquipment().setChestplate(new org.bukkit.inventory.ItemStack(Material.NETHERITE_CHESTPLATE));
                        x.setDisabledSlots(org.bukkit.inventory.EquipmentSlot.values());
                    });
                    hunter.put(p.getUniqueId(), a);
                    return;
                }
                Vector v = p.getLocation().toVector().subtract(a.getLocation().toVector());
                double d = v.length();
                if (d < 1) { hunter.remove(p.getUniqueId()); a.remove(); Util.kill(p, "Vom Verfolger eingeholt"); return; }
                Location l = a.getLocation().add(v.normalize().multiply(speed.get() / 40.0));
                l.setDirection(v);
                a.teleport(l);
                if (d < 12 && Bukkit.getCurrentTick() % 20 < 2) Util.sound(p, Sound.ENTITY_WARDEN_HEARTBEAT, 1);
            });
        });
        m.add(ENTITIES, "blutmond", "Blutmond", Material.REDSTONE_BLOCK, "Jede Nacht kommen Wellen von Monstern", c -> { Setting n = c.num("menge", "Monster pro Welle", 5, 1, 40, 1, ""); c.intervalPlayer(40, 5, 600, p -> { long t = p.getWorld().getTime(); if (p.getWorld().getEnvironment() != World.Environment.NORMAL || t > 13000 && t < 23000) for (int i = 0; i < n.get(); i++) Actions.spawn(Actions.near(p, 8, 18), Util.pick(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.HUSK, EntityType.STRAY, EntityType.WITCH, EntityType.VINDICATOR)); }); });
        m.add(ENTITIES, "babys", "Baby-Alarm", Material.TURTLE_EGG, "Alle Mobs sind Babys", c -> c.on(CreatureSpawnEvent.class, e -> { if (e.getEntity() instanceof Ageable a) a.setBaby(); }));
        m.add(ENTITIES, "keine_drops", "Mobs droppen nichts", Material.BARRIER, "Kein Mob lässt mehr Beute fallen", c -> c.on(EntityDeathEvent.class, e -> { if (!(e.getEntity() instanceof Player)) e.getDrops().clear(); }));
        m.add(ENTITIES, "ruestungsmobs", "Gepanzerte Mobs", Material.DIAMOND_CHESTPLATE, "Monster tragen volle Diamantrüstung", c -> c.on(CreatureSpawnEvent.class, e -> {
            var q = e.getEntity().getEquipment();
            if (q == null || !(e.getEntity() instanceof Enemy)) return;
            q.setHelmet(new org.bukkit.inventory.ItemStack(Material.DIAMOND_HELMET));
            q.setChestplate(new org.bukkit.inventory.ItemStack(Material.DIAMOND_CHESTPLATE));
            q.setLeggings(new org.bukkit.inventory.ItemStack(Material.DIAMOND_LEGGINGS));
            q.setBoots(new org.bukkit.inventory.ItemStack(Material.DIAMOND_BOOTS));
        }));
        m.add(ENTITIES, "teleport_mobs", "Teleportierende Mobs", Material.CHORUS_FRUIT, "Mobs teleportieren sich ständig zu dir", c -> c.intervalPlayer(10, 1, 600, p -> { List<Mob> l = new ArrayList<>(p.getLocation().getNearbyEntitiesByType(Mob.class, 40)); l.removeIf(EntityChallenges::boss); if (!l.isEmpty()) Util.pick(l).teleport(Actions.near(p, 1, 3)); }));
        m.add(ENTITIES, "magnet", "Mob-Magnet", Material.IRON_INGOT, "Alle Mobs werden zu dir gezogen", c -> nearby(c, 5, 24, (p, e) -> { Vector v = p.getLocation().toVector().subtract(e.getLocation().toVector()); if (v.lengthSquared() > 6 && !boss(e)) e.setVelocity(e.getVelocity().add(v.normalize().multiply(0.15))); }));
        m.add(ENTITIES, "toedliche_treffer", "Ein Treffer, tot", Material.TOTEM_OF_UNDYING, "Jeder Treffer eines Mobs ist tödlich", c -> c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> { if (e.getEntity() instanceof Player p && source(e.getDamager()) instanceof Mob && e.getFinalDamage() > 0) Util.later(1, () -> Util.kill(p, "Von einem Mob getroffen")); }));
        m.add(ENTITIES, "mob_heilung", "Zähe Mobs", Material.GOLDEN_APPLE, "Mobs regenerieren ständig Leben", c -> nearby(c, 20, 32, (p, e) -> { if (e.getHealth() < Compat.maxHealth(e)) Compat.heal(e, 2); }));
        m.add(ENTITIES, "tauschtreffer", "Platztausch beim Treffer", Material.ENDER_PEARL, "Triffst du einen Mob, tauscht ihr die Plätze", c -> c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> {
            if (!(source(e.getDamager()) instanceof Player p) || !c.active(p) || !(e.getEntity() instanceof LivingEntity t) || boss(t)) return;
            Util.later(1, () -> { if (!c.active(p) || !t.isValid() || t.getWorld() != p.getWorld()) return; Location a = p.getLocation(), b = t.getLocation(); p.teleport(b); t.teleport(a); });
        }));
        m.add(ENTITIES, "mob_diebe", "Diebische Mobs", Material.FOX_SPAWN_EGG, "Trifft dich ein Mob, stiehlt er ein zufälliges Item", c -> c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> {
            if (!(e.getEntity() instanceof Player p) || !c.active(p) || !(source(e.getDamager()) instanceof Mob t)) return;
            var i = Actions.removeRandom(p);
            if (i == null) return;
            // Wer den Dieb tötet, bekommt die Beute zurück.
            if (t.getEquipment() != null) { t.getEquipment().setItemInMainHand(i); t.getEquipment().setItemInMainHandDropChance(1); }
            Util.tell(p, "<red>Dir wurde etwas gestohlen!</red> Töte den Dieb, um es zurückzubekommen.");
        }));
        m.add(ENTITIES, "aufgedreht", "Kopfüber", Material.NAME_TAG, "Alle Mobs stehen auf dem Kopf", c -> {
            nearby(c, 40, 48, (p, e) -> { if (e.customName() == null) { e.customName(net.kyori.adventure.text.Component.text("Dinnerbone")); e.addScoreboardTag("cp_kopf"); } });
            c.onDisable(() -> Bukkit.getWorlds().forEach(w -> w.getLivingEntities().stream().filter(e -> e.removeScoreboardTag("cp_kopf")).forEach(e -> e.customName(null))));
        });
    }

    private static void scaled(Challenge c, int def, int min, int max) {
        Setting s = c.num("groesse", "Größe", def, min, max, 1, "×");
        resize(c, s::get);
    }

    private static void resize(Challenge c, java.util.function.DoubleSupplier size) {
        Compat.need(Compat.SCALE);
        nearby(c, 20, 64, (p, e) -> { var a = e.getAttribute(Compat.SCALE); if (a != null && a.getBaseValue() != size.getAsDouble()) { a.setBaseValue(size.getAsDouble()); e.addScoreboardTag("cp_groesse"); } });
        c.onDisable(() -> Bukkit.getWorlds().forEach(w -> w.getLivingEntities().stream().filter(e -> e.removeScoreboardTag("cp_groesse")).forEach(e -> Randomizers.scale(e, 1))));
    }

    static boolean looks(Player p, LivingEntity e) {
        Vector v = e.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector());
        double d = v.length();
        // Toleranz wie beim Enderman: je weiter weg, desto genauer muss man schauen.
        return d > 0.1 && p.getEyeLocation().getDirection().dot(v.normalize()) > 1 - 0.03 / Math.max(1, d);
    }

    /** Wer steckt hinter dem Treffer? Bei Geschossen der Schütze. */
    static Entity source(Entity damager) { return damager instanceof Projectile p && p.getShooter() instanceof Entity s ? s : damager; }
}
