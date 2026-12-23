import { SmartphoneIcon } from "lucide-react"
import { QRCodeSVG } from "qrcode.react"
import { useEffect, useState } from "react"

import { Auswahl, Seite } from "@/components/bausteine"
import { useTheme } from "@/components/theme-provider"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { sende, type TimerFarben } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"

const SPRACHEN: Record<string, string> = { de: "Deutsch", en: "English", fr: "Français", es: "Español", nl: "Nederlands", pl: "Polski", tr: "Türkçe" }
const BOSSBAR = { YELLOW: "Gelb", RED: "Rot", GREEN: "Grün", BLUE: "Blau", PURPLE: "Lila", PINK: "Pink", WHITE: "Weiß" }

export function Einstellungen() {
  const { alles, tu, darf } = useDaten()
  const { theme, setTheme } = useTheme()
  const [farben, setFarben] = useState<TimerFarben>(alles.timer)
  const [link, setLink] = useState("")
  const stand = JSON.stringify(alles.timer)
  useEffect(() => setFarben(JSON.parse(stand)), [stand])
  const feld = (key: "farbeLaufend" | "farbePausiert" | "textPausiert", name: string) => (
    <div className="grid gap-2">
      <Label htmlFor={key}>{name}</Label>
      <Input id={key} className="h-10 md:h-9" value={farben[key]} onChange={(e) => setFarben({ ...farben, [key]: e.target.value })} />
    </div>
  )
  return (
    <Seite titel={t("Einstellungen")}>
      <div className="grid gap-5 lg:grid-cols-2">
        <section className="flex flex-col gap-4 rounded-2xl border bg-card p-5">
          <h2 className="font-medium">{t("Allgemein")}</h2>
          <div className={darf("manage.config") ? "grid gap-2" : "hidden"}>
            <Label>{t("Sprache")}</Label>
            <Auswahl label={t("Sprache")} wert={alles.sprache} optionen={alles.sprachen.map((s) => ({ value: s, label: SPRACHEN[s] ?? s }))} onWert={(id) => void tu("sprache", { id })} />
          </div>
          <div className="grid gap-2">
            <Label>{t("Aussehen")}</Label>
            <Auswahl
              label={t("Aussehen")}
              wert={theme}
              optionen={[
                { value: "dark", label: t("Dunkel") },
                { value: "light", label: t("Hell") },
                { value: "system", label: t("Wie das Gerät") },
              ]}
              onWert={setTheme}
            />
          </div>
          <p className="mt-auto text-sm text-muted-foreground">{t("Version {0}", alles.version)}</p>
        </section>

        <section className="flex flex-col gap-4 rounded-2xl border bg-card p-5">
          <h2 className="font-medium">{t("Weiteres Gerät anmelden")}</h2>
          <p className="text-sm text-muted-foreground">{t("Scanne den Code mit dem Handy im selben WLAN. Er gilt 5 Minuten und nur einmal.")}</p>
          {link ? (
            <>
              <div className="self-start rounded-xl bg-white p-3">
                <QRCodeSVG value={link} size={176} />
              </div>
              <code className="text-xs break-all text-muted-foreground">{link}</code>
            </>
          ) : null}
          <div className="flex flex-wrap gap-2">
            <Button className="h-10 md:h-9" onClick={() => sende<{ url: string }>("link").then((r) => setLink(r.url)).catch(melde)}>
              <SmartphoneIcon /> {link ? t("Neuer Code") : t("Code anzeigen")}
            </Button>
            <Button className="h-10 md:h-9" variant="outline" onClick={() => sende("logout").then(() => window.location.reload()).catch(melde)}>
              {t("Abmelden")}
            </Button>
          </div>
        </section>

        <section className={darf("manage.config") ? "flex flex-col gap-4 rounded-2xl border bg-card p-5 lg:col-span-2" : "hidden"}>
          <h2 className="font-medium">{t("Timer im Spiel")}</h2>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="grid gap-2">
              <Label>{t("Anzeige")}</Label>
              <Auswahl label={t("Anzeige")} wert={String(alles.timer.anzeige)} optionen={[t("Actionbar"), t("Bossbar"), t("Beides")].map((label, i) => ({ value: String(i), label }))} onWert={(v) => void tu("timer", { aktion: "anzeige", wert: Number(v) })} />
            </div>
            <div className="grid gap-2">
              <Label>{t("Farbe der Bossbar")}</Label>
              <Auswahl label={t("Farbe der Bossbar")} wert={farben.bossbar} optionen={Object.entries(BOSSBAR).map(([value, label]) => ({ value, label: t(label) }))} onWert={(bossbar) => setFarben({ ...farben, bossbar })} />
            </div>
            {feld("farbeLaufend", t("Farbe, wenn er läuft (MiniMessage)"))}
            {feld("farbePausiert", t("Farbe in der Pause (MiniMessage)"))}
            {feld("textPausiert", t("Text in der Pause"))}
          </div>
          <Button className="h-10 self-start md:h-9" disabled={JSON.stringify(farben) === stand} onClick={() => void tu("timerfarben", farben, t("Gespeichert"))}>
            {t("Speichern")}
          </Button>
        </section>
      </div>
    </Seite>
  )
}
