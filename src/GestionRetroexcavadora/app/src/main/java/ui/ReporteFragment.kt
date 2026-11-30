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
import cl.retroexcavadora.gestion.R
import cl.retroexcavadora.gestion.data.ClienteEntity
import cl.retroexcavadora.gestion.data.ReporteConCliente
import cl.retroexcavadora.gestion.data.ReporteDiarioEntity
import cl.retroexcavadora.gestion.data.TmgDao
import cl.retroexcavadora.gestion.data.TmgDatabase
import cl.retroexcavadora.gestion.data.TipoDocumento
import cl.retroexcavadora.gestion.databinding.FragmentReporteBinding
import cl.retroexcavadora.gestion.pdf.FormatoCl
import cl.retroexcavadora.gestion.pdf.PdfComprobanteGenerator
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

class ReporteFragment : Fragment() {

    private var _binding: FragmentReporteBinding? = null
    private val binding get() = _binding!!

    private lateinit var dao: TmgDao
    private lateinit var pdfGenerator: PdfComprobanteGenerator

    private var listaClientes: List<ClienteEntity> = emptyList()
    private var clienteSeleccionado: ClienteEntity? = null
    private var fechaSeleccionadaMillis: Long = inicioDiaLocal(System.currentTimeMillis())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReporteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dao = TmgDatabase.getInstance(requireContext()).tmgDao()
        pdfGenerator = PdfComprobanteGenerator(requireContext())

        binding.etFechaReporte.setText(FormatoCl.fecha(fechaSeleccionadaMillis))
        recalcularSubtotal()

