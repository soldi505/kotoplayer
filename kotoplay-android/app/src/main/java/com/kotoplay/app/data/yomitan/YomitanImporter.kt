package com.kotoplay.app.data.yomitan

import androidx.room.withTransaction
import com.kotoplay.app.data.db.DictionaryMetaEntity
import com.kotoplay.app.data.db.KanjiEntryEntity
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.data.db.TermEntryEntity
import com.kotoplay.app.data.db.TermMetaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

data class ImportProgress(
    val stage: String,
    val percent: Float,
    val detail: String = ""
)

class YomitanImporter(private val db: KotoDatabase) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun importFromStream(
        inputStream: InputStream,
        cacheDir: File,
        onProgress: (ImportProgress) -> Unit = {}
    ): DictionaryMetaEntity = withContext(Dispatchers.IO) {
        onProgress(ImportProgress("Copiando arquivo .zip...", 0.03f))
        val tempFile = File.createTempFile("yomitan_import_", ".zip", cacheDir)
        try {
            inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    BufferedInputStream(input).copyTo(output, bufferSize = 65536)
                }
            }
            importFromZipFile(tempFile, onProgress)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun importFromZipFile(
        file: File,
        onProgress: (ImportProgress) -> Unit = {}
    ): DictionaryMetaEntity = withContext(Dispatchers.IO) {
        ZipFile(file).use { zip ->
            val indexEntry = zip.getEntry("index.json")
                ?: zip.entries().asSequence().firstOrNull { it.name.endsWith("/index.json") }
                ?: throw IllegalArgumentException("Arquivo ZIP inválido: index.json não encontrado (não parece um dicionário Yomitan/Yomichan).")

            val indexText = zip.getInputStream(indexEntry).bufferedReader(Charsets.UTF_8).readText()
            val indexObj = json.parseToJsonElement(indexText) as? JsonObject
                ?: throw IllegalArgumentException("index.json corrompido.")

            val title = indexObj.str("title").ifBlank { file.nameWithoutExtension }
            val revision = indexObj.str("revision").ifBlank { "1" }
            val format = indexObj.int("format") ?: indexObj.int("version") ?: 3
            val author = indexObj.str("author")
            val description = indexObj.str("description")

            val allEntries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
            val termFiles = allEntries.filter { it.baseName().matches(Regex("""term_bank_\d+\.json""")) }
                .sortedBy { it.baseName() }
            val metaFiles = allEntries.filter { it.baseName().matches(Regex("""term_meta_bank_\d+\.json""")) }
                .sortedBy { it.baseName() }
            val kanjiFiles = allEntries.filter { it.baseName().matches(Regex("""kanji_bank_\d+\.json""")) }
                .sortedBy { it.baseName() }

            val totalBanks = (termFiles.size + metaFiles.size + kanjiFiles.size).coerceAtLeast(1)
            var processedBanks = 0

            val nextPriority = db.dictionaryDao().nextPriority()
            val dictId = db.dictionaryDao().insert(
                DictionaryMetaEntity(
                    title = title,
                    revision = revision,
                    formatVersion = format,
                    author = author,
                    description = description,
                    priority = nextPriority,
                    enabled = true
                )
            )

            var totalTerms = 0
            var totalMeta = 0
            var totalKanji = 0

            try {
                // 1) term_bank_*.json
                for (entry in termFiles) {
                    val raw = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText()
                    val arr = json.parseToJsonElement(raw) as? JsonArray ?: continue
                    val batch = ArrayList<TermEntryEntity>(BATCH_SIZE)

                    db.withTransaction {
                        for (el in arr) {
                            val row = el as? JsonArray ?: continue
                            if (row.size < 6) continue
                            val expression = row.strAt(0)
                            val reading = row.strAt(1).ifBlank { expression }
                            val defTags = row.strAt(2)
                            val rules = row.strAt(3)
                            val score = row.intAt(4)
                            val glossaryEl = row.getOrNull(5) as? JsonArray ?: continue
                            val glossaryLines = StructuredContentParser.extractGlossary(glossaryEl)
                            if (glossaryLines.isEmpty()) continue
                            val sequence = row.longAt(6)
                            val termTags = row.strAt(7)

                            batch.add(
                                TermEntryEntity(
                                    dictionaryId = dictId,
                                    expression = expression,
                                    reading = reading,
                                    definitionTags = defTags,
                                    rules = rules,
                                    score = score,
                                    glossaryJson = json.encodeToString(glossaryLines),
                                    sequence = sequence,
                                    termTags = termTags
                                )
                            )
                            totalTerms++
                            if (batch.size >= BATCH_SIZE) {
                                db.termDao().insertAll(batch)
                                batch.clear()
                            }
                        }
                        if (batch.isNotEmpty()) {
                            db.termDao().insertAll(batch)
                            batch.clear()
                        }
                    }

                    processedBanks++
                    onProgress(
                        ImportProgress(
                            stage = "Importando termos ($title)...",
                            percent = 0.08f + 0.88f * (processedBanks.toFloat() / totalBanks),
                            detail = "${entry.baseName()} • $totalTerms termos"
                        )
                    )
                }

                // 2) term_meta_bank_*.json (pitch accent & frequência)
                for (entry in metaFiles) {
                    val raw = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText()
                    val arr = json.parseToJsonElement(raw) as? JsonArray ?: continue
                    val batch = ArrayList<TermMetaEntity>(BATCH_SIZE)

                    db.withTransaction {
                        for (el in arr) {
                            val row = el as? JsonArray ?: continue
                            if (row.size < 3) continue
                            val expression = row.strAt(0)
                            val mode = row.strAt(1)
                            val data = row[2]

                            when (mode) {
                                "pitch" -> {
                                    val obj = data as? JsonObject ?: continue
                                    val reading = obj.str("reading").ifBlank { expression }
                                    val pitches = (obj["pitches"] as? JsonArray)
                                        ?.mapNotNull { (it as? JsonObject)?.int("position") }
                                        ?.distinct()
                                        .orEmpty()
                                    if (pitches.isNotEmpty()) {
                                        batch.add(
                                            TermMetaEntity(
                                                dictionaryId = dictId,
                                                expression = expression,
                                                reading = reading,
                                                mode = "pitch",
                                                pitchPositions = pitches.joinToString(",")
                                            )
                                        )
                                        totalMeta++
                                    }
                                }
                                "freq" -> {
                                    val parsed = parseFrequency(expression, data)
                                    if (parsed != null) {
                                        batch.add(parsed.copy(dictionaryId = dictId))
                                        totalMeta++
                                    }
                                }
                            }

                            if (batch.size >= BATCH_SIZE) {
                                db.termMetaDao().insertAll(batch)
                                batch.clear()
                            }
                        }
                        if (batch.isNotEmpty()) {
                            db.termMetaDao().insertAll(batch)
                            batch.clear()
                        }
                    }

                    processedBanks++
                    onProgress(
                        ImportProgress(
                            stage = "Importando pitch/frequência...",
                            percent = 0.08f + 0.88f * (processedBanks.toFloat() / totalBanks),
                            detail = "${entry.baseName()} • $totalMeta registros"
                        )
                    )
                }

                // 3) kanji_bank_*.json
                for (entry in kanjiFiles) {
                    val raw = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText()
                    val arr = json.parseToJsonElement(raw) as? JsonArray ?: continue
                    val batch = ArrayList<KanjiEntryEntity>(BATCH_SIZE)

                    db.withTransaction {
                        for (el in arr) {
                            val row = el as? JsonArray ?: continue
                            if (row.size < 5) continue
                            val char = row.strAt(0)
                            if (char.isEmpty()) continue
                            val onyomi = row.strAt(1)
                            val kunyomi = row.strAt(2)
                            val tags = row.strAt(3)
                            val meaningsArr = row.getOrNull(4) as? JsonArray
                            val meanings = meaningsArr
                                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                                ?.filter { it.isNotEmpty() }
                                .orEmpty()
                            val stats = row.getOrNull(5) as? JsonObject

                            batch.add(
                                KanjiEntryEntity(
                                    dictionaryId = dictId,
                                    character = char,
                                    onyomi = onyomi,
                                    kunyomi = kunyomi,
                                    tags = tags,
                                    meaningsJson = json.encodeToString(meanings),
                                    strokes = stats?.str("strokes").orEmpty(),
                                    jlpt = stats?.str("jlpt").orEmpty(),
                                    grade = stats?.str("grade").orEmpty()
                                )
                            )
                            totalKanji++
                            if (batch.size >= BATCH_SIZE) {
                                db.kanjiDao().insertAll(batch)
                                batch.clear()
                            }
                        }
                        if (batch.isNotEmpty()) {
                            db.kanjiDao().insertAll(batch)
                            batch.clear()
                        }
                    }

                    processedBanks++
                    onProgress(
                        ImportProgress(
                            stage = "Importando kanjis...",
                            percent = 0.08f + 0.88f * (processedBanks.toFloat() / totalBanks),
                            detail = "${entry.baseName()} • $totalKanji kanjis"
                        )
                    )
                }

                val updated = DictionaryMetaEntity(
                    id = dictId,
                    title = title,
                    revision = revision,
                    formatVersion = format,
                    author = author,
                    description = description,
                    termCount = totalTerms,
                    metaCount = totalMeta,
                    kanjiCount = totalKanji,
                    priority = nextPriority,
                    enabled = true
                )
                db.dictionaryDao().update(updated)
                onProgress(ImportProgress("Concluído!", 1f, "$totalTerms termos • $totalKanji kanjis"))
                updated
            } catch (t: Throwable) {
                db.dictionaryDao().deleteById(dictId)
                throw t
            }
        }
    }

    private fun parseFrequency(expression: String, data: JsonElement): TermMetaEntity? {
        return when (data) {
            is JsonPrimitive -> {
                val num = data.intOrNull ?: Int.MAX_VALUE
                val display = data.contentOrNull.orEmpty()
                TermMetaEntity(
                    dictionaryId = 0,
                    expression = expression,
                    reading = "",
                    mode = "freq",
                    freqValue = num,
                    freqDisplay = if (display.startsWith("#")) display else "#$display"
                )
            }
            is JsonObject -> {
                val reading = data.str("reading")
                val nested = data["frequency"]
                when (nested) {
                    is JsonPrimitive -> {
                        val num = nested.intOrNull ?: Int.MAX_VALUE
                        val disp = nested.contentOrNull.orEmpty()
                        TermMetaEntity(
                            dictionaryId = 0,
                            expression = expression,
                            reading = reading,
                            mode = "freq",
                            freqValue = num,
                            freqDisplay = if (disp.startsWith("#")) disp else "#$disp"
                        )
                    }
                    is JsonObject -> {
                        val num = nested.int("value") ?: Int.MAX_VALUE
                        val disp = nested.str("displayValue").ifBlank { if (num < Int.MAX_VALUE) "#$num" else "" }
                        TermMetaEntity(
                            dictionaryId = 0,
                            expression = expression,
                            reading = reading,
                            mode = "freq",
                            freqValue = num,
                            freqDisplay = disp
                        )
                    }
                    else -> {
                        val num = data.int("value") ?: Int.MAX_VALUE
                        val disp = data.str("displayValue").ifBlank { if (num < Int.MAX_VALUE) "#$num" else "" }
                        if (disp.isEmpty()) null else TermMetaEntity(
                            dictionaryId = 0,
                            expression = expression,
                            reading = reading,
                            mode = "freq",
                            freqValue = num,
                            freqDisplay = disp
                        )
                    }
                }
            }
            else -> null
        }
    }

    private fun java.util.zip.ZipEntry.baseName(): String = name.substringAfterLast('/')
    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonArray.strAt(idx: Int): String = (getOrNull(idx) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonArray.intAt(idx: Int): Int = (getOrNull(idx) as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonArray.longAt(idx: Int): Long = (getOrNull(idx) as? JsonPrimitive)?.longOrNull ?: 0L

    companion object {
        private const val BATCH_SIZE = 1000
    }
}
