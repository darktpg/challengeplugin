package de.challengeplugin;

import de.challengeplugin.content.Actions;
import de.challengeplugin.content.Roles;
import de.challengeplugin.content.Rules;
import de.challengeplugin.content.Triggers;
import de.challengeplugin.core.*;
import de.challengeplugin.menu.Menus;
import de.challengeplugin.world.Generators;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Stream;

final class Commands implements TabExecutor {
    private final ChallengePlugin plugin;

    Commands(ChallengePlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        switch (cmd.getName()) {
            case "challenges" -> challenges(s, a);
            case "timer" -> timer(s, a);
            case "goal" -> { if (Perm.check(s, "use.overview") && player(s) instanceof Player p) new Menus.Entries(p).open(); }
            case "joker" -> {
                if (!Perm.check(s, "use.joker") || !(player(s) instanceof Player p)) return true;
                Goal g = plugin.challenges.goal();
                if (g.joker == null) Util.tell(p, "<red>Joker gibt es nur in Force Battles.");
                else g.joker.test(p);
            }
            case "skip" -> {
                if (!Perm.check(s, "manage.skip")) return true;
                Goal g = plugin.challenges.goal();
                if (g.skip == null || !plugin.timer.running()) Util.tell(s, "<red>Hier gibt es gerade nichts zu überspringen.");
                else g.skip.run();
            }
            case "backpack" -> { if (Perm.check(s, "use.backpack") && player(s) instanceof Player p) Rules.Backpack.open(p); }
            case "teams" -> { if (Perm.check(s, "use.teams") && player(s) instanceof Player p) new Menus.TeamMenu(p).open(); }
            case "position" -> { if (Perm.check(s, "use.position")) position(s, a); }
            case "rolle" -> { if (Perm.check(s, "use.roles") && player(s) instanceof Player p) Roles.show(p); }
            case "sabotage" -> { if (Perm.check(s, "use.roles") && player(s) instanceof Player p) Roles.sabotage(p); }
            case "abstimmen" -> { if (Perm.check(s, "use.roles") && player(s) instanceof Player p) Roles.vote(p, a.length == 0 ? "" : a[0]); }
            default -> { return false; }
        }
        return true;
    }

    private static org.bukkit.entity.Entity player(CommandSender s) {
        if (s instanceof Player p) return p;
        Util.tell(s, "<red>Das geht nur im Spiel.");
        return null;
    }

