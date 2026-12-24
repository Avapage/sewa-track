package com.avapage.sewatrack

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
    data object Aktivitas : Route
    data object NewRental : Route
    data object NewItem : Route
    data object NewCustomer : Route
    data class RentalDetail(val id: String) : Route
    data class EditRental(val id: String) : Route
    data class EditItem(val id: String) : Route
    data class EditCustomer(val id: String) : Route
}

class MainActivity : ComponentActivity() {
    private var appState: AppState? = null

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        appState?.let { handleAuthIntent(intent, it) }
    }

    private fun handleAuthIntent(intent: android.content.Intent?, state: AppState) {
        val data = intent?.data ?: return
        if (data.scheme != "sewatrack" || data.host != "auth-callback") return
        // Only accept auth callbacks for a flow this phone started. A random
        // app or page must not hand this workspace to another account.
        val st = state.data.settings
        if (st.pendingLegacyCode.isBlank() && st.pendingGoogleHandoff.isBlank() &&
            st.pendingPkceVerifier.isBlank()) return
        val code = data.getQueryParameter("code")
        if (!code.isNullOrBlank()) {
            state.supabaseCode = code
            return
        }
        // Implicit-flow tokens are refused: PKCE code exchange only.
    }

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
        appState = state
        handleAuthIntent(intent, state)
        Reminders.reschedule(applicationContext, state.data)
        SyncWorker.enqueue(applicationContext)
        enableEdgeToEdge()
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
    Route.Customer, Route.Laporan, Route.Pengaturan, Route.Aktivitas -> 6
    is Route.RentalDetail -> 7
    Route.NewRental, Route.NewItem, Route.NewCustomer,
    is Route.EditRental, is Route.EditItem, is Route.EditCustomer -> 8
}

