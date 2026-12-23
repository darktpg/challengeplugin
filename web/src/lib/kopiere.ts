import { toast } from "sonner"

import { t } from "./i18n"

export async function kopiere(text: string, meldung = t("Adresse kopiert")) {
  try {
    await navigator.clipboard.writeText(text)
  } catch {
    // Ohne HTTPS gibt es keine Zwischenablage-API, daher der alte Weg.
    const f = document.createElement("textarea")
    f.value = text
    document.body.append(f)
    f.select()
    document.execCommand("copy")
    f.remove()
  }
  toast.success(meldung)
}
