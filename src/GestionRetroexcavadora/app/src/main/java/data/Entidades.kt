package cl.retroexcavadora.gestion.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

enum class TipoDocumento(val etiqueta: String, val tituloPdf: String, val aplicaIva: Boolean) {
    FACTURA("Factura", "RESPALDO DE FACTURA — TMG", true),
    BOLETA("Boleta", "RESPALDO DE BOLETA — TMG", false),
    COMPROBANTE("Comprobante", "COMPROBANTE DE SERVICIO — TMG", false)
}

@Entity(tableName = "clientes")
data class ClienteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val nombre: String,
    val rut: String,
    val telefono: String = "",
    val faenaHabitual: String = "",
    val tarifaHoraDefault: Double = 35000.0,
    val activo: Boolean = true
)

@Entity(
    tableName = "reportes_diarios",
    foreignKeys = [
        ForeignKey(
            entity = ClienteEntity::class,
            parentColumns = ["id"],
            childColumns = ["clienteId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("clienteId"), Index("fechaMillis")]
)
data class ReporteDiarioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val clienteId: Long,
    val numeroReporte: String,
    val fechaMillis: Long, // Inicio del día (00:00:00.000) para filtrar por rango
    val lugarFaena: String,
    val horasTrabajadas: Double,
    val valorHora: Double,
    val subtotalCobro: Double, // horasTrabajadas * valorHora
    val tipoDocumento: TipoDocumento = TipoDocumento.COMPROBANTE,

    // Campos internos: NO salen en la boleta/factura del cliente
    val litrosPetroleo: Double = 0.0,
    val costoPetroleo: Double = 0.0,
    val notaInterna: String = ""
)

data class ReporteConCliente(
    @Embedded val reporte: ReporteDiarioEntity,
    val clienteNombre: String,
    val clienteRut: String
)

class Converters {
    @TypeConverter
    fun fromTipoDocumento(value: TipoDocumento): String = value.name

    @TypeConverter
    fun toTipoDocumento(value: String): TipoDocumento =
        runCatching { TipoDocumento.valueOf(value) }.getOrDefault(TipoDocumento.COMPROBANTE)
}

@Dao
interface TmgDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarCliente(cliente: ClienteEntity): Long

    @Update
    suspend fun actualizarCliente(cliente: ClienteEntity)

    @Query("SELECT * FROM clientes WHERE activo = 1 ORDER BY nombre ASC")
    fun observarClientesActivos(): Flow<List<ClienteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarReporte(reporte: ReporteDiarioEntity): Long

    @Update
    suspend fun actualizarReporte(reporte: ReporteDiarioEntity)

    @Delete
    suspend fun eliminarReporte(reporte: ReporteDiarioEntity)

    @Query("""
        SELECT r.*, c.nombre AS clienteNombre, c.rut AS clienteRut
        FROM reportes_diarios r
        INNER JOIN clientes c ON r.clienteId = c.id
        ORDER BY r.fechaMillis DESC, r.id DESC
    """)
    fun observarTodosLosReportes(): Flow<List<ReporteConCliente>>

    @Query("""
        SELECT r.*, c.nombre AS clienteNombre, c.rut AS clienteRut
        FROM reportes_diarios r
        INNER JOIN clientes c ON r.clienteId = c.id
        WHERE r.fechaMillis BETWEEN :fechaInicioMillis AND :fechaFinMillis
        ORDER BY r.fechaMillis ASC, r.id ASC
    """)
    fun observarReportesPorRango(fechaInicioMillis: Long, fechaFinMillis: Long): Flow<List<ReporteConCliente>>

    @Query("""
        SELECT r.*, c.nombre AS clienteNombre, c.rut AS clienteRut
        FROM reportes_diarios r
        INNER JOIN clientes c ON r.clienteId = c.id
        WHERE r.clienteId = :clienteId
          AND r.fechaMillis BETWEEN :fechaInicioMillis AND :fechaFinMillis
        ORDER BY r.fechaMillis ASC, r.id ASC
    """)
    suspend fun obtenerReportesClienteRango(
        clienteId: Long,
        fechaInicioMillis: Long,
        fechaFinMillis: Long
    ): List<ReporteConCliente>
}

@Database(
    entities = [ClienteEntity::class, ReporteDiarioEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class TmgDatabase : RoomDatabase() {
    abstract fun tmgDao(): TmgDao

    companion object {
        @Volatile
        private var INSTANCE: TmgDatabase? = null

        fun getInstance(context: Context): TmgDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TmgDatabase::class.java,
                    "tmg_retroexcavadora_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}