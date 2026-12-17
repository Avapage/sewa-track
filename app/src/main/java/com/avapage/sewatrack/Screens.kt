package com.avapage.sewatrack

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun RentalRow(rental: Rental, stockWarning: Boolean = false, onDelete: (() -> Unit)? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val (pillText, pillColors) = rentalPill(rental)
    val accent = when {
        stockWarning -> Palette.Red
        rental.isOverdue() -> Palette.Red
        rental.status == RentalStatus.KELUAR && rental.endDay == today().toEpochDay() -> Palette.Gold
        rental.status == RentalStatus.BOOKING && rental.startDay == today().toEpochDay() -> Palette.Blue
        rental.status == RentalStatus.SELESAI -> Palette.Green
        else -> Palette.Line
    }
    LedgerCard(modifier = modifier, onClick = onClick) {
        Row {
            AccentBar(accent)
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.width(46.dp).clip(RoundedCornerShape(12.dp))
                    .background(Palette.Paper).border(1.dp, Palette.Line, RoundedCornerShape(12.dp))
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    java.time.LocalDate.ofEpochDay(rental.startDay).dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge, color = Palette.Ink, fontFamily = Tabular
                )
                Text(
                    fmtDateShort(rental.startDay).substringAfter(" ").uppercase(),
                    style = MaterialTheme.typography.labelSmall, color = Palette.Muted
                )
                Text(fmtMinute(rental.startMinute), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(rental.customerName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(pillText, pillColors.first, pillColors.second)
                    if (onDelete != null && rental.status == RentalStatus.BATAL) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Filled.Delete, contentDescription = "Hapus pesanan batal",
                                tint = Palette.Red, modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(rental.itemsSummary(), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                if (stockWarning) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("⚠ Stok kurang", Palette.Red, Palette.RedSoft)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "ditambahkan dengan peringatan, cek detail",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Red
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${fmtDateShort(rental.startDay)} ${fmtMinute(rental.startMinute)} sampai ${fmtDateShort(rental.endDay)} ${fmtMinute(rental.endMinute)} • ${rental.days} hari • ${rental.method.label}" +
                        if (rental.ongkos > 0) " ${fmtRpShort(rental.ongkos)}" else "",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            rental.lunas -> "Lunas ${fmtRp(rental.total)}"
                            rental.dpPaid -> "DP masuk ${fmtRpShort(rental.dpAmount)} • sisa ${fmtRp(rental.sisa)}"
                            else -> "Sisa ${fmtRp(rental.sisa)} dari ${fmtRp(rental.total)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (rental.lunas) Palette.Green else Palette.Red,
                        fontFamily = Tabular, modifier = Modifier.weight(1f)
                    )
                    if (rental.guarantee != Guarantee.NONE) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Jaminan ${rental.guarantee.label}",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Amber,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatTile(label: String, value: String, sub: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 96.dp).clip(RoundedCornerShape(16.dp)).background(Palette.Card)
            .border(1.dp, Palette.Line, RoundedCornerShape(16.dp))
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(4.dp).background(color))
            Column(Modifier.padding(12.dp)) {
                Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                Spacer(Modifier.height(4.dp))
                AnimatedContent(
                    targetState = value, label = "statValue",
                    transitionSpec = {
                        (slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(260)))
                            .togetherWith(slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(160)))
                    }
                ) { shown ->
                    Text(shown, style = MaterialTheme.typography.titleLarge, color = color, fontFamily = Tabular)
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    }
}

@Composable
fun HariIniScreen(
    state: AppState, onOpenRental: (String) -> Unit, onNewRental: () -> Unit, onAddItem: () -> Unit
) {
    val context = LocalContext.current
    val data = state.data
    val t = today().toEpochDay()
    val overdue = data.liveRentals.filter { it.isOverdue() }.sortedBy { it.endDay }
    val dueToday = data.liveRentals.filter {
        it.status == RentalStatus.KELUAR && it.endDay == t && !it.isOverdue()
    }.sortedBy { it.endMinute }
    val outToday = data.liveRentals.filter {
        it.status == RentalStatus.BOOKING && it.startDay == t
    }.sortedBy { it.startMinute }
    val tomorrow = data.liveRentals.filter {
        (it.status == RentalStatus.BOOKING && it.startDay == t + 1) ||
            (it.status == RentalStatus.KELUAR && it.endDay == t + 1)
    }.sortedBy { it.startMinute }
    val active = data.liveRentals.filter { it.status == RentalStatus.KELUAR }
    val unpaid = data.liveRentals.filter {
        it.status != RentalStatus.BATAL && it.sisa > 0
    }
    val critical = data.liveItems.map { it to data.availableOn(it, today()) }
        .filter { it.second <= 1 }.sortedBy { it.second }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        data.settings.businessName.ifBlank { "SewaTrack" },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(fmtDate(t), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Palette.Green),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        data.settings.businessName.firstOrNull()?.uppercase() ?: "S",
                        style = MaterialTheme.typography.titleLarge, color = Color.White
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Keluar hari ini", outToday.size.toString(), "antar / COD / ambil", Palette.Blue, Modifier.weight(1f))
                StatTile("Kembali hari ini", dueToday.size.toString(), "cek jaminan", Palette.Amber, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Telat", overdue.size.toString(), "harus ditagih", if (overdue.isEmpty()) Palette.Green else Palette.Red, Modifier.weight(1f))
                StatTile("Sisa tagihan", fmtRpShort(unpaid.sumOf { it.sisa }), "${unpaid.size} transaksi", if (unpaid.isEmpty()) Palette.Green else Palette.Red, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Sedang keluar", data.liveItems.filter { !it.isPaket }.sumOf { data.outToday(it) }.toString(), "unit di customer", Palette.Ink, Modifier.weight(1f))
                StatTile("Stok kritis", critical.size.toString(), "sisa 0 sampai 1 hari ini", if (critical.isEmpty()) Palette.Green else Palette.Amber, Modifier.weight(1f))
            }
        }

        if (data.liveItems.isEmpty()) {
            item {
                EmptyState(
                    "Mulai dari inventory",
                    "Tambah barang dulu, harga per hari dan qty-nya. Setelah itu transaksi sewa bisa dibuat dan stok per tanggal dihitung otomatis.",
                    "Tambah barang", onAddItem
                )
            }
        } else if (overdue.isEmpty() && dueToday.isEmpty() && outToday.isEmpty()) {
            item {
                EmptyState(
                    "Hari ini bersih",
                    "Tidak ada yang harus keluar, kembali, atau telat. Booking berikutnya tampil di bawah dan di Jadwal.",
                    "Buat sewa baru", onNewRental
                )
            }
        }

        if (overdue.isNotEmpty()) {
            item { SectionTitle("Telat kembali", "${overdue.size} transaksi") }
            items(overdue, key = { it.id }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (outToday.isNotEmpty()) {
            item { SectionTitle("Keluar hari ini", "urut jam") }
            items(outToday, key = { it.id }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (dueToday.isNotEmpty()) {
            item { SectionTitle("Kembali hari ini", "urut jam") }
            items(dueToday, key = { it.id }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (critical.isNotEmpty()) {
            item { SectionTitle("Stok kritis hari ini") }
            item {
                LedgerCard {
                    Column {
                        critical.take(8).forEach { (item, avail) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    "sisa $avail dari ${item.totalQty}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (avail <= 0) Palette.Red else Palette.Amber,
                                    fontFamily = Tabular
                                )
                            }
                        }
                    }
                }
            }
        }
        if (tomorrow.isNotEmpty()) {
            item { SectionTitle("Besok", "${tomorrow.size} agenda") }
            items(tomorrow, key = { it.id }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        item {
            Spacer(Modifier.height(96.dp))
        }
    }
}

@Composable
fun JadwalScreen(state: AppState, onOpenRental: (String) -> Unit) {
    val data = state.data
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(today()) }
    val first = month.atDay(1)
    val startOffset = (first.dayOfWeek.value - 1) // Monday first
    val cells = (0 until 42).map { i -> first.plusDays((i - startOffset).toLong()) }
    // Precomputed once per data/month change instead of rescanning every
    // rental and item inside each of the 42 calendar cells on recomposition.
    val agendaByDay = remember(data, month) {
        val map = HashMap<Long, Int>()
        data.liveRentals.forEach { r ->
            if (r.status == RentalStatus.BOOKING) map.merge(r.startDay, 1, Int::plus)
            if (r.status == RentalStatus.KELUAR) map.merge(r.endDay, 1, Int::plus)
        }
        map
    }
    val minAvailByDay = remember(data, month) {
        cells.associate { date ->
            date.toEpochDay() to data.liveItems.minOfOrNull { data.availableOn(it, date) }
        }
    }
    val dayRentals = data.liveRentals.filter { r ->
        (r.status == RentalStatus.BOOKING && r.startDay == selected.toEpochDay()) ||
            (r.status == RentalStatus.KELUAR && r.endDay == selected.toEpochDay()) ||
            r.occupies(selected)
    }.distinctBy { it.id }.sortedBy { it.startMinute }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Jadwal dan stok", "Ketuk tanggal untuk lihat sisa barang")
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Bulan sebelumnya")
                }
                Text(fmtMonth(month.atDay(1)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                GhostButton("Hari ini") { month = YearMonth.now(); selected = today() }
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Bulan berikutnya")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").forEach {
                    Text(
                        it, style = MaterialTheme.typography.labelSmall, color = Palette.Muted,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { date ->
                        val inMonth = YearMonth.from(date) == month
                        val agenda = agendaByDay[date.toEpochDay()] ?: 0
                        val minAvail = minAvailByDay[date.toEpochDay()]
                        val bg = when {
                            date == selected -> Palette.Green
                            date == today() -> Palette.AmberSoft
                            minAvail != null && minAvail <= 0 && data.liveItems.isNotEmpty() -> Palette.RedSoft
                            else -> Palette.Card
                        }
                        Box(
                            Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .border(1.dp, if (date == today()) Palette.Gold else Palette.Line, RoundedCornerShape(10.dp))
                                .clickable { selected = date; month = YearMonth.from(date) }
                                .padding(5.dp)
                        ) {
                            Column {
                                Text(
                                    date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        date == selected -> Color.White
                                        !inMonth -> Palette.Muted
                                        else -> Palette.Ink
                                    },
                                    fontFamily = Tabular
                                )
                                if (agenda > 0) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        repeat(minOf(agenda, 4)) {
                                            Box(
                                                Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                                                    .background(if (date == selected) Color.White else Palette.Blue)
                                            )
                                        }
                                        if (agenda > 4) {
                                            Text(
                                                "+${agenda - 4}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (date == selected) Color.White else Palette.Blue
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
            }
            Text(
                "Titik biru: ada agenda keluar atau kembali. Merah muda: ada barang habis. Kuning: hari ini.",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
            )
            SectionTitle("Sisa stok ${fmtDate(selected.toEpochDay())}")
            if (data.liveItems.isEmpty()) {
                Text("Belum ada barang.", color = Palette.Muted, style = MaterialTheme.typography.bodyMedium)
            } else {
                LedgerCard {
                    Column {
                        data.liveItems.forEach { item ->
                            val avail = data.availableOn(item, selected)
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (item.isPaket)
                                            "Paket ${fmtRp(item.pricePerDay)}/hari • isi ${item.compositionSummary()}"
                                        else
                                            "${fmtRp(item.pricePerDay)}/hari • total ${item.totalQty}" +
                                                if (item.maintenanceQty > 0) " • perawatan ${item.maintenanceQty}" else "",
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                StatusPill(
                                    if (item.isPaket) "bisa $avail paket" else "sisa $avail",
                                    when { avail <= 0 -> Palette.Red; avail <= 2 -> Palette.Amber; else -> Palette.Green },
                                    when { avail <= 0 -> Palette.RedSoft; avail <= 2 -> Palette.AmberSoft; else -> Palette.GreenSoft }
                                )
                            }
                            if (item.isPaket && avail <= 0) {
                                ShortageLines(data.packageShortages(item, selected))
                            }
                            }
                        }
                    }
                }
            }
            SectionTitle("Transaksi di tanggal ini", "${dayRentals.size}")
        }
        if (dayRentals.isEmpty()) {
            item { Text("Tidak ada transaksi yang menyentuh tanggal ini.", color = Palette.Muted, style = MaterialTheme.typography.bodyMedium) }
        }
        items(dayRentals, key = { it.id }) { r ->
            RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
}

@Composable
fun SewaListScreen(state: AppState, onOpenRental: (String) -> Unit, onNewRental: () -> Unit) {
    val data = state.data
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    var deleteTarget by remember { mutableStateOf<Rental?>(null) }
    var deleteAllBatal by remember { mutableStateOf(false) }
    val batalList = remember(data) { data.liveRentals.filter { it.status == RentalStatus.BATAL } }
    val filterCounts = remember(data) {
        listOf(
            data.liveRentals.size,
            data.liveRentals.count { it.status == RentalStatus.BOOKING },
            data.liveRentals.count { it.status == RentalStatus.KELUAR },
            data.liveRentals.count { it.isOverdue() },
            data.liveRentals.count { it.sisa > 0 && it.status != RentalStatus.BATAL },
            data.liveRentals.count { it.status == RentalStatus.SELESAI }
        )
    }
    val filters = listOf("Semua", "Booking", "Disewa", "Telat", "Belum lunas", "Selesai")
        .mapIndexed { i, label -> "$label ${filterCounts[i]}" }
    val rentals = remember(data, query, filter) { data.liveRentals.filter { r ->
        val matchFilter = when (filter) {
            1 -> r.status == RentalStatus.BOOKING
            2 -> r.status == RentalStatus.KELUAR
            3 -> r.isOverdue()
            4 -> r.sisa > 0 && r.status != RentalStatus.BATAL
            5 -> r.status == RentalStatus.SELESAI
            else -> true
        }
        val matchQuery = query.isBlank() ||
            r.customerName.contains(query, true) || r.code.contains(query, true) ||
            r.itemsSummary().contains(query, true) || r.phone.contains(query)
        matchFilter && matchQuery
    }.sortedWith(compareByDescending<Rental> { it.isOverdue() }.thenBy { it.startDay }.thenBy { it.startMinute }) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Transaksi sewa", "${data.liveRentals.size} transaksi")
            TextFieldS("Cari customer, barang, kode, nomor WA", query, { query = it })
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters.indices.toList()) { i ->
                    val active = filter == i
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (active) Palette.Green else Palette.Card)
                            .border(1.dp, Palette.Line, RoundedCornerShape(50))
                            .clickable { filter = i }.padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(filters[i], style = MaterialTheme.typography.labelLarge, color = if (active) Color.White else Palette.Ink)
                    }
                }
            }
            if (batalList.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${batalList.size} pesanan batal",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                        modifier = Modifier.weight(1f)
                    )
                    if (data.settings.role == Role.OWNER) {
                        GhostButton("Hapus semua batal", Palette.Red) { deleteAllBatal = true }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (rentals.isEmpty()) {
            item {
                EmptyState(
                    "Tidak ada transaksi di filter ini",
                    "Coba filter lain, atau buat sewa baru. Stok dan tanggalnya dicek otomatis.",
                    "Buat sewa baru", onNewRental
                )
            }
        }
        items(rentals, key = { it.id }) { r ->
            RentalRow(r, stockWarning = data.hasStockConflict(r), onDelete = if (data.settings.role == Role.OWNER) ({ deleteTarget = r }) else null, modifier = Modifier.animateItem()) { onOpenRental(r.id) }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus permanen ${target.code}?") },
            text = { Text("Pesanan batal ${target.customerName} dihapus dari daftar dan ikut terhapus di HP lain yang tersinkron. Tidak bisa dikembalikan.") },
            confirmButton = {
                TextButton(onClick = { state.deleteRental(target); deleteTarget = null }) {
                    Text("Ya, hapus", color = Palette.Red)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Tidak") } }
        )
    }
    if (deleteAllBatal) {
        AlertDialog(
            onDismissRequest = { deleteAllBatal = false },
            title = { Text("Hapus semua pesanan batal?") },
            text = { Text("${batalList.size} pesanan batal dihapus permanen dari daftar dan HP lain yang tersinkron. Laporan keuangan tidak berubah. Tidak bisa dikembalikan.") },
            confirmButton = {
                TextButton(onClick = {
                    batalList.forEach { state.deleteRental(it) }
                    deleteAllBatal = false
                }) { Text("Ya, hapus semua", color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { deleteAllBatal = false }) { Text("Tidak") } }
        )
    }
}

@Composable
fun BarangScreen(state: AppState, onAddItem: () -> Unit, onEditItem: (String) -> Unit) {
    val data = state.data
    var query by remember { mutableStateOf("") }
    val itemsList = remember(data, query) {
        data.liveItems.filter {
            query.isBlank() || it.name.contains(query, true) || it.category.contains(query, true)
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Inventory barang", "${data.liveItems.size} jenis barang")
            TextFieldS("Cari barang atau kategori", query, { query = it })
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Total unit", data.liveItems.filter { !it.isPaket }.sumOf { it.totalQty }.toString(), "barang satuan", Palette.Ink, Modifier.weight(1f))
                StatTile("Sedang keluar", data.liveItems.filter { !it.isPaket }.sumOf { data.outToday(it) }.toString(), "unit di customer", Palette.Blue, Modifier.weight(1f))
                StatTile("Perawatan", data.liveItems.sumOf { it.maintenanceQty }.toString(), "tidak disewakan", Palette.Amber, Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
        }
        if (itemsList.isEmpty()) {
            item {
                EmptyState(
                    "Inventory masih kosong",
                    "Tambah barang pertama dengan harga per hari dan qty. Sisa per tanggal akan dihitung dari transaksi.",
                    "Tambah barang", onAddItem
                )
            }
        }
        items(itemsList, key = { it.id }) { item ->
            val availToday = data.availableOn(item, today())
            val out = data.outToday(item)
            LedgerCard(modifier = Modifier.animateItem(), onClick = if (data.settings.role == Role.OWNER) ({ onEditItem(item.id) }) else null) {
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Palette.GreenSoft),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Inventory2, contentDescription = null, tint = Palette.Green) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                item.kind.label,
                                if (item.isPaket) Palette.Amber else Palette.Green,
                                if (item.isPaket) Palette.AmberSoft else Palette.GreenSoft
                            )
                        }
                        Text(
                            (if (item.category.isNotBlank()) item.category + " • " else "") +
                                if (item.isPaket) "${fmtRp(item.pricePerDay)}/paket/hari" else "${fmtRp(item.pricePerDay)}/hari",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                        Text(
                            if (item.isPaket)
                                "Isi: ${item.compositionSummary()} • keluar $out paket"
                            else
                                "Total ${item.totalQty} • keluar $out" +
                                    if (item.maintenanceQty > 0) " • perawatan ${item.maintenanceQty}" else "",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    StatusPill(
                        if (item.isPaket) "bisa $availToday paket" else "sisa hari ini $availToday",
                        when { availToday <= 0 -> Palette.Red; availToday <= 2 -> Palette.Amber; else -> Palette.Green },
                        when { availToday <= 0 -> Palette.RedSoft; availToday <= 2 -> Palette.AmberSoft; else -> Palette.GreenSoft }
                    )
                }
                if (item.isPaket && availToday <= 0) {
                    ShortageLines(data.packageShortages(item, today()))
                }
              }
            }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
}

@Composable
fun CustomerScreen(
    state: AppState, onAddCustomer: () -> Unit, onEditCustomer: (String) -> Unit,
    onOpenRental: (String) -> Unit
) {
    val context = LocalContext.current
    val data = state.data
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val customers = remember(data, query) {
        data.liveCustomers.filter {
            query.isBlank() || it.name.contains(query, true) || it.phone.contains(query)
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Customer", "${data.liveCustomers.size} customer")
            TextFieldS("Cari nama atau nomor WA", query, { query = it })
            Spacer(Modifier.height(14.dp))
        }
        if (customers.isEmpty()) {
            item {
                EmptyState(
                    "Belum ada customer",
                    "Customer juga otomatis tersimpan saat kamu membuat transaksi sewa pertama.",
                    "Tambah customer", onAddCustomer
                )
            }
        }
        items(customers, key = { it.id }) { c ->
            val history = data.liveRentals.filter { it.customerId == c.id || it.customerName.equals(c.name, true) }
                .sortedByDescending { it.startDay }
            val unpaid = history.filter { it.sisa > 0 && it.status != RentalStatus.BATAL }.sumOf { it.sisa }
            val lateCount = history.count { it.isOverdue() }
            LedgerCard(modifier = Modifier.animateItem(), onClick = { expandedId = if (expandedId == c.id) null else c.id }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(Palette.BlueSoft),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.People, contentDescription = null, tint = Palette.Blue) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOf(c.phone, c.address).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                            )
                            Text(
                                "${history.size} kali sewa • total ${fmtRpShort(history.sumOf { it.total })}" +
                                    if (lateCount > 0) " • $lateCount telat sekarang" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lateCount > 0) Palette.Red else Palette.Muted
                            )
                        }
                        if (unpaid > 0) StatusPill("sisa ${fmtRpShort(unpaid)}", Palette.Red, Palette.RedSoft)
                    }
                    AnimatedVisibility(
                        visible = expandedId == c.id,
                        enter = expandVertically(tween(280)) + fadeIn(tween(280)),
                        exit = shrinkVertically(tween(220)) + fadeOut(tween(180))
                    ) {
                      Column {
                        Spacer(Modifier.height(12.dp))
                        if (c.note.isNotBlank()) {
                            Text(c.note, style = MaterialTheme.typography.bodySmall, color = Palette.Amber)
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (c.phone.isNotBlank()) {
                                ActionChip("WA", Icons.Filled.Chat, Modifier.weight(1f)) {
                                    context.startActivity(Reminders.waIntent(c.phone, "Halo ${c.name}, ini ${data.settings.businessName}."))
                                }
                            }
                            ActionChip("Edit", Icons.Filled.Edit, Modifier.weight(1f)) { onEditCustomer(c.id) }
                        }
                        history.take(5).forEach { r ->
                            Spacer(Modifier.height(10.dp))
                            RentalRow(r, stockWarning = data.hasStockConflict(r)) { onOpenRental(r.id) }
                        }
                      }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
}


@Composable
fun PengeluaranScreen(state: AppState) {
    val data = state.data
    val isOwner = data.settings.role == Role.OWNER
    var period by remember { mutableStateOf(1) } // 0 minggu ini, 1 bulan ini, 2 semua
    var editing by remember { mutableStateOf<Expense?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Expense?>(null) }
    val t = today()
    val fromDay = when (period) {
        0 -> t.minusDays(6).toEpochDay()
        1 -> t.withDayOfMonth(1).toEpochDay()
        else -> Long.MIN_VALUE
    }
    val expenses = data.expensesBetween(fromDay)
    val total = expenses.sumOf { it.amount }
    val byCategory = expenses.groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Pengeluaran", "Tercatat terpisah, tersinkron ke laporan keuangan")
            ChoiceChips(listOf("7 hari", "Bulan ini", "Semua"), period) { period = it }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Total pengeluaran", fmtRpShort(total), "${expenses.size} catatan", Palette.Red, Modifier.weight(1f))
                StatTile(
                    "Hari ini",
                    fmtRpShort(data.expensesBetween(t.toEpochDay(), t.toEpochDay()).sumOf { it.amount }),
                    fmtDate(t.toEpochDay()), Palette.Amber, Modifier.weight(1f)
                )
            }
            if (byCategory.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                LedgerCard {
                    Column {
                        byCategory.forEach { (category, amount) ->
                            KvRow(category, fmtRp(amount))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Catat pengeluaran") { adding = true }
            Spacer(Modifier.height(14.dp))
        }
        if (expenses.isEmpty()) {
            item {
                EmptyState(
                    "Belum ada pengeluaran di periode ini",
                    "Catat bensin, perawatan, gaji, dan biaya operasional lain. Totalnya otomatis mengurangi laba bersih di Laporan keuangan."
                )
            }
        }
        items(expenses, key = { it.id }) { expense ->
            LedgerCard(
                modifier = Modifier.animateItem(),
                onClick = if (isOwner) ({ editing = expense }) else null
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Palette.RedSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Rp", style = MaterialTheme.typography.labelLarge, color = Palette.Red)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(expense.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOf(
                                expense.category, fmtDate(expense.day),
                                expense.createdBy.takeIf { it.isNotBlank() }?.let { "oleh $it" } ?: "",
                                expense.note
                            ).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "-" + fmtRp(expense.amount),
                        style = MaterialTheme.typography.titleMedium,
                        color = Palette.Red, fontFamily = Tabular,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                    if (isOwner) {
                        IconButton(onClick = { deleteTarget = expense }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Hapus pengeluaran", tint = Palette.Red)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }

    if (adding || editing != null) {
        ExpenseDialog(
            initial = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { raw ->
                val saved = if (raw.createdBy.isBlank())
                    raw.copy(createdBy = data.settings.memberName.ifBlank { data.settings.role.label })
                else raw
                state.update { d ->
                    val exists = d.expenses.any { it.id == saved.id }
                    d.copy(
                        expenses = if (exists) d.expenses.map { if (it.id == saved.id) saved else it }
                        else d.expenses + saved
                    )
                }
                adding = false; editing = null
            }
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus pengeluaran?") },
            text = { Text("${target.title} ${fmtRp(target.amount)} dihapus dan ikut terhapus di HP lain yang tersinkron.") },
            confirmButton = {
                TextButton(onClick = {
                    state.update { d ->
                        d.copy(expenses = d.expenses.map {
                            if (it.id == target.id) it.copy(deleted = true, updatedAt = nowMs()) else it
                        })
                    }
                    deleteTarget = null
                }) { Text("Ya, hapus", color = Palette.Red) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Tidak") }
            }
        )
    }
}

@Composable
fun ExpenseDialog(initial: Expense?, onDismiss: () -> Unit, onSave: (Expense) -> Unit) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var categoryIndex by remember {
        mutableStateOf(EXPENSE_CATEGORIES.indexOf(initial?.category).coerceAtLeast(0))
    }
    var amount by remember { mutableStateOf(initial?.amount ?: 0L) }
    var day by remember { mutableStateOf(initial?.day ?: today().toEpochDay()) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Catat pengeluaran" else "Edit pengeluaran") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextFieldS("Untuk apa", title, { title = it }, helper = "Contoh: bensin antar, servis kompor, gaji")
                WrapChips(EXPENSE_CATEGORIES, categoryIndex) { categoryIndex = it }
                MoneyField("Nominal", amount, { amount = it })
                DateField("Tanggal", day, { day = it })
                TextFieldS("Catatan", note, { note = it }, singleLine = false)
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && amount > 0,
                onClick = {
                    onSave(
                        (initial ?: Expense()).copy(
                            title = title.trim(),
                            category = EXPENSE_CATEGORIES[categoryIndex],
                            amount = amount, day = day, note = note.trim(),
                            updatedAt = nowMs()
                        )
                    )
                }
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun LaporanScreen(state: AppState, onOpenRental: (String) -> Unit) {
    val context = LocalContext.current
    val data = state.data
    var period by remember { mutableStateOf(1) }
    var exportChoice by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<java.io.File?>(null) }
    val t = today()
    val (label, fromDay) = when (period) {
        0 -> "7 hari terakhir" to t.minusDays(6).toEpochDay()
        1 -> fmtMonth(t) to t.withDayOfMonth(1).toEpochDay()
        else -> "Semua transaksi" to Long.MIN_VALUE
    }
    val rentals = remember(data, period) {
        data.liveRentals
            .filter { it.status != RentalStatus.BATAL && it.startDay >= fromDay }
            .sortedByDescending { it.startDay }
    }
    val total = rentals.sumOf { it.total }
    val paid = rentals.sumOf { it.paidAmount }
    val sisa = rentals.sumOf { it.sisa }
    val ongkos = rentals.sumOf { it.ongkos }
    val dpIn = rentals.filter { it.dpPaid }.sumOf { it.dpAmount }
    val subtotalBarang = rentals.sumOf { it.subtotal }
    val extensionFees = rentals.sumOf { it.extensionFee }
    val discounts = rentals.sumOf { it.discount }
    val fees = rentals.sumOf { it.lateFee + it.damageFee }
    val depositHeld = data.liveRentals
        .filter { it.status == RentalStatus.KELUAR }.sumOf { it.depositAmount }
    val byMethod = Method.entries.map { m -> m to rentals.filter { it.method == m } }
    val topItems = rentals.flatMap { it.lines }
        .groupBy { it.itemName }
        .map { (name, lines) -> name to lines.sumOf { it.qty } }
        .sortedByDescending { it.second }.take(5)
    val unpaidList = rentals.filter { it.sisa > 0 }.sortedByDescending { it.sisa }
    val expenses = data.expensesBetween(fromDay)
    val expenseTotal = expenses.sumOf { it.amount }
    val netCash = paid - expenseTotal
    val netAccrual = total - expenseTotal
    val companyPercent = data.settings.ongkosCompanyPercent.coerceIn(0, 100)
    val driverPercent = 100 - companyPercent
    val (ongkosCompany, ongkosDriver) = ongkosSplit(ongkos, companyPercent)
    val fin = financeReport(rentals, expenses, companyPercent, depositHeld)
    // Previous comparable period for growth comparison.
    val prevRange: Pair<Long, Long>? = when (period) {
        0 -> (fromDay - 7) to (fromDay - 1)
        1 -> {
            val prevMonth = t.minusMonths(1)
            prevMonth.withDayOfMonth(1).toEpochDay() to
                prevMonth.withDayOfMonth(prevMonth.lengthOfMonth()).toEpochDay()
        }
        else -> null
    }
    val prevRentals = prevRange?.let { (from, to) ->
        data.liveRentals.filter {
            it.status != RentalStatus.BATAL && it.startDay in from..to
        }
    } ?: emptyList()
    val prevExpenses = prevRange?.let { (from, to) ->
        data.liveExpenses.filter { it.day in from..to }
    } ?: emptyList()
    val prevFin = if (prevRange != null) financeReport(
        prevRentals, prevExpenses, companyPercent, depositHeld = 0
    ) else null
    fun pctText(value: Double) = String.format(java.util.Locale.US, "%.1f%%", value)
    fun growthText(current: Long, previous: Long): String = when {
        previous == 0L -> if (current == 0L) "tetap" else "baru"
        else -> {
            val change = (current - previous) * 100.0 / kotlin.math.abs(previous)
            (if (change >= 0) "+" else "") +
                String.format(java.util.Locale.US, "%.1f%%", change) + " dari periode lalu"
        }
    }
    fun setCompanyPercent(pct: Int) {
        state.update { d ->
            d.copy(settings = d.settings.copy(
                ongkosCompanyPercent = pct.coerceIn(0, 100), updatedAt = nowMs()
            ))
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Laporan keuangan", "$label • ${fmtTimestamp(nowMs())}")
            ChoiceChips(listOf("7 hari", "Bulan ini", "Semua"), period) { period = it }
            Spacer(Modifier.height(14.dp))

            // Simple in-app summary. The formal printed style lives only in the PDF export.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Nilai sewa", fmtRpShort(total), "${rentals.size} transaksi", Palette.Ink, Modifier.weight(1f))
                StatTile("Sudah masuk", fmtRpShort(paid), "termasuk DP", Palette.Green, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Sisa tagihan", fmtRpShort(sisa), "${unpaidList.size} belum lunas", if (sisa > 0) Palette.Red else Palette.Green, Modifier.weight(1f))
                StatTile("Ongkos terkumpul", fmtRpShort(ongkos), "antar dan COD", Palette.Blue, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Pengeluaran", fmtRpShort(expenseTotal), "${expenses.size} catatan", Palette.Red, Modifier.weight(1f))
                StatTile("Bersih masuk", fmtRpShort(netCash), "masuk dikurangi pengeluaran",
                    if (netCash >= 0) Palette.Green else Palette.Red, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            LedgerCard {
                Column {
                    KvRow("Pengeluaran periode ini", fmtRp(expenseTotal), valueColor = Palette.Red)
                    KvRow("Bersih dari uang masuk", fmtRp(netCash), bold = true,
                        valueColor = if (netCash >= 0) Palette.Green else Palette.Red)
                    KvRow("Bersih dari nilai sewa", fmtRp(netAccrual), bold = true,
                        valueColor = if (netAccrual >= 0) Palette.Green else Palette.Red)
                    KvRow("DP yang sudah dibayarkan", fmtRp(dpIn))
                    KvRow("Subtotal sewa barang", fmtRp(subtotalBarang))
                    if (extensionFees > 0) KvRow("Biaya tambah hari", fmtRp(extensionFees))
                    KvRow("Ongkos antar dan COD", fmtRp(ongkos))
                    KvRow("Diskon diberikan", fmtRp(discounts))
                    KvRow("Denda dan biaya rusak", fmtRp(fees))
                    KvRow("Deposit sedang dipegang", fmtRp(depositHeld))
                    Text(
                        "Deposit tidak dihitung pemasukan karena harus dikembalikan.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }
            }
            SectionTitle("Laporan laba rugi")
            LedgerCard {
                Column {
                    Text("Pendapatan", style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                    KvRow("Pendapatan sewa barang", fmtRp(fin.revenueRental))
                    if (fin.revenueExtension > 0) KvRow("Pendapatan tambah hari", fmtRp(fin.revenueExtension))
                    KvRow("Pendapatan ongkos antar dan COD", fmtRp(fin.revenueOngkos))
                    if (fin.revenueFees > 0) KvRow("Pendapatan denda dan biaya rusak", fmtRp(fin.revenueFees))
                    if (fin.discounts > 0) KvRow("Diskon diberikan", "(" + fmtRp(fin.discounts) + ")", valueColor = Palette.Red)
                    KvRow("Total pendapatan", fmtRp(fin.revenueTotal), bold = true)
                    Spacer(Modifier.height(6.dp))
                    Text("Beban usaha", style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                    KvRow("Bagian driver dari ongkos", fmtRp(fin.ongkosDriver), valueColor = Palette.Red)
                    fin.expensesByCategory.forEach { (category, amount) ->
                        KvRow("Beban $category", fmtRp(amount), valueColor = Palette.Red)
                    }
                    KvRow("Total beban usaha", fmtRp(fin.expenseTotal + fin.ongkosDriver), bold = true)
                    Spacer(Modifier.height(6.dp))
                    KvRow(
                        if (fin.netProfit >= 0) "Laba bersih" else "Rugi bersih",
                        fmtRp(fin.netProfit), bold = true,
                        valueColor = if (fin.netProfit >= 0) Palette.Green else Palette.Red
                    )
                    KvRow("Margin laba bersih", pctText(fin.netMarginPercent))
                    if (prevFin != null) {
                        KvRow("Pendapatan periode lalu", fmtRp(prevFin.revenueTotal))
                        KvRow("Pertumbuhan pendapatan", growthText(fin.revenueTotal, prevFin.revenueTotal))
                        KvRow("Laba bersih periode lalu", fmtRp(prevFin.netProfit))
                        KvRow("Pertumbuhan laba", growthText(fin.netProfit, prevFin.netProfit))
                    }
                }
            }
            SectionTitle("Arus kas operasi")
            LedgerCard {
                Column {
                    KvRow("Penerimaan dari customer", fmtRp(fin.cashReceived), valueColor = Palette.Green)
                    KvRow("    termasuk DP diterima", fmtRp(fin.dpReceived))
                    KvRow("Pembayaran pengeluaran", "(" + fmtRp(fin.expenseTotal) + ")", valueColor = Palette.Red)
                    KvRow("Bagian driver dari ongkos", "(" + fmtRp(fin.ongkosDriver) + ")", valueColor = Palette.Red)
                    KvRow("Kas bersih dari operasi", fmtRp(fin.cashFromOperations), bold = true,
                        valueColor = if (fin.cashFromOperations >= 0) Palette.Green else Palette.Red)
                    Text(
                        "Deposit customer tidak masuk arus kas operasi karena titipan yang wajib dikembalikan.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }
            }
            SectionTitle("Posisi keuangan ringkas")
            LedgerCard {
                Column {
                    KvRow("Piutang usaha (sisa tagihan)", fmtRp(fin.receivables),
                        valueColor = if (fin.receivables > 0) Palette.Red else Palette.Green)
                    KvRow("Transaksi belum lunas", "${fin.unpaidCount} transaksi")
                    KvRow("Deposit customer dipegang (kewajiban)", fmtRp(fin.depositHeld))
                    KvRow("Barang satuan terdaftar", "${data.liveItems.count { it.kind == ItemKind.SATUAN }} jenis, " +
                        "${data.liveItems.filter { it.kind == ItemKind.SATUAN }.sumOf { it.totalQty }} unit")
                    KvRow("Paket terdaftar", "${data.liveItems.count { it.kind == ItemKind.PAKET }} paket")
                    Text(
                        "Ringkasan posisi dari data aplikasi. Modal awal dan nilai aset tetap belum dicatat di aplikasi, jadi ini bukan neraca penuh.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }
            }
            SectionTitle("Rasio dan indikator")
            LedgerCard {
                Column {
                    KvRow("Margin laba bersih", pctText(fin.netMarginPercent))
                    KvRow("Tingkat penagihan (terbayar dari tagihan)", pctText(fin.collectionPercent))
                    KvRow("Rasio beban terhadap pendapatan", pctText(fin.expenseRatioPercent))
                    KvRow("Rata rata nilai transaksi", fmtRp(fin.averageTransaction))
                    KvRow("Jumlah transaksi", "${fin.transactionCount} transaksi")
                }
            }
            SectionTitle("Pembagian uang ongkos", "perusahaan $companyPercent% \u2022 driver $driverPercent%")
            LedgerCard {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            "Bagian perusahaan", fmtRpShort(ongkosCompany),
                            "$companyPercent% dari ongkos", Palette.Green, Modifier.weight(1f)
                        )
                        StatTile(
                            "Bagian driver", fmtRpShort(ongkosDriver),
                            "$driverPercent% dari ongkos", Palette.Blue, Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Atur persen perusahaan, sisanya otomatis bagian driver. Berlaku untuk semua ongkos antar dan COD, ikut tersinkron ke HP lain, dan masuk ke export.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50, 60, 70, 100).forEach { pct ->
                            val active = companyPercent == pct
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (active) Palette.Green else Palette.Card)
                                    .border(1.dp, if (active) Palette.Green else Palette.Line, RoundedCornerShape(12.dp))
                                    .clickable { setCompanyPercent(pct) }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "$pct/${100 - pct}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) Color.White else Palette.Ink
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Persen perusahaan", style = MaterialTheme.typography.bodyMedium)
                            Text("Driver dapat $driverPercent%", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        QtyStepper(companyPercent, { setCompanyPercent(it) }, min = 0, max = 100)
                        Text(" %", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    KvRow("Total ongkos periode ini", fmtRp(ongkos))
                    KvRow("Perusahaan ($companyPercent%)", fmtRp(ongkosCompany), bold = true, valueColor = Palette.Green)
                    KvRow("Driver ($driverPercent%)", fmtRp(ongkosDriver), bold = true, valueColor = Palette.Blue)
                }
            }
            SectionTitle("Per metode")
            LedgerCard {
                Column {
                    // Fixed columns so every number lines up: Metode | Trx | Nilai | Ongkos
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Metode", style = MaterialTheme.typography.labelLarge, color = Palette.Muted, modifier = Modifier.weight(1f))
                        Text("Trx", style = MaterialTheme.typography.labelLarge, color = Palette.Muted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(36.dp))
                        Text("Nilai", style = MaterialTheme.typography.labelLarge, color = Palette.Muted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(96.dp))
                        Text("Ongkos", style = MaterialTheme.typography.labelLarge, color = Palette.Muted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(96.dp))
                    }
                    HorizontalDivider(color = Palette.Line)
                    byMethod.forEach { (method, list) ->
                        val methodOngkos = list.sumOf { it.ongkos }
                        val (mCompany, mDriver) = ongkosSplit(methodOngkos, companyPercent)
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(method.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(list.size.toString(), style = MaterialTheme.typography.bodyMedium, fontFamily = Tabular,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(36.dp))
                            Text(fmtRp(list.sumOf { it.total }), style = MaterialTheme.typography.bodyMedium, fontFamily = Tabular,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(96.dp))
                            Text(fmtRp(methodOngkos), style = MaterialTheme.typography.bodyMedium, fontFamily = Tabular,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(96.dp))
                        }
                        if (methodOngkos > 0) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("    ongkos perusahaan $companyPercent%", style = MaterialTheme.typography.bodySmall,
                                    color = Palette.Muted, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(36.dp))
                                Spacer(Modifier.width(96.dp))
                                Text(fmtRp(mCompany), style = MaterialTheme.typography.bodySmall, color = Palette.Green,
                                    fontFamily = Tabular, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    modifier = Modifier.width(96.dp))
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("    ongkos driver $driverPercent%", style = MaterialTheme.typography.bodySmall,
                                    color = Palette.Muted, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(36.dp))
                                Spacer(Modifier.width(96.dp))
                                Text(fmtRp(mDriver), style = MaterialTheme.typography.bodySmall, color = Palette.Blue,
                                    fontFamily = Tabular, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    modifier = Modifier.width(96.dp))
                            }
                        }
                    }
                }
            }
            if (topItems.isNotEmpty()) {
                SectionTitle("Barang paling sering keluar")
                LedgerCard {
                    Column {
                        topItems.forEach { (name, qty) -> KvRow(name, "$qty unit") }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    GhostButton("Preview PDF") {
                        previewFile = Export.writePdf(
                            context, data.settings.businessName, label, rentals, companyPercent, expenses,
                            prevRentals, prevExpenses, prevRange != null
                        )
                    }
                }
                Box(Modifier.weight(1f)) {
                    PrimaryButton("Export laporan") { exportChoice = true }
                }
            }
            Text(
                "Preview untuk melihat laporan dulu tanpa mengirim. PDF-nya formal hitam putih Times New Roman 12, siap kirim atau cetak. Excel berisi sheet Ringkasan dan sheet Transaksi.",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                modifier = Modifier.padding(top = 8.dp)
            )
            if (unpaidList.isNotEmpty()) {
                SectionTitle("Belum lunas", fmtRp(sisa))
            }
        }
        items(unpaidList, key = { it.id }) { r ->
            RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }

    if (exportChoice) {
        AlertDialog(
            onDismissRequest = { exportChoice = false },
            title = { Text("Export laporan $label") },
            text = {
                Column {
                    Text("${rentals.size} transaksi, total ${fmtRp(total)}, sisa ${fmtRp(sisa)}. Mau format apa?")
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Preview PDF dulu") {
                        exportChoice = false
                        previewFile = Export.writePdf(
                            context, data.settings.businessName, label, rentals, companyPercent, expenses,
                            prevRentals, prevExpenses, prevRange != null
                        )
                    }
                    Text(
                        "Lihat tampilannya dulu di aplikasi, kirim belakangan kalau sudah pas.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    exportChoice = false
                    val file = Export.writeExcel(context, data.settings.businessName, label, rentals, companyPercent, expenses)
                    Export.shareFile(
                        context, file,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "Laporan keuangan Excel"
                    )
                }) { Text("Excel (.xlsx)") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        exportChoice = false
                        val file = Export.writePdf(context, data.settings.businessName, label, rentals, companyPercent, expenses, prevRentals, prevExpenses, prevRange != null)
                        Export.shareFile(context, file, "application/pdf", "Laporan keuangan PDF")
                    }) { Text("PDF") }
                    TextButton(onClick = { exportChoice = false }) { Text("Batal") }
                }
            }
        )
    }

    previewFile?.let { file ->
        PdfPreviewDialog(
            file = file,
            title = "Preview laporan $label",
            onDismiss = { previewFile = null },
            onShare = {
                Export.shareFile(context, file, "application/pdf", "Laporan keuangan PDF")
            }
        )
    }
}

@Composable
fun PdfPreviewDialog(
    file: java.io.File, title: String, onDismiss: () -> Unit, onShare: () -> Unit
) {
    val pages = remember(file) {
        val bitmaps = mutableListOf<android.graphics.Bitmap>()
        try {
            val fd = android.os.ParcelFileDescriptor.open(
                file, android.os.ParcelFileDescriptor.MODE_READ_ONLY
            )
            val renderer = android.graphics.pdf.PdfRenderer(fd)
            for (i in 0 until renderer.pageCount) {
                val page = renderer.openPage(i)
                val width = 1080
                val height = (width.toFloat() * page.height / page.width).toInt()
                val bitmap = android.graphics.Bitmap.createBitmap(
                    width, height, android.graphics.Bitmap.Config.ARGB_8888
                )
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmaps.add(bitmap)
                page.close()
            }
            renderer.close()
            fd.close()
        } catch (e: Exception) {
            // Empty list shows the fallback message below.
        }
        bitmaps
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = Palette.Paper, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${pages.size} halaman • belum terkirim ke mana pun",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    GhostButton("Tutup") { onDismiss() }
                }
                if (pages.isEmpty()) {
                    EmptyState(
                        "Preview tidak bisa dibuka",
                        "File PDF tetap bisa dikirim langsung dari tombol Export laporan."
                    )
                } else {
                    LazyColumn(
                        Modifier.weight(1f).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(pages.size) { i ->
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .border(1.dp, Palette.Line, RoundedCornerShape(8.dp))
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = pages[i].asImageBitmap(),
                                    contentDescription = "Halaman ${i + 1} laporan keuangan",
                                    modifier = Modifier.fillMaxWidth(),
                                    contentScale = androidx.compose.ui.layout.ContentScale.FillWidth
                                )
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
                Surface(color = Palette.Card, shadowElevation = 8.dp) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(Modifier.weight(1f)) {
                            GhostButton("Kembali") { onDismiss() }
                        }
                        Box(Modifier.weight(1f)) {
                            PrimaryButton("Kirim PDF") { onShare() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(state: AppState, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val data = state.data
    var businessName by remember(data.settings.businessName) { mutableStateOf(data.settings.businessName) }
    var memberName by remember(data.settings.memberName) { mutableStateOf(data.settings.memberName) }
    var pinInput by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var showRotateDialog by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var linkEmail by remember { mutableStateOf("") }
    var linkPassword by remember { mutableStateOf("") }
    var linkRecovery by remember { mutableStateOf("") }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var reminderHour by remember(data.settings.reminderHour) { mutableStateOf(data.settings.reminderHour) }
    var joinText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdate?>(null) }
    var updateChecked by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Int?>(null) }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                    ?: throw IllegalStateException("File kosong")
                val restored = Json.dataFromJson(JSONObject(text))
                // Keep this phone's sync credentials if the backup has none.
                val merged = restored.copy(
                    settings = restored.settings.copy(
                        workspaceCode = restored.settings.workspaceCode.ifBlank { data.settings.workspaceCode },
                        syncKey = restored.settings.syncKey.ifBlank { data.settings.syncKey },
                        // Identity of this phone never comes from a backup file.
                        memberName = data.settings.memberName,
                        memberId = data.settings.memberId,
                        role = data.settings.role,
                        pinFailCount = data.settings.pinFailCount,
                        pinLockedUntil = data.settings.pinLockedUntil,
                        ownerUnlockedAt = data.settings.ownerUnlockedAt
                    )
                )
                state.replace(merged)
                message = "Backup dipulihkan: ${merged.liveItems.size} barang, ${merged.liveRentals.size} transaksi."
            } catch (e: Exception) {
                message = "Gagal memulihkan: ${e.message}"
            }
        }
    }

    fun saveSettings() {
        state.update { d ->
            d.copy(
                settings = d.settings.copy(
                    businessName = businessName.trim(), memberName = memberName.trim(),
                    reminderHour = reminderHour, updatedAt = nowMs()
                )
            )
        }
        message = "Pengaturan disimpan."
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            TopBar("Pengaturan", "Akun, notifikasi, dan sinkron multi HP", onBack)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isOwner = data.settings.role == Role.OWNER
                SectionTitle("Akun")
                LedgerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(Palette.Green),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    (data.settings.memberName.ifBlank { data.settings.businessName })
                                        .take(1).uppercase(),
                                    style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    data.settings.memberName.ifBlank { "Belum ada nama" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    data.settings.businessName,
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                )
                            }
                            StatusPill(
                                data.settings.role.label,
                                if (isOwner) Palette.Green else Palette.Blue,
                                if (isOwner) Palette.GreenSoft else Palette.BlueSoft
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        KvRow(
                            "Sign in with",
                            when {
                                data.settings.accountEmail.isNotBlank() ->
                                    "Email ${data.settings.accountEmail}"
                                data.settings.workspaceCode.isBlank() -> "Guest, tanpa akun"
                                else -> "Kode usaha ${data.settings.workspaceCode}"
                            }
                        )
                        KvRow(
                            "Sinkron terakhir",
                            if (data.settings.lastSyncAt > 0) fmtTimestamp(data.settings.lastSyncAt) else "Belum pernah"
                        )
                        KvRow(
                            "Akses",
                            if (isOwner) "Semua fitur" else "Operasional, tanpa laporan"
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Terhubung ke", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Google", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge)
                            StatusPill(
                                if (data.settings.googleConnected) "Connected" else "Not connected",
                                if (data.settings.googleConnected) Palette.Green else Palette.Muted,
                                if (data.settings.googleConnected) Palette.GreenSoft else Palette.Paper
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Email" + if (data.settings.accountEmail.isNotBlank())
                                    " ${data.settings.accountEmail}" else "",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge
                            )
                            StatusPill(
                                if (data.settings.emailConnected) "Connected" else "Not connected",
                                if (data.settings.emailConnected) Palette.Green else Palette.Muted,
                                if (data.settings.emailConnected) Palette.GreenSoft else Palette.Paper
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Verifikasi email", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge)
                            StatusPill(
                                if (data.settings.emailVerified) "Verified" else "Not verified",
                                if (data.settings.emailVerified) Palette.Green else Palette.Red,
                                if (data.settings.emailVerified) Palette.GreenSoft else Palette.Paper
                            )
                        }
                        if (data.settings.googleConnected && !data.settings.emailVerified &&
                            data.settings.accountEmail.isNotBlank()
                        ) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Wajib verifikasi email sesudah sign in Google. " +
                                    "Cek inbox ${data.settings.accountEmail}, lalu sign in ulang.",
                                style = MaterialTheme.typography.bodyMedium, color = Palette.Red
                            )
                            Spacer(Modifier.height(4.dp))
                            PrimaryButton("Sudah verifikasi, cek ulang") {
                                state.scope.launch {
                                    try {
                                        val (idToken, nonce) = GoogleSignIn.idToken(context)
                                        val session = withContext(Dispatchers.IO) {
                                            Supabase.signInWithGoogleIdToken(idToken, nonce)
                                        }
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(
                                                emailVerified = session.emailVerified
                                            ))
                                        }
                                        state.linkMessage = if (session.emailVerified) {
                                            "Email ${session.email} terverifikasi."
                                        } else {
                                            "Email belum terverifikasi, cek inbox dulu."
                                        }
                                    } catch (e: Exception) {
                                        state.linkMessage = "Cek verifikasi gagal: ${e.message}"
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            PrimaryButton("Kirim ulang email verifikasi") {
                                state.scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            Supabase.resendVerification(
                                                data.settings.accountEmail
                                            )
                                        }
                                        state.linkMessage =
                                            "Email verifikasi dikirim ke " +
                                                data.settings.accountEmail + "."
                                    } catch (e: Exception) {
                                        state.linkMessage =
                                            "Kirim verifikasi gagal: ${e.message}"
                                    }
                                }
                            }
                        }
                        if (state.linkMessage.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                state.linkMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (data.settings.googleConnected) Palette.Green else Palette.Red
                            )
                        }
                        if (isOwner && !data.settings.googleConnected && Supabase.configured) {
                            Spacer(Modifier.height(6.dp))
                            PrimaryButton("Hubungkan Google") {
                                busy = true
                                state.linkMessage = "Membuka pemilih akun Google..."
                                state.scope.launch {
                                    try {
                                        val (idToken, nonce) = GoogleSignIn.idToken(context)
                                        val session = withContext(Dispatchers.IO) {
                                            Supabase.signInWithGoogleIdToken(idToken, nonce)
                                        }
                                        withContext(Dispatchers.IO) {
                                            Supabase.saveWorkspace(
                                                session, data.settings.workspaceCode,
                                                data.settings.syncKey, data.settings.businessName
                                            )
                                        }
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(
                                                accountEmail = session.email
                                                    .ifBlank { d.settings.accountEmail },
                                                googleConnected = true,
                                                emailVerified = session.emailVerified
                                            ))
                                        }
                                        state.linkMessage = if (session.emailVerified) {
                                            "Google terhubung ke ${session.email}, email terverifikasi."
                                        } else {
                                            "Google terhubung ke ${session.email}. " +
                                                "Wajib verifikasi email, cek inbox kamu."
                                        }
                                    } catch (e: Exception) {
                                        state.linkMessage =
                                            "Hubungkan Google gagal: ${e.message}"
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        }
                    }
                }
                TextFieldS("Nama kamu", memberName, {
                    memberName = it
                    state.update { d -> d.copy(settings = d.settings.copy(memberName = it)) }
                }, helper = "Tersimpan otomatis, tampil di struktur perusahaan")
                if (isOwner && !data.settings.emailConnected) {
                    LedgerCard {
                        Column {
                            Text("Hubungkan email untuk sign in", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (data.settings.workspaceCode.isBlank())
                                    "Buat kode usaha dulu di bagian Sinkron, lalu hubungkan email di sini. Sesudah itu sign in cukup email dan password, kode panjang tidak perlu disimpan."
                                else
                                    "Sesudah terhubung, sign in di HP mana pun cukup email dan password. Kode panjang tidak perlu disimpan lagi.",
                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                            )
                            if (data.settings.workspaceCode.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                TextFieldS("Email", linkEmail, { linkEmail = it },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.Email)
                                Spacer(Modifier.height(6.dp))
                                TextFieldS("Password", linkPassword, { linkPassword = it },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.Password,
                                    helper = "Minimal 8 karakter")
                                Spacer(Modifier.height(6.dp))
                                PrimaryButton(
                                    if (busy) "Menghubungkan..." else "Hubungkan email",
                                    enabled = !busy && linkEmail.isNotBlank() && linkPassword.length >= 8
                                ) {
                                    busy = true
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                val session = try {
                                                    Supabase.signUp(linkEmail.trim(), linkPassword)
                                                } catch (e: Exception) {
                                                    Supabase.signIn(linkEmail.trim(), linkPassword)
                                                }
                                                if (session.accessToken.isBlank()) {
                                                    throw IllegalStateException(
                                                        "Akun dibuat, coba Hubungkan email sekali lagi untuk masuk."
                                                    )
                                                }
                                                Supabase.saveWorkspace(
                                                    session, data.settings.workspaceCode,
                                                    data.settings.syncKey, data.settings.businessName
                                                )
                                            }
                                            state.update { d ->
                                                d.copy(settings = d.settings.copy(
                                                    accountEmail = linkEmail.trim().lowercase(),
                                                    emailConnected = true
                                                ))
                                            }
                                            message = "Email terhubung. Sign in berikutnya cukup email dan password ini."
                                        } catch (e: Exception) {
                                            message = "Gagal menghubungkan email: ${e.message}"
                                        } finally { busy = false }
                                    }
                                }
                            }
                        }
                    }
                }
                if (linkRecovery.isNotBlank()) {
                    LedgerCard {
                        Column {
                            Text("Kode pemulihan, simpan sekarang", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(linkRecovery, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Dipakai kalau password lupa. Hanya ditampilkan sekali, screenshot atau catat di tempat aman.",
                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                            )
                            Spacer(Modifier.height(6.dp))
                            GhostButton("Sudah saya simpan") { linkRecovery = "" }
                        }
                    }
                }
                GhostButton("Sign out dari HP ini", Palette.Red) { showSignOutDialog = true }
                if (isOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            GhostButton(if (data.settings.ownerPinHash.isBlank()) "Buat PIN owner" else "Ganti PIN owner") {
                                pinInput = ""; showSetPinDialog = true
                            }
                        }
                    }
                } else {
                    PrimaryButton("Masuk sebagai Owner") { pinInput = ""; showPinDialog = true }
                    Text(
                        "Butuh PIN owner. Karyawan tetap bisa catat sewa, pembayaran, tambah hari, dan pengembalian.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }


                SectionTitle(
                    "Struktur perusahaan",
                    "${data.liveMembers.count { it.role == Role.OWNER }} owner • ${data.liveMembers.count { it.role == Role.EMPLOYEE }} karyawan"
                )
                if (data.liveMembers.isEmpty()) {
                    Text(
                        "Belum ada anggota tercatat. Anggota muncul otomatis saat HP mereka membuka aplikasi dan tersinkron.",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                    )
                }
                data.liveMembers.forEach { member ->
                    LedgerCard(onClick = if (isOwner) ({ editingMember = member }) else null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(46.dp).clip(CircleShape)
                                    .background(if (member.role == Role.OWNER) Palette.Green else Palette.BlueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    member.name.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (member.role == Role.OWNER)
                                        androidx.compose.ui.graphics.Color.White else Palette.Blue
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    member.name + if (member.id == data.settings.memberId) " (HP ini)" else "",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    listOf(
                                        member.position.ifBlank { member.role.label },
                                        member.phone,
                                        if (!member.active) "Nonaktif"
                                        else if (member.lastSeenAt > 0)
                                            "terakhir aktif ${fmtTimestamp(member.lastSeenAt)}"
                                        else ""
                                    ).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                )
                            }
                            StatusPill(
                                if (member.active) member.role.label else "Nonaktif",
                                if (!member.active) Palette.Red
                                else if (member.role == Role.OWNER) Palette.Green else Palette.Blue,
                                if (!member.active) Palette.RedSoft
                                else if (member.role == Role.OWNER) Palette.GreenSoft else Palette.BlueSoft
                            )
                        }
                    }
                }
                if (isOwner) {
                    Text(
                        "Ketuk anggota untuk ubah jabatan, peran, nomor, atau nonaktifkan aksesnya.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }

                SectionTitle("Notifikasi push")
                LedgerCard {
                    Column {
                        val notifGranted = android.os.Build.VERSION.SDK_INT < 33 ||
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                context, android.Manifest.permission.POST_NOTIFICATIONS
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        KvRow("Izin notifikasi", if (notifGranted) "Aktif" else "Belum diizinkan",
                            valueColor = if (notifGranted) Palette.Green else Palette.Red)
                        KvRow("H-1 booking", "19.00")
                        KvRow("Pagi hari H dan kembali", fmtMinute(reminderHour * 60))
                        KvRow("Telat", "Pagi setelah batas kembali")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Jam reminder pagi", style = MaterialTheme.typography.bodyMedium)
                        Text("Untuk agenda hari ini, kembali, dan telat.", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    QtyStepper(reminderHour, {
                        reminderHour = it
                        state.update { d ->
                            d.copy(settings = d.settings.copy(reminderHour = it, updatedAt = nowMs()))
                        }
                    }, min = 0, max = 23)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        PrimaryButton("Tes notifikasi push") {
                            saveSettings()
                            Reminders.notify(
                                context, 999,
                                "Tes notifikasi SewaTrack",
                                "Push reminder bekerja. Agenda keluar, kembali, dan telat akan muncul seperti ini.",
                                ""
                            )
                            message = "Notifikasi tes dikirim. Cek panel notifikasi HP."
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        GhostButton("Pengaturan notifikasi HP") {
                            try {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                    ).putExtra(
                                        android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName
                                    )
                                )
                            } catch (e: Exception) {
                                message = "Halaman notifikasi HP tidak bisa dibuka otomatis."
                            }
                        }
                    }
                }

                if (isOwner) {
                    SectionTitle("Usaha")
                    TextFieldS("Nama usaha", businessName, {
                        businessName = it
                        state.update { d ->
                            d.copy(settings = d.settings.copy(businessName = it, updatedAt = nowMs()))
                        }
                    }, helper = "Tersimpan otomatis, tampil di layar utama dan laporan")
                    PrimaryButton("Simpan pengaturan") { saveSettings() }
                } else {
                    PrimaryButton("Simpan") { saveSettings() }
                }

                if (isOwner) {
                SectionTitle("Sinkron multi HP")
                if (data.settings.workspaceCode.isBlank()) {
                    Text(
                        "Buat kode usaha di HP utama, lalu HP lain gabung pakai kode yang sama. Data tetap bisa dipakai offline dan tersinkron saat ada internet.",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                    )
                    PrimaryButton(if (busy) "Membuat kode..." else "Buat kode usaha baru", enabled = !busy) {
                        busy = true
                        scope.launch {
                            try {
                                val (code, key) = withContext(Dispatchers.IO) {
                                    Sync.createWorkspace(businessName.trim().ifBlank { "Usaha saya" })
                                }
                                state.update { d ->
                                    d.copy(
                                        settings = d.settings.copy(
                                            businessName = businessName.trim(), memberName = memberName.trim(),
                                            workspaceCode = code, syncKey = key, updatedAt = nowMs()
                                        )
                                    )
                                }
                                message = "Kode usaha dibuat. Salin kode gabung di bawah ke HP lain, jangan disebar ke orang asing."
                                val result = withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                message = "Kode usaha dibuat. $result"
                            } catch (e: Exception) {
                                message = "Gagal membuat kode: ${e.message}"
                            } finally { busy = false }
                        }
                    }
                    TextFieldS(
                        "Gabung dari HP utama: tempel kode gabung", joinText, { joinText = it },
                        helper = "Kode undangan 8 karakter dari Owner, atau format lama KODE:KUNCI"
                    )
                    Button(
                        onClick = {
                            val parts = joinText.trim().split(":", limit = 2)
                            busy = true
                            scope.launch {
                                try {
                                    val joined = withContext(Dispatchers.IO) {
                                        if (parts.size == 2) Triple(
                                            parts[0].trim().uppercase(), parts[1].trim(),
                                            Sync.join(parts[0], parts[1])
                                        ) else Sync.joinInvite(parts[0])
                                    }
                                    val name = joined.third
                                    state.update { d ->
                                        d.copy(
                                            settings = d.settings.copy(
                                                businessName = name.ifBlank { businessName.trim() },
                                                memberName = memberName.trim(),
                                                workspaceCode = joined.first,
                                                syncKey = joined.second
                                            )
                                        )
                                    }
                                    val result = withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                    message = "Terhubung ke $name. $result"
                                } catch (e: Exception) {
                                    message = "Gagal gabung: ${e.message}"
                                } finally { busy = false }
                            }
                        },
                        enabled = !busy && joinText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Blue)
                    ) { Text("Gabung ke usaha itu", style = MaterialTheme.typography.labelLarge) }
                } else {
                    LedgerCard {
                        Column {
                            KvRow("Kode usaha", data.settings.workspaceCode, bold = true)
                            KvRow(
                                "Sinkron otomatis",
                                if (state.syncing) "Sedang menyinkron..." else "Aktif terus"
                            )
                            KvRow(
                                "Sinkron terakhir",
                                if (data.settings.lastSyncAt == 0L) "Belum pernah"
                                else java.text.SimpleDateFormat("d MMM HH.mm", java.util.Locale("in", "ID"))
                                    .format(java.util.Date(data.settings.lastSyncAt))
                            )
                            Text(
                                "Untuk HP karyawan pakai kode undangan pendek di bawah. Kode panjang berisi kunci utama usaha, jangan disebar.",
                                style = MaterialTheme.typography.bodySmall, color = Palette.Amber
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                clipboard.setText(
                                    AnnotatedString("${data.settings.workspaceCode}:${data.settings.syncKey}")
                                )
                                message = "Kode gabung disalin. Tempel di HP lain di menu Pengaturan."
                            },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Ink)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Salin kode panjang", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        message = withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                    } catch (e: Exception) {
                                        message = "Sinkron gagal: ${e.message}. Data lokal tetap aman."
                                    } finally { busy = false }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (busy) "Menyinkron..." else "Sinkron sekarang", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (isOwner && data.settings.workspaceCode.isNotBlank()) {
                    PrimaryButton("Buat kode undangan karyawan") {
                        busy = true
                        scope.launch {
                            try {
                                inviteCode = withContext(Dispatchers.IO) { Sync.createInvite(data) }
                                message = "Kode undangan dibuat, berlaku 24 jam dan hanya bisa dipakai sekali."
                            } catch (e: Exception) {
                                message = "Gagal membuat undangan: ${e.message}"
                            } finally { busy = false }
                        }
                    }
                    if (inviteCode.isNotBlank()) {
                        LedgerCard {
                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()) {
                                Text("Kode undangan karyawan", style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.Muted)
                                Text(inviteCode, style = MaterialTheme.typography.headlineMedium)
                                Text("Ketik kode pendek ini di HP karyawan saat gabung. Berlaku 24 jam, sekali pakai.",
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                                Spacer(Modifier.height(6.dp))
                                GhostButton("Salin kode undangan") {
                                    clipboard.setText(AnnotatedString(inviteCode))
                                    message = "Kode undangan disalin."
                                }
                            }
                        }
                    }
                    GhostButton("Ganti kunci sinkron (putuskan HP lama)", Palette.Red) {
                        showRotateDialog = true
                    }
                }
                if (message.isNotBlank()) {
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = Palette.Green)
                }

                }
                SectionTitle("Update aplikasi")
                LedgerCard {
                    Column {
                        KvRow("Versi terpasang", Updater.currentVersionName(context))
                        Text(
                            "Update terinstall langsung di atas versi ini. Data, pengaturan, dan kode usaha tetap aman, tidak perlu uninstall.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                        if (updateChecked && updateInfo == null) {
                            Spacer(Modifier.height(4.dp))
                            Text("Sudah versi terbaru.", style = MaterialTheme.typography.bodyMedium, color = Palette.Green)
                        }
                        val upd = updateInfo
                        if (upd != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Versi ${upd.versionName} tersedia. ${upd.notes}",
                                style = MaterialTheme.typography.bodyMedium, color = Palette.Amber
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (upd == null) {
                            PrimaryButton(if (busy) "Memeriksa..." else "Cek update", enabled = !busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        updateInfo = withContext(Dispatchers.IO) { Updater.check(context) }
                                        updateChecked = true
                                    } catch (e: Exception) {
                                        message = "Cek update gagal: ${e.message}"
                                    } finally { busy = false }
                                }
                            }
                        } else {
                            PrimaryButton(
                                if (downloadProgress == null) "Unduh dan install ${upd.versionName}"
                                else "Mengunduh ${downloadProgress}%",
                                enabled = downloadProgress == null
                            ) {
                                downloadProgress = 0
                                scope.launch {
                                    try {
                                        val file = withContext(Dispatchers.IO) {
                                            Updater.download(context, upd) { pct ->
                                                scope.launch { downloadProgress = pct }
                                            }
                                        }
                                        downloadProgress = null
                                        Updater.install(context, file)
                                    } catch (e: Exception) {
                                        downloadProgress = null
                                        message = "Update gagal: ${e.message}"
                                    }
                                }
                            }
                        }
                    }
                }

                if (isOwner) {
                SectionTitle("Backup")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val file = Export.writeBackup(context, state.data)
                            Export.shareFile(context, file, "application/json", "Backup SewaTrack")
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Ink)
                    ) { Text("Export backup", style = MaterialTheme.typography.labelLarge) }
                    Button(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Ink)
                    ) { Text("Pulihkan backup", style = MaterialTheme.typography.labelLarge) }
                }
                }
                Text(
                    "SewaTrack. Data utama tersimpan di HP ini, salinan sinkron tersimpan di server usaha kamu.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )


                editingMember?.let { member ->
                    var mName by remember(member.id) { mutableStateOf(member.name) }
                    var mPosition by remember(member.id) { mutableStateOf(member.position) }
                    var mPhone by remember(member.id) { mutableStateOf(member.phone) }
                    var mRole by remember(member.id) { mutableStateOf(if (member.role == Role.OWNER) 0 else 1) }
                    var mActive by remember(member.id) { mutableStateOf(member.active) }
                    AlertDialog(
                        onDismissRequest = { editingMember = null },
                        title = { Text("Anggota perusahaan") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextFieldS("Nama", mName, { mName = it })
                                TextFieldS("Jabatan", mPosition, { mPosition = it },
                                    helper = "Contoh: Owner, Admin, Driver, Gudang")
                                TextFieldS("Nomor HP", mPhone, { mPhone = it },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
                                ChoiceChips(listOf("Owner", "Karyawan"), mRole) { mRole = it }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Akses aktif", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Nonaktif memblokir aplikasi di HP anggota ini.",
                                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                        )
                                    }
                                    Switch(checked = mActive, onCheckedChange = { mActive = it })
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                state.update { d ->
                                    d.copy(members = d.members.map {
                                        if (it.id == member.id) it.copy(
                                            name = mName.trim(), position = mPosition.trim(),
                                            phone = mPhone.trim(),
                                            role = if (mRole == 0) Role.OWNER else Role.EMPLOYEE,
                                            active = mActive, updatedAt = nowMs()
                                        ) else it
                                    })
                                }
                                editingMember = null
                                message = "Struktur perusahaan diperbarui dan tersinkron."
                            }) { Text("Simpan") }
                        },
                        dismissButton = {
                            Row {
                                TextButton(onClick = {
                                    state.update { d ->
                                        d.copy(members = d.members.map {
                                            if (it.id == member.id)
                                                it.copy(deleted = true, updatedAt = nowMs()) else it
                                        })
                                    }
                                    editingMember = null
                                }) { Text("Hapus", color = Palette.Red) }
                                TextButton(onClick = { editingMember = null }) { Text("Batal") }
                            }
                        }
                    )
                }
                if (showRotateDialog) {
                    AlertDialog(
                        onDismissRequest = { showRotateDialog = false },
                        title = { Text("Ganti kunci sinkron?") },
                        text = {
                            Text(
                                "Kunci lama langsung tidak berlaku. Semua HP lain harus gabung ulang memakai kode gabung baru. " +
                                    "Pakai ini kalau kode gabung pernah bocor atau HP karyawan hilang."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showRotateDialog = false
                                busy = true
                                scope.launch {
                                    try {
                                        val newKey = withContext(Dispatchers.IO) { Sync.rotateKey(data) }
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(syncKey = newKey))
                                        }
                                        message = "Kunci sinkron diganti. Salin kode gabung baru untuk HP lain."
                                    } catch (e: Exception) {
                                        message = "Gagal mengganti kunci: ${e.message}"
                                    } finally { busy = false }
                                }
                            }) { Text("Ya, ganti kunci", color = Palette.Red) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showRotateDialog = false }) { Text("Batal") }
                        }
                    )
                }

                if (showSignOutDialog) {
                    AlertDialog(
                        onDismissRequest = { showSignOutDialog = false },
                        title = { Text("Sign out?") },
                        text = {
                            Text(
                                "Akun keluar dari HP ini dan sinkron berhenti. Data yang sudah ada di HP ini tetap tampil sebagai guest. " +
                                    "Masuk lagi cukup sign in pakai email dan password."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showSignOutDialog = false
                                state.update { d ->
                                    d.copy(settings = d.settings.copy(
                                        accountEmail = "", workspaceCode = "", syncKey = "",
                                        role = Role.OWNER, ownerUnlockedAt = 0L
                                    ))
                                }
                                message = "Sudah sign out. Data lokal tetap ada sebagai guest."
                            }) { Text("Sign out", color = Palette.Red) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSignOutDialog = false }) { Text("Batal") }
                        }
                    )
                }
                if (showPinDialog) {
                    AlertDialog(
                        onDismissRequest = { showPinDialog = false },
                        title = { Text("Masuk sebagai Owner") },
                        text = {
                            Column {
                                Text("Masukkan PIN owner untuk membuka laporan dan pengaturan usaha.")
                                Spacer(Modifier.height(6.dp))
                                TextFieldS("PIN owner", pinInput, { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val lockedUntil = data.settings.pinLockedUntil
                                when {
                                    lockedUntil > nowMs() -> {
                                        val minutes = ((lockedUntil - nowMs()) / 60000L) + 1
                                        message = "Terlalu banyak PIN salah. Coba lagi dalam $minutes menit."
                                    }
                                    data.settings.ownerPinHash.isNotBlank() &&
                                        verifyPin(pinInput, data.settings.ownerPinHash) -> {
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(
                                                role = Role.OWNER, pinFailCount = 0,
                                                pinLockedUntil = 0L, ownerUnlockedAt = nowMs()
                                            ))
                                        }
                                        state.ensureMember()
                                        showPinDialog = false
                                        message = "Masuk sebagai Owner. Sesi owner terkunci lagi setelah 30 menit."
                                    }
                                    else -> {
                                        val fails = data.settings.pinFailCount + 1
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(
                                                pinFailCount = fails,
                                                pinLockedUntil = if (fails >= 5) nowMs() + 5 * 60_000L else 0L
                                            ))
                                        }
                                        message = if (fails >= 5)
                                            "PIN salah 5 kali. Terkunci 5 menit."
                                        else
                                            "PIN owner salah atau belum dibuat di HP owner. Percobaan $fails dari 5."
                                    }
                                }
                            }) { Text("Masuk") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showPinDialog = false }) { Text("Batal") }
                        }
                    )
                }
                if (showSetPinDialog) {
                    AlertDialog(
                        onDismissRequest = { showSetPinDialog = false },
                        title = { Text("PIN owner") },
                        text = {
                            Column {
                                Text("PIN ini dipakai karyawan untuk masuk sebagai Owner. Minimal 4 angka, ikut tersinkron sebagai hash, PIN aslinya tidak disimpan.")
                                Spacer(Modifier.height(6.dp))
                                TextFieldS("PIN baru", pinInput, { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                if (pinInput.length >= 4) {
                                    state.update { d ->
                                        d.copy(settings = d.settings.copy(
                                            ownerPinHash = hashPin(pinInput), updatedAt = nowMs()
                                        ))
                                    }
                                    showSetPinDialog = false
                                    message = "PIN owner disimpan."
                                } else {
                                    message = "PIN minimal 4 angka."
                                }
                            }) { Text("Simpan PIN") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSetPinDialog = false }) { Text("Batal") }
                        }
                    )
                }
                Spacer(Modifier.height(96.dp))
            }
        }
    }
}
