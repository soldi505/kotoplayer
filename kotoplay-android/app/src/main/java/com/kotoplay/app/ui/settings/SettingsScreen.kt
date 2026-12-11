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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.preferences.PlayerSettings
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.data.preferences.SubtitleAlign
import com.kotoplay.app.data.preferences.SubtitleOutlineMode
import com.kotoplay.app.domain.japanese.SubtitleToken
import com.kotoplay.app.ui.player.InteractiveSubtitleBar
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val TEXT_COLORS = listOf(
    0xFFF2F4F8L to "Branco suave",
    0xFFFFFFFFL to "Branco puro",
    0xFFFFE57FL to "Amarelo",
    0xFF80DEEAL to "Ciano",
    0xFFA5F3C7L to "Menta",
    0xFFF8BBD0L to "Rosa"
)

private val FURIGANA_COLORS = listOf(
    0xFFB8C0D0L to "Cinza claro",
    0xFFFFFFFFL to "Branco",
    0xFFF0B44CL to "Âmbar",
    0xFF80DEEAL to "Ciano",
    0xFF3CC6A0L to "Matcha",
    0xFFFFE57FL to "Amarelo"
)

private val SECONDARY_COLORS = listOf(
    0xFFD6DCE8L to "Cinza claro",
    0xFFFFFFFFL to "Branco",
    0xFFFFE57FL to "Amarelo",
    0xFF9BA3B4L to "Discreto",
    0xFF80DEEAL to "Ciano"
)

