package com.avapage.sewatrack

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Supabase Auth client. The account holds the workspace credentials in
 * user_metadata, so signing in with email or Google on any phone restores
 * the same workspace without the long code.
 */
object Supabase {
    // Filled in once the sewa-track Supabase project exists.
    const val URL_BASE = "https://jjuyieetrnediwkhpebv.supabase.co"
    const val ANON_KEY = "sb_publishable_6IX12hDvHnhACOhlOTcIlA_74AIKoaD"

    val configured: Boolean get() = URL_BASE.isNotBlank() && ANON_KEY.isNotBlank()

    data class Session(
        val accessToken: String,
        val email: String,
        val code: String = "",
        val syncKey: String = "",
        val businessName: String = "",
        val emailVerified: Boolean = false
    )

    private fun request(
        method: String, path: String, body: JSONObject?,
        accessToken: String = ""
    ): JSONObject {
        val conn = URL("$URL_BASE$path").openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("apikey", ANON_KEY)
        conn.setRequestProperty(
            "Authorization",
            "Bearer ${accessToken.ifBlank { ANON_KEY }}"
        )
        conn.setRequestProperty("Content-Type", "application/json")
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
        } ?: ""
        val json = if (text.isNotBlank()) JSONObject(text) else JSONObject()
        if (code !in 200..299) {
            val message = json.optString("msg")
                .ifBlank { json.optString("message") }
                .ifBlank { json.optString("error_description") }
                .ifBlank { "Supabase error $code" }
            throw IllegalStateException(message)
        }
        return json
    }

    private fun sessionFrom(json: JSONObject): Session {
        val user = json.optJSONObject("user") ?: JSONObject()
        val meta = user.optJSONObject("user_metadata") ?: JSONObject()
        return Session(
            accessToken = json.optString("access_token"),
            email = user.optString("email"),
            code = meta.optString("sewatrack_code"),
            syncKey = meta.optString("sewatrack_key"),
            businessName = meta.optString("sewatrack_business"),
            emailVerified = user.optString("email_confirmed_at").isNotBlank() ||
                user.optString("confirmed_at").isNotBlank()
        )
    }

    fun signUp(email: String, password: String): Session =
        sessionFrom(
            request(
                "POST", "/auth/v1/signup",
                JSONObject().put("email", email).put("password", password)
            )
        )

    fun signIn(email: String, password: String): Session =
        sessionFrom(
            request(
                "POST", "/auth/v1/token?grant_type=password",
                JSONObject().put("email", email).put("password", password)
            )
        )

    /** Save workspace credentials into the account so future sign-ins restore them. */
    fun saveWorkspace(session: Session, code: String, syncKey: String, businessName: String) {
        request(
            "PUT", "/auth/v1/user",
            JSONObject().put(
                "data", JSONObject()
                    .put("sewatrack_code", code)
                    .put("sewatrack_key", syncKey)
                    .put("sewatrack_business", businessName)
            ),
            session.accessToken
        )
    }

    /** PKCE pair: verifier kept on device, challenge sent to Supabase. */
    fun pkcePair(): Pair<String, String> {
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        fun b64(data: ByteArray) = android.util.Base64.encodeToString(
            data,
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or
                android.util.Base64.NO_PADDING
        )
        val verifier = b64(bytes)
        val challenge = b64(
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        return verifier to challenge
    }

    fun googlePkceUrl(challenge: String): String =
        "$URL_BASE/auth/v1/authorize?provider=google" +
            "&redirect_to=" + java.net.URLEncoder.encode("sewatrack://auth-callback", "UTF-8") +
            "&code_challenge=$challenge&code_challenge_method=s256"

    fun exchangePkceCode(code: String, verifier: String): Session =
        sessionFrom(
            request(
                "POST", "/auth/v1/token?grant_type=pkce",
                JSONObject().put("auth_code", code).put("code_verifier", verifier)
            )
        )

    fun signInWithGoogleIdToken(idToken: String, nonce: String = ""): Session =
        sessionFrom(
            request(
                "POST", "/auth/v1/token?grant_type=id_token",
                JSONObject().put("provider", "google").put("id_token", idToken)
                    .apply { if (nonce.isNotBlank()) put("nonce", nonce) }
            )
        )

    fun me(accessToken: String): Session {
        val user = request("GET", "/auth/v1/user", null, accessToken)
        val meta = user.optJSONObject("user_metadata") ?: JSONObject()
        return Session(
            accessToken = accessToken,
            email = user.optString("email"),
            code = meta.optString("sewatrack_code"),
            syncKey = meta.optString("sewatrack_key"),
            businessName = meta.optString("sewatrack_business"),
            emailVerified = user.optString("email_confirmed_at").isNotBlank() ||
                user.optString("confirmed_at").isNotBlank()
        )
    }

    /** Resend the email verification message. */
    fun resendVerification(email: String) {
        request(
            "POST", "/auth/v1/resend",
            JSONObject().put("type", "signup").put("email", email)
        )
    }

    fun googleAuthorizeUrl(handoff: String = ""): String {
        val redirect = "https://sewa-track-sync.taatpribadi600.workers.dev/auth-callback" +
            if (handoff.isNotBlank()) "/$handoff" else ""
        return "$URL_BASE/auth/v1/authorize?provider=google&redirect_to=" +
            java.net.URLEncoder.encode(redirect, "UTF-8")
    }

    /** Poll the sync server for a Google token handed off by the bridge page. */
    fun fetchHandoff(handoff: String): String {
        val conn = URL(
            "https://sewa-track-sync.taatpribadi600.workers.dev/auth-handoff?id=$handoff"
        ).openConnection() as HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 15000
        val text = BufferedReader(
            InputStreamReader(conn.inputStream, Charsets.UTF_8)
        ).readText()
        return JSONObject(text).optString("token")
    }
}
