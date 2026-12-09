import { FirebaseError } from 'firebase/app'
import { ReglaNegocio } from '../dominio/reglas'

/** Traduce los errores de Firebase y de las reglas del negocio a un mensaje claro. */
export function mensajeError(e: unknown): string {
  if (e instanceof ReglaNegocio) return e.message
  if (e instanceof FirebaseError) {
    switch (e.code) {
      case 'auth/invalid-credential':
      case 'auth/wrong-password':
      case 'auth/user-not-found':
      case 'auth/invalid-login-credentials': return 'Correo o contraseña incorrectos'
      case 'auth/email-already-in-use': return 'Ya existe una cuenta con ese correo'
      case 'auth/weak-password': return 'La contraseña debe tener al menos 6 caracteres'
      case 'auth/invalid-email': return 'El correo no es válido'
      case 'auth/too-many-requests': return 'Demasiados intentos. Espera unos minutos'
      case 'auth/network-request-failed':
      case 'unavailable': return 'Sin conexión a internet'
      case 'permission-denied': return 'Tu usuario no tiene permiso para esta operación'
      case 'failed-precondition': return 'Se necesita internet para esta operación'
    }
    return e.message
  }
  return e instanceof Error ? e.message : String(e)
}
