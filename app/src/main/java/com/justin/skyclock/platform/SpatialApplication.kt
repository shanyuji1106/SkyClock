package com.justin.skyclock.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.justin.skyclock.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
