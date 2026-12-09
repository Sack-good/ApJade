import { deleteApp, getApps, initializeApp, type FirebaseOptions } from 'firebase/app'
import { connectAuthEmulator, getAuth, type Auth } from 'firebase/auth'
import {
  connectFirestoreEmulator, initializeFirestore, persistentLocalCache, persistentMultipleTabManager
} from 'firebase/firestore'

/**
 * Configuración de Firebase. Los valores salen de la consola de Firebase
 * (Configuración del proyecto > Tus apps > App web) y se ponen en el archivo .env.local
 * (ver .env.example). No son secretos: la seguridad la dan las reglas de Firestore.
 */
const env = import.meta.env
export const usaEmulador = env.MODE === 'emulador'

const config: FirebaseOptions = usaEmulador
  ? { apiKey: 'demo', authDomain: 'demo-jade.firebaseapp.com', projectId: 'demo-jade', appId: 'demo' }
  : {
      apiKey: env.VITE_FIREBASE_API_KEY,
      authDomain: env.VITE_FIREBASE_AUTH_DOMAIN,
      projectId: env.VITE_FIREBASE_PROJECT_ID,
      storageBucket: env.VITE_FIREBASE_STORAGE_BUCKET,
      messagingSenderId: env.VITE_FIREBASE_MESSAGING_SENDER_ID,
      appId: env.VITE_FIREBASE_APP_ID
    }

export const configurado = Boolean(config.apiKey && config.projectId)

export const app = initializeApp(configurado ? config : { apiKey: 'falta', projectId: 'falta', appId: 'falta' })
export const auth = getAuth(app)
// Caché local: la app abre rápido y muestra datos aunque la conexión sea lenta.
export const db = initializeFirestore(app, {
  localCache: usaEmulador ? undefined : persistentLocalCache({ tabManager: persistentMultipleTabManager() })
})

if (usaEmulador) {
  const host = location.hostname
  connectAuthEmulator(auth, `http://${host}:9099`, { disableWarnings: true })
  connectFirestoreEmulator(db, host, 8080)
}

/**
 * Segunda instancia de Firebase para crear cuentas o verificar la contraseña de un encargado
 * sin cerrar la sesión de quien está usando la app.
 */
export async function conAuthSecundaria<T>(accion: (a: Auth) => Promise<T>): Promise<T> {
  const nombre = 'secundaria-' + Date.now()
  const aux = initializeApp(app.options, nombre)
  const authAux = getAuth(aux)
  if (usaEmulador) connectAuthEmulator(authAux, `http://${location.hostname}:9099`, { disableWarnings: true })
  try {
    return await accion(authAux)
  } finally {
    await authAux.signOut().catch(() => {})
    await deleteApp(aux).catch(() => {})
  }
}

export const appsAbiertas = () => getApps().length
