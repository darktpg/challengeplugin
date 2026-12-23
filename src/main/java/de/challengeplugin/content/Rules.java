package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.*;
import de.challengeplugin.menu.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.generator.structure.Structure;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.*;

import java.util.*;

import static de.challengeplugin.core.Category.*;

/** Regeln: nicht alles macht das Spiel schwerer. */
public final class Rules {
    private Rules() {}

    private static ChallengePlugin pl() { return ChallengePlugin.get(); }

    private static <T> void rule(Challenge c, GameRule<T> r, T value) {
        Compat.need(r);
        Runnable set = () -> { for (World w : Bukkit.getWorlds()) if (!w.getName().equals("challenge_extra") && !Objects.equals(w.getGameRuleValue(r), value)) w.setGameRule(r, value); };
        c.onEnable(set);
        // Auch Welten erwischen, die später dazukommen.
        c.everyAlways(100, set);
        c.onDisable(() -> { for (World w : Bukkit.getWorlds()) if (!w.getName().equals("challenge_extra")) w.setGameRule(r, w.getGameRuleDefault(r)); });
    }

    private static Challenge on(Challenge c) {
        // Voreingestellt an, solange niemand etwas anderes gewählt hat.
        c.defaultOn = true;
        return c;
    }

    public static void register(ChallengeManager m) {
        difficulty(m);
        consequences(m);
        useful(m);
        displays(m);
        players(m);
        restrictions(m);
        Bukkit.getPluginManager().registerEvents(new Blocked(), pl());
        Bukkit.getScheduler().runTaskTimer(pl(), Blocked::sweep, 20, 20);
    }

    // ---- Schwierigkeit ----

    private static void difficulty(ChallengeManager m) {
        m.add(R_SCHWIERIGKEIT, "schwierigkeit", "Schwierigkeitsgrad", Material.WITHER_SKELETON_SKULL, "Stellt die Schwierigkeit aller Welten ein", c -> {
            Setting d = c.choice("stufe", "Stufe", 2, "Leicht", "Normal", "Schwer", "Friedlich");
            Difficulty[] v = {Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD, Difficulty.PEACEFUL};
            c.everyAlways(20, () -> Bukkit.getWorlds().forEach(w -> { if (w.getDifficulty() != v[d.get()] && !w.getName().equals("challenge_extra")) w.setDifficulty(v[d.get()]); }));
        });
        m.add(R_SCHWIERIGKEIT, "max_herzen", "Maximale Herzen", Material.APPLE, "Legt fest, wie viele Herzen jeder hat", c -> { Setting h = c.num("herzen", "Herzen", 10, 1, 100, 1, ""); c.everyAlways(10, () -> Bukkit.getOnlinePlayers().forEach(p -> c.mod(p, Compat.MAX_HEALTH, h.get() * 2 - 20))); });
        m.add(R_SCHWIERIGKEIT, "halbes_herz", "Halbes Herz", Material.WITHER_ROSE, "Alle spielen mit einem einzigen halben Herz", c -> c.everyAlways(10, () -> Bukkit.getOnlinePlayers().forEach(p -> c.mod(p, Compat.MAX_HEALTH, -19))));
        m.add(R_SCHWIERIGKEIT, "schadensfaktor", "Schadensmultiplikator", Material.IRON_SWORD, "Vervielfacht allen Schaden an Spielern", c -> { Setting f = c.num("faktor", "Schaden", 200, 10, 2000, 25, " %"); c.on(EntityDamageEvent.class, e -> { if (e.getEntity() instanceof Player && !Util.inner) e.setDamage(e.getDamage() * f.get() / 100.0); }); });
        m.add(R_SCHWIERIGKEIT, "uhc", "Ultra Hardcore", Material.GOLDEN_APPLE, "Keine natürliche Regeneration, nur Goldäpfel und Tränke heilen", c -> rule(c, Compat.<Boolean>rule("natural_health_regeneration", "naturalRegeneration"), false));
        m.add(R_SCHWIERIGKEIT, "uuhc", "Ultra Ultra Hardcore", Material.ENCHANTED_GOLDEN_APPLE, "Absolut nichts heilt dich", c -> c.on(EntityRegainHealthEvent.class, e -> { if (e.getEntity() instanceof Player) e.setCancelled(true); }));
        m.add(R_SCHWIERIGKEIT, "hardcore", "Hardcore-Herzen", Material.TOTEM_OF_UNDYING, "Echter Hardcore-Modus mit den Hardcore-Herzen; sichtbar nach dem nächsten Verbinden", c -> {
            c.onEnable(() -> Bukkit.getWorlds().forEach(w -> w.setHardcore(true)));
            c.onDisable(() -> Bukkit.getWorlds().forEach(w -> w.setHardcore(false)));
        });
        m.add(R_SCHWIERIGKEIT, "hunger_schnell", "Hungerspiele", Material.ROTTEN_FLESH, "Du bekommst viel schneller Hunger", c -> { Setting f = c.num("faktor", "Tempo", 5, 2, 50, 1, "×"); c.on(EntityExhaustionEvent.class, e -> e.setExhaustion(e.getExhaustion() * f.get())); });
        m.add(R_SCHWIERIGKEIT, "mehr_monster", "Mehr Monster", Material.ZOMBIE_HEAD, "Erhöht die Zahl der natürlich spawnenden Monster", c -> {
            Setting f = c.num("faktor", "Menge", 3, 2, 10, 1, "×");
            c.everyAlways(100, () -> Bukkit.getWorlds().forEach(w -> { int want = Bukkit.getSpawnLimit(SpawnCategory.MONSTER) * f.get(); if (w.getSpawnLimit(SpawnCategory.MONSTER) != want) w.setSpawnLimit(SpawnCategory.MONSTER, want); }));
            c.onDisable(() -> Bukkit.getWorlds().forEach(w -> w.setSpawnLimit(SpawnCategory.MONSTER, -1)));
        });
    }

