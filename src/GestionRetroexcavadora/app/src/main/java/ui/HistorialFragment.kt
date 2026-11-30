package cl.retroexcavadora.gestion.ui

import android.os.Bundle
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
import cl.retroexcavadora.gestion.data.TmgDao
import cl.retroexcavadora.gestion.data.TmgDatabase
import cl.retroexcavadora.gestion.data.TipoDocumento
import cl.retroexcavadora.gestion.databinding.FragmentHistorialBinding
import cl.retroexcavadora.gestion.pdf.FormatoCl
import cl.retroexcavadora.gestion.pdf.PdfComprobanteGenerator
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class HistorialFragment : Fragment() {

    private var _binding: FragmentHistorialBinding? = null
    private val binding get() = _binding!!

    private lateinit var dao: TmgDao
    private lateinit var pdfGenerator: PdfComprobanteGenerator

    private var rangoInicioHistorial: Long? = null
    private var rangoFinHistorial: Long? = null
    private var clientesHistorial: List<ClienteEntity> = emptyList()
    private var reportesFiltradosActuales: List<ReporteConCliente> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistorialBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dao = TmgDatabase.getInstance(requireContext()).tmgDao()
        pdfGenerator = PdfComprobanteGenerator(requireContext())

        observarClientes()
        configurarRangoCalendarioHistorial()
        configurarBotones()
    }

    private fun observarClientes() {
        viewLifecycleOwner.lifecycleScope.launch {
            dao.observarClientesActivos().collect { lista ->
                if (!isAdded || _binding == null) return@collect
                clientesHistorial = lista

                val opciones = if (lista.isEmpty()) {
                    listOf("Sin clientes registrados")
                } else {
                    lista.map { "${it.nombre} (${it.rut})" }
                }

                val adapter = ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_spinner_dropdown_item,
                    opciones
                )
                binding.spClienteHistorial.adapter = adapter
            }
        }
    }

    private fun configurarRangoCalendarioHistorial() {
        val abrirSelector = {
            val picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText("Seleccionar rango de fechas")
                .build()

            picker.addOnPositiveButtonClickListener { selection ->
                val inicio = FormatoCl.inicioDiaUtc(selection.first)
                val fin = FormatoCl.finDiaUtc(selection.second)
                rangoInicioHistorial = inicio
                rangoFinHistorial = fin
                binding.etMesAnioHistorial.text?.clear()
                actualizarTextoRango()
            }

            picker.show(parentFragmentManager, "rango_historial_picker")
        }

        binding.btnSeleccionarRangoHistorial.setOnClickListener { abrirSelector() }
    }

    private fun actualizarTextoRango() {
        val inicio = rangoInicioHistorial
        val fin = rangoFinHistorial
        if (inicio != null && fin != null) {
            binding.tvRangoCalendarioHistorial.text =
                "Rango calendario: ${FormatoCl.fecha(inicio)} - ${FormatoCl.fecha(fin)}"
        } else {
            binding.tvRangoCalendarioHistorial.text =
                "Rango calendario: sin seleccionar (usa MM/yyyy o elige rango)"
        }
    }

    private fun obtenerClienteSeleccionado(): ClienteEntity? {
        if (clientesHistorial.isEmpty()) return null
        val posicion = binding.spClienteHistorial.selectedItemPosition
        return if (posicion in clientesHistorial.indices) clientesHistorial[posicion] else null
    }

    private fun parsearPeriodoMensual(texto: String): Pair<Long, Long>? {
        val partes = texto.trim().split("/")
        if (partes.size != 2) return null
        val mes = partes[0].toIntOrNull() ?: return null
        val anio = partes[1].toIntOrNull() ?: return null
        if (mes !in 1..12 || anio !in 2000..2100) return null

        val calInicio = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, anio)
            set(Calendar.MONTH, mes - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val inicio = FormatoCl.inicioDiaUtc(calInicio.timeInMillis)

        val ultimoDia = calInicio.getActualMaximum(Calendar.DAY_OF_MONTH)
        val calFin = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, anio)
            set(Calendar.MONTH, mes - 1)
            set(Calendar.DAY_OF_MONTH, ultimoDia)
        }
        val fin = FormatoCl.finDiaUtc(calFin.timeInMillis)
        return inicio to fin
    }

    private fun resolverRangoFechas(): Pair<Long, Long>? {
        val inicio = rangoInicioHistorial
        val fin = rangoFinHistorial
        if (inicio != null && fin != null) {
            return inicio to fin
        }
        val periodoTexto = binding.etMesAnioHistorial.text?.toString()?.trim().orEmpty()
        return parsearPeriodoMensual(periodoTexto)
    }

    private fun obtenerTipoDocumento(): TipoDocumento {
        return when (binding.rgTipoDocumentoHistorial.checkedRadioButtonId) {
            R.id.rbFactura -> TipoDocumento.FACTURA
            R.id.rbBoleta -> TipoDocumento.BOLETA
            else -> TipoDocumento.COMPROBANTE
        }
    }

    private fun calcularEstadoPago(
        reportes: List<ReporteConCliente>,
        tipoDocumento: TipoDocumento
    ): Triple<Double, Double, Double> {
        val neto = reportes.sumOf { item ->
            val rep = item.reporte
            if (rep.subtotalCobro > 0.0) rep.subtotalCobro else rep.horasTrabajadas * rep.valorHora
        }
        val iva = if (tipoDocumento.aplicaIva) neto * 0.19 else 0.0
        val total = neto + iva
        return Triple(neto, iva, total)
    }

    private fun formatearResumen(neto: Double, iva: Double, total: Double, horas: Double): String {
        val hrsFormateadas = String.format(Locale.US, "%.1f", horas)
        return "Horas: $hrsFormateadas | Neto: ${FormatoCl.pesos(neto)} | IVA: ${FormatoCl.pesos(iva)} | Total: ${FormatoCl.pesos(total)}"
    }

    private fun configurarBotones() {
        binding.btnCalcularEstado.setOnClickListener {
            val cliente = obtenerClienteSeleccionado()
            if (cliente == null) {
                Toast.makeText(
                    requireContext(),
                    "Primero registra o selecciona un cliente",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val rango = resolverRangoFechas()
            if (rango == null) {
                Toast.makeText(
                    requireContext(),
                    "Elige un rango en calendario o escribe MM/yyyy (ej: 11/2026)",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val tipoDocumento = obtenerTipoDocumento()
            viewLifecycleOwner.lifecycleScope.launch {
                val items = dao.obtenerReportesClienteRango(
                    clienteId = cliente.id,
                    fechaInicioMillis = rango.first,
                    fechaFinMillis = rango.second
                )
                if (!isAdded || _binding == null) return@launch
                reportesFiltradosActuales = items

                if (items.isEmpty()) {
                    binding.tvResumenEstadoPago.text = "Sin reportes en el rango seleccionado."
                    return@launch
                }

                val horasTotales = items.sumOf { it.reporte.horasTrabajadas }
                val (neto, iva, total) = calcularEstadoPago(items, tipoDocumento)
                binding.tvResumenEstadoPago.text = formatearResumen(neto, iva, total, horasTotales)
            }
        }

        binding.btnGenerarPdf.setOnClickListener {
            val cliente = obtenerClienteSeleccionado()
            if (cliente == null) {
                Toast.makeText(
                    requireContext(),
                    "Primero registra o selecciona un cliente",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val rango = resolverRangoFechas()
            if (rango == null) {
                Toast.makeText(
                    requireContext(),
                    "Elige un rango en calendario o escribe MM/yyyy (ej: 11/2026)",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            exportarPdfRango(cliente, obtenerTipoDocumento(), rango)
        }
    }

    private fun exportarPdfRango(
        cliente: ClienteEntity,
        tipoDocumento: TipoDocumento,
        rango: Pair<Long, Long>
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            val items = dao.obtenerReportesClienteRango(
                clienteId = cliente.id,
                fechaInicioMillis = rango.first,
                fechaFinMillis = rango.second
            )
            if (!isAdded || _binding == null) return@launch
            reportesFiltradosActuales = items

            if (items.isEmpty()) {
                Toast.makeText(requireContext(), "No hay reportes en ese rango", Toast.LENGTH_SHORT).show()
                return@launch
            }

            val resultado = pdfGenerator.generarYGuardar(
                clienteNombre = cliente.nombre,
                clienteRut = cliente.rut,
                fechaInicioMillis = rango.first,
                fechaFinMillis = rango.second,
                tipoDocumento = tipoDocumento,
                items = items
            )

            resultado
                .onSuccess { uri ->
                    Toast.makeText(requireContext(), "PDF generado", Toast.LENGTH_SHORT).show()
                    runCatching {
                        startActivity(pdfGenerator.abrirPdfIntent(uri))
                    }
                }
                .onFailure { error ->
                    Toast.makeText(
                        requireContext(),
                        error.message ?: "Error al generar PDF",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}