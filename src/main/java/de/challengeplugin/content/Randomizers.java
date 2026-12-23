package de.challengeplugin.content;

import de.challengeplugin.core.*;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;

import java.util.*;

import static de.challengeplugin.core.Category.RANDOMIZER;

public final class Randomizers {
    private Randomizers() {}

    /** Zuordnung "X wird immer zu Y"; der Seed liegt im Spielstand, übersteht also Neustarts. */
    private static final class Mapper {
        private final Challenge c;
        private final Setting mode, level;
        private final Map<String, Map<Material, Material>> cache;

        Mapper(Challenge c) {
            this.c = c;
            mode = c.choice("modus", "Zuordnung", 0, "Fest (X gibt immer Y)", "Jedes Mal zufällig");
            level = c.choice("pool", "Mögliche Items", 2, "Einfache", "Mittlere", "Alle");
            cache = c.map();
        }

        ItemStack get(Object key, int amount) {
            List<Material> pool = Pools.items(level.get());
            Material m = mode.on() ? Util.pick(pool) : pool.get(new Random(seed(c) ^ key.toString().hashCode() * 2654435761L).nextInt(pool.size()));
            return new ItemStack(m, Compat.clamp(amount, 1, m.getMaxStackSize()));
        }

        /** Eins zu eins gemischt: jedes Item kommt genau einmal vor, nichts geht verloren. */
        ItemStack swap(ItemStack i) {
            if (mode.on()) return get(i.getType(), i.getAmount());
            Material m = cache.computeIfAbsent("m" + level.get(), k -> Pools.shuffle(Pools.items(level.get()), seed(c))).get(i.getType());
            return m == null ? get(i.getType(), i.getAmount()) : new ItemStack(m, Math.min(i.getAmount(), m.getMaxStackSize()));
        }
    }

    static long seed(Challenge c) {
        if (!c.state().contains("seed")) c.state().set("seed", new Random().nextLong());
        return c.state().getLong("seed");
    }

