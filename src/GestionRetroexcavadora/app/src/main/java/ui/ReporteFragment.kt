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
    private var fechaSeleccionadaMillis: Long = FormatoCl.inicioDiaUtc(System.currentTimeMillis())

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
        recalcularOdometroYSubtotal()

        configurarSelectorFecha()
        observarClientes()
        configurarCalculoSubtotal()
        configurarGuardado()
        autocompletarNumeroReporteSiVacio()
    }

    private fun finDiaUtc(millis: Long): Long {
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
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
                fechaSeleccionadaMillis = FormatoCl.inicioDiaUtc(selection)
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
                recalcularOdometroYSubtotal()
            }
            override fun afterTextChanged(s: Editable?) {}
        }

        binding.etOdometroInicial.addTextChangedListener(watcher)
        binding.etOdometroFinal.addTextChangedListener(watcher)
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

    private fun calcularUnidadesOdometro(): Double {
        val inicial = leerDecimal(binding.etOdometroInicial.text?.toString())
        val final = leerDecimal(binding.etOdometroFinal.text?.toString())
        val diff = final - inicial
        return if (diff > 0.0) diff else 0.0
    }

    private fun calcularSubtotalPesos(): Double {
        val unidades = calcularUnidadesOdometro()
        val valorHora = leerDecimal(binding.etValorHora.text?.toString())
        return (unidades * valorHora).roundToLong().toDouble()
    }

    private fun recalcularOdometroYSubtotal() {
        val inicial = leerDecimal(binding.etOdometroInicial.text?.toString())
        val final = leerDecimal(binding.etOdometroFinal.text?.toString())
        val diff = final - inicial

        binding.tvOdometroCalculado.text = if (final > 0.0 && diff < 0.0) {
            "Odómetro final menor que el inicial"
        } else {
            val diffFmt = String.format(Locale.US, "%.1f", if (diff > 0.0) diff else 0.0)
            "Diferencia odómetro: $diffFmt"
        }

        val subtotal = calcularSubtotalPesos()
        binding.tvSubtotalCalculado.text = "Subtotal cobro: ${FormatoCl.pesos(subtotal)}"
    }

    private fun obtenerTipoDocumentoSeleccionado(): TipoDocumento {
        return when (binding.cgTipoDocumento.checkedChipId) {
            R.id.chipFactura -> TipoDocumento.FACTURA
            else -> TipoDocumento.BOLETA
        }
    }

    private fun construirNotaInterna(litros: Double, costoPetroleo: Double): String {
        val partes = mutableListOf<String>()
        if (litros > 0.0) {
            val litrosFmt = String.format(Locale.US, "%.1f", litros)
            partes += "Petróleo: $litrosFmt L"
        }
        if (costoPetroleo > 0.0) {
            partes += "Costo petróleo: ${FormatoCl.pesos(costoPetroleo)}"
        }
        return partes.joinToString(" · ")
    }
    private fun autocompletarNumeroReporteSiVacio() {
        val actual = binding.etNumeroReporte.text?.toString()?.trim().orEmpty()
        if (actual.isNotEmpty()) return

        viewLifecycleOwner.lifecycleScope.launch {
            val ultimoId = dao.obtenerUltimoIdReporte()
            if (!isAdded || _binding == null) return@launch

            val siguiente = ultimoId + 1L
            val correlativo = String.format(Locale.US, "REP-%04d", siguiente)

            if (binding.etNumeroReporte.text?.toString()?.trim().isNullOrEmpty()) {
                binding.etNumeroReporte.setText(correlativo)
            }
        }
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
            val odometroInicial = leerDecimal(binding.etOdometroInicial.text?.toString())
            val odometroFinal = leerDecimal(binding.etOdometroFinal.text?.toString())
            val detalleTrabajos = binding.etDetalleTrabajos.text?.toString()?.trim().orEmpty()
            val valorHora = leerDecimal(binding.etValorHora.text?.toString())
            val litrosPetroleo = leerDecimal(binding.etLitrosPetroleo.text?.toString())
            val costoPetroleo = leerDecimal(binding.etCostoPetroleo.text?.toString())

            if (numeroReporte.isEmpty() || lugarFaena.isEmpty() || detalleTrabajos.isEmpty() || valorHora <= 0.0) {
                Toast.makeText(
                    requireContext(),
                    "Completa N° reporte, lugar/faena, detalle de trabajos y valor",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (odometroFinal <= odometroInicial) {
                Toast.makeText(
                    requireContext(),
                    "El odómetro final debe ser mayor que el odómetro inicial",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val unidadesOdometro = odometroFinal - odometroInicial
            val subtotalCobro = (unidadesOdometro * valorHora).roundToLong().toDouble()
            val tipoDocumento = obtenerTipoDocumentoSeleccionado()
            val notaInterna = construirNotaInterna(litrosPetroleo, costoPetroleo)
            val fechaInicio = FormatoCl.inicioDiaUtc(fechaSeleccionadaMillis)
            val fechaFin = finDiaUtc(fechaSeleccionadaMillis)

            viewLifecycleOwner.lifecycleScope.launch {
                val nuevaEntidad = ReporteDiarioEntity(
                    clienteId = cliente.id,
                    numeroReporte = numeroReporte,
                    fechaMillis = fechaInicio,
                    lugarFaena = lugarFaena,
                    odometroInicial = odometroInicial,
                    odometroFinal = odometroFinal,
                    detalleTrabajos = detalleTrabajos,
                    horasTrabajadas = unidadesOdometro,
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
                    clienteGiro = cliente.giro.ifBlank { "-" },
                    clienteDireccion = cliente.direccion.ifBlank { "-" },
                    clienteTelefono = cliente.telefono.ifBlank { "-" },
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
        binding.etOdometroInicial.text?.clear()
        binding.etOdometroFinal.text?.clear()
        binding.etDetalleTrabajos.text?.clear()
        binding.etValorHora.text?.clear()
        binding.etLitrosPetroleo.text?.clear()
        binding.etCostoPetroleo.text?.clear()
        binding.chipBoleta.isChecked = true
        recalcularOdometroYSubtotal()
        autocompletarNumeroReporteSiVacio()
    }
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}