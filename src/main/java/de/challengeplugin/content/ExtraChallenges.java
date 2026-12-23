package de.challengeplugin.content;

import de.challengeplugin.core.*;
import de.challengeplugin.world.ExtraWorld;
import de.challengeplugin.world.ExtraWorld.Game;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.Supplier;

import static de.challengeplugin.core.Category.EXTRA;

public final class ExtraChallenges {
    private ExtraChallenges() {}

    public static void register(ChallengeManager m, ExtraWorld x) {
        mini(m, x, "wasser_mlg", "Water MLG", Material.WATER_BUCKET, "Du fällst mit einem Wassereimer vom Himmel. Rette dich!", "Fallhöhe", 60, 15, 180, h -> new Mlg(Material.WATER_BUCKET, h));
        mini(m, x, "zufall_mlg", "Zufalls-MLG", Material.POWDER_SNOW_BUCKET, "Wie Water MLG, aber mit Schleim, Spinnweben, Pulverschnee oder Wasser", "Fallhöhe", 60, 15, 180,
                h -> new Mlg(Util.pick(Material.WATER_BUCKET, Material.POWDER_SNOW_BUCKET, Material.SLIME_BLOCK, Material.COBWEB), h));
        mini(m, x, "jump_and_run", "Jump and Run", Material.QUARTZ_BLOCK, "Schaffe den zufällig erzeugten Parkour, ohne herunterzufallen", "Sprünge", 10, 3, 100, Parkour::new);
        mini(m, x, "tnt_run", "TNT Run", Material.TNT, "Der Boden unter dir bricht weg. Bleib in Bewegung und halte durch", "Sekunden", 25, 10, 120, TntRun::new);
        mini(m, x, "arena", "Arena", Material.IRON_SWORD, "Besiege alle Monster in der Arena", "Monster", 4, 1, 20, Arena::new);
        mini(m, x, "dropper", "Dropper", Material.DROPPER, "Falle durch den Schacht, weiche allem aus und lande im Wasser", "Hindernisse", 6, 2, 12, Dropper::new);
        mini(m, x, "zielschiessen", "Zielschießen", Material.TARGET, "Triff alle Zielscheiben, bevor die Zeit abläuft", "Ziele", 5, 1, 20, Archery::new);
        mini(m, x, "farbboden", "Farbboden", Material.PINK_CONCRETE, "Stelle dich rechtzeitig auf die richtige Farbe, der Rest verschwindet", "Runden", 5, 1, 20, ColorFloor::new);
        m.add(EXTRA, "minispiel_roulette", "Minispiel-Roulette", Material.NETHER_STAR, "Jedes Mal ein anderes zufälliges Minispiel", c -> run(c, () -> Util.pick(List.copyOf(x.types.values())).get(), x));
    }

    private static void mini(ChallengeManager m, ExtraWorld x, String id, String name, Material icon, String desc, String unit, int def, int min, int max, java.util.function.IntFunction<Game> game) {
        m.add(EXTRA, id, name, icon, desc, c -> {
            Setting n = c.num("wert", unit, def, min, max, def >= 25 ? 5 : 1, "");
            run(c, () -> game.apply(n.get()), x);
        });
        x.types.put(id, () -> game.apply(def));
    }

    private static void run(Challenge c, Supplier<Game> game, ExtraWorld x) {
        Setting min = c.num("pause_min", "Abstand mindestens", 300, 15, 7200, 30, " s"), max = c.num("pause_max", "Abstand höchstens", 600, 15, 7200, 30, " s");
        Setting pen = c.choice("strafe", "Bei Misserfolg", 0, "Tod", "5 Herzen", "Nichts");
        Runnable go = () -> {
            for (Player p : c.players()) x.play(p, game.get(), ok -> {
                if (ok) Util.say("<green>✔ {0}</green> hat <white>{1}</white> geschafft.", p.getName(), c.name());
                else if (pen.get() == 0) Util.kill(p, Lang.t("{0} nicht geschafft", c.name()));
                else if (pen.get() == 1) Util.hurt(p, 10, Lang.t("{0} nicht geschafft", c.name()));
            });
        };
        c.trigger = go;
        c.every(20, () -> {
            int left = c.state().contains("rest") ? c.state().getInt("rest") : Util.rnd(min.get(), max.get());
            c.state().set("rest", --left);
            if (left <= 5 && left > 0) for (Player p : c.players()) { p.sendActionBar(Util.mm("<yellow>{0} in {1} ...", c.name(), left)); Util.sound(p, Sound.BLOCK_NOTE_BLOCK_HAT, 1); }
            if (left > 0) return;
            c.state().set("rest", Util.rnd(min.get(), max.get()));
            go.run();
        });
    }

    private static final class Mlg extends Game {
        private final Material tool;
        private final int height;
        private int landed;

        Mlg(Material tool, int height) { this.tool = tool; this.height = height; limit = 30 * 20; }

