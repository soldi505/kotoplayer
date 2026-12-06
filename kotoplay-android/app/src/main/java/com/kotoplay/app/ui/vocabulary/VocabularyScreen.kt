package com.kotoplay.app.ui.vocabulary

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.db.SavedWordEntity
import com.kotoplay.app.data.subtitle.formatTimestamp
import com.kotoplay.app.ui.player.BadgeChip
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun VocabularyScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as KotoPlayApp
    val dao = app.database.savedWordDao()
    val scope = rememberCoroutineScope()

    val allWords by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var onlyFavorites by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    val filtered = remember(allWords, onlyFavorites, search) {
        allWords.filter { w ->
            (!onlyFavorites || w.isFavorite) &&
                (search.isBlank() ||
                    w.expression.contains(search, true) ||
                    w.reading.contains(search, true) ||
                    w.meaningSummary.contains(search, true) ||
                    w.contextSentence.contains(search, true))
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
                        text = "${allWords.size} consultadas • ${allWords.count { it.isFavorite }} favoritas",
                        color = KotoColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                }
                if (filtered.isNotEmpty()) {
                    IconButton(onClick = {
                        val tsv = buildString {
                            appendLine("Palavra\tLeitura\tPitch\tSignificado\tFrase")
                            for (w in filtered) {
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPill("Histórico (${allWords.size})", !onlyFavorites) { onlyFavorites = false }
                FilterPill("Favoritas ★ (${allWords.count { it.isFavorite }})", onlyFavorites) { onlyFavorites = true }
                Spacer(Modifier.weight(1f))
                if (!onlyFavorites && allWords.any { !it.isFavorite }) {
                    TextButton(onClick = { scope.launch(Dispatchers.IO) { dao.clearNonFavorites() } }) {
                        Text("Limpar", color = KotoColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filtrar palavra, leitura ou frase...") },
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

        if (filtered.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(KotoColors.InkSurface)
                        .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(16.dp))
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (onlyFavorites) "Toque na estrela ★ dentro do popup do dicionário para salvar palavras aqui."
                        else "As palavras que você consultar nas legendas serão registradas aqui automaticamente.",
                        color = KotoColors.TextMuted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { word ->
                SavedWordCard(
                    word = word,
                    onToggleFav = { scope.launch(Dispatchers.IO) { dao.setFavorite(word.id, !word.isFavorite) } },
                    onDelete = { scope.launch(Dispatchers.IO) { dao.deleteById(word.id) } }
                )
            }
        }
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
