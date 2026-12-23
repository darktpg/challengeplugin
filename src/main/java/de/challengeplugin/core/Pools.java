package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import org.bukkit.*;
import org.bukkit.advancement.Advancement;
import org.bukkit.block.Biome;
import org.bukkit.entity.Ambient;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.WaterMob;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.regex.Pattern;

/** Was im Survival wirklich erreichbar ist, in den Stufen 0 = leicht, 1 = mittel, 2 = alles. */
public final class Pools {
    /** Gibt es nur im Kreativmodus oder per Befehl. */
    private static final Pattern UNOBTAINABLE = Pattern.compile(".*SPAWN_EGG|.*COMMAND_BLOCK.*|BARRIER|BEDROCK|STRUCTURE_.*|JIGSAW|LIGHT|DEBUG_STICK"
            + "|KNOWLEDGE_BOOK|END_PORTAL_FRAME|SPAWNER|TRIAL_SPAWNER|VAULT|INFESTED_.*|PLAYER_HEAD|PETRIFIED_OAK_SLAB|REINFORCED_DEEPSLATE"
            + "|BUDDING_AMETHYST|CHORUS_PLANT|FARMLAND|DIRT_PATH|FROGSPAWN|SUSPICIOUS_(SAND|GRAVEL)|TEST_.*|TALL_GRASS|LARGE_FERN|.*AIR");
    private static final Pattern HARD = Pattern.compile("ELYTRA|DRAGON_.*|NETHER_STAR|BEACON|CONDUIT|HEAVY_CORE|MACE|TRIDENT|TOTEM.*|HEART_OF.*|.*SMITHING_TEMPLATE"
            + "|MUSIC_DISC.*|DISC_FRAGMENT.*|.*SHERD|.*_HEAD|.*_SKULL|.*BANNER_PATTERN|.*SPONGE|SCULK.*|ECHO_SHARD|RECOVERY_COMPASS|SHULKER.*|.*SHULKER_BOX|END_.*|PURPUR.*"
            + "|CHORUS.*|POPPED.*|NETHERITE.*|ANCIENT_DEBRIS|LODESTONE|ENCHANTED_GOLDEN_APPLE|SNIFFER.*|TORCHFLOWER.*|PITCHER.*|OMINOUS.*|.*TRIAL_KEY|BREEZE_ROD|WIND_CHARGE"
            + "|.*FROGLIGHT|GOAT_HORN|EXPERIENCE_BOTTLE|DEEPSLATE_EMERALD_ORE|WITHER_ROSE|.*HORSE_ARMOR|.*NAUTILUS_ARMOR|DECORATED_POT|TIPPED_ARROW|LINGERING.*|.*OXIDIZED.*");
    private static final Pattern MEDIUM = Pattern.compile("NETHER.*|.*WARPED.*|.*CRIMSON.*|.*BLACKSTONE.*|.*BASALT.*|.*QUARTZ.*|GLOWSTONE.*|SOUL_.*|SHROOMLIGHT|.*BLAZE.*|MAGMA.*"
            + "|GHAST.*|DRIED_GHAST|.*PRISMARINE.*|SEA_LANTERN|.*CORAL.*|.*ICE|.*WEATHERED.*|.*EXPOSED.*|WAXED.*|.*_ORE|.*RESIN.*|CREAKING.*|PALE_.*|.*POTION|BREWING_STAND"
            + "|ENDER_.*|.*SCUTE|WOLF_ARMOR|TURTLE.*|SPECTRAL.*|RESPAWN_ANCHOR|.*HARNESS|NAME_TAG|.*NAUTILUS.*|SLIME.*|STICKY.*|MYCELIUM|.*MUSHROOM_BLOCK|MUSHROOM_STEM|CRYING.*"
            + "|SADDLE|LEAD|COBWEB|POWDER_SNOW.*|PHANTOM.*|DAYLIGHT.*|COMPARATOR|OBSERVER|.*AMETHYST.*|TINTED.*|SPYGLASS|CALIBRATED.*|AXOLOTL.*|TADPOLE.*|BEE.*|HONEY.*|RABBIT_FOOT");
    private static final Set<String> NO_MOB = Set.of("GIANT", "ILLUSIONER", "ARMOR_STAND", "PLAYER", "MANNEQUIN");
    private static final Set<String> UNDEAD_ANIMAL = Set.of("ZOMBIE_HORSE", "SKELETON_HORSE", "ZOMBIE_NAUTILUS", "CAMEL_HUSK");
    private static final Set<String> BOSS = Set.of("ENDER_DRAGON", "WITHER", "ELDER_GUARDIAN", "WARDEN");
    private static final Set<String> EASY_MOB = Set.of("BAT", "BEE", "CAVE_SPIDER", "CHICKEN", "COD", "COW", "CREEPER", "DONKEY", "DROWNED", "ENDERMAN", "FOX", "GLOW_SQUID",
            "GOAT", "HORSE", "IRON_GOLEM", "LLAMA", "PIG", "RABBIT", "SALMON", "SHEEP", "SILVERFISH", "SKELETON", "SLIME", "SPIDER", "SQUID", "VILLAGER", "WITCH", "WOLF", "ZOMBIE",
            "ZOMBIE_VILLAGER", "SNOW_GOLEM", "WANDERING_TRADER", "TRADER_LLAMA");
    private static final Set<String> HARD_MOB = Set.of("ENDER_DRAGON", "WITHER", "WARDEN", "ELDER_GUARDIAN", "SHULKER", "SNIFFER", "MOOSHROOM", "EVOKER", "VEX", "VINDICATOR", "RAVAGER",
            "PIGLIN_BRUTE", "ALLAY", "SKELETON_HORSE", "ZOMBIE_HORSE", "ENDERMITE", "BREEZE", "CREAKING", "PANDA", "OCELOT", "HAPPY_GHAST", "ZOGLIN", "TADPOLE", "BOGGED", "CAMEL_HUSK", "ZOMBIE_NAUTILUS", "PARCHED");
    private static final Pattern EASY_BIOME = Pattern.compile("plains|sunflower_plains|forest|birch_forest|dark_forest|flower_forest|river|beach|ocean|deep_ocean|taiga|savanna|desert|swamp|meadow|windswept_hills|stony_shore|lukewarm_ocean|cold_ocean");
    private static final Pattern MEDIUM_BIOME = Pattern.compile(".*(end|void|nether|soul|crimson|warped|basalt|mushroom|ice_spikes|eroded|deep_dark|pale).*|the_void");

