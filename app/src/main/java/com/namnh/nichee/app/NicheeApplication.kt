package com.namnh.nichee.app

import android.app.Application

class NicheeApplication : Application() {
    val container: AppContainer by lazy { AppContainer(appContext = this) }
}
