import { en } from "./en"

let sprache = "de"

export function setzeSprache(s: string) {
  sprache = s
  document.documentElement.lang = s
}

/** Der deutsche Text ist der Schlüssel. Andere Sprachen als Deutsch sehen die Oberfläche auf Englisch. */
export function t(text: string, ...werte: (string | number)[]) {
  const s = sprache === "de" ? text : (en[text] ?? text)
  return s.replace(/\{(\d)\}/g, (_, i: string) => String(werte[Number(i)] ?? ""))
}
