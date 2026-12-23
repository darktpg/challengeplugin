import { ArrowLeftIcon, CopyIcon, CopyPlusIcon, ImageUpIcon, MoveDownIcon, MoveUpIcon, PlusIcon, Redo2Icon, SaveIcon, Trash2Icon, Undo2Icon, Volume2Icon } from "lucide-react"
import { useCallback, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from "react"
import { toast } from "sonner"

import { Auswahl, Sicher, Zahl } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { Input } from "@/components/ui/input"
import { Slider } from "@/components/ui/slider"
import { Switch } from "@/components/ui/switch"
import { Textarea } from "@/components/ui/textarea"
import { ladeHoch, sende, type Art } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"
import { kopiere } from "@/lib/kopiere"
import { ElementAnsicht } from "./Ansicht"
import { Griff } from "./Griff"
import { ANIMATIONEN, ARTEN, BEISPIEL, FREI, SCHRIFTNAMEN, TOENE, TYPEN, VARIABLEN, element, fokusFuer, fuelle, neueId, standFuer, type Design, type Element, type Frei, type Typ } from "./modell"
import { spiele } from "./toene"

function Zeile({ name, children }: { name: string; children: ReactNode }) {
  return (
    <div className="grid min-h-10 grid-cols-[7.5rem_1fr] items-center gap-3 text-sm">
      <span className="text-muted-foreground">{name}</span>
      {children}
    </div>
  )
}

function Regler({ name, wert, min, max, einheit = "", onWert }: { name: string; wert: number; min: number; max: number; einheit?: string; onWert: (n: number) => void }) {
  return (
    <Zeile name={name}>
      <span className="flex items-center gap-3">
        <Slider aria-label={name} min={min} max={max} value={[wert]} onValueChange={(v) => onWert(Array.isArray(v) ? v[0] : (v as number))} />
        <span className="w-12 shrink-0 text-right tabular-nums">{wert + einheit}</span>
      </span>
    </Zeile>
  )
}

function Farbe({ name, wert, onWert }: { name: string; wert: string; onWert: (s: string) => void }) {
  return (
    <Zeile name={name}>
      <label className="flex h-10 items-center gap-2 rounded-lg border border-input px-2 md:h-9 dark:bg-input/30">
        <input type="color" value={wert} onChange={(e) => onWert(e.target.value)} className="size-6 cursor-pointer rounded border-0 bg-transparent p-0" />
        <span className="uppercase tabular-nums">{wert}</span>
      </label>
    </Zeile>
  )
}

function Schalter({ name, wert, onWert }: { name: string; wert: boolean; onWert: (b: boolean) => void }) {
  return (
    <label className="flex min-h-10 items-center justify-between text-sm">
      <span className="text-muted-foreground">{name}</span>
      <Switch checked={wert} onCheckedChange={onWert} />
    </label>
  )
}

export function Designer({ start, schluessel, zurueck }: { start: Design; schluessel: string | null; zurueck: () => void }) {
  const { live: echt, alles } = useDaten()
  const [design, setDesign] = useState(start)
  const [verlauf, setVerlauf] = useState<{ alt: Design[]; neu: Design[] }>({ alt: [], neu: [] })
  const [key, setKey] = useState(schluessel)
  const [url, setUrl] = useState("")
  const [gespeichert, setGespeichert] = useState(schluessel ? JSON.stringify(start) : "")
  const [wahl, setWahl] = useState<string | null>(null)
  const [beispiel, setBeispiel] = useState(echt.ziel.stand.length === 0)
  const [plus, setPlus] = useState(false)
  const [verlassen, setVerlassen] = useState(false)
  const flaeche = useRef<HTMLDivElement>(null)
  const datei = useRef<HTMLInputElement>(null)
  const ton = useRef<HTMLInputElement>(null)
  const letzte = useRef(0)
  const [mass, setMass] = useState({ w: 800, h: 450 })
  const live = beispiel ? BEISPIEL : echt
  const offen = JSON.stringify(design) !== gespeichert
  const e = design.elemente.find((x) => x.id === wahl)

  useLayoutEffect(() => {
    const o = new ResizeObserver(([x]) => setMass({ w: x.contentRect.width, h: x.contentRect.height }))
    o.observe(flaeche.current!)
    return () => o.disconnect()
  }, [])
  const k = Math.max(0.05, Math.min((mass.w - 32) / design.breite, (mass.h - 32) / design.hoehe))

  const setze = useCallback(
    (d: Design) => {
      // Schnelle Folgen (Regler, Tippen) werden zu einem Rückgängig-Schritt.
      const jetzt = Date.now()
      if (jetzt - letzte.current > 600) setVerlauf((v) => ({ alt: [...v.alt.slice(-60), design], neu: [] }))
      letzte.current = jetzt
      setDesign(d)
    },
    [design]
  )
  const aendere = useCallback((id: string, teil: Partial<Element>) => setze({ ...design, elemente: design.elemente.map((x) => (x.id === id ? { ...x, ...teil } : x)) }), [design, setze])
  const loesche = useCallback(
    (id: string) => {
      setze({ ...design, elemente: design.elemente.filter((x) => x.id !== id) })
      setWahl(null)
    },
    [design, setze]
  )
  const zurueckgehen = useCallback(() => {
    if (!verlauf.alt.length) return
    setVerlauf({ alt: verlauf.alt.slice(0, -1), neu: [design, ...verlauf.neu] })
    setDesign(verlauf.alt[verlauf.alt.length - 1])
    letzte.current = 0
  }, [verlauf, design])
  const vorgehen = useCallback(() => {
    if (!verlauf.neu.length) return
    setVerlauf({ alt: [...verlauf.alt, design], neu: verlauf.neu.slice(1) })
    setDesign(verlauf.neu[0])
    letzte.current = 0
  }, [verlauf, design])
  const speichere = useCallback(async () => {
    try {
      const r = await sende<{ schluessel: string; url: string }>("quelle", { schluessel: key, design })
      setKey(r.schluessel)
      setUrl(r.url)
      setGespeichert(JSON.stringify(design))
      toast.success(t("Gespeichert"))
      return r.url
    } catch (x) {
      melde(x)
      return null
    }
  }, [key, design])

  const adresse = async () => {
    const u = offen || !url ? await speichere() : url
    if (u) await kopiere(u)
  }

  useEffect(() => {
    const f = (ev: KeyboardEvent) => {
      const strg = ev.ctrlKey || ev.metaKey
      if (strg && ev.key.toLowerCase() === "s") {
        ev.preventDefault()
        void speichere()
        return
      }
      if ((ev.target as HTMLElement).closest("input,textarea,[role=slider],[role=combobox],[role=listbox],[role=dialog]")) return
      if (strg && ev.key.toLowerCase() === "z") {
        ev.preventDefault()
        if (ev.shiftKey) vorgehen()
        else zurueckgehen()
      } else if (strg && ev.key.toLowerCase() === "y") {
        ev.preventDefault()
        vorgehen()
      } else if (e && (ev.key === "Delete" || ev.key === "Backspace")) loesche(e.id)
      else if (e && ev.key.startsWith("Arrow")) {
        ev.preventDefault()
        const n = ev.shiftKey ? 10 : 1
        aendere(e.id, { x: e.x + (ev.key === "ArrowRight" ? n : ev.key === "ArrowLeft" ? -n : 0), y: e.y + (ev.key === "ArrowDown" ? n : ev.key === "ArrowUp" ? -n : 0) })
      }
    }
    const w = (ev: BeforeUnloadEvent) => offen && ev.preventDefault()
    window.addEventListener("keydown", f)
    window.addEventListener("beforeunload", w)
    return () => {
      window.removeEventListener("keydown", f)
      window.removeEventListener("beforeunload", w)
    }
  }, [e, offen, aendere, loesche, speichere, zurueckgehen, vorgehen])

  const fuege = (neu: Element) => {
    // Neue Elemente landen vollständig auf der Fläche.
    const w = Math.min(neu.w, design.breite), h = Math.min(neu.h, design.hoehe)
    const n = { ...neu, id: neueId(), w, h, x: Math.max(0, Math.min(neu.x, design.breite - w)), y: Math.max(0, Math.min(neu.y, design.hoehe - h)) }
    setze({ ...design, elemente: [...design.elemente, n] })
    setWahl(n.id)
    setPlus(false)
  }
  const ebene = (id: string, r: number) => {
    const l = [...design.elemente]
    const i = l.findIndex((x) => x.id === id)
    if (i + r < 0 || i + r >= l.length) return
    ;[l[i], l[i + r]] = [l[i + r], l[i]]
    setze({ ...design, elemente: l })
  }
  const bildHoch = async (d: File | undefined, feld: "bild" | "tonDatei") => {
    if (!d || !e) return
    try {
      const r = await ladeHoch<{ bild: string }>("bild", d)
      aendere(e.id, { [feld]: r.bild })
    } catch (x) {
      melde(x)
    }
  }
  const titel = (x: Element) => (x.typ === "text" ? fuelle(x.text, live, standFuer(live, design.sicht), fokusFuer(standFuer(live, design.sicht), design.frei, 0, live), design.sicht) || (x.text ? x.text : t("Fläche")) : t(TYPEN[x.typ]))
  const sichten = [
    { value: "", label: t("Automatisch (gemeinsam oder Führender)") },
    ...echt.spieler.map((p) => ({ value: p.id, label: p.name })),
    ...alles.teams.map((x) => ({ value: x.id, label: `Team ${x.name}` })),
  ]
  // Ein gerade nicht verbundener Spieler bleibt als Auswahl erhalten.
  if (design.sicht && !sichten.some((s) => s.value === design.sicht)) sichten.push({ value: design.sicht, label: t("Gespeicherter Spieler (offline)") })
  const schrift = e && !["ziel", "bild", "balken", "raster"].includes(e.typ)
  const liste = e && ["zuletzt", "naechste", "rangliste", "challenges", "spieler", "tode"].includes(e.typ)

  return (
    <div className="-m-4 -mb-28 flex flex-col md:-m-6 md:-mb-10 lg:h-[calc(100svh-3.25rem)]">
      <div className="flex flex-wrap items-center gap-1.5 border-b p-2 md:px-4">
        <Button variant="ghost" size="icon" className="size-10 md:size-9" aria-label={t("Zurück")} onClick={() => (offen ? setVerlassen(true) : zurueck())}>
          <ArrowLeftIcon />
        </Button>
        <Input className="h-10 min-w-32 flex-1 md:h-9 md:max-w-64" value={design.name} maxLength={60} aria-label={t("Name")} onChange={(x) => setze({ ...design, name: x.target.value })} />
        <Button variant="ghost" size="icon" className="size-10 md:size-9" aria-label={t("Rückgängig")} disabled={!verlauf.alt.length} onClick={zurueckgehen}>
          <Undo2Icon />
        </Button>
        <Button variant="ghost" size="icon" className="size-10 md:size-9" aria-label={t("Wiederholen")} disabled={!verlauf.neu.length} onClick={vorgehen}>
          <Redo2Icon />
        </Button>
        <label className="ml-auto flex h-10 items-center gap-2 px-2 text-sm">
          <Switch checked={beispiel} onCheckedChange={setBeispiel} /> {t("Beispieldaten")}
        </label>
        <Button variant="outline" className="h-10 md:h-9" onClick={() => void adresse()}>
          <CopyIcon /> {t("Adresse")}
        </Button>
        <Button className="h-10 md:h-9" disabled={!offen} onClick={() => void speichere()}>
          <SaveIcon /> {t("Speichern")}
        </Button>
      </div>

      <div className="flex min-h-0 flex-1 flex-col lg:flex-row">
        <div ref={flaeche} className="schachbrett sticky top-13 z-10 h-[34svh] shrink-0 overflow-hidden border-b lg:static lg:h-auto lg:flex-1 lg:shrink lg:border-b-0" onPointerDown={(x) => x.target === x.currentTarget && setWahl(null)}>
          <div className="absolute top-1/2 left-1/2 lg:relative" style={{ width: design.breite * k, height: design.hoehe * k, transform: "translate(-50%,-50%)" }}>
            <div className="outline outline-white/40" style={{ position: "relative", width: design.breite, height: design.hoehe, transform: `scale(${k})`, transformOrigin: "0 0", outlineWidth: 1 / k }} onPointerDown={(x) => x.target === x.currentTarget && setWahl(null)}>
              {design.elemente.map((x) => (
                <Griff key={x.id} rahmen={x} skala={k} gewaehlt={wahl === x.id} waehle={() => setWahl(x.id)} fertig={({ x: nx, y, w, h }) => aendere(x.id, { x: nx, y, w, h })}>
                  <ElementAnsicht e={x} live={live} sicht={beispiel ? "" : design.sicht} frei={design.frei} vorschau />
                </Griff>
              ))}
            </div>
          </div>
        </div>

        <aside className="flex w-full shrink-0 flex-col gap-6 p-4 pb-28 lg:w-90 lg:overflow-y-auto lg:border-l lg:pb-6">
          {e ? (
            <section className="flex flex-col gap-2">
              <div className="flex items-center justify-between">
                <h2 className="font-medium">{t(TYPEN[e.typ])}</h2>
                <span className="flex">
                  <Button variant="ghost" size="icon" className="size-10 md:size-8" aria-label={t("Nach vorn")} onClick={() => ebene(e.id, 1)}>
                    <MoveUpIcon />
                  </Button>
                  <Button variant="ghost" size="icon" className="size-10 md:size-8" aria-label={t("Nach hinten")} onClick={() => ebene(e.id, -1)}>
                    <MoveDownIcon />
                  </Button>
                  <Button variant="ghost" size="icon" className="size-10 md:size-8" aria-label={t("Duplizieren")} onClick={() => fuege({ ...e, x: e.x + 20, y: e.y + 20 })}>
                    <CopyPlusIcon />
                  </Button>
                  <Button variant="ghost" size="icon" className="size-10 md:size-8" aria-label={t("Löschen")} onClick={() => loesche(e.id)}>
                    <Trash2Icon />
                  </Button>
                </span>
              </div>
              {e.typ === "text" && (
                <>
                  <Textarea className="min-h-20 text-base md:text-sm" value={e.text} aria-label={t("Text")} onChange={(x) => aendere(e.id, { text: x.target.value })} />
                  <div className="flex flex-wrap gap-1.5">
                    {VARIABLEN.map(([v, name]) => (
                      <button key={v} type="button" className="rounded-md border bg-card px-2 py-1.5 text-xs outline-none hover:border-primary/60 focus-visible:ring-3 focus-visible:ring-ring/50" onClick={() => aendere(e.id, { text: `${e.text}${e.text && !/\s$/.test(e.text) ? " " : ""}${v}` })}>
                        + {t(name)}
                      </button>
                    ))}
                  </div>
                </>
              )}
              {e.typ === "bild" && (
                <Button variant="outline" className="h-10" onClick={() => datei.current?.click()}>
                  <ImageUpIcon /> {e.bild ? t("Anderes Bild wählen") : t("Bild hochladen")}
                </Button>
              )}
              {e.typ === "einblendung" && (
                <>
                  <p className="text-sm text-muted-foreground">{t("Erscheint bei:")}</p>
                  <div className="flex flex-wrap gap-1.5">
                    {(Object.keys(ARTEN) as Art[]).map((a) => {
                      const an = e.ereignisse.includes(a)
                      return (
                        <button key={a} type="button" aria-pressed={an} className={cn("min-h-9 rounded-md border px-2.5 text-xs outline-none focus-visible:ring-3 focus-visible:ring-ring/50", an ? "border-primary bg-primary/15 font-medium" : "text-muted-foreground")} onClick={() => aendere(e.id, { ereignisse: an ? e.ereignisse.filter((x) => x !== a) : [...e.ereignisse, a] })}>
                          {t(ARTEN[a])}
                        </button>
                      )
                    })}
                  </div>
                  <Zeile name={t("Ton")}>
                    <Auswahl label={t("Ton")} wert={e.ton} optionen={Object.entries(TOENE).map(([value, label]) => ({ value, label: t(label) }))} onWert={(x) => aendere(e.id, { ton: x })} />
                  </Zeile>
                  {e.ton === "eigener" && (
                    <Button variant="outline" className="h-10" onClick={() => ton.current?.click()}>
                      <Volume2Icon /> {e.tonDatei ? t("Andere Datei wählen") : t("MP3, OGG oder WAV hochladen")}
                    </Button>
                  )}
                  {e.ton !== "aus" && (
                    <>
                      <Regler name={t("Lautstärke")} wert={e.lautstaerke} min={0} max={100} einheit="%" onWert={(n) => aendere(e.id, { lautstaerke: n })} />
                      <Button variant="outline" className="h-10 md:h-9" onClick={() => spiele(e.ton, e.ereignisse[0] ?? "GESCHAFFT", e.lautstaerke, e.tonDatei)}>
                        <Volume2Icon /> {t("Anhören")}
                      </Button>
                    </>
                  )}
                  <Regler name={t("Dauer")} wert={e.dauer} min={1} max={20} einheit=" s" onWert={(n) => aendere(e.id, { dauer: n })} />
                </>
              )}
              {schrift && (
                <>
                  <Zeile name={t("Schrift")}>
                    <Auswahl label={t("Schrift")} wert={e.schrift} optionen={Object.entries(SCHRIFTNAMEN).map(([value, label]) => ({ value, label }))} onWert={(x) => aendere(e.id, { schrift: x })} />
                  </Zeile>
                  <Regler name={t("Größe")} wert={e.groesse} min={8} max={240} onWert={(n) => aendere(e.id, { groesse: n })} />
                  <Farbe name={t("Farbe")} wert={e.farbe} onWert={(x) => aendere(e.id, { farbe: x })} />
                  <Regler name={t("Kontur")} wert={e.kontur} min={0} max={20} onWert={(n) => aendere(e.id, { kontur: n })} />
                  <Schalter name={t("Fett")} wert={e.fett} onWert={(b) => aendere(e.id, { fett: b })} />
                </>
              )}
              {(e.typ === "text" || e.typ === "ziel") && (
                <Zeile name={t("Ausrichtung")}>
                  <Auswahl
                    label={t("Ausrichtung")}
                    wert={e.ausrichtung}
                    optionen={[
                      { value: "left", label: t("Links") },
                      { value: "center", label: t("Mitte") },
                      { value: "right", label: t("Rechts") },
                    ]}
                    onWert={(x) => aendere(e.id, { ausrichtung: x })}
                  />
                </Zeile>
              )}
              {["balken", "rangliste", "spieler", "raster", "einblendung", "tode"].includes(e.typ) && <Farbe name={t("Akzent")} wert={e.akzent} onWert={(x) => aendere(e.id, { akzent: x })} />}
              {liste && <Regler name={t("Höchstens")} wert={e.anzahl} min={1} max={20} onWert={(n) => aendere(e.id, { anzahl: n })} />}
              {(e.typ === "zuletzt" || e.typ === "naechste") && (
                <>
                  <Schalter name={t("Nebeneinander")} wert={e.waagerecht} onWert={(b) => aendere(e.id, { waagerecht: b })} />
                  <Schalter name={t("Namen zeigen")} wert={e.namen} onWert={(b) => aendere(e.id, { namen: b })} />
                </>
              )}
              <Farbe name={t("Hintergrund")} wert={e.grund} onWert={(x) => aendere(e.id, { grund: x })} />
              <Regler name={t("Deckkraft")} wert={e.deckkraft} min={0} max={100} einheit="%" onWert={(n) => aendere(e.id, { deckkraft: n })} />
              <Regler name={t("Rundung")} wert={e.radius} min={0} max={100} onWert={(n) => aendere(e.id, { radius: n })} />
              <Regler name={t("Innenabstand")} wert={e.abstand} min={0} max={60} onWert={(n) => aendere(e.id, { abstand: n })} />
              {!["bild", "balken", "spieler"].includes(e.typ) && (
                <Zeile name={t("Animation")}>
                  <Auswahl label={t("Animation")} wert={e.animation} optionen={Object.entries(ANIMATIONEN).map(([value, label]) => ({ value, label: t(label) }))} onWert={(x) => aendere(e.id, { animation: x })} />
                </Zeile>
              )}
              {e.typ === "tode" && <Schalter name={t("Pro Spieler zeigen")} wert={e.namen} onWert={(b) => aendere(e.id, { namen: b })} />}
              {!["bild", "einblendung"].includes(e.typ) && <Schalter name={t("Ausblenden, wenn leer")} wert={e.leerWeg} onWert={(b) => aendere(e.id, { leerWeg: b })} />}
              <div className="mt-2 grid grid-cols-4 gap-2 text-xs text-muted-foreground">
                {(["x", "y", "w", "h"] as const).map((f) => (
                  <label key={f} className="grid gap-1">
                    {{ x: "X", y: "Y", w: t("Breite"), h: t("Höhe") }[f]}
                    <Zahl label={f} className="w-full text-foreground" wert={e[f]} min={f === "w" || f === "h" ? 10 : -4000} max={8000} onWert={(n) => aendere(e.id, { [f]: n })} />
                  </label>
                ))}
              </div>
            </section>
          ) : (
            <section className="flex flex-col gap-2">
              <h2 className="font-medium">{t("Quelle")}</h2>
              <Zeile name={t("Aus Sicht von")}>
                <Auswahl label={t("Aus Sicht von")} wert={design.sicht} optionen={sichten} onWert={(sicht) => setze({ ...design, sicht })} />
              </Zeile>
              <Zeile name={t("Bei freier Wahl")}>
                <Auswahl label={t("Bei freier Wahl")} wert={design.frei} optionen={(Object.keys(FREI) as Frei[]).map((value) => ({ value, label: t(FREI[value]) }))} onWert={(frei) => setze({ ...design, frei })} />
              </Zeile>
              <Zeile name={t("Größe")}>
                <span className="flex items-center gap-2">
                  <Zahl label={t("Breite")} className="w-full" wert={design.breite} min={50} max={7680} onWert={(breite) => setze({ ...design, breite })} />
                  ×
                  <Zahl label={t("Höhe")} className="w-full" wert={design.hoehe} min={20} max={4320} onWert={(hoehe) => setze({ ...design, hoehe })} />
                </span>
              </Zeile>
              <p className="text-xs leading-relaxed text-muted-foreground">{t("Trage diese Größe auch in OBS ein. Bei freier Wahl gibt es kein nächstes Ziel; hier legst du fest, was Bild, Name und Überschrift dann zeigen.")}</p>
            </section>
          )}

          <section className="flex flex-col gap-2">
            <div className="flex items-center justify-between">
              <h2 className="font-medium">{t("Elemente")}</h2>
              <Button variant="outline" className="h-10 md:h-8" onClick={() => setPlus(true)}>
                <PlusIcon /> {t("Hinzufügen")}
              </Button>
            </div>
            <ul className="flex flex-col gap-1">
              {[...design.elemente].reverse().map((x) => (
                <li key={x.id}>
                  <button type="button" aria-pressed={wahl === x.id} onClick={() => setWahl(wahl === x.id ? null : x.id)} className={cn("flex min-h-10 w-full items-center rounded-lg px-3 text-left text-sm outline-none hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/50 md:min-h-8", wahl === x.id && "bg-accent font-medium")}>
                    <span className="truncate">{titel(x)}</span>
                  </button>
                </li>
              ))}
            </ul>
          </section>
        </aside>
      </div>

      <input ref={datei} type="file" accept="image/png,image/jpeg,image/gif,image/webp" hidden onChange={(x) => { void bildHoch(x.target.files?.[0], "bild"); x.target.value = "" }} />
      <input ref={ton} type="file" accept=".mp3,.ogg,.wav" hidden onChange={(x) => { void bildHoch(x.target.files?.[0], "tonDatei"); x.target.value = "" }} />
      <Dialog open={plus} onOpenChange={setPlus}>
        <DialogContent className="max-h-[85svh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>{t("Element hinzufügen")}</DialogTitle>
          </DialogHeader>
          <div className="grid gap-2 sm:grid-cols-2">
            {(Object.keys(TYPEN) as Typ[]).map((typ) => (
              <Button key={typ} variant="outline" className="h-11 justify-start" onClick={() => fuege(element(typ))}>
                {t(TYPEN[typ])}
              </Button>
            ))}
          </div>
        </DialogContent>
      </Dialog>
      <Sicher offen={verlassen} zu={() => setVerlassen(false)} titel={t("Ohne Speichern verlassen?")} text={t("Deine letzten Änderungen gehen verloren.")} knopf={t("Verwerfen")} ja={zurueck} />
    </div>
  )
}
