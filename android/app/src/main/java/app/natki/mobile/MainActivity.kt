package app.natki.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import app.natki.mobile.core.FfiNatkiCoreClient
import app.natki.mobile.playback.PlaybackController
import app.natki.mobile.ui.NatkiApp
import app.natki.mobile.ui.NatkiViewModel
import app.natki.mobile.ui.theme.NatkiTheme
import app.natki.mobile.update.GitHubAppUpdater

class MainActivity : ComponentActivity() {
    private lateinit var playbackController: PlaybackController

    private val requestNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Media controls still work even if permission is declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val core = FfiNatkiCoreClient(filesDir.absolutePath)
        val updater = GitHubAppUpdater(applicationContext)
        playbackController = PlaybackController(this, core)
        val viewModel = ViewModelProvider(
            this,
            NatkiViewModel.Factory(
                core = core,
                updater = updater,
                installedVersion = BuildConfig.VERSION_NAME,
            ),
        )[NatkiViewModel::class.java]

        setContent {
            NatkiTheme {
                NatkiApp(
                    viewModel = viewModel,
                    playbackController = playbackController,
                )
            }
        }
    }

    override fun onDestroy() {
        if (::playbackController.isInitialized) {
            playbackController.release()
        }
        super.onDestroy()
    }
}
