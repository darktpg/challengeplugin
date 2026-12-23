import { AppWindowIcon, BlocksIcon, BookmarkIcon, BoxesIcon, ChartLineIcon, GlobeIcon, HouseIcon, ListChecksIcon, PuzzleIcon, SettingsIcon, SlidersHorizontalIcon, TargetIcon, UsersIcon } from "lucide-react"
import { useCallback, useEffect, useState, type ComponentType } from "react"

import { Sidebar, SidebarContent, SidebarGroup, SidebarGroupContent, SidebarHeader, SidebarInset, SidebarMenu, SidebarMenuButton, SidebarMenuItem, SidebarProvider, SidebarTrigger, useSidebar } from "@/components/ui/sidebar"
import { Skeleton } from "@/components/ui/skeleton"
import { Toaster } from "@/components/ui/sonner"
import { TooltipProvider } from "@/components/ui/tooltip"
import { sende } from "@/lib/api"
import { DatenProvider, useDaten } from "@/lib/daten"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"
import { Auswertung } from "@/seiten/Auswertung"
import { Baukasten } from "@/seiten/Baukasten"
import { Challenges, Regeln } from "@/seiten/Challenges"
import { Einstellungen } from "@/seiten/Einstellungen"
import { Erweiterungen } from "@/seiten/Erweiterungen"
import { Items } from "@/seiten/Items"
import { Quellen } from "@/seiten/Quellen"
import { Start } from "@/seiten/Start"
import { Teams } from "@/seiten/Teams"
import { Vorlagen } from "@/seiten/Vorlagen"
import { Welten } from "@/seiten/Welten"
import { Ziele } from "@/seiten/Ziele"

type Ort = { pfad: string; name: string; icon: ComponentType; seite: ComponentType; unten?: boolean; recht?: string }

const orte: Ort[] = [
  { pfad: "", name: "Start", icon: HouseIcon, seite: Start, unten: true },
  { pfad: "challenges", name: "Challenges", icon: ListChecksIcon, seite: Challenges, unten: true },
  { pfad: "ziele", name: "Ziele & Battles", icon: TargetIcon, seite: Ziele, unten: true },
  { pfad: "obs", name: "OBS-Quellen", icon: AppWindowIcon, seite: Quellen, unten: true, recht: "manage.overlays" },
  { pfad: "auswertung", name: "Auswertung", icon: ChartLineIcon, seite: Auswertung },
  { pfad: "vorlagen", name: "Vorlagen", icon: BookmarkIcon, seite: Vorlagen, recht: "manage.presets" },
  { pfad: "teams", name: "Teams", icon: UsersIcon, seite: Teams, recht: "manage.teams" },
  { pfad: "regeln", name: "Regeln", icon: SlidersHorizontalIcon, seite: Regeln },
  { pfad: "baukasten", name: "Baukasten", icon: BlocksIcon, seite: Baukasten, recht: "manage.custom" },
  { pfad: "items", name: "Items & Schaden", icon: BoxesIcon, seite: Items, recht: "manage.items" },
  { pfad: "welten", name: "Welten", icon: GlobeIcon, seite: Welten, recht: "manage.worlds" },
  { pfad: "erweiterungen", name: "Erweiterungen", icon: PuzzleIcon, seite: Erweiterungen, recht: "manage.extensions" },
  { pfad: "einstellungen", name: "Einstellungen", icon: SettingsIcon, seite: Einstellungen },
]

