export type Einstellung = {
  key: string
  name: string
  wert: number
  standard: number
  min: number
  max: number
  schritt: number
  einheit: string
  auswahl: string[] | null
}
export type Challenge = {
  id: string
  name: string
  text: string
  bild: string
  an: boolean
  ausloesbar: boolean
  /** Lassen sich einzelne Mobs, Items usw. abwählen? */
  optionen: boolean
  ohne: number
  einstellungen: Einstellung[]
}
export type Kategorie = { id: string; name: string; text: string; bild: string; regel: boolean; challenges: Challenge[] }
export type ZielGruppe = { id: string; name: string; bild: string; ziele: Challenge[] }
export type Erweiterung = { id: string; name: string; version: string; autor: string; datei: string; inhalte: number; fehler: string | null }
export type TimerFarben = { anzeige: number; farbeLaufend: string; farbePausiert: string; textPausiert: string; bossbar: string }
export type Alles = {
  sprache: string
  sprachen: string[]
  kategorien: Kategorie[]
  ziele: ZielGruppe[]
  welten: { id: string; name: string; text: string; bild: string }[]
  teams: { id: string; name: string; farbe: string }[]
  schadensarten: { id: string; name: string; aus: boolean }[]
  ausloeser: { id: string; name: string; bild: string; menge: number }[]
  aktionen: { id: string; name: string; bild: string; einheit: string | null; wert: number }[]
  erweiterungen: Erweiterung[]
  timer: TimerFarben
  version: string
  /** Rechte dieser Anmeldung, z. B. "manage.timer". */
  rechte: string[]
}
export type Eintrag = { name: string; bild: string }
export type Stand = {
  id: string
  name: string
  farbe: string | null
  fertig: number
  gesamt: number
  punkte: number
  joker: number
  /** Das vorgegebene Ziel; bei freier Wahl null. */
  aktuell: Eintrag | null
  fest: boolean
  zuletzt: Eintrag[]
  /** Noch offen, ohne das vorgegebene Ziel. */
  offen: Eintrag[]
  /** Alles auf einmal für Raster; leer bei sehr langen Listen. */
  alle: (Eintrag & { ok: boolean })[]
}
export type Spieler = { id: string; name: string; leben: number; max: number; hunger: number; team: string; einheit: string; zuschauer: boolean }
export type Art = "START" | "GESCHAFFT" | "JOKER" | "TOD" | "SIEG" | "VERLOREN"
export type Ereignis = { id: number; kind: Art; name: string; image: string; who: string; unit: string }
export type Live = {
  ereignisse: Ereignis[]
  tode: { id: string; name: string; zahl: number }[]
  timer: { sekunden: number; text: string; laeuft: boolean; aktiv: boolean; runter: boolean; gesamt: number }
  ziel: { id: string; name: string; bild: string; stand: Stand[] }
  aktiv: { id: string; name: string; bild: string }[]
  /** Teamzuordnung auch für Spieler, die gerade nicht online sind. */
  teams: Record<string, string>
  spieler: Spieler[]
}

export class ApiFehler extends Error {
  code: number
  constructor(code: number, message: string) {
    super(message)
    this.code = code
  }
}

async function lesen<T>(r: Response): Promise<T> {
  const j = await r.json().catch(() => null)
  if (!r.ok) throw new ApiFehler(r.status, j?.fehler ?? `Fehler ${r.status}`)
  return j as T
}

export const hole = <T,>(route: string) => fetch(`/api/${route}`).then((r) => lesen<T>(r))

export const sende = <T = { ok: boolean }>(route: string, daten: object = {}) =>
  fetch(`/api/${route}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Challenge": "1" },
    body: JSON.stringify(daten),
  }).then((r) => lesen<T>(r))

export const ladeHoch = <T,>(route: string, datei: File) =>
  fetch(`/api/${route}`, { method: "POST", headers: { "X-Challenge": "1" }, body: datei }).then((r) => lesen<T>(r))

export const zeit = (s: number) => {
  const h = Math.floor(s / 3600)
  const m = String(Math.floor(s / 60) % 60).padStart(2, "0")
  return `${h ? `${h}:` : ""}${m}:${String(s % 60).padStart(2, "0")}`
}
