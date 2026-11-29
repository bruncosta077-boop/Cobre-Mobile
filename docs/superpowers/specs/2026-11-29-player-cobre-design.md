# Player com a cara do Cobre — design

Data: 2026-11-29 · Branch: `codex/player-cobre` · Alvo: Cobre Mobile 0.48.2-rc.1 → próxima versão

## Intenção

O player em tela cheia funciona, mas é genérico: capa, textos, barras finas e um botão redondo. A pessoa quer um player bonito e coerente, que tenha a cara do Cobre: metal, cobre, vinil, equipamento de som analógico. Ao mesmo tempo, ele precisa ser moderno como os apps de música atuais, combinar com o Cobre Desktop (que já ganhou identidade própria) e ser único. **A usabilidade não pode piorar.**

A notificação de mídia também deve carregar a identidade do Cobre, dentro do que o Android permite.

Mockups aprovados: `.superpowers/brainstorm/*/content/player-v2.html`, com três telas: modo vinil, modo capa e tela da letra. A notificação aprovada está em `direcoes-player.html`.

## Metas

1. Novo player em tela cheia baseado na direção "Toca-discos", com dois modos de arte que a pessoa alterna:
   - **Vinil:** disco girando com braço de toca-discos. A capa do álbum é o selo do disco.
   - **Capa:** capa quadrada inteira, com a moldura de cobre do Desktop.
2. Progresso como **onda** (igual nos dois modos), arrastável para avançar ou voltar.
3. **Letra fora do player**: um botão abre uma tela própria, que acompanha a música linha a linha.
4. **Notificação personalizada**: ícone do Cobre, botões de favoritar e aleatório, origem da faixa e capa correta, inclusive para faixas do computador.
5. Coerência com o Desktop: mesmos tokens de cor, fontes, botão de play de cobre e moldura da capa.

## Fora do escopo

- Biblioteca, mini player, configurações e as outras telas. A tipografia nova entra só no player e na tela da letra (decisão minha; aplicar no app inteiro fica para depois).
- Gerar onda para faixas transmitidas do Desktop. Exigiria uma rota nova no Desktop.
- Publicar release antes do teste no celular (ver "Instalação para teste e publicação").
- Layout próprio da notificação no Android 13+. O sistema não permite.

## Anti-metas (falhou mesmo que funcione)

- Controles menores ou mais difíceis de tocar que os de hoje (alvo mínimo de 48 dp).
- Tela poluída: a letra **não** aparece no player por padrão.
- Animações que gastam bateria com a tela parada ou que ignoram "remover animações" do Android.
- Perder recursos existentes: tocar no computador, menu de ações (playlist, trocar capa, créditos, espectro, compartilhar), aleatório/repetir, volume, fila, cores dinâmicas da capa e paleta escolhida.

## Restrições

- Kotlin + Jetpack Compose + Media3 1.11.1; minSdk 29, targetSdk 36. Sem bibliotecas novas.
- **Não há como compilar nesta máquina.** A verificação é o GitHub Actions (`.github/workflows/build-apk.yml`, que dispara em push para `codex/**` e roda `testDirectDebugUnitTest`, `assembleDirectDebug` e `bundlePlayRelease`, com minify no release). O teste final é no celular da pessoa, com o APK do artefato.
- O repositório pertence a `bruncosta077-boop`. O trabalho vai para o branch `codex/player-cobre`, nunca direto para `main`.
- Fontes com licença OFL. Os arquivos .ttf entram em `res/font` junto com o texto da licença. O Desktop só tem .woff2, que o Android não lê.
- Cor de destaque: segue `MaterialTheme.colorScheme.primary` (a paleta do usuário, com cobre `#C9773F` como padrão) ou a cor da capa quando "cores da arte" está ligado. Ícone sobre o botão de destaque: carvão `#121110` quando o contraste for bom, como diz a regra do Desktop ("nunca branco sobre cobre"); senão, creme. Decido pela luminância.

## Abordagens consideradas

| Abordagem | Troca | Escolha |
|---|---|---|
| **Reescrever o `PlayerPage` em Compose, mantendo a assinatura e reaproveitando os estados atuais** | Mexe só em `PlayerScreens.kt` e em arquivos novos; o `MainActivity` quase não muda | **Escolhida** (decisão minha; a pessoa delegou o "como") |
| Criar uma tela nova paralela, com um interruptor entre o player velho e o novo | Permite voltar atrás, mas duplica código e o modo vinil já é configuração | Descartada |
| View clássica (XML) com animações | Fora do padrão do app, que é 100% Compose | Descartada |

