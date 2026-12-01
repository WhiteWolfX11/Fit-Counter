package com.fitcounter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.FitApp
import com.fitcounter.ui.theme.FitTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Używane przez automatyczny test w CI (zrzuty ekranu): dane demo i ekran startowy.
        if (savedInstanceState == null && intent.getBooleanExtra("seed_demo", false)) vm.seedDemo()
        val startRoute = intent.getStringExtra("start_route")
        if (savedInstanceState == null && startRoute == null) { vm.checkForUpdates(manual = false); vm.maybeAutoTune() }
        setContent {
            FitTheme { FitApp(vm, startRoute) }
        }
    }
}
