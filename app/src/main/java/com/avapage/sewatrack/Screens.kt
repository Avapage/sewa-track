package com.avapage.sewatrack

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
                                Icons.Filled.Delete, contentDescription = Lang.t("Hapus pesanan batal", "Delete cancelled booking"),
                                tint = Palette.Red, modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(rental.itemsSummary(), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                if (stockWarning) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Palette.RedSoft)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            Lang.t("Stok kurang · ketuk untuk cek detail", "Not enough stock · tap for details"),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Red,
                            maxLines = 1, softWrap = false
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    Lang.t("${fmtDateShort(rental.startDay)} ${fmtMinute(rental.startMinute)} sampai ${fmtDateShort(rental.endDay)} ${fmtMinute(rental.endMinute)} • ${rental.days} hari • ${rental.method.label}", "${fmtDateShort(rental.startDay)} ${fmtMinute(rental.startMinute)} to ${fmtDateShort(rental.endDay)} ${fmtMinute(rental.endMinute)} • ${rental.days} days • ${rental.method.label}") +
                        if (rental.ongkos > 0) " ${fmtRpShort(rental.ongkos)}" else "",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            rental.lunas -> Lang.t("Lunas ${fmtRp(rental.total)}", "Paid in full ${fmtRp(rental.total)}")
                            rental.dpPaid -> Lang.t("DP masuk ${fmtRpShort(rental.dpAmount)} • sisa ${fmtRp(rental.sisa)}", "Down payment received ${fmtRpShort(rental.dpAmount)} • remaining ${fmtRp(rental.sisa)}")
                            else -> Lang.t("Sisa ${fmtRp(rental.sisa)} dari ${fmtRp(rental.total)}", "Remaining ${fmtRp(rental.sisa)} of ${fmtRp(rental.total)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (rental.lunas) Palette.Green else Palette.Red,
                        fontFamily = Tabular, modifier = Modifier.weight(1f)
                    )
                    if (rental.guarantee != Guarantee.NONE) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            Lang.t("Jaminan ${rental.guarantee.label}", "Guarantee ${rental.guarantee.label}"),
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
        modifier.fillMaxHeight().heightIn(min = 96.dp).clip(RoundedCornerShape(16.dp)).background(Palette.Card)
            .border(1.dp, Palette.Line, RoundedCornerShape(16.dp))
    ) {
        Column {
            Box(Modifier.padding(start = 12.dp, top = 10.dp).width(28.dp).height(2.dp)
                    .clip(RoundedCornerShape(50)).background(color))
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
    var nowTick by remember { mutableStateOf(nowMs()) }
    LaunchedEffect(data.settings.timeZoneId) {
        while (true) {
            nowTick = nowMs()
            // Align to the next whole second so the tick does not drift.
            kotlinx.coroutines.delay(1000L - (nowTick % 1000L))
        }
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = state.syncing,
        onRefresh = { state.runAutoSync() },
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        item {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        data.settings.businessName.ifBlank { "SewaTrack" },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        fmtDate(AppTime.at(nowTick, data.settings.timeZoneId).toLocalDate().toEpochDay()) +
                            "  •  " + fmtClock(nowTick, data.settings.timeZoneId),
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                        fontFamily = Tabular
                    )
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
                StatTile(Lang.t("Keluar hari ini", "Going out today"), outToday.size.toString(), Lang.t("antar / COD / ambil", "delivery / COD / pickup"), Palette.Blue, Modifier.weight(1f))
                StatTile(Lang.t("Kembali hari ini", "Due back today"), dueToday.size.toString(), Lang.t("cek jaminan", "check guarantee"), Palette.Amber, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Telat", "Overdue"), overdue.size.toString(), Lang.t("harus ditagih", "to collect"), if (overdue.isEmpty()) Palette.Green else Palette.Red, Modifier.weight(1f))
                StatTile(Lang.t("Sisa tagihan", "Remaining balance"), fmtRpShort(unpaid.sumOf { it.sisa }), Lang.t("${unpaid.size} transaksi", "${unpaid.size} rentals"), if (unpaid.isEmpty()) Palette.Green else Palette.Red, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Sedang keluar", "Currently out"), data.liveItems.filter { !it.isPaket }.sumOf { data.outToday(it) }.toString(), Lang.t("unit di customer", "units with customers"), Palette.Ink, Modifier.weight(1f))
                StatTile(Lang.t("Stok kritis", "Critical stock"), critical.size.toString(), Lang.t("sisa 0 sampai 1 hari ini", "0 to 1 left today"), if (critical.isEmpty()) Palette.Green else Palette.Amber, Modifier.weight(1f))
            }
        }

        if (data.liveItems.isEmpty()) {
            item {
                EmptyState(
                    Lang.t("Mulai dari inventory", "Start with your inventory"),
                    Lang.t("Tambah barang dulu, harga per hari dan qty-nya. Setelah itu transaksi sewa bisa dibuat dan stok per tanggal dihitung otomatis.", "Add your items first, with the price per day and quantity. After that you can create rentals and stock by date is calculated automatically."),
                    Lang.t("Tambah barang", "Add item"), onAddItem
                )
            }
        } else if (overdue.isEmpty() && dueToday.isEmpty() && outToday.isEmpty()) {
            item {
                EmptyState(
                    Lang.t("Hari ini bersih", "All clear today"),
                    Lang.t("Tidak ada yang harus keluar, kembali, atau telat. Booking berikutnya tampil di bawah dan di Jadwal.", "Nothing is going out, due back, or overdue. Upcoming bookings appear below and in the Schedule."),
                    Lang.t("Buat sewa baru", "Create new rental"), onNewRental
                )
            }
        }

        if (overdue.isNotEmpty()) {
            item { SectionTitle(Lang.t("Telat kembali", "Overdue returns"), Lang.t("${overdue.size} transaksi", "${overdue.size} rentals")) }
            items(overdue, key = { it.id }, contentType = { "row" }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (outToday.isNotEmpty()) {
            item { SectionTitle(Lang.t("Keluar hari ini", "Going out today"), Lang.t("urut jam", "by time")) }
            items(outToday, key = { it.id }, contentType = { "row" }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (dueToday.isNotEmpty()) {
            item { SectionTitle(Lang.t("Kembali hari ini", "Due back today"), Lang.t("urut jam", "by time")) }
            items(dueToday, key = { it.id }, contentType = { "row" }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (critical.isNotEmpty()) {
            item { SectionTitle(Lang.t("Stok kritis hari ini", "Critical stock today")) }
            item {
                LedgerCard {
                    Column {
                        critical.take(8).forEach { (item, avail) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    Lang.t("sisa $avail dari ${item.totalQty}", "$avail of ${item.totalQty} left"),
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
            item { SectionTitle(Lang.t("Besok", "Tomorrow"), Lang.t("${tomorrow.size} agenda", "${tomorrow.size} scheduled")) }
            items(tomorrow, key = { it.id }, contentType = { "row" }) { r ->
                RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        item {
            Spacer(Modifier.height(96.dp))
        }
    }
    }
}

@Composable
fun JadwalScreen(state: AppState, onOpenRental: (String) -> Unit) {
    val data = state.data
    var month by remember { mutableStateOf(YearMonth.from(today())) }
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

    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        item {
            TopBar(Lang.t("Jadwal dan stok", "Schedule and stock"), Lang.t("Ketuk tanggal untuk lihat sisa barang", "Tap a date to see remaining stock"))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = Lang.t("Bulan sebelumnya", "Previous month"))
                }
                androidx.compose.animation.AnimatedContent(
                    targetState = month, label = "monthSlide",
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (androidx.compose.animation.slideInHorizontally { it / 3 * dir } +
                            androidx.compose.animation.fadeIn())
                            .togetherWith(
                                androidx.compose.animation.slideOutHorizontally { -it / 3 * dir } +
                                    androidx.compose.animation.fadeOut()
                            )
                    }
                ) { shown ->
                    Text(fmtMonth(shown.atDay(1)), style = MaterialTheme.typography.titleMedium)
                }
                GhostButton(Lang.t("Hari ini", "Today")) { month = YearMonth.from(today()); selected = today() }
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = Lang.t("Bulan berikutnya", "Next month"))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf(Lang.t("Sen", "Mon"), Lang.t("Sel", "Tue"), Lang.t("Rab", "Wed"), Lang.t("Kam", "Thu"), Lang.t("Jum", "Fri"), Lang.t("Sab", "Sat"), Lang.t("Min", "Sun")).forEach {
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
                        val cellScale by androidx.compose.animation.core.animateFloatAsState(
                            if (date == selected) 1.06f else 1f,
                            androidx.compose.animation.core.spring(dampingRatio = 0.6f),
                            label = "dateScale"
                        )
                        Box(
                            Modifier.weight(1f).height(52.dp)
                                .graphicsLayer {
                                    scaleX = cellScale; scaleY = cellScale
                                }
                                .clip(RoundedCornerShape(10.dp))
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
                Lang.t("● agenda keluar atau kembali  ● barang habis  ◯ hari ini", "● going out or due back  ● out of stock  ◯ today"),
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
            )
            SectionTitle(Lang.t("Sisa stok ${fmtDate(selected.toEpochDay())}", "Remaining stock on ${fmtDate(selected.toEpochDay())}"))
            if (data.liveItems.isEmpty()) {
                Text(Lang.t("Belum ada barang.", "No items yet."), color = Palette.Muted, style = MaterialTheme.typography.bodyMedium)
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
                                            Lang.t("Paket ${fmtRp(item.pricePerDay)}/hari • isi ${item.compositionSummary()}", "Package ${fmtRp(item.pricePerDay)}/day • contains ${item.compositionSummary()}")
                                        else
                                            Lang.t("${fmtRp(item.pricePerDay)}/hari • total ${item.totalQty}", "${fmtRp(item.pricePerDay)}/day • total ${item.totalQty}") +
                                                if (item.maintenanceQty > 0) Lang.t(" • perawatan ${item.maintenanceQty}", " • maintenance ${item.maintenanceQty}") else "",
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                StatusPill(
                                    if (item.isPaket) Lang.t("bisa $avail paket", "$avail packages available") else Lang.t("sisa $avail", "$avail left"),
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
            SectionTitle(Lang.t("Transaksi di tanggal ini", "Rentals on this date"), "${dayRentals.size}")
        }
        if (dayRentals.isEmpty()) {
            item { Text(Lang.t("Tidak ada transaksi yang menyentuh tanggal ini.", "No rentals touch this date."), color = Palette.Muted, style = MaterialTheme.typography.bodyMedium) }
        }
        items(dayRentals, key = { it.id }, contentType = { "row" }) { r ->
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
            data.liveRentals.count { it.status == RentalStatus.BOOKING },
            data.liveRentals.count { it.status == RentalStatus.KELUAR },
            data.liveRentals.count { it.isOverdue() },
            data.liveRentals.count { it.sisa > 0 && it.status != RentalStatus.BATAL },
            data.liveRentals.count { it.status == RentalStatus.SELESAI },
            data.liveRentals.size
        )
    }
    val filters = listOf("Booking", Lang.t("Disewa", "Out now"), Lang.t("Telat", "Overdue"), Lang.t("Belum lunas", "Unpaid"), Lang.t("Selesai", "Completed"), Lang.t("Semua", "All"))
        .mapIndexed { i, label -> "$label ${filterCounts[i]}" }
    val rentals = remember(data, query, filter) { data.liveRentals.filter { r ->
        val matchFilter = when (filter) {
            0 -> r.status == RentalStatus.BOOKING
            1 -> r.status == RentalStatus.KELUAR
            2 -> r.isOverdue()
            3 -> r.sisa > 0 && r.status != RentalStatus.BATAL
            4 -> r.status == RentalStatus.SELESAI
            else -> true
        }
        val matchQuery = query.isBlank() ||
            r.customerName.contains(query, true) || r.code.contains(query, true) ||
            r.itemsSummary().contains(query, true) || r.phone.contains(query)
        matchFilter && matchQuery
    }.sortedWith(compareByDescending<Rental> { it.isOverdue() }.thenBy { it.startDay }.thenBy { it.startMinute }) }

    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        stickyHeader {
            Column(Modifier.background(Palette.Paper)) {
            HorizontalDivider(color = Palette.Line)
            }
        }
        item {
            TopBar(Lang.t("Transaksi sewa", "Rental transactions"), Lang.t("${data.liveRentals.size} transaksi", "${data.liveRentals.size} rentals"))
            TextFieldS(Lang.t("Cari customer, barang, kode, nomor WA", "Search customer, item, code, WhatsApp number"), query, { query = it })
            Spacer(Modifier.height(12.dp))
            Box {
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
            Box(
                Modifier.align(Alignment.CenterEnd).width(36.dp).height(38.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(Color.Transparent, Palette.Paper)
                        )
                    )
            )
            }
            if (batalList.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Lang.t("${batalList.size} pesanan batal", "${batalList.size} cancelled bookings"),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                        modifier = Modifier.weight(1f)
                    )
                    if (data.settings.role == Role.OWNER) {
                        GhostButton(Lang.t("Hapus semua batal", "Delete all cancelled"), Palette.Red) { deleteAllBatal = true }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (rentals.isEmpty()) {
            item {
                EmptyState(
                    Lang.t("Tidak ada transaksi di filter ini", "No rentals match this filter"),
                    Lang.t("Coba filter lain, atau buat sewa baru. Stok dan tanggalnya dicek otomatis.", "Try another filter, or create a new rental. Stock and dates are checked automatically."),
                    Lang.t("Buat sewa baru", "Create new rental"), onNewRental
                )
            }
        }
        items(rentals, key = { it.id }, contentType = { "row" }) { r ->
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            val dismissState = androidx.compose.material3.rememberSwipeToDismissBoxState(
                confirmValueChange = { value ->
                    if (value != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                        haptic.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                        )
                        onOpenRental(r.id)
                    }
                    false
                }
            )
            androidx.compose.material3.SwipeToDismissBox(
                state = dismissState,
                enableDismissFromEndToStart = false,
                backgroundContent = {
                    Box(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                            .background(Palette.GreenSoft).padding(start = 18.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            Lang.t("Buka detail", "Open details"),
                            style = MaterialTheme.typography.labelLarge, color = Palette.Green
                        )
                    }
                }
            ) {
                RentalRow(r, stockWarning = data.hasStockConflict(r), onDelete = if (data.settings.role == Role.OWNER) ({ deleteTarget = r }) else null, modifier = Modifier.animateItem()) { onOpenRental(r.id) }
            }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(Lang.t("Hapus permanen ${target.code}?", "Permanently delete ${target.code}?")) },
            text = { Text(Lang.t("Pesanan batal ${target.customerName} dihapus dari daftar dan ikut terhapus di HP lain yang tersinkron. Tidak bisa dikembalikan.", "The cancelled booking for ${target.customerName} will be removed from the list and from other synced phones. This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = { state.deleteRental(target); deleteTarget = null }) {
                    Text(Lang.t("Ya, hapus", "Yes, delete"), color = Palette.Red)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(Lang.t("Tidak", "No")) } }
        )
    }
    if (deleteAllBatal) {
        AlertDialog(
            onDismissRequest = { deleteAllBatal = false },
            title = { Text(Lang.t("Hapus semua pesanan batal?", "Delete all cancelled bookings?")) },
            text = { Text(Lang.t("${batalList.size} pesanan batal dihapus permanen dari daftar dan HP lain yang tersinkron. Laporan keuangan tidak berubah. Tidak bisa dikembalikan.", "${batalList.size} cancelled bookings will be permanently removed from the list and other synced phones. Financial reports do not change. This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    batalList.forEach { state.deleteRental(it) }
                    deleteAllBatal = false
                }) { Text(Lang.t("Ya, hapus semua", "Yes, delete all"), color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { deleteAllBatal = false }) { Text(Lang.t("Tidak", "No")) } }
        )
    }
}

@Composable
fun BarangScreen(state: AppState, onAddItem: () -> Unit, onEditItem: (String) -> Unit) {
    val data = state.data
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var downloaded by remember { mutableStateOf<Pair<java.io.File, String>?>(null) }
    var previewFile by remember { mutableStateOf<java.io.File?>(null) }
    val itemsList = remember(data, query) {
        data.liveItems.filter {
            query.isBlank() || it.name.contains(query, true) || it.category.contains(query, true)
        }
    }
    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        stickyHeader {
            Column(Modifier.background(Palette.Paper)) {
            HorizontalDivider(color = Palette.Line)
            }
        }
        item {
            TopBar(Lang.t("Inventory barang", "Item inventory"), Lang.t("${data.liveItems.size} jenis barang", "${data.liveItems.size} item types"))
            TextFieldS(Lang.t("Cari barang atau kategori", "Search items or categories"), query, { query = it })
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Total unit", "Total units"), data.liveItems.filter { !it.isPaket }.sumOf { it.totalQty }.toString(), Lang.t("barang satuan", "individual items"), Palette.Ink, Modifier.weight(1f))
                StatTile(Lang.t("Sedang keluar", "Currently out"), data.liveItems.filter { !it.isPaket }.sumOf { data.outToday(it) }.toString(), Lang.t("unit di customer", "units with customers"), Palette.Blue, Modifier.weight(1f))
                StatTile(Lang.t("Perawatan", "Maintenance"), data.liveItems.sumOf { it.maintenanceQty }.toString(), Lang.t("tidak disewakan", "not rentable"), Palette.Amber, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    GhostButton(Lang.t("Preview PDF inventory", "Preview inventory PDF")) {
                        previewFile = Export.writeInventoryPdf(context, data)
                    }
                }
                Box(Modifier.weight(1f)) {
                    PrimaryButton(Lang.t("Download PDF inventory", "Download inventory PDF")) {
                        val file = Export.writeInventoryPdf(context, data)
                        Export.saveToDownloads(context, file, "application/pdf")
                        downloaded = file to "application/pdf"
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (itemsList.isEmpty()) {
            item {
                EmptyState(
                    Lang.t("Inventory masih kosong", "Inventory is still empty"),
                    Lang.t("Tambah barang pertama dengan harga per hari dan qty. Sisa per tanggal akan dihitung dari transaksi.", "Add your first item with its price per day and quantity. Remaining stock by date is calculated from rentals."),
                    Lang.t("Tambah barang", "Add item"), onAddItem
                )
            }
        }
        items(itemsList, key = { it.id }, contentType = { "row" }) { item ->
            val availToday = data.availableOn(item, today())
            val out = data.outToday(item)
            LedgerCard(modifier = Modifier.animateItem(), onClick = if (data.settings.role == Role.OWNER) ({ onEditItem(item.id) }) else null) {
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Palette.GreenSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            item.name.trim().take(1).uppercase().ifBlank { "?" },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (item.isPaket) Palette.Amber else Palette.Green
                        )
                    }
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
                                if (item.isPaket) Lang.t("${fmtRp(item.pricePerDay)}/paket/hari", "${fmtRp(item.pricePerDay)}/package/day") else Lang.t("${fmtRp(item.pricePerDay)}/hari", "${fmtRp(item.pricePerDay)}/day"),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                        Text(
                            if (item.isPaket)
                                Lang.t("Isi: ${item.compositionSummary()} • keluar $out paket", "Contains: ${item.compositionSummary()} • $out packages out")
                            else
                                Lang.t("Total ${item.totalQty} • keluar $out", "Total ${item.totalQty} • $out out") +
                                    if (item.maintenanceQty > 0) Lang.t(" • perawatan ${item.maintenanceQty}", " • maintenance ${item.maintenanceQty}") else "",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    StatusPill(
                        if (item.isPaket) Lang.t("bisa $availToday paket", "$availToday packages available") else Lang.t("sisa $availToday", "$availToday left"),
                        when { availToday <= 0 -> Palette.Red; availToday <= 2 -> Palette.Amber; else -> Palette.Green },
                        when { availToday <= 0 -> Palette.RedSoft; availToday <= 2 -> Palette.AmberSoft; else -> Palette.GreenSoft }
                    )
                }
                if (!item.isPaket && item.totalQty > 0) {
                    Spacer(Modifier.height(8.dp))
                    val frac = (availToday.toFloat() / item.totalQty).coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxWidth().height(3.dp)
                            .clip(RoundedCornerShape(50)).background(Palette.Line.copy(alpha = 0.5f))
                    ) {
                        Box(
                            Modifier.fillMaxWidth(androidx.compose.animation.core.animateFloatAsState(frac, androidx.compose.animation.core.spring(dampingRatio = 0.8f), label = "stockBar").value).height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    when {
                                        availToday <= 0 -> Palette.Red
                                        availToday <= 2 -> Palette.Amber
                                        else -> Palette.Green
                                    }
                                )
                        )
                    }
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
    downloaded?.let { (file, mime) ->
        AlertDialog(
            onDismissRequest = { downloaded = null },
            title = { Text(Lang.t("Sudah terdownload", "Downloaded")) },
            text = { Text(Lang.t("${file.name} tersimpan di folder Download. Mau sekalian dikirim?", "${file.name} is saved in the Downloads folder. Send it now as well?")) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        downloaded = null
                        Export.openFile(context, file, mime)
                    }) { Text(Lang.t("Buka", "Open")) }
                    TextButton(onClick = {
                        downloaded = null
                        Export.shareFile(context, file, mime, Lang.t("Laporan inventory", "Inventory report"))
                    }) { Text(Lang.t("Kirim", "Send")) }
                }
            },
            dismissButton = {
                TextButton(onClick = { downloaded = null }) { Text(Lang.t("Nanti saja", "Later")) }
            }
        )
    }
    previewFile?.let { file ->
        PdfPreviewDialog(
            file = file,
            title = Lang.t("Preview laporan inventory", "Inventory report preview"),
            onDismiss = { previewFile = null },
            onShare = {
                Export.shareFile(context, file, "application/pdf", Lang.t("Laporan inventory PDF", "Inventory report PDF"))
            }
        )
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
    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        item {
            TopBar("Customer", Lang.t("${data.liveCustomers.size} customer", "${data.liveCustomers.size} customers"))
            TextFieldS(Lang.t("Cari nama atau nomor WA", "Search name or WhatsApp number"), query, { query = it })
            Spacer(Modifier.height(14.dp))
        }
        if (customers.isEmpty()) {
            item {
                EmptyState(
                    Lang.t("Belum ada customer", "No customers yet"),
                    Lang.t("Customer juga otomatis tersimpan saat kamu membuat transaksi sewa pertama.", "Customers are also saved automatically when you create your first rental."),
                    Lang.t("Tambah customer", "Add customer"), onAddCustomer
                )
            }
        }
        items(customers, key = { it.id }, contentType = { "row" }) { c ->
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
                                Lang.t("${history.size} kali sewa • total ${fmtRpShort(history.sumOf { it.total })}", "${history.size} rentals • total ${fmtRpShort(history.sumOf { it.total })}") +
                                    if (lateCount > 0) Lang.t(" • $lateCount telat sekarang", " • $lateCount overdue now") else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lateCount > 0) Palette.Red else Palette.Muted
                            )
                        }
                        if (unpaid > 0) StatusPill(Lang.t("sisa ${fmtRpShort(unpaid)}", "remaining ${fmtRpShort(unpaid)}"), Palette.Red, Palette.RedSoft)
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
                                    context.startActivity(Reminders.waIntent(c.phone, Lang.t("Halo ${c.name}, ini ${data.settings.businessName}.", "Hello ${c.name}, this is ${data.settings.businessName}.")))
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
    var period by remember { mutableStateOf(1) } // 0: 7 hari, 1: bulan pilihan, 2: rentang bebas, 3: semua
    var monthOffset by remember { mutableStateOf(0) }
    var rangeFrom by remember { mutableStateOf(today().withDayOfMonth(1).toEpochDay()) }
    var rangeTo by remember { mutableStateOf(today().toEpochDay()) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Expense?>(null) }
    var undoExpense by remember { mutableStateOf<Expense?>(null) }
    val t = today()
    val monthDate = t.plusMonths(monthOffset.toLong())
    val rangeStart = minOf(rangeFrom, rangeTo)
    val rangeEnd = maxOf(rangeFrom, rangeTo)
    val (fromDay, toDay) = when (period) {
        0 -> t.minusDays(6).toEpochDay() to Long.MAX_VALUE
        1 -> monthDate.withDayOfMonth(1).toEpochDay() to
            monthDate.withDayOfMonth(monthDate.lengthOfMonth()).toEpochDay()
        2 -> rangeStart to rangeEnd
        else -> Long.MIN_VALUE to Long.MAX_VALUE
    }
    val expenses = data.expensesBetween(fromDay, toDay)
    val total = expenses.sumOf { it.amount }
    val fromIncome = expenses.filter { it.source != "CASH" }.sumOf { it.amount }
    val fromCash = total - fromIncome
    val byCategory = expenses.groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }

    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        stickyHeader {
            Column(Modifier.background(Palette.Paper)) {
            HorizontalDivider(color = Palette.Line)
            }
        }
        item {
            TopBar(Lang.t("Pengeluaran", "Expenses"), Lang.t("Tercatat terpisah, tersinkron ke laporan keuangan", "Recorded separately, synced into financial reports"))
            ChoiceChips(
                listOf(
                    Lang.t("7 hari", "7 days"), Lang.t("Bulan", "Month"),
                    Lang.t("Rentang", "Range"), Lang.t("Semua", "All")
                ), period
            ) { period = it }
            if (period == 1) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthOffset -= 1 }) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = Lang.t("Bulan sebelumnya", "Previous month"))
                    }
                    Text(
                        fmtMonth(monthDate),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    IconButton(onClick = { monthOffset += 1 }) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = Lang.t("Bulan berikutnya", "Next month"))
                    }
                }
                if (monthOffset != 0) {
                    TextButton(onClick = { monthOffset = 0 }, modifier = Modifier.fillMaxWidth()) {
                        Text(Lang.t("Kembali ke bulan ini", "Back to this month"))
                    }
                }
            }
            if (period == 2) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField(Lang.t("Dari tanggal", "From date"), rangeFrom, { rangeFrom = it }, Modifier.weight(1f))
                    DateField(Lang.t("Sampai tanggal", "To date"), rangeTo, { rangeTo = it }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Total pengeluaran", "Total expenses"), fmtRp(total), Lang.t("${expenses.size} catatan", "${expenses.size} entries"), Palette.Red, Modifier.weight(1f))
                StatTile(
                    Lang.t("Hari ini", "Today"),
                    fmtRp(data.expensesBetween(t.toEpochDay(), t.toEpochDay()).sumOf { it.amount }),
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
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 6.dp))
                        KvRow(Lang.t("Dari saldo penghasilan", "From income balance"), fmtRp(fromIncome))
                        KvRow(Lang.t("Dari kas usaha", "From business cash"), fmtRp(fromCash))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(Lang.t("Catat pengeluaran", "Record expense")) { adding = true }
            Spacer(Modifier.height(14.dp))
        }
        if (expenses.isEmpty()) {
            item {
                EmptyState(
                    Lang.t("Belum ada pengeluaran di periode ini", "No expenses in this period"),
                    Lang.t("Catat bensin, perawatan, gaji, dan biaya operasional lain. Totalnya otomatis mengurangi laba bersih di Laporan keuangan.", "Record fuel, maintenance, wages, and other operating costs. The total automatically reduces net profit in Financial reports.")
                )
            }
        }
        items(expenses, key = { it.id }, contentType = { "row" }) { expense ->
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
                                if (expense.source == "CASH") Lang.t("dari kas usaha", "from business cash")
                                else Lang.t("dari saldo penghasilan", "from income balance"),
                                expense.createdBy.takeIf { it.isNotBlank() }?.let { Lang.t("oleh ${it.substringBefore(' ')}", "by ${it.substringBefore(' ')}") } ?: "",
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
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }

    if (adding || editing != null) {
        ExpenseDialog(
            onDelete = if (editing != null) ({
                deleteTarget = editing; editing = null
            }) else null,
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
            title = { Text(Lang.t("Hapus pengeluaran?", "Delete expense?")) },
            text = { Text(Lang.t("${target.title} ${fmtRp(target.amount)} dihapus dan ikut terhapus di HP lain yang tersinkron.", "${target.title} ${fmtRp(target.amount)} will be deleted here and on other synced phones.")) },
            confirmButton = {
                TextButton(onClick = {
                    state.update { d ->
                        d.copy(expenses = d.expenses.map {
                            if (it.id == target.id) it.copy(deleted = true, updatedAt = nowMs()) else it
                        })
                    }
                    undoExpense = target
                    deleteTarget = null
                }) { Text(Lang.t("Ya, hapus", "Yes, delete"), color = Palette.Red) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(Lang.t("Tidak", "No")) }
            }
        )
    }
    undoExpense?.let { gone ->
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(14.dp)).background(Palette.Ink)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Lang.t("Pengeluaran dihapus", "Expense deleted"),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    state.update { d ->
                        d.copy(expenses = d.expenses.map {
                            if (it.id == gone.id) it.copy(deleted = false, updatedAt = nowMs()) else it
                        })
                    }
                    undoExpense = null
                }) { Text(Lang.t("Urungkan", "Undo"), color = Palette.Gold) }
                TextButton(onClick = { undoExpense = null }) {
                    Text(Lang.t("Tutup", "Dismiss"), color = Color.White)
                }
            }
        }
    }
}

