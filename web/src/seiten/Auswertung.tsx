import { FlagIcon, MaximizeIcon, PlayIcon, ShuffleIcon, SkullIcon, TrophyIcon, XCircleIcon, type LucideIcon } from "lucide-react"
import { useCallback, useEffect, useMemo, useRef, useState } from "react"

import { Auswahl, Bild, Seite } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { hole, zeit, type Art } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"
import { ARTEN } from "@/obs/modell"

type Punkt = { sek: number; typ: Art; name: string; bild: string; wer: string }
type Werte = { id: string; name: string; tode: number; kills: number; abgebaut: number; gesetzt: number; strecke: number; gegessen: number; schaden: number; ausgeteilt: number }
type Runde = {
  id: string
  ende: number
  ergebnis: string
  grund: string
  ziel: string
  bild: string
  sekunden: number
  seed: string
  challenges: { name: string; bild: string }[]
  stand: { name: string; fertig: number; gesamt: number; punkte: number }[]
  spieler: Werte[]
  verlauf: Punkt[]
}
type Kurz = Pick<Runde, "id" | "ende" | "ergebnis" | "ziel" | "bild" | "sekunden">

const ERGEBNIS: Record<string, string> = { gewonnen: "Geschafft!", verloren: "Verloren", abgebrochen: "Abgebrochen", laeuft: "Läuft gerade", pausiert: "Pausiert" }
const ZEICHEN: Record<Art, LucideIcon> = { START: PlayIcon, GESCHAFFT: FlagIcon, JOKER: ShuffleIcon, TOD: SkullIcon, SIEG: TrophyIcon, VERLOREN: XCircleIcon }

/** Geschaffte Einträge über die Zeit als Treppenlinie, Tode als Markierung darauf. */
function Verlauf({ r }: { r: Runde }) {
  const box = useRef<HTMLDivElement>(null)
  const [w, setW] = useState(800)
  const [zeiger, setZeiger] = useState<number | null>(null)
  useEffect(() => {
    const o = new ResizeObserver(([e]) => setW(Math.max(260, e.contentRect.width)))
    o.observe(box.current!)
    return () => o.disconnect()
  }, [])
  const h = 220
  const [l, re, o, u] = [34, 14, 14, 26]
  const ende = Math.max(1, r.sekunden, ...r.verlauf.map((p) => p.sek))
  const { stufen, tode, max } = useMemo(() => {
    let n = 0
    const s: { sek: number; n: number; name: string }[] = []
    const d: { sek: number; n: number; name: string }[] = []
    for (const p of r.verlauf) {
      if (p.typ === "GESCHAFFT") s.push({ sek: p.sek, n: ++n, name: p.name })
      if (p.typ === "TOD") d.push({ sek: p.sek, n, name: p.name })
    }
    return { stufen: s, tode: d, max: Math.max(1, n) }
  }, [r])
  const x = (s: number) => l + (s / ende) * (w - l - re)
  const y = (n: number) => h - u - (n / max) * (h - o - u)
  const pfad = `M${x(0)},${y(0)}` + stufen.map((s) => `H${x(s.sek)}V${y(s.n)}`).join("") + `H${x(ende)}`
  const hier = zeiger === null ? null : { sek: zeiger, n: stufen.filter((s) => s.sek <= zeiger).length, zuletzt: stufen.findLast((s) => s.sek <= zeiger), tod: tode.find((d) => Math.abs(x(d.sek) - x(zeiger)) < 8) }
  const teile = max <= 4 ? Array.from({ length: max + 1 }, (_, i) => i) : [0, Math.round(max / 2), max]
  return (
    <div ref={box} className="relative">
      <svg
        width={w}
        height={h}
        role="img"
        aria-label={t("Geschaffte Einträge über die Zeit: {0} in {1}, dazu {2} Tode", stufen.length, zeit(r.sekunden), tode.length)}
        className="block touch-pan-y"
        onPointerMove={(e) => {
          const s = ((e.clientX - e.currentTarget.getBoundingClientRect().left - l) / (w - l - re)) * ende
          setZeiger(Math.max(0, Math.min(ende, Math.round(s))))
        }}
        onPointerLeave={() => setZeiger(null)}
      >
        {teile.map((n) => (
          <g key={n}>
            <line x1={l} x2={w - re} y1={y(n)} y2={y(n)} className="stroke-border" />
            <text x={l - 8} y={y(n) + 4} textAnchor="end" className="fill-muted-foreground text-[11px] tabular-nums">
              {n}
            </text>
          </g>
        ))}
        {[0, 0.5, 1].map((a) => (
          <text key={a} x={x(ende * a)} y={h - 6} textAnchor={a === 0 ? "start" : a === 1 ? "end" : "middle"} className="fill-muted-foreground text-[11px] tabular-nums">
            {zeit(Math.round(ende * a))}
          </text>
        ))}
        <path d={pfad} fill="none" strokeWidth={2} strokeLinejoin="round" className="stroke-foreground" />
        {tode.map((d, i) => (
          <g key={i} transform={`translate(${x(d.sek)},${y(d.n)})`}>
            <circle r={9} className="fill-destructive stroke-card" strokeWidth={2} />
            <SkullIcon x={-5.5} y={-5.5} width={11} height={11} className="text-white" />
          </g>
        ))}
        {hier && <line x1={x(hier.sek)} x2={x(hier.sek)} y1={o} y2={h - u} className="stroke-muted-foreground" strokeDasharray="3 3" />}
      </svg>
      {hier && (
        <div className="pointer-events-none absolute top-0 max-w-56 rounded-lg border bg-popover px-3 py-2 text-xs shadow-md" style={{ left: Math.min(Math.max(0, x(hier.sek) + 10), w - 190) }}>
          <p className="font-medium tabular-nums">
            {zeit(hier.sek)} · {t("{0} geschafft", hier.n)}
          </p>
          {hier.tod ? <p className="mt-0.5 text-muted-foreground">{hier.tod.name}</p> : hier.zuletzt && <p className="mt-0.5 text-muted-foreground">{t("zuletzt: {0}", hier.zuletzt.name)}</p>}
        </div>
      )}
      {tode.length > 0 && (
        <p className="mt-1 flex items-center gap-1.5 text-xs text-muted-foreground">
          <span className="grid size-4 place-items-center rounded-full bg-destructive">
            <SkullIcon className="size-2.5 text-white" />
          </span>
          {t("Tod")}
        </p>
      )}
    </div>
  )
}