    private void challenges(CommandSender s, String[] a) {
        if (a.length == 0) {
            if (Perm.check(s, "use.menu") && player(s) instanceof Player p) new Menus.Main(p).open();
            return;
        }
        String sub = a[0].toLowerCase();
        Challenge named = a.length < 2 ? null : plugin.challenges.get(a[1]);
        if (sub.equals("liste")) {
            for (Challenge c : plugin.challenges.all()) if (c.enabled()) Util.tell(s, "<green>✔ <white>{0} <dark_gray>({1})", c.name(), c.id);
            return;
        }
        if (sub.equals("bausteine")) {
            Util.tell(s, "<gold>Auslöser:</gold> {0}", String.join(", ", Triggers.all().stream().map(Triggers.Trigger::id).toList()));
            Util.tell(s, "<gold>Aktionen:</gold> {0}", String.join(", ", Actions.all().stream().map(Actions.Action::id).toList()));
            return;
        }
        if (sub.equals("erweiterungen")) {
            if (plugin.extensions.all().isEmpty()) Util.tell(s, "Keine Erweiterungen geladen. Ordner: <white>plugins/ChallengePlugin/erweiterungen");
            for (var e : plugin.extensions.all())
                if (e.error() == null) Util.tell(s, "<green>✔ {0}</green> {1} von {2} · {3} Inhalte · {4}", e.name(), e.version(), e.author(), e.count(), e.file());
                else Util.tell(s, "<red>✘ {0}:</red> {1}", e.file(), e.error().replace("<", "\\<"));
            return;
        }
        String right = switch (sub) {
            case "an", "aus", "setze" -> named == null ? "manage.challenges" : Perm.of(named);
            case "trigger" -> "manage.trigger";
            case "ziel" -> "manage.goal";
            case "zufall", "alleaus" -> "manage.challenges";
            case "vorlage" -> "manage.presets";
            case "welt" -> "manage.worlds";
            case "reset" -> "manage.worldreset";
            case "web" -> "web";
            case "sprache", "reload" -> "manage.config";
            default -> "use.menu";
        };
        if (!Perm.check(s, right)) return;
        switch (sub) {
            case "vorlage" -> preset(s, a);
            case "an", "aus", "trigger" -> {
                Challenge c = a.length < 2 ? null : plugin.challenges.get(a[1]);
                if (c == null) Util.tell(s, "<red>Diese Challenge gibt es nicht.");
                else if (!sub.equals("trigger")) plugin.challenges.set(c, sub.equals("an"));
                else if (c.trigger == null || !c.enabled() || !plugin.timer.running()) Util.tell(s, "<red>Das lässt sich gerade nicht auslösen.");
                else c.trigger.run();
            }
            case "setze" -> {
                Challenge c = a.length < 4 ? null : plugin.challenges.get(a[1]);
                Setting x = c == null ? null : c.settings.stream().filter(v -> v.key.equals(a[2])).findFirst().orElse(null);
                if (x == null || !a[3].matches("-?\\d{1,9}")) { Util.tell(s, "<red>/challenges setze [id] [einstellung] [zahl]"); return; }
                x.set(Integer.parseInt(a[3]));
                Util.tell(s, "{0}: <white>{1}</white> = <gold>{2}", c.name(), x.label(), x.text());
            }
            case "ziel" -> {
                if (a.length > 1 && plugin.challenges.get(a[1]) instanceof Goal g) plugin.challenges.select(g);
                else Util.tell(s, "<red>Dieses Ziel gibt es nicht.");
            }
            case "zufall" -> plugin.challenges.random(a.length > 1 && a[1].matches("\\d{1,2}") ? Integer.parseInt(a[1]) : 1);
            case "alleaus" -> plugin.challenges.allOff();
            case "welt" -> {
                if (a.length > 1 && a[1].equals("haupt")) plugin.worlds.home();
                else if (a.length > 1 && Generators.get(a[1]) != null) plugin.worlds.create(Generators.get(a[1]));
                else Util.tell(s, "<red>Diese Welt gibt es nicht.");
            }
            case "reset" -> {
                if (a.length > 1 && a[1].equals("bestätigen")) plugin.worlds.reset();
                else Util.tell(s, "<red>Das löscht alle Welten und startet den Server neu.</red> Sicher? <gold><click:suggest_command:'/challenges reset bestätigen'>/challenges reset bestätigen</click>");
            }
            case "sprache" -> {
                if (a.length < 2 || !Lang.load(plugin, a[1])) { Util.tell(s, "<red>Diese Sprache gibt es nicht."); return; }
                plugin.store.settings.set("sprache", a[1]);
                Util.tell(s, "Sprache: <gold>{0}", a[1]);
            }
            case "web" -> {
                if (!plugin.web.running()) { Util.tell(s, "<red>Die Weboberfläche läuft nicht. Sieh in der Konsole und in der config.yml unter 'web' nach."); return; }
                if (a.length > 1 && a[1].equals("abmelden") && Perm.check(s, "admin")) {
                    plugin.web.auth.revokeAll();
                    Util.tell(s, "Alle Web-Anmeldungen wurden <yellow>beendet</yellow>.");
                    return;
                }
                String url = plugin.web.loginLink(s);
                Util.tell(s, "Weboberfläche, gültig für 5 Minuten und eine Anmeldung: <gold><click:open_url:'{0}'>{0}</click>", url);
            }
            case "reload" -> {
                plugin.reload();
                Util.tell(s, "Neu geladen: Konfiguration, Sprache, {0} Erweiterungen.", plugin.extensions.all().stream().filter(e -> e.error() == null).count());
                for (var e : plugin.extensions.all()) if (e.error() != null) Util.tell(s, "<red>✘ {0}:</red> {1}", e.file(), e.error().replace("<", "\\<"));
            }
            default -> Util.tell(s, "<red>Unbekannter Befehl.</red> /challenges öffnet das Menü.");
        }
    }

    private void preset(CommandSender s, String[] a) {
        String what = a.length < 2 ? "" : a[1].toLowerCase(), rest = a.length < 3 ? "" : String.join(" ", Arrays.copyOfRange(a, 2, a.length));
        Presets.Preset p = plugin.presets.find(rest);
        try {
            switch (what) {
                case "speichern" -> Util.tell(s, "Vorlage gespeichert: <gold>{0}", plugin.presets.save(rest, plugin.presets.capture()).name());
                case "laden" -> {
                    if (rest.startsWith("CP1.")) p = new Presets.Preset("", Lang.t("Geteilte Vorlage"), rest, false);
                    if (p == null) Util.tell(s, "<red>Diese Vorlage gibt es nicht.");
                    else plugin.presets.load(p);
                }
                case "code" -> {
                    if (p == null) Util.tell(s, "<red>Diese Vorlage gibt es nicht.");
                    else Util.tell(s, "Code für <gold>{0}</gold>: <click:copy_to_clipboard:'{1}'><yellow>[Klicken zum Kopieren]</click>", p.name(), p.code());
                }
                case "loeschen" -> {
                    if (p == null || p.builtin()) Util.tell(s, "<red>Diese Vorlage gibt es nicht.");
                    else { plugin.presets.delete(p.id()); Util.tell(s, "Vorlage gelöscht: <gold>{0}", p.name()); }
                }
                default -> Util.tell(s, "/challenges vorlage speichern|laden|code|loeschen [Name]");
            }
        } catch (IllegalArgumentException e) {
            Util.tell(s, "<red>{0}", e.getMessage());
        }
    }