        configurarSelectorFecha()
        observarClientes()
        configurarCalculoSubtotal()
        configurarGuardado()
    }

    private fun inicioDiaLocal(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun finDiaLocal(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    private fun configurarSelectorFecha() {
        val abrirCalendario = {
            val picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText("Seleccionar fecha del reporte")
                .setSelection(fechaSeleccionadaMillis)
                .build()

            picker.addOnPositiveButtonClickListener { selection ->
                fechaSeleccionadaMillis = inicioDiaLocal(selection)
                binding.etFechaReporte.setText(FormatoCl.fecha(fechaSeleccionadaMillis))
            }

            picker.show(parentFragmentManager, "fecha_reporte_picker")
        }

        binding.etFechaReporte.setOnClickListener { abrirCalendario() }
        binding.tilFechaReporte.setEndIconOnClickListener { abrirCalendario() }
    }

    private fun observarClientes() {
        viewLifecycleOwner.lifecycleScope.launch {
            dao.observarClientesActivos().collect { clientes ->
                if (!isAdded || _binding == null) return@collect
                listaClientes = clientes

                val etiquetas = clientes.map { "${it.nombre} (${it.rut})" }
                val adapter = ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_dropdown_item_1line,
                    etiquetas
                )
                binding.actvCliente.setAdapter(adapter)

                clienteSeleccionado = clientes.firstOrNull { it.id == clienteSeleccionado?.id }

                binding.actvCliente.setOnItemClickListener { _, _, position, _ ->
                    if (position in listaClientes.indices) {
                        val seleccionado = listaClientes[position]
                        clienteSeleccionado = seleccionado
                        if (binding.etValorHora.text?.toString()?.trim().isNullOrEmpty() && seleccionado.tarifaHoraDefault > 0.0) {
                            binding.etValorHora.setText(seleccionado.tarifaHoraDefault.toInt().toString())
                        }
                    }
                }
            }
        }
    }

    private fun configurarCalculoSubtotal() {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                recalcularSubtotal()
            }
            override fun afterTextChanged(s: Editable?) {}
        }

        binding.etHoras.addTextChangedListener(watcher)
        binding.etValorHora.addTextChangedListener(watcher)
    }

    private fun leerDecimal(texto: String?): Double {
        val limpio = texto
            ?.trim()
            ?.replace("$", "")
            ?.replace(" ", "")
            ?.replace(",", ".")
            ?: return 0.0
        return limpio.toDoubleOrNull() ?: 0.0
    }

    private fun calcularSubtotalPesos(): Double {
        val horas = leerDecimal(binding.etHoras.text?.toString())
        val valorHora = leerDecimal(binding.etValorHora.text?.toString())
        return (horas * valorHora).roundToLong().toDouble()
    }

    private fun recalcularSubtotal() {
        val subtotal = calcularSubtotalPesos()
        binding.tvSubtotalCalculado.text = "Subtotal cobro: ${FormatoCl.pesos(subtotal)}"
    }

    private fun obtenerTipoDocumentoSeleccionado(): TipoDocumento {
        return when (binding.cgTipoDocumento.checkedChipId) {
            R.id.chipFactura -> TipoDocumento.FACTURA
            R.id.chipBoleta -> TipoDocumento.BOLETA
            else -> TipoDocumento.COMPROBANTE
        }
    }

    private fun construirNotaInterna(litros: Double, costoPetroleo: Double): String {
        val notaUsuario = binding.etNotaInterna.text?.toString()?.trim().orEmpty()
        val partes = mutableListOf<String>()

        if (litros > 0.0) {
            val litrosFmt = String.format(Locale.US, "%.1f", litros)
            partes += "Petróleo: $litrosFmt L"
        }
        if (costoPetroleo > 0.0) {
            partes += "Costo petróleo: ${FormatoCl.pesos(costoPetroleo)}"
        }
        if (notaUsuario.isNotEmpty()) {
            partes += notaUsuario
        }
        return partes.joinToString(" · ")
    }

    private fun configurarGuardado() {
        binding.btnGuardarReporte.setOnClickListener {
            if (listaClientes.isEmpty()) {
                Toast.makeText(
                    requireContext(),
                    "Primero registra un cliente en la pestaña Clientes",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val textoCliente = binding.actvCliente.text?.toString()?.trim().orEmpty()
            val cliente = clienteSeleccionado ?: listaClientes.firstOrNull {
                "${it.nombre} (${it.rut})".equals(textoCliente, ignoreCase = true) ||
                        it.nombre.equals(textoCliente, ignoreCase = true)
            }

            if (cliente == null) {
                Toast.makeText(requireContext(), "Selecciona un cliente de la lista", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val numeroReporte = binding.etNumeroReporte.text?.toString()?.trim().orEmpty()
            val lugarFaena = binding.etLugarFaena.text?.toString()?.trim().orEmpty()
            val horas = leerDecimal(binding.etHoras.text?.toString())
            val valorHora = leerDecimal(binding.etValorHora.text?.toString())
            val litrosPetroleo = leerDecimal(binding.etLitrosPetroleo.text?.toString())
            val costoPetroleo = leerDecimal(binding.etCostoPetroleo.text?.toString())

            if (numeroReporte.isEmpty() || lugarFaena.isEmpty() || horas <= 0.0 || valorHora <= 0.0) {
                Toast.makeText(
                    requireContext(),
                    "Completa N° reporte, lugar/faena, horas y valor hora",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val subtotalCobro = (horas * valorHora).roundToLong().toDouble()
            val tipoDocumento = obtenerTipoDocumentoSeleccionado()
            val notaInterna = construirNotaInterna(litrosPetroleo, costoPetroleo)
            val fechaInicio = inicioDiaLocal(fechaSeleccionadaMillis)
            val fechaFin = finDiaLocal(fechaSeleccionadaMillis)

            viewLifecycleOwner.lifecycleScope.launch {
                val nuevaEntidad = ReporteDiarioEntity(
                    clienteId = cliente.id,
                    numeroReporte = numeroReporte,
                    fechaMillis = fechaInicio,
                    lugarFaena = lugarFaena,
                    horasTrabajadas = horas,
                    valorHora = valorHora,
                    subtotalCobro = subtotalCobro,
                    tipoDocumento = tipoDocumento,
                    litrosPetroleo = litrosPetroleo,
                    costoPetroleo = costoPetroleo,
                    notaInterna = notaInterna
                )

                val idInsertado = dao.insertarReporte(nuevaEntidad)
                val reporteGuardado = nuevaEntidad.copy(id = idInsertado)

                val itemPdf = ReporteConCliente(
                    reporte = reporteGuardado,
                    clienteNombre = cliente.nombre,
                    clienteRut = cliente.rut
                )

                val resultadoPdf = pdfGenerator.generarYGuardar(
                    clienteNombre = cliente.nombre,
                    clienteRut = cliente.rut,
                    fechaInicioMillis = fechaInicio,
                    fechaFinMillis = fechaFin,
                    tipoDocumento = tipoDocumento,
                    items = listOf(itemPdf)
                )

                resultadoPdf
                    .onSuccess { uri ->
                        Toast.makeText(requireContext(), "Reporte guardado y PDF generado", Toast.LENGTH_SHORT).show()
                        runCatching {
                            startActivity(pdfGenerator.abrirPdfIntent(uri))
                        }
                    }
                    .onFailure { error ->
                        Toast.makeText(
                            requireContext(),
                            "Reporte guardado; PDF pendiente: ${error.message ?: "error"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }

                limpiarFormulario()
            }
        }
    }

    private fun limpiarFormulario() {
        binding.etNumeroReporte.text?.clear()
        binding.etLugarFaena.text?.clear()
        binding.etHoras.text?.clear()
        binding.etValorHora.text?.clear()
        binding.etLitrosPetroleo.text?.clear()
        binding.etCostoPetroleo.text?.clear()
        binding.etNotaInterna.text?.clear()
        binding.chipComprobante.isChecked = true
        recalcularSubtotal()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}