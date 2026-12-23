import { CheckIcon, ListChecksIcon, ListOrderedIcon, ShuffleIcon } from "lucide-react"
import { useEffect, useState } from "react"

import { Bild, Seite } from "@/components/bausteine"
import { ChallengeKarte } from "@/components/challenge-karte"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Progress } from "@/components/ui/progress"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs"
import { hole } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

type Zeile = { name: string; bild: string; wer: string[]; aktuell: boolean }

type Filter = "alles" | "fertig" | "offen"

/** Das aktive Ziel mit Stand und Modus, immer oben auf der Seite. */
function AktivesZiel({ zeige }: { zeige: () => void }) {
  const { alles, live, tu, darf } = useDaten()
  const { ziel } = live
  const c = alles.ziele.flatMap((g) => g.ziele).find((z) => z.id === ziel.id)
  const modus = c?.optionen ? c.einstellungen.find((s) => s.key === "reihenfolge") : undefined
  return (
    <section className="flex flex-col gap-4 rounded-2xl border bg-card p-4 md:p-5">
      <div className="flex flex-wrap items-center gap-3">
        <Bild bild={ziel.bild} className="size-10" />
        <div className="min-w-40 flex-1">
          <p className="text-sm text-muted-foreground">{t("Aktives Ziel")}</p>
          <p className="font-medium">{ziel.name}</p>
        </div>
        <Button className="h-10 md:h-9" variant="outline" onClick={zeige}>
          <ListChecksIcon /> {t("Übersicht")}
        </Button>
      </div>
      {ziel.stand.slice(0, 8).map((s) => (
        <div key={s.id}>
          <div className="flex justify-between gap-3 text-sm">
            <span className="min-w-0 truncate">
              <span className="font-medium" style={{ color: s.farbe ?? undefined }}>
                {s.name}
              </span>
              {s.aktuell && <span className="text-muted-foreground"> · {t("jetzt: {0}", s.aktuell.name)}</span>}
            </span>
            <span className="shrink-0 tabular-nums">{s.gesamt ? `${s.fertig} / ${s.gesamt}` : t("{0} Punkte", s.punkte)}</span>
          </div>
          {s.gesamt > 0 && <Progress className="mt-2" value={(s.fertig / s.gesamt) * 100} aria-label={s.name} />}
        </div>
      ))}
      {modus && (
        <fieldset disabled={!darf("manage.goal")} className="grid gap-2 border-t pt-4 sm:grid-cols-2">
          <legend className="sr-only">{t("Modus")}</legend>
          {[
            { wert: 0, icon: ShuffleIcon, name: t("Freie Wahl"), text: t("Ihr entscheidet selbst, was als Nächstes dran ist.") },
            { wert: 1, icon: ListOrderedIcon, name: t("Vorgegeben"), text: t("Es zählt immer nur das angezeigte Ziel, dann kommt das nächste.") },
          ].map((m) => (
            <button
              key={m.wert}
              type="button"
              aria-pressed={modus.wert === m.wert}
              onClick={() => void tu("einstellung", { id: ziel.id, key: "reihenfolge", wert: m.wert })}
              className={cn("flex items-start gap-3 rounded-xl border p-3 text-left outline-none focus-visible:ring-3 focus-visible:ring-ring/50", modus.wert === m.wert ? "border-primary bg-primary/10" : "hover:bg-accent")}
            >
              <m.icon className="mt-0.5 size-4 shrink-0" />
              <span>
                <span className="block text-sm font-medium">{m.name}</span>
                <span className="block text-xs leading-relaxed text-muted-foreground">{m.text}</span>
              </span>
            </button>
          ))}
        </fieldset>
      )}
    </section>
  )
}

