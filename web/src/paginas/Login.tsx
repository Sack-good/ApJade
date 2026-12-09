import { createUserWithEmailAndPassword, signInWithEmailAndPassword, signOut } from 'firebase/auth'
import { useState, type FormEvent } from 'react'
import { auth } from '../datos/firebase'
import { Campo } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { Icono } from '../ui/Iconos'

/**
 * Entrada con correo y contraseña. Cada vendedor, encargado y el administrador tienen su cuenta,
 * que crea el administrador desde "Usuarios". "Crear cuenta" solo se usa la primera vez,
 * para la persona que configura la empresa.
 */
export default function Login({ noHabilitado, errorCarga }: { noHabilitado?: string; errorCarga?: string }) {
  const [email, setEmail] = useState('')
  const [clave, setClave] = useState('')
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)

  async function entrar(e: FormEvent, crear = false) {
    e.preventDefault()
    setError('')
    if (!email.includes('@')) return setError('Escribe tu correo')
    if (clave.length < 6) return setError('La contraseña tiene al menos 6 caracteres')
    setOcupado(true)
    try {
      if (crear) await createUserWithEmailAndPassword(auth, email.trim(), clave)
      else await signInWithEmailAndPassword(auth, email.trim(), clave)
    } catch (err) {
      setError(mensajeError(err))
      setOcupado(false)
    }
  }

  if (noHabilitado || errorCarga) {
    return (
      <div className="pantalla-centro login">
        <div className="tarjeta login-caja">
          <h1>No puedes entrar todavía</h1>
          <p>{errorCarga ?? <>La cuenta <strong>{noHabilitado}</strong> aún no está habilitada. Pide al administrador
            que te registre en <em>Usuarios</em> o que active tu cuenta.</>}</p>
          <button className="boton" onClick={() => void signOut(auth)}>Volver</button>
        </div>
      </div>
    )
  }

  return (
    <div className="pantalla-centro login">
      <form className="tarjeta login-caja" onSubmit={e => void entrar(e)}>
        <span className="logo grande"><Icono nombre="producto" tam={44} /></span>
        <h1>Importaciones Jade</h1>
        <p className="sub">Ventas, comprobantes e inventario</p>
        <Campo etiqueta="Correo" type="email" autoComplete="username" value={email} onChange={e => setEmail(e.target.value)} />
        <Campo etiqueta="Contraseña" type="password" autoComplete="current-password" value={clave}
          onChange={e => setClave(e.target.value)} />
        {error && <p className="error" role="alert">{error}</p>}
        <button className="boton" type="submit" disabled={ocupado}>{ocupado ? 'Entrando…' : 'Ingresar'}</button>
        <button className="boton-texto" type="button" disabled={ocupado} onClick={e => void entrar(e, true)}>
          Primera vez: crear la cuenta del administrador
        </button>
      </form>
    </div>
  )
}
