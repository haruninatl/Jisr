package org.jisr.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.jisr.app.data.JisrDatabase
import org.jisr.app.data.TextEntity
import org.jisr.app.data.TextListItem
import org.jisr.app.importer.ImportException
import org.jisr.app.importer.TextImporter

class TextsViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = JisrDatabase.get(app).textDao()

    val items: Flow<List<TextListItem>> = dao.observeList()

    init {
        // Clears any empty text left behind if the app was closed on a brand-new text.
        viewModelScope.launch { dao.deleteBlank() }
    }

    /** Creates an empty text right away, so the editor always has an id to save into. */
    fun createNew(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = dao.insert(TextEntity(createdAt = now, updatedAt = now))
            onCreated(id)
        }
    }

    /** Imports a file (.txt, .md, .docx or .pdf) as a new saved text. */
    fun importUri(uri: Uri, onDone: (id: Long, warning: String?) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val imported = TextImporter.fromUri(getApplication(), uri)
                val now = System.currentTimeMillis()
                val id = dao.insert(
                    TextEntity(title = imported.title.take(80), original = imported.text, createdAt = now, updatedAt = now)
                )
                onDone(id, imported.warning)
            } catch (e: ImportException) {
                onError(e.message ?: "Could not import the file.")
            } catch (e: Throwable) {
                onError("Could not import the file: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** Saves text shared from another app as a new saved text. */
    fun importShared(subject: String?, text: String, onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val body = text.replace("\r\n", "\n").trim()
            val title = subject?.trim().orEmpty().ifEmpty { body.lineSequence().firstOrNull().orEmpty() }.take(40)
            onDone(dao.insert(TextEntity(title = title, original = body, createdAt = now, updatedAt = now)))
        }
    }

    suspend fun load(id: Long): TextEntity? = dao.get(id)

    /** Autosave while typing. */
    suspend fun save(id: Long, title: String, body: String) {
        val finalTitle = title.trim().ifEmpty {
            body.trim().lineSequence().firstOrNull().orEmpty().take(40)
        }
        dao.updateContent(id, finalTitle, body, System.currentTimeMillis())
    }

    /** Runs in the ViewModel's scope so it finishes even after the editor has closed. */
    fun saveAndCleanup(id: Long, title: String, body: String, changed: Boolean) {
        viewModelScope.launch {
            if (changed) save(id, title, body)
            dao.deleteBlank()
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { dao.delete(id) }
    }
}
