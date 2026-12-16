package com.avapage.sewatrack

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Reminders {
    private const val CHANNEL = "sewatrack-reminder"
    private const val PREFS = "reminder-alarms"

    data class Planned(val atMs: Long, val title: String, val body: String, val waText: String)

    fun plan(data: AppData): List<Planned> {
        val out = mutableListOf<Planned>()
        val hour = data.settings.reminderHour.coerceIn(0, 23)
        val now = System.currentTimeMillis()
        val horizon = now + 14L * 24 * 3600 * 1000
        for (r in data.liveRentals) {
            if (r.status == RentalStatus.SELESAI || r.status == RentalStatus.BATAL) continue
            val events = mutableListOf<Triple<LocalDateTime, String, String>>()
            if (r.status == RentalStatus.BOOKING) {
                val verb = when (r.method) {
                    Method.ANTAR -> "Antar"
                    Method.COD -> "COD"
                    Method.AMBIL -> "Diambil customer"
                }
                events.add(
                    Triple(
                        LocalDate.ofEpochDay(r.startDay).minusDays(1).atTime(19, 0),
                        "Besok: $verb untuk ${r.customerName}",
                        "${r.itemsSummary()} • ${fmtDate(r.startDay)} ${fmtMinute(r.startMinute)} • Sisa ${fmtRp(r.sisa)}"
                    )
                )
                events.add(
                    Triple(
                        LocalDate.ofEpochDay(r.startDay).atTime(hour, 0),
                        "Hari ini: $verb untuk ${r.customerName}",
                        "${r.itemsSummary()} • jam ${fmtMinute(r.startMinute)} • ${r.method.label} ongkos ${fmtRp(r.ongkos)} • Sisa ${fmtRp(r.sisa)}"
                    )
                )
            }
            if (r.status == RentalStatus.KELUAR) {
                events.add(
                    Triple(
                        LocalDate.ofEpochDay(r.endDay).atTime(hour, 0),
                        "Hari ini kembali: ${r.customerName}",
                        "${r.itemsSummary()} • batas ${fmtMinute(r.endMinute)} • Jaminan ${r.guarantee.label} • Sisa ${fmtRp(r.sisa)}"
                    )
                )
                // Overdue nudge the next morning, then the owner sees it on Hari Ini.
                events.add(
                    Triple(
                        LocalDate.ofEpochDay(r.endDay).plusDays(1).atTime(hour, 0),
                        "Telat kembali: ${r.customerName}",
                        "${r.itemsSummary()} • seharusnya ${fmtDate(r.endDay)} ${fmtMinute(r.endMinute)} • ${r.phone}"
                    )
                )
            }
            for ((at, title, body) in events) {
                val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                if (ms in (now + 60_000)..horizon) {
                    out.add(Planned(ms, title, body, waReminderText(data.settings.businessName, title, body, r)))
                }
            }
        }
        return out.sortedBy { it.atMs }.take(60)
    }

    fun waReminderText(business: String, title: String, body: String, r: Rental): String =
        buildString {
            append("Reminder ${business.ifBlank { "SewaTrack" }}\n")
            append(title).append("\n")
            append(body).append("\n")
            append("Kode: ").append(r.code)
            if (r.address.isNotBlank()) append("\nAlamat: ").append(r.address)
            if (r.phone.isNotBlank()) append("\nCustomer: ").append(r.customerName).append(" ").append(r.phone)
        }

    fun reschedule(context: Context, data: AppData) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val oldCount = prefs.getInt("count", 0)
        for (i in 0 until oldCount) {
            val pi = pendingIntent(context, i, "", "", "", create = false)
            if (pi != null) alarm.cancel(pi)
        }
        val planned = plan(data)
        planned.forEachIndexed { index, p ->
            val pi = pendingIntent(context, index, p.title, p.body, p.waText, create = true)!!
            try {
                if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) {
                    alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMs, pi)
                } else {
                    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMs, pi)
                }
            } catch (e: SecurityException) {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMs, pi)
            }
        }
        prefs.edit().putInt("count", planned.size).apply()
    }

    private fun pendingIntent(
        context: Context, index: Int, title: String, body: String, waText: String, create: Boolean
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("title", title); putExtra("body", body); putExtra("wa", waText)
            putExtra("id", index)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or
            if (create) 0 else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 1000 + index, intent, flags)
    }

    fun waIntent(phone: String, text: String): Intent {
        val number = normalizeWa(phone)
        val uri = Uri.parse("https://wa.me/$number?text=" + Uri.encode(text))
        return Intent(Intent.ACTION_VIEW, uri)
    }

    fun notify(context: Context, id: Int, title: String, body: String, waText: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Reminder persewaan", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Antar, ambil, kembali, dan telat"
                }
            )
        }
        val openApp = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp)
        // Owner WA action, when the owner number is set.
        val ownerWa = loadOwnerWa(context)
        if (ownerWa.isNotBlank()) {
            val waPi = PendingIntent.getActivity(
                context, 5000 + id,
                waIntent(ownerWa, waText).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.sym_action_chat, "Kirim ke WA saya", waPi)
        }
        try {
            manager.notify(2000 + id, builder.build())
        } catch (e: SecurityException) {
            // Notification permission not granted yet.
        }
    }

    private fun loadOwnerWa(context: Context): String = try {
        val f = File(context.filesDir, "sewatrack-data.json")
        if (!f.exists()) "" else
            JSONObject(f.readText()).optJSONObject("settings")?.optString("ownerWa") ?: ""
    } catch (e: Exception) {
        ""
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val waText = intent.getStringExtra("wa") ?: ""
        Reminders.notify(
            context,
            intent.getIntExtra("id", 0),
            intent.getStringExtra("title") ?: "Reminder persewaan",
            intent.getStringExtra("body") ?: "",
            waText
        )
        // Free automation: open WhatsApp prefilled and let the accessibility
        // service tap send, when the owner enabled it on this phone.
        try {
            val f = File(context.filesDir, "sewatrack-data.json")
            if (f.exists() && waText.isNotBlank()) {
                val settings = JSONObject(f.readText()).optJSONObject("settings")
                val autoWa = settings?.optBoolean("autoWa", false) ?: false
                val ownerWa = settings?.optString("ownerWa") ?: ""
                if (autoWa && ownerWa.isNotBlank() && WaAutoSend.serviceEnabled(context)) {
                    WaAutoSend.arm()
                    context.startActivity(
                        Reminders.waIntent(ownerWa, waText).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                    )
                }
            }
        } catch (e: Exception) {
            // Notification above is the fallback.
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            val f = File(context.filesDir, "sewatrack-data.json")
            if (f.exists()) {
                val data = Json.dataFromJson(JSONObject(f.readText()))
                Reminders.reschedule(context, data)
            }
        } catch (e: Exception) {
            // Nothing to reschedule.
        }
    }
}
