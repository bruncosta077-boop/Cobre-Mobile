<div align="center">
  <img src="assets/branding/cobre-logo.png" alt="Logo do Cobre" width="150">
  <h1>Cobre Mobile</h1>
  <p>Player Android integrado ao ecossistema Cobre</p>
  <p><strong>Versão atual: 0.49.0-rc.3 — aparência do Cobre Desktop</strong></p>
</div>

O código do Cobre é proprietário e está disponível publicamente para inspeção. Consulte o [aviso de licença](LICENSE); componentes de terceiros mantêm suas próprias licenças.

Desenvolvimento principal: Bruno C S Moraes · Contribuição ao projeto: [@dilucas00](https://github.com/dilucas00).

Aplicativo Android do ecossistema Cobre. Interface escura com a paleta, o símbolo e a organização visual do Cobre Desktop, adaptados para toque.

## Versão publicada: 0.49.0-rc.3

O app ganhou a aparência do Cobre Desktop: tela inicial com álbuns quadrados, mini player flutuante, Configurações por categorias e barra de progresso à escolha (Linha ou Onda do áudio, ambas acompanhando a música suavemente), além do player com modo vinil ou capa e letra em tela própria. [Baixe o APK da versão 0.49.0-rc.3](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.49.0-rc.3).

O Mobile configura os endereços Tailscale do Server e do Desktop no mesmo fluxo, na tela **Conexões → Conectar fora de casa pela VPN**. A lista de aparelhos também mostra a faixa atual enviada por uma TV conectada à conta Cobre ID. [Baixe o APK da versão 0.48.2-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.48.2-rc.1). Veja o [histórico completo](CHANGELOG.md).

### Conexão fora de casa

1. Instale e abra o Tailscale no Android e nos computadores do Cobre Server e Desktop. Entre no mesmo tailnet em todos; se Server e Desktop estiverem no mesmo PC, use o mesmo IP com portas diferentes.
2. No Server, abra **Conexões** e copie o endereço VPN http://100.x.x.x:8080.
3. No Desktop, abra **Conexões**, ligue o acesso remoto e copie o endereço VPN http://100.x.x.x:8787.
4. No Mobile, abra **Conexões → Conectar fora de casa pela VPN**. Preencha os dois endereços, escolha o Desktop e solicite acesso; aprove no Desktop.

Se Server e Desktop estiverem em computadores diferentes, use o endereço Tailscale de cada um. O Server coordena a conta e a autorização; a biblioteca e o áudio vão diretamente do Desktop ao Mobile pelo túnel VPN. Não abra portas no roteador.

O backup leva aparência, áudio, e-mail e endereços do Server/Desktop para outra instalação. Senhas, tokens, concessões e permissões de pasta não são exportados.

O backup do Android continua preservando as coleções locais. A versão 0.34 remove chaves antigas das URLs persistidas; a 0.35 associa novamente as faixas salvas às URLs atuais do catálogo do Desktop.

As versões publicadas são pré-lançamentos para avaliação em aparelho.

O app verifica novas versões ao abrir e em **Configurações → Aplicativo**. Quando encontra uma atualização, baixa e valida o APK assinado e abre a instalação do Android; o sistema pede autorização para instalar e confirmação final. As notas da versão aparecem antes e depois da atualização.

- Biblioteca local com álbuns, artistas, faixas, capas e busca.
- Pasta de biblioteca configurável pelo seletor de pastas do Android.
- Detalhe do álbum, fila editável, mini player e tela completa com progresso, aleatório e repetição.
- Reprodução em segundo plano pelo Media3 e controles na notificação/tela bloqueada.
- Cobre ID para login, dispositivos e presença; refresh token protegido pelo Android Keystore.
- Permite aprovar pela conta Cobre ID o código de pareamento de um cliente TV compatível e acompanha o dispositivo vinculado.
- Aba de configurações com paletas do Desktop, volume de música e detalhes das saídas informadas pelo Android.
- Favoritos, histórico recente e playlists locais persistidos em SQLite.
- Biblioteca combinada com faixas do Cobre Desktop e reprodução direta pela rede local.
- O player mostra letras do LRCLIB, acompanha letras sincronizadas e lê `.lrc`/`.txt` junto a faixas offline; a busca de letras usa cache local.
- O áudio recebe perfis Plano/Rock/Metal/Voz/Jazz, reforço de graves e espacialização quando disponíveis no aparelho.
- Na versão publicada 0.22.0-rc.1, o usuário pode escolher uma imagem como capa, avaliar álbuns de uma a cinco estrelas e ativar cores da arte no player. As avaliações e capas personalizadas ficam locais no Mobile.
- Na versão publicada 0.23.0-rc.1, a página do álbum pode consultar créditos e imagens de encarte por edição correspondente. O usuário escolhe o relançamento para evitar misturar dados de edições diferentes; a disponibilidade depende do cadastro comunitário.
- Na versão publicada 0.24.0-rc.1, o espectro de áudio é opcional e fica ligado apenas à sessão do Cobre. A permissão Android é pedida no momento da ativação; o app não grava nem envia áudio.
- Na versão publicada 0.25.0-rc.1, o atualizador verifica o espaço livre antes e durante o download e antes da instalação, explicando quando é necessário liberar armazenamento.
- O atualizador da edição direta agora encontra pré-lançamentos numerados (RC, beta e alpha) e compara versões estáveis acima da RC correspondente.
- A página do álbum busca capas em Apple Music e MusicBrainz/Cover Art Archive. A escolha é salva em espaço privado do Mobile, sem alterar os arquivos de música ou o Desktop.
- O player de vinil opcional coloca a capa no selo central e gira continuamente enquanto a faixa toca; também pode ser ativado no próprio player.
- Na versão publicada 0.28.0-rc.1, a navegação inferior tem três áreas e as listas de faixas usam menus contextuais. Busca e organização de listas rodam fora da tela principal; ajustes avançados de áudio começam recolhidos.
- Na versão publicada 0.29.0-rc.1, álbuns e playlists do Desktop podem ser baixados em lote para ouvir offline, com progresso, cancelamento e retomada sem repetir faixas concluídas.
- Na versão publicada 0.30.0-rc.1, Configurações mostra espaço e quantidade de faixas baixadas e permite remover cópias offline com segurança.
- Na versão publicada 0.31.0-rc.1, o catálogo do Desktop é mantido em banco privado para continuar visível durante quedas temporárias de conexão; ele é apagado quando a autorização é recusada.
- A versão publicada 0.32.0-rc.1 adiciona backup importável de aparência e áudio; a 0.33.0-rc.1 também preserva e-mail e endereços de conexão, removendo chaves antigas do endereço local.
- A versão publicada 0.34.0-rc.1 limpa chaves LAN legadas das URLs persistidas em favoritos, histórico e playlists antes do próximo backup do sistema.
- A versão publicada 0.35.0-rc.1 reassocia coleções remotas às faixas atuais do Desktop em segundo plano, sem gravar tokens.
- Faixas autorizadas do Desktop podem ser baixadas para ouvir offline. Em **Biblioteca → Computador → Faixas**, toque no ícone de download; elas aparecem em **Baixadas** e o mesmo controle as remove. Os arquivos ficam privados no app e há limite de 2 GB no total e 512 MB por faixa.
- Descoberta automática do Desktop na mesma rede local enquanto a tela Conexões estiver aberta; QR continua disponível.
- Status da conexão Desktop exibe tempo de resposta do catálogo e quantidade de faixas carregadas.
- Filtro entre biblioteca do celular, biblioteca do computador ou visão conjunta sem faixas repetidas; totais e estado Desktop aparecem na biblioteca.
- Player com volume sempre visível, metadados do álbum e ações por toque longo nos álbuns.
- Ícone Cobre incluído no APK em formatos legado e adaptativo.
- Medição do áudio recebido do Desktop (latência inicial e bytes por segundo) enviada ao painel Cobre Server, sem confundir catálogo com stream.
- Backup Android seletivo de playlists, favoritos, histórico, cores, endereço do Server, email, endereço do Desktop e URI da pasta escolhida; tokens não são incluídos, e o Android pode exigir conceder a permissão da pasta novamente após restaurar.
- O APK 0.12.0 usa a chave estável de distribuição armazenada nos segredos do GitHub Actions. A primeira instalação pode exigir uma migração se o app atual foi instalado com assinatura de depuração.
- O Mobile pede permissão ao Desktop através do Cobre ID, acessa biblioteca/capas/áudio protegidos e renova tokens curtos enquanto toca. A permissão é aprovada no Desktop e vale até 30 dias.
- Pareamento do Desktop por QR: o app identifica endereço e dispositivo, solicita acesso via Cobre ID e salva a conexão após a aprovação no computador. O QR expira em cinco minutos e não contém segredo; endereço manual permanece como alternativa.
- Após revogar a permissão ou sair da conta, o endereço antigo com chave LAN não pode reabrir o acesso em silêncio; a autorização Cobre ID será exigida novamente.
- Controles do Cobre ID podem pausar, trocar faixa, ajustar o volume e consultar a faixa em reprodução no Desktop.
- O player foi reorganizado com capa em destaque, origem da faixa, progresso e volume sempre visível; configurações de biblioteca, aparência e áudio continuam agrupadas em cartões por finalidade.
- O equalizador de cinco bandas altera a sessão de reprodução do Android; suas preferências ficam incluídas no backup do app.
- A aba Cobre ID separa estado da conta/dispositivos, autorização do Desktop e pareamento da TV; a tela também lê o estado atual do player Desktop para sincronizar os controles.
- A transmissão de áudio continua direta na rede local entre Desktop e celular; o Cobre Server controla acesso e não retransmite nem armazena arquivos de música.

A conexão LAN e a reprodução Desktop foram validadas pelo autor. As versões assinadas recentes são distribuídas pelas Releases e podem ser instaladas por cima quando assinadas pela mesma chave; cada APK ainda requer confirmação do Android.

**Assinatura e atualizações:** APKs de depuração antigos podem ter certificado diferente e não atualizar por cima. Depois de instalar uma versão de release assinada pela chave estável, atualizações com a mesma chave preservam os dados; o app também confere a assinatura antes de abrir o instalador Android.

## Conexão

O Mobile usa o [Cobre Server](https://github.com/bruncosta077-boop/Cobre-Server/releases/tag/v1.3.0) para login, dispositivos e presença. Para o acesso protegido, entre na mesma conta Cobre ID no Desktop e no Mobile e escolha **Encontrar na rede local** ou escaneie o QR em **Cobre ID**; nos dois casos o Desktop pede aprovação. A descoberta automática requer Cobre Desktop 3.13.0 ou posterior. O QR requer Desktop 3.10.0 ou posterior. Ambos os aparelhos precisam estar na mesma rede local.

O [Cobre TV](https://github.com/bruncosta077-boop/Cobre-TV) segue como protótipo separado para Android TV/Google TV: já lista a biblioteca autorizada, reproduz áudio direto do Desktop e envia presença/diagnóstico ao Server; ainda precisa de validação em TV física e de uma assinatura de distribuição.

O áudio da biblioteca do Desktop é entregue pelo próprio computador na rede local, com autorização curta renovável e requisições por partes para permitir busca na faixa. Essa conexão não passa pelo Cobre Server. Acesso pela internet e sincronização de playlists continuam pendentes; presença do Cobre ID não prova que o computador está alcançável. A integração protegida requer Desktop 3.9.0 e Server beta.9 ou posterior.

## Segurança da conexão

O refresh token do Cobre ID fica protegido pelo Android Keystore e não entra no backup Android. Para conexões HTTP, o app aceita apenas loopback ou endereço IPv4 privado; HTTPS usa a validação padrão de certificados do Android. As requisições de conta e catálogo não seguem redirecionamentos, para evitar encaminhar senhas, tokens ou a chave da biblioteca a outro host. URLs antigas de streaming com chave são removidas das configurações e coleções durante a migração do app. O tráfego HTTP local continua sem criptografia e deve ser usado somente em uma rede Wi-Fi confiável.

## Funções do Desktop ainda ausentes no Mobile

Estatísticas avançadas, edição de tags nos arquivos, crossfade, integração Last.fm e sincronização de playlists entre aparelhos ainda não estão implementados. Equalizador, graves reforçados, espacialização, letras, busca/seleção de capas, notas de álbum, cores dinâmicas, créditos/encarte por edição e visualizador de espectro opcional já existem no Mobile.

## Gerar APK de teste

O APK é o instalador padrão do Android. Baixe o arquivo em [Releases](https://github.com/bruncosta077-boop/Cobre-Mobile/releases), abra-o no celular e confirme a instalação. O Android pode pedir permissão para instalar apps baixados pelo navegador.

As versões de desenvolvimento são compiladas pelo GitHub Actions; uma tag numerada `mobile-v*` publica o APK direto e o AAB da variante Play. Sufixos `-rc`, `-beta` ou `-alpha` mantêm a release como pré-release; tags sem sufixo criam release estável. Use o workflow **Build APK** com `signed_candidate` para um APK assinado de teste sem publicar uma release.

Para gerar um pacote assinado para teste físico sem criar uma release pública, use o workflow **Build APK** em **Actions** e habilite **signed_candidate**. O APK e o AAB ficam como artefatos temporários daquela execução.

Para gerar uma compilação de teste manualmente, abra **Actions**, selecione **Build APK**, clique em **Run workflow** e baixe o artefato `cobre-mobile-debug-apk`.

O workflow também roda ao enviar alterações para `main`. O APK é de depuração e não está assinado para a Play Store.

## Compilar localmente

Requer JDK 17 e Gradle 8.9:

```sh
gradle assembleDebug
```

O projeto não declara uma licença de redistribuição. Consulte o autor antes de reutilizar ou redistribuir o código.

Atualização normal preserva os dados do app. O backup do Android pode restaurar playlists, favoritos, histórico e cores; por segurança, faça login no Cobre ID e reconecte o Desktop/pasta após migrar para outro aparelho. A restauração depende do backup do Android estar habilitado.
