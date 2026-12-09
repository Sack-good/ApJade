import { useState } from 'react'
import { actualizarUsuario, crearUsuario, observarUsuarios } from '../datos/repositorio'
import { ROLES, type Rol, type Usuario } from '../dominio/modelos'
import { useListo } from '../sesion'
import { avisar } from '../ui/Aviso'
import { Campo, Cargando, Modal, Pildora, Selector } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { useEnVivo } from '../ui/hooks'
import { Icono } from '../ui/Iconos'

/**
 * Cuentas de la empresa (solo administrador). Encargados: gestionan productos e inventario.
 * Vendedores: venden en su tienda. Una cuenta desactivada ya no puede entrar.
 */
export default function Usuarios() {
  const { usuario: yo, locales } = useListo()
  const [usuarios, cargando] = useEnVivo<Usuario[]>(observarUsuarios, [])
  const [editando, setEditando] = useState<Usuario | 'nuevo' | null>(null)
  const nombreLocal = (id: string) => locales.find(l => l.id === id)?.nombre ?? '—'
  return (
    <div>
      <div className="acciones">
        <p className="ayuda">Administrador: todo, incluidos usuarios y datos de la empresa. Encargado: productos, precios, entradas, salidas, traslados e historial en todos los locales. Vendedor: vende, emite comprobantes y registra cambios solo en su tienda; ve precios y existencias sin poder modificarlos.</p>
        <button className="boton" onClick={() => setEditando('nuevo')}><Icono nombre="mas" /> Agregar usuario</button>
      </div>
      {cargando ? <Cargando /> : (
        <div className="tabla-envoltura">
          <table className="tabla">
            <thead><tr><th>Nombre</th><th>Rol</th><th>Local</th><th>Estado</th></tr></thead>
            <tbody>
              {usuarios.map(u => (
                <tr key={u.uid} className="clicable" onClick={() => u.uid !== yo.uid && setEditando(u)}>
                  <td><strong>{u.nombre}</strong><small>{u.email}</small></td>
                  <td>{ROLES[u.rol]}</td>
                  <td>{nombreLocal(u.localId)}</td>
                  <td>{u.activo ? <Pildora tono="jade">Activo</Pildora> : <Pildora tono="rosa">Desactivado</Pildora>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {editando && <FormUsuario usuario={editando === 'nuevo' ? null : editando} alCerrar={() => setEditando(null)} />}
    </div>
  )
}

function FormUsuario({ usuario, alCerrar }: { usuario: Usuario | null; alCerrar: () => void }) {
  const { locales } = useListo()
  const [f, setF] = useState({
    nombre: usuario?.nombre ?? '', email: usuario?.email ?? '', clave: '', rol: (usuario?.rol ?? 'VENDEDOR') as Rol,
    localId: usuario?.localId ?? locales[0]?.id ?? '', activo: usuario?.activo ?? true
  })
  const [err, setErr] = useState<Record<string, string>>({})
  const [ocupado, setOcupado] = useState(false)

  async function guardar() {
    const e: Record<string, string> = {}
    if (!f.nombre.trim()) e.nombre = 'Obligatorio'
    if (!usuario && !f.email.includes('@')) e.email = 'Correo no válido'
    if (!usuario && f.clave.length < 6) e.clave = 'Mínimo 6 caracteres'
    setErr(e)
    if (Object.keys(e).length) return
    setOcupado(true)
    try {
      if (usuario) await actualizarUsuario({ ...usuario, nombre: f.nombre.trim(), rol: f.rol, localId: f.localId, activo: f.activo })
      else await crearUsuario({ nombre: f.nombre.trim(), email: f.email.trim().toLowerCase(), rol: f.rol, localId: f.localId }, f.clave)
      avisar(usuario ? 'Usuario actualizado' : `Cuenta creada. Comparte el correo y la contraseña con ${f.nombre.trim()}`)
      alCerrar()
    } catch (x) {
      avisar(mensajeError(x), 'error')
    } finally {
      setOcupado(false)
    }
  }

  return (
    <Modal titulo={usuario ? 'Editar usuario' : 'Agregar usuario'} alCerrar={alCerrar} pie={<>
      <button className="boton-texto" onClick={alCerrar}>Cancelar</button>
      <button className="boton" disabled={ocupado} onClick={() => void guardar()}>{ocupado ? 'Guardando…' : 'Guardar'}</button>
    </>}>
      <Campo etiqueta="Nombre completo" value={f.nombre} onChange={e => setF({ ...f, nombre: e.target.value })} error={err.nombre} />
      <Campo etiqueta="Correo" type="email" value={f.email} disabled={!!usuario} onChange={e => setF({ ...f, email: e.target.value })} error={err.email} />
      {!usuario && <Campo etiqueta="Contraseña inicial" value={f.clave} onChange={e => setF({ ...f, clave: e.target.value })} error={err.clave}
        ayuda="Mínimo 6 caracteres. La persona entra con este correo y contraseña." />}
      <div className="fila">
        <Selector etiqueta="Rol" value={f.rol} onChange={e => setF({ ...f, rol: e.target.value as Rol })}
          opciones={(Object.keys(ROLES) as Rol[]).map(r => ({ valor: r, texto: ROLES[r] }))} />
        <Selector etiqueta="Local de trabajo" value={f.localId} onChange={e => setF({ ...f, localId: e.target.value })}
          opciones={locales.map(l => ({ valor: l.id, texto: l.nombre }))} />
      </div>
      {usuario && (
        <label className="interruptor">
          <input type="checkbox" checked={f.activo} onChange={e => setF({ ...f, activo: e.target.checked })} /> Cuenta activa
        </label>
      )}
    </Modal>
  )
}
