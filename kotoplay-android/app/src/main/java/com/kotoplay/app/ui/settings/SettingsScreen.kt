package com.kotoplay.app.ui.settings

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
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
import com.kotoplay.app.data.preferences.PlayerSettings
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val prefs = (context.applicationContext as KotoPlayApp).playerPreferences
    val settings by prefs.settingsFlow.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KotoColors.InkBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text("Ajustes", color = KotoColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Personalize legendas, furigana e comportamento de imersão.", color = KotoColors.TextSecondary, fontSize = 13.sp)
            }
        }

        // Preview ao vivo da legenda
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF182238))
                    .padding(vertical = 22.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A0C12).copy(alpha = settings.subtitleBgOpacity))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (settings.showFurigana) {
                                Text(
                                    text = "でんしゃ      く",
                                    color = KotoColors.TextSecondary,
                                    fontSize = (settings.subtitleFontSizeSp * 0.42f).coerceIn(9f, 15f).sp
                                )
                            }
                            Text(
                                text = "もうすぐ電車が来るよ。",
                                color = KotoColors.TextPrimary,
                                fontSize = settings.subtitleFontSizeSp.sp
                            )
                        }
                    }
                    if (settings.secondarySubMode != SecondarySubMode.HIDDEN) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (settings.secondarySubMode == SecondarySubMode.BLURRED) {
                                "O trem já vai chegar. (borrada até tocar)"
                            } else {
                                "O trem já vai chegar."
                            },
                            color = KotoColors.TextSecondary,
                            fontSize = settings.secondaryFontSizeSp.sp
                        )
                    }
                }
            }
        }

        item {
            SettingCard(title = "Aparência da legenda") {
                SliderRow(
                    label = "Tamanho da legenda JP",
                    valueText = "${settings.subtitleFontSizeSp.roundToInt()} sp",
                    value = settings.subtitleFontSizeSp,
                    range = 16f..36f,
                    onValueChange = { v -> scope.launch { prefs.update { it.copy(subtitleFontSizeSp = v) } } }
                )
                SliderRow(
                    label = "Tamanho da 2ª legenda (PT/EN)",
                    valueText = "${settings.secondaryFontSizeSp.roundToInt()} sp",
                    value = settings.secondaryFontSizeSp,
                    range = 11f..22f,
                    onValueChange = { v -> scope.launch { prefs.update { it.copy(secondaryFontSizeSp = v) } } }
                )
                SliderRow(
                    label = "Opacidade do fundo",
                    valueText = "${(settings.subtitleBgOpacity * 100).roundToInt()}%",
                    value = settings.subtitleBgOpacity,
                    range = 0f..0.95f,
                    onValueChange = { v -> scope.launch { prefs.update { it.copy(subtitleBgOpacity = v) } } }
                )
                Spacer(Modifier.height(6.dp))
                Text("Modo padrão da 2ª legenda", color = KotoColors.TextPrimary, fontSize = 13.5.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SecondarySubMode.VISIBLE to "Visível",
                        SecondarySubMode.BLURRED to "Borrada",
                        SecondarySubMode.HIDDEN to "Oculta"
                    ).forEach { (mode, label) ->
                        val active = settings.secondarySubMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) KotoColors.Vermilion else KotoColors.InkCard)
                                .border(1.dp, if (active) KotoColors.Vermilion else KotoColors.InkBorder, RoundedCornerShape(10.dp))
                                .clickable { scope.launch { prefs.update { it.copy(secondarySubMode = mode) } } }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (active) Color.White else KotoColors.TextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            SettingCard(title = "Imersão & Reprodução") {
                SwitchRow(
                    title = "Mostrar furigana automaticamente",
                    subtitle = "Exibe a leitura em hiragana sobre os kanjis reconhecidos",
                    checked = settings.showFurigana,
                    onCheckedChange = { c -> scope.launch { prefs.update { it.copy(showFurigana = c) } } }
                )
                SwitchRow(
                    title = "Pausar ao tocar em uma palavra",
                    subtitle = "Retoma automaticamente ao fechar o popup do dicionário",
                    checked = settings.pauseOnWordTap,
                    onCheckedChange = { c -> scope.launch { prefs.update { it.copy(pauseOnWordTap = c) } } }
                )
                SwitchRow(
                    title = "Auto-pause ao fim de cada legenda",
                    subtitle = "Ótimo para leitura intensiva e treino de shadowing",
                    checked = settings.autoPausePerSubtitle,
                    onCheckedChange = { c -> scope.launch { prefs.update { it.copy(autoPausePerSubtitle = c) } } }
                )
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "KotoPlay v1.0.0 •言プレイ • Inspirado no jidoujisho",
                    color = KotoColors.TextMuted,
                    fontSize = 11.5.sp
                )
            }
        }
    }
}

@Composable
private fun SettingCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KotoColors.InkSurface)
            .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = KotoColors.Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = KotoColors.TextPrimary, fontSize = 13.5.sp)
            Text(valueText, color = KotoColors.Vermilion, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = KotoColors.Vermilion,
                activeTrackColor = KotoColors.Vermilion,
                inactiveTrackColor = KotoColors.InkElevated
            )
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = KotoColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = KotoColors.TextSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = KotoColors.Vermilion
            )
        )
    }
}