private val BG_COLORS = listOf(
    0xFF0A0C12L to "Sumi",
    0xFF000000L to "Preto",
    0xFF0D1B2AL to "Azul noite",
    0xFF1E222BL to "Grafite",
    0xFF211610L to "Sépia"
)

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val prefs = (context.applicationContext as KotoPlayApp).playerPreferences
    val settings by prefs.settingsFlow.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    val scope = rememberCoroutineScope()

    val updatePrefs: ((PlayerSettings) -> PlayerSettings) -> Unit = { transform ->
        scope.launch { prefs.update(transform) }
    }

    val previewTokens = remember {
        listOf(
            SubtitleToken(surface = "もうすぐ", startIndex = 0, endIndex = 4, reading = null, isPunctuation = false),
            SubtitleToken(surface = "電車", startIndex = 4, endIndex = 6, reading = "でんしゃ", isPunctuation = false),
            SubtitleToken(surface = "が", startIndex = 6, endIndex = 7, reading = null, isPunctuation = false),
            SubtitleToken(surface = "来", startIndex = 7, endIndex = 8, reading = "く", isPunctuation = false),
            SubtitleToken(surface = "るよ", startIndex = 8, endIndex = 10, reading = null, isPunctuation = false),
            SubtitleToken(surface = "。", startIndex = 10, endIndex = 11, reading = null, isPunctuation = true)
        )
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
                Text("Ajustes", color = KotoColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Personalize legendas, fundo, contorno, gestos e comportamento do player.",
                    color = KotoColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        }

        // Preview ao vivo real da legenda sobre uma cena simulada (claro/escuro)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF2A3B66),
                                Color(0xFF8C5368),
                                Color(0xFFD88C5A),
                                Color(0xFF262030)
                            )
                        )
                    )
                    .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(16.dp))
                    .padding(vertical = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                InteractiveSubtitleBar(
                    tokens = previewTokens,
                    tokensMatchText = true,
                    rawText = "もうすぐ電車が来るよ。",
                    secondaryText = "O trem já vai chegar.",
                    showFurigana = settings.showFurigana,
                    settings = settings,
                    secondaryMode = if (settings.secondarySubMode == SecondarySubMode.HIDDEN) {
                        SecondarySubMode.HIDDEN
                    } else {
                        SecondarySubMode.VISIBLE
                    },
                    secondaryRevealed = true,
                    selectedRange = null,
                    onTokenClick = {},
                    onRevealSecondary = {}
                )
            }
        }

        // 1) Fundo & Posição das Legendas
        item {
            SettingCard(title = "Legendas — Fundo & Posição") {
                SwitchRow(
                    title = "Exibir fundo da legenda",
                    subtitle = "Desligue para deixar o texto direto sobre o vídeo (use contorno para boa leitura)",
                    checked = settings.showSubtitleBackground,
                    onCheckedChange = { c -> updatePrefs { it.copy(showSubtitleBackground = c) } }
                )

                if (settings.showSubtitleBackground) {
                    SliderRow(
                        label = "Opacidade do fundo",
                        valueText = "${(settings.subtitleBgOpacity * 100).roundToInt()}%",
                        value = settings.subtitleBgOpacity,
                        range = 0.05f..1.0f,
                        onValueChange = { v -> updatePrefs { it.copy(subtitleBgOpacity = v) } }
                    )
                    SliderRow(
                        label = "Arredondamento dos cantos",
                        valueText = "${settings.subtitleCornerRadiusDp.roundToInt()} dp",
                        value = settings.subtitleCornerRadiusDp,
                        range = 0f..24f,
                        onValueChange = { v -> updatePrefs { it.copy(subtitleCornerRadiusDp = v) } }
                    )
                    ColorPaletteRow(
                        label = "Cor do fundo",
                        colors = BG_COLORS,
                        selectedHex = settings.subtitleBgColorHex,
                        onSelect = { hex -> updatePrefs { it.copy(subtitleBgColorHex = hex) } }
                    )
                }

                SliderRow(
                    label = "Posição vertical (margem inferior)",
                    valueText = "${settings.subtitleBottomMarginDp.roundToInt()} dp",
                    value = settings.subtitleBottomMarginDp,
                    range = 4f..140f,
                    onValueChange = { v -> updatePrefs { it.copy(subtitleBottomMarginDp = v) } }
                )

                SegmentedRow(
                    label = "Alinhamento",
                    options = SubtitleAlign.entries.map { it to it.label },
                    selected = settings.subtitleAlign,
                    onSelect = { align -> updatePrefs { it.copy(subtitleAlign = align) } }
                )
            }
        }

        // 2) Texto, Cores & Contorno das Legendas
        item {
            SettingCard(title = "Legendas — Texto, Cores & Contorno") {
                SliderRow(
                    label = "Tamanho da legenda JP",
                    valueText = "${settings.subtitleFontSizeSp.roundToInt()} sp",
                    value = settings.subtitleFontSizeSp,
                    range = 14f..42f,
                    onValueChange = { v -> updatePrefs { it.copy(subtitleFontSizeSp = v) } }
                )
                SliderRow(
                    label = "Tamanho do furigana",
                    valueText = "${(settings.furiganaScale * 100).roundToInt()}%",
                    value = settings.furiganaScale,
                    range = 0.32f..0.65f,
                    onValueChange = { v -> updatePrefs { it.copy(furiganaScale = v) } }
                )
                SliderRow(
                    label = "Tamanho da 2ª legenda (PT/EN)",
                    valueText = "${settings.secondaryFontSizeSp.roundToInt()} sp",
                    value = settings.secondaryFontSizeSp,
                    range = 10f..26f,
                    onValueChange = { v -> updatePrefs { it.copy(secondaryFontSizeSp = v) } }
                )

                SwitchRow(
                    title = "Negrito (Bold)",
                    subtitle = "Deixa os caracteres mais grossos e fáceis de ler",
                    checked = settings.subtitleBold,
                    onCheckedChange = { c -> updatePrefs { it.copy(subtitleBold = c) } }
                )

                SegmentedRow(
                    label = "Contorno do texto (borda preta)",
                    options = SubtitleOutlineMode.entries.map { it to it.label },
                    selected = settings.subtitleOutlineMode,
                    onSelect = { mode -> updatePrefs { it.copy(subtitleOutlineMode = mode) } }
                )

                SwitchRow(
                    title = "Sombra no texto",
                    subtitle = "Adiciona sombra projetada sob as letras",
                    checked = settings.subtitleShadow,
                    onCheckedChange = { c -> updatePrefs { it.copy(subtitleShadow = c) } }
                )

                ColorPaletteRow(
                    label = "Cor da legenda JP",
                    colors = TEXT_COLORS,
                    selectedHex = settings.subtitleTextColorHex,
                    onSelect = { hex -> updatePrefs { it.copy(subtitleTextColorHex = hex) } }
                )

                ColorPaletteRow(
                    label = "Cor do furigana",
                    colors = FURIGANA_COLORS,
                    selectedHex = settings.furiganaColorHex,
                    onSelect = { hex -> updatePrefs { it.copy(furiganaColorHex = hex) } }
                )

                ColorPaletteRow(
                    label = "Cor da 2ª legenda",
                    colors = SECONDARY_COLORS,
                    selectedHex = settings.secondaryTextColorHex,
                    onSelect = { hex -> updatePrefs { it.copy(secondaryTextColorHex = hex) } }
                )

                SegmentedRow(
                    label = "Modo padrão da 2ª legenda",
                    options = listOf(
                        SecondarySubMode.VISIBLE to "Visível",
                        SecondarySubMode.BLURRED to "Borrada",
                        SecondarySubMode.HIDDEN to "Oculta"
                    ),
                    selected = settings.secondarySubMode,
                    onSelect = { mode -> updatePrefs { it.copy(secondarySubMode = mode) } }
                )

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        val def = PlayerSettings()
                        updatePrefs { cur ->
                            cur.copy(
                                subtitleFontSizeSp = def.subtitleFontSizeSp,
                                secondaryFontSizeSp = def.secondaryFontSizeSp,
                                furiganaScale = def.furiganaScale,
                                showSubtitleBackground = def.showSubtitleBackground,
                                subtitleBgOpacity = def.subtitleBgOpacity,
                                subtitleBgColorHex = def.subtitleBgColorHex,
                                subtitleTextColorHex = def.subtitleTextColorHex,
                                furiganaColorHex = def.furiganaColorHex,
                                secondaryTextColorHex = def.secondaryTextColorHex,
                                subtitleBold = def.subtitleBold,
                                subtitleOutlineMode = def.subtitleOutlineMode,
                                subtitleShadow = def.subtitleShadow,
                                subtitleBottomMarginDp = def.subtitleBottomMarginDp,
                                subtitleCornerRadiusDp = def.subtitleCornerRadiusDp,
                                subtitleAlign = def.subtitleAlign,
                                secondarySubMode = def.secondarySubMode
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restaurar estilo padrão das legendas", color = KotoColors.TextSecondary, fontSize = 12.5.sp)
                }
            }
        }

        // 3) Player & Gestos (todas desligáveis!)
        item {
            SettingCard(title = "Player & Gestos") {
                SwitchRow(
                    title = "Iniciar vídeo em modo paisagem",
                    subtitle = "Gira automaticamente a tela para horizontal ao abrir um vídeo",
                    checked = settings.startInLandscape,
                    onCheckedChange = { c -> updatePrefs { it.copy(startInLandscape = c) } }
                )
                SwitchRow(
                    title = "Tela cheia imersiva",
                    subtitle = "Oculta a barra de notificações e navegação durante o vídeo",
                    checked = settings.immersiveFullscreen,
                    onCheckedChange = { c -> updatePrefs { it.copy(immersiveFullscreen = c) } }
                )
                SwitchRow(
                    title = "Manter tela acesa",
                    subtitle = "Evita que a tela apague enquanto o player estiver aberto",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { c -> updatePrefs { it.copy(keepScreenOn = c) } }
                )
                SwitchRow(
                    title = "Toque duplo para avançar / voltar",
                    subtitle = "2 toques nas laterais pulam o vídeo e no centro dão Play/Pause",
                    checked = settings.doubleTapSeekEnabled,
                    onCheckedChange = { c -> updatePrefs { it.copy(doubleTapSeekEnabled = c) } }
                )
                if (settings.doubleTapSeekEnabled || settings.showCenterSeekButtons) {
                    SegmentedRow(
                        label = "Intervalo do pulo",
                        options = listOf(5 to "5s", 10 to "10s", 15 to "15s", 30 to "30s"),
                        selected = settings.doubleTapSeekSeconds,
                        onSelect = { sec -> updatePrefs { it.copy(doubleTapSeekSeconds = sec) } }
                    )
                }
                SwitchRow(
                    title = "Gestos verticais (brilho e volume)",
                    subtitle = "Arraste na esquerda para brilho e na direita para volume",
                    checked = settings.verticalGesturesEnabled,
                    onCheckedChange = { c -> updatePrefs { it.copy(verticalGesturesEnabled = c) } }
                )
                SwitchRow(
                    title = "Botões centrais de voltar / avançar",
                    subtitle = "Exibe botões grandes ±${settings.doubleTapSeekSeconds}s ao lado do Play/Pause",
                    checked = settings.showCenterSeekButtons,
                    onCheckedChange = { c -> updatePrefs { it.copy(showCenterSeekButtons = c) } }
                )
                SwitchRow(
                    title = "Mostrar legendas junto com os controles",
                    subtitle = "Ao ocultar os controles, oculta as legendas também; essa opção também fica no menu do player",
                    checked = settings.subtitlesFollowControls,
                    onCheckedChange = { c -> updatePrefs { it.copy(subtitlesFollowControls = c) } }
                )
                SwitchRow(
                    title = "Auto-ocultar controles",
                    subtitle = "Esconde os botões automaticamente após 4 segundos",
                    checked = settings.autoHideControls,
                    onCheckedChange = { c -> updatePrefs { it.copy(autoHideControls = c) } }
                )
                SwitchRow(
                    title = "Preferir áudio japonês",
                    subtitle = "Seleciona uma faixa em japonês ao abrir o vídeo quando houver; desative para usar a escolha padrão",
                    checked = settings.preferJapaneseAudio,
                    onCheckedChange = { c -> updatePrefs { it.copy(preferJapaneseAudio = c) } }
                )
                SwitchRow(
                    title = "Pausar ao desconectar fones",
                    subtitle = "Pausa automaticamente quando fone Bluetooth ou cabo desconecta",
                    checked = settings.pauseOnAudioNoisy,
                    onCheckedChange = { c -> updatePrefs { it.copy(pauseOnAudioNoisy = c) } }
                )
            }
        }

        // 4) Imersão & Dicionário
        item {
            SettingCard(title = "Imersão & Dicionário") {
                SwitchRow(
                    title = "Mostrar furigana automaticamente",
                    subtitle = "Exibe a leitura em hiragana sobre os kanjis reconhecidos",
                    checked = settings.showFurigana,
                    onCheckedChange = { c -> updatePrefs { it.copy(showFurigana = c) } }
                )
                SwitchRow(
                    title = "Pausar ao tocar em uma palavra",
                    subtitle = "Retoma automaticamente ao fechar o popup do dicionário",
                    checked = settings.pauseOnWordTap,
                    onCheckedChange = { c -> updatePrefs { it.copy(pauseOnWordTap = c) } }
                )
                SwitchRow(
                    title = "Auto-pause ao fim de cada legenda",
                    subtitle = "Ótimo para leitura intensiva e treino de shadowing",
                    checked = settings.autoPausePerSubtitle,
                    onCheckedChange = { c -> updatePrefs { it.copy(autoPausePerSubtitle = c) } }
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
                    text = "KotoPlay • 言プレイ • Inspirado no jidoujisho",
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
            value = value.coerceIn(range.start, range.endInclusive),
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
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = KotoColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = KotoColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = KotoColors.Vermilion,
                uncheckedThumbColor = KotoColors.TextSecondary,
                uncheckedTrackColor = KotoColors.InkElevated,
                uncheckedBorderColor = KotoColors.InkBorder
            )
        )
    }
}

@Composable
private fun <T> SegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = KotoColors.TextPrimary, fontSize = 13.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                val active = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) KotoColors.Vermilion else KotoColors.InkCard)
                        .border(
                            1.dp,
                            if (active) KotoColors.Vermilion else KotoColors.InkBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelect(value) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = text,
                        color = if (active) Color.White else KotoColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorPaletteRow(
    label: String,
    colors: List<Pair<Long, String>>,
    selectedHex: Long,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val currentName = colors.firstOrNull { it.first == selectedHex }?.second ?: "Personalizada"
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = KotoColors.TextPrimary, fontSize = 13.5.sp)
            Text(currentName, color = KotoColors.TextSecondary, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.forEach { (hex, _) ->
                val active = hex == selectedHex
                val swatch = Color(hex)
                val isLight = ((hex shr 16) and 0xFF) * 0.299 +
                    ((hex shr 8) and 0xFF) * 0.587 +
                    (hex and 0xFF) * 0.114 > 150.0
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (active) 2.5.dp else 1.dp,
                            color = if (active) KotoColors.Vermilion else Color.White.copy(alpha = 0.28f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (active) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Selecionada",
                            tint = if (isLight) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
