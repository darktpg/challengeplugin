# Erweiterungen schreiben

Erweiterungen liegen in `plugins/ChallengePlugin/erweiterungen` oder werden im Browser hochgeladen. `/challenges reload` lädt sie ohne Neustart neu. `/challenges erweiterungen` zeigt, was geladen wurde und warum etwas fehlt. Eine fehlerhafte Datei wird komplett übersprungen und stört die anderen nicht.

Es gibt zwei Arten:

| | YAML (`.yml`) | Java (`.jar`) |
| --- | --- | --- |
| Programmieren nötig | nein | ja |
| Möglich | Auslöser und Aktionen kombinieren | alles, auch Ziele, Weltgeneratoren und Minispiele |

## YAML

```yaml
api: 1                    # Pflicht, immer 1
id: meinpaket             # Pflicht, nur a-z und 0-9, einmalig
name: Mein Paket
version: "1.0"
autor: Dein Name

challenges:
  heisser_sprung:         # nur a-z, 0-9 und _
    name: Heißer Sprung
    icon: BLAZE_POWDER    # Bukkit-Materialname
    beschreibung: Jeder dritte Sprung zündet dich an
    kategorie: BEWEGUNG
    ausloeser: springen   # oder eine Liste: [springen, schleichen]
    menge: 3              # jedes dritte Mal
    chance: 100           # Prozent
    aktionen:
      - typ: feuer
        wert: 3
        ziel: ausloeser   # ausloeser, alle, andere oder zufall
        chance: 50        # nur für diese Aktion

sprachen:                 # optional
  en:
    - de: Heißer Sprung
      text: Hot jump
```

`menge`, `chance` und die Werte der Aktionen lassen sich danach im Menü verändern.

**Kategorien:** `WELT`, `RANDOMIZER`, `ENTITIES`, `SCHADEN`, `BEWEGUNG`, `INVENTAR`, `EFFEKTE`, `FORCE`, `LIMIT`, `EXTRA`, `SONSTIGE`. Für Regeln: `R_SCHWIERIGKEIT`, `R_KONSEQUENZEN`, `R_NUETZLICH`, `R_ANZEIGEN`, `R_SPIELER`, `R_EINSCHRAENKUNG`.

**Auslöser und Aktionen:** `/challenges bausteine` listet alle verfügbaren Namen auf.

## Paket veröffentlichen

Das Dashboard zeigt unter „Durchstöbern" alle Pakete aus [pakete/index.json](pakete/index.json). So kommt deins dazu:

1. Forke das Repo.
2. **YAML-Paket:** Lege die Datei in `pakete/` und eine kurze Beschreibung unter deiner `id` in `pakete/texte.json` ab.
   **Java-Paket:** Veröffentliche die Jar in deinem eigenen Repo und trage sie in `pakete/extern.json` ein:
   ```json
   [
     {
       "api": 1, "id": "meinpaket", "name": "Mein Paket", "beschreibung": "Was es macht, in ein bis zwei Sätzen",
       "autor": "Dein Name", "version": "1.0", "datei": "meinpaket.jar",
       "url": "https://github.com/du/repo/releases/download/v1.0/meinpaket.jar",
       "sha256": "Prüfsumme der Datei", "seite": "https://github.com/du/repo"
     }
   ]
   ```
3. Führe `python pakete/index.py` aus. Das Skript erneuert die Liste samt Prüfsummen.
4. Stelle einen Pull Request.

Das Plugin installiert nur Dateien, deren Prüfsumme zur Liste passt. Jede neue Version braucht deshalb einen neuen Eintrag.

## Java

Die Jar enthält im Hauptverzeichnis eine `erweiterung.yml`:

```yaml
api: 1
id: meinpaket
name: Mein Paket
version: "1.0"
autor: Dein Name
main: de.beispiel.MeinPaket
```

Die Klasse aus `main` implementiert `ChallengeExtension`:

