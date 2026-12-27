package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folioDataStore by preferencesDataStore(name = "folio_preferences")

data class UserPreferences(
    val localTreeUri: String = "",
    val lastSyncTimestamp: Long = 0L,
    val lastLibrarySync: Long = 0L,
    val lastAudioAttachmentId: Long = 0L,
    val lastEpubAttachmentId: Long = 0L,
    val boostedBookIds: String = ""
) {
    fun isVolumeBoosted(bookId: Long): Boolean =
        bookId > 0L && boostedBookIds.split(',').any { it.trim() == bookId.toString() }
}

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LOCAL_TREE_URI = stringPreferencesKey("local_tree_uri")
        val LAST_SYNC = longPreferencesKey("last_sync_timestamp")
        val LAST_LIBRARY_SYNC = longPreferencesKey("last_library_sync")
        val LAST_AUDIO_ATTACHMENT = longPreferencesKey("last_audio_attachment_id")
        val LAST_EPUB_ATTACHMENT = longPreferencesKey("last_epub_attachment_id")
        val BOOSTED_BOOK_IDS = stringPreferencesKey("boosted_book_ids")
    }

    val userPreferences: Flow<UserPreferences> = context.folioDataStore.data.map { prefs ->
        UserPreferences(
            localTreeUri = prefs[Keys.LOCAL_TREE_URI] ?: "",
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L,
            lastLibrarySync = prefs[Keys.LAST_LIBRARY_SYNC] ?: 0L,
            lastAudioAttachmentId = prefs[Keys.LAST_AUDIO_ATTACHMENT] ?: 0L,
            lastEpubAttachmentId = prefs[Keys.LAST_EPUB_ATTACHMENT] ?: 0L,
            boostedBookIds = prefs[Keys.BOOSTED_BOOK_IDS] ?: ""
        )
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        context.folioDataStore.edit { it[Keys.LAST_SYNC] = timestamp }
    }

    suspend fun setLocalSyncFolder(treeUri: String) {
        context.folioDataStore.edit {
            it[Keys.LOCAL_TREE_URI] = treeUri
        }
    }

    suspend fun setLastLibrarySync(timestamp: Long) {
        context.folioDataStore.edit { it[Keys.LAST_LIBRARY_SYNC] = timestamp }
    }

    suspend fun setLastAudioAttachment(attachmentId: Long) {
        context.folioDataStore.edit { it[Keys.LAST_AUDIO_ATTACHMENT] = attachmentId }
    }

    suspend fun setLastEpubAttachment(attachmentId: Long) {
        context.folioDataStore.edit { it[Keys.LAST_EPUB_ATTACHMENT] = attachmentId }
    }

    suspend fun setBookVolumeBoost(bookId: Long, enabled: Boolean) {
        if (bookId <= 0L) return
        context.folioDataStore.edit { prefs ->
            val ids = (prefs[Keys.BOOSTED_BOOK_IDS] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            if (enabled) ids.add(bookId.toString()) else ids.remove(bookId.toString())
            prefs[Keys.BOOSTED_BOOK_IDS] = ids.joinToString(",")
        }
    }
}
