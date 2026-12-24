package com.avapage.sewatrack

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class SyncException(val code: String, message: String) : Exception(message)

object Sync {
    const val BASE = "https://sewa-track-sync.taatpribadi600.workers.dev"

    private fun post(path: String, body: JSONObject): JSONObject {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText() ?: ""
        if (code !in 200..299) {
            val msg = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
            throw when {
                msg == "device_revoked" -> SyncException(
                    "device_revoked",
                    "Akses HP ini dicabut owner. Gabung ulang dengan kode pemulihan."
                )
                code == 401 -> SyncException(
                    "auth_401", "Kode usaha atau kunci sinkron salah."
                )
                else -> IllegalStateException(msg.ifBlank { "Server menjawab $code." })
            }
        }
        return JSONObject(text)
    }

    /** Returns code to syncKey. */
    fun createWorkspace(businessName: String): Pair<String, String> {
        val res = post("/v1/workspaces", JSONObject().put("businessName", businessName))
        return res.getString("code") to res.getString("syncKey")
    }

    fun join(code: String, syncKey: String): String {
        val res = post(
            "/v1/join",
            JSONObject().put("code", code.trim().uppercase()).put("syncKey", syncKey.trim())
        )
        return res.optString("businessName")
    }

    private fun recordsOf(data: AppData): JSONArray {
        val arr = JSONArray()
        fun add(kind: String, id: String, updatedAt: Long, deleted: Boolean, payload: JSONObject) {
            arr.put(
                JSONObject().put("kind", kind).put("id", id)
                    .put("updatedAt", updatedAt).put("deleted", deleted).put("data", payload)
            )
        }
        // Only shared settings sync; role, member name and credentials stay on this phone.
        add(
            "settings", "settings", data.settings.updatedAt, false,
            JSONObject().put("businessName", data.settings.businessName)
                .put("reminderHour", data.settings.reminderHour)
                .put("ongkosCompanyPercent", data.settings.ongkosCompanyPercent)
                .put("ownerPinHash", data.settings.ownerPinHash)
                .put("logoBase64", data.settings.logoBase64)
                .put("timeZoneId", data.settings.timeZoneId)
                .put("businessPhone", data.settings.businessPhone)
                .put("businessAddress", data.settings.businessAddress)
                .put("paymentInfo", data.settings.paymentInfo)
        )
        data.items.forEach { add("item", it.id, it.updatedAt, it.deleted, Json.itemToJson(it)) }
        data.customers.forEach { add("customer", it.id, it.updatedAt, it.deleted, Json.customerToJson(it)) }
        data.rentals.forEach { add("rental", it.id, it.updatedAt, it.deleted, Json.rentalToJson(it)) }
        data.expenses.forEach { add("expense", it.id, it.updatedAt, it.deleted, Json.expenseToJson(it)) }
        data.members.forEach { add("member", it.id, it.updatedAt, it.deleted, Json.memberToJson(it)) }
        data.activity.take(200).forEach {
            add(
                "activity", it.id, it.at, false,
                JSONObject().put("id", it.id).put("at", it.at)
                    .put("actor", it.actor).put("text", it.text)
            )
        }
        return arr
    }

    data class Account(
        val code: String, val syncKey: String, val businessName: String,
        val recovery: String = ""
    )

    fun signup(email: String, password: String, businessName: String): Account {
        val res = post(
            "/v1/signup",
            JSONObject().put("email", email).put("password", password)
                .put("businessName", businessName)
        )
        return Account(
            res.getString("code"), res.getString("syncKey"),
            res.optString("businessName"), res.optString("recovery")
        )
    }

    fun signin(email: String, password: String): Account {
        val res = post(
            "/v1/signin",
            JSONObject().put("email", email).put("password", password)
        )
        return Account(res.getString("code"), res.getString("syncKey"), res.optString("businessName"))
    }

    fun linkEmail(data: AppData, email: String, password: String): String {
        val res = post(
            "/v1/link-email",
            JSONObject().put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
                .put("email", email).put("password", password)
        )
        return res.optString("recovery")
    }

    fun recover(email: String, recovery: String, password: String): Account {
        val res = post(
            "/v1/recover",
            JSONObject().put("email", email).put("recovery", recovery).put("password", password)
        )
        return Account(
            res.getString("code"), res.getString("syncKey"),
            res.optString("businessName"), res.optString("recovery")
        )
    }

    /** Short one-time invite code for an employee phone, valid 24 hours. */
    fun createInvite(data: AppData): String {
        val res = post(
            "/v1/invite",
            JSONObject()
                .put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
        )
        return res.getString("invite")
    }

