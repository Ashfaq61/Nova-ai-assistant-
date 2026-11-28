package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.security.configureAppCheck
import com.example.ui.NovaEarningApp
import com.example.ui.theme.NovaEarningTheme
import com.example.worker.DailyResearchNotifier

class MainActivity : ComponentActivity() {

    private var navTargetState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        navTargetState = intent?.getStringExtra(DailyResearchNotifier.EXTRA_NAV_TARGET)
        enableEdgeToEdge()
        setContent {
            NovaEarningTheme {
                NovaEarningApp(
                    requestedNavTarget = navTargetState,
                    onNavTargetHandled = { navTargetState = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        navTargetState = intent.getStringExtra(DailyResearchNotifier.EXTRA_NAV_TARGET)
    }
}
