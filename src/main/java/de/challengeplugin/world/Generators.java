package de.challengeplugin.world;

import de.challengeplugin.core.Pools;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Weltgeneratoren für /challenges → Weltgenerator. */
public final class Generators {
    /** @param setup zusätzliche Optionen für den WorldCreator; gen darf null sein (normale Welt) */
    public record Type(String id, String name, Material icon, String desc, Supplier<ChunkGenerator> gen, Consumer<WorldCreator> setup, boolean platform) {}

    private static final Map<String, Type> TYPES = new LinkedHashMap<>();

    private Generators() {}

    public static Collection<Type> all() { return TYPES.values(); }

    public static Type get(String id) { return TYPES.get(id); }

    public static void add(Type t) { if (TYPES.putIfAbsent(t.id, t) != null) throw new IllegalArgumentException("Generator doppelt vergeben: " + t.id); }

    public static void remove(String id) { TYPES.remove(id); }

    private static void add(String id, String name, Material icon, String desc, Supplier<ChunkGenerator> gen, boolean platform) {
        add(new Type(id, name, icon, desc, gen, c -> {}, platform));
    }

    public static void register() {
        add("void", "Void-Welt", Material.GLASS, "Nur Leere, aber mit schwebenden Strukturen wie Dörfern und Festungen", () -> new Vanilla(false) {
            @Override public boolean shouldGenerateNoise() { return false; }
            @Override public boolean shouldGenerateSurface() { return false; }
            @Override public boolean shouldGenerateCaves() { return false; }
            @Override public boolean shouldGenerateDecorations() { return false; }
        }, true);
        add("leer", "Komplette Leere", Material.BARRIER, "Skyblock-Start: Insel, Baum, Lava, Eis - sonst nichts", Empty::new, true);
        add("skygrid", "Skygrid", Material.SCAFFOLDING, "Einzelne zufällige Blöcke im Raster von vier Blöcken", Skygrid::new, true);
        add("inseln", "Himmelsinseln", Material.FEATHER, "Schwebende Inseln statt Festland", Islands::new, true);
        add("schachbrett", "Schachbrett-Chunks", Material.CHISELED_QUARTZ_BLOCK, "Jeder zweite Chunk fehlt", () -> new Cut((x, z) -> (Math.floorDiv(x, 16) + Math.floorDiv(z, 16)) % 2 != 0), true);
        add("chunkinseln", "Chunk-Inseln", Material.MAP, "Einzelne Chunks mit großen Lücken dazwischen", () -> new Cut((x, z) -> Math.floorMod(Math.floorDiv(x, 16), 3) != 0 || Math.floorMod(Math.floorDiv(z, 16), 3) != 0), true);
        add("streifen", "Streifenwelt", Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Landstreifen, getrennt durch Abgründe", () -> new Cut((x, z) -> Math.floorMod(x, 24) >= 12), true);
        add("zufallschunks", "Zufallsblock-Chunks", Material.JIGSAW, "Jeder Chunk besteht aus einem einzigen zufälligen Block", RandomChunks::new, false);
        add("schichten", "Schichtwelt", Material.BOOKSHELF, "Jede Höhenstufe ein anderer zufälliger Block", Layers::new, false);
        add("ozean", "Wasserwelt", Material.WATER_BUCKET, "Alles unter Wasser, der Meeresspiegel liegt bei Y=120", () -> new Flood(Material.WATER, 120), true);
        add("lavameer", "Lavawelt", Material.LAVA_BUCKET, "Ein Lavameer bis Y=75, nur Hügel schauen heraus", () -> new Flood(Material.LAVA, 75), true);
        add("labyrinth", "Labyrinth", Material.MOSSY_STONE_BRICKS, "Ein endloses Labyrinth mit Bedrock-Wänden", Maze::new, false);
        add("saeulen", "Säulenwelt", Material.QUARTZ_PILLAR, "Nur einzelne Säulen ragen aus der Leere", () -> new Cut((x, z) -> Math.floorMod(x, 6) > 1 || Math.floorMod(z, 6) > 1), true);
        add("hoehlen", "Höhlenwelt", Material.DRIPSTONE_BLOCK, "Eine geschlossene Steindecke, du startest unter Tage", Caves::new, false);
        add("einbiom", "Ein-Biom-Welt", Material.CHERRY_SAPLING, "Die ganze Welt ist ein einziges zufälliges Biom", () -> new Vanilla(true), false);
        add(new Type("verstaerkt", "Zerklüftet", Material.STONE, "Extreme Berge bis zur Bauhöhe", () -> null, c -> c.type(WorldType.AMPLIFIED), false));
        add(new Type("grossbiome", "Große Biome", Material.FILLED_MAP, "Biome sind viermal so groß", () -> null, c -> c.type(WorldType.LARGE_BIOMES), false));
        add(new Type("flach", "Superflach", Material.GRASS_BLOCK, "Flachland mit Dörfern", () -> null, c -> c.type(WorldType.FLAT), false));
        add(new Type("normal", "Neue normale Welt", Material.OAK_SAPLING, "Frischer Seed, ganz normale Generierung", () -> null, c -> {}, false));
    }

    /** Vanilla-Generierung mit einzelnen Abweichungen. */
    static class Vanilla extends ChunkGenerator {
        private final boolean oneBiome;

        Vanilla(boolean oneBiome) { this.oneBiome = oneBiome; }

        @Override public boolean shouldGenerateNoise() { return true; }
        @Override public boolean shouldGenerateSurface() { return true; }
        @Override public boolean shouldGenerateCaves() { return true; }
        @Override public boolean shouldGenerateDecorations() { return true; }
        @Override public boolean shouldGenerateMobs() { return true; }
        @Override public boolean shouldGenerateStructures() { return true; }

        @Override public BiomeProvider getDefaultBiomeProvider(WorldInfo w) {
            if (!oneBiome) return null;
            List<Biome> l = Pools.biomes(1).stream().filter(b -> !b.getKey().getKey().contains("ocean") && !b.getKey().getKey().contains("river")).toList();
            Biome b = l.get(new Random(w.getSeed()).nextInt(l.size()));
            return new BiomeProvider() {
                @Override public Biome getBiome(WorldInfo i, int x, int y, int z) { return b; }
                @Override public List<Biome> getBiomes(WorldInfo i) { return List.of(b); }
            };
        }
    }

    static class Empty extends ChunkGenerator {
        @Override public int getBaseHeight(WorldInfo w, Random r, int x, int z, HeightMap h) { return w.getMinHeight(); }
        @Override public Location getFixedSpawnLocation(World w, Random r) { return new Location(w, 0.5, 100, 0.5); }
    }

    @FunctionalInterface interface Hole { boolean at(int x, int z); }

    /** Normale Welt, aus der Bereiche herausgeschnitten sind. Dekoration und Strukturen dürfen überstehen. */
    static final class Cut extends Vanilla {
        private final Hole hole;

        Cut(Hole hole) {
            super(false);
            this.hole = hole;
        }

        @Override public void generateBedrock(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (hole.at(cx * 16 + x, cz * 16 + z))
                d.setRegion(x, d.getMinHeight(), z, x + 1, d.getMaxHeight(), z + 1, Material.AIR);
        }
    }

    static final class Flood extends Vanilla {
        private final Material fluid;
        private final int level;

        Flood(Material fluid, int level) {
            super(false);
            this.fluid = fluid;
            this.level = level;
        }

        @Override public void generateSurface(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = level; y > d.getMinHeight(); y--) {
                Material m = d.getType(x, y, z);
                if (!m.isAir() && m != Material.WATER) break;
                d.setBlock(x, y, z, fluid);
            }
        }
    }

