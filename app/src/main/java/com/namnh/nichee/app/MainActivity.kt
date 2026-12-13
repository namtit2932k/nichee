package com.namnh.nichee.app

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.namnh.nichee.core.ui.theme.NicheeTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as NicheeApplication).container
        setContent {
            NicheeTheme {
                NicheeApp(
                    container = container,
                    currentLanguage = AppLocaleManager.getLanguage(this),
                    onChangeLanguage = { language ->
                        if (AppLocaleManager.getLanguage(this) != language) {
                            AppLocaleManager.setLanguage(this, language)
                            recreate()
                        }
                    },
                )
            }
        }
    }
}
