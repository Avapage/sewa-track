package com.avapage.sewatrack

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Route {
    data object HariIni : Route
    data object Jadwal : Route
    data object Sewa : Route
    data object Pengeluaran : Route
    data object Barang : Route
    data object Lainnya : Route
    data object Customer : Route
    data object Laporan : Route
    data object Pengaturan : Route
    data object NewRental : Route
    data object NewItem : Route
    data object NewCustomer : Route
    data class RentalDetail(val id: String) : Route
    data class EditRental(val id: String) : Route
    data class EditItem(val id: String) : Route
    data class EditCustomer(val id: String) : Route
}

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val state = AppState(applicationContext)
        Reminders.reschedule(applicationContext, state.data)
        SyncWorker.enqueue(applicationContext)
        setContent {
            SewaTrackTheme {
                AppRoot(state)
            }
        }
    }
}

/** Navigation depth, used to slide screens in the right direction. */
private fun routeDepth(route: Route): Int = when (route) {
    Route.HariIni -> 0
    Route.Jadwal -> 1
    Route.Sewa -> 2
    Route.Pengeluaran -> 3
    Route.Barang -> 4
    Route.Lainnya -> 5
    Route.Customer, Route.Laporan, Route.Pengaturan -> 6
    is Route.RentalDetail -> 7
    Route.NewRental, Route.NewItem, Route.NewCustomer,
    is Route.EditRental, is Route.EditItem, is Route.EditCustomer -> 8
}