    static final class Skygrid extends Empty {
        @Override public void generateNoise(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            List<Material> l = Palette.GRID;
            for (int x = 0; x < 16; x += 4) for (int z = 0; z < 16; z += 4) for (int y = 0; y < 128; y += 4) {
                int c = r.nextInt(100);
                d.setBlock(x, y, z, c < 2 ? Material.LAVA : c < 5 ? Material.WATER : l.get(r.nextInt(l.size())));
            }
        }
    }

    static final class Islands extends Empty {
        @Override public void generateNoise(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            SimplexOctaveGenerator a = new SimplexOctaveGenerator(w.getSeed(), 4), b = new SimplexOctaveGenerator(w.getSeed() + 1, 3);
            a.setScale(0.012);
            b.setScale(0.03);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int wx = cx * 16 + x, wz = cz * 16 + z;
                double v = a.noise(wx, wz, 0.5, 0.5, true) - 0.15;
                if (v <= 0) continue;
                int top = 95 + (int) (b.noise(wx, wz, 0.5, 0.5, true) * 8), depth = 1 + (int) (v * 60);
                for (int i = 0; i <= depth; i++) {
                    Material m = i == 0 ? Material.GRASS_BLOCK : i < 4 ? Material.DIRT : Palette.ore(r);
                    d.setBlock(x, top - i, z, m);
                }
            }
        }

