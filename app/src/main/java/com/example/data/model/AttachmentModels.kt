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

/**
 * Selects the audiobook track to resume from naturally ordered [tracks].
 * Prefers the in-progress track with the newest [AttachmentEntity.progressUpdatedAt]
 * (breaking ties by later track order for legacy 0L rows). If the newest updated
 * track has finished and a following track exists, resumes at the next track.
 */
fun pickResumeAudioTrack(tracks: List<AttachmentEntity>): AttachmentEntity? {
    if (tracks.isEmpty()) return null
    val inProgress = tracks.filter {
        it.positionMs > 0L && (it.durationMs <= 0L || it.positionMs < it.durationMs)
    }
    if (inProgress.isNotEmpty()) {
        return inProgress.maxWithOrNull(
            compareBy<AttachmentEntity>({ it.progressUpdatedAt }, { tracks.indexOf(it) })
        )
    }
    val finished = tracks.filter {
        it.positionMs > 0L && it.durationMs > 0L && it.positionMs >= it.durationMs
    }
    val latestFinished = finished.maxWithOrNull(
        compareBy<AttachmentEntity>({ it.progressUpdatedAt }, { tracks.indexOf(it) })
    )
    if (latestFinished != null) {
        val idx = tracks.indexOfFirst { it.id == latestFinished.id }
        if (idx in 0 until tracks.lastIndex) return tracks[idx + 1]
    }
    return tracks.first()
}