function Zahl({ name, wert }: { name: string; wert: string | number }) {
  return (
    <div>
      <p className="text-sm text-muted-foreground">{name}</p>
      <p className="text-3xl font-semibold tracking-tight tabular-nums">{wert}</p>
    </div>
  )
}

const SPALTEN: [keyof Werte, string][] = [
  ["tode", "Tode"],
  ["schaden", "Schaden erlitten (❤)"],
  ["ausgeteilt", "Schaden ausgeteilt (❤)"],
  ["kills", "Kills"],
  ["abgebaut", "Abgebaut"],
  ["gesetzt", "Platziert"],
  ["strecke", "Gelaufen"],
  ["gegessen", "Gegessen"],
]

export function Auswertung() {
  const { live } = useDaten()
  const [liste, setListe] = useState<Kurz[]>([])
  const [wahl, setWahl] = useState("")
  const [r, setR] = useState<Runde | null>(null)
  const [alles, setAlles] = useState(false)
  const flaeche = useRef<HTMLDivElement>(null)
  const beendet = live.ereignisse.findLast((e) => e.kind === "SIEG" || e.kind === "VERLOREN")?.id

  const lade = useCallback(() => hole<Kurz[]>("runden").then(setListe).catch(melde), [])
  useEffect(() => void lade(), [lade, beendet])
  useEffect(() => {
    const f = () => hole<Runde>(wahl ? `runden/${wahl}` : "runde").then(setR).catch(melde)
    void f()
    if (wahl) return
    const uhr = window.setInterval(() => !document.hidden && void f(), 5000)
    return () => window.clearInterval(uhr)
  }, [wahl])

  const tag = (ms: number) => new Date(ms).toLocaleString(document.documentElement.lang, { dateStyle: "short", timeStyle: "short" })
  const summe = (k: keyof Werte) => Math.round((r?.spieler ?? []).reduce((a, s) => a + Number(s[k]), 0))
  const verlauf = r ? [...r.verlauf].reverse() : []

  return (
    <Seite
      titel={t("Auswertung")}
      text={t("Was in der Runde passiert ist. Beendete Runden bleiben gespeichert.")}
      aktion={
        <Button className="h-10 md:h-9" variant="outline" onClick={() => void flaeche.current?.requestFullscreen?.()}>
          <MaximizeIcon /> {t("Vollbild fürs Video")}
        </Button>
      }
    >
      <Auswahl className="md:max-w-md" label={t("Runde")} wert={wahl} onWert={setWahl} optionen={[{ value: "", label: t("Aktuelle Runde") }, ...liste.map((x) => ({ value: x.id, label: `${tag(x.ende)} · ${x.ziel} · ${t(ERGEBNIS[x.ergebnis] ?? x.ergebnis)}` }))]} />
      {r && (
        <div ref={flaeche} className="flex flex-col gap-5 bg-background [&:fullscreen]:overflow-y-auto [&:fullscreen]:p-10">
          <section className="rounded-2xl border bg-card p-5 md:p-7">
            <div className="flex items-center gap-4">
              <Bild bild={r.bild} className="size-14" />
              <div className="min-w-0">
                <p className="text-sm text-muted-foreground">{r.ziel}</p>
                <p className="text-3xl font-semibold tracking-tight md:text-4xl">{t(ERGEBNIS[r.ergebnis] ?? r.ergebnis)}</p>
                {r.grund && <p className="mt-1 text-sm">{r.grund}</p>}
              </div>
            </div>
            <div className="mt-6 grid grid-cols-2 gap-5 border-t pt-5 md:grid-cols-4">
              <Zahl name={t("Spielzeit")} wert={zeit(r.sekunden)} />
              <Zahl name={t("Tode")} wert={summe("tode")} />
              <Zahl name={t("Kills")} wert={summe("kills")} />
              <Zahl name={t("Schaden erlitten (❤)")} wert={summe("schaden")} />
            </div>
            {r.stand.length > 0 && (
              <ul className="mt-5 flex flex-wrap gap-x-6 gap-y-1 border-t pt-4 text-sm">
                {r.stand.map((s) => (
                  <li key={s.name}>
                    <span className="font-medium">{s.name}</span> <span className="text-muted-foreground tabular-nums">{s.gesamt ? `${s.fertig} / ${s.gesamt}` : t("{0} Punkte", s.punkte)}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {r.verlauf.some((p) => p.typ === "GESCHAFFT") && (
            <section className="rounded-2xl border bg-card p-5">
              <h2 className="mb-4 font-medium">{t("Geschaffte Einträge über die Zeit")}</h2>
              <Verlauf r={r} />
            </section>
          )}

          {r.spieler.length > 0 && (
            <section className="rounded-2xl border bg-card p-5">
              <h2 className="mb-3 font-medium">{t("Spieler")}</h2>
              <div className="overflow-x-auto">
                <table className="w-full min-w-3xl text-sm tabular-nums">
                  <thead>
                    <tr className="border-b text-left text-xs text-muted-foreground">
                      <th className="py-2 pr-4 font-medium">{t("Name")}</th>
                      {SPALTEN.map(([k, n]) => (
                        <th key={k} className="px-2 py-2 text-right font-medium">
                          {t(n)}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {r.spieler.map((s) => (
                      <tr key={s.id} className="border-b last:border-0">
                        <td className="py-2.5 pr-4 font-medium">{s.name}</td>
                        {SPALTEN.map(([k]) => {
                          const best = r.spieler.length > 1 && Number(s[k]) > 0 && r.spieler.every((x) => Number(x[k]) <= Number(s[k]))
                          return (
                            <td key={k} className={cn("px-2 py-2.5 text-right", best ? "font-semibold" : "text-muted-foreground")}>
                              {s[k]}
                            </td>
                          )
                        })}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          )}

          {r.challenges.length > 0 && (
            <section className="rounded-2xl border bg-card p-5">
              <h2 className="mb-3 font-medium">{t("Aktive Challenges")}</h2>
              <ul className="flex flex-wrap gap-2">
                {r.challenges.map((c) => (
                  <li key={c.name} className="flex items-center gap-2 rounded-lg border px-2.5 py-1.5 text-sm">
                    <Bild bild={c.bild} className="size-5" /> {c.name}
                  </li>
                ))}
              </ul>
            </section>
          )}

          <section className="rounded-2xl border bg-card p-5">
            <h2 className="mb-3 font-medium">{t("Verlauf")}</h2>
            {verlauf.length === 0 && <p className="text-sm text-muted-foreground">{t("Noch ist nichts passiert.")}</p>}
            <ol className="flex flex-col">
              {verlauf.slice(0, alles ? undefined : 30).map((p, i) => {
                const Z = ZEICHEN[p.typ] ?? FlagIcon
                return (
                  <li key={i} className="flex items-center gap-3 border-b py-2 text-sm last:border-0">
                    <span className="w-16 shrink-0 text-muted-foreground tabular-nums">{zeit(p.sek)}</span>
                    <Z className={cn("size-4 shrink-0", p.typ === "TOD" || p.typ === "VERLOREN" ? "text-destructive" : "text-muted-foreground")} aria-label={t(ARTEN[p.typ] ?? p.typ)} />
                    <Bild bild={p.bild} className="size-6" />
                    <span className="min-w-0 flex-1 truncate">{p.name}</span>
                    {p.typ !== "TOD" && <span className="shrink-0 text-muted-foreground">{p.wer}</span>}
                  </li>
                )
              })}
            </ol>
            {verlauf.length > 30 && !alles && (
              <Button className="mt-3" variant="outline" onClick={() => setAlles(true)}>
                {t("Mehr zeigen ({0})", verlauf.length - 30)}
              </Button>
            )}
          </section>
          <p className="text-xs text-muted-foreground">Seed: {r.seed}</p>
        </div>
      )}
    </Seite>
  )
}
