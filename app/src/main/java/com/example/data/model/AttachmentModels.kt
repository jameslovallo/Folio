package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

object AttachmentKinds {
    const val EPUB = "epub"
    const val AUDIO = "audio"
}

@Entity(tableName = "attachments")
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val kind: String = AttachmentKinds.EPUB,
    val displayName: String = "",
    val relativePath: String = "",
    val mimeType: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val epubPage: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val progressUpdatedAt: Long = 0L
) {
    val isAudio: Boolean get() = kind == AttachmentKinds.AUDIO
    val isEpub: Boolean get() = kind == AttachmentKinds.EPUB
}
