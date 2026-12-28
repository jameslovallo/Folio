package com.example

import android.app.Application
import androidx.media3.cast.Cast
import androidx.media3.common.util.UnstableApi
import com.example.data.FolioRepository
import com.example.data.local.FolioDatabase
import com.example.data.local.PreferencesRepository

@OptIn(UnstableApi::class)
class FolioApplication : Application() {
    val repository: FolioRepository by lazy {
        val database = FolioDatabase.getInstance(applicationContext)
        val preferencesRepo = PreferencesRepository(applicationContext)
        FolioRepository(
            bookDao = database.bookDao(),
            preferencesRepository = preferencesRepo,
            attachmentDao = database.attachmentDao(),
            appContext = applicationContext
        )
    }

    override fun onCreate() {
        super.onCreate()
        Cast.getSingletonInstance(this).initialize()
    }
}