        @Override protected Location start() {
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) block(x, -1, z, (x + z) % 2 == 0 ? Material.LIME_CONCRETE : Material.GRASS_BLOCK);
            p.getInventory().setHeldItemSlot(0);
            p.getInventory().setItem(0, new ItemStack(tool));
            Location l = base.clone().add(Util.rnd(-3, 3), height, Util.rnd(-3, 3));
            l.setPitch(60);
            return l;
        }

        @Override protected void tick() {
            // Schaden meldet sich über das Schaden-Event; ruhig unten angekommen heißt geschafft.
            if (ticks > 20 && p.getLocation().getY() < base.getY() + 3 && Math.abs(p.getVelocity().getY()) < 0.3) { if (++landed > 15) finish(true); } else landed = 0;
        }

        @Override protected boolean canBuild() { return true; }

        @Override protected Component text() { return Util.mm("<aqua>MLG mit <white>{0}", Component.translatable(tool)); }
    }

    private static final class Parkour extends Game {
        private final int goal;
        private final ArrayDeque<Block> path = new ArrayDeque<>();
        private Block next;
        private double dir;
        private int done;

        Parkour(int goal) { this.goal = goal; limit = (20 + goal * 5) * 20; }

        @Override protected Location start() {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) block(x, -1, z, Material.QUARTZ_BLOCK);
            path.add(base.getBlock().getRelative(0, -1, 0));
            step();
            Location l = base.clone();
            l.setDirection(next.getLocation().toVector().subtract(l.toVector()).setY(0));
            return l;
        }

        private void step() {
            Block from = next == null ? path.getLast() : next;
            dir += Util.rnd(-0.6, 0.6);
            int dy = from.getY() < base.getBlockY() + 12 ? Util.rnd(-1, 1) : -1;
            // Bergauf sind nur kürzere Sprünge machbar.
            double d = next == null ? 3.5 : dy == 1 ? Util.rnd(2.5, 3.4) : Util.rnd(2.8, 4.2);
            Block b = from.getWorld().getBlockAt(from.getX() + (int) Math.round(Math.cos(dir) * d), from.getY() + dy, from.getZ() + (int) Math.round(Math.sin(dir) * d));
            next = b;
            block(b, done == goal - 1 ? Material.GOLD_BLOCK : Util.pick(Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.PINK_CONCRETE, Material.YELLOW_CONCRETE));
        }

        @Override protected void tick() {
            if (p.getLocation().getY() < Math.min(next.getY(), path.getLast().getY()) - 4) { finish(false); return; }
            if (!p.isOnGround() || !Util.ground(p).equals(next)) return;
            path.add(next);
            if (path.size() > 3) block(path.poll(), Material.AIR);
            Util.sound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1 + (float) done / goal);
            if (++done >= goal) finish(true);
            else step();
        }

        @Override protected Component text() { return Util.mm("<aqua>Jump and Run <white>{0}/{1}", done, goal); }
    }

    private static final class TntRun extends Game {
        TntRun(int seconds) { limit = seconds * 20; timeoutWins = true; }

        @Override protected Location start() {
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) block(x, -1, z, Material.TNT);
            return base.clone();
        }

        @Override protected void tick() {
            if (p.getLocation().getY() < base.getY() - 3) { finish(false); return; }
            if (ticks < 40 || !p.isOnGround()) return;
            for (double x : new double[]{-0.3, 0.3}) for (double z : new double[]{-0.3, 0.3}) {
                Block b = p.getLocation().add(x, -0.2, z).getBlock();
                if (b.getType() == Material.TNT) { b.setType(Material.RED_CONCRETE, false); Util.later(8, () -> b.setType(Material.AIR, false)); }
            }
        }

        @Override protected Component text() { return Util.mm("<red>TNT Run - halte durch!"); }
    }

    private static final class Arena extends Game {
        private final int n;

        Arena(int n) { this.n = n; deadly = false; limit = (45 + n * 15) * 20; }

        @Override protected Location start() {
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
                block(x, -1, z, Material.POLISHED_DEEPSLATE);
                if (Math.abs(x) == 10 || Math.abs(z) == 10) for (int y = 0; y < 5; y++) block(x, y, z, y < 2 ? Material.DEEPSLATE_BRICKS : Material.BARRIER);
            }
            var inv = p.getInventory();
            inv.setItem(0, new ItemStack(Material.IRON_SWORD));
            inv.setItem(1, new ItemStack(Material.BOW));
            inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 2));
            inv.setItem(9, new ItemStack(Material.ARROW, 32));
            inv.setItemInOffHand(new ItemStack(Material.SHIELD));
            inv.setHelmet(new ItemStack(Material.IRON_HELMET));
            inv.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
            inv.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
            inv.setBoots(new ItemStack(Material.IRON_BOOTS));
            List<Class<? extends Mob>> l = List.of(Husk.class, Spider.class, WitherSkeleton.class, Vindicator.class, Skeleton.class, Stray.class);
            for (int i = 0; i < n; i++) {
                Location at = base.clone().add(Util.rnd(-8, 8), 0, Util.pick(-8, 8));
                Class<? extends Mob> type = Util.pick(l);
                add(at, type);
            }
            return base.clone();
        }

        private <T extends Mob> void add(Location at, Class<T> type) {
            spawn(at, type, e -> {
                e.setPersistent(true);
                // Es ist Tag: ohne Helm würden Untote verbrennen.
                if (e.getEquipment() != null) e.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
                e.setTarget(p);
            });
        }

        @Override protected void tick() { if (ticks > 20 && entitiesDead()) finish(true); }

        @Override protected Component text() { return Util.mm("<red>Arena - besiege alle Monster"); }
    }

    private static final class Dropper extends Game {
        private final int layers;

        Dropper(int layers) { this.layers = layers; limit = 45 * 20; }

        @Override protected Location start() {
            int h = layers * 14 + 16;
            for (int y = -2; y <= h; y++) for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                boolean wall = Math.abs(x) == 6 || Math.abs(z) == 6;
                if (wall) block(x, y, z, y % 14 < 7 ? Material.LIGHT_BLUE_CONCRETE : Material.BLUE_CONCRETE);
                else if (y == -2) block(x, y, z, Material.SEA_LANTERN);
                else if (y <= 1) block(x, y, z, Material.WATER);
            }
            for (int i = 1; i <= layers; i++) {
                // Jede Ebene behält ein Loch von mindestens 4 x 4.
                int hx = Util.rnd(-5, 2), hz = Util.rnd(-5, 2);
                Material mat = Util.pick(Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE);
                for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) if (!(x >= hx && x < hx + 4 && z >= hz && z < hz + 4) && Util.chance(70)) block(x, i * 14, z, mat);
            }
            Location l = base.clone().add(0, h - 3, 0);
            l.setPitch(90);
            return l;
        }

        @Override protected void tick() { if (p.isInWater()) finish(true); else if (ticks > 100 && p.isOnGround()) finish(false); }

        @Override protected Component text() { return Util.mm("<blue>Dropper - lande im Wasser"); }
    }

    private static final class Archery extends Game {
        private final int n;
        private int left;

        Archery(int n) { this.n = n; left = n; limit = (15 + n * 6) * 20; }

        @Override protected Location start() {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) block(x, -1, z, Material.OAK_PLANKS);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                block((int) (Math.cos(a) * Util.rnd(12, 22)), Util.rnd(0, 10), (int) (Math.sin(a) * Util.rnd(12, 22)), Material.TARGET);
            }
            ItemStack bow = new ItemStack(Material.BOW);
            bow.addUnsafeEnchantment(Compat.enchantment("infinity"), 1);
            p.getInventory().setItem(0, bow);
            p.getInventory().setItem(9, new ItemStack(Material.ARROW, 1));
            return base.clone();
        }

        @Override protected void hit(Block b) {
            if (b.getType() != Material.TARGET) return;
            b.setType(Material.AIR, false);
            Util.sound(p, Sound.ENTITY_ARROW_HIT_PLAYER, 1);
            if (--left <= 0) Util.later(1, () -> finish(true));
        }

        @Override protected Component text() { return Util.mm("<gold>Zielschießen <white>{0}/{1}", n - left, n); }
    }

    private static final class ColorFloor extends Game {
        private static final Material[] COLORS = {Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE, Material.PURPLE_CONCRETE, Material.ORANGE_CONCRETE};
        private final int rounds;
        private final Map<Block, Material> floor = new HashMap<>();
        private Material want;
        private int round, phase;

        ColorFloor(int rounds) { this.rounds = rounds; limit = (10 + rounds * 9) * 20; }

        @Override protected Location start() {
            fill();
            return base.clone();
        }

        private void fill() {
            for (int cx = -3; cx <= 3; cx++) for (int cz = -3; cz <= 3; cz++) {
                Material m = Util.pick(COLORS);
                for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) { Block b = base.getBlock().getRelative(cx * 3 + x - 1, -1, cz * 3 + z - 1); block(b, m); floor.put(b, m); }
            }
            want = Util.pick(List.copyOf(floor.values()));
            p.getInventory().clear();
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(want));
            phase = Math.max(40, 100 - round * 6);
        }

        @Override protected void tick() {
            if (p.getLocation().getY() < base.getY() - 3) { finish(false); return; }
            if (--phase == 0) floor.forEach((b, m) -> { if (m != want) b.setType(Material.AIR, false); });
            else if (phase == -40) { if (++round >= rounds) finish(true); else fill(); }
        }

        @Override protected Component text() { return Util.mm("<white>{0} <gray>· Runde {1}/{2}", Component.translatable(want), round + 1, rounds); }
    }
}
