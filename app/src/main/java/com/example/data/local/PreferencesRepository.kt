package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folioDataStore by preferencesDataStore(name = "folio_preferences")

data class UserPreferences(
    val syncMode: String = "none",
    val localTreeUri: String = "",
    val remoteUrl: String = "",
    val remoteUser: String = "",
    val remotePass: String = "",
    val lastSyncTimestamp: Long = 0L,
    val lastLibrarySync: Long = 0L,
    val lastAudioAttachmentId: Long = 0L,
    val lastEpubAttachmentId: Long = 0L
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val SYNC_MODE = stringPreferencesKey("sync_mode")
        val LOCAL_TREE_URI = stringPreferencesKey("local_tree_uri")
        val REMOTE_URL = stringPreferencesKey("remote_url")
        val REMOTE_USER = stringPreferencesKey("remote_user")
        val REMOTE_PASS = stringPreferencesKey("remote_pass")
        val LAST_SYNC = longPreferencesKey("last_sync_timestamp")
        val LAST_LIBRARY_SYNC = longPreferencesKey("last_library_sync")
        val LAST_AUDIO_ATTACHMENT = longPreferencesKey("last_audio_attachment_id")
        val LAST_EPUB_ATTACHMENT = longPreferencesKey("last_epub_attachment_id")
    }

    val userPreferences: Flow<UserPreferences> = context.folioDataStore.data.map { prefs ->
        UserPreferences(
            syncMode = prefs[Keys.SYNC_MODE] ?: "none",
            localTreeUri = prefs[Keys.LOCAL_TREE_URI] ?: "",
            remoteUrl = prefs[Keys.REMOTE_URL] ?: "",
            remoteUser = prefs[Keys.REMOTE_USER] ?: "",
            remotePass = prefs[Keys.REMOTE_PASS] ?: "",
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L,
            lastLibrarySync = prefs[Keys.LAST_LIBRARY_SYNC] ?: 0L,
            lastAudioAttachmentId = prefs[Keys.LAST_AUDIO_ATTACHMENT] ?: 0L,
            lastEpubAttachmentId = prefs[Keys.LAST_EPUB_ATTACHMENT] ?: 0L
        )
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        context.folioDataStore.edit { it[Keys.LAST_SYNC] = timestamp }
    }

    suspend fun setLocalSyncFolder(treeUri: String) {
        context.folioDataStore.edit {
            it[Keys.SYNC_MODE] = if (treeUri.isBlank()) "none" else "local"
            it[Keys.LOCAL_TREE_URI] = treeUri
        }
    }

    suspend fun setRemoteSync(url: String, user: String, pass: String) {
        context.folioDataStore.edit {
            it[Keys.REMOTE_URL] = url
            it[Keys.REMOTE_USER] = user
            it[Keys.REMOTE_PASS] = pass
            it[Keys.SYNC_MODE] = if (url.isBlank()) "none" else "remote"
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
}
