package com.namnh.nichee.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.core.ui.theme.shouldUseDarkTheme
import com.namnh.nichee.data.library.AppThemeMode

class MainActivity : ComponentActivity() {
    private var openNowPlayingNonce by mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onStart() {
        super.onStart()
        (application as NicheeApplication).container.playbackController.onAppForegroundChanged(true)
    }

    override fun onStop() {
        (application as NicheeApplication).container.playbackController.onAppForegroundChanged(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetOpenIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWidgetOpenIntent(intent)
        AppLocaleManager.clearPlatformLocaleOverrideIfSet(this)
        requestHighestRefreshRate()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as NicheeApplication).container
        setContent {
            val themeMode by container.libraryPreferences.themeMode
                .collectAsStateWithLifecycle(initialValue = AppThemeMode.ORANGE_DARK)
            val useDarkTheme = shouldUseDarkTheme(themeMode)
            var currentLanguage by remember { mutableStateOf(AppLocaleManager.getLanguage(this)) }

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

            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val localizedResources = remember(currentLanguage, baseConfig) {
                AppLocaleManager.createLocalizedResources(baseContext, currentLanguage)
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedResources.configuration,
                LocalResources provides localizedResources,
            ) {
                NicheeTheme(themeMode = themeMode) {
                    NicheeApp(
                        container = container,
                        currentLanguage = currentLanguage,
                        openNowPlayingNonce = openNowPlayingNonce,
                        onChangeLanguage = { language ->
                            if (currentLanguage != language) {
                                AppLocaleManager.setLanguage(this@MainActivity, language)
                                currentLanguage = language
                            }
                        },
                    )
                }
            }
        }
    }

    /**
     * Requests the highest native refresh rate (e.g. 120Hz/144Hz on LTPO displays)
     * matching the current display resolution so scrolling and animations run at full smoothness.
     */
    private fun requestHighestRefreshRate() {
        try {
            val activeDisplay: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val currentMode = activeDisplay?.mode ?: return
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (bestMode.modeId != currentMode.modeId) {
                val lp = window.attributes
                lp.preferredDisplayModeId = bestMode.modeId
                window.attributes = lp
            }
        } catch (_: Exception) {
            // Fallback to default display mode on unsupported devices
        }
    }

    private fun handleWidgetOpenIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false) == true) {
            intent.removeExtra(EXTRA_OPEN_NOW_PLAYING)
            openNowPlayingNonce++
        }
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.namnh.nichee.EXTRA_OPEN_NOW_PLAYING"
    }
}
