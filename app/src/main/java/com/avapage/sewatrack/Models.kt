package com.avapage.sewatrack

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
fun nowMs(): Long = System.currentTimeMillis()

/**
 * Business timezone. Blank means follow this phone. A fixed zone keeps the
 * home clock, today, overdue checks, timestamps, and reminders aligned on
 * every synced phone, even when a phone travels to another timezone.
 */
object AppTime {
    var zoneId: String = ""

    fun zone(id: String = zoneId): ZoneId =
        if (id.isBlank()) ZoneId.systemDefault()
        else runCatching { ZoneId.of(id) }.getOrDefault(ZoneId.systemDefault())

    fun now(id: String = zoneId): ZonedDateTime = ZonedDateTime.now(zone(id))
    fun at(ms: Long, id: String = zoneId): ZonedDateTime =
        Instant.ofEpochMilli(ms).atZone(zone(id))

    fun today(id: String = zoneId): LocalDate = now(id).toLocalDate()
    fun minuteNow(id: String = zoneId): Int = now(id).let { it.hour * 60 + it.minute }

    fun label(id: String = zoneId): String = when (zone(id).id) {
        "Asia/Jakarta" -> "WIB"
        "Asia/Makassar" -> "WITA"
        "Asia/Jayapura" -> "WIT"
        "UTC", "Etc/UTC", "GMT", "Etc/GMT" -> "UTC"
        else -> {
            val offset = now(id).offset.toString().replace("Z", "+00:00")
            "UTC$offset"
        }
    }
}

fun today(): LocalDate = AppTime.today()

enum class Method(private val idLabel: String, private val enLabel: String) {
    ANTAR("Diantar", "Delivered"), COD("COD", "Cash on delivery"),
    AMBIL("Ambil sendiri", "Self pickup");
    val label: String get() = Lang.t(idLabel, enLabel)
}

enum class Guarantee(private val idLabel: String, private val enLabel: String) {
    NONE("Tidak ada", "None"), KTP("KTP", "ID card (KTP)"),
    SIM("SIM", "Driving licence (SIM)"), KTM("KTM", "Student card (KTM)"),
    DEPOSIT("Deposit", "Deposit"), LAINNYA("Lainnya", "Other");
    val label: String get() = Lang.t(idLabel, enLabel)
}

enum class ItemKind(private val idLabel: String, private val enLabel: String) {
    SATUAN("Satuan", "Unit"), PAKET("Paket", "Package");
    val label: String get() = Lang.t(idLabel, enLabel)
}

data class ItemComponent(
    val itemId: String = "",
    val itemName: String = "",
    val qtyPerUnit: Int = 1
)

enum class RentalStatus(private val idLabel: String, private val enLabel: String) {
    BOOKING("Booking", "Booking"), KELUAR("Sedang disewa", "Out on rent"),
    SELESAI("Selesai", "Completed"), BATAL("Batal", "Cancelled");
    val label: String get() = Lang.t(idLabel, enLabel)
}

enum class Role(private val idLabel: String, private val enLabel: String) {
    OWNER("Owner", "Owner"), EMPLOYEE("Karyawan", "Employee");
    val label: String get() = Lang.t(idLabel, enLabel)
}

data class Settings(
    val businessName: String = "",
    val memberName: String = "",
    val accountEmail: String = "",
    val googleConnected: Boolean = false,
    val emailConnected: Boolean = false,
    val emailVerified: Boolean = false,
    val pendingLegacyCode: String = "",
    val pendingLegacyKey: String = "",
    val pendingLegacyBusiness: String = "",
    val pendingMemberName: String = "",
    val pendingGoogleHandoff: String = "",
    val pendingPkceVerifier: String = "",
    val memberId: String = "",
    val role: Role = Role.OWNER,
    val ownerPinHash: String = "",
    val pinFailCount: Int = 0,
    val pinLockedUntil: Long = 0L,
    val ownerUnlockedAt: Long = 0L,
    val reminderHour: Int = 7,
    val ongkosCompanyPercent: Int = 50,
    val workspaceCode: String = "",
    val syncKey: String = "",
    val deviceToken: String = "",
    val lastSyncAt: Long = 0L,
    val syncCursor: Long = 0L,
    val updatedAt: Long = 0L,
    val language: String = "id",
    val logoBase64: String = "",
    val businessPhone: String = "",
    val businessAddress: String = "",
    val paymentInfo: String = "",
    // Blank follows the phone timezone. Shared business setting when synced.
    val timeZoneId: String = ""
)

