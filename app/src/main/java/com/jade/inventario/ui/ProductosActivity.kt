package com.jade.inventario.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.jade.inventario.databinding.ActivityProductosBinding

/** Lista de productos registrados; desde aquí se registran nuevos o se editan. */
class ProductosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProductosBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProductosBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configurarToolbar(binding.toolbar)

        val adapter = ProductoAdapter { producto ->
            startActivity(ProductoFormActivity.intent(this, producto.id))
        }
        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        binding.fabAgregar.setOnClickListener {
            startActivity(ProductoFormActivity.intent(this))
        }

        observar(dao.observarProductos()) { productos ->
            adapter.submitList(productos)
            binding.txtVacio.visibility = if (productos.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}