@Composable
fun ExpenseDialog(onDelete: (() -> Unit)? = null,initial: Expense?, onDismiss: () -> Unit, onSave: (Expense) -> Unit) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var categoryIndex by remember {
        mutableStateOf(EXPENSE_CATEGORIES.indexOf(initial?.category).coerceAtLeast(0))
    }
    var amount by remember { mutableStateOf(initial?.amount ?: 0L) }
    var sourceIndex by remember { mutableStateOf(if (initial?.source == "CASH") 1 else 0) }
    var day by remember { mutableStateOf(initial?.day ?: today().toEpochDay()) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) Lang.t("Catat pengeluaran", "Record expense") else Lang.t("Edit pengeluaran", "Edit expense")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextFieldS(Lang.t("Untuk apa", "What for"), title, { title = it }, helper = Lang.t("Contoh: bensin antar, servis kompor, gaji", "Example: delivery fuel, stove service, wages"))
                WrapChips(EXPENSE_CATEGORIES, categoryIndex) { categoryIndex = it }
                MoneyField(Lang.t("Nominal", "Amount"), amount, { amount = it })
                Text(Lang.t("Uangnya diambil dari", "Paid from"), style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                ChoiceChips(
                    listOf(Lang.t("Saldo penghasilan", "Income balance"), Lang.t("Kas usaha", "Business cash")),
                    sourceIndex
                ) { sourceIndex = it }
                Text(
                    if (sourceIndex == 0) Lang.t(
                        "Diambil dari uang penghasilan yang sudah masuk.",
                        "Taken from income already received."
                    ) else Lang.t(
                        "Diambil dari kas yang sudah ada. Tetap tercatat sebagai biaya dan mengurangi kas di laporan.",
                        "Taken from existing cash. Still counts as an expense and reduces cash in reports."
                    ),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                DateField(Lang.t("Tanggal", "Date"), day, { day = it }, Modifier.fillMaxWidth())
                TextFieldS(Lang.t("Catatan", "Note"), note, { note = it }, singleLine = false)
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
                            source = if (sourceIndex == 1) "CASH" else "INCOME",
                            updatedAt = nowMs()
                        )
                    )
                }
            ) { Text(Lang.t("Simpan", "Save")) }
        },
        dismissButton = {
            Row {
                if (initial != null && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(Lang.t("Hapus", "Delete"), color = Palette.Red)
                    }
                }
                TextButton(onClick = onDismiss) { Text(Lang.t("Batal", "Cancel")) }
            }
        }
    )
}

