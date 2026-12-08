package com.jade.inventario.ui

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.jade.inventario.R
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Sesion
import com.jade.inventario.databinding.ActivityLoginBinding
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Entrada al sistema con correo y contraseña (Firebase Authentication).
 * Cada vendedor, encargado y el administrador tienen su propia cuenta.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnIngresar.setOnClickListener { entrar(crearCuenta = false) }
        binding.btnCrearCuenta.setOnClickListener { entrar(crearCuenta = true) }

        if (Repositorio.auth.currentUser != null) continuar()
    }

    private fun entrar(crearCuenta: Boolean) {
        binding.tilEmail.error = null
        binding.tilClave.error = null
        val email = binding.edtEmail.texto()
        val clave = binding.edtClave.text?.toString().orEmpty()
        var ok = true
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { binding.tilEmail.error = getString(R.string.error_correo); ok = false }
        if (clave.length < 6) { binding.tilClave.error = getString(R.string.error_clave); ok = false }
        if (!ok) return

        cargando(true)
        lifecycleScope.launch {
            try {
                if (crearCuenta) Repositorio.auth.createUserWithEmailAndPassword(email, clave).await()
                else Repositorio.auth.signInWithEmailAndPassword(email, clave).await()
                continuar()
            } catch (e: Exception) {
                cargando(false)
                binding.txtEstado.text = mensajeError(e)
            }
        }
    }

    /** Ya hay sesión: carga el perfil y decide a qué pantalla ir. */
    private fun continuar() {
        cargando(true)
        lifecycleScope.launch {
            try {
                when (Sesion.cargar(this@LoginActivity)) {
                    Sesion.Estado.LISTO -> {
                        startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                        finish()
                    }
                    Sesion.Estado.SIN_EMPRESA -> {
                        startActivity(EmpresaActivity.intent(this@LoginActivity, configuracionInicial = true))
                        finish()
                    }
                    Sesion.Estado.NO_HABILITADO -> {
                        val correo = Repositorio.auth.currentUser?.email.orEmpty()
                        Sesion.cerrar()
                        cargando(false)
                        binding.txtEstado.text = getString(R.string.cuenta_no_habilitada, correo)
                    }
                    Sesion.Estado.SIN_SESION -> cargando(false)
                }
            } catch (e: Exception) {
                cargando(false)
                binding.txtEstado.text = mensajeError(e)
            }
        }
    }

    private fun cargando(si: Boolean) {
        binding.progreso.visibility = if (si) View.VISIBLE else View.GONE
        binding.formulario.visibility = if (si) View.INVISIBLE else View.VISIBLE
        if (si) binding.txtEstado.text = ""
    }
}