Para a onda: **decodificar o áudio local** (MediaExtractor + MediaCodec), como o Desktop faz com `decodeAudioData`, **versus** uma onda decorativa gerada pelo ID da faixa. A pessoa aceitou a onda real; faixas remotas mostram a onda reta.

Para testar: **compilar no GitHub Actions** (escolha da pessoa) em vez de instalar o SDK localmente ou não compilar.

## O design

### Tokens (novo `CobreTokens.kt`)

Os tokens espelham `cobre_desktop/Cobre/styles/tokens.css`:

- Cores: carvão `#121110`, grafite `#181614`, linha `#2A2623`, trilho `#3A3430`, creme `#ECE6DF`, pedra `#8D847B`, cobre `#C9773F`, brilho `#E6A06A`, pátina `#6FB5A5`.
- Fontes: `Bricolage Grotesque` (400/600/800) e `JetBrains Mono` (400/500), via `FontFamily` em `res/font`. Uso os TTF variáveis oficiais do repositório `google/fonts` (`ofl/bricolagegrotesque`, `ofl/jetbrainsmono`), declarando cada peso com `Font(R.font.x, weight, variationSettings = FontVariation.Settings(FontVariation.weight(n)))`. Em caso de falha, a fonte cai para a do sistema. Os nomes dos arquivos ficam em minúsculas com `_`, como o Android exige.
- Raios: 8, 14 e 22 dp.
- Movimento: curva "aquecer" `cubic-bezier(.22,.8,.24,1)` → `CubicBezierEasing(.22f,.8f,.24f,1f)`, com durações de 120, 240 e 480 ms.
- Brilho do disco: `Brush.radialGradient` branco 25 % → transparente, no canto superior esquerdo.

Os tokens existentes em `MainActivity.kt` (`Bg`, `Tx`, `Mu`...) continuam valendo para o resto do app.

### Tela do player (de cima para baixo)

1. **Topo:** chevron para minimizar · centro com "TOCANDO AGORA" (mono, 10 sp, espaçamento 0,16 em, cor de destaque clara) e a origem ("BIBLIOTECA DO CELULAR" ou "COMPUTADOR · REDE LOCAL", mono, pedra) · botão da fila na cor de destaque.
2. **Palco da arte**, quadrado com cerca de 84 % da largura e no máximo 300 dp:
   - **Vinil:** sulcos desenhados em `Canvas` (anéis concêntricos alternando `#161413` e `#0D0C0B`), reflexo cônico suave, selo central com a capa (≈38 % do diâmetro), anel de destaque em volta do selo e furo central. O disco gira 360° a cada 9 s enquanto toca e para no ângulo atual ao pausar. **Braço** desenhado em `Canvas` no canto superior direito: base com pivô na cor de destaque, haste creme acinzentada e cápsula. Com a música tocando, o braço repousa sobre o disco; pausado, ele se afasta cerca de 18° em 480 ms, com a curva "aquecer". (O movimento do braço é decisão minha.)
   - **Capa:** capa quadrada com raio de 20 dp, contorno de 1 dp na cor da linha e moldura externa de 1 dp a 8 dp de distância, na cor de destaque com alfa 0,55. Enquanto toca, a moldura recebe um brilho suave (sombra na cor de destaque com alfa ≈0,2). O reflexo `sheen` fica por cima.
   - Os dois modos ocupam exatamente o mesmo espaço. A troca é um crossfade de 240 ms.
3. **Metadados:** título (Bricolage 800, 23 sp, espaçamento −0,03 em, 1 linha com reticências) · "Artista · Álbum" (pedra, 15 sp) · linha de formato com selo "MP3" (mono, contorno trilho) e "48 kHz · 160 kb/s", a partir do `formatLabel` atual. À direita fica o **favorito** (coração cheio ou vazio na cor de destaque).
4. **Onda de progresso:** cerca de 52 barras arredondadas, altura de 34 dp, espaço de 2 dp. A parte já tocada usa um degradê vertical brilho → destaque; o resto fica na cor trilho. Toque e arrasto reaproveitam a lógica de gestos e a semântica de acessibilidade do `MinimalPlayerSlider` atual. Abaixo: tempo decorrido e tempo restante ("-3:44") em mono 11 sp, com algarismos de largura fixa.
5. **Transporte:** aleatório · anterior · **play** · próxima · repetir.
   - Play: círculo de 72 dp na cor de destaque, com reflexo, borda interna branca a 15 % e brilho na cor de destaque. Encolhe para 0,96 ao pressionar.
   - Aleatório e repetir: 20 dp, cor pedra; ativos ficam na cor de destaque com um ponto de 4 dp embaixo, como no Desktop. "Repetir uma" usa o ícone `RepeatOne`.
