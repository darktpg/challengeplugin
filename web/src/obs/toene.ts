import type { Art } from "@/lib/api"

let kontext: AudioContext | null = null

type Note = { f: number; bis?: number; t: number; d: number; form?: OscillatorType; laut?: number }

/** Kleine Klänge direkt aus dem Browser, damit keine Dateien nötig sind. */
const KLAENGE: Record<string, Note[]> = {
  pling: [{ f: 1047, t: 0, d: 0.12 }, { f: 1568, t: 0.09, d: 0.35 }],
  fanfare: [{ f: 523, t: 0, d: 0.14, form: "square", laut: 0.5 }, { f: 659, t: 0.13, d: 0.14, form: "square", laut: 0.5 }, { f: 784, t: 0.26, d: 0.14, form: "square", laut: 0.5 }, { f: 1047, t: 0.39, d: 0.6, form: "square", laut: 0.5 }, { f: 784, t: 0.39, d: 0.6, form: "triangle" }],
  aufstieg: [{ f: 440, bis: 1320, t: 0, d: 0.35, form: "triangle" }, { f: 1320, t: 0.33, d: 0.3 }],
  dumpf: [{ f: 150, bis: 45, t: 0, d: 0.5, laut: 1.6 }, { f: 90, bis: 40, t: 0.02, d: 0.35, form: "sawtooth", laut: 0.4 }],
  traurig: [{ f: 392, t: 0, d: 0.28, form: "triangle" }, { f: 370, t: 0.26, d: 0.28, form: "triangle" }, { f: 349, t: 0.52, d: 0.28, form: "triangle" }, { f: 262, bis: 233, t: 0.78, d: 0.8, form: "triangle" }],
}
const PASSEND: Record<Art, string> = { GESCHAFFT: "pling", JOKER: "aufstieg", START: "aufstieg", SIEG: "fanfare", TOD: "dumpf", VERLOREN: "traurig" }

export function spiele(ton: string, art: Art, lautstaerke: number, datei: string) {
  const v = Math.max(0, Math.min(100, lautstaerke)) / 100
  if (ton === "aus" || v === 0) return
  if (ton === "eigener") {
    if (!datei) return
    const a = new Audio(`/bild/${datei}`)
    a.volume = v
    void a.play().catch(() => {})
    return
  }
  kontext ??= new AudioContext()
  // Browser erlauben Ton erst nach einem Klick; in OBS geht es sofort.
  void kontext.resume()
  const jetzt = kontext.currentTime + 0.02
  for (const n of KLAENGE[ton === "auto" ? PASSEND[art] : ton] ?? []) {
    const o = kontext.createOscillator()
    const g = kontext.createGain()
    o.type = n.form ?? "sine"
    o.frequency.setValueAtTime(n.f, jetzt + n.t)
    if (n.bis) o.frequency.exponentialRampToValueAtTime(n.bis, jetzt + n.t + n.d)
    g.gain.setValueAtTime(0.0001, jetzt + n.t)
    g.gain.exponentialRampToValueAtTime(0.35 * v * (n.laut ?? 1) + 0.0001, jetzt + n.t + 0.012)
    g.gain.exponentialRampToValueAtTime(0.0001, jetzt + n.t + n.d)
    o.connect(g).connect(kontext.destination)
    o.start(jetzt + n.t)
    o.stop(jetzt + n.t + n.d + 0.05)
  }
}
