import { MinusIcon, PlusIcon, RotateCcwIcon, SlidersHorizontalIcon, Trash2Icon, ZapIcon } from "lucide-react"
import { useState } from "react"

import { Auswahl, Bild, Sicher, Zahl } from "@/components/bausteine"
import { Optionen } from "@/components/optionen"
import { Button } from "@/components/ui/button"
import { Sheet, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from "@/components/ui/sheet"
import { Slider } from "@/components/ui/slider"
import { Switch } from "@/components/ui/switch"
import type { Challenge, Einstellung } from "@/lib/api"
import { useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

function Feld({ c, s }: { c: Challenge; s: Einstellung }) {
  const { tu } = useDaten()
  const [zieh, setZieh] = useState<number | null>(null)
  const setze = (wert: number) => void tu("einstellung", { id: c.id, key: s.key, wert: Math.min(s.max, Math.max(s.min, wert)) })
  if (s.auswahl?.length === 2 && s.auswahl[0] === t("Aus"))
    return (
      <label className="flex min-h-11 items-center justify-between gap-4 text-sm font-medium">
        {s.name}
        <Switch checked={s.wert === 1} onCheckedChange={(v) => setze(v ? 1 : 0)} />
      </label>
    )
  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-baseline justify-between gap-3 text-sm">
        <span className="font-medium">{s.name}</span>
        {!s.auswahl && <span className="text-muted-foreground tabular-nums">{(zieh ?? s.wert) + s.einheit}</span>}
      </div>
      {s.auswahl ? (
        <Auswahl label={s.name} wert={String(s.wert)} optionen={s.auswahl.map((label, i) => ({ value: String(i), label }))} onWert={(v) => setze(Number(v))} />
      ) : (
        <>
          <div className="flex items-center gap-2">
            <Button variant="outline" size="icon" className="size-10 md:size-9" aria-label={`${s.name} −`} onClick={() => setze(s.wert - s.schritt)}>
              <MinusIcon />
            </Button>
            <Zahl label={s.name} wert={s.wert} min={s.min} max={s.max} onWert={setze} className="flex-1" />
            <Button variant="outline" size="icon" className="size-10 md:size-9" aria-label={`${s.name} +`} onClick={() => setze(s.wert + s.schritt)}>
              <PlusIcon />
            </Button>
          </div>
          <Slider
            aria-label={s.name}
            className="py-2"
            min={s.min}
            max={s.max}
            value={[zieh ?? s.wert]}
            onValueChange={(v) => setZieh(Array.isArray(v) ? v[0] : (v as number))}
            onValueCommitted={(v) => {
              setZieh(null)
              setze(Array.isArray(v) ? v[0] : (v as number))
            }}
          />
        </>
      )}
    </div>
  )
}

export function ChallengeKarte({ c, ziel }: { c: Challenge; ziel?: boolean }) {
  const { tu, aendere, live, alles, darf } = useDaten()
  const [offen, setOffen] = useState(false)
  const [weg, setWeg] = useState(false)
  const eigene = c.id.startsWith("eigene_")
  const kategorie = ziel ? undefined : alles.kategorien.find((k) => k.challenges.some((x) => x.id === c.id))
  const recht = ziel ? "manage.goal" : kategorie?.regel ? `manage.rules.${kategorie.id.slice(2).toLowerCase()}` : `manage.challenges.${kategorie?.id.toLowerCase()}`
  const frei = darf(recht)

  const schalte = (an: boolean) => {
    if (ziel) return void tu("challenge", { id: c.id, an: true })
    // Sofort umschalten, die Bestätigung vom Server kommt gleich hinterher.
    aendere((a) => ({ ...a, kategorien: a.kategorien.map((k) => ({ ...k, challenges: k.challenges.map((x) => (x.id === c.id ? { ...x, an } : x)) })) }))
    void tu("challenge", { id: c.id, an })
  }

  return (
    <div className={cn("flex items-start gap-3 rounded-xl border bg-card p-3 transition-colors", c.an && "border-primary/60 bg-primary/8")}>
      <Bild bild={c.bild} className="mt-0.5 size-9" />
      <button type="button" className="min-w-0 flex-1 rounded text-left outline-none focus-visible:ring-3 focus-visible:ring-ring/50" onClick={() => setOffen(true)}>
        <span className="block text-sm font-medium">{c.name}</span>
        <span className="mt-0.5 line-clamp-3 block text-xs leading-relaxed text-muted-foreground">{c.text}</span>
        {c.ohne > 0 && <span className="mt-1 block text-xs font-medium">{t("{0} abgewählt", c.ohne)}</span>}
      </button>
      <div className="flex flex-col items-end gap-1">
        {ziel ? (
          <Button size="sm" variant={c.an ? "default" : "outline"} onClick={() => schalte(true)} disabled={c.an || !frei}>
            {c.an ? t("Aktiv") : t("Wählen")}
          </Button>
        ) : (
          <Switch className="my-1" disabled={!frei} checked={c.an} onCheckedChange={schalte} aria-label={c.name} />
        )}
        {(c.einstellungen.length > 0 || eigene) && (
          <Button size="icon-sm" variant="ghost" className="size-9 text-muted-foreground" aria-label={t("Einstellungen von {0}", c.name)} onClick={() => setOffen(true)}>
            <SlidersHorizontalIcon />
          </Button>
        )}
      </div>

      <Sheet open={offen} onOpenChange={setOffen}>
        <SheetContent className="w-full gap-0 sm:max-w-md">
          <SheetHeader className="flex-row items-center gap-3 pr-12">
            <Bild bild={c.bild} className="size-11" />
            <div>
              <SheetTitle>{c.name}</SheetTitle>
              <SheetDescription>{c.text}</SheetDescription>
            </div>
          </SheetHeader>
          <fieldset disabled={!frei} className="flex min-h-0 flex-1 flex-col gap-6 overflow-y-auto px-4 py-4">
            {!frei && <p className="rounded-lg border p-3 text-sm text-muted-foreground">{t("Dir fehlt das Recht {0}, hier etwas zu ändern.", `challenges.${recht}`)}</p>}
            {!ziel && (
              <label className="flex min-h-11 items-center justify-between text-sm font-medium">
                {t("Eingeschaltet")}
                <Switch checked={c.an} onCheckedChange={schalte} />
              </label>
            )}
            {c.einstellungen.map((s) => (
              <Feld key={s.key} c={c} s={s} />
            ))}
            {c.optionen && offen && <Optionen c={c} />}
            {c.einstellungen.length === 0 && !c.optionen && <p className="text-sm text-muted-foreground">{t("Hier gibt es nichts einzustellen.")}</p>}
          </fieldset>
          <SheetFooter className="flex-row flex-wrap">
            {ziel && !c.an && frei && <Button onClick={() => schalte(true)}>{t("Als Ziel wählen")}</Button>}
            {c.einstellungen.length > 0 && frei && (
              <Button variant="outline" onClick={() => void tu("standard", { id: c.id })}>
                <RotateCcwIcon /> {t("Standardwerte")}
              </Button>
            )}
            {c.ausloesbar && darf("manage.trigger") && (
              <Button variant="outline" disabled={!c.an || !live.timer.aktiv} onClick={() => void tu("ausloesen", { id: c.id }, t("Ausgelöst"))}>
                <ZapIcon /> {t("Jetzt auslösen")}
              </Button>
            )}
            {eigene && darf("manage.custom") && (
              <Button variant="destructive" onClick={() => setWeg(true)}>
                <Trash2Icon /> {t("Löschen")}
              </Button>
            )}
          </SheetFooter>
        </SheetContent>
      </Sheet>
      <Sicher offen={weg} zu={() => setWeg(false)} titel={t("{0} löschen?", c.name)} text={t("Die Challenge verschwindet auch aus dem Menü im Spiel.")} knopf={t("Löschen")} ja={() => void tu("eigeneweg", { id: c.id }, t("Gelöscht"))} />
    </div>
  )
}
