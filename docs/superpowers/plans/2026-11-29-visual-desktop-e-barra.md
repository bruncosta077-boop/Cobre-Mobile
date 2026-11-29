# Aparência do Desktop + barra de progresso — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Entregar a 0.49.0-rc.2 com duas barras de progresso à escolha do usuário (Onda viva e Onda do áudio) e com o app inteiro na aparência do Cobre Desktop: tema, tela inicial, mini player, navegação e Configurações por categorias.

**Architecture:**
- A matemática nova (RMS em dB, senoide, estilo, categorias) fica em funções e enums puros, testados em JVM.
- O visual fica em componentes Compose próprios (`CobreUi.kt`) e num tema Material ajustado.
- As telas existentes trocam só a apresentação e mantêm o mesmo estado e os mesmos callbacks.
- As Configurações ganham um estado interno de categoria, sem mudar a navegação do `MainActivity`.

**Tech Stack:** Kotlin 2.2.10, Compose BOM 2024.09.00 (Material3 1.3), Media3 1.11.1, JUnit 4.

**Spec:**
- `docs/superpowers/specs/2026-11-29-barra-progresso-design.md`
- `docs/superpowers/specs/2026-11-29-visual-desktop-design.md`

## Global Constraints

- Sem dependências novas; minSdk 29, compileSdk 36.
- Sem compilador local. Os passos "rodar teste" são checkpoints no GitHub Actions (push para `codex/player-cobre`).
- **No máximo uma consulta à API do GitHub a cada ~5 minutos.** O limite sem login é dividido com o celular da pessoa e já quebrou o atualizador uma vez. Se preferir, peça à pessoa para olhar a página do Actions.
- Tokens: carvão `#121110`, grafite `#181614`, elevado `#1D1A18`, rebaixado `#0E0D0C`, linha `#2A2623`, trilho `#3A3430`, creme `#ECE6DF`, pedra `#8D847B`, apagado `#6B635B`, cobre `#C9773F`, brilho `#E6A06A`, pátina `#6FB5A5`.
- O destaque continua sendo `MaterialTheme.colorScheme.primary` (a paleta da pessoa). Ícones sobre o destaque usam `onAccentInk`.
- Nenhuma funcionalidade nova ou removida. Todos os controles e textos atuais de Configurações precisam existir em alguma categoria.
- Toque ≥ 48 dp. Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Cache de onda antigo (picos v1) no aparelho:** a Onda do áudio recalcula no formato novo e não reaproveita o arquivo antigo. → verificação no aparelho (Task 2).
2. **Backup de versão antiga, sem `progressStyle`:** importa com "Onda viva". → teste `missingKeyFallsBackToLive` (Task 1).
3. **Janela de áudio em silêncio:** `rmsDb` dá 0, sem `-Infinity` nem NaN. → teste `silenceIsZero` (Task 1).
4. **Voltar do sistema dentro de uma categoria:** volta para a lista de categorias e não sai de Ajustes. → verificação no aparelho (Task 7).
5. **Nomes longos de álbum, artista e fonte:** ficam numa linha com reticências, sem estourar a grade, as pílulas ou o mini player. → verificação no aparelho (Tasks 5 e 6).

---

### Task 1: Matemática pura (RMS em dB, senoide, estilo, categorias)

**Files:**
- Modify: `app/src/main/java/app/cobre/mobile/WaveformMath.kt`
- Create: `app/src/main/java/app/cobre/mobile/ProgressStyle.kt`
- Create: `app/src/main/java/app/cobre/mobile/SettingsCategories.kt`
- Test: `app/src/test/java/app/cobre/mobile/ProgressMathTest.kt`, `app/src/test/java/app/cobre/mobile/SettingsCategoriesTest.kt`

**Interfaces:**
- Produces:
  - `internal fun rmsDb(sumSquares: Double, count: Long, floorDb: Float = -40f): Float`: devolve um valor de 0 a 1 = `(20·log10(sqrt(sumSquares/count)) − floorDb)/(−floorDb)`, limitado a [0, 1]. Com `count <= 0` ou energia 0, devolve 0.
  - `internal fun wavyOffset(x: Float, phase: Float, wavelengthPx: Float, amplitudePx: Float): Float = amplitudePx * sin(2π·x/wavelengthPx − phase)`. Com `wavelengthPx <= 0`, devolve 0.
  - `internal enum class ProgressStyle(val key: String) { Live("live"), Audio("audio"); companion object { fun fromKey(key: String?): ProgressStyle } }`: valor desconhecido ou `null` dá `Live`.
  - `internal enum class SettingsCategory(val title: String, val summary: String)`, na ordem e com os textos abaixo:
    - `Library("Biblioteca","Pasta de músicas · downloads offline")`
    - `Appearance("Aparência","Cores, vinil, barra de progresso")`
    - `Sound("Som","Volume, saídas, equalizador e efeitos")`
    - `Connections("Conexões","Cobre ID, Desktop, TV e VPN")`
    - `Backup("Backup","Exportar e importar ajustes")`
    - `App("Aplicativo","Versão e atualizações")`
  - `internal val SettingsCategory.group: Int`: 0 para Library, Appearance e Sound ("Geral"); 1 para as outras ("Conta e aparelhos").

