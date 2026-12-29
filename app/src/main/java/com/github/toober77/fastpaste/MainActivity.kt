package com.github.toober77.fastpaste

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.github.toober77.appupdater.ReleaseNotes
import com.github.toober77.fastpaste.ui.PasteListScreen
import com.github.toober77.fastpaste.ui.theme.FastPasteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FastPasteTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PasteListScreen()
                }
            }
        }
        // 更新說明：只有從桌面圖示開啟、且更新後第一次開啟時顯示一次（第一次安裝不顯示）。
        // 快速設定面板（QuickPasteDialogActivity）與小工具不會經過這裡。
        ReleaseNotes.showIfLaunchedFromLauncher(this, savedInstanceState, R.string.release_notes)
    }
}
