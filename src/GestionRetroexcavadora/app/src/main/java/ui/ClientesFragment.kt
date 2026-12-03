package cl.retroexcavadora.gestion.ui

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import cl.retroexcavadora.gestion.R
import cl.retroexcavadora.gestion.data.ClienteEntity
import cl.retroexcavadora.gestion.data.TmgDao
import cl.retroexcavadora.gestion.data.TmgDatabase
import cl.retroexcavadora.gestion.databinding.FragmentClientesBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ClientesFragment : Fragment() {

    private var _binding: FragmentClientesBinding? = null
    private val binding get() = _binding!!

    private lateinit var dao: TmgDao
    private var observacionJob: Job? = null
    private var todosLosClientes: List<ClienteEntity> = emptyList()
    private var contenedorTarjetas: LinearLayout? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentClientesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dao = TmgDatabase.getInstance(requireContext()).tmgDao()

        val tipos = listOf("Empresa", "Particular")
        binding.spTipoCliente.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            tipos
        )

        prepararContenedorTarjetas()
        observarClientes()

        binding.btnGuardarCliente.setOnClickListener {
            val nombre = binding.etNombreCliente.text?.toString()?.trim().orEmpty()
            val rut = binding.etRutCliente.text?.toString()?.trim().orEmpty()
            val telefono = binding.etTelefonoCliente.text?.toString()?.trim().orEmpty()
            val direccion = binding.etDireccionCliente.text?.toString()?.trim().orEmpty()
            val giro = binding.etGiroCliente.text?.toString()?.trim().orEmpty()
            val tarifaTexto = binding.etCorreoCliente.text?.toString()?.trim().orEmpty()
            val tarifaHora = tarifaTexto.toDoubleOrNull() ?: 35000.0

            if (nombre.isEmpty() || rut.isEmpty()) {
                Toast.makeText(requireContext(), "Completa Nombre y RUT", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val nuevoCliente = ClienteEntity(
                        nombre = nombre,
                        rut = rut,
                        telefono = telefono,
                        giro = giro,
                        direccion = direccion,
                        faenaHabitual = "",
                        tarifaHoraDefault = tarifaHora,
                        activo = true
                    )
                    dao.insertarCliente(nuevoCliente)
                    Toast.makeText(requireContext(), "Cliente guardado", Toast.LENGTH_SHORT).show()
                    limpiarFormulario()
                } catch (_: Exception) {
                    Toast.makeText(
                        requireContext(),
                        "No se pudo guardar el cliente",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        binding.etBuscarCliente.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderizarClientes(s?.toString()?.trim().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun prepararContenedorTarjetas() {
        val parent = binding.tvListaClientes.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(binding.tvListaClientes)
        val listaLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        parent.addView(listaLayout, index)
        contenedorTarjetas = listaLayout
    }

    private fun limpiarFormulario() {
        binding.etNombreCliente.text?.clear()
        binding.etRutCliente.text?.clear()
        binding.etTelefonoCliente.text?.clear()
        binding.etDireccionCliente.text?.clear()
        binding.etGiroCliente.text?.clear()
        binding.etCorreoCliente.text?.clear()
    }

    private fun observarClientes() {
        observacionJob?.cancel()
        observacionJob = viewLifecycleOwner.lifecycleScope.launch {
            dao.observarClientesActivos().collectLatest { lista ->
                todosLosClientes = lista
                renderizarClientes(binding.etBuscarCliente.text?.toString()?.trim().orEmpty())
            }
        }
    }

    private fun renderizarClientes(filtro: String) {
        val filtrados = if (filtro.isEmpty()) {
            todosLosClientes
        } else {
            todosLosClientes.filter {
                it.nombre.contains(filtro, ignoreCase = true) ||
                        it.rut.contains(filtro, ignoreCase = true) ||
                        it.giro.contains(filtro, ignoreCase = true) ||
                        it.direccion.contains(filtro, ignoreCase = true)
            }
        }

        val listaLayout = contenedorTarjetas
        if (listaLayout == null) {
            binding.tvListaClientes.visibility = View.VISIBLE
            binding.tvListaClientes.text = if (filtrados.isEmpty()) {
                "No hay clientes que coincidan."
            } else {
                filtrados.joinToString("\n\n") { "${it.nombre} (${it.rut})" }
            }
            return
        }

        listaLayout.removeAllViews()

        if (filtrados.isEmpty()) {
            binding.tvListaClientes.visibility = View.VISIBLE
            binding.tvListaClientes.text = "No hay clientes que coincidan."
            return
        }

        binding.tvListaClientes.visibility = View.GONE

        for (cliente in filtrados) {
            listaLayout.addView(crearTarjetaCliente(cliente))
        }
    }

    private fun crearTarjetaCliente(cliente: ClienteEntity): View {
        val ctx = requireContext()
        val pad = (14 * resources.displayMetrics.density).toInt()
        val margin = (8 * resources.displayMetrics.density).toInt()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.tmg_surface_white))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = margin
            }
        }

        val tvNombre = TextView(ctx).apply {
            text = cliente.nombre
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.tmg_text_dark))
        }

        val detalle = buildString {
            append("RUT: ${cliente.rut}")
            if (cliente.telefono.isNotBlank()) append(" • Tel: ${cliente.telefono}")
            if (cliente.giro.isNotBlank()) append("\nGiro: ${cliente.giro}")
            if (cliente.direccion.isNotBlank()) append("\nDirección: ${cliente.direccion}")
            append("\nTarifa base: $${cliente.tarifaHoraDefault.toInt()}/hr")
        }

        val tvDetalle = TextView(ctx).apply {
            text = detalle
            textSize = 13f
            setTextColor(ContextCompat.getColor(ctx, R.color.tmg_text_muted))
            setPadding(0, margin / 2, 0, margin)
        }

        val filaBotones = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnEditar = Button(ctx).apply {
            text = "Editar"
            transformationMethod = null
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.tmg_btn_dark))
            setTextColor(ContextCompat.getColor(ctx, R.color.tmg_text_white))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = margin / 2
            }
            setOnClickListener { mostrarDialogoEditar(cliente) }
        }

        val btnEliminar = Button(ctx).apply {
            text = "Eliminar"
            transformationMethod = null
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.tmg_amber))
            setTextColor(ContextCompat.getColor(ctx, R.color.tmg_text_white))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = margin / 2
            }
            setOnClickListener { confirmarEliminarCliente(cliente) }
        }

        filaBotones.addView(btnEditar)
        filaBotones.addView(btnEliminar)

        card.addView(tvNombre)
        card.addView(tvDetalle)
        card.addView(filaBotones)

        return card
    }

    private fun mostrarDialogoEditar(cliente: ClienteEntity) {
        val ctx = requireContext()
        val pad = (16 * resources.displayMetrics.density).toInt()

        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val etNombre = EditText(ctx).apply {
            hint = "Nombre o razón social"
            setText(cliente.nombre)
        }
        val etRut = EditText(ctx).apply {
            hint = "RUT"
            setText(cliente.rut)
        }
        val etTelefono = EditText(ctx).apply {
            hint = "Teléfono"
            setText(cliente.telefono)
        }
        val etGiro = EditText(ctx).apply {
            hint = "Giro"
            setText(cliente.giro)
        }
        val etDireccion = EditText(ctx).apply {
            hint = "Dirección"
            setText(cliente.direccion)
        }
        val etTarifa = EditText(ctx).apply {
            hint = "Tarifa por hora (CLP)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(cliente.tarifaHoraDefault.toInt().toString())
        }

        layout.addView(etNombre)
        layout.addView(etRut)
        layout.addView(etTelefono)
        layout.addView(etGiro)
        layout.addView(etDireccion)
        layout.addView(etTarifa)

        AlertDialog.Builder(ctx)
            .setTitle("Editar cliente")
            .setView(layout)
            .setPositiveButton("Guardar cambios") { _, _ ->
                val nuevoNombre = etNombre.text.toString().trim()
                val nuevoRut = etRut.text.toString().trim()
                if (nuevoNombre.isEmpty() || nuevoRut.isEmpty()) {
                    Toast.makeText(ctx, "Nombre y RUT son obligatorios", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val nuevaTarifa = etTarifa.text.toString().trim().toDoubleOrNull() ?: cliente.tarifaHoraDefault
                val actualizado = cliente.copy(
                    nombre = nuevoNombre,
                    rut = nuevoRut,
                    telefono = etTelefono.text.toString().trim(),
                    giro = etGiro.text.toString().trim(),
                    direccion = etDireccion.text.toString().trim(),
                    faenaHabitual = "",
                    tarifaHoraDefault = nuevaTarifa
                )
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        dao.actualizarCliente(actualizado)
                        Toast.makeText(ctx, "Cliente actualizado", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(ctx, "No se pudo actualizar", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmarEliminarCliente(cliente: ClienteEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle("Eliminar cliente")
            .setMessage("¿Seguro que deseas eliminar a \"${cliente.nombre}\"?")
            .setPositiveButton("Eliminar") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val reportesAsociados = dao.contarReportesDeCliente(cliente.id)
                        if (reportesAsociados > 0) {
                            Toast.makeText(
                                requireContext(),
                                "Tiene $reportesAsociados reporte(s) asociado(s); no se puede borrar directo",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            dao.eliminarCliente(cliente)
                            Toast.makeText(requireContext(), "Cliente eliminado", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {
                        Toast.makeText(
                            requireContext(),
                            "Error al eliminar cliente",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        observacionJob?.cancel()
        contenedorTarjetas = null
        _binding = null
    }
}