package com.kotoplay.app.data.repository

import androidx.room.withTransaction
import com.kotoplay.app.data.db.AnkiWordEntity
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.domain.japanese.AnkiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Read-only AnkiConnect v6 client. It never sends commands modifying Anki. */
class AnkiConnectClient(private val db: KotoDatabase) {
    suspend fun sync(ip: String, deck: String, field: String, apiKey: String = ""): AnkiImportResult = withContext(Dispatchers.IO) {
        val parts = ip.trim().split('.')
        require(parts.size == 4 && parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }) { "Informe o IPv4 do computador, por exemplo 192.168.1.10." }
        val n = parts.map { it.toInt() }
        require(n[0] == 10 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] in 16..31)) {
            "Use um endereço IP privado da rede local (10.*, 172.16–31.* ou 192.168.*)."
        }
        val url = URL("http://${ip.trim()}:8765/")
        fun request(action: String, params: JSONObject = JSONObject()): Any {
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 8000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = false
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                val request = JSONObject().put("action", action).put("version", 6).put("params", params)
                if (apiKey.isNotBlank()) request.put("key", apiKey.trim())
                conn.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
                check(conn.responseCode == 200) { "AnkiConnect respondeu HTTP ${conn.responseCode}." }
                val response = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                if (!response.isNull("error")) error("AnkiConnect: ${response.getString("error")}")
                return response.get("result")
            } finally { conn.disconnect() }
        }
        val version = request("version") as? Number ?: error("Resposta inválida do AnkiConnect.")
        require(version.toInt() >= 6) { "Atualize o AnkiConnect para a API versão 6." }
        val safeDeck = deck.trim().replace("\\", "\\\\").replace("\"", "\\\"")
        val query = if (safeDeck.isEmpty()) "" else "deck:\"$safeDeck\""
        val ids = request("findCards", JSONObject().put("query", query)) as? JSONArray ?: error("Lista de cartões inválida.")
        if (ids.length() == 0) return@withContext AnkiImportResult(0, 0, "Nenhum cartão encontrado. Confira o nome do baralho.")
        val words = LinkedHashMap<String, AnkiWordEntity>()
        var skipped = 0
        for (start in 0 until ids.length() step 100) {
            val batch = JSONArray()
            for (i in start until minOf(start + 100, ids.length())) batch.put(ids.getLong(i))
            val cards = request("cardsInfo", JSONObject().put("cards", batch)) as? JSONArray ?: error("Detalhes dos cartões inválidos.")
            check(cards.length() == batch.length()) { "Resposta incompleta do AnkiConnect; nenhum dado foi alterado." }
            for (i in 0 until cards.length()) {
                val card = cards.optJSONObject(i) ?: error("Cartão inválido; nenhum dado foi alterado.")
                check(card.has("type") && card.has("queue") && card.has("interval")) { "AnkiConnect não informou o progresso dos cartões." }
                val fields = card.optJSONObject("fields") ?: continue
                val entries = fields.keys().asSequence().mapNotNull { name ->
                    fields.optJSONObject(name)?.let { Triple(name, it.optInt("order", Int.MAX_VALUE), it.optString("value", "")) }
                }.sortedBy { it.second }.toList()
                val mappedFields = selectAnkiNoteFields(entries.map { it.first }, entries.map { it.third })
                val rawExpression = if (field.isBlank()) {
                    mappedFields.expression
                } else {
                    entries.firstOrNull { it.first.equals(field.trim(), ignoreCase = true) }?.third.orEmpty()
                }
                val expression = cleanAnkiExpression(rawExpression)
                if (expression.isBlank() || !containsJapanese(expression)) { skipped++; continue }
                val state = AnkiState.classify(card.getInt("type"), card.getInt("queue"), card.getInt("interval"))
                val entry = AnkiWordEntity(expression = expression, reading = mappedFields.reading, state = state.name, intervalDays = card.getInt("interval"), reps = card.optInt("reps"), lapses = card.optInt("lapses"), deckName = card.optString("deckName"))
                fun rank(s: String): Int = when (s) { "MATURE" -> 4; "YOUNG" -> 3; "LEARNING" -> 2; "NEW" -> 1; else -> 0 }
                val old = words[expression]
                if (old == null || rank(entry.state) > rank(old.state)) words[expression] = entry
            }
        }
        if (words.isEmpty()) return@withContext AnkiImportResult(0, skipped, "Nenhuma expressão encontrada. Confira o nome do campo japonês.")
        // Preserve other imports; all retrieved entries are applied atomically after full success.
        db.withTransaction { words.values.toList().chunked(500).forEach { db.ankiWordDao().insertAll(it) } }
        AnkiImportResult(words.size, skipped, "Sincronizadas ${words.size} expressões; $skipped cartões sem o campo. Reabra o vídeo para recalcular.")
    }
}
