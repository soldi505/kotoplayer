package com.kotoplay.app.ui.home

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.db.MediaHistoryEntity
import com.kotoplay.app.data.subtitle.formatTimestamp
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import com.kotoplay.app.ui.player.ExternalSubHint
import com.kotoplay.app.ui.player.ExternalSubtitlesCodec
import com.kotoplay.app.ui.player.MediaLaunchRequest
import com.kotoplay.app.ui.player.MediaSourceType
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    onOpenPlayer: (MediaLaunchRequest) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as KotoPlayApp
    val scope = rememberCoroutineScope()

    val recentMedia by app.database.mediaHistoryDao()
        .observeRecent()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val dicts by app.dictionaryRepository.dictionariesFlow
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showUrlDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    var pendingSubUri by remember { mutableStateOf<Uri?>(null) }
    var selectedStatsEntry by remember { mutableStateOf<MediaHistoryEntity?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val displayName = resolveName(context, uri) ?: "Vídeo local"
            onOpenPlayer(
                MediaLaunchRequest(
                    title = displayName,
                    sourceUri = uri.toString(),
                    sourceType = MediaSourceType.LOCAL,
                    primarySubUri = pendingSubUri?.toString()
                )
            )
            pendingSubUri = null
        }
    }

    val subPrePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingSubUri = uri
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KotoColors.InkBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Cabeçalho com marca
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(KotoColors.Vermilion),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "KotoPlay",
                            color = KotoColors.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "言プレイ",
                            color = KotoColors.Vermilion,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val enabledDicts = dicts.count { it.enabled }
                    val totalTerms = dicts.filter { it.enabled }.sumOf { it.termCount }
                    Text(
                        text = if (enabledDicts > 0) {
                            "$enabledDicts dicionário(s) offline • $totalTerms termos ativos"
                        } else {
                            "Nenhum dicionário ativo • importe um .zip Yomitan"
                        },
                        color = KotoColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Card de ações principais
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActionTile(
                    icon = Icons.Default.FolderOpen,
                    title = "Vídeo local",
                    subtitle = "MP4, MKV, WebM",
                    accent = KotoColors.Vermilion,
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                    modifier = Modifier.weight(1f)
                )
                ActionTile(
                    icon = Icons.Default.Link,
                    title = "YouTube / URL",
                    subtitle = "Links e streams",
                    accent = KotoColors.Amber,
                    onClick = { showUrlDialog = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Legenda opcional pré-selecionada
        if (pendingSubUri != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KotoColors.MatchaDim)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Subtitles, null, tint = KotoColors.Matcha, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Legenda pronta: ${resolveName(context, pendingSubUri!!) ?: "anexada"}",
                        color = KotoColors.TextPrimary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { pendingSubUri = null }) {
                        Text("Limpar", color = KotoColors.Matcha, fontSize = 12.sp)
                    }
                }
            }
        }

        // Card de cena demo offline (teste instantâneo!)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF28172B), Color(0xFF1A2238))
                        )
                    )
                    .border(1.dp, KotoColors.Vermilion.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .clickable {
                        onOpenPlayer(
                            MediaLaunchRequest(
                                title = "夕暮れの約束 (Cena Demo)",
                                sourceUri = "kotoplay://demo/yuugure",
                                sourceType = MediaSourceType.DEMO
                            )
                        )
                    }
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TESTAR AGORA • OFFLINE",
                            color = KotoColors.Amber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "夕暮れの約束 — Promessa ao Entardecer",
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "14 falas em japonês natural + PT ocultável + dicionário Yomitan com pitch accent e desconjugação.",
                            color = KotoColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(KotoColors.Vermilion),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                    }
                }
            }
        }

        // Histórico recente
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 6.dp)
            ) {
                Icon(Icons.Default.History, null, tint = KotoColors.TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(
                        text = "Continuar assistindo",
                        color = KotoColors.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (recentMedia.isNotEmpty()) {
                        Text(
                            text = "Toque para continuar · segure para ver estatísticas de palavras",
                            color = KotoColors.TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        if (recentMedia.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KotoColors.InkSurface)
                        .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Seus vídeos locais e links do YouTube aparecerão aqui com a posição e a legenda salvas.",
                        color = KotoColors.TextMuted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(recentMedia, key = { it.id }) { item ->
                HistoryRow(
                    entry = item,
                    onLongClick = { selectedStatsEntry = item },
                    onClick = {
                        val type = runCatching { MediaSourceType.valueOf(item.sourceType) }
                            .getOrDefault(MediaSourceType.LOCAL)
                        onOpenPlayer(
                            MediaLaunchRequest(
                                title = item.title,
                                sourceUri = item.sourceUri,
                                sourceType = type,
                                primarySubUri = item.primarySubUri,
                                secondarySubUri = item.secondarySubUri,
                                primarySubName = item.primarySubName,
                                secondarySubName = item.secondarySubName,
                                resumePositionMs = item.lastPositionMs,
                                initialOffsetMs = item.subtitleOffsetMs,
                                externalSubtitleChoices = historySubtitleChoices(item)
                            )
                        )
                    },
                    onDelete = {
                        scope.launch(Dispatchers.IO) {
                            app.database.mediaHistoryDao().deleteById(item.id)
                        }
                    }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    selectedStatsEntry?.let { entry ->
        EpisodeWordStatsDialog(
            entry = entry,
            onDismiss = { selectedStatsEntry = null }
        )
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = KotoColors.InkSurface,
            title = { Text("Abrir YouTube ou URL de vídeo", color = KotoColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Cole um link do YouTube ou URL direta (.mp4, .mkv, .m3u8). Você também pode anexar uma legenda .srt/.ass/.vtt.",
                        color = KotoColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Link do vídeo") },
                        placeholder = { Text("https://youtu.be/... ou https://.../video.mp4") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KotoColors.Vermilion,
                            unfocusedBorderColor = KotoColors.InkBorder,
                            focusedTextColor = KotoColors.TextPrimary,
                            unfocusedTextColor = KotoColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Título (opcional)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KotoColors.Vermilion,
                            unfocusedBorderColor = KotoColors.InkBorder,
                            focusedTextColor = KotoColors.TextPrimary,
                            unfocusedTextColor = KotoColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { subPrePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Subtitles, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = pendingSubUri?.let { resolveName(context, it) }
                                ?: "Anexar legenda JP (.srt / .ass / .vtt)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = KotoColors.Vermilion),
                    enabled = urlInput.isNotBlank(),
                    onClick = {
                        val trimmed = urlInput.trim()
                        val isYt = YouTubeUrlUtils.isYouTubeUrl(trimmed)
                        val title = titleInput.trim().ifBlank {
                            if (isYt) "YouTube (${YouTubeUrlUtils.extractVideoId(trimmed)})"
                            else trimmed.substringAfterLast('/').ifBlank { "Stream" }
                        }
                        showUrlDialog = false
                        onOpenPlayer(
                            MediaLaunchRequest(
                                title = title,
                                sourceUri = trimmed,
                                sourceType = if (isYt) MediaSourceType.YOUTUBE else MediaSourceType.STREAM,
                                primarySubUri = pendingSubUri?.toString()
                            )
                        )
                        urlInput = ""
                        titleInput = ""
                        pendingSubUri = null
                    }
                ) {
                    Text("Abrir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text("Cancelar", color = KotoColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            color = KotoColors.TextPrimary,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = subtitle,
            color = KotoColors.TextSecondary,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun EpisodeWordStatsDialog(
    entry: MediaHistoryEntity,
    onDismiss: () -> Unit
) {
    val total = entry.totalWordCount.coerceAtLeast(0)
    val known = entry.knownWordCount.coerceIn(0, total)
    val notKnown = total - known
    val knownPercent = if (total > 0) ((known.toLong() * 100L) / total).toInt() else 0
    val notKnownPercent = 100 - knownPercent

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KotoColors.InkSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Estatísticas de palavras", color = KotoColors.TextPrimary, fontWeight = FontWeight.Bold)
                Text(
                    entry.title,
                    color = KotoColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            if (total == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Ainda não há estatísticas salvas para este episódio.",
                        color = KotoColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    Text(
                        "Abra o episódio e carregue uma legenda para analisar as palavras em relação à lista do Anki importada no KotoPlay.",
                        color = KotoColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "$total palavras únicas analisadas",
                        color = KotoColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Conhecidas no Anki",
                            color = KotoColors.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "$known / $total · $knownPercent%",
                            color = KotoColors.Matcha,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { knownPercent / 100f },
                        color = KotoColors.Matcha,
                        trackColor = KotoColors.InkElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Não conhecidas ou em aprendizado",
                            color = KotoColors.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "$notKnown / $total · $notKnownPercent%",
                            color = KotoColors.Amber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        "Valores calculados na última análise, com a coleção Anki que estava salva naquele momento.",
                        color = KotoColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = KotoColors.Vermilion)
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    entry: MediaHistoryEntity,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val known = entry.knownWordCount.coerceIn(0, entry.totalWordCount.coerceAtLeast(0))
    val total = entry.totalWordCount.coerceAtLeast(0)
    val unknown = (total - known).coerceAtLeast(0)
    val knownPercent = entry.knownPercent.coerceIn(0, 100)
    val unknownPercent = (100 - knownPercent).coerceAtLeast(0)
    val subtitleChoices = ExternalSubtitlesCodec.decode(entry.externalSubtitleChoicesJson)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
            .combinedClickable(
                onClickLabel = "Continuar assistindo",
                onLongClickLabel = "Mostrar estatísticas de palavras",
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            HistoryThumbnail(entry)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    color = KotoColors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val info = buildString {
                    append(entry.sourceType.lowercase().replaceFirstChar { it.uppercase() })
                    if (entry.durationMs > 0L) {
                        append(" • ${formatTimestamp(entry.lastPositionMs)} / ${formatTimestamp(entry.durationMs)}")
                    }
                    if (entry.lastPlayedAt > 0L) {
                        val date = DateFormat.getDateTimeInstance(
                            DateFormat.SHORT,
                            DateFormat.SHORT,
                            Locale.getDefault()
                        ).format(Date(entry.lastPlayedAt))
                        append(" • $date")
                    }
                }
                Text(
                    text = info,
                    color = KotoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitleInfo = listOfNotNull(
                    entry.primarySubName?.takeIf { it.isNotBlank() }?.let { "JP: $it" },
                    entry.secondarySubName?.takeIf { it.isNotBlank() }?.let { "2ª: $it" }
                ).joinToString(" • ").ifBlank {
                    subtitleChoices.size.takeIf { it > 0 }?.let { "Legendas do servidor: $it opção(ões)" }.orEmpty()
                }
                if (subtitleInfo.isNotBlank()) {
                    Text(
                        text = subtitleInfo,
                        color = KotoColors.TextMuted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (total > 0) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "Anki: $known/$total conhecidas ($knownPercent%) · $unknown desconhecidas ($unknownPercent%)",
                        color = KotoColors.Matcha,
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { knownPercent / 100f },
                        color = KotoColors.Matcha,
                        trackColor = KotoColors.InkElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                } else if (entry.primarySubUri == null && subtitleChoices.isEmpty()) {
                    Text(
                        text = "Carregue uma legenda para ver a análise de vocabulário do episódio.",
                        color = KotoColors.TextMuted,
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Remover", tint = KotoColors.TextMuted)
            }
        }
        if (entry.durationMs > 0L) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = KotoColors.Vermilion,
                trackColor = KotoColors.InkElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(99.dp))
            )
        }
    }
}

@Composable
private fun HistoryThumbnail(entry: MediaHistoryEntity) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = entry.sourceUri) {
        value = withContext(Dispatchers.IO) { loadHistoryThumbnail(context, entry) }
    }
    Box(
        modifier = Modifier
            .size(width = 96.dp, height = 66.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(KotoColors.InkCard),
        contentAlignment = Alignment.Center
    ) {
        val cover = bitmap
        if (cover != null) {
            Image(
                bitmap = cover.asImageBitmap(),
                contentDescription = "Capa de ${entry.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.OndemandVideo,
                contentDescription = "Vídeo sem miniatura disponível",
                tint = if (entry.sourceType == "YOUTUBE") KotoColors.Vermilion else KotoColors.Amber,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

private fun loadHistoryThumbnail(context: android.content.Context, entry: MediaHistoryEntity): Bitmap? {
    val cacheName = stableThumbnailHash(entry.sourceUri)
    val cacheFile = File(context.cacheDir, "history_cover_$cacheName.jpg")
    if (cacheFile.isFile) {
        BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { return it }
    }

    val bitmap = if (entry.sourceType == "YOUTUBE") {
        loadYouTubeThumbnail(entry.sourceUri)
    } else {
        extractVideoFrame(context, entry.sourceUri)
    } ?: return null

    runCatching {
        cacheFile.outputStream().use { stream -> bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream) }
    }
    return bitmap
}

private fun extractVideoFrame(context: android.content.Context, sourceUri: String): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        val uri = Uri.parse(sourceUri)
        if (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "rtsp") {
            retriever.setDataSource(sourceUri, emptyMap())
        } else {
            retriever.setDataSource(context, uri)
        }
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let(::scaleThumbnail)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun loadYouTubeThumbnail(sourceUri: String): Bitmap? {
    val videoId = YouTubeUrlUtils.extractVideoId(sourceUri) ?: return null
    for (quality in listOf("hqdefault", "mqdefault", "default")) {
        val connection = runCatching {
            (URL("https://img.youtube.com/vi/$videoId/$quality.jpg").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = true
            }
        }.getOrNull() ?: continue
        try {
            if (connection.responseCode !in 200..299) continue
            val bytes = connection.inputStream.use { it.readBytesUpTo(4 * 1024 * 1024) } ?: continue
            decodeThumbnail(bytes)?.let { return it }
        } catch (_: Exception) {
            // Try the next thumbnail quality; the history row still has a video icon fallback.
        } finally {
            connection.disconnect()
        }
    }
    return null
}

private fun java.io.InputStream.readBytesUpTo(maxBytes: Int): ByteArray? {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

private fun decodeThumbnail(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 640 || bounds.outHeight / sample > 360) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let(::scaleThumbnail)
}

private fun scaleThumbnail(bitmap: Bitmap): Bitmap {
    val scale = minOf(1f, 640f / bitmap.width.coerceAtLeast(1), 360f / bitmap.height.coerceAtLeast(1))
    if (scale >= 1f) return bitmap
    val scaled = Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true
    )
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

private fun stableThumbnailHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .take(12)
    .joinToString("") { Integer.toHexString(it.toInt() and 0xFF).padStart(2, '0') }

private fun historySubtitleChoices(entry: MediaHistoryEntity): List<ExternalSubHint> {
    val choices = LinkedHashMap<String, ExternalSubHint>()
    ExternalSubtitlesCodec.decode(entry.externalSubtitleChoicesJson).forEach { choices[it.uri] = it }
    listOf(entry.primarySubUri to entry.primarySubName).forEach { (uri, name) ->
        if (!uri.isNullOrBlank() && uri !in choices) {
            choices[uri] = ExternalSubHint(uri, name?.takeIf { it.isNotBlank() } ?: "Legenda salva")
        }
    }
    return choices.values.toList()
}

private fun resolveName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}
