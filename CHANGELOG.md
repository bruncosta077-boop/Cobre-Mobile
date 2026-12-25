# Histórico de versões — Cobre Mobile

## 0.83.0 — Android Auto, widget, temporizador e playlists

**No carro e fora do app**

- **Android Auto:** navegue por álbuns, artistas, playlists, favoritas e baixadas no painel do carro, busque por voz e toque tudo no aleatório. Usa as músicas do celular e as baixadas, que tocam sem internet.
- Como o Cobre não vem da Play Store, ligue uma vez no Android Auto: Configurações → toque dez vezes em **Versão** → menu → **Configurações do desenvolvedor** → **Fontes desconhecidas**.
- **Widget** para a tela inicial, com capa, faixa e controles.
- O botão do fone, o widget e o painel do Android retomam a última fila mesmo com o Cobre fechado.

**Playlists**

- Importe e exporte em **M3U8**, no mesmo formato do Cobre Desktop. A busca usa a pasta e, se ela mudou, artista, título e duração. Faixas ausentes ou com mais de uma versão aparecem em uma lista antes de salvar.
- Abra uma playlist do celular para tocar a partir de uma faixa, mudar a ordem, tirar músicas ou renomear.
- **Tocar em seguida** e **Adicionar à playlist** estão no menu de faixas, álbuns e playlists.

**Reprodução**

- **Temporizador para dormir**, no menu do player: de 15 a 90 minutos ou no fim da faixa. O volume baixa aos poucos.
- **Volume igual entre as músicas**, em Configurações → Som. As marcas do arquivo agora são lidas onde o Android as entrega; antes, a opção podia não ter efeito. Sem marca, o Cobre mede enquanto a música toca e acerta a partir da próxima vez.

**Qualidade**

- A cada mudança, o app é instalado e usado em um Android 14 emulado: carro, busca por voz, retomada, temporizador, volume, widget, playlists e telas.

## 0.82.1 — Letras melhores e ordem em português

- Letras gravadas nas tags dos arquivos do celular aparecem no player.
- Para músicas do computador, o Mobile usa a letra que o Desktop tem, inclusive a escolhida nele. Requer Desktop 3.45.0; com versões anteriores, a busca no LRCLIB continua.
- A busca prefere letras com tempo, entende remasterizações e parcerias e não usa o tempo de outra gravação.
- Fora da tela, o Mobile devolve ao Android a memória das capas. Elas voltam do armazenamento ao reabrir, e a música não é afetada.
- Artistas, álbuns e playlists com acento aparecem no lugar certo, como na TV. Antes, nomes como Ângela e Órgão iam para depois do Z.
- Álbuns em japonês, russo, árabe e outros alfabetos têm nota e capa próprias. Antes, uma nota ou capa valia para todos eles; confira as desses álbuns e refaça se for preciso.

## 0.82.0 — Busca de letras mais confiável

- A busca escolhe resultados por título, artista, álbum e duração, com limite mínimo de correspondência e uma consulta ampla como alternativa.
- Erros temporários e limite de acesso do LRCLIB não viram cache de “sem letra”; respostas são limitadas por tamanho e tempo.

## 0.81.0 — Conexão e continuidade

- Ao aprovar um pareamento do Desktop, o Mobile volta a consultar o mesmo pedido após uma falha temporária, até o prazo do pedido.
- Quando o Wi-Fi cai durante uma faixa do Desktop, o player aguarda a rede antes de retomar da posição atual com a fila preservada.
- Conexões distingue a verificação da biblioteca pela rede local ou pela VPN.

## 0.80.0 — Controle e transferência para a TV

- Abra o Cobre Connect para controlar a reprodução na TV. Ao compartilhar uma pasta com ela, transfira a fila e a posição da faixa entre os dois aparelhos.
- Requer Cobre TV 0.42.0-rc.1 e Cobre Server 1.16.0. A transferência pela biblioteca do computador continua compatível com as versões anteriores.

## 0.79.0 — Biblioteca unificada

- A biblioteca abre com as fontes reunidas. Use o ícone de fontes ao lado das abas para acessar Celular, Computador, Baixadas e Conexões.
- O catálogo prefere a cópia no celular ou baixada quando as duas fontes têm a mesma edição. O menu do álbum oferece a reprodução pela outra fonte quando a equivalência é confirmada.

## 0.78.0 — Compartilhar a biblioteca com a TV

- Em **Conexões → Compartilhar biblioteca**, escolha um computador ou uma TV vinculados à sua conta Cobre ID.
- O celular lembra o último aparelho escolhido e conserva a reconexão automática durante o compartilhamento.
- Para usar a TV como destino, atualize para o Cobre Server 1.15.0 e o Cobre TV 0.39.0-rc.1.

## 0.77.0 — Reconexão da biblioteca compartilhada

- O Mobile lembra a pasta e o computador escolhidos. Use **Compartilhar novamente** em Conexões.
- Se o Wi-Fi oscilar, um compartilhamento ativo tenta voltar por até dois minutos. A opção **Parar** encerra o compartilhamento e cancela a reconexão.
- A retomada automática da faixa no computador requer Cobre Desktop 3.40.0.

## 0.76.1 — Encerramento do compartilhamento

- Ao tocar em **Parar**, o celular fecha a transmissão e retira o catálogo em Conexões no Desktop imediatamente.
- O compartilhamento foi testado no Android emulado com a tela apagada, incluindo reprodução e avanço dentro de um WAV no Desktop.

## 0.76.0 — Biblioteca do celular no computador

- Escolha uma pasta em **Conexões → Compartilhar biblioteca** e autorize um computador da sua conta. Ele lê as músicas direto do celular pelo Wi-Fi.
- A notificação do Android informa quando a biblioteca está compartilhada e oferece a opção **Parar**.
- Requer Cobre Server 1.14.0 e Cobre Desktop 3.39.0.

## 0.75.0 — Capas salvas na abertura

- As miniaturas já carregadas aparecem junto da biblioteca salva, inclusive as do Desktop pareado.
- A gravação funciona em segundo plano. As miniaturas têm até 320 pixels e o cache ocupa até 24 MB, com limite de 12 MB em aparelhos com pouca memória.
- Alterações de capa criam uma nova miniatura. As capas do Desktop ficam vinculadas à conta e à autorização do computador.

## 0.74.0 — Biblioteca salva na abertura

- O app mostra a biblioteca salva assim que abre e atualiza as fontes em segundo plano.
- A grade mantém a rolagem durante a troca. Ao tocar num álbum antes da atualização, o app abre as faixas assim que confirma o álbum na biblioteca.
- O índice guarda metadados no armazenamento privado do app e respeita a pasta, a permissão de áudio e o acesso ao computador.

## 0.73.0 — Abertura e navegação mais rápidas

- A biblioteca aparece assim que a primeira fonte está pronta. A manutenção dos downloads fica para depois da abertura e a restauração da fila roda em segundo plano.
- Ao voltar de um álbum, a grade mantém as capas já carregadas e a posição da rolagem. Reabrir o álbum mais recente reaproveita a tela, e a miniatura da grade aparece enquanto carrega a versão maior da capa.
- As ordenações por artista e ano ficam prontas no mesmo catálogo, sem montar a biblioteca de novo a cada troca.

## 0.72.0 — Biblioteca e player mais fluidos

- As capas são carregadas em segundo plano, com miniaturas menores para a fila e o mini player. A memória usada pelas capas tem um limite ajustado ao aparelho.
- O catálogo é reaproveitado ao voltar de um álbum, do player ou dos ajustes. A biblioteca deixa de procurar duplicatas entre fontes quando há uma única origem.
- O cronômetro atualiza só o progresso e a letra que estiver aberta. O app guarda a posição sem remontar a fila a cada gravação.

## 0.71.1 — Estante de discos na horizontal

- A estante reserva espaço para o título, o artista e o ano do álbum em telas baixas, inclusive com o mini player aberto.

## 0.71.0 — Biblioteca e navegação na horizontal

