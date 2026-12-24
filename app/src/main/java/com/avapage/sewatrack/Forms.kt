package com.avapage.sewatrack

import kotlinx.coroutines.launch

import android.content.Intent
import androidx.compose.animation.togetherWith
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
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = Lang.t("Kembali", "Return")) }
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
                }) { Text(Lang.t("Pilih", "Select")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(Lang.t("Batal", "Cancel")) } }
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
        ) { Icon(Icons.Filled.Remove, contentDescription = Lang.t("Kurangi", "Decrease"), tint = Palette.Green, modifier = Modifier.size(18.dp)) }
        androidx.compose.animation.AnimatedContent(
            targetState = qty, label = "qty",
            transitionSpec = {
                val up = targetState > initialState
                (androidx.compose.animation.slideInVertically { if (up) it else -it } +
                    androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutVertically { if (up) -it else it } +
                        androidx.compose.animation.fadeOut())
            }
        ) { value ->
            Text(
                value.toString(), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(44.dp), fontFamily = Tabular,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Palette.Green)
                .clickable { if (qty < max) onQty(qty + 1) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Add, contentDescription = Lang.t("Tambah", "Increase"), tint = Color.White, modifier = Modifier.size(18.dp)) }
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
    var consumable by remember { mutableStateOf(existing?.consumable ?: false) }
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
        item { TopBar(if (existing == null) Lang.t("Tambah barang", "Add item") else Lang.t("Edit barang", "Edit item"), Lang.t("Satuan atau paket, harga per hari", "Unit or package, priced per day"), onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ChoiceChips(ItemKind.entries.map { it.label }, kind.ordinal) { kind = ItemKind.entries[it] }
                Text(
                    if (kind == ItemKind.SATUAN)
                        Lang.t("Barang fisik dengan stok sendiri. Disewa per unit.", "A physical item with its own stock. Rented per unit.")
                    else
                        Lang.t("Bundel dari barang satuan. Stok paket dihitung dari komponennya, jadi menyewa paket otomatis memblokir unit komponennya, dan sebaliknya.", "A bundle of unit items. Package stock is calculated from its components, so renting a package automatically blocks its component units, and vice versa."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                TextFieldS(
                    if (kind == ItemKind.PAKET) Lang.t("Nama paket", "Package name") else Lang.t("Nama barang", "Item name"), name, { name = it },
                    helper = if (kind == ItemKind.PAKET) Lang.t("Contoh: Paket Tenda Lengkap, Paket Sound Hajatan", "Example: Complete Tent Package, Event Sound Package") else null
                )
                TextFieldS(Lang.t("Kategori (opsional)", "Category (optional)"), category, { category = it }, helper = Lang.t("Contoh: Tenda, Sound, Kursi, Kamera", "Example: Tents, Sound, Chairs, Cameras"))
                if (kind == ItemKind.SATUAN) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("Barang habis pakai / jual", "Consumable / sold item"), style = MaterialTheme.typography.bodyMedium)
                            Text(Lang.t("Harga sekali per pcs, tidak dikali lama sewa. Contoh: gas, arang.", "One-time price per piece, not multiplied by rental days. Example: gas, charcoal."), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        Switch(checked = consumable, onCheckedChange = { consumable = it })
                    }
                }
                MoneyField(
                    when {
                        kind == ItemKind.PAKET -> Lang.t("Harga paket per hari", "Package price per day")
                        consumable -> Lang.t("Harga per pcs (sekali)", "Price per piece (one-time)")
                        else -> Lang.t("Harga sewa per hari", "Rental price per day")
                    },
                    price, { price = it }
                )
                if (kind == ItemKind.SATUAN) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("Total qty dimiliki", "Total quantity owned"), style = MaterialTheme.typography.bodyMedium)
                            Text(Lang.t("Semua unit yang ada", "All units you own"), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        QtyStepper(qty, { qty = it }, min = 0)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("Rusak / perawatan", "Damaged / maintenance"), style = MaterialTheme.typography.bodyMedium)
                            Text(Lang.t("Tidak bisa disewakan", "Not available for rent"), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        QtyStepper(maintenance, { maintenance = it }, min = 0, max = qty)
                    }
                } else {
                    SectionTitle(Lang.t("Isi 1 paket", "Contents of 1 package"))
                    if (satuanItems.isEmpty()) {
                        Text(
                            Lang.t("Belum ada barang satuan. Tambah barang satuan dulu, baru paket bisa dibentuk dari komponennya.", "No unit items yet. Add unit items first, then build a package from its components."),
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
                                        Lang.t("sisa hari ini $avail dari ${comp.totalQty} • satuan ${fmtRp(comp.pricePerDay)}/hari", "$avail of ${comp.totalQty} left today • ${fmtRp(comp.pricePerDay)} per unit/day"),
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
                                KvRow(Lang.t("1 paket berisi", "1 package contains"), chosenComponents.joinToString(", ") { "${it.itemName} x${it.qtyPerUnit}" })
                                KvRow(
                                    Lang.t("Harga satuan kalau dipisah", "Unit price if rented separately"),
                                    fmtRp(chosenComponents.sumOf { c ->
                                        (satuanItems.firstOrNull { it.id == c.itemId }?.pricePerDay ?: 0L) * c.qtyPerUnit
                                    })
                                )
                                KvRow(Lang.t("Harga paket kamu", "Your package price"), fmtRp(price), bold = true)
                                if (paketPreview != null) {
                                    KvRow(
                                        Lang.t("Paket bisa dibuat hari ini", "Packages available today"), Lang.t("$paketPreview paket", "$paketPreview packages"),
                                        bold = true,
                                        valueColor = if (paketPreview <= 0) Palette.Red else Palette.Green
                                    )
                                }
                            }
                        }
                    }
                }
                TextFieldS(Lang.t("Catatan kondisi", "Condition notes"), note, { note = it }, singleLine = false)
                if (existing != null) {
                    val data = state.data
                    SectionTitle(Lang.t("Ketersediaan 14 hari ke depan", "Availability for the next 14 days"))
                    LedgerCard {
                        Column {
                            for (offset in 0..13) {
                                val date = today().plusDays(offset.toLong())
                                val avail = data.availableOn(existing.copy(totalQty = qty, maintenanceQty = maintenance, kind = kind, components = chosenComponents), date)
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text(fmtDate(date.toEpochDay()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(
                                        Lang.t("sisa $avail", "$avail left"),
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
                    if (kind == ItemKind.PAKET) Lang.t("Simpan paket", "Save package") else Lang.t("Simpan barang", "Save item"),
                    enabled = name.isNotBlank() && (kind == ItemKind.SATUAN || chosenComponents.isNotEmpty())
                ) {
                    state.upsertItem(
                        (existing ?: Item()).copy(
                            name = name.trim(), category = category.trim(), pricePerDay = price,
                            totalQty = if (kind == ItemKind.PAKET) 0 else qty,
                            maintenanceQty = if (kind == ItemKind.PAKET) 0 else maintenance.coerceAtMost(qty),
                            note = note.trim(), kind = kind,
                            consumable = kind == ItemKind.SATUAN && consumable,
                            components = if (kind == ItemKind.PAKET) chosenComponents else emptyList()
                        )
                    )
                    onBack()
                }
                if (kind == ItemKind.PAKET && chosenComponents.isEmpty()) {
                    Text(Lang.t("Pilih minimal satu komponen isi paket.", "Select at least one package component."), color = Palette.Amber, style = MaterialTheme.typography.bodySmall)
                }
                if (existing != null) {
                    GhostButton(Lang.t("Hapus barang", "Delete item"), Palette.Red) { confirmDelete = true }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(Lang.t("Hapus ${existing.name}?", "Delete ${existing.name}?")) },
            text = { Text(Lang.t("Riwayat sewa lama tetap tersimpan. Barang ini tidak muncul lagi di inventory.", "Past rental history is kept. This item will no longer appear in inventory.")) },
            confirmButton = {
                TextButton(onClick = {
                    state.upsertItem(existing.copy(deleted = true))
                    confirmDelete = false; onBack()
                }) { Text(Lang.t("Hapus", "Delete"), color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(Lang.t("Batal", "Cancel")) } }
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
        item { TopBar(if (existing == null) Lang.t("Tambah customer", "Add customer") else "Edit customer", null, onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TextFieldS(Lang.t("Nama customer", "Customer name"), name, { name = it })
                TextFieldS(Lang.t("Nomor WA", "WhatsApp number"), phone, { phone = it }, keyboard = KeyboardType.Phone, helper = Lang.t("Contoh 081234567890", "Example 081234567890"))
                TextFieldS(Lang.t("Alamat", "Address"), address, { address = it }, singleLine = false)
                TextFieldS(Lang.t("Catatan", "Notes"), note, { note = it }, singleLine = false, helper = Lang.t("Contoh: langganan, pernah telat, titip KTP", "Example: regular customer, returned late before, left KTP"))
                PrimaryButton(Lang.t("Simpan customer", "Save customer"), enabled = name.isNotBlank()) {
                    state.upsertCustomer(
                        (existing ?: Customer()).copy(
                            name = name.trim(), phone = phone.trim(),
                            address = address.trim(), note = note.trim()
                        )
                    )
                    onBack()
                }
                if (existing != null) GhostButton(Lang.t("Hapus customer", "Delete customer"), Palette.Red) { confirmDelete = true }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(Lang.t("Hapus ${existing.name}?", "Delete ${existing.name}?")) },
            text = { Text(Lang.t("Riwayat sewanya tetap tersimpan di transaksi.", "Their rental history stays in the transactions.")) },
            confirmButton = {
                TextButton(onClick = {
                    state.upsertCustomer(existing.copy(deleted = true))
                    confirmDelete = false; onBack()
                }) { Text(Lang.t("Hapus", "Delete"), color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(Lang.t("Batal", "Cancel")) } }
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
    var paymentMethod by remember { mutableStateOf(existing?.paymentMethod ?: "") }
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
            isPaket = item.isPaket, consumable = item.consumable && !item.isPaket,
            components = if (item.isPaket) item.components else emptyList()
        )
    }
    val subtotal = selectedLines.sumOf { it.amount(days) }
    val extensionFee = existing?.extensionFee ?: 0L
    val total = subtotal + ongkos - discount +
        (existing?.lateFee ?: 0L) + (existing?.damageFee ?: 0L)
    val effectivePaid = if (dpPaid) maxOf(paidAmount, dpAmount) else paidAmount
    val sisa = maxOf(0L, total - effectivePaid)
    val conflicts = data.aggregateConflicts(selectedLines, startDay, endDay, existing?.id)
    val canSaveBasic = customerName.isNotBlank() && selectedLines.isNotEmpty() &&
        endDay >= startDay && total >= 0 && effectivePaid >= 0 &&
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
                    paidAmount = effectivePaid,
                    paidAt = when {
                        effectivePaid <= 0L -> 0L
                        existing == null || effectivePaid != existing.paidAmount -> nowMs()
                        existing.paidAt > 0L -> existing.paidAt
                        else -> existing.createdAt
                    },
                    paymentMethod = if (effectivePaid > 0) paymentMethod else "",
                    guarantee = guarantee,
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
                if (existing == null) Lang.t("Sewa baru", "New rental") else Lang.t("Edit sewa ${existing.code}", "Edit rental ${existing.code}"),
                Lang.t("Harga per hari, stok dicek otomatis per tanggal", "Priced per day, stock is checked automatically by date"), onBack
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
                TextFieldS(Lang.t("Nama customer", "Customer name"), customerName, { customerName = it })
                TextFieldS(Lang.t("Nomor WA customer", "Customer WhatsApp number"), phone, { phone = it }, keyboard = KeyboardType.Phone)
                TextFieldS(Lang.t("Alamat", "Address"), address, { address = it }, singleLine = false)

                SectionTitle(Lang.t("Tanggal dan jam", "Dates and times"), Lang.t("$days hari", "$days days"))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField(Lang.t("Mulai sewa", "Rental start"), startDay, {
                        startDay = it
                        if (endDay < it) endDay = it + 1
                    }, Modifier.weight(1f))
                    DateField(Lang.t("Kembali", "Return"), endDay, { endDay = it }, Modifier.weight(1f))
                }
                if (endDay < startDay) Text(Lang.t("Tanggal kembali tidak boleh sebelum mulai.", "The return date cannot be before the start date."), color = Palette.Red, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Lang.t("Jam mulai", "Start time"), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                        QtyStepper(startHour, { startHour = it }, min = 0, max = 23)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(Lang.t("Jam kembali", "Return time"), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                        QtyStepper(endHour, { endHour = it }, min = 0, max = 23)
                    }
                }
                Text(
                    Lang.t("Durasi dihitung selisih tanggal, minimal 1 hari. Barang bebas lagi di tanggal kembali.", "Duration is the difference in dates, minimum 1 day. Items become available again on the return date."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )

                SectionTitle(Lang.t("Barang", "Items"), Lang.t("${selectedLines.sumOf { it.qty }} unit dipilih", "${selectedLines.sumOf { it.qty }} units selected"))
                TextFieldS(Lang.t("Cari barang", "Search items"), itemSearch, { itemSearch = it })
                if (data.liveItems.isEmpty()) {
                    Text(Lang.t("Belum ada barang. Tambah dulu di menu Barang.", "No items yet. Add some first in the Inventory tab."), color = Palette.Amber, style = MaterialTheme.typography.bodyMedium)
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
                                    when {
                                        item.isPaket -> Lang.t("${fmtRp(item.pricePerDay)}/paket/hari • sisa paket di tanggal ini: $avail", "${fmtRp(item.pricePerDay)}/package/day • packages left on these dates: $avail")
                                        item.consumable -> Lang.t("${fmtRp(item.pricePerDay)}/pcs sekali • sisa: $avail dari ${item.totalQty}", "${fmtRp(item.pricePerDay)}/piece one-time • left: $avail of ${item.totalQty}")
                                        else -> Lang.t("${fmtRp(item.pricePerDay)}/hari • sisa di tanggal ini: $avail dari ${item.totalQty}", "${fmtRp(item.pricePerDay)}/day • left on these dates: $avail of ${item.totalQty}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when { avail <= 0 -> Palette.Red; avail <= 2 -> Palette.Amber; else -> Palette.Muted }
                                )
                                if (item.isPaket) {
                                    Text(
                                        Lang.t("Isi: ${item.compositionSummary()}", "Contents: ${item.compositionSummary()}"),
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

                SectionTitle(Lang.t("Metode serah terima", "Handover method"))
                ChoiceChips(Method.entries.map { it.label }, method.ordinal) { method = Method.entries[it] }
                MoneyField(
                    when (method) {
                        Method.ANTAR -> Lang.t("Ongkos antar", "Delivery fee")
                        Method.COD -> Lang.t("Ongkos COD", "Cash on delivery fee")
                        Method.AMBIL -> Lang.t("Ongkos (kalau ada)", "Delivery fee (if any)")
                    }, ongkos, { ongkos = it }
                )
                MoneyField(Lang.t("Diskon", "Discount"), discount, { discount = it })

                SectionTitle(Lang.t("Pembayaran", "Payment"))
                LedgerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Lang.t("Lunas", "Paid in full"), style = MaterialTheme.typography.titleMedium)
                                Text(Lang.t("Centang kalau sudah dibayar penuh", "Turn on if the full amount has been paid"), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            }
                            Switch(
                                checked = total > 0 && paidAmount >= total,
                                onCheckedChange = { on ->
                                    paidAmount = if (on) total else if (dpPaid) dpAmount else 0L
                                }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Lang.t("DP sudah dibayarkan", "Down payment received"), style = MaterialTheme.typography.titleMedium)
                                Text(Lang.t("Centang kalau DP sudah masuk", "Turn on if the down payment has been received"), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            }
                            Switch(checked = dpPaid, onCheckedChange = { dpPaid = it })
                        }
                        if (dpPaid) {
                            Spacer(Modifier.height(10.dp))
                            MoneyField(Lang.t("Nominal DP", "Down payment amount"), dpAmount, { dpAmount = it })
                        }
                        Spacer(Modifier.height(10.dp))
                        MoneyField(Lang.t("Total sudah dibayar", "Total paid so far"), paidAmount, { paidAmount = it }, helper = Lang.t("Termasuk DP. Boleh lebih dari total, kelebihan tercatat sebagai kembalian di invoice.", "Including the down payment. It may exceed the total; the excess is recorded as change on the invoice."))
                        Spacer(Modifier.height(10.dp))
                        Text(Lang.t("Metode bayar", "Payment method"), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        WrapChips(
                            listOf(Lang.t("Tunai", "Cash"), "Transfer", "QRIS", Lang.t("Lainnya", "Other")),
                            listOf("CASH", "TRANSFER", "QRIS", "OTHER").indexOf(paymentMethod)
                        ) { paymentMethod = listOf("CASH", "TRANSFER", "QRIS", "OTHER")[it] }
                    }
                }

                SectionTitle(Lang.t("Jaminan", "Guarantee"))
                WrapChips(Guarantee.entries.map { it.label }, guarantee.ordinal) { guarantee = Guarantee.entries[it] }
                if (guarantee == Guarantee.DEPOSIT) {
                    MoneyField(Lang.t("Nominal deposit dipegang", "Deposit amount held"), deposit, { deposit = it }, helper = Lang.t("Deposit bukan pemasukan, dikembalikan saat barang kembali.", "The deposit is not income. It is returned when the items come back."))
                }
                if (guarantee != Guarantee.NONE) {
                    TextFieldS(Lang.t("Catatan jaminan", "Guarantee notes"), guaranteeNote, { guaranteeNote = it }, helper = Lang.t("Contoh: KTP atas nama customer, nomor akhir 1234", "Example: KTP in the customer's name, ending in 1234"))
                }
                TextFieldS(Lang.t("Catatan transaksi", "Transaction notes"), note, { note = it }, singleLine = false)

                LedgerCard {
                    Column {
                        KvRow(Lang.t("Subtotal $days hari", "Subtotal for $days days"), fmtRp(subtotal))
                        if (extensionFee > 0) KvRow(Lang.t("Biaya tambah hari", "Extension fee"), fmtRp(extensionFee))
                        KvRow(Lang.t("Ongkos ${method.label}", "${method.label} fee"), fmtRp(ongkos))
                        if (discount > 0) KvRow(Lang.t("Diskon", "Discount"), "-" + fmtRp(discount))
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 6.dp))
                        KvRow("Total", fmtRp(total), bold = true)
                        KvRow(Lang.t("Sudah dibayar", "Paid"), fmtRp(effectivePaid))
                        KvRow(Lang.t("Sisa tagihan", "Balance due"), fmtRp(sisa), bold = true, valueColor = if (sisa > 0) Palette.Red else Palette.Green)
                        if (effectivePaid > total) KvRow(Lang.t("Kelebihan bayar / kembalian", "Overpayment / change"), fmtRp(effectivePaid - total), bold = true, valueColor = Palette.Green)
                    }
                }
                if (!canSave) {
                    Text(
                        when {
                            customerName.isBlank() -> Lang.t("Isi nama customer dulu.", "Enter the customer name first.")
                            selectedLines.isEmpty() -> Lang.t("Pilih minimal satu barang.", "Select at least one item.")
                            conflicts.isNotEmpty() -> Lang.t("Stok tidak cukup di rentang tanggal itu. Bisa tetap disimpan dengan peringatan lewat tombol Tetap simpan.", "Not enough stock for those dates. You can still save it with a warning using the Save anyway button.")
                            else -> Lang.t("Periksa tanggalnya.", "Check the dates.")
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
                    if (sisa > 0) Lang.t("Sisa ${fmtRp(sisa)}", "Balance ${fmtRp(sisa)}") else Lang.t("Lunas", "Paid in full"),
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
                        conflicts.isNotEmpty() -> Lang.t("Tetap simpan", "Save anyway")
                        existing == null -> Lang.t("Simpan sewa", "Save rental")
                        else -> Lang.t("Simpan", "Save")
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
            title = { Text(Lang.t("Stok tidak cukup, tetap tambahkan?", "Not enough stock. Add it anyway?")) },
            text = {
                Column {
                    Text(Lang.t("Di rentang tanggal ini stoknya kurang:", "Stock is short for these dates:"))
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
                        Lang.t(
                            "Transaksi tetap disimpan dan diberi tanda peringatan stok kurang " +
                                "di daftar sewa dan detailnya, supaya tidak lupa. " +
                                "Pastikan barangnya memang bisa disiapkan sebelum tanggalnya.",
                            "The transaction will still be saved and flagged with a low stock warning " +
                                "in the rental list and its details, so you do not forget. " +
                                "Make sure the items can actually be prepared before the date."
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showOverride = false
                    saveRental(true)
                }) { Text(Lang.t("Ya, tetap tambahkan", "Yes, add it anyway"), color = Palette.Amber) }
            },
            dismissButton = {
                TextButton(onClick = { showOverride = false }) { Text(Lang.t("Batal", "Cancel")) }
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
            TopBar(Lang.t("Transaksi", "Transaction"), null, onBack)
            EmptyState(Lang.t("Transaksi tidak ditemukan", "Transaction not found"), Lang.t("Mungkin sudah dihapus di HP lain dan baru tersinkron.", "It may have been deleted on another phone and just synced."))
        }
        return
    }
    var showExtend by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(false) }
    var showReturn by remember { mutableStateOf(false) }
    var showCancel by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var invoiceBusy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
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
                            Lang.t("⚠ Peringatan: stok kurang di rentang tanggal ini", "⚠ Warning: stock is short for these dates"),
                            style = MaterialTheme.typography.titleMedium, color = Palette.Red
                        )
                        Spacer(Modifier.height(6.dp))
                        stockConflicts.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (rental.stockOverride)
                                Lang.t("Transaksi ini tetap ditambahkan dengan peringatan. Pastikan barangnya bisa disiapkan, atau ubah tanggal/jumlahnya.", "This transaction was added with a warning. Make sure the items can be prepared, or change the dates or quantities.")
                            else
                                Lang.t("Stok jadi kurang karena transaksi lain. Pastikan barangnya bisa disiapkan, atau ubah tanggal/jumlahnya.", "Stock became short because of another transaction. Make sure the items can be prepared, or change the dates or quantities."),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Red
                        )
                    }
                }
                LedgerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(pillText, pillColors.first, pillColors.second)
                            Spacer(Modifier.weight(1f))
                            if (rental.lunas) StatusPill(Lang.t("Lunas", "Paid in full"), Palette.Green, Palette.GreenSoft)
                            else StatusPill(Lang.t("Sisa ${fmtRp(rental.sisa)}", "Balance ${fmtRp(rental.sisa)}"), Palette.Red, Palette.RedSoft)
                        }
                        Spacer(Modifier.height(12.dp))
                        rental.lines.forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("${line.itemName} x${line.qty}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        (when {
                                            line.isPaket -> Lang.t("${fmtRp(line.pricePerDay)}/paket/hari", "${fmtRp(line.pricePerDay)}/package/day")
                                            line.consumable -> Lang.t("${fmtRp(line.pricePerDay)}/pcs", "${fmtRp(line.pricePerDay)}/piece")
                                            else -> Lang.t("${fmtRp(line.pricePerDay)}/hari", "${fmtRp(line.pricePerDay)}/day")
                                        }) +
                                            if (line.returnedQty > 0) Lang.t(" • sudah kembali ${line.returnedQty}", " • ${line.returnedQty} returned") else "",
                                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                                    )
                                    if (line.components.isNotEmpty()) {
                                        Text(
                                            Lang.t("Isi: ${line.compositionSummary()}", "Contents: ${line.compositionSummary()}"),
                                            style = MaterialTheme.typography.bodySmall, color = Palette.Amber
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    fmtRp(line.amount(rental.days)),
                                    fontFamily = Tabular, style = MaterialTheme.typography.bodyMedium,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                                )
                            }
                        }
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 8.dp))
                        KvRow(Lang.t("Mulai", "Start"), "${fmtDate(rental.startDay)} ${fmtMinute(rental.startMinute)}")
                        KvRow(Lang.t("Kembali", "Return"), "${fmtDate(rental.endDay)} ${fmtMinute(rental.endMinute)}")
                        KvRow(Lang.t("Durasi", "Duration"), Lang.t("${rental.days} hari", "${rental.days} days"))
                        KvRow(Lang.t("Metode", "Method"), Lang.t("${rental.method.label} • ongkos ${fmtRp(rental.ongkos)}", "${rental.method.label} • delivery fee ${fmtRp(rental.ongkos)}"))
                        KvRow(
                            Lang.t("Jaminan", "Guarantee"),
                            rental.guarantee.label +
                                if (rental.guarantee == Guarantee.DEPOSIT) " ${fmtRp(rental.depositAmount)}" else "" +
                                if (rental.guaranteeNote.isNotBlank()) " • ${rental.guaranteeNote}" else ""
                        )
                        if (rental.address.isNotBlank()) KvRow(Lang.t("Alamat", "Address"), rental.address)
                        if (rental.note.isNotBlank()) KvRow(Lang.t("Catatan", "Notes"), rental.note)
                        KvRow(Lang.t("Transaksi dibuat", "Transaction created"), fmtTimestamp(rental.createdAt))
                        if (rental.updatedAt > rental.createdAt) {
                            KvRow(Lang.t("Terakhir diubah", "Last updated"), fmtTimestamp(rental.updatedAt))
                        }
                    }
                }

                LedgerCard {
                    Column {
                        KvRow("Subtotal", fmtRp(rental.subtotal))
                        if (rental.extensionFee > 0) KvRow(Lang.t("Biaya tambah hari", "Extension fee"), fmtRp(rental.extensionFee))
                        KvRow(Lang.t("Ongkos", "Delivery fee"), fmtRp(rental.ongkos))
                        if (rental.ongkos > 0) {
                            val pct = data.settings.ongkosCompanyPercent.coerceIn(0, 100)
                            val (companyShare, driverShare) = ongkosSplit(rental.ongkos, pct)
                            KvRow(
                                Lang.t("  bagian perusahaan $pct% / driver ${100 - pct}%", "  company share $pct% / driver ${100 - pct}%"),
                                "${fmtRp(companyShare)} / ${fmtRp(driverShare)}"
                            )
                        }
                        if (rental.discount > 0) KvRow(Lang.t("Diskon", "Discount"), "-" + fmtRp(rental.discount))
                        if (rental.lateFee > 0) KvRow(Lang.t("Denda telat", "Late fee"), fmtRp(rental.lateFee))
                        if (rental.damageFee > 0) KvRow(Lang.t("Biaya rusak/hilang", "Damage/loss fee"), fmtRp(rental.damageFee))
                        HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(vertical = 6.dp))
                        KvRow("Total", fmtRp(rental.total), bold = true)
                        KvRow(
                            if (rental.dpPaid) Lang.t("DP sudah dibayar", "Down payment paid") else Lang.t("DP", "Down payment"),
                            if (rental.dpPaid) fmtRp(rental.dpAmount) else Lang.t("Belum", "Not yet")
                        )
                        KvRow(Lang.t("Total dibayar", "Total paid"), fmtRp(rental.paidAmount))
                        KvRow(Lang.t("Sisa", "Balance"), fmtRp(rental.sisa), bold = true, valueColor = if (rental.sisa > 0) Palette.Red else Palette.Green)
                    }
                }

                if (rental.extensions.isNotEmpty()) {
                    SectionTitle(Lang.t("Riwayat tambah hari", "Extension history"))
                    LedgerCard {
                        Column {
                            rental.extensions.forEach { e ->
                                KvRow(
                                    Lang.t("+${e.addedDays} hari, kembali jadi ${fmtDateShort(e.newEndDay)}", "+${e.addedDays} days, return moves to ${fmtDateShort(e.newEndDay)}"),
                                    fmtRp(e.addedCost)
                                )
                            }
                        }
                    }
                }

                SectionTitle(Lang.t("Aksi cepat", "Quick actions"))
                if (rental.status == RentalStatus.BOOKING) {
                    PrimaryButton(
                        when (rental.method) {
                            Method.ANTAR -> Lang.t("Tandai sudah diantar", "Mark as delivered")
                            Method.COD -> Lang.t("Tandai COD selesai, barang keluar", "Mark cash on delivery complete, items out")
                            Method.AMBIL -> Lang.t("Tandai sudah diambil customer", "Mark as picked up by customer")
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
                        ) { Text(Lang.t("+ Tambah hari", "+ Extend days"), style = MaterialTheme.typography.labelLarge) }
                        Button(
                            onClick = { showPay = true },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)
                        ) { Text(Lang.t("Catat pembayaran", "Record payment"), style = MaterialTheme.typography.labelLarge) }
                    }
                }
                if (rental.status == RentalStatus.KELUAR) {
                    PrimaryButton(Lang.t("Tandai barang kembali", "Mark items returned")) { showReturn = true }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rental.phone.isNotBlank()) {
                        ActionChip(Lang.t("Rekap WA", "WhatsApp summary"), Icons.Filled.Chat, Modifier.weight(1f)) {
                            val lines = rental.lines.joinToString("\n") { line ->
                                Lang.t("- ${line.itemName} x${line.qty} (${rental.days} hari): ", "- ${line.itemName} x${line.qty} (${rental.days} days): ") +
                                    fmtRp(line.amount(rental.days))
                            }
                            val text = buildString {
                                append(Lang.t("Halo ${rental.customerName}, ini ", "Hello ${rental.customerName}, this is "))
                                append(data.settings.businessName.ifBlank { Lang.t("persewaan kami", "our rental service") })
                                append(Lang.t(".\n\nRekap sewa ${rental.code}:\n", ".\n\nRental summary ${rental.code}:\n"))
                                append(lines)
                                append("\nSubtotal: ${fmtRp(rental.subtotal)}")
                                if (rental.ongkos > 0) append(Lang.t("\nOngkos: ${fmtRp(rental.ongkos)}", "\nDelivery fee: ${fmtRp(rental.ongkos)}"))
                                if (rental.discount > 0) append(Lang.t("\nDiskon: -${fmtRp(rental.discount)}", "\nDiscount: -${fmtRp(rental.discount)}"))
                                append("\nTotal: ${fmtRp(rental.total)}")
                                if (rental.paidAmount > 0) append(Lang.t("\nSudah dibayar: ${fmtRp(rental.paidAmount)}", "\nPaid: ${fmtRp(rental.paidAmount)}"))
                                append(
                                    if (rental.sisa > 0) Lang.t("\nSisa: ${fmtRp(rental.sisa)}", "\nBalance: ${fmtRp(rental.sisa)}")
                                    else Lang.t("\nStatus: lunas", "\nStatus: paid in full")
                                )
                                append(Lang.t("\n\nKembali ${fmtDate(rental.endDay)} jam ${fmtMinute(rental.endMinute)}. Terima kasih.", "\n\nPlease return by ${fmtDate(rental.endDay)} at ${fmtMinute(rental.endMinute)}. Thank you."))
                            }
                            context.startActivity(Reminders.waIntent(rental.phone, text))
                        }
                        ActionChip(Lang.t("Telepon", "Call"), Icons.Filled.Call, Modifier.weight(1f)) {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + rental.phone.filter { it.isDigit() || it == '+' })))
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

                PrimaryButton(
                    if (invoiceBusy) Lang.t("Membuat invoice...", "Creating invoice...")
                    else Lang.t("Bagikan invoice", "Share invoice"),
                    enabled = !invoiceBusy
                ) {
                    invoiceBusy = true
                    scope.launch {
                        try {
                            val lines = org.json.JSONArray()
                            rental.lines.forEach { line ->
                                lines.put(org.json.JSONObject()
                                    .put("name", line.itemName).put("qty", line.qty)
                                    .put("unitPrice", line.pricePerDay).put("days", if (line.consumable) 0 else rental.days)
                                    .put("consumable", line.consumable)
                                    .put("composition", line.compositionSummary())
                                    .put("amount", line.amount(rental.days)))
                            }
                            val exts = org.json.JSONArray()
                            rental.extensions.forEach { e ->
                                exts.put(org.json.JSONObject()
                                    .put("addedDays", e.addedDays).put("addedCost", e.addedCost))
                            }
                            val inv = org.json.JSONObject()
                                .put("business", data.settings.businessName)
                                .put("code", rental.code)
                                .put("customer", rental.customerName)
                                .put("period", fmtDate(rental.startDay) + " - " + fmtDate(rental.endDay))
                                .put("lines", lines)
                                .put("subtotal", rental.subtotal)
                                .put("ongkos", rental.ongkos)
                                .put("discount", rental.discount)
                                .put("total", rental.total)
                                .put("paid", rental.paidAmount)
                                .put("method", rental.method.label)
                                .put("address", rental.address)
                                .put("customerPhone", rental.phone)
                                .put("guarantee", if (rental.guarantee == Guarantee.NONE) "" else rental.guarantee.label)
                                .put("guaranteeNote", rental.guaranteeNote)
                                .put("deposit", rental.depositAmount)
                                .put("lateFee", rental.lateFee).put("damageFee", rental.damageFee)
                                .put("extensions", exts)
                                .put("dpPaid", rental.dpPaid).put("dpAmount", rental.dpAmount)
                                .put("paidAt", if (rental.paidAt > 0) rental.paidAt else if (rental.paidAmount > 0) rental.createdAt else 0L)
                                .put("paymentMethod", rental.paymentMethod)
                                .put("logo", if (data.settings.logoBase64.length in 1..30000) data.settings.logoBase64 else "")
                                .put("businessPhone", data.settings.businessPhone)
                                .put("businessAddress", data.settings.businessAddress)
                                .put("paymentInfo", data.settings.paymentInfo)
                                .put("lang", Lang.current)
                            val url = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                Sync.createInvoice(data, inv)
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, Lang.t("Invoice sewa ${rental.code}: ", "Rental invoice ${rental.code}: ") + url)
                            }
                            context.startActivity(Intent.createChooser(send, Lang.t("Bagikan invoice", "Share invoice")))
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(context, Lang.t("Gagal membuat invoice. Cek koneksi.", "Could not create the invoice. Check your connection."), android.widget.Toast.LENGTH_LONG).show()
                        } finally { invoiceBusy = false }
                    }
                }
                Row {
                    GhostButton(Lang.t("Edit transaksi", "Edit transaction")) { onEdit(rental.id) }
                    Spacer(Modifier.weight(1f))
                    if (rental.status != RentalStatus.SELESAI && rental.status != RentalStatus.BATAL) {
                        GhostButton(Lang.t("Batalkan", "Cancel booking"), Palette.Red) { showCancel = true }
                    }
                    if (rental.status == RentalStatus.BATAL && data.settings.role == Role.OWNER) {
                        GhostButton(Lang.t("Hapus permanen", "Delete permanently"), Palette.Red) { showDelete = true }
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
            title = { Text(Lang.t("Batalkan sewa ${rental.code}?", "Cancel rental ${rental.code}?")) },
            text = { Text(Lang.t("Stok di tanggal itu bebas lagi. Transaksi tetap ada di riwayat dengan status Batal, dan bisa dihapus permanen dari halaman ini kalau sudah tidak diperlukan.", "Stock for those dates becomes available again. The transaction stays in history as Cancelled, and can be permanently deleted from this page when no longer needed.")) },
            confirmButton = {
                TextButton(onClick = {
                    state.upsertRental(rental.copy(status = RentalStatus.BATAL))
                    showCancel = false
                }) { Text(Lang.t("Ya, batalkan", "Yes, cancel it"), color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { showCancel = false }) { Text(Lang.t("Tidak", "No")) } }
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(Lang.t("Hapus permanen ${rental.code}?", "Permanently delete ${rental.code}?")) },
            text = {
                Text(
                    Lang.t(
                        "Pesanan batal ini dihapus dari daftar dan ikut terhapus di HP lain yang tersinkron. " +
                            "Tidak bisa dikembalikan. Laporan keuangan tidak berubah karena transaksi batal memang tidak dihitung.",
                        "This cancelled booking will be removed from the list and from other synced phones. " +
                            "This cannot be undone. Financial reports do not change because cancelled transactions are not counted."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteRental(rental)
                    showDelete = false
                    onBack()
                }) { Text(Lang.t("Ya, hapus", "Yes, delete"), color = Palette.Red) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text(Lang.t("Tidak", "No")) } }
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
    val perDay = rental.lines.filter { !it.consumable }.sumOf { it.qty * it.pricePerDay }
    val addedCost = perDay * addedDays
    val newEnd = rental.endDay + addedDays
    val conflicts = rental.lines.mapNotNull { line ->
        val item = state.data.liveItems.firstOrNull { it.id == line.itemId } ?: return@mapNotNull null
        val worst = occupiedDates(rental.endDay, newEnd).minOfOrNull { date ->
            state.data.availableOn(item, date, rental.id)
        } ?: return@mapNotNull null
        if (line.qty > worst) Lang.t("${item.name}: sisa di hari tambahan hanya $worst, butuh ${line.qty}", "${item.name}: only $worst left on the added days, needs ${line.qty}") else null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("Tambah hari sewa", "Extend rental days")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Lang.t("Tambah", "Increase"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    QtyStepper(addedDays, { addedDays = it }, min = 1, max = 60)
                    Text(Lang.t(" hari", " days"), style = MaterialTheme.typography.bodyMedium)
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
                                Lang.t("+$n hari", "+$n days"), style = MaterialTheme.typography.labelLarge,
                                color = if (addedDays == n) Color.White else Palette.Ink
                            )
                        }
                    }
                }
                KvRow(Lang.t("Kembali semula", "Original return"), fmtDate(rental.endDay))
                KvRow(Lang.t("Kembali baru", "New return"), fmtDate(newEnd), bold = true)
                KvRow(Lang.t("Biaya tambahan", "Additional cost"), fmtRp(addedCost), bold = true)
                KvRow(Lang.t("Total baru", "New total"), fmtRp(rental.total + addedCost))
                KvRow(Lang.t("Sisa baru", "New balance"), fmtRp(maxOf(0L, rental.total + addedCost - rental.paidAmount)),
                    valueColor = Palette.Red)
                conflicts.forEach {
                    Text(Lang.t("Bentrok stok: $it. Booking lain mungkin perlu digeser.", "Stock conflict: $it. Another booking may need to move."), color = Palette.Red, style = MaterialTheme.typography.bodySmall)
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
            }) { Text(if (conflicts.isEmpty()) Lang.t("Simpan tambah hari", "Save extension") else Lang.t("Tetap tambah hari", "Extend anyway")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("Batal", "Cancel")) } }
    )
}

