package de.challengeplugin.content;

import de.challengeplugin.core.Compat;
import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.Pools;
import de.challengeplugin.core.Util;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/** Aktionen für eigene Challenges und Erweiterungen; der Wert ist je nach Aktion Schaden, Anzahl oder Sekunden. */
public final class Actions {
    @FunctionalInterface public interface Run { void run(Player p, int value); }

    /** @param unit Bedeutung des Werts; null, wenn die Aktion keinen braucht */
    public record Action(String id, String name, Material icon, String unit, int def, Run run) {}

    private static final Map<String, Action> ALL = new LinkedHashMap<>();

    private Actions() {}

    public static Collection<Action> all() { return ALL.values(); }

    public static Action get(String id) { return ALL.get(id); }

    public static void add(Action a) {
        if (ALL.putIfAbsent(a.id, a) != null) throw new IllegalArgumentException("Aktion doppelt vergeben: " + a.id);
    }

    public static void remove(String id) { ALL.remove(id); }

    private static void add(String id, String name, Material icon, String unit, int def, Run run) { add(new Action(id, name, icon, unit, def, run)); }

    private static void effect(String id, String name, Material icon, PotionEffectType t, int level) {
        add(id, name, icon, "Sekunden", 5, (p, v) -> p.addPotionEffect(new PotionEffect(t, v * 20, level)));
    }

