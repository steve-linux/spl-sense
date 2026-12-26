package io.github.stevelinux.splsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.stevelinux.splsense.ui.SplSenseScreen
import io.github.stevelinux.splsense.ui.SplSenseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SplSenseApp
        setContent {
            SplSenseTheme { SplSenseScreen(app) }
        }
    }
}
