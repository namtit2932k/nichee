package com.namnh.nichee.app

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.core.ui.theme.shouldUseDarkTheme
import com.namnh.nichee.data.library.AppThemeMode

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
            val themeMode by container.libraryPreferences.themeMode
                .collectAsStateWithLifecycle(initialValue = AppThemeMode.DARK)
            val useDarkTheme = shouldUseDarkTheme(themeMode)

            DisposableEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                onDispose {}
            }

            NicheeTheme(themeMode = themeMode) {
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