6. **Volume:** ícone, trilho de 3 dp com botão de 10 dp e porcentagem em mono. Mesmo comportamento de hoje.
7. **Barra inferior** (ícone 20 dp e rótulo mono em caixa alta, 10 sp):
   - **Letra:** abre a tela da letra.
   - **Vinil:** liga e desliga o modo (`onVinylToggle`). Fica aceso quando o vinil está ativo.
   - **Computador:** só aparece se `hasDesktopGrant && desktopTrackId != null` e abre a confirmação atual.
   - **Mais:** abre o menu atual sem os itens "favoritos" e "vinil", que agora têm botão próprio. Ficam: playlist, trocar capa, créditos e encarte, espectro e compartilhar.
8. **Fundo:** degradê radial quente no topo, em direção a carvão. Com "cores da arte" ligado, o centro usa a cor da capa com alfa 0,24, como hoje. Sem ela, usa `#3A1D0E`.
9. O espectro de áudio, quando ligado pelo "Mais", aparece entre o volume e a barra inferior, como hoje.

Em telas baixas (altura < 700 dp), o conteúdo central pode rolar, como já acontece. O palco encolhe antes dos controles.

### Tela da letra

Fica em tela cheia por cima do player, substituindo o `LyricsSheet` (gaveta) atual.

- **Topo:** chevron para fechar · capa redonda de 40 dp com anel de destaque · título (Bricolage 800, 15 sp) e artista. O botão voltar do sistema também fecha.
- **Linhas:** Bricolage 800. Linha ativa com 27 sp em creme; próximas com 23 sp em pedra a 55 %; já cantadas em pedra a 35 %. Rolagem automática centraliza a linha ativa com animação de 480 ms. As bordas de cima e de baixo somem num degradê de máscara.
  - **Letra sincronizada:** mostra o selo "● SINCRONIZADA" em pátina. Tocar numa linha chama `seekTo(line.timeMs)`. Se a pessoa rolar com o dedo, a rolagem automática pausa por 4 s.
  - **Letra simples:** texto corrido em 18 sp, sem destaque e sem toque para pular.
  - **Estados:** carregando (indicador na cor de destaque), sem letra (mensagem atual) e instrumental.
- **Barra inferior:** cartão translúcido com a onda menor (26 dp), os tempos e os botões anterior, play de 56 dp e próxima.
- O fundo segue o do player.
- A letra continua carregando sob demanda pelo `LyricsRepository` (cache e `.lrc`/`.txt` locais), como hoje.

### Onda real (novo `WaveformRepository.kt`)

- Entrada: `Track`. Só roda quando `uri.scheme` é `content` ou `file`, o que inclui faixas baixadas offline, porque são arquivos locais. Para `http`, devolve `null` e a tela mostra as barras retas na altura mínima.
- Decodifica com `MediaExtractor` + `MediaCodec` em `Dispatchers.Default`, com prioridade baixa. Calcula **120 picos** (o máximo absoluto de cada janela), normaliza de 0 a 1 e reamostra para o número de barras na hora de desenhar.
- Para limitar o custo, analisa no máximo cerca de 1 em cada N buffers em faixas acima de 10 min e cancela se a faixa mudar.
- Guarda o resultado em `cacheDir/waveforms/<sha1(uri+tamanho+data de modificação)>.bin`, com 120 bytes. Também mantém um cache em memória (LRU de 64).
- Funções puras e testáveis em JVM: `peaksFromPcm(ShortArray/FloatArray, buckets)` e `resample(peaks, n)`.
- Falha silenciosa: se der erro, a onda fica reta.

### Notificação e sessão de mídia (`PlaybackService`)

- **Ícone pequeno:** novo `res/drawable/ic_stat_cobre.xml`, um vetor monocromático branco feito a partir de `Cobre/brand/logo/cobre-mark.svg` (o arco e as cinco barras). É aplicado com `DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_cobre) }` e `setMediaNotificationProvider(...)`.
- **Botões:** `MediaSession.Builder.setMediaButtonPreferences(...)` com dois `CommandButton`:
  - **Favoritar:** `ICON_HEART_FILLED` ou `ICON_HEART_UNFILLED`, com `SessionCommand("app.cobre.FAVORITE")`.
  - **Aleatório:** `ICON_SHUFFLE_ON` ou `ICON_SHUFFLE_OFF`, com `Player.COMMAND_SET_SHUFFLE_MODE`.
  - O `MediaSession.Callback` trata o comando de favoritar e atualiza os botões quando a faixa ou o favorito mudam.
