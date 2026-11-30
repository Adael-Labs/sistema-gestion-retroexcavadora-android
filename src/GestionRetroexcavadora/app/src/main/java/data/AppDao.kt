package cl.retroexcavadora.gestion.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import cl.retroexcavadora.gestion.data.ClienteEntity
import cl.retroexcavadora.gestion.data.ReporteConCliente
import cl.retroexcavadora.gestion.data.ReporteDiarioEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarCliente(cliente: ClienteEntity): Long

    @Update
    suspend fun actualizarCliente(cliente: ClienteEntity)

    @Query("SELECT * FROM clientes WHERE activo = 1 ORDER BY nombre ASC")
    fun observarClientesActivos(): Flow<List<ClienteEntity>>

    @Query("SELECT * FROM clientes WHERE activo = 1 AND (nombre LIKE '%' || :filtro || '%' OR rut LIKE '%' || :filtro || '%') ORDER BY nombre ASC")
    suspend fun buscarClientesActivos(filtro: String): List<ClienteEntity>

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
        ORDER BY r.fechaMillis DESC, r.id DESC
    """)
    fun observarReportesPorCliente(clienteId: Long): Flow<List<ReporteConCliente>>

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