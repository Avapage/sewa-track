package com.avapage.sewatrack

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Json {
    fun settingsToJson(s: Settings): JSONObject = JSONObject().apply {
        put("businessName", s.businessName)
        put("memberName", s.memberName)
        put("accountEmail", s.accountEmail)
        put("googleConnected", s.googleConnected)
        put("emailConnected", s.emailConnected)
        put("emailVerified", s.emailVerified)
        put("pendingLegacyCode", s.pendingLegacyCode)
        put("pendingLegacyKey", s.pendingLegacyKey)
        put("pendingLegacyBusiness", s.pendingLegacyBusiness)
        put("pendingMemberName", s.pendingMemberName)
        put("pendingGoogleHandoff", s.pendingGoogleHandoff)
        put("pendingPkceVerifier", s.pendingPkceVerifier)
        put("memberId", s.memberId)
        put("role", s.role.name)
        put("ownerPinHash", s.ownerPinHash)
        put("pinFailCount", s.pinFailCount)
        put("pinLockedUntil", s.pinLockedUntil)
        put("ownerUnlockedAt", s.ownerUnlockedAt)
        put("reminderHour", s.reminderHour)
                put("ongkosCompanyPercent", s.ongkosCompanyPercent)
        put("workspaceCode", s.workspaceCode)
        put("syncKey", s.syncKey); put("deviceToken", s.deviceToken)
        put("lastSyncAt", s.lastSyncAt); put("syncCursor", s.syncCursor)
        put("updatedAt", s.updatedAt); put("language", s.language); put("logoBase64", s.logoBase64)
        put("timeZoneId", s.timeZoneId); put("businessPhone", s.businessPhone)
        put("businessAddress", s.businessAddress); put("paymentInfo", s.paymentInfo)
    }

    fun settingsFromJson(o: JSONObject): Settings = Settings(
        businessName = o.optString("businessName"),
        memberName = o.optString("memberName"),
        accountEmail = o.optString("accountEmail"),
        googleConnected = o.optBoolean("googleConnected"),
        emailConnected = o.optBoolean("emailConnected"),
        emailVerified = o.optBoolean("emailVerified"),
        pendingLegacyCode = o.optString("pendingLegacyCode"),
        pendingLegacyKey = o.optString("pendingLegacyKey"),
        pendingLegacyBusiness = o.optString("pendingLegacyBusiness"),
        pendingMemberName = o.optString("pendingMemberName"),
        pendingGoogleHandoff = o.optString("pendingGoogleHandoff"),
        pendingPkceVerifier = o.optString("pendingPkceVerifier"),
        memberId = o.optString("memberId"),
        role = runCatching { Role.valueOf(o.optString("role", "EMPLOYEE")) }.getOrDefault(Role.EMPLOYEE),
        ownerPinHash = o.optString("ownerPinHash"),
        pinFailCount = o.optInt("pinFailCount"),
        pinLockedUntil = o.optLong("pinLockedUntil"),
        ownerUnlockedAt = o.optLong("ownerUnlockedAt"),
        reminderHour = o.optInt("reminderHour", 7),
        ongkosCompanyPercent = o.optInt("ongkosCompanyPercent", 50),
        workspaceCode = o.optString("workspaceCode"),
        syncKey = o.optString("syncKey"),
        deviceToken = o.optString("deviceToken"),
        lastSyncAt = o.optLong("lastSyncAt"),
            syncCursor = o.optLong("syncCursor"),
        updatedAt = o.optLong("updatedAt"),
        language = o.optString("language", "id"),
        logoBase64 = o.optString("logoBase64"),
        timeZoneId = o.optString("timeZoneId"),
        businessPhone = o.optString("businessPhone"),
        businessAddress = o.optString("businessAddress"),
        paymentInfo = o.optString("paymentInfo")
    )


    fun componentsToJson(list: List<ItemComponent>): JSONArray = JSONArray().apply {
        for (c in list) put(JSONObject().apply {
            put("itemId", c.itemId); put("itemName", c.itemName); put("qtyPerUnit", c.qtyPerUnit)
        })
    }

    fun componentsFromJson(o: JSONObject): List<ItemComponent> {
        val arr = o.optJSONArray("components") ?: return emptyList()
        val out = mutableListOf<ItemComponent>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            out.add(ItemComponent(c.optString("itemId"), c.optString("itemName"), c.optInt("qtyPerUnit", 1)))
        }
        return out
    }

    fun itemToJson(i: Item): JSONObject = JSONObject().apply {
        put("id", i.id); put("name", i.name); put("category", i.category)
        put("pricePerDay", i.pricePerDay); put("totalQty", i.totalQty)
        put("maintenanceQty", i.maintenanceQty); put("note", i.note)
        put("kind", i.kind.name); put("consumable", i.consumable); put("components", componentsToJson(i.components))
        put("updatedAt", i.updatedAt); put("deleted", i.deleted)
    }

    fun itemFromJson(o: JSONObject): Item = Item(
        id = o.optString("id", newId()), name = o.optString("name"),
        category = o.optString("category"), pricePerDay = o.optLong("pricePerDay"),
        totalQty = o.optInt("totalQty"), maintenanceQty = o.optInt("maintenanceQty"),
        note = o.optString("note"),
        kind = runCatching { ItemKind.valueOf(o.optString("kind")) }.getOrDefault(ItemKind.SATUAN),
        consumable = o.optBoolean("consumable"),
        components = componentsFromJson(o),
        updatedAt = o.optLong("updatedAt"),
        deleted = o.optBoolean("deleted")
    )

    fun customerToJson(c: Customer): JSONObject = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("phone", c.phone)
        put("address", c.address); put("note", c.note)
        put("updatedAt", c.updatedAt); put("deleted", c.deleted)
    }

    fun customerFromJson(o: JSONObject): Customer = Customer(
        id = o.optString("id", newId()), name = o.optString("name"),
        phone = o.optString("phone"), address = o.optString("address"),
        note = o.optString("note"), updatedAt = o.optLong("updatedAt"),
        deleted = o.optBoolean("deleted")
    )

    fun rentalToJson(r: Rental): JSONObject = JSONObject().apply {
        put("id", r.id); put("code", r.code); put("customerId", r.customerId)
        put("customerName", r.customerName); put("phone", r.phone); put("address", r.address)
        put("startDay", r.startDay); put("endDay", r.endDay)
        put("startMinute", r.startMinute); put("endMinute", r.endMinute)
        put("lines", JSONArray().apply {
            for (l in r.lines) put(JSONObject().apply {
                put("itemId", l.itemId); put("itemName", l.itemName); put("qty", l.qty)
                put("pricePerDay", l.pricePerDay); put("returnedQty", l.returnedQty)
                put("isPaket", l.isPaket); put("consumable", l.consumable); put("components", componentsToJson(l.components))
            })
        })
        put("method", r.method.name); put("ongkos", r.ongkos); put("discount", r.discount)
        put("dpPaid", r.dpPaid); put("stockOverride", r.stockOverride); put("dpAmount", r.dpAmount); put("paidAmount", r.paidAmount)
        put("paidAt", r.paidAt); put("paymentMethod", r.paymentMethod)
        put("guarantee", r.guarantee.name); put("guaranteeNote", r.guaranteeNote)
        put("depositAmount", r.depositAmount); put("status", r.status.name)
        put("extensionFee", r.extensionFee); put("lateFee", r.lateFee); put("damageFee", r.damageFee); put("note", r.note)
        put("extensions", JSONArray().apply {
            for (e in r.extensions) put(JSONObject().apply {
                put("at", e.at); put("addedDays", e.addedDays)
                put("oldEndDay", e.oldEndDay); put("newEndDay", e.newEndDay)
                put("addedCost", e.addedCost)
            })
        })
        put("createdAt", r.createdAt); put("updatedAt", r.updatedAt); put("deleted", r.deleted)
    }

    fun rentalFromJson(o: JSONObject): Rental {
        val lines = mutableListOf<RentalLine>()
        val arr = o.optJSONArray("lines") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val l = arr.optJSONObject(i) ?: continue
            lines.add(
                RentalLine(
                    itemId = l.optString("itemId"), itemName = l.optString("itemName"),
                    qty = l.optInt("qty", 1), pricePerDay = l.optLong("pricePerDay"),
                    returnedQty = l.optInt("returnedQty"),
                    isPaket = l.optBoolean("isPaket"), consumable = l.optBoolean("consumable"),
                    components = componentsFromJson(l)
                )
            )
        }
        return Rental(
            id = o.optString("id", newId()), code = o.optString("code"),
            customerId = o.optString("customerId"), customerName = o.optString("customerName"),
            phone = o.optString("phone"), address = o.optString("address"),
            startDay = o.optLong("startDay", today().toEpochDay()),
            endDay = o.optLong("endDay", today().plusDays(1).toEpochDay()),
            startMinute = o.optInt("startMinute", 540), endMinute = o.optInt("endMinute", 540),
            lines = lines,
            method = runCatching { Method.valueOf(o.optString("method")) }.getOrDefault(Method.AMBIL),
            ongkos = o.optLong("ongkos"), discount = o.optLong("discount"),
            dpPaid = o.optBoolean("dpPaid"), stockOverride = o.optBoolean("stockOverride"), dpAmount = o.optLong("dpAmount"),
            paidAmount = o.optLong("paidAmount"), paidAt = o.optLong("paidAt"),
            paymentMethod = o.optString("paymentMethod"),
            guarantee = runCatching { Guarantee.valueOf(o.optString("guarantee")) }.getOrDefault(Guarantee.NONE),
            guaranteeNote = o.optString("guaranteeNote"), depositAmount = o.optLong("depositAmount"),
            status = runCatching { RentalStatus.valueOf(o.optString("status")) }.getOrDefault(RentalStatus.BOOKING),
            extensionFee = o.optLong("extensionFee"), lateFee = o.optLong("lateFee"), damageFee = o.optLong("damageFee"),
            note = o.optString("note"),
            extensions = run {
                val arr = o.optJSONArray("extensions") ?: JSONArray()
                val out = mutableListOf<Extension>()
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    out.add(
                        Extension(
                            at = e.optLong("at"), addedDays = e.optInt("addedDays", 1),
                            oldEndDay = e.optLong("oldEndDay"), newEndDay = e.optLong("newEndDay"),
                            addedCost = e.optLong("addedCost")
                        )
                    )
                }
                out
            },
            createdAt = o.optLong("createdAt"),
            updatedAt = o.optLong("updatedAt"), deleted = o.optBoolean("deleted")
        )
    }

    fun expenseToJson(e: Expense): JSONObject = JSONObject().apply {
        put("id", e.id); put("title", e.title); put("category", e.category)
        put("amount", e.amount); put("day", e.day); put("note", e.note)
        put("createdBy", e.createdBy); put("createdAt", e.createdAt)
        put("updatedAt", e.updatedAt); put("deleted", e.deleted)
    }

    fun expenseFromJson(o: JSONObject): Expense = Expense(
        id = o.optString("id", newId()), title = o.optString("title"),
        category = o.optString("category", "Operasional"),
        amount = o.optLong("amount"), day = o.optLong("day", today().toEpochDay()),
        note = o.optString("note"), createdBy = o.optString("createdBy"),
        createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"),
        deleted = o.optBoolean("deleted")
    )

    fun memberToJson(m: Member): JSONObject = JSONObject().apply {
        put("id", m.id); put("name", m.name); put("role", m.role.name)
        put("position", m.position); put("phone", m.phone); put("active", m.active)
        put("lastSeenAt", m.lastSeenAt); put("updatedAt", m.updatedAt); put("deleted", m.deleted)
    }

    fun memberFromJson(o: JSONObject): Member = Member(
        id = o.optString("id", newId()), name = o.optString("name"),
        role = runCatching { Role.valueOf(o.optString("role", "EMPLOYEE")) }.getOrDefault(Role.EMPLOYEE),
        position = o.optString("position"), phone = o.optString("phone"),
        active = o.optBoolean("active", true), lastSeenAt = o.optLong("lastSeenAt"),
        updatedAt = o.optLong("updatedAt"), deleted = o.optBoolean("deleted")
    )

    fun dataToJson(d: AppData): JSONObject = JSONObject().apply {
        put("settings", settingsToJson(d.settings))
        put("items", JSONArray().apply { d.items.forEach { put(itemToJson(it)) } })
        put("customers", JSONArray().apply { d.customers.forEach { put(customerToJson(it)) } })
        put("rentals", JSONArray().apply { d.rentals.forEach { put(rentalToJson(it)) } })
        put("expenses", JSONArray().apply { d.expenses.forEach { put(expenseToJson(it)) } })
        put("members", JSONArray().apply { d.members.forEach { put(memberToJson(it)) } })
        put("activity", JSONArray().apply {
            d.activity.forEach {
                put(JSONObject().put("id", it.id).put("at", it.at)
                    .put("actor", it.actor).put("text", it.text))
            }
        })
    }

    fun dataFromJson(o: JSONObject): AppData {
        fun <T> list(key: String, parse: (JSONObject) -> T): List<T> {
            val arr = o.optJSONArray(key) ?: return emptyList()
            val out = mutableListOf<T>()
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(parse(it)) }
            return out
        }
        return AppData(
            settings = o.optJSONObject("settings")?.let { settingsFromJson(it) } ?: Settings(),
            items = list("items", ::itemFromJson),
            customers = list("customers", ::customerFromJson),
            rentals = list("rentals", ::rentalFromJson),
            expenses = list("expenses", ::expenseFromJson),
            members = list("members", ::memberFromJson),
            activity = list("activity") { o ->
                ActivityEntry(
                    id = o.optString("id", newId()), at = o.optLong("at"),
                    actor = o.optString("actor"), text = o.optString("text")
                )
            }
        )
    }
}