- [ ] **Step 1: Escrever os testes que falham**

```kotlin
class ProgressMathTest {
    @Test fun silenceIsZero() { assertEquals(0f, rmsDb(0.0, 1000), 0f); assertEquals(0f, rmsDb(5.0, 0), 0f) }
    @Test fun fullScaleIsOne() { assertEquals(1f, rmsDb(1000.0, 1000), 1e-4f) }          // rms 1.0 = 0 dB
    @Test fun minus20DbIsHalf() { assertEquals(.5f, rmsDb(0.01 * 1000, 1000), 1e-3f) }  // rms 0.1 = -20 dB
    @Test fun belowFloorClampsToZero() { assertEquals(0f, rmsDb(1e-6 * 1000, 1000), 0f) } // -60 dB
    @Test fun flatWaveWhenNoAmplitude() { assertEquals(0f, wavyOffset(13f, 2f, 40f, 0f), 0f) }
    @Test fun waveRepeatsEveryWavelength() { assertEquals(wavyOffset(5f, 1f, 40f, 4f), wavyOffset(45f, 1f, 40f, 4f), 1e-4f) }
    @Test fun missingKeyFallsBackToLive() {
        assertEquals(ProgressStyle.Live, ProgressStyle.fromKey(null))
        assertEquals(ProgressStyle.Live, ProgressStyle.fromKey("disco"))
        assertEquals(ProgressStyle.Audio, ProgressStyle.fromKey("audio"))
    }
}
class SettingsCategoriesTest {
    @Test fun sixCategoriesInDesktopOrder() {
        assertEquals(listOf("Biblioteca","Aparência","Som","Conexões","Backup","Aplicativo"), SettingsCategory.entries.map { it.title })
        assertEquals(listOf(0,0,0,1,1,1), SettingsCategory.entries.map { it.group })
    }
}
```

- [ ] **Step 2: Implementar as funções e os enums** com as assinaturas acima.

- [ ] **Step 3: Commit** — `git commit -m "feat: matemática da barra (RMS em dB, senoide), estilos e categorias"`

---

### Task 2: Onda do áudio com energia RMS (cache v2)

**Files:** Modify `app/src/main/java/app/cobre/mobile/WaveformRepository.kt`

**Interfaces:**
- Consumes: `rmsDb` (Task 1).
- Produces: `WaveformRepository.load(track)` com a mesma assinatura, agora com valores RMS em dB de 0 a 1.

- [ ] **Step 1: Acumular energia por janela**

Em `accumulate`, troque o "máximo por janela" por `sumSquares[bucket] += s*s` e `counts[bucket] += 1`, com `s` em −1..1. No fim do `decode`, faça `FloatArray(WAVE_PEAKS) { rmsDb(sumSquares[it], counts[it]) }`. Não passe por `peaksFromPcm`.

- [ ] **Step 2: Mudar a versão do cache**

`cacheKey` faz o hash de `"v2|$uri|$size|$modified"`, então os arquivos v1 ficam órfãos e são ignorados.

- [ ] **Step 3: Commit** — `git commit -m "feat(onda): energia RMS em dB e cache v2"`

---

