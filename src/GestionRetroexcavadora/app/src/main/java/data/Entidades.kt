package cl.retroexcavadora.gestion.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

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
    val giro: String = "",
    val direccion: String = "",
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
    val fechaMillis: Long,
    val lugarFaena: String,
    val odometroInicial: Double = 0.0,
    val odometroFinal: Double = 0.0,
    val detalleTrabajos: String = "",
    val horasTrabajadas: Double,
    val valorHora: Double,
    val subtotalCobro: Double,
    val tipoDocumento: TipoDocumento = TipoDocumento.COMPROBANTE,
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