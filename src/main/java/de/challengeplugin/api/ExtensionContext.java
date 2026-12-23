package de.challengeplugin.api;

import de.challengeplugin.ChallengePlugin;
import de.challengeplugin.content.Actions;
import de.challengeplugin.content.Triggers;
import de.challengeplugin.core.*;
import de.challengeplugin.world.ExtraWorld;
import de.challengeplugin.world.Generators;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** Alles, was eine Erweiterung anmelden kann. IDs bekommen automatisch "&lt;erweiterung&gt;_" vorangestellt. */
public final class ExtensionContext {
    private final ChallengePlugin plugin = ChallengePlugin.get();
    private final String id;
    private final List<Runnable> undo = new ArrayList<>();
    private int count;

    ExtensionContext(String id) { this.id = id; }

    /** Neue Challenge oder Regel; im setup Einstellungen und Verhalten anmelden. */
    public Challenge challenge(Category category, String key, String name, Material icon, String description, Consumer<Challenge> setup) {
        Challenge c = new Challenge(category, id(key), name, icon, description);
        setup.accept(c);
        return add(c);
    }

    /** Neues Ziel für die Zielauswahl. */
    public Goal goal(Goal.Group group, String key, String name, Material icon, String description, Consumer<Goal> setup) {
        Goal g = new Goal(group, id(key), name, icon, description);
        setup.accept(g);
        return add(g);
    }

    <T extends Challenge> T add(T c) {
        plugin.challenges.register(c);
        undo.add(() -> plugin.challenges.unregister(c));
        count++;
        return c;
    }

    /** Neuer Auslöser für den Baukasten und YAML-Erweiterungen. */
    public void trigger(String key, String name, Material icon, int every, BiConsumer<Challenge, Consumer<Player>> install) {
        Triggers.add(new Triggers.Trigger(id(key), name, name, icon, every, install));
        undo.add(() -> Triggers.remove(id(key)));
        count++;
    }

    /** Neue Aktion für den Baukasten; unit ist null, wenn sie keinen Wert braucht. */
    public void action(String key, String name, Material icon, String unit, int def, Actions.Run run) {
        Actions.add(new Actions.Action(id(key), name, icon, unit, def, run));
        undo.add(() -> Actions.remove(id(key)));
        count++;
    }

    /** Neuer Weltgenerator; platform legt eine Startinsel an. */
    public void generator(String key, String name, Material icon, String description, Supplier<org.bukkit.generator.ChunkGenerator> gen, boolean platform) {
        Generators.add(new Generators.Type(id(key), name, icon, description, gen, w -> {}, platform));
        undo.add(() -> Generators.remove(id(key)));
        count++;
    }

    /** Neues Minispiel für die Extra-Welt. */
    public void minigame(String key, Supplier<ExtraWorld.Game> game) {
        plugin.extra.types.put(id(key), game);
        undo.add(() -> plugin.extra.types.remove(id(key)));
        count++;
    }

    /** Übersetzungen: deutscher Text → Text in der angegebenen Sprache. */
    public void translations(String lang, Map<String, String> texts) { Lang.addExtension(lang, texts); }

    /** Eigener Ordner für Dateien der Erweiterung. */
    public File dataFolder() {
        File f = new File(plugin.getDataFolder(), "erweiterungen/" + id);
        f.mkdirs();
        return f;
    }

    public ChallengePlugin plugin() { return plugin; }

    public Logger logger() { return Logger.getLogger("ChallengePlugin/" + id); }

    String id(String key) { return id + "_" + key; }

    int count() { return count; }

    void undoAll() {
        for (Runnable r : Compat.reversed(undo)) r.run();
        undo.clear();
    }
}
