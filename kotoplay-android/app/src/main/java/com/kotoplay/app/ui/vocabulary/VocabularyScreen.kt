package com.kotoplay.app.ui.vocabulary

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.db.AnkiWordEntity
import com.kotoplay.app.data.db.SavedWordEntity
import com.kotoplay.app.data.repository.FullLookupResponse
import com.kotoplay.app.domain.japanese.AnkiState
import com.kotoplay.app.data.subtitle.formatTimestamp
import com.kotoplay.app.ui.player.BadgeChip
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun VocabularyScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as KotoPlayApp
    val dao = app.database.savedWordDao()
    val scope = rememberCoroutineScope()

    val allWords by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val ankiWords by app.ankiRepository.wordsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val ankiCount by app.ankiRepository.countFlow.collectAsStateWithLifecycle(initialValue = 0)
    var onlyFavorites by remember { mutableStateOf(false) }
    var showAnkiWords by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedAnkiWord by remember { mutableStateOf<AnkiWordEntity?>(null) }
    var yomitanLookup by remember { mutableStateOf<FullLookupResponse?>(null) }
    var yomitanError by remember { mutableStateOf<String?>(null) }
    var lookupLoading by remember { mutableStateOf(false) }
    var showResetAnkiDialog by remember { mutableStateOf(false) }
    var resettingAnki by remember { mutableStateOf(false) }
    var resetAnkiError by remember { mutableStateOf<String?>(null) }

    val filteredSaved = remember(allWords, onlyFavorites, search) {
        allWords.filter { w ->
            (!onlyFavorites || w.isFavorite) &&
                (search.isBlank() ||
                    w.expression.contains(search, true) ||
                    w.reading.contains(search, true) ||
                    w.meaningSummary.contains(search, true) ||
                    w.contextSentence.contains(search, true))
        }
    }
    val filteredAnki = remember(ankiWords, search) {
        ankiWords.filter { word ->
            search.isBlank() || word.expression.contains(search, true) ||
                word.reading.contains(search, true) || word.deckName.contains(search, true)
        }
    }

    val openYomitanLookup: (AnkiWordEntity) -> Unit = { word ->
        selectedAnkiWord = word
        yomitanLookup = null
        yomitanError = null
        lookupLoading = true
        scope.launch {
            try {
                val result = app.dictionaryRepository.lookupAt(
                    fullText = word.expression,
                    startIndex = 0,
                    preferredLength = word.expression.length
                )
                if (selectedAnkiWord?.id == word.id) yomitanLookup = result
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (selectedAnkiWord?.id == word.id) {
                    yomitanError = error.message ?: "Falha ao consultar os dicionários Yomitan."
                }
            } finally {
                if (selectedAnkiWord?.id == word.id) lookupLoading = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KotoColors.InkBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vocabulário",
                        color = KotoColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (showAnkiWords) "$ankiCount palavras importadas do Anki · toque para consultar no Yomitan"
                        else "${allWords.size} consultadas • ${allWords.count { it.isFavorite }} favoritas",
                        color = KotoColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                }
                if (!showAnkiWords && filteredSaved.isNotEmpty()) {
                    IconButton(onClick = {
                        val tsv = buildString {
                            appendLine("Palavra\tLeitura\tPitch\tSignificado\tFrase")
                            for (w in filteredSaved) {
                                appendLine("${w.expression}\t${w.reading}\t${w.pitchLabel}\t${w.meaningSummary}\t${w.contextSentence}")
                            }
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Vocabulário KotoPlay")
                            putExtra(Intent.EXTRA_TEXT, tsv)
                        }
                        context.startActivity(Intent.createChooser(intent, "Compartilhar vocabulário"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Compartilhar", tint = KotoColors.TextSecondary)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPill("Consultadas (${allWords.size})", !showAnkiWords && !onlyFavorites) {
                    showAnkiWords = false
                    onlyFavorites = false
                }
                FilterPill("Favoritas ★ (${allWords.count { it.isFavorite }})", !showAnkiWords && onlyFavorites) {
                    showAnkiWords = false
                    onlyFavorites = true
                }
                FilterPill("Anki importadas ($ankiCount)", showAnkiWords) {
                    showAnkiWords = true
                    onlyFavorites = false
                }
            }
        }

        if (!showAnkiWords && !onlyFavorites && allWords.any { !it.isFavorite }) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { scope.launch(Dispatchers.IO) { dao.clearNonFavorites() } }) {
                        Text("Limpar consultas", color = KotoColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = {
                    Text(if (showAnkiWords) "Filtrar palavra, leitura ou baralho..." else "Filtrar palavra, leitura ou frase...")
                },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KotoColors.Vermilion,
                    unfocusedBorderColor = KotoColors.InkBorder,
                    focusedTextColor = KotoColors.TextPrimary,
                    unfocusedTextColor = KotoColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (showAnkiWords && ankiCount > 0) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            resetAnkiError = null
                            showResetAnkiDialog = true
                        }
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = KotoColors.Vermilion)
                        Spacer(Modifier.width(6.dp))
                        Text("Resetar palavras do Anki", color = KotoColors.Vermilion, fontSize = 12.sp)
                    }
                }
            }
        }

        if (showAnkiWords) {
            if (filteredAnki.isEmpty()) {
                item {
                    EmptyVocabularyCard(
                        message = if (search.isNotBlank() && ankiCount > 0) {
                            "Nenhuma palavra do Anki corresponde à busca."
                        } else {
                            "Nenhuma palavra importada ainda. Sincronize o AnkiDroid/AnkiConnect ou importe um arquivo na aba Imersão."
                        }
                    )
                }
            } else {
                items(filteredAnki, key = { "anki_${it.id}" }) { word ->
                    AnkiImportedWordCard(word = word, onYomitanLookup = { openYomitanLookup(word) })
                }
            }
        } else if (filteredSaved.isEmpty()) {
            item {
                EmptyVocabularyCard(
                    message = if (onlyFavorites) {
                        "Toque na estrela ★ dentro do popup do dicionário para salvar palavras aqui."
                    } else {
                        "As palavras que você consultar nas legendas serão registradas aqui automaticamente."
                    }
                )
            }
        } else {
            items(filteredSaved, key = { "saved_${it.id}" }) { word ->
                SavedWordCard(
                    word = word,
                    onToggleFav = { scope.launch(Dispatchers.IO) { dao.setFavorite(word.id, !word.isFavorite) } },
                    onDelete = { scope.launch(Dispatchers.IO) { dao.deleteById(word.id) } }
                )
            }
        }
    }

    if (showResetAnkiDialog) {
        AlertDialog(
            onDismissRequest = { if (!resettingAnki) showResetAnkiDialog = false },
            containerColor = KotoColors.InkSurface,
            title = { Text("Resetar palavras importadas?", color = KotoColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Isso apaga do KotoPlay as $ankiCount palavras sincronizadas/importadas do Anki. Não altera nem remove cartões no Anki ou no AnkiDroid; depois você pode sincronizar novamente.",
                        color = KotoColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    resetAnkiError?.let { error ->
                        Text(error, color = KotoColors.Vermilion, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !resettingAnki,
                    onClick = {
                        scope.launch {
                            resettingAnki = true
                            resetAnkiError = null
                            try {
                                app.ankiRepository.clearAll()
                                showResetAnkiDialog = false
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                resetAnkiError = error.message ?: "Não foi possível resetar as palavras do Anki."
                            } finally {
                                resettingAnki = false
                            }
                        }
                    }
                ) {
                    Text(if (resettingAnki) "Apagando…" else "Resetar", color = KotoColors.Vermilion)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !resettingAnki,
                    onClick = { showResetAnkiDialog = false }
                ) {
                    Text("Cancelar", color = KotoColors.TextSecondary)
                }
            }
        )
    }

    val selectedWord = selectedAnkiWord
    if (selectedWord != null) {
        AlertDialog(
            onDismissRequest = { selectedAnkiWord = null },
            containerColor = KotoColors.InkSurface,
            title = {
                Column {
                    Text(selectedWord.expression, color = KotoColors.TextPrimary, fontWeight = FontWeight.Bold)
                    if (selectedWord.reading.isNotBlank()) {
                        Text(selectedWord.reading, color = KotoColors.Amber, fontSize = 13.sp)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("Consulta nos dicionários Yomitan ativos", color = KotoColors.TextSecondary, fontSize = 12.sp)
                    if (lookupLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = KotoColors.Vermilion)
                    } else if (yomitanError != null) {
                        Text(yomitanError.orEmpty(), color = KotoColors.Vermilion, fontSize = 13.sp)
                    } else {
                        val response = yomitanLookup
                        if (response == null || (response.terms.isEmpty() && response.kanji.isEmpty())) {
                            Text(
                                "Nenhuma definição encontrada. Importe ou ative um dicionário Yomitan na aba Dicionários.",
                                color = KotoColors.TextMuted,
                                fontSize = 13.sp
                            )
                        } else {
                            response.terms.take(6).forEach { term ->
                                Text(
                                    text = if (term.reading.isBlank()) term.expression else "${term.expression} · ${term.reading}",
                                    color = KotoColors.Matcha,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                term.definitions.take(4).forEach { group ->
                                    Text(group.dictionaryTitle, color = KotoColors.Amber, fontSize = 10.5.sp)
                                    group.glossary.take(4).forEach { definition ->
                                        Text("• $definition", color = KotoColors.TextPrimary, fontSize = 12.5.sp)
                                    }
                                }
                            }
                            response.kanji.take(8).forEach { kanji ->
                                Text(
                                    "${kanji.character}  ${kanji.meanings.take(3).joinToString(" · ")}",
                                    color = KotoColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedAnkiWord = null }) {
                    Text("Fechar", color = KotoColors.Vermilion)
                }
            }
        )
    }
}

@Composable
private fun EmptyVocabularyCard(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(16.dp))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(message, color = KotoColors.TextMuted, fontSize = 13.sp)
    }
}

@Composable
private fun AnkiImportedWordCard(
    word: AnkiWordEntity,
    onYomitanLookup: () -> Unit
) {
    val state = AnkiState.fromDb(word.state)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onYomitanLookup)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = word.expression,
                    color = KotoColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                if (word.reading.isNotBlank() && word.reading != word.expression) {
                    Text(word.reading, color = KotoColors.Amber, fontSize = 12.5.sp)
                }
            }
            IconButton(onClick = onYomitanLookup, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Search, contentDescription = "Consultar no Yomitan", tint = KotoColors.Matcha)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BadgeChip(state.label, state.color.copy(alpha = 0.16f), state.color)
            val reviewInfo = buildString {
                if (word.intervalDays > 0) append("${word.intervalDays}d")
                if (word.reps > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("${word.reps} revisões")
                }
                if (word.deckName.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(word.deckName)
                }
            }
            if (reviewInfo.isNotBlank()) {
                Text(
                    reviewInfo,
                    color = KotoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            "Toque para consultar no Yomitan",
            color = KotoColors.TextMuted,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(top = 5.dp)
        )
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) KotoColors.Vermilion else KotoColors.InkSurface)
            .border(1.dp, if (selected) KotoColors.Vermilion else KotoColors.InkBorder, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else KotoColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SavedWordCard(
    word: SavedWordEntity,
    onToggleFav: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = word.expression,
                        color = KotoColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (word.reading.isNotBlank() && word.reading != word.expression) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = word.reading,
                            color = KotoColors.Amber,
                            fontSize = 12.5.sp
                        )
                    }
                }
                if (word.pitchLabel.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    BadgeChip(word.pitchLabel, KotoColors.InkElevated, KotoColors.Matcha)
                }
            }
            IconButton(onClick = onToggleFav, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (word.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favoritar",
                    tint = if (word.isFavorite) KotoColors.Amber else KotoColors.TextMuted
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar", tint = KotoColors.TextMuted)
            }
        }
        if (word.meaningSummary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(word.meaningSummary, color = KotoColors.TextPrimary.copy(alpha = 0.9f), fontSize = 13.sp)
        }
        if (word.contextSentence.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KotoColors.InkCard)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Column {
                    Text(word.contextSentence, color = KotoColors.TextSecondary, fontSize = 12.5.sp)
                    if (word.mediaTitle.isNotBlank()) {
                        Text(
                            text = "${word.mediaTitle} • ${formatTimestamp(word.timestampMs)}",
                            color = KotoColors.TextMuted,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
