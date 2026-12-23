import { resolve } from "node:path"
import tailwindcss from "@tailwindcss/vite"
import react from "@vitejs/plugin-react"
import { defineConfig } from "vite"

// Für "npm run dev": Anfragen gehen an einen laufenden Minecraft-Server mit dem Plugin.
const server = process.env.CHALLENGE_SERVER ?? "http://127.0.0.1:8100"

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: { alias: { "@": resolve(import.meta.dirname, "./src") } },
  server: { proxy: { "/api": server, "/bild": server } },
  build: { chunkSizeWarningLimit: 1200 },
})
