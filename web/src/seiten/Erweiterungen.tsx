import { FileUpIcon, RefreshCwIcon, Trash2Icon } from "lucide-react"
import { useRef, useState } from "react"
import { toast } from "sonner"

import { Seite, Sicher } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { ladeHoch, type Erweiterung } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

export function Erweiterungen() {
  const { alles, tu, neu } = useDaten()
  const feld = useRef<HTMLInputElement>(null)
  const [ueber, setUeber] = useState(false)
  const [laeuft, setLaeuft] = useState(false)
  const [weg, setWeg] = useState<Erweiterung | null>(null)

  const hoch = async (dateien: Iterable<File>) => {
    setLaeuft(true)
    for (const d of dateien) {
      try {
        const r = await ladeHoch<{ erweiterungen: Erweiterung[] }>(`erweiterung?name=${encodeURIComponent(d.name)}`, d)
        const e = r.erweiterungen.find((x) => x.datei === d.name)
        if (e?.fehler) toast.error(`${d.name}: ${e.fehler}`)
        else toast.success(t("{0} geladen", e?.name ?? d.name))
      } catch (e) {
        melde(e)
      }
    }
    setLaeuft(false)
    await neu()
  }

  return (
    <Seite
      titel={t("Erweiterungen")}
      text={t("Neue Challenges als Datei laden: .yml ohne Programmieren oder .jar mit Java.")}
      aktion={
        <Button variant="outline" onClick={() => void tu("neuladen", {}, t("Neu geladen"))}>
          <RefreshCwIcon /> {t("Neu laden")}
        </Button>
      }
    >
      <button
        type="button"
        disabled={laeuft}
        onClick={() => feld.current?.click()}
        onDragOver={(e) => {
          e.preventDefault()
          setUeber(true)
        }}
        onDragLeave={() => setUeber(false)}
        onDrop={(e) => {
          e.preventDefault()
          setUeber(false)
          void hoch(e.dataTransfer.files)
        }}
        className={cn("flex flex-col items-center gap-2 rounded-2xl border-2 border-dashed p-8 text-center outline-none focus-visible:ring-3 focus-visible:ring-ring/50", ueber && "border-primary bg-primary/5")}
      >
        <FileUpIcon className="size-7 text-muted-foreground" />
        <span className="font-medium">{laeuft ? t("Wird geladen …") : t("Datei auswählen oder hierher ziehen")}</span>
        <span className="max-w-md text-sm text-muted-foreground">{t("Lade nur Jars aus Quellen, denen du vertraust. Sie haben vollen Zugriff auf deinen Server.")}</span>
      </button>
      <input
        ref={feld}
        type="file"
        accept=".jar,.yml"
        multiple
        hidden
        onChange={(e) => {
          void hoch([...(e.target.files ?? [])])
          e.target.value = ""
        }}
      />
      {alles.erweiterungen.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t("Noch keine Erweiterungen geladen.")}</p>
      ) : (
        <ul className="divide-y rounded-xl border bg-card">
          {alles.erweiterungen.map((e) => (
            <li key={e.datei} className="flex items-center gap-3 py-3 pr-2 pl-4">
              <div className="min-w-0 flex-1 text-sm">
                <p className="font-medium">
                  {e.name} {!e.fehler && <span className="font-normal text-muted-foreground">{e.version}</span>}
                </p>
                {e.fehler ? <p className="mt-0.5 break-words text-destructive">{e.fehler}</p> : <p className="mt-0.5 text-muted-foreground">{t("{0} Inhalte · von {1} · {2}", e.inhalte, e.autor, e.datei)}</p>}
              </div>
              <Button size="icon" variant="ghost" className="size-10 text-muted-foreground" aria-label={t("{0} löschen", e.name)} onClick={() => setWeg(e)}>
                <Trash2Icon />
              </Button>
            </li>
          ))}
        </ul>
      )}
      <Sicher offen={weg !== null} zu={() => setWeg(null)} titel={t("{0} löschen?", weg?.name ?? "")} text={t("Die Datei {0} wird vom Server gelöscht.", weg?.datei ?? "")} knopf={t("Löschen")} ja={() => weg && void tu("erweiterungweg", { datei: weg.datei }, t("Gelöscht"))} />
    </Seite>
  )
}
