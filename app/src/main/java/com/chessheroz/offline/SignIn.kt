package com.chessheroz.offline

import android.app.Activity
import android.content.Intent
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.util.concurrent.Executor

/** The windows of Google and Facebook. They ask for the password; the game only gets a proof of who signed in. */
internal class SignIn(private val activity: Activity, private val config: AccountConfig) {
    /** [proof] is null when the player closed the window; then [problem] is null too. */
    fun interface Done { fun with(proof: String?, problem: String?) }

    companion object {
        fun available(activity: Activity, config: AccountConfig, provider: Provider) = config.testing || when (provider) {
            Provider.GOOGLE -> config.googleClient.isNotEmpty()
            Provider.FACEBOOK -> activity.getString(R.string.facebook_app_id).length > 5
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val main = Executor { handler.post(it) }
    private val calls = CallbackManager.Factory.create()

    fun start(provider: Provider, done: Done) {
        when {
            // The test server accepts made-up people.
            config.testing -> done.with("""{"sub":"test-${provider.name.lowercase()}","email":"${provider.name.lowercase()}@example.com","name":"Test Player","email_verified":true}""", null)
            provider == Provider.GOOGLE -> google(done)
            else -> facebook(done)
        }
    }

    private fun google(done: Done) {
        val request = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(config.googleClient).build()).build()
        CredentialManager.create(activity).getCredentialAsync(activity, request, CancellationSignal(), main, object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
            override fun onResult(result: GetCredentialResponse) {
                val credential = result.credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) done.with(GoogleIdTokenCredential.createFrom(credential.data).idToken, null)
                else done.with(null, "Google gave an unknown answer.")
            }
            override fun onError(e: GetCredentialException) = done.with(null, if (e is GetCredentialCancellationException) null else "Google sign-in is not available on this phone: ${e.message ?: e.type}")
        })
    }

    private fun facebook(done: Done) {
        if (!FacebookSdk.isInitialized()) @Suppress("DEPRECATION") FacebookSdk.sdkInitialize(activity.applicationContext)
        LoginManager.getInstance().registerCallback(calls, object : FacebookCallback<LoginResult> {
            override fun onSuccess(result: LoginResult) = done.with(result.accessToken.token, null)
            override fun onCancel() = done.with(null, null)
            override fun onError(error: FacebookException) = done.with(null, "Facebook sign-in did not work: ${error.message}")
        })
        LoginManager.getInstance().logInWithReadPermissions(activity, listOf("public_profile", "email"))
    }

    fun answered(requestCode: Int, resultCode: Int, data: Intent?) { calls.onActivityResult(requestCode, resultCode, data) }

    /** Lets the player choose another person next time. */
    fun forget() {
        if (config.testing) return
        CredentialManager.create(activity).clearCredentialStateAsync(ClearCredentialStateRequest(), null, main, object : CredentialManagerCallback<Void?, ClearCredentialException> {
            override fun onResult(result: Void?) { }
            override fun onError(e: ClearCredentialException) { }
        })
        if (FacebookSdk.isInitialized()) LoginManager.getInstance().logOut()
    }
}
