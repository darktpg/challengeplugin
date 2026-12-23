import { CopyIcon, CopyPlusIcon, PencilIcon, PlusIcon, Trash2Icon } from "lucide-react"
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react"
import { toast } from "sonner"

import { Seite, Sicher } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { hole, sende } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { Ansicht } from "@/obs/Ansicht"
import { Designer } from "@/obs/Designer"
import { BEISPIEL, VORLAGEN, neueId, type Design, type Quelle } from "@/obs/modell"

export async function kopiere(text: string) {
  try {
    await navigator.clipboard.writeText(text)
  } catch {
    // Ohne HTTPS gibt es keine Zwischenablage-API, daher der alte Weg.
    const f = document.createElement("textarea")
    f.value = text
    document.body.append(f)
    f.select()
    document.execCommand("copy")
    f.remove()
  }
  toast.success(t("Adresse kopiert"))
}

function Vorschau({ design }: { design: Design }) {
  const { live } = useDaten()
  const box = useRef<HTMLDivElement>(null)
  const [mass, setMass] = useState({ w: 1, h: 1 })
  useLayoutEffect(() => {
    const o = new ResizeObserver(([e]) => setMass({ w: e.contentRect.width, h: e.contentRect.height }))
    o.observe(box.current!)
    return () => o.disconnect()
  }, [])
  const k = Math.min((mass.w - 24) / design.breite, (mass.h - 24) / design.hoehe)
  return (
    <div ref={box} className="schachbrett relative aspect-video overflow-hidden rounded-t-xl border-b">
      <div className="absolute top-1/2 left-1/2" style={{ transform: `translate(-50%,-50%) scale(${k})` }}>
        <Ansicht design={design} live={live.ziel.stand.length ? live : BEISPIEL} />
      </div>
    </div>
  )
}

export function Quellen() {
  const [quellen, setQuellen] = useState<Quelle[] | null>(null)
  const [neu, setNeu] = useState(false)
  const [offen, setOffen] = useState<{ schluessel: string | null; design: Design } | null>(null)
  const [weg, setWeg] = useState<Quelle | null>(null)
  const lade = useCallback(() => hole<Quelle[]>("quellen").then((l) => setQuellen(l.sort((a, b) => a.design.name.localeCompare(b.design.name)))).catch(melde), [])
  useEffect(() => void lade(), [lade])

  if (offen)
    return (
      <Designer
        start={offen.design}
        schluessel={offen.schluessel}
        zurueck={() => {
          setOffen(null)
          void lade()
        }}
      />
    )

  return (
    <Seite
      titel={t("OBS-Quellen")}
      text={t("Baue Anzeigen für deinen Stream. Jede Quelle hat eine eigene Adresse, so kann jeder Streamer seine eigene einbinden.")}
      aktion={
        <Button className="h-10 md:h-9" onClick={() => setNeu(true)}>
          <PlusIcon /> {t("Neue Quelle")}
        </Button>
      }
    >
      {quellen?.length === 0 && (
        <div className="rounded-2xl border border-dashed p-8">
          <p className="font-medium">{t("Noch keine Quelle")}</p>
          <p className="mt-1 text-sm text-muted-foreground">{t("Starte mit einer Vorlage, zum Beispiel für All Mobs, und passe sie an.")}</p>
        </div>
      )}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {quellen?.map((q) => (
          <article key={q.schluessel} className="rounded-xl border bg-card">
            <Vorschau design={q.design} />
            <div className="p-3">
              <p className="truncate font-medium">{q.design.name}</p>
              <p className="text-xs text-muted-foreground tabular-nums">
                {q.design.breite} × {q.design.hoehe}
              </p>
              <div className="mt-3 flex gap-1.5">
                <Button className="h-10 flex-1 md:h-9" variant="outline" onClick={() => void kopiere(q.url)}>
                  <CopyIcon /> {t("Adresse")}
                </Button>
                <Button className="size-10 md:size-9" size="icon" variant="outline" aria-label={t("{0} bearbeiten", q.design.name)} onClick={() => setOffen(q)}>
                  <PencilIcon />
                </Button>
                <Button
                  className="size-10 md:size-9"
                  size="icon"
                  variant="ghost"
                  aria-label={t("{0} duplizieren", q.design.name)}
                  onClick={() => sende("quelle", { design: { ...q.design, name: `${q.design.name} 2`, elemente: q.design.elemente.map((e) => ({ ...e, id: neueId() })) } }).then(lade).catch(melde)}
                >
                  <CopyPlusIcon />
                </Button>
                <Button className="size-10 md:size-9" size="icon" variant="ghost" aria-label={t("{0} löschen", q.design.name)} onClick={() => setWeg(q)}>
                  <Trash2Icon />
                </Button>
              </div>
            </div>
          </article>
        ))}
      </div>
      {!!quellen?.length && (
        <section className="rounded-2xl border bg-card p-5 text-sm">
          <h2 className="font-medium">{t("In OBS einbinden")}</h2>
          <ol className="mt-3 flex list-decimal flex-col gap-1.5 pl-5 text-muted-foreground">
            <li>{t("Bei Quellen auf + klicken und Browser wählen.")}</li>
            <li>{t("Die kopierte Adresse bei URL einfügen.")}</li>
            <li>{t("Breite und Höhe auf die Werte unter dem Namen der Quelle stellen.")}</li>
          </ol>
          <p className="mt-3 text-muted-foreground">{t("Änderungen erscheinen nach dem Speichern automatisch in OBS. Wer die Adresse kennt, kann die Anzeige sehen, aber nichts verändern.")}</p>
        </section>
      )}
      <Dialog open={neu} onOpenChange={setNeu}>
        <DialogContent className="max-h-[85svh] overflow-y-auto sm:max-w-lg">
          <DialogHeader>
            <DialogTitle>{t("Womit starten?")}</DialogTitle>
            <DialogDescription>{t("Danach lässt sich alles verschieben und ändern.")}</DialogDescription>
          </DialogHeader>
          <div className="grid gap-2">
            {VORLAGEN.map((v) => (
              <button
                key={v.id}
                type="button"
                className="flex items-center gap-3 rounded-xl border p-3 text-left outline-none hover:border-primary/60 focus-visible:ring-3 focus-visible:ring-ring/50"
                onClick={() => {
                  setNeu(false)
                  const d = v.design()
                  setOffen({ schluessel: null, design: { ...d, name: t(d.name), elemente: d.elemente.map((e) => ({ ...e, text: t(e.text) })) } })
                }}
              >
                <span className="flex-1">
                  <span className="block text-sm font-medium">{t(v.name)}</span>
                  <span className="block text-xs text-muted-foreground">{t(v.text)}</span>
                </span>
              </button>
            ))}
          </div>
        </DialogContent>
      </Dialog>
      <Sicher offen={weg !== null} zu={() => setWeg(null)} titel={t("{0} löschen?", weg?.design.name ?? "")} text={t("Die Adresse funktioniert danach in OBS nicht mehr.")} knopf={t("Löschen")} ja={() => weg && sende("quelleweg", { schluessel: weg.schluessel }).then(lade).catch(melde)} />
    </Seite>
  )
}
