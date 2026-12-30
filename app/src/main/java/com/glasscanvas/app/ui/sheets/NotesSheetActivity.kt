package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.prefs.NoteCheckItem
import com.glasscanvas.app.data.prefs.NoteDraft
import com.glasscanvas.app.data.prefs.PinnedNote
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NotesSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    /** What is in the editor right now, or `null` when nothing is being written. */
    private var currentDraft: NoteDraft? = null
    private var isDraftLoaded = false

    override fun onPause() {
        // This sheet is destroyed as soon as it is left, so store the text before that happens.
        persistDraft()
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    private fun persistDraft() {
        if (!isDraftLoaded) return
        val draft = currentDraft
        app.applicationScope.launch { app.pinnedNotesStore.saveDraft(draft) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val notes by app.pinnedNotesStore.notesFlow.collectAsState(initial = emptyList())
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val scope = rememberCoroutineScope()

            var isComposing by rememberSaveable { mutableStateOf(false) }
            var isSaving by remember { mutableStateOf(false) }
            var editingId by rememberSaveable { mutableStateOf<String?>(null) }
            var titleDraft by rememberSaveable { mutableStateOf("") }
            var bodyDraft by rememberSaveable { mutableStateOf("") }
            var checklistDraft by rememberSaveable { mutableStateOf("") }

            // The note deleted last and the place it had in the list.
            var deletedNote by remember { mutableStateOf<IndexedValue<PinnedNote>?>(null) }
            LaunchedEffect(deletedNote) {
                if (deletedNote != null) {
                    delay(UNDO_VISIBLE_MS)
                    deletedNote = null
                }
            }

            LaunchedEffect(Unit) {
                val stored = app.pinnedNotesStore.loadDraft()
                if (stored != null && !isComposing) {
                    editingId = stored.editingId
                    titleDraft = stored.title
                    bodyDraft = stored.body
                    checklistDraft = stored.checklist
                    isComposing = true
                    currentDraft = stored
                }
                isDraftLoaded = true
            }

            val draft = if (isComposing) NoteDraft(editingId, titleDraft, bodyDraft, checklistDraft) else null
            SideEffect { currentDraft = draft }
            LaunchedEffect(draft) {
                delay(DRAFT_SAVE_DELAY_MS)
                persistDraft()
            }

            fun resetEditor() {
                editingId = null
                titleDraft = ""
                bodyDraft = ""
                checklistDraft = ""
                isComposing = false
            }

            TranslucentSheetScaffold(
                title = "Pinned Notes",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = if (isComposing) "Cancel" else "+ Note",
                onHeaderAction = {
                    if (isComposing) {
                        resetEditor()
                    } else {
                        isComposing = true
                    }
                }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    if (isComposing) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = sheetInk(),
                            unfocusedTextColor = sheetInk(),
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = sheetInk(0x55 / 255f),
                            focusedLabelColor = accentColor,
                            unfocusedLabelColor = sheetInk(0xB3 / 255f)
                        )
                        OutlinedTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it },
                            label = { Text("Title") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = bodyDraft,
                            onValueChange = { bodyDraft = it },
                            label = { Text("Note body") },
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = checklistDraft,
                            onValueChange = { checklistDraft = it },
                            label = { Text("Checklist (one item per line)") },
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val checkItems = checklistDraft.lines()
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .map { line ->
                                        val done = line.startsWith("[x] ", ignoreCase = true)
                                        val clean = line.removePrefix("[x] ").removePrefix("[X] ").removePrefix("[ ] ").trim()
                                        NoteCheckItem(
                                            id = UUID.randomUUID().toString().take(8),
                                            text = clean,
                                            checked = done
                                        )
                                    }
                                val note = PinnedNote(
                                    id = editingId ?: "note-${UUID.randomUUID().toString().take(8)}",
                                    title = titleDraft.trim().ifBlank { "Quick Note" },
                                    body = bodyDraft.trim(),
                                    checklist = checkItems
                                )
                                isSaving = true
                                scope.launch {
                                    // Finish the write even if the sheet closes meanwhile.
                                    val saved = app.applicationScope.async {
                                        app.pinnedNotesStore.upsertNote(note)
                                    }.await()
                                    isSaving = false
                                    if (saved) resetEditor() else showSaveFailed()
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Note", color = LocalSheetColors.current.onAccent, fontWeight = FontWeight.Bold)
                        }
                    }

                    deletedNote?.let { (index, note) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(sheetInk(0x1E / 255f), RoundedCornerShape(14.dp))
                                .padding(start = 12.dp)
                        ) {
                            Text(
                                text = "Deleted “${note.title}”",
                                color = sheetInk(),
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                deletedNote = null
                                app.applicationScope.launch { app.pinnedNotesStore.restoreNote(note, index) }
                            }) {
                                Text("Undo", color = accentColor, fontWeight = FontWeight.Bold, softWrap = false)
                            }
                        }
                    }

                    if (notes.isEmpty() && !isComposing) {
                        Text(
                            text = "No pinned notes yet — tap + Note to add a quick note or checklist.",
                            color = sheetInk(0xB3 / 255f),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }

                    notes.forEach { note ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(sheetInk(0x1E / 255f), RoundedCornerShape(14.dp))
                                .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = note.title,
                                    color = sheetInk(),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    editingId = note.id
                                    titleDraft = note.title
                                    bodyDraft = note.body
                                    checklistDraft = note.checklist.joinToString("\n") { item ->
                                        if (item.checked) "[x] ${item.text}" else item.text
                                    }
                                    isComposing = true
                                }) {
                                    Text("Edit", color = accentColor, fontSize = 12.sp)
                                }
                                TextButton(onClick = {
                                    deletedNote = IndexedValue(notes.indexOf(note), note)
                                    app.applicationScope.launch { app.pinnedNotesStore.deleteNote(note.id) }
                                }) {
                                    Text("Delete", color = sheetTone(Color(0xFFFCA5A5)), fontSize = 12.sp)
                                }
                            }
                            if (note.body.isNotBlank()) {
                                Text(text = note.body, color = sheetInk(0xD9 / 255f), fontSize = 13.sp)
                            }
                            note.checklist.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scope.launch {
                                                app.pinnedNotesStore.toggleCheckItem(note.id, item.id)
                                            }
                                        }
                                ) {
                                    Checkbox(
                                        checked = item.checked,
                                        onCheckedChange = {
                                            scope.launch {
                                                app.pinnedNotesStore.toggleCheckItem(note.id, item.id)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = accentColor,
                                            uncheckedColor = sheetInk(0x99 / 255f),
                                            checkmarkColor = LocalSheetColors.current.onAccent
                                        )
                                    )
                                    Text(
                                        text = item.text,
                                        color = if (item.checked) sheetInk(0x88 / 255f) else sheetInk(),
                                        fontSize = 13.sp,
                                        textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val DRAFT_SAVE_DELAY_MS = 400L
        const val UNDO_VISIBLE_MS = 10_000L
    }
}
