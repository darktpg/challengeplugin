package de.challengeplugin.content;

import de.challengeplugin.core.Challenge;
import de.challengeplugin.core.Util;
import de.challengeplugin.menu.Menu;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.*;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Auslöser für Schaden-Challenges, eigene Challenges und Erweiterungen. */
public final class Triggers {
    /** @param verb Satzteil für "Schaden ..." */
    public record Trigger(String id, String name, String verb, Material icon, int every, BiConsumer<Challenge, Consumer<Player>> install) {}

    private static final Map<String, Trigger> ALL = new LinkedHashMap<>();

    private Triggers() {}

    public static Collection<Trigger> all() { return ALL.values(); }

    public static Trigger get(String id) { return ALL.get(id); }

    public static void add(Trigger t) {
        if (ALL.putIfAbsent(t.id, t) != null) throw new IllegalArgumentException("Auslöser doppelt vergeben: " + t.id);
    }

    public static void remove(String id) { ALL.remove(id); }

    private static void add(String id, String name, String verb, Material icon, int every, BiConsumer<Challenge, Consumer<Player>> install) {
        add(new Trigger(id, name, verb, icon, every, install));
    }

    /** Hängt den Auslöser an und feuert bei jedem n-ten Mal. */
    public static void install(Trigger t, Challenge c, java.util.function.IntSupplier every, Consumer<Player> run) {
        Map<UUID, Integer> count = c.map();
        t.install.accept(c, p -> {
            int n = count.merge(p.getUniqueId(), 1, Integer::sum);
            if (n < every.getAsInt()) return;
            count.remove(p.getUniqueId());
            run.accept(p);
        });
    }

    /** Feuert, wenn sich ein Wert ändert (Chunk, Biom ...). */
    private static <T> void change(Challenge c, java.util.function.Function<Player, T> f, Consumer<Player> fire) {
        Map<UUID, T> last = c.map();
        c.everyPlayer(5, p -> {
            T now = f.apply(p), old = last.put(p.getUniqueId(), now);
            if (old != null && !old.equals(now)) fire.accept(p);
        });
    }

    private static void second(Challenge c, Predicate<Player> when, Consumer<Player> fire) {
        c.everyPlayer(20, p -> { if (when.test(p)) fire.accept(p); });
    }

    private static boolean sun(Player p) {
        long t = p.getWorld().getTime();
        return p.getWorld().getEnvironment() == World.Environment.NORMAL && t < 12500 && !p.getWorld().hasStorm()
                && p.getEyeLocation().getBlock().getLightFromSky() == 15;
    }

