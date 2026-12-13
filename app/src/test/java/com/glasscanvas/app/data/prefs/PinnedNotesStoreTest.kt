package com.glasscanvas.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