### Task 3: Barras de progresso e a escolha do usuário

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/ProgressBars.kt`
- Modify: `app/src/main/java/app/cobre/mobile/PlayerArt.kt` (`WaveSeekBar`), `MobileSettings.kt`, `MobileSettingsBackup.kt`, `PlayerScreens.kt`, `LyricsScreen.kt`

**Interfaces:**
- Consumes: `wavyOffset`, `ProgressStyle` (Task 1); `positionAt` (já existe).
- Produces:
  - `internal fun Modifier.seekGestures(durationMs: Long, onPreview: (Float?) -> Unit, onSeek: (Long) -> Unit): Modifier`: toque, arrasto e semântica de progresso, extraídos do `WaveSeekBar`. Inclui o reset quando a duração muda.
  - `@Composable internal fun LiveWaveSeekBar(positionMs: Long, durationMs: Long, playing: Boolean, accent: Color, height: Dp = 34.dp, modifier: Modifier = Modifier, onScrub: (Long?) -> Unit = {}, onSeek: (Long) -> Unit)`
  - `@Composable internal fun ProgressBar(style: ProgressStyle, track: Track?, positionMs: Long, durationMs: Long, playing: Boolean, accent: Color, compact: Boolean = false, modifier: Modifier = Modifier, onScrub: (Long?) -> Unit = {}, onSeek: (Long) -> Unit)`. Com `compact`: altura de 26 dp e 48 barras.
  - `MobileSettings.progressStyle: ProgressStyle` (estado Compose, chave `progress_style` em `appearancePrefs`) e `fun saveProgressStyle(style: ProgressStyle)`.
  - Backup: `appearance.put("progressStyle", settings.progressStyle.key)`; na importação, `ProgressStyle.fromKey(appearance.optString("progressStyle", null))`.

- [ ] **Step 1: `LiveWaveSeekBar`**, desenhado em `Canvas`:
  - fase: `withFrameNanos`, em `LaunchedEffect(playing, animationsEnabled())`, avança `2π` por segundo enquanto toca;
  - amplitude: `animateFloatAsState(if (playing && !scrubbing) 4.dp else 0)`, com `tween(T_BASE, WarmEasing)`;
  - parte tocada: `Path` com `wavyOffset` a cada 2 px, de `x0` até `px − 6 dp`, traço de 4 dp arredondado no destaque, comprimento de onda de 40 dp;
  - trilho: linha reta de `px + 6 dp` até o fim, na cor trilho, com 4 dp;
  - marcador: pílula creme de 5 × 24 dp centrada em `px`.

- [ ] **Step 2: Refinar o `WaveSeekBar`** para usar `seekGestures`:
  - crescimento: `Animatable(0f)` que vai a 1 em 600 ms quando os picos chegam; a barra `i` usa `ease(clamp((grow − i/bars·0.35)/0.65))`;
  - agulha: retângulo creme de 2 dp em `px` e ponto de 3 dp no topo.

- [ ] **Step 3: Configuração, backup e uso**
  - `PlayerPage` e `LyricsScreen` trocam `WaveSeekBar` por `ProgressBar`.
  - O `PlayerPage` recebe `progressStyle: ProgressStyle` e `onProgressStyle: (ProgressStyle) -> Unit` **no fim** da lista de parâmetros. O `MainActivity` passa `settings.progressStyle` e `settings::saveProgressStyle`. O `LyricsScreen` recebe `progressStyle` como último parâmetro, antes de `onClose`.
  - O menu "Mais" ganha o item "Barra: onda do áudio" (quando o estilo é Live) ou "Barra: onda viva" (quando é Audio), com o ícone `Icons.Default.GraphicEq`.

- [ ] **Step 4: Commit + checkpoint de CI 1.** Faça push e consulte o run **uma vez** depois de cerca de 6 minutos. Esperado: `success`.

---

### Task 4: Tema e componentes Cobre

**Files:**
- Create: `app/src/main/java/app/cobre/mobile/CobreUi.kt`
- Modify: `MainActivity.kt:93` (tema), `CobreTokens.kt` (cores novas), `CommonUi.kt` (`navColors`, `fieldColors`, `EmptyState`, `Loading`)

**Interfaces:**
- Produces, em `CobreColors`: `Elevado = #1D1A18`, `Rebaixado = #0E0D0C`, `Apagado = #6B635B`.
- Produces: `internal val CobreTypography: Typography`:
  - todos os estilos com `fontFamily = CobreDisplay`;
  - `headline*`/`titleLarge` em peso 800, com `letterSpacing` de −0,03 em;
  - `labelSmall` com `CobreMono` em peso 500.
- Produces, em `CobreUi.kt` (todos `internal @Composable`):
  - `CobreBrandRing(size: Dp = 24.dp)` e `CobrePageTitle(text: String, modifier: Modifier = Modifier)`;
  - `CobreSectionLabel(text: String, modifier: Modifier = Modifier)`;
  - `CobrePill(label: String, count: Int?, selected: Boolean, onClick: () -> Unit)`;
  - `CobreTabs(items: List<String>, selected: Int, trailing: String?, onSelect: (Int) -> Unit)`;
  - `CobreCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)`;
  - `CobreActionRow(icon: ImageVector, title: String, summary: String?, accentIcon: Boolean = false, onClick: () -> Unit)`;
  - `CobreSwitchRow(title: String, summary: String?, checked: Boolean, onChecked: (Boolean) -> Unit)`;
  - `CobreSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit)`;
  - `CobrePrimaryButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit)` e `CobreSecondaryButton(...)` com os mesmos parâmetros;
  - `CobreDivider()`.
