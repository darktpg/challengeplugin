package de.challengeplugin.content;

import de.challengeplugin.core.*;
import de.challengeplugin.menu.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

import static de.challengeplugin.core.Category.INVENTAR;

public final class InventoryChallenges {
    private InventoryChallenges() {}

    public static void register(ChallengeManager m) {
        m.add(INVENTAR, "items_verlieren", "Items verschwinden beim Laufen", Material.LEATHER_BOOTS, "Beim Laufen verlierst du regelmäßig ein zufälliges Item", c -> {
            Setting n = c.num("strecke", "Strecke", 50, 1, 5000, 10, " Blöcke");
            Setting drop = c.choice("wohin", "Das Item", 0, "Verschwindet", "Fällt auf den Boden");
            MoveChallenges.distance(c, n, p -> { ItemStack i = Actions.removeRandom(p); if (i != null && drop.on()) p.getWorld().dropItemNaturally(p.getLocation(), i).setPickupDelay(60); });
        });
        m.add(INVENTAR, "keine_doppelten", "Keine doppelten Items", Material.SHULKER_BOX, "Haben zwei Spieler oder zwei Slots dasselbe Item, gibt es Ärger", c -> {
            Setting where = c.choice("bereich", "Geprüft wird", 0, "Zwischen Spielern", "Im eigenen Inventar", "Beides");
            Setting pen = c.choice("strafe", "Strafe", 0, "Tod", "Items verschwinden");
            c.every(20, () -> {
                Map<Material, Player> owner = new HashMap<>();
                for (Player p : c.players()) {
                    Set<Material> own = new HashSet<>();
                    for (ItemStack i : Util.items(p)) {
                        Material t = i.getType();
                        boolean dup = !own.add(t) && where.get() >= 1;
                        Player o = where.get() == 1 ? null : owner.putIfAbsent(t, p);
                        if (!dup && (o == null || o == p)) continue;
                        Util.say("<red>Doppeltes Item bei {0}:</red> <white>{1}", p.getName(), Component.translatable(t));
                        if (pen.on()) { p.getInventory().remove(t); if (o != null && o != p) o.getInventory().remove(t); }
                        else { if (o != null && o != p) Util.kill(o, "Doppeltes Item"); Util.kill(p, "Doppeltes Item"); }
                        break;
                    }
                }
            });
        });
        m.add(INVENTAR, "item_raten", "Fehlendes Item erraten", Material.SPYGLASS, "Plötzlich fehlt ein Item aus deinem Inventar. Errätst du nicht welches, stirbst du", c -> {
            Setting time = c.num("zeit", "Zeit zum Raten", 20, 5, 300, 5, " s");
            Setting pen = c.choice("strafe", "Strafe", 0, "Tod", "5 Herzen", "Item ist weg");
            Map<UUID, Guess> open = c.map();
            c.onDisable(() -> open.values().forEach(g -> { Util.give(g.player, g.item); g.player.closeInventory(); }));
            c.on(PlayerQuitEvent.class, e -> { Guess g = open.remove(e.getPlayer().getUniqueId()); if (g != null) Util.give(e.getPlayer(), g.item); });
            c.intervalPlayer(300, 20, 3600, p -> {
                if (open.containsKey(p.getUniqueId()) || Util.items(p).size() < 3) return;
                ItemStack i = Actions.removeRandom(p);
                if (i == null) return;
                Guess g = new Guess(p, i, right -> {
                    if (open.remove(p.getUniqueId()) == null) return;
                    p.closeInventory();
                    c.hideBar(p);
                    if (right) { Util.give(p, i); Util.tell(p, "<green>Richtig! Du bekommst es zurück."); Util.sound(p, Sound.ENTITY_PLAYER_LEVELUP, 1); return; }
                    Util.tell(p, "<red>Falsch!</red> Es fehlte: <white>{0}", Component.translatable(i.getType()));
                    if (pen.get() == 0) Util.kill(p, "Das fehlende Item nicht erraten");
                    else if (pen.get() == 1) Util.hurt(p, 10, "Das fehlende Item nicht erraten");
                });
                open.put(p.getUniqueId(), g);
                g.until = Bukkit.getCurrentTick() + time.get() * 20;
                g.open();
                Util.title(p, "<red>Ein Item fehlt!", "Welches?", 2);
            });
            c.every(10, () -> {
                for (Guess g : List.copyOf(open.values())) {
                    int left = g.until - Bukkit.getCurrentTick();
                    if (!c.active(g.player)) continue;
                    if (left <= 0) { g.answer.accept(false); continue; }
                    c.bar(g.player, Util.mm("<red>Welches Item fehlt?</red> <white>{0}s", left / 20), left / (time.get() * 20.0), net.kyori.adventure.bossbar.BossBar.Color.RED);
                    // Das Menü bleibt offen, bis geantwortet wurde oder die Zeit um ist.
                    if (!(g.player.getOpenInventory().getTopInventory().getHolder(false) instanceof Guess)) g.open();
                }
            });
        });
        m.add(INVENTAR, "geteiltes_inventar", "Geteiltes Inventar", Material.CHEST, "Alle Spieler benutzen ein einziges gemeinsames Inventar", c -> {
            ItemStack[][] master = {null};
            Set<UUID> synced = c.set();
            c.onDisable(() -> master[0] = null);
            c.every(1, () -> {
                List<Player> l = c.players();
                synced.retainAll(l.stream().map(Player::getUniqueId).toList());
                for (Player p : l) {
                    if (!synced.contains(p.getUniqueId())) continue;
                    ItemStack[] now = p.getInventory().getContents();
                    if (!Arrays.equals(now, master[0])) { master[0] = copy(now); break; }
                }
                for (Player p : l) {
                    if (master[0] == null) master[0] = copy(p.getInventory().getContents());
                    synced.add(p.getUniqueId());
                    if (!Arrays.equals(p.getInventory().getContents(), master[0])) p.getInventory().setContents(copy(master[0]));
                }
            });
            // Beim Tod würde das gemeinsame Inventar sonst verdoppelt.
            c.on(PlayerDeathEvent.class, e -> { e.setKeepInventory(true); e.getDrops().clear(); });
        });
        m.add(INVENTAR, "slots_gesperrt", "Gesperrte Slots", Material.BARRIER, "Du startest mit wenigen Slots und schaltest weitere frei", c -> {
            Setting start = c.num("start", "Slots zu Beginn", 1, 1, 36, 1, "");
            Setting how = c.choice("frei", "Neuer Slot durch", 0, "Advancement", "XP-Level");
            c.on(PlayerAdvancementDoneEvent.class, e -> { if (how.get() == 0 && e.getAdvancement().getDisplay() != null) c.state().set("plus." + e.getPlayer().getUniqueId(), c.state().getInt("plus." + e.getPlayer().getUniqueId()) + 1); });
            java.util.function.ToIntFunction<Player> slots = p -> {
                String k = "plus." + p.getUniqueId();
                if (how.on() && p.getLevel() > c.state().getInt(k)) c.state().set(k, p.getLevel());
                return Math.min(36, start.get() + c.state().getInt(k));
            };
            lock(c, slots);
        });
        m.add(INVENTAR, "nur_hotbar", "Nur die Hotbar", Material.STICK, "Der Rest deines Inventars ist gesperrt", c -> lock(c, p -> 9));
        m.add(INVENTAR, "schaden_slot", "Schaden sperrt Slots", Material.IRON_BARS, "Jeder Treffer sperrt dauerhaft einen Slot", c -> {
            c.on(EntityDamageEvent.class, EventPriority.MONITOR, e -> { if (e.getEntity() instanceof Player p && c.active(p) && e.getFinalDamage() > 0) { String k = "weg." + p.getUniqueId(); c.state().set(k, c.state().getInt(k) + 1); } });
            lock(c, p -> Math.max(1, 36 - c.state().getInt("weg." + p.getUniqueId())));
        });
        m.add(INVENTAR, "inventar_mischen", "Inventar-Mixer", Material.HOPPER, "Deine Slots werden regelmäßig durchgemischt", c -> c.intervalPlayer(60, 1, 3600, Actions::shuffle));
        m.add(INVENTAR, "inventar_tausch", "Inventartausch", Material.ENDER_CHEST, "Alle Spieler tauschen regelmäßig ihre Inventare", c -> c.interval(300, 10, 3600, () -> {
            List<Player> l = c.players();
            if (l.size() < 2) return;
            Collections.shuffle(l);
            List<ItemStack[]> inv = l.stream().map(p -> p.getInventory().getContents()).toList();
            for (int i = 0; i < l.size(); i++) l.get(i).getInventory().setContents(inv.get((i + 1) % l.size()));
            Util.say("Die Inventare wurden <gold>getauscht</gold>!");
        }));
        m.add(INVENTAR, "kleine_stacks", "Kleine Stacks", Material.PAPER, "Mehr passt nicht in einen Stack, der Rest fällt heraus", c -> {
            Setting max = c.num("max", "Höchstens", 16, 1, 63, 1, "");
            c.everyPlayer(10, p -> { PlayerInventory inv = p.getInventory(); for (int i = 0; i < inv.getSize(); i++) { ItemStack s = inv.getItem(i); if (Util.empty(s) || s.getAmount() <= max.get()) continue; ItemStack rest = s.clone(); rest.setAmount(s.getAmount() - max.get()); s.setAmount(max.get()); inv.setItem(i, s); p.getWorld().dropItem(p.getLocation(), rest).setPickupDelay(200); } });
        });
        m.add(INVENTAR, "schaden_leert", "Schaden leert das Inventar", Material.LAVA_BUCKET, "Jeder Treffer löscht dein komplettes Inventar", c -> Triggers.install(Triggers.get("schaden"), c, () -> 1, p -> p.getInventory().clear()));
        m.add(INVENTAR, "schaden_droppt", "Schaden lässt fallen", Material.DROPPER, "Bei jedem Treffer fällt dir das Item aus der Hand", c -> Triggers.install(Triggers.get("schaden"), c, () -> 1, p -> p.dropItem(true)));
        m.add(INVENTAR, "gewicht", "Schweres Gepäck", Material.ANVIL, "Je voller dein Inventar, desto langsamer bist du", c -> c.everyPlayer(20, p -> {
            double n = 0;
            for (ItemStack i : Util.items(p)) n += (double) i.getAmount() / i.getMaxStackSize();
            c.mod(p, Compat.MOVEMENT_SPEED, -0.08 * Math.min(1, n / 36));
        }));
        m.add(INVENTAR, "zufallsitem", "Regelmäßig ein Item", Material.CHEST_MINECART, "In festen Abständen bekommst du ein zufälliges Item", c -> { Setting full = c.bool("stack", "Ganze Stacks", false); c.intervalPlayer(30, 1, 3600, p -> Util.give(p, Pools.randomItem(2, full.on()))); });
        m.add(INVENTAR, "haltbar", "Items verfaulen", Material.ROTTEN_FLESH, "Regelmäßig verschwindet das Item, das du gerade in der Hand hältst", c -> c.intervalPlayer(60, 2, 3600, p -> { if (!Util.empty(p.getInventory().getItemInMainHand())) { p.getInventory().setItemInMainHand(null); Util.sound(p, Sound.ENTITY_ITEM_BREAK, 0.7f); } }));
        m.add(INVENTAR, "einmal_craften", "Jedes Rezept nur einmal", Material.CRAFTING_TABLE, "Jedes Item darf nur ein einziges Mal gecraftet werden", c -> {
            c.on(CraftItemEvent.class, e -> {
                if (!(e.getWhoClicked() instanceof Player p) || !c.active(p) || Util.empty(e.getCurrentItem())) return;
                List<String> l = c.state().getStringList("liste");
                String k = e.getCurrentItem().getType().name();
                if (l.contains(k)) { e.setCancelled(true); Util.tell(p, "<red>Das wurde schon gecraftet."); return; }
                // Shift-Klick würde mehrere auf einmal herstellen.
                if (e.isShiftClick()) { e.setCancelled(true); Util.tell(p, "<yellow>Bitte ohne Shift craften."); return; }
                l.add(k);
                c.state().set("liste", l);
            });
        });
        m.add(INVENTAR, "ein_item_art", "Jedes Item nur einmal aufheben", Material.ITEM_FRAME, "Von jeder Itemart darfst du nur einmal etwas aufheben", c -> c.on(EntityPickupItemEvent.class, e -> {
            if (!(e.getEntity() instanceof Player p) || !c.active(p)) return;
            String k = "l." + p.getUniqueId(), t = e.getItem().getItemStack().getType().name();
            List<String> l = c.state().getStringList(k);
            if (l.contains(t)) { e.setCancelled(true); return; }
            l.add(t);
            c.state().set(k, l);
        }));
        m.add(INVENTAR, "heisse_kartoffel", "Heiße Kartoffel", Material.BAKED_POTATO, "Einer hat die Kartoffel. Schlage jemanden, um sie loszuwerden, bevor sie explodiert", c -> {
            Setting time = c.num("zeit", "Zeit bis zur Explosion", 60, 10, 600, 5, " s");
            c.on(org.bukkit.event.entity.EntityDamageByEntityEvent.class, e -> { if (e.getDamager() instanceof Player a && e.getEntity() instanceof Player b && a.getUniqueId().toString().equals(c.state().getString("hat")) && c.active(b)) { c.state().set("hat", b.getUniqueId().toString()); Util.say("<gold>{0}</gold> hat jetzt die heiße Kartoffel!", b.getName()); } });
            c.every(20, () -> {
                List<Player> l = c.players();
                if (l.isEmpty()) return;
                Player p = l.stream().filter(x -> x.getUniqueId().toString().equals(c.state().getString("hat"))).findFirst().orElse(null);
                int left = c.state().getInt("rest") - 1;
                if (p == null) { p = Util.pick(l); c.state().set("hat", p.getUniqueId().toString()); left = time.get(); Util.say("<gold>{0}</gold> hat jetzt die heiße Kartoffel!", p.getName()); }
                for (Player x : l) c.bar(x, Util.mm("<gold>Heiße Kartoffel:</gold> <white>{0} <red>{1}s", p.getName(), left), (double) left / time.get(), net.kyori.adventure.bossbar.BossBar.Color.RED);
                c.state().set("rest", left);
                if (left > 0) return;
                c.state().set("hat", null);
                p.getWorld().createExplosion(p.getLocation(), 2, false, false);
                Util.kill(p, "Die heiße Kartoffel ist explodiert");
            });
        });
        m.add(INVENTAR, "items_kosten_xp", "Items kosten XP", Material.EXPERIENCE_BOTTLE, "Jedes aufgehobene oder gecraftete Item kostet Erfahrung. Ohne XP gibt es nichts", c -> {
            Setting cost = c.num("kosten", "Kosten", 1, 1, 100, 1, " XP");
            java.util.function.Predicate<Player> pay = p -> {
                int have = Compat.xp(p);
                if (have < cost.get()) { p.sendActionBar(Util.mm("<red>Nicht genug XP!")); return false; }
                Compat.setXp(p, have - cost.get());
                return true;
            };
            c.on(EntityPickupItemEvent.class, e -> { if (e.getEntity() instanceof Player p && c.active(p) && !pay.test(p)) e.setCancelled(true); });
            c.on(CraftItemEvent.class, e -> { if (e.getWhoClicked() instanceof Player p && c.active(p) && !pay.test(p)) e.setCancelled(true); });
        });
    }

