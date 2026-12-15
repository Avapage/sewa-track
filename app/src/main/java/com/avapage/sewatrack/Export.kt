package com.avapage.sewatrack

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReportRow(
    val rental: Rental
)

object Export {
    fun shareFile(context: Context, file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "com.avapage.sewatrack.files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun stamp(): String = LocalDate.now().toString()

    // ---------- Excel (.xlsx, written as OpenXML directly) ----------

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun colName(index: Int): String {
        var i = index
        var name = ""
        do {
            name = ('A' + (i % 26)) + name
            i = i / 26 - 1
        } while (i >= 0)
        return name
    }

    fun writeExcel(
        context: Context, business: String, periodLabel: String, rentals: List<Rental>,
        ongkosCompanyPercent: Int = 50
    ): File {
        val headers = listOf(
            "Kode", "Customer", "No WA", "Barang", "Mulai", "Kembali", "Hari",
            "Metode", "Ongkos", "Ongkos Perusahaan", "Ongkos Driver", "Subtotal", "Diskon", "Denda+Rusak", "Total",
            "DP", "Dibayar", "Sisa", "Jaminan", "Deposit", "Status"
        )
        val rows = rentals.map { r ->
            listOf<Any>(
                r.code, r.customerName, r.phone, r.itemsDetailSummary(),
                fmtDate(r.startDay), fmtDate(r.endDay), r.days,
                r.method.label, r.ongkos,
                ongkosSplit(r.ongkos, ongkosCompanyPercent).first,
                ongkosSplit(r.ongkos, ongkosCompanyPercent).second,
                r.subtotal, r.discount,
                r.lateFee + r.damageFee, r.total,
                if (r.dpPaid) r.dpAmount else 0L, r.paidAmount, r.sisa,
                r.guarantee.label, r.depositAmount, r.status.label
            )
        }
        val totalAll = rentals.sumOf { it.total }
        val paidAll = rentals.sumOf { it.paidAmount }
        val sisaAll = rentals.sumOf { it.sisa }

        val sheet = StringBuilder()
        sheet.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sheet.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        fun rowXml(rowIndex: Int, cells: List<Any>, bold: Boolean = false) {
            sheet.append("""<row r="$rowIndex">""")
            cells.forEachIndexed { i, cell ->
                val ref = colName(i) + rowIndex
                val style = if (bold) """ s="1"""" else ""
                when (cell) {
                    is Number -> sheet.append("""<c r="$ref"$style><v>$cell</v></c>""")
                    else -> sheet.append(
                        """<c r="$ref"$style t="inlineStr"><is><t xml:space="preserve">${xmlEscape(cell.toString())}</t></is></c>"""
                    )
                }
            }
            sheet.append("</row>")
        }
        rowXml(1, listOf("Laporan Keuangan ${business.ifBlank { "SewaTrack" }}"), bold = true)
        rowXml(2, listOf(periodLabel))
        rowXml(3, headers, bold = true)
        rows.forEachIndexed { i, row -> rowXml(4 + i, row) }
        val totalRow = 4 + rows.size
        rowXml(
            totalRow,
            listOf("TOTAL", "", "", "", "", "", "", "", rentals.sumOf { it.ongkos },
                ongkosSplit(rentals.sumOf { it.ongkos }, ongkosCompanyPercent).first,
                ongkosSplit(rentals.sumOf { it.ongkos }, ongkosCompanyPercent).second,
                rentals.sumOf { it.subtotal }, rentals.sumOf { it.discount },
                rentals.sumOf { it.lateFee + it.damageFee }, totalAll,
                rentals.filter { it.dpPaid }.sumOf { it.dpAmount }, paidAll, sisaAll, "", "", ""),
            bold = true
        )
        sheet.append("</sheetData></worksheet>")

        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
            <fills count="2"><fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill></fills>
            <borders count="1"><border/></borders>
            <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
            <cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
            <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>
            </styleSheet>""".trimIndent()

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets><sheet name="Laporan" sheetId="1" r:id="rId1"/></sheets></workbook>""".trimIndent()

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>""".trimIndent()

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
            </Types>""".trimIndent()

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>""".trimIndent()

        val file = File(exportDir(context), "laporan-sewa-${stamp()}.xlsx")
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry("[Content_Types].xml", contentTypes)
            entry("_rels/.rels", rootRels)
            entry("xl/workbook.xml", workbook)
            entry("xl/_rels/workbook.xml.rels", workbookRels)
            entry("xl/styles.xml", styles)
            entry("xl/worksheets/sheet1.xml", sheet.toString())
        }
        return file
    }

    // ---------- PDF ----------

    fun writePdf(
        context: Context, business: String, periodLabel: String, rentals: List<Rental>,
        ongkosCompanyPercent: Int = 50
    ): File {
        val doc = PdfDocument()
        val pageWidth = 842 // A4 landscape points
        val pageHeight = 595
        val ink = Paint().apply { color = 0xFF1C2420.toInt(); textSize = 10f; isAntiAlias = true }
        val bold = Paint(ink).apply { isFakeBoldText = true }
        val title = Paint(ink).apply { textSize = 18f; isFakeBoldText = true }
        val small = Paint(ink).apply { textSize = 9f; color = 0xFF5A665E.toInt() }
        val linePaint = Paint().apply { color = 0xFFD8CFBB.toInt(); strokeWidth = 1f }

        val cols = listOf(
            "Kode" to 70f, "Customer" to 110f, "Barang" to 190f, "Mulai" to 80f,
            "Kembali" to 80f, "Metode" to 70f, "Total" to 80f, "Dibayar" to 80f,
            "Sisa" to 80f, "Status" to 70f
        )
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 44f

        fun header() {
            canvas.drawText("Laporan Keuangan ${business.ifBlank { "SewaTrack" }}", 36f, y, title); y += 20f
            canvas.drawText(periodLabel, 36f, y, small); y += 24f
            var x = 36f
            for ((name, w) in cols) { canvas.drawText(name, x, y, bold); x += w }
            y += 6f
            canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint); y += 16f
        }
        header()

        fun clip(text: String, paint: Paint, maxWidth: Float): String {
            var t = text
            while (t.isNotEmpty() && paint.measureText(t) > maxWidth) t = t.dropLast(1)
            return if (t.length < text.length && t.length > 1) t.dropLast(1) + "…" else t
        }

        for (r in rentals) {
            if (y > pageHeight - 70f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
                header()
            }
            val cells = listOf(
                r.code, r.customerName, r.itemsDetailSummary(), fmtDateShort(r.startDay),
                fmtDateShort(r.endDay), r.method.label, fmtRp(r.total),
                fmtRp(r.paidAmount), fmtRp(r.sisa), r.status.label
            )
            var x = 36f
            cells.forEachIndexed { i, cell ->
                canvas.drawText(clip(cell, ink, cols[i].second - 6f), x, y, ink)
                x += cols[i].second
            }
            y += 15f
        }
        y += 8f
        canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint); y += 20f
        canvas.drawText("Total transaksi: ${rentals.size}", 36f, y, bold); y += 16f
        canvas.drawText("Total nilai sewa: ${fmtRp(rentals.sumOf { it.total })}", 36f, y, bold); y += 16f
        canvas.drawText("Sudah dibayar: ${fmtRp(rentals.sumOf { it.paidAmount })}", 36f, y, bold); y += 16f
        canvas.drawText("Sisa tagihan: ${fmtRp(rentals.sumOf { it.sisa })}", 36f, y, bold); y += 16f
        val ongkosTotal = rentals.sumOf { it.ongkos }
        val (ongkosCompany, ongkosDriver) = ongkosSplit(ongkosTotal, ongkosCompanyPercent)
        canvas.drawText(
            "Ongkos antar/COD terkumpul: ${fmtRp(ongkosTotal)}  •  Perusahaan $ongkosCompanyPercent%: ${fmtRp(ongkosCompany)}  •  Driver ${100 - ongkosCompanyPercent}%: ${fmtRp(ongkosDriver)}",
            36f, y, bold
        ); y += 16f
        canvas.drawText(
            "Deposit dipegang (bukan pemasukan): ${fmtRp(rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })}",
            36f, y, small
        )
        doc.finishPage(page)

        val file = File(exportDir(context), "laporan-sewa-${stamp()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun writeBackup(context: Context, data: AppData): File {
        val file = File(exportDir(context), "backup-sewatrack-${stamp()}.json")
        file.writeText(Json.dataToJson(data).toString(2))
        return file
    }
}