    private static void dropRandomized(Challenge c, BlockBreakEvent e, ItemStack i) {
        if (!c.active(e.getPlayer())) return;
        e.setDropItems(false);
        Util.later(1, () -> e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(), i));
    }

    public static void register(ChallengeManager m) {
        m.add(RANDOMIZER, "rnd_bloecke", "Block-Randomizer", Material.GRASS_BLOCK, "Blöcke droppen völlig andere Items", c -> {
            Mapper map = new Mapper(c);
            Setting n = c.num("menge", "Höchstmenge pro Block", 1, 1, 64, 1, "");
            c.on(BlockBreakEvent.class, e -> { if (!e.getBlock().getType().isAir()) dropRandomized(c, e, map.get(e.getBlock().getType(), Util.rnd(1, n.get()))); });
        });
        m.add(RANDOMIZER, "rnd_rezepte", "Rezept-Randomizer", Material.CRAFTING_TABLE, "Jedes Crafting-Rezept ergibt ein anderes Item", c -> {
            Mapper map = new Mapper(c);
            c.always(PrepareItemCraftEvent.class, e -> {
                ItemStack r = e.getInventory().getResult();
                if (c.plugin.timer.running() && !Util.empty(r) && e.getView().getPlayer() instanceof Player p && c.active(p)) e.getInventory().setResult(map.swap(r));
            });
        });
        m.add(RANDOMIZER, "rnd_ofen", "Ofen-Randomizer", Material.FURNACE, "Öfen spucken zufällige Items aus", c -> {
            Mapper map = new Mapper(c);
            c.on(FurnaceSmeltEvent.class, e -> {
                Block b = e.getBlock();
                e.setResult(map.swap(e.getResult()));
                // Ein fremdes Item im Ausgabefeld würde den Ofen blockieren, darum fällt es heraus.
                Util.later(1, () -> {
                    if (!(b.getState(false) instanceof Furnace f) || Util.empty(f.getInventory().getResult())) return;
                    b.getWorld().dropItemNaturally(b.getLocation().add(0, 1, 0), f.getInventory().getResult());
                    f.getInventory().setResult(null);
                });
            });
        });
        m.add(RANDOMIZER, "rnd_mobdrops", "Mob-Drop-Randomizer", Material.ROTTEN_FLESH, "Mobs droppen völlig andere Items", c -> {
            Mapper map = new Mapper(c);
            Setting n = c.num("menge", "Höchstmenge pro Mob", 3, 1, 64, 1, "");
            c.on(EntityDeathEvent.class, e -> {
                if (e.getEntity() instanceof Player) return;
                e.getDrops().clear();
                e.getDrops().add(map.get(e.getEntityType(), Util.rnd(1, n.get())));
            });
        });
        m.add(RANDOMIZER, "rnd_kisten", "Kisten-Randomizer", Material.CHEST, "Beute in Strukturen, beim Angeln und in Tresoren ist zufällig", c -> {
            Mapper map = new Mapper(c);
            c.on(LootGenerateEvent.class, e -> e.setLoot(e.getLoot().stream().map(map::swap).toList()));
            c.on(PlayerFishEvent.class, e -> { if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH && e.getCaught() instanceof Item i) i.setItemStack(map.swap(i.getItemStack())); });
        });
        m.add(RANDOMIZER, "rnd_mobs", "Mob-Randomizer", Material.ZOMBIE_SPAWN_EGG, "Jeder Mob, der spawnt, ist in Wahrheit ein anderer", c -> {
            Setting fix = c.choice("modus", "Zuordnung", 0, "Fest (X wird immer Y)", "Jedes Mal zufällig");
            Map<EntityType, EntityType> map = c.map();
            c.on(CreatureSpawnEvent.class, e -> {
                if (!Set.of("NATURAL", "SPAWNER", "PATROL", "REINFORCEMENTS", "VILLAGE_INVASION", "NETHER_PORTAL", "TRAP", "DEFAULT", "TRIAL_SPAWNER").contains(e.getSpawnReason().name())) return;
                if (map.isEmpty()) map.putAll(Pools.shuffle(Pools.spawnable(), seed(c)));
                EntityType t = fix.on() ? Util.pick(Pools.spawnable()) : map.get(e.getEntityType());
                if (t == null || t == e.getEntityType()) return;
                e.setCancelled(true);
                e.getLocation().getWorld().spawnEntity(e.getLocation(), t, CreatureSpawnEvent.SpawnReason.CUSTOM);
            });
        });
        m.add(RANDOMIZER, "rnd_hotbar", "Hotbar-Randomizer", Material.STICK, "Deine Hotbar wird regelmäßig komplett neu ausgewürfelt", c -> {
            Setting full = c.bool("stacks", "Ganze Stacks", false);
            c.intervalPlayer(300, 5, 3600, p -> {
                for (int i = 0; i < 9; i++) p.getInventory().setItem(i, Pools.randomItem(2, full.on()));
                Util.tell(p, "Deine Hotbar wurde <gold>ausgewürfelt</gold>.");
            });
        });
        m.add(RANDOMIZER, "rnd_inventar", "Inventar-Randomizer", Material.ENDER_CHEST, "Jedes Item im Inventar verwandelt sich regelmäßig in ein anderes", c -> c.intervalPlayer(600, 10, 7200, p -> {
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < 36; i++) { ItemStack s = inv.getItem(i); if (!Util.empty(s)) { ItemStack r = Pools.randomItem(2, false); r.setAmount(Math.min(s.getAmount(), r.getMaxStackSize())); inv.setItem(i, r); } }
        }));
        m.add(RANDOMIZER, "rnd_aufheben", "Aufheben-Randomizer", Material.HOPPER, "Aufgehobene Items verwandeln sich in etwas anderes", c -> {
            Mapper map = new Mapper(c);
            c.on(EntityPickupItemEvent.class, e -> {
                if (!(e.getEntity() instanceof Player p) || !c.active(p) || e.getItem().getScoreboardTags().contains("cp_rnd")) return;
                e.getItem().setItemStack(map.swap(e.getItem().getItemStack()));
            });
            // Selbst weggeworfene Items sollen nicht endlos neu gewürfelt werden.
            c.on(PlayerDropItemEvent.class, e -> e.getItemDrop().addScoreboardTag("cp_rnd"));
        });
        m.add(RANDOMIZER, "rnd_platzieren", "Platzier-Randomizer", Material.BRICKS, "Platzierte Blöcke werden zu zufälligen anderen Blöcken", c -> c.on(BlockPlaceEvent.class, EventPriority.MONITOR, e -> {
            Block b = e.getBlock();
            if (c.active(e.getPlayer())) Util.later(1, () -> { if (!b.getType().isAir()) b.setType(Util.pick(Pools.blocks(2))); });
        }));
        m.add(RANDOMIZER, "rnd_boden", "Boden-Randomizer", Material.JIGSAW, "Jeder Block, auf den du trittst, wird zufällig", c -> c.onStep(e -> Actions.under(e.getPlayer(), Util.pick(Pools.blocks(2)))));
        m.add(RANDOMIZER, "rnd_chunks", "Chunk-Block-Randomizer", Material.STONE, "Jeder betretene Chunk besteht nur noch aus einem zufälligen Block", c -> {
            Set<String> done = c.set();
            c.everyPlayer(10, p -> {
                Chunk ch = p.getChunk();
                String key = ch.getWorld().getName() + "_" + ch.getX() + "_" + ch.getZ();
                if (!done.add(key)) return;
                List<Material> pool = Pools.blocks(2).stream().filter(x -> !x.hasGravity()).toList();
                Material mat = pool.get(new Random(seed(c) ^ key.hashCode() * 2654435761L).nextInt(pool.size()));
                int[] y = {ch.getWorld().getMaxHeight() - 1};
                c.plugin.queue.add(c, () -> {
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        Block b = ch.getBlock(x, y[0], z);
                        if (b.isSolid() && b.getType() != mat && !(b.getState(false) instanceof org.bukkit.block.TileState)) WorldChallenges.set(b, mat);
                    }
                    return --y[0] <= ch.getWorld().getMinHeight();
                });
            });
        });
        m.add(RANDOMIZER, "rnd_schaden", "Schaden-Randomizer", Material.IRON_SWORD, "Jeder Treffer macht zufällig viel Schaden, für Spieler und Mobs", c -> {
            Setting max = c.num("max", "Höchstschaden", 12, 1, 40, 1, " halbe Herzen");
            c.on(EntityDamageEvent.class, e -> { if (!Util.inner && e.getEntity() instanceof LivingEntity && e.getCause() != EntityDamageEvent.DamageCause.VOID && e.getCause() != EntityDamageEvent.DamageCause.KILL) e.setDamage(Util.rnd(0, max.get())); });
        });
        m.add(RANDOMIZER, "rnd_herzen", "Herzen-Randomizer", Material.APPLE, "Eure maximalen Herzen ändern sich ständig", c -> {
            Setting max = c.num("max", "Höchstens", 20, 1, 50, 1, " Herzen");
            Map<UUID, Integer> h = c.map();
            c.intervalPlayer(120, 5, 3600, p -> h.put(p.getUniqueId(), Util.rnd(1, max.get())));
            c.everyPlayer(20, p -> { Integer v = h.get(p.getUniqueId()); if (v != null) c.mod(p, Compat.MAX_HEALTH, v * 2 - 20); });
        });
        m.add(RANDOMIZER, "rnd_groesse", "Größen-Randomizer", Material.CAKE, "Spieler und Mobs haben zufällige Größen", c -> {
            Compat.need(Compat.SCALE);
            Map<UUID, Double> s = c.map();
            Setting mobs = c.bool("mobs", "Auch Mobs", true);
            c.intervalPlayer(120, 5, 3600, p -> s.put(p.getUniqueId(), Util.rnd(-0.75, 1.5)));
            c.everyPlayer(20, p -> { Double v = s.get(p.getUniqueId()); if (v != null) c.mod(p, Compat.SCALE, v); });
            c.on(CreatureSpawnEvent.class, e -> { if (mobs.on()) scale(e.getEntity(), Util.rnd(0.3, 3.0)); });
        });
        m.add(RANDOMIZER, "rnd_physik", "Physik-Randomizer", Material.FEATHER, "Tempo, Sprungkraft und Schwerkraft ändern sich ständig", c -> {
            Compat.need(Compat.GRAVITY);
            Map<UUID, double[]> s = c.map();
            c.intervalPlayer(60, 5, 3600, p -> {
                s.put(p.getUniqueId(), new double[]{Util.rnd(-0.05, 0.15), Util.rnd(-0.1, 0.8), Util.rnd(-0.06, 0.04)});
                Util.tell(p, "Neue <gold>Physik</gold>!");
            });
            c.everyPlayer(20, p -> {
                double[] v = s.get(p.getUniqueId());
                if (v == null) return;
                c.mod(p, Compat.MOVEMENT_SPEED, v[0]);
                c.mod(p, Compat.JUMP_STRENGTH, v[1]);
                c.mod(p, Compat.GRAVITY, v[2]);
                c.mod(p, Compat.SAFE_FALL_DISTANCE, v[1] > 0.1 ? 8 : 0);
            });
        });
        m.add(RANDOMIZER, "rnd_verzauberung", "Verzauberungs-Randomizer", Material.ENCHANTED_BOOK, "Der Zaubertisch gibt völlig zufällige Verzauberungen", c -> c.on(EnchantItemEvent.class, e -> {
            List<Enchantment> all = Compat.stream(Registry.ENCHANTMENT).toList();
            int n = e.getEnchantsToAdd().size();
            e.getEnchantsToAdd().clear();
            for (int i = 0; i < n; i++) { Enchantment x = Util.pick(all); e.getEnchantsToAdd().put(x, Util.rnd(1, x.getMaxLevel() + 2)); }
        }));
        m.add(RANDOMIZER, "rnd_craft_verzauberung", "Verzaubertes Crafting", Material.ANVIL, "Jedes gecraftete Item trägt eine zufällige Verzauberung", c -> c.on(org.bukkit.event.inventory.CraftItemEvent.class, e -> {
            ItemStack r = e.getInventory().getResult();
            if (Util.empty(r)) return;
            Enchantment x = Util.pick(Compat.stream(Registry.ENCHANTMENT).toList());
            r.addUnsafeEnchantment(x, Util.rnd(1, x.getMaxLevel()));
            e.getInventory().setResult(r);
        }));
        m.add(RANDOMIZER, "rnd_essen", "Essens-Randomizer", Material.SUSPICIOUS_STEW, "Essen gibt einen zufälligen Effekt und sättigt zufällig", c -> c.on(PlayerItemConsumeEvent.class, EventPriority.MONITOR, e -> {
            Player p = e.getPlayer();
            Util.later(1, () -> {
                if (!c.active(p)) return;
                p.addPotionEffect(Pools.randomEffect(Util.rnd(5, 40), 3));
                p.setFoodLevel(Util.rnd(0, 20));
            });
        }));
        m.add(RANDOMIZER, "rnd_handel", "Handels-Randomizer", Material.EMERALD, "Dorfbewohner verkaufen zufällige Items", c -> {
            Mapper map = new Mapper(c);
            c.on(VillagerAcquireTradeEvent.class, e -> {
                MerchantRecipe r = e.getRecipe(), n = new MerchantRecipe(map.swap(r.getResult()), r.getMaxUses());
                n.setIngredients(r.getIngredients());
                n.setVillagerExperience(r.getVillagerExperience());
                n.setExperienceReward(r.hasExperienceReward());
                e.setRecipe(n);
            });
        });
        m.add(RANDOMIZER, "rnd_teleport", "Teleport-Randomizer", Material.ENDER_PEARL, "Regelmäßig landest du an einem zufälligen Ort", c -> {
            Setting r = c.num("radius", "Radius", 500, 10, 10000, 50, " Blöcke");
            c.intervalPlayer(300, 10, 3600, p -> Util.randomTeleport(p, r.get()));
        });
        m.add(RANDOMIZER, "rnd_portal", "Portal-Randomizer", Material.OBSIDIAN, "Nach jedem Portal kommst du irgendwo ganz anders heraus", c -> c.on(PlayerChangedWorldEvent.class, e -> {
            Player p = e.getPlayer();
            if (p.getWorld().getEnvironment() != World.Environment.THE_END && !e.getFrom().getName().equals("challenge_extra")) Util.later(20, () -> { if (c.active(p)) Util.randomTeleport(p, 2000); });
        }));
        m.add(RANDOMIZER, "rnd_xp", "XP-Randomizer", Material.EXPERIENCE_BOTTLE, "Erfahrungskugeln geben zufällig viel oder ziehen Level ab", c -> c.on(PlayerExpChangeEvent.class, e -> {
            if (e.getAmount() <= 0) return;
            if (Util.chance(15)) { e.setAmount(0); e.getPlayer().setLevel(Math.max(0, e.getPlayer().getLevel() - 1)); } else e.setAmount(Util.rnd(0, e.getAmount() * 5));
        }));
        m.add(RANDOMIZER, "rnd_haltbarkeit", "Haltbarkeits-Randomizer", Material.DAMAGED_ANVIL, "Werkzeuge verlieren zufällig viel Haltbarkeit oder reparieren sich", c -> c.on(PlayerItemDamageEvent.class, e -> {
            int max = e.getItem().getType().getMaxDurability();
            if (Util.chance(20)) { e.setCancelled(true); e.getItem().editMeta(Damageable.class, x -> x.setDamage(Math.max(0, x.getDamage() - max / 5))); } else e.setDamage(Util.rnd(0, Math.max(1, max / 15)));
        }));
        m.add(RANDOMIZER, "rnd_ruestung", "Rüstungs-Randomizer", Material.CHAINMAIL_CHESTPLATE, "Deine Rüstung wechselt ständig", c -> c.intervalPlayer(120, 5, 3600, p -> {
            PlayerInventory i = p.getInventory();
            List<Material> all = Pools.items(2);
            i.setHelmet(armor(all, "_HELMET"));
            i.setChestplate(armor(all, "_CHESTPLATE"));
            i.setLeggings(armor(all, "_LEGGINGS"));
            i.setBoots(armor(all, "_BOOTS"));
        }));
        m.add(RANDOMIZER, "rnd_zeit", "Tageszeit-Randomizer", Material.CLOCK, "Uhrzeit und Wetter springen zufällig", c -> c.interval(60, 5, 3600, () -> {
            for (World w : Bukkit.getWorlds()) if (w.getEnvironment() == World.Environment.NORMAL && !w.getName().equals("challenge_extra")) { w.setTime(Util.rnd(0, 23999)); w.setStorm(Util.chance(40)); w.setThundering(Util.chance(20)); }
        }));
        m.add(RANDOMIZER, "rnd_geraeusche", "Geräusch-Randomizer", Material.NOTE_BLOCK, "Ständig ertönen zufällige Geräusche", c -> {
            List<Sound> all = Compat.stream(Registry.SOUNDS).filter(s -> !s.getKey().getKey().startsWith("music")).toList();
            c.intervalPlayer(5, 1, 600, p -> p.playSound(p.getLocation(), Util.pick(all), 1, (float) Util.rnd(0.5, 2)));
        });
        m.add(RANDOMIZER, "rnd_geschosse", "Geschoss-Randomizer", Material.CROSSBOW, "Pfeile werden zu zufälligen Geschossen", c -> c.on(EntityShootBowEvent.class, e -> {
            List<Class<? extends Projectile>> l = List.of(Snowball.class, Egg.class, SmallFireball.class, LargeFireball.class, EnderPearl.class, WitherSkull.class, Trident.class, DragonFireball.class, LlamaSpit.class);
            Projectile p = e.getEntity().launchProjectile(Util.pick(l), e.getProjectile().getVelocity());
            e.setProjectile(p);
        }));
        m.add(RANDOMIZER, "rnd_zucht", "Zucht-Randomizer", Material.WHEAT, "Aus gezüchteten Tieren wird irgendein anderer Mob", c -> c.on(EntityBreedEvent.class, e -> {
            Location l = e.getEntity().getLocation();
            e.setCancelled(true);
            l.getWorld().spawnEntity(l, Util.pick(Pools.spawnable()));
        }));
        m.add(RANDOMIZER, "rnd_advancement", "Advancement-Randomizer", Material.KNOWLEDGE_BOOK, "Jedes Advancement gibt einen zufälligen Stack", c -> c.on(PlayerAdvancementDoneEvent.class, e -> { if (e.getAdvancement().getDisplay() != null) Util.give(e.getPlayer(), Pools.randomItem(2, true)); }));
        m.add(RANDOMIZER, "rnd_spieler", "Platztausch-Randomizer", Material.ENDER_EYE, "Alle Spieler tauschen zufällig ihre Positionen", c -> c.interval(300, 10, 3600, () -> { Actions.swapPlayers(); Util.say("Alle Spieler haben die <gold>Plätze getauscht</gold>."); }));
        m.add(RANDOMIZER, "rnd_chat", "Chat-Randomizer", Material.WRITABLE_BOOK, "Die Wörter in euren Chatnachrichten werden durchgemischt", c -> c.on(AsyncChatEvent.class, e -> {
            List<String> w = new ArrayList<>(List.of(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.message()).split(" ")));
            Collections.shuffle(w);
            e.message(net.kyori.adventure.text.Component.text(String.join(" ", w)));
        }));
        m.add(RANDOMIZER, "rnd_mobausruestung", "Mob-Ausrüstungs-Randomizer", Material.GOLDEN_SWORD, "Mobs tragen zufällige Waffen und Rüstung", c -> c.on(CreatureSpawnEvent.class, e -> {
            var q = e.getEntity().getEquipment();
            if (q == null) return;
            List<Material> all = Pools.items(2);
            if (Util.chance(60)) q.setItemInMainHand(Pools.randomItem(2, false));
            if (Util.chance(40)) q.setHelmet(armor(all, "_HELMET"));
            if (Util.chance(40)) q.setChestplate(armor(all, "_CHESTPLATE"));
            if (Util.chance(40)) q.setBoots(armor(all, "_BOOTS"));
        }));
        m.add(RANDOMIZER, "rnd_leben_mobs", "Mob-Leben-Randomizer", Material.HEART_OF_THE_SEA, "Jeder Mob hat zufällig viel Leben", c -> c.on(CreatureSpawnEvent.class, e -> {
            var a = e.getEntity().getAttribute(Compat.MAX_HEALTH);
            if (a == null) return;
            a.setBaseValue(Util.rnd(1, 100));
            e.getEntity().setHealth(a.getValue());
        }));
        m.add(RANDOMIZER, "rnd_challenge", "Challenge-Roulette", Material.NETHER_STAR, "Regelmäßig geht eine zufällige Challenge an und die vorherige wieder aus", c -> {
            c.interval(300, 15, 7200, () -> {
                Challenge old = m.get(c.state().getString("aktiv", ""));
                List<Challenge> l = m.all().stream().filter(x -> x != c && x != old && !(x instanceof Goal) && !x.category.isRule() && !x.enabled()).toList();
                if (old != null) m.set(old, false);
                if (l.isEmpty()) return;
                Challenge n = Util.pick(l);
                c.state().set("aktiv", n.id);
                m.set(n, true);
                for (Player p : Bukkit.getOnlinePlayers()) Util.title(p, Util.mm("<gold>{0}", n.name()), Util.mm("<gray>{0}", n.desc()), 4);
            });
            c.onDisable(() -> { Challenge old = m.get(c.state().getString("aktiv", "")); if (old != null) { c.state().set("aktiv", null); m.set(old, false); } });
        });
    }

    static ItemStack armor(List<Material> all, String suffix) { return new ItemStack(Util.pick(all.stream().filter(x -> x.name().endsWith(suffix) && !x.name().startsWith("HORSE")).toList())); }

    static void scale(LivingEntity e, double v) {
        var a = e.getAttribute(Compat.SCALE);
        if (a != null) a.setBaseValue(v);
    }
}
