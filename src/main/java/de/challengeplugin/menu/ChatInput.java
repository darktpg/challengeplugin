package de.challengeplugin.menu;

import de.challengeplugin.core.Util;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Fängt Chatnachrichten ab, wenn ein Menü oder eine Challenge auf eine Antwort wartet. */
public final class ChatInput implements Listener {
    private static final Map<UUID, Predicate<String>> WAITING = new ConcurrentHashMap<>();

    /** Nimmt genau die nächste Nachricht. */
    public static void ask(Player p, String prompt, Consumer<String> answer) {
        p.closeInventory();
        Util.tell(p, prompt);
        WAITING.put(p.getUniqueId(), s -> { answer.accept(s); return true; });
    }

    /** Liest so lange mit, bis check true liefert oder {@link #cancel} kommt. */
    public static void listen(Player p, Predicate<String> check) { WAITING.put(p.getUniqueId(), check); }

    public static void cancel(Player p) { WAITING.remove(p.getUniqueId()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Predicate<String> c = WAITING.get(p.getUniqueId());
        if (c == null) return;
        e.setCancelled(true);
        String s = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Util.later(1, () -> { if (WAITING.get(p.getUniqueId()) == c && c.test(s)) WAITING.remove(p.getUniqueId(), c); });
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) { WAITING.remove(e.getPlayer().getUniqueId()); }
}
