package com.jade.inventario.data

import android.content.Context
import com.jade.inventario.dominio.Empresa
import com.jade.inventario.dominio.Local
import com.jade.inventario.dominio.Usuario

/**
 * Datos de la persona que inició sesión y del local donde está trabajando.
 * Se cargan al entrar (LoginActivity) y se mantienen mientras la app está abierta.
 */
object Sesion {

    enum class Estado { LISTO, SIN_EMPRESA, NO_HABILITADO, SIN_SESION }

    var usuario: Usuario? = null
        private set
    var empresa: Empresa? = null
        private set
    var locales: List<Local> = emptyList()
        private set
    var localActualId: String = ""
        private set

    val localActual: Local? get() = locales.find { it.id == localActualId }
    val tiendas: List<Local> get() = locales.filter { it.vende }
    val activa: Boolean get() = usuario != null && empresa != null && localActual != null

    fun local(id: String): Local? = locales.find { it.id == id }

    /** Carga perfil, empresa y locales del usuario conectado y dice a qué pantalla ir. */
    suspend fun cargar(context: Context): Estado {
        val uid = Repositorio.auth.currentUser?.uid ?: return Estado.SIN_SESION
        if (!Repositorio.existeEmpresa()) return Estado.SIN_EMPRESA
        val perfil = Repositorio.obtenerUsuario(uid)
        if (perfil == null || !perfil.activo) return Estado.NO_HABILITADO
        usuario = perfil
        empresa = Repositorio.obtenerEmpresa()
        locales = Repositorio.obtenerLocales()
        val guardado = prefs(context).getString(CLAVE_LOCAL, null)
        localActualId = when {
            // El vendedor trabaja siempre en su tienda; encargados y admin pueden cambiar de local.
            perfil.rol.puedeAutorizar && guardado != null && local(guardado) != null -> guardado
            local(perfil.localId) != null -> perfil.localId
            else -> locales.firstOrNull()?.id.orEmpty()
        }
        return Estado.LISTO
    }

    suspend fun recargarEmpresa() {
        empresa = Repositorio.obtenerEmpresa()
        locales = Repositorio.obtenerLocales()
    }

    fun cambiarLocal(context: Context, id: String) {
        localActualId = id
        prefs(context).edit().putString(CLAVE_LOCAL, id).apply()
    }

    fun cerrar() {
        Repositorio.auth.signOut()
        usuario = null
        empresa = null
        locales = emptyList()
        localActualId = ""
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("sesion", Context.MODE_PRIVATE)

    private const val CLAVE_LOCAL = "local_actual"
}
