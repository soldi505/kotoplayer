package com.kotoplay.app.ui.stats

import android.content.Context
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.preferences.PlayerSettings
import com.kotoplay.app.data.repository.AnkiConnectClient
import com.kotoplay.app.data.repository.AnkiDroidRepository
import com.kotoplay.app.data.repository.StudyTotals
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun StudyScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as KotoPlayApp
    val scope = rememberCoroutineScope()
    val days by app.statsRepository.recentFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val count by app.ankiRepository.countFlow.collectAsStateWithLifecycle(initialValue = 0)
    val settings by app.playerPreferences.settingsFlow.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    var totals by remember { mutableStateOf(StudyTotals()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var ankiIp by rememberSaveable { mutableStateOf("") }
    var ankiApiKey by remember { mutableStateOf("") }
    var ankiDeck by rememberSaveable { mutableStateOf("") }
    var ankiField by rememberSaveable { mutableStateOf("") }
    var ankiDroidDeck by rememberSaveable { mutableStateOf("") }
    var ankiDroidField by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(days) { totals = app.statsRepository.totals() }
    val syncAnkiDroid: () -> Unit = {
        busy = true
        message = "Lendo a coleção do AnkiDroid…"
        scope.launch {
            message = try {
                app.ankiDroidRepository.sync(context.contentResolver, ankiDroidDeck, ankiDroidField).message
            } catch (e: Exception) {
                "Falha ao ler o AnkiDroid: ${e.message ?: "confira se o app está instalado e a permissão foi concedida"}"
            } finally { busy = false }
        }
    }
    val ankiDroidPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            message = "Permissão de leitura negada. Para usar a API oficial, conceda a permissão ao KotoPlay nas configurações do Android."
        } else {
            syncAnkiDroid()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            message = "Importando…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "arquivo.apkg"
                    val stream = context.contentResolver.openInputStream(uri) ?: error("Não foi possível abrir o arquivo")
                    stream.use { app.ankiRepository.importFile(it, name) }.message
                }.getOrElse { "Falha na importação: ${it.message}" }
            }
            message = result
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().background(KotoColors.InkBg).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Imersão", color = KotoColors.TextPrimary, fontSize = 28.sp)
        Text("🔥 ${totals.streakDays} dias de sequência", color = KotoColors.TextPrimary, fontSize = 20.sp)
        Text("${totals.totalWatchMinutes} min assistidos · ${totals.totalLookups} consultas · ${totals.totalSaved} palavras salvas", color = KotoColors.TextSecondary)
        Text("Últimos 7 dias", color = KotoColors.TextPrimary, fontSize = 18.sp)
        val byDate = days.associateBy { it.date }
        val formatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
        val calendar = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
        repeat(7) {
            val date = formatter.format(calendar.time)
            val minutes = (byDate[date]?.watchSeconds ?: 0L) / 60L
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(date.substring(5), color = KotoColors.TextSecondary)
                LinearProgressIndicator(progress = { (minutes / 60f).coerceIn(0f, 1f) }, modifier = Modifier.weight(1f).padding(top = 8.dp))
                Text("${minutes} min", color = KotoColors.TextPrimary)
            }
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        HorizontalDivider()
        Text("Anki", color = KotoColors.TextPrimary, fontSize = 22.sp)
        Text("$count expressões importadas. Young e mature contam como conhecidas; aprendendo e novas, como não conhecidas.", color = KotoColors.TextSecondary)
        Text("AnkiDroid neste dispositivo", color = KotoColors.TextPrimary, fontSize = 18.sp)
        Text("Lê cartões, notas e agendamento pela API oficial do AnkiDroid. A sincronização é somente leitura: não cria, modifica nem remove cartões ou dados na coleção. Permita o acesso quando o Android solicitar.", color = KotoColors.TextSecondary)
        OutlinedTextField(value = ankiDroidDeck, onValueChange = { ankiDroidDeck = it }, label = { Text("Baralho do AnkiDroid (vazio: todos)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = ankiDroidField, onValueChange = { ankiDroidField = it }, label = { Text("Campo japonês (vazio: automático)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy, onClick = {
            if (!isAnkiDroidInstalled(context)) {
                message = "Instale e abra o AnkiDroid neste dispositivo antes de sincronizar."
            } else if (ContextCompat.checkSelfPermission(context, AnkiDroidRepository.READ_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
                message = "Aguardando sua autorização para ler a coleção do AnkiDroid…"
                ankiDroidPermission.launch(AnkiDroidRepository.READ_PERMISSION)
            } else {
                syncAnkiDroid()
            }
        }) { Text("Sincronizar AnkiDroid") }
        Text("Sincronizar com Anki no computador", color = KotoColors.TextPrimary, fontSize = 18.sp)
        Text("Deixe o Anki e o AnkiConnect abertos no PC e conecte o celular à mesma rede. No AnkiConnect, configure webBindAddress como 0.0.0.0, reinicie o Anki e libere a porta 8765 no firewall. Informe aqui o IP local do PC; não use localhost.", color = KotoColors.TextSecondary)
        OutlinedTextField(value = ankiIp, onValueChange = { ankiIp = it }, label = { Text("IP local do computador") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = ankiApiKey, onValueChange = { ankiApiKey = it }, label = { Text("API key (opcional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = ankiDeck, onValueChange = { ankiDeck = it }, label = { Text("Baralho (vazio: todos)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = ankiField, onValueChange = { ankiField = it }, label = { Text("Campo japonês (vazio: automático)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy, onClick = {
            busy = true
            message = "Conectando ao Anki…"
            scope.launch {
                message = try {
                    AnkiConnectClient(app.database).sync(ankiIp, ankiDeck, ankiField, ankiApiKey).message
                } catch (e: Exception) {
                    "Falha ao sincronizar: ${e.message ?: "verifique o IP, o AnkiConnect e o firewall"}"
                } finally { busy = false }
            }
        }) { Text("Sincronizar AnkiConnect") }
        Text("A conexão local não é criptografada: use apenas em rede confiável e nunca exponha a porta 8765 à internet. A API key, se informada, fica apenas nesta tela. Desative o acesso remoto após usar.", color = KotoColors.TextSecondary)
        Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Importar arquivo Anki") }
        Text("Importa pacotes .apkg/.colpkg antigos e modernos (incluindo coleções Zstandard), .anki2/.anki21/.anki21b, JSON e CSV/TSV/TXT. Para recuperar o progresso, inclua o agendamento no pacote. Em arquivos de texto, o KotoPlay tenta identificar automaticamente os campos japoneses, mas não há estados de revisão.", color = KotoColors.TextSecondary)
        if (message.isNotBlank()) Text(message, color = KotoColors.TextPrimary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Colorir legendas pelo Anki", color = KotoColors.TextPrimary)
            Switch(checked = settings.useAnkiKnowledge, onCheckedChange = { value -> scope.launch { app.playerPreferences.update { it.copy(useAnkiKnowledge = value) } } })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Registrar estatísticas", color = KotoColors.TextPrimary)
            Switch(checked = settings.trackStudyStats, onCheckedChange = { value -> scope.launch { app.playerPreferences.update { it.copy(trackStudyStats = value) } } })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mostrar análise do episódio", color = KotoColors.TextPrimary)
            Switch(checked = settings.showEpisodeWordStats, onCheckedChange = { value -> scope.launch { app.playerPreferences.update { it.copy(showEpisodeWordStats = value) } } })
        }
    }
}

@Suppress("DEPRECATION")
private fun isAnkiDroidInstalled(context: Context): Boolean = runCatching {
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        context.packageManager.getPackageInfo(
            AnkiDroidRepository.ANKIDROID_PACKAGE,
            PackageManager.PackageInfoFlags.of(0L)
        )
    } else {
        context.packageManager.getPackageInfo(AnkiDroidRepository.ANKIDROID_PACKAGE, 0)
    }
    true
}.getOrDefault(false)
