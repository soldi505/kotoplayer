package com.kotoplay.app.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.kotoplay.app.data.db.AnkiWordEntity
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.domain.japanese.AnkiState
import com.kotoplay.app.domain.japanese.KanaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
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

    /** Mapa expressão -> estado para colorir a legenda. */
    suspend fun knowledgeMap(expressions: Collection<String>): Map<String, AnkiState> =
        withContext(Dispatchers.IO) {
            if (expressions.isEmpty()) return@withContext emptyMap()
            val distinct = expressions.distinct()
            val rows = distinct.chunked(500).flatMap { db.ankiWordDao().findByExpressions(it) }
            val map = HashMap<String, AnkiState>(rows.size * 2)
            for (r in rows) {
                map[r.expression] = AnkiState.fromDb(r.state)
                // Também indexa pela leitura (hiragana) para casar com baseForm/surface
                if (r.reading.isNotEmpty()) {
                    map.putIfAbsent(r.reading, AnkiState.fromDb(r.state))
                    map.putIfAbsent(KanaUtils.katakanaToHiragana(r.reading), AnkiState.fromDb(r.state))
                }
            }
            map
        }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        db.ankiWordDao().clearAll()
    }

    /**
     * Importa um arquivo do Anki. Suporta:
     * - .apkg (ZIP com collection.anki2)
     * - .anki2 (SQLite direto)
     * - .csv / .tsv / .txt (exportação "Notes in Plain Text" do Anki)
     * - .json (lista de {expression, reading, interval, reps, state})
     */
    suspend fun importFile(stream: InputStream, fileName: String): AnkiImportResult =
        withContext(Dispatchers.IO) {
            val lower = fileName.lowercase()
            val bytes = stream.readBytes()
            if (bytes.isEmpty()) return@withContext AnkiImportResult(0, 0, "Arquivo vazio")

            val entities: List<AnkiWordEntity> = when {
                lower.endsWith(".json") -> parseJson(bytes.toString(Charsets.UTF_8))
                lower.endsWith(".csv") || lower.endsWith(".tsv") || lower.endsWith(".txt") ->
                    parseDelimited(bytes.toString(Charsets.UTF_8))
                lower.endsWith(".anki2") -> parseAnki2Bytes(bytes)
                lower.endsWith(".apkg") || lower.endsWith(".colpkg") -> parseApkgBytes(bytes)
                // Sem extensão conhecida: tenta JSON, depois delimitado, depois apkg
                else -> runCatching { parseJson(bytes.toString(Charsets.UTF_8)) }
                    .getOrElse { runCatching { parseDelimited(bytes.toString(Charsets.UTF_8)) }.getOrElse { parseApkgBytes(bytes) } }
            }

            if (entities.isEmpty()) {
                return@withContext AnkiImportResult(
                    0, 0,
                    "Nenhuma palavra encontrada. Exporte do Anki como .apkg (com 'Support older Anki versions') ou como texto (.txt/.csv)."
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
                    expression = cleanField(expr),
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
        val lowerFirst = first.lowercase()
        if ("expression" in lowerFirst || "word" in lowerFirst || "japanese" in lowerFirst || "front" in lowerFirst) {
            startIdx = 1
        }

        for (i in startIdx until lines.size) {
            val cols = splitDelimited(lines[i], delim)
            if (cols.isEmpty()) continue
            val expr = cleanField(cols[0])
            if (expr.isBlank()) continue
            // Segunda coluna: leitura se tiver kana, senão significado (ignora)
            val second = if (cols.size > 1) cleanField(cols[1]) else ""
            val reading = if (second.isNotEmpty() && second.any { (KanaUtils.isHiragana(it) || KanaUtils.isKatakana(it)) }) second else ""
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
        var anki2Bytes: ByteArray? = null
        var found21b = false
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase()
                when {
                    name.endsWith("collection.anki2") -> anki2Bytes = zip.readBytes()
                    name.endsWith("collection.anki21b") -> found21b = true
                    name.endsWith("collection.anki21") -> {
                        // anki21 pode ser SQLite direto em versões antigas; tenta usar
                        if (anki2Bytes == null) anki2Bytes = zip.readBytes()
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (found21b) {
            throw IllegalArgumentException("Pacote Anki moderno não suportado. Exporte com suporte a versões antigas e inclua o progresso de agendamento.")
        }
        if (anki2Bytes == null) {
            if (found21b) {
                throw IllegalArgumentException(
                    "Este .apkg usa o formato novo (anki21b/zstd), que não consigo ler. " +
                        "No Anki, exporte de novo marcando 'Support older Anki versions' ou exporte como .anki2."
                )
            }
            throw IllegalArgumentException("Arquivo .apkg sem collection.anki2 (não é um pacote Anki válido?)")
        }
        return parseAnki2Bytes(anki2Bytes!!)
    }

    // ---------- .anki2 (SQLite) ----------

    private fun parseAnki2Bytes(bytes: ByteArray): List<AnkiWordEntity> {
        val tmp = File.createTempFile("koto-anki-", ".anki2", context.cacheDir)
        try {
            tmp.writeBytes(bytes)
            val dbFile = SQLiteDatabase.openDatabase(tmp.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                return readAnki2Database(dbFile)
            } finally {
                dbFile.close()
            }
        } finally {
            tmp.delete()
        }
    }

    private fun readAnki2Database(dbFile: SQLiteDatabase): List<AnkiWordEntity> {
        // Nomes de decks (col.decks é JSON: { "id": {"name": "..."} })
        val deckNames = HashMap<Long, String>()
        runCatching {
            dbFile.rawQuery("SELECT decks FROM col LIMIT 1", null).use { c ->
                if (c.moveToFirst()) {
                    val json = c.getString(0)
                    if (!json.isNullOrBlank()) {
                        val obj = JSONObject(json)
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val name = obj.optJSONObject(k)?.optString("name").orEmpty()
                            k.toLongOrNull()?.let { deckNames[it] = name }
                        }
                    }
                }
            }
        }

        val out = ArrayList<AnkiWordEntity>()
        // notes.id -> flds (campos separados por \x1f)
        val noteFields = HashMap<Long, String>()
        runCatching {
            dbFile.rawQuery("SELECT id, flds FROM notes", null).use { c ->
                val idIdx = c.getColumnIndex("id")
                val fldsIdx = c.getColumnIndex("flds")
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val flds = if (fldsIdx >= 0 && !c.isNull(fldsIdx)) c.getString(fldsIdx) else ""
                    noteFields[id] = flds
                }
            }
        }
        if (noteFields.isEmpty()) return emptyList()

        dbFile.rawQuery(
            "SELECT nid, did, type, queue, ivl, reps, lapses FROM cards",
            null
        ).use { c ->
            val nidIdx = c.getColumnIndex("nid")
            val didIdx = c.getColumnIndex("did")
            val typeIdx = c.getColumnIndex("type")
            val queueIdx = c.getColumnIndex("queue")
            val ivlIdx = c.getColumnIndex("ivl")
            val repsIdx = c.getColumnIndex("reps")
            val lapsesIdx = c.getColumnIndex("lapses")
            while (c.moveToNext()) {
                val nid = c.getLong(nidIdx)
                val flds = noteFields[nid] ?: continue
                val parts = flds.split("\u001F")
                if (parts.isEmpty()) continue
                val expr = cleanField(parts[0])
                if (expr.isBlank()) continue
                val second = if (parts.size > 1) cleanField(parts[1]) else ""
                val reading = if (second.isNotEmpty() && second.any { (KanaUtils.isHiragana(it) || KanaUtils.isKatakana(it)) }) second else ""
                val type = if (typeIdx >= 0) c.getInt(typeIdx) else 0
                val queue = if (queueIdx >= 0) c.getInt(queueIdx) else 0
                val ivl = if (ivlIdx >= 0) c.getInt(ivlIdx) else 0
                val reps = if (repsIdx >= 0) c.getInt(repsIdx) else 0
                val lapses = if (lapsesIdx >= 0) c.getInt(lapsesIdx) else 0
                val did = if (didIdx >= 0) c.getLong(didIdx) else 0L
                val state = AnkiState.classify(type, queue, ivl)
                out.add(
                    AnkiWordEntity(
                        expression = expr,
                        reading = reading,
                        state = state.name,
                        intervalDays = if (ivl > 0) ivl else 0,
                        reps = reps,
                        lapses = lapses,
                        deckName = deckNames[did].orEmpty()
                    )
                )
            }
        }
        // Se um termo tiver vários cards, fica o de maior intervalo (mais conhecido)
        return out.groupBy { it.expression }
            .values
            .map { group -> group.maxByOrNull { it.intervalDays + it.reps } ?: group.first() }
    }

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

    private fun cleanField(raw: String): String {
        var s = raw.trim()
        // Remove HTML do Anki (<b>, <br>, etc.)
        s = s.replace(Regex("<[^>]+>"), " ")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        s = s.replace(Regex("\\s+"), " ").trim()
        return s
    }
}
