import { useEffect, useState } from "react"

import { Bild } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Switch } from "@/components/ui/switch"
import { hole, sende, type Challenge } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

type Option = { key: string; name: string; bild: string; ohne: boolean }

/** Ganze Arten ("ITEM|*") zuerst, danach alphabetisch nach dem angezeigten Namen. */
const sortiert = (l: Option[]) => l.sort((a, b) => Number(b.key.endsWith("|*")) - Number(a.key.endsWith("|*")) || a.name.localeCompare(b.name))

/** Einzelne Mobs, Items, Biome ... abwählen. */
export function Optionen({ c }: { c: Challenge }) {
  const { neu } = useDaten()
  const [liste, setListe] = useState<Option[] | null>(null)
  const [suche, setSuche] = useState("")
  const [max, setMax] = useState(60)
  // Bei Battles hängt die Auswahl von der eingestellten Schwierigkeit ab.
  const stufe = c.einstellungen.find((s) => s.key === "stufe")?.wert
  useEffect(() => {
    hole<Option[]>(`optionen/${c.id}`).then((l) => setListe(sortiert(l))).catch(melde)
  }, [c.id, stufe])

  if (!liste) return <p className="text-sm text-muted-foreground">{t("Wird geladen …")}</p>
  const wort = suche.trim().toLowerCase()
  const l = liste.filter((o) => !wort || `${o.name} ${o.key.replaceAll("_", " ")}`.toLowerCase().includes(wort))
  const an = liste.filter((o) => !o.ohne).length

  const setze = async (keys: string[], ohne: boolean) => {
    const s = new Set(keys)
    setListe(liste.map((o) => (s.has(o.key) ? { ...o, ohne } : o)))
    try {
      await sende("ohne", { id: c.id, keys, ohne })
    } catch (e) {
      melde(e)
      setListe(sortiert(await hole<Option[]>(`optionen/${c.id}`)))
    }
    await neu()
  }

  return (
    <section className="flex flex-col gap-3 border-t pt-5">
      <div className="flex items-baseline justify-between gap-3">
        <h3 className="text-sm font-medium">{t("Was soll zählen?")}</h3>
        <span className="text-sm text-muted-foreground tabular-nums">{t("{0} von {1}", an, liste.length)}</span>
      </div>
      <Input className="h-10 md:h-9" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder={t("Suchen")} aria-label={t("Suchen")} />
      <div className="flex gap-2">
        <Button className="h-10 flex-1 md:h-8" variant="outline" disabled={!l.some((o) => o.ohne)} onClick={() => void setze(l.map((o) => o.key), false)}>
          {wort ? t("Treffer auswählen") : t("Alle auswählen")}
        </Button>
        <Button className="h-10 flex-1 md:h-8" variant="outline" disabled={!l.some((o) => !o.ohne)} onClick={() => void setze(l.map((o) => o.key), true)}>
          {wort ? t("Treffer abwählen") : t("Alle abwählen")}
        </Button>
      </div>
      <ul className="flex flex-col">
        {l.slice(0, max).map((o) => (
          <li key={o.key}>
            <label className="flex min-h-11 cursor-pointer items-center gap-3 text-sm md:min-h-10">
              <Bild bild={o.bild} className={cn("size-7", o.ohne && "opacity-40 grayscale")} />
              <span className={cn("min-w-0 flex-1 truncate", o.ohne && "text-muted-foreground line-through")}>{o.name}</span>
              <Switch checked={!o.ohne} onCheckedChange={(v) => void setze([o.key], !v)} />
            </label>
          </li>
        ))}
      </ul>
      {l.length === 0 && <p className="text-sm text-muted-foreground">{t("Nichts gefunden.")}</p>}
      {l.length > max && (
        <Button variant="outline" onClick={() => setMax(max + 200)}>
          {t("Mehr zeigen ({0})", l.length - max)}
        </Button>
      )}
    </section>
  )
}
