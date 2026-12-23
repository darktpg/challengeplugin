import type { Live, Stand } from "@/lib/api"

export type Typ = "text" | "ziel" | "bild" | "balken" | "zuletzt" | "naechste" | "rangliste" | "challenges" | "spieler"
export type Element = {
  id: string
  typ: Typ
  x: number
  y: number
  w: number
  h: number
  text: string
  bild: string
  schrift: string
  groesse: number
  fett: boolean
  farbe: string
  akzent: string
  grund: string
  deckkraft: number
  radius: number
  abstand: number
  ausrichtung: "left" | "center" | "right"
  kontur: number
  anzahl: number
  waagerecht: boolean
  namen: boolean
  animation: boolean
  leerWeg: boolean
}
export type Design = { name: string; breite: number; hoehe: number; sicht: string; elemente: Element[] }
export type Quelle = { schluessel: string; design: Design; url: string }

export const SCHRIFTEN: Record<string, string> = {
  geist: "'Geist Variable', sans-serif",
  oswald: "'Oswald Variable', sans-serif",
  bangers: "Bangers, sans-serif",
  silkscreen: "Silkscreen, monospace",
  vt323: "VT323, monospace",
  georgia: "Georgia, serif",
}
export const SCHRIFTNAMEN: Record<string, string> = { geist: "Geist", oswald: "Oswald", bangers: "Bangers", silkscreen: "Silkscreen (Pixel)", vt323: "VT323 (Pixel)", georgia: "Georgia" }

export const TYPEN: Record<Typ, string> = {
  text: "Text",
  ziel: "Bild vom aktuellen Ziel",
  bild: "Eigenes Bild",
  balken: "Fortschrittsbalken",
  zuletzt: "Zuletzt geschafft",
  naechste: "Als Nächstes",
  rangliste: "Rangliste",
  challenges: "Aktive Challenges",
  spieler: "Spieler und Herzen",
}

export const VARIABLEN: [string, string][] = [
  ["{aktuell}", "Name vom aktuellen Ziel"],
  ["{fertig}", "Geschafft"],
  ["{gesamt}", "Insgesamt"],
  ["{offen}", "Noch offen"],
  ["{prozent}", "Prozent"],
  ["{timer}", "Timer"],
  ["{ziel}", "Name der Aufgabe"],
  ["{punkte}", "Punkte"],
  ["{joker}", "Joker übrig"],
  ["{platz}", "Platz"],
  ["{name}", "Spieler oder Team"],
]

export const neueId = () => Math.random().toString(36).slice(2, 10)

export function element(typ: Typ, teil: Partial<Element> = {}): Element {
  const basis: Element = {
    id: neueId(), typ, x: 40, y: 40, w: 320, h: 80, text: "", bild: "", schrift: "geist", groesse: 40, fett: true, farbe: "#ffffff", akzent: "#ef4444", grund: "#000000", deckkraft: 0, radius: 12, abstand: 0,
    ausrichtung: "left", kontur: 0, anzahl: 5, waagerecht: false, namen: true, animation: true, leerWeg: false,
  }
  const start: Record<Typ, Partial<Element>> = {
    text: { text: "{aktuell}" },
    ziel: { w: 160, h: 160 },
    bild: { w: 200, h: 200 },
    balken: { w: 400, h: 24, grund: "#ffffff", deckkraft: 20, radius: 99 },
    zuletzt: { w: 400, h: 64, waagerecht: true, namen: false },
    naechste: { w: 400, h: 64, waagerecht: true, namen: false },
    rangliste: { w: 420, h: 240, groesse: 28, grund: "#000000", deckkraft: 60, abstand: 16 },
    challenges: { w: 420, h: 300, groesse: 24, anzahl: 10, grund: "#000000", deckkraft: 60, abstand: 16 },
    spieler: { w: 420, h: 200, groesse: 26, grund: "#000000", deckkraft: 60, abstand: 16 },
  }
  return { ...basis, ...start[typ], ...teil }
}

const karte = (w: number, h: number) => element("text", { x: 0, y: 0, w, h, text: "", deckkraft: 70, grund: "#09090b", radius: 20 })