- Em telas largas, a navegação fica na lateral e o cabeçalho e o mini player ficam compactos.
- A grade ajusta o número e o tamanho das capas à tela. A página do álbum mostra a capa e as informações ao lado da lista de faixas.
- Busca, fila e conexões ganham espaço. Os ajustes mostram as categorias lado a lado na horizontal.

## 0.70.0 — Player em paisagem

- Na horizontal, o player lembra a tela cheia do Desktop. A capa ou o vinil fica à esquerda, com a faixa e a letra à direita.
- A barra fixa reúne progresso, reprodução e volume. Fila, letra, vinil e opções ficam nos ícones superiores.
- Faixas sem letra mostram a próxima música quando a ordem da fila é conhecida. A rotação preserva a reprodução e a posição. Capas escuras recebem um destaque mais claro para manter a leitura.

## 0.69.0 — Backup portátil da coleção

- **Ajustes → Backup** inclui playlists locais, favoritos, últimas faixas ouvidas e as seleções de **Manter offline** da biblioteca vinculada.
- A restauração combina as coleções com as atuais. A sincronização offline volta quando o mesmo computador for autorizado e estiver acessível pelo Wi-Fi.
- Backups antigos de preferências continuam compatíveis. Faixas locais reencontradas na pasta do celular voltam a abrir pelas playlists e pelo histórico.

## 0.68.0 — Offline automático

- Use **Manter offline** nos álbuns do computador e no menu das playlists, inclusive nas playlists inteligentes e na Coleção Cobre ID.
- O Android agenda a sincronização por Wi-Fi sem medição. O Cobre baixa só as faixas que faltam e retoma downloads interrompidos quando a origem aceita a retomada.
- Playlists do computador fixadas podem ser abertas sem rede com as faixas baixadas na ordem da lista. Parar o download automático mantém os arquivos já salvos.

## 0.67.0 — Playlists inteligentes

- As playlists inteligentes do Cobre Desktop aparecem em **Playlists do computador**, com a ordem calculada pelo Desktop.
- A seção atualiza automaticamente enquanto aberta. Uma playlist em exibição acompanha as mudanças sem fechar a lista. Requer Cobre Desktop 3.37.0 para o compartilhamento inteligente.

## 0.66.0 — Cobre Jam

- Em **Conexões → Cobre Jam**, leia o QR da TV ou digite o código para entrar como convidado, sem login adicional. Busque faixas e acompanhe a fila no celular.
- Funciona com Cobre TV 0.36.0-rc.1 e Cobre Server 1.12.0. A TV controla a reprodução.

## 0.65.0 — Correções compartilhadas

- Datas, numeração e capas corrigidas no Mobile podem ser compartilhadas pela Conta Cobre. Abra **Revisar biblioteca** e toque em **Sincronizar**.
- Alterações seguintes e o desfazer são sincronizados com a biblioteca autorizada. Requer Cobre Server 1.11.0 e Cobre Desktop 3.36.0.

## 0.64.0 — Revisão da biblioteca

- Abra **Revisar biblioteca** no menu de ordenação dos álbuns ou em **Configurações → Biblioteca**. O painel reúne anos e numerações pendentes, capas ausentes após verificação e possíveis cópias.
- Gere uma prévia de até 20 álbuns, confira datas, sequências ou capas sugeridas e aplique as correções escolhidas no Mobile. Casos ambíguos podem ser abertos para revisão manual.
- Desfaça o último lote mesmo depois de reabrir o Cobre. As correções ficam na biblioteca do Mobile.

## 0.63.1 — Arraste livre no carrossel

- Deslize por vários discos em um gesto. Segure perto de uma borda para acelerar a passagem, ou solte para parar no disco mais próximo.

## 0.63.0 — Discografia e transição do disco

- Veja os álbuns de cada artista do primeiro ao último lançamento. O ícone de ordenação também abre a cronologia geral da biblioteca.
- O Cobre consulta o MusicBrainz para preencher as datas ausentes com correspondência de artista e álbum. Datas ainda sem confirmação aparecem pelo filtro **Datas a confirmar**.
- Ao tocar no disco, a capa desliza até o álbum e o vinil se recolhe. A animação segue a preferência de movimento do Android.

## 0.62.0 — Visuais dos álbuns

- Em **Ajustes → Aparência → Visual dos álbuns**, escolha grade quadrada, redonda ou carrossel de discos.
- Arraste as capas no carrossel, toque para abrir o álbum e volte para a mesma seleção. Mantenha pressionado para acessar as ações do álbum.
- O carrossel usa miniaturas e respeita a redução de movimento. O visual escolhido faz parte do backup.

## 0.61.0 — Fluidez e navegação

- O player abre e recolhe com uma transição curta. Deslize o mini player para cima ou o cabeçalho do player para baixo.
- A grade de álbuns preserva a posição, usa miniaturas e limita o carregamento simultâneo.
- O progresso é desenhado sem recompor o player a cada quadro. As animações respeitam a preferência do Android.

## 0.60.0 — Conexão e reprodução

- Recupera a reprodução do Desktop após falhas temporárias com novas tentativas na mesma faixa e posição.
- Distingue problemas de conexão, autorização e arquivo, e informa a causa ao Cobre Connect.
- Confirma novamente comandos recebidos pelo Connect sem executar a mesma ação duas vezes.

## 0.59.0 — Coleção Cobre ID

- Abra **Minha coleção → Coleção Cobre ID** para ver os favoritos e ouvidos recentes da conta e retomar a reprodução por fila e posição.
- Crie, renomeie e reordene playlists compartilhadas. As edições ficam disponíveis para sincronização após voltar à rede.
- Use **Baixar** para manter as faixas da playlist disponíveis offline. Enquanto o app estiver aberto, mudanças na lista baixam as faixas disponíveis que ainda faltam.

## 0.58.0 — atualização incremental da biblioteca

- Ao atualizar a biblioteca do Desktop 3.31.0 ou superior, o Mobile aplica as mudanças às faixas e playlists que já carregou.
- Se a versão anterior do catálogo não estiver disponível ou a resposta incremental for inválida, o Mobile refaz a consulta completa.

## 0.57.0 — atualização mais leve da biblioteca

- Atualizar a biblioteca e a coleção reaproveita as faixas e playlists carregadas quando a biblioteca do Desktop 3.30.0 ou superior continua igual.
- O Mobile evita regravar o catálogo em disco nesse caso. A conexão aceita os catálogos completos dos Desktops anteriores.

## 0.56.0 — playlists do computador

- Abra **Minha coleção → Playlists do computador** para ver, tocar ou adicionar à fila as listas criadas no Cobre Desktop 3.29.0 ou superior.
- Toque no nome para ver as faixas na ordem original. O menu da playlist também permite baixar as faixas disponíveis para ouvir offline.

## 0.55.2 — senha da Conta Cobre

- O login tem um botão para mostrar ou ocultar a senha.
- **Lembrar senha neste celular** usa o Android Keystore. A senha pode ser reutilizada na mesma conta e servidor ou apagada pelo formulário.

## 0.55.1 — aviso de atualização

- O APK direto mostra um aviso automático uma vez por nova versão. A consulta manual em Ajustes abre as notas novamente.
- As notas da versão instalada aparecem antes de qualquer aviso sobre uma próxima atualização.

## 0.55.0 — caminho do áudio

- Toque no formato no player ou abra **Caminho do áudio** no menu de três pontos. O visor separa o arquivo, a conversão para FLAC, a entrada do player, os efeitos e o formato aberto no Android.
- A rota ativa vem do AudioTrack. Se ela ainda não foi informada, o visor indica a rota prevista pelo Android.

## 0.54.0 — revisão de metadados por edição

- Abra **Corrigir metadados** no menu da capa. A busca considera a pasta, os nomes de vários arquivos, a duração e a quantidade de faixas. Também aceita um link de edição do MusicBrainz.
- A prévia diferencia faixas ambíguas e deixa a associação manual disponível. As correções exigem confirmação e ficam no Cobre.

## 0.53.0 — troca de aparelho pelo Cobre Connect