function usePfad() {
  const lies = () => window.location.hash.replace(/^#\/?/, "")
  const [pfad, setPfad] = useState(lies)
  useEffect(() => {
    const f = () => setPfad(lies())
    window.addEventListener("hashchange", f)
    return () => window.removeEventListener("hashchange", f)
  }, [])
  return pfad
}

function Menue({ aktiv }: { aktiv: string }) {
  const { setOpenMobile } = useSidebar()
  const { darf } = useDaten()
  return (
    <Sidebar collapsible="icon">
      <SidebarHeader>
        <a href="#/" className="flex h-10 items-center gap-2.5 overflow-hidden px-1 font-semibold">
          <img src="/icon.svg" alt="" className="size-6 shrink-0" />
          <span className="group-data-[collapsible=icon]:hidden">Challenges</span>
        </a>
      </SidebarHeader>
      <SidebarContent>
        <SidebarGroup>
          <SidebarGroupContent>
            <SidebarMenu>
              {orte.filter((o) => !o.recht || darf(o.recht)).map((o) => (
                <SidebarMenuItem key={o.pfad}>
                  <SidebarMenuButton className="h-10 md:h-9" isActive={aktiv === o.pfad} tooltip={t(o.name)} render={<a href={`#/${o.pfad}`} onClick={() => setOpenMobile(false)} />}>
                    <o.icon />
                    <span>{t(o.name)}</span>
                  </SidebarMenuButton>
                </SidebarMenuItem>
              ))}
            </SidebarMenu>
          </SidebarGroupContent>
        </SidebarGroup>
      </SidebarContent>
    </Sidebar>
  )
}

function Rahmen({ pfad }: { pfad: string }) {
  const { live, verbunden, darf } = useDaten()
  const kopf = pfad.split("/")[0]
  const ort = orte.find((o) => o.pfad === kopf && (!o.recht || darf(o.recht))) ?? orte[0]
  return (
    <SidebarProvider>
      <Menue aktiv={ort.pfad} />
      <SidebarInset className="min-w-0">
        <header className="sticky top-0 z-20 flex h-13 items-center gap-2 border-b bg-background/90 px-3 backdrop-blur md:px-5">
          <SidebarTrigger className="size-10 md:size-8" />
          <span className="truncate text-sm font-medium">{t(ort.name)}</span>
          <a href="#/" className="ml-auto flex items-center gap-2 rounded-lg px-2 py-1 text-sm tabular-nums">
            <span className={cn("size-2 rounded-full", !verbunden ? "bg-destructive" : live.timer.aktiv ? "bg-green-500" : "bg-muted-foreground/50")} />
            {verbunden ? live.timer.text : t("Keine Verbindung")}
          </a>
        </header>
        {/* Unten Platz für die Leiste auf dem Handy */}
        <div className="flex-1 p-4 pb-28 md:p-6 md:pb-10">
          <ort.seite key={ort.pfad} />
        </div>
        <nav className="fixed inset-x-0 bottom-0 z-20 grid auto-cols-fr grid-flow-col border-t bg-background/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden">
          {orte
            .filter((o) => o.unten && (!o.recht || darf(o.recht)))
            .map((o) => (
              <a key={o.pfad} href={`#/${o.pfad}`} aria-current={ort.pfad === o.pfad ? "page" : undefined} className={cn("flex h-15 flex-col items-center justify-center gap-1 text-[11px] text-muted-foreground [&_svg]:size-5", ort.pfad === o.pfad && "font-medium text-foreground [&_svg]:text-chart-2")}>
                <o.icon />
                {t(o.name)}
              </a>
            ))}
        </nav>
      </SidebarInset>
    </SidebarProvider>
  )
}

function Anmelden({ fehler }: { fehler?: string }) {
  return (
    <main className="grid min-h-svh place-items-center p-6">
      <div className="w-full max-w-sm">
        <img src="/icon.svg" alt="" className="size-10" />
        <h1 className="mt-5 text-2xl font-semibold tracking-tight">{t("Anmelden")}</h1>
        {fehler && <p className="mt-3 rounded-lg border border-destructive/50 bg-destructive/10 p-3 text-sm">{fehler}</p>}
        <p className="mt-3 text-sm leading-relaxed text-muted-foreground">{t("Gib im Spiel oder in der Server-Konsole diesen Befehl ein und öffne den Link, der dann erscheint:")}</p>
        <code className="mt-3 block rounded-lg border bg-card px-3 py-2.5 text-sm">/challenges web</code>
      </div>
    </main>
  )
}

const laden = (
  <div className="mx-auto flex max-w-6xl flex-col gap-4 p-6">
    <Skeleton className="h-10 w-48" />
    <Skeleton className="h-40" />
    <Skeleton className="h-64" />
  </div>
)

export default function App() {
  const pfad = usePfad()
  const code = pfad.match(/^login\/([\w-]+)$/)?.[1]
  const [raus, setRaus] = useState(false)
  const [fehler, setFehler] = useState("")
  const abgemeldet = useCallback(() => setRaus(true), [])

  useEffect(() => {
    if (!code) return
    // Der Code gilt nur einmal: sofort aus der Adresszeile nehmen.
    window.history.replaceState(null, "", "#/")
    sende("login", { code })
      .then(() => setRaus(false))
      .catch((e) => {
        setFehler(e.message)
        setRaus(true)
      })
      .finally(() => window.dispatchEvent(new HashChangeEvent("hashchange")))
  }, [code])

  return (
    <TooltipProvider>
      {code ? laden : raus ? <Anmelden fehler={fehler} /> : <DatenProvider laden={laden} abgemeldet={abgemeldet}><Rahmen pfad={pfad} /></DatenProvider>}
      <Toaster position="top-center" />
    </TooltipProvider>
  )
}
