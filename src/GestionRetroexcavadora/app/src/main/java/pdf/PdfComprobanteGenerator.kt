package cl.retroexcavadora.gestion.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import cl.retroexcavadora.gestion.R
import cl.retroexcavadora.gestion.data.ReporteConCliente
import cl.retroexcavadora.gestion.data.TipoDocumento
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToLong

object FormatoCl {
    private val localeCl = Locale("es", "CL")
    private val formatoPesos = NumberFormat.getCurrencyInstance(localeCl).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
    private val formatoFecha = SimpleDateFormat("dd/MM/yyyy", localeCl).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun pesos(valor: Double): String = formatoPesos.format(valor.roundToLong())
    fun fecha(millis: Long): String = formatoFecha.format(Date(millis))
    fun hoy(): String = SimpleDateFormat("dd/MM/yyyy", localeCl).format(Date())

    fun inicioDiaUtc(millis: Long): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun finDiaUtc(millis: Long): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }
}

class PdfComprobanteGenerator(private val context: Context) {

    fun generarYGuardar(
        clienteNombre: String,
        clienteRut: String,
        fechaInicioMillis: Long,
        fechaFinMillis: Long,
        tipoDocumento: TipoDocumento,
        items: List<ReporteConCliente>
    ): Result<Uri> {
        return runCatching {
            val pageWidth = 595
            val pageHeight = 842
            val marginX = 36f

            val pdf = PdfDocument()
            val logoOriginal = BitmapFactory.decodeResource(context.resources, R.drawable.logo_tmg)

            val headerBgPaint = Paint().apply { color = Color.parseColor("#1E242B") }
            val accentBarPaint = Paint().apply { color = Color.parseColor("#F59E0B") }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint().apply {
                color = Color.parseColor("#D1D5DB")
                textSize = 10f
            }
            val sectionTitlePaint = Paint().apply {
                color = Color.parseColor("#111827")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val textPaint = Paint().apply {
                color = Color.parseColor("#1F2937")
                textSize = 9.5f
            }
            val mutedPaint = Paint().apply {
                color = Color.parseColor("#6B7280")
                textSize = 9f
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#D1D5DB")
                strokeWidth = 1f
            }
            val totalBoxPaint = Paint().apply { color = Color.parseColor("#FEF3C7") }
            val totalTextPaint = Paint().apply {
                color = Color.parseColor("#92400E")
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val firmaLinePaint = Paint().apply {
                color = Color.parseColor("#374151")
                strokeWidth = 1f
            }
            val firmaLabelPaint = Paint().apply {
                color = Color.parseColor("#4B5563")
                textSize = 9f
                textAlign = Paint.Align.CENTER
            }

            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas

            fun dibujarEncabezadoYMarcaAgua(c: Canvas) {
                // Fondo blanco base
                c.drawColor(Color.WHITE)

                // Marca de agua central (sin petróleo ni datos sensibles)
                if (logoOriginal != null) {
                    c.save()
                    val wmSize = 230
                    val wmScaled = Bitmap.createScaledBitmap(logoOriginal, wmSize, wmSize, true)
                    val wmPaint = Paint().apply { alpha = 24 }
                    c.rotate(-30f, pageWidth / 2f, pageHeight / 2f + 40f)
                    c.drawBitmap(
                        wmScaled,
                        (pageWidth - wmSize) / 2f,
                        (pageHeight - wmSize) / 2f + 40f,
                        wmPaint
                    )
                    c.restore()
                }

                // Cabecera oscura TMG
                c.drawRect(0f, 0f, pageWidth.toFloat(), 90f, headerBgPaint)
                c.drawRect(0f, 90f, pageWidth.toFloat(), 94f, accentBarPaint)

                c.drawText(tipoDocumento.tituloPdf, marginX, 30f, titlePaint)
                c.drawText("Transporte y Maquinaria Gonzalez · Detalle de Faenas", marginX, 50f, subPaint)
                c.drawText(
                    "Período: ${FormatoCl.fecha(fechaInicioMillis)} al ${FormatoCl.fecha(fechaFinMillis)}   |   Emisión: ${FormatoCl.hoy()}",
                    marginX,
                    70f,
                    subPaint
                )

                // Logo superior derecho en recuadro blanco limpio
                if (logoOriginal != null) {
                    val boxSize = 58
                    val left = pageWidth - marginX - boxSize
                    val top = 16f
                    val boxPaint = Paint().apply { color = Color.WHITE }
                    c.drawRoundRect(left, top, left + boxSize, top + boxSize, 8f, 8f, boxPaint)
                    val scaledLogo = Bitmap.createScaledBitmap(logoOriginal, boxSize - 8, boxSize - 8, true)
                    c.drawBitmap(scaledLogo, left + 4f, top + 4f, null)
                }
            }

            dibujarEncabezadoYMarcaAgua(canvas)

            // Datos del cliente
            var y = 120f
            canvas.drawText("DATOS DEL CLIENTE", marginX, y, sectionTitlePaint)
            y += 18f
            val totalHoras = items.sumOf { it.reporte.horasTrabajadas }
            canvas.drawText("Cliente: $clienteNombre", marginX, y, textPaint)
            canvas.drawText("RUT: $clienteRut", 330f, y, textPaint)
            y += 15f
            canvas.drawText("Reportes incluidos: ${items.size}", marginX, y, textPaint)
            canvas.drawText("Horas totales: ${"%.1f".format(Locale.US, totalHoras)} hrs", 330f, y, textPaint)
            y += 12f
            canvas.drawLine(marginX, y, pageWidth - marginX, y, linePaint)

            // Tabla de detalle (solo cobro, sin petróleo)
            y += 22f
            canvas.drawText("DETALLE DE TRABAJOS", marginX, y, sectionTitlePaint)
            y += 18f
            canvas.drawText("Fecha", marginX, y, mutedPaint)
            canvas.drawText("N° Rep.", 105f, y, mutedPaint)
            canvas.drawText("Lugar / Faena", 160f, y, mutedPaint)
            canvas.drawText("Horas", 345f, y, mutedPaint)
            canvas.drawText("Subtotal", 465f, y, mutedPaint)
            y += 6f
            canvas.drawLine(marginX, y, pageWidth - marginX, y, linePaint)
            y += 16f

            var netoTotal = 0.0
            for (row in items) {
                if (y > 670f) {
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    dibujarEncabezadoYMarcaAgua(canvas)
                    y = 120f
                }
                val rep = row.reporte
                netoTotal += rep.subtotalCobro

                canvas.drawText(FormatoCl.fecha(rep.fechaMillis), marginX, y, textPaint)
                canvas.drawText(rep.numeroReporte.take(10), 105f, y, textPaint)
                canvas.drawText(rep.lugarFaena.take(28), 160f, y, textPaint)
                canvas.drawText("${"%.1f".format(Locale.US, rep.horasTrabajadas)} h", 345f, y, textPaint)
                canvas.drawText(FormatoCl.pesos(rep.subtotalCobro), 465f, y, textPaint)
                y += 18f
            }

            canvas.drawLine(marginX, y, pageWidth - marginX, y, linePaint)
            y += 20f

            if (y > 640f) {
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                dibujarEncabezadoYMarcaAgua(canvas)
                y = 120f
            }

            // Totales (Neto / IVA si aplica / Total)
            val iva = if (tipoDocumento.aplicaIva) netoTotal * 0.19 else 0.0
            val totalFinal = netoTotal + iva

            canvas.drawText("Monto Neto:", 340f, y, textPaint)
            canvas.drawText(FormatoCl.pesos(netoTotal), 465f, y, textPaint)
            y += 16f

            if (tipoDocumento.aplicaIva) {
                canvas.drawText("IVA (19%):", 340f, y, textPaint)
                canvas.drawText(FormatoCl.pesos(iva), 465f, y, textPaint)
                y += 16f
            }

            y += 4f
            canvas.drawRoundRect(325f, y, pageWidth - marginX, y + 32f, 6f, 6f, totalBoxPaint)
            canvas.drawText("TOTAL A PAGAR:", 336f, y + 20f, totalTextPaint)
            canvas.drawText(FormatoCl.pesos(totalFinal), 465f, y + 20f, totalTextPaint)

            // Firmas al pie de la página
            val firmaY = 775f
            canvas.drawLine(55f, firmaY, 255f, firmaY, firmaLinePaint)
            canvas.drawText("Firma Operador / TMG", 155f, firmaY + 14f, firmaLabelPaint)

            canvas.drawLine(340f, firmaY, 540f, firmaY, firmaLinePaint)
            canvas.drawText("Firma Cliente / Recepción Conforme", 440f, firmaY + 14f, firmaLabelPaint)

            pdf.finishPage(page)

            val fileName = "TMG_${tipoDocumento.name}_${FormatoCl.hoy().replace("/", "-")}.pdf"
            val uri = guardarEnDescargas(fileName) { out -> pdf.writeTo(out) }
            pdf.close()
            uri
        }
    }

    private fun guardarEnDescargas(fileName: String, writeBlock: (OutputStream) -> Unit): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/GestionRetroexcavadora"
                )
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("No se pudo crear archivo en Descargas")
            resolver.openOutputStream(uri)?.use(writeBlock) ?: error("No se pudo abrir stream de salida")
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "GestionRetroexcavadora"
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use(writeBlock)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    fun abrirPdfIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}