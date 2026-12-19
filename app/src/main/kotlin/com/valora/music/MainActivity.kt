package com.valora.music

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.valora.music.playback.PlayerConnection
import com.valora.music.ui.AppRoot
import com.valora.music.ui.theme.ValoraTheme

class MainActivity : ComponentActivity() {
    private lateinit var player: PlayerConnection

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val t0 = android.os.SystemClock.uptimeMillis()
        super.onCreate(savedInstanceState)
        // Remove Android 12+ system splash exit animation immediately so the app opens straight into the UI.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView -> splashView.remove() }
        }
        player = PlayerConnection(this)
        // links, shared text and shortcuts (section 2.3); not again when the screen is recreated
        if (savedInstanceState == null) com.valora.music.ui.screens.start.IncomingLinks.offer(intent)
        // create the account gate's Compose state here, in the global snapshot: first touched inside a composition it
        // threw "Reading a state that was created after the snapshot was taken" (after "Nanti" on the update alert)
        com.valora.music.feature.account.valora.AccountGate.warm()
        setContent {
            ValoraTheme {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                AppRoot(graph, player, onExit = { moveTaskToBack(true) })
            }
        }
        window.decorView.post {
            com.valora.music.ui.screens.home.HomeData.start(graph)
            android.util.Log.i("ValoraPerf", "first frame posted: ${android.os.SystemClock.uptimeMillis() - t0} ms after onCreate")
        }
        android.util.Log.i("ValoraPerf", "activity onCreate: ${android.os.SystemClock.uptimeMillis() - t0} ms")
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        com.valora.music.ui.screens.start.IncomingLinks.offer(intent)
    }

    override fun onDestroy() {
        player.release()
        // the rows' shared player must not keep this activity (its controller was built on it) after it is gone
        if (com.valora.music.ui.components.NowPlaying.player === player) com.valora.music.ui.components.NowPlaying.player = null
        super.onDestroy()
    }
}