@Composable
fun LaporanScreen(state: AppState, onOpenRental: (String) -> Unit) {
    val context = LocalContext.current
    val data = state.data
    var period by remember { mutableStateOf(1) } // 0: 7 hari, 1: bulan pilihan, 2: rentang bebas, 3: semua
    var monthOffset by remember { mutableStateOf(0) }
    var rangeFrom by remember { mutableStateOf(today().withDayOfMonth(1).toEpochDay()) }
    var rangeTo by remember { mutableStateOf(today().toEpochDay()) }
    var exportChoice by remember { mutableStateOf(false) }
    var downloaded by remember { mutableStateOf<Pair<java.io.File, String>?>(null) }
    var previewFile by remember { mutableStateOf<java.io.File?>(null) }
    val t = today()
    val monthDate = t.plusMonths(monthOffset.toLong())
    val rangeStart = minOf(rangeFrom, rangeTo)
    val rangeEnd = maxOf(rangeFrom, rangeTo)
    val (label, fromDay, toDay) = when (period) {
        0 -> Triple(Lang.t("7 hari terakhir", "Last 7 days"), t.minusDays(6).toEpochDay(), Long.MAX_VALUE)
        1 -> Triple(
            fmtMonth(monthDate),
            monthDate.withDayOfMonth(1).toEpochDay(),
            monthDate.withDayOfMonth(monthDate.lengthOfMonth()).toEpochDay()
        )
        2 -> Triple(
            fmtDate(rangeStart) + " - " + fmtDate(rangeEnd), rangeStart, rangeEnd
        )
        else -> Triple(Lang.t("Semua transaksi", "All rentals"), Long.MIN_VALUE, Long.MAX_VALUE)
    }
    // Period reports include upcoming bookings inside the chosen period.
    // Never bound at today: future bookings this month must stay visible.
    val rentals = remember(data, period, monthOffset, rangeFrom, rangeTo) {
        data.liveRentals
            .filter { it.status != RentalStatus.BATAL && it.startDay in fromDay..toDay }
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
    val expenses = data.expensesBetween(fromDay, toDay)
    val expenseTotal = expenses.sumOf { it.amount }
    val expenseFromIncome = expenses.filter { it.source != "CASH" }.sumOf { it.amount }
    val expenseFromCash = expenseTotal - expenseFromIncome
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
            val prevMonth = monthDate.minusMonths(1)
            prevMonth.withDayOfMonth(1).toEpochDay() to
                prevMonth.withDayOfMonth(prevMonth.lengthOfMonth()).toEpochDay()
        }
        2 -> {
            val length = rangeEnd - rangeStart + 1
            (rangeStart - length) to (rangeStart - 1)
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
        previous == 0L -> if (current == 0L) Lang.t("tetap", "unchanged") else Lang.t("baru", "new")
        else -> {
            val change = (current - previous) * 100.0 / kotlin.math.abs(previous)
            (if (change >= 0) "+" else "") +
                String.format(java.util.Locale.US, "%.1f%%", change) + Lang.t(" dari periode lalu", " from last period")
        }
    }
    fun setCompanyPercent(pct: Int) {
        state.update { d ->
            d.copy(settings = d.settings.copy(
                ongkosCompanyPercent = pct.coerceIn(0, 100), updatedAt = nowMs()
            ))
        }
    }

    LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
        item {
            TopBar(Lang.t("Laporan keuangan", "Financial reports"), "$label • ${fmtTimestamp(nowMs())}")
            ChoiceChips(
                listOf(
                    Lang.t("7 hari", "7 days"), Lang.t("Bulan", "Month"),
                    Lang.t("Rentang", "Range"), Lang.t("Semua", "All")
                ), period
            ) { period = it }
            if (period == 1) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { monthOffset -= 1 }) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = Lang.t("Bulan sebelumnya", "Previous month"))
                    }
                    Text(
                        fmtMonth(monthDate),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    IconButton(onClick = { monthOffset += 1 }) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = Lang.t("Bulan berikutnya", "Next month"))
                    }
                }
                if (monthOffset != 0) {
                    TextButton(
                        onClick = { monthOffset = 0 },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(Lang.t("Kembali ke bulan ini", "Back to this month")) }
                }
            }
            if (period == 2) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField(Lang.t("Dari tanggal", "From date"), rangeFrom,
                        { rangeFrom = it }, Modifier.weight(1f))
                    DateField(Lang.t("Sampai tanggal", "To date"), rangeTo,
                        { rangeTo = it }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(14.dp))

            // Simple in-app summary. The formal printed style lives only in the PDF export.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Nilai sewa", "Rental value"), fmtRp(total), Lang.t("${rentals.size} transaksi", "${rentals.size} rentals"), Palette.Ink, Modifier.weight(1f))
                StatTile(Lang.t("Sudah masuk", "Received"), fmtRp(paid), Lang.t("termasuk DP", "including down payments"), Palette.Green, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Sisa tagihan", "Remaining balance"), fmtRp(sisa), Lang.t("${unpaidList.size} belum lunas", "${unpaidList.size} unpaid"), if (sisa > 0) Palette.Red else Palette.Green, Modifier.weight(1f))
                StatTile(Lang.t("Ongkos terkumpul", "Delivery fees collected"), fmtRp(ongkos), Lang.t("antar dan COD", "delivery and COD"), Palette.Blue, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Lang.t("Pengeluaran", "Expenses"), fmtRp(expenseTotal), Lang.t("penghasilan ${fmtRp(expenseFromIncome)} • kas ${fmtRp(expenseFromCash)}", "income ${fmtRp(expenseFromIncome)} • cash ${fmtRp(expenseFromCash)}"), Palette.Red, Modifier.weight(1f))
                StatTile(Lang.t("Bersih masuk", "Net received"), fmtRp(netCash), Lang.t("masuk - semua pengeluaran", "inflow - all expenses"),
                    if (netCash >= 0) Palette.Green else Palette.Red, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            SectionTitle(Lang.t("Bagi ongkos", "Delivery split"), Lang.t("perusahaan $companyPercent% \u2022 driver $driverPercent%", "company $companyPercent% \u2022 driver $driverPercent%"))
            LedgerCard {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            Lang.t("Bagian perusahaan", "Company share"), fmtRp(ongkosCompany),
                            Lang.t("$companyPercent% dari ongkos", "$companyPercent% of delivery fees"), Palette.Green, Modifier.weight(1f)
                        )
                        StatTile(
                            Lang.t("Bagian driver", "Driver share"), fmtRp(ongkosDriver),
                            Lang.t("$driverPercent% dari ongkos", "$driverPercent% of delivery fees"), Palette.Blue, Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    KvRow(Lang.t("Pendapatan perusahaan", "Company revenue"), fmtRp(total - ongkosDriver))
                    KvRow(Lang.t("Wajib setor ke driver", "Owed to driver"), fmtRp(ongkosDriver))
                    Spacer(Modifier.height(14.dp))
                    Text(
                        Lang.t("Preset perusahaan / driver. Berlaku semua ongkos antar dan COD, tersinkron.",
                            "Company / driver presets. Applies to all delivery and COD fees, synced."),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                    if (companyPercent !in listOf(50, 60, 70, 100)) {
                        Spacer(Modifier.height(6.dp))
                        StatusPill(
                            Lang.t("Custom $companyPercent/$driverPercent", "Custom $companyPercent/$driverPercent"),
                            Palette.Green, Palette.GreenSoft
                        )
                    }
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
                            Text(Lang.t("Persen perusahaan", "Company percentage"), style = MaterialTheme.typography.bodyMedium)
                            Text(Lang.t("Driver dapat $driverPercent%", "Driver gets $driverPercent%"), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        QtyStepper(companyPercent, { setCompanyPercent(it) }, min = 0, max = 100)
                        Text(" %", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    KvRow(Lang.t("Total ongkos periode ini", "Total delivery fees this period"), fmtRp(ongkos))
                    KvRow(Lang.t("Perusahaan ($companyPercent%)", "Company ($companyPercent%)"), fmtRp(ongkosCompany), bold = true, valueColor = Palette.Green)
                    KvRow("Driver ($driverPercent%)", fmtRp(ongkosDriver), bold = true, valueColor = Palette.Blue)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    GhostButton("Preview PDF") {
                        previewFile = Export.writePdf(
                            context, data.settings.businessName, label, rentals, companyPercent, expenses,
                            prevRentals, prevExpenses, prevRange != null, depositHeld
                        )
                    }
                }
                Box(Modifier.weight(1f)) {
                    PrimaryButton(Lang.t("Export laporan", "Export report")) { exportChoice = true }
                }
            }
            Text(
                Lang.t("Preview untuk melihat laporan dulu tanpa mengirim. PDF-nya formal hitam putih Times New Roman 12, siap kirim atau cetak. Excel berisi sheet Ringkasan dan sheet Transaksi.", "Preview the report before sending it. The PDF is formal black and white Times New Roman 12, ready to send or print. Excel contains Summary and Transactions sheets."),
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                modifier = Modifier.padding(top = 8.dp)
            )
            if (unpaidList.isNotEmpty()) {
                SectionTitle(Lang.t("Belum lunas", "Unpaid"), fmtRp(sisa))
            }
        }
        items(unpaidList, key = { it.id }, contentType = { "row" }) { r ->
            RentalRow(r, stockWarning = data.hasStockConflict(r), modifier = Modifier.animateItem()) { onOpenRental(r.id) }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(96.dp)) }
    }

    if (exportChoice) {
        AlertDialog(
            onDismissRequest = { exportChoice = false },
            title = { Text(Lang.t("Export laporan $label", "Export report $label")) },
            text = {
                Column {
                    Text(Lang.t("${rentals.size} transaksi, total ${fmtRp(total)}, sisa ${fmtRp(sisa)}. Download dulu ke folder Download, kirim belakangan kalau mau.", "${rentals.size} rentals, total ${fmtRp(total)}, remaining ${fmtRp(sisa)}. Download to the Downloads folder first, then send it later if you want."))
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Download PDF") {
                        exportChoice = false
                        val file = Export.writePdf(context, data.settings.businessName, label, rentals, companyPercent, expenses, prevRentals, prevExpenses, prevRange != null, depositHeld)
                        Export.saveToDownloads(context, file, "application/pdf")
                        downloaded = file to "application/pdf"
                    }
                    Spacer(Modifier.height(8.dp))
                    GhostButton("Download Excel (.xlsx)") {
                        exportChoice = false
                        val file = Export.writeExcel(context, data.settings.businessName, label, rentals, companyPercent, expenses, depositHeld)
                        Export.saveToDownloads(
                            context, file,
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        )
                        downloaded = file to
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    }
                    Spacer(Modifier.height(8.dp))
                    GhostButton(Lang.t("Preview PDF dulu", "Preview PDF first")) {
                        exportChoice = false
                        previewFile = Export.writePdf(
                            context, data.settings.businessName, label, rentals, companyPercent, expenses,
                            prevRentals, prevExpenses, prevRange != null, depositHeld
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { exportChoice = false }) { Text(Lang.t("Batal", "Cancel")) }
            }
        )
    }
    downloaded?.let { (file, mime) ->
        AlertDialog(
            onDismissRequest = { downloaded = null },
            title = { Text(Lang.t("Sudah terdownload", "Downloaded")) },
            text = { Text(Lang.t("${file.name} tersimpan di folder Download. Mau sekalian dikirim?", "${file.name} is saved in the Downloads folder. Send it now as well?")) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        downloaded = null
                        Export.openFile(context, file, mime)
                    }) { Text(Lang.t("Buka", "Open")) }
                    TextButton(onClick = {
                        downloaded = null
                        Export.shareFile(context, file, mime, Lang.t("Laporan keuangan", "Financial reports"))
                    }) { Text(Lang.t("Kirim", "Send")) }
                }
            },
            dismissButton = {
                TextButton(onClick = { downloaded = null }) { Text(Lang.t("Nanti saja", "Later")) }
            }
        )
    }
    previewFile?.let { file ->
        PdfPreviewDialog(
            file = file,
            title = Lang.t("Preview laporan $label", "Report preview $label"),
            onDismiss = { previewFile = null },
            onShare = {
                Export.shareFile(context, file, "application/pdf", Lang.t("Laporan keuangan PDF", "Financial report PDF"))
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
                            Lang.t("${pages.size} halaman • belum terkirim ke mana pun", "${pages.size} pages • not sent anywhere yet"),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    GhostButton(Lang.t("Tutup", "Close")) { onDismiss() }
                }
                if (pages.isEmpty()) {
                    EmptyState(
                        Lang.t("Preview tidak bisa dibuka", "Preview could not be opened"),
                        Lang.t("File PDF tetap bisa dikirim langsung dari tombol Export laporan.", "You can still send the PDF file directly from the Export report button.")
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
                                    contentDescription = Lang.t("Halaman ${i + 1} laporan keuangan", "Page ${i + 1} of the financial report"),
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
                            GhostButton(Lang.t("Kembali", "Back")) { onDismiss() }
                        }
                        Box(Modifier.weight(1f)) {
                            PrimaryButton(Lang.t("Kirim PDF", "Send PDF")) { onShare() }
                        }
                    }
                }
            }
        }
    }
}