- Medidas e cores conforme o spec visual, seção "Metas 2/8".

- [ ] **Step 1: Implementar o tema e os componentes**

`MainActivity.kt:93`: `MaterialTheme(colorScheme = darkColorScheme(primary=accent, onPrimary=Color(onAccentInk(accent.toArgb())), secondary=…, background=Carvao, onBackground=Creme, surface=Grafite, onSurface=Creme, surfaceVariant=Elevado, onSurfaceVariant=Pedra, outline=Trilho, outlineVariant=Linha), typography = CobreTypography)`.

- [ ] **Step 2: Commit** — `git commit -m "feat(visual): tema e componentes Cobre"`

---

### Task 5: Cabeçalho e tela inicial

**Files:** Modify `app/src/main/java/app/cobre/mobile/LibraryScreens.kt:76-197`

**Interfaces:**
- Consumes: Task 4.
- Assinaturas de `Header`, `LibraryPage`, `AlbumGrid`, `ArtistList` e `TrackList` **não mudam**.

- [ ] **Step 1: `Header`**
  - linha superior: `CobreBrandRing` + "Cobre" (800, 17 sp) + as mesmas ações;
  - abaixo, `CobrePageTitle` com o mesmo texto do `when` de hoje;
  - busca: `OutlinedTextField` em pílula com `fieldColors()`;
  - remover o `Spacer` divisor.

- [ ] **Step 2: `LibraryPage`**
  - `FilterChip` vira `CobrePill(item.label, sourceCounts[item], …)`;
  - o cartão do Desktop vira uma linha:
    - ponto de 7 dp: pátina se conectado, destaque se conectando, pedra no resto;
    - texto em `bodySmall` pedra, com até 2 linhas e reticências;
    - `TextButton` com o mesmo rótulo;
  - o cartão de download vira `CobreCard`;
  - as abas viram `CobreTabs(listOf("Álbuns","Artistas","Faixas"), tab.ordinal, "${filtered.size} faixas")`.
  - Todo o resto do comportamento fica igual.

- [ ] **Step 3: `AlbumGrid`**
  - 2 colunas, espaçamento de 16 × 22 dp;
  - capa quadrada com `clip(RoundedCornerShape(14.dp))`, `border(1.dp, Linha)`, `sheen(.5f)` e `shadow(10.dp)`;
  - título centralizado (600, 14 sp, 1 linha com reticências);
  - linha de meta em `labelSmall` mono maiúscula: `"${artista} · ${ano}"`, sem o ano quando ele for 0;
  - long-press e o menu de hoje continuam.
  - Novo parâmetro opcional no fim: `playingKey: String? = null`. Quando bate com `a.key`, a capa ganha um contorno externo de 1,5 dp no destaque, a 3 dp de distância. O `LibraryPage` passa o `Album.key` da faixa atual. **Ruling permitido:** se esse valor não estiver disponível no `LibraryPage`, use `null` e registre no ledger.

- [ ] **Step 4: `ArtistList` e `TrackList`**
  - `ArtistList`:
    - avatar de 52 dp com fundo `Elevado` e inicial em 800 no destaque;
    - nome em 600;
    - contagem em `labelSmall` mono;
    - divisor com `CobreDivider`.
  - `TrackList`:
    - número da faixa (ou índice + 1) em mono `Apagado`, com 34 dp de largura;
    - a faixa tocando (uri igual à atual) fica com título em pátina e fundo pátina a 9 %, e três barrinhas animadas no lugar do número, pausadas quando sem animação;
    - duração em mono à direita.
    - Isso exige um novo parâmetro opcional `currentUri: android.net.Uri? = null`. O `LibraryPage` passa a uri atual se tiver acesso; se não tiver, `null`, com ruling no ledger.

- [ ] **Step 5: Commit** — `git commit -m "feat(visual): cabeçalho e tela inicial no estilo do Desktop"`

---

### Task 6: Mini player e navegação inferior

**Files:**
- Modify: `app/src/main/java/app/cobre/mobile/PlayerScreens.kt` (`MiniPlayer`), `MainActivity.kt:456-461`
- Create: em `CobreUi.kt`, `CobreBottomBar`

**Interfaces:**
- Produces: `@Composable internal fun CobreBottomBar(items: List<CobreNavItem>)` e `internal data class CobreNavItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)`.
- A assinatura de `MiniPlayer` não muda.