- Em Conexões → Cobre Connect, envie ou traga a fila entre aparelhos conectados à mesma biblioteca do Desktop, incluindo a faixa e a posição.
- O destino prepara a faixa antes de pedir a pausa no aparelho anterior. O Connect refaz a ligação após oscilações temporárias.
- A transferência exige o Cobre Server 1.8.0 e clientes compatíveis.

## 0.52.0 — biblioteca por edição e disco

- Coletâneas respeitam o artista do álbum, e discos múltiplos aparecem na ordem das faixas. Edições em pastas diferentes continuam separadas.
- Na biblioteca combinada, cópias entre o celular e o computador são reunidas quando coincidem em ano, sequência, títulos e duração das faixas. Edições incompletas ou ambíguas permanecem disponíveis.
- As informações novas são preservadas no catálogo salvo, nos downloads e na fila. Os bancos existentes são migrados sem apagar os downloads.

## 0.51.1 — player e menu do álbum

- O controle do computador fica num ícone no cabeçalho. A faixa remota e os controles aparecem ao abrir o painel. Um ponto discreto no ícone indica quando o computador está tocando. O painel usa as mesmas barras finas do player.
- **Corrigir metadados** segue o alinhamento das outras ações no menu que abre ao segurar a capa.

## 0.51.0 — controle pelo Cobre Desktop

- Com a mesma Conta Cobre, **Conexões** no Desktop mostra a faixa atual do celular e controla reprodução, pausa e troca de faixa.
- O controle acompanha a sessão de mídia do Android, inclusive durante a reprodução em segundo plano. Requer Cobre Desktop 3.24.0 e Server 1.7.0.

## 0.50.1 — controle do computador e menu dos álbuns

- O atalho **Computador** no cabeçalho do player mostra a faixa e o estado da reprodução no PC pareado. Sem fila no celular, o atalho aparece na biblioteca.
- O painel controla reprodução, faixa anterior e seguinte, posição e volume no PC. Também permite enviar uma faixa da biblioteca desse computador após confirmação.
- **Corrigir metadados** está no menu que abre ao segurar a capa na grade ou na tela do álbum.

## 0.50.0 — metadados, reprodução e retomada

- **Corrigir metadados**, no álbum, busca edições no MusicBrainz pelo álbum, artista, quantidade de faixas e títulos dos arquivos. Compare a edição faixa por faixa, ajuste associações e aplique título, artista, ano, disco e número na biblioteca do Cobre. É possível incluir arquivos da mesma pasta, restaurar as informações originais e ordenar as faixas corrigidas na fila atual.
- Favoritos, playlists, fila e cópias offline reconhecem faixas do Desktop pelo computador pareado e pelo ID persistente. O Cobre conserva os dados anteriores e só vincula registros antigos quando o endereço e os metadados conferem.
- DSF, DFF e WavPack DSD usam FLAC de 24 bits a 176,4 kHz para reprodução. A preparação local mostra o progresso e pode ser cancelada pelo player.
- A reprodução da faixa remota prefere a cópia já baixada, quando disponível, e tenta retomar da mesma posição após uma falha temporária de rede. Downloads interrompidos podem aproveitar os bytes já recebidos quando o Desktop fornece um intervalo compatível.
- O ícone do computador no player reúne faixa atual do PC, reprodução, posição, volume e envio de faixa.

## 0.49.0-rc.8 — formatos da pasta de música

- A pasta escolhida também é consultada diretamente para incluir arquivos de áudio que o Android não indexou. Inclui o decodificador local e o streaming compatível da rc.7.

## 0.49.0-rc.7 — formatos locais e streaming

- Inclui o decodificador de áudio em quatro arquiteturas Android e as mudanças de compatibilidade da rc.6.

## 0.49.0-rc.6 — compatibilidade de áudio

- Preparação local em FLAC para ALAC, AIFF, APE, WavPack, WMA, DSD e outros formatos indexados. Com o Desktop 3.20.3, streaming e download também podem usar FLAC compatível.
- Decodificador FFmpeg n8.1.4, LGPL 2.1 ou posterior. Fontes e instruções em scripts/build-android-audio.sh.

## 0.49.0-rc.5 — posição da faixa

- O player usa a duração da biblioteca enquanto aguarda o áudio e atualiza o indicador após avançar ou voltar. MP3 sem índice podem ganhar um índice durante a leitura. Faixas sem suporte a avanço mantêm a posição.

## 0.49.0-rc.4 — faixas da biblioteca

- Mantém arquivos distintos da mesma origem mesmo com tags iguais. Compara títulos em outros alfabetos e o número do disco ao unir bibliotecas.
- Ao abrir um álbum pela busca, a lista mostra todas as faixas.
- Inclui áudios indexados na pasta escolhida mesmo sem a marca de música do Android. Fora de uma pasta específica também inclui M4A, exceto toques, notificações e alarmes.

## 0.49.0-rc.3 — correções da navegação e da barra de progresso

- A navegação inferior volta a mostrar Início, Buscar e Ajustes lado a lado, com a altura certa.
- A Onda viva foi trocada pela Linha: trilho fino com o trecho tocado em cobre, que engrossa e mostra um marcador ao arrastar. Quem usava a Onda viva passa para a Linha.
- As duas barras andam suavemente com a música, a cada quadro, em vez de pular a cada aviso do player; na Onda do áudio a barra sob a agulha se enche aos poucos.
- Pacote 55. Testes unitários e builds pelo GitHub Actions.

## 0.49.0-rc.2 — aparência do Cobre Desktop

- O app inteiro passa a usar a aparência do Cobre Desktop: fontes Bricolage Grotesque e JetBrains Mono, tons carvão e grafite e destaque na paleta escolhida.
- Tela inicial redesenhada: marca do Cobre, título grande, fontes da biblioteca em pílulas com contagem, abas sublinhadas em cobre, álbuns quadrados com moldura de cobre no que está tocando e faixa atual em pátina com as barras animadas.
- Mini player flutuante com capa redonda e play em disco de cobre; navegação inferior com traço de cobre no item ativo, acima da barra de navegação do Android.
- Configurações organizadas por categorias, como as Preferências do Desktop: Biblioteca, Aparência, Som, Conexões, Backup e Aplicativo, com todas as opções de antes.
- Barra de progresso à escolha em Aparência ou no menu Mais do player: Onda viva (padrão), que ondula enquanto toca, ou Onda do áudio, que agora mede a energia real da faixa e cresce suavemente quando termina de ler o áudio. A escolha entra no backup.
- Pacote 54. Testes unitários e builds pelo GitHub Actions; validação em aparelho pela atualização.

## 0.49.0-rc.1 — player com a cara do Cobre

- Novo player em tela cheia inspirado em toca-discos, com a paleta, as fontes (Bricolage Grotesque e JetBrains Mono) e o botão de cobre do Cobre Desktop.
- Dois modos de arte alternados pelo botão Vinil: disco girando com braço de toca-discos, que se afasta ao pausar, ou capa quadrada com a moldura de cobre.
- Progresso em forma de onda, desenhada a partir do áudio das músicas do celular e guardada em cache; faixas transmitidas do computador mostram a onda reta. O tempo acompanha o dedo ao arrastar.
- A letra saiu do player e abriu numa tela própria, que acompanha a música linha a linha, permite tocar numa linha para pular até ela e tem controles compactos.
- Notificação e tela de bloqueio com o ícone do Cobre, botões de favoritar e aleatório e capa também para faixas do computador. Favoritos ficam sincronizados entre a notificação e o app.
- Respeita "remover animações" do Android. Pacote 53. Testes unitários e builds pelo GitHub Actions; ainda sem validação em aparelho antes da publicação.

## 0.48.2-rc.1 — faixa atual dos aparelhos

- A lista de aparelhos mostra a faixa que está tocando em celulares/TVs conectados à mesma conta, com indicação discreta de tocando ou pausado.
- O Mobile compartilha título, artista, álbum e posição resumida pelo Cobre Server; nenhum caminho local ou dado de acesso é enviado.
- Validação local: 27 testes unitários, lint e APK Direct Debug passaram.

