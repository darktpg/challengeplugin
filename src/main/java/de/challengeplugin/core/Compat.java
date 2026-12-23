package de.challengeplugin.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;

/**
 * Alles, was sich zwischen Minecraft 1.20 und 26.x unterscheidet. Gebaut wird gegen die älteste API (1.20.1, Java 17);
 * Neueres wird hier zur Laufzeit gesucht. Andere Klassen sollen keine Versionsabfragen enthalten.
 */
public final class Compat {
    /** Diese Minecraft-Version kann etwas nicht; die Challenge wird dann gar nicht erst angeboten. */
    public static final class Unsupported extends RuntimeException {
        Unsupported() { super(null, null, false, false); }
    }

    public static final Attribute MAX_HEALTH = attribute("max_health"), MOVEMENT_SPEED = attribute("movement_speed"), ATTACK_SPEED = attribute("attack_speed"),
            // Ab 1.20.2 bzw. 1.20.5; auf älteren Versionen null.
            MAX_ABSORPTION = attribute("max_absorption"), SCALE = attribute("scale"), GRAVITY = attribute("gravity"), JUMP_STRENGTH = attribute("jump_strength"), STEP_HEIGHT = attribute("step_height"),
            SAFE_FALL_DISTANCE = attribute("safe_fall_distance"), BLOCK_RANGE = attribute("block_interaction_range"), ENTITY_RANGE = attribute("entity_interaction_range");

    public static final PotionEffectType SLOWNESS = effect("slowness"), MINING_FATIGUE = effect("mining_fatigue"), NAUSEA = effect("nausea"), JUMP_BOOST = effect("jump_boost");

    private Compat() {}

    public static <T> T need(T t) {
        if (t == null) throw new Unsupported();
        return t;
    }

    // ---- Reflexion ----

    private static Method method(Class<?> c, String name, Class<?>... args) {
        try { return c.getMethod(name, args); } catch (NoSuchMethodException | LinkageError e) { return null; }
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- Registrierungen ----

    /** Registry.stream() gibt es erst ab 1.20.1. */
    public static <T extends Keyed> java.util.stream.Stream<T> stream(Registry<T> r) { return java.util.stream.StreamSupport.stream(r.spliterator(), false); }

    private static Attribute attribute(String key) {
        for (String k : List.of(key, "generic." + key, "player." + key)) {
            Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(k));
            if (a != null) return key.equals("jump_strength") && !playerCanJump() ? null : a;
        }
        return null;
    }

    /** Vor 1.20.5 gab es die Sprungkraft nur für Pferde. */
    private static boolean playerCanJump() { return Material.getMaterial("WIND_CHARGE") != null && attribute("gravity") != null; }

    private static PotionEffectType effect(String key) { return PotionEffectType.getByKey(NamespacedKey.minecraft(key)); }

    public static List<PotionEffectType> effects() { return Arrays.stream(PotionEffectType.values()).filter(Objects::nonNull).toList(); }

    public static Enchantment enchantment(String key) { return Enchantment.getByKey(NamespacedKey.minecraft(key)); }

    public static Material material(String name, Material fallback) {
        Material m = Material.getMaterial(name);
        return m == null ? fallback : m;
    }

