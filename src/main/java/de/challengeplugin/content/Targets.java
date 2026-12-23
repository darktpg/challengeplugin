package de.challengeplugin.content;

import de.challengeplugin.core.Challenge;
import de.challengeplugin.core.Pools;
import de.challengeplugin.core.Util;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.advancement.Advancement;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.BiConsumer;

/** Aufgaben wie "Item besitzen" oder "Biom erreichen", gemeinsam für Zwischenziele und Force Battles. */
public final class Targets {
    public enum Type {
        ITEM("Item", Material.DIAMOND), BLOCK("Block", Material.GRASS_BLOCK), MOB("Mob", Material.ZOMBIE_HEAD), BIOM("Biom", Material.CHERRY_SAPLING),
        ADVANCEMENT("Advancement", Material.KNOWLEDGE_BOOK), HOEHE("Höhe", Material.FEATHER), KOORDINATEN("Koordinaten", Material.COMPASS),
        ESSEN("Essen", Material.COOKED_BEEF), SCHADEN("Schaden", Material.REDSTONE);

        public final String title;
        public final Material icon;

        Type(String title, Material icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    public record Target(Type type, String key) {
        @Override public String toString() { return type + "|" + key; }

        public static Target parse(String s) {
            int i = s.indexOf('|');
            return new Target(Type.valueOf(s.substring(0, i)), s.substring(i + 1));
        }

        public Material icon() {
            return switch (type) {
                case ITEM, BLOCK, ESSEN -> Material.valueOf(key);
                case MOB -> mobIcon(EntityType.valueOf(key));
                case ADVANCEMENT -> {
                    Advancement a = advancement();
                    yield a == null || a.getDisplay() == null ? type.icon : a.getDisplay().icon().getType();
                }
                default -> type.icon;
            };
        }

        public de.challengeplugin.core.Goal.Entry entry() {
            return new de.challengeplugin.core.Goal.Entry(icon(), name(), List.of(), false, type == Type.MOB ? "mob/" + key : "item/" + icon().name());
        }

        public Advancement advancement() { return Bukkit.getAdvancement(NamespacedKey.fromString(key)); }

        /** Nur der Name, z. B. "Diamant". */
        public Component name() {
            return switch (type) {
                case ITEM, BLOCK, ESSEN -> Component.translatable(Material.valueOf(key));
                case MOB -> Component.translatable(EntityType.valueOf(key));
                case BIOM -> biomeName(key);
                case ADVANCEMENT -> {
                    Advancement a = advancement();
                    yield a == null || a.getDisplay() == null ? Component.text(key) : a.getDisplay().title();
                }
                case HOEHE -> Component.text("Y = " + key);
                case KOORDINATEN -> {
                    String[] s = key.split(",");
                    yield Component.text("X " + s[1] + " / Z " + s[2]);
                }
                case SCHADEN -> Util.mm("{0} halbe Herzen", key);
            };
        }

        /** Die ganze Aufgabe, z. B. "Töte: Kuh". */
        public Component task() {
            return Util.mm(switch (type) {
                case ITEM -> "<gray>Besorge:</gray> <white>{0}";
                case BLOCK -> "<gray>Stehe auf:</gray> <white>{0}";
                case MOB -> "<gray>Töte:</gray> <white>{0}";
                case BIOM -> "<gray>Gehe ins Biom:</gray> <white>{0}";
                case ADVANCEMENT -> "<gray>Schaffe:</gray> <white>{0}";
                case HOEHE -> "<gray>Erreiche die Höhe:</gray> <white>{0}";
                case KOORDINATEN -> "<gray>Gehe zu:</gray> <white>{0}";
                case ESSEN -> "<gray>Iss:</gray> <white>{0}";
                case SCHADEN -> "<gray>Erleide auf einmal mindestens:</gray> <white>{0}";
            }, name());
        }
    }

    private Targets() {}

    public static Component biomeName(String key) { return Component.translatable("biome." + key.replace(':', '.')); }

    @SuppressWarnings("removal")
    public static Material mobIcon(EntityType t) {
        Material m = Material.matchMaterial(t.name() + "_SPAWN_EGG");
        return m != null ? m : t == EntityType.ENDER_DRAGON ? Material.DRAGON_HEAD : t == EntityType.WITHER ? Material.NETHER_STAR : Material.ZOMBIE_HEAD;
    }

    private static <T> T pick(List<T> l, Random r) { return l.get(r.nextInt(l.size())); }

    /** @param around Bezugspunkt für Höhen und Koordinaten */
    public static Target random(Type type, int level, Random r, Location around) {
        String key = switch (type) {
            case ITEM -> pick(Pools.items(level), r).name();
            case BLOCK -> pick(Pools.blocks(level), r).name();
            case MOB -> pick(Pools.mobs(level), r).name();
            case BIOM -> pick(Pools.biomes(level), r).getKey().toString();
            case ADVANCEMENT -> pick(Pools.advancements(level), r).getKey().toString();
            case HOEHE -> String.valueOf(around.getWorld().getMinHeight() + 6 + r.nextInt(level == 0 ? 180 : 300));
            case KOORDINATEN -> {
                int d = new int[]{150, 400, 1000}[level];
                yield around.getWorld().getName() + "," + (around.getBlockX() + r.nextInt(-d, d + 1)) + "," + (around.getBlockZ() + r.nextInt(-d, d + 1));
            }
            case ESSEN -> pick(Pools.foods().stream().filter(m -> level == 2 || Pools.items(level).contains(m)).toList(), r).name();
            case SCHADEN -> String.valueOf(1 + r.nextInt(6 + level * 5));
        };
        return new Target(type, key);
    }

    /** Aufgaben, die man durch Hinsehen prüfen kann; Mob, Essen und Schaden kommen über {@link #listen}. */
    public static boolean met(Target t, Player p) {
        return switch (t.type) {
            case ITEM -> Util.items(p).stream().anyMatch(i -> i.getType().name().equals(t.key));
            case BLOCK -> Util.ground(p).getType().name().equals(t.key);
            case BIOM -> p.getLocation().getBlock().getBiome().getKey().toString().equals(t.key);
            case HOEHE -> p.getLocation().getBlockY() == Integer.parseInt(t.key);
            case KOORDINATEN -> {
                String[] s = t.key.split(",");
                yield p.getWorld().getName().equals(s[0]) && Math.abs(p.getLocation().getX() - Integer.parseInt(s[1])) <= 5 && Math.abs(p.getLocation().getZ() - Integer.parseInt(s[2])) <= 5;
            }
            case ADVANCEMENT -> t.advancement() != null && p.getAdvancementProgress(t.advancement()).isDone();
            default -> false;
        };
    }

    /** Meldet erledigte Mob-, Essens- und Schadensaufgaben. */
    public static void listen(Challenge c, BiConsumer<Player, Target> done) {
        c.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> {
            Player p = e.getEntity().getKiller();
            if (p != null && c.active(p)) done.accept(p, new Target(Type.MOB, e.getEntityType().name()));
        });
        c.on(PlayerItemConsumeEvent.class, EventPriority.MONITOR, e -> done.accept(e.getPlayer(), new Target(Type.ESSEN, e.getItem().getType().name())));
        c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> {
            if (e.getEntity() instanceof Player p && c.active(p)) done.accept(p, new Target(Type.SCHADEN, String.valueOf((int) e.getFinalDamage())));
        });
    }

    /** Passt ein gemeldetes Ereignis zur gestellten Aufgabe? */
    public static boolean matches(Target want, Target got) {
        if (want.type != got.type) return false;
        return want.type == Type.SCHADEN ? Integer.parseInt(got.key) >= Integer.parseInt(want.key) : want.key.equals(got.key);
    }

    public static ItemStack display(Target t) { return new ItemStack(t.icon().isItem() ? t.icon() : Material.PAPER); }
}