@Composable
fun AppRoot(state: AppState) {
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<Route>(Route.HariIni) }
    var fabExpanded by remember { mutableStateOf(true) }
    val fabScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): androidx.compose.ui.geometry.Offset {
                if (available.y < -8f) fabExpanded = false
                if (available.y > 8f) fabExpanded = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    Lang.current = state.data.settings.language
    AppTime.zoneId = state.data.settings.timeZoneId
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

    // Poll for the Google token handed off through the bridge page, in case
    // the browser strips the deep link fragment.
    LaunchedEffect(state.googleHandoff) {
        val handoff = state.googleHandoff.ifBlank {
            state.data.settings.pendingGoogleHandoff
        }
        if (handoff.isBlank()) return@LaunchedEffect
        repeat(100) {
            kotlinx.coroutines.delay(3000)
            val token = try {
                withContext(Dispatchers.IO) { Supabase.fetchHandoff(handoff) }
            } catch (e: Exception) {
                ""
            }
            if (token.isNotBlank()) {
                state.googleHandoff = ""
                state.update { d ->
                    d.copy(settings = d.settings.copy(pendingGoogleHandoff = ""))
                }
                state.supabaseToken = token
                return@LaunchedEffect
            }
        }
        state.googleHandoff = ""
        state.update { d ->
            d.copy(settings = d.settings.copy(pendingGoogleHandoff = ""))
        }
        if (state.linkMessage.isBlank()) {
            state.linkMessage = Lang.t("Hubungkan Google belum menerima token. Coba lagi.", "Connecting Google did not receive a token. Please try again.")
        }
    }


    // PKCE callback: exchange the code from the deep link for a session.
    LaunchedEffect(state.supabaseCode) {
        val code = state.supabaseCode
        if (code.isBlank()) return@LaunchedEffect
        val verifier = state.data.settings.pendingPkceVerifier
        state.linkMessage = Lang.t("Kode Google diterima, menukar sesi...", "Google code received, exchanging session...")
        try {
            val session = withContext(Dispatchers.IO) {
                Supabase.exchangePkceCode(code, verifier)
            }
            val settings = state.data.settings
            when {
                settings.businessName.isNotBlank() &&
                    settings.workspaceCode.isNotBlank() -> {
                    withContext(Dispatchers.IO) {
                        Supabase.saveWorkspace(
                            session, settings.workspaceCode,
                            settings.syncKey, settings.businessName
                        )
                    }
                    state.update { d ->
                        d.copy(settings = d.settings.copy(
                            accountEmail = session.email
                                .ifBlank { d.settings.accountEmail },
                            googleConnected = true, pendingPkceVerifier = ""
                        ))
                    }
                    state.linkMessage = Lang.t("Google terhubung ke ${session.email}.", "Google connected to ${session.email}.")
                }
                session.code.isNotBlank() && session.syncKey.isNotBlank() -> {
                    state.supabaseToken = session.accessToken
                }
                settings.pendingLegacyCode.isNotBlank() -> {
                    withContext(Dispatchers.IO) {
                        Supabase.saveWorkspace(
                            session, settings.pendingLegacyCode,
                            settings.pendingLegacyKey, settings.pendingLegacyBusiness
                        )
                    }
                    state.supabaseToken = session.accessToken
                }
                else -> {
                    state.linkMessage = Lang.t(
                        "Akun Google ${session.email} belum terhubung ke usaha.",
                        "The Google account ${session.email} is not connected to a business yet."
                    )
                }
            }
        } catch (e: Exception) {
            state.linkMessage = Lang.t("Tukar kode Google gagal: ${e.message}", "Google code exchange failed: ${e.message}")
        } finally {
            state.supabaseCode = ""
        }
    }


    if (needsSetup) {
        Onboarding(state)
        return
    }

    // Google linking from Settings returns through the same deep link.
    LaunchedEffect(state.supabaseToken) {
        val token = state.supabaseToken
        if (token.isBlank() || !Supabase.configured) return@LaunchedEffect
        if (state.data.settings.businessName.isBlank()) return@LaunchedEffect
        try {
            val session = withContext(Dispatchers.IO) { Supabase.me(token) }
            val settings = state.data.settings
            if (settings.workspaceCode.isNotBlank() && settings.syncKey.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    Supabase.saveWorkspace(
                        session, settings.workspaceCode, settings.syncKey, settings.businessName
                    )
                }
            }
            state.update { d ->
                d.copy(settings = d.settings.copy(
                    accountEmail = session.email.ifBlank { d.settings.accountEmail },
                    googleConnected = true
                ))
            }
            state.linkMessage = Lang.t("Google terhubung ke ${session.email}.", "Google connected to ${session.email}.")
        } catch (e: Exception) {
            state.linkMessage = Lang.t("Hubungkan Google gagal: ${e.message}. Coba lagi.", "Connecting Google failed: ${e.message}. Please try again.")
        } finally {
            state.supabaseToken = ""
        }
    }

    val ownMember = state.data.members.firstOrNull { it.id == state.data.settings.memberId }
    if (ownMember != null && !ownMember.active && !ownMember.deleted) {
        Box(Modifier.fillMaxSize().background(Palette.Paper).padding(24.dp)) {
            Column {
                Spacer(Modifier.height(64.dp))
                Text(Lang.t("Akses dinonaktifkan", "Access deactivated"), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text(
                    Lang.t(
                        "Owner menonaktifkan akun ${ownMember.name} di struktur perusahaan. " +
                            "Hubungi owner untuk mengaktifkan lagi. Aplikasi tetap memeriksa status ini lewat sinkron.",
                        "The owner deactivated the account ${ownMember.name} in the company structure. " +
                            "Contact the owner to reactivate it. The app keeps checking this status through sync."
                    ),
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Muted
                )
            }
        }
        return
    }

    Lang.current = state.data.settings.language
    AppTime.zoneId = state.data.settings.timeZoneId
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
                    route != Route.Lainnya && route != Route.Laporan &&
                    route != Route.Pengaturan &&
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
                        AnimatedVisibility(visible = fabExpanded) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                            when (route) {
                                Route.Barang -> Lang.t("Barang", "Item")
                                Route.Customer -> Lang.t("Customer", "Customer")
                                else -> Lang.t("Sewa", "Rental")
                            },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (showChrome) {
                val items = listOf(
                    Triple(Route.HariIni, Icons.Filled.Home, Lang.t("Hari Ini", "Today")),
                    Triple(Route.Jadwal, Icons.Filled.CalendarMonth, Lang.t("Jadwal", "Schedule")),
                    Triple(Route.Sewa, Icons.Filled.ReceiptLong, Lang.t("Sewa", "Rentals")),
                    Triple(Route.Pengeluaran, Icons.Filled.BarChart, Lang.t("Keluar", "Expenses")),
                    Triple(Route.Barang, Icons.Filled.Inventory2, Lang.t("Barang", "Inventory")),
                    Triple(Route.Lainnya, Icons.Filled.MoreHoriz, Lang.t("Lainnya", "More"))
                )
                val telatCount = state.data.liveRentals.count { it.isOverdue() }
                val todayCount = state.data.liveRentals.count {
                    (it.status == RentalStatus.BOOKING && it.startDay == today().toEpochDay()) ||
                        (it.status == RentalStatus.KELUAR && it.endDay == today().toEpochDay())
                }
                val selectedIndex = items.indexOfFirst { (target, _, _) ->
                    route == target ||
                        (target == Route.Lainnya && route in listOf(Route.Customer, Route.Laporan, Route.Pengaturan, Route.Aktivitas))
                }.coerceAtLeast(0)
                Surface(color = Palette.Card, tonalElevation = 0.dp) {
                  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        Modifier.widthIn(max = 720.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        val segW = maxWidth / items.size
                        val pillX by androidx.compose.animation.core.animateDpAsState(
                            segW * selectedIndex,
                            androidx.compose.animation.core.spring(
                                dampingRatio = 0.85f,
                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                            ),
                            label = "tabPill"
                        )
                        Box(
                            Modifier.offset(x = pillX + segW * 0.14f).width(segW * 0.72f).height(34.dp)
                                .clip(RoundedCornerShape(50)).background(Palette.GreenSoft)
                        )
                        Row(Modifier.fillMaxWidth()) {
                            items.forEach { (target, icon, label) ->
                                val badge = when (target) {
                                    Route.Sewa -> telatCount
                                    Route.HariIni -> todayCount
                                    else -> 0
                                }
                                val selected = items[selectedIndex].first == target
                                val tint by androidx.compose.animation.animateColorAsState(
                                    if (selected) Palette.Green else Palette.Muted, label = "tabTint"
                                )
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { route = target }.padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
                                        if (badge > 0) {
                                            BadgedBox(badge = {
                                                Badge(
                                                    containerColor = if (target == Route.Sewa) Palette.Red else Palette.Gold,
                                                    contentColor = Color.White
                                                ) { Text(badge.toString()) }
                                            }) { Icon(icon, contentDescription = label, tint = tint) }
                                        } else {
                                            Icon(icon, contentDescription = label, tint = tint)
                                        }
                                    }
                                    Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
                                }
                            }
                        }
                    }
                  }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).background(Palette.Paper).nestedScroll(fabScroll), contentAlignment = Alignment.TopCenter) {
         Box(Modifier.widthIn(max = 900.dp).fillMaxSize()) {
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
                    onPengaturan = { route = Route.Pengaturan },
                    onAktivitas = { route = Route.Aktivitas }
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
                Route.Aktivitas -> AktivitasScreen(state)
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
                            Lang.t("Update SewaTrack ${update.versionName} tersedia", "SewaTrack ${update.versionName} update available"),
                            style = MaterialTheme.typography.titleMedium, color = Color.White
                        )
                        Text(
                            update.notes.ifBlank { Lang.t("Install langsung di atas versi ini, data tetap aman, tidak perlu uninstall.", "Installs over this version. Your data stays safe, no need to uninstall.") },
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
                                            updateError = Lang.t("Update gagal dibuka. Coba lagi, atau install APK terbaru secara manual sekali ini.", "The update could not be opened. Try again, or install the latest APK manually this once.")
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
                                    if (downloadProgress == null) Lang.t("Update sekarang", "Update now")
                                    else Lang.t("Mengunduh ${downloadProgress}%", "Downloading ${downloadProgress}%"),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            androidx.compose.material3.TextButton(
                                onClick = { updateDismissed = true }
                            ) { Text(Lang.t("Nanti", "Later"), color = Color.White) }
                        }
                    }
                }
            }
         }
        }
    }
}

