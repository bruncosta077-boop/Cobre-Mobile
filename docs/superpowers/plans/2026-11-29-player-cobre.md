# Player com a cara do Cobre — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Substituir o player em tela cheia do Cobre Mobile pelo design "Toca-discos". Ele terá um modo vinil e um modo capa, progresso em onda e letra em tela própria. A notificação de mídia ganha ícone do Cobre, favoritar, aleatório e capa correta.

**Architecture:** Reescrita do `PlayerPage` em Compose, mantendo a assinatura que o `MainActivity` usa. Os componentes visuais vão para arquivos novos e focados: tokens, onda, palco da arte e tela da letra. A lógica pura (onda, mapeamento de toque, cor sobre o destaque, papel da linha de letra) fica em funções testáveis em JVM. A notificação é configurada no `PlaybackService` com as APIs do Media3 1.11.1. Os favoritos passam a ter uma instância única no processo.

**Tech Stack:** Kotlin 2.2.10, Jetpack Compose (BOM 2024.09.00, Material3), Media3 1.11.1 (ExoPlayer + Session), JUnit 4.13.2.

**Spec:** `docs/superpowers/specs/2026-11-29-player-cobre-design.md` (leia junto com este plano). Mockups: `.superpowers/brainstorm/*/content/player-v2.html`.

## Global Constraints

- minSdk 29, targetSdk 36, compileSdk 36; **nenhuma dependência nova** no Gradle.
- Pacote `app.cobre.mobile`; código em `app/src/main/java/app/cobre/mobile/`; testes em `app/src/test/java/app/cobre/mobile/`.
- **Não há compilador local.** Os passos "rodar teste" acontecem nos **checkpoints de CI**: push para `codex/player-cobre` e workflow **Build APK** (`testDirectDebugUnitTest`, `assembleDirectDebug`, `bundlePlayRelease`, com minify no release). O status é lido em `https://api.github.com/repos/bruncosta077-boop/Cobre-Mobile/actions/runs?branch=codex/player-cobre` e, por job, em `.../actions/runs/<id>/jobs`. Entre checkpoints, escreva o teste antes do código e confira as assinaturas lendo o código existente.
- Para APIs do Media3 e do Compose, use só o que existe nas versões acima. Em caso de dúvida, consulte a documentação de referência da versão exata.
- Cores (tokens do Desktop): carvão `#121110`, grafite `#181614`, linha `#2A2623`, trilho `#3A3430`, creme `#ECE6DF`, pedra `#8D847B`, cobre `#C9773F`, brilho `#E6A06A`, pátina `#6FB5A5`.
- Curva "aquecer": `CubicBezierEasing(.22f, .8f, .24f, 1f)`, com durações de 120, 240 e 480 ms.
- O destaque do player é `MaterialTheme.colorScheme.primary`, ou a cor da capa quando `dynamicAlbumColors` estiver ligado (lógica atual do `albumAccent`).
- Toda área de toque ≥ 48 dp; todo botão de ícone tem `contentDescription` em português.
- Animações (giro do disco, braço, rolagem da letra) desligam quando `Settings.Global.ANIMATOR_DURATION_SCALE == 0`.
- Textos visíveis: "TOCANDO AGORA", "BIBLIOTECA DO CELULAR", "COMPUTADOR · REDE LOCAL", "Letra", "Vinil", "Computador", "Mais", "SINCRONIZADA".
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Duração desconhecida ou zero** (stream que ainda não carregou): a onda não pode dividir por zero. O progresso fica em 0 e o toque não faz nada. → teste `positionAtWithEmptyRangeReturnsStart` na Task 2.
2. **Faixa silenciosa ou áudio mais curto que o número de barras:** sem NaN e sem crash. A onda fica reta, com tamanho igual ao pedido. → testes `silentAudioGivesZeros` e `fewerSamplesThanBuckets` na Task 2.
3. **Paleta do usuário com destaque escuro ou claro** (verde, roxo, amarelo): o ícone do play precisa ter contraste. → teste `onAccentPicksReadableInk` na Task 1.
4. **Letra sem linha ativa** (antes da primeira marca de tempo, ou letra não sincronizada): nenhuma linha destacada e nenhuma rolagem automática. → teste `noActiveLineMeansAllUpcoming` na Task 5.
5. **Favoritar pela notificação com o app em segundo plano:** ao voltar, o coração do player reflete a mudança. → verificação manual no aparelho (Task 8, passo final), porque depende do serviço e da UI no mesmo processo.