- [ ] **Step 1: `MiniPlayer`**
  - container: margem horizontal de 10 dp e inferior de 8 dp, raio de 18 dp, fundo `Elevado` com alfa .94, borda Linha e `shadow(10.dp)`;
  - capa redonda de 44 dp, com anel de 1,5 dp no destaque e folga de 2 dp quando `s.playing`;
  - título em 600, artista em pedra;
  - play: disco de 40 dp no destaque com `sheen()` e ícone `onAccentInk`;
  - progresso de 2 dp na base, com 14 dp de margem lateral.

- [ ] **Step 2: Navegação**
  - `CobreBottomBar` substitui o `NavigationBar` com os mesmos três itens, os mesmos `selected` e os mesmos `onClick`;
  - visual: fundo carvão, borda superior Linha, itens de 84 × 52 dp;
  - item ativo: creme e peso 600, ícone no destaque, e traço de cobre de 3 dp no topo, com 24 dp de largura e cantos inferiores arredondados.
  - O ícone de Início passa a ser `Icons.Default.Album`; Buscar e Ajustes ficam como estão.

- [ ] **Step 3: Commit + checkpoint de CI 2** (uma consulta, cerca de 6 minutos depois do push).

---

### Task 7: Configurações por categorias

**Files:** Modify `app/src/main/java/app/cobre/mobile/SettingsScreen.kt:67-317`

**Interfaces:**
- Consumes: `SettingsCategory` (Task 1); componentes da Task 4; `ProgressStyle`/`saveProgressStyle` (Task 3).
- A assinatura de `SettingsPage` não muda. Todo o estado e os diálogos continuam no topo da função.

- [ ] **Step 1: Estado e navegação**
  - `var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }`;
  - `BackHandler(enabled = category != null) { category = null }`.

- [ ] **Step 2: Lista de categorias** (`category == null`):
  - `CobrePageTitle("Configurações")` e a frase "Biblioteca, aparência, som e conexões do Cobre no celular.";
  - `CobreSectionLabel("Geral")` + `CobreCard` com as categorias do grupo 0, e `CobreSectionLabel("Conta e aparelhos")` + `CobreCard` com as do grupo 1;
  - cada categoria é um `CobreActionRow`, com estes ícones:

    | Categoria | Ícone |
    |---|---|
    | Library | `Folder` |
    | Appearance | `Palette` (com `accentIcon = true`) |
    | Sound | `GraphicEq` |
    | Connections | `Devices` |
    | Backup | `SettingsBackupRestore` |
    | App | `Refresh` |

    No App, o resumo é `"Versão ${BuildConfig.VERSION_NAME} · atualizações"`.
  - rodapé: `CobreBrandRing(20.dp)` + `"COBRE MOBILE ${BuildConfig.VERSION_NAME}"` em mono + "Com contribuição de dilucas00".

- [ ] **Step 3: Tela de categoria** (`category != null`):
  - linha de voltar (seta e "Configurações") e `CobrePageTitle(category.title)`;
  - abaixo, o conteúdo dos cartões atuais, **sem remover nenhum controle, texto ou diálogo**, trocando `SettingsCard`/`SectionHeading` por `CobreSectionLabel` + `CobreCard`, `Switch` em linha por `CobreSwitchRow` e botões por `CobrePrimaryButton`/`CobreSecondaryButton`;
  - distribuição:
    - **Library:** cartões "Biblioteca do celular" e "Downloads offline";
    - **Appearance:** cartão "Aparência" + linha "Barra de progresso" com `CobreSegmented(listOf("Onda viva","Onda do áudio"))` ligada a `settings.progressStyle`;
    - **Sound:** os dois cartões "Áudio", com `showAdvancedAudio` sempre `true` e o botão de recolher removido;
    - **Connections:** cartão "Conexão";
    - **Backup:** cartão "Backup de configurações";
    - **App:** cartão "Aplicativo".

- [ ] **Step 4: Commit + checkpoint de CI 3.**

---

### Task 8: Versão 0.49.0-rc.2 (só com confirmação da pessoa)

**Files:** `app/build.gradle.kts` (`versionCode = 54`, `versionName = "0.49.0-rc.2"`), `CHANGELOG.md` (entrada `## 0.49.0-rc.2 — …` no topo), `README.md` (linhas de versão).

- [ ] **Step 1:** Revisão final do branch por um revisor independente, com correção dos itens Critical/Important.
- [ ] **Step 2:** Pedir confirmação à pessoa e, com o "pode publicar", fazer commit, push e `git tag -a mobile-v0.49.0-rc.2` + push da tag.
- [ ] **Step 3:** Uma consulta à API de releases cerca de 7 minutos depois. Avisar a pessoa para atualizar pelo botão do app.
