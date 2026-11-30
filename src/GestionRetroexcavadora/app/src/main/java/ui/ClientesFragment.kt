package cl.retroexcavadora.gestion.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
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

        observarClientes()

        binding.btnGuardarCliente.setOnClickListener {
            val nombre = binding.etNombreCliente.text?.toString()?.trim().orEmpty()
            val rut = binding.etRutCliente.text?.toString()?.trim().orEmpty()
            val telefono = binding.etTelefonoCliente.text?.toString()?.trim().orEmpty()
            val faenaHabitual = binding.etDireccionCliente.text?.toString()?.trim().orEmpty()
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
                        faenaHabitual = faenaHabitual,
                        tarifaHoraDefault = tarifaHora,
                        activo = true
                    )
                    dao.insertarCliente(nuevoCliente)
                    Toast.makeText(requireContext(), "Cliente guardado", Toast.LENGTH_SHORT).show()

                    binding.etNombreCliente.text?.clear()
                    binding.etRutCliente.text?.clear()
                    binding.etTelefonoCliente.text?.clear()
                    binding.etDireccionCliente.text?.clear()
                    binding.etCorreoCliente.text?.clear()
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
                        it.faenaHabitual.contains(filtro, ignoreCase = true)
            }
        }

        if (filtrados.isEmpty()) {
            binding.tvListaClientes.text = "No hay clientes que coincidan."
        } else {
            binding.tvListaClientes.text = filtrados.joinToString("\n\n") { c ->
                "• ${c.nombre}\n  RUT: ${c.rut}" +
                        (if (c.telefono.isNotBlank()) " | Tel: ${c.telefono}" else "") +
                        (if (c.faenaHabitual.isNotBlank()) "\n  Faena: ${c.faenaHabitual}" else "") +
                        "\n  Tarifa base: $${c.tarifaHoraDefault.toInt()}/hr"
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        observacionJob?.cancel()
        _binding = null
    }
}