package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        com.example.data.FolioHttpCache.install(applicationContext)
        com.example.data.FolioImageLoader.install(applicationContext)

        val database = FolioDatabase.getInstance(applicationContext)
        val preferencesRepo = PreferencesRepository(applicationContext)
        val repository = FolioRepository(
            bookDao = database.bookDao(),
            preferencesRepository = preferencesRepo,
            attachmentDao = database.attachmentDao(),
            appContext = applicationContext
        )

        setContent {
            val folioViewModel: FolioViewModel = viewModel(
                factory = FolioViewModel.Factory(repository)
            )

            FolioTheme {
                FolioApp(viewModel = folioViewModel)
            }
        }
    }
}
