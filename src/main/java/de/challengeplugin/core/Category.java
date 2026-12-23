package de.challengeplugin.core;

import org.bukkit.Material;

public enum Category {
    WELT("Welteinfluss", Material.GRASS_BLOCK, "Bedrock-Wände, Tsunamis, Amboss-Regen, Snake"),
    RANDOMIZER("Randomizer", Material.DROPPER, "Blöcke, Rezepte, Mobs, Kisten - alles durcheinander"),
    ENTITIES("Entities", Material.CREEPER_HEAD, "Mobs mit ganz eigenen Regeln"),
    SCHADEN("Schaden", Material.IRON_SWORD, "Schaden für alltägliche Dinge"),
    BEWEGUNG("Bewegung", Material.LEATHER_BOOTS, "Laufen will gelernt sein"),
    INVENTAR("Inventar", Material.CHEST, "Items verschwinden, tauschen, fehlen"),
    EFFEKTE("Effekte", Material.BREWING_STAND, "Trankeffekte an allem gekoppelt"),
    FORCE("Zwischenziele", Material.TARGET, "Erreiche das Ziel rechtzeitig oder stirb"),
    LIMIT("Limitierte Zeit", Material.CLOCK, "Countdown pro Biom, Höhe, Chunk ..."),
    EXTRA("Extra Welt", Material.WATER_BUCKET, "MLGs, Jump and Run und Minispiele"),
    SONSTIGE("Sonstige", Material.SPYGLASS, "Kein Essen, Quiz, null Herzen"),
    EIGENE("Eigene Challenges", Material.CRAFTING_TABLE, "Baue Auslöser und Aktion selbst zusammen"),

    R_SCHWIERIGKEIT("Schwierigkeit", Material.WITHER_SKELETON_SKULL, "Herzen, Regeneration, Schaden"),
    R_KONSEQUENZEN("Konsequenzen", Material.TOTEM_OF_UNDYING, "Was beim Tod passiert"),
    R_NUETZLICH("Nützliches", Material.DIAMOND_PICKAXE, "CutClean, Timber, Rucksack"),
    R_ANZEIGEN("Anzeigen", Material.OAK_SIGN, "Leben, Koordinaten, Schadenslog"),
    R_SPIELER("Spielerinteraktionen", Material.PLAYER_HEAD, "PvP, geteilte Herzen, Glow"),
    R_EINSCHRAENKUNG("Einschränkungen", Material.BARRIER, "Kein Crafting, keine Rüstung ..."),

    ZIEL("Ziel", Material.DRAGON_EGG, "");

    public final String title, desc;
    public final Material icon;

    Category(String title, Material icon, String desc) {
        this.title = title;
        this.icon = icon;
        this.desc = desc;
    }

    public boolean isRule() { return name().startsWith("R_"); }
}
