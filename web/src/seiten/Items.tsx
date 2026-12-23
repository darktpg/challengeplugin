import { useEffect, useState } from "react"

import { Bild, Seite } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Switch } from "@/components/ui/switch"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs"
import { hole, sende } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

type Item = { id: string; name: string; gesperrt: boolean }

export function Items() {
  const { alles, tu } = useDaten()
  const [items, setItems] = useState<Item[]>([])
  const [suche, setSuche] = useState("")
  const [nur, setNur] = useState(false)
  const [max, setMax] = useState(120)
  const lade = () => hole<Item[]>("items").then(setItems).catch(melde)
  useEffect(() => void lade(), [alles.sprache])
  const wort = suche.trim().toLowerCase()
  const l = items.filter((i) => (!nur || i.gesperrt) && (!wort || i.name.toLowerCase().includes(wort) || i.id.toLowerCase().includes(wort.replaceAll(" ", "_"))))
  const gesperrt = items.filter((i) => i.gesperrt).length

  const schalte = (i: Item) => {
    setItems(items.map((x) => (x.id === i.id ? { ...x, gesperrt: !i.gesperrt } : x)))
    sende("item", { id: i.id, an: !i.gesperrt }).catch((e) => {
      melde(e)
      void lade()
    })
  }

  return (
    <Seite titel={t("Items & Schaden")} text={t("Nimm einzelne Items aus dem Spiel oder schalte Schadensarten ab.")}>
      <Tabs defaultValue="items">
        <TabsList className="group-data-horizontal/tabs:h-11 md:group-data-horizontal/tabs:h-9">
          <TabsTrigger value="items" className="px-4">
            {t("Items & Blöcke")}
          </TabsTrigger>
          <TabsTrigger value="schaden" className="px-4">
            {t("Schadensarten")}
          </TabsTrigger>
        </TabsList>
        <TabsContent value="items" className="mt-3 flex flex-col gap-4">
          <div className="flex flex-wrap gap-2">
            <Input className="h-11 min-w-48 flex-1 md:h-10" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder={t("Suchen")} aria-label={t("Suchen")} />
            <Button className="h-11 md:h-10" variant={nur ? "default" : "outline"} aria-pressed={nur} onClick={() => setNur(!nur)}>
              {t("Gesperrte ({0})", gesperrt)}
            </Button>
            {gesperrt > 0 && (
              <Button className="h-11 md:h-10" variant="ghost" onClick={() => void tu("itemsfrei").then(lade)}>
                {t("Alle erlauben")}
              </Button>
            )}
          </div>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-5">
            {l.slice(0, max).map((i) => (
              <button key={i.id} type="button" aria-pressed={i.gesperrt} onClick={() => schalte(i)} className={cn("flex min-h-12 items-center gap-2 rounded-lg border bg-card px-2.5 py-2 text-left text-xs outline-none focus-visible:ring-3 focus-visible:ring-ring/50", i.gesperrt && "border-destructive/60 bg-destructive/10 text-muted-foreground line-through")}>
                <Bild bild={`item/${i.id}`} className={cn("size-7", i.gesperrt && "opacity-40 grayscale")} />
                <span className="line-clamp-2">{i.name}</span>
              </button>
            ))}
          </div>
          {l.length > max && (
            <Button variant="outline" onClick={() => setMax(max + 240)}>
              {t("Mehr zeigen ({0})", l.length - max)}
            </Button>
          )}
        </TabsContent>
        <TabsContent value="schaden" className="mt-3">
          <ul className="grid gap-x-8 rounded-xl border bg-card px-4 sm:grid-cols-2">
            {alles.schadensarten.map((s) => (
              <li key={s.id}>
                <label className="flex min-h-12 items-center justify-between gap-3 text-sm">
                  <span className={cn(s.aus && "text-muted-foreground line-through")}>{s.name}</span>
                  <Switch checked={!s.aus} onCheckedChange={(an) => void tu("schaden", { id: s.id, an: !an })} />
                </label>
              </li>
            ))}
          </ul>
        </TabsContent>
      </Tabs>
    </Seite>
  )
}