@Composable
fun AktivitasScreen(state: AppState) {
    val data = state.data
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)
    ) {
        item {
            TopBar(Lang.t("Log aktivitas", "Activity log"), Lang.t("Perubahan tercatat di HP ini, terbaru dulu", "Changes recorded on this phone, newest first"))
            if (data.activity.isEmpty()) {
                EmptyState(
                    Lang.t("Belum ada catatan", "No entries yet"),
                    Lang.t("Buat atau ubah sewa, pengeluaran, dan barang. Setiap perubahan tercatat di sini dengan siapa dan kapan.", "Create or edit rentals, expenses, and items. Every change is recorded here with who made it and when.")
                )
            }
        }
        items(data.activity, key = { it.id }) { entry ->
            LedgerCard(modifier = Modifier.animateItem()) {
                Column {
                    Text(entry.text, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${entry.actor} · ${fmtTimestamp(entry.at)}",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun LainnyaScreen(
    state: AppState, onCustomer: () -> Unit, onLaporan: () -> Unit, onPengaturan: () -> Unit,
    onAktivitas: () -> Unit = {}
) {
    val data = state.data
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TopBar(Lang.t("Lainnya", "More"), data.settings.businessName)
            Column {
                MenuRow(
                    Icons.Filled.People, Lang.t("Customer", "Customers"),
                    Lang.t("${data.liveCustomers.size} customer, riwayat dan sisa tagihan", "${data.liveCustomers.size} customers, history and outstanding balances"), onCustomer
                )
                Spacer(Modifier.height(10.dp))
                if (data.settings.role == Role.OWNER) {
                    MenuRow(
                        Icons.Filled.BarChart, Lang.t("Laporan keuangan", "Financial reports"),
                        Lang.t("Pemasukan, sisa, ongkos, export Excel atau PDF", "Income, balances, delivery fees, Excel or PDF export"), onLaporan
                    )
                    Spacer(Modifier.height(10.dp))
                }
                if (data.settings.role == Role.OWNER) {
                    MenuRow(
                        Icons.Filled.BarChart, Lang.t("Log aktivitas", "Activity log"),
                        Lang.t("${data.activity.size} catatan perubahan di HP ini", "${data.activity.size} change records on this phone"), onAktivitas
                    )
                    Spacer(Modifier.height(10.dp))
                }
                MenuRow(
                    Icons.Filled.Settings, Lang.t("Pengaturan", "Settings"),
                    Lang.t("${data.settings.role.label} · Notifikasi · Sinkron", "${data.settings.role.label} · Notifications · Sync"),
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
    val context = LocalContext.current
    var legacyAccount by remember {
        mutableStateOf(
            state.data.settings.pendingLegacyCode.takeIf { it.isNotBlank() }?.let {
                Sync.Account(
                    it, state.data.settings.pendingLegacyKey,
                    state.data.settings.pendingLegacyBusiness
                )
            }
        )
    }

    var screen by remember { mutableStateOf(0) }
    var businessName by remember { mutableStateOf("") }
    var memberName by remember { mutableStateOf(state.data.settings.pendingMemberName) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var inviteText by remember { mutableStateOf("") }
    var recoveryText by remember { mutableStateOf("") }
    var shownRecovery by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    var pendingAccount by remember { mutableStateOf<Sync.Account?>(null) }
    var pendingRole by remember { mutableStateOf(Role.OWNER) }
    var pendingEmail by remember { mutableStateOf("") }

    fun finish(
        account: Sync.Account?, role: Role, accountEmail: String = "",
        recovery: String = "", google: Boolean = false, emailAccount: Boolean = false
    ) {
        if (recovery.isNotBlank()) {
            // Show the recovery code before entering the app, otherwise the
            // onboarding screen would disappear as soon as data is saved.
            pendingAccount = account
            pendingRole = role
            pendingEmail = accountEmail
            shownRecovery = recovery
            busy = false
            return
        }
        state.update { d ->
            d.copy(
                settings = d.settings.copy(
                    businessName = (account?.businessName ?: businessName).trim()
                        .ifBlank { businessName.trim() },
                    memberName = memberName.trim(),
                    accountEmail = accountEmail.trim().lowercase(),
                    googleConnected = google || d.settings.googleConnected,
                    emailConnected = emailAccount || d.settings.emailConnected,
                    role = role,
                    ownerPinHash = if (role == Role.OWNER && pin.length >= 6) hashPin(pin)
                    else d.settings.ownerPinHash,
                    workspaceCode = account?.code ?: "",
                    syncKey = account?.syncKey ?: "",
                    pendingLegacyCode = "", pendingLegacyKey = "",
                    pendingLegacyBusiness = "", pendingMemberName = "",
                    // Only a freshly set owner PIN is a shared-settings
                    // change; joining must never overwrite other phones.
                    updatedAt = if (role == Role.OWNER && pin.length >= 6) nowMs()
                    else d.settings.updatedAt
                )
            )
        }
        state.ensureMember()
        scope.launch {
            try {
                if (account != null) withContext(Dispatchers.IO) { Sync.syncNow(state) }
            } catch (e: Exception) {
                // Data lokal tetap jalan, sinkron menyusul otomatis.
            } finally {
                busy = false
            }
        }
    }

    // Returning from Google sign-in through the deep link.
    LaunchedEffect(state.supabaseToken) {
        val token = state.supabaseToken
        if (token.isBlank() || !Supabase.configured) return@LaunchedEffect
        busy = true
        try {
            val session = withContext(Dispatchers.IO) { Supabase.me(token) }
            when {
                session.code.isNotBlank() && session.syncKey.isNotBlank() -> {
                    finish(
                        Sync.Account(session.code, session.syncKey, session.businessName),
                        Role.OWNER, session.email, google = true
                    )
                }
                legacyAccount != null ||
                    state.data.settings.pendingLegacyCode.isNotBlank() -> {
                    val legacy = legacyAccount ?: Sync.Account(
                        state.data.settings.pendingLegacyCode,
                        state.data.settings.pendingLegacyKey,
                        state.data.settings.pendingLegacyBusiness
                    )
                    if (memberName.isBlank()) {
                        memberName = state.data.settings.pendingMemberName.ifBlank { "Owner" }
                    }
                    withContext(Dispatchers.IO) {
                        Supabase.saveWorkspace(session, legacy.code, legacy.syncKey, legacy.businessName)
                    }
                    finish(legacy, Role.OWNER, session.email, google = true)
                }
                else -> {
                    error = Lang.t(
                        "Akun Google ${session.email} belum terhubung ke usaha. " +
                            "Pilih Owner lama untuk memasukkan kode usaha lama, atau Sign up untuk usaha baru.",
                        "The Google account ${session.email} is not connected to a business yet. " +
                            "Choose Existing owner to enter your old business code, or Sign up for a new business."
                    )
                    screen = 6
                    busy = false
                }
            }
        } catch (e: Exception) {
            error = e.message ?: Lang.t("Sign in Google gagal.", "Google sign-in failed.")
            busy = false
        } finally {
            state.supabaseToken = ""
        }
    }
    // 0 pilih, 1 sign in, 2 sign up, 3 guest, 4 karyawan undangan, 5 lupa password


    fun googleNative() {
        if (memberName.isBlank()) memberName = "Owner"
        busy = true
        error = ""
        state.scope.launch {
            try {
                val (idToken, nonce) = GoogleSignIn.idToken(context)
                val session = withContext(Dispatchers.IO) {
                    Supabase.signInWithGoogleIdToken(idToken, nonce)
                }
                when {
                    session.code.isNotBlank() && session.syncKey.isNotBlank() -> {
                        finish(
                            Sync.Account(session.code, session.syncKey, session.businessName),
                            Role.OWNER, session.email, google = true
                        )
                    }
                    legacyAccount != null ||
                        state.data.settings.pendingLegacyCode.isNotBlank() -> {
                        val legacy = legacyAccount ?: Sync.Account(
                            state.data.settings.pendingLegacyCode,
                            state.data.settings.pendingLegacyKey,
                            state.data.settings.pendingLegacyBusiness
                        )
                        withContext(Dispatchers.IO) {
                            Supabase.saveWorkspace(
                                session, legacy.code, legacy.syncKey, legacy.businessName
                            )
                        }
                        finish(legacy, Role.OWNER, session.email, google = true)
                    }
                    else -> {
                        error = Lang.t(
                            "Akun Google ${session.email} belum terhubung ke usaha. " +
                                "Pilih Owner lama untuk memasukkan kode usaha lama, atau Sign up untuk usaha baru.",
                            "The Google account ${session.email} is not connected to a business yet. " +
                                "Choose Existing owner to enter your old business code, or Sign up for a new business."
                        )
                        screen = 6
                        busy = false
                    }
                }
            } catch (e: Exception) {
                error = Lang.t("Sign in Google gagal: ${e.message}", "Google sign-in failed: ${e.message}")
                busy = false
            }
        }
    }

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
                    Lang.t("Catat inventory, jadwal, customer, pengeluaran, dan uang persewaan dalam satu tempat.", "Track inventory, schedules, customers, expenses, and rental money in one place."),
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Muted
                )
                Spacer(Modifier.height(28.dp))

                if (shownRecovery.isNotBlank()) {
                    LedgerCard {
                        Column {
                            Text(Lang.t("Simpan kode pemulihan ini", "Save this recovery code"), style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                Lang.t(
                                    "Kode ini satu satunya cara masuk lagi kalau password lupa. " +
                                        "Screenshot atau catat di tempat aman, kode hanya ditampilkan sekali.",
                                    "This code is the only way back in if you forget your password. " +
                                        "Screenshot it or write it down somewhere safe. It is shown only once."
                                ),
                                style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(shownRecovery, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(20.dp))
                            PrimaryButton(Lang.t("Sudah saya simpan, masuk", "I have saved it, continue")) {
                                val account = pendingAccount
                                shownRecovery = ""
                                finish(account, pendingRole, pendingEmail)
                            }
                        }
                    }
                    Spacer(Modifier.height(96.dp))
                    return@item
                }

                when (screen) {
                    0 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("id" to "Indonesia", "en" to "English").forEach { (code, label) ->
                                val active = state.data.settings.language == code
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
                        Spacer(Modifier.height(16.dp))
                        if (Supabase.configured) {
                            PrimaryButton("Sign in with Google", enabled = !busy) {
                                if (memberName.isBlank()) memberName = "Owner"
                                state.update { d ->
                                    d.copy(settings = d.settings.copy(
                                        pendingMemberName = memberName.trim()
                                    ))
                                }
                                googleNative()
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        PrimaryButton("Sign in", enabled = !busy) { screen = 1; error = "" }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Sign up, buat akun usaha baru", "Sign up, create a new business account")) { screen = 2; error = "" }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Continue as guest, tanpa akun", "Continue as guest, no account")) { screen = 3; error = "" }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Saya karyawan, punya kode undangan", "I am an employee with an invite code")) { screen = 4; error = "" }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Owner lama, punya kode usaha lama", "Existing owner with an old business code")) { screen = 6; error = "" }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            Lang.t(
                                "Sign in cukup email dan password, tidak perlu kode panjang. " +
                                    "Guest datanya hanya di HP ini dan bisa dibuatkan akun belakangan.",
                                "Sign in with just your email and password, no long code needed. " +
                                    "Guest data stays on this phone and can get an account later."
                            ),
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            Lang.t(
                                "Dengan melanjutkan, kamu menyetujui Syarat Penggunaan dan " +
                                    "Kebijakan Privasi SewaTrack (tautan di Pengaturan, bagian Legal).",
                                "By continuing, you agree to the SewaTrack Terms of Use and " +
                                    "Privacy Policy (links in Settings, under Legal)."
                            ),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted
                        )
                    }
                    1 -> {
                        Text("Sign in", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(16.dp))
                        TextFieldS(Lang.t("Nama kamu", "Your name"), memberName, { memberName = it },
                            helper = Lang.t("Nama yang tampil di struktur perusahaan", "The name shown in the company structure"))
                        Spacer(Modifier.height(14.dp))
                        TextFieldS("Email", email, { email = it }, keyboard = KeyboardType.Email)
                        Spacer(Modifier.height(14.dp))
                        TextFieldS("Password", password, { password = it },
                            keyboard = KeyboardType.Password)
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            if (busy) Lang.t("Masuk...", "Signing in...") else "Sign in",
                            enabled = !busy && memberName.isNotBlank() &&
                                email.isNotBlank() && password.isNotBlank()
                        ) {
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val session = withContext(Dispatchers.IO) {
                                        Supabase.signIn(email.trim(), password)
                                    }
                                    if (session.code.isBlank() || session.syncKey.isBlank()) {
                                        error = Lang.t(
                                            "Akun ini belum terhubung ke usaha. " +
                                                "Pilih Owner lama untuk memasukkan kode usaha lama sekali, lalu hubungkan.",
                                            "This account is not connected to a business yet. " +
                                                "Choose Existing owner to enter your old business code once, then connect it."
                                        )
                                        busy = false
                                    } else {
                                        finish(
                                            Sync.Account(session.code, session.syncKey, session.businessName),
                                            Role.OWNER, session.email.ifBlank { email },
                                            emailAccount = true
                                        )
                                    }
                                } catch (e: Exception) {
                                    error = e.message ?: Lang.t("Sign in gagal.", "Sign in failed.")
                                    busy = false
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Lupa password, pakai kode pemulihan", "Forgot password, use a recovery code")) { screen = 5; error = "" }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Kembali", "Back")) { screen = 0; error = "" }
                    }
                    2 -> {
                        Text("Sign up", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(16.dp))
                        TextFieldS(Lang.t("Nama usaha", "Business name"), businessName, { businessName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(Lang.t("Nama kamu (Owner)", "Your name (Owner)"), memberName, { memberName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS("Email", email, { email = it }, keyboard = KeyboardType.Email)
                        Spacer(Modifier.height(14.dp))
                        TextFieldS("Password", password, { password = it },
                            keyboard = KeyboardType.Password, helper = Lang.t("Minimal 8 karakter", "At least 8 characters"))
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(
                            Lang.t("PIN owner", "Owner PIN"), pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                            keyboard = KeyboardType.NumberPassword,
                            helper = Lang.t("Minimal 6 angka, untuk masuk Owner dari HP karyawan", "At least 6 digits, to sign in as Owner from an employee phone")
                        )
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            if (busy) Lang.t("Membuat akun...", "Creating account...") else Lang.t("Sign up dan buat usaha", "Sign up and create business"),
                            enabled = !busy && businessName.isNotBlank() && memberName.isNotBlank() &&
                                email.isNotBlank() && password.length >= 8 && pin.length >= 6
                        ) {
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val account = withContext(Dispatchers.IO) {
                                        val session = Supabase.signUp(email.trim(), password)
                                        if (session.accessToken.isBlank()) {
                                            throw IllegalStateException(
                                                Lang.t("Akun dibuat, cek email untuk konfirmasi lalu Sign in.", "Account created. Check your email to confirm, then sign in.")
                                            )
                                        }
                                        val (code, key) = Sync.createWorkspace(businessName.trim())
                                        Supabase.saveWorkspace(session, code, key, businessName.trim())
                                        Sync.Account(code, key, businessName.trim())
                                    }
                                    finish(account, Role.OWNER, email, emailAccount = true)
                                } catch (e: Exception) {
                                    error = e.message ?: Lang.t("Sign up gagal.", "Sign up failed.")
                                    busy = false
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Kembali", "Back")) { screen = 0; error = "" }
                    }
                    3 -> {
                        Text("Continue as guest", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            Lang.t(
                                "Tanpa akun, data hanya tersimpan di HP ini. Nanti bisa dibuatkan " +
                                    "akun email di Pengaturan supaya bisa sign in dari HP lain.",
                                "Without an account, data is stored only on this phone. You can create " +
                                    "an email account later in Settings to sign in from another phone."
                            ),
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                        )
                        Spacer(Modifier.height(16.dp))
                        TextFieldS(Lang.t("Nama usaha", "Business name"), businessName, { businessName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(Lang.t("Nama kamu", "Your name"), memberName, { memberName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(
                            Lang.t("PIN owner", "Owner PIN"), pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                            keyboard = KeyboardType.NumberPassword,
                            helper = Lang.t("Minimal 6 angka", "At least 6 digits")
                        )
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            Lang.t("Mulai sebagai guest", "Start as guest"),
                            enabled = !busy && businessName.isNotBlank() &&
                                memberName.isNotBlank() && pin.length >= 6
                        ) {
                            finish(null, Role.OWNER)
                        }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Kembali", "Back")) { screen = 0; error = "" }
                    }
                    4 -> {
                        Text(Lang.t("Masuk sebagai karyawan", "Join as an employee"), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            Lang.t("Minta kode undangan 8 karakter ke Owner, kode berlaku 24 jam dan sekali pakai.", "Ask the owner for an 8-character invite code. It is valid for 24 hours and can be used once."),
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                        )
                        Spacer(Modifier.height(16.dp))
                        TextFieldS(Lang.t("Nama kamu", "Your name"), memberName, { memberName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(Lang.t("Kode undangan", "Invite code"), inviteText, { inviteText = it })
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            if (busy) Lang.t("Menghubungkan...", "Connecting...") else Lang.t("Gabung sebagai karyawan", "Join as an employee"),
                            enabled = !busy && memberName.isNotBlank() && inviteText.isNotBlank()
                        ) {
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val joined = withContext(Dispatchers.IO) {
                                        val parts = inviteText.trim().split(":", limit = 2)
                                        if (parts.size == 2) Sync.Account(
                                            parts[0].trim().uppercase(), parts[1].trim(),
                                            Sync.join(parts[0], parts[1])
                                        ) else {
                                            val t = Sync.joinInvite(parts[0])
                                            Sync.Account(t.first, t.second, t.third)
                                        }
                                    }
                                    finish(joined, Role.EMPLOYEE)
                                } catch (e: Exception) {
                                    error = e.message ?: Lang.t("Kode undangan tidak berlaku.", "The invite code is not valid.")
                                    busy = false
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Kembali", "Back")) { screen = 0; error = "" }
                    }
                    6 -> {
                        Text(Lang.t("Owner lama", "Existing owner"), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            Lang.t(
                                "Masukkan kode usaha lama sekali saja. Sesudah terhubung ke akun Google " +
                                    "atau email, login berikutnya tidak perlu kode ini lagi dan data lama tetap sinkron.",
                                "Enter your old business code just once. After connecting a Google " +
                                    "or email account, future sign-ins will not need this code and your old data keeps syncing."
                            ),
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Muted
                        )
                        Spacer(Modifier.height(16.dp))
                        TextFieldS(Lang.t("Nama kamu", "Your name"), memberName, { memberName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(Lang.t("Kode usaha lama", "Old business code"), inviteText, { inviteText = it },
                            helper = Lang.t("Format lama KODE:KUNCI", "Old format CODE:KEY"))
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            if (busy) Lang.t("Memeriksa kode...", "Checking code...") else Lang.t("Periksa kode lama", "Check old code"),
                            enabled = !busy && memberName.isNotBlank() && inviteText.contains(":")
                        ) {
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val parts = inviteText.trim().split(":", limit = 2)
                                    var effectiveKey = parts[1].trim()
                                    val name = withContext(Dispatchers.IO) {
                                        if (parts[1].trim().length == 16) {
                                            val token = Sync.redeemRecovery(parts[0], parts[1])
                                            if (token.isBlank()) throw IllegalStateException("Kode pemulihan tidak berlaku.")
                                            effectiveKey = token
                                            state.update { d ->
                                                d.copy(settings = d.settings.copy(deviceToken = token))
                                            }
                                            Sync.join(parts[0], token)
                                        } else Sync.join(parts[0], parts[1])
                                    }
                                    legacyAccount = Sync.Account(
                                        parts[0].trim().uppercase(), effectiveKey, name
                                    )
                                    // Persist before leaving for Google sign-in:
                                    // Android may recreate the activity on return.
                                    state.update { d ->
                                        d.copy(settings = d.settings.copy(
                                            pendingLegacyCode = parts[0].trim().uppercase(),
                                            pendingLegacyKey = effectiveKey,
                                            pendingLegacyBusiness = name,
                                            pendingMemberName = memberName.trim()
                                        ))
                                    }
                                    busy = false
                                } catch (e: Exception) {
                                    error = e.message ?: Lang.t("Kode lama tidak berlaku.", "The old code is not valid.")
                                    busy = false
                                }
                            }
                        }
                        if (legacyAccount != null) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                Lang.t(
                                    "Kode valid untuk usaha ${legacyAccount!!.businessName}. " +
                                        "Hubungkan ke akun supaya login berikutnya gampang:",
                                    "Valid code for the business ${legacyAccount!!.businessName}. " +
                                        "Connect it to an account so future sign-ins are easy:"
                                ),
                                style = MaterialTheme.typography.bodyMedium, color = Palette.Green
                            )
                            Spacer(Modifier.height(12.dp))
                            if (Supabase.configured) {
                                PrimaryButton(Lang.t("Hubungkan dan sign in with Google", "Connect and sign in with Google")) {
                                    googleNative()
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                            GhostButton(Lang.t("Lanjut tanpa akun, pakai kode lama", "Continue without an account, use the old code")) {
                                finish(legacyAccount, Role.OWNER)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Kembali", "Back")) { screen = 0; error = "" }
                    }
                    else -> {
                        Text(Lang.t("Pulihkan akun", "Recover account"), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(16.dp))
                        TextFieldS(Lang.t("Nama kamu", "Your name"), memberName, { memberName = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS("Email", email, { email = it }, keyboard = KeyboardType.Email)
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(Lang.t("Kode pemulihan", "Recovery code"), recoveryText, { recoveryText = it })
                        Spacer(Modifier.height(14.dp))
                        TextFieldS(Lang.t("Password baru", "New password"), password, { password = it },
                            keyboard = KeyboardType.Password, helper = Lang.t("Minimal 8 karakter", "At least 8 characters"))
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            if (busy) Lang.t("Memulihkan...", "Recovering...") else Lang.t("Pulihkan dan sign in", "Recover and sign in"),
                            enabled = !busy && memberName.isNotBlank() && email.isNotBlank() &&
                                recoveryText.isNotBlank() && password.length >= 8
                        ) {
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val account = withContext(Dispatchers.IO) {
                                        Sync.recover(email.trim(), recoveryText.trim(), password)
                                    }
                                    finish(account, Role.OWNER, email, account.recovery)
                                } catch (e: Exception) {
                                    error = e.message ?: Lang.t("Pemulihan gagal.", "Recovery failed.")
                                    busy = false
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        GhostButton(Lang.t("Kembali", "Back")) { screen = 1; error = "" }
                    }
                }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text(error, color = Palette.Red, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(96.dp))
            }
        }
    }
}
