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
        context.startActivity(Intent.createChooser(intent, Lang.t("Buka laporan", "Open report")).apply {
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
        ) ?: throw IllegalStateException(Lang.t("Tidak bisa menulis ke folder Download", "Could not write to the Downloads folder"))
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: throw IllegalStateException(Lang.t("Tidak bisa menulis ke folder Download", "Could not write to the Downloads folder"))
        values.clear()
        values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return file.name
    }

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun stamp(): String = today().toString()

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
            Lang.t("Kode", "Code"), Lang.t("Customer", "Customer"), Lang.t("No WA", "WhatsApp no."),
            Lang.t("Barang", "Items"), Lang.t("Mulai", "Start"), Lang.t("Kembali", "Return"),
            Lang.t("Hari", "Days"), Lang.t("Metode", "Method"), Lang.t("Ongkos", "Delivery fee"),
            Lang.t("Ongkos Perusahaan", "Company share"), Lang.t("Ongkos Driver", "Driver share"),
            "Subtotal", Lang.t("Diskon", "Discount"), Lang.t("Denda+Rusak", "Late fee + damage"),
            "Total", Lang.t("DP", "Down payment"), Lang.t("Dibayar", "Paid"),
            Lang.t("Sisa", "Balance"), Lang.t("Jaminan", "Guarantee"), "Deposit", "Status"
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
                    cell is String && cell.startsWith("\u0001SUM(") ->
                        sheet.append("""<c r="$ref"$style><f>${cell.drop(1)}</f></c>""")
                    cell is Number -> sheet.append("""<c r="$ref"$style><v>$cell</v></c>""")
                    else -> sheet.append(
                        """<c r="$ref"$style t="inlineStr"><is><t xml:space="preserve">${xmlEscape(cell.toString().let { if (it.firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it })}</t></is></c>"""
                    )
                }
            }
            sheet.append("</row>")
        }
        rowXml(1, listOf(Lang.t("Laporan Keuangan ${business.ifBlank { "SewaTrack" }}", "Financial Report ${business.ifBlank { "SewaTrack" }}")), bold = true)
        rowXml(2, listOf(periodLabel))
        rowXml(3, headers, bold = true)
        rows.forEachIndexed { i, row -> rowXml(4 + i, row) }
        val totalRow = 4 + rows.size
        rowXml(
            totalRow,
            listOf("TOTAL", "", "", "", "", "", "", "",
                if (rows.isEmpty()) 0L else "\u0001SUM(I4:I${3 + rows.size})",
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
                    cell is String && cell.startsWith("\u0001SUM(") ->
                        summary.append("""<c r="$ref"$style><f>${cell.drop(1)}</f></c>""")
                    cell is Number -> summary.append("""<c r="$ref"$style><v>$cell</v></c>""")
                    else -> summary.append(
                        """<c r="$ref"$style t="inlineStr"><is><t xml:space="preserve">${xmlEscape(cell.toString().let { if (it.firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it })}</t></is></c>"""
                    )
                }
            }
            summary.append("</row>")
        }
        sRowXml(listOf(business.ifBlank { "SewaTrack" }.uppercase()), bold = true)
        sRowXml(listOf(Lang.t("LAPORAN KEUANGAN", "FINANCIAL REPORT")), bold = true)
        sRowXml(listOf(Lang.t("Periode: $periodLabel", "Period: $periodLabel")))
        sRowXml(listOf(Lang.t("Dibuat", "Generated"), fmtTimestamp(System.currentTimeMillis())))
        sRowXml(listOf(Lang.t("Jumlah transaksi", "Number of transactions"), rentals.size))
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("I. RINGKASAN", "I. SUMMARY")), bold = true)
        sRowXml(listOf(Lang.t("Nilai sewa (total tagihan)", "Rental value (total billed)"), totalAll), bold = true)
        sRowXml(listOf(Lang.t("    Sudah diterima", "    Amount received"), paidAll))
        sRowXml(listOf(Lang.t("    Sisa tagihan (piutang)", "    Outstanding balance (receivables)"), sisaAll))
        sRowXml(listOf(Lang.t("    Transaksi belum lunas", "    Unpaid transactions"), rentals.count { it.sisa > 0 }))
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("II. RINCIAN PEMASUKAN", "II. REVENUE BREAKDOWN")), bold = true)
        sRowXml(listOf(Lang.t("Sewa barang", "Equipment rental"), rentals.sumOf { it.subtotal }))
        sRowXml(listOf(Lang.t("Biaya tambah hari", "Extension fees"), rentals.sumOf { it.extensionFee }))
        sRowXml(listOf(Lang.t("Ongkos antar dan COD", "Delivery and COD fees"), ongkosTotal))
        sRowXml(listOf(Lang.t("Denda dan biaya rusak", "Late fees and damage charges"), rentals.sumOf { it.lateFee + it.damageFee }))
        sRowXml(listOf(Lang.t("Diskon diberikan", "Discounts given"), -rentals.sumOf { it.discount }))
        sRowXml(listOf(Lang.t("Total nilai sewa", "Total rental value"), totalAll), bold = true)
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("III. PEMBAGIAN UANG ONGKOS", "III. DELIVERY FEE SPLIT")), bold = true)
        sRowXml(listOf(Lang.t("Total ongkos ditagihkan", "Total delivery fees billed"), ongkosTotal))
        sRowXml(listOf(Lang.t("    Bagian perusahaan ($ongkosCompanyPercent%)", "    Company share ($ongkosCompanyPercent%)"), ongkosCompany))
        sRowXml(listOf(Lang.t("    Bagian driver (${100 - ongkosCompanyPercent}%)", "    Driver share (${100 - ongkosCompanyPercent}%)"), ongkosDriver))
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("IV. PER METODE PENYERAHAN", "IV. BY FULFILMENT METHOD")), bold = true)
        for (method in Method.entries) {
            val list = rentals.filter { it.method == method }
            sRowXml(listOf(Lang.t("${method.label} (${list.size} transaksi)", "${method.label} (${list.size} transactions)"), list.sumOf { it.total }))
            sRowXml(listOf(Lang.t("    Ongkos ${method.label}", "    Delivery fee, ${method.label}"), list.sumOf { it.ongkos }))
        }
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("V. PENGELUARAN DAN LABA BERSIH", "V. EXPENSES AND NET PROFIT")), bold = true)
        val expenseTotal = expenses.sumOf { it.amount }
        for ((category, list) in expenses.groupBy { it.category }) {
            sRowXml(listOf("    $category", list.sumOf { it.amount }))
        }
        sRowXml(listOf(Lang.t("Total pengeluaran", "Total expenses"), expenseTotal), bold = true)
        sRowXml(listOf(Lang.t("Bersih dari uang masuk", "Net of cash received"), paidAll - expenseTotal - ongkosDriver), bold = true)
        sRowXml(listOf(Lang.t("Bersih dari nilai sewa", "Net of rental value"), totalAll - expenseTotal - ongkosDriver), bold = true)
        sRowXml(listOf(""))
        val fin = financeReport(rentals, expenses, ongkosCompanyPercent,
            depositHeld = if (depositHeld >= 0) depositHeld else rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })
        sRowXml(listOf(Lang.t("VI. LAPORAN LABA RUGI", "VI. INCOME STATEMENT")), bold = true)
        sRowXml(listOf(Lang.t("Pendapatan sewa barang", "Equipment rental revenue"), fin.revenueRental))
        sRowXml(listOf(Lang.t("Pendapatan tambah hari", "Extension revenue"), fin.revenueExtension))
        sRowXml(listOf(Lang.t("Pendapatan ongkos antar dan COD", "Delivery and COD fee revenue"), fin.revenueOngkos))
        sRowXml(listOf(Lang.t("Pendapatan denda dan biaya rusak", "Late fee and damage revenue"), fin.revenueFees))
        sRowXml(listOf(Lang.t("Diskon diberikan", "Discounts given"), -fin.discounts))
        sRowXml(listOf(Lang.t("Total pendapatan", "Total revenue"), fin.revenueTotal), bold = true)
        sRowXml(listOf(Lang.t("Beban bagian driver dari ongkos", "Driver share of delivery fees"), fin.ongkosDriver))
        for ((category, amount) in fin.expensesByCategory) {
            sRowXml(listOf(Lang.t("Beban $category", "$category expense"), amount))
        }
        sRowXml(listOf(Lang.t("Total beban usaha", "Total operating expenses"), fin.expenseTotal + fin.ongkosDriver), bold = true)
        sRowXml(listOf(if (fin.netProfit >= 0) Lang.t("Laba bersih", "Net profit") else Lang.t("Rugi bersih", "Net loss"), fin.netProfit), bold = true)
        sRowXml(listOf(Lang.t("Margin laba bersih (%)", "Net profit margin (%)"), String.format(java.util.Locale.US, "%.1f", fin.netMarginPercent)))
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("VII. ARUS KAS OPERASI", "VII. OPERATING CASH FLOW")), bold = true)
        sRowXml(listOf(Lang.t("Penerimaan dari pelanggan", "Receipts from customers"), fin.cashReceived))
        sRowXml(listOf(Lang.t("    termasuk DP diterima", "    of which down payments received"), fin.dpReceived))
        sRowXml(listOf(Lang.t("Pembayaran biaya operasional", "Payment of operating expenses"), -fin.expenseTotal))
        sRowXml(listOf(Lang.t("Bagian driver dari ongkos", "Driver share of delivery fees"), -fin.ongkosDriver))
        sRowXml(listOf(Lang.t("Kas bersih dari operasi", "Net cash from operations"), fin.cashFromOperations), bold = true)
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("VIII. POSISI KEUANGAN RINGKAS", "VIII. SUMMARY FINANCIAL POSITION")), bold = true)
        sRowXml(listOf(Lang.t("Piutang usaha (sisa tagihan)", "Trade receivables (outstanding balance)"), fin.receivables))
        sRowXml(listOf(Lang.t("Transaksi belum lunas", "Unpaid transactions"), fin.unpaidCount))
        sRowXml(listOf(Lang.t("Deposit pelanggan dipegang (kewajiban)", "Customer deposits held (liability)"), fin.depositHeld))
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("IX. RASIO DAN INDIKATOR", "IX. RATIOS AND INDICATORS")), bold = true)
        sRowXml(listOf(Lang.t("Margin laba bersih (%)", "Net profit margin (%)"), String.format(java.util.Locale.US, "%.1f", fin.netMarginPercent)))
        sRowXml(listOf(Lang.t("Tingkat penagihan (%)", "Collection rate (%)"), String.format(java.util.Locale.US, "%.1f", fin.collectionPercent)))
        sRowXml(listOf(Lang.t("Rasio beban terhadap pendapatan (%)", "Expense to revenue ratio (%)"), String.format(java.util.Locale.US, "%.1f", fin.expenseRatioPercent)))
        sRowXml(listOf(Lang.t("Rata-rata nilai transaksi", "Average transaction value"), fin.averageTransaction))
        sRowXml(listOf(""))
        sRowXml(listOf(Lang.t("X. CATATAN", "X. NOTES")), bold = true)
        sRowXml(listOf(Lang.t("DP yang sudah dibayarkan", "Down payments received"), rentals.filter { it.dpPaid }.sumOf { it.dpAmount }))
        sRowXml(listOf(
            Lang.t("Deposit sedang dipegang (bukan pemasukan)", "Deposits currently held (not revenue)"),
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
            <sheets><sheet name="${Lang.t("Ringkasan", "Summary")}" sheetId="1" r:id="rId1"/><sheet name="${Lang.t("Transaksi", "Transactions")}" sheetId="2" r:id="rId3"/><sheet name="${Lang.t("Pengeluaran", "Expenses")}" sheetId="3" r:id="rId4"/></sheets></workbook>""".trimIndent()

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
                    cell is String && cell.startsWith("\u0001SUM(") ->
                        expenseSheet.append("<c r=\"$ref\"$style><f>${cell.drop(1)}</f></c>")
                    cell is Number -> expenseSheet.append("<c r=\"$ref\"$style><v>$cell</v></c>")
                    else -> expenseSheet.append(
                        "<c r=\"$ref\"$style t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(cell.toString().let { if (it.firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it })}</t></is></c>"
                    )
                }
            }
            expenseSheet.append("</row>")
        }
        eRowXml(1, listOf(Lang.t("Tanggal", "Date"), Lang.t("Untuk apa", "Description"), Lang.t("Kategori", "Category"), Lang.t("Nominal", "Amount"), Lang.t("Dicatat oleh", "Recorded by"), Lang.t("Catatan", "Note")), bold = true)
        expenses.sortedBy { it.day }.forEachIndexed { i, e ->
            eRowXml(2 + i, listOf(fmtDate(e.day), e.title, e.category, e.amount, e.createdBy, e.note))
        }
        eRowXml(2 + expenses.size, listOf("TOTAL", "", "",
            if (expenses.isEmpty()) 0L else "\u0001SUM(D2:D${1 + expenses.size})", "", ""), bold = true)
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
            canvas.drawText(Lang.t("Halaman $pageNum", "Page $pageNum"), right, pageHeight - 30f, Paint(small).apply { textAlign = Paint.Align.RIGHT })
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
        canvas.drawText(Lang.t("LAPORAN KEUANGAN", "FINANCIAL REPORT"), pageWidth / 2f, y, subtitle); y += 18f
        canvas.drawText(Lang.t("Periode: $periodLabel  •  ${rentals.size} transaksi", "Period: $periodLabel  •  ${rentals.size} transactions"), pageWidth / 2f, y, center); y += 15f
        canvas.drawText(Lang.t("Dibuat ${fmtTimestamp(System.currentTimeMillis())}", "Generated ${fmtTimestamp(System.currentTimeMillis())}"), pageWidth / 2f, y, center); y += 16f
        canvas.drawLine(left, y, right, y, rulePaint); y += 3f
        canvas.drawLine(left, y, right, y, linePaint); y += 8f

        val fin0 = financeReport(rentals, expenses, ongkosCompanyPercent,
            depositHeld = if (depositHeld >= 0) depositHeld else rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })
        val prevFin = if (hasPrev) financeReport(
            prevRentals, prevExpenses, ongkosCompanyPercent, depositHeld = 0
        ) else null
        fun pct0(value: Double) = String.format(if (Lang.en) java.util.Locale.US else java.util.Locale("id", "ID"), "%.1f%%", value)
        section("I", Lang.t("RINGKASAN EKSEKUTIF", "EXECUTIVE SUMMARY"))
        row(Lang.t("Total pendapatan", "Total revenue"), fmtRp(fin0.revenueTotal), isBold = true)
        row(if (fin0.netProfit >= 0) Lang.t("Laba bersih", "Net profit") else Lang.t("Rugi bersih", "Net loss"),
            fmtRp(fin0.netProfit), isBold = true)
        row(Lang.t("Margin laba bersih", "Net profit margin"), pct0(fin0.netMarginPercent), indent = 16f)
        row(Lang.t("Kas bersih dari operasi", "Net cash from operations"), fmtRp(fin0.cashFromOperations), isBold = true)
        row(Lang.t("Piutang usaha", "Trade receivables"), fmtRp(fin0.receivables), indent = 16f)
        row(Lang.t("Tingkat penagihan", "Collection rate"), pct0(fin0.collectionPercent), indent = 16f)
        if (prevFin != null) {
            fun growth(current: Long, previous: Long): String = when {
                previous == 0L -> if (current == 0L) "-" else Lang.t("Baru (tanpa pembanding)", "New (no comparison)")
                else -> {
                    val change = (current - previous) * 100.0 /
                        kotlin.math.abs(previous)
                    (if (change >= 0) "+" else "") +
                        String.format(if (Lang.en) java.util.Locale.US else java.util.Locale("id", "ID"), "%.1f%%", change)
                }
            }
            row(Lang.t("Pendapatan periode sebelumnya", "Revenue, previous period"), fmtRp(prevFin.revenueTotal), indent = 16f)
            row(Lang.t("Pertumbuhan pendapatan", "Revenue growth"), growth(fin0.revenueTotal, prevFin.revenueTotal), indent = 16f)
            row(Lang.t("Laba bersih periode sebelumnya", "Net profit, previous period"), fmtRp(prevFin.netProfit), indent = 16f)
            row(Lang.t("Pertumbuhan laba bersih", "Net profit growth"), growth(fin0.netProfit, prevFin.netProfit), indent = 16f)
        }
        ensure(30f)
        canvas.drawText(Lang.t("Isi laporan: ringkasan, laba rugi, arus kas, posisi keuangan,", "Contents: summary, income statement, cash flow, financial position,"), left, y, small); y += 15f
        canvas.drawText(Lang.t("rasio, catatan, dan lampiran rincian transaksi.", "ratios, notes, and the transaction detail appendix."), left, y, small); y += 10f

        section("II", Lang.t("RINGKASAN TRANSAKSI", "TRANSACTION SUMMARY"))
        row(Lang.t("Nilai sewa (total tagihan)", "Rental value (total billed)"), fmtRp(total), isBold = true)
        row(Lang.t("Sudah diterima", "Amount received"), fmtRp(paid), indent = 16f)
        row(Lang.t("Sisa tagihan (piutang)", "Outstanding balance (receivables)"), fmtRp(sisa), indent = 16f)
        row(Lang.t("Transaksi belum lunas", "Unpaid transactions"), Lang.t("${rentals.count { it.sisa > 0 }} transaksi", "${rentals.count { it.sisa > 0 }} transactions"), indent = 16f)
        val bookingList = rentals.filter { it.status == RentalStatus.BOOKING }
        if (bookingList.isNotEmpty()) {
            row(Lang.t("Pesanan belum berjalan (Booking)", "Bookings not yet started"), fmtRp(bookingList.sumOf { it.total }), indent = 16f)
            row(
                Lang.t("Uang muka pesanan belum berjalan (kewajiban)", "Down payments on bookings not yet started (liability)"),
                fmtRp(bookingList.sumOf { it.paidAmount }), indent = 32f
            )
            row(
                Lang.t("Sewa sudah berjalan atau selesai", "Rentals in progress or completed"),
                fmtRp(rentals.filter { it.status != RentalStatus.BOOKING }.sumOf { it.total }),
                indent = 16f
            )
        }

        section("III", Lang.t("RINCIAN PEMASUKAN", "REVENUE BREAKDOWN"))
        row(Lang.t("Sewa barang", "Equipment rental"), fmtRp(rentals.sumOf { it.subtotal }))
        if (extensionFees > 0) row(Lang.t("Biaya tambah hari", "Extension fees"), fmtRp(extensionFees))
        row(Lang.t("Ongkos antar dan COD", "Delivery and COD fees"), fmtRp(ongkosTotal))
        if (fees > 0) row(Lang.t("Denda dan biaya rusak", "Late fees and damage charges"), fmtRp(fees))
        if (discounts > 0) row(Lang.t("Diskon diberikan", "Discounts given"), "(" + fmtRp(discounts) + ")")
        y += 2f
        canvas.drawLine(left, y, right, y, linePaint); y += 3f
        canvas.drawLine(left, y, right, y, rulePaint); y += 18f
        row(Lang.t("Total nilai sewa", "Total rental value"), fmtRp(total), isBold = true)

        section("IV", Lang.t("PEMBAGIAN UANG ONGKOS", "DELIVERY FEE SPLIT"))
        row(Lang.t("Total ongkos ditagihkan", "Total delivery fees billed"), fmtRp(ongkosTotal))
        row(Lang.t("Bagian perusahaan ($ongkosCompanyPercent%)", "Company share ($ongkosCompanyPercent%)"), fmtRp(ongkosCompany), indent = 16f)
        row(Lang.t("Bagian driver (${100 - ongkosCompanyPercent}%)", "Driver share (${100 - ongkosCompanyPercent}%)"), fmtRp(ongkosDriver), indent = 16f)

        section("V", Lang.t("PER METODE PENYERAHAN", "BY FULFILMENT METHOD"))
        val colTrx = left + 210f
        val colNilai = left + 360f
        canvas.drawText(Lang.t("Metode", "Method"), left, y, bold)
        canvas.drawText(Lang.t("Trx", "Txn"), colTrx, y, Paint(bold).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText(Lang.t("Nilai", "Value"), colNilai, y, amountBold)
        canvas.drawText(Lang.t("Ongkos", "Delivery fee"), right, y, amountBold)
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

        section("VI", Lang.t("PENGELUARAN DAN LABA BERSIH", "EXPENSES AND NET PROFIT"))
        val expenseTotal = expenses.sumOf { it.amount }
        for ((category, list) in expenses.groupBy { it.category }) {
            row(category, fmtRp(list.sumOf { it.amount }), indent = 16f)
        }
        row(Lang.t("Total pengeluaran", "Total expenses"), fmtRp(expenseTotal), isBold = true)
        row(Lang.t("Bersih dari uang masuk", "Net of cash received"), fmtRp(paid - expenseTotal - ongkosDriver), isBold = true)
        row(Lang.t("Bersih dari nilai sewa", "Net of rental value"), fmtRp(total - expenseTotal - ongkosDriver), isBold = true)

        val fin = fin0
        fun pct(value: Double) = String.format(if (Lang.en) java.util.Locale.US else java.util.Locale("id", "ID"), "%.1f%%", value)
        section("VII", Lang.t("LAPORAN LABA RUGI", "INCOME STATEMENT"))
        row(Lang.t("Pendapatan sewa barang", "Equipment rental revenue"), fmtRp(fin.revenueRental))
        if (fin.revenueExtension > 0) row(Lang.t("Pendapatan tambah hari", "Extension revenue"), fmtRp(fin.revenueExtension))
        row(Lang.t("Pendapatan ongkos antar dan COD", "Delivery and COD fee revenue"), fmtRp(fin.revenueOngkos))
        if (fin.revenueFees > 0) row(Lang.t("Pendapatan denda dan biaya rusak", "Late fee and damage revenue"), fmtRp(fin.revenueFees))
        if (fin.discounts > 0) row(Lang.t("Diskon diberikan", "Discounts given"), "(" + fmtRp(fin.discounts) + ")")
        row(Lang.t("Total pendapatan", "Total revenue"), fmtRp(fin.revenueTotal), isBold = true)
        row(Lang.t("Beban bagian driver dari ongkos", "Driver share of delivery fees"), fmtRp(fin.ongkosDriver), indent = 16f)
        for ((category, amount) in fin.expensesByCategory) {
            row(Lang.t("Beban $category", "$category expense"), fmtRp(amount), indent = 16f)
        }
        row(Lang.t("Total beban usaha", "Total operating expenses"), fmtRp(fin.expenseTotal + fin.ongkosDriver), isBold = true)
        row(if (fin.netProfit >= 0) Lang.t("Laba bersih", "Net profit") else Lang.t("Rugi bersih", "Net loss"),
            fmtRp(fin.netProfit), isBold = true)
        row(Lang.t("Margin laba bersih", "Net profit margin"), pct(fin.netMarginPercent))

        section("VIII", Lang.t("ARUS KAS OPERASI", "OPERATING CASH FLOW"))
        row(Lang.t("Penerimaan dari pelanggan", "Receipts from customers"), fmtRp(fin.cashReceived))
        row(Lang.t("termasuk DP diterima", "of which down payments received"), fmtRp(fin.dpReceived), indent = 16f)
        row(Lang.t("Pembayaran biaya operasional", "Payment of operating expenses"), "(" + fmtRp(fin.expenseTotal) + ")")
        row(Lang.t("Bagian driver dari ongkos", "Driver share of delivery fees"), "(" + fmtRp(fin.ongkosDriver) + ")")
        row(Lang.t("Kas bersih dari operasi", "Net cash from operations"), fmtRp(fin.cashFromOperations), isBold = true)

        section("IX", Lang.t("POSISI KEUANGAN RINGKAS", "SUMMARY FINANCIAL POSITION"))
        row(Lang.t("Piutang usaha (sisa tagihan)", "Trade receivables (outstanding balance)"), fmtRp(fin.receivables))
        row(Lang.t("Transaksi belum lunas", "Unpaid transactions"), Lang.t("${fin.unpaidCount} transaksi", "${fin.unpaidCount} transactions"), indent = 16f)
        row(Lang.t("Deposit pelanggan dipegang (kewajiban)", "Customer deposits held (liability)"), fmtRp(fin.depositHeld))
        row(
            Lang.t("Uang muka pesanan belum berjalan (kewajiban)", "Down payments on bookings not yet started (liability)"),
            fmtRp(rentals.filter { it.status == RentalStatus.BOOKING }.sumOf { it.paidAmount })
        )
        row(Lang.t("Bagian driver dari ongkos ditagihkan", "Driver share of delivery fees billed"), fmtRp(fin.ongkosDriver))

        section("X", Lang.t("RASIO DAN INDIKATOR", "RATIOS AND INDICATORS"))
        row(Lang.t("Margin laba bersih", "Net profit margin"), pct(fin.netMarginPercent))
        row(Lang.t("Tingkat penagihan", "Collection rate"), pct(fin.collectionPercent))
        row(Lang.t("Rasio beban terhadap pendapatan", "Expense to revenue ratio"), pct(fin.expenseRatioPercent))
        row(Lang.t("Rata-rata nilai transaksi", "Average transaction value"), fmtRp(fin.averageTransaction))

        section("XI", Lang.t("CATATAN", "NOTES"))
        row(Lang.t("Uang muka (DP) tercatat diterima", "Down payments recorded as received"), fmtRp(rentals.filter { it.dpPaid }.sumOf { minOf(it.dpAmount, it.paidAmount) }))
        row(
            Lang.t("Deposit sedang dipegang", "Deposits currently held"),
            fmtRp(rentals.filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount })
        )
        ensure(30f)
        canvas.drawText(
            Lang.t("Deposit adalah titipan pelanggan dan tidak dihitung sebagai pemasukan", "Deposits are held on behalf of customers and are not counted as revenue"),
            left, y, small
        ); y += 13f
        canvas.drawText(Lang.t("karena wajib dikembalikan saat barang kembali.", "because they must be returned when the items come back."), left, y, small); y += 13f
        canvas.drawText(
            Lang.t("Laporan dibuat otomatis dari data yang dimasukkan pengguna. Bukan laporan", "This report is generated automatically from data entered by the user. It is not"),
            left, y, small
        ); y += 13f
        canvas.drawText(
            Lang.t("audit dan bukan nasihat pajak. Periksa kembali angka sebelum dipakai", "an audit and not tax advice. Please recheck the figures before using them"),
            left, y, small
        ); y += 13f
        canvas.drawText(
            Lang.t("untuk pengajuan, perjanjian, atau pembagian hasil.", "for filings, agreements, or profit sharing."),
            left, y, small
        ); y += 24f

        // Appendix: transaction detail, still portrait and aligned.
        // The signature block closes the report after the appendix totals,
        // so no near-blank page is created between summary and appendix.
        newPage()
        canvas.drawText(Lang.t("LAMPIRAN: RINCIAN TRANSAKSI", "APPENDIX: TRANSACTION DETAIL"), pageWidth / 2f, y, subtitle); y += 18f
        canvas.drawText(Lang.t("Periode: $periodLabel", "Period: $periodLabel"), pageWidth / 2f, y, center); y += 16f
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
            val headers = listOf(Lang.t("Kode", "Code"), Lang.t("Pelanggan", "Customer"), Lang.t("Barang", "Items"), "Total", Lang.t("Sisa", "Balance"))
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
            canvas.drawText(Lang.t("ongkos", "delivery fee"), colX[3] + colWidths[3] - cellPad, y + lineHeight, subPaint)
            canvas.drawText(fmtRp(r.ongkos), colX[3] + colWidths[3] - cellPad, y + lineHeight * 2, subPaint)
            canvas.drawText(fmtRp(r.sisa), right - cellPad, y, amountPaint)
            canvas.drawText(Lang.t("dibayar", "paid"), right - cellPad, y + lineHeight, subPaint)
            canvas.drawText(fmtRp(r.paidAmount), right - cellPad, y + lineHeight * 2, subPaint)
            y += rowHeight
            val rowBottom = y - 4f
            canvas.drawLine(left, rowBottom, right, rowBottom, linePaint)
            for (x in colX) canvas.drawLine(x, rowTop, x, rowBottom, linePaint)
            canvas.drawLine(right, rowTop, right, rowBottom, linePaint)
            y += 13f
        }
        y += 4f
        row(Lang.t("Total nilai sewa", "Total rental value"), fmtRp(total), isBold = true)
        row(Lang.t("Sudah diterima", "Amount received"), fmtRp(paid))
        row(Lang.t("Sisa tagihan", "Outstanding balance"), fmtRp(sisa), isBold = true)

        ensure(96f)
        y += 18f
        canvas.drawText(Lang.t("Dibuat oleh,", "Prepared by,"), right - 170f, y, ink); y += 56f
        canvas.drawLine(right - 170f, y, right, y, linePaint); y += 17f
        canvas.drawText(business.ifBlank { "SewaTrack" }, right - 170f, y, ink); y += 6f

        footer()
        doc.finishPage(page)
        val file = File(exportDir(context), "laporan-sewa-${stamp()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun writeInventoryPdf(context: Context, data: AppData): File {
        // Formal portrait A4 inventory report, same house style as the
        // financial report: all black, Times New Roman, double rule header.
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val left = 48f
        val right = pageWidth - 48f
        val times = android.graphics.Typeface.create("times new roman", android.graphics.Typeface.NORMAL)
        val timesBold = android.graphics.Typeface.create("times new roman", android.graphics.Typeface.BOLD)
        val ink = Paint().apply {
            color = android.graphics.Color.BLACK; textSize = 12f; isAntiAlias = true; typeface = times
        }
        val bold = Paint(ink).apply { typeface = timesBold }
        val title = Paint(ink).apply { textSize = 14f; typeface = timesBold; textAlign = Paint.Align.CENTER }
        val subtitle = Paint(ink).apply { textSize = 12f; typeface = timesBold; textAlign = Paint.Align.CENTER }
        val center = Paint(ink).apply { textAlign = Paint.Align.CENTER }
        val small = Paint(ink)
        val cell = Paint(ink).apply { textSize = 11f }
        val cellBold = Paint(cell).apply { typeface = timesBold }
        val headCell = Paint(cell).apply { typeface = timesBold; textSize = 10f }
        val linePaint = Paint().apply { color = android.graphics.Color.BLACK; strokeWidth = 0.7f }
        val rulePaint = Paint().apply { color = android.graphics.Color.BLACK; strokeWidth = 1.4f }
        val amountPaint = Paint(ink).apply { textAlign = Paint.Align.RIGHT }
        val amountBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 56f

        fun footer() {
            canvas.drawText(Lang.t("Halaman $pageNum", "Page $pageNum"), right, pageHeight - 30f,
                Paint(small).apply { textAlign = Paint.Align.RIGHT })
            canvas.drawText("SewaTrack", left, pageHeight - 30f, small)
        }
        fun newPage() {
            footer(); doc.finishPage(page); pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas; y = 56f
        }
        fun ensure(space: Float) { if (y + space > pageHeight - 56f) newPage() }
        fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            val lines = mutableListOf<String>()
            var current = ""
            for (word in text.split(" ")) {
                var w = word
                while (paint.measureText(w) > maxWidth && w.length > 1) {
                    var cut = w.length - 1
                    while (cut > 1 && paint.measureText(w.substring(0, cut)) > maxWidth) cut--
                    if (current.isNotEmpty()) { lines.add(current); current = "" }
                    lines.add(w.substring(0, cut)); w = w.substring(cut)
                }
                val candidate = if (current.isEmpty()) w else "$current $w"
                if (paint.measureText(candidate) <= maxWidth) current = candidate
                else { if (current.isNotEmpty()) lines.add(current); current = w }
            }
            if (current.isNotEmpty()) lines.add(current)
            return lines.ifEmpty { listOf("") }
        }
        fun row(label: String, amount: String, isBold: Boolean = false, indent: Float = 0f) {
            ensure(20f)
            canvas.drawText(label, left + indent, y, if (isBold) bold else ink)
            var x = left + indent + (if (isBold) bold else ink).measureText(label) + 8f
            while (x < right - 130f) { canvas.drawCircle(x, y - 3f, 0.8f, linePaint); x += 7f }
            canvas.drawText(amount, right, y, if (isBold) amountBold else amountPaint)
            y += 21f
        }
        fun section(number: String, name: String) {
            ensure(40f); y += 12f
            canvas.drawText("$number.  $name", left, y, bold); y += 7f
            canvas.drawLine(left, y, right, y, linePaint); y += 18f
        }
        // One table row: cells left aligned, numeric columns right aligned
        // through rightCols (column index to right edge offset list).
        fun tableHeader(cols: List<Pair<String, Float>>) {
            ensure(34f)
            var x = left
            for ((label, w) in cols) {
                val lines = wrap(label.uppercase(), headCell, w - 8f)
                lines.forEachIndexed { i, line ->
                    canvas.drawText(line, x + 4f, y + i * 12f, headCell)
                }
                x += w
            }
            y += if (cols.any { wrap(it.first.uppercase(), headCell, it.second - 8f).size > 1 }) 26f else 14f
            canvas.drawLine(left, y - 10f, right, y - 10f, linePaint)
            y += 4f
        }
        fun tableRow(cells: List<String>, cols: List<Pair<String, Float>>, rightAlign: Set<Int>) {
            val wrapped = cells.mapIndexed { i, text -> wrap(text, cell, cols[i].second - 8f) }
            val height = (wrapped.maxOf { it.size } * 14f) + 6f
            ensure(height + 6f)
            var x = left
            wrapped.forEachIndexed { i, lines ->
                lines.forEachIndexed { j, line ->
                    if (i in rightAlign) {
                        canvas.drawText(line, x + cols[i].second - 4f, y + j * 14f,
                            Paint(cell).apply { textAlign = Paint.Align.RIGHT })
                    } else {
                        canvas.drawText(line, x + 4f, y + j * 14f, cell)
                    }
                }
                x += cols[i].second
            }
            y += height
            canvas.drawLine(left, y - 12f, right, y - 12f,
                Paint(linePaint).apply { strokeWidth = 0.4f })
            y += 2f
        }

        val business = data.settings.businessName.ifBlank { "SewaTrack" }
        val satuan = data.liveItems.filter { !it.isPaket }
        val paket = data.liveItems.filter { it.isPaket }
        val totalUnits = satuan.sumOf { it.totalQty }
        val outUnits = satuan.sumOf { data.outToday(it) }
        val maintenance = satuan.sumOf { it.maintenanceQty }
        val availableUnits = satuan.sumOf { data.availableOn(it, today()) }
        val potentialPerDay = satuan.sumOf { it.pricePerDay * it.totalQty }

        canvas.drawText(business.uppercase(), pageWidth / 2f, y, title); y += 22f
        canvas.drawText(Lang.t("LAPORAN INVENTORY BARANG", "ITEM INVENTORY REPORT"), pageWidth / 2f, y, subtitle); y += 18f
        canvas.drawText(
            Lang.t("Per ${fmtDate(today().toEpochDay())}  •  ${data.liveItems.size} jenis barang",
                "As of ${fmtDate(today().toEpochDay())}  •  ${data.liveItems.size} item types"),
            pageWidth / 2f, y, center); y += 15f
        canvas.drawText(Lang.t("Dibuat ${fmtTimestamp(System.currentTimeMillis())}",
            "Generated ${fmtTimestamp(System.currentTimeMillis())}"), pageWidth / 2f, y, center); y += 16f
        canvas.drawLine(left, y, right, y, rulePaint); y += 3f
        canvas.drawLine(left, y, right, y, linePaint); y += 8f

        section("I", Lang.t("RINGKASAN STOK", "STOCK SUMMARY"))
        row(Lang.t("Jenis barang satuan", "Individual item types"), satuan.size.toString())
        row(Lang.t("Jenis paket", "Package types"), paket.size.toString())
        row(Lang.t("Total unit dimiliki", "Total units owned"), totalUnits.toString(), isBold = true)
        row(Lang.t("Sedang keluar di customer", "Currently out with customers"), outUnits.toString(), indent = 16f)
        row(Lang.t("Rusak / perawatan", "Damaged / maintenance"), maintenance.toString(), indent = 16f)
        row(Lang.t("Tersedia hari ini", "Available today"), availableUnits.toString(), indent = 16f)
        row(Lang.t("Potensi sewa per hari (semua unit satuan tersewa)",
            "Rental potential per day (all individual units rented)"), fmtRp(potentialPerDay), isBold = true)

        section("II", Lang.t("BARANG SATUAN", "INDIVIDUAL ITEMS"))
        if (satuan.isEmpty()) {
            canvas.drawText(Lang.t("Belum ada barang satuan.", "No individual items yet."), left, y, ink); y += 20f
        } else {
            val cols = listOf(
                Lang.t("Nama barang", "Item") to 138f,
                Lang.t("Kategori", "Category") to 66f,
                Lang.t("Harga / hari", "Price / day") to 82f,
                Lang.t("Total", "Total") to 42f,
                Lang.t("Keluar", "Out") to 48f,
                Lang.t("Perawatan", "Maint.") to 62f,
                Lang.t("Sisa", "Left") to 61f
            )
            tableHeader(cols)
            for (item in satuan) {
                tableRow(
                    listOf(
                        item.name, item.category.ifBlank { "-" }, fmtRp(item.pricePerDay),
                        item.totalQty.toString(), data.outToday(item).toString(),
                        item.maintenanceQty.toString(), data.availableOn(item, today()).toString()
                    ), cols, setOf(2, 3, 4, 5, 6)
                )
            }
            ensure(24f)
            canvas.drawText(Lang.t("Jumlah", "Total"), left + 4f, y, cellBold)
            val totals = listOf(totalUnits, outUnits, maintenance, availableUnits)
            var tx = left + cols.take(3).sumOf { it.second.toDouble() }.toFloat()
            totals.forEachIndexed { i, value ->
                val w = cols[3 + i].second
                canvas.drawText(value.toString(), tx + w - 4f, y,
                    Paint(cellBold).apply { textAlign = Paint.Align.RIGHT })
                tx += w
            }
            y += 8f
            canvas.drawLine(left, y, right, y, linePaint); y += 16f
        }

        if (paket.isNotEmpty()) {
            section("III", Lang.t("PAKET", "PACKAGES"))
            val cols = listOf(
                Lang.t("Nama paket", "Package") to 138f,
                Lang.t("Harga / paket / hari", "Price / package / day") to 110f,
                Lang.t("Isi paket", "Contents") to 145f,
                Lang.t("Keluar", "Out") to 48f,
                Lang.t("Bisa dibuat", "Can form") to 58f
            )
            tableHeader(cols)
            for (item in paket) {
                tableRow(
                    listOf(
                        item.name, fmtRp(item.pricePerDay), item.compositionSummary(),
                        data.outToday(item).toString(), data.availableOn(item, today()).toString()
                    ), cols, setOf(1, 3, 4)
                )
            }
        }

        val noted = data.liveItems.filter { it.note.isNotBlank() }
        if (noted.isNotEmpty()) {
            section(if (paket.isNotEmpty()) "IV" else "III",
                Lang.t("CATATAN KONDISI", "CONDITION NOTES"))
            for (item in noted) {
                for (line in wrap("${item.name}: ${item.note}", ink, right - left)) {
                    ensure(18f)
                    canvas.drawText(line, left, y, ink); y += 17f
                }
            }
        }

        ensure(30f); y += 10f
        for (line in wrap(
            Lang.t("Sisa dan bisa dibuat dihitung per hari ini dari transaksi yang berjalan. Angka berubah mengikuti booking, barang keluar, dan pengembalian.",
                "Left and can-form figures are calculated for today from active rentals. They change with bookings, items going out, and returns."),
            small, right - left)) {
            canvas.drawText(line, left, y, small); y += 15f
        }

        ensure(96f); y += 18f
        canvas.drawText(Lang.t("Dibuat oleh,", "Prepared by,"), right - 170f, y, ink); y += 56f
        canvas.drawLine(right - 170f, y, right, y, linePaint); y += 17f
        canvas.drawText(business, right - 170f, y, ink); y += 6f

        footer()
        doc.finishPage(page)
        val file = File(exportDir(context), "laporan-inventory-${stamp()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun writeBackup(context: Context, data: AppData): File {
        // Backups never carry secrets: no sync key, PIN hash, or pending auth.
        val safe = data.copy(settings = data.settings.copy(
            syncKey = "", deviceToken = "", ownerPinHash = "", pendingLegacyCode = "",
            pendingLegacyKey = "", pendingPkceVerifier = "",
            pendingGoogleHandoff = ""
        ))
        val file = File(exportDir(context),
            "backup-sewatrack-${System.currentTimeMillis()}.json")
        file.writeText(Json.dataToJson(safe).toString(2))
        return file
    }
}