class AppState(private val context: Context) {
    /** Survives screen changes and the Google account picker UI. */
    val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main
    )
    private val file = File(context.filesDir, "sewatrack-data.json")
    var data: AppData by mutableStateOf(load())
        private set
    var syncing: Boolean by mutableStateOf(false)
    var syncMessage: String by mutableStateOf("")
    var supabaseToken: String by mutableStateOf("")
    var supabaseCode: String by mutableStateOf("")
    var linkMessage: String by mutableStateOf("")
    var googleHandoff: String by mutableStateOf("")
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoSyncRunnable: Runnable? = null
    @Volatile private var suppressAutoSync = false
    @Volatile private var syncQueued = false

    private fun load(): AppData = try {
        if (file.exists()) {
            val raw = file.readText()
            Json.dataFromJson(JSONObject(Crypto.decrypt(raw) ?: raw))
        } else AppData()
    } catch (e: Exception) {
        // Quarantine corrupt data instead of overwriting it on next persist.
        try {
            file.renameTo(File(context.filesDir,
                "sewatrack-data-corrupt-${System.currentTimeMillis()}.json"))
        } catch (_: Exception) {}
        AppData()
    }

    fun update(transform: (AppData) -> AppData) {
        val before = data
        var after = transform(data)
        // Activity log from the diff, so every path that changes rentals,
        // expenses, or items leaves a trace without each screen logging.
        val actor = after.settings.memberName.ifBlank { after.settings.role.label }
        val entries = mutableListOf<ActivityEntry>()
        fun log(text: String) { entries.add(ActivityEntry(actor = actor, text = text)) }
        val beforeRentals = before.rentals.associateBy { it.id }
        for (r in after.rentals) {
            val old = beforeRentals[r.id]
            when {
                old == null -> log("Sewa baru ${r.code} ${r.customerName} ${fmtRp(r.total)}")
                r.deleted && !old.deleted -> log("Sewa ${r.code} dihapus")
                r.status != old.status ->
                    log("Sewa ${r.code} ${old.status.label} ke ${r.status.label}")
                r.paidAmount != old.paidAmount ->
                    log("Pembayaran ${r.code} ${fmtRp(old.paidAmount)} ke ${fmtRp(r.paidAmount)}")
                r.endDay != old.endDay -> log("Tambah hari ${r.code}")
                r.updatedAt != old.updatedAt -> log("Sewa ${r.code} diubah")
            }
        }
        val beforeExpenses = before.expenses.associateBy { it.id }
        for (e in after.expenses) {
            val old = beforeExpenses[e.id]
            when {
                old == null -> log("Pengeluaran ${e.title} ${fmtRp(e.amount)}")
                e.deleted && !old.deleted -> log("Pengeluaran ${e.title} dihapus")
                e.updatedAt != old.updatedAt -> log("Pengeluaran ${e.title} diubah")
            }
        }
        val beforeItems = before.items.associateBy { it.id }
        for (i in after.items) {
            val old = beforeItems[i.id]
            when {
                old == null -> log("Barang baru ${i.name}")
                i.deleted && !old.deleted -> log("Barang ${i.name} dihapus")
                i.updatedAt != old.updatedAt -> log("Barang ${i.name} diubah")
            }
        }
        if (entries.isNotEmpty()) {
            after = after.copy(
                activity = (entries + after.activity).take(500)
            )
        }
        data = after
        persist()
    }

    fun replace(newData: AppData) {
        data = newData
        persist()
    }

    /** Replace after a sync round without retriggering auto sync. */
    fun replaceFromSync(newData: AppData) {
        suppressAutoSync = true
        try {
            data = newData
            persist()
        } finally {
            suppressAutoSync = false
        }
    }

    /**
     * Continuous sync: every local change schedules a push 2 seconds later,
     * coalescing bursts of edits into one round. Pulls also happen on app
     * start, every minute in the foreground, and periodically in the
     * background through WorkManager.
     */
    private fun scheduleAutoSync() {
        if (suppressAutoSync) return
        if (data.settings.workspaceCode.isBlank() || data.settings.syncKey.isBlank()) return
        autoSyncRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { runAutoSync() }
        autoSyncRunnable = runnable
        mainHandler.postDelayed(runnable, 2000)
    }

    fun runAutoSync() {
        if (data.settings.workspaceCode.isBlank()) return
        if (syncing) {
            syncQueued = true
            return
        }
        syncing = true
        Thread {
            try {
                if (data.settings.role == Role.OWNER && data.settings.deviceToken.isBlank() &&
                    data.settings.syncKey.isNotBlank()
                ) {
                    runCatching {
                        val token = Sync.exchangeDeviceToken(data)
                        if (token.isNotBlank()) {
                            data = data.copy(settings = data.settings.copy(deviceToken = token))
                            persist()
                        }
                    }
                }
                val message = Sync.syncNow(this)
                mainHandler.post { syncMessage = message }
            } catch (e: Exception) {
                if ((e as? SyncException)?.code == "device_revoked") {
                    // Revoked phone must not re-exchange with the master key.
                    data = data.copy(settings = data.settings.copy(deviceToken = "", syncKey = ""))
                    persist()
                } else if ((e as? SyncException)?.code == "auth_401" && data.settings.deviceToken.isNotBlank()) {
                    data = data.copy(settings = data.settings.copy(deviceToken = ""))
                    persist()
                }
                mainHandler.post {
                    syncMessage = if ((e as? SyncException)?.code == "device_revoked")
                        "Akses HP ini dicabut owner. Gabung ulang dengan kode pemulihan."
                    else "Sinkron tertunda, akan dicoba lagi otomatis."
                }
            } finally {
                mainHandler.post {
                    syncing = false
                    if (syncQueued) {
                        syncQueued = false
                        scheduleAutoSync()
                    }
                }
            }
        }.start()
    }

    private var persistRunnable: Runnable? = null
    private var lastReminderPlan: String = ""

    /** Debounced persistence: typing bursts write once, not per keystroke. */
    private fun persist() {
        persistRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { persistNow() }
        persistRunnable = runnable
        mainHandler.postDelayed(runnable, 350)
        scheduleAutoSync()
    }

    fun persistNow() {
        val snapshot = data
        Thread {
            try {
                val tmp = File(context.filesDir,
                    "sewatrack-data-${Thread.currentThread().id}.tmp")
                tmp.writeText(Crypto.encrypt(Json.dataToJson(snapshot).toString()))
                if (!tmp.renameTo(file)) {
                    file.writeText(Crypto.encrypt(Json.dataToJson(snapshot).toString()))
                    tmp.delete()
                }
            } catch (e: Exception) {
                // Local write failure must not crash the UI; next change retries.
            }
        }.start()
        val planKey = snapshot.liveRentals.joinToString("|") {
            "${it.id}:${it.status}:${it.startDay}:${it.endDay}:${it.updatedAt}"
        } + "#" + snapshot.settings.reminderHour
        if (planKey != lastReminderPlan) {
            lastReminderPlan = planKey
            Reminders.reschedule(context, snapshot)
        }
    }

    /**
     * Register this phone in the company structure and keep its member
     * record fresh. Runs on app start and after name or role changes.
     */
    fun ensureMember() {
        val settings = data.settings
        if (settings.businessName.isBlank()) return
        val memberId = settings.memberId.ifBlank { newId() }
        val existing = data.members.firstOrNull { it.id == memberId }
        val name = settings.memberName.ifBlank { settings.role.label }
        val stale = existing == null || existing.name != name ||
            existing.role != settings.role ||
            nowMs() - existing.lastSeenAt > 3600_000L
        if (!stale && settings.memberId.isNotBlank()) return
        update { d ->
            val member = (existing ?: Member(id = memberId)).copy(
                name = name, role = d.settings.role,
                lastSeenAt = nowMs(), updatedAt = nowMs(), deleted = false
            )
            d.copy(
                settings = d.settings.copy(memberId = memberId),
                members = if (d.members.any { it.id == memberId })
                    d.members.map { if (it.id == memberId) member else it }
                else d.members + member
            )
        }
    }

    fun upsertItem(item: Item) = update { d ->
        val stamped = item.copy(updatedAt = nowMs())
        d.copy(items = if (d.items.any { it.id == item.id })
            d.items.map { if (it.id == item.id) stamped else it }
        else d.items + stamped)
    }

    fun upsertCustomer(customer: Customer) = update { d ->
        val stamped = customer.copy(updatedAt = nowMs())
        d.copy(customers = if (d.customers.any { it.id == customer.id })
            d.customers.map { if (it.id == customer.id) stamped else it }
        else d.customers + stamped)
    }

    fun upsertRental(rental: Rental) = update { d ->
        val stamped = rental.copy(updatedAt = nowMs())
        d.copy(rentals = if (d.rentals.any { it.id == rental.id })
            d.rentals.map { if (it.id == rental.id) stamped else it }
        else d.rentals + stamped)
    }

    /**
     * Permanent delete, only offered for cancelled rentals so they stop
     * cluttering the list. Writes a tombstone so the delete syncs to other
     * phones instead of the record coming back on the next sync.
     */
    fun deleteRental(rental: Rental) = update { d ->
        val tombstone = rental.copy(deleted = true, updatedAt = nowMs())
        d.copy(rentals = d.rentals.map { if (it.id == rental.id) tombstone else it })
    }

    fun nextRentalCode(): String {
        val n = data.rentals.size + 1
        val d = today()
        return "SW-%02d%02d-%03d".format(d.monthValue, d.dayOfMonth, n)
    }
}
