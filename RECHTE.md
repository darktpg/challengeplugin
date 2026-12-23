# Rechte

Alle Rechte beginnen mit `challenges.` und bilden einen Baum: Wer ein Recht hat, hat auch alles darunter. Vergeben kannst du sie mit jedem Rechte-Plugin, zum Beispiel LuckPerms. Ohne Rechte-Plugin dürfen Operatoren alles und alle anderen mitspielen.

## Fertige Rollen

Für die meisten Server reicht eine dieser Rollen:

| Recht | Für wen | Darf |
| --- | --- | --- |
| `challenges.role.streamer` | Streamer | Nur OBS-Quellen im Browser bearbeiten |
| `challenges.role.moderator` | Moderatoren | Runden leiten: Timer, Ziele, Challenges, Regeln, Teams, Browser |
| `challenges.role.host` | Veranstalter | Wie Moderator, dazu Vorlagen, Baukasten, Items, OBS, Welten, Sprache |
| `challenges.admin` | Besitzer | Alles, auch Erweiterungen installieren und Welten löschen |

Beispiel mit LuckPerms:

```
/lp group moderator permission set challenges.role.moderator true
/lp user Alex permission set challenges.role.streamer true
```

## Mitspielen

`challenges.use` haben alle Spieler von Anfang an. Zum Entziehen setzt du einzelne Rechte auf `false`.

| Recht | Erlaubt |
| --- | --- |
| `challenges.use.menu` | `/challenges` öffnen und ansehen |
| `challenges.use.overview` | `/overview` |
| `challenges.use.joker` | `/joker` |
| `challenges.use.backpack` | `/backpack` |
| `challenges.use.teams` | Eigenes Team wählen |
| `challenges.use.position` | `/position` |
| `challenges.use.roles` | `/rolle`, `/sabotage`, `/abstimmen` |

## Verwalten

`challenges.manage` enthält alles aus dieser Tabelle.

| Recht | Erlaubt |
| --- | --- |
| `challenges.manage.challenges` | Alle Challenges schalten und einstellen |
| `challenges.manage.challenges.<kategorie>` | Nur eine Kategorie: `welt`, `randomizer`, `entities`, `schaden`, `bewegung`, `inventar`, `effekte`, `force`, `limit`, `extra`, `sonstige`, `eigene` |
| `challenges.manage.rules` | Alle Regeln schalten und einstellen |
| `challenges.manage.rules.<kategorie>` | Nur eine Kategorie: `schwierigkeit`, `konsequenzen`, `nuetzlich`, `anzeigen`, `spieler`, `einschraenkung` |
| `challenges.manage.goal` | Ziel wählen und einstellen |
| `challenges.manage.timer` | Timer starten, pausieren und stellen |
| `challenges.manage.round` | Runde zurücksetzen |
| `challenges.manage.skip` | `/skip` |
| `challenges.manage.trigger` | Challenges sofort auslösen |
| `challenges.manage.teams` | Teams verteilen und auflösen |
| `challenges.manage.items` | Items und Schadensarten sperren |
| `challenges.manage.custom` | Eigene Challenges bauen und löschen |
| `challenges.manage.presets` | Vorlagen speichern, laden und löschen |
| `challenges.manage.overlays` | OBS-Quellen bearbeiten |
| `challenges.manage.worlds` | Welten erzeugen und wechseln |
| `challenges.manage.worldreset` | Alle Welten löschen und neu starten |
| `challenges.manage.extensions` | Erweiterungen installieren und löschen |
| `challenges.manage.config` | Sprache, Timerfarben, Neuladen |

Wer `challenges.manage.presets` hat, kann mit einer Vorlage auch Challenges, Regeln und das Ziel ändern, selbst ohne die Rechte dafür.

## Weboberfläche

`challenges.web` erlaubt die Anmeldung im Browser. Dort gelten dieselben Rechte wie im Spiel, und Bereiche ohne Recht sind ausgeblendet. Änderungen wirken sofort, solange der Spieler online ist, sonst beim nächsten Betreten. Ein Link aus der Konsole hat alle Rechte.

`challenges.manage.extensions` solltest du nur Personen geben, denen du den ganzen Server anvertraust: Java-Erweiterungen dürfen dort alles.
