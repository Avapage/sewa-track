package com.avapage.sewatrack

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
fun nowMs(): Long = System.currentTimeMillis()
fun today(): LocalDate = LocalDate.now()

enum class Method(val label: String) {
    ANTAR("Diantar"), COD("COD"), AMBIL("Ambil sendiri")
}

enum class Guarantee(val label: String) {
    NONE("Tidak ada"), KTP("KTP"), SIM("SIM"), KTM("KTM"),
    DEPOSIT("Deposit"), LAINNYA("Lainnya")
}

enum class RentalStatus(val label: String) {
    BOOKING("Booking"), KELUAR("Sedang disewa"), SELESAI("Selesai"), BATAL("Batal")
}

data class Settings(
    val businessName: String = "",
    val ownerWa: String = "",
    val reminderHour: Int = 7,
    val workspaceCode: String = "",
    val syncKey: String = "",
    val lastSyncAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class Item(
    val id: String = newId(),
    val name: String = "",
    val category: String = "",
    val pricePerDay: Long = 0L,
    val totalQty: Int = 0,
    val maintenanceQty: Int = 0,
    val note: String = "",
    val updatedAt: Long = nowMs(),
    val deleted: Boolean = false
)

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
    val returnedQty: Int = 0
)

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
    val deleted: Boolean = false
) {
    val days: Long get() = maxOf(1L, endDay - startDay)
    val subtotal: Long get() = lines.sumOf { it.qty * it.pricePerDay * days }
    val total: Long get() = subtotal + extensionFee + ongkos - discount + lateFee + damageFee
    val sisa: Long get() = maxOf(0L, total - paidAmount)
    val lunas: Boolean get() = sisa == 0L && total > 0L
    val totalQty: Int get() = lines.sumOf { it.qty }
    val returnedQty: Int get() = lines.sumOf { it.returnedQty }
    val allReturned: Boolean get() = lines.isNotEmpty() && lines.all { it.returnedQty >= it.qty }

    fun occupies(date: LocalDate): Boolean {
        if (status != RentalStatus.BOOKING && status != RentalStatus.KELUAR) return false
        val d = date.toEpochDay()
        return if (endDay > startDay) d in startDay until endDay else d == startDay
    }

    fun isOverdue(now: LocalDate = today(), minuteOfDay: Int = minuteNow()): Boolean {
        if (status != RentalStatus.KELUAR) return false
        val t = now.toEpochDay()
        return t > endDay || (t == endDay && minuteOfDay > endMinute)
    }

    fun itemsSummary(): String =
        lines.joinToString(", ") { "${it.itemName} x${it.qty}" }
}

fun minuteNow(): Int {
    val t = java.time.LocalTime.now()
    return t.hour * 60 + t.minute
}

data class AppData(
    val settings: Settings = Settings(),
    val items: List<Item> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val rentals: List<Rental> = emptyList()
) {
    val liveItems: List<Item> get() = items.filter { !it.deleted }.sortedBy { it.name.lowercase() }
    val liveCustomers: List<Customer> get() = customers.filter { !it.deleted }.sortedBy { it.name.lowercase() }
    val liveRentals: List<Rental> get() = rentals.filter { !it.deleted }

    /** Units of [item] that can still be rented on [date]. */
    fun availableOn(item: Item, date: LocalDate, excludeRentalId: String? = null): Int {
        var used = 0
        for (r in liveRentals) {
            if (r.id == excludeRentalId) continue
            if (!r.occupies(date)) continue
            for (line in r.lines) if (line.itemId == item.id) used += line.qty
        }
        return item.totalQty - item.maintenanceQty - used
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
            for (line in r.lines) if (line.itemId == item.id) out += (line.qty - line.returnedQty)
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

private val idLocale = Locale("in", "ID")
private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", idLocale)
private val dateShortFmt = DateTimeFormatter.ofPattern("d MMM", idLocale)
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", idLocale)

fun fmtDate(day: Long): String = LocalDate.ofEpochDay(day).format(dateFmt)
fun fmtDateShort(day: Long): String = LocalDate.ofEpochDay(day).format(dateShortFmt)
fun fmtMonth(date: LocalDate): String = date.format(monthFmt)
fun fmtMinute(minute: Int): String = String.format(Locale.US, "%02d.%02d", minute / 60, minute % 60)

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

fun normalizeWa(phone: String): String {
    var p = phone.filter { it.isDigit() }
    if (p.startsWith("0")) p = "62" + p.drop(1)
    if (!p.startsWith("62") && p.length in 9..13) p = "62$p"
    return p
}
