package com.kotoplay.app.data.repository

import android.content.Context
import com.kotoplay.app.data.db.DictionaryMetaEntity
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.data.db.SavedWordEntity
import com.kotoplay.app.data.yomitan.ImportProgress
import com.kotoplay.app.data.yomitan.YomitanImporter
import com.kotoplay.app.domain.japanese.JapaneseDeinflector
import com.kotoplay.app.domain.japanese.JapaneseTokenizer
import com.kotoplay.app.domain.japanese.KanaUtils
import com.kotoplay.app.domain.japanese.SubtitleToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.InputStream

data class LookupDefinitionGroup(
    val dictionaryTitle: String,
    val definitionTags: List<String>,
    val glossary: List<String>
)

data class PitchAccentInfo(
    val dictionaryTitle: String,
    val reading: String,
    val positions: List<Int>
)

data class FrequencyInfo(
    val dictionaryTitle: String,
    val display: String,
    val value: Int
)

data class TermLookupResult(
    val expression: String,
    val reading: String,
    val matchedSurface: String,
    val deinflectionReasons: List<String>,
    val termTags: List<String>,
    val definitions: List<LookupDefinitionGroup>,
    val pitches: List<PitchAccentInfo>,
    val frequencies: List<FrequencyInfo>,
    val isFavorite: Boolean = false
)

data class KanjiLookupResult(
    val character: String,
    val dictionaryTitle: String,
    val onyomi: List<String>,
    val kunyomi: List<String>,
    val meanings: List<String>,
    val strokes: String,
    val jlpt: String,
    val grade: String
)

data class FullLookupResponse(
    val querySurface: String,
    val startIndex: Int,
    val matchedLength: Int,
    val terms: List<TermLookupResult>,
    val kanji: List<KanjiLookupResult>
)