data class Item(
    val id: String = newId(),
    val name: String = "",
    val category: String = "",
    val pricePerDay: Long = 0L,
    val totalQty: Int = 0,
    val maintenanceQty: Int = 0,
    val note: String = "",
    val kind: ItemKind = ItemKind.SATUAN,
    val components: List<ItemComponent> = emptyList(),
    val updatedAt: Long = nowMs(),
    val deleted: Boolean = false
) {
    val isPaket: Boolean get() = kind == ItemKind.PAKET
    fun compositionSummary(): String =
        components.joinToString(", ") { "${it.itemName} x${it.qtyPerUnit}" }
}

data class Customer(
    val id: String = newId(),
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val note: String = "",
    val updatedAt: Long = nowMs(),
    val deleted: Boolean = false
)

data class RentalLine(
    val itemId: String = "",
    val itemName: String = "",
    val qty: Int = 1,
    val pricePerDay: Long = 0L,
    val returnedQty: Int = 0,
    val isPaket: Boolean = false,
    val components: List<ItemComponent> = emptyList()
) {
    /** Physical units this line takes from [itemId], package components included. */
    fun unitsOf(itemId: String): Int =
        if (components.isEmpty()) {
            if (this.itemId == itemId) qty else 0
        } else {
            components.filter { it.itemId == itemId }.sumOf { it.qtyPerUnit * qty }
        }

    fun returnedUnitsOf(itemId: String): Int =
        if (components.isEmpty()) {
            if (this.itemId == itemId) returnedQty else 0
        } else {
            components.filter { it.itemId == itemId }.sumOf { it.qtyPerUnit * returnedQty }
        }

    fun compositionSummary(): String =
        components.joinToString(", ") { "${it.itemName} x${it.qtyPerUnit * qty}" }
}

data class Extension(
    val at: Long = nowMs(),
    val addedDays: Int = 1,
    val oldEndDay: Long = 0L,
    val newEndDay: Long = 0L,
    val addedCost: Long = 0L
)

data class Rental(
    val id: String = newId(),
    val code: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val phone: String = "",
    val address: String = "",
    val startDay: Long = today().toEpochDay(),
    val endDay: Long = today().plusDays(1).toEpochDay(),
    val startMinute: Int = 9 * 60,
    val endMinute: Int = 9 * 60,
    val lines: List<RentalLine> = emptyList(),
    val method: Method = Method.AMBIL,
    val ongkos: Long = 0L,
    val discount: Long = 0L,
    val dpPaid: Boolean = false,
    val dpAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val paidAt: Long = 0L,
    val paymentMethod: String = "",
    val guarantee: Guarantee = Guarantee.NONE,
    val guaranteeNote: String = "",
    val depositAmount: Long = 0L,
    val status: RentalStatus = RentalStatus.BOOKING,
    val lateFee: Long = 0L,
    val damageFee: Long = 0L,
    val note: String = "",
    val extensions: List<Extension> = emptyList(),
    val extensionFee: Long = 0L,
    val createdAt: Long = nowMs(),
    val updatedAt: Long = nowMs(),
    val deleted: Boolean = false,
    val stockOverride: Boolean = false
) {
    val days: Long get() = maxOf(1L, endDay - startDay)
    val subtotal: Long get() = lines.sumOf { it.qty * it.pricePerDay * days }
    val total: Long get() = subtotal + ongkos - discount + lateFee + damageFee
    val sisa: Long get() = maxOf(0L, total - paidAmount)
    val lunas: Boolean get() = sisa == 0L && total > 0L
    val totalQty: Int get() = lines.sumOf { it.qty }
    val returnedQty: Int get() = lines.sumOf { it.returnedQty }
    val allReturned: Boolean get() = lines.isNotEmpty() && lines.all { it.returnedQty >= it.qty }

    fun occupies(date: LocalDate): Boolean {
        if (status != RentalStatus.BOOKING && status != RentalStatus.KELUAR) return false
        val d = date.toEpochDay()
        // Still out past the return date: units stay blocked until returned.
        if (status == RentalStatus.KELUAR && d >= startDay && endDay <= d) return true
        return if (endDay > startDay) d in startDay until endDay else d == startDay
    }

    fun isOverdue(now: LocalDate = today(), minuteOfDay: Int = minuteNow()): Boolean {
        if (status != RentalStatus.KELUAR) return false
        val t = now.toEpochDay()
        return t > endDay || (t == endDay && minuteOfDay > endMinute)
    }

    fun itemsSummary(): String =
        lines.joinToString(", ") { "${it.itemName} x${it.qty}" }

    fun itemsDetailSummary(): String = lines.joinToString("; ") { line ->
        if (line.components.isEmpty()) "${line.itemName} x${line.qty}"
        else "${line.itemName} x${line.qty} (${line.compositionSummary()})"
    }
}

