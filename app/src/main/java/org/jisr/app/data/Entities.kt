package org.jisr.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved text.
 *
 * The three versions of the Arabic are kept apart on purpose:
 *  - [original]       exactly what the user pasted or typed; the app never rewrites it
 *  - [autoVocalized]  reserved for automatic تَشْكِيل (empty for now)
 *  - [corrected]      reserved for the user's own corrected version (empty for now)
 */
@Entity(tableName = "texts")
data class TextEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val original: String = "",
    val autoVocalized: String? = null,
    val corrected: String? = null,
    /** Where playback stopped (used by the player in a later step). */
    val readPosition: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** What the voice should speak: corrected, else automatic, else original. */
fun TextEntity.spokenText(): String = corrected ?: autoVocalized ?: original

/**
 * Personal pronunciation dictionary ("when you see this, say that").
 * The table exists now so adding the screen later needs no database migration.
 */
@Entity(tableName = "pronunciations")
data class PronunciationEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "ar" or "en" */
    val language: String,
    val written: String,
    val spoken: String,
)

/** Light row for the list screen, so long texts are not loaded just to show titles. */
data class TextListItem(
    val id: Long,
    val title: String,
    val preview: String,
    val updatedAt: Long,
)
