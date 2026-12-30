package com.glasscanvas.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.glasscanvas.app.data.retryOnStorageFailure
import com.glasscanvas.app.data.storageWrite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.pinnedNotesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "glasscanvas_pinned_notes"
)

@Serializable
data class NoteCheckItem(
    val id: String,
    val text: String,
    val checked: Boolean = false
)

@Serializable
data class PinnedNote(
    val id: String,
    val title: String,
    val body: String = "",
    val checklist: List<NoteCheckItem> = emptyList(),
    val pinned: Boolean = true,
    val updatedAtEpochMs: Long = 0L
)

/** Text typed into the note editor that has not been saved as a note yet. */
@Serializable
data class NoteDraft(
    val editingId: String? = null,
    val title: String = "",
    val body: String = "",
    val checklist: String = ""
) {
    val isBlank: Boolean get() = title.isBlank() && body.isBlank() && checklist.isBlank()
}

object PinnedNotesReducer {
    fun upsert(notes: List<PinnedNote>, note: PinnedNote, nowEpochMs: Long): List<PinnedNote> {
        val stamped = note.copy(updatedAtEpochMs = nowEpochMs)
        val filtered = notes.filterNot { it.id == note.id }
        return (listOf(stamped) + filtered).sortedWith(
            compareByDescending<PinnedNote> { it.pinned }.thenByDescending { it.updatedAtEpochMs }
        )
    }

    fun toggleCheckItem(
        notes: List<PinnedNote>,
        noteId: String,
        itemId: String,
        nowEpochMs: Long
    ): List<PinnedNote> = notes.map { note ->
        if (note.id != noteId) {
            note
        } else {
            note.copy(
                checklist = note.checklist.map { item ->
                    if (item.id == itemId) item.copy(checked = !item.checked) else item
                },
                updatedAtEpochMs = nowEpochMs
            )
        }
    }

    fun delete(notes: List<PinnedNote>, noteId: String): List<PinnedNote> =
        notes.filterNot { it.id == noteId }

    /** Puts a deleted note back where it was. */
    fun restore(notes: List<PinnedNote>, note: PinnedNote, index: Int): List<PinnedNote> =
        if (notes.any { it.id == note.id }) {
            notes
        } else {
            notes.toMutableList().apply { add(index.coerceIn(0, size), note) }
        }
}

class PinnedNotesStore(
    private val dataStore: DataStore<Preferences>,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(context.applicationContext.pinnedNotesDataStore)

    private val json = Json { ignoreUnknownKeys = true }

    val notesFlow: Flow<List<PinnedNote>> = dataStore.data.map { prefs ->
        prefs[KEY_NOTES_JSON]?.let(::decodeNotes).orEmpty()
    }.retryOnStorageFailure()

    suspend fun upsertNote(note: PinnedNote): Boolean = write { prefs ->
            val current = prefs[KEY_NOTES_JSON]?.let(::decodeNotes).orEmpty()
            val updated = PinnedNotesReducer.upsert(current, note, clockMs())
            prefs[KEY_NOTES_JSON] = json.encodeToString(updated)
    }

    suspend fun toggleCheckItem(noteId: String, itemId: String): Boolean = write { prefs ->
            val current = prefs[KEY_NOTES_JSON]?.let(::decodeNotes).orEmpty()
            val updated = PinnedNotesReducer.toggleCheckItem(current, noteId, itemId, clockMs())
            prefs[KEY_NOTES_JSON] = json.encodeToString(updated)
    }

    suspend fun deleteNote(noteId: String): Boolean = write { prefs ->
            val current = prefs[KEY_NOTES_JSON]?.let(::decodeNotes).orEmpty()
            val updated = PinnedNotesReducer.delete(current, noteId)
            prefs[KEY_NOTES_JSON] = json.encodeToString(updated)
    }

    suspend fun restoreNote(note: PinnedNote, index: Int): Boolean = write { prefs ->
            val current = prefs[KEY_NOTES_JSON]?.let(::decodeNotes).orEmpty()
            prefs[KEY_NOTES_JSON] = json.encodeToString(PinnedNotesReducer.restore(current, note, index))
    }

    suspend fun loadDraft(): NoteDraft? = dataStore.data.first()[KEY_DRAFT_JSON]?.let { raw ->
        runCatching { json.decodeFromString<NoteDraft>(raw) }.getOrNull()?.takeUnless { it.isBlank }
    }

    /** Stores [draft], or clears the stored one when it is `null` or empty. */
    suspend fun saveDraft(draft: NoteDraft?): Boolean = write { prefs ->
            if (draft == null || draft.isBlank) {
                prefs.remove(KEY_DRAFT_JSON)
            } else {
                prefs[KEY_DRAFT_JSON] = json.encodeToString(draft)
            }
    }

    /** Returns false when the disk is full or failing. */
    private suspend fun write(transform: (MutablePreferences) -> Unit): Boolean =
        storageWrite { dataStore.edit { transform(it) } }

    private fun decodeNotes(raw: String): List<PinnedNote> = runCatching {
        json.decodeFromString<List<PinnedNote>>(raw)
    }.getOrDefault(emptyList())

    companion object {
        private val KEY_NOTES_JSON = stringPreferencesKey("pinned_notes_json")
        private val KEY_DRAFT_JSON = stringPreferencesKey("note_draft_json")
    }
}
