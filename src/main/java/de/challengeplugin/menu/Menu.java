package de.challengeplugin.menu;

import de.challengeplugin.core.Compat;
import de.challengeplugin.core.Util;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.Consumer;

/** Ein Kisten-Menü. Unterklassen zeichnen in {@link #draw}; jeder Slot kann eine Klickaktion haben. */
public abstract class Menu implements InventoryHolder {
    public final Player player;
    private final Inventory inv;
    private final Map<Integer, Consumer<ClickType>> clicks = new HashMap<>();
    protected int page;

    protected Menu(Player player, int rows, Component title) {
        this.player = player;
        this.inv = Bukkit.createInventory(this, rows * 9, title);
    }

    @Override public Inventory getInventory() { return inv; }

    protected abstract void draw();

    public void open() {
        refresh();
        player.openInventory(inv);
    }

    public void refresh() {
        inv.clear();
        clicks.clear();
        draw();
        ItemStack pane = item(Material.GRAY_STAINED_GLASS_PANE, Component.empty());
        for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, pane);
    }

    protected void set(int slot, ItemStack i, Consumer<ClickType> click) {
        inv.setItem(slot, i);
        if (click != null) clicks.put(slot, click);
    }

    protected void back(int slot, Runnable to) {
        set(slot, item(Material.ARROW, Util.plain("<yellow>« Zurück")), c -> to.run());
    }

    /** Zeichnet eine Liste in die ersten fünf Reihen, mit Blättern in der letzten. */
    protected <T> void list(List<T> all, java.util.function.BiConsumer<Integer, T> put) {
        int per = 45, pages = Math.max(1, (all.size() + per - 1) / per);
        page = Compat.clamp(page, 0, pages - 1);
        for (int i = 0; i < per && page * per + i < all.size(); i++) put.accept(i, all.get(page * per + i));
        if (page > 0) set(48, item(Material.SPECTRAL_ARROW, Util.plain("<yellow>« Seite {0}", page)), c -> { page--; refresh(); });
        if (page < pages - 1) set(50, item(Material.SPECTRAL_ARROW, Util.plain("<yellow>Seite {0} »", page + 2)), c -> { page++; refresh(); });
    }

    protected boolean admin() {
        if (player.hasPermission("challenges.admin")) return true;
        Util.tell(player, "<red>Dafür brauchst du das Recht <white>challenges.admin</white>.");
        Util.sound(player, Sound.ENTITY_VILLAGER_NO, 1);
        return false;
    }

    public static ItemStack item(Material m, Component name, Component... lore) { return item(m, name, List.of(lore)); }

    public static ItemStack item(Material m, Component name, List<Component> lore) {
        ItemStack i = new ItemStack(m.isItem() ? m : Material.PAPER);
        i.editMeta(meta -> {
            meta.displayName(Util.plain(name));
            meta.lore(lore.stream().map(Util::plain).toList());
            meta.addItemFlags(ItemFlag.values());
        });
        return i;
    }

    public static ItemStack glow(ItemStack i, boolean on) {
        if (on) i.editMeta(m -> Compat.glint(m));
        return i;
    }

    /** Bricht Text an Wortgrenzen um, damit die Lore lesbar bleibt. */
    public static List<Component> wrap(String color, String text) {
        List<Component> l = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        for (String w : text.split(" ")) {
            if (b.length() + w.length() > 38 && !b.isEmpty()) {
                l.add(Util.mm(color + b));
                b.setLength(0);
            }
            b.append(b.isEmpty() ? "" : " ").append(w);
        }
        if (!b.isEmpty()) l.add(Util.mm(color + b));
        return l;
    }

    public static final class Clicks implements Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        public void click(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu m)) return;
            // Alles abbrechen: auch Shift-Klick, Zifferntasten und Doppelklick dürfen nichts verschieben.
            e.setCancelled(true);
            if (e.getClickedInventory() != m.inv || !(e.getWhoClicked() instanceof Player p)) return;
            Consumer<ClickType> c = m.clicks.get(e.getSlot());
            if (c == null) return;
            Util.sound(p, Sound.UI_BUTTON_CLICK, 1.2f);
            ClickType type = e.getClick();
            // Fenster dürfen nicht mitten im Klick-Event geöffnet oder geschlossen werden.
            Util.later(1, () -> { if (p.isOnline() && p.getOpenInventory().getTopInventory() == m.inv) c.accept(type); });
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void drag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true); }
    }
}