// Master key and invite codes: mark the clip sensitive so Android hides it
// from clipboard previews, and clear it after a minute if it is still ours.
private fun copySensitive(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("SewaTrack", text)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    cm.setPrimaryClip(clip)
    Handler(Looper.getMainLooper()).postDelayed({
        val current = cm.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()
        if (current == text) cm.clearPrimaryClip()
    }, 60_000)
}

@Composable
fun SettingsScreen(state: AppState, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val data = state.data
    var businessName by remember(data.settings.businessName) { mutableStateOf(data.settings.businessName) }
    var businessPhone by remember(data.settings.businessPhone) { mutableStateOf(data.settings.businessPhone) }
    var businessAddress by remember(data.settings.businessAddress) { mutableStateOf(data.settings.businessAddress) }
    var paymentInfo by remember(data.settings.paymentInfo) { mutableStateOf(data.settings.paymentInfo) }
    var memberName by remember(data.settings.memberName) { mutableStateOf(data.settings.memberName) }
    var pinInput by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var showRotateDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var devices by remember { mutableStateOf<List<Sync.DeviceInfo>?>(null) }
    var devicesBusy by remember { mutableStateOf(false) }
    var devicesError by remember { mutableStateOf("") }
    var revokeTarget by remember { mutableStateOf<Sync.DeviceInfo?>(null) }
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
    var showTimeZoneDialog by remember { mutableStateOf(false) }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    val sb = StringBuilder()
                    val buf = CharArray(8192)
                    while (true) {
                        val n = it.read(buf)
                        if (n < 0) break
                        sb.append(buf, 0, n)
                        if (sb.length > 20_000_000) throw IllegalStateException(
                            Lang.t("File backup terlalu besar", "Backup file is too large")
                        )
                    }
                    sb.toString()
                } ?: throw IllegalStateException(Lang.t("File kosong", "Empty file"))
                val restored = Json.dataFromJson(JSONObject(text))
                // Keep this phone's sync credentials if the backup has none.
                val merged = restored.copy(
                    settings = restored.settings.copy(
                        workspaceCode = data.settings.workspaceCode,
                        syncKey = data.settings.syncKey,
                        deviceToken = data.settings.deviceToken,
                        ownerPinHash = data.settings.ownerPinHash,
                        googleConnected = data.settings.googleConnected,
                        emailConnected = data.settings.emailConnected,
                        emailVerified = data.settings.emailVerified,
                        accountEmail = data.settings.accountEmail,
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
                message = Lang.t("Backup dipulihkan: ${merged.liveItems.size} barang, ${merged.liveRentals.size} transaksi.", "Backup restored: ${merged.liveItems.size} items, ${merged.liveRentals.size} rentals.")
            } catch (e: Exception) {
                message = Lang.t("Gagal memulihkan: ${e.message}", "Restore failed: ${e.message}")
            }
        }
    }

    val logoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                    bounds.outWidth > 8000 || bounds.outHeight > 8000
                ) throw IllegalStateException("bad image")
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(
                        it, null, BitmapFactory.Options().apply { inSampleSize = sample }
                    )
                } ?: throw IllegalStateException("bad image")
                val scale = 256f / maxOf(bmp.width, bmp.height).toFloat()
                val small = if (scale < 1f) Bitmap.createScaledBitmap(
                    bmp, (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1), true
                ) else bmp
                val out = java.io.ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, 82, out)
                val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                state.update { d ->
                    d.copy(settings = d.settings.copy(logoBase64 = encoded, updatedAt = nowMs()))
                }
                message = Lang.t("Logo toko disimpan.", "Shop logo saved.")
            } catch (e: Exception) {
                message = Lang.t("Gagal membaca gambar.", "Could not read that image.")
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
        message = Lang.t("Pengaturan disimpan.", "Settings saved.")
    }

    fun loadDevices() {
        devicesBusy = true
        devicesError = ""
        scope.launch {
            try {
                devices = withContext(Dispatchers.IO) { Sync.listDevices(data) }
            } catch (e: Exception) {
                devicesError = Lang.t(
                    "Gagal memuat perangkat: ${e.message}",
                    "Could not load devices: ${e.message}"
                )
            } finally { devicesBusy = false }
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            TopBar(Lang.t("Pengaturan", "Settings"), Lang.t("Akun, notifikasi, dan sinkron multi HP", "Account, notifications, and multi-phone sync"), onBack)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isOwner = data.settings.role == Role.OWNER
                SectionTitle(Lang.t("Akun", "Account"))
                LedgerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val logoBmp = remember(data.settings.logoBase64) {
                                runCatching {
                                    val bytes = Base64.decode(data.settings.logoBase64, Base64.NO_WRAP)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                }.getOrNull()
                            }
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(Palette.Green)
                                    .clickable { logoLauncher.launch("image/*") },
                                contentAlignment = Alignment.Center
                            ) {
                                if (logoBmp != null) {
                                    Image(
                                        logoBmp.asImageBitmap(),
                                        contentDescription = Lang.t("Logo toko", "Shop logo"),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        (data.settings.memberName.ifBlank { data.settings.businessName })
                                            .take(1).uppercase(),
                                        style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    data.settings.memberName.ifBlank { Lang.t("Belum ada nama", "No name yet") },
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
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.material3.HorizontalDivider(color = Palette.Line)
                        Spacer(Modifier.height(6.dp))
                        KvRow(
                            "Sign in with",
                            when {
                                data.settings.googleConnected -> "Google"
                                data.settings.accountEmail.isNotBlank() ->
                                    data.settings.accountEmail
                                data.settings.workspaceCode.isBlank() -> Lang.t("Guest, tanpa akun", "Guest, no account")
                                else -> Lang.t("Kode usaha ${data.settings.workspaceCode}", "Business code ${data.settings.workspaceCode}")
                            }
                        )
                        KvRow(
                            Lang.t("Sinkron terakhir", "Last sync"),
                            if (data.settings.lastSyncAt > 0) fmtTimestamp(data.settings.lastSyncAt).dropLast(3) else Lang.t("Belum pernah", "Never")
                        )
                        KvRow(
                            Lang.t("Akses", "Access"),
                            if (isOwner) Lang.t("Semua fitur", "All features") else Lang.t("Operasional, tanpa laporan", "Operations, no reports")
                        )
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.material3.HorizontalDivider(color = Palette.Line)
                        Spacer(Modifier.height(10.dp))
                        Text(Lang.t("Akun terhubung", "Linked accounts"), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Google", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                if (data.settings.googleConnected) "Connected" else "Not connected",
                                if (data.settings.googleConnected) Palette.Green else Palette.Muted,
                                if (data.settings.googleConnected) Palette.GreenSoft else Palette.Paper
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Email & password",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                if (data.settings.emailConnected) "Connected" else "Not connected",
                                if (data.settings.emailConnected) Palette.Green else Palette.Muted,
                                if (data.settings.emailConnected) Palette.GreenSoft else Palette.Paper
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Lang.t("Verifikasi email", "Email verification"), Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                if (data.settings.emailVerified) "Verified" else "Not verified",
                                if (data.settings.emailVerified) Palette.Green else Palette.Red,
                                if (data.settings.emailVerified) Palette.GreenSoft else Palette.Paper
                            )
                        }
                        if (data.settings.googleConnected && !data.settings.emailVerified &&
                            data.settings.accountEmail.isNotBlank()
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .background(Palette.AmberSoft).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    Lang.t("Verifikasi email untuk menyelesaikan sign in Google. Cek inbox, lalu sign in lagi.",
                                        "Verify your email to finish Google sign-in. Check your inbox, then sign in again."),
                                    style = MaterialTheme.typography.bodyMedium, color = Palette.Ink
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            PrimaryButton(Lang.t("Sudah verifikasi, cek ulang", "I have verified, check again")) {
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
                                            Lang.t("Email ${session.email} terverifikasi.", "Email ${session.email} is verified.")
                                        } else {
                                            Lang.t("Email belum terverifikasi, cek inbox dulu.", "Email is not verified yet, check your inbox first.")
                                        }
                                    } catch (e: Exception) {
                                        state.linkMessage = Lang.t("Cek verifikasi gagal: ${e.message}", "Verification check failed: ${e.message}")
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            GhostButton(Lang.t("Kirim ulang email verifikasi", "Resend verification email")) {
                                state.scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            Supabase.resendVerification(
                                                data.settings.accountEmail
                                            )
                                        }
                                        state.linkMessage =
                                            Lang.t("Email verifikasi dikirim ke ", "Verification email sent to ") +
                                                data.settings.accountEmail + "."
                                    } catch (e: Exception) {
                                        state.linkMessage =
                                            Lang.t("Kirim verifikasi gagal: ${e.message}", "Sending verification failed: ${e.message}")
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
                            PrimaryButton(Lang.t("Hubungkan Google", "Connect Google")) {
                                busy = true
                                state.linkMessage = Lang.t("Membuka pemilih akun Google...", "Opening the Google account picker...")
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
                                            Lang.t("Google terhubung ke ${session.email}, email terverifikasi.", "Google connected to ${session.email}, email verified.")
                                        } else {
                                            Lang.t("Google terhubung ke ${session.email}. ", "Google connected to ${session.email}. ") +
                                                Lang.t("Wajib verifikasi email, cek inbox kamu.", "Email verification is required, check your inbox.")
                                        }
                                    } catch (e: Exception) {
                                        state.linkMessage =
                                            Lang.t("Hubungkan Google gagal: ${e.message}", "Connecting Google failed: ${e.message}")
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        }
                    }
                }
                TextFieldS(Lang.t("Nama kamu", "Your name"), memberName, {
                    memberName = it
                    state.update { d -> d.copy(settings = d.settings.copy(memberName = it)) }
                }, helper = Lang.t("Tersimpan otomatis, tampil di struktur perusahaan", "Saved automatically, shown in the company structure"))
                if (isOwner && !data.settings.emailConnected) {
                    LedgerCard {
                        Column {
                            Text(Lang.t("Hubungkan email untuk sign in", "Connect email for sign in"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (data.settings.workspaceCode.isBlank())
                                    Lang.t("Buat kode usaha dulu di bagian Sinkron, lalu hubungkan email di sini. Sesudah itu sign in cukup email dan password, kode panjang tidak perlu disimpan.", "Create a business code in the Sync section first, then connect your email here. After that, signing in only takes your email and password, and you do not need to keep the long code.")
                                else
                                    Lang.t("Sesudah terhubung, sign in di HP mana pun cukup email dan password. Kode panjang tidak perlu disimpan lagi.", "Once connected, signing in on any phone only takes your email and password. You no longer need to keep the long code."),
                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                            )
                            if (data.settings.workspaceCode.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                TextFieldS("Email", linkEmail, { linkEmail = it },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.Email)
                                Spacer(Modifier.height(6.dp))
                                TextFieldS("Password", linkPassword, { linkPassword = it },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.Password,
                                    helper = Lang.t("Minimal 8 karakter", "At least 8 characters"))
                                Spacer(Modifier.height(6.dp))
                                PrimaryButton(
                                    if (busy) Lang.t("Menghubungkan...", "Connecting...") else Lang.t("Hubungkan email", "Connect email"),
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
                                                        Lang.t("Akun dibuat, coba Hubungkan email sekali lagi untuk masuk.", "Account created, try Connect email once more to sign in.")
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
                                            message = Lang.t("Email terhubung. Sign in berikutnya cukup email dan password ini.", "Email connected. Next time, sign in with just this email and password.")
                                        } catch (e: Exception) {
                                            message = Lang.t("Gagal menghubungkan email: ${e.message}", "Connecting email failed: ${e.message}")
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
                            Text(Lang.t("Kode pemulihan, simpan sekarang", "Recovery code, save it now"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(linkRecovery, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                Lang.t("Dipakai kalau password lupa. Hanya ditampilkan sekali, screenshot atau catat di tempat aman.", "Used if you forget your password. It is shown only once, so screenshot it or write it down somewhere safe."),
                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                            )
                            Spacer(Modifier.height(6.dp))
                            GhostButton(Lang.t("Sudah saya simpan", "I have saved it")) { linkRecovery = "" }
                        }
                    }
                }
                LedgerCard {
                    Column {
                        GhostButton(Lang.t("Sign out dari HP ini  >", "Sign out of this phone  >"), Palette.Red) { showSignOutDialog = true }
                        if (isOwner) {
                            HorizontalDivider(color = Palette.Line)
                            GhostButton(if (data.settings.ownerPinHash.isBlank()) Lang.t("Buat PIN owner  >", "Create owner PIN  >") else Lang.t("Ganti PIN owner  >", "Change owner PIN  >")) {
                                pinInput = ""; showSetPinDialog = true
                            }
                        }
                    }
                }
                if (!isOwner) {
                    PrimaryButton(Lang.t("Masuk sebagai Owner", "Sign in as Owner")) { pinInput = ""; showPinDialog = true }
                    Text(
                        Lang.t("Butuh PIN owner. Karyawan tetap bisa catat sewa, pembayaran, tambah hari, dan pengembalian.", "Owner PIN required. Employees can still record rentals, payments, extensions, and returns."),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }


                SectionTitle(
                    Lang.t("Struktur perusahaan", "Company structure"),
                    Lang.t("${data.liveMembers.count { it.role == Role.OWNER }} owner • ${data.liveMembers.count { it.role == Role.EMPLOYEE }} karyawan", "${data.liveMembers.count { it.role == Role.OWNER }} owner • ${data.liveMembers.count { it.role == Role.EMPLOYEE }} employees")
                )
                if (data.liveMembers.isEmpty()) {
                    Text(
                        Lang.t("Belum ada anggota tercatat. Anggota muncul otomatis saat HP mereka membuka aplikasi dan tersinkron.", "No members recorded yet. Members appear automatically when their phones open the app and sync."),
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
                                    member.name + if (member.id == data.settings.memberId) Lang.t(" (HP ini)", " (this phone)") else "",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    listOf(
                                        member.position.ifBlank { member.role.label },
                                        member.phone,
                                        if (!member.active) Lang.t("Nonaktif", "Inactive")
                                        else if (member.lastSeenAt > 0)
                                            java.text.SimpleDateFormat("d MMM yyyy, HH.mm", java.util.Locale("in", "ID")).format(java.util.Date(member.lastSeenAt))
                                        else ""
                                    ).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                )
                            }
                            StatusPill(
                                if (member.active) member.role.label else Lang.t("Nonaktif", "Inactive"),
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
                        Lang.t("Ketuk anggota untuk ubah jabatan, peran, nomor, atau nonaktifkan aksesnya.", "Tap a member to change their position, role, or number, or to deactivate their access."),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }

                SectionTitle(Lang.t("Notifikasi push", "Push notifications"))
                LedgerCard {
                    Column {
                        val notifGranted = android.os.Build.VERSION.SDK_INT < 33 ||
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                context, android.Manifest.permission.POST_NOTIFICATIONS
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        KvRow(Lang.t("Izin notifikasi", "Notification permission"), if (notifGranted) Lang.t("Aktif", "On") else Lang.t("Belum diizinkan", "Not allowed yet"),
                            valueColor = if (notifGranted) Palette.Green else Palette.Red)
                        KvRow(Lang.t("H-1 booking", "Day before booking"), "19.00")
                        KvRow(Lang.t("Pagi hari H dan kembali", "Morning of start and return"), fmtMinute(reminderHour * 60))
                        KvRow(Lang.t("Telat", "Overdue"), Lang.t("${fmtMinute(reminderHour * 60)} (besoknya)", "${fmtMinute(reminderHour * 60)} (next day)"))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Lang.t("Jam reminder pagi", "Morning reminder time"), style = MaterialTheme.typography.bodyMedium)
                        Text(Lang.t("Untuk agenda hari ini, kembali, dan telat.", "For today's schedule, returns, and overdue rentals."), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    QtyStepper(reminderHour, {
                        reminderHour = it
                        state.update { d ->
                            d.copy(settings = d.settings.copy(reminderHour = it, updatedAt = nowMs()))
                        }
                    }, min = 0, max = 23)
                    Text(":00", style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        PrimaryButton(Lang.t("Tes notifikasi push", "Test push notification")) {
                            saveSettings()
                            Reminders.notify(
                                context, 999,
                                Lang.t("Tes notifikasi SewaTrack", "SewaTrack notification test"),
                                Lang.t("Push reminder bekerja. Agenda keluar, kembali, dan telat akan muncul seperti ini.", "Push reminders work. Going out, return, and overdue alerts will look like this."),
                                ""
                            )
                            message = Lang.t("Notifikasi tes dikirim. Cek panel notifikasi HP.", "Test notification sent. Check your phone's notification panel.")
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        GhostButton(Lang.t("Pengaturan notifikasi HP", "Phone notification settings")) {
                            try {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                    ).putExtra(
                                        android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName
                                    )
                                )
                            } catch (e: Exception) {
                                message = Lang.t("Halaman notifikasi HP tidak bisa dibuka otomatis.", "The phone notification page could not be opened automatically.")
                            }
                        }
                    }
                }

                if (isOwner) {
                    SectionTitle(Lang.t("Usaha", "Business"))
                    TextFieldS(Lang.t("Nama usaha", "Business name"), businessName, {
                        businessName = it
                        state.update { d ->
                            d.copy(settings = d.settings.copy(businessName = it, updatedAt = nowMs()))
                        }
                    }, helper = Lang.t("Tersimpan otomatis, tampil di layar utama dan laporan", "Saved automatically, shown on the home screen and in reports"))
                    Spacer(Modifier.height(10.dp))
                    TextFieldS(Lang.t("WhatsApp usaha", "Business WhatsApp"), businessPhone, {
                        businessPhone = it
                        state.update { d -> d.copy(settings = d.settings.copy(businessPhone = it.trim(), updatedAt = nowMs())) }
                    }, helper = Lang.t("Tampil sebagai kontak di invoice", "Shown as the contact on invoices"))
                    Spacer(Modifier.height(10.dp))
                    TextFieldS(Lang.t("Alamat usaha", "Business address"), businessAddress, {
                        businessAddress = it
                        state.update { d -> d.copy(settings = d.settings.copy(businessAddress = it.trim(), updatedAt = nowMs())) }
                    }, singleLine = false, helper = Lang.t("Tampil di invoice", "Shown on invoices"))
                    Spacer(Modifier.height(10.dp))
                    TextFieldS(Lang.t("Rekening / tujuan pembayaran", "Payment account details"), paymentInfo, {
                        paymentInfo = it
                        state.update { d -> d.copy(settings = d.settings.copy(paymentInfo = it.trim(), updatedAt = nowMs())) }
                    }, singleLine = false, helper = Lang.t("Dicetak di invoice supaya pelanggan tahu bayar ke mana. Metode bayar dipilih pas tambah sewa. Contoh: BCA 1234567890 a.n. Nama.", "Printed on invoices so customers know where to pay. The payment method is chosen when adding a rental. Example: bank account number and name."))
                    GhostButton(
                        if (data.settings.logoBase64.isBlank())
                            Lang.t("Tambah logo toko", "Add shop logo")
                        else Lang.t("Ganti logo toko", "Change shop logo")
                    ) { logoLauncher.launch("image/*") }
                    if (data.settings.logoBase64.isNotBlank()) {
                        GhostButton(Lang.t("Hapus logo", "Remove logo")) {
                            state.update { d ->
                                d.copy(settings = d.settings.copy(logoBase64 = "", updatedAt = nowMs()))
                            }
                        }
                    }
                    PrimaryButton(Lang.t("Simpan pengaturan", "Save settings")) { saveSettings() }
                } else {
                    PrimaryButton(Lang.t("Simpan", "Save")) { saveSettings() }
                }

                if (isOwner) {
                SectionTitle(Lang.t("Sinkron multi HP", "Multi-phone sync"))
                if (data.settings.workspaceCode.isBlank()) {
                    Text(
                        Lang.t("Buat kode usaha di HP utama, lalu HP lain gabung pakai kode yang sama. Data tetap bisa dipakai offline dan tersinkron saat ada internet.", "Create a business code on the main phone, then other phones join with the same code. Data still works offline and syncs when there is internet."),
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                    )
                    PrimaryButton(if (busy) Lang.t("Membuat kode...", "Creating code...") else Lang.t("Buat kode usaha baru", "Create new business code"), enabled = !busy) {
                        busy = true
                        scope.launch {
                            try {
                                val (code, key) = withContext(Dispatchers.IO) {
                                    Sync.createWorkspace(businessName.trim().ifBlank { Lang.t("Usaha saya", "My business") })
                                }
                                state.update { d ->
                                    d.copy(
                                        settings = d.settings.copy(
                                            businessName = businessName.trim(), memberName = memberName.trim(),
                                            workspaceCode = code, syncKey = key, updatedAt = nowMs()
                                        )
                                    )
                                }
                                message = Lang.t("Kode usaha dibuat. Salin kode gabung di bawah ke HP lain, jangan disebar ke orang asing.", "Business code created. Copy the join code below to your other phones, and do not share it with strangers.")
                                val result = withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                message = Lang.t("Kode usaha dibuat. $result", "Business code created. $result")
                            } catch (e: Exception) {
                                message = Lang.t("Gagal membuat kode: ${e.message}", "Creating the code failed: ${e.message}")
                            } finally { busy = false }
                        }
                    }
                    TextFieldS(
                        Lang.t("Gabung dari HP utama: tempel kode gabung", "Join from the main phone: paste the join code"), joinText, { joinText = it },
                        helper = Lang.t("Kode undangan 8 karakter dari Owner, atau format lama KODE:KUNCI", "8-character invite code from the Owner, or the old CODE:KEY format")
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
                                    message = Lang.t("Terhubung ke $name. $result", "Connected to $name. $result")
                                } catch (e: Exception) {
                                    message = Lang.t("Gagal gabung: ${e.message}", "Joining failed: ${e.message}")
                                } finally { busy = false }
                            }
                        },
                        enabled = !busy && joinText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Blue)
                    ) { Text(Lang.t("Gabung ke usaha itu", "Join that business"), style = MaterialTheme.typography.labelLarge) }
                } else {
                    LedgerCard {
                        Column {
                            KvRow(Lang.t("Kode usaha", "Business code"), data.settings.workspaceCode, bold = true)
                            KvRow(
                                Lang.t("Sinkron otomatis", "Automatic sync"),
                                if (state.syncing) Lang.t("Sedang menyinkron...", "Syncing...") else Lang.t("Aktif terus", "Always on")
                            )
                            KvRow(
                                Lang.t("Sinkron terakhir", "Last sync"),
                                if (data.settings.lastSyncAt == 0L) Lang.t("Belum pernah", "Never")
                                else java.text.SimpleDateFormat("d MMM HH.mm", java.util.Locale("in", "ID"))
                                    .format(java.util.Date(data.settings.lastSyncAt))
                            )
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .background(Palette.AmberSoft).padding(12.dp)
                            ) {
                                Text(
                                    Lang.t("Untuk HP karyawan pakai kode undangan pendek di bawah. Kode panjang berisi kunci utama usaha, jangan disebar.", "For employee phones, use the short invite code below. The long code contains the master business key, do not share it."),
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Ink
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        val code = withContext(Dispatchers.IO) { Sync.recoveryCode(data) }
                                        copySensitive(context, "${data.settings.workspaceCode}:$code")
                                        message = Lang.t("Kode pemulihan sekali pakai disalin, berlaku 10 menit. Tempel di HP owner baru.", "One-time recovery code copied, valid 10 minutes. Paste it on the new owner phone.")
                                    } catch (e: Exception) {
                                        message = Lang.t("Gagal membuat kode pemulihan.", "Could not create a recovery code.")
                                    } finally { busy = false }
                                }
                            },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Ink)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(Lang.t("Salin kode", "Copy key"), style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        message = withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                    } catch (e: Exception) {
                                        message = Lang.t("Sinkron gagal: ${e.message}. Data lokal tetap aman.", "Sync failed: ${e.message}. Local data is still safe.")
                                    } finally { busy = false }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Green)
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (busy) Lang.t("Menyinkron...", "Syncing...") else Lang.t("Sinkron", "Sync now"), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    LedgerCard {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(Lang.t("Perangkat owner", "Owner devices"), style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        Lang.t("HP yang punya akses owner ke usaha ini. Cabut akses HP yang hilang atau tidak dipakai.", "Phones with owner access to this business. Revoke access for a lost or unused phone."),
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                }
                                GhostButton(
                                    if (devicesBusy) Lang.t("Memuat...", "Loading...")
                                    else if (devices == null) Lang.t("Lihat", "View")
                                    else Lang.t("Muat ulang", "Refresh")
                                ) { if (!devicesBusy) loadDevices() }
                            }
                            if (devicesError.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(devicesError, style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
                            }
                            val deviceList = devices
                            if (deviceList != null) {
                                Spacer(Modifier.height(6.dp))
                                if (deviceList.isEmpty()) {
                                    Text(
                                        Lang.t("Belum ada perangkat owner tercatat.", "No owner devices recorded yet."),
                                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                                    )
                                }
                                val currentDeviceId = data.settings.deviceToken
                                    .takeIf { it.isNotBlank() }?.let { sha256Hex(it).take(16) }
                                deviceList.forEachIndexed { index, device ->
                                    if (index > 0) HorizontalDivider(color = Palette.Line)
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    device.label.ifBlank { Lang.t("HP owner", "Owner phone") },
                                                    style = MaterialTheme.typography.bodyLarge
                                                )
                                                if (device.id == currentDeviceId) {
                                                    Spacer(Modifier.width(8.dp))
                                                    StatusPill(Lang.t("HP ini", "This phone"), Palette.Green, Palette.GreenSoft)
                                                } else if (device.revoked) {
                                                    Spacer(Modifier.width(8.dp))
                                                    StatusPill(Lang.t("Dicabut", "Revoked"), Palette.Muted, Palette.Line)
                                                }
                                            }
                                            Text(
                                                Lang.t(
                                                    "ID ${device.id} • dibuat ${fmtTimestamp(device.createdAt).dropLast(3)}",
                                                    "ID ${device.id} • created ${fmtTimestamp(device.createdAt).dropLast(3)}"
                                                ),
                                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                            )
                                        }
                                        if (!device.revoked) {
                                            GhostButton(Lang.t("Cabut", "Revoke"), Palette.Red) {
                                                if (!devicesBusy) revokeTarget = device
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    revokeTarget?.let { target ->
                        val isCurrent = data.settings.deviceToken.isNotBlank() &&
                            sha256Hex(data.settings.deviceToken).take(16) == target.id
                        AlertDialog(
                            onDismissRequest = { revokeTarget = null },
                            title = { Text(Lang.t("Cabut akses perangkat ini?", "Revoke this device?")) },
                            text = {
                                Text(
                                    Lang.t(
                                        "${target.label.ifBlank { "HP owner" }} (ID ${target.id}) langsung kehilangan akses owner dan tidak bisa sinkron lagi. ",
                                        "${target.label.ifBlank { "Owner phone" }} (ID ${target.id}) will immediately lose owner access and can no longer sync. "
                                    ) + if (isCurrent) Lang.t(
                                        "Ini HP yang sedang kamu pakai, token HP ini akan dibuat ulang saat sinkron berikutnya.",
                                        "This is the phone you are using, its token will be reissued on the next sync."
                                    ) else Lang.t(
                                        "HP itu harus gabung ulang pakai kode pemulihan baru kalau mau masuk lagi.",
                                        "That phone must rejoin with a new recovery code to get back in."
                                    )
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    revokeTarget = null
                                    devicesBusy = true
                                    devicesError = ""
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) { Sync.revokeDevice(data, target.id) }
                                            if (isCurrent) {
                                                state.update { d ->
                                                    d.copy(settings = d.settings.copy(deviceToken = ""))
                                                }
                                            }
                                            val refreshed = data.copy(
                                                settings = data.settings.copy(
                                                    deviceToken = if (isCurrent) "" else data.settings.deviceToken
                                                )
                                            )
                                            devices = withContext(Dispatchers.IO) { Sync.listDevices(refreshed) }
                                            message = Lang.t("Akses perangkat dicabut.", "Device access revoked.")
                                        } catch (e: Exception) {
                                            devicesError = Lang.t(
                                                "Gagal mencabut akses: ${e.message}",
                                                "Could not revoke access: ${e.message}"
                                            )
                                        } finally { devicesBusy = false }
                                    }
                                }) { Text(Lang.t("Ya, cabut", "Yes, revoke"), color = Palette.Red) }
                            },
                            dismissButton = {
                                TextButton(onClick = { revokeTarget = null }) { Text(Lang.t("Batal", "Cancel")) }
                            }
                        )
                    }
                }
                if (isOwner && data.settings.workspaceCode.isNotBlank()) {
                    PrimaryButton(Lang.t("Buat kode undangan karyawan", "Create employee invite code")) {
                        busy = true
                        scope.launch {
                            try {
                                inviteCode = withContext(Dispatchers.IO) { Sync.createInvite(data) }
                                message = Lang.t("Kode undangan dibuat, berlaku 24 jam dan hanya bisa dipakai sekali.", "Invite code created, valid for 24 hours and usable only once.")
                            } catch (e: Exception) {
                                message = Lang.t("Gagal membuat undangan: ${e.message}", "Creating the invite failed: ${e.message}")
                            } finally { busy = false }
                        }
                    }
                    if (inviteCode.isNotBlank()) {
                        LedgerCard {
                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()) {
                                Text(Lang.t("Kode undangan karyawan", "Employee invite code"), style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.Muted)
                                Text(inviteCode, style = MaterialTheme.typography.headlineMedium)
                                Text(Lang.t("Ketik kode pendek ini di HP karyawan saat gabung. Berlaku 24 jam, sekali pakai.", "Enter this short code on the employee phone when joining. Valid for 24 hours, single use."),
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                                Spacer(Modifier.height(6.dp))
                                GhostButton(Lang.t("Salin kode undangan", "Copy invite code")) {
                                    copySensitive(context, inviteCode)
                                    message = Lang.t("Kode undangan disalin, jangan disebar, hapus dari clipboard sesudah ditempel.", "Invite code copied, do not share it, clear your clipboard after pasting.")
                                }
                            }
                        }
                    }
                    LedgerCard {
                        Column {
                            GhostButton(Lang.t("Ganti kunci sinkron (putuskan HP lama)  >", "Change sync key (disconnect old phones)  >"), Palette.Red) {
                                showRotateDialog = true
                            }
                            HorizontalDivider(color = Palette.Line)
                            GhostButton(Lang.t("Hapus data usaha dari server  >", "Delete business data from server  >"), Palette.Red) {
                                showDeleteDialog = true
                            }
                        }
                    }
                }
                if (message.isNotBlank()) {
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = Palette.Green)
                }

                }
                SectionTitle(Lang.t("Bahasa", "Language"))
                LedgerCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("id" to "Indonesia", "en" to "English").forEach { (code, label) ->
                            val active = data.settings.language == code
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (active) Palette.Green else Palette.Card)
                                    .border(1.dp, Palette.Line, RoundedCornerShape(12.dp))
                                    .clickable {
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(language = code))
                                        }
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) Color.White else Palette.Ink
                                )
                            }
                        }
                    }
                }
                SectionTitle(Lang.t("Zona waktu", "Time zone"))
                LedgerCard {
                    Column {
                        val zoneOptions = listOf(
                            "" to Lang.t("Otomatis, ikuti HP", "Automatic, follow phone"),
                            "Asia/Jakarta" to "Jakarta (WIB)",
                            "Asia/Makassar" to "Makassar (WITA)",
                            "Asia/Jayapura" to "Jayapura (WIT)",
                            "Asia/Singapore" to Lang.t("Singapura", "Singapore"),
                            "Asia/Kuala_Lumpur" to "Kuala Lumpur",
                            "Asia/Tokyo" to "Tokyo",
                            "Australia/Sydney" to "Sydney",
                            "Europe/London" to "London",
                            "UTC" to "UTC"
                        )
                        val currentZoneLabel = zoneOptions
                            .firstOrNull { it.first == data.settings.timeZoneId }?.second
                            ?: data.settings.timeZoneId
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = isOwner) { showTimeZoneDialog = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(currentZoneLabel, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    Lang.t(
                                        "Jam sekarang ${fmtClock(zoneId = data.settings.timeZoneId)}. Dipakai untuk jam layar utama, tanggal hari ini, status telat, dan reminder. Tersinkron ke semua HP usaha.",
                                        "Current time ${fmtClock(zoneId = data.settings.timeZoneId)}. Used for the home clock, today's date, overdue status, and reminders. Synced to every business phone."
                                    ),
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                )
                                if (!isOwner) {
                                    Text(
                                        Lang.t("Zona waktu diatur owner.", "The time zone is set by the owner."),
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                }
                            }
                            if (isOwner) {
                                Text(
                                    Lang.t("Ubah  >", "Change  >"),
                                    style = MaterialTheme.typography.labelLarge, color = Palette.Green
                                )
                            }
                        }
                        if (showTimeZoneDialog) {
                            AlertDialog(
                                onDismissRequest = { showTimeZoneDialog = false },
                                title = { Text(Lang.t("Pilih zona waktu", "Choose time zone")) },
                                text = {
                                    LazyColumn(Modifier.heightIn(max = 440.dp)) {
                                        items(zoneOptions, key = { it.first }) { (zoneId, label) ->
                                            val active = data.settings.timeZoneId == zoneId
                                            Row(
                                                Modifier.fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (active) Palette.GreenSoft else Palette.Card)
                                                    .clickable {
                                                        AppTime.zoneId = zoneId
                                                        state.update { d ->
                                                            d.copy(settings = d.settings.copy(
                                                                timeZoneId = zoneId,
                                                                updatedAt = nowMs()
                                                            ))
                                                        }
                                                        showTimeZoneDialog = false
                                                        message = Lang.t(
                                                            "Zona waktu disimpan: $label.",
                                                            "Time zone saved: $label."
                                                        )
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(label, style = MaterialTheme.typography.bodyLarge)
                                                    Text(
                                                        (zoneId.ifBlank { AppTime.zone("").id }) +
                                                            "  •  " + fmtClock(zoneId = zoneId),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Palette.Muted, fontFamily = Tabular
                                                    )
                                                }
                                                if (active) {
                                                    Text(
                                                        Lang.t("Aktif", "Active"),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = Palette.Green
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showTimeZoneDialog = false }) {
                                        Text(Lang.t("Tutup", "Close"))
                                    }
                                }
                            )
                        }
                    }
                }
                SectionTitle("Legal")
                LedgerCard {
                    Column {
                        GhostButton(Lang.t("Kebijakan privasi  >", "Privacy policy  >")) {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(
                                        "https://github.com/Avapage/sewa-track/blob/main/PRIVACY.md"
                                    )
                                )
                            )
                        }
                        HorizontalDivider(color = Palette.Line)
                        GhostButton(Lang.t("Syarat penggunaan  >", "Terms of use  >")) {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(
                                        "https://github.com/Avapage/sewa-track/blob/main/TERMS.md"
                                    )
                                )
                            )
                        }
                    }
                }
                SectionTitle(Lang.t("Update aplikasi", "App update"))
                LedgerCard {
                    Column {
                        KvRow(Lang.t("Versi terpasang", "Installed version"), Updater.currentVersionName(context))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            Lang.t("Update terinstall langsung di atas versi ini. Data, pengaturan, dan kode usaha tetap aman, tidak perlu uninstall.", "Updates install directly over this version. Data, settings, and business code stay safe, no uninstall needed."),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                        if (updateChecked && updateInfo == null) {
                            Spacer(Modifier.height(4.dp))
                            Text(Lang.t("Sudah versi terbaru.", "Already on the latest version."), style = MaterialTheme.typography.bodyMedium, color = Palette.Green)
                        }
                        val upd = updateInfo
                        if (upd != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                Lang.t("Versi ${upd.versionName} tersedia. ${upd.notes}", "Version ${upd.versionName} is available. ${upd.notes}"),
                                style = MaterialTheme.typography.bodyMedium, color = Palette.Amber
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (upd == null) {
                            PrimaryButton(if (busy) Lang.t("Memeriksa...", "Checking...") else Lang.t("Cek update", "Check for updates"), enabled = !busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        updateInfo = withContext(Dispatchers.IO) { Updater.check(context) }
                                        updateChecked = true
                                    } catch (e: Exception) {
                                        message = Lang.t("Cek update gagal: ${e.message}", "Update check failed: ${e.message}")
                                    } finally { busy = false }
                                }
                            }
                        } else {
                            PrimaryButton(
                                if (downloadProgress == null) Lang.t("Unduh dan install ${upd.versionName}", "Download and install ${upd.versionName}")
                                else Lang.t("Mengunduh ${downloadProgress}%", "Downloading ${downloadProgress}%"),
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
                                        message = Lang.t("Update gagal: ${e.message}", "Update failed: ${e.message}")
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
                    ) { Text(Lang.t("Export backup", "Export backup"), style = MaterialTheme.typography.labelLarge) }
                    Button(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Ink)
                    ) { Text(Lang.t("Pulihkan backup", "Restore backup"), style = MaterialTheme.typography.labelLarge) }
                }
                }
                Text(
                    Lang.t("SewaTrack. Data utama tersimpan di HP ini, salinan sinkron tersimpan di server usaha kamu.", "SewaTrack. Your main data is stored on this phone, and the sync copy is stored on your business server."),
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
                        title = { Text(Lang.t("Anggota perusahaan", "Company member")) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextFieldS(Lang.t("Nama", "Name"), mName, { mName = it })
                                TextFieldS(Lang.t("Jabatan", "Position"), mPosition, { mPosition = it },
                                    helper = Lang.t("Contoh: Owner, Admin, Driver, Gudang", "Example: Owner, Admin, Driver, Warehouse"))
                                TextFieldS(Lang.t("Nomor HP", "Phone number"), mPhone, { mPhone = it },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
                                ChoiceChips(listOf("Owner", Lang.t("Karyawan", "Employee")), mRole) { mRole = it }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(Lang.t("Akses aktif", "Access active"), style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            Lang.t("Nonaktif memblokir aplikasi di HP anggota ini.", "Deactivating blocks the app on this member's phone."),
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
                                message = Lang.t("Struktur perusahaan diperbarui dan tersinkron.", "Company structure updated and synced.")
                            }) { Text(Lang.t("Simpan", "Save")) }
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
                                }) { Text(Lang.t("Hapus", "Delete"), color = Palette.Red) }
                                TextButton(onClick = { editingMember = null }) { Text(Lang.t("Batal", "Cancel")) }
                            }
                        }
                    )
                }
                if (showRotateDialog) {
                    AlertDialog(
                        onDismissRequest = { showRotateDialog = false },
                        title = { Text(Lang.t("Ganti kunci sinkron?", "Change sync key?")) },
                        text = {
                            Text(
                                Lang.t("Kunci lama langsung tidak berlaku. Semua HP lain harus gabung ulang memakai kode gabung baru. ", "The old key stops working immediately. All other phones must rejoin with the new join code. ") +
                                    Lang.t("Pakai ini kalau kode gabung pernah bocor atau HP karyawan hilang. Kode pemulihan email lama juga berhenti berlaku.", "Use this if the join code ever leaked or an employee phone was lost. The old email recovery code also stops working.")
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
                                            d.copy(settings = d.settings.copy(syncKey = newKey, deviceToken = ""))
                                        }
                                        // Keep the Google recovery copy in step, or a
                                        // future Google sign-in would restore the dead key.
                                        var recoveryNote = ""
                                        if (state.supabaseToken.isNotBlank()) {
                                            runCatching {
                                                withContext(Dispatchers.IO) {
                                                    Supabase.saveWorkspace(
                                                        Supabase.Session(
                                                            state.supabaseToken,
                                                            data.settings.accountEmail
                                                        ),
                                                        data.settings.workspaceCode, newKey,
                                                        data.settings.businessName
                                                    )
                                                }
                                            }.onFailure {
                                                recoveryNote =
                                                    Lang.t(" Hubungkan ulang Google di kartu akun agar salinan pemulihan ikut kunci baru.", " Reconnect Google in the account card so the recovery copy uses the new key.")
                                            }
                                        } else if (data.settings.googleConnected) {
                                            recoveryNote =
                                                Lang.t(" Hubungkan ulang Google di kartu akun agar salinan pemulihan ikut kunci baru.", " Reconnect Google in the account card so the recovery copy uses the new key.")
                                        }
                                        message = Lang.t("Kunci sinkron diganti, kode usaha tetap sama. ", "Sync key changed, business code stays the same. ") +
                                            Lang.t("HP lain dengan kunci lama terputus.$recoveryNote", "Other phones with the old key are disconnected.$recoveryNote")
                                    } catch (e: Exception) {
                                        message = Lang.t("Gagal mengganti kunci: ${e.message}", "Changing the key failed: ${e.message}")
                                    } finally { busy = false }
                                }
                            }) { Text(Lang.t("Ya, ganti kunci", "Yes, change key"), color = Palette.Red) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showRotateDialog = false }) { Text(Lang.t("Batal", "Cancel")) }
                        }
                    )
                }

                if (showDeleteDialog) {
                    AlertDialog(
                        onDismissRequest = { showDeleteDialog = false },
                        title = { Text(Lang.t("Hapus data usaha?", "Delete business data?")) },
                        text = {
                            Text(
                                Lang.t("Workspace dan semua datanya dihapus permanen dari server sinkron. ", "The workspace and all its data will be permanently deleted from the sync server. ") +
                                    Lang.t("HP lain terputus. Data lokal di HP ini tetap ada sampai app dihapus. ", "Other phones will be disconnected. Local data on this phone stays until the app is deleted. ") +
                                    Lang.t("Tidak bisa dibatalkan.", "This cannot be undone.")
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showDeleteDialog = false
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { Sync.deleteWorkspace(data) }
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(
                                                workspaceCode = "", syncKey = ""
                                            ))
                                        }
                                        message = Lang.t("Data usaha dihapus dari server.", "Business data deleted from the server.")
                                    } catch (e: Exception) {
                                        message = Lang.t("Gagal menghapus: ${e.message}", "Deleting failed: ${e.message}")
                                    }
                                }
                            }) { Text(Lang.t("Ya, hapus permanen", "Yes, delete permanently"), color = Palette.Red) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteDialog = false }) { Text(Lang.t("Batal", "Cancel")) }
                        }
                    )
                }
                if (showSignOutDialog) {
                    AlertDialog(
                        onDismissRequest = { showSignOutDialog = false },
                        title = { Text("Sign out?") },
                        text = {
                            Text(
                                Lang.t("Akun keluar dari HP ini dan sinkron berhenti. Data yang sudah ada di HP ini tetap tampil sebagai guest. ", "The account signs out of this phone and sync stops. Data already on this phone stays visible as a guest. ") +
                                    Lang.t("Masuk lagi cukup sign in pakai email dan password.", "To sign back in, just use your email and password.")
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showSignOutDialog = false
                                state.update { d ->
                                    d.copy(settings = d.settings.copy(
                                        accountEmail = "", workspaceCode = "", syncKey = "",
                                        googleConnected = false, emailConnected = false,
                                        emailVerified = false, ownerUnlockedAt = 0L,
                                        role = Role.EMPLOYEE, ownerPinHash = ""
                                    ))
                                }
                                message = Lang.t("Sudah sign out. Data lokal tetap ada sebagai guest.", "Signed out. Local data stays as a guest.")
                            }) { Text("Sign out", color = Palette.Red) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSignOutDialog = false }) { Text(Lang.t("Batal", "Cancel")) }
                        }
                    )
                }
                if (showPinDialog) {
                    AlertDialog(
                        onDismissRequest = { showPinDialog = false },
                        title = { Text(Lang.t("Masuk sebagai Owner", "Sign in as Owner")) },
                        text = {
                            Column {
                                Text(Lang.t("Masukkan PIN owner untuk membuka laporan dan pengaturan usaha.", "Enter the owner PIN to open reports and business settings."))
                                Spacer(Modifier.height(6.dp))
                                TextFieldS(Lang.t("PIN owner", "Owner PIN"), pinInput, { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val lockedUntil = data.settings.pinLockedUntil
                                when {
                                    lockedUntil > nowMs() -> {
                                        val minutes = ((lockedUntil - nowMs()) / 60000L) + 1
                                        message = Lang.t("Terlalu banyak PIN salah. Coba lagi dalam $minutes menit.", "Too many wrong PIN attempts. Try again in $minutes minutes.")
                                    }
                                    data.settings.ownerPinHash.isNotBlank() &&
                                        verifyPin(pinInput, data.settings.ownerPinHash) -> {
                                        state.update { d ->
                                            d.copy(settings = d.settings.copy(
                                                role = Role.OWNER, pinFailCount = 0,
                                                pinLockedUntil = 0L, ownerUnlockedAt = nowMs(),
                                                ownerPinHash = if (d.settings.ownerPinHash.startsWith("pbkdf2$210000$"))
                                                    d.settings.ownerPinHash else hashPin(pinInput)
                                            ))
                                        }
                                        state.ensureMember()
                                        showPinDialog = false
                                        message = Lang.t("Masuk sebagai Owner. Sesi owner terkunci lagi setelah 30 menit.", "Signed in as Owner. The owner session locks again after 30 minutes.")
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
                                            Lang.t("PIN salah 5 kali. Terkunci 5 menit.", "Wrong PIN 5 times. Locked for 5 minutes.")
                                        else
                                            Lang.t("PIN owner salah atau belum dibuat di HP owner. Percobaan $fails dari 5.", "Owner PIN is wrong or has not been created on the owner phone. Attempt $fails of 5.")
                                    }
                                }
                            }) { Text(Lang.t("Masuk", "Sign in")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showPinDialog = false }) { Text(Lang.t("Batal", "Cancel")) }
                        }
                    )
                }
                if (showSetPinDialog) {
                    AlertDialog(
                        onDismissRequest = { showSetPinDialog = false },
                        title = { Text(Lang.t("PIN owner", "Owner PIN")) },
                        text = {
                            Column {
                                Text(Lang.t("PIN ini dipakai karyawan untuk masuk sebagai Owner. Minimal 6 angka, ikut tersinkron sebagai hash, PIN aslinya tidak disimpan.", "Employees use this PIN to sign in as Owner. At least 6 digits, synced as a hash, the PIN itself is never stored."))
                                Spacer(Modifier.height(6.dp))
                                TextFieldS(Lang.t("PIN baru", "New PIN"), pinInput, { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                                    keyboard = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                if (pinInput.length >= 6) {
                                    state.update { d ->
                                        d.copy(settings = d.settings.copy(
                                            ownerPinHash = hashPin(pinInput), updatedAt = nowMs()
                                        ))
                                    }
                                    showSetPinDialog = false
                                    message = Lang.t("PIN owner disimpan.", "Owner PIN saved.")
                                } else {
                                    message = Lang.t("PIN minimal 6 angka.", "PIN must be at least 6 digits.")
                                }
                            }) { Text(Lang.t("Simpan PIN", "Save PIN")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSetPinDialog = false }) { Text(Lang.t("Batal", "Cancel")) }
                        }
                    )
                }
                Spacer(Modifier.height(96.dp))
            }
        }
    }
}