    private static List<Material> all;
    private static final Map<String, List<?>> CACHE = new HashMap<>();

    private Pools() {}

    @SuppressWarnings("unchecked")
    private static <T> List<T> cached(String key, java.util.function.Supplier<List<T>> s) {
        List<?> l = CACHE.get(key);
        if (l == null) CACHE.put(key, l = List.copyOf(s.get()));
        return (List<T>) l;
    }

    @SuppressWarnings("deprecation")
    private static List<Material> all() {
        if (all != null) return all;
        World w = Bukkit.getWorlds().get(0);
        List<Material> l = new ArrayList<>();
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isItem() || UNOBTAINABLE.matcher(m.name()).matches()) continue;
            if (!Compat.enabled(m, w)) continue;
            l.add(m);
        }
        return all = List.copyOf(l);
    }

    public static boolean blocked(Material m) { return ChallengePlugin.get().store.settings.getStringList("gesperrte-items").contains(m.name()); }

    /** Für den Spieler gesperrte Items sind nie ein Ziel. */
    public static List<Material> items(int level) {
        List<Material> l = cached("items" + level, () -> all().stream().filter(m -> level >= 2 || !HARD.matcher(m.name()).matches()
                && (level >= 1 || !MEDIUM.matcher(m.name()).matches())).toList());
        Set<String> no = new HashSet<>(ChallengePlugin.get().store.settings.getStringList("gesperrte-items"));
        return no.isEmpty() ? l : l.stream().filter(m -> !no.contains(m.name())).toList();
    }

    /** Volle Blöcke, auf denen man stehen kann. */
    public static List<Material> blocks(int level) {
        return items(level).stream().filter(m -> m.isBlock() && m.isOccluding()).toList();
    }

    /** Items, für die es ein Rezept an der Werkbank gibt. */
    public static List<Material> craftable(int level) {
        List<Material> all = cached("craftable", () -> {
            Set<Material> s = new LinkedHashSet<>();
            Bukkit.recipeIterator().forEachRemaining(r -> { if (r instanceof org.bukkit.inventory.ShapedRecipe || r instanceof org.bukkit.inventory.ShapelessRecipe) s.add(r.getResult().getType()); });
            return List.copyOf(s);
        });
        return items(level).stream().filter(all::contains).toList();
    }

    public static List<Material> foods() { return cached("foods", () -> all().stream().filter(Material::isEdible).toList()); }

    /** Einheitlicher Name wie "SNOW_GOLEM"; Bukkits Enum hieß vor 1.20.5 teils anders (SNOWMAN). */
    public static String name(EntityType t) { return t.getKey().getKey().toUpperCase(Locale.ROOT); }

    /** Gegenstück zu {@link #name}; null, wenn es den Mob in dieser Version nicht gibt. */
    public static EntityType mob(String name) { return Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT))); }

    public static List<EntityType> mobs(int level) {
        return cached("mobs" + level, () -> Arrays.stream(EntityType.values()).filter(t -> t.isAlive() && t.isSpawnable() && !NO_MOB.contains(name(t)))
                // Zombiepferde gibt es im Survival erst, seit es auch Wüstenkamele gibt (1.21.11).
                .filter(t -> !name(t).equals("ZOMBIE_HORSE") || Material.getMaterial("CAMEL_HUSK_SPAWN_EGG") != null)
                .filter(t -> level >= 2 || level == 1 && !HARD_MOB.contains(name(t)) || EASY_MOB.contains(name(t))).toList());
    }

    public static List<EntityType> monsters() { return cached("monsters", () -> mobs(2).stream().filter(t -> t.getEntityClass() != null && Enemy.class.isAssignableFrom(t.getEntityClass())).toList()); }

    /** Friedliche und neutrale Tiere; keine Monster, Untoten, Dorfbewohner oder Golems. */
    public static List<EntityType> animals() {
        return cached("animals", () -> mobs(2).stream().filter(t -> {
            Class<?> c = t.getEntityClass();
            return c != null && !UNDEAD_ANIMAL.contains(name(t)) && !Enemy.class.isAssignableFrom(c)
                    && (Animals.class.isAssignableFrom(c) || WaterMob.class.isAssignableFrom(c) || Ambient.class.isAssignableFrom(c));
        }).toList());
    }

    /** Mobs, die Challenges selbst spawnen dürfen: ohne Bosse. */
    public static List<EntityType> spawnable() { return cached("spawnable", () -> mobs(2).stream().filter(t -> !BOSS.contains(name(t))).toList()); }

    public static List<EntityType> spawnableMonsters() { return cached("spawnableMonsters", () -> monsters().stream().filter(t -> !BOSS.contains(name(t))).toList()); }

    public static List<Biome> biomes(int level) {
        return cached("biomes" + level, () -> Compat.stream(Registry.BIOME).filter(b -> {
            String k = b.getKey().getKey();
            if (!b.getKey().getNamespace().equals("minecraft") || k.equals("the_void")) return false;
            return level >= 2 || level == 1 && !MEDIUM_BIOME.matcher(k).matches() || EASY_BIOME.matcher(k).matches();
        }).toList());
    }

    public static List<Advancement> advancements(int level) {
        return cached("adv" + level, () -> {
            List<Advancement> l = new ArrayList<>();
            Bukkit.advancementIterator().forEachRemaining(a -> {
                String k = a.getKey().getKey();
                if (a.getDisplay() == null || k.startsWith("recipes/") || k.endsWith("/root")) return;
                if (level == 0 && !k.startsWith("story/") && !k.startsWith("husbandry/") && !k.startsWith("adventure/")) return;
                if (level < 2 && a.getDisplay().frame() == io.papermc.paper.advancement.AdvancementDisplay.Frame.CHALLENGE) return;
                if (level < 1 && a.getDisplay().frame() != io.papermc.paper.advancement.AdvancementDisplay.Frame.TASK) return;
                if (level < 1 && k.matches(".*(end|nether|dragon|trial|vault|sculk|sniffer|echo|mace|blaze|breeze|brew).*")) return;
                l.add(a);
            });
            return l;
        });
    }

    public static List<PotionEffectType> effects() {
        return cached("effects", () -> Compat.effects().stream().filter(e -> !e.isInstant()).toList());
    }

    public static PotionEffect randomEffect(int seconds, int maxLevel) {
        return new PotionEffect(Util.pick(effects()), seconds * 20, Util.rnd(1, Math.max(1, maxLevel)) - 1);
    }

    /** Ein zufälliges Item, wahlweise als voller Stack. */
    public static ItemStack randomItem(int level, boolean full) {
        Material m = Util.pick(items(level));
        return new ItemStack(m, full ? m.getMaxStackSize() : 1);
    }

    /** Stabile Zufallszuordnung: jeder Schlüssel bekommt genau einen anderen Wert, gesteuert durch den Seed. */
    public static <T> Map<T, T> shuffle(List<T> keys, long seed) {
        List<T> v = new ArrayList<>(keys);
        Collections.shuffle(v, new Random(seed));
        Map<T, T> m = new HashMap<>();
        for (int i = 0; i < keys.size(); i++) m.put(keys.get(i), v.get(i));
        return m;
    }
}
