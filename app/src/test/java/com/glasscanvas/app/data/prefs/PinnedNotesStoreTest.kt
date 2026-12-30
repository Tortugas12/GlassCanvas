package com.glasscanvas.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinnedNotesStoreTest {

    @Test
    fun `upsert toggleCheckItem and delete manage pinned notes cleanly`() {
        val note1 = PinnedNote(
            id = "n1",
            title = "Groceries",
            body = "Pick up after work",
            checklist = listOf(
                NoteCheckItem("c1", "Milk", checked = false),
                NoteCheckItem("c2", "Coffee", checked = false)
            ),
            pinned = true
        )
        val note2 = PinnedNote(
            id = "n2",
            title = "Ideas",
            body = "OLED theme",
            pinned = false
        )

        var list = PinnedNotesReducer.upsert(emptyList(), note2, nowEpochMs = 100L)
        list = PinnedNotesReducer.upsert(list, note1, nowEpochMs = 200L)
        assertEquals(listOf("n1", "n2"), list.map { it.id })

        list = PinnedNotesReducer.toggleCheckItem(list, noteId = "n1", itemId = "c1", nowEpochMs = 300L)
        val updatedN1 = list.first { it.id == "n1" }
        assertTrue(updatedN1.checklist.first { it.id == "c1" }.checked)
        assertFalse(updatedN1.checklist.first { it.id == "c2" }.checked)

        list = PinnedNotesReducer.delete(list, noteId = "n2")
        assertEquals(listOf("n1"), list.map { it.id })
    }

    private class InMemoryPreferences : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    @Test
    fun `draft is stored restored and cleared without touching notes`() = runTest {
        val store = PinnedNotesStore(InMemoryPreferences()) { 1L }
        assertNull(store.loadDraft())

        val draft = NoteDraft(editingId = "n1", title = "Half", body = "written", checklist = "a\nb")
        store.saveDraft(draft)
        store.upsertNote(PinnedNote(id = "n2", title = "Kept"))
        assertEquals(draft, store.loadDraft())

        store.saveDraft(null)
        assertNull(store.loadDraft())
        assertEquals(listOf("n2"), store.notesFlow.first().map { it.id })
    }

    @Test
    fun `an empty draft is not kept`() = runTest {
        val store = PinnedNotesStore(InMemoryPreferences()) { 1L }
        store.saveDraft(NoteDraft(title = "something"))
        store.saveDraft(NoteDraft(title = " "))
        assertNull(store.loadDraft())
    }

    @Test
    fun `restore puts a deleted note back in its place once`() {
        val notes = listOf("a", "b", "c").map { PinnedNote(id = it, title = it) }
        val remaining = PinnedNotesReducer.delete(notes, "b")

        val restored = PinnedNotesReducer.restore(remaining, notes[1], index = 1)
        assertEquals(notes, restored)
        assertEquals(notes, PinnedNotesReducer.restore(restored, notes[1], index = 1))
        assertEquals(listOf(notes[1]), PinnedNotesReducer.restore(emptyList(), notes[1], index = 5))
    }
}
