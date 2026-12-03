package cl.retroexcavadora.gestion

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import cl.retroexcavadora.gestion.databinding.ActivityMainBinding
import cl.retroexcavadora.gestion.ui.BalanceFragment
import cl.retroexcavadora.gestion.ui.ClientesFragment
import cl.retroexcavadora.gestion.ui.DashboardFragment
import cl.retroexcavadora.gestion.ui.HistorialFragment
import cl.retroexcavadora.gestion.ui.ReporteFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                0
            )
            insets
        }

        if (savedInstanceState == null) {
            abrirFragment(DashboardFragment(), "Panel")
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_panel -> {
                    abrirFragment(DashboardFragment(), "Panel")
                    true
                }
                R.id.nav_clientes -> {
                    abrirFragment(ClientesFragment(), "Clientes")
                    true
                }
                R.id.nav_reportes -> {
                    abrirFragment(ReporteFragment(), "Reporte Diario")
                    true
                }
                R.id.nav_historial -> {
                    abrirFragment(HistorialFragment(), "Historial")
                    true
                }
                R.id.nav_balance -> {
                    abrirFragment(BalanceFragment(), "Balance")
                    true
                }
                else -> false
            }
        }
    }

    fun navegarA(destinoId: Int) {
        if (binding.bottomNavigation.selectedItemId != destinoId) {
            binding.bottomNavigation.selectedItemId = destinoId
        }
    }

    private fun abrirFragment(fragment: Fragment, titulo: String) {
        binding.tvTituloBarra.text = titulo
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}