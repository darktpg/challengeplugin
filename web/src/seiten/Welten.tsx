import { HouseIcon } from "lucide-react"
import { useState } from "react"

import { Bild, Seite, Sicher } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import type { Alles } from "@/lib/api"
import { useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"

export function Welten() {
  const { alles, tu } = useDaten()
  const [wahl, setWahl] = useState<Alles["welten"][number] | null>(null)
  const [wort, setWort] = useState("")
  return (
    <Seite
      titel={t("Welten")}
      text={t("Jede Welt bekommt einen eigenen Nether und ein eigenes Ende. Alle Spieler werden sofort hingebracht.")}
      aktion={
        <Button variant="outline" onClick={() => void tu("welt", { id: "haupt" }, t("Zurück in der Hauptwelt"))}>
          <HouseIcon /> {t("Zur Hauptwelt")}
        </Button>
      }
    >
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        {alles.welten.map((w) => (
          <button key={w.id} type="button" onClick={() => setWahl(w)} className="flex items-start gap-3 rounded-xl border bg-card p-3 text-left transition-colors outline-none hover:border-primary/60 focus-visible:ring-3 focus-visible:ring-ring/50">
            <Bild bild={w.bild} className="size-9" />
            <span>
              <span className="block text-sm font-medium">{w.name}</span>
              <span className="mt-0.5 block text-xs leading-relaxed text-muted-foreground">{w.text}</span>
            </span>
          </button>
        ))}
      </div>
      <section className="rounded-2xl border border-destructive/40 p-5">
        <h2 className="font-medium">{t("Alles zurücksetzen")}</h2>
        <p className="mt-1 max-w-prose text-sm text-muted-foreground">{t("Löscht die Hauptwelt und alle erzeugten Welten endgültig und startet den Server mit neuem Seed neu. Einstellungen bleiben erhalten. Tippe LÖSCHEN zum Bestätigen.")}</p>
        <form
          className="mt-4 flex flex-wrap gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            void tu("weltreset", { bestaetigung: wort }, t("Der Server startet neu"))
          }}
        >
          <Input className="h-10 w-44" value={wort} onChange={(e) => setWort(e.target.value)} aria-label="LÖSCHEN" placeholder="LÖSCHEN" />
          <Button type="submit" className="h-10" variant="destructive" disabled={wort !== "LÖSCHEN"}>
            {t("Welten löschen")}
          </Button>
        </form>
      </section>
      <Sicher offen={wahl !== null} zu={() => setWahl(null)} titel={wahl?.name ?? ""} text={t("Die Welt wird erstellt und alle Spieler werden hingebracht. Der Server kann dabei kurz stocken.")} knopf={t("Erstellen")} ja={() => wahl && void tu("welt", { id: wahl.id }, t("Die Welt wird erstellt"))} />
    </Seite>
  )
}
