package com.example

import android.app.Application
import androidx.media3.cast.Cast
import androidx.media3.common.util.UnstableApi

@OptIn(UnstableApi::class)
class FolioApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Cast.getSingletonInstance(this).initialize()
    }
}
