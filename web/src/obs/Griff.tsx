import { useRef, useState, type PointerEvent, type ReactNode } from "react"

export type Rahmen = { x: number; y: number; w: number; h: number }
type Art = "zug" | "nw" | "ne" | "sw" | "se"

const RASTER = 5
const rund = (n: number) => Math.round(n / RASTER) * RASTER

/** Verschieben und Skalieren mit Maus, Stift oder Finger. Gemeldet wird erst beim Loslassen. */
export function Griff({ rahmen, skala, gewaehlt, waehle, fertig, children }: { rahmen: Rahmen; skala: number; gewaehlt: boolean; waehle: () => void; fertig: (r: Rahmen) => void; children: ReactNode }) {
  const start = useRef<{ x: number; y: number; art: Art; r: Rahmen } | null>(null)
  const [entwurf, setEntwurf] = useState<Rahmen | null>(null)
  const r = entwurf ?? rahmen

  const los = (art: Art) => (e: PointerEvent) => {
    if (e.button !== 0) return
    e.stopPropagation()
    e.currentTarget.setPointerCapture(e.pointerId)
    start.current = { x: e.clientX, y: e.clientY, art, r: rahmen }
    waehle()
  }
  const rechne = (e: PointerEvent): Rahmen | null => {
    const s = start.current
    if (!s) return null
    const dx = (e.clientX - s.x) / skala
    const dy = (e.clientY - s.y) / skala
    // Kleines Zittern beim Antippen soll nichts verschieben.
    if (!entwurf && Math.hypot(e.clientX - s.x, e.clientY - s.y) < 4) return null
    if (s.art === "zug") return { ...s.r, x: rund(s.r.x + dx), y: rund(s.r.y + dy) }
    const links = s.art === "nw" || s.art === "sw"
    const oben = s.art === "nw" || s.art === "ne"
    const w = Math.max(10, rund(s.r.w + (links ? -dx : dx)))
    const h = Math.max(10, rund(s.r.h + (oben ? -dy : dy)))
    return { w, h, x: links ? s.r.x + s.r.w - w : s.r.x, y: oben ? s.r.y + s.r.h - h : s.r.y }
  }
  const zieh = (e: PointerEvent) => {
    const n = rechne(e)
    if (n) setEntwurf(n)
  }
  const ende = (e: PointerEvent) => {
    const n = rechne(e)
    start.current = null
    setEntwurf(null)
    if (n) fertig(n)
  }
  const abbruch = () => {
    start.current = null
    setEntwurf(null)
  }
  const zeiger = { onPointerMove: zieh, onPointerUp: ende, onPointerCancel: abbruch }

  return (
    <div data-griff onDragStart={(e) => e.preventDefault()} onPointerDown={los("zug")} {...zeiger} style={{ position: "absolute", left: r.x, top: r.y, width: r.w, height: r.h, cursor: "move", touchAction: "none", outline: gewaehlt ? `${2 / skala}px solid #ef4444` : undefined }}>
      {children}
      {gewaehlt &&
        (["nw", "ne", "sw", "se"] as const).map((a) => (
          <div
            key={a}
            data-ecke={a}
            onPointerDown={los(a)}
            {...zeiger}
            style={{ position: "absolute", width: 28 / skala, height: 28 / skala, [a[0] === "n" ? "top" : "bottom"]: -14 / skala, [a[1] === "w" ? "left" : "right"]: -14 / skala, cursor: `${a}-resize`, touchAction: "none", display: "grid", placeItems: "center" }}
          >
            <div style={{ width: 12 / skala, height: 12 / skala, borderRadius: 99, background: "#fff", border: `${2 / skala}px solid #ef4444`, boxSizing: "border-box" }} />
          </div>
        ))}
    </div>
  )
}
