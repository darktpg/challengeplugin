import { FileUpIcon, RefreshCwIcon, Trash2Icon } from "lucide-react"
import { useEffect, useRef, useState } from "react"
import { toast } from "sonner"

import { Seite, Sicher } from "@/components/bausteine"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs"
import { hole, ladeHoch, sende, type Erweiterung } from "@/lib/api"
import { melde, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

type Paket = { id: string; name: string; text: string; autor: string; version: string; datei: string; seite: string; installiert: string }

/** Pakete aus der öffentlichen Liste, geprüft per Prüfsumme. */
function Durchstoebern() {
  const { neu, alles } = useDaten()
  const [pakete, setPakete] = useState<Paket[] | null>(null)
  const [fehler, setFehler] = useState("")
  const [suche, setSuche] = useState("")
  const [laeuft, setLaeuft] = useState("")
  const [frage, setFrage] = useState<Paket | null>(null)
  const stand = alles.erweiterungen.map((e) => e.id + e.version).join()
  useEffect(() => {
    hole<Paket[]>("pakete")
      .then((l) => {
        setPakete(l)
        setFehler("")
      })
      .catch((e) => setFehler(e.message))
  }, [stand])

  const installiere = async (p: Paket) => {
    setLaeuft(p.id)
    try {
      const r = await sende<{ erweiterungen: Erweiterung[] }>("paket", { id: p.id })
      const e = r.erweiterungen.find((x) => x.datei === p.datei)
      if (e?.fehler) toast.error(`${p.name}: ${e.fehler}`)
      else toast.success(t("{0} installiert", p.name))
    } catch (e) {
      melde(e)
    }
    setLaeuft("")
    await neu()
  }
  const l = (pakete ?? []).filter((p) => `${p.name} ${p.text} ${p.autor}`.toLowerCase().includes(suche.trim().toLowerCase()))

  return (
    <div className="flex flex-col gap-4">
      <Input className="h-11 md:h-10" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder={t("Suchen")} aria-label={t("Suchen")} />
      {fehler && <p className="rounded-xl border border-destructive/50 p-4 text-sm">{fehler}</p>}
      {!pakete && !fehler && <p className="text-sm text-muted-foreground">{t("Wird geladen …")}</p>}
      <div className="grid gap-3 sm:grid-cols-2">
        {l.map((p) => {
          const aktuell = p.installiert === p.version
          return (
            <article key={p.id} className="flex flex-col gap-3 rounded-xl border bg-card p-4">
              <div>
                <p className="font-medium">{p.name}</p>
                <p className="text-xs text-muted-foreground">
                  {t("{0} · von {1}", p.version, p.autor)} · {p.datei.endsWith(".jar") ? "Java" : "YAML"}
                </p>
              </div>
              <p className="flex-1 text-sm text-muted-foreground">{p.text}</p>
              <Button
                className="h-10 md:h-9"
                variant={aktuell ? "outline" : "default"}
                disabled={aktuell || laeuft !== ""}
                onClick={() => (p.datei.endsWith(".jar") ? setFrage(p) : void installiere(p))}
              >
                {laeuft === p.id ? t("Wird geladen …") : aktuell ? t("Installiert") : p.installiert ? t("Aktualisieren") : t("Installieren")}
              </Button>
            </article>
          )
        })}
      </div>
      {pakete && l.length === 0 && !fehler && <p className="text-sm text-muted-foreground">{t("Nichts gefunden.")}</p>}
      <p className="text-sm text-muted-foreground">
        {t("Eigenes Paket veröffentlichen:")}{" "}
        <a className="text-foreground underline underline-offset-4" href="https://github.com/darktpg/challengeplugin/blob/main/ERWEITERUNGEN.md" target="_blank" rel="noreferrer">
          {t("Anleitung auf GitHub")}
        </a>
      </p>
      <Sicher
        offen={frage !== null}
        zu={() => setFrage(null)}
        titel={t("{0} installieren?", frage?.name ?? "")}
        text={t("Java-Pakete haben vollen Zugriff auf deinen Server. Installiere sie nur, wenn du {0} vertraust.", frage?.autor ?? "")}
        knopf={t("Installieren")}
        ja={() => frage && void installiere(frage)}
      />
    </div>
  )
}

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
      <Tabs defaultValue="eigene">
        <TabsList className="group-data-horizontal/tabs:h-11 md:group-data-horizontal/tabs:h-9">
          <TabsTrigger value="eigene" className="px-4">
            {t("Installiert")}
          </TabsTrigger>
          <TabsTrigger value="liste" className="px-4">
            {t("Durchstöbern")}
          </TabsTrigger>
        </TabsList>
        <TabsContent value="liste" className="mt-3">
          <Durchstoebern />
        </TabsContent>
        <TabsContent value="eigene" className="mt-3 flex flex-col gap-5">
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
            className={cn(
              "flex flex-col items-center gap-2 rounded-2xl border-2 border-dashed p-8 text-center outline-none focus-visible:ring-3 focus-visible:ring-ring/50",
              ueber && "border-primary bg-primary/5"
            )}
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
                    {e.fehler ? (
                      <p className="mt-0.5 break-words text-destructive">{e.fehler}</p>
                    ) : (
                      <p className="mt-0.5 text-muted-foreground">{t("{0} Inhalte · von {1} · {2}", e.inhalte, e.autor, e.datei)}</p>
                    )}
                  </div>
                  <Button size="icon" variant="ghost" className="size-10 text-muted-foreground" aria-label={t("{0} löschen", e.name)} onClick={() => setWeg(e)}>
                    <Trash2Icon />
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </TabsContent>
      </Tabs>
      <Sicher
        offen={weg !== null}
        zu={() => setWeg(null)}
        titel={t("{0} löschen?", weg?.name ?? "")}
        text={t("Die Datei {0} wird vom Server gelöscht.", weg?.datei ?? "")}
        knopf={t("Löschen")}
        ja={() => weg && void tu("erweiterungweg", { datei: weg.datei }, t("Gelöscht"))}
      />
    </Seite>
  )
}