    /** Spielregeln heißen seit 1.21.11 anders; gesucht wird unter beiden Namen. null, wenn es die Regel nicht gibt. */
    @SuppressWarnings("unchecked")
    public static <T> GameRule<T> rule(String modern, String old) {
        for (String n : List.of(old, modern, "minecraft:" + modern)) {
            try {
                GameRule<?> r = GameRule.getByName(n);
                if (r != null) return (GameRule<T>) r;
            } catch (IllegalArgumentException ignored) {
                // Neuere Versionen lehnen Großbuchstaben in Schlüsseln ab.
            }
        }
        try {
            return (GameRule<T>) Class.forName("org.bukkit.GameRules").getField(modern.toUpperCase()).get(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static final Method FEATURE_OLD = method(Material.class, "isEnabledByFeature", World.class), AS_ITEM = method(Material.class, "asItemType");
    private static Method featureNew;

    /** Ist das Item in dieser Welt freigeschaltet, also nicht nur experimentell? */
    public static boolean enabled(Material m, World w) {
        if (FEATURE_OLD != null) return (boolean) call(FEATURE_OLD, m, w);
        if (AS_ITEM == null) return true;
        Object type = call(AS_ITEM, m);
        if (type == null) return false;
        if (featureNew == null) for (Method x : World.class.getMethods()) if (x.getName().equals("isEnabled") && x.getParameterCount() == 1 && x.getParameterTypes()[0].isInstance(type)) featureNew = x;
        return featureNew == null || (boolean) call(featureNew, w, type);
    }

    // ---- Spieler und Entities ----

    public static AttributeModifier modifier(NamespacedKey key, double amount, AttributeModifier.Operation op) {
        try {
            return AttributeModifier.class.getConstructor(NamespacedKey.class, double.class, AttributeModifier.Operation.class).newInstance(key, amount, op);
        } catch (NoSuchMethodException e) {
            return new AttributeModifier(UUID.nameUUIDFromBytes(key.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)), key.toString(), amount, op);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void clearEffects(Player p) { p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType())); }

    private static final Method HURT = method(Player.class, "playHurtAnimation", float.class), CANCEL_DROP = method(org.bukkit.entity.FallingBlock.class, "setCancelDrop", boolean.class);

    public static void hurtAnimation(Player p, float yaw) { if (HURT != null) call(HURT, p, yaw); }

    public static void cancelDrop(org.bukkit.entity.FallingBlock f) { if (CANCEL_DROP != null) call(CANCEL_DROP, f, true); }

    public static double maxHealth(LivingEntity e) {
        var a = e.getAttribute(MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    public static void heal(LivingEntity e, double amount) { if (!e.isDead()) e.setHealth(Math.min(maxHealth(e), e.getHealth() + amount)); }

    private static final Method RESPAWN = method(Player.class, "getRespawnLocation"), RESPAWN_SET = method(Player.class, "setRespawnLocation", Location.class);

    @SuppressWarnings("deprecation")
    public static Location respawn(Player p) { return RESPAWN != null ? (Location) call(RESPAWN, p) : p.getBedSpawnLocation(); }

    @SuppressWarnings("deprecation")
    public static void clearRespawn(Player p) {
        if (RESPAWN_SET != null) call(RESPAWN_SET, p, (Object) null);
        else p.setBedSpawnLocation(null);
    }

    /** Weiche Bewegung für Displays, ab 1.20.2. */
    public static void teleportDuration(Entity display, int ticks) {
        Method m = method(display.getClass(), "setTeleportDuration", int.class);
        if (m != null) call(m, display, ticks);
    }

    private static int xpFor(int level) { return level >= 31 ? 9 * level - 158 : level >= 16 ? 5 * level - 38 : 2 * level + 7; }

    /** Erfahrungspunkte aus Level und Balken; Bukkits eigener Zähler geht beim Verzaubern falsch. */
    public static int xp(Player p) {
        int n = Math.round(p.getExp() * xpFor(p.getLevel()));
        for (int l = 0; l < p.getLevel(); l++) n += xpFor(l);
        return n;
    }

    public static void setXp(Player p, int points) {
        int l = 0;
        while (points >= xpFor(l)) points -= xpFor(l++);
        p.setLevel(l);
        p.setExp((float) points / xpFor(l));
    }

    @SuppressWarnings("deprecation")
    public static org.bukkit.entity.FallingBlock falling(Location l, org.bukkit.block.data.BlockData data, java.util.function.Consumer<org.bukkit.entity.FallingBlock> setup) {
        var f = l.getWorld().spawnFallingBlock(l, data);
        setup.accept(f);
        return f;
    }

    private static Method structureAt, blockPosition;
    private static boolean structureSearched;

    /** Steht der Spieler in einem dieser Bauwerke? */
    public static boolean inStructure(Player p, List<org.bukkit.generator.structure.Structure> list) {
        if (!structureSearched) {
            structureSearched = true;
            for (Method m : World.class.getMethods()) if (m.getName().equals("hasStructureAt") && m.getParameterCount() == 2) structureAt = m;
            if (structureAt != null) blockPosition = method(structureAt.getParameterTypes()[0], "block", Location.class);
        }
        Location l = p.getLocation();
        if (structureAt != null && blockPosition != null) {
            Object pos = call(blockPosition, null, l);
            return list.stream().anyMatch(s -> (boolean) call(structureAt, p.getWorld(), pos, s));
        }
        // Ältere Versionen kennen nur die Suche nach dem nächsten Bauwerk: nah genug am Mittelpunkt zählt.
        for (var s : list) {
            var r = p.getWorld().locateNearestStructure(l, s, 1, false);
            if (r != null && Math.hypot(r.getLocation().getX() - l.getX(), r.getLocation().getZ() - l.getZ()) <= 40) return true;
        }
        return false;
    }

    // ---- Items ----

    private static final Method GLINT = method(ItemMeta.class, "setEnchantmentGlintOverride", Boolean.class), STACK = method(ItemMeta.class, "setMaxStackSize", Integer.class);

    public static void glint(ItemMeta m) {
        if (GLINT != null) call(GLINT, m, true);
        else m.addEnchant(enchantment("unbreaking"), 1, true);
    }

    public static void maxStack(ItemMeta m, int n) { if (STACK != null) call(STACK, m, n); }

    /** Ein ganzes Inventar als Text; leere Slots bleiben leer. */
    public static String pack(ItemStack[] items) {
        StringJoiner j = new StringJoiner(";");
        for (ItemStack i : items) j.add(Util.empty(i) ? "" : Base64.getEncoder().encodeToString(i.serializeAsBytes()));
        return j.toString();
    }

    public static ItemStack[] unpack(String s) {
        String[] p = s.split(";", -1);
        ItemStack[] r = new ItemStack[p.length];
        for (int i = 0; i < p.length; i++) if (!p[i].isEmpty()) r[i] = ItemStack.deserializeBytes(Base64.getDecoder().decode(p[i]));
        return r;
    }

    private static final Method ARGUMENTS = method(TranslatableComponent.class, "arguments"), ARGS = method(TranslatableComponent.class, "args");

    /** Einsetzwerte eines übersetzbaren Textes; die alte Methode ist seit 26.3 weg, die neue gibt es auf 1.20 noch nicht. */
    public static List<Component> arguments(TranslatableComponent c) {
        List<?> l = (List<?>) call(ARGUMENTS != null ? ARGUMENTS : ARGS, c);
        return l.stream().map(x -> ((ComponentLike) x).asComponent()).toList();
    }

    // ---- Server ----

    private static final Method BORDER = method(WorldBorder.class, "changeSize", double.class, long.class);

    @SuppressWarnings("deprecation")
    public static void border(WorldBorder b, double size) {
        if (BORDER != null) call(BORDER, b, size, 20L);
        else b.setSize(size, 1);
    }

    public static void restart() {
        Method m = method(Server.class, "restart");
        if (m != null) call(m, Bukkit.getServer());
        else Bukkit.spigot().restart();
    }

    /** Virtuelle Threads ab Java 21, sonst ein begrenzter Pool. */
    public static ExecutorService threads() {
        try {
            return (ExecutorService) Executors.class.getMethod("newVirtualThreadPerTaskExecutor").invoke(null);
        } catch (ReflectiveOperationException e) {
            ThreadPoolExecutor t = new ThreadPoolExecutor(32, 32, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(500), r -> {
                Thread x = new Thread(r, "ChallengePlugin-Web");
                x.setDaemon(true);
                return x;
            });
            t.allowCoreThreadTimeOut(true);
            return t;
        }
    }

    // ---- Kleinigkeiten, die es in Java 17 noch nicht gibt ----

    public static int clamp(long v, int min, int max) { return (int) Math.min(max, Math.max(min, v)); }

    public static long clamp(long v, long min, long max) { return Math.min(max, Math.max(min, v)); }

    public static double clamp(double v, double min, double max) { return Math.min(max, Math.max(min, v)); }

    public static float clamp(float v, float min, float max) { return Math.min(max, Math.max(min, v)); }

    public static <T> List<T> reversed(List<T> l) {
        List<T> r = new ArrayList<>(l);
        Collections.reverse(r);
        return r;
    }
}
