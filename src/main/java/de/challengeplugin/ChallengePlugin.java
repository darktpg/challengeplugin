package de.challengeplugin;

import de.challengeplugin.api.Extensions;
import de.challengeplugin.content.*;
import de.challengeplugin.core.*;
import de.challengeplugin.menu.ChatInput;
import de.challengeplugin.menu.Menu;
import de.challengeplugin.world.ExtraWorld;
import de.challengeplugin.world.Generators;
import de.challengeplugin.world.Worlds;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public final class ChallengePlugin extends JavaPlugin {
    private static ChallengePlugin instance;

    public Store store;
    public BlockQueue queue;
    public Teams teams;
    public Worlds worlds;
    public ExtraWorld extra;
    public Game game;
    public GameTimer timer;
    public ChallengeManager challenges;
    public Extensions extensions;
    public RoundStats stats;
    public Presets presets;
    public de.challengeplugin.web.WebServer web;

    public static ChallengePlugin get() { return instance; }

    @Override
    public void onLoad() {
        instance = this;
        Worlds.deletePending(getDataFolder(), Bukkit.getWorldContainer(), getLogger());
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new Store(this);
        queue = new BlockQueue(this);
        teams = new Teams(this);
        worlds = new Worlds(this);
        extra = new ExtraWorld(this);
        game = new Game(this);
        challenges = new ChallengeManager(this);
        timer = new GameTimer(this);
        extensions = new Extensions(this);
        web = new de.challengeplugin.web.WebServer(this);
        stats = new RoundStats(this);
        Perm.register();
        loadLanguage(store.settings.getString("sprache", getConfig().getString("sprache", "de")));

        Generators.register();
        Triggers.register();
        Actions.register();
        Goals.register(challenges);
        ForceBattles.register(challenges);
        SpecialGoals.register(challenges);
        WorldChallenges.register(challenges);
        Randomizers.register(challenges);
        EntityChallenges.register(challenges);
        DamageChallenges.register(challenges);
        MoveChallenges.register(challenges);
        InventoryChallenges.register(challenges);
        EffectChallenges.register(challenges);
        ForceChallenges.register(challenges);
        LimitChallenges.register(challenges);
        ExtraChallenges.register(challenges, extra);
        MiscChallenges.register(challenges);
        Roles.register(challenges);
        Rules.register(challenges);

        extensions.load();
        loadCustom();
        worlds.loadAll();
        challenges.loadAll();
        presets = new Presets(this);

        var pm = getServer().getPluginManager();
        pm.registerEvents(new Menu.Clicks(), this);
        pm.registerEvents(new ChatInput(), this);
        pm.registerEvents(extra, this);
        pm.registerEvents(worlds, this);
        pm.registerEvents(game, this);
        pm.registerEvents(stats, this);
        Commands cmd = new Commands(this);
        for (String c : getDescription().getCommands().keySet()) {
            getCommand(c).setExecutor(cmd);
            getCommand(c).setTabCompleter(cmd);
        }
        web.start();
        getServer().getScheduler().runTaskTimer(this, () -> { stats.save(); store.flush(); }, 100, 100);
        Lang.writeTemplate(this, texts());
        getLogger().info(challenges.all().stream().filter(c -> !(c instanceof Goal)).count() + " Challenges und Regeln, "
                + challenges.all().stream().filter(c -> c instanceof Goal).count() + " Ziele, " + Generators.all().size() + " Weltgeneratoren geladen.");
        if (!challenges.skipped.isEmpty()) getLogger().info("Nicht verfügbar in Minecraft " + Bukkit.getMinecraftVersion() + ": " + String.join(", ", challenges.skipped));
    }

    @Override
    public void onDisable() {
        if (store == null) return;
        if (web != null) web.stop();
        if (extra != null) extra.close();
        if (extensions != null) extensions.unload();
        if (challenges != null) challenges.disableAll();
        if (worlds != null) worlds.onShutdown();
        if (stats != null) stats.save();
        Perm.unregister();
        store.close();
    }

    public void loadLanguage(String lang) {
        if (Lang.load(this, lang)) return;
        getLogger().warning("Unbekannte Sprache '" + lang + "', es bleibt bei Deutsch.");
        Lang.load(this, "de");
    }

    /** Lädt config.yml, Sprache, Erweiterungen und eigene Challenges neu. */
    public void reload() {
        reloadConfig();
        timer.loadColors();
        extensions.unload();
        extensions.load();
        loadLanguage(store.settings.getString("sprache", getConfig().getString("sprache", "de")));
        for (Challenge c : List.copyOf(challenges.in(Category.EIGENE))) challenges.unregister(c);
        loadCustom();
    }

    public void loadCustom() {
        ConfigurationSection s = store.custom.getConfigurationSection("challenges");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            try {
                challenges.register(Blueprint.build(Category.EIGENE, "eigene_" + id, s.getConfigurationSection(id)));
            } catch (RuntimeException e) {
                getLogger().log(Level.WARNING, "Eigene Challenge '" + id + "' ist fehlerhaft: " + e.getMessage());
            }
        }
    }

    /** Alle Namen und Beschreibungen für die Sprachvorlage. */
    private List<String> texts() {
        List<String> l = new ArrayList<>();
        for (Challenge c : challenges.all()) {
            if (c.category == Category.EIGENE) continue;
            l.add(c.name);
            l.add(c.desc);
            for (Setting s : c.settings) {
                l.add(s.name);
                l.add(s.unit);
                if (s.choices != null) l.addAll(List.of(s.choices));
            }
        }
        for (Category c : Category.values()) { l.add(c.title); l.add(c.desc); }
        for (Goal.Group g : Goal.Group.values()) l.add(g.title);
        for (Teams.Color c : Teams.Color.values()) l.add(c.title);
        for (Triggers.Trigger t : Triggers.all()) l.add(t.name());
        for (Actions.Action a : Actions.all()) { l.add(a.name()); if (a.unit() != null) l.add(a.unit()); }
        for (Generators.Type g : Generators.all()) { l.add(g.name()); l.add(g.desc()); }
        return l;
    }
}
