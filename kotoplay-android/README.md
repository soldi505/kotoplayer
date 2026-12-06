# KotoPlay (言プレイ) — Reprodutor de Vídeo Android para Imersão em Japonês

App Android nativo (**Kotlin + Jetpack Compose + Media3 ExoPlayer + Room**) inspirado no **jidoujisho**, feito para assistir vídeos com legendas interativas em japonês e dicionários **Yomitan / Yomichan offline (`.zip`)**.

## Recursos incluídos

- **Vídeos locais & streaming**
  - Reproduz arquivos locais (`MP4`, `MKV`, `WebM`) via **Media3 (ExoPlayer)** e captura também faixas de legenda embutidas (`onCues`).
  - Suporta **YouTube** (IFrame Player sincronizado com legendas externas clicáveis) e **URLs diretas / streams (HLS `.m3u8`, DASH `.mpd`, MP4)**.
  - Aceita abrir vídeos direto do gerenciador de arquivos (`ACTION_VIEW`) e compartilhar links do YouTube direto pro app (`ACTION_SEND`).
  - Inclui **Modo Demo Offline** (`夕暮れの約束`) para testar legendas, furigana, pitch accent e desconjugação assim que instalar o APK.
- **Legendas interativas (`.srt`, `.ass`/`.ssa`, `.vtt`)**
  - Suporte a **legenda dupla** (japonês principal + tradução PT/EN secundária com 3 modos: *Visível*, *Borrada — toque para revelar*, *Oculta*).
  - Auto-detecção de codificação UTF-8, UTF-16 e Shift_JIS.
  - Remoção limpa de tags de estilo ASS (`{\pos}`, `{\an8}`, `{\fad}`, desenhos `{\p1}`).
  - **Furigana** automático sobre kanjis reconhecidos.
- **Dicionário offline Yomitan / Yomichan (`.zip`)**
  - Importação direta em lote para SQLite (**Room**) com barra de progresso em tempo real.
  - Suporta `term_bank_*.json` (incluindo **`structured-content` v3** do Jitendex/JMdict moderno), `term_meta_bank_*.json` (**Pitch Accent** + **Frequência**) e `kanji_bank_*.json`.
  - Já vem com o dicionário `sample_yomitan_dict.zip` (PT/EN + pitch + frequência + kanjis) embutido e carregado na primeira abertura.
  - **Desconjugador de japonês** (`-て`, `-た`, `-ない`, `-ます`, `-ている`, `-ちゃう`, `-てくる`, `-たい`, `-そう`, potencial, passivo, causativo, volitivo, condicional `-ば`/`-たら`, adjetivos `-i`/`-na` e irregulares `する`/`来る`/`行く`).
  - **Gráfico de Pitch Accent** desenhado em Canvas (Heiban, Atamadaka, Nakadaka, Odaka) + pronúncia via **TTS japonês (`ja-JP`)**.
  - Ajuste fino da seleção caractere-a-caractere (`<` `-` `+` `>`) no popup.
- **Controles de imersão estilo jidoujisho**
  - Fala anterior / Repetir fala atual / Próxima fala
  - **Auto-pause** ao final de cada legenda
  - **Loop** contínuo da frase atual
  - **Offset de sincronia** (`-500ms`, `-100ms`, `0`, `+100ms`, `+500ms`)
  - **Gaveta de transcrição** pesquisável (toque pula para o timestamp exato)
  - Histórico automático de palavras consultadas + **Favoritas ★** com frase de contexto e compartilhamento em TSV.

---

## Como gerar o `.apk`

### Opção 1: Grátis na nuvem via GitHub Actions (sem instalar Android Studio!)
1. Crie um repositório (público ou privado) no [GitHub](https://github.com/new).
2. Envie o conteúdo da pasta `kotoplay-android/` para a branch `main`.
3. Abra a aba **Actions** → o workflow **`Build KotoPlay Android APK`** rodará os testes unitários e gerará o APK automaticamente em ~3 minutos.
4. Clique na execução concluída e baixe o artefato **`kotoplay-android-debug-apk`** (`app-debug.apk`).
5. Transfira para o celular Android e instale (habilitando *"Instalar apps desconhecidos"* se solicitado).

### Opção 2: Localmente no Android Studio
1. Abra o **Android Studio** (versão Ladybug ou mais recente, com JDK 17 e Android SDK Platform 35).
2. Vá em **File → Open** e selecione a pasta `kotoplay-android/`.
3. Aguarde o Gradle sincronizar (o `gradle/wrapper/gradle-wrapper.properties` já fixa **Gradle 8.11.1**; se o Android Studio oferecer criar o wrapper, aceite).
4. Clique em **Run ▶** com seu celular via USB, ou vá em **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

---

## Dicionários Yomitan recomendados (`.zip`)

Na aba **Dicionários** do app, toque em **Importar .zip** para adicionar dicionários gratuitos da comunidade Yomitan:
- **Definições:** `Jitendex` (EN, muito completo) ou `JMdict` (disponível em **Português**, Inglês, Espanhol, etc.)
- **Monolíngue (JP):** `明鏡国語辞典`, `大辞林`, `新明解` ou `JMdict` JP
- **Pitch Accent:** `Kanjium Pitch Accents`
- **Frequência:** `JPDB v2.2` ou `Innocent Corpus`
- **Kanji:** `KANJIDIC`

> **Dica de desempenho:** dicionários muito grandes (ex: Jitendex ~40 MB zipado) podem levar de 30 a 90 segundos na primeira importação porque o app indexa centenas de milhares de entradas no SQLite. Depois disso, a busca ao tocar nas legendas é instantânea e 100% offline.