@Composable
fun AppRoot(state: AppState) {
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<Route>(Route.HariIni) }
    val needsSetup = state.data.settings.businessName.isBlank()

    var availableUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    var updateDismissed by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Int?>(null) }
    var updateError by remember { mutableStateOf("") }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        // Continuous sync while the app is open: now, then every minute.
        // Changes also push automatically 2 seconds after each edit, and
        // WorkManager keeps syncing in the background when closed.
        state.ensureMember()
        state.runAutoSync()
        scope.launch {
            try {
                availableUpdate = withContext(Dispatchers.IO) { Updater.check(context) }
            } catch (e: Exception) {
                // Update check is best effort; manual check lives in Settings.
            }
        }
        while (true) {
            kotlinx.coroutines.delay(60_000)
            // Owner sessions unlocked with a PIN relock after 30 minutes.
            val st = state.data.settings
            if (st.role == Role.OWNER && st.ownerUnlockedAt > 0 &&
                st.ownerPinHash.isNotBlank() &&
                nowMs() - st.ownerUnlockedAt > 30 * 60_000L
            ) {
                state.update { d ->
                    d.copy(settings = d.settings.copy(role = Role.EMPLOYEE, ownerUnlockedAt = 0L))
                }
                state.ensureMember()
            }
            state.runAutoSync()
        }
    }

    if (needsSetup) {
        Onboarding(state)
        return
    }

    val ownMember = state.data.members.firstOrNull { it.id == state.data.settings.memberId }
    if (ownMember != null && !ownMember.active && !ownMember.deleted) {
        Box(Modifier.fillMaxSize().background(Palette.Paper).padding(24.dp)) {
            Column {
                Spacer(Modifier.height(64.dp))
                Text("Akses dinonaktifkan", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Owner menonaktifkan akun ${ownMember.name} di struktur perusahaan. " +
                        "Hubungi owner untuk mengaktifkan lagi. Aplikasi tetap memeriksa status ini lewat sinkron.",
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Muted
                )
            }
        }
        return
    }

    val mainRoutes = listOf(Route.HariIni, Route.Jadwal, Route.Sewa, Route.Pengeluaran, Route.Barang, Route.Lainnya)
    val showChrome = route in mainRoutes || route == Route.Customer ||
        route == Route.Laporan || route == Route.Pengaturan
    BackHandler(enabled = !showChrome || route != Route.HariIni) {
        route = when (route) {
            is Route.RentalDetail, is Route.EditRental -> Route.Sewa
            is Route.EditItem -> Route.Barang
            is Route.EditCustomer -> Route.Customer
            Route.NewRental -> Route.Sewa
            Route.NewItem -> Route.Barang
            Route.NewCustomer -> Route.Customer
            Route.Customer, Route.Laporan, Route.Pengaturan -> Route.Lainnya
            else -> Route.HariIni
        }
    }

    Scaffold(
        containerColor = Palette.Paper,
        floatingActionButton = {
            AnimatedVisibility(
                visible = showChrome && route != Route.Pengeluaran &&
                    !(route == Route.Barang && state.data.settings.role == Role.EMPLOYEE),
                enter = scaleIn(tween(220)) + fadeIn(tween(220)),
                exit = scaleOut(tween(160)) + fadeOut(tween(160))
            ) {
                FloatingActionButton(
                    onClick = {
                        route = when (route) {
                            Route.Barang -> Route.NewItem
                            Route.Customer -> Route.NewCustomer
                            else -> Route.NewRental
                        }
                    },
                    containerColor = Palette.Green,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (route) {
                                Route.Barang -> "Barang"
                                Route.Customer -> "Customer"
                                else -> "Sewa"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (showChrome) {
                NavigationBar(containerColor = Palette.Card, tonalElevation = 0.dp) {
                    val items = listOf(
                        Triple(Route.HariIni, Icons.Filled.Home, "Hari Ini"),
                        Triple(Route.Jadwal, Icons.Filled.CalendarMonth, "Jadwal"),
                        Triple(Route.Sewa, Icons.Filled.ReceiptLong, "Sewa"),
                        Triple(Route.Pengeluaran, Icons.Filled.BarChart, "Keluar"),
                        Triple(Route.Barang, Icons.Filled.Inventory2, "Barang"),
                        Triple(Route.Lainnya, Icons.Filled.MoreHoriz, "Lainnya")
                    )
                    val telatCount = state.data.liveRentals.count { it.isOverdue() }
                    val todayCount = state.data.liveRentals.count {
                        (it.status == RentalStatus.BOOKING && it.startDay == today().toEpochDay()) ||
                            (it.status == RentalStatus.KELUAR && it.endDay == today().toEpochDay())
                    }
                    items.forEach { (target, icon, label) ->
                        val badge = when (target) {
                            Route.Sewa -> telatCount
                            Route.HariIni -> todayCount
                            else -> 0
                        }
                        val selected = route == target ||
                            (target == Route.Lainnya && route in listOf(Route.Customer, Route.Laporan, Route.Pengaturan))
                        NavigationBarItem(
                            selected = selected,
                            onClick = { route = target },
                            icon = {
                                if (badge > 0) {
                                    BadgedBox(badge = {
                                        Badge(
                                            containerColor = if (target == Route.Sewa) Palette.Red else Palette.Gold,
                                            contentColor = Color.White
                                        ) { Text(badge.toString()) }
                                    }) { Icon(icon, contentDescription = label) }
                                } else {
                                    Icon(icon, contentDescription = label)
                                }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Palette.Green,
                                selectedTextColor = Palette.Green,
                                indicatorColor = Palette.GreenSoft,
                                unselectedIconColor = Palette.Muted,
                                unselectedTextColor = Palette.Muted
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).background(Palette.Paper)) {
          AnimatedContent(
              targetState = route,
              label = "route",
              transitionSpec = {
                  val forward = routeDepth(targetState) >= routeDepth(initialState)
                  val dir = if (forward) 1 else -1
                  (slideInHorizontally(tween(280)) { it / 6 * dir } + fadeIn(tween(280)))
                      .togetherWith(
                          slideOutHorizontally(tween(280)) { -it / 6 * dir } + fadeOut(tween(200))
                      )
              }
          ) { currentRoute ->
            when (val r = currentRoute) {
                Route.HariIni -> HariIniScreen(
                    state,
                    onOpenRental = { route = Route.RentalDetail(it) },
                    onNewRental = { route = Route.NewRental },
                    onAddItem = { route = Route.NewItem }
                )
                Route.Jadwal -> JadwalScreen(state, onOpenRental = { route = Route.RentalDetail(it) })
                Route.Sewa -> SewaListScreen(
                    state,
                    onOpenRental = { route = Route.RentalDetail(it) },
                    onNewRental = { route = Route.NewRental }
                )
                Route.Pengeluaran -> PengeluaranScreen(state)
                Route.Barang -> BarangScreen(
                    state,
                    onAddItem = { route = Route.NewItem },
                    onEditItem = { route = Route.EditItem(it) }
                )
                Route.Lainnya -> LainnyaScreen(
                    state,
                    onCustomer = { route = Route.Customer },
                    onLaporan = { route = Route.Laporan },
                    onPengaturan = { route = Route.Pengaturan }
                )
                Route.Customer -> CustomerScreen(
                    state,
                    onAddCustomer = { route = Route.NewCustomer },
                    onEditCustomer = { route = Route.EditCustomer(it) },
                    onOpenRental = { route = Route.RentalDetail(it) }
                )
                Route.Laporan -> if (state.data.settings.role == Role.OWNER)
                    LaporanScreen(state, onOpenRental = { route = Route.RentalDetail(it) })
                else LainnyaScreen(state, onCustomer = { route = Route.Customer },
                    onLaporan = { route = Route.Laporan }, onPengaturan = { route = Route.Pengaturan })
                Route.Pengaturan -> SettingsScreen(state)
                Route.NewRental -> RentalForm(
                    state, null,
                    onBack = { route = Route.Sewa },
                    onSaved = { route = Route.RentalDetail(it) }
                )
                Route.NewItem -> if (state.data.settings.role == Role.OWNER)
                    ItemForm(state, null, onBack = { route = Route.Barang })
                else BarangScreen(state, onAddItem = {}, onEditItem = {})
                Route.NewCustomer -> CustomerForm(state, null, onBack = { route = Route.Customer })
                is Route.RentalDetail -> RentalDetail(
                    state, r.id,
                    onBack = { route = Route.Sewa },
                    onEdit = { route = Route.EditRental(it) }
                )
                is Route.EditRental -> RentalForm(
                    state,
                    state.data.liveRentals.firstOrNull { it.id == r.id },
                    onBack = { route = Route.RentalDetail(r.id) },
                    onSaved = { route = Route.RentalDetail(it) }
                )
                is Route.EditItem -> ItemForm(
                    state,
                    state.data.liveItems.firstOrNull { it.id == r.id },
                    onBack = { route = Route.Barang }
                )
                is Route.EditCustomer -> CustomerForm(
                    state,
                    state.data.liveCustomers.firstOrNull { it.id == r.id },
                    onBack = { route = Route.Customer }
                )
            }
          }
            val update = availableUpdate
            if (update != null && !updateDismissed) {
                Box(
                    Modifier.fillMaxWidth().padding(16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Palette.Green)
                        .padding(16.dp)
                        .align(Alignment.BottomCenter)
                ) {
                    Column {
                        Text(
                            "Update SewaTrack ${update.versionName} tersedia",
                            style = MaterialTheme.typography.titleMedium, color = Color.White
                        )
                        Text(
                            update.notes.ifBlank { "Install langsung di atas versi ini, data tetap aman, tidak perlu uninstall." },
                            style = MaterialTheme.typography.bodySmall, color = Color.White
                        )
                        if (updateError.isNotBlank()) {
                            Text(updateError, style = MaterialTheme.typography.bodySmall, color = Palette.AmberSoft)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row {
                            androidx.compose.material3.Button(
                                onClick = {
                                    downloadProgress = 0
                                    updateError = ""
                                    scope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                Updater.download(context, update) { pct ->
                                                    scope.launch { downloadProgress = pct }
                                                }
                                            }
                                            downloadProgress = null
                                            Updater.install(context, file)
                                        } catch (e: Exception) {
                                            downloadProgress = null
                                            updateError = "Update gagal dibuka. Coba lagi, atau install APK terbaru secara manual sekali ini."
                                        }
                                    }
                                },
                                enabled = downloadProgress == null,
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = Color.White, contentColor = Palette.Green
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    if (downloadProgress == null) "Update sekarang"
                                    else "Mengunduh ${downloadProgress}%",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            androidx.compose.material3.TextButton(
                                onClick = { updateDismissed = true }
                            ) { Text("Nanti", color = Color.White) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LainnyaScreen(
    state: AppState, onCustomer: () -> Unit, onLaporan: () -> Unit, onPengaturan: () -> Unit
) {
    val data = state.data
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar("Lainnya", data.settings.businessName)
            Column {
                MenuRow(
                    Icons.Filled.People, "Customer",
                    "${data.liveCustomers.size} customer, riwayat dan sisa tagihan", onCustomer
                )
                Spacer(Modifier.height(10.dp))
                if (data.settings.role == Role.OWNER) {
                    MenuRow(
                        Icons.Filled.BarChart, "Laporan keuangan",
                        "Pemasukan, sisa, ongkos, export Excel atau PDF", onLaporan
                    )
                    Spacer(Modifier.height(10.dp))
                }
                MenuRow(
                    Icons.Filled.Settings, "Pengaturan",
                    "Masuk sebagai ${data.settings.memberName.ifBlank { data.settings.role.label }} (${data.settings.role.label}), notifikasi, sinkron",
                    onPengaturan
                )
                Spacer(Modifier.height(96.dp))
            }
        }
    }
}

@Composable
fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String, subtitle: String, onClick: () -> Unit
) {
    LedgerCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Palette.GreenSoft),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = Palette.Green) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = Palette.Muted)
        }
    }
}

@Composable
fun Onboarding(state: AppState) {
    val scope = rememberCoroutineScope()
    var businessName by remember { mutableStateOf("") }
    var memberName by remember { mutableStateOf("") }
    var roleIndex by remember { mutableStateOf(0) } // 0 owner, 1 karyawan
    var mode by remember { mutableStateOf(0) } // 0 baru, 1 gabung, 2 offline
    var joinText by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize().background(Palette.Paper)) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Spacer(Modifier.height(48.dp))
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Green),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                }
                Spacer(Modifier.height(20.dp))
                Text("SewaTrack", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Catat inventory, jadwal, customer, dan uang persewaan dalam satu tempat. Stok sisa per tanggal dihitung otomatis, reminder antar dan kembali tidak kelewat.",
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Muted
                )
                Spacer(Modifier.height(28.dp))
                Column {
                    TextFieldS("Nama usaha kamu", businessName, { businessName = it }, helper = "Bisa diganti kapan saja di Pengaturan")
                    Spacer(Modifier.height(14.dp))
                    TextFieldS(
                        "Nama kamu", memberName, { memberName = it },
                        helper = "Tampil di Pengaturan sebagai akun yang masuk di HP ini"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("Peran kamu", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    ChoiceChips(listOf("Owner", "Karyawan"), roleIndex) { roleIndex = it }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (roleIndex == 0)
                            "Owner bisa semua: laporan keuangan, harga barang, hapus data, backup, dan pengaturan usaha."
                        else
                            "Karyawan bisa catat sewa, pembayaran, tambah hari, dan pengembalian. Laporan keuangan dan pengaturan usaha terkunci.",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                    )
                    Spacer(Modifier.height(20.dp))
                    Text("HP ini sebagai apa?", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    ChoiceChips(listOf("Usaha baru", "Gabung HP lain", "Offline dulu"), mode) { mode = it }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when (mode) {
                            0 -> "Dibuatkan kode usaha. HP karyawan atau keluarga bisa gabung dengan kode itu dan datanya sinkron."
                            1 -> "Tempel kode gabung dari HP utama, data usaha langsung turun ke HP ini."
                            else -> "Data hanya di HP ini. Kode usaha bisa dibuat belakangan di Pengaturan."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                    )
                    if (mode == 1) {
                        Spacer(Modifier.height(14.dp))
                        TextFieldS("Kode gabung dari HP utama", joinText, { joinText = it }, helper = "Kode undangan 8 karakter dari Owner, atau format lama KODE:KUNCI")
                    }
                    if (roleIndex == 0 && mode == 1) {
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(
                            "PIN owner", pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                            keyboard = KeyboardType.NumberPassword,
                            helper = "Wajib untuk masuk sebagai Owner di usaha yang sudah ada. Tanpa PIN yang benar, HP ini masuk sebagai Karyawan."
                        )
                    }
                    if (roleIndex == 0 && mode != 1) {
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(
                            "Buat PIN owner", pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                            keyboard = KeyboardType.NumberPassword,
                            helper = "Minimal 4 angka. Dipakai untuk masuk sebagai Owner dari HP karyawan."
                        )
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(
                            "Ulangi PIN owner", pinConfirm,
                            { pinConfirm = it.filter { c -> c.isDigit() }.take(8) },
                            keyboard = KeyboardType.NumberPassword
                        )
                    }
                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(error, color = Palette.Red, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(24.dp))
                    PrimaryButton(
                        if (busy) "Menyiapkan..." else "Mulai pakai SewaTrack",
                        enabled = !busy && businessName.isNotBlank() && memberName.isNotBlank() &&
                            (mode != 1 || joinText.isNotBlank()) &&
                            (roleIndex != 0 || mode == 1 || (pin.length >= 4 && pin == pinConfirm))
                    ) {
                        busy = true
                        error = ""
                        scope.launch {
                            try {
                                when (mode) {
                                    0 -> {
                                        val (code, key) = withContext(Dispatchers.IO) {
                                            Sync.createWorkspace(businessName.trim())
                                        }
                                        state.update { d ->
                                            d.copy(
                                                settings = d.settings.copy(
                                                    businessName = businessName.trim(),
                                                    memberName = memberName.trim(),
                                                    role = if (roleIndex == 0) Role.OWNER else Role.EMPLOYEE,
                                                    ownerPinHash = if (roleIndex == 0) hashPin(pin) else "",
                                                    workspaceCode = code, syncKey = key,
                                                    updatedAt = nowMs()
                                                )
                                            )
                                        }
                                        state.ensureMember()
                                        withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                    }
                                    1 -> {
                                        val parts = joinText.trim().split(":", limit = 2)
                                        val joined = withContext(Dispatchers.IO) {
                                            if (parts.size == 2) {
                                                Triple(
                                                    parts[0].trim().uppercase(), parts[1].trim(),
                                                    Sync.join(parts[0], parts[1])
                                                )
                                            } else {
                                                Sync.joinInvite(parts[0])
                                            }
                                        }
                                        val name = joined.third
                                        state.update { d ->
                                            d.copy(
                                                settings = d.settings.copy(
                                                    businessName = name.ifBlank { businessName.trim() },
                                                    memberName = memberName.trim(),
                                                    role = Role.EMPLOYEE,
                                                    workspaceCode = joined.first,
                                                    syncKey = joined.second
                                                )
                                            )
                                        }
                                        withContext(Dispatchers.IO) { Sync.syncNow(state) }
                                        if (roleIndex == 0) {
                                            val stored = state.data.settings.ownerPinHash
                                            if (stored.isNotBlank() && verifyPin(pin, stored)) {
                                                state.update { d ->
                                                    d.copy(settings = d.settings.copy(
                                                        role = Role.OWNER, ownerUnlockedAt = nowMs()
                                                    ))
                                                }
                                            }
                                        }
                                        state.ensureMember()
                                    }
                                    else -> state.update { d ->
                                        d.copy(
                                            settings = d.settings.copy(
                                                businessName = businessName.trim(),
                                                memberName = memberName.trim(),
                                                    role = if (roleIndex == 0) Role.OWNER else Role.EMPLOYEE,
                                                ownerPinHash = if (roleIndex == 0) hashPin(pin) else "",
                                                updatedAt = nowMs()
                                            )
                                        )
                                    }
                                }
                            } catch (e: Exception) {
                                error = "Gagal: ${e.message}. Cek internet, atau pilih Offline dulu."
                            } finally {
                                busy = false
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Gold))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Harga per hari, DP dan jaminan KTP/SIM/KTM/deposit, tambah hari, export Excel/PDF.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}
