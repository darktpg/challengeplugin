import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react"
import { toast } from "sonner"

import { ApiFehler, hole, sende, type Alles, type Live } from "./api"
import { setzeSprache } from "./i18n"

type Kontext = {
  alles: Alles
  live: Live
  verbunden: boolean
  neu: () => Promise<void>
  /** Schickt eine Änderung, meldet Fehler und lädt danach neu. */
  tu: (route: string, daten?: object, ok?: string) => Promise<boolean>
  aendere: (f: (a: Alles) => Alles) => void
  /** Hat diese Anmeldung das Recht? Übergeordnete Rechte zählen mit. */
  darf: (recht: string) => boolean
}

const Ctx = createContext<Kontext | null>(null)

export function useDaten() {
  const c = useContext(Ctx)
  if (!c) throw new Error("DatenProvider fehlt")
  return c
}

export const melde = (e: unknown) => void toast.error(e instanceof Error ? e.message : String(e))

export function DatenProvider({ children, laden, abgemeldet }: { children: ReactNode; laden: ReactNode; abgemeldet: () => void }) {
  const [alles, setAlles] = useState<Alles | null>(null)
  const [live, setLive] = useState<Live | null>(null)
  const [verbunden, setVerbunden] = useState(true)
  const lauf = useRef(0)

  const fehler = useCallback(
    (e: unknown) => {
      if (e instanceof ApiFehler && e.code === 401) abgemeldet()
      else setVerbunden(false)
    },
    [abgemeldet]
  )

  const neu = useCallback(async () => {
    const nr = ++lauf.current
    try {
      const a = await hole<Alles>("alles")
      // Nur die jüngste Antwort zählt, sonst springen Schalter bei schnellen Klicks zurück.
      if (nr !== lauf.current) return
      setzeSprache(a.sprache)
      setAlles(a)
      setVerbunden(true)
    } catch (e) {
      fehler(e)
    }
  }, [fehler])

  useEffect(() => {
    let ende = false
    let uhr = 0
    let runde = 0
    const takt = async () => {
      if (!document.hidden) {
        try {
          const l = await hole<Live>("live")
          if (ende) return
          setLive(l)
          setVerbunden(true)
          // Änderungen aus dem Spiel oder von anderen Geräten nachziehen.
          if (runde++ % 10 === 0) await neu()
        } catch (e) {
          if (!ende) fehler(e)
        }
      }
      if (!ende) uhr = window.setTimeout(takt, 1000)
    }
    void takt()
    return () => {
      ende = true
      window.clearTimeout(uhr)
    }
  }, [neu, fehler])

  const tu = useCallback(
    async (route: string, daten: object = {}, ok?: string) => {
      try {
        await sende(route, daten)
        if (ok) toast.success(ok)
        await neu()
        return true
      } catch (e) {
        if (e instanceof ApiFehler && e.code === 401) abgemeldet()
        melde(e)
        await neu()
        return false
      }
    },
    [neu, abgemeldet]
  )

  const aendere = useCallback((f: (a: Alles) => Alles) => setAlles((a) => a && f(a)), [])

  const darf = useCallback(
    (recht: string) => {
      const l = alles?.rechte ?? []
      const teile = recht.split(".")
      return teile.some((_, i) => i > 0 && l.includes(teile.slice(0, i + 1).join(".")))
    },
    [alles]
  )

  if (!alles || !live) return laden
  return <Ctx value={{ alles, live, verbunden, neu, tu, aendere, darf }}>{children}</Ctx>
}