    private void timer(CommandSender s, String[] a) {
        GameTimer t = plugin.timer;
        if (a.length == 0) {
            s.sendMessage(Util.mm(Util.PREFIX).append(t.text()));
            return;
        }
        if (!Perm.check(s, a[0].equalsIgnoreCase("reset") ? "manage.round" : "manage.timer")) return;
        switch (a[0].toLowerCase()) {
            case "start", "resume" -> t.start();
            case "pause", "stop" -> t.pause();
            case "reset" -> plugin.game.reset();
            case "up" -> t.direction(false);
            case "down" -> t.direction(true);
            case "set" -> {
                long v = a.length < 2 ? -1 : Util.parseTime(String.join("", Arrays.copyOfRange(a, 1, a.length)));
                if (v < 0) { Util.tell(s, "<red>Diese Zeit verstehe ich nicht."); return; }
                t.set(v);
                Util.tell(s, "Timer steht auf <gold>{0}", Util.time(v));
            }
            default -> Util.tell(s, "/timer start|pause|resume|reset|set|up|down");
        }
    }

    private void position(CommandSender s, String[] a) {
        var st = plugin.store.state;
        if (a.length == 0) {
            var sec = st.getConfigurationSection("positionen");
            if (sec == null || sec.getKeys(false).isEmpty()) Util.tell(s, "Noch keine Positionen. Speichern: <gold>/position Name");
            else for (String k : sec.getKeys(false)) Util.tell(s, "<gold>{0}</gold>: <white>{1}", k, sec.getString(k));
            return;
        }
        String name = String.join("_", a).replaceAll("[^\\p{L}\\p{N}_-]", "");
        if (name.isEmpty()) return;
        String old = st.getString("positionen." + name);
        if (old != null) { Util.tell(s, "<gold>{0}</gold>: <white>{1}", name, old); return; }
        if (!(player(s) instanceof Player p)) return;
        Location l = p.getLocation();
        String v = l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ() + " (" + l.getWorld().getName() + ")";
        st.set("positionen." + name, v);
        Util.say("<white>{0}</white> hat <gold>{1}</gold> gespeichert: <white>{2}", p.getName(), name, v);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        Stream<String> r = Stream.empty();
        if (cmd.getName().equals("timer") && a.length == 1) r = Stream.of("start", "pause", "resume", "reset", "set", "up", "down");
        else if (cmd.getName().equals("position") && a.length == 1) { var sec = plugin.store.state.getConfigurationSection("positionen"); if (sec != null) r = sec.getKeys(false).stream(); }
        else if (cmd.getName().equals("challenges")) {
            if (a.length == 1) r = Stream.of("an", "aus", "trigger", "setze", "ziel", "zufall", "alleaus", "welt", "reset", "sprache", "web", "vorlage", "reload", "liste", "bausteine", "erweiterungen");
            else if (a.length == 2) r = switch (a[0]) {
                case "an", "aus", "trigger", "setze" -> plugin.challenges.all().stream().filter(c -> !(c instanceof Goal) || a[0].equals("setze")).map(c -> c.id);
                case "ziel" -> plugin.challenges.all().stream().filter(c -> c instanceof Goal).map(c -> c.id);
                case "welt" -> Stream.concat(Stream.of("haupt"), Generators.all().stream().map(Generators.Type::id));
                case "sprache" -> Stream.of("de", "en");
                case "web" -> Stream.of("abmelden");
                case "vorlage" -> Stream.of("speichern", "laden", "code", "loeschen");
                default -> Stream.empty();
            };
            else if (a.length == 3 && a[0].equals("setze") && plugin.challenges.get(a[1]) != null) r = plugin.challenges.get(a[1]).settings.stream().map(x -> x.key);
        }
        if (cmd.getName().equals("abstimmen") && a.length == 1) r = Roles.names().stream();
        if (cmd.getName().equals("challenges") && a.length == 3 && a[0].equals("vorlage")) r = plugin.presets.all().stream().map(Presets.Preset::name);
        String last = a[a.length - 1].toLowerCase();
        return r.filter(x -> x.toLowerCase().startsWith(last)).toList();
    }
}
