package com.kotoplay.app.data.repository

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import com.kotoplay.app.data.db.AnkiWordEntity
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.domain.japanese.AnkiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Read-only importer backed by AnkiDroid's ContentProvider API. It only calls query(); it never
 * inserts, updates, or deletes anything in the AnkiDroid collection.
 */
class AnkiDroidRepository(private val db: KotoDatabase) {

    suspend fun sync(
        contentResolver: ContentResolver,
        deck: String,
        field: String
    ): AnkiImportResult = withContext(Dispatchers.IO) {
        val cardsByNote = queryCards(contentResolver, deck)
        if (cardsByNote.isEmpty()) {
            return@withContext AnkiImportResult(
                0,
                0,
                "Nenhum cartão encontrado. Abra e sincronize o AnkiDroid; confira também o nome do baralho."
            )
        }

        val noteIds = cardsByNote.keys.toList()
        val notes = queryNotes(contentResolver, noteIds)
        if (notes.size != noteIds.size) {
            throw IOException("A coleção do AnkiDroid mudou durante a leitura; tente sincronizar novamente.")
        }
        val modelFields = queryModelFields(contentResolver)
        val deckNames = queryDeckNames(contentResolver)
        val words = LinkedHashMap<String, AnkiWordEntity>()
        var skipped = 0

        for ((noteId, note) in notes) {
            val fieldsForModel = modelFields[note.modelId].orEmpty()
            val mappedFields = selectAnkiNoteFields(fieldsForModel, note.fields)
            val expression = if (field.isBlank()) {
                mappedFields.expression
            } else {
                val fieldIndex = selectAnkiDroidFieldIndex(fieldsForModel, field)
                cleanAnkiExpression(note.fields.getOrNull(fieldIndex).orEmpty())
            }
            if (expression.isBlank() || !containsJapanese(expression)) {
                skipped++
                continue
            }

            val card = cardsByNote[noteId]
                ?.maxByOrNull { stateRank(it.state) }
                ?: continue
            val entry = AnkiWordEntity(
                expression = expression,
                reading = mappedFields.reading,
                state = card.state.name,
                intervalDays = card.intervalDays,
                reps = card.reps,
                lapses = card.lapses,
                deckName = deckNames[card.deckId].orEmpty()
            )
            val existing = words[expression]
            if (existing == null || stateRank(entry.state) > stateRank(existing.state)) {
                words[expression] = entry
            }
        }

        if (words.isEmpty()) {
            return@withContext AnkiImportResult(
                0,
                skipped,
                "Nenhuma expressão encontrada. Verifique o campo japonês escolhido."
            )
        }

        // Do not touch the local database until all AnkiDroid data has been read successfully.
        db.withTransaction {
            words.values.toList().chunked(500).forEach { batch ->
                db.ankiWordDao().insertAll(batch)
            }
        }
        AnkiImportResult(
            words.size,
            skipped,
            "Sincronizadas ${words.size} expressões do AnkiDroid; $skipped notas sem o campo. A coleção do AnkiDroid não foi alterada."
        )
    }

