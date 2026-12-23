package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.*;

/** Teams für Battles und Wettrennen. Wer in keinem Team ist, spielt allein. */
public final class Teams {
    public enum Color {
        ROT("Rot", NamedTextColor.RED, Material.RED_WOOL), BLAU("Blau", NamedTextColor.BLUE, Material.BLUE_WOOL),
        GRUEN("Grün", NamedTextColor.GREEN, Material.LIME_WOOL), GELB("Gelb", NamedTextColor.YELLOW, Material.YELLOW_WOOL),
        LILA("Lila", NamedTextColor.DARK_PURPLE, Material.PURPLE_WOOL), TUERKIS("Türkis", NamedTextColor.AQUA, Material.CYAN_WOOL),
        ORANGE("Orange", NamedTextColor.GOLD, Material.ORANGE_WOOL), PINK("Pink", NamedTextColor.LIGHT_PURPLE, Material.PINK_WOOL);

        public final String title;
        public final NamedTextColor color;
        public final Material wool;

        Color(String title, NamedTextColor color, Material wool) {
            this.title = title;
            this.color = color;
            this.wool = wool;
        }
    }

    private final ChallengePlugin plugin;

    public Teams(ChallengePlugin plugin) { this.plugin = plugin; }

    public Color of(UUID id) {
        String s = plugin.store.state.getString("teams." + id);
        if (s == null) return null;
        try { return Color.valueOf(s); } catch (IllegalArgumentException e) { return null; }
    }

    public void set(Player p, Color c) { set(p.getUniqueId(), c); }

    public void set(UUID id, Color c) { plugin.store.state.set("teams." + id, c == null ? null : c.name()); }

    /** Verteilt alle Online-Spieler zufällig auf die gewünschte Zahl an Teams. */
    public void shuffle(int teams) {
        List<Player> l = new ArrayList<>(Bukkit.getOnlinePlayers());
        Collections.shuffle(l);
        for (int i = 0; i < l.size(); i++) set(l.get(i), Color.values()[i % teams]);
    }

    /** Schlüssel der Wertungseinheit: Teamname oder Spieler-UUID. */
    public String unit(Player p) { return unit(p.getUniqueId()); }

    public String unit(UUID id) {
        Color c = of(id);
        return c == null ? id.toString() : c.name();
    }

    public List<Player> members(String unit) {
        List<Player> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (unit(p).equals(unit)) l.add(p);
        return l;
    }

    public Component name(String unit) {
        for (Color c : Color.values()) if (c.name().equals(unit)) return Util.mm("Team {0}", Lang.t(c.title)).color(c.color);
        try {
            OfflinePlayer o = Bukkit.getOfflinePlayer(UUID.fromString(unit));
            return Component.text(o.getName() == null ? "?" : o.getName(), NamedTextColor.GOLD);
        } catch (IllegalArgumentException e) {
            return Component.text(unit);
        }
    }
}
