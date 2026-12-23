import { PlusIcon, Trash2Icon } from "lucide-react"
import { useState } from "react"

import { Auswahl, Bild, Seite, Zahl } from "@/components/bausteine"
import { ChallengeKarte } from "@/components/challenge-karte"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"

type Schritt = { typ: string; wert: number; ziel: string }

export function Baukasten() {
  const { alles, tu } = useDaten()
  const eigene = alles.kategorien.find((k) => k.id === "EIGENE")?.challenges ?? []
  const [name, setName] = useState("")
  const [wenn, setWenn] = useState(["springen"])
  const [dann, setDann] = useState<Schritt[]>([{ typ: "schaden", wert: 2, ziel: "ausloeser" }])
  const [menge, setMenge] = useState(1)
  const [chance, setChance] = useState(100)
  const mitBild = (x: { id: string; name: string; bild: string }) => ({
    value: x.id,
    label: (
      <span className="flex items-center gap-2">
        <Bild bild={x.bild} className="size-5" />
        {x.name}
      </span>
    ),
  })
  const ausloeser = alles.ausloeser.map(mitBild)
  const aktionen = alles.aktionen.map(mitBild)
  const ziele = [
    { value: "ausloeser", label: t("den Auslöser selbst") },
    { value: "alle", label: t("alle Spieler") },
    { value: "andere", label: t("alle anderen") },
    { value: "zufall", label: t("einen zufälligen Spieler") },
  ]
  const setzeDann = (i: number, neu: Partial<Schritt>) => setDann(dann.map((d, j) => (j === i ? { ...d, ...neu } : d)))

  return (
    <Seite titel={t("Baukasten")} text={t("Baue eigene Challenges aus Auslösern und Aktionen. Sie erscheinen sofort auch im Menü im Spiel.")}>
      <form
        className="flex flex-col gap-6 rounded-2xl border bg-card p-4 md:p-6"
        onSubmit={(e) => {
          e.preventDefault()
          void tu("eigene", { name, ausloeser: wenn, aktionen: dann, menge, chance }, t("Gespeichert und eingeschaltet")).then((ok) => ok && setName(""))
        }}
      >
        <div className="grid gap-2">
          <Label htmlFor="name">{t("Name")}</Label>
          <Input id="name" className="h-10 md:h-9" maxLength={60} value={name} onChange={(e) => setName(e.target.value)} placeholder={t("Leer lassen für einen automatischen Namen")} />
        </div>
        <fieldset className="grid gap-2">
          <legend className="mb-2 text-sm font-medium">{t("Wenn ein Spieler …")}</legend>
          {wenn.map((w, i) => (
            <div key={i} className="flex gap-2">
              <Auswahl label={t("Auslöser")} wert={w} optionen={ausloeser} onWert={(v) => setWenn(wenn.map((x, j) => (j === i ? v : x)))} />
              {wenn.length > 1 && (
                <Button type="button" variant="ghost" size="icon" className="size-10 md:size-9" aria-label={t("Entfernen")} onClick={() => setWenn(wenn.filter((_, j) => j !== i))}>
                  <Trash2Icon />
                </Button>
              )}
            </div>
          ))}
          <Button type="button" variant="ghost" className="justify-self-start" onClick={() => setWenn([...wenn, "abbauen"])}>
            <PlusIcon /> {t("oder …")}
          </Button>
          <div className="mt-1 flex flex-wrap items-center gap-x-6 gap-y-3 text-sm">
            <span className="flex items-center gap-2">
              {t("jedes")} <Zahl label={t("Jedes n-te Mal")} wert={menge} min={1} max={10000} onWert={setMenge} /> {t("-te Mal")}
            </span>
            <span className="flex items-center gap-2">
              {t("mit")} <Zahl label={t("Chance")} wert={chance} min={1} max={100} onWert={setChance} /> {t("% Chance")}
            </span>
          </div>
        </fieldset>
        <fieldset className="grid gap-3">
          <legend className="mb-2 text-sm font-medium">{t("… dann passiert")}</legend>
          {dann.map((d, i) => {
            const a = alles.aktionen.find((x) => x.id === d.typ)
            return (
              <div key={i} className="grid gap-2 rounded-xl border p-3 md:grid-cols-[2fr_1.4fr_1.4fr_auto] md:items-center md:border-0 md:p-0">
                <Auswahl label={t("Aktion")} wert={d.typ} optionen={aktionen} onWert={(typ) => setzeDann(i, { typ, wert: alles.aktionen.find((x) => x.id === typ)?.wert ?? 1 })} />
                <Auswahl label={t("Trifft")} wert={d.ziel} optionen={ziele} onWert={(ziel) => setzeDann(i, { ziel })} />
                <span className="flex items-center gap-2 text-sm text-muted-foreground">
                  {a?.einheit && (
                    <>
                      <Zahl label={a.einheit} wert={d.wert} min={1} max={10000} onWert={(wert) => setzeDann(i, { wert })} /> {a.einheit}
                    </>
                  )}
                </span>
                {dann.length > 1 && (
                  <Button type="button" variant="ghost" size="icon" className="size-10 md:size-9" aria-label={t("Entfernen")} onClick={() => setDann(dann.filter((_, j) => j !== i))}>
                    <Trash2Icon />
                  </Button>
                )}
              </div>
            )
          })}
          <Button type="button" variant="ghost" className="justify-self-start" onClick={() => setDann([...dann, { typ: "zufallseffekt", wert: 15, ziel: "ausloeser" }])}>
            <PlusIcon /> {t("und …")}
          </Button>
        </fieldset>
        <Button type="submit" className="h-11 md:h-10 md:self-start md:px-6">
          {t("Speichern und einschalten")}
        </Button>
      </form>
      {eigene.length > 0 && (
        <section>
          <h2 className="mb-3 font-medium">{t("Deine Challenges")}</h2>
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {eigene.map((c) => (
              <ChallengeKarte key={c.id} c={c} />
            ))}
          </div>
        </section>
      )}
    </Seite>
  )
}