- **Favoritos compartilhados:** hoje `LibraryCollections` é criado com `remember` no `MainActivity`. Ele passa a ser uma instância única do processo (`LibraryCollections.get(context)`), usada tanto pelo `MainActivity` quanto pelo `PlaybackService`. Assim, favoritar pela notificação atualiza o app na hora e vice-versa.
- **Capa:** `PlayerController.mediaItem` passa a preencher `MediaMetadata.artworkUri`:
  - capa personalizada (`CoverArtworkRepository.coverFile`) → `file://`;
  - faixa do Desktop → `DesktopLibraryRepository.coverUri`;
  - faixa local → nada (o ExoPlayer já extrai a imagem embutida).
  - A sessão usa um `DataSourceBitmapLoader` com o mesmo `DefaultHttpDataSource.Factory` que já recebe o token `Authorization` do Desktop.
- **Origem da faixa:** no Android 13+ o cabeçalho da notificação mostra apenas o nome do app ("Cobre") e o sistema ignora subtextos. Por isso, a origem **não** entra na notificação; ela continua no player. É uma diferença em relação ao mockup e foi avisada à pessoa. A notificação mostra título, artista, capa, ícone e botões.
- Android 10–12 recebe a mesma configuração. O sistema desenha com as cores dele.

### Acessibilidade e movimento

- Todos os botões têm `contentDescription` em português e área de toque ≥ 48 dp.
- A onda expõe `progressBarRangeInfo` e `setProgress`, como o slider atual.
- Se `Settings.Global.ANIMATOR_DURATION_SCALE` for 0, o disco não gira, o braço não anima e a rolagem da letra é instantânea.
- O disco só anima com a música tocando **e** a tela visível. A animação fica no `LaunchedEffect`, que termina quando o player sai da composição.

## Arquivos afetados

- `app/src/main/java/app/cobre/mobile/PlayerScreens.kt`: `PlayerPage` reescrito, `VinylRecord` refeito com o braço, `LyricsSheet` → `LyricsScreen` e `WaveSeekBar` novo. `Cover`, `MiniPlayer` e a decodificação de bitmaps continuam.
- Novos: `CobreTokens.kt`, `WaveformRepository.kt` e `res/font/*.ttf` (com `OFL.txt` em `assets/licenses/`).
- Novo: `res/drawable/ic_stat_cobre.xml`.
- `PlaybackService.kt`: provedor de notificação, botões, callback e carregador de imagem.
- `PlayerController.kt`: `artworkUri` nos itens.
- `LibraryCollections.kt` e `MainActivity.kt`: instância única.
- Testes: `WaveformMathTest.kt` (picos e reamostragem).
- `.gitignore`: adicionar `.superpowers/`.

## Como verificar

1. Push para `codex/player-cobre`: o workflow **Build APK** precisa passar (testes, debug direto e release Play com minify).
2. Baixar o artefato `cobre-mobile-debug-apk` e instalar no celular. O APK de debug tem assinatura diferente da versão instalada, então não instala por cima. A forma de instalar está em "Instalação para teste", abaixo.
3. No celular, conferir:
   - os dois modos e a alternância;
   - o disco para ao pausar e o braço se mexe;
   - a onda aparece numa música local e fica reta numa faixa do computador;
   - arrastar a onda avança a música;
   - a tela da letra (sincronizada, simples, sem letra, tocar numa linha);
   - na notificação: ícone, favoritar (refletindo no app), aleatório e capa de faixa do computador;
   - "remover animações" do Android.

## Instalação para teste e publicação

Decisão da pessoa: o teste é **instalado por cima** do app atual, preservando os dados, e esta versão deve virar a **oficial**.

1. Depois que o build do branch passar, rodar o workflow **Build APK** manualmente no branch `codex/player-cobre`, com `signed_candidate = true`. Isso gera um APK assinado com a chave estável (artefato `cobre-mobile-release-artifacts`) sem publicar release. É preciso acesso de escrita ao repositório (pela interface do GitHub ou pela API).
2. A pessoa instala esse APK por cima e testa a lista de "Como verificar".
3. **Só depois da aprovação no celular:** subir `versionCode`/`versionName` (próxima RC, por exemplo `0.49.0-rc.1`), adicionar a entrada no `CHANGELOG.md`, abrir um PR para `main` e, após o merge, criar a tag `mobile-v<versão>`. A tag publica a release e o atualizador do app oferece a nova versão a **todos** os usuários. Cada uma dessas etapas pede confirmação explícita da pessoa, e o Bruno precisa estar ciente, porque o repositório é dele.

Isso substitui o item "Fora do escopo" sobre release: a publicação entra no escopo, mas só depois do teste aprovado.

## Deixado para quem implementa

- Ajuste fino de proporções em telas pequenas e grandes, desde que o palco encolha antes dos controles.
- Desenho exato do braço e dos sulcos, desde que sigam o mockup.
- A forma de reamostrar os picos e o limite de custo da decodificação.
