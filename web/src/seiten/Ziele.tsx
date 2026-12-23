import { CheckIcon } from "lucide-react"
import { useEffect, useState } from "react"

import { Bild, Seite } from "@/components/bausteine"
import { ChallengeKarte } from "@/components/challenge-karte"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs"
import { hole } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

type Zeile = { name: string; bild: string; wer: string[]; aktuell: boolean }

function Fortschritt() {
  const { live } = useDaten()
  const [zeilen, setZeilen] = useState<Zeile[]>([])
  const [suche, setSuche] = useState("")
  const [offen, setOffen] = useState(false)
  const [max, setMax] = useState(120)
  const stand = JSON.stringify(live.ziel.stand.map((s) => [s.id, s.fertig, s.punkte, s.aktuell?.name])) + live.ziel.id
  useEffect(() => {
    hole<Zeile[]>("eintraege").then(setZeilen).catch(melde)
  }, [stand])
  const l = zeilen.filter((z) => (!offen || z.wer.length === 0) && z.name.toLowerCase().includes(suche.toLowerCase()))
  if (zeilen.length === 0) return <p className="rounded-xl border border-dashed p-6 text-sm text-muted-foreground">{t("Dieses Ziel hat noch keine Einträge.")}</p>
  return (
    <div className="flex flex-col gap-4">
      <div className="flex gap-2">
        <Input className="h-11 flex-1 md:h-10" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder={t("Suchen")} aria-label={t("Suchen")} />
        <Button className="h-11 md:h-10" variant={offen ? "default" : "outline"} aria-pressed={offen} onClick={() => setOffen(!offen)}>
          {t("Nur offene")}
        </Button>
      </div>
      <ul className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {l.slice(0, max).map((z, i) => (
          <li key={i} className={cn("flex items-center gap-3 rounded-lg border bg-card px-3 py-2 text-sm", z.wer.length > 0 && "opacity-70", z.aktuell && "border-primary bg-primary/10")}>
            <Bild bild={z.bild} />
            <span className="min-w-0 flex-1">
              <span className="block truncate font-medium">{z.name}</span>
              <span className="block truncate text-xs text-muted-foreground">{z.wer.length ? z.wer.join(", ") : z.aktuell ? t("Aktuell gesucht") : t("Offen")}</span>
            </span>
            {z.wer.length > 0 && <CheckIcon className="size-4 shrink-0 text-green-500" />}
          </li>
        ))}
      </ul>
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
  return (
    <Seite titel={t("Ziele & Battles")} text={t("Das Ziel bestimmt, wann die Runde endet und wer gewinnt. Es ist immer genau eines aktiv.")}>
      <Tabs defaultValue={start}>
        <div className="-mx-4 overflow-x-auto px-4 [scrollbar-width:none] md:mx-0 md:px-0">
          <TabsList className="group-data-horizontal/tabs:h-11 md:group-data-horizontal/tabs:h-9">
            {alles.ziele.map((g) => (
              <TabsTrigger key={g.id} value={g.id} className="px-3">
                {g.name}
              </TabsTrigger>
            ))}
            <TabsTrigger value="stand" className="px-3">
              {t("Fortschritt")}
            </TabsTrigger>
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
          <Fortschritt />
        </TabsContent>
      </Tabs>
    </Seite>
  )
}
