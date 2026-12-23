import { ArrowDownIcon, ArrowUpIcon, PauseIcon, PlayIcon, RotateCcwIcon, ShuffleIcon, SkipForwardIcon, XIcon } from "lucide-react"
import { useState } from "react"

import { Bild, Seite, Sicher } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Progress } from "@/components/ui/progress"
import { useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"

function lesbar(s: string) {
  const m = s.trim().toLowerCase()
  if (/^\d+$/.test(m)) return Number(m) * 60
  if (/^(\d+:)?\d+:\d\d$/.test(m)) return m.split(":").reduce((a, x) => a * 60 + Number(x), 0)
  if (!/^(\d+\s*[dhms]\s*)+$/.test(m)) return null
  return [...m.matchAll(/(\d+)\s*([dhms])/g)].reduce((a, [, n, e]) => a + Number(n) * { d: 86400, h: 3600, m: 60, s: 1 }[e as "d"], 0)
}

export function Start() {
  const { live, tu, darf } = useDaten()
  const [frage, setFrage] = useState(false)
  const [eingabe, setEingabe] = useState("")
  const { timer, ziel, aktiv, spieler } = live
  const wert = lesbar(eingabe)

  return (
    <Seite titel={t("Start")}>
      <section className="rounded-2xl border bg-card p-5 md:p-7">
        <div className="flex flex-wrap items-center justify-between gap-5">
          <div>
            <p className="text-sm text-muted-foreground">{timer.laeuft ? (timer.aktiv ? t("Timer läuft") : t("Wartet auf Spieler")) : t("Timer pausiert")}</p>
            <p className="mt-1 text-6xl font-semibold tracking-tight tabular-nums md:text-7xl">{timer.text}</p>
          </div>
          <div className="flex w-full gap-2 md:w-auto">
            <Button className="h-12 flex-1 px-6 text-base md:flex-none" disabled={!darf("manage.timer")} onClick={() => void tu("timer", { aktion: timer.laeuft ? "pause" : "start" })}>
              {timer.laeuft ? <PauseIcon /> : <PlayIcon />} {timer.laeuft ? t("Pausieren") : t("Starten")}
            </Button>
            <Button variant="outline" className="h-12 px-4" disabled={!darf("manage.round")} onClick={() => setFrage(true)}>
              <RotateCcwIcon /> {t("Zurücksetzen")}
            </Button>
          </div>
        </div>
        {darf("manage.timer") && (
          <form
            className="mt-6 flex flex-wrap gap-2 border-t pt-5"
            onSubmit={(e) => {
              e.preventDefault()
              if (wert !== null) void tu("timer", { aktion: "zeit", sekunden: wert }).then(() => setEingabe(""))
            }}
          >
            <Input className="h-10 w-40 md:h-9" value={eingabe} onChange={(e) => setEingabe(e.target.value)} placeholder={t("z. B. 1h30m")} aria-label={t("Zeit setzen")} />
            <Button type="submit" variant="secondary" className="h-10 md:h-9" disabled={wert === null}>
              {t("Zeit setzen")}
            </Button>
            <Button type="button" variant="ghost" className="h-10 md:h-9" onClick={() => void tu("timer", { aktion: "richtung", runter: !timer.runter })}>
              {timer.runter ? <ArrowDownIcon /> : <ArrowUpIcon />} {timer.runter ? t("Zählt runter") : t("Zählt hoch")}
            </Button>
          </form>
        )}
      </section>

      <section className="rounded-2xl border bg-card p-5">
        <div className="flex flex-wrap items-center gap-3">
          <Bild bild={ziel.bild} className="size-10" />
          <div className="min-w-40 flex-1">
            <p className="text-sm text-muted-foreground">{t("Ziel")}</p>
            <p className="truncate font-medium">{ziel.name}</p>
          </div>
          <Button variant="outline" size="sm" onClick={() => void tu("skip")} disabled={!timer.aktiv || !darf("manage.skip")}>
            <SkipForwardIcon /> {t("Überspringen")}
          </Button>
          <Button variant="outline" size="sm" nativeButton={false} render={<a href="#/ziele" />}>
            {t("Ändern")}
          </Button>
        </div>
        {ziel.stand.length > 0 && (
          <div className="mt-5 flex flex-col gap-4">
            {ziel.stand.map((s) => (
              <div key={s.id} className="flex items-center gap-3">
                {s.aktuell && <Bild bild={s.aktuell.bild} className="size-10" />}
                <div className="min-w-0 flex-1">
                  <div className="flex justify-between gap-3 text-sm">
                    <span className="truncate">
                      <span className="font-medium" style={{ color: s.farbe ?? undefined }}>
                        {s.name}
                      </span>
                      {s.aktuell && <span className="text-muted-foreground"> · {t("jetzt: {0}", s.aktuell.name)}</span>}
                    </span>
                    <span className="shrink-0 tabular-nums">{s.gesamt ? `${s.fertig} / ${s.gesamt}` : t("{0} Punkte", s.punkte)}</span>
                  </div>
                  {s.gesamt > 0 && <Progress className="mt-2" value={(s.fertig / s.gesamt) * 100} aria-label={s.name} />}
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      <div className="grid gap-5 md:grid-cols-2">
        <section>
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="font-medium">
              {t("Aktive Challenges")} <span className="text-muted-foreground tabular-nums">{aktiv.length}</span>
            </h2>
            <div className={darf("manage.challenges") ? "flex gap-1" : "hidden"}>
              <Button size="sm" variant="ghost" onClick={() => void tu("zufall", { anzahl: 1 })}>
                <ShuffleIcon /> {t("Zufällige")}
              </Button>
              {aktiv.length > 0 && (
                <Button size="sm" variant="ghost" onClick={() => void tu("alleaus")}>
                  {t("Alle aus")}
                </Button>
              )}
            </div>
          </div>
          {aktiv.length === 0 ? (
            <p className="rounded-xl border border-dashed p-5 text-sm text-muted-foreground">
              {t("Noch keine Challenge aktiv.")}{" "}
              <a className="text-foreground underline underline-offset-4" href="#/challenges">
                {t("Challenges aussuchen")}
              </a>
            </p>
          ) : (
            <ul className="divide-y rounded-xl border bg-card">
              {aktiv.map((c) => (
                <li key={c.id} className="flex items-center gap-3 py-1.5 pr-1.5 pl-3 text-sm">
                  <Bild bild={c.bild} className="size-7" />
                  <span className="min-w-0 flex-1 truncate">{c.name}</span>
                  <Button
                    size="icon"
                    variant="ghost"
                    className="size-10 text-muted-foreground md:size-8"
                    aria-label={t("{0} ausschalten", c.name)}
                    onClick={() => void tu("challenge", { id: c.id, an: false })}
                  >
                    <XIcon />
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </section>
        <section>
          <h2 className="mb-3 flex h-8 items-center gap-1.5 font-medium">
            {t("Spieler")} <span className="text-muted-foreground tabular-nums">{spieler.length}</span>
          </h2>
          {spieler.length === 0 ? (
            <p className="rounded-xl border border-dashed p-5 text-sm text-muted-foreground">{t("Gerade ist niemand online.")}</p>
          ) : (
            <ul className="divide-y rounded-xl border bg-card">
              {spieler.map((p) => (
                <li key={p.id} className="flex items-center justify-between gap-3 px-4 py-3 text-sm">
                  <span className="truncate font-medium">{p.name}</span>
                  <span className="text-muted-foreground tabular-nums">{p.zuschauer ? t("Zuschauer") : `❤ ${p.leben} / ${p.max}`}</span>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
      <Sicher
        offen={frage}
        zu={() => setFrage(false)}
        titel={t("Runde zurücksetzen?")}
        text={t("Timer und Fortschritt aller Ziele gehen auf Anfang. Welt, Inventare und Einstellungen bleiben.")}
        knopf={t("Zurücksetzen")}
        ja={() => void tu("timer", { aktion: "reset" })}
      />
    </Seite>
  )
}
