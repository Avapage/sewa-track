package com.avapage.sewatrack

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

/**
 * Native Google sign-in through Android Credential Manager. No browser, no
 * redirect, no deep link: the ID token is exchanged with Supabase directly.
 * The button flow is primary because GetGoogleIdOption is known to hang
 * without UI on some Play services versions with multiple accounts.
 */
object GoogleSignIn {
    // Web OAuth client ID, used as the ID token audience for Supabase.
    private const val WEB_CLIENT_ID =
        "288330634938-urtqnmov7amhpt8v2edh6hqh1ecccr7v.apps.googleusercontent.com"

    /** Returns ID token to raw nonce; Supabase needs the raw nonce because
     * the token carries its hash. */
    suspend fun idToken(context: Context): Pair<String, String> =
        kotlinx.coroutines.withTimeout(120_000) { idTokenInner(context) }

    private suspend fun idTokenInner(context: Context): Pair<String, String> {
        val rawNonce = UUID.randomUUID().toString()
        val nonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }
        // Interactive credential UI needs a real Activity, and Compose
        // LocalContext can be a ContextThemeWrapper around it.
        var ctx: Context = context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val manager = CredentialManager.create(ctx)
        val result = try {
            val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID)
                .setNonce(nonce)
                .build()
            manager.getCredential(
                ctx,
                GetCredentialRequest.Builder().addCredentialOption(option).build()
            )
        } catch (e: Exception) {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(WEB_CLIENT_ID)
                .setNonce(nonce)
                .build()
            manager.getCredential(
                ctx,
                GetCredentialRequest.Builder().addCredentialOption(option).build()
            )
        }
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return GoogleIdTokenCredential.createFrom(credential.data).idToken to rawNonce
        }
        throw IllegalStateException("Kredensial Google tidak dikenali.")
    }
}
