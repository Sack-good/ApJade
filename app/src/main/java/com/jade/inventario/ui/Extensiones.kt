package com.jade.inventario.ui

import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.jade.inventario.data.InventarioDao
import com.jade.inventario.data.JadeDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

val AppCompatActivity.dao: InventarioDao get() = JadeDatabase.get(this).inventarioDao()

/** Observa un Flow de Room mientras la pantalla está visible. */
fun <T> AppCompatActivity.observar(flow: Flow<T>, accion: (T) -> Unit) {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect { accion(it) }
        }
    }
}

/** Barra superior con flecha para volver atrás. */
fun AppCompatActivity.configurarToolbar(toolbar: MaterialToolbar) {
    toolbar.setNavigationOnClickListener { finish() }
}

fun MaterialAutoCompleteTextView.opciones(items: List<String>) {
    setAdapter(ArrayAdapter(context, android.R.layout.simple_list_item_1, items))
}

fun TextInputEditText.texto(): String = text?.toString()?.trim().orEmpty()
fun MaterialAutoCompleteTextView.texto(): String = text?.toString()?.trim().orEmpty()