## 0.48.1-rc.1 — parear Cobre TV pelo QR

- O leitor em Conta Cobre reconhece o QR temporário exibido na TV, confere que ele aponta para o mesmo Cobre Server configurado no celular e autoriza o código de uso único pela conta conectada.
- Mantém o pareamento Desktop já existente no mesmo leitor. A tela de conta explica que o QR serve tanto para Desktop quanto para TV.
- Adiciona testes para QR expirado, versão/código inválidos, Server diferente, parâmetros duplicados e bloqueio de HTTP público.
- Pacote 51. Build e artefatos dependem da execução do GitHub Actions.

## 0.48.0-rc.1 — configuração remota em um só fluxo

- A tela Conexões agora pede, no mesmo fluxo, os endereços VPN do Cobre Server (`:8080`) e do Desktop (`:8787`); salvar o fluxo atualiza o endereço do Server antes de solicitar autorização.
- As instruções dizem onde copiar cada endereço, quando usar o mesmo IP e que o áudio continua direto do Desktop ao Mobile.
- Pacote 50. Build e publicação pelos fluxos do GitHub Actions.

## 0.47.0-rc.1 — conexão fora de casa pela VPN

- Mobile aceita o endereço Tailscale do Cobre Server e do Desktop, por IP 100.x ou MagicDNS.
- O Server permite origens da rede local e do Tailscale; conexões públicas continuam bloqueadas.
- A tela de conexão explica que o endereço VPN do Server é configurado uma vez em “Alterar Cobre Server”; depois, o acesso ao Desktop continua sendo aprovado pelo Cobre ID.
- Biblioteca e áudio seguem diretamente do Desktop ao Mobile pelo túnel Tailscale, sem relay de mídia e sem encaminhamento de portas.
- Pacote 49. Testes e publicação pelo GitHub Actions.

## 0.46.0-rc.1 — recuperação automática do espaço offline

- Ao abrir a biblioteca offline, o app remove downloads temporários interrompidos por encerramento inesperado e arquivos de áudio órfãos que não constam no índice local.
- A limpeza só atua em nomes gerados pelo próprio Cobre dentro da pasta privada de áudio; arquivos válidos registrados continuam intactos.
- A recuperação acontece em segundo plano junto ao carregamento da biblioteca offline.
- Pacote 48. Testes, build assinado, verificação de assinatura APK/AAB e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/46157219828). Artefatos e checksums na [release mobile-v0.46.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.46.0-rc.1).

## 0.45.0-rc.1 — player mais limpo e alinhado

- Player redesenhado para reduzir informação e manter capa, identificação, progresso e controles principais alinhados.
- Removido o lápis sobre a arte; trocar capa continua disponível em Mais ações.
- Tocar no Desktop agora é um ícone compacto ao lado das ações da faixa, sem botão largo.
- Letras ficam acessíveis no rodapé do player; espectro recolhido em Mais ações e fechado por padrão.
- Barras de progresso e volume redesenhadas como linhas finas, com toque e arraste.
- Testes, build assinado, verificação de assinatura e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/46156248995). Pacotes e checksums na [release mobile-v0.45.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.45.0-rc.1).

## 0.44.0-rc.1 — espectro local, estrutura organizada e pacote otimizado

- O espectro agora analisa localmente o PCM já decodificado pelo player; remove a permissão de microfone e não grava nem envia áudio.
- Separadas as telas principais de biblioteca, player e componentes compartilhados, facilitando manutenção e evolução.
- Sessão Cobre ID lembrada de forma criptografada no Android Keystore; quando a rede falhar, o app mostra a conta salva e permite reconectar sem redigitar a senha.
- Player reduz ruído visual nos controles de aleatório/repetição e mostra codec e detalhes de áudio fornecidos pelo decodificador.
- O botão Voltar do Android agora fecha primeiro telas internas e retorna à seção anterior; a fila aberta no player também volta ao player.
- APK de distribuição passa por R8 e redução de recursos para diminuir o pacote; testes unitários cobrem o analisador de espectro, QR de pareamento e formatação de tempo.
- Inclui a correção da versão 0.43: operações offline ordenadas para evitar divergência entre banco, arquivos e interface.
- Build, testes, assinatura estável do APK/AAB, verificações e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/46151295181). Artefatos e checksums na [release](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.44.0-rc.1).

## 0.43.0-rc.1 — operações offline ordenadas (incluídas em 0.44.0-rc.1)

- Carregar, remover, baixar e limpar a biblioteca offline agora usam a mesma trava assíncrona, impedindo estado em tela divergente entre banco e arquivos quando operações se sobrepõem.
- A trava não bloqueia a interface; uma limpeza iniciada durante um download espera a operação atual concluir.
- Incluída nesta atualização antes da primeira publicação independente da 0.43.

## 0.42.0-rc.1 — caminhos offline protegidos

- Arquivos baixados só são reconhecidos como offline quando o caminho canônico está na pasta privada `offline-audio` e o nome corresponde ao hash gerado pelo app.
- Remover e limpar downloads nunca excluem caminhos externos ou links simbólicos que escapem dessa pasta; referências inválidas são removidas do banco sem apagar o arquivo apontado.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45279480824). Pacote 44 / versionCode 44. Caminhos malformados ainda não foram exercitados em aparelho nesta rodada.

## 0.41.0-rc.1 — gravações locais consistentes

- Gravações de favoritos, avaliações, playlists, histórico e reassociação do catálogo agora compartilham uma trava assíncrona; ações simultâneas não leem estado intermediário e se sobrescrevem.
- Remover favorito e impedir faixas repetidas em playlists usam a URL normalizada sem query nem fragmento, igual à chave salva no banco.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45278169561). Pacote 43 / versionCode 43. Toques simultâneos e migração ainda não foram validados em aparelho nesta rodada.

## 0.40.0-rc.1 — leitura eficiente das coleções

- Leitura de playlists agora usa um `LEFT JOIN` ordenado em uma consulta, eliminando uma consulta extra por playlist e preservando playlists vazias.
- Migração de banco v4 cria índices de ordenação para favoritos, histórico e playlists sem remover registros existentes.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45276795425). Pacote 42 / versionCode 42. A migração do banco ainda não foi exercitada num aparelho nesta rodada.

## 0.39.0-rc.1 — atualização direta mais confiável

- A edição de instalação direta volta a mostrar a atualização já encontrada se o app for fechado/reaberto dentro do intervalo de consulta, incluindo as notas da release.
- A consulta automática ocorre ao abrir e uma vez por hora enquanto o app permanece aberto; a janela de cache caiu de seis para uma hora.
- APKs baixados continuam sujeitos à verificação de hash quando informado, nome do pacote, versão superior e assinatura igual à instalada antes de chamar o instalador Android.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45275413913). Pacote 41 / versionCode 41. A instalação em aparelho ainda não foi validada nesta rodada.

## 0.38.0-rc.1 — coleções carregadas sem bloquear a interface

- A primeira leitura do banco de favoritos, histórico, playlists e avaliações foi movida para I/O; os dados prontos são publicados em estado do app.
- Salvar favoritos, editar playlists, avaliar álbuns, associar faixas remotas e registrar histórico também rodam fora da thread da interface.
- Ações aguardam a inicialização única das coleções antes de gravar, protegendo os dados existentes no início do app.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45273969194). Pacote 40 / versionCode 40. A instalação em aparelho ainda não foi validada nesta rodada.

## 0.37.0-rc.1 — histórico sem travar a reprodução

- Ao começar outra faixa, gravar a reprodução, limitar o histórico e atualizar a lista de recentes agora ocorre em I/O, sem consultas SQLite na thread da interface.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45272086863). Pacote 39 / versionCode 39. A instalação em aparelho ainda não foi validada nesta rodada.

## 0.36.0-rc.1 — downloads offline sem bloquear a interface

