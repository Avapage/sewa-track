package com.avapage.sewatrack

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val size: Long,
    val sha256: String
)

object Updater {
    fun currentVersionCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.longVersionCode
    } catch (e: Exception) {
        0L
    }

    fun currentVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    fun isNewer(remoteVersionCode: Int, currentVersionCode: Long): Boolean =
        remoteVersionCode > currentVersionCode

    /** Returns the update when a newer version is published, else null. */
    fun check(context: Context): AppUpdate? {
        val conn = URL(Sync.BASE + "/v1/app/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 12000
        conn.readTimeout = 20000
        if (conn.responseCode == 404) return null
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("Server update menjawab ${conn.responseCode}.")
        }
        val obj = JSONObject(conn.inputStream.bufferedReader().readText())
        val update = AppUpdate(
            versionCode = obj.optInt("versionCode"),
            versionName = obj.optString("versionName"),
            notes = obj.optString("notes"),
            size = obj.optLong("size"),
            sha256 = obj.optString("sha256")
        )
        return if (isNewer(update.versionCode, currentVersionCode(context))) update else null
    }

    /** Downloads and verifies the APK, returns the file ready to install. */
    fun download(context: Context, update: AppUpdate, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "exports/updates").apply { mkdirs() }
        val safeName = update.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(dir, "SewaTrack-$safeName.apk")
        val conn = URL(Sync.BASE + "/v1/app/apk").openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("Unduhan update gagal (${conn.responseCode}).")
        }
        val total = if (update.size > 0) update.size else conn.contentLengthLong
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        conn.inputStream.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    done += read
                    if (update.size > 0 && done > update.size) {
                        file.delete()
                        throw IllegalStateException("File update melebihi ukuran resmi, unduhan dibatalkan.")
                    }
                    if (total > 0) onProgress(((done * 100) / total).toInt().coerceIn(0, 100))
                }
            }
        }
        if (update.sha256.isBlank() || update.size <= 0 || done != update.size) {
            file.delete()
            throw IllegalStateException("Metadata update tidak lengkap, unduhan dibatalkan.")
        }
        run {
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(update.sha256, ignoreCase = true)) {
                file.delete()
                throw IllegalStateException("File update tidak cocok dengan checksum, unduhan dibatalkan.")
            }
        }
        return file
    }

    /**
     * Opens the system installer. Same package and signing key with a higher
     * versionCode installs over the existing app, data and settings intact,
     * no uninstall needed.
     */
    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "com.avapage.sewatrack.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
