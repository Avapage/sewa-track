package com.avapage.sewatrack

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali") }
        } else Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, day: Long, onDay: (Long) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(Palette.Card)
            .border(1.dp, Palette.Line, RoundedCornerShape(12.dp))
            .clickable { open = true }.padding(14.dp)
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = Palette.Green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(fmtDate(day), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(day)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        onDay(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay())
                    }
                    open = false
                }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Batal") } }
        ) { DatePicker(state = state) }
    }
}

@Composable
fun QtyStepper(qty: Int, onQty: (Int) -> Unit, min: Int = 0, max: Int = 999) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Palette.GreenSoft)
                .clickable { if (qty > min) onQty(qty - 1) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Remove, contentDescription = "Kurangi", tint = Palette.Green, modifier = Modifier.size(18.dp)) }
        Text(
            qty.toString(), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.width(44.dp), fontFamily = Tabular
        )
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Palette.Green)
                .clickable { if (qty < max) onQty(qty + 1) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Add, contentDescription = "Tambah", tint = Color.White, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
fun ItemForm(state: AppState, existing: Item?, onBack: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "") }
    var price by remember { mutableStateOf(existing?.pricePerDay ?: 0L) }
    var qty by remember { mutableStateOf(existing?.totalQty ?: 1) }
    var maintenance by remember { mutableStateOf(existing?.maintenanceQty ?: 0) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: ItemKind.SATUAN) }
    var compQty by remember {
        mutableStateOf<Map<String, Int>>(
            existing?.components?.associate { it.itemId to it.qtyPerUnit } ?: emptyMap()
        )
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val satuanItems = state.data.liveItems.filter { !it.isPaket && it.id != existing?.id }
    val chosenComponents = satuanItems.filter { (compQty[it.id] ?: 0) > 0 }.map {
        ItemComponent(it.id, it.name, compQty[it.id] ?: 0)
    }
    val paketPreview = if (kind == ItemKind.PAKET && chosenComponents.isNotEmpty()) {
        state.data.availableOn(
            Item(name = name, kind = ItemKind.PAKET, components = chosenComponents), today()
        )
    } else null

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { TopBar(if (existing == null) "Tambah barang" else "Edit barang", "Satuan atau paket, harga per hari", onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ChoiceChips(ItemKind.entries.map { it.label }, kind.ordinal) { kind = ItemKind.entries[it] }
                Text(
                    if (kind == ItemKind.SATUAN)
                        "Barang fisik dengan stok sendiri. Disewa per unit."
                    else
                        "Bundel dari barang satuan. Stok paket dihitung dari komponennya, jadi menyewa paket otomatis memblokir unit komponennya, dan sebaliknya.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                TextFieldS(
                    if (kind == ItemKind.PAKET) "Nama paket" else "Nama barang", name, { name = it },
                    helper = if (kind == ItemKind.PAKET) "Contoh: Paket Tenda Lengkap, Paket Sound Hajatan" else null
                )
                TextFieldS("Kategori (opsional)", category, { category = it }, helper = "Contoh: Tenda, Sound, Kursi, Kamera")
                MoneyField(
                    if (kind == ItemKind.PAKET) "Harga paket per hari" else "Harga sewa per hari",
                    price, { price = it }
                )
                if (kind == ItemKind.SATUAN) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Total qty dimiliki", style = MaterialTheme.typography.bodyMedium)
                            Text("Semua unit yang ada", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        QtyStepper(qty, { qty = it }, min = 0)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Rusak / perawatan", style = MaterialTheme.typography.bodyMedium)
                            Text("Tidak bisa disewakan", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        QtyStepper(maintenance, { maintenance = it }, min = 0, max = qty)
                    }
                } else {
                    SectionTitle("Isi 1 paket")
                    if (satuanItems.isEmpty()) {
                        Text(
                            "Belum ada barang satuan. Tambah barang satuan dulu, baru paket bisa dibentuk dari komponennya.",
                            color = Palette.Amber, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    satuanItems.forEach { comp ->
                        val cq = compQty[comp.id] ?: 0
                        val avail = state.data.availableOn(comp, today())
                        LedgerCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(comp.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "sisa hari ini $avail dari ${comp.totalQty} • satuan ${fmtRp(comp.pricePerDay)}/hari",
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                }
                                QtyStepper(cq, { q -> compQty = compQty + (comp.id to q) }, min = 0, max = 999)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (chosenComponents.isNotEmpty()) {
                        LedgerCard {
                            Column {
                                KvRow("1 paket berisi", chosenComponents.joinToString(", ") { "${it.itemName} x${it.qtyPerUnit}" })
                                KvRow(
                                    "Harga satuan kalau dipisah",
                                    fmtRp(chosenComponents.sumOf { c ->
                                        (satuanItems.firstOrNull { it.id == c.itemId }?.pricePerDay ?: 0L) * c.qtyPerUnit
                                    })
                                )
                                KvRow("Harga paket kamu", fmtRp(price), bold = true)
                                if (paketPreview != null) {
                                    KvRow(
                                        "Paket bisa dibuat hari ini", "$paketPreview paket",
                                        bold = true,
                                        valueColor = if (paketPreview <= 0) Palette.Red else Palette.Green
                                    )
                                }
                            }
                        }
                    }
                }
                TextFieldS("Catatan kondisi", note, { note = it }, singleLine = false)
                if (existing != null) {
                    val data = state.data
                    SectionTitle("Ketersediaan 14 hari ke depan")
                    LedgerCard {
                        Column {
                            for (offset in 0..13) {
                                val date = today().plusDays(offset.toLong())
                                val avail = data.availableOn(existing.copy(totalQty = qty, maintenanceQty = maintenance, kind = kind, components = chosenComponents), date)
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text(fmtDate(date.toEpochDay()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(
                                        "sisa $avail",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when { avail <= 0 -> Palette.Red; avail == 1 -> Palette.Amber; else -> Palette.Green },
                                        fontFamily = Tabular
                                    )
                                }
                            }
                        }
                    }
                }
                PrimaryButton(
                    if (kind == ItemKind.PAKET) "Simpan paket" else "Simpan barang",
                    enabled = name.isNotBlank() && (kind == ItemKind.SATUAN || chosenComponents.isNotEmpty())
                ) {
                    state.upsertItem(
                        (existing ?: Item()).copy(
                            name = name.trim(), category = category.trim(), pricePerDay = price,
                            totalQty = if (kind == ItemKind.PAKET) 0 else qty,
                            maintenanceQty = if (kind == ItemKind.PAKET) 0 else maintenance.coerceAtMost(qty),
                            note = note.trim(), kind = kind,
                            components = if (kind == ItemKind.PAKET) chosenComponents else emptyList()
                        )
                    )
                    onBack()
                }
                if (kind == ItemKind.PAKET && chosenComponents.isEmpty()) {
                    Text("Pilih minimal satu komponen isi paket.", color = Palette.Amber, style = MaterialTheme.typography.bodySmall)
                }
                if (existing != null) {
                    GhostButton("Hapus barang", Palette.Red) { confirmDelete = true }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus ${existing.name}?") },
            text = { Text("Riwayat sewa lama tetap tersimpan. Barang ini tidak muncul lagi di inventory.") },
            confirmButton = {
                TextButton(onClick = {
                    state.upsertItem(existing.copy(deleted = true))
                    confirmDelete = false; onBack()
                }) { Text("Hapus", color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun CustomerForm(state: AppState, existing: Customer?, onBack: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { TopBar(if (existing == null) "Tambah customer" else "Edit customer", null, onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TextFieldS("Nama customer", name, { name = it })
                TextFieldS("Nomor WA", phone, { phone = it }, keyboard = KeyboardType.Phone, helper = "Contoh 081234567890")
                TextFieldS("Alamat", address, { address = it }, singleLine = false)
                TextFieldS("Catatan", note, { note = it }, singleLine = false, helper = "Contoh: langganan, pernah telat, titip KTP")
                PrimaryButton("Simpan customer", enabled = name.isNotBlank()) {
                    state.upsertCustomer(
                        (existing ?: Customer()).copy(
                            name = name.trim(), phone = phone.trim(),
                            address = address.trim(), note = note.trim()
                        )
                    )
                    onBack()
                }
                if (existing != null) GhostButton("Hapus customer", Palette.Red) { confirmDelete = true }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus ${existing.name}?") },
            text = { Text("Riwayat sewanya tetap tersimpan di transaksi.") },
            confirmButton = {
                TextButton(onClick = {
                    state.upsertCustomer(existing.copy(deleted = true))
                    confirmDelete = false; onBack()
                }) { Text("Hapus", color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun RentalForm(state: AppState, existing: Rental?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val data = state.data
    var customerName by remember { mutableStateOf(existing?.customerName ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var startDay by remember { mutableStateOf(existing?.startDay ?: today().toEpochDay()) }
    var endDay by remember { mutableStateOf(existing?.endDay ?: today().plusDays(1).toEpochDay()) }
    var startHour by remember { mutableStateOf((existing?.startMinute ?: 540) / 60) }
    var endHour by remember { mutableStateOf((existing?.endMinute ?: 540) / 60) }
    var method by remember { mutableStateOf(existing?.method ?: Method.AMBIL) }
    var ongkos by remember { mutableStateOf(existing?.ongkos ?: 0L) }
    var discount by remember { mutableStateOf(existing?.discount ?: 0L) }
    var dpPaid by remember { mutableStateOf(existing?.dpPaid ?: false) }
    var dpAmount by remember { mutableStateOf(existing?.dpAmount ?: 0L) }
    var paidAmount by remember { mutableStateOf(existing?.paidAmount ?: 0L) }
    var guarantee by remember { mutableStateOf(existing?.guarantee ?: Guarantee.NONE) }
    var guaranteeNote by remember { mutableStateOf(existing?.guaranteeNote ?: "") }
    var deposit by remember { mutableStateOf(existing?.depositAmount ?: 0L) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var qtyByItem by remember {
        mutableStateOf<Map<String, Int>>(existing?.lines?.associate { it.itemId to it.qty } ?: emptyMap())
    }
    var itemSearch by remember { mutableStateOf("") }
    var showOverride by remember { mutableStateOf(false) }

    val days = maxOf(1L, endDay - startDay)
    val selectedLines = data.liveItems.filter { (qtyByItem[it.id] ?: 0) > 0 }.map { item ->
        val oldPrice = existing?.lines?.firstOrNull { it.itemId == item.id }?.pricePerDay
        RentalLine(
            itemId = item.id, itemName = item.name, qty = qtyByItem[item.id] ?: 0,
            pricePerDay = oldPrice ?: item.pricePerDay,
            returnedQty = existing?.lines?.firstOrNull { it.itemId == item.id }?.returnedQty ?: 0,
            isPaket = item.isPaket,
            components = if (item.isPaket) item.components else emptyList()
        )
    }
    val subtotal = selectedLines.sumOf { it.qty * it.pricePerDay * days }
    val extensionFee = existing?.extensionFee ?: 0L
    val total = subtotal + ongkos - discount +
        (existing?.lateFee ?: 0L) + (existing?.damageFee ?: 0L)
    val effectivePaid = if (dpPaid) maxOf(paidAmount, dpAmount) else paidAmount
    val sisa = maxOf(0L, total - effectivePaid)
    val conflicts = data.aggregateConflicts(selectedLines, startDay, endDay, existing?.id)
    val canSaveBasic = customerName.isNotBlank() && selectedLines.isNotEmpty() &&
        endDay >= startDay && total >= 0 && effectivePaid <= total &&
        (!dpPaid || dpAmount in 1..total) && discount >= 0 && ongkos >= 0
    val canSave = canSaveBasic && conflicts.isEmpty()

    val saveRental: (Boolean) -> Unit = { override ->
                val matched = data.liveCustomers.firstOrNull {
                    it.name.equals(customerName.trim(), ignoreCase = true) ||
                        (phone.isNotBlank() && normalizeWa(it.phone) == normalizeWa(phone))
                }
                val customerId = matched?.id ?: newId()
                if (matched == null) {
                    state.upsertCustomer(
                        Customer(id = customerId, name = customerName.trim(), phone = phone.trim(), address = address.trim())
                    )
                } else if (matched.phone != phone.trim() || matched.address != address.trim()) {
                    state.upsertCustomer(matched.copy(phone = phone.trim(), address = address.trim()))
                }
                val rental = (existing ?: Rental(code = state.nextRentalCode())).copy(
                    customerId = customerId, customerName = customerName.trim(),
                    phone = phone.trim(), address = address.trim(),
                    startDay = startDay, endDay = endDay,
                    startMinute = startHour * 60, endMinute = endHour * 60,
                    lines = selectedLines, method = method, ongkos = ongkos,
                    discount = discount, dpPaid = dpPaid,
                    dpAmount = if (dpPaid) dpAmount else 0L,
                    paidAmount = effectivePaid, guarantee = guarantee,
                    guaranteeNote = guaranteeNote.trim(),
                    depositAmount = if (guarantee == Guarantee.DEPOSIT) deposit else 0L,
                    note = note.trim(),
                    stockOverride = override
                )
                state.upsertRental(rental)
                onSaved(rental.id)
    }

    Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
        item {
            TopBar(
                if (existing == null) "Sewa baru" else "Edit sewa ${existing.code}",
                "Harga per hari, stok dicek otomatis per tanggal", onBack
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Customer")
                if (data.liveCustomers.isNotEmpty()) {
                    val matches = data.liveCustomers.filter {
                        customerName.isBlank() || it.name.contains(customerName, ignoreCase = true)
                    }.take(8)
                    if (matches.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(matches) { c ->
                                Box(
                                    Modifier.clip(RoundedCornerShape(50))
                                        .background(if (customerName == c.name) Palette.Green else Palette.Card)
                                        .border(1.dp, Palette.Line, RoundedCornerShape(50))
                                        .clickable {
                                            customerName = c.name; phone = c.phone; address = c.address
                                        }.padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        c.name, style = MaterialTheme.typography.labelLarge,
                                        color = if (customerName == c.name) Color.White else Palette.Ink
                                    )
                                }
                            }
                        }
                    }
                }
                TextFieldS("Nama customer", customerName, { customerName = it })
                TextFieldS("Nomor WA customer", phone, { phone = it }, keyboard = KeyboardType.Phone)
                TextFieldS("Alamat", address, { address = it }, singleLine = false)

                SectionTitle("Tanggal dan jam", "$days hari")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField("Mulai sewa", startDay, {
                        startDay = it
                        if (endDay < it) endDay = it + 1
                    }, Modifier.weight(1f))
                    DateField("Kembali", endDay, { endDay = it }, Modifier.weight(1f))
                }
                if (endDay < startDay) Text("Tanggal kembali tidak boleh sebelum mulai.", color = Palette.Red, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Jam mulai", style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                        QtyStepper(startHour, { startHour = it }, min = 0, max = 23)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Jam kembali", style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                        QtyStepper(endHour, { endHour = it }, min = 0, max = 23)
                    }
                }
                Text(
                    "Durasi dihitung selisih tanggal, minimal 1 hari. Barang bebas lagi di tanggal kembali.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )

                SectionTitle("Barang", "${selectedLines.sumOf { it.qty }} unit dipilih")
                TextFieldS("Cari barang", itemSearch, { itemSearch = it })
                if (data.liveItems.isEmpty()) {
                    Text("Belum ada barang. Tambah dulu di menu Barang.", color = Palette.Amber, style = MaterialTheme.typography.bodyMedium)
                }
                data.liveItems.filter {
                    itemSearch.isBlank() || it.name.contains(itemSearch, ignoreCase = true) ||
                        it.category.contains(itemSearch, ignoreCase = true)
                }.forEach { item ->
                    val qty = qtyByItem[item.id] ?: 0
                    val avail = data.minAvailable(item, startDay, endDay, existing?.id)
                    LedgerCard {
                      Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                    if (item.isPaket)
                                        "${fmtRp(item.pricePerDay)}/paket/hari • sisa paket di tanggal ini: $avail"
                                    else
                                        "${fmtRp(item.pricePerDay)}/hari • sisa di tanggal ini: $avail dari ${item.totalQty}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when { avail <= 0 -> Palette.Red; avail <= 2 -> Palette.Amber; else -> Palette.Muted }
                                )
                                if (item.isPaket) {
                                    Text(
                                        "Isi: ${item.compositionSummary()}",
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                }
                            }
                            QtyStepper(
                                qty, { q -> qtyByItem = qtyByItem + (item.id to q) },
                                min = 0, max = if (item.isPaket) 999 else item.totalQty
                            )
                        }
                        if (item.isPaket && avail < maxOf(1, qty)) {
                            ShortageLines(
                                data.packageShortagesInRange(
                                    item, startDay, endDay, maxOf(1, qty), existing?.id
                                ),
                                desiredQty = maxOf(1, qty)
                            )
                        }
                      }
                    }
                }
                conflicts.forEach {
                    Text(it, color = Palette.Red, style = MaterialTheme.typography.bodyMedium)
                }

                SectionTitle("Metode serah terima")
                ChoiceChips(Method.entries.map { it.label }, method.ordinal) { method = Method.entries[it] }
                MoneyField(
                    when (method) {
                        Method.ANTAR -> "Ongkos antar"
                        Method.COD -> "Ongkos COD"
                        Method.AMBIL -> "Ongkos (kalau ada)"
                    }, ongkos, { ongkos = it }
                )
                MoneyField("Diskon", discount, { discount = it })

                SectionTitle("Pembayaran")
                LedgerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("DP sudah dibayarkan", style = MaterialTheme.typography.titleMedium)
                                Text("Centang kalau DP sudah masuk", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            }
                            Switch(checked = dpPaid, onCheckedChange = { dpPaid = it })
                        }
                        if (dpPaid) {
                            Spacer(Modifier.height(10.dp))
                            MoneyField("Nominal DP", dpAmount, { dpAmount = it })
                        }
                        Spacer(Modifier.height(10.dp))
                        MoneyField("Total sudah dibayar", paidAmount, { paidAmount = it }, helper = "Termasuk DP. Isi penuh kalau langsung lunas.")
                    }
                }

                SectionTitle("Jaminan")
                WrapChips(Guarantee.entries.map { it.label }, guarantee.ordinal) { guarantee = Guarantee.entries[it] }
                if (guarantee == Guarantee.DEPOSIT) {
                    MoneyField("Nominal deposit dipegang", deposit, { deposit = it }, helper = "Deposit bukan pemasukan, dikembalikan saat barang kembali.")
                }
                if (guarantee != Guarantee.NONE) {
                    TextFieldS("Catatan jaminan", guaranteeNote, { guaranteeNote = it }, helper = "Contoh: KTP atas nama customer, nomor akhir 1234")
                }
                TextFieldS("Catatan transaksi", note, { note = it }, singleLine = false)

                LedgerCard {
                    Column {
                        KvRow("Subtotal $days hari", fmtRp(subtotal))
                        if (extensionFee > 0) KvRow("Biaya tambah hari", fmtRp(extensionFee))
                        KvRow("Ongkos ${method.label}", fmtRp(ongkos))
                        if (discount > 0) KvRow("Diskon", "-" + fmtRp(discount))
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 6.dp))
                        KvRow("Total", fmtRp(total), bold = true)
                        KvRow("Sudah dibayar", fmtRp(effectivePaid))
                        KvRow("Sisa tagihan", fmtRp(sisa), bold = true, valueColor = if (sisa > 0) Palette.Red else Palette.Green)
                    }
                }
                if (!canSave) {
                    Text(
                        when {
                            customerName.isBlank() -> "Isi nama customer dulu."
                            selectedLines.isEmpty() -> "Pilih minimal satu barang."
                            conflicts.isNotEmpty() -> "Stok tidak cukup di rentang tanggal itu. Bisa tetap disimpan dengan peringatan lewat tombol Tetap simpan."
                            else -> "Periksa tanggalnya."
                        },
                        color = Palette.Amber, style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    // Sticky summary bar: total, sisa and save always in reach on a long form.
    Surface(color = Palette.Card, shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text("Total ${fmtRp(total)}", style = MaterialTheme.typography.titleMedium, fontFamily = Tabular)
                Text(
                    if (sisa > 0) "Sisa ${fmtRp(sisa)}" else "Lunas",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sisa > 0) Palette.Red else Palette.Green,
                    fontFamily = Tabular
                )
            }
            Button(
                onClick = {
                    if (conflicts.isNotEmpty()) showOverride = true else saveRental(false)
                },
                enabled = canSaveBasic,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (conflicts.isNotEmpty()) Palette.Amber else Palette.Green
                ),
                modifier = Modifier.height(50.dp)
            ) {
                Text(
                    when {
                        conflicts.isNotEmpty() -> "Tetap simpan"
                        existing == null -> "Simpan sewa"
                        else -> "Simpan"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
    }
    if (showOverride) {
        AlertDialog(
            onDismissRequest = { showOverride = false },
            title = { Text("Stok tidak cukup, tetap tambahkan?") },
            text = {
                Column {
                    Text("Di rentang tanggal ini stoknya kurang:")
                    Spacer(Modifier.height(8.dp))
                    conflicts.forEach { Text("• $it", color = Palette.Red) }
                    selectedLines.forEach { line ->
                        val item = data.liveItems.firstOrNull { it.id == line.itemId }
                        if (item != null && item.isPaket) {
                            data.packageShortagesInRange(
                                item, startDay, endDay, line.qty, existing?.id
                            ).forEach {
                                Text("  • " + it.describe(), color = Palette.Red)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Transaksi tetap disimpan dan diberi tanda peringatan stok kurang " +
                            "di daftar sewa dan detailnya, supaya tidak lupa. " +
                            "Pastikan barangnya memang bisa disiapkan sebelum tanggalnya."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showOverride = false
                    saveRental(true)
                }) { Text("Ya, tetap tambahkan", color = Palette.Amber) }
            },
            dismissButton = {
                TextButton(onClick = { showOverride = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
fun RentalDetail(
    state: AppState, rentalId: String, onBack: () -> Unit, onEdit: (String) -> Unit
) {
    val context = LocalContext.current
    val data = state.data
    val rental = data.liveRentals.firstOrNull { it.id == rentalId }
    if (rental == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TopBar("Transaksi", null, onBack)
            EmptyState("Transaksi tidak ditemukan", "Mungkin sudah dihapus di HP lain dan baru tersinkron.")
        }
        return
    }
    var showExtend by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(false) }
    var showReturn by remember { mutableStateOf(false) }
    var showCancel by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val (pillText, pillColors) = rentalPill(rental)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { TopBar(rental.customerName, rental.code, onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val stockConflicts = data.stockConflicts(rental)
                if (stockConflicts.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(Palette.RedSoft)
                            .border(1.dp, Palette.Red, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            "⚠ Peringatan: stok kurang di rentang tanggal ini",
                            style = MaterialTheme.typography.titleMedium, color = Palette.Red
                        )
                        Spacer(Modifier.height(6.dp))
                        stockConflicts.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (rental.stockOverride)
                                "Transaksi ini tetap ditambahkan dengan peringatan. Pastikan barangnya bisa disiapkan, atau ubah tanggal/jumlahnya."
                            else
                                "Stok jadi kurang karena transaksi lain. Pastikan barangnya bisa disiapkan, atau ubah tanggal/jumlahnya.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Red
                        )
                    }
                }
                LedgerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(pillText, pillColors.first, pillColors.second)
                            Spacer(Modifier.weight(1f))
                            if (rental.lunas) StatusPill("Lunas", Palette.Green, Palette.GreenSoft)
                            else StatusPill("Sisa ${fmtRp(rental.sisa)}", Palette.Red, Palette.RedSoft)
                        }
                        Spacer(Modifier.height(12.dp))
                        rental.lines.forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("${line.itemName} x${line.qty}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        (if (line.isPaket) "${fmtRp(line.pricePerDay)}/paket/hari" else "${fmtRp(line.pricePerDay)}/hari") +
                                            if (line.returnedQty > 0) " • sudah kembali ${line.returnedQty}" else "",
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                    if (line.components.isNotEmpty()) {
                                        Text(
                                            "Isi: ${line.compositionSummary()}",
                                            style = MaterialTheme.typography.bodySmall, color = Palette.Amber
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    fmtRp(line.qty * line.pricePerDay * rental.days),
                                    fontFamily = Tabular, style = MaterialTheme.typography.bodyMedium,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                                )
                            }
                        }
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 8.dp))
                        KvRow("Mulai", "${fmtDate(rental.startDay)} ${fmtMinute(rental.startMinute)}")
                        KvRow("Kembali", "${fmtDate(rental.endDay)} ${fmtMinute(rental.endMinute)}")
                        KvRow("Durasi", "${rental.days} hari")
                        KvRow("Metode", "${rental.method.label} • ongkos ${fmtRp(rental.ongkos)}")
                        KvRow(
                            "Jaminan",
                            rental.guarantee.label +
                                if (rental.guarantee == Guarantee.DEPOSIT) " ${fmtRp(rental.depositAmount)}" else "" +
                                if (rental.guaranteeNote.isNotBlank()) " • ${rental.guaranteeNote}" else ""
                        )
                        if (rental.address.isNotBlank()) KvRow("Alamat", rental.address)
                        if (rental.note.isNotBlank()) KvRow("Catatan", rental.note)
                        KvRow("Transaksi dibuat", fmtTimestamp(rental.createdAt))
                        if (rental.updatedAt > rental.createdAt) {
                            KvRow("Terakhir diubah", fmtTimestamp(rental.updatedAt))
                        }
                    }
                }

                LedgerCard {
                    Column {
                        KvRow("Subtotal", fmtRp(rental.subtotal))
                        if (rental.extensionFee > 0) KvRow("Biaya tambah hari", fmtRp(rental.extensionFee))
                        KvRow("Ongkos", fmtRp(rental.ongkos))
                        if (rental.ongkos > 0) {
                            val pct = data.settings.ongkosCompanyPercent.coerceIn(0, 100)
                            val (companyShare, driverShare) = ongkosSplit(rental.ongkos, pct)
                            KvRow(
                                "  bagian perusahaan $pct% / driver ${100 - pct}%",
                                "${fmtRp(companyShare)} / ${fmtRp(driverShare)}"
                            )
                        }
                        if (rental.discount > 0) KvRow("Diskon", "-" + fmtRp(rental.discount))
                        if (rental.lateFee > 0) KvRow("Denda telat", fmtRp(rental.lateFee))
                        if (rental.damageFee > 0) KvRow("Biaya rusak/hilang", fmtRp(rental.damageFee))
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 6.dp))
                        KvRow("Total", fmtRp(rental.total), bold = true)
                        KvRow(
                            if (rental.dpPaid) "DP sudah dibayar" else "DP",
                            if (rental.dpPaid) fmtRp(rental.dpAmount) else "Belum"
                        )
                        KvRow("Total dibayar", fmtRp(rental.paidAmount))
                        KvRow("Sisa", fmtRp(rental.sisa), bold = true, valueColor = if (rental.sisa > 0) Palette.Red else Palette.Green)
                    }
                }

                if (rental.extensions.isNotEmpty()) {
                    SectionTitle("Riwayat tambah hari")
                    LedgerCard {
                        Column {
                            rental.extensions.forEach { e ->
                                KvRow(
                                    "+${e.addedDays} hari, kembali jadi ${fmtDateShort(e.newEndDay)}",
                                    fmtRp(e.addedCost)
                                )
                            }
                        }
                    }
                }

                SectionTitle("Aksi cepat")
                if (rental.status == RentalStatus.BOOKING) {
                    PrimaryButton(
                        when (rental.method) {
                            Method.ANTAR -> "Tandai sudah diantar"
                            Method.COD -> "Tandai COD selesai, barang keluar"
                            Method.AMBIL -> "Tandai sudah diambil customer"
                        }
                    ) { state.upsertRental(rental.copy(status = RentalStatus.KELUAR)) }
                }
                if (rental.status == RentalStatus.BOOKING || rental.status == RentalStatus.KELUAR) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showExtend = true },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Gold, contentColor = Palette.Ink)
                        ) { Text("+ Tambah hari", style = MaterialTheme.typography.labelLarge) }
                        Button(
                            onClick = { showPay = true },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)
                        ) { Text("Catat pembayaran", style = MaterialTheme.typography.labelLarge) }
                    }
                }
                if (rental.status == RentalStatus.KELUAR) {
                    PrimaryButton("Tandai barang kembali") { showReturn = true }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rental.phone.isNotBlank()) {
                        ActionChip("Rekap WA", Icons.Filled.Chat, Modifier.weight(1f)) {
                            val lines = rental.lines.joinToString("\n") { line ->
                                "- ${line.itemName} x${line.qty} (${rental.days} hari): " +
                                    fmtRp(line.qty * line.pricePerDay * rental.days)
                            }
                            val text = buildString {
                                append("Halo ${rental.customerName}, ini ")
                                append(data.settings.businessName.ifBlank { "persewaan kami" })
                                append(".\n\nRekap sewa ${rental.code}:\n")
                                append(lines)
                                append("\nSubtotal: ${fmtRp(rental.subtotal)}")
                                if (rental.ongkos > 0) append("\nOngkos: ${fmtRp(rental.ongkos)}")
                                if (rental.discount > 0) append("\nDiskon: -${fmtRp(rental.discount)}")
                                append("\nTotal: ${fmtRp(rental.total)}")
                                if (rental.paidAmount > 0) append("\nSudah dibayar: ${fmtRp(rental.paidAmount)}")
                                append(
                                    if (rental.sisa > 0) "\nSisa: ${fmtRp(rental.sisa)}"
                                    else "\nStatus: lunas"
                                )
                                append("\n\nKembali ${fmtDate(rental.endDay)} jam ${fmtMinute(rental.endMinute)}. Terima kasih.")
                            }
                            context.startActivity(Reminders.waIntent(rental.phone, text))
                        }
                        ActionChip("Telepon", Icons.Filled.Call, Modifier.weight(1f)) {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${rental.phone}")))
                        }
                    }
                    if (rental.address.isNotBlank()) {
                        ActionChip("Maps", Icons.Filled.LocationOn, Modifier.weight(1f)) {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(rental.address)))
                            )
                        }
                    }
                }

                Row {
                    GhostButton("Edit transaksi") { onEdit(rental.id) }
                    Spacer(Modifier.weight(1f))
                    if (rental.status != RentalStatus.SELESAI && rental.status != RentalStatus.BATAL) {
                        GhostButton("Batalkan", Palette.Red) { showCancel = true }
                    }
                    if (rental.status == RentalStatus.BATAL && data.settings.role == Role.OWNER) {
                        GhostButton("Hapus permanen", Palette.Red) { showDelete = true }
                    }
                }
                Spacer(Modifier.height(36.dp))
            }
        }
    }

    if (showExtend) ExtendDialog(state, rental, onDismiss = { showExtend = false })
    if (showPay) PayDialog(state, rental, onDismiss = { showPay = false })
    if (showReturn) ReturnDialog(state, rental, onDismiss = { showReturn = false })
    if (showCancel) {
        AlertDialog(
            onDismissRequest = { showCancel = false },
            title = { Text("Batalkan sewa ${rental.code}?") },
            text = { Text("Stok di tanggal itu bebas lagi. Transaksi tetap ada di riwayat dengan status Batal, dan bisa dihapus permanen dari halaman ini kalau sudah tidak diperlukan.") },
            confirmButton = {
                TextButton(onClick = {
                    state.upsertRental(rental.copy(status = RentalStatus.BATAL))
                    showCancel = false
                }) { Text("Ya, batalkan", color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { showCancel = false }) { Text("Tidak") } }
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Hapus permanen ${rental.code}?") },
            text = {
                Text(
                    "Pesanan batal ini dihapus dari daftar dan ikut terhapus di HP lain yang tersinkron. " +
                        "Tidak bisa dikembalikan. Laporan keuangan tidak berubah karena transaksi batal memang tidak dihitung."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteRental(rental)
                    showDelete = false
                    onBack()
                }) { Text("Ya, hapus", color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Tidak") } }
        )
    }
}

@Composable
fun ActionChip(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(Palette.Card)
            .border(1.dp, Palette.Line, RoundedCornerShape(12.dp))
            .clickable { onClick() }.padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Palette.Green, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun ExtendDialog(state: AppState, rental: Rental, onDismiss: () -> Unit) {
    var addedDays by remember { mutableStateOf(1) }
    val perDay = rental.lines.sumOf { it.qty * it.pricePerDay }
    val addedCost = perDay * addedDays
    val newEnd = rental.endDay + addedDays
    val conflicts = rental.lines.mapNotNull { line ->
        val item = state.data.liveItems.firstOrNull { it.id == line.itemId } ?: return@mapNotNull null
        val worst = occupiedDates(rental.endDay, newEnd).minOfOrNull { date ->
            state.data.availableOn(item, date, rental.id)
        } ?: return@mapNotNull null
        if (line.qty > worst) "${item.name}: sisa di hari tambahan hanya $worst, butuh ${line.qty}" else null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah hari sewa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tambah", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    QtyStepper(addedDays, { addedDays = it }, min = 1, max = 60)
                    Text(" hari", style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 7).forEach { n ->
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (addedDays == n) Palette.Green else Palette.Card)
                                .border(1.dp, Palette.Line, RoundedCornerShape(10.dp))
                                .clickable { addedDays = n }.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "+$n hari", style = MaterialTheme.typography.labelLarge,
                                color = if (addedDays == n) Color.White else Palette.Ink
                            )
                        }
                    }
                }
                KvRow("Kembali semula", fmtDate(rental.endDay))
                KvRow("Kembali baru", fmtDate(newEnd), bold = true)
                KvRow("Biaya tambahan", fmtRp(addedCost), bold = true)
                KvRow("Total baru", fmtRp(rental.total + addedCost))
                KvRow("Sisa baru", fmtRp(maxOf(0L, rental.total + addedCost - rental.paidAmount)),
                    valueColor = Palette.Red)
                conflicts.forEach {
                    Text("Bentrok stok: $it. Booking lain mungkin perlu digeser.", color = Palette.Red, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.upsertRental(
                    rental.copy(
                        endDay = newEnd,
                        extensionFee = rental.extensionFee + addedCost,
                        extensions = rental.extensions + Extension(
                            addedDays = addedDays, oldEndDay = rental.endDay,
                            newEndDay = newEnd, addedCost = addedCost
                        )
                    )
                )
                onDismiss()
            }) { Text(if (conflicts.isEmpty()) "Simpan tambah hari" else "Tetap tambah hari") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun PayDialog(state: AppState, rental: Rental, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf(rental.sisa) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat pembayaran") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KvRow("Total", fmtRp(rental.total))
                KvRow("Sudah dibayar", fmtRp(rental.paidAmount))
                KvRow("Sisa", fmtRp(rental.sisa), bold = true, valueColor = Palette.Red)
                MoneyField("Nominal diterima sekarang", amount, { amount = it })
                GhostButton("Isi pelunasan penuh") { amount = rental.sisa }
            }
        },
        confirmButton = {
            TextButton(
                enabled = amount > 0,
                onClick = {
                    val newPaid = rental.paidAmount + amount
                    state.upsertRental(
                        rental.copy(
                            paidAmount = newPaid,
                            dpPaid = rental.dpPaid || rental.dpAmount > 0,
                            dpAmount = if (rental.dpPaid) rental.dpAmount else rental.dpAmount
                        )
                    )
                    onDismiss()
                }
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun ReturnDialog(state: AppState, rental: Rental, onDismiss: () -> Unit) {
    var returned by remember {
        mutableStateOf<Map<String, Int>>(rental.lines.associate { it.itemId to it.qty })
    }
    var lateFee by remember { mutableStateOf(rental.lateFee) }
    var damageFee by remember { mutableStateOf(rental.damageFee) }
    val allBack = rental.lines.all { (returned[it.itemId] ?: 0) >= it.qty }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Barang kembali") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Atur qty yang kembali. Kalau belum semua, status tetap Sedang disewa dan sisanya tetap terhitung keluar.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                rental.lines.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${line.itemName} (sewa ${line.qty})", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        QtyStepper(returned[line.itemId] ?: 0, { q -> returned = returned + (line.itemId to q) }, min = 0, max = line.qty)
                    }
                }
                if (rental.isOverdue()) {
                    Text("Transaksi ini telat dari ${fmtDate(rental.endDay)} ${fmtMinute(rental.endMinute)}.", color = Palette.Red, style = MaterialTheme.typography.bodySmall)
                }
                MoneyField("Denda telat (kalau ada)", lateFee, { lateFee = it })
                MoneyField("Biaya rusak / hilang (kalau ada)", damageFee, { damageFee = it })
                if (rental.guarantee != Guarantee.NONE) {
                    Text(
                        "Jangan lupa kembalikan jaminan ${rental.guarantee.label}" +
                            if (rental.guarantee == Guarantee.DEPOSIT) " sebesar ${fmtRp(rental.depositAmount)}" else "",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Amber
                    )
                }
                if (rental.sisa > 0) {
                    Text("Sisa tagihan masih ${fmtRp(rental.sisa)} sebelum denda tambahan.", color = Palette.Red, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.upsertRental(
                    rental.copy(
                        lines = rental.lines.map { it.copy(returnedQty = returned[it.itemId] ?: it.returnedQty) },
                        lateFee = lateFee, damageFee = damageFee,
                        status = if (allBack) RentalStatus.SELESAI else RentalStatus.KELUAR
                    )
                )
                onDismiss()
            }) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (allBack) "Selesai, semua kembali" else "Simpan kembali sebagian")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