---

### Task 1: Tokens, fontes e cor sobre o destaque

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/CobreTokens.kt`
- Create: `app/src/main/res/font/bricolage_grotesque.ttf`, `app/src/main/res/font/jetbrains_mono.ttf`
- Create: `app/src/main/assets/licenses/OFL-Bricolage.txt`, `app/src/main/assets/licenses/OFL-JetBrainsMono.txt` (copiar de `../cobre_desktop/Cobre/fonts/`)
- Test: `app/src/test/java/app/cobre/mobile/CobreTokensTest.kt`

**Interfaces:**
- Produces:
  - `internal object CobreColors { val Carvao; val Grafite; val Linha; val Trilho; val Creme; val Pedra; val Cobre; val Brilho; val Patina }`: todos do tipo `Color`.
  - `internal val WarmEasing: Easing`; `internal const val T_FAST = 120`, `T_BASE = 240`, `T_SLOW = 480`.
  - `internal val CobreDisplay: FontFamily` (pesos 400/600/800) e `internal val CobreMono: FontFamily` (400/500).
  - `internal fun onAccentInk(accentArgb: Int): Int`: devolve carvão `0xFF121110` ou creme `0xFFECE6DF`.
  - `internal fun Modifier.sheen(): Modifier`: brilho radial branco 25 % → 0 no canto superior esquerdo (≈30 %, 18 %).
  - `@Composable internal fun animationsEnabled(): Boolean`

- [ ] **Step 1: Baixar as fontes** (TTF variáveis do repositório oficial; o nome do arquivo no Android precisa ser minúsculo):

```bash
curl -fL -o app/src/main/res/font/bricolage_grotesque.ttf "https://github.com/google/fonts/raw/main/ofl/bricolagegrotesque/BricolageGrotesque%5Bopsz,wdth,wght%5D.ttf"
curl -fL -o app/src/main/res/font/jetbrains_mono.ttf "https://github.com/google/fonts/raw/main/ofl/jetbrainsmono/JetBrainsMono%5Bwght%5D.ttf"
file app/src/main/res/font/*.ttf
```
Esperado: os dois arquivos aparecem como "TrueType Font data". Se a URL mudou, procure o arquivo equivalente na mesma pasta do repositório `google/fonts`.

- [ ] **Step 2: Escrever o teste que falha**

```kotlin
class CobreTokensTest {
    @Test fun onAccentPicksReadableInk() {
        assertEquals(0xFF121110.toInt(), onAccentInk(0xFFC9773F.toInt())) // cobre → carvão (regra do Desktop)
        assertEquals(0xFF121110.toInt(), onAccentInk(0xFF7EB783.toInt())) // verde claro → carvão
        assertEquals(0xFF121110.toInt(), onAccentInk(0xFFE6C14A.toInt())) // amarelo → carvão
        assertEquals(0xFFECE6DF.toInt(), onAccentInk(0xFF3B2A8C.toInt())) // roxo escuro → creme
        assertEquals(0xFFECE6DF.toInt(), onAccentInk(0xFF1E3A5F.toInt())) // azul escuro → creme
    }
}
```

- [ ] **Step 3: Implementar o `CobreTokens.kt`**

`onAccentInk`: calcule o contraste WCAG (luminância relativa sRGB) do destaque com carvão e com creme, e devolva o de maior contraste. Em empate, prefira carvão.

`CobreDisplay` e `CobreMono`: use `Font(R.font.x, FontWeight(n), variationSettings = FontVariation.Settings(FontVariation.weight(n)))`. Adicione `@OptIn(ExperimentalTextApi::class)` se o compilador pedir.

`animationsEnabled()`: leia `Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f` com `remember`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/app/cobre/mobile/CobreTokens.kt app/src/main/res/font app/src/main/assets/licenses app/src/test/java/app/cobre/mobile/CobreTokensTest.kt
git commit -m "feat(player): tokens e fontes do Cobre"
```

---

### Task 2: Matemática da onda e do toque

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/WaveformMath.kt`
- Test: `app/src/test/java/app/cobre/mobile/WaveformMathTest.kt`

**Interfaces:**
- Produces:
  - `internal const val WAVE_PEAKS = 120`
  - `internal fun peaksFromPcm(samples: FloatArray, buckets: Int): FloatArray`: máximo absoluto por janela, normalizado de 0 a 1. Sem NaN.
  - `internal fun resamplePeaks(peaks: FloatArray, n: Int): FloatArray`: máximo dos picos de origem que caem em cada barra de destino.
  - `internal fun positionAt(x: Float, width: Float, insetPx: Float, start: Float, end: Float): Float`: mesma regra do `MinimalPlayerSlider` atual, com limites.
  - `internal fun isAnalyzableScheme(scheme: String?): Boolean`: `true` só para `"content"` e `"file"`.

- [ ] **Step 1: Escrever os testes que falham**

```kotlin
class WaveformMathTest {
    @Test fun peaksAreNormalizedPerBucket() {
        val s = floatArrayOf(0.1f, -0.5f, 0.2f, 0.25f)
        assertArrayEquals(floatArrayOf(1f, 0.5f), peaksFromPcm(s, 2), 1e-4f)
    }
    @Test fun silentAudioGivesZeros() {
        val p = peaksFromPcm(FloatArray(1000), 120)
        assertEquals(120, p.size); assertTrue(p.all { it == 0f })
    }
    @Test fun fewerSamplesThanBuckets() {
        val p = peaksFromPcm(floatArrayOf(0.5f, -1f), 120)
        assertEquals(120, p.size); assertTrue(p.none { it.isNaN() }); assertEquals(1f, p.max(), 1e-4f)
    }
    @Test fun resampleKeepsLoudestPeak() {
        assertArrayEquals(floatArrayOf(0.9f, 0.4f), resamplePeaks(floatArrayOf(0.2f, 0.9f, 0.4f, 0.1f), 2), 1e-4f)
        assertEquals(52, resamplePeaks(FloatArray(120) { 0.5f }, 52).size)
    }
    @Test fun positionAtMapsAndClamps() {
        assertEquals(0f, positionAt(-10f, 200f, 10f, 0f, 1000f), 1e-3f)
        assertEquals(500f, positionAt(100f, 200f, 10f, 0f, 1000f), 1e-3f)
        assertEquals(1000f, positionAt(999f, 200f, 10f, 0f, 1000f), 1e-3f)
    }
    @Test fun positionAtWithEmptyRangeReturnsStart() {
        assertEquals(0f, positionAt(100f, 200f, 10f, 0f, 0f), 1e-3f)
        assertEquals(0f, positionAt(100f, 0f, 10f, 0f, 1000f), 1e-3f)
    }
    @Test fun onlyLocalSchemesAreAnalyzed() {
        assertTrue(isAnalyzableScheme("content")); assertTrue(isAnalyzableScheme("file"))
        assertFalse(isAnalyzableScheme("http")); assertFalse(isAnalyzableScheme(null))
    }
}
```

- [ ] **Step 2: Implementar as funções em `WaveformMath.kt`**

Com menos amostras do que janelas, cada janela pega a amostra de índice `floor(i * size / buckets)`. Com largura útil ≤ 0 ou `end <= start`, `positionAt` devolve `start`.

- [ ] **Step 3: Commit** — `git commit -m "feat(player): matemática da onda e do toque"`

---

### Task 3: Repositório da onda real

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/WaveformRepository.kt`

**Interfaces:**
- Consumes: `peaksFromPcm`, `isAnalyzableScheme` e `WAVE_PEAKS` (Task 2).
- Produces:
  - `internal class WaveformRepository private constructor(context: Context) { suspend fun load(track: Track): FloatArray?; companion object { fun get(context: Context): WaveformRepository } }`
  - `load` devolve `WAVE_PEAKS` picos de 0 a 1, ou `null` para faixa não analisável ou em caso de falha.

- [ ] **Step 1: Implementar o `load`**

1. Se `!isAnalyzableScheme(track.uri.scheme)`, devolva `null`.
2. Procure primeiro na memória (`LruCache<String, FloatArray>(64)`) e depois no disco. A chave do disco é `sha1(uri + tamanho + data de modificação)`; obtenha o tamanho por `ContentResolver.openAssetFileDescriptor(...).length` ou `File.length()`, e a data quando disponível. O arquivo fica em `cacheDir/waveforms/<chave>.bin`, com 120 bytes (pico × 255).
3. Se não houver cache, rode em `Dispatchers.Default`:
   - `MediaExtractor.setDataSource(context, uri, null)` na primeira trilha `audio/*`;
   - `MediaCodec` decodifica para PCM 16-bit;
   - faça a média dos canais e acumule o máximo absoluto em 120 janelas, calculadas pela duração (`KEY_DURATION`), sem guardar o PCM inteiro;
   - normalize com a mesma regra de `peaksFromPcm`;
   - em faixas acima de 10 min, use `extractor.seekTo` em ~600 pontos igualmente espaçados e decodifique um buffer em cada, em vez da faixa inteira;
   - chame `ensureActive()` a cada buffer;
   - libere codec e extractor em `finally`.
4. Qualquer exceção devolve `null` (`runCatching`), sem log de dados pessoais.

- [ ] **Step 2: Commit** — `git commit -m "feat(player): onda real a partir do áudio local"`

- [ ] **Step 3: Checkpoint de CI 1**

```bash
git push -u origin codex/player-cobre
```
Aguarde e consulte `https://api.github.com/repos/bruncosta077-boop/Cobre-Mobile/actions/runs?branch=codex/player-cobre&per_page=1`.

Esperado: `"conclusion": "success"`. Em caso de falha, leia os jobs e passos em `/actions/runs/<id>/jobs`, corrija e faça novo push. Os logs completos exigem autenticação; se for preciso, peça à pessoa o trecho do erro na página do Actions.

---

### Task 4: Barra de onda e palco da arte (vinil e capa)

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/PlayerArt.kt`
- Modify: `app/src/main/java/app/cobre/mobile/PlayerScreens.kt:101-151` (remover `MinimalPlayerSlider` depois que nada mais o usar, na Task 6) e `:306-320` (`VinylRecord` passa para `PlayerArt.kt`)

**Interfaces:**
- Consumes: Tasks 1, 2 e 3; `Cover(track, modifier)` existente.
- Produces:
  - `@Composable internal fun WaveSeekBar(track: Track?, positionMs: Long, durationMs: Long, accent: Color, bars: Int = 52, height: Dp = 34.dp, modifier: Modifier = Modifier, onSeek: (Long) -> Unit)`: controla internamente a prévia ao arrastar e chama `onSeek` só ao soltar ou tocar. Inclui `semantics { progressBarRangeInfo; setProgress }`.
  - `@Composable internal fun ArtStage(track: Track?, playing: Boolean, vinyl: Boolean, accent: Color, modifier: Modifier = Modifier)`: quadrado, com crossfade de `T_BASE` entre os modos.
  - `@Composable internal fun VinylRecord(track: Track?, playing: Boolean, accent: Color, modifier: Modifier = Modifier)`: assinatura nova; o único chamador é o `ArtStage`.

- [ ] **Step 1: Implementar o `WaveSeekBar`**

- Picos: `produceState` com `WaveformRepository.get(ctx).load(track)` e chave `track?.uri`; depois `resamplePeaks(peaks, bars)`. Sem picos, todas as barras ficam com altura mínima (12 % da altura).
- Desenho em `Canvas`:
  - altura de cada barra = `max(12 %, pico × 92 %)`;
  - espaço de 2 dp, cantos arredondados;
  - barras com `i/bars < progresso` usam `Brush.verticalGradient(listOf(CobreColors.Brilho, accent))`; as outras usam `CobreColors.Trilho`.
- Gestos: copie o padrão de `MinimalPlayerSlider` (toque + arrasto horizontal), usando `positionAt` (Task 2) com inset de 6 dp.

- [ ] **Step 2: Implementar o `VinylRecord`**

- Disco em `Canvas`:
  - anéis concêntricos a cada ~3,4 dp, alternando `#161413` e `#0D0C0B`;
  - reflexo `Brush.sweepGradient` com dois brilhos brancos de alfa 0,11 e 0,07;
  - anel externo do destaque com alfa 0,27.
- Selo: `Cover` em `fillMaxSize(.38f).clip(CircleShape)`, com borda de 3 dp carvão e 2 dp no destaque (alfa 0,53), e furo central de 9 dp em carvão com contorno no destaque.
- Giro: preserve o `Animatable` atual (360° a cada 9 000 ms, linear, enquanto `playing && animationsEnabled()`; ao pausar, chame `stop()` e o ângulo fica onde parou).
- Braço: um `Canvas` irmão no canto superior direito, sem girar com o disco.
  - base: círculo de 15 dp em `#2A2522` com contorno `#4A423C`;
  - pivô: círculo de 6 dp no destaque;
  - haste: `#B9B0A6` de 4 dp;
  - cápsula: retângulo em pedra.
  - Ângulo: 0° tocando e −18° pausado, com `animateFloatAsState(tween(T_SLOW, easing = WarmEasing))`, ou instantâneo sem animações.

- [ ] **Step 3: Implementar o `ArtStage`**

- Modo capa: `Cover` com `clip(RoundedCornerShape(20.dp))`, borda de 1 dp em `CobreColors.Linha`, `sheen()` com alfa 0,55 e moldura externa (um `Box` 8 dp maior, borda de 1 dp no destaque com alfa 0,55, raio de 28 dp).
- Enquanto toca, a moldura ganha uma sombra no destaque com alfa 0,2 e raio de 40 dp.
- `Crossfade(vinyl, animationSpec = tween(T_BASE))`.

- [ ] **Step 4: Commit** — `git commit -m "feat(player): barra de onda, vinil com braço e capa com moldura"`

---

### Task 5: Tela da letra

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/LyricsScreen.kt`
- Modify: `app/src/main/java/app/cobre/mobile/PlayerScreens.kt:322-340` (remover `LyricsSheet`)
- Test: `app/src/test/java/app/cobre/mobile/LyricsRoleTest.kt`

**Interfaces:**
- Consumes: `TrackLyrics`, `LyricLine(timeMs: Long?, text: String)` e `TrackLyrics.activeLine(positionMs): Int` (existentes); `WaveSeekBar` (Task 4); tokens (Task 1).
- Produces:
  - `internal enum class LyricRole { Past, Active, Upcoming }`
  - `internal fun lyricRole(index: Int, active: Int): LyricRole`: `active < 0` → `Upcoming` para todos.
  - `@Composable internal fun LyricsScreen(track: Track?, lyrics: TrackLyrics?, loading: Boolean, positionMs: Long, durationMs: Long, playing: Boolean, accent: Color, onSeek: (Long) -> Unit, onPrevious: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit, onClose: () -> Unit)`

- [ ] **Step 1: Escrever o teste que falha**

```kotlin
class LyricsRoleTest {
    @Test fun rolesAroundActiveLine() {
        assertEquals(LyricRole.Past, lyricRole(1, 2))
        assertEquals(LyricRole.Active, lyricRole(2, 2))
        assertEquals(LyricRole.Upcoming, lyricRole(3, 2))
    }
    @Test fun noActiveLineMeansAllUpcoming() {
        assertEquals(LyricRole.Upcoming, lyricRole(0, -1))
        assertEquals(LyricRole.Upcoming, lyricRole(5, -1))
    }
}
```

- [ ] **Step 2: Implementar `lyricRole` e `LyricsScreen`**

Layout, tamanhos e cores de cada estado seguem o spec, seção "Tela da letra". Decisões que o spec deixa abertas:

- **Container:** `Box(Modifier.fillMaxSize())` com o mesmo fundo do player, mais `BackHandler(onBack = onClose)`.
- **Linhas:** `LazyColumn` com `contentPadding` vertical igual a 40 % da altura, para a linha ativa ficar centralizada.
- **Rolagem automática:**
  - quando `active` muda e `lyrics.synchronized`, faça `animateScrollToItem(active, -offsetCentral)`;
  - sem animações, use `scrollToItem`;
  - pause por 4 000 ms depois de `listState.isScrollInProgress` iniciado pelo usuário: guarde `lastUserScrollAt` com `interactionSource`/`snapshotFlow` sobre `isScrollInProgress` enquanto não houver rolagem programática em andamento.
- **Toque na linha:** só quando `synchronized && line.timeMs != null` → `onSeek(line.timeMs)`.
- **Máscara das bordas:** `graphicsLayer { compositingStrategy = Offscreen }` + `drawWithContent` com `Brush.verticalGradient` e `BlendMode.DstIn` (0→14 % e 78→100 %).
- **Barra inferior:** cartão com `Color(0x0DECE6DF)`, raio de 20 dp e borda interna branca com alfa 0,07. Contém `WaveSeekBar(height = 26.dp, bars = 48)`, os tempos e anterior / play de 56 dp com `onAccentInk` / próxima.

- [ ] **Step 3: Commit** — `git commit -m "feat(player): tela da letra sincronizada"`

---

### Task 6: Novo `PlayerPage`

**Files:**
- Modify: `app/src/main/java/app/cobre/mobile/PlayerScreens.kt:153-304`

**Interfaces:**
- Consumes: Tasks 1, 4 e 5. A assinatura atual de `PlayerPage(...)` **não muda** (ela é chamada em `MainActivity.kt:343`).
- Produces: nada novo para outras tasks.

- [ ] **Step 1: Reescrever o corpo do `PlayerPage`**

Siga a seção "Tela do player" do spec. Ordem: topo, `ArtStage` (84 % da largura, máx. 300 dp), metadados com favorito, `WaveSeekBar`, tempos, transporte, volume, espectro (se ligado) e barra inferior.

**Preservar sem mudança de comportamento:**
- `albumAccent` e `produceState` da cor da capa;
- carregamento da letra (`requestLyrics`), agora abrindo `LyricsScreen` em vez de `LyricsSheet`;
- `confirmDesktopPlayback` e seu `AlertDialog`;
- diálogo de playlist;
- compartilhar;
- volume via `AudioManager`.

**Novos detalhes:**
- Fundo: `Brush.radialGradient` centrado em (50 %, 30 %), com raio de ~90 % da largura. O centro é `albumAccent.copy(alpha=.24f)` se `dynamicAlbumColors`, senão `Color(0xFF3A1D0E)`; vai para `Color(0xFF1A1512)` em 55 % e para carvão em 100 %.
- Play: 72 dp, `background(albumAccent)` + `sheen()` + borda interna branca com alfa 0,15. Ícone com `Color(onAccentInk(albumAccent.toArgb()))`, 30 dp. Ao pressionar, escala 0,96 por `T_FAST`.
- Aleatório e repetir ativos: ícone no destaque com um ponto de 4 dp desenhado 3 dp abaixo do ícone.
- Barra inferior com `Row(SpaceAround)` e itens de 56 dp de largura mínima:
  - **Letra:** `requestLyrics()`;
  - **Vinil:** `onVinylToggle(!vinylEnabled)`, aceso quando `vinylEnabled`;
  - **Computador:** só se `hasDesktopGrant && desktopTrackId != null`, e mostra `confirmDesktopPlayback = true`;
  - **Mais:** o `DropdownMenu` atual, **sem** os itens de favoritos e de vinil.
- Tipografia: título com `CobreDisplay` 800, 23 sp, `letterSpacing = (-0.03).em`. Rótulos, tempos e formato com `CobreMono`.
- `LyricsScreen` é desenhada por último, dentro do mesmo `Box` raiz, quando `showLyrics` for verdadeiro, cobrindo o player.

- [ ] **Step 2: Remover `MinimalPlayerSlider` se não houver mais referências**

Run: `grep -rn "MinimalPlayerSlider\|LyricsSheet" app/src/main/java`

Esperado: nenhuma ocorrência.

- [ ] **Step 3: Commit** — `git commit -m "feat(player): novo player Toca-discos"`

- [ ] **Step 4: Checkpoint de CI 2**: `git push` e consulta da API como no checkpoint 1. Esperado: `success`.

---

### Task 7: Favoritos com instância única

**Files:**
- Modify: `app/src/main/java/app/cobre/mobile/LibraryCollections.kt:19-24,112-123`
- Modify: `app/src/main/java/app/cobre/mobile/MainActivity.kt:102`

**Interfaces:**
- Produces:
  - `LibraryCollections` com construtor `private`, mais `companion object { fun get(context: Context): LibraryCollections }` (singleton `@Volatile` com `applicationContext`).
  - `val favoritesVersion: StateFlow<Int>`: incrementa a cada mudança de `favorites`, inclusive em `load()` e `rebindRemoteTracks`.
  - `fun isFavoriteUri(uri: Uri): Boolean`

- [ ] **Step 1: Implementar**

`MainActivity.kt:102` passa a usar `remember { LibraryCollections.get(context) }`. Procure outros `LibraryCollections(` com `grep -rn "LibraryCollections(" app/src` e troque todos.

- [ ] **Step 2: Commit** — `git commit -m "refactor: favoritos compartilhados entre app e serviço"`

---

### Task 8: Notificação com a cara do Cobre

**Files:**
- Create: `app/src/main/res/drawable/ic_stat_cobre.xml`
- Modify: `app/src/main/java/app/cobre/mobile/PlaybackService.kt:127-158`
- Modify: `app/src/main/java/app/cobre/mobile/PlayerController.kt:59-60`

**Interfaces:**
- Consumes: `LibraryCollections.get`, `favoritesVersion`, `isFavoriteUri`, `toggleFavorite` (Task 7); `CoverArtworkRepository.coverFile(track)` e `DesktopLibraryRepository().coverUri(track)` (existentes).
- Produces: `internal const val CMD_FAVORITE = "app.cobre.FAVORITE"` e `internal const val CMD_SHUFFLE = "app.cobre.SHUFFLE"` em `PlaybackService.kt`.

- [ ] **Step 1: Criar o ícone**

Crie `ic_stat_cobre.xml` como vetor de 24 dp, branco e sem degradê, convertendo `../Cobre/brand/logo/cobre-mark.svg`:
- `viewBox 36 36 184 184` → `viewportWidth/Height = 184`, com os caminhos transladados em −36;
- o arco vira `strokeWidth = 18` com `strokeLineCap = round`;
- o arco fino de brilho é removido;
- as cinco barras viram retângulos arredondados preenchidos.

- [ ] **Step 2: Capa nos itens de mídia**

Em `PlayerController.mediaItem(track)`, preencha `setArtworkUri(...)`:
1. `CoverArtworkRepository(appContext).coverFile(track)?.let(Uri::fromFile)`;
2. senão, `DesktopLibraryRepository().coverUri(track)`;
3. senão, nada.

Isso também vale para a fila restaurada, porque ela usa o mesmo `mediaItem`.

- [ ] **Step 3: Configurar a sessão no `onCreate`**

1. Provedor de notificação: `setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_cobre) })`.
2. Carregador de imagem: `MediaSession.Builder.setBitmapLoader(CacheBitmapLoader(<DataSourceBitmapLoader>))`, com `DefaultDataSource.Factory(this, cobreHttpFactory)`. Assim as capas do Desktop recebem o `Authorization` atual. Use o construtor ou o `Builder` de `DataSourceBitmapLoader` que existir na 1.11.1.
3. Callback `MediaSession.Callback`:
   - `onConnect`: aceite com `AcceptedResultBuilder(session)`, adicionando `SessionCommand(CMD_FAVORITE, Bundle.EMPTY)` e `SessionCommand(CMD_SHUFFLE, Bundle.EMPTY)` aos comandos disponíveis, e defina as preferências de botões atuais.
   - `onCustomCommand`:
     - `CMD_FAVORITE`: converta o `currentMediaItem` em `Track` (mesmo mapeamento de `PlayerController.sync`) e chame `collections.toggleFavorite(track)` no `serviceScope`;
     - `CMD_SHUFFLE`: inverta `player.shuffleModeEnabled`.
     - Em ambos, devolva `Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))`.
4. Preferências de botões: `fun buttons(): List<CommandButton>` com:
   - favorito: `ICON_HEART_FILLED` se `isFavoriteUri(currentUri)`, senão `ICON_HEART_UNFILLED`; nome "Favoritar"/"Remover dos favoritos";
   - aleatório: `ICON_SHUFFLE_ON` ou `ICON_SHUFFLE_OFF`; nome "Aleatório".
   - Atualize com `session.setMediaButtonPreferences(buttons())` (ou `setCustomLayout`, se for a API disponível na 1.11.1) em `onMediaItemTransition`, `onShuffleModeEnabledChanged` e a cada emissão de `favoritesVersion`, coletado no `serviceScope` com `Dispatchers.Main`.
5. Chame `collections.load()` no `serviceScope` ao criar.

- [ ] **Step 4: Commit** — `git commit -m "feat(notificacao): ícone do Cobre, favoritar, aleatório e capa"`

- [ ] **Step 5: Checkpoint de CI 3**: `git push` e consulta da API. Esperado: `success`.

---

### Task 9: Build assinado, teste no aparelho e publicação (com a pessoa)

**Files:** nenhum até a aprovação. Depois dela: `app/build.gradle.kts:14-15` e `CHANGELOG.md`.

- [ ] **Step 1: Pedir o build assinado**

Peça à pessoa (ou ao Bruno) que abra **Actions → Build APK → Run workflow**, escolha o branch `codex/player-cobre` e marque `signed_candidate`. Esperado: o artefato `cobre-mobile-release-artifacts` com `Cobre-Mobile-0.48.2-rc.1.apk`.

- [ ] **Step 2: Teste no aparelho**

A pessoa instala o APK por cima e confere a lista "Como verificar" do spec, incluindo a Review Focus 5: favoritar pela notificação com o app em segundo plano e depois abrir o player.

Corrija o que aparecer, com um novo commit e o checkpoint de CI.

- [ ] **Step 3: Publicar (só com aprovação explícita da pessoa a cada passo)**

1. `versionCode = 53`, `versionName = "0.49.0-rc.1"`.
2. Entrada `## 0.49.0-rc.1` no `CHANGELOG.md`, seguindo o estilo das entradas anteriores.
3. Commit, push e PR para `main` com o corpo terminando em `🤖 Generated with [Claude Code](https://claude.com/claude-code)`.
4. Depois do merge feito pelo dono do repositório: tag `mobile-v0.49.0-rc.1` e push da tag.
