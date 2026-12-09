// Prueba de punta a punta contra los emuladores de Firebase.
// Uso: npm run emuladores (en otra terminal), npm run dev:emulador, y luego: node pruebas/e2e.mjs
import { mkdirSync, writeFileSync } from 'node:fs'
import { createRequire } from 'node:module'
const { chromium, devices } = createRequire(import.meta.url)('playwright')

const URL_APP = process.env.URL_APP ?? 'http://127.0.0.1:5173/'
const CAPTURAS = new URL('./capturas/', import.meta.url).pathname
mkdirSync(CAPTURAS, { recursive: true })
const sufijo = Date.now().toString(36)
const ADMIN = { email: `admin.${sufijo}@jade.pe`, clave: 'jade2026' }
const VENDEDORA = { email: `ana.${sufijo}@jade.pe`, clave: 'ana12345' }
const ENCARGADO = { email: `luis.${sufijo}@jade.pe`, clave: 'luis1234' }

// Empieza con los emuladores vacíos (como un proyecto de Firebase recién creado).
await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-jade/databases/(default)/documents', { method: 'DELETE' })
await fetch('http://127.0.0.1:9099/emulator/v1/projects/demo-jade/accounts', { method: 'DELETE' })

let pasos = 0
const ok = m => console.log(`✓ ${++pasos}. ${m}`)
function igual(a, b, m) { if (a !== b) throw new Error(`${m}: se esperaba "${b}" y salió "${a}"`) }

const navegador = await chromium.launch()
const errores = []
async function nuevaPagina(opciones) {
  const ctx = await navegador.newContext({ deviceScaleFactor: 1, acceptDownloads: true, ...opciones })
  const p = await ctx.newPage()
  p.on('pageerror', e => errores.push(`pageerror: ${e.message}`))
  p.on('console', m => { if (m.type() === 'error') errores.push(`console: ${m.text()}`) })
  return p
}
const captura = (p, nombre) => p.screenshot({ path: `${CAPTURAS}${nombre}.png`, fullPage: true })
const campo = (p, etiqueta) => p.getByLabel(etiqueta, { exact: true })

async function entrar(p, { email, clave }) {
  await campo(p, 'Correo').fill(email)
  await campo(p, 'Contraseña').fill(clave)
  await p.getByRole('button', { name: 'Ingresar' }).click()
  await p.getByRole('heading', { name: 'Inicio' }).waitFor()
}
async function ir(p, texto) {
  const menu = p.getByRole('button', { name: 'Abrir menú' })
  if (await menu.isVisible()) await menu.click()
  await p.getByRole('navigation').getByRole('link', { name: texto, exact: true }).click()
}
async function agregar(p, buscar, cant) {
  const combo = p.getByRole('combobox', { name: 'Agregar producto' })
  await combo.click()
  await combo.fill(buscar)
  await combo.press('Enter')
  await campo(p, 'Cant.').fill(String(cant))
  await p.getByRole('button', { name: 'Agregar al carrito' }).click()
}
const total = p => p.locator('.resumen .total strong').innerText()

