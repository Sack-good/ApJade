import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { VitePWA } from 'vite-plugin-pwa'

// App web instalable (PWA): funciona en el navegador de Windows y Android y se puede
// "instalar" como una app con su propio ícono.
export default defineConfig({
  base: './',
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['icono.svg'],
      manifest: {
        name: 'Importaciones Jade · Ventas e inventario',
        short_name: 'Jade',
        description: 'Ventas, boletas, facturas e inventario de Importaciones Jade',
        lang: 'es-PE',
        start_url: './',
        display: 'standalone',
        background_color: '#0B0E33',
        theme_color: '#121A9E',
        icons: [
          { src: 'icono-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'icono-512.png', sizes: '512x512', type: 'image/png' },
          { src: 'icono-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' }
        ]
      },
      workbox: { globPatterns: ['**/*.{js,css,html,svg,png}'], maximumFileSizeToCacheInBytes: 5_000_000 }
    })
  ],
  test: { include: ['src/**/*.test.ts'] }
})