```java
package de.beispiel;

import de.challengeplugin.api.*;
import de.challengeplugin.core.*;
import org.bukkit.Material;
import org.bukkit.event.player.PlayerToggleSneakEvent;

public final class MeinPaket implements ChallengeExtension {
    @Override
    public void onLoad(ExtensionContext ctx) {
        ctx.challenge(Category.SCHADEN, "knieschmerzen", "Knieschmerzen", Material.LEATHER_LEGGINGS,
                "Schleichen tut weh", c -> {
            Setting schaden = c.num("schaden", "Schaden", 2, 1, 20, 1, " halbe Herzen");
            c.on(PlayerToggleSneakEvent.class, e -> {
                if (e.isSneaking()) Util.hurt(e.getPlayer(), schaden.get(), "Knieschmerzen");
            });
        });
    }
}
```

Zum Kompilieren gehören die Paper-API und die `ChallengePlugin`-Jar in den Classpath (`compileOnly`). Beide dürfen nicht in der fertigen Jar landen. Kompiliere mit `--release 17`, wenn die Erweiterung auch auf 1.20 bis 1.20.4 laufen soll.

### Was der Kontext anbietet

| Methode | Zweck |
| --- | --- |
| `challenge(...)` | Neue Challenge oder Regel |
| `goal(...)` | Neues Ziel; mit `g.win(name)` gewinnt jemand |
| `trigger(...)`, `action(...)` | Neue Bausteine für Baukasten und YAML |
| `generator(...)` | Neuer Weltgenerator |
| `minigame(...)` | Neues Minispiel für das Roulette der Extra-Welt |
| `translations(...)` | Übersetzungen deiner Texte |
| `dataFolder()`, `logger()`, `plugin()` | Dateien, Konsole, Zugriff auf das Plugin |

### Was eine Challenge anbietet

| Methode | Zweck |
| --- | --- |
| `num`, `choice`, `bool` | Einstellungen, die in Menü und Browser erscheinen |
| `on(Event.class, e -> ...)` | Event, nur bei laufendem Timer |
| `always(Event.class, e -> ...)` | Event, auch in der Pause |
| `onStep(e -> ...)` | Spieler hat den Block gewechselt |
| `every(ticks, ...)`, `everyPlayer(ticks, p -> ...)` | Wiederholen, 20 Ticks = 1 Sekunde |
| `interval(...)`, `intervalPlayer(...)` | Wiederholen mit einstellbarem Abstand |
| `state()` | Speicher, der Neustarts übersteht und bei `/timer reset` geleert wird |
| `map()`, `set()` | Speicher bis zum Ausschalten |
| `bar(p, text, fortschritt, farbe)` | Eigene Bossbar |
| `mod(p, attribut, wert)` | Attribut ändern, wird automatisch zurückgesetzt |
| `options`, `without()` | Liste abwählbarer Einträge anbieten und die abgewählten lesen |
| `onEnable`, `onDisable`, `onReset` | Eigenes Auf- und Abbauen |

### Regeln

1. Melde alles über `ctx` und `c` an. Nur das räumt das Plugin beim Ausschalten und Neuladen selbst auf; eigene Listener oder Tasks beendest du in `onDisable` oder `onUnload`.
2. Schade Spielern mit `Util.hurt` oder `Util.kill`. Sonst lösen sich Schadens-Challenges gegenseitig aus, und die Todesmeldung fehlt.
3. Prüfe bei Events ohne direkten Spielerbezug selbst mit `c.active(spieler)`, ob der Spieler gerade mitspielt.
4. Verteile große Blockänderungen mit `c.plugin.queue.add(c, () -> ...)` auf mehrere Ticks. Die Funktion macht einen kleinen Schritt und liefert `true`, wenn sie fertig ist.
5. Texte sind MiniMessage und dürfen Platzhalter wie `{0}` enthalten. Der deutsche Text ist zugleich der Schlüssel für Übersetzungen.