- A lista e o resumo de armazenamento offline são carregados do banco e do sistema de arquivos em segundo plano durante a abertura do app.
- Consultas para saber se uma faixa já está baixada e operações de remover cópias offline também rodam fora da thread da interface.
- Enquanto a biblioteca offline inicializa, ações de download em lote informam que os dados ainda estão carregando, evitando decidir com uma lista incompleta.
- Build, assinatura estável do APK/AAB e publicação com checksums SHA-256 passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45270069446). Pacote 38 / versionCode 38. A avaliação em aparelho ainda não foi feita.

## 0.35.0-rc.1 — reconciliação das coleções do Desktop

- Após o catálogo do computador carregar, favoritos, histórico e playlists são associados às URLs atuais do Desktop usando a identidade da faixa (artista, álbum, título e posição).
- Isso recupera faixas salvas com a rota antiga depois da limpeza da chave LAN e não grava o token na coleção.
- O remapeamento do banco ocorre em segundo plano e mantém faixas sem correspondência, sem removê-las.
- CI compilou, verificou as assinaturas do APK/AAB e publicou os pacotes com checksums em 23/11/2026.

## 0.34.0-rc.1 — limpeza de chaves LAN antigas

- O banco de favoritos, histórico e playlists remove chaves de acesso antigas que estavam embutidas nas URLs do Desktop; novas gravações já descartam query e fragmento das URLs de rede.
- A preferência de endereço do Desktop também é sanitizada na inicialização e os endereços legados passam a exigir novo pareamento pelo Cobre ID.
- A migração do banco roda uma vez durante a atualização, antes de os dados voltarem a ser usados; os arquivos do usuário continuam no backup Android sem copiar tokens de acesso nas URLs.
- CI compilou, verificou as assinaturas do APK/AAB e publicou os pacotes com checksums em 23/11/2026.

## 0.33.0-rc.1 — backup de conexão sem segredos

- O backup portátil agora também guarda e-mail da conta e endereços do Cobre Server e do Desktop para acelerar a configuração após reinstalação.
- Chaves antigas que apareciam em endereços do Desktop são removidas; tokens, senha, concessões, permissões da pasta e músicas baixadas continuam fora do arquivo.
- Importar outro e-mail/servidor encerra a sessão e as autorizações antigas; quando a identidade permanece igual, o login atual é mantido.
- A importação valida os endereços antes de alterar as preferências e segue aceitando backups de aparência/áudio da versão 0.32.
- CI compilou o app, verificou as assinaturas do APK/AAB e publicou os pacotes com checksums em 23/11/2026.

## 0.32.0-rc.1 — backup portátil de configurações

- Configurações agora permitem exportar e importar cor, player de vinil, cores dinâmicas da capa, equalizador, ReplayGain, graves e áudio espacial.
- O formato tem versão e valida os campos antes de gravar; importar exige confirmação e atualiza os controles do app sem reiniciar.
- O arquivo não inclui senha, tokens, endereço do Desktop, permissão da pasta ou downloads offline. A versão 0.33 passa a preservar somente dados de conexão não secretos.
- CI compilou o app, verificou a assinatura do APK/AAB e publicou os pacotes com checksums em 23/11/2026.

## 0.31.0-rc.1 — biblioteca do Desktop resiliente

- O catálogo de faixas do computador fica salvo no banco privado do app, sem áudio ou tokens, e reaparece quando uma queda temporária impede a conexão.
- O cache é associado ao endereço local normalizado e à concessão Cobre ID do aparelho; uma autorização recusada (401/403) apaga o catálogo salvo correspondente.
- Quando a rede retorna, o Mobile substitui os metadados salvos pelo catálogo atual do Desktop. A reprodução remota continua dependendo de conexão ativa e autorização válida.
- Build, assinatura do APK/AAB e publicação passaram no workflow [45258493140](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45258493140). Artefatos na [release 0.31.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.31.0-rc.1).

## 0.30.0-rc.1 — controle de espaço offline

- Configurações agora mostram quantas faixas offline estão salvas, o espaço usado e o limite de 2 GB.
- Adicionada remoção total de downloads com confirmação clara; ela apaga somente cópias privadas do Cobre no celular e não altera os originais do Desktop.
- A limpeza também remove arquivos temporários de downloads interrompidos.
- Faixas baixadas removidas da biblioteca offline são retiradas da fila; se a faixa atual for apagada, o player é pausado antes da remoção.
- Build, assinatura do APK/AAB e publicação passaram no workflow [45256146633](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45256146633). Artefatos na [release 0.30.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.30.0-rc.1).

## 0.29.0-rc.1 — downloads offline de álbuns e playlists

- Álbuns e playlists do Desktop podem ser baixados em lote para ouvir offline, sem baixar faixa por faixa manualmente.
- O download é sequencial para limitar uso de memória e rede, mostra andamento geral e da faixa atual e pode ser cancelado.
- Faixas já disponíveis offline são ignoradas; se um download falhar ou for cancelado, os itens concluídos são mantidos e uma nova tentativa continua do que falta.
- Downloads continuam no espaço privado do aplicativo e respeitam o limite total de 2 GB e o limite de 512 MB por faixa existentes.
- Em playlists, as ações de fila e exclusão foram agrupadas no menu contextual para reduzir botões permanentes.
- Build, assinatura e publicação passaram no workflow [45254471818](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45254471818). APK e AAB assinados com a chave estável do app estão disponíveis na [release 0.29.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.29.0-rc.1).

## 0.28.0-rc.1 — navegação enxuta e biblioteca mais leve

- A barra inferior agora tem três áreas: Início, Buscar e Ajustes. Fila e Minha coleção ficam acessíveis por atalhos no cabeçalho da biblioteca; conexões Cobre ID continuam dentro de Ajustes.
- Busca unificada continua encontrando faixa, álbum e artista, com o filtro e a organização de álbuns/artistas executados fora da thread de interface.
- As listas de faixas e de favoritos/recente agora mostram título e artista com um único menu de ações para fila, favoritos, download offline e compartilhamento quando disponível. As ações de fila seguem também no player e em sua aba própria.
- Mini player reduzido a capa, faixa, progresso e reproduzir/pausar. A fila permanece no botão específico da tela completa.
- Equalizador, graves e espacialização ficam recolhidos por padrão nas configurações; ReplayGain permanece visível como ajuste simples de volume.
- Toque em Buscar para abrir a pesquisa; atalhos de fila e coleção ficam no Início. Agrupamento e filtragem são calculados em segundo plano e as linhas usam seus índices diretos, evitando buscas repetidas ao tocar em faixas.
- Build [45250835205](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45250835205), build assinado e publicação [45251861919](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45251861919) passaram. APK conferido: SHA-256, assinatura estável, package `app.cobre.mobile`, versionCode 30, minSdk 29 e targetSdk 36 corretos. A suavidade precisa ser observada em diferentes aparelhos.

## 0.27.0-rc.1 — ações úteis no player e ReplayGain

- O menu de três pontos agora reúne ações da faixa: favoritos, adicionar/criar playlist, buscar ou trocar capa, créditos/encarte, letra, visual de vinil e compartilhamento do arquivo local quando o Android permite. A fila permanece nos controles próprios de fila.
- Adicionar faixa a uma playlist existente evita duplicatas e preserva a ordem; criação de playlist continua local ao celular.
- Adicionada opção desligada por padrão para normalização ReplayGain. Quando o arquivo contém tags ReplayGain legíveis pelo Media3, aplica o ganho de faixa (ou de álbum) e limita o pico para reduzir clipping; sem tags reconhecidas, mantém volume original.
- Atualizada a base Media3 para 1.11.1 para dar suporte aos metadados ReplayGain de MP3. Esta versão não adiciona decodificadores para DSD, MQA, APE, WMA ou WavPack; compatibilidade de formatos continua dependendo do Android e de codecs incorporados.
- Atualizado o compilador Kotlin para a compatibilidade binária exigida pela nova base Media3.
- A leitura de capas passou a reutilizar imagens em cache de memória, decodificar capas grandes em tamanho reduzido e usar tempos limite menores para capas servidas pelo Desktop, reduzindo trabalho durante rolagem e troca de tela.
- Build e assinatura passaram no workflow [45217722021](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45217722021). APK verificado: versionCode 29, package correto e certificado de distribuição estável. Falta teste auditivo em aparelho com arquivos que contenham tags ReplayGain.

