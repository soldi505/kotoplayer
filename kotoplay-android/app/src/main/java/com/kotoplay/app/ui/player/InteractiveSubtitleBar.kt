package com.kotoplay.app.ui.player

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.domain.japanese.SubtitleToken
import com.kotoplay.app.ui.theme.KotoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveSubtitleBar(
    tokens: List<SubtitleToken>,
    rawText: String,
    secondaryText: String,
    showFurigana: Boolean,
    fontSizeSp: Float,
    secondaryFontSizeSp: Float,
    bgOpacity: Float,
    secondaryMode: SecondarySubMode,
    secondaryRevealed: Boolean,
    selectedRange: IntRange?,
    onTokenClick: (SubtitleToken) -> Unit,
    onRevealSecondary: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (rawText.isBlank() && secondaryText.isBlank()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (rawText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0C12).copy(alpha = bgOpacity.coerceIn(0f, 0.96f)))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (tokens.isEmpty()) {
                    Text(
                        text = rawText,
                        color = KotoColors.TextPrimary,
                        fontSize = fontSizeSp.sp,
                        textAlign = TextAlign.Center,
                        style = subtitleShadowStyle(fontSizeSp)
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.Center,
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

                            val tokenShape = RoundedCornerShape(6.dp)
                            val tokenBg = when {
                                isSelected -> KotoColors.Vermilion.copy(alpha = 0.34f)
                                else -> Color.Transparent
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(tokenShape)
                                    .background(tokenBg)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                1.dp,
                                                KotoColors.Vermilion.copy(alpha = 0.85f),
                                                tokenShape
                                            )
                                        } else Modifier
                                    )
                                    .then(
                                        if (!token.isPunctuation) {
                                            Modifier.clickable { onTokenClick(token) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = if (token.isPunctuation) 0.dp else 2.dp, vertical = 1.dp)
                            ) {
                                if (showFurigana) {
                                    Text(
                                        text = token.reading.orEmpty(),
                                        color = if (isSelected) KotoColors.Amber else KotoColors.TextSecondary,
                                        fontSize = (fontSizeSp * 0.42f).coerceIn(9f, 15f).sp,
                                        lineHeight = (fontSizeSp * 0.48f).coerceIn(10f, 16f).sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = token.surface,
                                    color = if (isSelected) Color.White else KotoColors.TextPrimary,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.25f).sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    style = subtitleShadowStyle(fontSizeSp)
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
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0C12).copy(alpha = (bgOpacity * 0.85f).coerceIn(0.25f, 0.9f)))
                    .clickable(enabled = secondaryMode == SecondarySubMode.BLURRED) {
                        onRevealSecondary()
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (isBlurred && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                        "Toque para revelar tradução"
                    } else {
                        secondaryText
                    },
                    color = if (isBlurred && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                        KotoColors.TextMuted
                    } else {
                        Color(0xFFD6DCE8)
                    },
                    fontSize = secondaryFontSizeSp.sp,
                    textAlign = TextAlign.Center,
                    modifier = if (isBlurred && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        Modifier.blur(8.dp)
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

private fun subtitleShadowStyle(fontSizeSp: Float) = TextStyle(
    fontSize = fontSizeSp.sp,
    shadow = Shadow(
        color = Color.Black.copy(alpha = 0.85f),
        offset = Offset(0f, 2f),
        blurRadius = 6f
    )
)
