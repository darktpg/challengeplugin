import { CopyIcon, PlayIcon, Trash2Icon } from "lucide-react"
import { useCallback, useEffect, useState } from "react"

import { Seite, Sicher } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Textarea } from "@/components/ui/textarea"
import { hole } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { kopiere } from "@/lib/kopiere"

type Vorlage = { id: string; name: string; code: string; fest: boolean }

export function Vorlagen() {
  const { tu, alles } = useDaten()
  const [liste, setListe] = useState<Vorlage[]>([])
  const [name, setName] = useState("")
  const [code, setCode] = useState("")
  const [laden, setLaden] = useState<{ name: string; daten: object } | null>(null)
  const [weg, setWeg] = useState<Vorlage | null>(null)
  const lade = useCallback(() => hole<Vorlage[]>("vorlagen").then(setListe).catch(melde), [])
  useEffect(() => void lade(), [lade, alles.sprache])
  const sauber = code.replace(/\s/g, "")
  const gueltig = /^CP1\.[\w-]{10,}$/.test(sauber)

  return (
    <Seite titel={t("Vorlagen")} text={t("Speichere Ziel, Challenges, Regeln und alle Einstellungen zusammen. Laden stellt alles genau so wieder her.")}>
      <form
        className="flex flex-wrap gap-2 rounded-2xl border bg-card p-4"
        onSubmit={(e) => {
          e.preventDefault()
          void tu("vorlagespeichern", { name }, t("Vorlage gespeichert")).then((ok) => {
            if (ok) setName("")
            void lade()
          })
        }}
      >
        <Input className="h-10 min-w-48 flex-1" maxLength={50} value={name} onChange={(e) => setName(e.target.value)} placeholder={t("Name der Vorlage")} aria-label={t("Name der Vorlage")} />
        <Button type="submit" className="h-10" disabled={!name.trim()}>
          {t("Aktuellen Stand speichern")}
        </Button>
      </form>

      <ul className="divide-y rounded-xl border bg-card">
        {liste.map((v) => (
          <li key={v.id} className="flex flex-wrap items-center gap-2 py-2 pr-2 pl-4">
            <div className="min-w-40 flex-1">
              <p className="text-sm font-medium">{v.name}</p>
              {v.fest && <p className="text-xs text-muted-foreground">{t("Mitgeliefert")}</p>}
            </div>
            <Button className="h-10 md:h-9" variant="outline" onClick={() => setLaden({ name: v.name, daten: { id: v.id } })}>
              <PlayIcon /> {t("Laden")}
            </Button>
            <Button className="h-10 md:h-9" variant="ghost" onClick={() => void kopiere(v.code, t("Code kopiert"))}>
              <CopyIcon /> {t("Code")}
            </Button>
            <Button className={v.fest ? "invisible size-10 md:size-9" : "size-10 md:size-9"} size="icon" variant="ghost" aria-label={t("{0} löschen", v.name)} onClick={() => setWeg(v)}>
              <Trash2Icon />
            </Button>
          </li>
        ))}
      </ul>

      <section className="flex flex-col gap-3 rounded-2xl border bg-card p-4">
        <h2 className="font-medium">{t("Code von Freunden")}</h2>
        <Textarea className="min-h-20 font-mono text-base break-all md:text-xs" value={code} onChange={(e) => setCode(e.target.value)} placeholder="CP1.…" aria-label={t("Vorlagen-Code")} />
        <div className="flex flex-wrap gap-2">
          <Button className="h-10 md:h-9" disabled={!gueltig} onClick={() => setLaden({ name: t("Geteilte Vorlage"), daten: { code: sauber } })}>
            <PlayIcon /> {t("Laden")}
          </Button>
          <Button
            className="h-10 md:h-9"
            variant="outline"
            disabled={!gueltig || !name.trim()}
            onClick={() =>
              void tu("vorlagespeichern", { name, code: sauber }, t("Vorlage gespeichert")).then((ok) => {
                if (ok) {
                  setName("")
                  setCode("")
                }
                void lade()
              })
            }
          >
            {t("Unter dem Namen oben speichern")}
          </Button>
        </div>
        {sauber && !gueltig && <p className="text-sm text-destructive">{t("Das ist kein gültiger Vorlagen-Code")}</p>}
      </section>

      <Sicher offen={laden !== null} zu={() => setLaden(null)} titel={t("{0} laden?", laden?.name ?? "")} text={t("Ziel, Challenges, Regeln und gesperrte Items werden ersetzt. Timer und Fortschritt bleiben.")} knopf={t("Laden")} ja={() => laden && void tu("vorlageladen", laden.daten, t("Vorlage geladen"))} />
      <Sicher offen={weg !== null} zu={() => setWeg(null)} titel={t("{0} löschen?", weg?.name ?? "")} text={t("Schon geteilte Codes funktionieren weiter.")} knopf={t("Löschen")} ja={() => weg && void tu("vorlageweg", { id: weg.id }, t("Gelöscht")).then(lade)} />
    </Seite>
  )
}