fun minuteNow(): Int = AppTime.minuteNow()

data class Expense(
    val id: String = newId(),
    val title: String = "",
    val category: String = "Operasional",
    val amount: Long = 0L,
    val day: Long = today().toEpochDay(),
    val note: String = "",
    // Sumber dana: INCOME = saldo penghasilan, CASH = kas usaha yang sudah ada.
    val source: String = "INCOME",
    val createdBy: String = "",
    val createdAt: Long = nowMs(),
    val updatedAt: Long = nowMs(),
    val deleted: Boolean = false
)

/** One person in the company structure, synced across phones. */
data class Member(
    val id: String = newId(),
    val name: String = "",
    val role: Role = Role.EMPLOYEE,
    val position: String = "",
    val phone: String = "",
    val active: Boolean = true,
    val lastSeenAt: Long = 0L,
    val updatedAt: Long = nowMs(),
    val deleted: Boolean = false
)

val EXPENSE_CATEGORIES = listOf(
    "Operasional", "Transport", "Perawatan", "Gaji", "Listrik dan air", "Lainnya"
)

data class ActivityEntry(
    val id: String = newId(),
    val at: Long = System.currentTimeMillis(),
    val actor: String = "",
    val text: String = ""
)

data class AppData(
    val settings: Settings = Settings(),
    val items: List<Item> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val rentals: List<Rental> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val members: List<Member> = emptyList(),
    val activity: List<ActivityEntry> = emptyList()
) {
    val liveMembers: List<Member>
        get() = members.filter { !it.deleted }.sortedWith(
            compareBy<Member> { if (it.role == Role.OWNER) 0 else 1 }
                .thenBy { it.name.lowercase() }
        )

    val liveExpenses: List<Expense>
        get() = expenses.filter { !it.deleted }.sortedWith(
            compareByDescending<Expense> { it.day }.thenByDescending { it.createdAt }
        )

    fun expensesBetween(fromDay: Long, toDay: Long = Long.MAX_VALUE): List<Expense> =
        liveExpenses.filter { it.day in fromDay..toDay }

    val liveItems: List<Item> get() = items.filter { !it.deleted }.sortedBy { it.name.lowercase() }
    val liveCustomers: List<Customer> get() = customers.filter { !it.deleted }.sortedBy { it.name.lowercase() }
    val liveRentals: List<Rental> get() = rentals.filter { !it.deleted }

    /** Physical units of a satuan item taken by bookings on [date], packages included. */
    fun usedOn(itemId: String, date: LocalDate, excludeRentalId: String? = null): Int {
        var used = 0
        for (r in liveRentals) {
            if (r.id == excludeRentalId) continue
            if (!r.occupies(date)) continue
            for (line in r.lines) used += line.unitsOf(itemId) - line.returnedUnitsOf(itemId)
        }
        return used
    }

    /**
     * Units of [item] that can still be rented on [date]. For a paket this is
     * derived from its components: how many whole packages the remaining
     * component stock can still form. Renting a paket therefore blocks the
     * same physical units as renting them satuan, and vice versa.
     */
    fun availableOn(item: Item, date: LocalDate, excludeRentalId: String? = null): Int {
        if (item.isPaket) {
            if (item.components.isEmpty()) return 0
            return item.components.minOf { comp ->
                val component = liveItems.firstOrNull { it.id == comp.itemId }
                    ?: return@minOf 0
                val avail = availableOn(component, date, excludeRentalId)
                if (comp.qtyPerUnit <= 0) 0 else avail / comp.qtyPerUnit
            }
        }
        return item.totalQty - item.maintenanceQty - usedOn(item.id, date, excludeRentalId)
    }

    data class Shortage(
        val componentName: String,
        val need: Int,
        val available: Int,
        val missing: Int
    ) {
        fun describe(): String =
            "$componentName: butuh $need, sisa $available, kurang $missing"
    }

    /**
     * Why a paket cannot be formed on [date]: every component whose remaining
     * stock is below what [desiredQty] packages need, with the exact shortfall.
     * Empty when the package can be formed, or when the item is not a paket.
     */
    fun packageShortages(
        item: Item, date: LocalDate, desiredQty: Int = 1, excludeRentalId: String? = null
    ): List<Shortage> {
        if (!item.isPaket) return emptyList()
        if (item.components.isEmpty()) {
            return listOf(Shortage("Komponen paket", 1, 0, 1))
        }
        return item.components.mapNotNull { comp ->
            val component = liveItems.firstOrNull { it.id == comp.itemId }
            val need = comp.qtyPerUnit * desiredQty.coerceAtLeast(1)
            val avail = if (component == null) 0
                else availableOn(component, date, excludeRentalId)
            if (avail >= need) null
            else Shortage(component?.name ?: "Komponen terhapus", need, avail, need - avail)
        }
    }

    /** Shortages on the tightest date of a rental range, for the booking form. */
    fun packageShortagesInRange(
        item: Item, startDay: Long, endDay: Long,
        desiredQty: Int = 1, excludeRentalId: String? = null
    ): List<Shortage> {
        val dates = occupiedDates(startDay, endDay)
        if (dates.isEmpty()) return packageShortages(item, today(), desiredQty, excludeRentalId)
        val tightest = dates.minByOrNull { availableOn(item, it, excludeRentalId) } ?: dates.first()
        return packageShortages(item, tightest, desiredQty, excludeRentalId)
    }

    /**
     * Human-readable stock conflicts for a saved rental, recomputed live and
     * excluding the rental itself. Used for the override warning in the list
     * and detail: it clears by itself if stock later frees up.
     */
    fun stockConflicts(rental: Rental): List<String> {
        if (rental.status == RentalStatus.BATAL || rental.status == RentalStatus.SELESAI) {
            return emptyList()
        }
        return aggregateConflicts(
            rental.lines, rental.startDay, rental.endDay, rental.id
        )
    }

    fun hasStockConflict(rental: Rental): Boolean = stockConflicts(rental).isNotEmpty()

    /**
     * Combined physical demand of [lines] per satuan item against the
     * tightest date in range. Paket plus satuan lines are summed, so a
     * combination that overbooks together is caught even when each line
     * alone fits.
     */
    fun aggregateConflicts(
        lines: List<RentalLine>, startDay: Long, endDay: Long,
        excludeRentalId: String? = null
    ): List<String> {
        val demand = mutableMapOf<String, Int>()
        for (line in lines) {
            if (line.components.isEmpty()) {
                demand[line.itemId] = (demand[line.itemId] ?: 0) + line.qty
            } else {
                for (comp in line.components) {
                    demand[comp.itemId] = (demand[comp.itemId] ?: 0) +
                        comp.qtyPerUnit * line.qty
                }
            }
        }
        return demand.mapNotNull { (itemId, need) ->
            val item = liveItems.firstOrNull { it.id == itemId }
                ?: return@mapNotNull "Barang terhapus: butuh $need unit"
            val avail = minAvailable(item, startDay, endDay, excludeRentalId)
            if (need <= avail) null
            else "${item.name}: butuh $need, sisa $avail, kurang ${need - avail}"
        }
    }

    /** Lowest availability across the occupied range of a prospective rental. */
    fun minAvailable(item: Item, startDay: Long, endDay: Long, excludeRentalId: String? = null): Int {
        val dates = occupiedDates(startDay, endDay)
        if (dates.isEmpty()) return item.totalQty - item.maintenanceQty
        return dates.minOf { availableOn(item, it, excludeRentalId) }
    }

    fun outToday(item: Item): Int {
        var out = 0
        for (r in liveRentals) {
            if (r.status != RentalStatus.KELUAR) continue
            for (line in r.lines) {
                out += if (item.isPaket) {
                    if (line.itemId == item.id) line.qty - line.returnedQty else 0
                } else {
                    line.unitsOf(item.id) - line.returnedUnitsOf(item.id)
                }
            }
        }
        return out
    }
}