## 0.26.0-rc.1 — vinil contínuo e controles mais claros

- Corrigido o vinil: a animação agora continua girando a cada volta enquanto a faixa toca e mantém a posição ao pausar.
- Incluído no player um botão sobre a arte para buscar uma capa ou escolher uma imagem do celular, sem sair da tela Tocando agora.
- O player agora permite alternar entre capa e visual de vinil diretamente na tela.
- Aleatório e repetição ganharam rótulos visíveis; a repetição informa se está desligada, na fila ou em uma faixa.
- Workflow [45207850024](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45207850024) passou. APK conferido: SHA-256, certificado estável, pacote `app.cobre.mobile`, versionCode 28, minSdk 29 e targetSdk 36 corretos. A validação visual e o teste no celular ainda dependem do usuário.

## 0.25.0-rc.1 — atualização protegida contra falta de espaço

- Antes e durante o download do APK, o app verifica se há espaço para o arquivo, para a cópia de instalação do Android e para uma reserva operacional. Se não houver, informa quantos MB precisam ser liberados.
- Downloads temporários e APKs antigos do atualizador são removidos antes de iniciar uma nova transferência, evitando que versões incompletas ocupem armazenamento.
- O espaço é verificado novamente antes de abrir o instalador, pois pode mudar durante o download.
- A checagem não substitui a validação do checksum, pacote e certificado, que continua obrigatória.
- O workflow 45103243315 compilou e assinou o APK/AAB. O APK da release foi baixado e verificado: checksum SHA-256, certificado estável, pacote `app.cobre.mobile`, versionCode 27 e SDK mínimo 29 conferem. Falta o teste de instalação no aparelho do usuário.

## 0.24.0-rc.1 — visualizador de espectro opcional

- Adicionado visualizador de espectro ligado à sessão de áudio do Cobre, com atualização leve e controles no player completo.
- A permissão Android de áudio só é solicitada quando o usuário tenta ativar o visualizador. A captura fica no aparelho e não é gravada nem enviada; desligar o recurso libera a sessão do Visualizer.
- O Android pode não oferecer o efeito em certos aparelhos, sessões ou rotas Bluetooth/USB; nesse caso o app mostra indisponibilidade em vez de afetar a reprodução.
- Corrigido o atualizador direto para reconhecer releases `-alpha`, `-beta` e `-rc` e comparar corretamente prévias com versões estáveis. A partir desta versão, novas prévias publicadas podem aparecer dentro do app.
- Falta validação física em diferentes aparelhos/saídas e conferência do fluxo de permissão Android antes de tratar o recurso como estável.

## 0.23.0-rc.1 — créditos e encarte por edição

- A página do álbum agora permite consultar edições correspondentes no MusicBrainz e escolher qual edição consultar. O app exige correspondência exata do álbum e do artista antes de apresentar dados, e mostra ano, país, formato e gravadora quando disponíveis.
- Os créditos por faixa são exibidos separadamente e as imagens aprovadas de contracapa, encarte e mídia disponíveis no Cover Art Archive podem ser abertas no app.
- As consultas ao MusicBrainz compartilham limitação de frequência; imagens e respostas têm limites de tamanho/dimensão. As fontes comunitárias podem não ter créditos ou encarte para todas as edições.
- Ainda precisa de validação física do autor e conferência em álbuns com vários relançamentos, álbuns duplos, créditos de artistas convidados e imagens de encarte grandes.

## 0.22.0-rc.1 — capas, avaliações e cor dinâmica

- A página do álbum permite escolher uma imagem do celular como capa e restaurar a arte original. A imagem é validada, reduzida e guardada no espaço privado do Cobre Mobile; os arquivos de música e o Desktop não são alterados.
- Adicionada avaliação local de álbuns de uma a cinco estrelas, com remoção ao tocar novamente na nota atual. Uma migração SQLite aditiva preserva favoritos, histórico e playlists existentes.
- Player pode adaptar o fundo e os controles à cor dominante da capa atual. A opção fica desligada por padrão e pode ser ligada em Ajustes → Aparência.
- O 0.21.0-rc.1 permanece disponível para teste enquanto esta próxima etapa é validada.
- Falta validação pelo autor em aparelho físico, especialmente seleção de imagem de diferentes provedores Android, migração do banco existente e troca de cores em faixa local e transmitida do Desktop.

## 0.21.0-rc.1 — pacote de teste de áudio e visual do player

- Pré-lançamento instalável que reúne letras, busca de capas, player de vinil, perfis de equalização, reforço de graves e espacialização.
- Mantém a biblioteca local e do Desktop, Cobre ID, favoritos, histórico, playlists locais, downloads offline e atualização direta já existentes.
- Build e assinatura são verificados pelo workflow de publicação. Teste em aparelho de equalização e efeitos de áudio segue necessário; a disponibilidade varia entre celulares e saídas.

## 0.21.0 — controles de áudio e perfis do equalizador (em desenvolvimento)

- Adicionados perfis de equalização Plano, Rock, Metal, Voz e Jazz, aplicados às cinco bandas do mecanismo Android e preservados entre sessões.
- Incluídos reforço de graves e espacialização estéreo com intensidade ajustável. Cada efeito usa a sessão real de reprodução e a tela mostra quando ainda não há faixa ativa ou quando o aparelho não oferece suporte.
- A disponibilidade é reavaliada quando a sessão muda; os efeitos antigos são liberados para evitar manter recursos de áudio nativos presos.
- Incluída a permissão normal do Android para os controles de áudio. Não exige confirmação adicional do usuário.
- O workflow deve compilar as variantes antes de disponibilizar o APK assinado para teste no aparelho.

## 0.20.0 — letras, busca de capas e player de vinil (em desenvolvimento)

- O player completo pode buscar letras sincronizadas ou simples no LRCLIB e lê arquivos `.lrc`/`.txt` ao lado de faixas offline. Letras sincronizadas acompanham a posição da música; as letras encontradas ficam em cache privado por 12 horas.
- A página de álbum permite procurar capas por correspondência exata no Apple Music e no MusicBrainz/Cover Art Archive. A imagem escolhida é reduzida, validada e salva no armazenamento privado do celular; ela não altera tags nem o Desktop.
- Adicionado modo visual de vinil, configurável e persistente. O disco gira enquanto a faixa toca e pausa junto com a reprodução; a capa ocupa o selo central.
- A validação desta versão ainda vai cobrir busca sem rede, metadados com caracteres acentuados, LRC, capa local/da rede e restauração da preferência de vinil.

## 0.19.0 — downloads offline, retomada e controle do Desktop (pré-release)

- No player, uma faixa da biblioteca autorizada do Desktop pode ser enviada para tocar no computador. O app confirma antes, informa que a ação substitui a fila do Desktop e pausa o celular somente depois da aceitação; faixa local ou de outro host não oferece essa ação.
- Incluído fluxo de exclusão permanente da conta Cobre ID com confirmação de senha no Mobile; o Server remove dispositivos, sessões e permissões vinculados. O app apaga tokens, retira a autorização mantida pelo serviço de reprodução e pausa a faixa remota atual. Músicas e preferências locais permanecem no aparelho.
- Adicionada a opção de baixar faixas do Desktop para reprodução offline, com progresso e remoção pelo mesmo controle. Os downloads ficam no armazenamento privado do app, usam uma autorização curta no cabeçalho e só aceitam a origem Desktop configurada; limite de 2 GB no total e 512 MB por faixa.
- A fila agora é salva no aparelho com a faixa atual, posição, modo aleatório e repetição. Ao reabrir o Mobile, ela volta pausada e só toca quando o usuário iniciar a reprodução.
- Atualizados compile/target SDK para API 36, exigida para novos apps e atualizações da Google Play desde 31/08/2026.
- Criada variante `play` que remove `REQUEST_INSTALL_PACKAGES`, desativa o atualizador de APK externo e orienta a receber atualizações pela loja. A edição `direct` mantém o atualizador GitHub existente.
- O workflow publicou APK direto e AAB Play assinados, mais checksums SHA-256, na [pré-release do GitHub `mobile-v0.19.0`](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.19.0). O [workflow 45086261665](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45086261665) compilou e verificou os pacotes.
- A transferência de reprodução, os downloads offline e a restauração da fila ainda não foram exercitados em aparelho físico nesta versão. A publicação no GitHub não é publicação na Google Play.
- Para a Play Store ainda faltam configuração da Play Console e Play App Signing, política pública de privacidade, URL externa de exclusão da conta, ficha e declarações da loja, teste físico e, se a conta pessoal se enquadrar na regra, teste fechado antes do acesso à produção. Veja [PUBLICACAO-GOOGLE-PLAY.md](docs/PUBLICACAO-GOOGLE-PLAY.md).
## 0.18.0 — evitar conflito ao renovar sessão Cobre ID

