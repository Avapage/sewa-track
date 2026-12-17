package com.avapage.sewatrack

import android.content.Context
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
 */
object GoogleSignIn {
    // Web OAuth client ID, used as the ID token audience for Supabase.
    private const val WEB_CLIENT_ID =
        "288330634938-urtqnmov7amhpt8v2edh6hqh1ecccr7v.apps.googleusercontent.com"

    suspend fun idToken(context: Context): String =
        kotlinx.coroutines.withTimeout(20_000) { idTokenInner(context) }

    private suspend fun idTokenInner(context: Context): String {
        val nonce = MessageDigest.getInstance("SHA-256")
            .digest(UUID.randomUUID().toString().toByteArray())
            .joinToString("") { "%02x".format(it) }
        val manager = CredentialManager.create(context)
        val result = try {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(WEB_CLIENT_ID)
                .setNonce(nonce)
                .build()
            manager.getCredential(
                context,
                GetCredentialRequest.Builder().addCredentialOption(option).build()
            )
        } catch (e: Exception) {
            // Button flow always shows the account picker UI.
            val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID)
                .setNonce(nonce)
                .build()
            manager.getCredential(
                context,
                GetCredentialRequest.Builder().addCredentialOption(option).build()
            )
        }
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return GoogleIdTokenCredential.createFrom(credential.data).idToken
        }
        throw IllegalStateException("Kredensial Google tidak dikenali.")
    }
}