try {
  // ---------- 1. Primer uso: administrador y empresa ----------
  const p = await nuevaPagina({ viewport: { width: 1366, height: 820 } })
  await p.goto(URL_APP)
  await captura(p, '01_login')
  await campo(p, 'Correo').fill(ADMIN.email)
  await campo(p, 'Contraseña').fill(ADMIN.clave)
  await p.getByRole('button', { name: /Primera vez/ }).click()
  await p.getByRole('heading', { name: 'Configuración inicial' }).waitFor()
  await campo(p, 'Nombre completo').fill('Daniel Administrador')
  await campo(p, 'RUC').fill('20609876540')
  await campo(p, 'Razón social').fill('Importaciones Jade S.A.C.')
  await campo(p, 'Dirección fiscal').fill('Av. Próceres de la Independencia 1234, San Juan de Lurigancho, Lima')
  await campo(p, 'Teléfono (opcional)').fill('987 654 321')
  await captura(p, '02_configuracion_inicial')
  await p.getByRole('button', { name: 'Empezar' }).click()
  await p.getByRole('heading', { name: 'Inicio' }).waitFor()
  ok('El primer usuario configura la empresa y queda como administrador')

  // ---------- 2. Catálogo y usuarios ----------
  await ir(p, 'Productos y precios')
  await p.getByRole('button', { name: /Cargar catálogo de ejemplo/ }).click()
  await p.locator('.tabla tbody tr').nth(8).waitFor()
  await captura(p, '03_productos')
  ok('Catálogo de ejemplo con precio unidad y por mayor')

  await ir(p, 'Usuarios')
  for (const [nombre, u, rol] of [['Ana Vendedora', VENDEDORA, 'Vendedor'], ['Luis Encargado', ENCARGADO, 'Encargado']]) {
    await p.getByRole('button', { name: 'Agregar usuario' }).click()
    const m = p.getByRole('dialog')
    await campo(m, 'Nombre completo').fill(nombre)
    await campo(m, 'Correo').fill(u.email)
    await campo(m, 'Contraseña inicial').fill(u.clave)
    await campo(m, 'Rol').selectOption({ label: rol })
    await m.getByRole('button', { name: 'Guardar' }).click()
    await p.getByRole('cell', { name: new RegExp(nombre) }).waitFor()
  }
  await captura(p, '04_usuarios')
  ok('El administrador crea una vendedora y un encargado sin cerrar su sesión')

  // ---------- 3. Venta con precio por mayor surtido (mismo precio) y factura ----------
  await ir(p, 'Nueva venta')
  await agregar(p, 'PEL-001', 2)
  igual(await total(p), 'S/ 70.00', 'Dos osos a precio unidad')
  await p.getByText('Falta 1 de S/ 35.00').waitFor()
  await agregar(p, 'PEL-003', 1)
  igual(await total(p), 'S/ 125.00', 'El panda tiene otro precio: no completa el por mayor de los osos')
  ok('Peluches de distinto precio no se suman para el precio por mayor')
  await agregar(p, 'PEL-006', 1)
  igual(await total(p), 'S/ 139.00', 'Oso x2 + koala (mismo precio S/ 35) pasan a S/ 28; panda sigue a S/ 55')
  await p.locator('.resumen').getByText('S/ 21.00').waitFor()
  if (await p.getByRole('button', { name: 'Descuento' }).count()) throw new Error('Ya no debe haber descuento manual')
  ok('3 peluches surtidos del mismo precio pasan solos a precio por mayor (ahorro S/ 21.00)')
  await p.getByRole('button', { name: 'Factura' }).click()
  await campo(p, 'RUC').fill('10456789124')
  await campo(p, 'Razón social').fill('Juan Pérez Comercial')
  await campo(p, 'Dirección fiscal').fill('Jr. Gamarra 456, La Victoria')
  await campo(p, 'Monto recibido').fill('150')
  await p.getByText('Vuelto: S/ 11.00').waitFor()
  await captura(p, '05_venta_factura')
  await p.getByRole('button', { name: /Emitir factura/ }).click()
  await p.getByText('F001-00000001').first().waitFor()
  await captura(p, '06_factura_emitida')
  const descarga = p.waitForEvent('download')
  await p.getByRole('button', { name: 'Descargar PDF' }).click()
  const pdf = await descarga
  await pdf.saveAs(`${CAPTURAS}F001-00000001.pdf`)
  ok('Factura F001-00000001 emitida con vuelto y PDF descargado')

  // ---------- 4. Venta con nacional (solo boleta) y Yape ----------
  await ir(p, 'Nueva venta')
  await agregar(p, 'NAC-001', 1)
  await agregar(p, 'PEL-002', 1)
  if (!(await p.getByRole('button', { name: 'Factura' }).isDisabled())) throw new Error('La factura debería estar bloqueada con nacionales')
  await p.getByRole('button', { name: 'Yape' }).click()
  await campo(p, 'N.° de operación').fill('48213579')
  await p.getByRole('button', { name: /Emitir boleta/ }).click()
  await p.getByText('B001-00000001').first().waitFor()
  await captura(p, '07_boleta_nacional')
  ok('Con un peluche nacional solo se permite boleta (B001-00000001, pago Yape)')

  // ---------- 5. Cambio de producto (solo nacionales) ----------
  await p.getByRole('link', { name: 'Registrar cambio' }).click()
  await campo(p, 'Producto que devuelve').locator('option').first().waitFor({ state: 'attached' })
  const devuelve = await campo(p, 'Producto que devuelve').locator('option').allInnerTexts()
  if (devuelve.length !== 1 || !/Llavero osito/.test(devuelve[0])) throw new Error(`Solo el nacional debe poder cambiarse: ${devuelve}`)
  const combo = p.getByRole('combobox', { name: 'Producto que se lleva' })
  await combo.click(); await combo.fill('PEL-')
  await p.locator('.sugerencias').getByText('Sin resultados').waitFor()
  await combo.fill('NAC-002'); await combo.press('Enter')
  await p.getByText('El cliente paga la diferencia: S/ 22.00').waitFor()
  await p.getByLabel('Sustento del cambio').fill('Costura abierta en la oreja, revisado en tienda')
  await captura(p, '08_cambio')
  await p.getByRole('button', { name: 'Registrar cambio' }).click()
  await p.getByText('B001-00000001').first().waitFor()
  await ir(p, 'Cambios de producto')
  await p.getByText(/Llavero osito Jade → Peluche gato artesanal 25 cm/).waitFor()
  ok('Cambio solo entre nacionales, con sustento; el cliente paga la diferencia')

  await ir(p, 'Comprobantes')
  await p.locator('.tabla tbody tr', { hasText: 'F001-00000001' }).click()
  await p.getByRole('button', { name: 'Descargar PDF' }).waitFor()
  if (await p.getByRole('link', { name: 'Registrar cambio' }).count()) throw new Error('Una factura de importados no admite cambio')
  ok('Las ventas de importados no ofrecen cambio')

  // ---------- 6. Traslado y existencias ----------
  await ir(p, 'Entradas, salidas y traslados')
  await p.getByRole('tab', { name: 'Traslado' }).click()
  const cp = p.getByRole('combobox', { name: 'Producto' })
  await cp.click(); await cp.fill('PEL-001'); await cp.press('Enter')
  await campo(p, 'Cantidad').fill('3')
  await campo(p, 'Hacia').selectOption({ label: 'Tienda 2' })
  await p.getByRole('button', { name: 'Registrar traslado' }).click()
  await p.getByText(/Stock de Peluche oso 30 cm en Tienda 1: 19/).waitFor()
  await campo(p, 'Cantidad').fill('50')
  await p.getByRole('button', { name: 'Registrar traslado' }).click()
  await p.getByText(/stock insuficiente/).waitFor()
  ok('Traslado de Tienda 1 a Tienda 2 y rechazo cuando no hay stock')
  await ir(p, 'Existencias')
  await captura(p, '09_existencias')
  await ir(p, 'Inicio')
  await p.getByText('S/ 176.90').waitFor()
  await captura(p, '10_inicio')
  ok('El inicio muestra lo vendido hoy (S/ 139.00 + S/ 37.90)')
  await p.getByRole('button', { name: 'Cerrar sesión' }).click().catch(() => {})

  // ---------- 7. Vendedora en el celular: aplica el por mayor sola, sin pedir autorización ----------
  const m = await nuevaPagina({ ...devices['Pixel 7'] })
  await m.goto(URL_APP)
  await entrar(m, VENDEDORA)
  await m.getByRole('button', { name: 'Abrir menú' }).click()
  if (await m.getByRole('link', { name: 'Usuarios' }).count()) throw new Error('La vendedora no debe ver Usuarios')
  for (const t of ['Entradas, salidas y traslados', 'Historial', 'Datos de la empresa'])
    if (await m.getByRole('navigation').getByRole('link', { name: t }).count()) throw new Error(`La vendedora no debe ver ${t}`)
  if (await m.getByRole('combobox', { name: 'Local de trabajo' }).count()) throw new Error('La vendedora no cambia de local')
  await m.locator('.velo').click({ position: { x: 360, y: 400 } })
  await captura(m, '11_movil_inicio')
  await ir(m, 'Nueva venta')
  await agregar(m, 'PEL-005', 3)
  igual(await total(m), 'S/ 60.00', '3 perros a precio por mayor (3 x S/ 20)')
  ok('La vendedora vende 3 perros a precio por mayor sin pedir autorización')
  await campo(m, 'Documento').selectOption({ label: 'DNI' })
  await campo(m, 'DNI').fill('45678912')
  await campo(m, 'Nombre del cliente').fill('María Quispe')
  await campo(m, 'Monto recibido').fill('100')
  await captura(m, '12_movil_venta')
  await m.getByRole('button', { name: /Emitir boleta/ }).click()
  await m.getByText('B001-00000002').first().waitFor()
  await captura(m, '13_movil_boleta')
  ok('La vendedora emite B001-00000002 desde el celular')

  writeFileSync(`${CAPTURAS}errores.txt`, errores.join('\n'))
  console.log(errores.length ? `\n⚠ ${errores.length} errores en consola (ver capturas/errores.txt)` : '\nSin errores en la consola')
} catch (e) {
  console.error('✗ FALLÓ:', e.message)
  for (const pg of navegador.contexts().flatMap(c => c.pages())) await captura(pg, 'zz_fallo_' + Math.random().toString(36).slice(2, 6)).catch(() => {})
  console.error(errores.join('\n'))
  process.exitCode = 1
} finally {
  await navegador.close()
}