    // ---- Konsequenzen ----

    private static void consequences(ChallengeManager m) {
        on(m.add(R_KONSEQUENZEN, "tod_ende", "Tod beendet die Challenge", Material.SKELETON_SKULL, "Stirbt jemand, ist die Runde verloren. Bei Battles und Wettrennen gilt das nicht", c -> {
            Setting all = c.choice("wann", "Verloren, wenn", 0, "Einer stirbt", "Alle gestorben sind");
            c.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> {
                if (!pl().challenges.goal().deathEnds) return;
                Player p = e.getPlayer();
                if (all.on()) {
                    List<String> dead = c.state().getStringList("tot");
                    if (!dead.contains(p.getUniqueId().toString())) dead.add(p.getUniqueId().toString());
                    c.state().set("tot", dead);
                    if (Bukkit.getOnlinePlayers().stream().anyMatch(o -> !dead.contains(o.getUniqueId().toString()))) return;
                }
                Component why = e.deathMessage();
                Util.later(1, () -> pl().game.lose(why == null ? Lang.t("{0} ist gestorben", p.getName()) : Lang.t("{0}", why)));
            });
        }));
        on(m.add(R_KONSEQUENZEN, "tod_zuschauer", "Zuschauer nach der Niederlage", Material.ENDER_EYE, "Nach dem Ende werden alle Zuschauer, bis der Timer weiterläuft", c -> {}));
        m.add(R_KONSEQUENZEN, "ein_leben", "Ein Leben pro Spieler", Material.TOTEM_OF_UNDYING, "Wer stirbt, schaut für den Rest der Runde zu", c -> {
            Set<UUID> dead = c.set();
            c.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> dead.add(e.getPlayer().getUniqueId()));
            c.always(PlayerRespawnEvent.class, e -> { if (dead.remove(e.getPlayer().getUniqueId())) Util.later(2, () -> pl().game.spectate(e.getPlayer())); });
        });
        m.add(R_KONSEQUENZEN, "keep_inventory", "Keep Inventory", Material.CHEST, "Beim Tod behältst du Items und XP", c -> rule(c, Compat.<Boolean>rule("keep_inventory", "keepInventory"), true));
        m.add(R_KONSEQUENZEN, "tod_herz", "Tod kostet Herzen", Material.REDSTONE, "Jeder Tod nimmt dir dauerhaft ein Herz", c -> {
            c.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> { String k = "t." + e.getPlayer().getUniqueId(); c.state().set(k, c.state().getInt(k) + 1); });
            c.everyAlways(10, () -> Bukkit.getOnlinePlayers().forEach(p -> c.mod(p, Compat.MAX_HEALTH, -2 * Math.min(9, c.state().getInt("t." + p.getUniqueId())))));
        });
        m.add(R_KONSEQUENZEN, "tod_inventar", "Tod leert alle Inventare", Material.LAVA_BUCKET, "Stirbt einer, verlieren alle ihre Items", c -> c.on(PlayerDeathEvent.class, e -> { e.getDrops().clear(); for (Player p : c.players()) if (p != e.getPlayer()) p.getInventory().clear(); }));
        m.add(R_KONSEQUENZEN, "tod_alle", "Einer für alle", Material.CHAIN, "Stirbt einer, sterben alle", c -> c.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> { if (!Util.inner) Util.later(1, () -> c.players().forEach(p -> Util.kill(p, Lang.t("Zusammen mit {0} gestorben", e.getPlayer().getName())))); }));
        m.add(R_KONSEQUENZEN, "tod_reset", "Welt-Reset nach dem Tod", Material.TNT, "Nach einer Niederlage wird die Welt automatisch gelöscht und neu erstellt. Achtung, endgültig!", c -> {
            Setting s = c.num("sekunden", "Wartezeit", 30, 10, 600, 10, " s");
            c.everyAlways(20, () -> {
                // Zählt nur echte Niederlagen dieser Runde; Fortsetzen bricht ab.
                if (!pl().store.state.getBoolean("beendet") || pl().timer.started() || !pl().store.state.getBoolean("verloren")) { c.state().set("rest", null); return; }
                int left = c.state().getInt("rest", s.get()) - 1;
                c.state().set("rest", left);
                if (left % 10 == 0 || left <= 5) Util.say("<red>Die Welt wird in {0}s zurückgesetzt.</red> Abbrechen: <gold>/timer resume", left);
                if (left <= 0) pl().worlds.reset();
            });
        });
    }

    // ---- Nützliches ----

    private static final Map<Material, Material> SMELT = new HashMap<>();

    static {
        SMELT.put(Material.RAW_IRON, Material.IRON_INGOT);
        SMELT.put(Material.RAW_GOLD, Material.GOLD_INGOT);
        SMELT.put(Material.RAW_COPPER, Material.COPPER_INGOT);
        SMELT.put(Material.ANCIENT_DEBRIS, Material.NETHERITE_SCRAP);
        for (String s : List.of("BEEF", "CHICKEN", "MUTTON", "RABBIT", "COD", "SALMON")) SMELT.put(Material.valueOf(s), Material.valueOf("COOKED_" + s));
        SMELT.put(Material.PORKCHOP, Material.COOKED_PORKCHOP);
        SMELT.put(Material.POTATO, Material.BAKED_POTATO);
    }

    private static void smelt(ItemStack i, java.util.function.Consumer<ItemStack> set) { Material r = SMELT.get(i.getType()); if (r != null) set.accept(new ItemStack(r, i.getAmount())); }

    private static void useful(ChallengeManager m) {
        m.add(R_NUETZLICH, "cutclean", "CutClean", Material.FURNACE, "Erze und Fleisch droppen fertig geschmolzen", c -> {
            c.on(BlockDropItemEvent.class, e -> e.getItems().forEach(i -> { if (i.getItemStack().getType() != Material.POTATO) smelt(i.getItemStack(), i::setItemStack); }));
            c.on(EntityDeathEvent.class, e -> { if (!(e.getEntity() instanceof Player)) e.getDrops().replaceAll(i -> { Material r = SMELT.get(i.getType()); return r == null ? i : new ItemStack(r, i.getAmount()); }); });
        });
        m.add(R_NUETZLICH, "timber", "Timber", Material.DIAMOND_AXE, "Fällst du einen Stamm, fällt der ganze Baum", c -> chain(c, x -> Tag.LOGS.isTagged(x), "_AXE"));
        m.add(R_NUETZLICH, "veinminer", "Vein Miner", Material.DIAMOND_PICKAXE, "Baust du ein Erz ab, folgt die ganze Ader", c -> chain(c, x -> x.name().endsWith("_ORE") || x == Material.ANCIENT_DEBRIS, "_PICKAXE"));
        m.add(R_NUETZLICH, "rucksack", "Rucksack", Material.BUNDLE, "Zusätzlicher Platz mit /backpack", c -> {
            c.choice("fuer", "Rucksack für", 0, "Jedes Team", "Jeden Spieler", "Alle zusammen");
            c.num("reihen", "Reihen", 3, 1, 6, 1, "");
            c.onDisable(() -> Backpack.OPEN.values().forEach(b -> List.copyOf(b.getInventory().getViewers()).forEach(HumanEntity::closeInventory)));
            c.onReset(() -> { Backpack.OPEN.values().forEach(b -> { b.reset = true; List.copyOf(b.getInventory().getViewers()).forEach(HumanEntity::closeInventory); }); Backpack.OPEN.clear(); });
            c.always(InventoryCloseEvent.class, e -> { if (e.getInventory().getHolder(false) instanceof Backpack b) b.save(); });
        });
        m.add(R_NUETZLICH, "suppe", "Suppen-Heilung", Material.MUSHROOM_STEW, "Rechtsklick mit einer Pilzsuppe heilt sofort", c -> {
            Setting h = c.num("heilung", "Heilung", 7, 1, 20, 1, " halbe Herzen");
            c.on(PlayerInteractEvent.class, e -> { Player p = e.getPlayer(); if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || !e.getAction().isRightClick() || e.getItem() == null || e.getItem().getType() != Material.MUSHROOM_STEW || p.getHealth() >= Compat.maxHealth(p)) return; e.setCancelled(true); Compat.heal(p, h.get()); p.getInventory().setItemInMainHand(new ItemStack(Material.BOWL)); });
        });
        m.add(R_NUETZLICH, "sofort_respawn", "Sofort-Respawn", Material.RED_BED, "Kein Todesbildschirm", c -> rule(c, Compat.<Boolean>rule("immediate_respawn", "doImmediateRespawn"), true));
        m.add(R_NUETZLICH, "nachtsicht", "Nachtsicht", Material.LANTERN, "Alle sehen im Dunkeln", c -> { c.everyAlways(100, () -> Bukkit.getOnlinePlayers().forEach(p -> p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 600, 0, true, false)))); c.onDisable(() -> Bukkit.getOnlinePlayers().forEach(p -> p.removePotionEffect(PotionEffectType.NIGHT_VISION))); });
        m.add(R_NUETZLICH, "kein_hunger", "Kein Hunger", Material.COOKED_BEEF, "Der Hungerbalken bleibt voll", c -> c.everyAlways(20, () -> Bukkit.getOnlinePlayers().forEach(p -> p.setFoodLevel(20))));
        m.add(R_NUETZLICH, "kein_griefing", "Keine Mob-Zerstörung", Material.CREEPER_HEAD, "Creeper und Endermen verändern keine Blöcke", c -> rule(c, Compat.<Boolean>rule("mob_griefing", "mobGriefing"), false));
        m.add(R_NUETZLICH, "keine_phantome", "Keine Phantome", Material.PHANTOM_MEMBRANE, "Phantome spawnen nicht mehr", c -> rule(c, Compat.<Boolean>rule("spawn_phantoms", "doInsomnia"), false));
        m.add(R_NUETZLICH, "schneller_wachsen", "Schnelles Wachstum", Material.BONE_MEAL, "Pflanzen und Blätter reagieren viel schneller", c -> { Setting n = c.num("tempo", "Tempo", 20, 2, 200, 5, "×"); c.everyAlways(100, () -> Bukkit.getWorlds().forEach(w -> w.setGameRule(Compat.<Integer>rule("random_tick_speed", "randomTickSpeed"), 3 * n.get()))); c.onDisable(() -> Bukkit.getWorlds().forEach(w -> w.setGameRule(Compat.<Integer>rule("random_tick_speed", "randomTickSpeed"), 3))); });
        m.add(R_NUETZLICH, "mehr_drops", "Mehrfache Drops", Material.DIAMOND, "Blöcke und Mobs droppen ein Vielfaches", c -> { Setting f = c.num("faktor", "Menge", 2, 2, 64, 1, "×"); c.on(BlockDropItemEvent.class, e -> e.getItems().forEach(i -> { ItemStack s = i.getItemStack(); s.setAmount(Math.min(99, s.getAmount() * f.get())); i.setItemStack(s); })); c.on(EntityDeathEvent.class, e -> { if (!(e.getEntity() instanceof Player)) e.getDrops().forEach(s -> s.setAmount(Math.min(99, s.getAmount() * f.get()))); }); });
        m.add(R_NUETZLICH, "startkit", "Startausrüstung", Material.STONE_PICKAXE, "Zu Beginn der Runde bekommt jeder ein Set", c -> {
            Setting k = c.choice("set", "Set", 0, "Stein", "Eisen", "Diamant");
            c.everyPlayer(20, p -> { List<String> l = c.state().getStringList("hat"); if (l.contains(p.getUniqueId().toString())) return; l.add(p.getUniqueId().toString()); c.state().set("hat", l); String t = List.of("STONE", "IRON", "DIAMOND").get(k.get()); for (String s : List.of("_SWORD", "_PICKAXE", "_AXE", "_SHOVEL")) Util.give(p, new ItemStack(Material.valueOf(t + s))); Util.give(p, new ItemStack(Material.BREAD, 16)); });
        });
        spawn(m, "start_dorf", "Start im Dorf", Material.BELL, "Der Timer-Start bringt alle ins nächste Dorf", World.Environment.NORMAL, List.of(Structure.VILLAGE_PLAINS, Structure.VILLAGE_DESERT, Structure.VILLAGE_SAVANNA, Structure.VILLAGE_SNOWY, Structure.VILLAGE_TAIGA));
        spawn(m, "start_festung", "Start in der Netherfestung", Material.NETHER_BRICKS, "Der Timer-Start bringt alle zur nächsten Netherfestung", World.Environment.NETHER, List.of(Structure.FORTRESS));
        on(m.add(R_NUETZLICH, "pausenschutz", "Schutz bei Pause", Material.SHIELD, "Steht der Timer, gibt es keinen Schaden, keinen Hunger und kein Abbauen", c -> {
            java.util.function.Predicate<Entity> safe = e -> e instanceof Player p && !pl().timer.started() && p.getGameMode() != GameMode.CREATIVE;
            c.always(EntityDamageEvent.class, e -> { if (safe.test(e.getEntity()) && e.getCause() != EntityDamageEvent.DamageCause.KILL && e.getCause() != EntityDamageEvent.DamageCause.VOID) e.setCancelled(true); });
            c.always(FoodLevelChangeEvent.class, e -> { if (safe.test(e.getEntity()) && e.getFoodLevel() < e.getEntity().getFoodLevel()) e.setCancelled(true); });
            c.always(BlockBreakEvent.class, e -> { if (safe.test(e.getPlayer())) e.setCancelled(true); });
            c.always(BlockPlaceEvent.class, e -> { if (safe.test(e.getPlayer())) e.setCancelled(true); });
            c.always(EntityTargetLivingEntityEvent.class, e -> { if (e.getTarget() != null && safe.test(e.getTarget())) e.setCancelled(true); });
        }));
    }

    private static void spawn(ChallengeManager m, String id, String name, Material icon, String desc, World.Environment env, List<Structure> structures) {
        m.add(R_NUETZLICH, id, name, icon, desc, c -> c.every(20, () -> {
            if (c.state().getBoolean("fertig")) return;
            c.state().set("fertig", true);
            World w = env == World.Environment.NORMAL ? pl().worlds.spawn().getWorld() : Bukkit.getWorlds().stream().filter(x -> x.getEnvironment() == env).findFirst().orElse(null);
            if (w == null) return;
            Location from = w.getSpawnLocation(), best = null;
            for (Structure s : structures) {
                var r = w.locateNearestStructure(from, s, 60, false);
                if (r != null && (best == null || r.getLocation().distanceSquared(from) < best.distanceSquared(from))) best = r.getLocation();
            }
            if (best == null) { Util.say("<red>In der Nähe wurde nichts gefunden."); return; }
            Location to = null;
            for (int i = 0; i < 200 && to == null; i++) to = Util.safe(w, best.getBlockX() + Util.rnd(-i / 4, i / 4), best.getBlockZ() + Util.rnd(-i / 4, i / 4));
            if (to == null) { Util.say("<red>In der Nähe wurde nichts gefunden."); return; }
            for (Player p : c.players()) p.teleport(to);
        }));
    }

    /** Baut zusammenhängende gleiche Blöcke mit ab. */
    private static void chain(Challenge c, java.util.function.Predicate<Material> type, String tool) {
        Setting max = c.num("max", "Höchstens", 128, 8, 1024, 16, " Blöcke");
        Setting sneak = c.bool("schleichen", "Nur beim Schleichen", false), need = c.bool("werkzeug", "Nur mit passendem Werkzeug", true);
        c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> {
            Player p = e.getPlayer();
            Material t = e.getBlock().getType();
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (!c.active(p) || !type.test(t) || sneak.on() && !p.isSneaking() || need.on() && !hand.getType().name().endsWith(tool)) return;
            ArrayDeque<Block> open = new ArrayDeque<>(List.of(e.getBlock()));
            Set<Block> seen = new HashSet<>(open);
            while (!open.isEmpty() && seen.size() <= max.get()) {
                Block b = open.poll();
                for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) { Block n = b.getRelative(x, y, z); if (n.getType() == t && seen.size() <= max.get() && seen.add(n)) open.add(n); }
            }
            seen.remove(e.getBlock());
            for (Block b : seen) b.breakNaturally(hand, true, true);
        });
    }

    public static final class Backpack implements InventoryHolder {
        static final Map<String, Backpack> OPEN = new HashMap<>();
        private final Inventory inv;
        private final String key;
        private boolean reset;

        private Backpack(String key, int rows) {
            this.key = key;
            inv = Bukkit.createInventory(this, rows * 9, Util.mm("Rucksack"));
            String s = state().getString("i." + key);
            if (s == null) return;
            ItemStack[] items = Compat.unpack(s);
            for (int i = 0; i < items.length; i++) if (!Util.empty(items[i])) { if (i < inv.getSize()) inv.setItem(i, items[i]); }
        }

        private static org.bukkit.configuration.ConfigurationSection state() { return pl().challenges.get("rucksack").state(); }

        void save() { if (!reset) state().set("i." + key, Compat.pack(inv.getContents())); }

        @Override public Inventory getInventory() { return inv; }

        public static void open(Player p) {
            Challenge c = pl().challenges.get("rucksack");
            if (!c.enabled()) { Util.tell(p, "<red>Der Rucksack ist ausgeschaltet."); return; }
            if (pl().extra.inside(p) || p.getGameMode() == GameMode.SPECTATOR) return;
            int mode = c.settings.get(0).get(), rows = c.settings.get(1).get();
            String key = mode == 2 ? "alle" : mode == 1 ? p.getUniqueId().toString() : pl().teams.unit(p);
            // Kleiner stellen darf nichts löschen: das alte Inventar bleibt, bis es leer genug ist.
            Backpack b = OPEN.get(key);
            if (b == null || b.inv.getSize() != rows * 9 && b.inv.getViewers().isEmpty()) {
                Backpack old = b;
                b = new Backpack(key, rows);
                if (old != null) for (int i = b.inv.getSize(); i < old.inv.getSize(); i++) if (!Util.empty(old.inv.getItem(i))) Util.give(p, old.inv.getItem(i));
                OPEN.put(key, b);
            }
            p.openInventory(b.inv);
        }
    }

    // ---- Anzeigen ----

    private static void hearts(Challenge c, DisplaySlot slot) {
        String id = "cp_" + slot.getId().replace('.', '_').replace(':', '_');
        c.onEnable(() -> {
            Scoreboard b = Bukkit.getScoreboardManager().getMainScoreboard();
            Objective old = b.getObjective(id);
            if (old != null) old.unregister();
            Objective o = b.registerNewObjective(id, Criteria.HEALTH, Component.text("❤", net.kyori.adventure.text.format.NamedTextColor.RED), slot == DisplaySlot.PLAYER_LIST ? RenderType.HEARTS : RenderType.INTEGER);
            o.setDisplaySlot(slot);
        });
        c.onDisable(() -> { Objective o = Bukkit.getScoreboardManager().getMainScoreboard().getObjective(id); if (o != null) o.unregister(); });
    }

    private static void part(Challenge c, java.util.function.Function<Player, Component> f) {
        c.onEnable(() -> pl().game.actionBarParts.put(c.id, f));
        c.onDisable(() -> pl().game.actionBarParts.remove(c.id));
    }

    private static void displays(ChallengeManager m) {
        on(m.add(R_ANZEIGEN, "schadenslog", "Schadenslog", Material.PAPER, "Zeigt im Chat, wer wodurch wie viel Schaden bekommt", c -> c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> {
            if (!(e.getEntity() instanceof Player p) || !c.active(p) || e.getFinalDamage() < 0.05) return;
            String why = Util.reasons.get(p.getUniqueId());
            Component by = why != null ? Util.mm(Lang.t(why)) : e instanceof EntityDamageByEntityEvent x ? EntityChallenges.source(x.getDamager()).name() : Util.mm(Goals.DEATHS.getOrDefault(e.getCause(), e.getCause().name().toLowerCase()));
            Util.say("<white>{0}</white> verliert <red>{1} ❤</red> · {2}", p.getName(), String.format("%.1f", e.getFinalDamage() / 2), by);
        })));
        on(m.add(R_ANZEIGEN, "herzen_tab", "Herzen in der Tabliste", Material.HEART_OF_THE_SEA, "Zeigt das Leben aller Spieler in der Tabliste", c -> hearts(c, DisplaySlot.PLAYER_LIST)));
        m.add(R_ANZEIGEN, "herzen_name", "Herzen unter dem Namen", Material.NAME_TAG, "Zeigt das Leben unter dem Spielernamen", c -> hearts(c, DisplaySlot.BELOW_NAME));
        m.add(R_ANZEIGEN, "koordinaten", "Koordinaten", Material.COMPASS, "Zeigt deine Position neben dem Timer", c -> part(c, p -> Util.mm("<gray>{0} {1} {2}", p.getLocation().getBlockX(), p.getLocation().getBlockY(), p.getLocation().getBlockZ())));
        m.add(R_ANZEIGEN, "biomanzeige", "Biom-Anzeige", Material.CHERRY_SAPLING, "Zeigt dein aktuelles Biom neben dem Timer", c -> part(c, p -> Targets.biomeName(p.getLocation().getBlock().getBiome().getKey().toString()).color(net.kyori.adventure.text.format.NamedTextColor.GREEN)));
        m.add(R_ANZEIGEN, "schadenszahlen", "Schadenszahlen", Material.REDSTONE, "Über getroffenen Mobs erscheint der Schaden als Zahl", c -> c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> {
            if (!(EntityChallenges.source(e.getDamager()) instanceof Player) || !(e.getEntity() instanceof LivingEntity t) || e.getFinalDamage() <= 0) return;
            TextDisplay d = t.getWorld().spawn(t.getEyeLocation().add(Util.rnd(-0.5, 0.5), 0.5, Util.rnd(-0.5, 0.5)), TextDisplay.class, x -> { x.setPersistent(false); x.setBillboard(Display.Billboard.CENTER); x.text(Util.mm("<red>-{0} ❤", String.format("%.1f", e.getFinalDamage() / 2))); });
            Util.later(20, d::remove);
        }));
        m.add(R_ANZEIGEN, "mobleben", "Mob-Leben", Material.ZOMBIE_HEAD, "Zeigt das Leben des zuletzt getroffenen Mobs in der Bossbar", c -> {
            Map<UUID, Integer> until = c.map();
            c.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> {
                if (!(EntityChallenges.source(e.getDamager()) instanceof Player p) || !(e.getEntity() instanceof LivingEntity t) || t == p) return;
                until.put(p.getUniqueId(), Bukkit.getCurrentTick() + 80);
                double max = t.getAttribute(Compat.MAX_HEALTH) == null ? 20 : Compat.maxHealth(t), h = Math.max(0, t.getHealth() - e.getFinalDamage());
                c.bar(p, Util.mm("{0} <red>{1} / {2} ❤", t.name(), String.format("%.1f", h / 2), String.format("%.1f", max / 2)), h / max, net.kyori.adventure.bossbar.BossBar.Color.RED);
            });
            c.every(10, () -> until.entrySet().removeIf(x -> { if (x.getValue() > Bukkit.getCurrentTick()) return false; Player p = Bukkit.getPlayer(x.getKey()); if (p != null) c.hideBar(p); return true; }));
        });
        m.add(R_ANZEIGEN, "ortungsleiste_aus", "Ortungsleiste ausblenden", Material.RECOVERY_COMPASS, "Schaltet die Leiste ab, die andere Spieler anzeigt", c -> rule(c, Compat.<Boolean>rule("locator_bar", "locatorBar"), false));
        m.add(R_ANZEIGEN, "todesort", "Todesort anzeigen", Material.SKELETON_SKULL, "Nach dem Tod stehen die Koordinaten im Chat", c -> c.always(PlayerDeathEvent.class, e -> { Location l = e.getPlayer().getLocation(); Util.say("Todesort von <gold>{0}</gold>: <white>{1} {2} {3}", e.getPlayer().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ()); }));
        m.add(R_ANZEIGEN, "keine_advancements", "Advancements verstecken", Material.KNOWLEDGE_BOOK, "Advancements werden nicht mehr im Chat angezeigt", c -> rule(c, Compat.<Boolean>rule("show_advancement_messages", "announceAdvancements"), false));
        m.add(R_ANZEIGEN, "wenig_debug", "F3 ohne Koordinaten", Material.SPYGLASS, "Der F3-Bildschirm verrät keine Position mehr", c -> rule(c, Compat.<Boolean>rule("reduced_debug_info", "reducedDebugInfo"), true));
    }

    // ---- Spielerinteraktionen ----

    private static void players(ChallengeManager m) {
        m.add(R_SPIELER, "kein_pvp", "PvP aus", Material.WOODEN_SWORD, "Spieler können sich nicht verletzen", c -> c.always(EntityDamageByEntityEvent.class, e -> { if (e.getEntity() instanceof Player && EntityChallenges.source(e.getDamager()) instanceof Player a && a != e.getEntity()) e.setCancelled(true); }));
        m.add(R_SPIELER, "kein_teamschaden", "Kein Schaden im Team", Material.LIGHT_BLUE_BANNER, "Mitglieder desselben Teams können sich nicht verletzen", c -> c.always(EntityDamageByEntityEvent.class, e -> { if (e.getEntity() instanceof Player p && EntityChallenges.source(e.getDamager()) instanceof Player a && a != p && pl().teams.unit(a).equals(pl().teams.unit(p))) e.setCancelled(true); }));
        m.add(R_SPIELER, "geteilte_herzen", "Geteilte Herzen", Material.POPPY, "Alle teilen sich einen gemeinsamen Lebensbalken", c -> {
            Map<UUID, Double> last = c.map();
            c.every(1, () -> {
                List<Player> l = c.players();
                last.keySet().retainAll(l.stream().map(Player::getUniqueId).toList());
                // Änderungen aller Spieler aufsummieren, damit gleichzeitiger Schaden nicht verloren geht.
                double base = last.values().stream().mapToDouble(d -> d).min().orElse(-1), delta = 0;
                for (Player p : l) { Double o = last.get(p.getUniqueId()); if (o != null) delta += p.getHealth() - o; }
                double now = base < 0 ? l.stream().mapToDouble(Player::getHealth).min().orElse(20) : base + delta;
                for (Player p : l) {
                    if (now <= 0) { Util.kill(p, "Das gemeinsame Leben ist leer"); continue; }
                    double h = Math.min(now, Compat.maxHealth(p));
                    if (Math.abs(p.getHealth() - h) > 0.001) p.setHealth(h);
                    last.put(p.getUniqueId(), h);
                }
                if (now <= 0) last.clear();
            });
            c.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> { if (!Util.inner) Util.later(1, () -> { last.clear(); c.players().forEach(p -> Util.kill(p, "Das gemeinsame Leben ist leer")); }); });
        });
        m.add(R_SPIELER, "geteilter_hunger", "Geteilter Hunger", Material.BREAD, "Alle teilen sich einen Hungerbalken", c -> {
            int[] f = {-1};
            c.onDisable(() -> f[0] = -1);
            c.every(5, () -> { List<Player> l = c.players(); if (l.isEmpty()) return; if (f[0] < 0) f[0] = l.stream().mapToInt(Player::getFoodLevel).min().orElse(20); int d = 0; for (Player p : l) d += p.getFoodLevel() - f[0]; f[0] = Compat.clamp(f[0] + d, 0, 20); for (Player p : l) p.setFoodLevel(f[0]); });
        });
        m.add(R_SPIELER, "geteilte_xp", "Geteilte XP", Material.EXPERIENCE_BOTTLE, "Eingesammelte Erfahrung bekommen alle", c -> { boolean[] busy = {false}; c.on(PlayerExpChangeEvent.class, EventPriority.MONITOR, e -> { if (busy[0] || e.getAmount() <= 0) return; busy[0] = true; try { for (Player p : c.players()) if (p != e.getPlayer()) p.giveExp(e.getAmount()); } finally { busy[0] = false; } }); });
        m.add(R_SPIELER, "glow", "Playerglow", Material.GLOWSTONE_DUST, "Alle Spieler leuchten durch Wände", c -> { c.everyAlways(20, () -> Bukkit.getOnlinePlayers().forEach(p -> p.setGlowing(true))); c.onDisable(() -> Bukkit.getOnlinePlayers().forEach(p -> p.setGlowing(false))); c.always(PlayerQuitEvent.class, e -> e.getPlayer().setGlowing(false)); });
        m.add(R_SPIELER, "pvp18", "1.8 PvP", Material.DIAMOND_SWORD, "Kein Angriffs-Cooldown und kein Rundumschlag", c -> { c.everyAlways(20, () -> Bukkit.getOnlinePlayers().forEach(p -> c.mod(p, Compat.ATTACK_SPEED, 1000))); c.always(EntityDamageByEntityEvent.class, e -> { if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) e.setCancelled(true); }); });
        m.add(R_SPIELER, "kein_hitdelay", "Kein Hit-Delay", Material.FEATHER, "Treffer haben keine Schonzeit mehr", c -> c.always(EntityDamageByEntityEvent.class, e -> { if (e.getEntity() instanceof LivingEntity t) Util.later(1, () -> t.setNoDamageTicks(0)); }));
        m.add(R_SPIELER, "unsichtbare_spieler", "Spieler verstecken", Material.GLASS, "Spieler können sich gegenseitig nicht sehen", c -> { c.everyAlways(20, () -> { for (Player a : Bukkit.getOnlinePlayers()) for (Player b : Bukkit.getOnlinePlayers()) if (a != b && a.canSee(b)) a.hidePlayer(pl(), b); }); c.onDisable(() -> { for (Player a : Bukkit.getOnlinePlayers()) for (Player b : Bukkit.getOnlinePlayers()) if (a != b) a.showPlayer(pl(), b); }); });
        m.add(R_SPIELER, "spieler_turm", "Spieler-Turm", Material.SADDLE, "Alle Spieler reiten übereinander, nur der Unterste läuft", c -> {
            c.every(20, () -> { List<Player> l = new ArrayList<>(c.players()); l.sort(Comparator.comparing(Player::getUniqueId)); for (int i = 1; i < l.size(); i++) { Player low = l.get(i - 1), up = l.get(i); if (up.getVehicle() == low) continue; if (up.getWorld() != low.getWorld() || up.getLocation().distanceSquared(low.getLocation()) > 16) up.teleport(low); low.addPassenger(up); } });
            c.onDisable(() -> Bukkit.getOnlinePlayers().forEach(Player::eject));
        });
        m.add(R_SPIELER, "kick_bei_schaden", "Kick bei Schaden", Material.IRON_DOOR, "Wer Schaden bekommt, fliegt vom Server", c -> Triggers.install(Triggers.get("schaden"), c, () -> 1, p -> p.kick(Util.mm("<red>Du hast Schaden bekommen!"))));
    }

    // ---- Einschränkungen ----

    private static void container(ChallengeManager m, String id, String name, Material icon, String desc, InventoryType... types) {
        m.add(R_EINSCHRAENKUNG, id, name, icon, desc, c -> c.on(InventoryOpenEvent.class, e -> { if (e.getPlayer() instanceof Player p && c.active(p) && Set.of(types).contains(e.getInventory().getType()) && !(e.getInventory().getHolder(false) instanceof Menu) && !(e.getInventory().getHolder(false) instanceof Backpack)) { e.setCancelled(true); Util.sound(p, Sound.BLOCK_CHEST_LOCKED, 1); } }));
    }

    private static void restrictions(ChallengeManager m) {
        m.add(R_EINSCHRAENKUNG, "kein_abbauen", "Keine Blöcke abbauen", Material.IRON_PICKAXE, "Blöcke lassen sich nicht abbauen", c -> c.on(BlockBreakEvent.class, e -> { if (c.active(e.getPlayer())) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "kein_platzieren", "Keine Blöcke platzieren", Material.BRICKS, "Blöcke lassen sich nicht platzieren", c -> c.on(BlockPlaceEvent.class, e -> { if (c.active(e.getPlayer())) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "kein_craften", "Kein Crafting", Material.STICK, "Es lässt sich gar nichts craften", c -> c.on(PrepareItemCraftEvent.class, e -> e.getInventory().setResult(null)));
        container(m, "keine_werkbank", "Keine Werkbank", Material.CRAFTING_TABLE, "Nur das kleine Craftingfeld im Inventar ist erlaubt", InventoryType.WORKBENCH);
        container(m, "kein_ofen", "Keine Öfen", Material.FURNACE, "Öfen, Schmelzöfen und Räucheröfen bleiben zu", InventoryType.FURNACE, InventoryType.BLAST_FURNACE, InventoryType.SMOKER);
        container(m, "keine_kisten", "Keine Kisten", Material.CHEST, "Kisten, Fässer und Shulkerkisten bleiben zu", InventoryType.CHEST, InventoryType.BARREL, InventoryType.SHULKER_BOX, InventoryType.ENDER_CHEST);
        container(m, "kein_zaubertisch", "Kein Verzaubern", Material.ENCHANTING_TABLE, "Zaubertische und Ambosse bleiben zu", InventoryType.ENCHANTING, InventoryType.ANVIL);
        container(m, "kein_brauen", "Kein Brauen", Material.BREWING_STAND, "Braustände bleiben zu", InventoryType.BREWING);
        container(m, "kein_handeln", "Kein Handeln", Material.EMERALD, "Dorfbewohner und Händler handeln nicht mit dir", InventoryType.MERCHANT);
        m.add(R_EINSCHRAENKUNG, "kein_aufheben", "Keine Items aufheben", Material.HOPPER, "Items auf dem Boden lassen sich nicht aufheben", c -> c.on(EntityPickupItemEvent.class, e -> { if (e.getEntity() instanceof Player p && c.active(p)) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "keine_ruestung", "Keine Rüstung", Material.IRON_CHESTPLATE, "Rüstung wird sofort ausgezogen", c -> c.everyPlayer(5, p -> { ItemStack[] a = p.getInventory().getArmorContents(); boolean any = false; for (int i = 0; i < a.length; i++) if (!Util.empty(a[i])) { Util.give(p, a[i]); a[i] = null; any = true; } if (any) p.getInventory().setArmorContents(a); }));
        m.add(R_EINSCHRAENKUNG, "keine_schilde", "Keine Schilde", Material.SHIELD, "Schilde blocken nicht", c -> c.on(PlayerInteractEvent.class, e -> { if (e.getItem() != null && e.getItem().getType() == Material.SHIELD && e.getAction().isRightClick()) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "kein_schlafen", "Kein Schlafen", Material.RED_BED, "Betten lassen sich nicht benutzen", c -> c.on(PlayerBedEnterEvent.class, e -> e.setCancelled(true)));
        m.add(R_EINSCHRAENKUNG, "nicht_absteigen", "Nicht absteigen", Material.MINECART, "Wer einmal in etwas sitzt, kommt nicht mehr heraus", c -> c.on(org.spigotmc.event.entity.EntityDismountEvent.class, e -> { if (e.isCancellable() && e.getEntity() instanceof Player p && c.active(p) && e.getDismounted().isValid() && !e.getDismounted().isDead()) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "keine_zweithand", "Keine Zweithand", Material.LEATHER, "Die Zweithand bleibt leer", c -> c.everyPlayer(5, p -> { ItemStack o = p.getInventory().getItemInOffHand(); if (!Util.empty(o)) { p.getInventory().setItemInOffHand(null); Util.give(p, o); } }));
        m.add(R_EINSCHRAENKUNG, "kein_nether", "Kein Nether", Material.NETHERRACK, "Netherportale funktionieren nicht", c -> c.on(PlayerPortalEvent.class, e -> { if (e.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "keine_schwerter", "Keine Waffen", Material.IRON_SWORD, "Schwerter, Äxte, Speere, Streitkolben und Dreizacke machen keinen Schaden", c -> c.on(EntityDamageByEntityEvent.class, e -> { if (e.getDamager() instanceof Player p && c.active(p) && p.getInventory().getItemInMainHand().getType().name().matches(".*(_SWORD|_AXE|_SPEAR)|MACE|TRIDENT")) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "keine_fackeln", "Keine Fackeln", Material.TORCH, "Lichtquellen lassen sich nicht platzieren", c -> c.on(BlockPlaceEvent.class, e -> { if (c.active(e.getPlayer()) && e.getBlockPlaced().getBlockData().getLightEmission() > 5) e.setCancelled(true); }));
        m.add(R_EINSCHRAENKUNG, "kein_chat", "Schweigegelübde", Material.WRITABLE_BOOK, "Niemand darf in den Chat schreiben", c -> c.on(io.papermc.paper.event.player.AsyncChatEvent.class, e -> e.setCancelled(true)));
    }

    // ---- Gesperrte Items und abgeschaltete Schadensarten ----

    public static final class Blocked implements Listener {
        public static boolean item(Material m) { return Pools.blocked(m); }

        static void sweep() {
            if (!pl().timer.running()) return;
            Set<String> no = new HashSet<>(pl().store.settings.getStringList("gesperrte-items"));
            if (no.isEmpty()) return;
            for (Player p : Util.players()) for (ItemStack i : Util.items(p)) if (no.contains(i.getType().name())) { p.getInventory().remove(i.getType()); p.sendActionBar(Util.mm("<red>Gesperrt: <white>{0}", Component.translatable(i.getType()))); }
        }

        @EventHandler(ignoreCancelled = true) public void pickup(EntityPickupItemEvent e) { if (e.getEntity() instanceof Player p && Util.active(p) && item(e.getItem().getItemStack().getType())) e.setCancelled(true); }

        @EventHandler(ignoreCancelled = true) public void craft(CraftItemEvent e) { if (pl().timer.running() && !Util.empty(e.getCurrentItem()) && item(e.getCurrentItem().getType())) e.setCancelled(true); }

        @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
        public void damage(EntityDamageEvent e) { if (e.getEntity() instanceof Player p && Util.active(p) && !Util.inner && pl().store.settings.getStringList("gesperrter-schaden").contains(e.getCause().name())) e.setCancelled(true); }
    }
}
