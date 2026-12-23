import { useEffect, useState, type ReactNode } from "react"

import { AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle } from "@/components/ui/alert-dialog"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select"
import { t } from "@/lib/i18n"
import { cn } from "@/lib/utils"

/** Item-Icon oder Mob-Porträt; bei fehlendem Bild ein ruhiger Platzhalter. */
export function Bild({ bild, className, alt = "" }: { bild: string; className?: string; alt?: string }) {
  const [kaputt, setKaputt] = useState("")
  if (kaputt === bild) return <span className={cn("inline-block size-8 shrink-0 rounded bg-muted", className)} />
  return <img src={`/bild/${bild}${/\.\w+$/.test(bild) ? "" : ".png"}`} alt={alt} loading="lazy" onError={() => setKaputt(bild)} className={cn("size-8 shrink-0 object-contain [image-rendering:pixelated]", className)} />
}

export function Seite({ titel, text, aktion, children }: { titel: string; text?: string; aktion?: ReactNode; children: ReactNode }) {
  return (
    <div className="mx-auto flex w-full max-w-6xl flex-col gap-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-2xl font-semibold tracking-tight">{titel}</h1>
          {text && <p className="mt-1 max-w-prose text-sm text-muted-foreground">{text}</p>}
        </div>
        {aktion && <div className="flex flex-wrap gap-2">{aktion}</div>}
      </div>
      {children}
    </div>
  )
}

export function Auswahl<T extends string>({ wert, optionen, onWert, className, label }: { wert: T; optionen: { value: T; label: ReactNode }[]; onWert: (v: T) => void; className?: string; label: string }) {
  return (
    <Select items={optionen} value={wert} onValueChange={(v) => v !== null && onWert(v as T)}>
      <SelectTrigger className={cn("w-full data-[size=default]:h-10 md:data-[size=default]:h-9", className)} aria-label={label}>
        <SelectValue />
      </SelectTrigger>
      <SelectContent>
        {optionen.map((o) => (
          <SelectItem key={o.value} value={o.value}>
            {o.label}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  )
}

/** Zahl eintippen; übernommen wird erst beim Verlassen oder mit Enter. */
export function Zahl({ wert, min, max, onWert, className, label }: { wert: number; min: number; max: number; onWert: (n: number) => void; className?: string; label: string }) {
  const [text, setText] = useState(String(wert))
  useEffect(() => setText(String(wert)), [wert])
  const fertig = () => {
    const n = Math.round(Number(text.replace(",", ".")))
    if (!Number.isFinite(n) || text.trim() === "") return setText(String(wert))
    const k = Math.min(max, Math.max(min, n))
    setText(String(k))
    if (k !== wert) onWert(k)
  }
  return (
    <input
      aria-label={label}
      inputMode="numeric"
      value={text}
      onChange={(e) => setText(e.target.value)}
      onBlur={fertig}
      onKeyDown={(e) => e.key === "Enter" && e.currentTarget.blur()}
      className={cn("h-10 w-20 rounded-lg border border-input bg-transparent px-2 text-center text-base tabular-nums outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 md:h-9 md:text-sm dark:bg-input/30", className)}
    />
  )
}

export function Sicher({ offen, zu, titel, text, knopf, ja }: { offen: boolean; zu: () => void; titel: string; text: string; knopf: string; ja: () => void }) {
  return (
    <AlertDialog open={offen} onOpenChange={(o) => !o && zu()}>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{titel}</AlertDialogTitle>
          <AlertDialogDescription>{text}</AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>{t("Abbrechen")}</AlertDialogCancel>
          <AlertDialogAction
            variant="destructive"
            onClick={() => {
              ja()
              zu()
            }}
          >
            {knopf}
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