- A renovação do refresh token agora é serializada no processo Android, pois a tela principal e o serviço de reprodução têm instâncias independentes do repositório e compartilham o mesmo token rotativo.
- Cada renovação lê o token mais recente já dentro da trava; isso evita que uma segunda chamada concorrente reutilize um refresh token consumido e encerre a sessão por detecção de replay.
- Mantida a rotação de refresh token e a resposta de segurança do Server a reuso real; nenhum comportamento de autorização ou escopo foi afrouxado.
- Validação local concluída: `:app:assembleDebug`, `:app:lintDebug`, `:app:assembleRelease` e `:app:lintVitalRelease` passaram. APK assinado e checksum publicados na [release 0.18.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.18.0); build e assinatura passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45052837954).

## 0.17.0 — renovar acesso expirado sem refazer o QR

- Antes de carregar a biblioteca, o Mobile verifica a validade da concessão e pede uma nova ao Cobre Server quando ela está perto de expirar.
- Se o Desktop rejeitar o token antigo durante a leitura do catálogo, o Mobile renova uma vez e tenta novamente. O fluxo não pede novo QR enquanto o consentimento do Desktop continua válido.
- Controles remotos usam a mesma renovação e tentam novamente somente após uma resposta 401. Respostas 403, problemas de rede e falhas do Cobre Server continuam explícitos e não são mascarados.
- A restauração inicial da sessão Cobre ID termina antes de uma renovação da concessão, evitando concorrência no refresh token ao abrir o app.
- Validação local concluída: `:app:assembleDebug`, `:app:lintDebug`, `:app:assembleRelease` e `:app:lintVitalRelease` passaram. O lint reporta 24 avisos não bloqueantes já presentes no app, principalmente APIs Android/ícones depreciados; o APK local de release é unsigned.
- APK assinado com a chave estável, validação de assinatura e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44951035326); APK e checksum estão na [release 0.17.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.17.0).

## 0.16.0 — medições recentes de áudio

- A presença Cobre ID agora informa a idade da última amostra do stream, permitindo ao Cobre Server distinguir uma medição recente de uma taxa antiga.
- Métricas continuam limitadas a latência inicial e bytes por segundo recebidos diretamente do Desktop; nenhum nome, caminho ou conteúdo de faixa é enviado.
- Validação local concluída: `:app:assembleDebug`, `:app:lintDebug`, `:app:assembleRelease` e `:app:lintVitalRelease` passaram. APK assinado, verificação da assinatura e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44949187555); pacote e checksum estão na [release 0.16.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.16.0).

## 0.15.0 — encontrar o Desktop na rede local

- A tela Conexões pode localizar automaticamente o Cobre Desktop na mesma rede, sem digitar seu endereço ou escanear QR.
- A descoberta anuncia apenas a identidade do Desktop e as versões de protocolo; não carrega autorização. O Mobile ainda pede acesso pelo Cobre ID e o Desktop precisa aprovar.
- QR e endereço manual continuam como alternativas. O token curto segue protegido no dispositivo e é enviado no cabeçalho ao Desktop; o áudio continua direto pela rede local.
- `:app:assembleDebug`, `:app:lintDebug`, `:app:assembleRelease` e `:app:lintVitalRelease` passaram localmente. O APK local não foi assinado com a chave de distribuição. A descoberta ainda requer validação física em várias redes/roteadores; o Android NSD reporta depreciações de API compatíveis, sem falhas de lint.
- APK assinado e checksum SHA-256 publicados em [Cobre Mobile 0.15.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.15.0); build e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44946606790). A descoberta ainda precisa ser validada pelo autor em celular físico e em diferentes redes.

## 0.14.0 — bibliotecas mais claras no uso diário

- Os filtros **Tudo**, **Celular** e **Computador** agora mostram a quantidade de faixas e usam controles maiores e mais claros para toque.
- A biblioteca combinada continua removendo duplicatas e deixa essa regra visível na própria tela.
- O estado do Desktop aparece junto do filtro de origem, com um atalho para Conexões quando é preciso conectar ou conferir o acesso.
- Mantidos o fluxo Cobre ID/QR, as permissões, a reprodução direta na rede local e o comportamento do player.
- Build local de release compilada e aprovada na análise `lintVitalRelease`. GitHub Actions compilou, verificou a assinatura e publicou o APK com checksum SHA-256 em [Cobre Mobile 0.14.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.14.0); falta validação desta versão no aparelho pelo autor.

## 0.13.1 — diagnóstico de conexão com o Cobre Server

- Falhas de tempo limite, conexão recusada e endereço inválido agora mostram instruções claras, sem a mensagem bruta do Android.
- A tela informa que o Server deve permanecer aberto ou minimizado na área de notificação, e orienta a conferir a mesma rede Wi-Fi e o Firewall do Windows.

## 0.13.0 — conexão simplificada e interface reorganizada

- A conexão com o Desktop agora tem um único caminho: entrar no Cobre ID, ler o QR no computador e aprovar o pedido no próprio Desktop.
- Removida a configuração manual duplicada do endereço do Desktop; o endereço local e a autorização são salvos após o pareamento.
- A biblioteca mostra os erros de autorização separadamente: acesso vencido/revogado, permissão sem escopo e Cobre Server indisponível deixam de aparecer como o mesmo erro genérico.
- A tela de Conexões reúne estado da conta, biblioteca do computador, pareamento QR, dispositivos e controles remotos numa sequência única.
- Configurações e cabeçalho foram reorganizados com a paleta cobre, hierarquia visual e linguagem mais próximas do Desktop atual.
- A tela da biblioteca e as configurações agora direcionam para o mesmo pareamento QR quando a biblioteca Desktop está ausente ou precisa de nova autorização.
- O app verifica novas versões ao abrir, permite busca manual, baixa o APK assinado e valida pacote, versão e certificado antes de abrir o instalador Android.
- As notas da versão aparecem na oferta e, após a atualização instalada pelo app, na primeira abertura. O Android ainda exige confirmar a instalação.
- Requer Cobre Desktop 3.12.0 ou posterior para diagnóstico detalhado de erros de autorização; Cobre Server atualizado continua necessário para emitir e renovar a permissão.
- APK assinado publicado como pré-release: [Cobre-Mobile-0.13.0.apk](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.13.0), acompanhado por checksum SHA-256.
- GitHub Actions concluiu o build, verificou a assinatura com apksigner e publicou o release no [run 44924814319](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44924814319). A compilação local foi unsigned; o APK público usa a chave estável do canal de distribuição.

## 0.12.1 — espera de aprovação ajustada

- O prazo de espera acompanha o `expiresIn` informado pelo Cobre Server, em vez de parar após 84 segundos.
- O fluxo manual e o pareamento por QR indicam exatamente onde aprovar: Cobre Desktop → Configurações → Conta Cobre → Permitir.
- A solicitação fica válida por até cinco minutos no Server, dando tempo para abrir o Desktop e aprovar; após isso, o app informa que é necessário tentar novamente.
- O tempo de espera vem do prazo retornado pelo Server; requer Cobre Server 0.5.0-beta.12 ou posterior para usar o prazo ampliado de cinco minutos.