    private static ItemStack[] copy(ItemStack[] a) { return Arrays.stream(a).map(i -> i == null ? null : i.clone()).toArray(ItemStack[]::new); }

    /** Belegt gesperrte Slots mit einer Scheibe, die sich weder bewegen noch behalten lässt. */
    private static void lock(Challenge c, java.util.function.ToIntFunction<Player> open) {
        NamespacedKey key = new NamespacedKey(c.plugin, "sperre");
        java.util.function.Predicate<ItemStack> is = i -> !Util.empty(i) && i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
        c.everyPlayer(10, p -> {
            PlayerInventory inv = p.getInventory();
            int n = open.applyAsInt(p);
            for (int i = 0; i < 36; i++) {
                ItemStack s = inv.getItem(i);
                if (i < n) { if (is.test(s)) inv.setItem(i, null); continue; }
                if (is.test(s)) { if (s.getAmount() != 1) s.setAmount(1); continue; }
                if (!Util.empty(s)) p.getWorld().dropItem(p.getLocation(), s).setPickupDelay(60);
                ItemStack b = Menu.item(Material.RED_STAINED_GLASS_PANE, Util.mm("<red>Gesperrt"));
                b.editMeta(x -> {
                    x.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
                    Compat.maxStack(x, 1);
                });
                inv.setItem(i, b);
            }
        });
        c.always(InventoryClickEvent.class, e -> { if (is.test(e.getCurrentItem()) || is.test(e.getCursor()) || e.getHotbarButton() >= 0 && is.test(e.getWhoClicked().getInventory().getItem(e.getHotbarButton()))) e.setCancelled(true); });
        c.always(PlayerDropItemEvent.class, e -> { if (is.test(e.getItemDrop().getItemStack())) e.setCancelled(true); });
        c.always(PlayerSwapHandItemsEvent.class, e -> { if (is.test(e.getMainHandItem()) || is.test(e.getOffHandItem())) e.setCancelled(true); });
        c.always(org.bukkit.event.block.BlockPlaceEvent.class, e -> { if (is.test(e.getItemInHand())) e.setCancelled(true); });
        c.always(PlayerDeathEvent.class, e -> { e.getDrops().removeIf(is); });
        Runnable clean = () -> Bukkit.getOnlinePlayers().forEach(p -> { for (int i = 0; i < 36; i++) if (is.test(p.getInventory().getItem(i))) p.getInventory().setItem(i, null); });
        c.onDisable(clean);
        c.onReset(clean);
    }

    /** Neun Vorschläge, einer davon ist das fehlende Item. */
    private static final class Guess extends Menu {
        final ItemStack item;
        final java.util.function.Consumer<Boolean> answer;
        final List<Material> options = new ArrayList<>();
        int until;

        Guess(Player p, ItemStack item, java.util.function.Consumer<Boolean> answer) {
            super(p, 3, Util.mm("<red>Welches Item fehlt?"));
            this.item = item;
            this.answer = answer;
            options.add(item.getType());
            while (options.size() < 9) { Material x = Util.pick(Pools.items(1)); if (!options.contains(x)) options.add(x); }
            Collections.shuffle(options);
        }

        @Override protected void draw() {
            for (int i = 0; i < 9; i++) { Material x = options.get(i); set(9 + i, new ItemStack(x), k -> answer.accept(x == item.getType())); }
        }
    }
}