    public static void register() {
        add("laufen", "Laufen (pro Block)", "fürs Laufen", Material.LEATHER_BOOTS, 10, (c, f) -> c.onStep(e -> {
            Location a = e.getFrom(), b = e.getTo();
            if (a.getBlockX() != b.getBlockX() || a.getBlockZ() != b.getBlockZ()) f.accept(e.getPlayer());
        }));
        add("springen", "Springen", "fürs Springen", Material.RABBIT_FOOT, 1, (c, f) -> c.on(PlayerJumpEvent.class, e -> f.accept(e.getPlayer())));
        add("schleichen", "Schleichen", "fürs Schleichen", Material.LEATHER_LEGGINGS, 1, (c, f) -> c.on(PlayerToggleSneakEvent.class, e -> { if (e.isSneaking()) f.accept(e.getPlayer()); }));
        add("sprinten", "Sprinten", "fürs Sprinten", Material.GOLDEN_BOOTS, 1, (c, f) -> c.on(PlayerToggleSprintEvent.class, e -> { if (e.isSprinting()) f.accept(e.getPlayer()); }));
        add("abbauen", "Block abbauen", "fürs Abbauen", Material.IRON_PICKAXE, 1, (c, f) -> c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> { if (c.active(e.getPlayer())) f.accept(e.getPlayer()); }));
        add("platzieren", "Block platzieren", "fürs Platzieren", Material.BRICKS, 1, (c, f) -> c.on(BlockPlaceEvent.class, EventPriority.MONITOR, e -> { if (c.active(e.getPlayer())) f.accept(e.getPlayer()); }));
        add("advancement", "Advancement erhalten", "für Advancements", Material.KNOWLEDGE_BOOK, 1, (c, f) -> c.on(PlayerAdvancementDoneEvent.class, e -> { if (e.getAdvancement().getDisplay() != null && e.getAdvancement().getDisplay().doesAnnounceToChat()) f.accept(e.getPlayer()); }));
        add("aufheben", "Item aufheben", "fürs Aufheben", Material.HOPPER, 1, (c, f) -> c.on(EntityPickupItemEvent.class, EventPriority.MONITOR, e -> { if (e.getEntity() instanceof Player p && c.active(p)) f.accept(p); }));
        add("wegwerfen", "Item wegwerfen", "fürs Wegwerfen", Material.DROPPER, 1, (c, f) -> c.on(PlayerDropItemEvent.class, e -> f.accept(e.getPlayer())));
        add("craften", "Item craften", "fürs Craften", Material.CRAFTING_TABLE, 1, (c, f) -> c.on(CraftItemEvent.class, EventPriority.MONITOR, e -> { if (e.getWhoClicked() instanceof Player p && c.active(p)) f.accept(p); }));
        add("kiste", "Kiste oder Werkbank öffnen", "fürs Öffnen von Kisten", Material.CHEST, 1, (c, f) -> c.on(InventoryOpenEvent.class, e -> {
            if (e.getPlayer() instanceof Player p && c.active(p) && !(e.getInventory().getHolder(false) instanceof Menu)) f.accept(p);
        }));
        add("inventarklick", "Klick im Inventar", "für Klicks im Inventar", Material.BUNDLE, 1, (c, f) -> c.on(InventoryClickEvent.class, e -> {
            if (e.getWhoClicked() instanceof Player p && c.active(p) && !(e.getView().getTopInventory().getHolder(false) instanceof Menu)) f.accept(p);
        }));
        add("essen", "Essen und Trinken", "fürs Essen", Material.COOKED_BEEF, 1, (c, f) -> c.on(PlayerItemConsumeEvent.class, EventPriority.MONITOR, e -> f.accept(e.getPlayer())));
        add("xp", "XP einsammeln", "für XP", Material.EXPERIENCE_BOTTLE, 1, (c, f) -> c.on(PlayerExpChangeEvent.class, e -> { if (e.getAmount() > 0) f.accept(e.getPlayer()); }));
        add("level", "Level aufsteigen", "fürs Aufsteigen", Material.ENCHANTING_TABLE, 1, (c, f) -> c.on(PlayerLevelChangeEvent.class, e -> { if (e.getNewLevel() > e.getOldLevel()) f.accept(e.getPlayer()); }));
        add("chat", "Chatnachricht schreiben", "fürs Chatten", Material.WRITABLE_BOOK, 1, (c, f) -> c.on(AsyncChatEvent.class, e -> { Player p = e.getPlayer(); Util.later(1, () -> f.accept(p)); }));
        add("hotbar", "Hotbar-Slot wechseln", "fürs Wechseln des Slots", Material.STICK, 1, (c, f) -> c.on(PlayerItemHeldEvent.class, e -> f.accept(e.getPlayer())));
        add("angreifen", "Entity schlagen", "fürs Zuschlagen", Material.WOODEN_SWORD, 1, (c, f) -> c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> { if (e.getDamager() instanceof Player p && c.active(p)) f.accept(p); }));
        add("toeten", "Mob töten", "fürs Töten", Material.DIAMOND_SWORD, 1, (c, f) -> c.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> { Player p = e.getEntity().getKiller(); if (p != null && p != e.getEntity() && c.active(p)) f.accept(p); }));
        // Erst im nächsten Tick, sonst würde Schaden innerhalb des Schaden-Events verrechnet.
        add("schaden", "Schaden bekommen", "für Schaden", Material.REDSTONE, 1, (c, f) -> c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> {
            if (!Util.inner && e.getEntity() instanceof Player p && c.active(p) && e.getFinalDamage() > 0) Util.later(1, () -> { if (c.active(p)) f.accept(p); });
        }));
        add("heilen", "Leben regenerieren", "fürs Regenerieren", Material.GLISTERING_MELON_SLICE, 1, (c, f) -> c.on(EntityRegainHealthEvent.class, EventPriority.MONITOR, e -> { if (e.getEntity() instanceof Player p && c.active(p)) f.accept(p); }));
        add("schlafen", "Schlafen gehen", "fürs Schlafen", Material.RED_BED, 1, (c, f) -> c.on(PlayerBedEnterEvent.class, EventPriority.MONITOR, e -> f.accept(e.getPlayer())));
        add("chunk", "Chunk wechseln", "für jeden neuen Chunk", Material.MAP, 1, (c, f) -> change(c, p -> p.getChunk().getChunkKey(), f));
        add("biom", "Biom wechseln", "für Biomwechsel", Material.CHERRY_SAPLING, 1, (c, f) -> change(c, p -> p.getLocation().getBlock().getBiome().getKey(), f));
        add("dimension", "Dimension wechseln", "für Dimensionswechsel", Material.OBSIDIAN, 1, (c, f) -> change(c, p -> p.getWorld().getEnvironment(), f));
        add("blockwechsel", "Andere Blockart betreten", "für neue Blockarten", Material.GRASS_BLOCK, 1, (c, f) -> change(c, p -> Util.ground(p).getType().isAir() ? Material.AIR : Util.ground(p).getType(), f));
        add("wasser", "Im Wasser (pro Sekunde)", "im Wasser", Material.WATER_BUCKET, 1, (c, f) -> second(c, Player::isInWater, f));
        add("sonne", "In der Sonne (pro Sekunde)", "in der Sonne", Material.SUNFLOWER, 3, (c, f) -> second(c, Triggers::sun, f));
        add("dunkel", "Im Dunkeln (pro Sekunde)", "im Dunkeln", Material.COAL_BLOCK, 3, (c, f) -> second(c, p -> p.getEyeLocation().getBlock().getLightLevel() < 4, f));
        add("stehen", "Stillstehen (pro Sekunde)", "fürs Stillstehen", Material.ARMOR_STAND, 3, (c, f) -> {
            Map<UUID, Location> last = c.map();
            second(c, p -> { Location o = last.put(p.getUniqueId(), p.getLocation()); return o != null && o.getWorld() == p.getWorld() && o.distanceSquared(p.getLocation()) < 0.05; }, f);
        });
        add("schwimmen", "Tauchen (pro Sekunde)", "fürs Tauchen", Material.TURTLE_HELMET, 1, (c, f) -> second(c, Player::isUnderWater, f));
        add("klettern", "Klettern (pro Sekunde)", "fürs Klettern", Material.LADDER, 1, (c, f) -> second(c, Player::isClimbing, f));
        add("tief", "Unter Y=0 (pro Sekunde)", "unter Y=0", Material.DEEPSLATE, 5, (c, f) -> second(c, p -> p.getLocation().getY() < 0, f));
        add("zeit", "Spielzeit (pro Sekunde)", "mit der Zeit", Material.CLOCK, 60, (c, f) -> second(c, p -> true, f));
        add("rechtsklick", "Rechtsklick", "für Rechtsklicks", Material.LEVER, 1, (c, f) -> c.on(PlayerInteractEvent.class, e -> { if (e.getAction().isRightClick() && e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) f.accept(e.getPlayer()); }));
        add("schiessen", "Pfeil schießen", "fürs Schießen", Material.BOW, 1, (c, f) -> c.on(EntityShootBowEvent.class, e -> { if (e.getEntity() instanceof Player p && c.active(p)) f.accept(p); }));
        add("angeln", "Etwas angeln", "fürs Angeln", Material.FISHING_ROD, 1, (c, f) -> c.on(PlayerFishEvent.class, e -> { if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) f.accept(e.getPlayer()); }));
        add("zuechten", "Tiere züchten", "fürs Züchten", Material.WHEAT, 1, (c, f) -> c.on(EntityBreedEvent.class, e -> { if (e.getBreeder() instanceof Player p && c.active(p)) f.accept(p); }));
        add("handeln", "Mit Dorfbewohnern handeln", "fürs Handeln", Material.EMERALD, 1, (c, f) -> c.on(PlayerTradeEvent.class, e -> f.accept(e.getPlayer())));
        add("verzaubern", "Item verzaubern", "fürs Verzaubern", Material.ENCHANTED_BOOK, 1, (c, f) -> c.on(EnchantItemEvent.class, e -> { if (c.active(e.getEnchanter())) f.accept(e.getEnchanter()); }));
        add("schmelzen", "Aus dem Ofen nehmen", "fürs Schmelzen", Material.FURNACE, 1, (c, f) -> c.on(FurnaceExtractEvent.class, e -> { if (c.active(e.getPlayer())) f.accept(e.getPlayer()); }));
        add("werkzeugbruch", "Item zerbricht", "für zerbrochene Items", Material.FLINT, 1, (c, f) -> c.on(PlayerItemBreakEvent.class, e -> f.accept(e.getPlayer())));
        add("reiten", "Aufsteigen oder reiten", "fürs Reiten", Material.SADDLE, 1, (c, f) -> c.on(org.spigotmc.event.entity.EntityMountEvent.class, e -> { if (e.getEntity() instanceof Player p && c.active(p)) f.accept(p); }));
        add("eimer", "Eimer füllen", "fürs Füllen von Eimern", Material.BUCKET, 1, (c, f) -> c.on(PlayerBucketFillEvent.class, e -> f.accept(e.getPlayer())));
        add("respawn", "Respawnen", "fürs Respawnen", Material.RESPAWN_ANCHOR, 1, (c, f) -> c.always(PlayerRespawnEvent.class, e -> { Player p = e.getPlayer(); Util.later(2, () -> { if (c.active(p)) f.accept(p); }); }));
    }
}
