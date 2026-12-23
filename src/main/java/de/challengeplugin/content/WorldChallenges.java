package de.challengeplugin.content;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.core.*;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.*;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.util.Vector;

import java.util.*;

import static de.challengeplugin.core.Category.WELT;

public final class WorldChallenges {
    private WorldChallenges() {}

    /** Oberster fester Block einer Säule; im Nether von der Spielerhöhe aus, damit nicht die Decke gemeint ist. */
    static Block top(World w, int x, int z, int py) {
        if (w.getEnvironment() != World.Environment.NETHER) return w.getHighestBlockAt(x, z);
        for (int y = Math.min(py + 12, 126); y > w.getMinHeight(); y--) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) return b;
        }
        return w.getBlockAt(x, w.getMinHeight(), z);
    }

    static void set(Block b, Material m) { if (!Util.protectedBlock(b.getType())) b.setType(m, false); }

    private static void around(Player p, int r, java.util.function.Consumer<Chunk> f) {
        World w = p.getWorld();
        int cx = p.getLocation().getBlockX() >> 4, cz = p.getLocation().getBlockZ() >> 4;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (w.isChunkLoaded(cx + x, cz + z)) f.accept(w.getChunkAt(cx + x, cz + z));
    }

    /** Löscht eine Säule Schicht für Schicht, ohne geschützte Blöcke. */
    private static void clearColumn(World w, int x, int z, int from) {
        for (int y = from; y >= w.getMinHeight(); y--) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) set(b, Material.AIR);
        }
    }

    public static void register(ChallengeManager m) {
        m.add(WELT, "bedrock_waende", "Bedrock-Wände", Material.BEDROCK, "Hinter dir wächst überall, wo du warst, eine Wand aus Bedrock von ganz unten bis ganz oben", c -> {
            Setting delay = c.num("verzoegerung", "Verzögerung", 3, 1, 60, 1, " s");
            c.onStep(e -> {
                Block f = e.getFrom().getBlock();
                if (f.getX() == e.getTo().getBlockX() && f.getZ() == e.getTo().getBlockZ()) return;
                World w = f.getWorld();
                int x = f.getX(), z = f.getZ();
                Util.later(delay.get() * 20, () -> { if (c.enabled()) c.plugin.queue.add(c, () -> {
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) return true;
                    // Wer gerade in der Säule steht, wird nicht eingemauert.
                    for (Player p : w.getPlayers()) if (p.getGameMode() != GameMode.SPECTATOR && p.getBoundingBox().overlaps(new Vector(x, p.getLocation().getY() - 1, z), new Vector(x + 1, p.getLocation().getY() + 3, z + 1))) return false;
                    for (int y = w.getMinHeight(); y < w.getMaxHeight(); y++) set(w.getBlockAt(x, y, z), Material.BEDROCK);
                    return true;
                }); });
            });
        });
        tide(m, "tsunami_wasser", "Wasser-Tsunami", Material.WATER_BUCKET, "Der Wasserspiegel steigt immer weiter - baue dich hoch oder lerne schwimmen", Material.WATER, 30);
        tide(m, "tsunami_lava", "Lava-Tsunami", Material.LAVA_BUCKET, "Die Lava steigt aus der Tiefe immer weiter nach oben", Material.LAVA, 60);
        m.add(WELT, "decke", "Sinkende Decke", Material.IRON_BLOCK, "Eine Bedrock-Decke senkt sich langsam auf euch herab", c -> {
            Setting start = c.num("start", "Starthöhe", 160, 80, 319, 10, "");
            Setting speed = c.num("tempo", "Sekunden pro Block", 60, 2, 600, 5, " s");
            Map<String, Integer> filled = c.map();
            c.every(() -> speed.get() * 20, () -> c.state().set("ab", c.state().getInt("ab") + 1));
            c.every(20, () -> {
                int level = start.get() - c.state().getInt("ab");
                for (Player p : c.players()) {
                    c.bar(p, Util.mm("<gray>Decke auf Höhe <white>{0}", level), 1, BossBar.Color.WHITE);
                    if (p.getWorld().getEnvironment() != World.Environment.NORMAL || level < p.getWorld().getMinHeight()) continue;
                    around(p, 5, ch -> {
                        String k = ch.getWorld().getName() + ch.getChunkKey();
                        if (Objects.equals(filled.put(k, level), level)) return;
                        c.plugin.queue.add(c, () -> {
                            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) set(ch.getBlock(x, level, z), Material.BEDROCK);
                            return true;
                        });
                    });
                }
            });
        });
        m.add(WELT, "amboss_regen", "Amboss-Regen", Material.ANVIL, "Es regnet Ambosse auf jeden Spieler", c -> {
            Setting n = c.num("menge", "Ambosse pro Welle", 6, 1, 60, 1, "");
            Setting r = c.num("radius", "Radius", 6, 0, 30, 1, " Blöcke");
            Setting stay = c.bool("liegen", "Ambosse bleiben liegen", false);
            Set<UUID> own = c.set();
            c.intervalPlayer(4, 1, 600, p -> {
                for (int i = 0; i < n.get(); i++) {
                    Location l = p.getLocation().add(Util.rnd(-r.get(), r.get()), Util.rnd(12, 22), Util.rnd(-r.get(), r.get()));
                    if (l.getBlock().getType().isAir()) own.add(Actions.anvil(l.toCenterLocation()).getUniqueId());
                }
            });
            c.on(EntityChangeBlockEvent.class, e -> {
                if (!own.remove(e.getEntity().getUniqueId()) || stay.on()) return;
                e.setCancelled(true);
                e.getEntity().remove();
            });
        });
        m.add(WELT, "chunk_zerfall", "Zerbröselnde Chunks", Material.GRAVEL, "Der Chunk, in dem du stehst, zerfällt von oben nach unten", c -> {
            Setting speed = c.num("tempo", "Blöcke pro Sekunde", 40, 1, 400, 5, "");
            Setting r = c.num("radius", "Umkreis", 0, 0, 3, 1, " Chunks");
            c.everyPlayer(2, p -> around(p, r.get(), ch -> {
                int n = speed.get() / 10 + (Util.chance(speed.get() % 10 * 10) ? 1 : 0);
                for (int i = 0; i < n; i++) set(top(ch.getWorld(), ch.getX() * 16 + Util.rnd(0, 15), ch.getZ() * 16 + Util.rnd(0, 15), p.getLocation().getBlockY()), Material.AIR);
            }));
        });
        m.add(WELT, "chunk_loeschen", "Verschwindende Chunks", Material.STRUCTURE_VOID, "In deiner Nähe verschwindet immer wieder ein kompletter Chunk", c -> c.intervalPlayer(30, 3, 600, p -> {
            List<Chunk> l = new ArrayList<>();
            around(p, 2, l::add);
            l.remove(p.getChunk());
            if (l.isEmpty()) return;
            Chunk ch = Util.pick(l);
            int[] i = {0};
            c.plugin.queue.add(c, () -> {
                clearColumn(ch.getWorld(), ch.getX() * 16 + i[0] % 16, ch.getZ() * 16 + i[0] / 16, ch.getWorld().getMaxHeight() - 1);
                return ++i[0] >= 256;
            });
        }));
        m.add(WELT, "chunk_flach", "Chunk-Flattener", Material.IRON_SHOVEL, "Jeder Chunk, den du betrittst, wird oberhalb deiner Füße komplett eingeebnet", c -> {
            Set<String> done = c.set();
            c.everyPlayer(10, p -> {
                Chunk ch = p.getChunk();
                if (!p.isOnGround() || !done.add(ch.getWorld().getName() + ch.getChunkKey())) return;
                int y0 = p.getLocation().getBlockY();
                int[] y = {ch.getWorld().getMaxHeight() - 1};
                c.plugin.queue.add(c, () -> {
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) { Block b = ch.getBlock(x, y[0], z); if (!b.getType().isAir()) set(b, Material.AIR); }
                    return --y[0] < y0;
                });
            });
        });
        m.add(WELT, "snake", "Snake", Material.LIME_CONCRETE, "Jeder Spieler zieht eine Spur hinter sich her. Wer auf eine Spur tritt, stirbt", c -> {
            Setting len = c.num("laenge", "Länge der Spur", 0, 0, 5000, 10, " (0 = endlos)");
            Map<Block, UUID> trail = c.map();
            Map<UUID, ArrayDeque<Block>> order = c.map();
            Map<UUID, Block> on = c.map();
            Material[] colors = {Material.LIME_CONCRETE, Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.YELLOW_CONCRETE, Material.PURPLE_CONCRETE, Material.ORANGE_CONCRETE, Material.CYAN_CONCRETE, Material.PINK_CONCRETE};
            c.everyPlayer(1, p -> {
                Block b = Util.ground(p);
                Block last = on.get(p.getUniqueId());
                if (!b.isSolid() || b.equals(last)) return;
                if (trail.containsKey(b)) {
                    on.remove(p.getUniqueId());
                    Util.kill(p, "Auf eine Schlange getreten");
                    return;
                }
                on.put(p.getUniqueId(), b);
                if (last == null || last.getWorld() != b.getWorld()) return;
                trail.put(last, p.getUniqueId());
                set(last, colors[Math.floorMod(p.getUniqueId().hashCode(), colors.length)]);
                ArrayDeque<Block> q = order.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
                q.add(last);
                if (len.get() > 0) while (q.size() > len.get()) trail.remove(q.poll());
            });
        });
        floor(m, "boden_lava", "Der Boden ist Lava", Material.MAGMA_BLOCK, "Jeder Block, auf dem du stehst, wird erst zu Magma und dann zu Lava", 2, Material.MAGMA_BLOCK, Material.LAVA);
        floor(m, "boden_luft", "Der Boden ist Luft", Material.GLASS, "Jeder Block, auf dem du stehst, verschwindet kurz darauf", 2, null, Material.AIR);
        floor(m, "boden_wasser", "Der Boden ist Wasser", Material.BLUE_STAINED_GLASS, "Jeder Block, auf dem du stehst, wird zu Wasser", 2, Material.BLUE_ICE, Material.WATER);
        m.add(WELT, "bodenlos", "Bodenlos", Material.HOPPER, "Unter dir verschwindet nach kurzer Zeit die ganze Säule bis zur Bedrock-Schicht", c -> {
            Setting d = c.num("verzoegerung", "Verzögerung", 3, 1, 60, 1, " s");
            c.onStep(e -> {
                Block b = e.getFrom().getBlock();
                Util.later(d.get() * 20, () -> { if (c.enabled()) c.plugin.queue.add(c, () -> { clearColumn(b.getWorld(), b.getX(), b.getZ(), b.getY() - 1); return true; }); });
            });
        });
        m.add(WELT, "blockart_weg", "Blockarten verschwinden", Material.BUCKET, "Baust du einen Block ab, verschwinden alle Blöcke dieser Art im ganzen Chunk", c -> c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> {
            if (!c.active(e.getPlayer())) return;
            Material t = e.getBlock().getType();
            Chunk ch = e.getBlock().getChunk();
            int[] y = {ch.getWorld().getMinHeight()};
            c.plugin.queue.add(c, () -> {
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (ch.getBlock(x, y[0], z).getType() == t) set(ch.getBlock(x, y[0], z), Material.AIR);
                return ++y[0] >= ch.getWorld().getMaxHeight();
            });
        }));
        m.add(WELT, "jackhammer", "Presslufthammer", Material.NETHERITE_PICKAXE, "Baust du einen Block ab, verschwindet die ganze Säule darunter", c -> c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> {
            if (c.active(e.getPlayer())) clearColumn(e.getBlock().getWorld(), e.getBlock().getX(), e.getBlock().getZ(), e.getBlock().getY() - 1);
        }));
        m.add(WELT, "schwarzes_loch", "Wachsendes Loch", Material.COAL_BLOCK, "Rund um den Startpunkt wächst ein Loch bis zum Bedrock", c -> {
            Setting speed = c.num("tempo", "Sekunden pro Block", 20, 1, 600, 5, " s");
            c.every(() -> speed.get() * 20, () -> {
                if (!c.state().contains("ort")) c.state().set("ort", ChallengePlugin.get().worlds.spawn());
                Location o = c.state().getLocation("ort");
                if (o == null || o.getWorld() == null) return;
                int r = c.state().getInt("r") + 1;
                c.state().set("r", r);
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                    int d = x * x + z * z;
                    if (d > r * r || d < (r - 1) * (r - 1)) continue;
                    int bx = o.getBlockX() + x, bz = o.getBlockZ() + z;
                    c.plugin.queue.add(c, () -> { if (o.getWorld().isChunkLoaded(bx >> 4, bz >> 4)) clearColumn(o.getWorld(), bx, bz, o.getWorld().getMaxHeight() - 1); return true; });
                }
            });
        });
        m.add(WELT, "eisboden", "Eisboden", Material.PACKED_ICE, "Unter deinen Füßen entsteht überall Eis, auch in der Luft. Schleichen schaltet es ab", c -> c.onStep(e -> {
            if (e.getPlayer().isSneaking()) return;
            Block b = e.getTo().getBlock().getRelative(0, -1, 0);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { Block o = b.getRelative(x, 0, z); if (o.getType().isAir() || o.isLiquid()) o.setType(Material.PACKED_ICE); }
        }));
        m.add(WELT, "blitze", "Gewitterfront", Material.LIGHTNING_ROD, "Blitze schlagen rund um euch ein, manchmal genau auf euch", c -> {
            Setting hit = c.num("treffer", "Volltreffer", 20, 0, 100, 5, " %");
            c.intervalPlayer(15, 1, 600, p -> {
                Location l = p.getLocation();
                if (!Util.chance(hit.get())) l.add(Util.rnd(-8, 8), 0, Util.rnd(-8, 8));
                p.getWorld().strikeLightning(top(p.getWorld(), l.getBlockX(), l.getBlockZ(), l.getBlockY()).getLocation().add(0.5, 1, 0.5));
            });
        });
        m.add(WELT, "meteoriten", "Meteoritenregen", Material.FIRE_CHARGE, "Feuerbälle stürzen vom Himmel", c -> {
            Setting power = c.num("staerke", "Sprengkraft", 2, 1, 8, 1, "");
            c.intervalPlayer(6, 1, 600, p -> {
                Location l = p.getLocation().add(Util.rnd(-14, 14), 35, Util.rnd(-14, 14));
                p.getWorld().spawn(l, LargeFireball.class, f -> {
                    f.setYield(power.get());
                    f.setIsIncendiary(true);
                    f.setDirection(new Vector(Util.rnd(-0.2, 0.2), -1, Util.rnd(-0.2, 0.2)));
                });
            });
        });
        m.add(WELT, "tnt_regen", "TNT-Regen", Material.TNT, "Gezündetes TNT fällt vom Himmel", c -> {
            Setting n = c.num("menge", "TNT pro Welle", 2, 1, 30, 1, "");
            c.intervalPlayer(8, 1, 600, p -> { for (int i = 0; i < n.get(); i++) p.getWorld().spawn(p.getLocation().add(Util.rnd(-8, 8), 18, Util.rnd(-8, 8)), TNTPrimed.class, t -> t.setFuseTicks(60)); });
        });
        m.add(WELT, "pfeil_regen", "Pfeilregen", Material.ARROW, "Unter freiem Himmel regnet es Pfeile", c -> c.everyPlayer(10, p -> {
            if (p.getEyeLocation().getBlock().getLightFromSky() < 15) return;
            p.getWorld().spawn(p.getLocation().add(Util.rnd(-4.0, 4.0), 25, Util.rnd(-4.0, 4.0)), Arrow.class, a -> {
                a.setVelocity(new Vector(0, -2, 0));
                a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            });
        }));
        m.add(WELT, "grenze_level", "Level = Weltgrenze", Material.EXPERIENCE_BOTTLE, "Die Weltgrenze ist nur so groß wie das höchste XP-Level aller Spieler", c -> {
            Setting min = c.num("start", "Startgröße", 6, 1, 200, 2, " Blöcke");
            Setting per = c.num("pro", "Blöcke pro Level", 2, 1, 100, 1, "");
            Setting shrink = c.bool("schrumpft", "Schrumpft, wenn ihr Level ausgebt", false);
            border(c, () -> {
                int lvl = c.players().stream().mapToInt(Player::getLevel).max().orElse(0);
                if (!shrink.on()) lvl = Math.max(lvl, c.state().getInt("max"));
                c.state().set("max", lvl);
                return min.get() + lvl * per.get();
            });
        });
        m.add(WELT, "grenze_advancement", "Advancement = Weltgrenze", Material.KNOWLEDGE_BOOK, "Nur jedes Advancement vergrößert die Welt", c -> {
            Setting min = c.num("start", "Startgröße", 16, 1, 200, 2, " Blöcke");
            Setting per = c.num("pro", "Blöcke pro Advancement", 16, 1, 500, 2, "");
            c.on(PlayerAdvancementDoneEvent.class, e -> {
                List<String> l = c.state().getStringList("liste");
                String k = e.getAdvancement().getKey().toString();
                if (e.getAdvancement().getDisplay() == null || l.contains(k)) return;
                l.add(k);
                c.state().set("liste", l);
            });
            border(c, () -> min.get() + c.state().getStringList("liste").size() * per.get());
        });
        m.add(WELT, "grenze_schrumpft", "Schrumpfende Welt", Material.RED_STAINED_GLASS, "Die Weltgrenze wird jede Minute kleiner", c -> {
            Setting start = c.num("start", "Startgröße", 1000, 50, 20000, 50, " Blöcke");
            Setting per = c.num("pro", "Blöcke pro Minute", 10, 1, 500, 1, "");
            c.every(1200, () -> c.state().set("min", c.state().getInt("min") + 1));
            border(c, () -> Math.max(4, start.get() - c.state().getInt("min") * per.get()));
        });
        m.add(WELT, "fluessige_bloecke", "Wasser statt Blöcke", Material.TROPICAL_FISH_BUCKET, "Jeder abgebaute Block wird zu Wasser, mit etwas Pech zu Lava", c -> {
            Setting lava = c.num("lava", "Lava-Chance", 15, 0, 100, 5, " %");
            c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> {
                Block b = e.getBlock();
                if (c.active(e.getPlayer())) Util.later(1, () -> { if (b.getType().isAir()) b.setType(Util.chance(lava.get()) ? Material.LAVA : Material.WATER); });
            });
        });
        m.add(WELT, "schwerkraft", "Schwerkraft für alles", Material.SAND, "Blöcke ohne Halt darunter fallen herunter", c -> {
            Setting r = c.num("radius", "Radius", 5, 1, 12, 1, " Blöcke");
            c.everyPlayer(10, p -> {
                Block o = p.getLocation().getBlock();
                int left = 40, rr = r.get();
                for (int y = -rr; y <= rr; y++) for (int x = -rr; x <= rr; x++) for (int z = -rr; z <= rr; z++) {
                    Block b = o.getRelative(x, y, z);
                    if (!b.isSolid() || b.getState(false) instanceof org.bukkit.block.TileState || Util.protectedBlock(b.getType()) || !b.getRelative(0, -1, 0).getType().isAir()) continue;
                    var data = b.getBlockData();
                    b.setType(Material.AIR, false);
                    Compat.falling(b.getLocation().add(0.5, 0, 0.5), data, f -> f.setDropItem(false));
                    if (--left <= 0) return;
                }
            });
        });
        m.add(WELT, "explosive_bloecke", "Explosive Blöcke", Material.GUNPOWDER, "Beim Abbauen kann jeder Block explodieren", c -> {
            Setting ch = c.num("chance", "Chance", 10, 1, 100, 1, " %");
            Setting power = c.num("staerke", "Sprengkraft", 3, 1, 10, 1, "");
            c.on(BlockBreakEvent.class, EventPriority.MONITOR, e -> {
                Location l = e.getBlock().getLocation().toCenterLocation();
                if (c.active(e.getPlayer()) && Util.chance(ch.get())) Util.later(1, () -> l.createExplosion(power.get()));
            });
        });
        m.add(WELT, "erdbeben", "Erdbeben", Material.CRACKED_STONE_BRICKS, "Immer wieder bebt die Erde: Blöcke lockern sich und ihr werdet durchgeschüttelt", c -> {
            Setting dur = c.num("dauer", "Dauer", 8, 2, 60, 1, " s");
            int[] left = {0};
            c.interval(180, 15, 3600, () -> { left[0] = dur.get() * 5; Util.say("<red>Die Erde bebt!"); });
            c.onDisable(() -> left[0] = 0);
            c.every(4, () -> {
                if (left[0] <= 0) return;
                left[0]--;
                for (Player p : c.players()) {
                    Util.sound(p, Sound.ENTITY_GENERIC_EXPLODE, 0.5f);
                    Compat.hurtAnimation(p, Util.rnd(0, 359));
                    if (p.isOnGround()) p.setVelocity(new Vector(Util.rnd(-0.2, 0.2), 0.15, Util.rnd(-0.2, 0.2)));
                    for (int i = 0; i < 8; i++) {
                        Block b = top(p.getWorld(), p.getLocation().getBlockX() + Util.rnd(-10, 10), p.getLocation().getBlockZ() + Util.rnd(-10, 10), p.getLocation().getBlockY());
                        if (!b.isSolid() || Util.protectedBlock(b.getType()) || b.getState(false) instanceof org.bukkit.block.TileState) continue;
                        var data = b.getBlockData();
                        b.setType(Material.AIR);
                        Compat.falling(b.getLocation().add(0.5, 0.5, 0.5), data, f -> f.setVelocity(new Vector(Util.rnd(-0.2, 0.2), 0.5, Util.rnd(-0.2, 0.2))));
                    }
                }
            });
        });
        m.add(WELT, "zeitraffer", "Zeitraffer", Material.CLOCK, "Tag und Nacht rasen vorbei", c -> {
            Setting f = c.num("tempo", "Tempo", 20, 2, 200, 5, "×");
            c.every(1, () -> { for (World w : Bukkit.getWorlds()) if (!w.getPlayers().isEmpty() && w.getEnvironment() == World.Environment.NORMAL) w.setFullTime(w.getFullTime() + f.get() - 1); });
        });
        m.add(WELT, "ewige_nacht", "Ewige Nacht", Material.BLACK_CONCRETE, "Die Sonne geht nie auf", c -> c.every(20, () -> { for (World w : Bukkit.getWorlds()) if (w.getEnvironment() == World.Environment.NORMAL && !w.getName().equals("challenge_extra")) w.setTime(18000); }));
        m.add(WELT, "spinnweben", "Spinnweben-Spur", Material.COBWEB, "Hinter dir entstehen Spinnweben", c -> c.onStep(e -> {
            Block b = e.getFrom().getBlock();
            Util.later(20, () -> { if (c.enabled() && b.getType().isAir() && b.getRelative(0, -1, 0).isSolid() && b.getLocation().toCenterLocation().getNearbyPlayers(1).isEmpty()) b.setType(Material.COBWEB); });
        }));
        m.add(WELT, "baum_regen", "Wuchernde Natur", Material.OAK_SAPLING, "In eurer Nähe schießen überall Bäume aus dem Boden", c -> c.intervalPlayer(5, 1, 120, p -> {
            Location l = p.getLocation().add(Util.rnd(-9, 9), 0, Util.rnd(-9, 9));
            Block b = top(p.getWorld(), l.getBlockX(), l.getBlockZ(), l.getBlockY());
            if (!b.isSolid() || b.getType().name().endsWith("LEAVES")) return;
            if (!Util.protectedBlock(b.getType()) && !(b.getState(false) instanceof org.bukkit.block.TileState)) b.setType(Material.DIRT);
            p.getWorld().generateTree(b.getLocation().add(0, 1, 0), Util.pick(TreeType.TREE, TreeType.BIRCH, TreeType.CHERRY, TreeType.ACACIA, TreeType.AZALEA));
        }));
        m.add(WELT, "ereignisse", "Zufallsereignisse", Material.FIREWORK_ROCKET, "In unregelmäßigen Abständen passiert jedem etwas anderes - Gutes wie Schlechtes", c -> {
            List<String> pool = List.of("heilen", "saettigen", "zufallseffekt", "blindheit", "levitation", "schnell", "item", "stack", "itemweg", "mischen", "mob", "monster", "creeper", "silberfische", "tnt",
                    "blitz", "feuer", "amboss", "hochwerfen", "teleport", "tauschen", "blockweg", "zufallsblock", "spinnweben", "xp", "nacht", "schreck", "minispiel");
            c.intervalPlayer(90, 10, 3600, p -> {
                Actions.Action a = Actions.get(Util.pick(pool));
                Util.tell(p, "Zufallsereignis: <gold>{0}", Lang.t(a.name()));
                a.run().run(p, a.def());
            });
        });
    }

    private static void border(Challenge c, java.util.function.IntSupplier size) {
        c.every(20, () -> {
            double s = size.getAsInt();
            for (World w : Bukkit.getWorlds()) {
                if (w.getName().equals("challenge_extra")) continue;
                WorldBorder b = w.getWorldBorder();
                if (w.getEnvironment() == World.Environment.THE_END) b.setCenter(0, 0);
                else b.setCenter(w.getSpawnLocation().toCenterLocation());
                // Im Ende muss man von der Ankunftsplattform bis zur Insel kommen.
                double want = w.getEnvironment() == World.Environment.THE_END ? Math.max(s, 260) : s;
                if (Math.abs(b.getSize() - want) > 0.5) Compat.border(b, want);
            }
            for (Player p : c.players()) c.bar(p, Util.mm("<gold>Weltgrenze <white>{0} Blöcke", (int) s), 1, BossBar.Color.BLUE);
        });
        c.onDisable(() -> Bukkit.getWorlds().forEach(w -> w.getWorldBorder().reset()));
    }

    private static void tide(ChallengeManager m, String id, String name, Material icon, String desc, Material fluid, int def) {
        m.add(WELT, id, name, icon, desc, c -> {
            Setting start = c.num("start", "Starthöhe", 0, -64, 200, 5, "");
            Setting speed = c.num("tempo", "Sekunden pro Block", def, 1, 600, 5, " s");
            Setting radius = c.num("radius", "Umkreis", 5, 2, 10, 1, " Chunks");
            Map<String, Integer> filled = c.map();
            c.every(() -> speed.get() * 20, () -> c.state().set("auf", c.state().getInt("auf") + 1));
            c.every(20, () -> {
                int level = start.get() + c.state().getInt("auf");
                for (Player p : c.players()) {
                    c.bar(p, Util.mm("{0} <white>Höhe {1}", c.name(), level), 1, fluid == Material.LAVA ? BossBar.Color.RED : BossBar.Color.BLUE);
                    World w = p.getWorld();
                    if (level < w.getMinHeight()) continue;
                    around(p, radius.get(), ch -> {
                        String k = w.getName() + ch.getChunkKey();
                        int from = filled.getOrDefault(k, Math.max(w.getMinHeight(), start.get()) - 1) + 1, to = Math.min(level, w.getMaxHeight() - 1);
                        if (from > to) return;
                        filled.put(k, to);
                        int[] y = {from};
                        c.plugin.queue.add(c, () -> {
                            if (!w.isChunkLoaded(ch.getX(), ch.getZ())) { filled.remove(k); return true; }
                            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                                Block b = ch.getBlock(x, y[0], z);
                                Material t = b.getType();
                                if (t.isAir() || t != fluid && b.isReplaceable() && !(t == Material.WATER || t == Material.LAVA)) b.setType(fluid, false);
                                else if (t == fluid && b.getBlockData() instanceof Levelled lv && lv.getLevel() != 0) b.setType(fluid, false);
                            }
                            return ++y[0] > to;
                        });
                    });
                }
            });
        });
    }

    private static void floor(ChallengeManager m, String id, String name, Material icon, String desc, int def, Material warn, Material end) {
        m.add(WELT, id, name, icon, desc, c -> {
            Setting delay = c.num("verzoegerung", "Verzögerung", def, 1, 60, 1, " s");
            Setting back = c.num("zurueck", "Block kommt zurück nach", 0, 0, 600, 5, " s (0 = nie)");
            Set<Block> busy = c.set();
            Map<Block, org.bukkit.block.data.BlockData> restore = c.map();
            // Beim Ausschalten angefangene Blöcke wiederherstellen.
            c.onDisable(() -> restore.forEach((b, d) -> b.setBlockData(d, false)));
            c.everyPlayer(2, p -> {
                Block b = Util.ground(p);
                if (!b.isSolid() || Util.protectedBlock(b.getType()) || b.getState(false) instanceof org.bukkit.block.TileState || !busy.add(b)) return;
                var old = b.getBlockData();
                Util.later(delay.get() * 10, () -> { if (c.enabled() && warn != null && b.isSolid()) b.setType(warn, false); });
                Util.later(delay.get() * 20, () -> {
                    if (!c.enabled()) return;
                    busy.remove(b);
                    b.setType(end);
                    if (back.get() == 0) return;
                    restore.put(b, old);
                    Util.later(back.get() * 20, () -> { if (restore.remove(b) != null) b.setBlockData(old, false); });
                });
            });
        });
    }
}