@Composable
fun PayDialog(state: AppState, rental: Rental, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf(rental.sisa) }
    var payMethod by remember { mutableStateOf(rental.paymentMethod) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("Catat pembayaran", "Record payment")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KvRow("Total", fmtRp(rental.total))
                KvRow(Lang.t("Sudah dibayar", "Paid"), fmtRp(rental.paidAmount))
                KvRow(Lang.t("Sisa", "Balance"), fmtRp(rental.sisa), bold = true, valueColor = Palette.Red)
                MoneyField(Lang.t("Nominal diterima sekarang", "Amount received now"), amount, { amount = it })
                GhostButton(Lang.t("Isi pelunasan penuh", "Fill in full settlement")) { amount = rental.sisa }
                Text(Lang.t("Metode bayar", "Payment method"), style = MaterialTheme.typography.labelLarge)
                WrapChips(
                    listOf(Lang.t("Tunai", "Cash"), "Transfer", "QRIS", Lang.t("Lainnya", "Other")),
                    listOf("CASH", "TRANSFER", "QRIS", "OTHER").indexOf(payMethod)
                ) { payMethod = listOf("CASH", "TRANSFER", "QRIS", "OTHER")[it] }
            }
        },
        confirmButton = {
            TextButton(
                enabled = amount > 0,
                onClick = {
                    val newPaid = rental.paidAmount + amount
                    state.upsertRental(
                        rental.copy(
                            paidAmount = newPaid, paidAt = nowMs(), paymentMethod = payMethod,
                            dpPaid = rental.dpPaid || rental.dpAmount > 0,
                            dpAmount = if (rental.dpPaid) rental.dpAmount else rental.dpAmount
                        )
                    )
                    onDismiss()
                }
            ) { Text(Lang.t("Simpan", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("Batal", "Cancel")) } }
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
        title = { Text(Lang.t("Barang kembali", "Items returned")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    Lang.t("Atur qty yang kembali. Kalau belum semua, status tetap Sedang disewa dan sisanya tetap terhitung keluar.", "Set the returned quantity. If not everything is back, the status stays Rented out and the rest still counts as out."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                )
                rental.lines.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Lang.t("${line.itemName} (sewa ${line.qty})", "${line.itemName} (rented ${line.qty})"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        QtyStepper(returned[line.itemId] ?: 0, { q -> returned = returned + (line.itemId to q) }, min = 0, max = line.qty)
                    }
                }
                if (rental.isOverdue()) {
                    Text(Lang.t("Transaksi ini telat dari ${fmtDate(rental.endDay)} ${fmtMinute(rental.endMinute)}.", "This transaction is overdue since ${fmtDate(rental.endDay)} ${fmtMinute(rental.endMinute)}."), color = Palette.Red, style = MaterialTheme.typography.bodySmall)
                }
                MoneyField(Lang.t("Denda telat (kalau ada)", "Late fee (if any)"), lateFee, { lateFee = it })
                MoneyField(Lang.t("Biaya rusak / hilang (kalau ada)", "Damage / loss fee (if any)"), damageFee, { damageFee = it })
                if (rental.guarantee != Guarantee.NONE) {
                    Text(
                        Lang.t("Jangan lupa kembalikan jaminan ${rental.guarantee.label}", "Do not forget to return the ${rental.guarantee.label} guarantee") +
                            if (rental.guarantee == Guarantee.DEPOSIT) Lang.t(" sebesar ${fmtRp(rental.depositAmount)}", " of ${fmtRp(rental.depositAmount)}") else "",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Amber
                    )
                }
                if (rental.sisa > 0) {
                    Text(Lang.t("Sisa tagihan masih ${fmtRp(rental.sisa)} sebelum denda tambahan.", "The balance is still ${fmtRp(rental.sisa)} before any additional fees."), color = Palette.Red, style = MaterialTheme.typography.bodySmall)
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
                Text(if (allBack) Lang.t("Selesai, semua kembali", "Done, everything returned") else Lang.t("Simpan kembali sebagian", "Save partial return"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("Batal", "Cancel")) } }
    )
}
