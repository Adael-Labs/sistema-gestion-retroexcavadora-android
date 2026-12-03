package cl.retroexcavadora.gestion.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface TmgDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarCliente(cliente: ClienteEntity): Long

    @Update
    suspend fun actualizarCliente(cliente: ClienteEntity)

    @Delete
    suspend fun eliminarCliente(cliente: ClienteEntity)

    @Query("SELECT COUNT(*) FROM reportes_diarios WHERE clienteId = :clienteId")
    suspend fun contarReportesDeCliente(clienteId: Long): Int

    @Query("SELECT * FROM clientes WHERE activo = 1 ORDER BY nombre ASC")
    fun observarClientesActivos(): Flow<List<ClienteEntity>>

    @Query("SELECT COALESCE(MAX(id), 0) FROM reportes_diarios")
    suspend fun obtenerUltimoIdReporte(): Long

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
        WHERE r.fechaMillis BETWEEN :inicioMillis AND :finMillis
        ORDER BY r.fechaMillis DESC, r.id DESC
    """)
    fun observarReportesPorRango(inicioMillis: Long, finMillis: Long): Flow<List<ReporteConCliente>>

    @Query("""
        SELECT r.*, c.nombre AS clienteNombre, c.rut AS clienteRut
        FROM reportes_diarios r
        INNER JOIN clientes c ON r.clienteId = c.id
        WHERE r.clienteId = :clienteId
          AND r.fechaMillis BETWEEN :fechaInicioMillis AND :fechaFinMillis
        ORDER BY r.fechaMillis DESC, r.id DESC
    """)
    suspend fun obtenerReportesClienteRango(
        clienteId: Long,
        fechaInicioMillis: Long,
        fechaFinMillis: Long
    ): List<ReporteConCliente>
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE clientes ADD COLUMN giro TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE clientes ADD COLUMN direccion TEXT NOT NULL DEFAULT ''")
    }
}

@Database(
    entities = [ClienteEntity::class, ReporteDiarioEntity::class],
    version = 4,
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
                    "tmg_retroexcavadora.db"
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}