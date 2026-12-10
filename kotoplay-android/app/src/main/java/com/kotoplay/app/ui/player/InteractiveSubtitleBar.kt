package com.kotoplay.app.ui.player

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotoplay.app.data.preferences.PlayerSettings
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.data.preferences.SubtitleAlign
import com.kotoplay.app.data.preferences.SubtitleOutlineMode
import com.kotoplay.app.domain.japanese.AnkiState
import com.kotoplay.app.domain.japanese.SubtitleToken
import com.kotoplay.app.ui.theme.KotoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveSubtitleBar(
    tokens: List<SubtitleToken>,
    tokensMatchText: Boolean,
    rawText: String,
    secondaryText: String,
    showFurigana: Boolean,
    settings: PlayerSettings,
    secondaryMode: SecondarySubMode,
    secondaryRevealed: Boolean,
    selectedRange: IntRange?,
    onTokenClick: (SubtitleToken) -> Unit,
    onRevealSecondary: () -> Unit,
    modifier: Modifier = Modifier,
    ankiStates: Map<String, AnkiState> = emptyMap(),
    useAnkiColors: Boolean = false
) {
    if (rawText.isBlank() && secondaryText.isBlank()) return

    val fontSizeSp = settings.subtitleFontSizeSp
    val secondaryFontSizeSp = settings.secondaryFontSizeSp
    val furiganaFontSp = (fontSizeSp * settings.furiganaScale).coerceIn(8f, 22f)
    val furiganaLineSp = (furiganaFontSp * 1.18f).coerceAtLeast(furiganaFontSp + 1f)
    val mainLineSp = fontSizeSp * 1.24f

    val bgVisible = settings.showSubtitleBackground && settings.subtitleBgOpacity > 0.01f
    val bgBaseColor = Color(settings.subtitleBgColorHex)
    val textColor = Color(settings.subtitleTextColorHex)
    val furiganaColor = Color(settings.furiganaColorHex)
    val secondaryColor = Color(settings.secondaryTextColorHex)
    val mainWeight = if (settings.subtitleBold) FontWeight.Bold else FontWeight.Normal
    val cornerRadius = settings.subtitleCornerRadiusDp.coerceIn(0f, 24f).dp

    val strokePxMain = with(LocalDensity.current) {
        when (settings.subtitleOutlineMode) {
            SubtitleOutlineMode.NONE -> 0f
            SubtitleOutlineMode.SOFT -> 2.8.dp.toPx()
            SubtitleOutlineMode.STRONG -> 5.0.dp.toPx()
        }
    }
    val strokePxSub = with(LocalDensity.current) {
        when (settings.subtitleOutlineMode) {
            SubtitleOutlineMode.NONE -> 0f
            SubtitleOutlineMode.SOFT -> 2.2.dp.toPx()
            SubtitleOutlineMode.STRONG -> 3.8.dp.toPx()
        }
    }
    val strokePxFuri = with(LocalDensity.current) {
        when (settings.subtitleOutlineMode) {
            SubtitleOutlineMode.NONE -> 0f
            SubtitleOutlineMode.SOFT -> 1.8.dp.toPx()
            SubtitleOutlineMode.STRONG -> 3.0.dp.toPx()
        }
    }

    val colAlignment = when (settings.subtitleAlign) {
        SubtitleAlign.LEFT -> Alignment.Start
        SubtitleAlign.CENTER -> Alignment.CenterHorizontally
        SubtitleAlign.RIGHT -> Alignment.End
    }
    val flowArrangement = when (settings.subtitleAlign) {
        SubtitleAlign.LEFT -> Arrangement.Start
        SubtitleAlign.CENTER -> Arrangement.Center
        SubtitleAlign.RIGHT -> Arrangement.End
    }
    val textAlign = when (settings.subtitleAlign) {
        SubtitleAlign.LEFT -> TextAlign.Start
        SubtitleAlign.CENTER -> TextAlign.Center
        SubtitleAlign.RIGHT -> TextAlign.End
    }

    val primaryShape = RoundedCornerShape(cornerRadius)
    val useTokens = tokensMatchText && tokens.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = colAlignment
    ) {
        if (rawText.isNotBlank()) {
            val containerModifier = if (bgVisible) {
                Modifier
                    .clip(primaryShape)
                    .background(bgBaseColor.copy(alpha = settings.subtitleBgOpacity.coerceIn(0f, 1f)))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = (settings.subtitleBgOpacity * 0.12f).coerceIn(0f, 0.12f)),
                        shape = primaryShape
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            } else {
                Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            }

            Box(modifier = containerModifier) {
                if (!useTokens) {
                    // Fallback com exatamente a mesma altura da linha de furigana para evitar "pulinho"
                    val lines = rawText.split("\n")
                    Column(horizontalAlignment = colAlignment) {
                        lines.forEachIndexed { idx, line ->
                            if (idx > 0) Spacer(modifier = Modifier.height(4.dp))
                            Column(
                                horizontalAlignment = colAlignment,
                                modifier = Modifier
                                    .border(1.dp, Color.Transparent, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 2.dp, vertical = 1.dp)
                            ) {
                                if (showFurigana) {
                                    Text(
                                        text = "\u200B",
                                        color = Color.Transparent,
                                        fontSize = furiganaFontSp.sp,
                                        lineHeight = furiganaLineSp.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                                StyledSubtitleText(
                                    text = line,
                                    color = textColor,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = mainLineSp.sp,
                                    fontWeight = mainWeight,
                                    textAlign = textAlign,
                                    strokeWidthPx = strokePxMain,
                                    showShadow = settings.subtitleShadow
                                )
                            }
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = flowArrangement,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        for (token in tokens) {
                            if (token.surface == "\n") {
                                Spacer(modifier = Modifier.fillMaxWidth().height(4.dp))
                                continue
                            }
                            val isSelected = selectedRange != null &&
                                token.startIndex < (selectedRange.last + 1) &&
                                token.endIndex > selectedRange.first

                            // Estilo Migaku: cor por status no Anki
                            val ankiState = if (useAnkiColors && !token.isPunctuation) {
                                ankiStates[token.baseForm ?: token.surface]
                                    ?: ankiStates[token.surface]
                                    ?: ankiStates[token.reading ?: ""]
                            } else null
                            val ankiColor = ankiState?.color

                            val tokenShape = RoundedCornerShape(6.dp)
                            val tokenBg = if (isSelected) KotoColors.Vermilion.copy(alpha = 0.34f) else Color.Transparent
                            val tokenBorder = if (isSelected) KotoColors.Vermilion.copy(alpha = 0.88f) else Color.Transparent

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(tokenShape)
                                    .background(tokenBg)
                                    .border(1.dp, tokenBorder, tokenShape)
                                    .then(
                                        if (!token.isPunctuation) {
                                            Modifier.clickable { onTokenClick(token) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = if (token.isPunctuation) 0.dp else 2.dp, vertical = 1.dp)
                            ) {
                                if (showFurigana) {
                                    val reading = token.reading
                                    if (!reading.isNullOrEmpty()) {
                                        StyledSubtitleText(
                                            text = reading,
                                            color = if (isSelected) KotoColors.Amber else furiganaColor,
                                            fontSize = furiganaFontSp.sp,
                                            lineHeight = furiganaLineSp.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            strokeWidthPx = strokePxFuri,
                                            showShadow = settings.subtitleShadow,
                                            maxLines = 1
                                        )
                                    } else {
                                        // Reserva altura idêntica em todos os tokens para zero pulo vertical
                                        Text(
                                            text = "\u200B",
                                            color = Color.Transparent,
                                            fontSize = furiganaFontSp.sp,
                                            lineHeight = furiganaLineSp.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                StyledSubtitleText(
                                    text = token.surface,
                                    color = if (isSelected) Color.White else (ankiColor ?: textColor),
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = mainLineSp.sp,
                                    fontWeight = mainWeight,
                                    textAlign = TextAlign.Center,
                                    strokeWidthPx = strokePxMain,
                                    showShadow = settings.subtitleShadow
                                )
                            }
                        }
                    }
                }
            }
        }

        if (secondaryText.isNotBlank() && secondaryMode != SecondarySubMode.HIDDEN) {
            Spacer(modifier = Modifier.height(6.dp))
            val isBlurred = secondaryMode == SecondarySubMode.BLURRED && !secondaryRevealed
            val secShape = RoundedCornerShape((settings.subtitleCornerRadiusDp * 0.72f).coerceIn(0f, 18f).dp)
            val secShowBg = bgVisible || (isBlurred && Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
            val secBgAlpha = if (bgVisible) (settings.subtitleBgOpacity * 0.86f).coerceIn(0.15f, 0.96f) else 0.52f

            Box(
                modifier = Modifier
                    .then(
                        if (secShowBg) {
                            Modifier
                                .clip(secShape)
                                .background(bgBaseColor.copy(alpha = secBgAlpha))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        } else {
                            Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        }
                    )
                    .clickable(enabled = secondaryMode == SecondarySubMode.BLURRED) {
                        onRevealSecondary()
                    }
            ) {
                val displayText = if (isBlurred && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    "Toque para revelar tradução"
                } else {
                    secondaryText
                }
                val displayColor = if (isBlurred && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    KotoColors.TextMuted
                } else {
                    secondaryColor
                }
                val blurMod = if (isBlurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(8.dp)
                } else {
                    Modifier
                }

                StyledSubtitleText(
                    text = displayText,
                    color = displayColor,
                    fontSize = secondaryFontSizeSp.sp,
                    lineHeight = (secondaryFontSizeSp * 1.28f).sp,
                    fontWeight = if (settings.subtitleBold) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = textAlign,
                    strokeWidthPx = strokePxSub,
                    showShadow = settings.subtitleShadow,
                    modifier = blurMod
                )
            }
        }
    }
}

@Composable
internal fun StyledSubtitleText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    strokeWidthPx: Float,
    showShadow: Boolean,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    val shadow = if (showShadow) {
        Shadow(
            color = Color.Black.copy(alpha = 0.92f),
            offset = Offset(0f, 2f),
            blurRadius = if (strokeWidthPx > 0f) 4f else 7f
        )
    } else {
        null
    }

    if (strokeWidthPx > 0.5f) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = Color.Black.copy(alpha = 0.95f),
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = fontWeight,
                textAlign = textAlign,
                maxLines = maxLines,
                style = TextStyle(
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    drawStyle = Stroke(
                        width = strokeWidthPx,
                        miter = 4f,
                        join = StrokeJoin.Round
                    ),
                    shadow = shadow
                )
            )
            Text(
                text = text,
                color = color,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = fontWeight,
                textAlign = textAlign,
                maxLines = maxLines,
                style = TextStyle(
                    fontSize = fontSize,
                    lineHeight = lineHeight
                )
            )
        }
    } else {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            modifier = modifier,
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = lineHeight,
                shadow = shadow
            )
        )
    }
}
