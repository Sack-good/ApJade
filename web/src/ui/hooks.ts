import { useEffect, useState } from 'react'
import { mensajeError } from './errores'
import { avisar } from './Aviso'

type Suscribir<T> = (cb: (v: T) => void, err: (e: Error) => void) => () => void

/** Datos en tiempo real de Firestore: se actualizan solos cuando otro vendedor registra algo. */
export function useEnVivo<T>(suscribir: Suscribir<T>, inicial: T, deps: unknown[] = []): [T, boolean] {
  const [valor, setValor] = useState<T>(inicial)
  const [cargando, setCargando] = useState(true)
  useEffect(() => {
    setCargando(true)
    return suscribir(v => { setValor(v); setCargando(false) }, e => { setCargando(false); avisar(mensajeError(e), 'error') })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps)
  return [valor, cargando]
}

export const inicioDelDia = () => { const d = new Date(); d.setHours(0, 0, 0, 0); return d }
