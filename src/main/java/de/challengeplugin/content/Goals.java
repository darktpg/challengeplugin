package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.*;
import de.challengeplugin.core.Goal.Entry;
import de.challengeplugin.core.Goal.Group;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.raid.RaidFinishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class Goals {
    private static final String ALL = "alle";
    private static ChallengeManager m;

    private Goals() {}

    private static ChallengePlugin pl() { return ChallengePlugin.get(); }

    public static void register(ChallengeManager manager) {
        m = manager;
        kills();
        points();
        races();
        collections();

        Goal last = new Goal(Group.SONSTIGE, "ziel_letzter", "Last Man Standing", Material.IRON_SWORD, "Wer stirbt, ist raus. Der letzte lebende Spieler oder das letzte Team gewinnt");
        last.deathEnds = false;
        last.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> {
            Player p = e.getPlayer();
            var out = new ArrayList<>(last.state().getStringList("raus"));
            if (out.contains(p.getUniqueId().toString())) return;
            out.add(p.getUniqueId().toString());
            last.state().set("raus", out);
            Util.say("<red>{0}</red> ist ausgeschieden.", p.getName());
            Set<String> alive = new HashSet<>();
            for (Player o : Bukkit.getOnlinePlayers()) if (!out.contains(o.getUniqueId().toString()) && o.getGameMode() != GameMode.SPECTATOR) alive.add(pl().teams.unit(o));
            // Allein gespielt endet die Runde mit dem eigenen Tod.
            if (alive.size() == 1 && Bukkit.getOnlinePlayers().size() > 1) Util.later(1, () -> last.win(pl().teams.name(alive.iterator().next())));
            else if (alive.isEmpty()) Util.later(1, () -> pl().game.lose(Lang.t("Niemand hat überlebt")));
        });
        last.always(PlayerRespawnEvent.class, e -> {
            if (last.state().getStringList("raus").contains(e.getPlayer().getUniqueId().toString())) Util.later(2, () -> { if (last.enabled()) pl().game.spectate(e.getPlayer()); });
        });
        last.entries = () -> Bukkit.getOnlinePlayers().stream().map(p -> new Entry(Material.PLAYER_HEAD, Component.text(p.getName()),
                last.state().getStringList("raus").contains(p.getUniqueId().toString()) ? List.of(Util.mm("<red>Ausgeschieden")) : List.<Component>of(), false)).toList();
        m.register(last);

        Goal survive = new Goal(Group.SONSTIGE, "ziel_ueberleben", "Überleben", Material.SHIELD, "Halte die eingestellte Zeit durch, ohne zu sterben");
        Setting time = survive.num("dauer", "Dauer", 60, 5, 1440, 5, " min");
        survive.duration = time::get;
        survive.timeUp = () -> survive.win(null);
        m.register(survive);

        m.register(new Goal(Group.SONSTIGE, "ziel_keins", "Kein Ziel", Material.STRUCTURE_VOID, "Endlos spielen; nur der Tod beendet die Runde"));
    }

    // ---- Entity töten ----

    private static void kills() {
        kill("ziel_enderdrache", "Enderdrache", Material.DRAGON_EGG, "ENDER_DRAGON");
        kill("ziel_wither", "Wither", Material.NETHER_STAR, "WITHER");
        kill("ziel_warden", "Warden", Material.ECHO_SHARD, "WARDEN");
        kill("ziel_elderguardian", "Elder Guardian", Material.PRISMARINE_SHARD, "ELDER_GUARDIAN");
        kill("ziel_eisengolem", "Eisengolem", Material.IRON_BLOCK, "IRON_GOLEM");
        kill("ziel_schneegolem", "Schneegolem", Material.CARVED_PUMPKIN, "SNOW_GOLEM");
        collect(Group.TOETEN, "ziel_bosse", "Alle Bosse", Material.WITHER_SKELETON_SKULL, "Enderdrache, Wither, Warden und Elder Guardian", false,
                () -> List.of("ENDER_DRAGON", "WITHER", "WARDEN", "ELDER_GUARDIAN"), Goals::mob, Goals::onKill);
        collect(Group.TOETEN, "ziel_monster", "Alle Monster töten", Material.ZOMBIE_HEAD, "Töte jede Monsterart mindestens einmal", false,
                () -> mobNames(Pools.monsters()), Goals::mob, Goals::onKill);
        collect(Group.TOETEN, "ziel_tiere", "Alle Tiere töten", Material.BEEF, "Töte jede Tierart mindestens einmal, auch im Wasser und im Nether", false,
                () -> mobNames(Pools.animals()), Goals::mob, Goals::onKill);
        collect(Group.TOETEN, "ziel_mobs", "Alle Mobs töten", Material.CREEPER_HEAD, "Töte jede Mobart mindestens einmal", false,
                () -> mobNames(Pools.mobs(2)), Goals::mob, Goals::onKill);
    }

    private static List<String> mobNames(List<EntityType> l) { return l.stream().map(Pools::name).toList(); }

    private static List<String> names(List<? extends Enum<?>> l) { return l.stream().map(Enum::name).toList(); }

    private static Entry mob(String k) {
        EntityType t = Pools.mob(k);
        return new Entry(Targets.mobIcon(t), Component.translatable(t), List.of(), false, "mob/" + k);
    }

    private static Entry item(String k) { return new Entry(Material.valueOf(k), Component.translatable(Material.valueOf(k)), List.of(), false); }

    private static void onKill(Goal g, BiConsumer<Player, String> hit) {
        g.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> {
            Player p = e.getEntity().getKiller();
            // Drache und Wither sterben oft ohne direkten Spielertreffer: dann zählt der nächste Spieler.
            if (p == null && (e.getEntityType() == EntityType.ENDER_DRAGON || e.getEntityType() == EntityType.WITHER))
                p = Util.players().stream().filter(x -> x.getWorld() == e.getEntity().getWorld()).min(Comparator.comparingDouble(x -> x.getLocation().distanceSquared(e.getEntity().getLocation()))).orElse(null);
            if (p != null && g.active(p)) hit.accept(p, Pools.name(e.getEntityType()));
        });
    }

    private static void kill(String id, String name, Material icon, String type) {
        collect(Group.TOETEN, id, name, icon, "Besiege diesen Gegner", false, () -> List.of(type), Goals::mob, Goals::onKill).options = null;
    }

    // ---- Listen abarbeiten (Alle Items, Alle Mobs, Rennen ...) ----

    /**
     * @param race true: jeder sammelt für sich und der Schnellste gewinnt; false: alle gemeinsam (umstellbar)
     */
    private static Goal collect(Group group, String id, String name, Material icon, String desc, boolean race, Supplier<List<String>> keys,
                                Function<String, Entry> entry, BiConsumer<Goal, BiConsumer<Player, String>> source) {
        Goal g = new Goal(group, id, name, icon, desc);
        Setting mode = g.choice("wertung", "Wertung", race ? 1 : 0, "Alle gemeinsam", "Jeder gegen jeden");
        Setting order = g.choice("reihenfolge", "Modus", 0, "Freie Wahl: Reihenfolge egal", "Vorgegeben: eins nach dem anderen");
        Progress done = new Progress(g);
        Map<String, List<String>> listCache = g.map();
        Supplier<List<String>> full = () -> listCache.computeIfAbsent("l", k -> {
            // Die Liste wird pro Runde eingefroren, damit gesperrte Items sie nicht mitten im Spiel verändern.
            List<String> saved = g.state().getStringList("liste");
            if (!saved.isEmpty()) return saved;
            List<String> l = new ArrayList<>(keys.get());
            if (l.size() > 1) Collections.shuffle(l);
            g.state().set("liste", l);
            return l;
        });
        // Abgewählte Einträge bleiben in der Liste und werden nur ausgeblendet: so lassen sie sich mitten im Spiel zurückholen.
        Set<?>[] seen = {null};
        Supplier<List<String>> all = () -> {
            if (seen[0] != g.without()) {
                seen[0] = g.without();
                listCache.remove("ohne");
            }
            List<String> l = listCache.get("ohne");
            if (l == null) listCache.put("ohne", l = full.get().stream().filter(k -> !g.without().contains(k)).toList());
            return l;
        };
        java.util.function.ToIntFunction<String> count = u -> (int) all.get().stream().filter(done.of(u)::contains).count();
        g.options = () -> full.get().stream().sorted().map(k -> new Challenge.Option(k, entry.apply(k))).toList();
        Function<Player, String> unit = p -> mode.on() ? pl().teams.unit(p) : ALL;
        Function<String, String> current = u -> all.get().stream().filter(k -> !done.of(u).contains(k)).findFirst().orElse(null);
        g.deathEnds = !race;
        // Wer den Eintrag gerade geschafft hat; bei gemeinsamer Wertung steht sonst kein Name dabei.
        Player[] by = {null};
        BiConsumer<String, String> complete = (u, key) -> {
            if (!done.add(u, key)) return;
            int n = count.applyAsInt(u), size = all.get().size();
            Component who = u.equals(ALL) ? null : pl().teams.name(u);
            if (size > 1) pl().stats.event(RoundStats.Kind.GESCHAFFT, entry.apply(key).name(), entry.apply(key).image(), who == null && by[0] != null ? Component.text(by[0].getName()) : who, u);
            if (size > 1) Util.say(who == null ? Util.mm("<green>✔ <white>{0} <gray>({1}/{2})", entry.apply(key).name(), n, size)
                    : Util.mm("<green>✔ {0}<gray>: <white>{1} <gray>({2}/{3})", who, entry.apply(key).name(), n, size));
            if (n >= size) g.win(who);
        };
        BiConsumer<Player, String> hit = (p, key) -> {
            String u = unit.apply(p);
            if (done.of(u).contains(key) || !all.get().contains(key)) return;
            if (order.on() && !key.equals(current.apply(u))) return;
            by[0] = p;
            complete.accept(u, key);
            by[0] = null;
            for (Player x : Bukkit.getOnlinePlayers()) if (unit.apply(x).equals(u)) Util.sound(x, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.4f);
        };
        source.accept(g, hit);
        g.everyPlayer(20, p -> {
            String u = unit.apply(p);
            int n = count.applyAsInt(u), size = all.get().size();
            // Wer den letzten offenen Eintrag abwählt, hat das Ziel damit erreicht.
            if (size > 0 && n >= size) {
                g.win(u.equals(ALL) ? null : pl().teams.name(u));
                return;
            }
            if (size == 0 || full.get().size() <= 1) return;
            String cur = order.on() ? current.apply(u) : null;
            Component text = cur == null ? Util.mm("<gold>{0}</gold> <gray>{1}/{2}", g.name(), n, size) : Util.mm("<gold>{0}</gold> <gray>({1}/{2})", entry.apply(cur).name(), n, size);
            g.bar(p, text, (double) n / size, BossBar.Color.GREEN);
        });
        g.skip = () -> {
            Set<String> units = new HashSet<>();
            for (Player p : Util.players()) units.add(unit.apply(p));
            for (String u : units) {
                String k = current.apply(u);
                if (k != null) {
                    Util.say("Übersprungen: <yellow>{0}", entry.apply(k).name());
                    complete.accept(u, k);
                }
            }
        };
        g.entries = () -> {
            Set<String> cur = new HashSet<>();
            if (order.on()) for (Player p : Bukkit.getOnlinePlayers()) { String k = current.apply(unit.apply(p)); if (k != null) cur.add(k); }
            Map<String, List<Component>> who = new HashMap<>();
            for (String u : done.units()) for (String k : done.of(u))
                who.computeIfAbsent(k, x -> new ArrayList<>()).add(u.equals(ALL) ? Util.mm("Alle gemeinsam") : pl().teams.name(u));
            return all.get().stream().sorted(Comparator.comparing((String k) -> !cur.contains(k)).thenComparing(who::containsKey)).map(k -> {
                Entry e = entry.apply(k);
                return e.with(who.getOrDefault(k, List.of()), cur.contains(k));
            }).toList();
        };
        g.units = () -> {
            if (!mode.on()) return List.of(ALL);
            Set<String> l = new LinkedHashSet<>(done.units());
            for (Player p : Bukkit.getOnlinePlayers()) l.add(pl().teams.unit(p));
            return l;
        };
        g.view = u -> {
            String unitKey = mode.on() ? u : ALL;
            Set<String> d = done.of(unitKey);
            List<String> open = all.get().stream().filter(k -> !d.contains(k)).limit(41).toList();
            int n = count.applyAsInt(unitKey);
            boolean fixed = order.on();
            List<Entry> grid = all.get().size() > 120 ? List.of() : all.get().stream().map(k -> entry.apply(k).with(d.contains(k) ? List.of(Component.empty()) : List.of(), false)).toList();
            return new Goal.View(n, all.get().size(), n, -1, fixed && !open.isEmpty() ? entry.apply(open.get(0)) : null, fixed,
                    last(d.stream().filter(all.get()::contains).toList(), 24).stream().map(entry).toList(), open.stream().skip(fixed ? 1 : 0).limit(40).map(entry).toList(), grid);
        };
        return m.register(g);
    }

    /** Die letzten n Einträge, neueste zuerst. */
    static List<String> last(Collection<String> c, int n) {
        List<String> l = new ArrayList<>(c);
        return Compat.reversed(l.subList(Math.max(0, l.size() - n), l.size()));
    }

    private static void possess(Goal g, BiConsumer<Player, String> hit) {
        g.everyPlayer(10, p -> { for (ItemStack i : Util.items(p)) hit.accept(p, i.getType().name()); });
    }

    private static List<String> matching(String regex) { return names(Pools.items(2).stream().filter(x -> x.name().matches(regex)).toList()); }

    private static void itemGoal(Group group, String id, String name, Material icon, String desc, boolean race, Supplier<List<String>> keys) {
        collect(group, id, name, icon, desc, race, keys, Goals::item, Goals::possess);
    }

    private static void collections() {
        itemGoal(Group.SAMMELN, "ziel_alle_items", "Alle Items", Material.BUNDLE, "Jedes im Survival erhältliche Item einmal besitzen", false, () -> names(Pools.items(2)));
        itemGoal(Group.SAMMELN, "ziel_viele_items", "Alle einfachen Items", Material.CHEST, "Wie Alle Items, aber ohne Nether, Ende und seltene Funde", false, () -> names(Pools.items(0)));
        itemGoal(Group.SAMMELN, "ziel_alle_erze", "Alle Erze", Material.DIAMOND_ORE, "Jeden Erzblock mit Behutsamkeit sammeln", false, () -> matching(".*_ORE|ANCIENT_DEBRIS"));
        itemGoal(Group.SAMMELN, "ziel_alle_scheiben", "Alle Schallplatten", Material.MUSIC_DISC_CAT, "Jede Schallplatte finden", false, () -> matching("MUSIC_DISC_.*"));
        itemGoal(Group.SAMMELN, "ziel_alle_vorlagen", "Alle Schmiedevorlagen", Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, "Jede Rüstungsbesatz-Vorlage finden", false, () -> matching(".*SMITHING_TEMPLATE"));
        collect(Group.SAMMELN, "ziel_alle_bloecke", "Alle Blöcke platzieren", Material.BRICKS, "Jeden platzierbaren Block einmal setzen", false,
                () -> names(Pools.items(2).stream().filter(x -> x.isBlock() && x.isSolid()).toList()), Goals::item,
                (g, hit) -> g.on(BlockPlaceEvent.class, EventPriority.MONITOR, e -> { if (g.active(e.getPlayer())) hit.accept(e.getPlayer(), e.getItemInHand().getType().name()); }));
        collect(Group.SAMMELN, "ziel_alles_essen", "Alles essen", Material.GOLDEN_CARROT, "Jedes Nahrungsmittel einmal essen", false,
                () -> names(Pools.foods()), Goals::item,
                (g, hit) -> g.on(PlayerItemConsumeEvent.class, EventPriority.MONITOR, e -> hit.accept(e.getPlayer(), e.getItem().getType().name())));
        collect(Group.SAMMELN, "ziel_alle_biome", "Alle Biome", Material.CHERRY_SAPLING, "Jedes Biom einmal betreten", false,
                () -> Pools.biomes(2).stream().map(Biome::getKey).map(NamespacedKey::toString).toList(), k -> new Entry(Material.FILLED_MAP, Targets.biomeName(k), List.of(), false),
                (g, hit) -> g.everyPlayer(20, p -> hit.accept(p, p.getLocation().getBlock().getBiome().getKey().toString())));
        collect(Group.SAMMELN, "ziel_alle_advancements", "Alle Advancements", Material.KNOWLEDGE_BOOK, "Jedes Advancement abschließen", false,
                () -> Pools.advancements(2).stream().map(a -> a.getKey().toString()).toList(),
                k -> { var t = new Targets.Target(Targets.Type.ADVANCEMENT, k); return new Entry(t.icon(), t.name(), List.of(), false); },
                (g, hit) -> g.on(PlayerAdvancementDoneEvent.class, e -> hit.accept(e.getPlayer(), e.getAdvancement().getKey().toString())));
        Goal deaths = collect(Group.SAMMELN, "ziel_alle_tode", "Alle Todesarten", Material.SKELETON_SKULL, "Sterbt auf jede dieser Arten - der Tod beendet hier nichts", false,
                () -> DEATHS.keySet().stream().map(Enum::name).toList(), Goals::death, Goals::onDeath);
        deaths.deathEnds = false;
        collect(Group.SAMMELN, "ziel_alle_effekte", "Alle Effekte", Material.BREWING_STAND, "Jeden Trankeffekt einmal haben", false,
                () -> Pools.effects().stream().map(x -> x.getKey().getKey()).filter(k -> !Set.of("luck", "unluck").contains(k)).toList(),
                k -> new Entry(Material.POTION, Component.translatable("effect.minecraft." + k), List.of(), false),
                (g, hit) -> g.everyPlayer(10, p -> { for (PotionEffect x : p.getActivePotionEffects()) hit.accept(p, x.getType().getKey().getKey()); }));
        List<String> breed = List.of("COW", "PIG", "SHEEP", "CHICKEN", "RABBIT", "HORSE", "DONKEY", "WOLF", "CAT", "FOX", "BEE", "GOAT", "TURTLE", "LLAMA", "PANDA", "OCELOT", "MOOSHROOM",
                "HOGLIN", "STRIDER", "AXOLOTL", "FROG", "CAMEL", "SNIFFER", "ARMADILLO", "NAUTILUS");
        collect(Group.SAMMELN, "ziel_zuechten", "Alle Tiere züchten", Material.WHEAT, "Jede Tierart einmal vermehren", false,
                () -> breed.stream().filter(n -> Pools.mob(n) != null).toList(), Goals::mob,
                (g, hit) -> g.on(EntityBreedEvent.class, EventPriority.MONITOR, e -> { if (e.getBreeder() instanceof Player p && g.active(p)) hit.accept(p, Pools.name(e.getEntityType())); }));
    }

    static final Map<EntityDamageEvent.DamageCause, String> DEATHS = new LinkedHashMap<>();

    static {
        DEATHS.put(EntityDamageEvent.DamageCause.FALL, "Fallschaden");
        DEATHS.put(EntityDamageEvent.DamageCause.DROWNING, "Ertrinken");
        DEATHS.put(EntityDamageEvent.DamageCause.LAVA, "Lava");
        DEATHS.put(EntityDamageEvent.DamageCause.FIRE, "Feuer");
        DEATHS.put(EntityDamageEvent.DamageCause.FIRE_TICK, "Verbrennen");
        DEATHS.put(EntityDamageEvent.DamageCause.HOT_FLOOR, "Magmablock");
        DEATHS.put(EntityDamageEvent.DamageCause.SUFFOCATION, "Ersticken");
        DEATHS.put(EntityDamageEvent.DamageCause.CONTACT, "Kaktus oder Beeren");
        DEATHS.put(EntityDamageEvent.DamageCause.ENTITY_ATTACK, "Nahkampf");
        DEATHS.put(EntityDamageEvent.DamageCause.PROJECTILE, "Geschoss");
        DEATHS.put(EntityDamageEvent.DamageCause.ENTITY_EXPLOSION, "Creeper oder TNT");
        DEATHS.put(EntityDamageEvent.DamageCause.BLOCK_EXPLOSION, "Bett- oder Ankerexplosion");
        DEATHS.put(EntityDamageEvent.DamageCause.FALLING_BLOCK, "Fallender Block");
        DEATHS.put(EntityDamageEvent.DamageCause.FREEZE, "Erfrieren");
        DEATHS.put(EntityDamageEvent.DamageCause.MAGIC, "Magie");
        DEATHS.put(EntityDamageEvent.DamageCause.WITHER, "Wither-Effekt");
        DEATHS.put(EntityDamageEvent.DamageCause.LIGHTNING, "Blitz");
        DEATHS.put(EntityDamageEvent.DamageCause.VOID, "Leere");
        DEATHS.put(EntityDamageEvent.DamageCause.FLY_INTO_WALL, "Elytra gegen Wand");
        DEATHS.put(EntityDamageEvent.DamageCause.THORNS, "Dornen");
    }

    public static Map<EntityDamageEvent.DamageCause, String> deathNames() { return DEATHS; }

    private static Entry death(String k) { return new Entry(Material.BONE, Util.mm(DEATHS.get(EntityDamageEvent.DamageCause.valueOf(k))), List.of(), false); }

    private static void onDeath(Goal g, BiConsumer<Player, String> hit) {
        g.on(PlayerDeathEvent.class, EventPriority.MONITOR, e -> { if (e.getPlayer().getLastDamageCause() != null) hit.accept(e.getPlayer(), e.getPlayer().getLastDamageCause().getCause().name()); });
    }

    // ---- Schnellste Zeit ----

    private static void single(String id, String name, Material icon, String desc, BiConsumer<Goal, java.util.function.Consumer<Player>> source) {
        collect(Group.SCHNELL, id, name, icon, desc, true, () -> List.of("ziel"), k -> new Entry(icon, Util.mm(name), List.of(), false), (g, hit) -> source.accept(g, p -> hit.accept(p, "ziel"))).options = null;
    }

    private static void check(String id, String name, Material icon, String desc, java.util.function.Predicate<Player> done) {
        single(id, name, icon, desc, (g, win) -> g.everyPlayer(10, p -> { if (done.test(p)) win.accept(p); }));
    }

    private static boolean has(Player p, Material x) { return Util.items(p).stream().anyMatch(i -> i.getType() == x); }

    private static void races() {
        check("ziel_elytra", "Elytra finden", Material.ELYTRA, "Wer zuerst eine Elytra besitzt, gewinnt", p -> has(p, Material.ELYTRA));
        single("ziel_kuchen", "Kuchen essen", Material.CAKE, "Wer zuerst ein Stück Kuchen isst, gewinnt", (g, win) -> g.on(PlayerInteractEvent.class, e -> {
            if (e.getClickedBlock() == null || !e.getAction().isRightClick() || !e.getClickedBlock().getType().name().endsWith("CAKE")) return;
            int before = e.getPlayer().getStatistic(Statistic.CAKE_SLICES_EATEN);
            Util.later(1, () -> { if (e.getPlayer().getStatistic(Statistic.CAKE_SLICES_EATEN) > before && g.active(e.getPlayer())) win.accept(e.getPlayer()); });
        }));
        single("ziel_raid", "Raid gewinnen", Material.TOTEM_OF_UNDYING, "Wer zuerst einen Überfall abwehrt, gewinnt", (g, win) -> g.on(RaidFinishEvent.class, e -> e.getWinners().stream().filter(g::active).findFirst().ifPresent(win)));
        check("ziel_ende", "Das Ende betreten", Material.ENDER_EYE, "Wer zuerst im Ende steht, gewinnt", p -> p.getWorld().getEnvironment() == World.Environment.THE_END);
        check("ziel_nether", "Den Nether betreten", Material.NETHERRACK, "Wer zuerst im Nether steht, gewinnt", p -> p.getWorld().getEnvironment() == World.Environment.NETHER);
        check("ziel_beacon", "Beacon besitzen", Material.BEACON, "Wer zuerst einen Beacon besitzt, gewinnt", p -> has(p, Material.BEACON));
        check("ziel_netherit", "Netherit-Barren", Material.NETHERITE_INGOT, "Wer zuerst einen Netherit-Barren besitzt, gewinnt", p -> has(p, Material.NETHERITE_INGOT));
        check("ziel_diamantblock", "Diamantblock", Material.DIAMOND_BLOCK, "Wer zuerst einen Diamantblock besitzt, gewinnt", p -> has(p, Material.DIAMOND_BLOCK));
        check("ziel_goldapfel", "Verzauberter Goldapfel", Material.ENCHANTED_GOLDEN_APPLE, "Wer zuerst einen verzauberten Goldapfel findet, gewinnt", p -> has(p, Material.ENCHANTED_GOLDEN_APPLE));
        check("ziel_schnueffler", "Schnüffler-Ei finden", Material.SNIFFER_EGG, "Wer zuerst ein Schnüffler-Ei besitzt, gewinnt", p -> has(p, Material.SNIFFER_EGG));
        check("ziel_totem", "Totem finden", Material.TOTEM_OF_UNDYING, "Wer zuerst ein Totem der Unsterblichkeit besitzt, gewinnt", p -> has(p, Material.TOTEM_OF_UNDYING));
        check("ziel_herzdesmeeres", "Herz des Meeres finden", Material.HEART_OF_THE_SEA, "Wer zuerst ein Herz des Meeres besitzt, gewinnt", p -> has(p, Material.HEART_OF_THE_SEA));
        check("ziel_drachenei", "Drachenei besitzen", Material.DRAGON_EGG, "Wer zuerst das Drachenei im Inventar hat, gewinnt", p -> has(p, Material.DRAGON_EGG));
        check("ziel_level50", "Level 50", Material.EXPERIENCE_BOTTLE, "Wer zuerst Level 50 erreicht, gewinnt", p -> p.getLevel() >= 50);
        check("ziel_vollnetherit", "Volle Netherit-Rüstung", Material.NETHERITE_CHESTPLATE, "Wer zuerst eine komplette Netherit-Rüstung trägt, gewinnt",
                p -> Arrays.stream(p.getInventory().getArmorContents()).allMatch(i -> !Util.empty(i) && i.getType().name().startsWith("NETHERITE_")));
        check("ziel_himmel", "Bis zur Bauhöhe", Material.SCAFFOLDING, "Wer zuerst die Bauhöhe der Welt erreicht, gewinnt", p -> p.getLocation().getY() >= p.getWorld().getMaxHeight() - 1);
        check("ziel_10km", "10 Kilometer entfernt", Material.COMPASS, "Wer zuerst 10.000 Blöcke vom Spawn weg ist, gewinnt",
                p -> p.getWorld() == pl().worlds.spawn().getWorld() && Math.hypot(p.getLocation().getX() - pl().worlds.spawn().getX(), p.getLocation().getZ() - pl().worlds.spawn().getZ()) >= 10_000);
        single("ziel_heilung", "Dorfbewohner heilen", Material.GOLDEN_APPLE, "Wer zuerst einen Zombie-Dorfbewohner heilt, gewinnt", (g, win) -> g.on(PlayerAdvancementDoneEvent.class,
                e -> { if (e.getAdvancement().getKey().getKey().equals("story/cure_zombie_villager")) win.accept(e.getPlayer()); }));
        itemGoal(Group.SCHNELL, "ziel_wolle", "Alle Wollfarben", Material.MAGENTA_WOOL, "Alle 16 Farben Wolle sammeln", true, () -> matching(".*_WOOL"));
        itemGoal(Group.SCHNELL, "ziel_blumen", "Alle Blumen", Material.POPPY, "Jede kleine Blume pflücken", true,
                () -> matching("DANDELION|POPPY|BLUE_ORCHID|ALLIUM|AZURE_BLUET|.*_TULIP|OXEYE_DAISY|CORNFLOWER|LILY_OF_THE_VALLEY|SUNFLOWER|LILAC|ROSE_BUSH|PEONY"));
        itemGoal(Group.SCHNELL, "ziel_setzlinge", "Alle Setzlinge", Material.OAK_SAPLING, "Jeden Setzling besitzen", true, () -> matching(".*_SAPLING|MANGROVE_PROPAGULE"));
        itemGoal(Group.SCHNELL, "ziel_holz", "Alle Holzarten", Material.OAK_LOG, "Von jeder Holzart einen Stamm besitzen", true, () -> matching("(?!STRIPPED).*_LOG|CRIMSON_STEM|WARPED_STEM"));
        itemGoal(Group.SCHNELL, "ziel_werkzeuge", "Alle Spitzhacken", Material.GOLDEN_PICKAXE, "Jede Spitzhacke besitzen", true, () -> matching(".*_PICKAXE"));
        itemGoal(Group.SCHNELL, "ziel_mineralien", "Alle Mineralblöcke", Material.EMERALD_BLOCK, "Kohle-, Eisen-, Gold-, Redstone-, Lapis-, Smaragd-, Diamant- und Kupferblock", true,
                () -> matching("(COAL|IRON|GOLD|REDSTONE|LAPIS|EMERALD|DIAMOND|COPPER)_BLOCK"));
    }

    // ---- Punkte sammeln ----

    private static void points(String id, String name, Material icon, String desc, BiConsumer<Goal, BiConsumer<Player, Integer>> source) {
        Goal g = new Goal(Group.PUNKTE, id, name, icon, desc);
        Setting time = g.num("dauer", "Dauer", 60, 5, 1440, 5, " min");
        g.duration = time::get;
        g.deathEnds = false;
        source.accept(g, (p, n) -> {
            String k = "punkte." + pl().teams.unit(p);
            g.state().set(k, g.state().getInt(k) + n);
        });
        score(g, () -> {
            Map<String, Integer> r = new HashMap<>();
            var s = g.state().getConfigurationSection("punkte");
            if (s != null) for (String u : s.getKeys(false)) r.put(u, s.getInt(u));
            return r;
        });
        m.register(g);
    }

    /** Punkte für jede neue Art, z. B. verschiedene Items. */
    private static void unique(String id, String name, Material icon, String desc, BiConsumer<Goal, BiConsumer<Player, String>> source) {
        Goal g = new Goal(Group.PUNKTE, id, name, icon, desc);
        Setting time = g.num("dauer", "Dauer", 60, 5, 1440, 5, " min");
        g.duration = time::get;
        g.deathEnds = false;
        Progress done = new Progress(g);
        source.accept(g, (p, key) -> { if (done.add(pl().teams.unit(p), key)) Util.sound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.5f); });
        score(g, () -> {
            Map<String, Integer> r = new HashMap<>();
            for (String u : done.units()) r.put(u, done.of(u).size());
            return r;
        });
        m.register(g);
    }

    /** Rangliste, Anzeige und Auswertung nach Ablauf der Zeit. */
    static void score(Goal g, Supplier<Map<String, Integer>> points) {
        g.entries = () -> ranking(points.get()).stream().map(e -> new Entry(Material.PLAYER_HEAD, pl().teams.name(e.getKey()), List.of(Util.mm("<gold>{0} Punkte", e.getValue())), false)).toList();
        g.timeUp = () -> announce(g, points.get());
        g.units = () -> {
            Set<String> l = new LinkedHashSet<>(points.get().keySet());
            for (Player p : Bukkit.getOnlinePlayers()) l.add(pl().teams.unit(p));
            return l;
        };
        g.view = u -> {
            int n = points.get().getOrDefault(u, 0);
            return new Goal.View(n, 0, n, -1, null, false, List.of(), List.of(), List.of());
        };
        if (g.status == null) {
            g.status = p -> Util.mm("<gold>{0} Punkte", points.get().getOrDefault(pl().teams.unit(p), 0));
            g.everyPlayer(20, p -> g.bar(p, Util.mm("<gold>{0}</gold> <gray>· {1} Punkte", g.name(), points.get().getOrDefault(pl().teams.unit(p), 0)), 1, BossBar.Color.YELLOW));
        }
    }

    static List<Map.Entry<String, Integer>> ranking(Map<String, Integer> points) {
        return points.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).toList();
    }

    static void announce(Goal g, Map<String, Integer> points) {
        List<Map.Entry<String, Integer>> r = ranking(points);
        if (r.isEmpty()) {
            pl().game.lose(Lang.t("Niemand hat Punkte gesammelt"));
            return;
        }
        for (int i = r.size() - 1; i >= 0; i--) {
            int points0 = r.get(i).getValue();
            // Gleichstand teilt sich den Platz.
            int place = 1 + (int) r.stream().filter(e -> e.getValue() > points0).count();
            Util.say(Util.mm("<yellow>{0}.</yellow> {1} <gray>· <gold>{2} Punkte", place, pl().teams.name(r.get(i).getKey()), points0));
        }
        int best = r.get(0).getValue();
        List<Component> winners = r.stream().filter(e -> e.getValue() == best).map(e -> pl().teams.name(e.getKey())).toList();
        g.win(Component.join(net.kyori.adventure.text.JoinConfiguration.separator(Component.text(" & ")), winners));
        Util.say("Alle Ergebnisse: <gold><click:run_command:'/goal'>/goal</click>");
    }

    private static void points() {
        unique("ziel_p_items", "Meiste verschiedene Items", Material.BUNDLE, "Jedes neue Item zählt einen Punkt", (g, add) -> g.everyPlayer(10, p -> { for (ItemStack i : Util.items(p)) add.accept(p, i.getType().name()); }));
        points("ziel_p_bloecke", "Meiste abgebaute Blöcke", Material.IRON_PICKAXE, "Jeder abgebaute Block zählt einen Punkt",
                (g, add) -> g.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> { if (g.active(e.getPlayer())) add.accept(e.getPlayer(), 1); }));
        unique("ziel_p_blockarten", "Meiste Blockarten abgebaut", Material.MOSSY_COBBLESTONE, "Jede neue Blockart zählt einen Punkt",
                (g, add) -> g.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> { if (g.active(e.getPlayer())) add.accept(e.getPlayer(), e.getBlock().getType().name()); }));
        // Selbst gesetzte Erze zählen nicht, sonst wäre Behutsamkeit eine Punktequelle.
        points("ziel_p_erze", "Meiste Erze", Material.DIAMOND_ORE, "Jedes natürlich vorkommende Erz zählt einen Punkt", (g, add) -> {
            Set<Location> own = g.set();
            g.on(BlockPlaceEvent.class, EventPriority.MONITOR, e -> { if (ore(e.getBlock().getType())) own.add(e.getBlock().getLocation()); });
            g.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> { if (ore(e.getBlock().getType()) && !own.remove(e.getBlock().getLocation()) && g.active(e.getPlayer())) add.accept(e.getPlayer(), 1); });
        });
        // Es zählt der Höchststand, damit Wegwerfen und Aufheben nichts bringt.
        unique("ziel_p_smaragde", "Meiste Smaragde", Material.EMERALD, "Der höchste Smaragd-Bestand im Inventar zählt (Blöcke zählen neunfach)", (g, add) -> g.everyPlayer(20, p -> {
            int n = 0;
            for (ItemStack i : Util.items(p)) n += i.getType() == Material.EMERALD ? i.getAmount() : i.getType() == Material.EMERALD_BLOCK ? i.getAmount() * 9 : 0;
            for (int i = 1; i <= Math.min(n, 5000); i++) add.accept(p, String.valueOf(i));
        }));
        points("ziel_p_xp", "Meiste XP", Material.EXPERIENCE_BOTTLE, "Jeder eingesammelte Erfahrungspunkt zählt", (g, add) -> g.on(PlayerExpChangeEvent.class, e -> { if (e.getAmount() > 0) add.accept(e.getPlayer(), e.getAmount()); }));
        points("ziel_p_essen", "Meistes Essen", Material.COOKED_BEEF, "Jedes gegessene Nahrungsmittel zählt einen Punkt",
                (g, add) -> g.on(PlayerItemConsumeEvent.class, EventPriority.MONITOR, e -> { if (e.getItem().getType().isEdible()) add.accept(e.getPlayer(), 1); }));
        unique("ziel_p_tode", "Meiste Todesarten", Material.SKELETON_SKULL, "Jede neue Todesart zählt einen Punkt", Goals::onDeath);
        points("ziel_p_mobs", "Meiste Mobs getötet", Material.DIAMOND_SWORD, "Jeder getötete Mob zählt einen Punkt", (g, add) -> g.on(EntityDeathEvent.class, EventPriority.MONITOR, e -> {
            Player p = e.getEntity().getKiller();
            if (p != null && !(e.getEntity() instanceof Player) && g.active(p)) add.accept(p, 1);
        }));
        unique("ziel_p_mobarten", "Meiste Mobarten getötet", Material.CREEPER_HEAD, "Jede neue Mobart zählt einen Punkt", Goals::onKill);
        points("ziel_p_strecke", "Weiteste Strecke", Material.LEATHER_BOOTS, "Jeder gelaufene Block zählt einen Punkt", (g, add) -> g.onStep(e -> {
            if (e.getFrom().getBlockX() != e.getTo().getBlockX() || e.getFrom().getBlockZ() != e.getTo().getBlockZ()) add.accept(e.getPlayer(), 1);
        }));
        unique("ziel_p_advancements", "Meiste Advancements", Material.KNOWLEDGE_BOOK, "Jedes neue Advancement zählt einen Punkt", (g, add) -> g.on(PlayerAdvancementDoneEvent.class, e -> {
            if (e.getAdvancement().getDisplay() != null) add.accept(e.getPlayer(), e.getAdvancement().getKey().toString());
        }));
        unique("ziel_p_biome", "Meiste Biome", Material.CHERRY_SAPLING, "Jedes neue Biom zählt einen Punkt", (g, add) -> g.everyPlayer(20, p -> add.accept(p, p.getLocation().getBlock().getBiome().getKey().toString())));
        points("ziel_p_schaden", "Meister ausgeteilter Schaden", Material.NETHERITE_AXE, "Jedes halbe Herz Schaden an Mobs zählt einen Punkt", (g, add) -> g.on(EntityDamageByEntityEvent.class, EventPriority.MONITOR, e -> {
            if (e.getDamager() instanceof Player p && g.active(p) && !(e.getEntity() instanceof Player)) add.accept(p, (int) e.getFinalDamage());
        }));
        points("ziel_p_springen", "Meiste Sprünge", Material.RABBIT_FOOT, "Jeder Sprung zählt einen Punkt", (g, add) -> g.on(com.destroystokyo.paper.event.player.PlayerJumpEvent.class, e -> add.accept(e.getPlayer(), 1)));
        points("ziel_p_zucht", "Meiste gezüchtete Tiere", Material.WHEAT, "Jedes gezüchtete Jungtier zählt einen Punkt", (g, add) -> g.on(EntityBreedEvent.class, EventPriority.MONITOR, e -> { if (e.getBreeder() instanceof Player p && g.active(p)) add.accept(p, 1); }));
    }

    private static boolean ore(Material x) { return x.name().endsWith("_ORE") || x == Material.ANCIENT_DEBRIS; }
}
