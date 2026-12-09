import { useState, type FormEvent } from 'react'
import { auth } from '../datos/firebase'
import { actualizarEmpresa, configurarEmpresa, LOCALES_ID } from '../datos/repositorio'
import { Documentos } from '../dominio/documentos'
import type { Empresa, Local } from '../dominio/modelos'
import { ReglasVenta } from '../dominio/reglas'
import { useSesion } from '../sesion'
import { avisar } from '../ui/Aviso'
import { Campo } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'

/**
 * Datos del RUC que salen en los comprobantes y nombres de las 2 tiendas y 2 almacenes.
 * La primera vez también crea los locales con sus series (B001/F001 y B002/F002)
 * y deja como administrador a quien configura.
 */
export default function Configuracion({ inicial = false }: { inicial?: boolean }) {
  const s = useSesion()
  const e = s.empresa
  const loc = (id: string) => s.locales.find(l => l.id === id)
  const [f, setF] = useState({
    admin: '', ruc: e?.ruc ?? '', razonSocial: e?.razonSocial ?? '', nombreComercial: e?.nombreComercial ?? 'Importaciones Jade',
    direccion: e?.direccion ?? '', telefono: e?.telefono ?? '',
    tienda1: loc(LOCALES_ID.tienda1)?.nombre ?? 'Tienda 1', dirTienda1: loc(LOCALES_ID.tienda1)?.direccion ?? '',
    tienda2: loc(LOCALES_ID.tienda2)?.nombre ?? 'Tienda 2', dirTienda2: loc(LOCALES_ID.tienda2)?.direccion ?? '',
    almacen1: loc(LOCALES_ID.almacen1)?.nombre ?? 'Almacén 1', almacen2: loc(LOCALES_ID.almacen2)?.nombre ?? 'Almacén 2'
  })
  const [errores, setErrores] = useState<Record<string, string>>({})
  const [ocupado, setOcupado] = useState(false)
  const cambio = (k: keyof typeof f) => (ev: { target: { value: string } }) => setF({ ...f, [k]: ev.target.value })

  async function guardar(ev: FormEvent) {
    ev.preventDefault()
    const err: Record<string, string> = {}
    if (!Documentos.esRucValido(f.ruc.trim())) err.ruc = 'RUC no válido (11 dígitos)'
    for (const k of ['razonSocial', 'direccion', 'tienda1', 'tienda2', 'almacen1', 'almacen2'] as const) {
      if (!f[k].trim()) err[k] = 'Campo obligatorio'
    }
    if (inicial && !f.admin.trim()) err.admin = 'Campo obligatorio'
    setErrores(err)
    if (Object.keys(err).length) return

    const empresa: Empresa = {
      ruc: f.ruc.trim(), razonSocial: f.razonSocial.trim().toUpperCase(), nombreComercial: f.nombreComercial.trim(),
      direccion: f.direccion.trim(), telefono: f.telefono.trim()
    }
    const tienda = (id: string, num: number, nombre: string, direccion: string): Local => ({
      id, nombre: nombre.trim(), tipo: 'TIENDA', direccion: direccion.trim(),
      serieBoleta: ReglasVenta.serieParaTienda('BOLETA', num), serieFactura: ReglasVenta.serieParaTienda('FACTURA', num),
      ultimoBoleta: 0, ultimoFactura: 0
    })
    const almacen = (id: string, nombre: string): Local => ({
      id, nombre: nombre.trim(), tipo: 'ALMACEN', direccion: '', serieBoleta: '', serieFactura: '', ultimoBoleta: 0, ultimoFactura: 0
    })
    const locales = [
      tienda(LOCALES_ID.tienda1, 1, f.tienda1, f.dirTienda1 || f.direccion), tienda(LOCALES_ID.tienda2, 2, f.tienda2, f.dirTienda2),
      almacen(LOCALES_ID.almacen1, f.almacen1), almacen(LOCALES_ID.almacen2, f.almacen2)
    ]
    setOcupado(true)
    try {
      if (inicial) {
        const c = auth.currentUser!
        await configurarEmpresa(empresa, locales, {
          uid: c.uid, nombre: f.admin.trim(), email: c.email ?? '', rol: 'ADMIN', localId: LOCALES_ID.tienda1, activo: true
        })
      } else {
        await actualizarEmpresa(empresa, locales)
        avisar('Datos guardados')
      }
      await s.recargar()
    } catch (x) {
      avisar(mensajeError(x), 'error')
    } finally {
      setOcupado(false)
    }
  }

  const formulario = (
    <form className="formulario ancho" onSubmit={ev => void guardar(ev)}>
      {inicial && (
        <>
          <h1>Configuración inicial</h1>
          <p className="sub">Es la primera vez que se usa el sistema. Completa los datos de la empresa; tú quedarás como
            administrador y luego podrás crear las cuentas de encargados y vendedores.</p>
          <h3>Tu nombre</h3>
          <Campo etiqueta="Nombre completo" value={f.admin} onChange={cambio('admin')} error={errores.admin} />
        </>
      )}
      <h3>Empresa (sale en boletas y facturas)</h3>
      <div className="fila">
        <Campo etiqueta="RUC" inputMode="numeric" maxLength={11} value={f.ruc} onChange={cambio('ruc')} error={errores.ruc}
          disabled={!inicial} ayuda={inicial ? null : 'El RUC no se cambia una vez emitidos comprobantes'} />
        <Campo etiqueta="Teléfono (opcional)" value={f.telefono} onChange={cambio('telefono')} />
      </div>
      <Campo etiqueta="Razón social" value={f.razonSocial} onChange={cambio('razonSocial')} error={errores.razonSocial} />
      <Campo etiqueta="Nombre comercial" value={f.nombreComercial} onChange={cambio('nombreComercial')} />
      <Campo etiqueta="Dirección fiscal" value={f.direccion} onChange={cambio('direccion')} error={errores.direccion} />
      <h3>Tiendas y almacenes</h3>
      <div className="fila">
        <Campo etiqueta="Tienda 1 (serie B001 / F001)" value={f.tienda1} onChange={cambio('tienda1')} error={errores.tienda1} />
        <Campo etiqueta="Dirección de la tienda 1" value={f.dirTienda1} onChange={cambio('dirTienda1')} />
      </div>
      <div className="fila">
        <Campo etiqueta="Tienda 2 (serie B002 / F002)" value={f.tienda2} onChange={cambio('tienda2')} error={errores.tienda2} />
        <Campo etiqueta="Dirección de la tienda 2" value={f.dirTienda2} onChange={cambio('dirTienda2')} />
      </div>
      <div className="fila">
        <Campo etiqueta="Almacén 1" value={f.almacen1} onChange={cambio('almacen1')} error={errores.almacen1} />
        <Campo etiqueta="Almacén 2" value={f.almacen2} onChange={cambio('almacen2')} error={errores.almacen2} />
      </div>
      <button className="boton" disabled={ocupado}>{ocupado ? 'Guardando…' : inicial ? 'Empezar' : 'Guardar'}</button>
    </form>
  )
  return inicial ? <div className="pantalla-centro"><div className="tarjeta">{formulario}</div></div> : formulario
}
