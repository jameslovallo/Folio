package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.AttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments ORDER BY addedAt ASC")
    fun observeAll(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE bookId = :bookId ORDER BY addedAt ASC")
    fun observeForBook(bookId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments ORDER BY addedAt ASC")
    suspend fun getAllSnapshot(): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AttachmentEntity?

    @Query("SELECT * FROM attachments WHERE bookId = :bookId AND displayName = :displayName LIMIT 1")
    suspend fun findByBookAndName(bookId: Long, displayName: String): AttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attachment: AttachmentEntity): Long

    @Update
    suspend fun update(attachment: AttachmentEntity)

    @Delete
    suspend fun delete(attachment: AttachmentEntity)

    @Query("DELETE FROM attachments WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)

    @Query("UPDATE attachments SET positionMs = :positionMs, durationMs = :durationMs, progressUpdatedAt = :updatedAt WHERE id = :id")
    suspend fun updateAudioProgress(id: Long, positionMs: Long, durationMs: Long, updatedAt: Long)

    @Query("UPDATE attachments SET epubPage = :page, progressUpdatedAt = :updatedAt WHERE id = :id")
    suspend fun updateEpubPage(id: Long, page: Int, updatedAt: Long)
}
