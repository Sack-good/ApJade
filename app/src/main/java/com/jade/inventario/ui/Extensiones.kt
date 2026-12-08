package com.jade.inventario.ui

import android.content.Intent
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.jade.inventario.data.Sesion
import com.jade.inventario.dominio.Local
import com.jade.inventario.dominio.ReglaNegocioException
import com.jade.inventario.dominio.Usuario
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Observa un Flow (por ejemplo, de Firestore) mientras la pantalla está visible. */
fun <T> AppCompatActivity.observar(flow: Flow<T>, accion: (T) -> Unit) {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.catch { e -> aviso(mensajeError(e)) }.collect { accion(it) }
        }
    }
}

/**
 * Si la app se reinició y perdió la sesión, vuelve a la pantalla de entrada.
 * Uso: `if (!asegurarSesion()) return` al inicio de onCreate.
 */
fun AppCompatActivity.asegurarSesion(): Boolean {
    if (Sesion.activa) return true
    startActivity(Intent(this, LoginActivity::class.java).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    ))
    finish()
    return false
}

val usuarioActual: Usuario get() = Sesion.usuario!!
val localActual: Local get() = Sesion.localActual!!

/** Barra superior con flecha para volver atrás. */
fun AppCompatActivity.configurarToolbar(toolbar: MaterialToolbar) {
    toolbar.setNavigationOnClickListener { finish() }
}

fun AppCompatActivity.aviso(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_LONG).show()

/** Traduce los errores de Firebase y de las reglas del negocio a un mensaje claro. */
fun mensajeError(e: Throwable): String {
    var causa: Throwable? = e
    while (causa != null) {
        if (causa is ReglaNegocioException) return causa.message.orEmpty()
        causa = causa.cause
    }
    return when (e) {
        is FirebaseNetworkException -> "Sin conexión a internet"
        is FirebaseAuthInvalidUserException -> "No existe una cuenta con ese correo o está deshabilitada"
        is FirebaseAuthInvalidCredentialsException -> "Correo o contraseña incorrectos"
        is FirebaseAuthUserCollisionException -> "Ya existe una cuenta con ese correo"
        is FirebaseAuthWeakPasswordException -> "La contraseña debe tener al menos 6 caracteres"
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE -> "Se necesita internet para esta operación"
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Tu usuario no tiene permiso para esta operación"
            else -> e.message ?: "Error de la base de datos"
        }
        else -> e.message ?: "Ocurrió un error"
    }
}

fun MaterialAutoCompleteTextView.opciones(items: List<String>) {
    setAdapter(ArrayAdapter(context, android.R.layout.simple_list_item_1, items))
}

/** Llama a [accion] con el texto de la opción elegida (funciona aunque la lista esté filtrada). */
fun MaterialAutoCompleteTextView.alElegir(accion: (String) -> Unit) {
    setOnItemClickListener { parent, _, posicion, _ -> accion(parent.getItemAtPosition(posicion).toString()) }
}

fun TextInputEditText.texto(): String = text?.toString()?.trim().orEmpty()
fun MaterialAutoCompleteTextView.texto(): String = text?.toString()?.trim().orEmpty()
