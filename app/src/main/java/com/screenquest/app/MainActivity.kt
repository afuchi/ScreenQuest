package com.screenquest.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.screenquest.app.ui.ScreenQuestApp
import com.screenquest.app.ui.theme.ScreenQuestTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(10, 14, 28)
        window.navigationBarColor = android.graphics.Color.rgb(10, 14, 28)
        setContent { ScreenQuestTheme { ScreenQuestApp() } }
    }
}