## 0.12.0 — conexão Cobre ID, áudio remoto e player reorganizado

- Mobile pede aprovação por aparelho ao Desktop através do Cobre ID; o Desktop decide e a permissão do Server vale até 30 dias.
- Biblioteca do Desktop usa as rotas protegidas de catálogo, capa e áudio. O áudio segue direto pela rede local do Desktop para o celular, com `Range` para busca na faixa; o Server autoriza, mas não armazena nem retransmite músicas.
- Tokens de acesso duram poucos minutos, ficam cifrados com Android Keystore e são renovados enquanto a reprodução continua; ao sair da conta, os dados locais da autorização são apagados.
- Depois de revogar o novo acesso Cobre ID, o app não volta silenciosamente ao endereço antigo por chave LAN; o pedido de autorização continua obrigatório após logout ou restauração do backup.
- Controles no Cobre ID permitem ver a faixa do Desktop, pausar/reproduzir, avançar/voltar e ajustar seu volume.
- Tela completa do player foi reorganizada em torno da capa, identificação da origem, progresso, controles, volume visível e acesso à fila; o visual usa a paleta escura cobre do Desktop como referência.
- Configurações agora separam biblioteca do celular, integração com Desktop, aparência e áudio. Equalizador real de cinco bandas aplica ajustes à sessão de reprodução do Android e guarda os valores no backup.
- Cobre ID organiza conta/aparelhos, autorização Desktop e pareamento TV em seções próprias; os controles remotos mostram o estado do player do computador.
- Pareamento do Desktop por QR: o celular lê endereço local e identidade do host, pede autorização Cobre ID e conecta a biblioteca após a aprovação no computador. O QR não carrega credenciais e expira em cinco minutos; o endereço manual segue disponível como alternativa.
- Scanner Google Code Scanner lê QR sem pedir permissão de câmera ao app; aparelhos sem suporte aos serviços Google continuam podendo configurar o endereço manualmente e pedir acesso pelo Cobre ID.
- Corrigida a migração de refresh tokens antigos para o armazenamento cifrado; IDs e autorizações do Desktop não entram no backup exportável.
- Requer Cobre Desktop 3.9.0 ou posterior e Cobre Server 0.5.0-beta.9 ou posterior para o acesso protegido; QR requer Desktop 3.10.0. A conexão antiga por chave LAN continua disponível como compatibilidade para instalações sem migração.
- APK assinado `Cobre-Mobile-0.12.0.apk` publicado em [Releases](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.12.0). O GitHub Actions compilou o release e aprovou `apksigner verify` no [run 44796230905](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44796230905).
- Esta é a primeira versão assinada pela chave estável de distribuição; APKs antigos de debug podem exigir exportar o backup, desinstalar a versão antiga e fazer uma migração única antes da instalação.
- A versão é pré-release e ainda requer validação de reprodução longa e controles no aparelho com Desktop 3.10.0 e Cobre Server atualizado.

## 0.11.0 — recuperação de configurações

- Backup do Android passa a incluir endereço do Cobre Server, email da conta, pasta escolhida, endereço do Desktop, cores e dados locais (playlists, favoritos e histórico).
- Preferências exportáveis e token cifrado agora ficam em arquivos separados; tokens antigos são migrados automaticamente sem encerrar a sessão na atualização, e o arquivo legado misto fica excluído do backup.
- Uma restauração em outro aparelho pode exigir login novamente e nova permissão para a pasta, pois credenciais e concessões SAF não podem ser restauradas como texto.
- A atualização sobre uma instalação preserva os dados quando `applicationId` e certificado de assinatura permanecem iguais. O APK de release ainda aguarda uma chave estável no GitHub; esta versão não deve ser instalada desinstalando um APK com dados importantes.
- `assembleDebug` passou no GitHub Actions [44746930132](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44746930132); ainda falta validar backup/restauração em aparelho físico.
- A versão 0.11.0 não chegou a ser publicada; suas mudanças estão incluídas na 0.12.0.

## 0.10.0 — preparação da assinatura estável

- Adiciona à conta Cobre ID a aprovação de códigos de pareamento de TV; o código é enviado autenticado ao Cobre Server e, após aprovação, o Mobile atualiza a lista de dispositivos vinculados.
- Valida o formato curto do código antes do envio e apresenta erros/expiração sem criar registros locais falsos.
- O workflow passou a separar APKs debug (testes) de APKs de release, que exigem uma chave Cobre estável por segredos do GitHub Actions.
- Quando a chave for configurada e o APK assinado for validado, instalações com a mesma assinatura poderão atualizar por cima, preservando configurações, sessão e dados locais.
- A troca inicial de APK debug para a chave estável pode exigir migração única. Faça uma cópia dos dados e confirme a instalação antes de remover qualquer versão que contenha dados importantes.
- A publicação da 0.10.0 continua pendente até configurar a chave nos segredos do repositório e validar o APK assinado.
- O backup seletivo continua sem exportar credenciais Cobre ID nem tokens.

## 0.9.0 — backup seletivo do aparelho

- Android pode restaurar banco local (playlists, favoritos e histórico) e cores de aparência pelo backup do sistema ou transferência entre aparelhos.
- Migra preferências antigas e separa aparência das configurações de acesso local.
- Endereço do Desktop, permissão de pasta e credenciais Cobre ID ficam fora do backup; podem precisar ser reconectados após reinstalação ou troca de aparelho.
- Em atualização sobre o app instalado, o Android mantém os dados quando o certificado de assinatura é o mesmo. Esta build debug de CI tem certificado diferente do APK 0.8.0; não tente contornar removendo o app se precisar dos dados locais.
- O backup do Android depende de estar habilitado; a assinatura estável de distribuição continua pendente.

## 0.8.0 — em validação

- A reprodução de faixas do Desktop mede latência até o primeiro bloco e taxa de bytes recebidos no próprio Mobile.
- O Mobile envia medições recentes no heartbeat Cobre ID; o painel do Server passa a exibir taxa/latência reais, separadas da latência do catálogo.
- As medições expiram após dois minutos sem atividade de stream e não incluem faixas locais.
- O GitHub Actions prepara um APK instalável e, em tags `mobile-v*`, publica o arquivo diretamente em Releases.
- O áudio ainda é entregue diretamente pelo Desktop na mesma rede local; Cobre ID não retransmite mídia nem habilita acesso pela internet.
- Requer build e validação no aparelho; métricas precisam ser conferidas durante uma faixa do Desktop.

## 0.7.0 — em validação

- Visão de biblioteca separa músicas do celular e do Desktop, com deduplicação na visão conjunta.
- Player destaca volume e metadados e a tela de álbuns oferece ações por toque longo.
- Paletas e navegação refinadas para aproximar o app do Desktop em telas de toque.
- Esta revisão precisa ser instalada e validada no aparelho antes de ser marcada como estável.
- Conexões HTTP do Cobre ID ficam limitadas a loopback/endereço IPv4 privado, e os clientes não seguem redirecionamentos que poderiam encaminhar senhas ou tokens a outro host.

## 0.6.0 — validada pelo autor

- Biblioteca LAN do Desktop e reprodução de áudio direta pela rede local funcionaram no aparelho.
- A resposta do catálogo é medida em milissegundos; esse valor não representa a velocidade contínua do stream.

## 0.5.0

- Fontes de áudio locais e Desktop foram conectadas; o Desktop atende o stream diretamente via HTTP Range.

## 0.4.0

- Favoritos, histórico e playlists locais persistidos em SQLite.

## 0.3.0

- Seletor de pasta, paletas e configurações de áudio do Android.

## 0.2.0 — validada pelo autor

- Cobre ID, biblioteca local, reprodução normal e ícone do aplicativo confirmados no aparelho.

## Créditos

Bruno C S Moraes, com contribuição de [@dilucas00](https://github.com/dilucas00).