class DictionaryRepository(
    private val context: Context,
    private val db: KotoDatabase
) {
    private val importer = YomitanImporter(db)
    private val json = Json { ignoreUnknownKeys = true }

    val dictionariesFlow: Flow<List<DictionaryMetaEntity>> = db.dictionaryDao().observeAll()
    val savedWordsFlow: Flow<List<SavedWordEntity>> = db.savedWordDao().observeAll()

    suspend fun ensureSampleDictionaryIfEmpty() = withContext(Dispatchers.IO) {
        if (db.dictionaryDao().count() == 0) {
            importBundledSampleDictionary()
        }
    }

    suspend fun importBundledSampleDictionary(
        onProgress: (ImportProgress) -> Unit = {}
    ): DictionaryMetaEntity = withContext(Dispatchers.IO) {
        context.assets.open("sample_yomitan_dict.zip").use { stream ->
            importer.importFromStream(stream, context.cacheDir, onProgress)
        }
    }

    suspend fun importYomitanZip(
        stream: InputStream,
        onProgress: (ImportProgress) -> Unit = {}
    ): DictionaryMetaEntity = importer.importFromStream(stream, context.cacheDir, onProgress)

    suspend fun toggleDictionary(id: Long, enabled: Boolean) =
        db.dictionaryDao().setEnabled(id, enabled)

    suspend fun deleteDictionary(id: Long) =
        db.dictionaryDao().deleteById(id)

    suspend fun moveDictionary(id: Long, moveUp: Boolean) = withContext(Dispatchers.IO) {
        val list = db.dictionaryDao().getAll().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return@withContext
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return@withContext
        val item = list.removeAt(idx)
        list.add(target, item)
        list.forEachIndexed { i, meta ->
            db.dictionaryDao().setPriority(meta.id, i)
        }
    }

    suspend fun tokenizeSubtitle(text: String): List<SubtitleToken> = withContext(Dispatchers.IO) {
        JapaneseTokenizer.tokenize(text) { keys ->
            if (keys.isEmpty()) emptyMap()
            else {
                val hits = db.termDao().findLightByKeys(keys)
                val map = HashMap<String, Pair<String, String>>(hits.size * 2)
                for (h in hits) {
                    map.putIfAbsent(h.expression, h.reading to h.rules)
                    if (h.reading.isNotEmpty()) {
                        map.putIfAbsent(h.reading, h.reading to h.rules)
                    }
                }
                map
            }
        }
    }

    /**
     * Busca completa a partir de um índice dentro de uma legenda (estilo Yomitan / jidoujisho):
     * testa comprimentos decrescentes (longest-match) + desconjugação e retorna termos, pitch, frequência e kanjis.
     */
    suspend fun lookupAt(
        fullText: String,
        startIndex: Int,
        preferredLength: Int? = null
    ): FullLookupResponse = withContext(Dispatchers.IO) {
        if (startIndex !in fullText.indices) {
            return@withContext FullLookupResponse("", startIndex, 0, emptyList(), emptyList())
        }

        val dicts = db.dictionaryDao().getAll().associateBy { it.id }
        val maxWindow = minOf(12, fullText.length - startIndex)
        val lengths = if (preferredLength != null && preferredLength in 1..maxWindow) {
            (listOf(preferredLength) + (maxWindow downTo 1).filter { it != preferredLength })
        } else {
            (maxWindow downTo 1).toList()
        }

        val collectedTerms = LinkedHashMap<Pair<String, String>, MutableTermAccumulator>()
        var bestSurface = fullText.substring(startIndex, startIndex + (preferredLength ?: 1).coerceAtMost(maxWindow))
        var bestLength = bestSurface.length
        var foundLongest = false

        for (len in lengths) {
            val sub = fullText.substring(startIndex, startIndex + len)
            if (sub.any { KanaUtils.isPunctuation(it) }) continue

            val candidates = JapaneseDeinflector.deinflect(sub, maxDepth = 5)
            val keys = candidates.flatMap { c ->
                val hira = KanaUtils.katakanaToHiragana(c.term)
                if (hira != c.term) listOf(c.term, hira) else listOf(c.term)
            }.distinct()

            val entries = db.termDao().findByKeys(keys)
            if (entries.isEmpty()) continue

            for (entry in entries) {
                val matchedCandidate = candidates.firstOrNull { cand ->
                    val hira = KanaUtils.katakanaToHiragana(cand.term)
                    val termMatch = entry.expression == cand.term ||
                        entry.reading == cand.term ||
                        entry.expression == hira ||
                        entry.reading == hira
                    termMatch && (cand.reasons.isEmpty() || JapaneseDeinflector.matchesRules(entry.rules, cand.expectedRules))
                } ?: continue

                if (!foundLongest) {
                    bestSurface = sub
                    bestLength = len
                    foundLongest = true
                }

                val key = entry.expression to entry.reading
                val acc = collectedTerms.getOrPut(key) {
                    MutableTermAccumulator(
                        expression = entry.expression,
                        reading = entry.reading,
                        matchedSurface = sub,
                        matchLength = len,
                        reasons = matchedCandidate.reasons,
                        score = entry.score
                    )
                }
                val tags = entry.termTags.split(' ').filter { it.isNotBlank() }
                acc.termTags.addAll(tags)

                val dictTitle = dicts[entry.dictionaryId]?.title ?: "Dicionário"
                val glossary = runCatching { json.decodeFromString<List<String>>(entry.glossaryJson) }
                    .getOrElse { listOf(entry.glossaryJson) }
                val defTags = entry.definitionTags.split(' ').filter { it.isNotBlank() }
                acc.definitions.add(LookupDefinitionGroup(dictTitle, defTags, glossary))
            }

            if (collectedTerms.size >= 12 && preferredLength == null) break
        }

        // Busca pitch accent e frequência para as expressões encontradas
        val expressions = collectedTerms.values.map { it.expression }.distinct()
        val metas = if (expressions.isNotEmpty()) db.termMetaDao().findByExpressions(expressions) else emptyList()

        val termResults = collectedTerms.values
            .sortedWith(
                compareByDescending<MutableTermAccumulator> { it.matchLength }
                    .thenBy { it.reasons.size }
                    .thenByDescending { it.score }
            )
            .map { acc ->
                val pitchInfos = metas
                    .filter { it.mode == "pitch" && it.expression == acc.expression && (it.reading.isEmpty() || it.reading == acc.reading) }
                    .map { m ->
                        PitchAccentInfo(
                            dictionaryTitle = dicts[m.dictionaryId]?.title ?: "Pitch",
                            reading = m.reading.ifBlank { acc.reading },
                            positions = m.pitchPositions.split(',').mapNotNull { it.toIntOrNull() }
                        )
                    }
                    .filter { it.positions.isNotEmpty() }

                val freqInfos = metas
                    .filter { it.mode == "freq" && it.expression == acc.expression && (it.reading.isEmpty() || it.reading == acc.reading) }
                    .map { m ->
                        FrequencyInfo(
                            dictionaryTitle = dicts[m.dictionaryId]?.title ?: "Freq",
                            display = m.freqDisplay,
                            value = m.freqValue
                        )
                    }
                    .sortedBy { it.value }

                val saved = db.savedWordDao().findOne(acc.expression, acc.reading)

                TermLookupResult(
                    expression = acc.expression,
                    reading = acc.reading,
                    matchedSurface = acc.matchedSurface,
                    deinflectionReasons = acc.reasons,
                    termTags = acc.termTags.toList(),
                    definitions = acc.definitions.distinctBy { it.dictionaryTitle to it.glossary },
                    pitches = pitchInfos,
                    frequencies = freqInfos,
                    isFavorite = saved?.isFavorite == true
                )
            }

        // Busca Kanjis presentes no trecho selecionado
        val kanjiChars = KanaUtils.extractKanjiChars(bestSurface)
            .ifEmpty { KanaUtils.extractKanjiChars(fullText.substring(startIndex, (startIndex + 4).coerceAtMost(fullText.length))) }
        val kanjiEntities = if (kanjiChars.isNotEmpty()) db.kanjiDao().findByCharacters(kanjiChars) else emptyList()
        val kanjiResults = kanjiChars.flatMap { ch ->
            kanjiEntities.filter { it.character == ch }.map { entity ->
                val meanings = runCatching { json.decodeFromString<List<String>>(entity.meaningsJson) }
                    .getOrElse { emptyList() }
                KanjiLookupResult(
                    character = entity.character,
                    dictionaryTitle = dicts[entity.dictionaryId]?.title ?: "Kanji",
                    onyomi = entity.onyomi.split(' ').filter { it.isNotBlank() },
                    kunyomi = entity.kunyomi.split(' ').filter { it.isNotBlank() },
                    meanings = meanings,
                    strokes = entity.strokes,
                    jlpt = entity.jlpt,
                    grade = entity.grade
                )
            }
        }

        FullLookupResponse(
            querySurface = bestSurface,
            startIndex = startIndex,
            matchedLength = bestLength,
            terms = termResults,
            kanji = kanjiResults
        )
    }

    suspend fun recordLookup(
        term: TermLookupResult,
        contextSentence: String,
        contextTranslation: String,
        mediaTitle: String,
        timestampMs: Long
    ) = withContext(Dispatchers.IO) {
        val existing = db.savedWordDao().findOne(term.expression, term.reading)
        val firstPitch = term.pitches.firstOrNull()?.positions?.firstOrNull()?.let { pos ->
            KanaUtils.pitchTypeLabel(pos, KanaUtils.splitMoras(term.reading).size)
        }.orEmpty()
        val summary = term.definitions.firstOrNull()?.glossary?.take(2)?.joinToString(" • ").orEmpty()
        db.savedWordDao().upsert(
            SavedWordEntity(
                id = existing?.id ?: 0,
                expression = term.expression,
                reading = term.reading,
                surfaceForm = term.matchedSurface,
                meaningSummary = summary,
                pitchLabel = firstPitch,
                contextSentence = contextSentence,
                contextTranslation = contextTranslation,
                mediaTitle = mediaTitle,
                timestampMs = timestampMs,
                isFavorite = existing?.isFavorite ?: false,
                lookedUpAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleFavorite(
        term: TermLookupResult,
        contextSentence: String,
        contextTranslation: String,
        mediaTitle: String,
        timestampMs: Long
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = db.savedWordDao().findOne(term.expression, term.reading)
        val newFav = !(existing?.isFavorite ?: false)
        val firstPitch = term.pitches.firstOrNull()?.positions?.firstOrNull()?.let { pos ->
            KanaUtils.pitchTypeLabel(pos, KanaUtils.splitMoras(term.reading).size)
        }.orEmpty()
        val summary = term.definitions.firstOrNull()?.glossary?.take(2)?.joinToString(" • ").orEmpty()
        db.savedWordDao().upsert(
            SavedWordEntity(
                id = existing?.id ?: 0,
                expression = term.expression,
                reading = term.reading,
                surfaceForm = term.matchedSurface,
                meaningSummary = summary,
                pitchLabel = firstPitch,
                contextSentence = contextSentence.ifBlank { existing?.contextSentence.orEmpty() },
                contextTranslation = contextTranslation.ifBlank { existing?.contextTranslation.orEmpty() },
                mediaTitle = mediaTitle.ifBlank { existing?.mediaTitle.orEmpty() },
                timestampMs = if (timestampMs > 0) timestampMs else (existing?.timestampMs ?: 0L),
                isFavorite = newFav,
                lookedUpAt = System.currentTimeMillis()
            )
        )
        newFav
    }

    private class MutableTermAccumulator(
        val expression: String,
        val reading: String,
        val matchedSurface: String,
        val matchLength: Int,
        val reasons: List<String>,
        val score: Int,
        val termTags: LinkedHashSet<String> = LinkedHashSet(),
        val definitions: MutableList<LookupDefinitionGroup> = mutableListOf()
    )
}