function Uebersicht() {
  const { live } = useDaten()
  const [zeilen, setZeilen] = useState<Zeile[]>([])
  const [suche, setSuche] = useState("")
  const [filter, setFilter] = useState<Filter>("alles")
  const [max, setMax] = useState(120)
  const stand = JSON.stringify(live.ziel.stand.map((s) => [s.id, s.fertig, s.gesamt, s.punkte, s.fest, s.aktuell?.name])) + live.ziel.id
  useEffect(() => {
    hole<Zeile[]>("eintraege").then(setZeilen).catch(melde)
  }, [stand])
  if (zeilen.length === 0) return <p className="rounded-xl border border-dashed p-6 text-sm text-muted-foreground">{t("Dieses Ziel hat noch keine Einträge.")}</p>
  const fertig = zeilen.filter((z) => z.wer.length > 0).length
  const wort = suche.trim().toLowerCase()
  const l = zeilen.filter((z) => (filter === "alles" || (filter === "fertig") === z.wer.length > 0) && z.name.toLowerCase().includes(wort))
  const knoepfe: [Filter, string, number][] = [
    ["alles", t("Alles"), zeilen.length],
    ["fertig", t("Geschafft"), fertig],
    ["offen", t("Offen"), zeilen.length - fertig],
  ]
  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-col gap-2 sm:flex-row">
        <Input className="h-11 sm:flex-1 md:h-10" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder={t("Suchen")} aria-label={t("Suchen")} />
        <div className="grid grid-cols-3 gap-2">
          {knoepfe.map(([f, name, n]) => (
            <Button key={f} className="h-11 md:h-10" variant={filter === f ? "default" : "outline"} aria-pressed={filter === f} onClick={() => setFilter(f)}>
              {name} <span className="tabular-nums opacity-70">{n}</span>
            </Button>
          ))}
        </div>
      </div>
      <ul className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {l.slice(0, max).map((z, i) => (
          <li key={i} className={cn("flex items-center gap-3 rounded-lg border bg-card px-3 py-2 text-sm", z.wer.length > 0 && "border-green-600/40 bg-green-600/10", z.aktuell && "border-primary bg-primary/10")}>
            <Bild bild={z.bild} />
            <span className="min-w-0 flex-1">
              <span className="block truncate font-medium">{z.name}</span>
              <span className="block truncate text-xs text-muted-foreground">{z.wer.length ? z.wer.join(", ") : z.aktuell ? t("Aktuell gesucht") : t("Offen")}</span>
            </span>
            {z.wer.length > 0 && <CheckIcon className="size-4 shrink-0 text-green-500" />}
          </li>
        ))}
      </ul>
      {l.length === 0 && <p className="text-sm text-muted-foreground">{t("Nichts gefunden.")}</p>}
      {l.length > max && (
        <Button variant="outline" onClick={() => setMax(max + 240)}>
          {t("Mehr zeigen ({0})", l.length - max)}
        </Button>
      )}
    </div>
  )
}

export function Ziele() {
  const { alles } = useDaten()
  const start = alles.ziele.find((g) => g.ziele.some((z) => z.an))?.id ?? alles.ziele[0].id
  const [reiter, setReiter] = useState(start)
  return (
    <Seite titel={t("Ziele & Battles")} text={t("Das Ziel bestimmt, wann die Runde endet und wer gewinnt. Es ist immer genau eines aktiv.")}>
      <AktivesZiel zeige={() => setReiter("stand")} />
      <Tabs value={reiter} onValueChange={(v) => setReiter(String(v))}>
        <div className="-mx-4 overflow-x-auto px-4 [scrollbar-width:none] md:mx-0 md:px-0">
          <TabsList className="group-data-horizontal/tabs:h-11 md:group-data-horizontal/tabs:h-9">
            <TabsTrigger value="stand" className="px-3">
              {t("Übersicht")}
            </TabsTrigger>
            {alles.ziele.map((g) => (
              <TabsTrigger key={g.id} value={g.id} className="px-3">
                {g.name}
              </TabsTrigger>
            ))}
          </TabsList>
        </div>
        {alles.ziele.map((g) => (
          <TabsContent key={g.id} value={g.id} className="mt-3 grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {g.ziele.map((z) => (
              <ChallengeKarte key={z.id} c={z} ziel />
            ))}
          </TabsContent>
        ))}
        <TabsContent value="stand" className="mt-3">
          <Uebersicht />
        </TabsContent>
      </Tabs>
    </Seite>
  )
}
