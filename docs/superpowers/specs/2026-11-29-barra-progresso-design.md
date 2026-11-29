# Barra de progresso escolhida pelo usuário — design curto

Data: 2026-11-29 · Branch: `codex/player-cobre` · Versão alvo: 0.49.0-rc.2

## Intenção

Na 0.49.0-rc.1, a onda de progresso parece ruim no aparelho: as barras ficam todas do mesmo tamanho e, nos primeiros segundos, aparecem só pontinhos. A pessoa quer uma barra mais moderna e realista e escolheu ter **duas**, à escolha de quem usa o app:

- **Onda viva** (padrão): o visual da onda do Material 3 Expressive, como a barra de música do Android.
- **Onda do áudio**: a onda real, refinada no estilo SoundCloud.

**Causa do problema atual:** medimos o **pico** de cada trecho. Como as músicas atuais são masterizadas altas quase o tempo todo, todos os picos ficam perto de 1. Os pontinhos são o estado de carregamento enquanto o áudio é lido.

## Metas

1. **Onda viva** (`LiveWaveSeekBar`):
   - a parte já tocada é uma senoide na cor de destaque (traço de 4 dp, pontas arredondadas, comprimento de onda de cerca de 40 dp, amplitude de 3 a 4 dp), deslocando-se cerca de um comprimento de onda por segundo enquanto toca;
   - ao pausar ou arrastar, a amplitude vai suavemente a 0 (240 ms, curva "aquecer"), virando uma linha reta;
   - depois da posição, o trilho fica reto, na cor trilho, separado por uma folga de cerca de 6 dp;
   - marcador em pílula creme (5 × 24 dp);
   - aparece na hora, sem ler o áudio.
2. **Onda do áudio** (`WaveSeekBar` refinada):
   - os picos passam a ser a **energia média (RMS)** de cada janela, convertida em dB numa faixa de −40 a 0 dB e normalizada de 0 a 1, para dar relevo;
   - enquanto lê o áudio, mostra a linha mínima, como hoje;
   - quando os picos chegam, as barras **crescem** do centro, da esquerda para a direita, em cerca de 600 ms;
   - ganha uma **agulha** creme de 2 dp na posição atual, com um ponto no topo;
   - o cache em disco muda de versão (`v2`), e os arquivos antigos são ignorados e recalculados.
3. **Escolha:**
   - `MobileSettings.progressStyle` com os valores `"live"` (padrão) e `"audio"`, salvo em `appearancePrefs` com a chave `progress_style`;
   - em **Configurações → Aparência**, uma linha "Barra de progresso" com as duas opções, ao lado de "Player de vinil";
   - no menu **Mais** do player, um item "Barra: onda viva" ou "Barra: onda do áudio" que alterna entre as duas;
   - a escolha entra no backup de aparência (`progressStyle`, lido com padrão `"live"` para backups antigos).
4. A escolha vale para o player e para a barra compacta da tela da letra.

## Fora do escopo

Migrar o build para AGP 9 e Material 3 1.5 para usar o `LinearWavyProgressIndicator` oficial: a pessoa escolheu a A2.

## Anti-metas

- Piorar o toque: o arrasto, a prévia de tempo (`onScrub`), a semântica de acessibilidade e a área de toque são os mesmos nas duas barras.
- Animação contínua com a música pausada ou com a tela de letra fechando o player: a fase da Onda viva só avança enquanto toca e o componente está composto.

## Abordagens

| Abordagem | Escolha |
|---|---|
| A1: componente oficial `LinearWavyProgressIndicator` (Material 3 1.5.0) | Descartada: exige AGP 9.1, Gradle 9, compileSdk 37 (verificado no aar-metadata) |
| **A2: desenhar a Onda viva em Canvas, com implementação própria que imita o visual do componente oficial (sem copiar código)** | **Escolhida pela pessoa** |
| C: onda do áudio com RMS em dB, crescimento animado e agulha | Escolhida, como segunda opção |

## Como

- **Matemática compartilhada:** fica em funções puras testáveis em `WaveformMath.kt`:
  - `rmsDb(sumSquares: Double, count: Long): Float` → valor de 0 a 1 numa faixa de −40 a 0 dB, com silêncio = 0;
  - `wavyOffset(x: Float, phase: Float, wavelengthPx: Float, amplitudePx: Float): Float`.
- **Toque compartilhado:** a lógica de toque e arrasto do `WaveSeekBar` é extraída para um `Modifier.seekGestures(...)` usado pelas duas barras.
- **Escolha da barra:** um `ProgressBar(style, ...)` decide qual desenhar; o player e a tela da letra chamam esse componente.
- **Arquivo novo:** `LiveWaveSeekBar.kt`, com implementação própria (senoide em `Path`). Não copia código do Material 3, então não precisa de aviso de licença.

## Verificação

- Testes JVM para `rmsDb` (silêncio, sinal cheio, −20 dB) e `wavyOffset` (amplitude 0 dá 0; período igual ao comprimento de onda).
- CI verde, publicação da `0.49.0-rc.2` com a confirmação da pessoa, e teste no aparelho pelo atualizador do app.
