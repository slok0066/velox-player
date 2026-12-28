package com.velox.player

import android.app.Application
import com.velox.player.nativebridge.VeloxCore

class VeloxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        VeloxCore.initialize(filesDir.absolutePath)
    }
}
