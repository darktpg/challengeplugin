package de.challengeplugin.core;

import de.challengeplugin.ChallengePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class Util {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<dark_gray>[<gold>Challenge</gold>]</dark_gray> <gray>";
    /** Während Challenge-Schaden läuft, dürfen Schaden-Challenges nicht erneut auslösen. */
    public static boolean inner;
    /** Todesursachen, die eine Challenge selbst gesetzt hat. */
    public static final Map<UUID, String> reasons = new HashMap<>();

    private Util() {}

    /** Übersetzt den Text, setzt {0}, {1} ... ein und wertet MiniMessage aus. */
    public static Component mm(String s, Object... args) { return MM.deserialize(Lang.t(s, args)); }

    static String serialize(Component c) { return MM.serialize(c); }

    /** Für Item-Namen und Lore: ohne die automatische Kursivschrift. */
    public static Component plain(String s, Object... args) { return mm(s, args).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE); }

    public static Component plain(Component c) { return c.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE); }

    public static void say(String s, Object... args) { say(mm("<gray>" + Lang.t(s, args))); }

    public static void say(Component c) { Bukkit.broadcast(mm(PREFIX).append(c)); }

    public static void tell(org.bukkit.command.CommandSender p, String s, Object... args) { p.sendMessage(mm(PREFIX).append(mm("<gray>" + Lang.t(s, args)))); }

    public static void title(Player p, Component big, Component small, int seconds) {
        p.showTitle(Title.title(big, small, Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(seconds), Duration.ofMillis(500))));
    }

    public static void title(Player p, String big, String small, int seconds) { title(p, mm(big), mm(small), seconds); }

    public static void sound(Player p, Sound s, float pitch) { p.playSound(p.getLocation(), s, 1, pitch); }

    public static int rnd(int min, int max) { return min >= max ? min : ThreadLocalRandom.current().nextInt(min, max + 1); }

    public static double rnd(double min, double max) { return min + ThreadLocalRandom.current().nextDouble() * (max - min); }

    public static boolean chance(int percent) { return ThreadLocalRandom.current().nextInt(100) < percent; }

    public static <T> T pick(List<T> l) { return l.get(ThreadLocalRandom.current().nextInt(l.size())); }

    @SafeVarargs public static <T> T pick(T... a) { return a[ThreadLocalRandom.current().nextInt(a.length)]; }

    public static void later(int ticks, Runnable r) { Bukkit.getScheduler().runTaskLater(ChallengePlugin.get(), r, Math.max(1, ticks)); }

    /** Spieler, für die Challenges gerade gelten. */
    public static boolean active(Player p) {
        ChallengePlugin pl = ChallengePlugin.get();
        return pl.timer.running() && p.isOnline() && !p.isDead()
                && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) && !pl.extra.inside(p);
    }

    public static List<Player> players() {
        List<Player> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (active(p)) l.add(p);
        return l;
    }

    public static void hurt(Player p, double amount, String reason) {
        if (amount <= 0 || !active(p)) return;
        boolean before = inner;
        inner = true;
        reasons.put(p.getUniqueId(), reason);
        try {
            p.setNoDamageTicks(0);
            // Ohne Quelle ist es allgemeiner Schaden, der Rüstung ignoriert.
            p.damage(amount);
        } finally {
            inner = before;
            reasons.remove(p.getUniqueId());
        }
    }

    public static void kill(Player p, String reason) {
        if (!active(p)) return;
        boolean before = inner;
        inner = true;
        reasons.put(p.getUniqueId(), reason);
        try {
            p.setHealth(0);
        } finally {
            inner = before;
            reasons.remove(p.getUniqueId());
        }
    }

    public static void give(Player p, ItemStack... items) {
        for (ItemStack rest : p.getInventory().addItem(items).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }

    public static boolean empty(ItemStack i) { return i == null || i.getType().isAir() || i.getAmount() <= 0; }

    /** Alles, was ein Spieler gerade besitzt, inklusive Rüstung, Zweithand und Cursor. */
    public static List<ItemStack> items(Player p) {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack i : p.getInventory().getContents()) if (!empty(i)) l.add(i);
        if (!empty(p.getItemOnCursor())) l.add(p.getItemOnCursor());
        return l;
    }

    /** Blöcke, die Challenges nicht anfassen dürfen (Portale, Bedrock ...). */
    public static boolean protectedBlock(Material m) {
        return switch (m) {
            case BEDROCK, END_PORTAL, END_PORTAL_FRAME, NETHER_PORTAL, END_GATEWAY, BARRIER, COMMAND_BLOCK, SPAWNER, DRAGON_EGG -> true;
            default -> false;
        };
    }

    public static Block ground(Player p) { return p.getLocation().subtract(0, 0.2, 0).getBlock(); }

    public static String time(long s) {
        long d = s / 86400, h = s / 3600 % 24, m = s / 60 % 60;
        s %= 60;
        if (d > 0) return String.format("%dd %02d:%02d:%02d", d, h, m, s);
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    /** Liest "1h30m", "90m", "45s", "2d" oder eine reine Sekundenzahl; -1 bei Fehlern. */
    public static long parseTime(String s) {
        s = s.toLowerCase();
        if (s.matches("\\d{1,9}")) return Long.parseLong(s);
        if (!s.matches("(\\d{1,6}[dhms])+")) return -1;
        long total = 0;
        var m = java.util.regex.Pattern.compile("(\\d+)([dhms])").matcher(s);
        while (m.find()) total += Long.parseLong(m.group(1)) * switch (m.group(2)) { case "d" -> 86400; case "h" -> 3600; case "m" -> 60; default -> 1; };
        return total;
    }

    /** Sicherer Platz an der Oberfläche oder, in Dimensionen mit Decke, in einer Höhle. */
    public static Location safe(World w, int x, int z) {
        if (w.getEnvironment() != World.Environment.NETHER) {
            Block b = w.getHighestBlockAt(x, z);
            return b.getType().isAir() ? null : b.getLocation().add(0.5, 1, 0.5);
        }
        for (int y = 110; y > 32; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType().isAir() && b.getRelative(0, 1, 0).getType().isAir() && b.getRelative(0, -1, 0).isSolid()) return b.getLocation().add(0.5, 0, 0.5);
        }
        return null;
    }

    public static void randomTeleport(Player p, int radius) {
        World w = p.getWorld();
        int x = p.getLocation().getBlockX() + rnd(-radius, radius), z = p.getLocation().getBlockZ() + rnd(-radius, radius);
        w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(c -> {
            Location l = safe(w, x, z);
            if (l != null && p.isOnline() && p.getWorld() == w && !ChallengePlugin.get().extra.inside(p)) p.teleport(l);
        });
    }
}
