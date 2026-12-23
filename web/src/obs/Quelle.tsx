import { useEffect, useState } from "react"

import { hole, type Live } from "@/lib/api"
import { setzeSprache } from "@/lib/i18n"
import { Ansicht } from "./Ansicht"
import { auffrischen, type Design } from "./modell"

/** Die Seite, die OBS anzeigt: durchsichtig und ohne Bedienung. */
export default function Quelle({ schluessel }: { schluessel: string }) {
  const [daten, setDaten] = useState<{ design: Design; live: Live } | null>(null)
  const [fenster, setFenster] = useState({ w: window.innerWidth, h: window.innerHeight })

  useEffect(() => {
    document.documentElement.style.background = "transparent"
    document.body.style.background = "transparent"
    document.body.style.overflow = "hidden"
    const f = () => setFenster({ w: window.innerWidth, h: window.innerHeight })
    window.addEventListener("resize", f)
    let ende = false
    let uhr = 0
    const takt = async () => {
      let pause = 500
      try {
        const d = await hole<{ design: Design; live: Live; sprache: string }>(`obs/${schluessel}`)
        setzeSprache(d.sprache)
        if (!ende) setDaten({ ...d, design: auffrischen(d.design) })
      } catch {
        // Server startet neu: letztes Bild stehen lassen und langsamer weiterprobieren.
        pause = 3000
      }
      if (!ende) uhr = window.setTimeout(takt, pause)
    }
    void takt()
    return () => {
      ende = true
      window.clearTimeout(uhr)
      window.removeEventListener("resize", f)
    }
  }, [schluessel])

  if (!daten) return null
  const { design, live } = daten
  return (
    <div style={{ transform: `scale(${Math.min(fenster.w / design.breite, fenster.h / design.hoehe)})`, transformOrigin: "0 0" }}>
      <Ansicht design={design} live={live} />
    </div>
  )
}
