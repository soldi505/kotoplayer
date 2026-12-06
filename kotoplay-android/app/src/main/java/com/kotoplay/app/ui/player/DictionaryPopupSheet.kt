package com.kotoplay.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotoplay.app.data.repository.FullLookupResponse
import com.kotoplay.app.data.repository.KanjiLookupResult
import com.kotoplay.app.data.repository.TermLookupResult
import com.kotoplay.app.domain.japanese.KanaUtils
import com.kotoplay.app.ui.theme.KotoColors

@Composable
fun DictionaryPopupCard(
    response: FullLookupResponse,
    onAdjustWindow: (Int) -> Unit,
    onShiftStart: (Int) -> Unit,
    onToggleFavorite: (TermLookupResult) -> Unit,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember(response.querySurface) { mutableIntStateOf(0) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp, max = 380.dp),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = KotoColors.InkSurface,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    KotoColors.InkBorder,
                    RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                )
        ) {
            // Barra superior: termo buscado + ajuste fino de seleção (estilo jidoujisho)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KotoColors.InkCard)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallCircleButton(Icons.Default.ChevronLeft, "Anterior") { onShiftStart(-1) }
                Spacer(Modifier.width(4.dp))
                SmallCircleButton(Icons.Default.Remove, "Diminuir seleção") { onAdjustWindow(-1) }
                Spacer(Modifier.width(8.dp))

                Text(
                    text = response.querySurface,
                    color = KotoColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )

                SmallCircleButton(Icons.Default.Add, "Expandir seleção") { onAdjustWindow(1) }
                Spacer(Modifier.width(4.dp))
                SmallCircleButton(Icons.Default.ChevronRight, "Próximo") { onShiftStart(1) }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = KotoColors.TextSecondary)
                }
            }

            // Abas Palavras / Kanji
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PopupTabChip(
                    label = "Palavras (${response.terms.size})",
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 }
                )
                PopupTabChip(
                    label = "Kanji (${response.kanji.size})",
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 }
                )
            }

            HorizontalDivider(color = KotoColors.InkBorder, thickness = 0.8.dp)

            if (activeTab == 0) {
                if (response.terms.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum termo encontrado para \"${response.querySurface}\".\nAjuste a seleção (+/-) ou importe um dicionário Yomitan (.zip) como JMdict.",
                            color = KotoColors.TextSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { Spacer(Modifier.height(4.dp)) }
                        items(response.terms, key = { "${it.expression}_${it.reading}_${it.matchedSurface}" }) { term ->
                            TermEntryCard(
                                term = term,
                                onToggleFavorite = { onToggleFavorite(term) },
                                onSpeak = { onSpeak(term.reading.ifBlank { term.expression }) }
                            )
                        }
                        item { Spacer(Modifier.height(14.dp)) }
                    }
                }
            } else {
                if (response.kanji.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum kanji indexado neste trecho.",
                            color = KotoColors.TextSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item { Spacer(Modifier.height(4.dp)) }
                        items(response.kanji, key = { "${it.character}_${it.dictionaryTitle}" }) { k ->
                            KanjiEntryCard(kanji = k)
                        }
                        item { Spacer(Modifier.height(14.dp)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TermEntryCard(
    term: TermLookupResult,
    onToggleFavorite: () -> Unit,
    onSpeak: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KotoColors.InkCard)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (term.reading.isNotBlank() && term.reading != term.expression) {
                    Text(
                        text = term.reading,
                        color = KotoColors.Amber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = term.expression,
                    color = KotoColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(onClick = onSpeak, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.VolumeUp,
                    contentDescription = "Ouvir pronúncia",
                    tint = KotoColors.TextSecondary
                )
            }
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (term.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favoritar",
                    tint = if (term.isFavorite) KotoColors.Amber else KotoColors.TextSecondary
                )
            }
        }

        // Cadeia de desconjugação + tags + frequência
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            if (term.deinflectionReasons.isNotEmpty()) {
                BadgeChip(
                    text = "${term.matchedSurface} ← ${term.deinflectionReasons.joinToString(" ← ")}",
                    bg = KotoColors.IndigoDim,
                    fg = KotoColors.Indigo
                )
            }
            for (tag in term.termTags) {
                BadgeChip(text = tag, bg = KotoColors.MatchaDim, fg = KotoColors.Matcha)
            }
            for (freq in term.frequencies.take(2)) {
                BadgeChip(text = freq.display, bg = KotoColors.AmberDim, fg = KotoColors.Amber)
            }
        }

        // Gráfico de Pitch Accent (estilo Kanjium / Yomitan)
        val firstPitch = term.pitches.firstOrNull()
        if (firstPitch != null && firstPitch.reading.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (pos in firstPitch.positions.take(3)) {
                    PitchAccentDiagram(reading = firstPitch.reading, downstep = pos)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Definições agrupadas por dicionário
        for (group in term.definitions) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                BadgeChip(text = group.dictionaryTitle, bg = KotoColors.VermilionDim, fg = KotoColors.Vermilion)
                for (tag in group.definitionTags.take(5)) {
                    BadgeChip(text = tag, bg = KotoColors.InkElevated, fg = KotoColors.TextSecondary)
                }
            }
            group.glossary.forEachIndexed { idx, line ->
                Text(
                    text = if (group.glossary.size > 1) "${idx + 1}. $line" else line,
                    color = KotoColors.TextPrimary.copy(alpha = 0.94f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun PitchAccentDiagram(
    reading: String,
    downstep: Int,
    modifier: Modifier = Modifier
) {
    val moras = remember(reading) { KanaUtils.splitMoras(reading) }
    if (moras.isEmpty()) return
    val highs = remember(reading, downstep) { KanaUtils.pitchHighFlags(downstep, moras.size) }
    val accentColor = when {
        downstep == 0 -> KotoColors.Matcha
        downstep == 1 -> KotoColors.Vermilion
        downstep == moras.size -> KotoColors.Indigo
        else -> KotoColors.Amber
    }
    val cellWidthDp = 22.dp
    val totalCells = moras.size + 1

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(KotoColors.InkElevated)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(cellWidthDp * totalCells)
                .height(18.dp)
        ) {
            val stepX = size.width / totalCells
            val highY = 5.dp.toPx()
            val lowY = size.height - 4.dp.toPx()
            val points = highs.mapIndexed { idx, isHigh ->
                Offset(x = stepX * idx + stepX / 2f, y = if (isHigh) highY else lowY)
            }
            for (i in 0 until points.lastIndex) {
                val isDrop = highs[i] && !highs[i + 1]
                drawLine(
                    color = if (isDrop) KotoColors.Vermilion else accentColor,
                    start = points[i],
                    end = points[i + 1],
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            points.forEachIndexed { idx, pt ->
                val isParticle = idx == points.lastIndex
                if (isParticle) {
                    drawCircle(
                        color = KotoColors.InkElevated,
                        radius = 3.2.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = accentColor,
                        radius = 3.2.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                } else {
                    drawCircle(
                        color = accentColor,
                        radius = 3.3.dp.toPx(),
                        center = pt
                    )
                }
            }
        }
        Row {
            for (m in moras) {
                Box(modifier = Modifier.width(cellWidthDp), contentAlignment = Alignment.Center) {
                    Text(text = m, color = KotoColors.TextPrimary, fontSize = 11.sp, maxLines = 1)
                }
            }
            Box(modifier = Modifier.width(cellWidthDp), contentAlignment = Alignment.Center) {
                Text(text = "◦", color = KotoColors.TextMuted, fontSize = 10.sp)
            }
        }
        Text(
            text = KanaUtils.pitchTypeLabel(downstep, moras.size),
            color = accentColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KanjiEntryCard(kanji: KanjiLookupResult) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KotoColors.InkCard)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(KotoColors.InkElevated),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = kanji.character,
                color = KotoColors.TextPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = kanji.meanings.joinToString("; "),
                color = KotoColors.TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            if (kanji.onyomi.isNotEmpty()) {
                Text(
                    text = "ON: ${kanji.onyomi.joinToString("・")}",
                    color = KotoColors.Indigo,
                    fontSize = 12.sp
                )
            }
            if (kanji.kunyomi.isNotEmpty()) {
                Text(
                    text = "KUN: ${kanji.kunyomi.joinToString("・")}",
                    color = KotoColors.Matcha,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (kanji.jlpt.isNotBlank()) {
                    BadgeChip(text = kanji.jlpt, bg = KotoColors.AmberDim, fg = KotoColors.Amber)
                }
                if (kanji.strokes.isNotBlank()) {
                    BadgeChip(text = "${kanji.strokes} traços", bg = KotoColors.InkElevated, fg = KotoColors.TextSecondary)
                }
                if (kanji.grade.isNotBlank()) {
                    BadgeChip(text = "Grau ${kanji.grade}", bg = KotoColors.InkElevated, fg = KotoColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun SmallCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(KotoColors.InkElevated)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = KotoColors.TextPrimary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PopupTabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) KotoColors.Vermilion else KotoColors.InkCard)
            .border(
                1.dp,
                if (selected) KotoColors.Vermilion else KotoColors.InkBorder,
                RoundedCornerShape(999.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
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
fun BadgeChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
