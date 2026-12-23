package de.challengeplugin.content;

import de.challengeplugin.core.Compat;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.generator.structure.Structure;

import java.util.*;

/** Bauwerke zum Suchen; Varianten wie die fünf Dorfarten zählen als eins. */
final class Structures {
    record Kind(String key, String name, int level, Material icon, List<String> ids) {}

    private static final Map<String, Kind> ALL = new LinkedHashMap<>();

    static {
        add("DORF", "Dorf", 0, Material.BELL, "village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga");
        add("PORTAL", "Ruiniertes Portal", 0, Material.CRYING_OBSIDIAN, "ruined_portal", "ruined_portal_desert", "ruined_portal_jungle", "ruined_portal_swamp", "ruined_portal_mountain", "ruined_portal_ocean", "ruined_portal_nether");
        add("MINE", "Verlassene Mine", 0, Material.RAIL, "mineshaft", "mineshaft_mesa");
        add("WRACK", "Schiffswrack", 0, Material.OAK_BOAT, "shipwreck", "shipwreck_beached");
        add("OZEANRUINE", "Ozeanruine", 0, Material.MOSSY_STONE_BRICKS, "ocean_ruin_cold", "ocean_ruin_warm");
        add("AUSSENPOSTEN", "Plünderer-Außenposten", 1, Material.CROSSBOW, "pillager_outpost");
        add("WUESTENTEMPEL", "Wüstentempel", 1, Material.CHISELED_SANDSTONE, "desert_pyramid");
        add("DSCHUNGELTEMPEL", "Dschungeltempel", 1, Material.MOSSY_COBBLESTONE, "jungle_pyramid");
        add("IGLU", "Iglu", 1, Material.SNOW_BLOCK, "igloo");
        add("HUETTE", "Sumpfhütte", 1, Material.CAULDRON, "swamp_hut");
        add("NETHERFESTUNG", "Netherfestung", 1, Material.NETHER_BRICKS, "fortress");
        add("BASTION", "Bastion", 1, Material.GILDED_BLACKSTONE, "bastion_remnant");
        add("STRONGHOLD", "Endportal-Festung", 1, Material.ENDER_EYE, "stronghold");
        add("KAMMERN", "Prüfungskammern", 1, Material.COPPER_BLOCK, "trial_chambers");
        add("MONUMENT", "Ozeanmonument", 2, Material.PRISMARINE, "monument");
        add("ANWESEN", "Waldanwesen", 2, Material.DARK_OAK_LOG, "mansion");
        add("ANTIKE_STADT", "Antike Stadt", 2, Material.SCULK_CATALYST, "ancient_city");
        add("PFADRUINE", "Pfadruinen", 2, Material.BRUSH, "trail_ruins");
        add("ENDSTADT", "Endstadt", 2, Material.PURPUR_BLOCK, "end_city");
    }

    private Structures() {}

    private static void add(String key, String name, int level, Material icon, String... ids) { ALL.put(key, new Kind(key, name, level, icon, List.of(ids))); }

    static Collection<Kind> all() { return ALL.values(); }

    static Kind get(String key) { return ALL.get(key); }

    private static List<Structure> known(Kind k) { return k.ids.stream().map(i -> Registry.STRUCTURE.get(NamespacedKey.minecraft(i))).filter(Objects::nonNull).toList(); }

    /** Nur Bauwerke, die diese Minecraft-Version kennt. */
    static List<String> keys(int level) { return ALL.values().stream().filter(k -> k.level <= level && !known(k).isEmpty()).map(Kind::key).toList(); }

    private record Checked(String key, int tick, boolean result) {}

    private static final Map<UUID, Checked> LAST = new HashMap<>();

    /** Das Ergebnis gilt zwei Sekunden, denn die Suche ist auf alten Versionen teuer. */
    static boolean inside(Player p, String key) {
        int now = org.bukkit.Bukkit.getCurrentTick();
        Checked c = LAST.get(p.getUniqueId());
        if (c == null || !c.key.equals(key) || now - c.tick >= 40) LAST.put(p.getUniqueId(), c = new Checked(key, now, Compat.inStructure(p, known(get(key)))));
        return c.result;
    }
}
