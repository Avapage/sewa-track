package com.avapage.sewatrack

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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
            throw IllegalStateException(
                when (code) {
                    401 -> "Kode usaha atau kunci sinkron salah."
                    else -> msg.ifBlank { "Server menjawab $code." }
                }
            )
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
        // Only shared settings sync; ownerWa and credentials stay on this phone.
        add(
            "settings", "settings", data.settings.updatedAt, false,
            JSONObject().put("businessName", data.settings.businessName)
                .put("reminderHour", data.settings.reminderHour)
                .put("ongkosCompanyPercent", data.settings.ongkosCompanyPercent)
        )
        data.items.forEach { add("item", it.id, it.updatedAt, it.deleted, Json.itemToJson(it)) }
        data.customers.forEach { add("customer", it.id, it.updatedAt, it.deleted, Json.customerToJson(it)) }
        data.rentals.forEach { add("rental", it.id, it.updatedAt, it.deleted, Json.rentalToJson(it)) }
        return arr
    }

    /** Send the current reminder plan to the WhatsApp gateway queue. */
    fun pushWaSchedule(data: AppData): Int {
        val jobs = JSONArray()
        Reminders.plan(data).forEach { planned ->
            jobs.put(JSONObject().put("atMs", planned.atMs).put("text", planned.waText))
        }
        val res = post(
            "/v1/wa/schedule",
            JSONObject()
                .put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
                .put("ownerWa", data.settings.ownerWa)
                .put("jobs", jobs)
        )
        return res.optInt("scheduled")
    }

    /** Queue an immediate WhatsApp test message through the gateway. */
    fun waTest(data: AppData, text: String) {
        post(
            "/v1/wa/test",
            JSONObject()
                .put("code", data.settings.workspaceCode)
                .put("syncKey", data.settings.syncKey)
                .put("ownerWa", data.settings.ownerWa)
                .put("text", text)
        )
    }

    fun syncNow(state: AppState): String {
        val (merged, message) = syncData(state.data)
        state.replaceFromSync(merged)
        return message
    }

    /** Push local records, pull remote, merge per record by updatedAt. */
    fun syncData(initial: AppData): Pair<AppData, String> {
        val settings = initial.settings
        if (settings.workspaceCode.isBlank() || settings.syncKey.isBlank()) {
            return initial to "Belum terhubung ke kode usaha."
        }
        val res = post(
            "/v1/sync",
            JSONObject()
                .put("code", settings.workspaceCode)
                .put("syncKey", settings.syncKey)
                .put("records", recordsOf(initial))
        )
        val remote = res.optJSONArray("records") ?: JSONArray()
        var data = initial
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
                "rental" -> {
                    val rental = Json.rentalFromJson(payload)
                    val local = data.rentals.firstOrNull { it.id == rental.id }
                    if (local == null) data = data.copy(rentals = data.rentals + rental)
                    else if (rental.updatedAt > local.updatedAt)
                        data = data.copy(rentals = data.rentals.map { if (it.id == rental.id) rental else it })
                }
            }
        }
        data = data.copy(settings = data.settings.copy(lastSyncAt = nowMs()))
        // Real automatic WhatsApp: hand the reminder plan to the server
        // gateway, which sends it at the right time even if this phone is
        // locked or off. Failure here never fails the sync itself.
        if (data.settings.autoWa && data.settings.ownerWa.isNotBlank()) {
            runCatching { pushWaSchedule(data) }
        }
        return data to "Sinkron selesai. ${remote.length()} data diperiksa."
    }
}
