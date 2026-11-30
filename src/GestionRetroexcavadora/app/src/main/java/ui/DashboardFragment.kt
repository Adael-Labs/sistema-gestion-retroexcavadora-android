package cl.retroexcavadora.gestion.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import cl.retroexcavadora.gestion.data.TmgDao
import cl.retroexcavadora.gestion.data.TmgDatabase
import cl.retroexcavadora.gestion.databinding.FragmentDashboardBinding
import cl.retroexcavadora.gestion.pdf.FormatoCl
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var dao: TmgDao
    private var observacionJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dao = TmgDatabase.getInstance(requireContext()).tmgDao()

        val mesActual = SimpleDateFormat("MM/yyyy", Locale.getDefault()).format(Date())
        binding.tvPeriodoActual.text = "Resumen del mes ($mesActual)"

        observarMetricasMesActual()
    }

    private fun observarMetricasMesActual() {
        val (inicioMillis, finMillis) = rangoMesActualUtc()

        observacionJob?.cancel()
        observacionJob = viewLifecycleOwner.lifecycleScope.launch {
            dao.observarReportesPorRango(inicioMillis, finMillis).collectLatest { reportes ->
                val horas = reportes.sumOf { it.reporte.horasTrabajadas }
                val total = reportes.sumOf { it.reporte.subtotalCobro }

                binding.tvHorasMes.text = String.format(Locale.US, "%.1f hrs", horas)
                binding.tvTotalMes.text = FormatoCl.pesos(total)
            }
        }
    }

    private fun rangoMesActualUtc(): Pair<Long, Long> {
        val calInicio = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val calFin = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.DAY_OF_MONTH, calInicio.getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return calInicio.timeInMillis to calFin.timeInMillis
    }

    override fun onDestroyView() {
        super.onDestroyView()
        observacionJob?.cancel()
        _binding = null
    }
}