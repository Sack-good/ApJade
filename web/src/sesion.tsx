import { onAuthStateChanged, signOut, type User } from 'firebase/auth'
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { auth } from './datos/firebase'
import { obtenerEmpresa, obtenerLocales, obtenerUsuario } from './datos/repositorio'
import type { Empresa, Local, Usuario } from './dominio/modelos'
import { puedeAutorizar } from './dominio/modelos'
import { mensajeError } from './ui/errores'

/**
 * Sesión: quién entró, sus datos de empresa y en qué local trabaja.
 * - SIN_SESION: muestra el login.
 * - SIN_EMPRESA: primera vez, se configura la empresa y quien la configura queda como administrador.
 * - NO_HABILITADO: la cuenta existe pero el administrador aún no la registró o la desactivó.
 */
export type Estado = 'CARGANDO' | 'SIN_SESION' | 'SIN_EMPRESA' | 'NO_HABILITADO' | 'LISTO' | 'ERROR'

interface ValorSesion {
  estado: Estado
  error: string
  cuenta: User | null
  usuario: Usuario | null
  empresa: Empresa | null
  locales: Local[]
  local: Local | null
  cambiarLocal: (id: string) => void
  recargar: () => Promise<void>
  salir: () => Promise<void>
}

const Contexto = createContext<ValorSesion | null>(null)
const CLAVE_LOCAL = 'jade.local'

export function ProveedorSesion({ children }: { children: ReactNode }) {
  const [cuenta, setCuenta] = useState<User | null>(null)
  const [estado, setEstado] = useState<Estado>('CARGANDO')
  const [error, setError] = useState('')
  const [usuario, setUsuario] = useState<Usuario | null>(null)
  const [empresa, setEmpresa] = useState<Empresa | null>(null)
  const [locales, setLocales] = useState<Local[]>([])
  const [localId, setLocalId] = useState('')

  const cargar = useCallback(async (c: User | null) => {
    setCuenta(c)
    if (!c) { setEstado('SIN_SESION'); setUsuario(null); return }
    setEstado('CARGANDO')
    try {
      const emp = await obtenerEmpresa()
      if (!emp) { setEstado('SIN_EMPRESA'); return }
      const perfil = await obtenerUsuario(c.uid)
      if (!perfil || !perfil.activo) { setEstado('NO_HABILITADO'); return }
      const locs = await obtenerLocales()
      const guardado = localStorage.getItem(CLAVE_LOCAL)
      // El vendedor trabaja en su tienda; encargados y administrador pueden cambiar de local.
      const elegido = puedeAutorizar(perfil.rol) && guardado && locs.some(l => l.id === guardado) ? guardado
        : locs.some(l => l.id === perfil.localId) ? perfil.localId : (locs[0]?.id ?? '')
      setEmpresa(emp); setUsuario(perfil); setLocales(locs); setLocalId(elegido)
      setEstado('LISTO')
    } catch (e) {
      setError(mensajeError(e)); setEstado('ERROR')
    }
  }, [])

  useEffect(() => onAuthStateChanged(auth, c => { void cargar(c) }), [cargar])

  const valor = useMemo<ValorSesion>(() => ({
    estado, error, cuenta, usuario, empresa, locales,
    local: locales.find(l => l.id === localId) ?? null,
    cambiarLocal: id => { setLocalId(id); localStorage.setItem(CLAVE_LOCAL, id) },
    recargar: () => cargar(auth.currentUser),
    salir: async () => { await signOut(auth) }
  }), [estado, error, cuenta, usuario, empresa, locales, localId, cargar])

  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>
}

export function useSesion(): ValorSesion {
  const v = useContext(Contexto)
  if (!v) throw new Error('useSesion fuera del proveedor')
  return v
}

/** Para las páginas internas: la sesión ya está lista (el enrutador lo garantiza). */
export function useListo() {
  const s = useSesion()
  return { ...s, usuario: s.usuario!, empresa: s.empresa!, local: s.local! }
}
