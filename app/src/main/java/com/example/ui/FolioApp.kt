package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.BookEntity
import com.example.data.model.SearchFilter
import com.example.ui.screens.BookEditorSheet
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StoryGraphSyncScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FolioTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    LIBRARY(R.string.nav_library, Icons.Rounded.LocalLibrary, Icons.Outlined.LocalLibrary, "nav_library"),
    DISCOVER(R.string.nav_discover, Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_discover"),
    INSIGHTS(R.string.nav_insights, Icons.Rounded.BarChart, Icons.Outlined.BarChart, "nav_insights"),
    SYNC(R.string.nav_sync, Icons.Rounded.Sync, Icons.Outlined.Sync, "nav_sync")
}

@Composable
fun FolioApp(viewModel: FolioViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val previewDescription by viewModel.previewDescription.collectAsStateWithLifecycle()
    val isLoadingDescription by viewModel.isLoadingDescription.collectAsStateWithLifecycle()
    val lastImportResult by viewModel.lastImportResult.collectAsStateWithLifecycle()
    val matchSearchState by viewModel.matchSearchState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(FolioTab.LIBRARY) }
    var editorVisible by remember { mutableStateOf(false) }
    var editingBookId by remember { mutableStateOf<Long?>(null) }
    val activeEditingBook = remember(editingBookId, libraryState.allBooks) {
        editingBookId?.let { id -> libraryState.allBooks.find { it.id == id } }
    }

    // Zero-permission SAF launchers for StoryGraph CSV import & export
    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!content.isNullOrBlank()) {
                    viewModel.importCsvText(content)
                } else {
                    snackbarHostState.showSnackbar("Could not read selected CSV file.")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.generateExportCsv()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                        true
                    }.getOrDefault(false)
                }
                snackbarHostState.showSnackbar(
                    if (ok) "Exported StoryGraph CSV successfully" else "Failed to save CSV file"
                )
            }
        }
    }

    val launchImport = {
        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
    }
    val launchExport = {
        exportCsvLauncher.launch("storygraph_folio_export.csv")
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = if (event.undoBook != null) "Undo" else null,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed && event.undoBook != null) {
                        viewModel.restoreBook(event.undoBook)
                    }
                }
                is UiEvent.CsvReadyToShare -> {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_SUBJECT, "StoryGraph Library Export")
                        putExtra(Intent.EXTRA_TEXT, event.csvContent)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(sendIntent, "Share StoryGraph CSV"))
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentTab == FolioTab.LIBRARY && libraryState.allBooks.isNotEmpty()) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingBookId = null
                            editorVisible = true
                        },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("Add Book") },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("fab_add_book")
                    )
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        FolioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        FolioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tab_content"
                    ) { tab ->
                        when (tab) {
                            FolioTab.LIBRARY -> LibraryScreen(
                                books = libraryState.allBooks,
                                onBookClick = { book ->
                                    viewModel.onBookOpened(book)
                                    editingBookId = book.id
                                    editorVisible = true
                                },
                                onCoverLoadFailed = viewModel::onCoverLoadFailed,
                                onAddManualBook = {
                                    editingBookId = null
                                    editorVisible = true
                                },
                                onImportCsv = launchImport,
                                onNavigateToDiscover = { currentTab = FolioTab.DISCOVER }
                            )

                            FolioTab.DISCOVER -> DiscoverScreen(
                                query = searchQuery,
                                filter = searchFilter,
                                searchState = searchState,
                                existingBooks = libraryState.allBooks,
                                previewDescription = previewDescription,
                                isLoadingDescription = isLoadingDescription,
                                onQueryChange = viewModel::onSearchQueryChange,
                                onFilterChange = viewModel::setSearchFilter,
                                onSubmitSearch = viewModel::submitSearch,
                                onLoadWorkDescription = viewModel::loadWorkDescription,
                                onAddResult = viewModel::addSearchResult
                            )

                            FolioTab.INSIGHTS -> InsightsScreen(
                                insights = libraryState.insights,
                                onSelectFilterAndOpenLibrary = { filter ->
                                    viewModel.setMoodFilter(null)
                                    viewModel.setLibraryFilter(filter)
                                    currentTab = FolioTab.LIBRARY
                                },
                                onSelectMoodAndOpenLibrary = { mood ->
                                    viewModel.setMoodFilter(mood)
                                    currentTab = FolioTab.LIBRARY
                                },
                                onImportCsv = launchImport,
                                onNavigateToDiscover = { currentTab = FolioTab.DISCOVER }
                            )

                            FolioTab.SYNC -> StoryGraphSyncScreen(
                                bookCount = libraryState.allBooks.size,
                                isImporting = libraryState.isImporting,
                                lastImportResult = lastImportResult,
                                preferences = preferences,
                                onImportCsvFile = launchImport,
                                onPasteCsvImport = viewModel::importCsvText,
                                onExportCsvFile = launchExport,
                                onShareCsv = viewModel::shareExportCsv,
                                onDismissImportResult = viewModel::dismissImportResult,
                                onDynamicColorChange = viewModel::setDynamicColor,
                                onThemeModeChange = viewModel::setThemeMode,
                                onClearLibrary = viewModel::clearLibrary
                            )
                        }
                    }
                }
            }
        }
    }

    if (editorVisible) {
        BookEditorSheet(
            initialBook = activeEditingBook,
            matchSearchState = matchSearchState,
            onDismiss = {
                viewModel.clearMatchSearch()
                editorVisible = false
                editingBookId = null
            },
            onStatusChange = { book, status ->
                viewModel.updateReadingStatus(book, status)
            },
            onProgressChange = { book, delta ->
                viewModel.incrementProgress(book, delta)
            },
            onLookupSeries = { book, onComplete ->
                viewModel.lookupSeriesForBook(book, onComplete)
            },
            onSearchMatchCandidates = viewModel::searchMatchCandidates,
            onClearMatchSearch = viewModel::clearMatchSearch,
            onApplyMatch = { book, match ->
                viewModel.applyMatchToBook(book, match)
            },
            onSaveSeriesManual = { book, seriesName, seriesOrder ->
                viewModel.updateBookSeriesManual(book, seriesName, seriesOrder)
            },
            onExploreAuthor = { author ->
                viewModel.clearMatchSearch()
                editorVisible = false
                editingBookId = null
                currentTab = FolioTab.DISCOVER
                viewModel.searchDiscover(author, SearchFilter.AUTHOR)
            },
            onExploreSeries = { seriesName, seriesId, authorHint ->
                viewModel.clearMatchSearch()
                editorVisible = false
                editingBookId = null
                currentTab = FolioTab.DISCOVER
                viewModel.searchSeries(seriesName, seriesId, authorHint)
            },
            onAddManualBook = { newBook ->
                viewModel.saveBook(newBook) {
                    editorVisible = false
                    editingBookId = null
                }
            },
            onDelete = if (activeEditingBook != null) {
                { target ->
                    viewModel.clearMatchSearch()
                    viewModel.deleteBook(target)
                    editorVisible = false
                    editingBookId = null
                }
            } else {
                null
            }
        )
    }
}
