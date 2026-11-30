package org.jisr.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TextDao {

    @Query(
        "SELECT id, title, substr(original, 1, 160) AS preview, updatedAt " +
            "FROM texts ORDER BY updatedAt DESC"
    )
    fun observeList(): Flow<List<TextListItem>>

    @Query("SELECT * FROM texts WHERE id = :id")
    suspend fun get(id: Long): TextEntity?

    @Insert
    suspend fun insert(text: TextEntity): Long

    // Never touches corrected or readPosition. A changed text makes any automatic suggestion
    // out of date, so that is cleared.
    @Query("UPDATE texts SET title = :title, original = :original, autoVocalized = NULL, updatedAt = :now WHERE id = :id")
    suspend fun updateContent(id: Long, title: String, original: String, now: Long)

    // Stores an automatic تَشْكِيل suggestion. Does not change updatedAt or the original.
    @Query("UPDATE texts SET autoVocalized = :suggestion WHERE id = :id")
    suspend fun setAutoVocalized(id: Long, suggestion: String?)

    // Does not change updatedAt, so reading does not reorder the list.
    @Query("UPDATE texts SET readPosition = :position WHERE id = :id")
    suspend fun setReadPosition(id: Long, position: Int)

    @Query("DELETE FROM texts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM texts WHERE TRIM(title) = '' AND TRIM(original) = ''")
    suspend fun deleteBlank()

    @Query("SELECT * FROM pronunciations ORDER BY language, written")
    fun observePronunciations(): Flow<List<PronunciationEntry>>

    @Query("SELECT * FROM pronunciations")
    suspend fun pronunciations(): List<PronunciationEntry>

    @Insert
    suspend fun addPronunciation(entry: PronunciationEntry): Long

    @Query("DELETE FROM pronunciations WHERE id = :id")
    suspend fun deletePronunciation(id: Long)
}
