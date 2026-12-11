package com.kotoplay.app.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.github.luben.zstd.ZstdInputStream
import com.kotoplay.app.data.db.AnkiWordEntity
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.domain.japanese.AnkiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.zip.ZipInputStream

data class AnkiImportResult(
    val imported: Int,
    val skipped: Int,
    val message: String
)

class AnkiRepository(
    private val context: Context,
    private val db: KotoDatabase
) {
    private companion object {
        const val MAX_COLLECTION_COMPRESSED_BYTES = 256L * 1024 * 1024
        const val MAX_COLLECTION_UNCOMPRESSED_BYTES = 512L * 1024 * 1024
    }

    val wordsFlow: Flow<List<AnkiWordEntity>> = db.ankiWordDao().observeAll()
    val countFlow: Flow<Int> = db.ankiWordDao().observeCount()

    suspend fun count(): Int = db.ankiWordDao().count()

    suspend fun countsByState(): Map<AnkiState, Int> = withContext(Dispatchers.IO) {
        val rows = db.ankiWordDao().countsByState()
        val map = mutableMapOf<AnkiState, Int>()
        for (r in rows) {
            map[AnkiState.fromDb(r.state)] = r.count
        }
        map
    }

    /** Mapa expressão/leitura -> estado para colorir a legenda. */
    suspend fun knowledgeMap(expressions: Collection<String>): Map<String, AnkiState> =
        withContext(Dispatchers.IO) {
            val queryKeys = expressions.flatMap(::ankiLookupAliases).distinct()
            if (queryKeys.isEmpty()) return@withContext emptyMap()

            // Cada chave ocupa dois parâmetros na consulta (expression OR reading).
            val rows = queryKeys.chunked(400)
                .flatMap { db.ankiWordDao().findByExpressionsOrReadings(it) }
                .distinctBy { it.id }
            val expressionStates = HashMap<String, AnkiState>(rows.size * 2)
            val readingStates = HashMap<String, AnkiState>(rows.size * 2)

            fun addAliases(target: MutableMap<String, AnkiState>, key: String, state: AnkiState) {
                for (alias in ankiLookupAliases(key)) {
                    val previous = target[alias]
                    if (previous == null || ankiStatePriority(state) > ankiStatePriority(previous)) {
                        target[alias] = state
                    }
                }
            }

            for (row in rows) {
                val state = AnkiState.fromDb(row.state)
                addAliases(expressionStates, row.expression, state)
                addAliases(readingStates, row.reading, state)
            }

            // Exact expression matches take precedence over ambiguous homophones.
            readingStates.putAll(expressionStates)
            readingStates
        }

    private fun ankiStatePriority(state: AnkiState): Int = when (state) {
        AnkiState.MATURE -> 5
        AnkiState.YOUNG -> 4
        AnkiState.LEARNING -> 3
        AnkiState.NEW -> 2
        AnkiState.SUSPENDED -> 1
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        db.ankiWordDao().clearAll()
    }

    /**
     * Importa um arquivo do Anki. Suporta:
     * - .apkg/.colpkg (incluindo collection.anki21b compactada em Zstandard)
     * - .anki2/.anki21 (SQLite) e .anki21b (SQLite compactada em Zstandard)
     * - .csv / .tsv / .txt (exportação "Notes in Plain Text" do Anki)
     * - .json (lista de {expression, reading, interval, reps, state})
     */
    suspend fun importFile(stream: InputStream, fileName: String): AnkiImportResult =
        withContext(Dispatchers.IO) {
            val lower = fileName.lowercase(Locale.ROOT)
            val bytes = stream.readBytes()
            if (bytes.isEmpty()) return@withContext AnkiImportResult(0, 0, "Arquivo vazio")

            val entities: List<AnkiWordEntity> = when {
                lower.endsWith(".json") -> parseJson(bytes.toString(Charsets.UTF_8))
                lower.endsWith(".csv") || lower.endsWith(".tsv") || lower.endsWith(".txt") ->
                    parseDelimited(bytes.toString(Charsets.UTF_8))
                lower.endsWith(".anki2") || lower.endsWith(".anki21") -> parseAnki2Bytes(bytes)
                lower.endsWith(".anki21b") -> parseZstdCollectionBytes(bytes)
                lower.endsWith(".apkg") || lower.endsWith(".colpkg") -> parseApkgBytes(bytes)
                // Sem extensão conhecida: tenta JSON, depois delimitado, depois apkg
                else -> runCatching { parseJson(bytes.toString(Charsets.UTF_8)) }
                    .getOrElse { runCatching { parseDelimited(bytes.toString(Charsets.UTF_8)) }.getOrElse { parseApkgBytes(bytes) } }
            }

            if (entities.isEmpty()) {
                return@withContext AnkiImportResult(
                    0, 0,
                    "Nenhuma palavra japonesa encontrada. Verifique se o pacote contém notas de vocabulário ou importe uma exportação .txt/.csv."
                )
            }

            // Insere em lotes para não travar em coleções grandes
            var imported = 0
            entities.chunked(500).forEach { batch ->
                db.ankiWordDao().insertAll(batch)
                imported += batch.size
            }
            AnkiImportResult(imported, 0, "Importadas $imported palavras do Anki")
        }

    // ---------- JSON ----------

    private fun parseJson(text: String): List<AnkiWordEntity> {
        val trimmed = text.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = JSONArray(trimmed)
        val out = ArrayList<AnkiWordEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val expr = firstNonBlank(
                obj.optString("expression"), obj.optString("word"),
                obj.optString("japanese"), obj.optString("front"), obj.optString("jp")
            )
            if (expr.isBlank()) continue
            val reading = firstNonBlank(
                obj.optString("reading"), obj.optString("kana"),
                obj.optString("furigana"), obj.optString("back")
            )
            val interval = obj.optInt("interval", obj.optInt("ivl", 0))
            val reps = obj.optInt("reps", obj.optInt("repetitions", 0))
            val stateStr = obj.optString("state", "")
            val state = if (stateStr.isNotBlank()) {
                AnkiState.fromDb(stateStr)
            } else {
                AnkiState.classifyFromInterval(interval, reps)
            }
            out.add(
                AnkiWordEntity(
                    expression = cleanAnkiExpression(expr),
                    reading = cleanField(reading),
                    state = state.name,
                    intervalDays = interval,
                    reps = reps,
                    lapses = obj.optInt("lapses", 0),
                    deckName = obj.optString("deck", "")
                )
            )
        }
        return out
    }

    // ---------- CSV / TSV / TXT (exportação de texto do Anki) ----------

    private fun parseDelimited(text: String): List<AnkiWordEntity> {
        val lines = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()

        // Detecta delimitador pela primeira linha
        val first = lines.first()
        val delim = when {
            '\t' in first -> '\t'
            ';' in first -> ';'
            ',' in first -> ','
            else -> '\t'
        }

        val out = ArrayList<AnkiWordEntity>()
        var startIdx = 0
        // Cabeçalho opcional
        val lowerFirst = first.lowercase(Locale.ROOT)
        if ("expression" in lowerFirst || "word" in lowerFirst || "japanese" in lowerFirst || "front" in lowerFirst) {
            startIdx = 1
        }

        for (i in startIdx until lines.size) {
            val cols = splitDelimited(lines[i], delim)
            if (cols.isEmpty()) continue
            val noteFields = selectAnkiNoteFields(emptyList(), cols)
            val expr = noteFields.expression
            if (expr.isBlank()) continue
            val reading = noteFields.reading
            // Tenta achar intervalo/reps em colunas numéricas extras
            var interval = 0
            var reps = 0
            for (c in cols.drop(2)) {
                val n = c.trim().toIntOrNull()
                if (n != null) {
                    if (interval == 0 && n in 0..3650) interval = n
                    else if (reps == 0 && n in 0..10000) reps = n
                }
            }
            // Sem dados de SRS no TXT, trata como NEW (está no Anki, mas sem progresso)
            val state = if (reps > 0 || interval > 0) {
                AnkiState.classifyFromInterval(interval, reps)
            } else {
                AnkiState.NEW
            }
            out.add(
                AnkiWordEntity(
                    expression = expr,
                    reading = reading,
                    state = state.name,
                    intervalDays = interval,
                    reps = reps
                )
            )
        }
        return out
    }

    private fun splitDelimited(line: String, delim: Char): List<String> {
        if (delim == '\t') return line.split('\t')
        // CSV simples com aspas
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delim && !inQuotes -> {
                    out.add(sb.toString()); sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        out.add(sb.toString())
        return out
    }

    // ---------- .apkg (ZIP) ----------

    private fun parseApkgBytes(bytes: ByteArray): List<AnkiWordEntity> {
        val temporaryFiles = mutableListOf<File>()
        var legacyCollection: File? = null
        var sqlite21Collection: File? = null
        var zstd21Collection: File? = null

        try {
            ZipInputStream(bytes.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                    val maxBytes = when (name) {
                        "collection.anki21b" -> MAX_COLLECTION_COMPRESSED_BYTES
                        "collection.anki21", "collection.anki2" -> MAX_COLLECTION_UNCOMPRESSED_BYTES
                        else -> 0L
                    }
                    if (maxBytes > 0L) {
                        if (entry.size > maxBytes) {
                            throw IllegalArgumentException("A coleção Anki excede o limite de tamanho suportado.")
                        }
                        val extracted = File.createTempFile("koto-anki-collection-", ".tmp", context.cacheDir)
                        temporaryFiles += extracted
                        FileOutputStream(extracted).use { output -> copyLimited(zip, output, maxBytes) }
                        when (name) {
                            "collection.anki21b" -> zstd21Collection = extracted
                            "collection.anki21" -> sqlite21Collection = extracted
                            "collection.anki2" -> legacyCollection = extracted
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            // Prefer the full modern collection. Some packages also carry a tiny legacy
            // placeholder, which can contain only the introductory card.
            val collectionFile = when {
                zstd21Collection != null -> {
                    val expanded = decompressZstdCollection(zstd21Collection!!)
                    temporaryFiles.add(expanded)
                    expanded
                }
                sqlite21Collection != null -> sqlite21Collection
                legacyCollection != null -> legacyCollection
                else -> throw IllegalArgumentException(
                    "Arquivo .apkg sem collection.anki2, collection.anki21 ou collection.anki21b."
                )
            }
            return parseAnki2File(requireNotNull(collectionFile))
        } finally {
            temporaryFiles.forEach { it.delete() }
        }
    }

    private fun parseZstdCollectionBytes(bytes: ByteArray): List<AnkiWordEntity> {
        if (bytes.size.toLong() > MAX_COLLECTION_COMPRESSED_BYTES) {
            throw IllegalArgumentException("A coleção Anki excede o limite de tamanho suportado.")
        }
        val compressed = File.createTempFile("koto-anki-zstd-", ".anki21b", context.cacheDir)
        return try {
            compressed.writeBytes(bytes)
            val collection = decompressZstdCollection(compressed)
            try {
                parseAnki2File(collection)
            } finally {
                collection.delete()
            }
        } finally {
            compressed.delete()
        }
    }

    private fun decompressZstdCollection(compressed: File): File {
        val database = File.createTempFile("koto-anki-expanded-", ".anki2", context.cacheDir)
        try {
            FileInputStream(compressed).use { fileInput ->
                ZstdInputStream(fileInput).use { zstdInput ->
                    FileOutputStream(database).use { output ->
                        copyLimited(zstdInput, output, MAX_COLLECTION_UNCOMPRESSED_BYTES)
                    }
                }
            }
            return database
        } catch (error: Throwable) {
            database.delete()
            throw error
        }
    }

    private fun copyLimited(input: InputStream, output: OutputStream, maxBytes: Long) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            copied += count
            if (copied > maxBytes) {
                throw IllegalArgumentException("A coleção Anki excede o limite de tamanho suportado.")
            }
            output.write(buffer, 0, count)
        }
    }

    private fun patchUnsupportedAnkiCollation(file: File) {
        val source = "COLLATE unicase".toByteArray(Charsets.US_ASCII)
        // SQLite Android does not register Anki's custom `unicase` collation. Replace it
        // with a same-length built-in collation in the temporary copy, not the user's file.
        val replacement = "COLLATE BINARY ".toByteArray(Charsets.US_ASCII)
        check(source.size == replacement.size)

        RandomAccessFile(file, "rw").use { database ->
            val chunkSize = 64 * 1024
            val fileLength = database.length()
            val overlap = source.size - 1
            var offset = 0L
            while (offset < fileLength) {
                val length = minOf(chunkSize.toLong(), fileLength - offset).toInt()
                val chunk = ByteArray(length)
                database.seek(offset)
                database.readFully(chunk)
                val lastStart = chunk.size - source.size
                for (index in 0..lastStart) {
                    val firstByte = chunk[index].toInt() and 0xFF
                    if ((firstByte == 'C'.code || firstByte == 'c'.code) &&
                        matchesAsciiIgnoreCase(chunk, index, source)
                    ) {
                        database.seek(offset + index)
                        database.write(replacement)
                    }
                }
                if (length < chunkSize) break
                offset += (chunkSize - overlap)
            }
        }
    }

    private fun matchesAsciiIgnoreCase(bytes: ByteArray, offset: Int, value: ByteArray): Boolean {
        for (index in value.indices) {
            val actual = bytes[offset + index].toInt() and 0xFF
            val expected = value[index].toInt() and 0xFF
            val lowerActual = if (actual in 'A'.code..'Z'.code) actual + 32 else actual
            val lowerExpected = if (expected in 'A'.code..'Z'.code) expected + 32 else expected
            if (lowerActual != lowerExpected) return false
        }
        return true
    }

    // ---------- .anki2 (SQLite) ----------

    private fun parseAnki2Bytes(bytes: ByteArray): List<AnkiWordEntity> {
        val tmp = File.createTempFile("koto-anki-", ".anki2", context.cacheDir)
        try {
            tmp.writeBytes(bytes)
            return parseAnki2File(tmp)
        } finally {
            tmp.delete()
        }
    }

    private fun parseAnki2File(file: File): List<AnkiWordEntity> {
        patchUnsupportedAnkiCollation(file)
        val dbFile = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            return readAnki2Database(dbFile)
        } finally {
            dbFile.close()
        }
    }

    private fun readAnki2Database(dbFile: SQLiteDatabase): List<AnkiWordEntity> {
        val deckNames = readAnkiDeckNames(dbFile)
        val modelFields = readAnkiModelFields(dbFile)
        val noteFields = HashMap<Long, AnkiNoteFieldValues>()

        dbFile.rawQuery("SELECT id, mid, flds FROM notes", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val modelId = c.getLong(1)
                val flds = if (c.isNull(2)) "" else c.getString(2)
                val selected = selectAnkiNoteFields(
                    modelFields[modelId].orEmpty(),
                    flds.split('\u001F')
                )
                if (selected.expression.isNotBlank()) noteFields[id] = selected
            }
        }
        if (noteFields.isEmpty()) return emptyList()

        val out = ArrayList<AnkiWordEntity>()
        dbFile.rawQuery(
            "SELECT nid, did, type, queue, ivl, reps, lapses FROM cards",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val note = noteFields[c.getLong(0)] ?: continue
                val did = c.getLong(1)
                val type = c.getInt(2)
                val queue = c.getInt(3)
                val ivl = c.getInt(4)
                val reps = c.getInt(5)
                val lapses = c.getInt(6)
                val state = AnkiState.classify(type, queue, ivl)
                out += AnkiWordEntity(
                    expression = note.expression,
                    reading = note.reading,
                    state = state.name,
                    intervalDays = ivl.coerceAtLeast(0),
                    reps = reps,
                    lapses = lapses,
                    deckName = deckNames[did].orEmpty()
                )
            }
        }

        // If a note has multiple cards, keep the most advanced active card state.
        return out.groupBy { it.expression }
            .values
            .map { group ->
                group.maxWithOrNull(
                    compareBy<AnkiWordEntity> { ankiStatePriority(AnkiState.fromDb(it.state)) }
                        .thenBy { it.intervalDays }
                        .thenBy { it.reps }
                ) ?: group.first()
            }
    }

    private fun readAnkiDeckNames(dbFile: SQLiteDatabase): Map<Long, String> {
        val names = HashMap<Long, String>()
        if (sqliteTableExists(dbFile, "decks")) {
            runCatching {
                dbFile.rawQuery("SELECT id, name FROM decks", null).use { c ->
                    while (c.moveToNext()) names[c.getLong(0)] = c.getString(1).orEmpty()
                }
            }
        }
        if (names.isNotEmpty()) return names

        // Anki versions before the normalized schema store decks as JSON in col.
        runCatching {
            dbFile.rawQuery("SELECT decks FROM col LIMIT 1", null).use { c ->
                if (c.moveToFirst()) {
                    val json = c.getString(0)
                    if (!json.isNullOrBlank()) {
                        val obj = JSONObject(json)
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val name = obj.optJSONObject(key)?.optString("name").orEmpty()
                            key.toLongOrNull()?.let { names[it] = name }
                        }
                    }
                }
            }
        }
        return names
    }

    private fun readAnkiModelFields(dbFile: SQLiteDatabase): Map<Long, List<String>> {
        val byModel = HashMap<Long, MutableMap<Int, String>>()
        if (sqliteTableExists(dbFile, "fields")) {
            runCatching {
                dbFile.rawQuery("SELECT ntid, ord, name FROM fields ORDER BY ntid, ord", null).use { c ->
                    while (c.moveToNext()) {
                        byModel.getOrPut(c.getLong(0)) { sortedMapOf() }[c.getInt(1)] = c.getString(2).orEmpty()
                    }
                }
            }
        }
        if (byModel.isNotEmpty()) return byModel.mapValues { (_, fields) -> fields.toSortedMap().values.toList() }

        // Legacy collections have their model definitions in col.models JSON.
        val legacy = HashMap<Long, List<String>>()
        runCatching {
            dbFile.rawQuery("SELECT models FROM col LIMIT 1", null).use { c ->
                if (c.moveToFirst()) {
                    val json = c.getString(0)
                    if (!json.isNullOrBlank()) {
                        val models = JSONObject(json)
                        val modelKeys = models.keys()
                        while (modelKeys.hasNext()) {
                            val modelKey = modelKeys.next()
                            val model = models.optJSONObject(modelKey) ?: continue
                            val modelId = modelKey.toLongOrNull() ?: model.optLong("id", -1L)
                            if (modelId < 0L) continue
                            val fields = model.optJSONArray("flds") ?: continue
                            val ordered = (0 until fields.length()).mapNotNull { index ->
                                val field = fields.optJSONObject(index) ?: return@mapNotNull null
                                field.optInt("ord", index) to field.optString("name").orEmpty()
                            }.sortedBy { it.first }.map { it.second }
                            legacy[modelId] = ordered
                        }
                    }
                }
            }
        }
        return legacy
    }

    private fun sqliteTableExists(dbFile: SQLiteDatabase, tableName: String): Boolean =
        dbFile.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
            arrayOf(tableName)
        ).use { it.moveToFirst() }

    // ---------- AnkiDroid (ContentProvider, best-effort) ----------

    /**
     * Tenta ler os cards direto do AnkiDroid instalado
     * (content://com.ichi2.anki.flashcards/cards).
     * Retorna mensagem de erro amigável se o AnkiDroid não estiver instalado
     * ou a API não estiver disponível — nesse caso use a importação de arquivo.
     */
    suspend fun syncFromAnkiDroid(): AnkiImportResult = withContext(Dispatchers.IO) {
        val pkg = "com.ichi2.anki"
        val pm = context.packageManager
        val installed = runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
        if (!installed) {
            return@withContext AnkiImportResult(
                0, 0,
                "AnkiDroid não encontrado. Instale o AnkiDroid ou importe um arquivo .apkg/.txt do Anki."
            )
        }
        // A leitura via ContentProvider exige a permissão
        // com.ichi2.anki.permission.READ_WRITE_DATABASE (solicitada na tela).
        // Se não tiver, o query lança SecurityException.
        try {
            val uri = android.net.Uri.parse("content://com.ichi2.anki.flashcards/cards")
            val cursor = context.contentResolver.query(uri, null, null, null, null)
                ?: return@withContext AnkiImportResult(
                    0, 0,
                    "AnkiDroid respondeu vazio. Ative a API do AnkiDroid (Avançado > Ativar API) ou importe um arquivo."
                )
            cursor.use { c ->
                // Colunas variam por versão; tenta as mais comuns
                val cols = c.columnNames.map { it.lowercase() }
                val hasExpr = cols.any { it in listOf("expression", "front", "field", "sfld", "flds") }
                if (!hasExpr) {
                    return@withContext AnkiImportResult(
                        0, 0,
                        "Versão do AnkiDroid sem API de leitura compatível. Use a importação de arquivo .apkg."
                    )
                }
                // Se chegarmos aqui, a API existe — mas o mapeamento de colunas
                // varia muito entre versões. Por segurança, orientamos o arquivo.
                return@withContext AnkiImportResult(
                    0, 0,
                    "AnkiDroid detectado, mas a leitura direta varia por versão. Use 'Importar arquivo do Anki' (.apkg/.txt) para garantir."
                )
            }
        } catch (e: SecurityException) {
            return@withContext AnkiImportResult(
                0, 0,
                "Falta a permissão do AnkiDroid. Toque em 'Sincronizar com AnkiDroid' de novo e permita o acesso."
            )
        } catch (e: Exception) {
            return@withContext AnkiImportResult(
                0, 0,
                "Não consegui ler do AnkiDroid (${e.message}). Use a importação de arquivo .apkg/.txt."
            )
        }
    }

    // ---------- helpers ----------

    private fun firstNonBlank(vararg values: String): String =
        values.firstOrNull { it.isNotBlank() }.orEmpty()

    private fun cleanField(raw: String): String = cleanAnkiField(raw)
}
