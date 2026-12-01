package com.rai.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rai.app.data.preferences.ThemePreference
import com.rai.app.ui.navigation.RaiAppRoot
import com.rai.app.ui.theme.RaiTheme
import com.rai.app.ui.viewmodel.MainViewModel
import com.rai.app.ui.viewmodel.RaiViewModelFactory
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels {
        val container = (application as RaiApplication).container
        RaiViewModelFactory { MainViewModel(container) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Only import incoming share intent on fresh creation (prevents duplicate re-import on rotation)
        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
            RaiTheme(
                themePreference = prefs?.themePreference ?: ThemePreference.SYSTEM_LIGHT
            ) {
                RaiAppRoot(
                    container = (application as RaiApplication).container,
                    mainViewModel = mainViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val container = (application as RaiApplication).container
        lifecycleScope.launch {
            val payload = container.sharedContentImporter.importFromIntent(intent)
            if (payload != null) {
                mainViewModel.setPendingShare(payload)
                // Clear action so Android activity recreation does not re-process a stale intent
                intent.action = null
            }
        }
    }
}
