Warning: truncated output (original token count: 16428)
Total output lines: 671

# Histórico de versões — Cobre Mobile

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
- DSF, DFF e WavPack DSD usam FLAC de 24 bits a 176,4 kHz para reprodução. A …8428 tokens truncated…rança do Server a reuso real; nenhum comportamento de autorização ou escopo foi afrouxado.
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

