package com.kotoplay.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotoplay.app.data.subtitle.SubtitleCue
import com.kotoplay.app.data.subtitle.findActiveIndex
import com.kotoplay.app.data.subtitle.formatTimestamp
import com.kotoplay.app.ui.theme.KotoColors

@Composable
fun TranscriptDrawer(
    cues: List<SubtitleCue>,
    secondaryCues: List<SubtitleCue>,
    activeIndex: Int,
    onCueClick: (SubtitleCue) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(cues, query) {
        if (query.isBlank()) cues
        else cues.filter { it.text.contains(query.trim(), ignoreCase = true) }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex, query) {
        if (query.isBlank() && activeIndex in cues.indices) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(320.dp),
        color = KotoColors.InkSurface,
        shadowElevation = 20.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .border(1.dp, KotoColors.InkBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transcrição",
                        color = KotoColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "${cues.size} falas • toque para pular",
                        color = KotoColors.TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = KotoColors.TextSecondary)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar palavra ou kanji...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KotoColors.Vermilion,
                    unfocusedBorderColor = KotoColors.InkBorder,
                    focusedTextColor = KotoColors.TextPrimary,
                    unfocusedTextColor = KotoColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )

            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = KotoColors.InkBorder)

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item { Spacer(Modifier.height(6.dp)) }
                items(filtered, key = { it.index }) { cue ->
                    val isActive = cue.index == activeIndex
                    val mid = (cue.startMs + cue.endMs) / 2L
                    val secIdx = remember(cue.index, secondaryCues) {
                        secondaryCues.findActiveIndex(mid, 0L)
                    }
                    val secText = if (secIdx in secondaryCues.indices) secondaryCues[secIdx].text else ""

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) KotoColors.VermilionDim else KotoColors.InkCard)
                            .border(
                                1.dp,
                                if (isActive) KotoColors.Vermilion else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onCueClick(cue) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = formatTimestamp(cue.startMs),
                            color = if (isActive) KotoColors.Vermilion else KotoColors.TextMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = cue.text,
                            color = KotoColors.TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        if (secText.isNotBlank()) {
                            Text(
                                text = secText,
                                color = KotoColors.TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
