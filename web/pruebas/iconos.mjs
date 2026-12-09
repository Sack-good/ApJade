// Genera los íconos PNG de la app a partir de public/icono.svg (se usa una sola vez).
import { createRequire } from 'node:module'
const { chromium } = createRequire(import.meta.url)('playwright')
import { readFileSync } from 'node:fs'
const svg = readFileSync(new URL('../public/icono.svg', import.meta.url), 'utf8')
const navegador = await chromium.launch()
for (const tam of [192, 512]) {
  const p = await navegador.newPage({ viewport: { width: tam, height: tam } })
  await p.setContent(`<html><body style="margin:0;background:#121A9E">${svg.replace('<svg ', `<svg width="${tam}" height="${tam}" `)}</body></html>`)
  await p.screenshot({ path: new URL(`../public/icono-${tam}.png`, import.meta.url).pathname })
}
await navegador.close()
