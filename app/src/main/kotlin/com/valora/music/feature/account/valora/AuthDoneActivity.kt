package com.valora.music.feature.account.valora

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.valora.music.MainActivity

/**
 * The end of the Google sign-in in the browser: `valora://auth/done?code=..&state=..` (AKUN-VALORA.md section 2).
 * Shows nothing: the link goes to [ValoraLogin] (which checks the state before anything is sent), and the app's
 * screen comes back to the front, which closes the Custom Tab above it.
 */
class AuthDoneActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) ValoraLogin.onRedirect(applicationContext, intent?.dataString)
        runCatching { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        finish()
    }
}
