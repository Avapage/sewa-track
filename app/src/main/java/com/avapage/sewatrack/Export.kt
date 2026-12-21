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

    fun openFile(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "com.avapage.sewatrack.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Buka laporan").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    /** Save a generated report into the phone Downloads folder. */
    fun saveToDownloads(context: Context, file: File, mime: String): String {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, mime)
            put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(
            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
        ) ?: throw IllegalStateException("Tidak bisa menulis ke folder Download")
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: throw IllegalStateException("Tidak bisa menulis ke folder Download")
        values.clear()
        values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return file.name
    }

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun stamp(): String = LocalDate.now().toString()

    // ---------- Excel (.xlsx, written as OpenXML directly) ----------

    private fun xmlEscape(s: String): String = s
        .filter { it == '\t' || it == '\n' || it == '\r' || it.code >= 0x20 }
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
        ongkosCompanyPercent: Int = 50, expenses: List<Expense> = emptyList(),
        depositHeld: Long = -1L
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
        sheet.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><sheetData>""")
        fun rowXml(rowIndex: Int, cells: List<Any>, bold: Boolean = false) {
            sheet.append("""<row r="$rowIndex">""")
            cells.forEachIndexed { i, cell ->
                val ref = colName(i) + rowIndex
                val style = if (bold) """ s="1"""" else ""
                when {
                    cell is String && cell.startsWith("=SUM(") ->
                        sheet.append("""<c r="$ref"$style><f>${cell.drop(1)}</f></c>""")
                    cell is Number -> sheet.append("""<c r="$ref"$style><v>$cell</v></c>""")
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
            listOf("TOTAL", "", "", "", "", "", "", "",
                if (rows.isEmpty()) 0L else "=SUM(I4:I${3 + rows.size})",
                ongkosSplit(rentals.sumOf { it.ongkos }, ongkosCompanyPercent).first,
                ongkosSplit(rentals.sumOf { it.ongkos }, ongkosCompanyPercent).second,
                rentals.sumOf { it.subtotal }, rentals.sumOf { it.discount },
                rentals.sumOf { it.lateFee + it.damageFee }, totalAll,
                rentals.filter { it.dpPaid }.sumOf { it.dpAmount }, paidAll, sisaAll, "", "", ""),
            bold = true
        )
        sheet.append("</sheetData><autoFilter ref=\"A3:U${3 + rows.size}\"/></worksheet>")


        // Formal vertical summary sheet, then the transaction detail sheet.
        val ongkosTotal = rentals.sumOf { it.ongkos }
        val (ongkosCompany, ongkosDriver) = ongkosSplit(ongkosTotal, ongkosCompanyPercent)
        val summary = StringBuilder()
        summary.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        summary.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        summary.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols><col min="1" max="1" width="46" customWidth="1"/><col min="2" max="2" width="24" customWidth="1"/></cols><sheetData>""")
        var sRow = 0
        fun sRowXml(cells: List<Any>, bold: Boolean = false) {
            sRow++
            summary.append("""<row r="$sRow">""")
            cells.forEachIndexed { i, cell ->
                val ref = colName(i) + sRow
                val style = if (bold) """ s="1"""" else ""
                when {
                    cell is String && cell.startsWith("=SUM(") ->
                        summary.append("""<c r="$ref"$style><f>${cell.drop(1)}</f></c>""")
                    cell is Number -> summary.append("""<c r="$ref"$style><v>$cell</v></c>""")
                    else -> summary.append(
                        """<c r="$ref"$style t="inlineStr"><is><t xml:space="preserve">${xmlEscape(cell.toString())}</t></is></c>"""
                    )
                }
            }
            summary.append("</row>")
        }
        sRowXml(listOf(business.ifBlank { "SewaTrack" }.uppercase()), bold = true)
        sRowXml(listOf("LAPORAN KEUANGAN"), bold = true)
        sRowXml(listOf("Periode: $periodLabel"))
        sRowXml(listOf("Dibuat", fmtTimestamp(System.currentTimeMillis())))
        sRowXml(listOf("Jumlah transaksi", rentals.size))
        sRowXml(listOf(""))
        sRowXml(listOf("I. RINGKASAN"), bold = true)
        sRowXml(listOf("Nilai sewa (total tagihan)", totalAll), bold = true)
        sRowXml(listOf("    Sudah diterima", paidAll))
        sRowXml(listOf("    Sisa tagihan (piutang)", sisaAll))
        sRowXml(listOf("    Transaksi belum lunas", rentals.count { it.sisa > 0 }))
        sRowXml(listOf(""))
        sRowXml(listOf("II. RINCIAN PEMASUKAN"), bold = true)
        sRowXml(listOf("Sewa barang", rentals.sumOf { it.subtotal }))
        sRowXml(listOf("Biaya tambah hari", rentals.sumOf { it.extensionFee }))
        sRowXml(listOf("Ongkos antar dan COD", ongkosTotal))
        sRowXml(listOf("Denda dan biaya rusak", rentals.sumOf { it.lateFee + it.damageFee }))
        sRowXml(listOf("Diskon diberikan", -rentals.sumOf { it.discount }))
        sRowXml(listOf("Total nilai sewa", totalAll), bold = true)
        sRowXml(listOf(""))
        sRowXml(listOf("III. PEMBAGIAN UANG ONGKOS"), bold = true)
        sRowXml(listOf("Total ongkos ditagihkan", ongkosTotal))
        sRowXml(listOf("    Bagian perusahaan ($ongkosCompanyPercent%)", ongkosCompany))
        sRowXml(listOf("    Bagian driver (${100 - ongkosCompanyPercent}%)", ongkosDriver))
        sRowXml(listOf(""))
        sRowXml(listOf("IV. PER METODE PENYERAHAN"), bold = true)
        for (method in Method.entries) {
            val list = rentals.filter { it.method == method }
            sRowXml(listOf("${method.label} (${list.size} transaksi)", list.sumOf { it.total }))
            sRowXml(listOf("    Ongkos ${method.label}", list.sumOf { it.ongkos }))
        }
        sRowXml(listOf(""))
        sRowXml(listOf("V. PENGELUARAN DAN LABA BERSIH"), bold = true)
        val expenseTotal = expenses.sumOf { it.amount }
        for ((category, list) in expenses.groupBy { it.category }) {
            sRowXml(listOf("    $category", list.sumOf { it.amount }))
        }
        sRowXml(listOf("Total pengeluaran", expenseTotal), bold = true)
        sRowXml(listOf("Bersih dari uang masuk", paidAll - expenseTotal - ongkosDriver), bold = true)
        sRowXml(listOf("Bersih dari nilai sewa", totalAll - expenseTotal - ongkosDriver), bold = true)
        sRowXml(listOf(""))
        val fin = financeReport(rentals, expenses, ongkosCompanyPercent,
            depositHeld = if (depositHeld >= 0) depositHeld else rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })
        sRowXml(listOf("VI. LAPORAN LABA RUGI"), bold = true)
        sRowXml(listOf("Pendapatan sewa barang", fin.revenueRental))
        sRowXml(listOf("Pendapatan tambah hari", fin.revenueExtension))
        sRowXml(listOf("Pendapatan ongkos antar dan COD", fin.revenueOngkos))
        sRowXml(listOf("Pendapatan denda dan biaya rusak", fin.revenueFees))
        sRowXml(listOf("Diskon diberikan", -fin.discounts))
        sRowXml(listOf("Total pendapatan", fin.revenueTotal), bold = true)
        sRowXml(listOf("Beban bagian driver dari ongkos", fin.ongkosDriver))
        for ((category, amount) in fin.expensesByCategory) {
            sRowXml(listOf("Beban $category", amount))
        }
        sRowXml(listOf("Total beban usaha", fin.expenseTotal + fin.ongkosDriver), bold = true)
        sRowXml(listOf(if (fin.netProfit >= 0) "Laba bersih" else "Rugi bersih", fin.netProfit), bold = true)
        sRowXml(listOf("Margin laba bersih (%)", String.format(java.util.Locale.US, "%.1f", fin.netMarginPercent)))
        sRowXml(listOf(""))
        sRowXml(listOf("VII. ARUS KAS OPERASI"), bold = true)
        sRowXml(listOf("Penerimaan dari pelanggan", fin.cashReceived))
        sRowXml(listOf("    termasuk DP diterima", fin.dpReceived))
        sRowXml(listOf("Pembayaran biaya operasional", -fin.expenseTotal))
        sRowXml(listOf("Bagian driver dari ongkos", -fin.ongkosDriver))
        sRowXml(listOf("Kas bersih dari operasi", fin.cashFromOperations), bold = true)
        sRowXml(listOf(""))
        sRowXml(listOf("VIII. POSISI KEUANGAN RINGKAS"), bold = true)
        sRowXml(listOf("Piutang usaha (sisa tagihan)", fin.receivables))
        sRowXml(listOf("Transaksi belum lunas", fin.unpaidCount))
        sRowXml(listOf("Deposit pelanggan dipegang (kewajiban)", fin.depositHeld))
        sRowXml(listOf(""))
        sRowXml(listOf("IX. RASIO DAN INDIKATOR"), bold = true)
        sRowXml(listOf("Margin laba bersih (%)", String.format(java.util.Locale.US, "%.1f", fin.netMarginPercent)))
        sRowXml(listOf("Tingkat penagihan (%)", String.format(java.util.Locale.US, "%.1f", fin.collectionPercent)))
        sRowXml(listOf("Rasio beban terhadap pendapatan (%)", String.format(java.util.Locale.US, "%.1f", fin.expenseRatioPercent)))
        sRowXml(listOf("Rata-rata nilai transaksi", fin.averageTransaction))
        sRowXml(listOf(""))
        sRowXml(listOf("X. CATATAN"), bold = true)
        sRowXml(listOf("DP yang sudah dibayarkan", rentals.filter { it.dpPaid }.sumOf { it.dpAmount }))
        sRowXml(listOf(
            "Deposit sedang dipegang (bukan pemasukan)",
            rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount }
        ))
        summary.append("</sheetData></worksheet>")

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
            <sheets><sheet name="Ringkasan" sheetId="1" r:id="rId1"/><sheet name="Transaksi" sheetId="2" r:id="rId3"/><sheet name="Pengeluaran" sheetId="3" r:id="rId4"/></sheets></workbook>""".trimIndent()

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
            <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
            </Relationships>""".trimIndent()

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
            </Types>""".trimIndent()

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>""".trimIndent()

        val expenseSheet = StringBuilder()
        expenseSheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        expenseSheet.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><sheetData>")
        fun eRowXml(rowIndex: Int, cells: List<Any>, bold: Boolean = false) {
            expenseSheet.append("<row r=\"$rowIndex\">")
            cells.forEachIndexed { i, cell ->
                val ref = colName(i) + rowIndex
                val style = if (bold) " s=\"1\"" else ""
                when {
                    cell is String && cell.startsWith("=SUM(") ->
                        expenseSheet.append("<c r=\"$ref\"$style><f>${cell.drop(1)}</f></c>")
                    cell is Number -> expenseSheet.append("<c r=\"$ref\"$style><v>$cell</v></c>")
                    else -> expenseSheet.append(
                        "<c r=\"$ref\"$style t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(cell.toString())}</t></is></c>"
                    )
                }
            }
            expenseSheet.append("</row>")
        }
        eRowXml(1, listOf("Tanggal", "Untuk apa", "Kategori", "Nominal", "Dicatat oleh", "Catatan"), bold = true)
        expenses.sortedBy { it.day }.forEachIndexed { i, e ->
            eRowXml(2 + i, listOf(fmtDate(e.day), e.title, e.category, e.amount, e.createdBy, e.note))
        }
        eRowXml(2 + expenses.size, listOf("TOTAL", "", "",
            if (expenses.isEmpty()) 0L else "=SUM(D2:D${1 + expenses.size})", "", ""), bold = true)
        expenseSheet.append("</sheetData><autoFilter ref=\"A1:F${1 + expenses.size}\"/></worksheet>")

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
            entry("xl/worksheets/sheet1.xml", summary.toString())
            entry("xl/worksheets/sheet2.xml", sheet.toString())
            entry("xl/worksheets/sheet3.xml", expenseSheet.toString())
        }
        return file
    }

    // ---------- PDF ----------

    fun writePdf(
        context: Context, business: String, periodLabel: String, rentals: List<Rental>,
        ongkosCompanyPercent: Int = 50, expenses: List<Expense> = emptyList(),
        prevRentals: List<Rental> = emptyList(), prevExpenses: List<Expense> = emptyList(),
        hasPrev: Boolean = false, depositHeld: Long = -1L
    ): File {
        // Formal portrait A4 financial statement, vertical like a printed report.
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val left = 64f
        val right = pageWidth - 64f
        // Formal report: all black, Times New Roman 12pt body.
        // Android maps the "times new roman" family name to its Times serif;
        // SERIF is the fallback face. Headings bold, business name 14pt.
        val times = android.graphics.Typeface.create("times new roman", android.graphics.Typeface.NORMAL)
        val timesBold = android.graphics.Typeface.create("times new roman", android.graphics.Typeface.BOLD)
        val ink = Paint().apply {
            color = android.graphics.Color.BLACK; textSize = 12f; isAntiAlias = true; typeface = times
        }
        val bold = Paint(ink).apply { typeface = timesBold }
        val title = Paint(ink).apply {
            textSize = 14f; typeface = timesBold; textAlign = Paint.Align.CENTER
        }
        val subtitle = Paint(ink).apply {
            textSize = 12f; typeface = timesBold; textAlign = Paint.Align.CENTER
        }
        val center = Paint(ink).apply { textAlign = Paint.Align.CENTER }
        val small = Paint(ink)
        val sectionPaint = Paint(ink).apply { typeface = timesBold }
        val linePaint = Paint().apply { color = android.graphics.Color.BLACK; strokeWidth = 0.7f }
        val rulePaint = Paint().apply { color = android.graphics.Color.BLACK; strokeWidth = 1.4f }
        val amountPaint = Paint(ink).apply { textAlign = Paint.Align.RIGHT }
        val amountBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 56f

        fun footer() {
            canvas.drawText("Halaman $pageNum", right, pageHeight - 30f, Paint(small).apply { textAlign = Paint.Align.RIGHT })
            canvas.drawText("SewaTrack", left, pageHeight - 30f, small)
        }
        fun newPage() {
            footer()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = 56f
        }
        fun ensure(space: Float) { if (y + space > pageHeight - 56f) newPage() }
        fun row(label: String, amount: String, isBold: Boolean = false, indent: Float = 0f) {
            ensure(20f)
            canvas.drawText(label, left + indent, y, if (isBold) bold else ink)
            val labelEnd = left + indent + (if (isBold) bold else ink).measureText(label) + 8f
            var x = labelEnd
            while (x < right - 130f) { canvas.drawCircle(x, y - 3f, 0.8f, linePaint); x += 7f }
            canvas.drawText(amount, right, y, if (isBold) amountBold else amountPaint)
            y += 21f
        }
        fun section(number: String, name: String) {
            ensure(40f)
            y += 12f
            canvas.drawText("$number.  $name", left, y, sectionPaint); y += 7f
            canvas.drawLine(left, y, right, y, linePaint); y += 18f
        }
        // Word wrap like a word processor table cell: text flows to the next
        // line inside its column instead of being cut or overlapping neighbours.
        fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            val lines = mutableListOf<String>()
            var current = ""
            for (word in text.split(" ")) {
                var w = word
                while (paint.measureText(w) > maxWidth && w.length > 1) {
                    var cut = w.length - 1
                    while (cut > 1 && paint.measureText(w.substring(0, cut)) > maxWidth) cut--
                    if (current.isNotEmpty()) { lines.add(current); current = "" }
                    lines.add(w.substring(0, cut))
                    w = w.substring(cut)
                }
                val candidate = if (current.isEmpty()) w else "$current $w"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) lines.add(current)
                    current = w
                }
            }
            if (current.isNotEmpty()) lines.add(current)
            return lines.ifEmpty { listOf("") }
        }
        fun clip(text: String, paint: Paint, maxWidth: Float): String {
            var t = text
            while (t.isNotEmpty() && paint.measureText(t) > maxWidth) t = t.dropLast(1)
            return if (t.length < text.length && t.length > 1) t.dropLast(1) + "…" else t
        }

        val total = rentals.sumOf { it.total }
        val paid = rentals.sumOf { it.paidAmount }
        val sisa = rentals.sumOf { it.sisa }
        val ongkosTotal = rentals.sumOf { it.ongkos }
        val (ongkosCompany, ongkosDriver) = ongkosSplit(ongkosTotal, ongkosCompanyPercent)
        val discounts = rentals.sumOf { it.discount }
        val fees = rentals.sumOf { it.lateFee + it.damageFee }
        val extensionFees = rentals.sumOf { it.extensionFee }

        canvas.drawText(business.ifBlank { "SewaTrack" }.uppercase(), pageWidth / 2f, y, title); y += 22f
        canvas.drawText("LAPORAN KEUANGAN", pageWidth / 2f, y, subtitle); y += 18f
        canvas.drawText("Periode: $periodLabel  •  ${rentals.size} transaksi", pageWidth / 2f, y, center); y += 15f
        canvas.drawText("Dibuat ${fmtTimestamp(System.currentTimeMillis())}", pageWidth / 2f, y, center); y += 16f
        canvas.drawLine(left, y, right, y, rulePaint); y += 3f
        canvas.drawLine(left, y, right, y, linePaint); y += 8f

        val fin0 = financeReport(rentals, expenses, ongkosCompanyPercent,
            depositHeld = if (depositHeld >= 0) depositHeld else rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })
        val prevFin = if (hasPrev) financeReport(
            prevRentals, prevExpenses, ongkosCompanyPercent, depositHeld = 0
        ) else null
        fun pct0(value: Double) = String.format(java.util.Locale("id", "ID"), "%.1f%%", value)
        section("I", "RINGKASAN EKSEKUTIF")
        row("Total pendapatan", fmtRp(fin0.revenueTotal), isBold = true)
        row(if (fin0.netProfit >= 0) "Laba bersih" else "Rugi bersih",
            fmtRp(fin0.netProfit), isBold = true)
        row("Margin laba bersih", pct0(fin0.netMarginPercent), indent = 16f)
        row("Kas bersih dari operasi", fmtRp(fin0.cashFromOperations), isBold = true)
        row("Piutang usaha", fmtRp(fin0.receivables), indent = 16f)
        row("Tingkat penagihan", pct0(fin0.collectionPercent), indent = 16f)
        if (prevFin != null) {
            fun growth(current: Long, previous: Long): String = when {
                previous == 0L -> if (current == 0L) "-" else "Baru (tanpa pembanding)"
                else -> {
                    val change = (current - previous) * 100.0 /
                        kotlin.math.abs(previous)
                    (if (change >= 0) "+" else "") +
                        String.format(java.util.Locale("id", "ID"), "%.1f%%", change)
                }
            }
            row("Pendapatan periode sebelumnya", fmtRp(prevFin.revenueTotal), indent = 16f)
            row("Pertumbuhan pendapatan", growth(fin0.revenueTotal, prevFin.revenueTotal), indent = 16f)
            row("Laba bersih periode sebelumnya", fmtRp(prevFin.netProfit), indent = 16f)
            row("Pertumbuhan laba bersih", growth(fin0.netProfit, prevFin.netProfit), indent = 16f)
        }
        ensure(30f)
        canvas.drawText("Isi laporan: ringkasan, laba rugi, arus kas, posisi keuangan,", left, y, small); y += 15f
        canvas.drawText("rasio, catatan, dan lampiran rincian transaksi.", left, y, small); y += 10f

        section("II", "RINGKASAN TRANSAKSI")
        row("Nilai sewa (total tagihan)", fmtRp(total), isBold = true)
        row("Sudah diterima", fmtRp(paid), indent = 16f)
        row("Sisa tagihan (piutang)", fmtRp(sisa), indent = 16f)
        row("Transaksi belum lunas", "${rentals.count { it.sisa > 0 }} transaksi", indent = 16f)
        val bookingList = rentals.filter { it.status == RentalStatus.BOOKING }
        if (bookingList.isNotEmpty()) {
            row("Pesanan belum berjalan (Booking)", fmtRp(bookingList.sumOf { it.total }), indent = 16f)
            row(
                "Uang muka pesanan belum berjalan (kewajiban)",
                fmtRp(bookingList.sumOf { it.paidAmount }), indent = 32f
            )
            row(
                "Sewa sudah berjalan atau selesai",
                fmtRp(rentals.filter { it.status != RentalStatus.BOOKING }.sumOf { it.total }),
                indent = 16f
            )
        }

        section("III", "RINCIAN PEMASUKAN")
        row("Sewa barang", fmtRp(rentals.sumOf { it.subtotal }))
        if (extensionFees > 0) row("Biaya tambah hari", fmtRp(extensionFees))
        row("Ongkos antar dan COD", fmtRp(ongkosTotal))
        if (fees > 0) row("Denda dan biaya rusak", fmtRp(fees))
        if (discounts > 0) row("Diskon diberikan", "(" + fmtRp(discounts) + ")")
        y += 2f
        canvas.drawLine(left, y, right, y, linePaint); y += 3f
        canvas.drawLine(left, y, right, y, rulePaint); y += 18f
        row("Total nilai sewa", fmtRp(total), isBold = true)

        section("IV", "PEMBAGIAN UANG ONGKOS")
        row("Total ongkos ditagihkan", fmtRp(ongkosTotal))
        row("Bagian perusahaan ($ongkosCompanyPercent%)", fmtRp(ongkosCompany), indent = 16f)
        row("Bagian driver (${100 - ongkosCompanyPercent}%)", fmtRp(ongkosDriver), indent = 16f)

        section("V", "PER METODE PENYERAHAN")
        val colTrx = left + 210f
        val colNilai = left + 360f
        canvas.drawText("Metode", left, y, bold)
        canvas.drawText("Trx", colTrx, y, Paint(bold).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("Nilai", colNilai, y, amountBold)
        canvas.drawText("Ongkos", right, y, amountBold)
        y += 7f
        canvas.drawLine(left, y, right, y, linePaint); y += 18f
        for (method in Method.entries) {
            val list = rentals.filter { it.method == method }
            ensure(20f)
            canvas.drawText(method.label, left, y, ink)
            canvas.drawText(list.size.toString(), colTrx, y, Paint(ink).apply { textAlign = Paint.Align.CENTER })
            canvas.drawText(fmtRp(list.sumOf { it.total }), colNilai, y, amountPaint)
            canvas.drawText(fmtRp(list.sumOf { it.ongkos }), right, y, amountPaint)
            y += 19f
        }

        section("VI", "PENGELUARAN DAN LABA BERSIH")
        val expenseTotal = expenses.sumOf { it.amount }
        for ((category, list) in expenses.groupBy { it.category }) {
            row(category, fmtRp(list.sumOf { it.amount }), indent = 16f)
        }
        row("Total pengeluaran", fmtRp(expenseTotal), isBold = true)
        row("Bersih dari uang masuk", fmtRp(paid - expenseTotal - ongkosDriver), isBold = true)
        row("Bersih dari nilai sewa", fmtRp(total - expenseTotal - ongkosDriver), isBold = true)

        val fin = fin0
        fun pct(value: Double) = String.format(java.util.Locale("id", "ID"), "%.1f%%", value)
        section("VII", "LAPORAN LABA RUGI")
        row("Pendapatan sewa barang", fmtRp(fin.revenueRental))
        if (fin.revenueExtension > 0) row("Pendapatan tambah hari", fmtRp(fin.revenueExtension))
        row("Pendapatan ongkos antar dan COD", fmtRp(fin.revenueOngkos))
        if (fin.revenueFees > 0) row("Pendapatan denda dan biaya rusak", fmtRp(fin.revenueFees))
        if (fin.discounts > 0) row("Diskon diberikan", "(" + fmtRp(fin.discounts) + ")")
        row("Total pendapatan", fmtRp(fin.revenueTotal), isBold = true)
        row("Beban bagian driver dari ongkos", fmtRp(fin.ongkosDriver), indent = 16f)
        for ((category, amount) in fin.expensesByCategory) {
            row("Beban $category", fmtRp(amount), indent = 16f)
        }
        row("Total beban usaha", fmtRp(fin.expenseTotal + fin.ongkosDriver), isBold = true)
        row(if (fin.netProfit >= 0) "Laba bersih" else "Rugi bersih",
            fmtRp(fin.netProfit), isBold = true)
        row("Margin laba bersih", pct(fin.netMarginPercent))

        section("VIII", "ARUS KAS OPERASI")
        row("Penerimaan dari pelanggan", fmtRp(fin.cashReceived))
        row("termasuk DP diterima", fmtRp(fin.dpReceived), indent = 16f)
        row("Pembayaran biaya operasional", "(" + fmtRp(fin.expenseTotal) + ")")
        row("Bagian driver dari ongkos", "(" + fmtRp(fin.ongkosDriver) + ")")
        row("Kas bersih dari operasi", fmtRp(fin.cashFromOperations), isBold = true)

        section("IX", "POSISI KEUANGAN RINGKAS")
        row("Piutang usaha (sisa tagihan)", fmtRp(fin.receivables))
        row("Transaksi belum lunas", "${fin.unpaidCount} transaksi", indent = 16f)
        row("Deposit pelanggan dipegang (kewajiban)", fmtRp(fin.depositHeld))
        row(
            "Uang muka pesanan belum berjalan (kewajiban)",
            fmtRp(rentals.filter { it.status == RentalStatus.BOOKING }.sumOf { it.paidAmount })
        )
        row("Bagian driver dari ongkos ditagihkan", fmtRp(fin.ongkosDriver))

        section("X", "RASIO DAN INDIKATOR")
        row("Margin laba bersih", pct(fin.netMarginPercent))
        row("Tingkat penagihan", pct(fin.collectionPercent))
        row("Rasio beban terhadap pendapatan", pct(fin.expenseRatioPercent))
        row("Rata-rata nilai transaksi", fmtRp(fin.averageTransaction))

        section("XI", "CATATAN")
        row("Uang muka (DP) tercatat diterima", fmtRp(rentals.filter { it.dpPaid }.sumOf { minOf(it.dpAmount, it.paidAmount) }))
        row(
            "Deposit sedang dipegang",
            fmtRp(rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })
        )
        ensure(30f)
        canvas.drawText(
            "Deposit adalah titipan pelanggan dan tidak dihitung sebagai pemasukan",
            left, y, small
        ); y += 13f
        canvas.drawText("karena wajib dikembalikan saat barang kembali.", left, y, small); y += 13f
        canvas.drawText(
            "Laporan dibuat otomatis dari data yang dimasukkan pengguna. Bukan laporan",
            left, y, small
        ); y += 13f
        canvas.drawText(
            "audit dan bukan nasihat pajak. Periksa kembali angka sebelum dipakai",
            left, y, small
        ); y += 13f
        canvas.drawText(
            "untuk pengajuan, perjanjian, atau pembagian hasil.",
            left, y, small
        ); y += 24f

        // Appendix: transaction detail, still portrait and aligned.
        // The signature block closes the report after the appendix totals,
        // so no near-blank page is created between summary and appendix.
        newPage()
        canvas.drawText("LAMPIRAN: RINCIAN TRANSAKSI", pageWidth / 2f, y, subtitle); y += 18f
        canvas.drawText("Periode: $periodLabel", pageWidth / 2f, y, center); y += 16f
        canvas.drawLine(left, y, right, y, rulePaint); y += 20f
        // Fixed table columns that exactly fill the text width, Word style:
        // every cell wraps inside its own column, amounts right aligned.
        val colWidths = listOf(82f, 96f, 129f, 80f, 80f)
        val colX = mutableListOf<Float>()
        var acc = left
        for (w in colWidths) { colX.add(acc); acc += w }
        val cellPad = 4f
        val lineHeight = 15f
        fun tableHeader() {
            val top = y - 14f
            val headers = listOf("Kode", "Pelanggan", "Barang", "Total", "Sisa")
            headers.forEachIndexed { i, h ->
                if (i >= 3) {
                    canvas.drawText(h, colX[i] + colWidths[i] - cellPad, y, amountBold)
                } else {
                    canvas.drawText(h, colX[i] + cellPad, y, bold)
                }
            }
            y += 6f
            canvas.drawLine(left, y, right, y, rulePaint)
            for (x in colX) canvas.drawLine(x, top, x, y, linePaint)
            canvas.drawLine(right, top, right, y, linePaint)
            canvas.drawLine(left, top, right, top, linePaint)
            y += 17f
        }
        tableHeader()
        for (r in rentals) {
            val kodeLines = wrap(r.code, ink, colWidths[0] - cellPad * 2)
            val customerLines = wrap(r.customerName, ink, colWidths[1] - cellPad * 2) +
                listOf("${fmtDateShort(r.startDay)} - ${fmtDateShort(r.endDay)}") +
                listOf(r.method.label) +
                listOf(r.status.label)
            val barangLines = wrap(r.itemsDetailSummary(), ink, colWidths[2] - cellPad * 2)
            val rowLines = maxOf(kodeLines.size, customerLines.size, barangLines.size, 3)
            val rowHeight = rowLines * lineHeight + 8f
            if (y + rowHeight > pageHeight - 56f) { newPage(); tableHeader() }
            val rowTop = y - 12f
            kodeLines.forEachIndexed { i, line ->
                canvas.drawText(line, colX[0] + cellPad, y + i * lineHeight, ink)
            }
            customerLines.forEachIndexed { i, line ->
                canvas.drawText(line, colX[1] + cellPad, y + i * lineHeight, ink)
            }
            barangLines.forEachIndexed { i, line ->
                canvas.drawText(line, colX[2] + cellPad, y + i * lineHeight, ink)
            }
            val subPaint = Paint(amountPaint).apply { textSize = 9.5f }
            canvas.drawText(fmtRp(r.total), colX[3] + colWidths[3] - cellPad, y, amountPaint)
            canvas.drawText("ongkos", colX[3] + colWidths[3] - cellPad, y + lineHeight, subPaint)
            canvas.drawText(fmtRp(r.ongkos), colX[3] + colWidths[3] - cellPad, y + lineHeight * 2, subPaint)
            canvas.drawText(fmtRp(r.sisa), right - cellPad, y, amountPaint)
            canvas.drawText("dibayar", right - cellPad, y + lineHeight, subPaint)
            canvas.drawText(fmtRp(r.paidAmount), right - cellPad, y + lineHeight * 2, subPaint)
            y += rowHeight
            val rowBottom = y - 4f
            canvas.drawLine(left, rowBottom, right, rowBottom, linePaint)
            for (x in colX) canvas.drawLine(x, rowTop, x, rowBottom, linePaint)
            canvas.drawLine(right, rowTop, right, rowBottom, linePaint)
            y += 13f
        }
        y += 4f
        row("Total nilai sewa", fmtRp(total), isBold = true)
        row("Sudah diterima", fmtRp(paid))
        row("Sisa tagihan", fmtRp(sisa), isBold = true)

        ensure(96f)
        y += 18f
        canvas.drawText("Dibuat oleh,", right - 170f, y, ink); y += 56f
        canvas.drawLine(right - 170f, y, right, y, linePaint); y += 17f
        canvas.drawText(business.ifBlank { "SewaTrack" }, right - 170f, y, ink); y += 6f

        footer()
        doc.finishPage(page)
        val file = File(exportDir(context), "laporan-sewa-${stamp()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun writeBackup(context: Context, data: AppData): File {
        // Backups never carry secrets: no sync key, PIN hash, or pending auth.
        val safe = data.copy(settings = data.settings.copy(
            syncKey = "", ownerPinHash = "", pendingLegacyCode = "",
            pendingLegacyKey = "", pendingPkceVerifier = "",
            pendingGoogleHandoff = ""
        ))
        val file = File(exportDir(context),
            "backup-sewatrack-${System.currentTimeMillis()}.json")
        file.writeText(Json.dataToJson(safe).toString(2))
        return file
    }
}
