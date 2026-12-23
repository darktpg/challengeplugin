import { ShuffleIcon } from "lucide-react"

import { Auswahl, Seite } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"

export function Teams() {
  const { alles, live, tu } = useDaten()
  const optionen = [{ value: "", label: t("Allein") }, ...alles.teams.map((x) => ({ value: x.id, label: x.name }))]
  return (
    <Seite
      titel={t("Teams")}
      text={t("Teams zählen bei Battles, Wettrennen und Punktezielen zusammen.")}
      aktion={
        <>
          {[2, 3, 4].map((n) => (
            <Button key={n} variant="outline" onClick={() => void tu("teams", { anzahl: n })} disabled={live.spieler.length < 2}>
              <ShuffleIcon /> {t("{0} Teams", n)}
            </Button>
          ))}
          <Button variant="ghost" onClick={() => void tu("teams", { anzahl: 0 })}>
            {t("Auflösen")}
          </Button>
        </>
      }
    >
      {live.spieler.length === 0 ? (
        <p className="rounded-xl border border-dashed p-6 text-sm text-muted-foreground">{t("Sobald Spieler online sind, kannst du sie hier zuteilen.")}</p>
      ) : (
        <ul className="divide-y rounded-xl border bg-card">
          {live.spieler.map((p) => (
            <li key={p.id} className="flex items-center gap-3 px-4 py-2.5">
              <span className="size-3 rounded-full border" style={{ background: alles.teams.find((x) => x.id === p.team)?.farbe ?? "transparent" }} />
              <span className="min-w-0 flex-1 truncate text-sm font-medium">{p.name}</span>
              <Auswahl className="w-36" label={t("Team von {0}", p.name)} wert={p.team} optionen={optionen} onWert={(team) => void tu("team", { spieler: p.id, team })} />
            </li>
          ))}
        </ul>
      )}
    </Seite>
  )
}