fun occupiedDates(startDay: Long, endDay: Long): List<LocalDate> {
    return if (endDay > startDay) {
        (startDay until endDay).map { LocalDate.ofEpochDay(it) }
    } else {
        listOf(LocalDate.ofEpochDay(startDay))
    }
}

private fun appLocale(): Locale =
    if (Lang.en) Locale.ENGLISH else Locale("in", "ID")

fun fmtDate(day: Long): String = LocalDate.ofEpochDay(day)
    .format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", appLocale()))
fun fmtDateShort(day: Long): String = LocalDate.ofEpochDay(day)
    .format(DateTimeFormatter.ofPattern("d MMM", appLocale()))
fun fmtMonth(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("MMMM yyyy", appLocale()))
fun fmtMinute(minute: Int): String = String.format(Locale.US, "%02d.%02d", minute / 60, minute % 60)

private val timestampFmt = java.time.format.DateTimeFormatter.ofPattern(
    "d MMM yyyy HH.mm.ss", Locale("id", "ID")
)

/** Full timestamp with seconds, in the business timezone. */
fun fmtTimestamp(ms: Long): String = AppTime.at(ms).format(timestampFmt)

/** Live home clock, e.g. 05.14.24 WIB. */
fun fmtClock(ms: Long = nowMs(), zoneId: String = AppTime.zoneId): String =
    AppTime.at(ms, zoneId).format(DateTimeFormatter.ofPattern("HH.mm.ss")) +
        " " + AppTime.label(zoneId)

