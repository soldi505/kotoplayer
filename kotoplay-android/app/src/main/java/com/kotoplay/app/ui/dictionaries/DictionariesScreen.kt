package com.kotoplay.app.ui.dictionaries

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.kotoplay.app.data.db.DictionaryMetaEntity
import com.kotoplay.app.data.yomitan.ImportProgress
import com.kotoplay.app.ui.player.BadgeChip
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.launch

@Composable
fun DictionariesScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as KotoPlayApp
    val repo = app.dictionaryRepository
    val scope = rememberCoroutineScope()

    val dictionaries by repo.dictionariesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var importProgress by remember { mutableStateOf<ImportProgress?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val zipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                feedback = null
                importProgress = ImportProgress("Abrindo arquivo .zip...", 0.02f)
                runCatching {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Não foi possível abrir o arquivo selecionado.")
                    repo.importYomitanZip(stream) { prog ->
                        importProgress = prog
                    }
                }.onSuccess { imported ->
                    feedback = "Importado: ${imported.title} (${imported.termCount} termos, ${imported.metaCount} pitch/freq, ${imported.kanjiCount} kanjis)"
                }.onFailure { err ->
                    feedback = "Erro ao importar: ${err.message}"
                }
                importProgress = null
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KotoColors.InkBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = "Dicionários Offline",
                    color = KotoColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Compatível com arquivos .zip do Yomitan / Yomichan (termos, pitch accent, frequência e kanjis).",
                    color = KotoColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                    enabled = importProgress == null,
                    colors = ButtonDefaults.buttonColors(containerColor = KotoColors.Vermilion),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar .zip")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            feedback = null
                            importProgress = ImportProgress("Carregando dicionário demo...", 0.1f)
                            runCatching {
                                repo.importBundledSampleDictionary { importProgress = it }
                            }.onSuccess {
                                feedback = "Dicionário demo carregado (${it.termCount} termos)!"
                            }.onFailure {
                                feedback = "Erro: ${it.message}"
                            }
                            importProgress = null
                        }
                    },
                    enabled = importProgress == null
                ) {
                    Text("Carregar Demo", color = KotoColors.TextPrimary)
                }
            }
        }

        importProgress?.let { prog ->
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KotoColors.InkCard)
                        .border(1.dp, KotoColors.Vermilion.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text(prog.stage, color = KotoColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    if (prog.detail.isNotBlank()) {
                        Text(prog.detail, color = KotoColors.TextSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { prog.percent.coerceIn(0f, 1f) },
                        color = KotoColors.Vermilion,
                        trackColor = KotoColors.InkElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                }
            }
        }

        feedback?.let { msg ->
            item {
                val isErr = msg.startsWith("Erro")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isErr) KotoColors.VermilionDim else KotoColors.MatchaDim)
                        .padding(12.dp)
                ) {
                    Text(
                        text = msg,
                        color = if (isErr) Color(0xFFFFD4D2) else KotoColors.Matcha,
                        fontSize = 12.5.sp
                    )
                }
            }
        }

        if (dictionaries.isEmpty()) {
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.MenuBook, null, tint = KotoColors.TextMuted, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Nenhum dicionário instalado", color = KotoColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Toque em \"Importar .zip\" para adicionar JMdict, Jitendex, Kanjidic ou Kanjium.",
                            color = KotoColors.TextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        } else {
            itemsIndexed(dictionaries, key = { _, d -> d.id }) { idx, dict ->
                DictionaryCard(
                    meta = dict,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < dictionaries.lastIndex,
                    onToggle = { enabled -> scope.launch { repo.toggleDictionary(dict.id, enabled) } },
                    onMoveUp = { scope.launch { repo.moveDictionary(dict.id, moveUp = true) } },
                    onMoveDown = { scope.launch { repo.moveDictionary(dict.id, moveUp = false) } },
                    onDelete = { scope.launch { repo.deleteDictionary(dict.id) } }
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(KotoColors.InkSurface)
                    .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Dicionários Yomitan recomendados",
                    color = KotoColors.Amber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text("• JMdict / Jitendex (PT, EN ou monolíngue JP) — definições", color = KotoColors.TextSecondary, fontSize = 12.sp)
                Text("• Kanjium Pitch Accents — curvas de entonação", color = KotoColors.TextSecondary, fontSize = 12.sp)
                Text("• JPDB / Innocent Corpus — tags de frequência", color = KotoColors.TextSecondary, fontSize = 12.sp)
                Text("• KANJIDIC — leituras ON/KUN, traços e JLPT", color = KotoColors.TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DictionaryCard(
    meta: DictionaryMetaEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = meta.title,
                    color = if (meta.enabled) KotoColors.TextPrimary else KotoColors.TextMuted,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Rev. ${meta.revision} • formato v${meta.formatVersion}",
                    color = KotoColors.TextMuted,
                    fontSize = 11.5.sp
                )
            }
            Switch(
                checked = meta.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = KotoColors.Vermilion
                )
            )
        }
        if (meta.description.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = meta.description,
                color = KotoColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (meta.termCount > 0) {
                BadgeChip("${meta.termCount} termos", KotoColors.IndigoDim, KotoColors.Indigo)
            }
            if (meta.metaCount > 0) {
                BadgeChip("${meta.metaCount} pitch/freq", KotoColors.AmberDim, KotoColors.Amber)
            }
            if (meta.kanjiCount > 0) {
                BadgeChip("${meta.kanjiCount} kanjis", KotoColors.MatchaDim, KotoColors.Matcha)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ArrowUpward, "Subir", tint = if (canMoveUp) KotoColors.TextSecondary else KotoColors.InkBorder, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ArrowDownward, "Descer", tint = if (canMoveDown) KotoColors.TextSecondary else KotoColors.InkBorder, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.DeleteOutline, "Excluir", tint = KotoColors.Vermilion, modifier = Modifier.size(18.dp))
            }
        }
    }
}
