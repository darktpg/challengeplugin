import "@fontsource-variable/oswald"
import "@fontsource/bangers"
import "@fontsource/silkscreen"
import "@fontsource/vt323"
import { useEffect, useRef, useState, type CSSProperties } from "react"

import type { Eintrag, Ereignis, Live, Stand } from "@/lib/api"
import { t } from "@/lib/i18n"
import { ARTEN, SCHRIFTEN, fokusFuer, fuelle, standFuer, toteFuer, type Design, type Element, type Fokus, type Frei } from "./modell"
import { spiele } from "./toene"

function rgba(hex: string, prozent: number) {
  const n = parseInt(hex.slice(1), 16)
  return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${prozent / 100})`
}

const adresse = (b: string) => `/bild/${b}${/\.\w+$/.test(b) ? "" : ".png"}`
const anim = (e: Element) => (e.animation === "keine" ? undefined : `obs-${e.animation}`)

function Grafik({ bild, stil }: { bild: string; stil?: CSSProperties }) {
  const [weg, setWeg] = useState("")
  if (!bild || weg === bild) return null
  // Pixelgrafik scharf vergrößern, eigene Fotos weich.
  return <img src={adresse(bild)} alt="" draggable={false} onError={() => setWeg(bild)} style={{ objectFit: "contain", imageRendering: bild.startsWith("eigene/") ? "auto" : "pixelated", minWidth: 0, ...stil }} />
}

function Reihe({ e, l }: { e: Element; l: Eintrag[] }) {
  return (
    <div style={{ display: "flex", flexDirection: e.waagerecht ? "row" : "column", gap: 10, height: "100%", overflow: "hidden" }}>
      {l.slice(0, e.anzahl).map((x) => (
        // Nur neue Einträge bekommen ein neues Element und damit die Animation.
        <div key={x.name} className={anim(e)} style={{ display: "flex", alignItems: "center", gap: 10, minWidth: 0, flexShrink: 0, height: e.waagerecht ? "100%" : e.groesse * 1.5 }}>
          <Grafik bild={x.bild} stil={{ height: "100%", aspectRatio: "1" }} />
          {e.namen && <span style={{ whiteSpace: "nowrap" }}>{x.name}</span>}
        </div>
      ))}
    </div>
  )
}

/** Alle Einträge als Kacheln, so groß wie der Platz erlaubt. */
function Raster({ e, s }: { e: Element; s: Stand | undefined }) {
  // Lange Listen (Alle Items) passen nicht hinein: dann nur das zuletzt Geschaffte und einige offene.
  const l = s?.alle.length ? s.alle : [...(s?.zuletzt ?? []).map((x) => ({ ...x, ok: true })), ...(s?.offen ?? []).map((x) => ({ ...x, ok: false }))]
  if (!l.length) return null
  const w = e.w - 2 * e.abstand
  const h = e.h - 2 * e.abstand
  let spalten = 1
  let kante = 0
  for (let c = 1; c <= l.length; c++) {
    const k = Math.min(w / c, h / Math.ceil(l.length / c))
    if (k > kante) {
      kante = k
      spalten = c
    }
  }
  return (
    <div style={{ display: "grid", gridTemplateColumns: `repeat(${spalten}, ${kante}px)`, gridAutoRows: kante, justifyContent: "center", alignContent: "center", width: "100%", height: "100%" }}>
      {l.map((x) => {
        const jetzt = s?.aktuell?.name === x.name
        return (
          <div key={`${x.name}${x.ok}`} className={x.ok ? anim(e) : undefined} style={{ padding: kante * 0.08, minWidth: 0 }}>
            <div style={{ width: "100%", height: "100%", padding: kante * 0.06, boxSizing: "border-box", borderRadius: kante * 0.12, background: x.ok ? rgba(e.akzent, 35) : "rgba(255,255,255,.06)", outline: jetzt ? `${Math.max(2, kante * 0.05)}px solid ${e.farbe}` : undefined }}>
              <Grafik bild={x.bild} stil={{ width: "100%", height: "100%", filter: x.ok || jetzt ? undefined : "grayscale(1) brightness(.55)" }} />
            </div>
          </div>
        )
      })}
    </div>
  )
}

const MUSTER: Ereignis = { id: 0, kind: "GESCHAFFT", name: "Zombie", image: "mob/ZOMBIE", who: "Alex", unit: "" }

/** Zeigt neue Ereignisse nacheinander. Im Designer steht stattdessen ein Beispiel. */
function Einblendung({ e, live, einheit, vorschau }: { e: Element; live: Live; einheit: string | undefined; vorschau?: boolean }) {
  const letzte = useRef<number | null>(null)
  const [schlange, setSchlange] = useState<Ereignis[]>([])
  const [zu, setZu] = useState(false)
  const jetzt = schlange[0]

  useEffect(() => {
    if (vorschau) return
    const max = live.ereignisse.reduce((a, x) => Math.max(a, x.id), 0)
    // Beim Öffnen nichts Altes nachspielen.
    if (letzte.current === null) {
      letzte.current = max
      return
    }
    const ab = letzte.current
    const neu = live.ereignisse.filter((x) => x.id > ab && e.ereignisse.includes(x.kind) && (!einheit || !x.unit || x.unit === "alle" || x.unit === einheit))
    letzte.current = Math.max(ab, max)
    if (neu.length) setSchlange((s) => [...s, ...neu].slice(-8))
  }, [live.ereignisse, e.ereignisse, einheit, vorschau])

  const id = jetzt?.id
  useEffect(() => {
    if (!jetzt) return
    spiele(e.ton, jetzt.kind, e.lautstaerke, e.tonDatei)
    setZu(false)
    const a = window.setTimeout(() => setZu(true), e.dauer * 1000)
    const b = window.setTimeout(() => setSchlange((s) => s.slice(1)), e.dauer * 1000 + 400)
    return () => {
      window.clearTimeout(a)
      window.clearTimeout(b)
    }
    // Nur beim Wechsel des Ereignisses neu starten, nicht bei jeder Aktualisierung.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id])

  const x = jetzt ?? (vorschau ? { ...MUSTER, kind: e.ereignisse[0] ?? "GESCHAFFT" } : null)
  if (!x) return null
  return (
    <div key={x.id} className={zu ? "obs-weg" : anim(e)} style={{ width: "100%", height: "100%", boxSizing: "border-box", padding: e.abstand, borderRadius: e.radius, background: rgba(e.grund, e.deckkraft), display: "flex", alignItems: "center", gap: e.abstand, borderLeft: `6px solid ${e.akzent}` }}>
      <Grafik bild={x.image} stil={{ height: "100%", aspectRatio: "1", flexShrink: 0 }} />
      <div style={{ minWidth: 0, flex: 1 }}>
        <div style={{ fontSize: e.groesse * 0.55, opacity: 0.75, whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
          {t(ARTEN[x.kind])}
          {x.who && x.kind !== "TOD" && ` · ${x.who}`}
        </div>
        <div style={{ lineHeight: 1.15, display: "-webkit-box", WebkitBoxOrient: "vertical", WebkitLineClamp: 2, overflow: "hidden" }}>{x.name}</div>
      </div>
    </div>
  )
}

function Inhalt({ e, live, s, f, sicht }: { e: Element; live: Live; s: Stand | undefined; f: Fokus; sicht: string }) {
  const zeile: CSSProperties = { display: "flex", alignItems: "center", gap: 12, height: e.groesse * 1.6, whiteSpace: "nowrap" }
  switch (e.typ) {
    case "text":
      return <span style={{ width: "100%", overflow: "hidden", textOverflow: "ellipsis", display: "-webkit-box", WebkitBoxOrient: "vertical", WebkitLineClamp: Math.max(1, Math.floor((e.h - 2 * e.abstand) / (e.groesse * 1.12))), lineHeight: 1.12 }}>{fuelle(e.text, live, s, f, sicht)}</span>
    case "ziel":
      return <Grafik bild={f.bild} stil={{ width: "100%", height: "100%" }} />
    case "bild":
      return <Grafik bild={e.bild} stil={{ width: "100%", height: "100%" }} />
    case "balken":
      return <div style={{ width: `${s?.gesamt ? (s.fertig / s.gesamt) * 100 : 0}%`, height: "100%", background: e.akzent, borderRadius: e.radius, transition: "width .6s cubic-bezier(.2,.8,.2,1)" }} />
    case "zuletzt":
      return <Reihe e={e} l={s?.zuletzt ?? []} />
    case "naechste":
      return <Reihe e={e} l={s?.offen ?? []} />
    case "raster":
      return <Raster e={e} s={s} />
    case "rangliste":
      return (
        <div style={{ width: "100%" }}>
          {live.ziel.stand.slice(0, e.anzahl).map((x) => (
            <div key={x.id} style={zeile}>
              <span style={{ opacity: 0.6, width: "1.4em" }}>{1 + live.ziel.stand.filter((y) => y.punkte > x.punkte).length}.</span>
              <span style={{ flex: 1, overflow: "hidden", textOverflow: "ellipsis", color: x.farbe ?? undefined }}>{x.name}</span>
              {x.aktuell && <Grafik bild={x.aktuell.bild} stil={{ height: "85%", aspectRatio: "1" }} />}
              <span key={x.punkte} className={anim(e)} style={{ color: e.akzent, fontVariantNumeric: "tabular-nums" }}>
                {x.punkte}
              </span>
            </div>
          ))}
        </div>
      )
    case "challenges":
      return <Reihe e={{ ...e, waagerecht: false, namen: true }} l={live.aktiv} />
    case "spieler":
      return (
        <div style={{ width: "100%" }}>
          {live.spieler.slice(0, e.anzahl).map((p) => (
            <div key={p.id} style={{ ...zeile, opacity: p.zuschauer ? 0.4 : 1 }}>
              <span style={{ flex: 1, overflow: "hidden", textOverflow: "ellipsis" }}>{p.name}</span>
              <span style={{ color: e.akzent, fontVariantNumeric: "tabular-nums" }}>❤ {p.leben}</span>
            </div>
          ))}
        </div>
      )
    case "tode":
      if (e.namen)
        return (
          <div style={{ width: "100%" }}>
            {[...live.tode]
              .sort((a, b) => b.zahl - a.zahl)
              .slice(0, e.anzahl)
              .map((p) => (
                <div key={p.id} style={zeile}>
                  <span style={{ flex: 1, overflow: "hidden", textOverflow: "ellipsis" }}>{p.name}</span>
                  <span key={p.zahl} className={anim(e)} style={{ color: e.akzent, fontVariantNumeric: "tabular-nums" }}>
                    {p.zahl}
                  </span>
                </div>
              ))}
          </div>
        )
      return (
        <div style={{ display: "flex", alignItems: "center", gap: 14, height: "100%" }}>
          <Grafik bild="item/SKELETON_SKULL" stil={{ height: "100%", aspectRatio: "1" }} />
          <span key={toteFuer(live, sicht)} className={anim(e)} style={{ fontVariantNumeric: "tabular-nums" }}>
            {toteFuer(live, sicht)}
          </span>
        </div>
      )
    case "einblendung":
      return null
  }
}

function leer(e: Element, live: Live, s: Stand | undefined, f: Fokus) {
  switch (e.typ) {
    case "zuletzt":
      return !s?.zuletzt.length
    case "naechste":
      return !s?.offen.length
    case "raster":
      return !s?.gesamt
    case "challenges":
      return live.aktiv.length === 0
    case "spieler":
      return live.spieler.length === 0
    case "tode":
      return live.tode.every((x) => x.zahl === 0)
    case "rangliste":
      return live.ziel.stand.length === 0
    case "balken":
      return !s?.gesamt
    case "ziel":
      return !f.bild
    case "text": {
      // Leer ist ein Text, wenn er nur aus Variablen besteht, die gerade nichts liefern.
      const teile = e.text.match(/\{\w+\}/g) ?? []
      return teile.length > 0 && teile.every((x) => fuelle(x, live, s, f).trim() === "")
    }
    default:
      return false
  }
}

const TAKT = 4000

/** Ein Element ohne Position; benutzt von Designer und OBS-Seite. */
export function ElementAnsicht({ e, live, sicht, frei, vorschau }: { e: Element; live: Live; sicht: string; frei: Frei; vorschau?: boolean }) {
  const s = standFuer(live, sicht)
  const wechselt = frei === "wechsel" && !!s && !s.aktuell && s.offen.length > 1
  const [takt, setTakt] = useState(() => Math.floor(Date.now() / TAKT))
  useEffect(() => {
    if (!wechselt) return
    // An der Uhr ausgerichtet, damit Bild und Name gleichzeitig umschalten.
    const uhr = window.setInterval(() => setTakt(Math.floor(Date.now() / TAKT)), 200)
    return () => window.clearInterval(uhr)
  }, [wechselt])
  const f = fokusFuer(s, frei, takt, live)
  if (e.leerWeg && leer(e, live, s, f) && !vorschau) return null

  const schrift: CSSProperties = { color: e.farbe, fontFamily: SCHRIFTEN[e.schrift] ?? SCHRIFTEN.geist, fontSize: e.groesse, fontWeight: e.fett ? 700 : 400, fontVariantNumeric: "tabular-nums", WebkitTextStroke: e.kontur ? `${e.kontur}px #000` : undefined, paintOrder: "stroke fill" }
  if (e.typ === "einblendung")
    return (
      <div style={{ width: "100%", height: "100%", ...schrift }}>
        <Einblendung e={e} live={live} einheit={sicht ? s?.id : undefined} vorschau={vorschau} />
      </div>
    )

  const flex = { left: "flex-start", center: "center", right: "flex-end" }[e.ausrichtung]
  // Ändert sich der Inhalt, startet die Animation durch den neuen key von vorn. Der Timer zählt nicht als Änderung.
  const wechsel = e.typ === "ziel" ? f.name + f.bild : e.typ === "text" ? fuelle(e.text.replaceAll(/\{timer\}/gi, ""), live, s, f, sicht) : ""
  return (
    <div
      style={{
        width: "100%", height: "100%", boxSizing: "border-box", overflow: "hidden", display: "flex", alignItems: ["text", "ziel", "bild", "balken", "raster", "tode"].includes(e.typ) ? "center" : "flex-start", justifyContent: flex, textAlign: e.ausrichtung,
        padding: e.abstand, borderRadius: e.radius, background: rgba(e.grund, e.deckkraft), ...schrift,
      }}
    >
      <div key={wechsel} className={wechsel ? anim(e) : undefined} style={{ width: "100%", height: e.typ === "text" ? "auto" : "100%", display: "flex", alignItems: "center", justifyContent: e.typ === "balken" ? "flex-start" : flex }}>
        <Inhalt e={e} live={live} s={s} f={f} sicht={sicht} />
      </div>
    </div>
  )
}

export function Ansicht({ design, live, vorschau }: { design: Design; live: Live; vorschau?: boolean }) {
  return (
    <div style={{ position: "relative", width: design.breite, height: design.hoehe, overflow: "hidden" }}>
      {design.elemente.map((e) => (
        <div key={e.id} style={{ position: "absolute", left: e.x, top: e.y, width: e.w, height: e.h }}>
          <ElementAnsicht e={e} live={live} sicht={design.sicht} frei={design.frei} vorschau={vorschau} />
        </div>
      ))}
    </div>
  )
}