    private fun queryCards(
        resolver: ContentResolver,
        deck: String
    ): Map<Long, List<CardRecord>> {
        val projection = arrayOf(
            CardColumns.NOTE_ID,
            CardColumns.DECK_ID,
            CardColumns.TYPE,
            CardColumns.QUEUE,
            CardColumns.INTERVAL,
            CardColumns.REPS,
            CardColumns.LAPSES
        )
        val cursor = resolver.query(
            CARDS_URI,
            projection,
            buildAnkiDroidDeckQuery(deck),
            null,
            null
        ) ?: throw IOException("O AnkiDroid não retornou a lista de cartões.")

        return cursor.use { rows ->
            val noteIdIndex = rows.getColumnIndexOrThrow(CardColumns.NOTE_ID)
            val deckIdIndex = rows.getColumnIndexOrThrow(CardColumns.DECK_ID)
            val typeIndex = rows.getColumnIndexOrThrow(CardColumns.TYPE)
            val queueIndex = rows.getColumnIndexOrThrow(CardColumns.QUEUE)
            val intervalIndex = rows.getColumnIndexOrThrow(CardColumns.INTERVAL)
            val repsIndex = rows.getColumnIndexOrThrow(CardColumns.REPS)
            val lapsesIndex = rows.getColumnIndexOrThrow(CardColumns.LAPSES)
            val grouped = LinkedHashMap<Long, MutableList<CardRecord>>()

            while (rows.moveToNext()) {
                val noteId = rows.getLong(noteIdIndex)
                if (noteId <= 0L) continue
                val card = CardRecord(
                    deckId = rows.getLong(deckIdIndex),
                    state = AnkiState.classify(
                        type = rows.getInt(typeIndex),
                        queue = rows.getInt(queueIndex),
                        ivl = rows.getInt(intervalIndex)
                    ),
                    intervalDays = rows.getInt(intervalIndex),
                    reps = rows.getInt(repsIndex),
                    lapses = rows.getInt(lapsesIndex)
                )
                grouped.getOrPut(noteId) { ArrayList() }.add(card)
            }
            grouped.mapValues { (_, value) -> value.toList() }
        }
    }

    /** Uses AnkiDroid's notes_v2 endpoint, which supports parameterized SQL selection. */
    private fun queryNotes(
        resolver: ContentResolver,
        noteIds: List<Long>
    ): Map<Long, NoteRecord> {
        val result = LinkedHashMap<Long, NoteRecord>(noteIds.size)
        for (batch in noteIds.chunked(NOTE_QUERY_BATCH_SIZE)) {
            val placeholders = batch.joinToString(",") { "?" }
            val selection = "id IN ($placeholders)"
            val args = batch.map(Long::toString).toTypedArray()
            val cursor = try {
                resolver.query(NOTES_V2_URI, NOTE_PROJECTION, selection, args, null)
            } catch (e: IllegalArgumentException) {
                throw IOException(
                    "Atualize o AnkiDroid: a versão instalada não oferece a API de notas necessária ao KotoPlay.",
                    e
                )
            } ?: throw IOException("O AnkiDroid não retornou notas da coleção.")

            cursor.use { rows ->
                val idIndex = rows.getColumnIndex("id").let { index ->
                    if (index >= 0) index else rows.getColumnIndexOrThrow(NoteColumns.ID)
                }
                val modelIndex = rows.getColumnIndexOrThrow(NoteColumns.MODEL_ID)
                val fieldsIndex = rows.getColumnIndexOrThrow(NoteColumns.FIELDS)
                while (rows.moveToNext()) {
                    result[rows.getLong(idIndex)] = NoteRecord(
                        modelId = rows.getLong(modelIndex),
                        fields = rows.getString(fieldsIndex).orEmpty().split(FIELD_SEPARATOR)
                    )
                }
            }
        }
        return result
    }

    private fun queryModelFields(resolver: ContentResolver): Map<Long, List<String>> {
        val cursor = resolver.query(MODELS_URI, MODEL_PROJECTION, null, null, null)
            ?: throw IOException("O AnkiDroid não retornou os tipos de nota.")
        return cursor.use { rows ->
            val idIndex = rows.getColumnIndexOrThrow(NoteColumns.ID)
            val fieldsIndex = rows.getColumnIndexOrThrow(NoteColumns.FIELD_NAMES)
            buildMap {
                while (rows.moveToNext()) {
                    val modelId = rows.getLong(idIndex)
                    val names = rows.getString(fieldsIndex).orEmpty().split(FIELD_SEPARATOR)
                    put(modelId, names)
                }
            }
        }
    }