    /** Join with a short invite code. Returns code, member token, business name. */
    fun joinInvite(invite: String): Triple<String, String, String> {
        val res = post("/v1/invite-join", JSONObject().put("invite", invite.trim().uppercase()))
        return Triple(
            res.getString("code"), res.getString("syncKey"),
            res.optString("businessName")
        )
    }

    /** Rotate the workspace sync key. Other phones must rejoin with the new code. */
    fun rotateKey(data: AppData): String {
        val res = post(
            "/v1/rotate",
            JSONObject()
                .put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
        )
        return res.getString("syncKey")
    }

    fun deleteWorkspace(data: AppData) {
        post(
            "/v1/delete-workspace",
            JSONObject()
                .put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
                .put("confirm", "HAPUS")
        )
    }

    fun exchangeDeviceToken(data: AppData): String {
        val res = post(
            "/v1/device-token",
            JSONObject().put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
                .put("label", android.os.Build.MODEL ?: "phone")
        )
        return res.optString("deviceToken")
    }

    fun recoveryCode(data: AppData): String {
        val res = post(
            "/v1/recovery-code",
            JSONObject().put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.deviceToken.ifBlank { data.settings.syncKey })
        )
        return res.optString("recoveryCode")
    }

    data class DeviceInfo(
        val id: String, val label: String, val role: String,
        val createdAt: Long, val revoked: Boolean
    )

    /** Owner device tokens on the server, newest first. Owner auth only. */
    fun listDevices(data: AppData): List<DeviceInfo> {
        val res = post(
            "/v1/devices",
            JSONObject().put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.deviceToken.ifBlank { data.settings.syncKey })
        )
        val arr = res.optJSONArray("devices") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val d = arr.optJSONObject(i) ?: return@mapNotNull null
            DeviceInfo(
                id = d.optString("id"),
                label = d.optString("label"),
                role = d.optString("role"),
                createdAt = d.optLong("created_at"),
                revoked = d.optInt("revoked") != 0
            )
        }
    }

    /** Revoke one device token by its 16 hex ID from listDevices. */
    fun revokeDevice(data: AppData, deviceId: String) {
        post(
            "/v1/revoke-device",
            JSONObject().put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.deviceToken.ifBlank { data.settings.syncKey })
                .put("deviceId", deviceId)
        )
    }

    fun redeemRecovery(code: String, recoveryCode: String): String {
        val res = post(
            "/v1/redeem-recovery",
            JSONObject().put("code", code.trim().uppercase())
                .put("recoveryCode", recoveryCode.trim().uppercase())
                .put("label", android.os.Build.MODEL ?: "phone")
        )
        return res.optString("deviceToken")
    }

    fun createInvoice(data: AppData, invoice: JSONObject): String {
        val res = post(
            "/v1/invoice",
            JSONObject().put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.deviceToken.ifBlank { data.settings.syncKey })
                .put("invoice", invoice)
        )
        return res.optString("url")
    }

    fun syncNow(state: AppState): String {
        // Merge into the latest local state, not the snapshot from before
        // the network round, so edits made while syncing are never lost.
        val (merged, message) = syncData(state.data) { state.data }
        state.replaceFromSync(merged)
        return message
    }

    /** Push local records, pull remote, merge per record by updatedAt. */
    fun syncData(initial: AppData, current: () -> AppData = { initial }): Pair<AppData, String> {
        val settings = initial.settings
        if (settings.workspaceCode.isBlank() || settings.syncKey.isBlank()) {
            return initial to "Belum terhubung ke kode usaha."
        }
        val all = recordsOf(initial)
        var res = JSONObject()
        var offset = 0
        while (true) {
            val chunk = JSONArray()
            var i = offset
            while (i < all.length() && chunk.length() < 1000) {
                chunk.put(all.opt(i)); i++
            }
            val last = i >= all.length()
            res = post(
                "/v1/sync",
                JSONObject()
                    .put("code", settings.workspaceCode)
                    .put("syncKey", settings.deviceToken.ifBlank { settings.syncKey })
                    .put("memberId", settings.memberId)
                    .put("records", chunk)
                    .put("since", if (last) settings.syncCursor else Long.MAX_VALUE / 2)
            )
            offset = i
            if (last) break
        }
        val remote = res.optJSONArray("records") ?: JSONArray()
        var data = current()
        for (i in 0 until remote.length()) {
            val rec = remote.optJSONObject(i) ?: continue
            val kind = rec.optString("kind")
            val payload = rec.optJSONObject("data") ?: continue
            val updatedAt = rec.optLong("updatedAt")
            when (kind) {
                "settings" -> if (updatedAt > data.settings.updatedAt) {
                    data = data.copy(
                        settings = data.settings.copy(
                            businessName = payload.optString("businessName", data.settings.businessName),
                            reminderHour = payload.optInt("reminderHour", data.settings.reminderHour),
                            ongkosCompanyPercent = payload.optInt(
                                "ongkosCompanyPercent", data.settings.ongkosCompanyPercent
                            ),
                            ownerPinHash = payload.optString("ownerPinHash")
                                .ifBlank { data.settings.ownerPinHash },
                            logoBase64 = payload.optString("logoBase64", data.settings.logoBase64),
                            timeZoneId = if (payload.has("timeZoneId"))
                                payload.optString("timeZoneId") else data.settings.timeZoneId,
                            businessPhone = if (payload.has("businessPhone"))
                                payload.optString("businessPhone") else data.settings.businessPhone,
                            businessAddress = if (payload.has("businessAddress"))
                                payload.optString("businessAddress") else data.settings.businessAddress,
                            paymentInfo = if (payload.has("paymentInfo"))
                                payload.optString("paymentInfo") else data.settings.paymentInfo,
                            updatedAt = updatedAt
                        )
                    )
                }
                "item" -> {
                    val item = Json.itemFromJson(payload)
                    val local = data.items.firstOrNull { it.id == item.id }
                    if (local == null) data = data.copy(items = data.items + item)
                    else if (item.updatedAt > local.updatedAt)
                        data = data.copy(items = data.items.map { if (it.id == item.id) item else it })
                }
                "customer" -> {
                    val customer = Json.customerFromJson(payload)
                    val local = data.customers.firstOrNull { it.id == customer.id }
                    if (local == null) data = data.copy(customers = data.customers + customer)
                    else if (customer.updatedAt > local.updatedAt)
                        data = data.copy(customers = data.customers.map { if (it.id == customer.id) customer else it })
                }
                "expense" -> {
                    val expense = Json.expenseFromJson(payload)
                    val local = data.expenses.firstOrNull { it.id == expense.id }
                    if (local == null) data = data.copy(expenses = data.expenses + expense)
                    else if (expense.updatedAt > local.updatedAt)
                        data = data.copy(expenses = data.expenses.map { if (it.id == expense.id) expense else it })
                }
                "member" -> {
                    val member = Json.memberFromJson(payload)
                    val local = data.members.firstOrNull { it.id == member.id }
                    if (local == null) data = data.copy(members = data.members + member)
                    else if (member.updatedAt > local.updatedAt)
                        data = data.copy(members = data.members.map { if (it.id == member.id) member else it })
                }
                "activity" -> {
                    val entry = ActivityEntry(
                        id = payload.optString("id", newId()),
                        at = payload.optLong("at"),
                        actor = payload.optString("actor"),
                        text = payload.optString("text")
                    )
                    if (data.activity.none { it.id == entry.id }) {
                        data = data.copy(
                            activity = (data.activity + entry)
                                .sortedByDescending { it.at }.take(500)
                        )
                    }
                }
                "rental" -> {
                    val rental = Json.rentalFromJson(payload)
                    val local = data.rentals.firstOrNull { it.id == rental.id }
                    if (local == null) data = data.copy(rentals = data.rentals + rental)
                    else if (rental.updatedAt > local.updatedAt)
                        data = data.copy(rentals = data.rentals.map { if (it.id == rental.id) rental else it })
                }
            }
        }
        // Company structure is authoritative for this phone's role, unless
        // the owner session was unlocked with a PIN after the record changed.
        val ownMember = data.members.firstOrNull {
            it.id == data.settings.memberId && !it.deleted
        }
        if (ownMember != null && ownMember.role != data.settings.role &&
            data.settings.ownerUnlockedAt < ownMember.updatedAt
        ) {
            data = data.copy(settings = data.settings.copy(role = ownMember.role))
        }
        data = data.copy(settings = data.settings.copy(
            lastSyncAt = nowMs(),
            syncCursor = maxOf(data.settings.syncCursor, res.optLong("cursor"))
        ))
        if (res.optBoolean("hasMore")) {
            val (more, _) = syncData(data) { data }
            return more to "Sinkron selesai. ${remote.length()} data diperiksa."
        }
        return data to "Sinkron selesai. ${remote.length()} data diperiksa."
    }
}
