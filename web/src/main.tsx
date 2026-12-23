import { StrictMode, Suspense, lazy } from "react"
import { createRoot } from "react-dom/client"

import "./index.css"
import { ThemeProvider } from "@/components/theme-provider.tsx"

// Die OBS-Quelle lädt nur ihr eigenes kleines Bündel, nicht das ganze Dashboard.
const Dashboard = lazy(() => import("./App.tsx"))
const Quelle = lazy(() => import("./obs/Quelle.tsx"))
const obs = window.location.pathname.match(/^\/obs\/([A-Za-z0-9_-]+)$/)

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <Suspense fallback={null}>
      {obs ? (
        <Quelle schluessel={obs[1]} />
      ) : (
        <ThemeProvider defaultTheme="dark">
          <Dashboard />
        </ThemeProvider>
      )}
    </Suspense>
  </StrictMode>
)