    public static Location near(Player p, int min, int max) {
        for (int i = 0; i < 12; i++) {
            double a = Util.rnd(0, Math.PI * 2), d = Util.rnd((double) min, max);
            Location l = p.getLocation().add(Math.cos(a) * d, 0, Math.sin(a) * d);
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3, 4}) {
                Block b = l.clone().add(0, dy, 0).getBlock();
                if (b.isPassable() && b.getRelative(0, 1, 0).isPassable() && b.getRelative(0, -1, 0).isSolid()) return b.getLocation().add(0.5, 0, 0.5);
            }
        }
        return p.getLocation();
    }

    public static Entity spawn(Location l, EntityType t) { return l.getWorld().spawnEntity(l, t); }

    /** Mischt alle Slots außer Rüstung und Zweithand. */
    public static void shuffle(Player p) {
        List<ItemStack> l = new ArrayList<>(Arrays.asList(p.getInventory().getStorageContents()));
        Collections.shuffle(l);
        p.getInventory().setStorageContents(l.toArray(ItemStack[]::new));
    }

    public static ItemStack removeRandom(Player p) {
        PlayerInventory inv = p.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) if (!Util.empty(inv.getItem(i))) slots.add(i);
        if (slots.isEmpty()) return null;
        int s = Util.pick(slots);
        ItemStack i = inv.getItem(s);
        inv.setItem(s, null);
        return i;
    }

    public static void swapPlayers() {
        List<Player> l = Util.players();
        if (l.size() < 2) return;
        Collections.shuffle(l);
        List<Location> loc = l.stream().map(Player::getLocation).toList();
        for (int i = 0; i < l.size(); i++) l.get(i).teleport(loc.get((i + 1) % loc.size()));
    }

    public static void register() {
        add("schaden", "Schaden", Material.IRON_SWORD, "halbe Herzen", 2, (p, v) -> Util.hurt(p, v, "eine Challenge war zu hart"));
        add("toeten", "Sofortiger Tod", Material.WITHER_SKELETON_SKULL, null, 0, (p, v) -> Util.kill(p, "eine Challenge war zu hart"));
        add("heilen", "Heilen", Material.GLISTERING_MELON_SLICE, "halbe Herzen", 2, (p, v) -> Compat.heal(p, v));
        add("hunger", "Hunger abziehen", Material.ROTTEN_FLESH, "Punkte", 2, (p, v) -> p.setFoodLevel(Math.max(0, p.getFoodLevel() - v)));
        add("saettigen", "Sättigen", Material.COOKED_BEEF, "Punkte", 4, (p, v) -> p.setFoodLevel(Math.min(20, p.getFoodLevel() + v)));
        add("zufallseffekt", "Zufälliger Effekt", Material.BREWING_STAND, "Sekunden", 15, (p, v) -> p.addPotionEffect(Pools.randomEffect(v, 3)));
        effect("blindheit", "Blindheit", Material.INK_SAC, PotionEffectType.BLINDNESS, 0);
        effect("levitation", "Schweben", Material.SHULKER_SHELL, PotionEffectType.LEVITATION, 1);
        effect("langsam", "Langsamkeit", Material.SOUL_SAND, Compat.SLOWNESS, 3);
        effect("schnell", "Schnelligkeit", Material.SUGAR, PotionEffectType.SPEED, 3);
        effect("gift", "Gift", Material.SPIDER_EYE, PotionEffectType.POISON, 0);
        effect("wither", "Wither", Material.WITHER_ROSE, PotionEffectType.WITHER, 0);
        effect("uebelkeit", "Übelkeit", Material.PUFFERFISH, Compat.NAUSEA, 0);
        effect("einfrieren", "Einfrieren", Material.BLUE_ICE, Compat.SLOWNESS, 200);
        add("item", "Zufälliges Item", Material.CHEST, "Anzahl", 1, (p, v) -> { for (int i = 0; i < v; i++) Util.give(p, Pools.randomItem(2, false)); });
        add("stack", "Zufälliger Stack", Material.SHULKER_BOX, "Anzahl", 1, (p, v) -> { for (int i = 0; i < v; i++) Util.give(p, Pools.randomItem(2, true)); });
        add("itemweg", "Zufälliges Item verlieren", Material.LAVA_BUCKET, "Anzahl", 1, (p, v) -> { for (int i = 0; i < v; i++) removeRandom(p); });
        add("handleer", "Item in der Hand verlieren", Material.BARRIER, null, 0, (p, v) -> p.getInventory().setItemInMainHand(null));
        add("fallenlassen", "Item in der Hand fallen lassen", Material.DROPPER, null, 0, (p, v) -> p.dropItem(true));
        add("inventarleer", "Inventar leeren", Material.STRUCTURE_VOID, null, 0, (p, v) -> p.getInventory().clear());
        add("mischen", "Inventar mischen", Material.HOPPER, null, 0, (p, v) -> shuffle(p));
        add("mob", "Zufälliger Mob", Material.PIG_SPAWN_EGG, "Anzahl", 1, (p, v) -> { for (int i = 0; i < Math.min(v, 20); i++) spawn(near(p, 2, 6), Util.pick(Pools.spawnable())); });
        add("monster", "Zufälliges Monster", Material.ZOMBIE_SPAWN_EGG, "Anzahl", 1, (p, v) -> { for (int i = 0; i < Math.min(v, 20); i++) spawn(near(p, 2, 6), Util.pick(Pools.spawnableMonsters())); });
        add("creeper", "Creeper", Material.CREEPER_HEAD, "Anzahl", 1, (p, v) -> { for (int i = 0; i < Math.min(v, 20); i++) spawn(near(p, 2, 5), EntityType.CREEPER); });
        add("silberfische", "Silberfische", Material.INFESTED_STONE, "Anzahl", 3, (p, v) -> { for (int i = 0; i < Math.min(v, 20); i++) spawn(near(p, 1, 3), EntityType.SILVERFISH); });
        add("explosion", "Explosion", Material.GUNPOWDER, "Stärke", 2, (p, v) -> p.getWorld().createExplosion(p.getLocation(), Math.min(v, 10)));
        add("tnt", "Gezündetes TNT", Material.TNT, "Anzahl", 1, (p, v) -> { for (int i = 0; i < Math.min(v, 20); i++) p.getWorld().spawn(p.getLocation().add(Util.rnd(-2.0, 2.0), 1, Util.rnd(-2.0, 2.0)), TNTPrimed.class); });
        add("blitz", "Blitzeinschlag", Material.LIGHTNING_ROD, null, 0, (p, v) -> p.getWorld().strikeLightning(p.getLocation()));
        add("feuer", "Anzünden", Material.FLINT_AND_STEEL, "Sekunden", 5, (p, v) -> p.setFireTicks(v * 20));
        add("amboss", "Amboss auf den Kopf", Material.ANVIL, null, 0, (p, v) -> anvil(p.getLocation().add(0, 12, 0)));
        add("hochwerfen", "In die Luft werfen", Material.SLIME_BLOCK, "Stärke", 5, (p, v) -> p.setVelocity(new Vector(0, Math.min(v, 30) * 0.25, 0)));
        add("schubsen", "Wegschubsen", Material.PISTON, "Stärke", 5, (p, v) -> p.setVelocity(new Vector(Util.rnd(-1.0, 1.0), 0.3, Util.rnd(-1.0, 1.0)).normalize().multiply(v * 0.3)));
        add("teleport", "Zufälliger Teleport", Material.ENDER_PEARL, "Blöcke Radius", 100, (p, v) -> Util.randomTeleport(p, Math.min(v, 10_000)));
        add("tauschen", "Alle Spieler tauschen Plätze", Material.ENDER_EYE, null, 0, (p, v) -> swapPlayers());
        add("lava", "Lava unter die Füße", Material.LAVA_BUCKET, null, 0, (p, v) -> under(p, Material.LAVA));
        add("blockweg", "Block unter den Füßen weg", Material.GLASS, null, 0, (p, v) -> under(p, Material.AIR));
        add("zufallsblock", "Zufälliger Block unter den Füßen", Material.JIGSAW, null, 0, (p, v) -> under(p, Util.pick(Pools.blocks(2))));
        add("spinnweben", "In Spinnweben hüllen", Material.COBWEB, null, 0, (p, v) -> { Block b = p.getLocation().getBlock(); if (b.getType().isAir()) b.setType(Material.COBWEB); });
        add("xpweg", "Level verlieren", Material.EXPERIENCE_BOTTLE, "Level", 1, (p, v) -> p.setLevel(Math.max(0, p.getLevel() - v)));
        add("xp", "Level erhalten", Material.ENCHANTING_TABLE, "Level", 1, (p, v) -> p.giveExpLevels(v));
        add("nacht", "Es wird Nacht", Material.BLACK_BED, null, 0, (p, v) -> p.getWorld().setTime(14000));
        add("minispiel", "Zufälliges Minispiel (Extra Welt)", Material.WATER_BUCKET, null, 0, (p, v) -> ChallengePlugin.get().extra.random(p));
        add("challenge", "Zufällige Challenge einschalten", Material.NETHER_STAR, "Anzahl", 1, (p, v) -> ChallengePlugin.get().challenges.random(Math.min(v, 5)));
        add("schreck", "Schreckgeräusch", Material.JUKEBOX, null, 0, (p, v) -> Util.sound(p, Util.pick(Sound.ENTITY_CREEPER_PRIMED, Sound.ENTITY_GHAST_SCREAM, Sound.ENTITY_WARDEN_ROAR), 1));
    }

    public static void under(Player p, Material m) {
        Block b = Util.ground(p);
        if (!b.getType().isAir() && !Util.protectedBlock(b.getType())) b.setType(m);
    }

    public static FallingBlock anvil(Location l) {
        return Compat.falling(l, Material.ANVIL.createBlockData(), x -> {
            x.setHurtEntities(true);
            x.setDamagePerBlock(2);
            x.setMaxDamage(40);
            x.setDropItem(false);
            // Der Amboss soll die Landschaft nicht vollmüllen.
            x.setCancelDrop(true);
        });
    }
}
