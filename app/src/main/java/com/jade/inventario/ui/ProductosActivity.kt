package com.jade.inventario.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.jade.inventario.data.Repositorio
import com.jade.inventario.databinding.ActivityProductosBinding

/** Lista de productos registrados; desde aquí se registran nuevos o se editan. */
class ProductosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProductosBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProductosBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        binding.toolbar.subtitle = localActual.nombre

        val adapter = ProductoAdapter(localActual.id) { producto ->
            startActivity(ProductoFormActivity.intent(this, producto.id))
        }
        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        // Solo encargados y administrador registran o editan productos y precios.
        binding.fabAgregar.visibility = if (usuarioActual.rol.puedeAutorizar) View.VISIBLE else View.GONE
        binding.fabAgregar.setOnClickListener {
            startActivity(ProductoFormActivity.intent(this))
        }

        observar(Repositorio.observarProductos()) { productos ->
            adapter.submitList(productos)
            binding.txtVacio.visibility = if (productos.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}
