import "@fontsource-variable/oswald"
import "@fontsource/bangers"
import "@fontsource/silkscreen"
import "@fontsource/vt323"
import { useState, type CSSProperties } from "react"

import type { Eintrag, Live, Stand } from "@/lib/api"
import { SCHRIFTEN, fuelle, standFuer, type Design, type Element } from "./modell"

function rgba(hex: string, prozent: number) {
  const n = parseInt(hex.slice(1), 16)
  return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${prozent / 100})`
}

const adresse = (b: string) => `/bild/${b}${/\.\w+$/.test(b) ? "" : ".png"}`

function Grafik({ bild, stil }: { bild: string; stil?: CSSProperties }) {
  const [weg, setWeg] = useState("")
  if (!bild || weg === bild) return null
  // Pixelgrafik scharf vergrößern, eigene Fotos weich.
  return <img src={adresse(bild)} alt="" draggable={false} onError={() => setWeg(bild)} style={{ objectFit: "contain", imageRendering: bild.startsWith("eigene/") ? "auto" : "pixelated", minWidth: 0, ...stil }} />
}

function Reihe({ e, l }: { e: Element; l: Eintrag[] }) {
  return (
    <div style={{ display: "flex", flexDirection: e.waagerecht ? "row" : "column", gap: 10, height: "100%", overflow: "hidden" }}>
      {l.slice(0, e.anzahl).map((x, i) => (
        <div key={`${x.name}${i}`} style={{ display: "flex", alignItems: "center", gap: 10, minWidth: 0, flexShrink: 0, height: e.waagerecht ? "100%" : e.groesse * 1.5 }}>
          <Grafik bild={x.bild} stil={{ height: "100%", aspectRatio: "1" }} />
          {e.namen && <span style={{ whiteSpace: "nowrap" }}>{x.name}</span>}
        </div>
      ))}
    </div>
  )
}

function Inhalt({ e, live, s }: { e: Element; live: Live; s: Stand | undefined }) {
  const zeile: CSSProperties = { display: "flex", alignItems: "center", gap: 12, height: e.groesse * 1.6, whiteSpace: "nowrap" }
  switch (e.typ) {
    case "text":
      return <span style={{ width: "100%", overflow: "hidden", textOverflow: "ellipsis", display: "-webkit-box", WebkitBoxOrient: "vertical", WebkitLineClamp: Math.max(1, Math.floor((e.h - 2 * e.abstand) / (e.groesse * 1.12))), lineHeight: 1.12 }}>{fuelle(e.text, live, s)}</span>
    case "ziel":
      return <Grafik bild={s?.aktuell?.bild ?? ""} stil={{ width: "100%", height: "100%" }} />
    case "bild":
      return <Grafik bild={e.bild} stil={{ width: "100%", height: "100%" }} />
    case "balken":
      return <div style={{ width: `${s?.gesamt ? (s.fertig / s.gesamt) * 100 : 0}%`, height: "100%", background: e.akzent, borderRadius: e.radius, transition: "width .6s cubic-bezier(.2,.8,.2,1)" }} />
    case "zuletzt":
      return <Reihe e={e} l={s?.zuletzt ?? []} />
    case "naechste":
      return <Reihe e={e} l={s?.naechste ?? []} />
    case "rangliste":
      return (
        <div style={{ width: "100%" }}>
          {live.ziel.stand.slice(0, e.anzahl).map((x) => (
            <div key={x.id} style={zeile}>
              <span style={{ opacity: 0.6, width: "1.4em" }}>{1 + live.ziel.stand.filter((y) => y.punkte > x.punkte).length}.</span>
              <span style={{ flex: 1, overflow: "hidden", textOverflow: "ellipsis", color: x.farbe ?? undefined }}>{x.name}</span>
              {x.aktuell && x.fest && <Grafik bild={x.aktuell.bild} stil={{ height: "85%", aspectRatio: "1" }} />}
              <span style={{ color: e.akzent, fontVariantNumeric: "tabular-nums" }}>{x.punkte}</span>
            </div>
          ))}
        </div>
      )
    case "challenges":
      return <Reihe e={{ ...e, waagerecht: false }} l={live.aktiv} />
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
  }
}

function leer(e: Element, live: Live, s: Stand | undefined) {
  if (e.typ === "zuletzt") return !s?.zuletzt.length
  if (e.typ === "naechste") return !s?.naechste.length
  if (e.typ === "challenges") return live.aktiv.length === 0
  if (e.typ === "spieler") return live.spieler.length === 0
  if (e.typ === "rangliste") return live.ziel.stand.length === 0
  if (e.typ === "balken") return !s?.gesamt
  if (e.typ === "text") return e.text !== "" && /\{(aktuell|joker|name|platz)\}/.test(e.text) && fuelle(e.text.replace(/[^{}\w]|(?<!\{)\b\w+\b(?!\})/g, ""), live, s).trim() === ""
  return !s?.aktuell
}

/** Ein Element ohne Position; benutzt von Designer und OBS-Seite. */
export function ElementAnsicht({ e, live, sicht, vorschau }: { e: Element; live: Live; sicht: string; vorschau?: boolean }) {
  const s = standFuer(live, sicht)
  if (e.leerWeg && leer(e, live, s) && !vorschau) return null
  const flex = { left: "flex-start", center: "center", right: "flex-end" }[e.ausrichtung]
  // Wechselt das Ziel, startet die Einblendung durch den neuen key von vorn.
  const wechsel = e.typ === "ziel" || (e.typ === "text" && e.text.includes("{aktuell}")) ? (s?.aktuell?.name ?? "") : ""
  return (
    <div
      style={{
        width: "100%", height: "100%", boxSizing: "border-box", overflow: "hidden", display: "flex", alignItems: ["text", "ziel", "bild", "balken"].includes(e.typ) ? "center" : "flex-start", justifyContent: flex, textAlign: e.ausrichtung,
        padding: e.abstand, borderRadius: e.radius, background: rgba(e.grund, e.deckkraft), color: e.farbe, fontFamily: SCHRIFTEN[e.schrift] ?? SCHRIFTEN.geist, fontSize: e.groesse, fontWeight: e.fett ? 700 : 400, fontVariantNumeric: "tabular-nums",
        WebkitTextStroke: e.kontur ? `${e.kontur}px #000` : undefined, paintOrder: "stroke fill",
      }}
    >
      <div key={wechsel} className={e.animation && wechsel ? "obs-wechsel" : undefined} style={{ width: "100%", height: ["text"].includes(e.typ) ? "auto" : "100%", display: "flex", alignItems: "center", justifyContent: e.typ === "balken" ? "flex-start" : flex }}>
        <Inhalt e={e} live={live} s={s} />
      </div>
    </div>
  )
}

export function Ansicht({ design, live }: { design: Design; live: Live }) {
  return (
    <div style={{ position: "relative", width: design.breite, height: design.hoehe, overflow: "hidden" }}>
      {design.elemente.map((e) => (
        <div key={e.id} style={{ position: "absolute", left: e.x, top: e.y, width: e.w, height: e.h }}>
          <ElementAnsicht e={e} live={live} sicht={design.sicht} />
        </div>
      ))}
    </div>
  )
}
