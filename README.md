# ChallengePlugin

[![Build](https://github.com/darktpg/challengeplugin/actions/workflows/build.yml/badge.svg)](https://github.com/darktpg/challengeplugin/actions/workflows/build.yml)
[![Download](https://img.shields.io/github/v/release/darktpg/challengeplugin?label=Download)](https://github.com/darktpg/challengeplugin/releases/latest)
![Paper](https://img.shields.io/badge/Paper-1.20%20bis%2026.3-blue)

Minecraft-Challenges für Paper: über 250 Challenges, 80 Ziele, Force Battles, Randomizer und ein Timer. Alles lässt sich im Spiel mit `/challenges` oder im Browser einstellen und live umschalten. Dazu gibt es einen Designer für OBS-Quellen.

![Dashboard mit Timer, Ziel und aktiven Challenges](docs/dashboard.png)

**Inhalt:** [Installation](#installation) · [Befehle](#befehle) · [Ziele](#ziele) · [Weboberfläche](#weboberfläche) · [OBS-Quellen](#obs-quellen) · [Erweiterungen](#eigene-challenges-und-erweiterungen) · [Sprachen](#sprachen) · [Speicher](#speicher)

## Installation

1. Die Jar vom [neuesten Release](https://github.com/darktpg/challengeplugin/releases/latest) in den Ordner `plugins` legen und den Server starten.
2. Beitreten, Operator werden und `/challenges` eingeben.
3. `/timer start` startet die Runde. Challenges wirken nur, solange der Timer läuft.

Unterstützt wird Paper von Minecraft 1.20 bis 26.3. Spigot ohne Paper funktioniert nicht. Es gilt die Java-Version, die Paper für die jeweilige Minecraft-Version verlangt (17, 21 oder 25).

Ein paar Challenges brauchen Funktionen, die ältere Minecraft-Versionen nicht haben, zum Beispiel veränderte Spielergrößen vor 1.20.5. Dort tauchen sie nicht im Menü auf; die Konsole nennt sie beim Start.

## Befehle

| Befehl | Wirkung |
| --- | --- |
| `/challenges` | Menü für alles |
| `/challenges web` | Link zur Anmeldung im Browser |
| `/timer start`, `pause`, `resume`, `reset`, `set 1h30m`, `up`, `down` | Timer steuern |
| `/overview` (oder `/goal`) | Übersicht zum aktuellen Ziel: was geschafft ist, was fehlt und wer es hat |
| `/joker` (oder Schleichen + F) | Aufgabe im Force Battle überspringen |
| `/skip` | Aktuelles Ziel für alle überspringen (Admin) |
| `/backpack` | Rucksack, wenn die Regel an ist |
| `/teams` | Team wählen |
| `/position [Name]` | Position speichern oder anzeigen |
| `/rolle`, `/sabotage`, `/abstimmen Name` | Geheime Rollen: Rolle ansehen, stören, Verdächtige herauswählen |
| `/challenges vorlage speichern`, `laden`, `code`, `loeschen` | Vorlagen verwalten |

Weitere Unterbefehle von `/challenges`: `an`, `aus`, `setze`, `trigger`, `ziel`, `zufall`, `alleaus`, `welt`, `sprache`, `reload`, `liste`, `bausteine`, `erweiterungen`, `reset`.

Operatoren dürfen alles, alle anderen dürfen mitspielen und sich die Übersicht ansehen. Einzelne Rechte und fertige Rollen für Moderatoren und Streamer stehen in [RECHTE.md](RECHTE.md).

## Ziele

Es ist immer genau ein Ziel aktiv. Es bestimmt, wann die Runde endet und wer gewonnen hat:

- **Entity töten:** Enderdrache, Wither, Warden, alle Bosse, alle Mobs, alle Tiere, alle Monster
- **Punkte sammeln:** meiste Items, Blöcke, Erze, Smaragde, XP, Todesarten und mehr
- **Schnellste Zeit:** Elytra, Kuchen, Raid, Beacon, alle Wollfarben und mehr
- **Alles sammeln:** alle Items, Biome, Advancements, Todesarten, Schallplatten
- **Force Battles:** zufällige Aufgaben auf Zeit mit Jokern, einzeln oder in Teams, dazu Bingo und ein K.-o.-Battle
- **Sonstige:** Last Man Standing, Überleben, Manhunt

In den Einstellungen eines Ziels lassen sich einzelne Mobs, Items oder Biome abwählen, die nicht zählen sollen.

Bei Sammelzielen stellst du ein, ob alle gemeinsam oder gegeneinander spielen. Dazu gibt es zwei Modi, die sich jederzeit umschalten lassen:

- **Freie Wahl:** Ihr entscheidet selbst, in welcher Reihenfolge ihr sammelt.
- **Vorgegeben:** Es zählt immer nur das angezeigte Ziel, danach kommt das nächste.

## Weboberfläche

Das Plugin startet einen Webserver auf Port 8100 oder dem nächsten freien Port. `/challenges web` zeigt einen Link, der fünf Minuten und für eine Anmeldung gilt. Ein Handy im selben WLAN meldest du unter Einstellungen per QR-Code an. `/challenges web abmelden` beendet alle Anmeldungen.

Die Verbindung ist unverschlüsselt. Gib den Port deshalb nicht direkt ins Internet frei. Wer angemeldet ist, kann Erweiterungen hochladen und damit Code auf dem Server ausführen. Mit `bind: 127.0.0.1` in der `config.yml` ist die Oberfläche nur auf dem Server-Rechner erreichbar.

![Dashboard auf dem Handy](docs/handy.png)

### Auswertung und Vorlagen

Unter „Auswertung" stehen Spielzeit, Tode, Schaden und der Verlauf jeder Runde, auf Wunsch im Vollbild fürs Video. Die letzten 50 Runden bleiben gespeichert.

Eine „Vorlage" merkt sich Ziel, Challenges, Regeln und alle Einstellungen. Du lädst sie mit einem Klick oder schickst Freunden den Code.

### OBS-Quellen

![Designer für OBS-Quellen](docs/obs-designer.png)

1. Unter „OBS-Quellen" eine Vorlage wählen, anpassen und speichern.
2. Die Adresse kopieren und in OBS als Browser-Quelle einfügen.
3. Breite und Höhe wie angegeben eintragen.

Zur Auswahl stehen unter anderem Bild und Name des Ziels, Fortschritt, Rangliste, Todeszähler, ein Raster mit allen Einträgen und Einblendungen mit Ton. Bei freier Wahl gibt es kein nächstes Ziel; die Quelle zeigt dann das zuletzt Geschaffte, die offenen Einträge im Wechsel oder nichts.

![Raster mit allen Tieren](docs/raster.png)

Jede Quelle hat eine eigene Adresse und kann das Spiel aus der Sicht eines bestimmten Spielers oder Teams zeigen. Mehrere Streamer nutzen so unterschiedliche Anzeigen gleichzeitig.

Item-Icons, Mob-Porträts und deutsche Item-Namen lädt das Plugin beim ersten Gebrauch aus dem Internet und speichert sie in `plugins/ChallengePlugin/bilder`. Eigene Bilder wie `bilder/mob/ZOMBIE.png` haben Vorrang. Mit `bilder-laden: false` bleibt das Plugin offline.

## Eigene Challenges und Erweiterungen

- **Baukasten:** im Menü oder Browser einen Auslöser und eine Aktion wählen, zum Beispiel „Springen → Zufälliger Effekt".
- **Durchstöbern:** fertige Pakete im Browser unter „Erweiterungen" mit einem Klick installieren.
- **Dateien:** `.yml` oder `.jar` in `plugins/ChallengePlugin/erweiterungen` legen oder im Browser hochladen. Wie sie aufgebaut sind, steht in [ERWEITERUNGEN.md](ERWEITERUNGEN.md).

## Sprachen

Deutsch und Englisch sind dabei: `/challenges sprache en`. Für weitere Sprachen `sprachen/vorlage.yml` kopieren, zum Beispiel nach `sprachen/fr.yml`, die rechte Seite übersetzen und `/challenges sprache fr` eingeben. Die Weboberfläche ist auf Deutsch und Englisch verfügbar.

## Speicher

Ohne Einrichtung liegt alles im Plugin-Ordner. Für mehrere Server stellst du in der `config.yml` auf `mysql` oder `mongodb` um: Einstellungen, eigene Challenges und OBS-Quellen werden dann geteilt. Andere Server übernehmen Änderungen beim nächsten Start. Timer und Fortschritt gehören zur Welt und bleiben immer lokal.

## Selbst bauen

Nötig sind JDK 21 und Node.js 22:

```
./gradlew build
```

Die Jar liegt danach in `build/libs`. Für die Arbeit am Dashboard: `cd web && npm run dev`, dabei muss ein Server mit dem Plugin laufen.
