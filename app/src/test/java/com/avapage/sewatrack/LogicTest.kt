package com.avapage.sewatrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LogicTest {
    private val tenda = Item(id = "tenda", name = "Tenda", pricePerDay = 200_000, totalQty = 4)
    private val kursi = Item(id = "kursi", name = "Kursi", pricePerDay = 5_000, totalQty = 100)
    private val paket = Item(
        id = "paket", name = "Paket Hajatan", pricePerDay = 500_000,
        kind = ItemKind.PAKET,
        components = listOf(
            ItemComponent("tenda", "Tenda", 1),
            ItemComponent("kursi", "Kursi", 50)
        )
    )
    private val day = LocalDate.of(2026, 12, 20)

    private fun rental(
        lines: List<RentalLine>, status: RentalStatus = RentalStatus.BOOKING,
        start: LocalDate = day, end: LocalDate = day.plusDays(1)
    ) = Rental(
        id = "r" + lines.hashCode() + status + start,
        customerName = "Budi", startDay = start.toEpochDay(), endDay = end.toEpochDay(),
        lines = lines, status = status
    )

    @Test
    fun paketAvailabilityDerivedFromComponents() {
        val data = AppData(items = listOf(tenda, kursi, paket))
        // Kursi limits: 100 / 50 = 2 paket, tenda allows 4.
        assertEquals(2, data.availableOn(paket, day))
    }

    @Test
    fun rentingPaketBlocksSatuanAndViceVersa() {
        val paketLine = RentalLine(
            "paket", "Paket Hajatan", 2, 500_000,
            isPaket = true, components = paket.components
        )
        val data = AppData(
            items = listOf(tenda, kursi, paket),
            rentals = listOf(rental(listOf(paketLine)))
        )
        assertEquals(2, data.availableOn(tenda, day)) // 4 - 2 paket x 1
        assertEquals(0, data.availableOn(kursi, day)) // 100 - 2 x 50
        assertEquals(0, data.availableOn(paket, day))

        val satuanLine = RentalLine("kursi", "Kursi", 60, 5_000)
        val data2 = AppData(
            items = listOf(tenda, kursi, paket),
            rentals = listOf(rental(listOf(satuanLine)))
        )
        assertEquals(40, data2.availableOn(kursi, day))
        assertEquals(0, data2.availableOn(paket, day)) // 40 kursi cannot form a paket
    }

    @Test
    fun returnDateFreesStock() {
        val line = RentalLine("tenda", "Tenda", 4, 200_000)
        val data = AppData(
            items = listOf(tenda),
            rentals = listOf(rental(listOf(line), start = day, end = day.plusDays(2)))
        )
        assertEquals(0, data.availableOn(tenda, day))
        assertEquals(0, data.availableOn(tenda, day.plusDays(1)))
        assertEquals(4, data.availableOn(tenda, day.plusDays(2)))
    }

    @Test
    fun totalDpSisaAndExtensionStayConnected() {
        val r = Rental(
            customerName = "Budi",
            startDay = day.toEpochDay(), endDay = day.plusDays(2).toEpochDay(),
            lines = listOf(RentalLine("paket", "Paket Hajatan", 1, 500_000, isPaket = true, components = paket.components)),
            method = Method.ANTAR, ongkos = 50_000, discount = 25_000,
            dpPaid = true, dpAmount = 200_000, paidAmount = 200_000,
            extensionFee = 500_000,
            guarantee = Guarantee.DEPOSIT, depositAmount = 300_000
        )
        assertEquals(2L, r.days)
        assertEquals(1_000_000L, r.subtotal)
        // Deposit is held money, never part of the total.
        // Extension days already grow subtotal; extensionFee is history only.
        assertEquals(1_000_000L + 50_000L - 25_000L, r.total)
        assertEquals(r.total - 200_000L, r.sisa)
        assertFalse(r.lunas)
    }

    @Test
    fun overdueAndPartialReturn() {
        val line = RentalLine(
            "paket", "Paket Hajatan", 2, 500_000, returnedQty = 1,
            isPaket = true, components = paket.components
        )
        val r = rental(listOf(line), status = RentalStatus.KELUAR, start = day.minusDays(3), end = day.minusDays(1))
        assertTrue(r.isOverdue(now = day))
        assertFalse(r.allReturned)
        val data = AppData(items = listOf(tenda, kursi, paket), rentals = listOf(r))
        // One paket still out: 1 tenda and 50 kursi still at the customer.
        assertEquals(1, data.outToday(tenda))
        assertEquals(50, data.outToday(kursi))
        assertEquals(1, data.outToday(paket))
    }

    @Test
    fun updateOnlyWhenVersionCodeHigher() {
        assertTrue(Updater.isNewer(5, 4))
        assertFalse(Updater.isNewer(4, 4))
        assertFalse(Updater.isNewer(3, 4))
    }

    @Test
    fun maintenanceReducesAvailability() {
        val broken = tenda.copy(maintenanceQty = 3)
        val data = AppData(items = listOf(broken, kursi, paket))
        assertEquals(1, data.availableOn(broken, day))
        assertEquals(1, data.availableOn(paket, day))
    }

    @Test
    fun ownerPinHashVerifiesAndRoleDefaultsToOwner() {
        assertEquals(Role.OWNER, Settings().role)
        val stored = hashPin("1234")
        assertTrue(stored.startsWith("pbkdf2$"))
        assertTrue(verifyPin("1234", stored))
        assertFalse(verifyPin("9999", stored))
        assertTrue(verifyPin("1234", sha256Hex("1234"))) // legacy hash still works
    }

    @Test
    fun expensesFilterByPeriodAndReduceNet() {
        val data = AppData(expenses = listOf(
            Expense(title = "Bensin", amount = 50_000, day = day.toEpochDay()),
            Expense(title = "Servis", amount = 200_000, day = day.minusDays(40).toEpochDay()),
            Expense(title = "Dihapus", amount = 999_000, day = day.toEpochDay(), deleted = true)
        ))
        val month = data.expensesBetween(day.withDayOfMonth(1).toEpochDay())
        assertEquals(50_000L, month.sumOf { it.amount })
        assertEquals(250_000L, data.liveExpenses.sumOf { it.amount })
    }

    @Test
    fun financeReportCorporateFigures() {
        val r = rental(listOf(RentalLine("tenda", "Tenda", 1, 200_000)))
            .copy(ongkos = 50_000, discount = 10_000, paidAmount = 240_000,
                dpPaid = true, dpAmount = 100_000)
        val report = financeReport(
            listOf(r),
            listOf(Expense(title = "Bensin", category = "Transport", amount = 30_000)),
            ongkosCompanyPercent = 60
        )
        assertEquals(240_000L, report.revenueTotal)
        assertEquals(30_000L, report.ongkosCompany)
        assertEquals(20_000L, report.ongkosDriver)
        // Pendapatan perusahaan: tagihan dikurangi wajib setor driver.
        assertEquals(220_000L, report.companyRevenue)
        // Laba bersih: pendapatan - bagian driver - pengeluaran.
        assertEquals(190_000L, report.netProfit)
        assertEquals(190_000L, report.cashFromOperations)
        assertEquals(0L, report.receivables)
        assertEquals(100.0, report.collectionPercent, 0.01)
    }

    @Test
    fun expenseSourceSplitsCashFlowButNotProfit() {
        val r = rental(listOf(RentalLine("tenda", "Tenda", 1, 200_000)))
            .copy(paidAmount = 200_000)
        val report = financeReport(
            listOf(r),
            listOf(
                Expense(title = "Bensin", amount = 30_000, source = "INCOME"),
                Expense(title = "Servis", amount = 50_000, source = "CASH")
            ),
            ongkosCompanyPercent = 50
        )
        assertEquals(80_000L, report.expenseTotal)
        assertEquals(30_000L, report.expenseFromIncome)
        assertEquals(50_000L, report.expenseFromCash)
        // Laba dan kas operasi sama-sama dikurangi semua biaya.
        // Sumber dana hanya mencatat kantong uangnya.
        assertEquals(120_000L, report.netProfit)
        assertEquals(120_000L, report.cashFromOperations)
    }

    @Test
    fun financeReconciliationIdentities() {
        // Mixed period like a real review: finished, booking with DP, unpaid.
        val done = rental(listOf(RentalLine("tenda", "Tenda", 1, 100_000)))
            .copy(ongkos = 20_000, paidAmount = 120_000, status = RentalStatus.SELESAI)
        val booking = rental(listOf(RentalLine("kursi", "Kursi", 2, 50_000)))
            .copy(ongkos = 15_000, paidAmount = 30_000, dpPaid = true,
                dpAmount = 50_000, status = RentalStatus.BOOKING)
        val rentals = listOf(done, booking)
        val report = financeReport(
            rentals,
            listOf(Expense(title = "Bensin", category = "Transport", amount = 40_000)),
            ongkosCompanyPercent = 30
        )
        // Revenue breakdown sums to total revenue.
        assertEquals(
            report.revenueTotal,
            report.revenueRental + report.revenueExtension +
                report.revenueOngkos + report.revenueFees - report.discounts
        )
        // Ongkos split sums back to billed ongkos.
        assertEquals(35_000L, report.ongkosCompany + report.ongkosDriver)
        // Net profit identity.
        assertEquals(
            report.revenueTotal - report.ongkosDriver - report.expenseTotal,
            report.netProfit
        )
        // Cash identity.
        assertEquals(
            report.cashReceived - report.expenseTotal - report.ongkosDriver,
            report.cashFromOperations
        )
        // Receivables are exactly total minus paid.
        assertEquals(
            rentals.sumOf { it.total } - rentals.sumOf { it.paidAmount },
            report.receivables
        )
        // DP recorded never exceeds what was actually paid.
        assertEquals(30_000L, report.dpReceived)
    }

    @Test
    fun extensionNotDoubleChargedAndAggregateConflict() {
        val line = RentalLine("tenda", "Tenda", 1, 100_000)
        val extended = rental(listOf(line), start = day, end = day.plusDays(2))
            .copy(extensionFee = 100_000)
        assertEquals(200_000L, extended.total)
        val data = AppData(items = listOf(tenda, kursi, paket))
        val paketLine = RentalLine("paket", "Paket Hajatan", 2, 500_000,
            isPaket = true, components = paket.components)
        val kursiLine = RentalLine("kursi", "Kursi", 10, 5_000)
        val conflicts = data.aggregateConflicts(
            listOf(paketLine, kursiLine), day.toEpochDay(), day.plusDays(1).toEpochDay()
        )
        assertTrue(conflicts.any { it.contains("Kursi") })
    }

    @Test
    fun businessTimeZoneConvertsClockAndDate() {
        // 2026-12-23 17:14:24 UTC is already 24 Dec 00:14:24 in Jakarta.
        val ms = java.time.Instant.parse("2026-12-23T17:14:24Z").toEpochMilli()
        assertEquals("00.14.24 WIB", fmtClock(ms, "Asia/Jakarta"))
        assertEquals("01.14.24 WITA", fmtClock(ms, "Asia/Makassar"))
        assertEquals("02.14.24 WIT", fmtClock(ms, "Asia/Jayapura"))
        assertEquals(LocalDate.of(2026, 12, 24), AppTime.at(ms, "Asia/Jakarta").toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 23), AppTime.at(ms, "UTC").toLocalDate())
        // A bad stored zone must never crash the clock, it falls back to the phone.
        assertEquals(java.time.ZoneId.systemDefault(), AppTime.zone("Bukan/Zona"))
    }
}