export const VORLAGEN: { id: string; name: string; text: string; design: () => Design }[] = [
  {
    id: "mobs",
    name: "All Mobs / All Items",
    text: "Bild und Name vom nächsten Ziel, Zähler und Balken",
    design: () => ({
      name: "All Mobs", breite: 720, hoehe: 200, sicht: "",
      elemente: [
        karte(720, 200),
        element("ziel", { x: 24, y: 24, w: 152, h: 152 }),
        element("text", { x: 204, y: 26, w: 492, h: 28, text: "ALS NÄCHSTES", groesse: 20, farbe: "#a1a1aa", fett: false }),
        element("text", { x: 204, y: 54, w: 492, h: 58, text: "{aktuell}", groesse: 44 }),
        element("balken", { x: 204, y: 144, w: 370, h: 18 }),
        element("text", { x: 584, y: 132, w: 112, h: 42, text: "{fertig}/{gesamt}", groesse: 26, ausrichtung: "right" }),
      ],
    }),
  },
  {
    id: "battle",
    name: "Force Battle",
    text: "Aufgabe, Punkte, Joker und die letzten Erfolge eines Spielers",
    design: () => ({
      name: "Force Battle", breite: 560, hoehe: 330, sicht: "",
      elemente: [
        karte(560, 330),
        element("text", { x: 24, y: 18, w: 330, h: 40, text: "{name}", groesse: 28 }),
        element("text", { x: 340, y: 18, w: 196, h: 40, text: "{timer}", groesse: 28, ausrichtung: "right", farbe: "#fbbf24" }),
        element("ziel", { x: 24, y: 76, w: 136, h: 136 }),
        element("text", { x: 184, y: 82, w: 352, h: 80, text: "{aktuell}", groesse: 36 }),
        element("text", { x: 184, y: 168, w: 352, h: 40, text: "{punkte} Punkte · {joker} Joker", groesse: 24, farbe: "#d4d4d8", fett: false }),
        element("zuletzt", { x: 24, y: 236, w: 512, h: 70, anzahl: 7 }),
      ],
    }),
  },
  {
    id: "timer",
    name: "Timer",
    text: "Nur der große Timer mit Kontur",
    design: () => ({ name: "Timer", breite: 600, hoehe: 160, sicht: "", elemente: [element("text", { x: 0, y: 0, w: 600, h: 160, text: "{timer}", groesse: 120, schrift: "oswald", ausrichtung: "center", kontur: 6, farbe: "#fbbf24" })] }),
  },
  {
    id: "rangliste",
    name: "Rangliste",
    text: "Alle Spieler oder Teams nach Punkten",
    design: () => ({
      name: "Rangliste", breite: 460, hoehe: 380, sicht: "",
      elemente: [karte(460, 380), element("text", { x: 24, y: 18, w: 412, h: 44, text: "{ziel}", groesse: 28 }), element("rangliste", { x: 24, y: 72, w: 412, h: 288, deckkraft: 0, abstand: 0, anzahl: 6 })],
    }),
  },
  {
    id: "lobby",
    name: "Challenges und Herzen",
    text: "Aktive Challenges und das Leben aller Spieler",
    design: () => ({
      name: "Challenges und Herzen", breite: 420, hoehe: 620, sicht: "",
      elemente: [element("text", { x: 0, y: 0, w: 420, h: 90, text: "{timer}", groesse: 60, ausrichtung: "center", grund: "#09090b", deckkraft: 75, radius: 16 }), element("challenges", { x: 0, y: 104, w: 420, h: 300 }), element("spieler", { x: 0, y: 418, w: 420, h: 202 })],
    }),
  },
  { id: "leer", name: "Leer", text: "Ganze Bildfläche, alles selbst bauen", design: () => ({ name: "Neue Quelle", breite: 1920, hoehe: 1080, sicht: "", elemente: [] }) },
]

const e = (name: string, bild: string) => ({ name, bild })
/** Beispieldaten für den Designer, wenn gerade nichts läuft. */
export const BEISPIEL: Live = {
  timer: { sekunden: 5025, text: "1:23:45", laeuft: true, aktiv: true, runter: false, gesamt: 0 },
  ziel: {
    id: "beispiel", name: "Alle Mobs", bild: "item/CREEPER_HEAD",
    stand: [
      { id: "a", name: "Alex", farbe: "#ff5555", fertig: 37, gesamt: 84, punkte: 37, joker: 2, aktuell: e("Zombie", "mob/ZOMBIE"), fest: true, zuletzt: [e("Kuh", "mob/COW"), e("Creeper", "mob/CREEPER"), e("Enderman", "mob/ENDERMAN"), e("Schaf", "mob/SHEEP"), e("Biene", "mob/BEE"), e("Hexe", "mob/WITCH")], naechste: [e("Skelett", "mob/SKELETON"), e("Fuchs", "mob/FOX"), e("Lohe", "mob/BLAZE"), e("Panda", "mob/PANDA"), e("Schwein", "mob/PIG"), e("Wolf", "mob/WOLF")] },
      { id: "b", name: "Steve", farbe: "#5555ff", fertig: 31, gesamt: 84, punkte: 31, joker: 3, aktuell: e("Panda", "mob/PANDA"), fest: true, zuletzt: [], naechste: [] },
    ],
  },
  aktiv: [
    { id: "1", name: "Der Boden ist Lava", bild: "item/MAGMA_BLOCK" },
    { id: "2", name: "Snake", bild: "item/LIME_CONCRETE" },
    { id: "3", name: "Block-Randomizer", bild: "item/GRASS_BLOCK" },
  ],
  teams: {},
  spieler: [
    { id: "a", name: "Alex", leben: 7.5, max: 10, hunger: 8, team: "", einheit: "a", zuschauer: false },
    { id: "b", name: "Steve", leben: 10, max: 10, hunger: 10, team: "", einheit: "b", zuschauer: false },
  ],
}

/** Aus wessen Sicht wird angezeigt? Leer heißt: gemeinsame Wertung oder der Führende. */
export function standFuer(live: Live, sicht: string): Stand | undefined {
  const l = live.ziel.stand
  if (l.length === 1 && l[0].id === "alle") return l[0]
  if (!sicht) return l[0]
  const einheit = live.spieler.find((p) => p.id === sicht)?.einheit ?? live.teams[sicht] ?? sicht
  return l.find((s) => s.id === einheit)
}

export function fuelle(text: string, live: Live, s: Stand | undefined) {
  const werte: Record<string, string | number> = {
    aktuell: s?.aktuell?.name ?? "",
    fertig: s?.fertig ?? 0,
    gesamt: s?.gesamt ?? 0,
    offen: s ? Math.max(0, s.gesamt - s.fertig) : 0,
    prozent: s?.gesamt ? Math.floor((s.fertig / s.gesamt) * 100) : 0,
    timer: live.timer.text,
    ziel: live.ziel.name,
    punkte: s?.punkte ?? 0,
    joker: s && s.joker >= 0 ? s.joker : "",
    platz: s ? 1 + live.ziel.stand.filter((x) => x.punkte > s.punkte).length : "",
    name: s?.name ?? "",
  }
  return text.replace(/\{(\w+)\}/g, (ganz, k: string) => (k in werte ? String(werte[k]) : ganz))
}