        @Override public boolean shouldGenerateDecorations() { return true; }
        @Override public boolean shouldGenerateMobs() { return true; }
        @Override public int getBaseHeight(WorldInfo w, Random r, int x, int z, HeightMap h) { return 95; }
    }

    static final class RandomChunks extends ChunkGenerator {
        @Override public void generateNoise(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            Material m = Palette.SOLID.get(new Random(w.getSeed() ^ cx * 341873128712L ^ cz * 132897987541L).nextInt(Palette.SOLID.size()));
            SimplexOctaveGenerator n = new SimplexOctaveGenerator(w.getSeed(), 4);
            n.setScale(0.01);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                d.setBlock(x, d.getMinHeight(), z, Material.BEDROCK);
                d.setRegion(x, d.getMinHeight() + 1, z, x + 1, 68 + (int) (n.noise(cx * 16 + x, cz * 16 + z, 0.5, 0.5, true) * 10), z + 1, m);
            }
        }

        @Override public boolean shouldGenerateStructures() { return true; }
        @Override public boolean shouldGenerateMobs() { return true; }
        @Override public int getBaseHeight(WorldInfo w, Random r, int x, int z, HeightMap h) { return 68; }
    }

    static final class Layers extends ChunkGenerator {
        @Override public void generateNoise(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            Random s = new Random(w.getSeed());
            d.setRegion(0, d.getMinHeight(), 0, 16, d.getMinHeight() + 1, 16, Material.BEDROCK);
            for (int y = d.getMinHeight() + 1; y < 64; y++) d.setRegion(0, y, 0, 16, y + 1, 16, Palette.SOLID.get(s.nextInt(Palette.SOLID.size())));
        }

        @Override public boolean shouldGenerateStructures() { return true; }
        @Override public boolean shouldGenerateMobs() { return true; }
        @Override public int getBaseHeight(WorldInfo w, Random r, int x, int z, HeightMap h) { return 64; }
    }

    static final class Maze extends ChunkGenerator {
        @Override public void generateNoise(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            d.setRegion(0, d.getMinHeight(), 0, 16, d.getMinHeight() + 1, 16, Material.BEDROCK);
            d.setRegion(0, d.getMinHeight() + 1, 0, 16, 60, 16, Material.STONE);
            d.setRegion(0, 60, 0, 16, 64, 16, Material.DIRT);
            d.setRegion(0, 64, 0, 16, 65, 16, Material.GRASS_BLOCK);
            // Binärbaum-Labyrinth: jede 8er-Zelle öffnet genau eine Wand nach Norden oder Westen.
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int gx = cx * 16 + x, gz = cz * 16 + z, mx = Math.floorMod(gx, 8), mz = Math.floorMod(gz, 8);
                if (mx != 0 && mz != 0) continue;
                int zx = Math.floorDiv(gx, 8), zz = Math.floorDiv(gz, 8);
                boolean north = new Random(w.getSeed() ^ zx * 73856093L ^ zz * 19349663L).nextBoolean();
                boolean open = mx == 0 && mz != 0 && !north || mz == 0 && mx != 0 && north;
                if (!open) d.setRegion(x, 65, z, x + 1, 80, z + 1, Material.BEDROCK);
            }
        }

        @Override public boolean shouldGenerateDecorations() { return true; }
        @Override public boolean shouldGenerateStructures() { return true; }
        @Override public boolean shouldGenerateMobs() { return true; }
        @Override public int getBaseHeight(WorldInfo w, Random r, int x, int z, HeightMap h) { return 65; }
    }

    static final class Caves extends Vanilla {
        Caves() { super(false); }

        @Override public void generateSurface(WorldInfo w, Random r, int cx, int cz, ChunkData d) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                for (int y = d.getMaxHeight() - 1; y > 40; y--) {
                    if (y >= 140) d.setBlock(x, y, z, y == 140 ? Material.BEDROCK : Material.AIR);
                    else if (!d.getType(x, y, z).isSolid()) d.setBlock(x, y, z, Material.STONE);
                }
            }
        }
    }

    static final class Palette {
        static final List<Material> SOLID = Arrays.stream(Material.values()).filter(m -> !m.isLegacy() && m.isBlock() && m.isOccluding() && !m.hasGravity())
                .filter(m -> !m.name().matches("BEDROCK|.*COMMAND.*|STRUCTURE.*|JIGSAW|BARRIER|TEST.*|.*SPAWNER|VAULT|INFESTED.*|REINFORCED.*|.*SHULKER_BOX|TNT|.*FURNACE|SMOKER|.*GRATE")).toList();
        static final List<Material> GRID = new ArrayList<>(SOLID);

        static {
            // Damit Skygrid spielbar bleibt: häufige Grundstoffe und Pflanzen mehrfach.
            for (int i = 0; i < 25; i++) Collections.addAll(GRID, Material.STONE, Material.DIRT, Material.OAK_LOG, Material.GRASS_BLOCK, Material.COAL_ORE, Material.IRON_ORE);
            for (int i = 0; i < 4; i++) Collections.addAll(GRID, Material.DIAMOND_ORE, Material.END_PORTAL_FRAME, Material.OBSIDIAN, Material.CHEST, Material.MELON, Material.NETHER_BRICKS);
        }

        static Material ore(Random r) {
            int i = r.nextInt(200);
            return i < 8 ? Material.COAL_ORE : i < 14 ? Material.IRON_ORE : i < 16 ? Material.GOLD_ORE : i == 16 ? Material.DIAMOND_ORE : i < 20 ? Material.REDSTONE_ORE : i == 20 ? Material.LAPIS_ORE : Material.STONE;
        }
    }
}
