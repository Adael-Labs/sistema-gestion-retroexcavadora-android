package cl.retroexcavadora.gestion.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
                    android.R.layout.simple_dropdown_item_1line,
                    opciones
                )
                binding.actvClienteHistorial.setAdapter(adapter)
            }
        }
    }

    private fun configurarRangoCalendarioHistorial() {
        val abrirSelector = {
            val localeCl = Locale.forLanguageTag("es-CL")
            Locale.setDefault(localeCl)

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
        val texto = binding.actvClienteHistorial.text?.toString()?.trim().orEmpty()
        if (texto.isEmpty()) return null

        return clientesHistorial.firstOrNull { cliente ->
            val etiqueta = "${cliente.nombre} (${cliente.rut})"
            etiqueta.equals(texto, ignoreCase = true) ||
                    cliente.nombre.equals(texto, ignoreCase = true) ||
                    cliente.rut.equals(texto, ignoreCase = true)
        } ?: clientesHistorial.firstOrNull { cliente ->
            cliente.nombre.contains(texto, ignoreCase = true) ||
                    cliente.rut.contains(texto, ignoreCase = true)
        }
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
                    renderizarListaReportes(emptyList())
                    binding.tvResumenEstadoPago.text = "Sin reportes en el rango seleccionado."
                    return@launch
                }

                val horasTotales = items.sumOf { it.reporte.horasTrabajadas }
                val (neto, iva, total) = calcularEstadoPago(items, tipoDocumento)
                binding.tvResumenEstadoPago.text = formatearResumen(neto, iva, total, horasTotales)
                renderizarListaReportes(items)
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
        binding.btnVerReportesCreados.setOnClickListener {
            runCatching {
                startActivity(pdfGenerator.abrirCarpetaDescargasIntent())
            }.onFailure {
                Toast.makeText(
                    requireContext(),
                    "No se pudo abrir la carpeta de reportes. Revisá Descargas en tu teléfono.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun renderizarListaReportes(items: List<ReporteConCliente>) {
        val contenedor = binding.llListaReportesHistorial
        contenedor.removeAllViews()

        if (items.isEmpty()) return

        items.forEach { item ->
            val rep = item.reporte
            val fila = TextView(requireContext()).apply {
                setBackgroundResource(R.color.bg_card_dark)
                setTextColor(resources.getColor(R.color.text_primary, requireContext().theme))
                textSize = 13f
                setPadding(36, 28, 36, 28)

                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                }

                val monto = if (rep.subtotalCobro > 0.0) {
                    rep.subtotalCobro
                } else {
                    rep.horasTrabajadas * rep.valorHora
                }
                val fechaTxt = FormatoCl.fecha(rep.fechaMillis)
                val resumenTrabajo = rep.detalleTrabajos.ifBlank {
                    rep.lugarFaena.ifBlank { "Trabajo de retroexcavadora" }
                }

                text = "$fechaTxt · ${rep.numeroReporte}\n" +
                        "$resumenTrabajo (${String.format(Locale.US, "%.1f", rep.horasTrabajadas)} hrs)\n" +
                        "Total neto: ${FormatoCl.pesos(monto)} — Toca para ver detalle"

                setOnClickListener {
                    mostrarDetalleReporte(item)
                }
            }
            contenedor.addView(fila)
        }
    }

    private fun mostrarDetalleReporte(item: ReporteConCliente) {
        val rep = item.reporte
        val difOdometro = (rep.odometroFinal - rep.odometroInicial).coerceAtLeast(0.0)
        val monto = if (rep.subtotalCobro > 0.0) {
            rep.subtotalCobro
        } else {
            rep.horasTrabajadas * rep.valorHora
        }

        val detalle = buildString {
            appendLine("Cliente: ${item.clienteNombre} (${item.clienteRut})")
            appendLine("Fecha: ${FormatoCl.fecha(rep.fechaMillis)}")
            appendLine("N° Reporte: ${rep.numeroReporte}")
            if (rep.lugarFaena.isNotBlank()) appendLine("Lugar / Faena: ${rep.lugarFaena}")
            appendLine("Odómetro inicial: ${rep.odometroInicial}")
            appendLine("Odómetro final: ${rep.odometroFinal}")
            appendLine("Diferencia odómetro: ${String.format(Locale.US, "%.1f", difOdometro)}")
            appendLine("Horas trabajadas: ${String.format(Locale.US, "%.1f", rep.horasTrabajadas)}")
            appendLine("Valor hora: ${FormatoCl.pesos(rep.valorHora)}")
            appendLine("Subtotal cobro: ${FormatoCl.pesos(monto)}")
            if (rep.litrosPetroleo > 0.0 || rep.costoPetroleo > 0.0) {
                appendLine("Petróleo: ${rep.litrosPetroleo} L (${FormatoCl.pesos(rep.costoPetroleo)})")
            }
            appendLine("Detalle trabajos: ${rep.detalleTrabajos.ifBlank { "Sin detalle registrado" }}")
            if (rep.notaInterna.isNotBlank()) appendLine("Nota interna: ${rep.notaInterna}")
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Detalle de reporte")
            .setMessage(detalle.trim())
            .setPositiveButton("Volver", null)
            .setNeutralButton("Exportar PDF") { _, _ ->
                val cliente = clientesHistorial.firstOrNull { it.id == rep.clienteId }
                    ?: ClienteEntity(
                        id = rep.clienteId,
                        nombre = item.clienteNombre,
                        rut = item.clienteRut
                    )
                exportarPdfRango(
                    cliente = cliente,
                    tipoDocumento = obtenerTipoDocumento(),
                    rango = FormatoCl.inicioDiaUtc(rep.fechaMillis) to FormatoCl.finDiaUtc(rep.fechaMillis)
                )
            }
            .show()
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
                clienteGiro = cliente.giro.ifBlank { "-" },
                clienteDireccion = cliente.direccion.ifBlank { "-" },
                clienteTelefono = cliente.telefono.ifBlank { "-" },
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