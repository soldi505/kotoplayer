package com.kotoplay.app.ui.home

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.kotoplay.app.ui.player.MediaLaunchRequest
import com.kotoplay.app.ui.player.MediaSourceType
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
                Text(
                    text = "Continuar assistindo",
                    color = KotoColors.TextPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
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
                                resumePositionMs = item.lastPositionMs,
                                initialOffsetMs = item.subtitleOffsetMs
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
private fun HistoryRow(
    entry: MediaHistoryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KotoColors.InkCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.OndemandVideo,
                    contentDescription = null,
                    tint = if (entry.sourceType == "YOUTUBE") KotoColors.Vermilion else KotoColors.Amber
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    color = KotoColors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val info = buildString {
                    append(entry.sourceType)
                    if (entry.durationMs > 0L) {
                        append(" • ${formatTimestamp(entry.lastPositionMs)} / ${formatTimestamp(entry.durationMs)}")
                    }
                    entry.primarySubName?.let { append(" • $it") }
                }
                Text(
                    text = info,
                    color = KotoColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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

private fun resolveName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}
