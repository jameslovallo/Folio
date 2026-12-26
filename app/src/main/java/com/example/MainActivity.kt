package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FolioRepository
import com.example.data.local.FolioDatabase
import com.example.data.local.PreferencesRepository
import com.example.ui.FolioApp
import com.example.ui.FolioViewModel
import com.example.ui.theme.FolioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        com.example.data.FolioHttpCache.install(applicationContext)
        com.example.data.FolioImageLoader.install(applicationContext)

        val database = FolioDatabase.getInstance(applicationContext)
        val preferencesRepo = PreferencesRepository(applicationContext)
        val repository = FolioRepository(
            bookDao = database.bookDao(),
            preferencesRepository = preferencesRepo
        )

        setContent {
            val folioViewModel: FolioViewModel = viewModel(
                factory = FolioViewModel.Factory(repository)
            )
            val preferences by folioViewModel.userPreferences.collectAsStateWithLifecycle()

            FolioTheme(
                themeMode = preferences.themeMode,
                dynamicColor = preferences.dynamicColorEnabled
            ) {
                FolioApp(viewModel = folioViewModel)
            }
        }
    }
}
