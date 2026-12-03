package cl.retroexcavadora.gestion.pdf

import android.app.DownloadManager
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

    private fun decodificarLiviano(resId: Int, maxAncho: Int = 1400): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxAncho) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeResource(context.resources, resId, opts)
    }

    private fun leerCampo(origen: Any?, vararg nombres: String): String? {
        if (origen == null) return null
        val clazz = origen.javaClass
        for (nombre in nombres) {
            val sufijo = nombre.replaceFirstChar { c -> c.uppercase() }
            try {
                val getter = clazz.methods.firstOrNull {
                    it.name.equals("get$sufijo", ignoreCase = true) ||
                            it.name.equals("is$sufijo", ignoreCase = true) ||
                            it.name.equals(nombre, ignoreCase = true)
                }
                val valor = getter?.invoke(origen)?.toString()?.trim()
                if (!valor.isNullOrBlank()) return valor
            } catch (_: Exception) {
            }
            try {
                val field = clazz.declaredFields.firstOrNull {
                    it.name.equals(nombre, ignoreCase = true)
                }?.apply { isAccessible = true }
                val valor = field?.get(origen)?.toString()?.trim()
                if (!valor.isNullOrBlank()) return valor
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun generarYGuardar(
        clienteNombre: String,
        clienteRut: String,
        clienteGiro: String = "-",
        clienteDireccion: String = "-",
        clienteTelefono: String = "-",
        fechaInicioMillis: Long,
        fechaFinMillis: Long,
        tipoDocumento: TipoDocumento,
        items: List<ReporteConCliente>
    ): Result<Uri> {
        return runCatching {
            val pageWidth = 595
            val pageHeight = 842
            val marginX = 28f
            val contentWidth = pageWidth - (marginX * 2)

            val esFactura = tipoDocumento == TipoDocumento.FACTURA

            val pdf = PdfDocument()
            val bannerTopBmp = decodificarLiviano(R.drawable.banner_superior_tmg, 1400)
            val bannerBottomBmp = decodificarLiviano(R.drawable.banner_inferior_tmg, 1400)

            val amberDark = Color.parseColor("#E5A900")
            val amberLight = Color.parseColor("#F7C933")
            val charcoal = Color.parseColor("#23272D")
            val darkText = Color.parseColor("#111827")
            val bodyText = Color.parseColor("#1F2937")
            val borderGray = Color.parseColor("#374151")
            val rowAltGray = Color.parseColor("#F3F4F6")

            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val amarilloFill = Paint().apply { color = amberDark }
            val amarilloClaroFill = Paint().apply { color = amberLight }
            val carbonFill = Paint().apply { color = charcoal }
            val filaAlternaFill = Paint().apply { color = rowAltGray }

            val bordePaint = Paint().apply {
                color = borderGray
                style = Paint.Style.STROKE
                strokeWidth = 1.1f
            }
            val bordeGruesoPaint = Paint().apply {
                color = darkText
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }

            val cajaTituloBlancoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cajaTituloOscuroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkText
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerTablaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.0f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val celdaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bodyText
                textSize = 8.0f
            }
            val celdaBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkText
                textSize = 8.0f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labelInfoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkText
                textSize = 9.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val valorInfoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bodyText
                textSize = 9.2f
            }

            val firstRow = items.firstOrNull()
            val clienteObj = firstRow?.let { row ->
                try {
                    row.javaClass.methods.firstOrNull {
                        it.name.equals("getCliente", ignoreCase = true)
                    }?.invoke(row)
                } catch (_: Exception) {
                    null
                }
            }

            fun resolverDato(parametro: String, vararg campos: String): String {
                val limpio = parametro.trim()
                if (limpio.isNotBlank() && limpio != "-") return limpio
                return leerCampo(clienteObj, *campos)
                    ?: leerCampo(firstRow, *campos)
                    ?: "-"
            }

            val rutFinal = resolverDato(
                clienteRut,
                "rut", "rutCliente", "clienteRut", "identificador"
            )
            val nombreFinal = resolverDato(
                clienteNombre,
                "nombre", "razonSocial", "nombreCliente", "clienteNombre", "empresa"
            )
            val giroFinal = resolverDato(
                clienteGiro,
                "giro", "giroComercial", "actividad", "rubro", "clienteGiro"
            )
            val direccionFinal = resolverDato(
                clienteDireccion,
                "direccion", "domicilio", "direccionCliente", "ubicacion", "clienteDireccion"
            )
            val telefonoFinal = resolverDato(
                clienteTelefono,
                "telefono", "fono", "celular", "whatsapp", "contacto", "clienteTelefono"
            )

            val horasTotales = items.sumOf { it.reporte.horasTrabajadas }
            val odometroInicial = items.minOfOrNull { it.reporte.odometroInicial } ?: 0.0
            val odometroFinal = items.maxOfOrNull { it.reporte.odometroFinal } ?: 0.0
            val netoTotal = items.sumOf { row ->
                val rep = row.reporte
                if (rep.subtotalCobro > 0.0) rep.subtotalCobro else rep.horasTrabajadas * rep.valorHora
            }
            val ivaMonto = if (esFactura) netoTotal * 0.19 else 0.0
            val totalGeneral = netoTotal + ivaMonto
            val numeroDoc = items.firstOrNull()?.reporte?.numeroReporte ?: "SIN-NRO"

            // 7 columnas (8 bordes verticales: 0..7) sobre contentWidth = 539f
            // N° (46) | Fecha (58) | Detalle (159) | Odómetro (90) | Horas (46) | Valor/Hr (66) | Subtotal (74)
            val colX = floatArrayOf(
                marginX,
                marginX + 46f,
                marginX + 104f,
                marginX + 263f,
                marginX + 353f,
                marginX + 399f,
                marginX + 465f,
                marginX + contentWidth
            )

            fun envolverTexto(texto: String, maxChars: Int): List<String> {
                val palabras = texto.split(" ").filter { it.isNotBlank() }
                if (palabras.isEmpty()) return listOf("")
                val lineas = mutableListOf<String>()
                var actual = StringBuilder()
                for (p in palabras) {
                    if (actual.length + p.length + 1 > maxChars) {
                        lineas.add(actual.toString())
                        actual = StringBuilder(p)
                    } else {
                        if (actual.isNotEmpty()) actual.append(" ")
                        actual.append(p)
                    }
                }
                if (actual.isNotEmpty()) lineas.add(actual.toString())
                return lineas
            }

            fun dibujarFranjaDiagonal(c: Canvas, xStart: Float, yTop: Float, height: Float) {
                val p1 = Path().apply {
                    moveTo(xStart, yTop + height)
                    lineTo(xStart + 10f, yTop)
                    lineTo(xStart + 17f, yTop)
                    lineTo(xStart + 7f, yTop + height)
                    close()
                }
                val p2 = Path().apply {
                    moveTo(xStart + 12f, yTop + height)
                    lineTo(xStart + 22f, yTop)
                    lineTo(xStart + 29f, yTop)
                    lineTo(xStart + 19f, yTop + height)
                    close()
                }
                c.drawPath(p1, amarilloFill)
                c.drawPath(p2, amarilloClaroFill)
            }

            fun dibujarFondoInferior(c: Canvas) {
                val bottomH = if (bannerBottomBmp != null) {
                    (contentWidth * (bannerBottomBmp.height.toFloat() / bannerBottomBmp.width.toFloat()))
                        .coerceIn(72f, 118f)
                } else {
                    82f
                }
                val bottomTop = pageHeight - 20f - bottomH
                if (bannerBottomBmp != null) {
                    c.drawBitmap(
                        bannerBottomBmp,
                        null,
                        RectF(marginX, bottomTop, marginX + contentWidth, bottomTop + bottomH),
                        bitmapPaint
                    )
                }
            }

            fun dibujarCabeceraTabla(c: Canvas, yTop: Float): Float {
                val h = 22f
                c.drawRect(marginX, yTop, marginX + contentWidth, yTop + h, carbonFill)
                c.drawRect(marginX, yTop + h - 3f, marginX + contentWidth, yTop + h, amarilloFill)

                val ty = yTop + 14f
                c.drawText("N°", colX[0] + 4f, ty, headerTablaPaint)
                c.drawText("Fecha", colX[1] + 4f, ty, headerTablaPaint)
                c.drawText("Detalle del Servicio", colX[2] + 5f, ty, headerTablaPaint)
                c.drawText("Odómetro", colX[3] + 4f, ty, headerTablaPaint)
                c.drawText("Horas", colX[4] + 4f, ty, headerTablaPaint)
                c.drawText("Valor/Hr", colX[5] + 4f, ty, headerTablaPaint)
                c.drawText("Subtotal", colX[6] + 4f, ty, headerTablaPaint)

                for (i in 0..7) {
                    c.drawLine(colX[i], yTop, colX[i], yTop + h, bordePaint)
                }
                c.drawRect(marginX, yTop, marginX + contentWidth, yTop + h, bordeGruesoPaint)
                return yTop + h
            }

            fun dibujarEncabezadoSuperior(c: Canvas): Float {
                c.drawColor(Color.WHITE)

                val topY = 20f
                val bannerH = if (bannerTopBmp != null) {
                    (contentWidth * (bannerTopBmp.height.toFloat() / bannerTopBmp.width.toFloat()))
                        .coerceIn(135f, 185f)
                } else {
                    155f
                }
                val bannerRect = RectF(marginX, topY, marginX + contentWidth, topY + bannerH)

                if (bannerTopBmp != null) {
                    c.drawBitmap(bannerTopBmp, null, bannerRect, bitmapPaint)
                }

                val cajaDerLeft = marginX + contentWidth * 0.625f
                val cajaDerRight = marginX + contentWidth * 0.985f
                val cajaDerCenterX = (cajaDerLeft + cajaDerRight) / 2f

                val tipoTexto = if (esFactura) {
                    "COMPROBANTE DE SERVICIO / FACTURA"
                } else {
                    "COMPROBANTE DE SERVICIO / BOLETA"
                }
                val tipoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 8.4f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                c.drawText(tipoTexto, cajaDerCenterX, topY + bannerH * 0.35f, tipoPaint)

                val nroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 13.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("N° $numeroDoc", cajaDerCenterX + 8f, topY + bannerH * 0.48f, nroPaint)

                var nextY = topY + bannerH

                if (esFactura) {
                    val gap = 12f
                    val colW = (contentWidth - gap) / 2f
                    val rightBoxX = marginX + colW + gap
                    val infoBoxH = 104f

                    c.drawRoundRect(marginX, nextY, marginX + colW, nextY + infoBoxH, 6f, 6f, bordeGruesoPaint)
                    c.drawRect(marginX + 1f, nextY + 1f, marginX + colW - 1f, nextY + 20f, carbonFill)
                    c.drawText("INFORMACIÓN DEL CLIENTE", marginX + 10f, nextY + 14f, cajaTituloBlancoPaint)
                    c.drawRect(marginX + 1f, nextY + 20f, marginX + colW - 1f, nextY + 24f, amarilloFill)
                    dibujarFranjaDiagonal(c, marginX + colW - 36f, nextY + 1f, 19f)

                    var cy = nextY + 35f
                    c.drawText("RUT:", marginX + 8f, cy, labelInfoPaint)
                    c.drawText(rutFinal.take(26), marginX + 84f, cy, valorInfoPaint)
                    cy += 13f
                    c.drawText("Razón Social:", marginX + 8f, cy, labelInfoPaint)
                    c.drawText(nombreFinal.take(28), marginX + 84f, cy, valorInfoPaint)
                    cy += 13f
                    c.drawText("Giro:", marginX + 8f, cy, labelInfoPaint)
                    c.drawText(giroFinal.take(28), marginX + 84f, cy, valorInfoPaint)
                    cy += 13f
                    c.drawText("Dirección:", marginX + 8f, cy, labelInfoPaint)
                    c.drawText(direccionFinal.take(28), marginX + 84f, cy, valorInfoPaint)
                    cy += 13f
                    c.drawText("Teléfono:", marginX + 8f, cy, labelInfoPaint)
                    c.drawText(telefonoFinal.take(24), marginX + 84f, cy, valorInfoPaint)

                    c.drawRoundRect(rightBoxX, nextY, rightBoxX + colW, nextY + infoBoxH, 6f, 6f, bordeGruesoPaint)
                    c.drawRect(rightBoxX + 1f, nextY + 1f, rightBoxX + colW - 1f, nextY + 20f, carbonFill)
                    c.drawText("INFORMACIÓN DEL DOCUMENTO", rightBoxX + 10f, nextY + 14f, cajaTituloBlancoPaint)
                    c.drawRect(rightBoxX + 1f, nextY + 20f, rightBoxX + colW - 1f, nextY + 24f, amarilloFill)
                    dibujarFranjaDiagonal(c, rightBoxX + colW - 36f, nextY + 1f, 19f)

                    var dy = nextY + 41f
                    c.drawText("Fecha de Emisión:", rightBoxX + 8f, dy, labelInfoPaint)
                    c.drawText(FormatoCl.hoy(), rightBoxX + 118f, dy, valorInfoPaint)
                    dy += 17f
                    c.drawText("Odómetro Inicial / Final:", rightBoxX + 8f, dy, labelInfoPaint)
                    c.drawText(
                        "${"%.1f".format(Locale.US, odometroInicial)} / ${"%.1f".format(Locale.US, odometroFinal)}",
                        rightBoxX + 132f,
                        dy,
                        valorInfoPaint
                    )
                    dy += 17f
                    c.drawText("Horas Totales:", rightBoxX + 8f, dy, labelInfoPaint)
                    c.drawText("${"%.1f".format(Locale.US, horasTotales)} hrs", rightBoxX + 118f, dy, valorInfoPaint)

                    nextY += infoBoxH + 10f
                }

                return dibujarCabeceraTabla(c, nextY)
            }

            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas

            var y = dibujarEncabezadoSuperior(canvas)
            val rowHeight = 20f
            val limiteTablaY = 590f

            items.forEachIndexed { index, row ->
                if (y + rowHeight > limiteTablaY) {
                    pdf.finishPage(page)

                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = dibujarEncabezadoSuperior(canvas)
                }

                val rep = row.reporte
                val subtotal = if (rep.subtotalCobro > 0.0) {
                    rep.subtotalCobro
                } else {
                    rep.horasTrabajadas * rep.valorHora
                }
                val detalle = rep.detalleTrabajos.ifBlank {
                    rep.lugarFaena.ifBlank { "Servicio de retroexcavadora" }
                }
                val odoFila = "${"%.1f".format(Locale.US, rep.odometroInicial)}-${"%.1f".format(Locale.US, rep.odometroFinal)}"

                if (index % 2 == 1) {
                    canvas.drawRect(marginX, y, marginX + contentWidth, y + rowHeight, filaAlternaFill)
                }

                val ty = y + 13f
                canvas.drawText(rep.numeroReporte.take(8), colX[0] + 3f, ty, celdaPaint)
                canvas.drawText(FormatoCl.fecha(rep.fechaMillis), colX[1] + 3f, ty, celdaPaint)
                canvas.drawText(detalle.take(31), colX[2] + 5f, ty, celdaPaint)
                canvas.drawText(odoFila.take(15), colX[3] + 4f, ty, celdaPaint)
                canvas.drawText("${"%.1f".format(Locale.US, rep.horasTrabajadas)}", colX[4] + 5f, ty, celdaPaint)
                canvas.drawText(FormatoCl.pesos(rep.valorHora), colX[5] + 4f, ty, celdaPaint)
                canvas.drawText(FormatoCl.pesos(subtotal), colX[6] + 4f, ty, celdaBoldPaint)

                for (i in 0..7) {
                    canvas.drawLine(colX[i], y, colX[i], y + rowHeight, bordePaint)
                }
                canvas.drawLine(marginX, y + rowHeight, marginX + contentWidth, y + rowHeight, bordePaint)
                y += rowHeight
            }

            val bloqueInferiorAlto = 120f
            if (y + 12f + bloqueInferiorAlto > 635f) {
                pdf.finishPage(page)

                pageNumber++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                y = 32f
            } else {
                y += 12f
            }

            val obsW = 315f
            val obsH = 108f
            canvas.drawRoundRect(marginX, y, marginX + obsW, y + obsH, 6f, 6f, bordeGruesoPaint)
            canvas.drawRect(marginX + 1f, y + 1f, marginX + obsW - 1f, y + 20f, carbonFill)
            canvas.drawText("OBSERVACIONES", marginX + 10f, y + 14f, cajaTituloBlancoPaint)
            canvas.drawRect(marginX + 1f, y + 20f, marginX + obsW - 1f, y + 24f, amarilloFill)
            dibujarFranjaDiagonal(c = canvas, xStart = marginX + obsW - 36f, yTop = y + 1f, height = 19f)

            val serviciosTxt = items.map { row ->
                val r = row.reporte
                r.detalleTrabajos.ifBlank { r.lugarFaena.ifBlank { "Trabajo de retroexcavadora" } }
            }.distinct().joinToString(", ")

            val ubicacionesTxt = items.map { row ->
                row.reporte.lugarFaena.trim()
            }.filter { it.isNotEmpty() }.distinct().joinToString(" / ").ifBlank { "-" }

            val horasTxt = String.format(Locale.US, "%.1f", horasTotales)

            val lineasObs = buildList {
                addAll(envolverTexto("Trabajo/s realizados: $serviciosTxt.", 54).take(2))
                addAll(envolverTexto("Total de horas realizadas: $horasTxt hrs.", 54).take(1))
                addAll(envolverTexto("Dirección o Ubicación del servicio: $ubicacionesTxt", 54).take(2))
            }.take(5)

            var yObs = y + 36f
            for (linea in lineasObs) {
                canvas.drawText(linea, marginX + 9f, yObs, celdaPaint)
                yObs += 13f
            }

            val totX = marginX + obsW + 14f
            val totW = (marginX + contentWidth) - totX
            val splitX = totX + totW * 0.52f

            if (esFactura) {
                val filaTotH = obsH / 3f
                canvas.drawRoundRect(totX, y, totX + totW, y + obsH, 6f, 6f, bordeGruesoPaint)
                canvas.drawText("Neto", totX + 10f, y + 22f, labelInfoPaint)
                canvas.drawText(FormatoCl.pesos(netoTotal), splitX + 8f, y + 22f, valorInfoPaint)
                canvas.drawLine(totX, y + filaTotH, totX + totW, y + filaTotH, bordePaint)

                canvas.drawText("IVA 19%", totX + 10f, y + filaTotH + 22f, labelInfoPaint)
                canvas.drawText(FormatoCl.pesos(ivaMonto), splitX + 8f, y + filaTotH + 22f, valorInfoPaint)

                val yTotal = y + filaTotH * 2f
                canvas.drawRect(totX + 1f, yTotal, totX + totW - 1f, y + obsH - 1f, amarilloFill)
                canvas.drawLine(totX, yTotal, totX + totW, yTotal, bordeGruesoPaint)
                canvas.drawLine(splitX, y, splitX, y + obsH, bordePaint)
                canvas.drawText("Total", totX + 10f, yTotal + 22f, cajaTituloOscuroPaint)
                canvas.drawText(FormatoCl.pesos(totalGeneral), splitX + 8f, yTotal + 22f, cajaTituloOscuroPaint)
            } else {
                val boletaH = 44f
                val yBoletaTop = y + (obsH - boletaH) / 2f
                canvas.drawRoundRect(totX, yBoletaTop, totX + totW, yBoletaTop + boletaH, 6f, 6f, bordeGruesoPaint)
                canvas.drawRect(
                    totX + 1f,
                    yBoletaTop + 1f,
                    totX + totW - 1f,
                    yBoletaTop + boletaH - 1f,
                    amarilloFill
                )
                canvas.drawLine(splitX, yBoletaTop, splitX, yBoletaTop + boletaH, bordeGruesoPaint)
                val tyBoleta = yBoletaTop + boletaH * 0.63f
                canvas.drawText("Total", totX + 10f, tyBoleta, cajaTituloOscuroPaint)
                canvas.drawText(FormatoCl.pesos(netoTotal), splitX + 8f, tyBoleta, cajaTituloOscuroPaint)
            }

            dibujarFondoInferior(canvas)

            pdf.finishPage(page)

            val tipoArchivo = if (esFactura) "FACTURA" else "BOLETA"
            val fileName = "TMG_${tipoArchivo}_${FormatoCl.hoy().replace("/", "-")}.pdf"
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

    fun abrirCarpetaDescargasIntent(): Intent {
        return Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}