fun fmtRp(value: Long): String {
    val neg = value < 0
    val digits = kotlin.math.abs(value).toString()
    val sb = StringBuilder()
    for ((i, c) in digits.withIndex()) {
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append('.')
        sb.append(c)
    }
    return (if (neg) "-Rp" else "Rp") + sb.toString()
}

fun fmtRpShort(value: Long): String = when {
    value >= 1_000_000 -> {
        val v = value / 100_000.0 / 10.0
        "Rp" + (if (v % 1.0 == 0.0) v.toInt().toString() else v.toString().replace('.', ',')) + "jt"
    }
    value >= 1_000 -> "Rp" + (value / 1_000) + "rb"
    else -> fmtRp(value)
}

fun parseRupiah(text: String): Long =
    text.filter { it.isDigit() }.toLongOrNull() ?: 0L

/**
 * Splits delivery fee money between company and driver. The driver share is
 * the remainder after rounding the company share, so the two always add up
 * exactly to the ongkos total, no rupiah lost to rounding.
 */
fun ongkosSplit(totalOngkos: Long, companyPercent: Int): Pair<Long, Long> {
    val pct = companyPercent.coerceIn(0, 100)
    val company = (totalOngkos * pct + 50) / 100
    return company to (totalOngkos - company)
}

fun normalizeWa(phone: String): String {
    var p = phone.filter { it.isDigit() }
    if (p.startsWith("0")) p = "62" + p.drop(1)
    if (!p.startsWith("62") && p.length in 9..13) p = "62$p"
    return p
}

/** SHA-256 hex. Kept for verifying PIN hashes created before v1.8.0. */
fun sha256Hex(text: String): String =
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
    val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
    return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(spec).encoded
}

/** Salted slow hash for the owner PIN: pbkdf2$iterations$saltHex$hashHex. */
fun hashPin(pin: String): String {
    val salt = ByteArray(16)
    java.security.SecureRandom().nextBytes(salt)
    val iterations = 210_000
    val hash = pbkdf2(pin, salt, iterations)
    fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    return "pbkdf2\$$iterations\$${hex(salt)}\$${hex(hash)}"
}

