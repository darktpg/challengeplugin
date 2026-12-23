package de.challengeplugin.content;

import de.challengeplugin.core.*;
import de.challengeplugin.menu.ChatInput;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

import static de.challengeplugin.core.Category.SONSTIGE;

public final class MiscChallenges {
    private MiscChallenges() {}

    /** Frage mit allen akzeptierten Antworten. */
    private record Question(String text, String... answers) {}

    private static final List<Question> QUIZ = List.of(
            new Question("Wie viele Obsidian braucht ein Netherportal mindestens?", "10", "zehn", "ten"),
            new Question("Wie viele Augen braucht ein leeres Endportal?", "12", "zwölf", "zwoelf", "twelve"),
            new Question("Welcher Mob hat Angst vor Katzen und explodiert?", "creeper"),
            new Question("Wie viele Diamanten braucht eine komplette Diamantrüstung?", "24", "vierundzwanzig", "twenty four"),
            new Question("Wie viele Herzen hat der Enderdrache?", "100", "hundert", "hundred"),
            new Question("Welche Farbe hat ein seltenes Axolotl?", "blau", "blue"),
            new Question("Wie viele Slots hat eine Doppelkiste?", "54", "vierundfünfzig", "vierundfuenfzig", "fifty four"),
            new Question("Wie viele Barren ergeben einen Eisenblock?", "9", "neun", "nine"),
            new Question("Welches Item lässt dich im Nether nicht verbrennen, wenn du es trinkst: Trank der ...?", "feuerresistenz", "fire resistance"),
            new Question("Was droppt ein Enderman?", "enderperle", "enderperlen", "ender pearl", "ender pearls"),
            new Question("Womit zähmt man einen Wolf?", "knochen", "bone", "bones"),
            new Question("Wie viele Minuten dauert ein ganzer Minecraft-Tag?", "20", "zwanzig", "twenty"),
            new Question("Wie viele Netherit-Schrotte braucht ein Netherit-Barren?", "4", "vier", "four"),
            new Question("Welcher Block zieht Blitze an?", "blitzableiter", "lightning rod"),
            new Question("Auf welche Höhe ist die Bauhöhe in der Oberwelt begrenzt?", "320", "319"),
            new Question("Welches Tier frisst Gras und liefert Wolle?", "schaf", "sheep"),
            new Question("Wie viele Holzbretter ergibt ein Stamm?", "4", "vier", "four"),
            new Question("Welches Item verhindert den Tod, wenn man es hält?", "totem", "totem der unsterblichkeit", "totem of undying"),
            new Question("Wie viele Wither-Skelettschädel braucht der Wither?", "3", "drei", "three"),
            new Question("Welche Dimension hat kein Wetter und eine Bedrock-Decke?", "nether"),
            new Question("Wie viele Bücher braucht ein Zaubertisch für Level 30?", "15", "fünfzehn", "fuenfzehn", "fifteen"),
            new Question("Welcher Boss lebt im tiefen Dunkel?", "warden", "wächter", "waechter"));

