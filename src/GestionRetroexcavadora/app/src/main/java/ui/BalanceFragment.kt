package cl.retroexcavadora.gestion.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import cl.retroexcavadora.gestion.data.TmgDao
import cl.retroexcavadora.gestion.data.TmgDatabase
import cl.retroexcavadora.gestion.databinding.FragmentBalanceBinding
import cl.retroexcavadora.gestion.pdf.FormatoCl
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class BalanceFragment : Fragment() {

    private var _binding: FragmentBalanceBinding? = null
    private val binding get() = _binding!!

    private lateinit var dao: TmgDao
    private var observacionJob: Job? = null

    private var fechaInicioMillis: Long = inicioMesActualLocal()
    private var fechaFinMillis: Long = finDiaLocal(System.currentTimeMillis())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBalanceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dao = TmgDatabase.getInstance(requireContext()).tmgDao()

        configurarSelectorRango()
        observarRangoActual()
    }

    private fun configurarSelectorRango() {
        binding.btnSeleccionarRango.setOnClickListener {
            val picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText("Selecciona rango de fechas")
                .setSelection(androidx.core.util.Pair(fechaInicioMillis, fechaFinMillis))
                .build()

            picker.addOnPositiveButtonClickListener { rango ->
                val inicioRaw = rango.first ?: return@addOnPositiveButtonClickListener
                val finRaw = rango.second ?: inicioRaw

                fechaInicioMillis = inicioDiaLocal(inicioRaw)
                fechaFinMillis = finDiaLocal(finRaw)
                observarRangoActual()
            }

            picker.show(parentFragmentManager, "PICKER_RANGO_BALANCE")
        }
    }

    private fun observarRangoActual() {
        binding.tvRangoBalance.text =
            "Período: ${FormatoCl.fecha(fechaInicioMillis)} al ${FormatoCl.fecha(fechaFinMillis)}"

        observacionJob?.cancel()
        observacionJob = viewLifecycleOwner.lifecycleScope.launch {
            dao.observarReportesPorRango(fechaInicioMillis, fechaFinMillis)
                .collectLatest { reportes ->
                    val ingresos = reportes.sumOf { it.reporte.subtotalCobro }
                    val gastoPetroleo = reportes.sumOf { it.reporte.costoPetroleo }
                    val litrosPetroleo = reportes.sumOf { it.reporte.litrosPetroleo }
                    val ganancia = ingresos - gastoPetroleo

                    binding.tvIngresosTotal.text = FormatoCl.pesos(ingresos)
                    binding.tvGastoPetroleo.text = FormatoCl.pesos(gastoPetroleo)
                    binding.tvLitrosPetroleo.text =
                        "Litros cargados: ${"%.1f".format(Locale.US, litrosPetroleo)} L"
                    binding.tvGananciaNeta.text = FormatoCl.pesos(ganancia)
                }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        observacionJob?.cancel()
        _binding = null
    }

    companion object {
        private fun inicioMesActualLocal(): Long {
            val cal = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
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
    }
}