fun verifyPin(pin: String, stored: String): Boolean {
    if (stored.isBlank()) return false
    if (!stored.startsWith("pbkdf2$")) {
        // Legacy unsalted hash from before v1.8.0.
        return java.security.MessageDigest.isEqual(
            sha256Hex(pin).toByteArray(), stored.toByteArray()
        )
    }
    val parts = stored.split("$")
    if (parts.size != 4) return false
    val iterations = parts[1].toIntOrNull() ?: return false
    fun unhex(text: String) = ByteArray(text.length / 2) {
        text.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }
    val expected = unhex(parts[3])
    val actual = pbkdf2(pin, unhex(parts[2]), iterations)
    return java.security.MessageDigest.isEqual(expected, actual)
}

/**
 * Corporate style financial statement figures, computed once and shared by
 * the in-app report, the PDF and the Excel summary so they always agree.
 * Revenue is accrual (total billed), the driver share of ongkos is an
 * operating expense, deposit held is a liability and never revenue.
 */
data class FinanceReport(
    val revenueRental: Long,
    val revenueExtension: Long,
    val revenueOngkos: Long,
    val revenueFees: Long,
    val discounts: Long,
    val revenueTotal: Long,
    val ongkosCompany: Long,
    val ongkosDriver: Long,
    // Pendapatan yang benar-benar milik perusahaan: total tagihan
    // dikurangi bagian driver yang wajib disetor.
    val companyRevenue: Long,
    val expensesByCategory: Map<String, Long>,
    val expenseTotal: Long,
    val expenseFromIncome: Long,
    val expenseFromCash: Long,
    val netProfit: Long,
    val cashReceived: Long,
    val receivables: Long,
    val dpReceived: Long,
    val depositHeld: Long,
    val cashFromOperations: Long,
    val transactionCount: Int,
    val unpaidCount: Int
) {
    val netMarginPercent: Double
        get() = if (revenueTotal > 0) netProfit * 100.0 / revenueTotal else 0.0
    val collectionPercent: Double
        get() = if (revenueTotal > 0) cashReceived * 100.0 / revenueTotal else 0.0
    val expenseRatioPercent: Double
        get() = if (revenueTotal > 0)
            (expenseTotal + ongkosDriver) * 100.0 / revenueTotal else 0.0
    val averageTransaction: Long
        get() = if (transactionCount > 0) revenueTotal / transactionCount else 0L
}

fun financeReport(
    rentals: List<Rental>, expenses: List<Expense>, ongkosCompanyPercent: Int,
    depositHeld: Long = rentals.filter { it.status == RentalStatus.KELUAR }
        .sumOf { it.depositAmount }
): FinanceReport {
    val ongkos = rentals.sumOf { it.ongkos }
    val (company, driver) = ongkosSplit(ongkos, ongkosCompanyPercent)
    val revenue = rentals.sumOf { it.total }
    val expenseTotal = expenses.sumOf { it.amount }
    val expenseFromCash = expenses.filter { it.source == "CASH" }.sumOf { it.amount }
    val expenseFromIncome = expenseTotal - expenseFromCash
    val cash = rentals.sumOf { it.paidAmount }
    return FinanceReport(
        revenueRental = rentals.sumOf { it.subtotal - it.extensionFee },
        revenueExtension = rentals.sumOf { it.extensionFee },
        revenueOngkos = ongkos,
        revenueFees = rentals.sumOf { it.lateFee + it.damageFee },
        discounts = rentals.sumOf { it.discount },
        revenueTotal = revenue,
        ongkosCompany = company,
        ongkosDriver = driver,
        companyRevenue = revenue - driver,
        expensesByCategory = expenses.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .toSortedMap(),
        expenseTotal = expenseTotal,
        expenseFromIncome = expenseFromIncome,
        expenseFromCash = expenseFromCash,
        // Laba tetap dikurangi semua biaya, apa pun sumber dananya.
        netProfit = revenue - driver - expenseTotal,
        cashReceived = cash,
        receivables = rentals.sumOf { it.sisa },
        dpReceived = rentals.filter { it.dpPaid }.sumOf { minOf(it.dpAmount, it.paidAmount) },
        depositHeld = depositHeld,
        // Semua biaya mengurangi kas operasi, apa pun sumber dananya.
        // Sumber dana hanya mencatat kantong uangnya, bukan menambah kas.
        cashFromOperations = cash - expenseTotal - driver,
        transactionCount = rentals.size,
        unpaidCount = rentals.count { it.sisa > 0 }
    )
}