    public static void register(ChallengeManager m) {
        m.add(SONSTIGE, "kein_essen", "Kein Essen", Material.ROTTEN_FLESH, "Du darfst überhaupt nichts essen", c -> {
            Setting kill = c.choice("strafe", "Beim Essen", 0, "Geht nicht", "Tod");
            c.on(PlayerItemConsumeEvent.class, e -> { if (!e.getItem().getType().isEdible()) return; e.setCancelled(true); if (kill.on()) Util.kill(e.getPlayer(), "Etwas gegessen"); });
            c.on(PlayerInteractEvent.class, e -> { if (e.getAction().isRightClick() && e.getClickedBlock() != null && e.getClickedBlock().getType().name().endsWith("CAKE")) e.setCancelled(true); });
        });
        m.add(SONSTIGE, "essen_einmal", "Jedes Essen nur einmal", Material.APPLE, "Jedes Nahrungsmittel darfst du nur ein einziges Mal essen", c -> c.on(PlayerItemConsumeEvent.class, e -> {
            if (!e.getItem().getType().isEdible()) return;
            String k = "l." + e.getPlayer().getUniqueId(), t = e.getItem().getType().name();
            List<String> l = c.state().getStringList(k);
            if (l.contains(t)) { e.setCancelled(true); Util.tell(e.getPlayer(), "<red>Das hast du schon gegessen."); return; }
            l.add(t);
            c.state().set(k, l);
        }));
        m.add(SONSTIGE, "eine_haltbarkeit", "Eine Haltbarkeit", Material.WOODEN_PICKAXE, "Jedes Werkzeug zerbricht nach einer Benutzung", c -> c.everyPlayer(10, p -> {
            for (ItemStack i : Util.items(p)) if (i.getType().getMaxDurability() > 1 && i.getItemMeta() instanceof Damageable d && d.getDamage() < i.getType().getMaxDurability() - 1) i.editMeta(Damageable.class, x -> { x.setUnbreakable(false); x.setDamage(i.getType().getMaxDurability() - 1); });
        }));
        m.add(SONSTIGE, "null_herzen", "Null Herzen", Material.WITHER_ROSE, "Du hast kein normales Leben, nur gelbe Absorptionsherzen. Sind sie weg, stirbst du", c -> {
            Setting n = c.num("herzen", "Gelbe Herzen", 10, 1, 40, 1, "");
            Map<UUID, Boolean> given = c.map();
            // Minecraft erlaubt nicht weniger als ein halbes Herz. Es zählt hier nicht: ohne Absorption ist sofort Schluss.
            c.everyPlayer(2, p -> {
                c.mod(p, Compat.MAX_HEALTH, -19);
                c.mod(p, Compat.MAX_ABSORPTION, n.get() * 2);
                if (given.putIfAbsent(p.getUniqueId(), true) == null) p.setAbsorptionAmount(n.get() * 2);
                else if (p.getAbsorptionAmount() <= 0) { given.remove(p.getUniqueId()); Util.kill(p, "Keine Herzen mehr"); }
            });
            c.always(PlayerRespawnEvent.class, e -> given.remove(e.getPlayer().getUniqueId()));
            c.onDisable(() -> Bukkit.getOnlinePlayers().forEach(p -> p.setAbsorptionAmount(0)));
        });
        m.add(SONSTIGE, "volle_herzen_tot", "Volle Herzen sind tödlich", Material.GLISTERING_MELON_SLICE, "Du startest mit halbem Leben. Sind alle Herzen voll, stirbst du", c -> {
            Set<UUID> ready = c.set();
            c.everyPlayer(5, p -> {
                double max = Compat.maxHealth(p);
                if (ready.add(p.getUniqueId())) { p.setHealth(Math.max(1, max / 2)); return; }
                if (p.getHealth() >= max) Util.kill(p, "Alle Herzen voll");
            });
            c.always(PlayerRespawnEvent.class, e -> ready.remove(e.getPlayer().getUniqueId()));
        });
        m.add(SONSTIGE, "gleiche_herzen_tot", "Gleiche Herzen sind tödlich", Material.POPPY, "Haben zwei Spieler gleich viele Herzen, sterben beide", c -> {
            Setting grace = c.num("schonfrist", "Schonfrist nach Start und Respawn", 15, 3, 120, 1, " s");
            // Durch die normale Heilung landen alle irgendwann bei vollen Herzen; ohne diese Ausnahme wäre die Runde nicht zu gewinnen.
            Setting full = c.bool("voll", "Auch volle Herzen zählen (dann ohne natürliche Heilung)", false);
            c.on(EntityRegainHealthEvent.class, e -> { if (full.on() && e.getEntity() instanceof Player && (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED || e.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN)) e.setCancelled(true); });
            Map<UUID, Integer> safe = c.map();
            c.every(20, () -> {
                Map<Integer, Player> seen = new HashMap<>();
                List<Player> all = c.players();
                for (Player p : all) {
                    Integer left = safe.get(p.getUniqueId());
                    if (left == null) {
                        safe.put(p.getUniqueId(), grace.get());
                        if (!full.on()) continue;
                        // Alle starten mit vollem Leben, also gleich: jedem einen freien Wert geben.
                        Set<Integer> used = new HashSet<>();
                        for (Player o : all) if (o != p) used.add((int) Math.ceil(o.getHealth()));
                        for (int h = (int) Compat.maxHealth(p); h > 0; h--) if (!used.contains(h)) { p.setHealth(h); break; }
                        continue;
                    }
                    if (left > 0) { safe.put(p.getUniqueId(), left - 1); continue; }
                    if (!full.on() && p.getHealth() >= Compat.maxHealth(p)) continue;
                    Player o = seen.putIfAbsent((int) Math.ceil(p.getHealth()), p);
                    if (o == null) continue;
                    Util.kill(o, Lang.t("Gleich viele Herzen wie {0}", p.getName()));
                    Util.kill(p, Lang.t("Gleich viele Herzen wie {0}", o.getName()));
                }
            });
            c.always(PlayerRespawnEvent.class, e -> safe.remove(e.getPlayer().getUniqueId()));
        });
        m.add(SONSTIGE, "quiz", "Quizfragen", Material.WRITABLE_BOOK, "Immer wieder eine Minecraft-Frage. Wer nicht rechtzeitig richtig antwortet, stirbt", c -> ask(c, 300, 30, () -> Util.pick(QUIZ)));
        m.add(SONSTIGE, "mathe", "Matheaufgaben", Material.COMPARATOR, "Löse die Rechenaufgabe im Chat, bevor die Zeit abläuft", c -> {
            Setting lvl = c.choice("stufe", "Schwierigkeit", 0, "Leicht", "Mittel", "Schwer");
            ask(c, 240, 25, () -> {
                int f = new int[]{10, 40, 120}[lvl.get()], a = Util.rnd(2, f), b = Util.rnd(2, f);
                return switch (Util.rnd(0, 2)) { case 0 -> new Question(a + " + " + b, "" + (a + b)); case 1 -> new Question(a + b + " - " + b, "" + a); default -> new Question(a + " × " + (b % 12 + 2), "" + a * (b % 12 + 2)); };
            });
        });
        m.add(SONSTIGE, "tippen", "Schnelltippen", Material.FEATHER, "Tippe das angezeigte Wort fehlerfrei in den Chat", c -> {
            List<String> w = List.of("Enderdrache", "Redstonefackel", "Verzauberungstisch", "Netheritbarren", "Schmiedetisch", "Zuckerrohr", "Goldener Apfel", "Dorfbewohner", "Spitzhacke", "Leuchtstein", "Schwarzstein", "Shulkerkiste");
            ask(c, 240, 15, () -> { String s = Util.pick(w); return new Question(Lang.t("Tippe: {0}", s), s.toLowerCase()); });
        });
        m.add(SONSTIGE, "kein_xp", "Keine XP", Material.EXPERIENCE_BOTTLE, "Erfahrung einzusammeln ist verboten", c -> { Setting kill = c.choice("strafe", "Beim Einsammeln", 0, "Bringt nichts", "Tod"); c.on(PlayerExpChangeEvent.class, e -> { if (e.getAmount() <= 0) return; e.setAmount(0); if (kill.on()) Util.kill(e.getPlayer(), "XP eingesammelt"); }); });
        m.add(SONSTIGE, "vampir", "Vampir", Material.REDSTONE, "In der Sonne verbrennst du, dafür heilt dich jeder Kill. Normale Heilung gibt es nicht", c -> {
            Setting heal = c.num("heilung", "Heilung pro Kill", 4, 1, 20, 1, " halbe Herzen");
            Triggers.install(Triggers.get("sonne"), c, () -> 1, p -> p.setFireTicks(40));
            Triggers.install(Triggers.get("toeten"), c, () -> 1, p -> Compat.heal(p, heal.get()));
            c.on(EntityRegainHealthEvent.class, e -> { if (e.getEntity() instanceof Player && (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED || e.getRegainReason() == EntityRegainHealthEvent.RegainReason.EATING)) e.setCancelled(true); });
            c.everyPlayer(100, p -> p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 400, 0, true, false)));
        });
        m.add(SONSTIGE, "nur_nahkampf_hand", "Nur mit der Faust", Material.BONE, "Waffen und Werkzeuge machen keinen Schaden, nur die leere Hand", c -> c.on(EntityDamageByEntityEvent.class, e -> { if (e.getDamager() instanceof Player p && c.active(p) && !Util.empty(p.getInventory().getItemInMainHand())) e.setCancelled(true); }));
        m.add(SONSTIGE, "riese", "Du bist ein Riese", Material.IRON_CHESTPLATE, "Du bist gewaltig groß", c -> { Compat.need(Compat.SCALE); Setting s = c.num("groesse", "Größe", 5, 2, 16, 1, "×"); c.everyPlayer(20, p -> { c.mod(p, Compat.SCALE, s.get() - 1); c.mod(p, Compat.STEP_HEIGHT, s.get() * 0.4); c.mod(p, Compat.BLOCK_RANGE, s.get()); }); });
        m.add(SONSTIGE, "zwerg", "Du bist ein Zwerg", Material.BROWN_MUSHROOM, "Du bist winzig klein", c -> { Compat.need(Compat.SCALE); Setting s = c.num("groesse", "Größe", 20, 7, 90, 5, " %"); c.everyPlayer(20, p -> c.mod(p, Compat.SCALE, s.get() / 100.0 - 1)); });
        m.add(SONSTIGE, "mond", "Mondgravitation", Material.END_STONE, "Du springst hoch und fällst langsam", c -> { Compat.need(Compat.GRAVITY); c.everyPlayer(20, p -> { c.mod(p, Compat.GRAVITY, -0.065); c.mod(p, Compat.SAFE_FALL_DISTANCE, 12); }); });
        m.add(SONSTIGE, "kurze_arme", "Kurze Arme", Material.ARMOR_STAND, "Du erreichst nur Blöcke und Mobs direkt vor dir", c -> { Compat.need(Compat.BLOCK_RANGE); c.everyPlayer(20, p -> { c.mod(p, Compat.BLOCK_RANGE, -2.5); c.mod(p, Compat.ENTITY_RANGE, -1.2); }); });
        auftrag(m, "auftrag_item", "Item-Aufträge", Material.WRITTEN_BOOK, "Freiwillige Aufträge: Bring das Item und du bekommst eine Belohnung", Targets.Type.ITEM);
        auftrag(m, "auftrag_mob", "Mob-Aufträge", Material.IRON_SWORD, "Freiwillige Aufträge: Töte den Mob und du bekommst eine Belohnung", Targets.Type.MOB);
        m.add(SONSTIGE, "blockzahl", "Begrenzte Blöcke", Material.STONE_PICKAXE, "Ihr dürft insgesamt nur eine bestimmte Zahl Blöcke abbauen. Advancements geben neue", c -> {
            Setting start = c.num("start", "Blöcke zu Beginn", 200, 1, 10000, 50, ""), plus = c.num("plus", "Bonus pro Advancement", 50, 0, 1000, 10, "");
            java.util.function.IntSupplier left = () -> start.get() + c.state().getInt("plus") - c.state().getInt("weg");
            c.on(org.bukkit.event.block.BlockBreakEvent.class, e -> { if (!c.active(e.getPlayer())) return; if (left.getAsInt() <= 0) { e.setCancelled(true); Util.sound(e.getPlayer(), Sound.BLOCK_ANVIL_LAND, 1.5f); } else c.state().set("weg", c.state().getInt("weg") + 1); });
            c.on(PlayerAdvancementDoneEvent.class, e -> { if (e.getAdvancement().getDisplay() != null) c.state().set("plus", c.state().getInt("plus") + plus.get()); });
            c.everyPlayer(20, p -> c.bar(p, Util.mm("<gold>Noch <white>{0}</white> Blöcke", left.getAsInt()), 1, BossBar.Color.YELLOW));
        });
    }

    private static void auftrag(ChallengeManager m, String id, String name, Material icon, String desc, Targets.Type type) {
        m.add(SONSTIGE, id, name, icon, desc, c -> {
            Setting time = c.num("zeit", "Zeit pro Auftrag", 600, 30, 7200, 30, " s"), n = c.num("belohnung", "Belohnung", 1, 1, 10, 1, " Stacks");
            Setting diff = c.choice("stufe", "Schwierigkeit", 0, "Leicht", "Mittel", "Alles");
            c.options = () -> Targets.options(diff.get(), type);
            java.util.function.Consumer<Player> done = p -> {
                var t = Targets.Target.parse(c.state().getString("a"));
                if (type == Targets.Type.ITEM) p.getInventory().removeItem(new ItemStack(Material.valueOf(t.key())));
                c.state().set("a", null);
                for (int i = 0; i < n.get(); i++) Util.give(p, Pools.randomItem(2, true));
                Util.say("<green>✔ {0}</green> hat den Auftrag erfüllt: <white>{1}", p.getName(), t.name());
            };
            Targets.listen(c, (p, got) -> { String s = c.state().getString("a"); if (s != null && Targets.matches(Targets.Target.parse(s), got)) done.accept(p); });
            c.every(20, () -> {
                int left = c.state().getInt("rest") - 1;
                if (c.state().getString("a") == null || left <= 0) { c.state().set("a", Targets.random(new Targets.Type[]{type}, diff.get(), new Random(), de.challengeplugin.ChallengePlugin.get().worlds.spawn(), c.without()).toString()); left = time.get(); Util.say(Util.mm("Neuer Auftrag - {0}", Targets.Target.parse(c.state().getString("a")).task())); }
                c.state().set("rest", left);
                var t = Targets.Target.parse(c.state().getString("a"));
                for (Player p : c.players()) { if (Targets.met(t, p)) { done.accept(p); return; } c.bar(p, Util.mm("<gold>Auftrag</gold> <dark_gray>|</dark_gray> {0} <gray>· {1}", t.task(), Util.time(left)), (double) left / time.get(), BossBar.Color.PURPLE); }
            });
        });
    }


    private static void ask(Challenge c, int every, int seconds, java.util.function.Supplier<Question> source) {
        Setting time = c.num("zeit", "Zeit zum Antworten", seconds, 5, 300, 5, " s");
        Setting pen = c.choice("strafe", "Bei falscher Antwort", 0, "Tod", "5 Herzen");
        Map<UUID, Integer> until = c.map();
        Question[] q = {null};
        c.onDisable(() -> Bukkit.getOnlinePlayers().forEach(ChatInput::cancel));
        c.interval(every, 20, 7200, () -> {
            if (!until.isEmpty()) return;
            q[0] = source.get();
            for (Player p : c.players()) {
                until.put(p.getUniqueId(), Bukkit.getCurrentTick() + time.get() * 20);
                Util.title(p, Util.mm("<gold>Frage!"), Util.mm("<white>{0}", Lang.t(q[0].text)), 4);
                Util.tell(p, "<gold>{0}</gold> <gray>(Antwort in den Chat)", Lang.t(q[0].text));
                Util.sound(p, Sound.BLOCK_NOTE_BLOCK_BELL, 1);
                ChatInput.listen(p, s -> {
                    if (!until.containsKey(p.getUniqueId())) return true;
                    if (!List.of(q[0].answers).contains(s.toLowerCase().trim())) { Util.tell(p, "<red>Leider falsch, versuch es weiter!"); return false; }
                    until.remove(p.getUniqueId());
                    c.hideBar(p);
                    Util.say("<green>✔ {0}</green> hat richtig geantwortet.", p.getName());
                    Util.sound(p, Sound.ENTITY_PLAYER_LEVELUP, 1);
                    return true;
                });
            }
        });
        c.every(5, () -> {
            for (UUID id : List.copyOf(until.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p == null) { until.remove(id); continue; }
                if (!c.active(p)) { until.remove(id); ChatInput.cancel(p); c.hideBar(p); continue; }
                int left = until.get(id) - Bukkit.getCurrentTick();
                c.bar(p, Util.mm("<gold>{0}</gold> <gray>· {1}s", Lang.t(q[0].text), Math.max(0, left / 20)), left / (time.get() * 20.0), BossBar.Color.RED);
                if (left > 0) continue;
                until.remove(id);
                ChatInput.cancel(p);
                c.hideBar(p);
                Util.tell(p, "Richtig wäre gewesen: <gold>{0}", q[0].answers[0]);
                if (pen.on()) Util.hurt(p, 10, "Falsche Antwort");
                else Util.kill(p, "Falsche Antwort");
            }
        });
    }
}