    private fun queryDeckNames(resolver: ContentResolver): Map<Long, String> {
        val cursor = resolver.query(DECKS_URI, DECK_PROJECTION, null, null, null)
            ?: throw IOException("O AnkiDroid não retornou a lista de baralhos.")
        return cursor.use { rows ->
            val idIndex = rows.getColumnIndexOrThrow(DeckColumns.ID)
            val nameIndex = rows.getColumnIndexOrThrow(DeckColumns.NAME)
            buildMap {
                while (rows.moveToNext()) {
                    put(rows.getLong(idIndex), rows.getString(nameIndex).orEmpty())
                }
            }
        }
    }

    private data class CardRecord(
        val deckId: Long,
        val state: AnkiState,
        val intervalDays: Int,
        val reps: Int,
        val lapses: Int
    )

    private data class NoteRecord(
        val modelId: Long,
        val fields: List<String>
    )

    private object CardColumns {
        const val NOTE_ID = "note_id"
        const val DECK_ID = "deck_id"
        const val TYPE = "type"
        const val QUEUE = "queue"
        const val INTERVAL = "interval"
        const val REPS = "reps"
        const val LAPSES = "lapses"
    }

    private object NoteColumns {
        const val ID = "_id"
        const val MODEL_ID = "mid"
        const val FIELDS = "flds"
        const val FIELD_NAMES = "field_names"
    }

    private object DeckColumns {
        const val ID = "deck_id"
        const val NAME = "deck_name"
    }

    companion object {
        const val ANKIDROID_PACKAGE = "com.ichi2.anki"
        const val READ_PERMISSION = "$ANKIDROID_PACKAGE.permission.READ_WRITE_DATABASE"

        private const val NOTE_QUERY_BATCH_SIZE = 300
        private const val FIELD_SEPARATOR = '\u001f'
        private val AUTHORITY_URI = Uri.parse("content://$ANKIDROID_PACKAGE.flashcards")
        private val CARDS_URI = Uri.withAppendedPath(AUTHORITY_URI, "cards")
        private val NOTES_V2_URI = Uri.withAppendedPath(AUTHORITY_URI, "notes_v2")
        private val MODELS_URI = Uri.withAppendedPath(AUTHORITY_URI, "models")
        private val DECKS_URI = Uri.withAppendedPath(AUTHORITY_URI, "decks")
        private val NOTE_PROJECTION = arrayOf(NoteColumns.ID, NoteColumns.MODEL_ID, NoteColumns.FIELDS)
        private val MODEL_PROJECTION = arrayOf(NoteColumns.ID, NoteColumns.FIELD_NAMES)
        private val DECK_PROJECTION = arrayOf(DeckColumns.ID, DeckColumns.NAME)
    }
}

internal fun buildAnkiDroidDeckQuery(deck: String): String? {
    val name = deck.trim()
    if (name.isEmpty()) return null
    val escaped = name.replace("\\", "\\\\").replace("\"", "\\\"")
    return "deck:\"$escaped\""
}

internal fun selectAnkiDroidFieldIndex(fieldNames: List<String>, requestedField: String): Int {
    if (fieldNames.isEmpty()) return if (requestedField.isBlank()) 0 else -1
    if (requestedField.isBlank()) return 0
    return fieldNames.indexOfFirst { it.trim().equals(requestedField.trim(), ignoreCase = true) }
}

internal fun cleanAnkiDroidField(raw: String): String = raw
    .replace(Regex("(?i)<br\\s*/?>|</(?:div|p|li)>"), " ")
    .replace(Regex("<[^>]*>"), " ")
    .replace("&nbsp;", " ")
    .replace("&#160;", " ")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace(Regex("\\s+"), " ")
    .trim()

private fun stateRank(state: AnkiState): Int = when (state) {
    AnkiState.MATURE -> 4
    AnkiState.YOUNG -> 3
    AnkiState.LEARNING -> 2
    AnkiState.NEW -> 1
    AnkiState.SUSPENDED -> 0
}

private fun stateRank(state: String): Int = stateRank(AnkiState.fromDb(state))
