import { SearchIcon } from "lucide-react"
import { useMemo, useState } from "react"

import { Bild, Seite } from "@/components/bausteine"
import { ChallengeKarte } from "@/components/challenge-karte"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

function Liste({ regel, titel, text }: { regel: boolean; titel: string; text: string }) {
  const { alles } = useDaten()
  const [wahl, setWahl] = useState("")
  const [suche, setSuche] = useState("")
  const [nurAn, setNurAn] = useState(false)
  const kategorien = useMemo(() => alles.kategorien.filter((k) => k.regel === regel && k.challenges.length > 0), [alles, regel])
  const wort = suche.trim().toLowerCase()
  const sichtbar = kategorien
    // Beim Suchen immer alle Kategorien durchsuchen.
    .filter((k) => wort || nurAn || (wahl || kategorien[0]?.id) === k.id)
    .map((k) => ({ ...k, challenges: k.challenges.filter((c) => (!nurAn || c.an) && (!wort || `${c.name} ${c.text}`.toLowerCase().includes(wort))) }))
    .filter((k) => k.challenges.length > 0)

  // Wer hier nach "Alle Mobs" sucht, soll das passende Ziel trotzdem finden.
  const ziele = regel || !wort ? [] : alles.ziele.flatMap((g) => g.ziele).filter((z) => (!nurAn || z.an) && `${z.name} ${z.text}`.toLowerCase().includes(wort))

  return (
    <Seite titel={titel} text={text}>
      <div className="flex gap-2">
        <div className="relative flex-1">
          <SearchIcon className="absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input className="h-11 pl-9 md:h-10" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder={t("Suchen")} aria-label={t("Suchen")} />
        </div>
        <Button className="h-11 md:h-10" variant={nurAn ? "default" : "outline"} aria-pressed={nurAn} onClick={() => setNurAn(!nurAn)}>
          {t("Nur aktive")}
        </Button>
      </div>
      {!wort && !nurAn && (
        <div className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1 [scrollbar-width:none] md:mx-0 md:flex-wrap md:px-0">
          {kategorien.map((k) => {
            const an = k.challenges.filter((c) => c.an).length
            const aktiv = (wahl || kategorien[0].id) === k.id
            return (
              <button key={k.id} type="button" aria-pressed={aktiv} onClick={() => setWahl(k.id)} className={cn("flex h-11 shrink-0 items-center gap-2 rounded-full border bg-card pr-4 pl-2.5 text-sm outline-none focus-visible:ring-3 focus-visible:ring-ring/50 md:h-10", aktiv && "border-primary bg-primary text-primary-foreground")}>
                <Bild bild={k.bild} className="size-6" />
                {k.name}
                {an > 0 && <span className="tabular-nums opacity-70">{an}</span>}
              </button>
            )
          })}
        </div>
      )}
      {sichtbar.map((k) => (
        <section key={k.id}>
          {wort || nurAn ? <h2 className="mb-3 text-sm font-medium text-muted-foreground">{k.name}</h2> : <p className="mb-3 text-sm text-muted-foreground">{k.text}</p>}
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {k.challenges.map((c) => (
              <ChallengeKarte key={c.id} c={c} />
            ))}
          </div>
        </section>
      ))}
      {ziele.length > 0 && (
        <section>
          <h2 className="mb-3 text-sm font-medium text-muted-foreground">{t("Ziele & Battles")}</h2>
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {ziele.map((z) => (
              <ChallengeKarte key={z.id} c={z} ziel />
            ))}
          </div>
        </section>
      )}
      {sichtbar.length + ziele.length === 0 && <p className="rounded-xl border border-dashed p-6 text-sm text-muted-foreground">{t("Nichts gefunden.")}</p>}
    </Seite>
  )
}

export const Challenges = () => <Liste regel={false} titel={t("Challenges")} text={t("Alle lassen sich kombinieren und wirken sofort, solange der Timer läuft.")} />
export const Regeln = () => <Liste regel titel={t("Regeln")} text={t("Schwierigkeit, Konsequenzen, Hilfen und Anzeigen.")} />
