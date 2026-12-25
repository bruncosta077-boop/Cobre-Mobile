# Cobre Mobile — status

Atualizado em 2026-12-25. A Release mais recente é a [0.83.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.83.0). Consulte CHANGELOG.md para as notas detalhadas.

## Estado atual

- O APK e o AAB assinados da 0.83.0 estão na Release.
- Artistas, álbuns e playlists são ordenados em pt-BR. A mudança passou nos testes do CI; não foi conferida em aparelho físico.
- A letra vem do arquivo ao lado da faixa, das tags, do Desktop ou do LRCLIB, com preferência para a sincronizada. Erros transitórios e HTTP 429 não ficam armazenados como “sem letra”.
- Em segundo plano, a memória das capas é devolvida ao Android. A mudança tem teste unitário; não foi medida em aparelho físico.
- O fluxo **Teste em emulador** instala o app em um Android 14 e exercita carro, retomada, temporizador, volume, widget, playlists e telas. Não substitui um celular e um carro de verdade.
- Conexões diferencia a disponibilidade local e VPN; a transferência de biblioteca para a TV usa Cobre ID.
- O áudio passa diretamente entre a fonte e o player; o Server coordena conta e autorização.
- O app verifica atualizações e apresenta as notas antes de solicitar ao Android a instalação do APK.

## Compatibilidade e validação

- O histórico de releases e o changelog definem quais versões são públicas; números mais antigos mencionados adiante neste arquivo são registros históricos, não a versão atual.
- A atualização por cima exige que o APK tenha a mesma assinatura da instalação presente.
- Testes físicos e emulados são descritos junto à alteração correspondente; não se presume validação em aparelho físico quando ela não está registrada.

## Próximas pendências registradas

- Validar em aparelho físico a reconexão/retomada com a tela apagada e redes que alternam entre Wi-Fi e VPN.
- Continuar a revisão de compatibilidade com Desktop, Server e TV, preservando o acesso com clientes de versões anteriores quando tecnicamente possível.
- Manter changelog, README, versão Gradle e tag da Release sincronizados a cada publicação.

## Histórico técnico

As entradas abaixo foram registradas durante o desenvolvimento. Para a versão publicada atual e a lista ordenada de alterações, use o CHANGELOG.

## 0.78.0 — Biblioteca do celular na TV

- A seleção de destino mostra computadores e TVs vinculados à mesma conta Cobre ID. O Mobile conserva a escolha após reiniciar e limita o acesso ao aparelho selecionado.

## 0.77.0 — Reconexão da biblioteca compartilhada

- O celular guarda a última pasta e o Desktop autorizado nesta conta. É preciso tocar em Compartilhar novamente para iniciar uma sessão.
- O compartilhamento ativo tenta recuperar o Wi-Fi por até dois minutos e conserva a identidade da sessão quando muda de endereço.
- A perda e a retomada do Wi-Fi foram testadas no Android emulado com a tela apagada. A validação em um celular físico continua pendente.
- O teste também confirmou a configuração após reiniciar o aplicativo e que Parar, durante a reconexão, impede a retomada do compartilhamento.

## 0.76.1 — Encerramento do compartilhamento

- O teste de ponta a ponta confirmou que Parar remove a fonte no Desktop imediatamente, depois de tocar e avançar em um WAV com a tela Android apagada.

## 0.76.0 — Biblioteca compartilhada pelo celular

- Compartilhamento manual por pasta e por computador autorizado na mesma conta Cobre ID. O celular mantém o serviço ativo com notificação e botão para parar.
- O catálogo é paginado e o áudio aceita leitura por intervalo. Atualizações do conteúdo entram ao reiniciar o compartilhamento.
- Emulador Android e Desktop de teste confirmaram a autorização, a negociação HTTPS e a retomada exata de um WAV com a tela Android apagada. A validação em um telefone físico permanece pendente.
- A TV e o acesso pela VPN ficam para outra etapa.

## 0.75.0 — Capas salvas na abertura

- Miniaturas privadas com gravação atômica em segundo plano e limites de espaço e quantidade. A grade salva lê as capas em disco enquanto a conexão do Desktop é restabelecida.
- O cache usa a versão da capa ou a data de modificação do arquivo. A biblioteca mantém a imagem original no player quando há uma versão maior disponível.
- Com os mesmos 504 álbuns e 1.771 faixas no emulador, as quatro primeiras capas apareceram em aproximadamente 5,2 s nas duas versões. As capas do Desktop de teste reapareceram com o catálogo indisponível. Uma nova revisão de capa foi buscada após restabelecer a conexão.

## 0.74.0 — Biblioteca salva na abertura

- Índice de álbuns local com gravação atômica, separado por pasta, permissão, conta e autorização do Desktop. O app verifica as fontes após exibir a grade salva.
- Abertura de álbuns e ações de reprodução usam apenas o catálogo atualizado.
- Com a mesma coleção de 504 álbuns e 1.771 faixas no emulador, a mediana de cinco aberturas a frio caiu de 7,17 s para 5,16 s depois que o índice foi criado.

## 0.73.0 — Abertura e navegação mais rápidas

- Catálogo inicial com menos etapas de processamento. A manutenção do cache offline e a preparação da fila restaurada ficam fora do carregamento da biblioteca. Uma sessão já em execução se reconecta imediatamente.
- A grade mantém as células visíveis ao abrir um álbum. A tela do último álbum pode ser reaberta sem ser montada de novo. Só a vista em uso é medida e exibida.
- Medianas no emulador com 504 álbuns e 1.771 faixas, cinco aberturas a frio e quinze idas e voltas por versão. Até o primeiro álbum aparecer, 7,09 s na 0.72.0 e 7,17 s na 0.73.0. Para abrir o álbum, 387 ms e 295 ms. Para voltar, 296 ms e 239 ms.

## 0.72.0 — Biblioteca e player mais fluidos

- Carregamento de capas com cache em memória limitado e filas separadas para arquivos do aparelho e capas do Desktop.
- Catálogo montado em segundo plano e reaproveitado entre telas. Cronômetro e salvamento da posição separados da atualização da fila.

## 0.71.1 — Estante de discos na horizontal

- Título, artista e ano ganham espaço reservado conforme a altura e o tamanho da fonte.

## 0.71.0 — Biblioteca e navegação na horizontal

- Interface adaptada à largura útil, com navegação lateral, grade de capas proporcionais e detalhes do álbum ao lado das faixas.

## 0.70.0 — Player em paisagem

- Layout de tela cheia específico para a horizontal, com arte e informações lado a lado e controles fixos. Letras sincronizadas aparecem ao lado da capa quando disponíveis.

## 0.69.0 — Backup portátil da coleção

- Restaura playlists, favoritos, recentes e seleções offline. Novos downloads usam a autorização do Desktop vinculada à mesma conta e biblioteca.

## 0.68.0 — Offline automático

- Álbuns e playlists do computador, inclusive inteligentes, e playlists da Coleção Cobre ID têm sincronização offline agendada no Wi-Fi. O áudio vai direto do Desktop ao celular.
- Playlists fixadas guardam a última lista de faixas para reprodução offline, dentro do limite de 2 GB de downloads. O Android controla a frequência em segundo plano.

## 0.67.0 — Playlists inteligentes

- Catálogo autorizado recebe as playlists do Desktop com os IDs de faixa ordenados. Elas aparecem na coleção de playlists do computador e podem ser reproduzidas ou baixadas.

## 0.66.0 — Cobre Jam

- Convites por QR ou código, busca por faixa, artista ou álbum e fila colaborativa da TV. A participação é temporária e usa um acesso próprio para a sala.

## 0.65.0 — Correções compartilhadas

- Em **Revisar biblioteca → Sincronizar**, habilite o envio de datas, numeração e capas vinculadas ao computador pareado.
- Alterações e restaurações seguintes são enviadas pelo mesmo Cobre ID. Requer Server 1.11.0 e Desktop 3.36.0.

## 0.64.0 — Revisão da biblioteca

- A revisão concentra anos, numeração, capas e possíveis cópias. Edições e discos múltiplos são avaliados sem juntar arquivos automaticamente.
- Lotes de até 20 álbuns mostram as correções antes de salvar. A última aplicação pode ser desfeita após reiniciar o app.

## 0.63.1 — Gestos no carrossel

- O carrossel acompanha arrastes longos, com aceleração nas bordas e desaceleração breve em deslizes rápidos.

## 0.63.0 — Discografia e transição do disco

- A biblioteca organiza cada artista do lançamento mais antigo ao mais recente. O botão de ordenação alterna entre artista e ano de lançamento.
- Datas faltantes são consultadas em segundo plano e guardadas no celular. A ordem cronológica usa apenas datas de tags ou confirmadas no MusicBrainz.
- No carrossel, a capa acompanha a abertura e a volta do álbum. O vinil se recolhe durante a abertura.

## 0.62.0 — Visuais dos álbuns

- Grades redonda e quadrada e carrossel por gesto na biblioteca.

## 0.61.0 — Fluidez e navegação

- Retorno à mesma posição na grade de álbuns e transição do mini player por gesto.
- Miniaturas com cache limitado e atualização visual do progresso isolada da tela.

## 0.60.0 — Conexão e reprodução

- Recuperação de áudio remoto preserva a faixa, a fila e a posição em falhas temporárias.
- O player indica a causa das falhas e oferece nova tentativa.

## 0.59.0 — Coleção Cobre ID

- Favoritos, playlists, retomada e histórico compartilhados com Server 1.9.0 e Desktop 3.32.0.
- Alterações da coleção ficam pendentes quando o Server está offline. Playlists marcadas para uso offline baixam faixas que ainda faltam enquanto o Mobile estiver aberto.

## 0.58.0 — atualização incremental

- Com Desktop 3.31.0, atualiza as faixas e playlists da conexão atual a partir das mudanças. Revisões incompatíveis voltam automaticamente ao catálogo completo.

## 0.57.0 — atualização mais leve da biblioteca

- Com o Desktop 3.30.0, uma atualização sem mudanças reaproveita as faixas e playlists da conexão atual sem baixar nem gravar novamente o catálogo.
- Versões anteriores do Desktop continuam usando o fluxo de catálogo completo.

## 0.56.0 — playlists do computador

- A seção **Minha coleção** exibe as playlists do Desktop conectado, com reprodução, fila e download de faixas. As listas locais continuam disponíveis na mesma tela.
- Requer Desktop 3.29.0. Com um Desktop anterior, a biblioteca e as playlists locais continuam disponíveis.

## 0.55.2 — senha da Conta Cobre

- A senha pode ser vista durante o preenchimento. O salvamento opcional usa o Android Keystore e fica fora dos backups.
- APK de distribuição direta: versionCode 70.

## 0.55.1 — aviso de atualização

- O APK direto avisa uma vez por versão e mantém a consulta manual em Ajustes. O aviso aguarda o fechamento das notas da versão recém-instalada.
- APK de distribuição direta: versionCode 69.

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

## 0.51.1

- Ícone do computador integrado ao cabeçalho e ação de metadados alinhada ao menu da capa.

## 0.51.0

- O serviço de reprodução recebe comandos de transporte do Connect e confirma o resultado ao Server. A troca de faixa respeita a fila, a repetição e o modo aleatório do player.

## 0.50.1

- Controle do Desktop pelo player e pela biblioteca quando o celular está sem fila. A leitura do estado pausa quando o aplicativo sai do primeiro plano.
- Correção de metadados no menu de pressão longa da capa, na grade e na página do álbum.

## 0.50.0

- A branch principal foi alinhada à 0.49.0-rc.8 antes desta atualização.
- Identidade persistente no Desktop a partir da 3.22.0. O Mobile usa o ID da faixa em conjunto com o ID do computador pareado.
- Preparação DSD com progresso e cancelamento, retomada de streaming e downloads e controle do computador pelo player.
- Correção de metadados por edição do MusicBrainz com prévia, associação manual, restauração e ordenação opcional da fila. As correções ficam na biblioteca do Mobile e os arquivos originais são preservados.

## 0.46.0-rc.1 publicado — 28/11/2026

- Recuperação de armazenamento offline: na inicialização, remove segmentos de downloads abandonados e cópias de áudio órfãs, restrita a nomes e pasta privada controlados pelo app.
- Pacote 48 / versionCode 48. Testes, builds assinados, verificação das assinaturas APK/AAB e publicação passaram no [workflow 46157219828](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/46157219828).
- APK, AAB e checksums na [release mobile-v0.46.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.46.0-rc.1).

## 0.45.0-rc.1 publicado — 28/11/2026

- Refinamento visual focado no player: layout mais limpo, controles por ícones, letras no rodapé, espectro sob demanda e barras de progresso/volume mais discretas.
- Testes, build assinado, verificação de assinatura APK/AAB e publicação passaram no [workflow 46156248995](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/46156248995).
- APK, AAB e checksums estão na [release mobile-v0.45.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.45.0-rc.1).

## 0.44.0-rc.1 publicado — 28/11/2026

- Inclui o patch enviado pelo usuário: espectro sem microfone, reorganização da interface, redução do APK e testes unitários.
- Exibe a conta salva após falha temporária de conexão, preserva o token de renovação criptografado e mostra formato/qualidade disponível no player.
- Botão Voltar agora percorre as telas anteriores do app em vez de encerrar a tela atual.
- Mantida a correção posterior do 0.43: operações do armazenamento offline executadas em sequência assíncrona.
- Build, testes unitários, APK/AAB assinados, verificações de assinatura e publicação passaram no [workflow 46151295181](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/46151295181).
- APK e AAB com checksums disponíveis na [release mobile-v0.44.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.44.0-rc.1).

## 0.43.0-rc.1 incorporado ao 0.44.0-rc.1

- Operações de leitura, download, remoção e limpeza offline serializadas sem trabalho síncrono na interface.

## 0.42.0-rc.1 publicado — 23/11/2026

- Caminhos de áudio offline validados contra a pasta privada e o padrão de nome gerado; referências inválidas não podem expor nem apagar arquivos externos.
- Pacote 44 / versionCode 44. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45279480824](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45279480824). Caminhos malformados ainda não testados em aparelho.
- APK e AAB disponíveis na [release mobile-v0.42.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.42.0-rc.1).

## 0.41.0-rc.1 publicado — 23/11/2026

- Escritas nas coleções serializadas e comparação de URLs alinhada à URL salva.
- Pacote 43 / versionCode 43. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45278169561](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45278169561). Interação simultânea e migração ainda não validadas em aparelho.
- APK e AAB disponíveis na [release mobile-v0.41.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.41.0-rc.1).

## 0.40.0-rc.1 publicado — 23/11/2026

- Playlists lidas em uma consulta SQL agrupada; novas ordenações indexadas via migração do banco v4.
- Dados locais existentes preservados. Pacote 42 / versionCode 42. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45276795425](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45276795425). Migração ainda não exercitada em aparelho.
- APK e AAB disponíveis na [release mobile-v0.40.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.40.0-rc.1).

## 0.39.0-rc.1 publicado — 23/11/2026

- Atualização encontrada e notas persistem entre aberturas do app; consulta automática ao iniciar e a cada hora enquanto aberto.
- Janela de consulta reduzida de seis para uma hora.
- Pacote 41 / versionCode 41. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45275413913](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45275413913). Instalação em aparelho ainda não validada nesta rodada.
- APK e AAB disponíveis na [release mobile-v0.39.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.39.0-rc.1).

## 0.38.0-rc.1 publicado — 23/11/2026

- Inicialização de favoritos, histórico, playlists e avaliações no banco movida para I/O.
- Operações de salvar/alterar/excluir coleções e atualizar histórico também estão fora da thread da interface.
- Pacote 40 / versionCode 40. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45273969194](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45273969194). Instalação em aparelho ainda não validada nesta rodada.
- APK e AAB disponíveis na [release mobile-v0.38.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.38.0-rc.1).

## 0.37.0-rc.1 publicado — 23/11/2026

- Escrita e atualização do histórico de reprodução movidas para I/O ao trocar de faixa.
- Pacote 39 / versionCode 39. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45272086863](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45272086863). Instalação em aparelho ainda não validada nesta rodada.
- APK e AAB disponíveis na [release mobile-v0.37.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.37.0-rc.1).

## 0.36.0-rc.1 publicado — 23/11/2026

- Banco e verificação dos arquivos offline são carregados em I/O, sem trabalho síncrono pesado na interface na abertura.
- Resumo de espaço, consulta de faixa baixada e remoção de cópia também ficam em segundo plano.
- Pacote 38 / versionCode 38. Build, assinatura estável APK/AAB, publicação e checksums passaram no [workflow 45270069446](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45270069446). Instalação e uso em aparelho ainda não testados.
- APK e AAB disponíveis na [release mobile-v0.36.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.36.0-rc.1).

## 0.35.0-rc.1 publicado — 23/11/2026

- Ao carregar catálogo local/remoto, favoritos, histórico e playlists são reassociados às faixas disponíveis do Desktop por identidade de metadados, atualizando URL de streaming sem chave.
- Remapeamento ocorre em I/O; referências que ainda não encontram correspondência são mantidas.
- Versão de pacote 37 / 0.35.0-rc.1. CI compilou, validou assinaturas e publicou APK/AAB com checksums SHA-256.

## 0.34.0-rc.1 publicado — 23/11/2026

- Migração do banco de coleções sanitiza URLs legadas com chave; novas gravações de favoritos, histórico e playlists persistem URLs sem query/fragmento.
- Endereço salvo do Desktop também é normalizado. Se havia chave antiga, o Mobile solicita pareamento seguro pelo Cobre ID.
- Versão de pacote 36 / 0.34.0-rc.1. CI compilou, validou assinaturas e publicou APK/AAB com checksums SHA-256.

## 0.33.0-rc.1 publicado — 23/11/2026

- Backup restaura também e-mail, Cobre Server e endereço local do Desktop; qualquer chave antiga na URL é descartada.
- Backups 0.32 continuam aceitos. Senhas, tokens, autorizações e permissões SAF não são exportados; trocar e-mail/servidor encerra a sessão anterior para evitar misturar contas.
- Versão de pacote 35 / 0.33.0-rc.1. CI compilou, validou assinaturas e publicou APK/AAB com checksums SHA-256.

## 0.32.0-rc.1 publicado — 23/11/2026

- Configurações exportáveis/importáveis: paleta, vinil, cores dinâmicas, equalizador, ReplayGain, reforço de graves e áudio espacial.
- Backup versionado e validado; credenciais, concessões, endereços, permissões da pasta e áudio offline ficam fora do arquivo.
- Versão de pacote 34 / 0.32.0-rc.1. CI compilou, validou as assinaturas e publicou APK/AAB com checksums SHA-256.

## 0.31.0-rc.1 publicado

- Catálogo remoto salvo em banco privado do Mobile como metadados, vinculado ao endereço do Desktop e ao ID da concessão, sem salvar tokens ou arquivos de áudio.
- Em indisponibilidade de rede, o Mobile preserva o catálogo em tela; autorização recusada (401/403) limpa o cache vinculado.
- Versão de pacote 33 / 0.31.0-rc.1. Build, assinatura estável e publicação [45258493140](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45258493140) passaram. APK/AAB e checksums estão na [release](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.31.0-rc.1).

## 0.30.0-rc.1 publicado

- Ajustes agora mostram o espaço usado pelos downloads offline e permitem limpar as cópias com confirmação, sem tocar na biblioteca do Desktop.
- Arquivos temporários interrompidos também são limpos; faixas offline removidas da fila e a faixa atual é pausada antes da exclusão.
- Versão de pacote 32 / 0.30.0-rc.1. Build, assinatura estável e publicação [45256146633](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45256146633) passaram. APK/AAB e checksums estão na [release](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.30.0-rc.1).

## 0.29.0-rc.1 publicado

- Implementados downloads offline em lote para álbuns e playlists do Desktop, com fila sequencial, progresso, cancelamento e retomada que preserva arquivos já concluídos.
- Ações de playlist ficaram agrupadas no menu contextual; os controles visíveis foram reduzidos.
- Versão de pacote 31 / 0.29.0-rc.1. Build, assinatura estável e publicação [45254471818](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45254471818) passaram. APK/AAB e checksums estão na [release](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.29.0-rc.1).

## 0.28.0-rc.1 publicado

- Navegação inferior em três áreas, ações de faixa em menus contextuais, mini player simplificado e controles avançados de áudio recolhidos por padrão.
- Busca, filtragem e agrupamento de biblioteca calculados fora da thread visual; removidas buscas repetidas de posição nas listas.
- Build [45250835205](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45250835205) e publicação assinada [45251861919](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45251861919) passaram. APK conferido localmente: SHA-256, assinatura estável, pacote `app.cobre.mobile`, versionCode 30, minSdk 29 e targetSdk 36 corretos.
- Release disponível em [mobile-v0.28.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.28.0-rc.1). A fluidez em diferentes aparelhos ainda precisa de validação prática.

## 0.27.0-rc.1 publicado

- Menu de ações do player substitui a ação duplicada de fila por favoritos, playlists, capas, encarte/créditos, letras, modo vinil e compartilhamento local.
- Normalização ReplayGain opcional lê metadados reconhecidos e limita o pico; build e assinatura passaram. Falta teste auditivo do autor com faixas que tenham tags ReplayGain.
- Capas usam cache de memória, decodificação reduzida e limites de espera mais curtos para reduzir travamentos ao navegar.
- Não anuncia suporte novo a DSD/MQA/APE/WMA/WavPack: codecs dedicados ainda não foram adicionados.
- Build de prévia [45217722021](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45217722021) passou; APK verificado: pacote `app.cobre.mobile`, versionCode 29, versionName 0.27.0-rc.1 e assinatura estável correta.
- Release disponível em [mobile-v0.27.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.27.0-rc.1).

## 0.26.0-rc.1 publicado

- Correção do giro contínuo do vinil, opção de trocar capa dentro do player e rótulos mais claros para aleatório/repetição.
- O workflow [45207850024](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45207850024) compilou, assinou e publicou APK/AAB. APK conferido localmente: SHA-256, certificado estável, pacote, versionCode 28, minSdk 29 e targetSdk 36 corretos.
- Release disponível em [mobile-v0.26.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.26.0-rc.1). Falta teste no celular e confirmação de que o vinil segue girando ao completar várias voltas.

## 0.25.0-rc.1 publicado

- O atualizador verifica o espaço livre antes e durante o download e antes de instalar, mostra quanto precisa ser liberado e limpa APKs e arquivos temporários antigos do atualizador.
- O workflow [45103243315](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45103243315) compilou, assinou e publicou APK/AAB. O APK foi conferido localmente: checksum, certificado, pacote `app.cobre.mobile`, versionCode 27, minSdk 29 e targetSdk 36 corretos.
- Release disponível em [mobile-v0.25.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.25.0-rc.1). Falta o usuário confirmar atualização/instalação no telefone com espaço livre.

## 0.24.0-rc.1 publicado

- Implementado visualizador de espectro opcional ligado à sessão Media3 do Cobre; sem captura de microfone ambiente, gravação ou envio de dados.
- `RECORD_AUDIO` só é solicitado depois de tocar em Ativar e confirmar a explicação. A disponibilidade depende do efeito Visualizer do Android e da rota de áudio.
- Corrigido o atualizador da variante direta: agora reconhece e compara corretamente tags de pré-lançamento, mantendo versões estáveis acima da RC equivalente.
- APK e AAB publicados em [mobile-v0.24.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.24.0-rc.1). Workflow 45102192262 passou; APK verificado localmente (SHA-256, assinatura, pacote, versionCode 26, minSdk 29 e targetSdk 36). Falta validação física do espectro e do atualizador.

## 0.23.0-rc.1 publicado

- Adicionada consulta de edições exatas e créditos por faixa, com seleção explícita de edição e imagens de encarte/contracapa quando a comunidade cadastrou material.
- Consultas respeitam intervalo compartilhado para MusicBrainz; imagens têm limite de download e decodificação. APK e AAB assinados publicados em [mobile-v0.23.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.23.0-rc.1); falta validação do autor em celular.

## 0.22.0-rc.1 publicado

- APK e AAB com assinatura estável disponíveis em [mobile-v0.22.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.22.0-rc.1). Workflow [45099666262](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45099666262) compilou, assinou e publicou; checksum e assinatura do APK foram conferidos localmente.
- Inclui capa escolhida/restaurada no Mobile, notas de álbum persistentes e cores dinâmicas opcionais no player. Migração SQLite da versão 1 para 2 é aditiva e conserva favoritos, histórico e playlists.
- Falta teste físico do autor, especialmente escolha de imagem de diferentes provedores, migração de banco existente e troca de cor com faixa local/stream.

## 0.21.0-rc.1 publicado

- APK direto e AAB assinados disponíveis em [mobile-v0.21.0-rc.1](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.21.0-rc.1). A compilação e a assinatura do pacote passaram no workflow de publicação.
- Perfis e efeitos de áudio foram incorporados junto com letras, busca de capas e player de vinil; funcionamento de equalização/efeitos depende do aparelho e da saída e ainda precisa de confirmação física.

## Pré-release GitHub 0.19.0 — Google Play ainda pendente

- O player permite enviar ao Desktop a faixa atual da biblioteca autorizada. A ação confere host e porta pareados, confirma que a fila do computador será substituída e pausa o áudio do celular só depois que o Desktop aceita o comando. A compilação passou no [workflow 45066267659](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45066267659); ainda precisa ser validado com um Desktop ativo em aparelho.
- A tela Cobre ID inclui exclusão com confirmação de senha. Após sucesso, tokens e autorização do serviço de reprodução são removidos e a faixa remota é pausada; API do Server 1.3.0 está publicada.
- Implementado nesta branch o download offline de faixas do Desktop, com limite de armazenamento, barra de progresso, catálogo “Baixadas” e remoção. O build compila; falta teste em celular.
- A fila, a faixa atual, posição, aleatório e repetição são salvos localmente; ao iniciar o app a fila restaura pausada para evitar reprodução inesperada. O build compila; falta teste em aparelho.
- O workflow de release terminou com sucesso: [45086261665](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45086261665) compilou e verificou o APK direto e o AAB Play assinados, com checksums.
- API 36 e variante Play dedicados: sem permissão nem código de auto-instalação de APK; atualizações ficam a cargo da Play Store.
- A edição `direct` gera APK; a variante `play` gera AAB sem auto-atualizador de APK. O CI assina ambos com a chave atual de distribuição; a Play Console ainda precisa concluir Play App Signing.
- A tag `mobile-v0.19.0` está publicada como pré-release no GitHub; ainda não houve envio à Play Store. Faltam teste físico das funções novas, política de privacidade pública, página web externa de exclusão, configuração Play Console e ficha da loja. Ver [itens detalhados](docs/PUBLICACAO-GOOGLE-PLAY.md).

## Versão publicada 0.18.0 — renovação serializada da sessão

- A tela e o serviço de reprodução agora compartilham uma trava de processo ao rotacionar o refresh token Cobre ID.
- Build debug/release e lint debug/release passaram localmente. O GitHub Actions assinou e publicou o APK e o checksum em [Cobre Mobile 0.18.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.18.0) ([workflow](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/45052837954)).

## Versão publicada 0.17.0 — recuperação da concessão do Desktop

- O app renova a concessão antes de buscar o catálogo e repete a leitura uma vez se receber 401, sem voltar a exigir QR quando o consentimento ainda existe.
- Controles remotos também renovam e repetem uma vez em 401. Build debug/release e lint local passaram; há 24 avisos não bloqueantes no relatório. O GitHub Actions assinou, verificou e publicou o APK 0.17.0 e seu checksum.

## Versão publicada 0.16.0 — idade das medições de áudio

- A presença Cobre ID inclui a idade da amostra de áudio, sem enviar metadados da faixa.
- Compilação debug/release e lint debug/release passaram localmente; o GitHub Actions assinou, verificou e publicou o APK e seu checksum. É uma pré-release instalável por cima da 0.15.0.

## Versão 0.15.0 — descoberta local do Desktop

- Adicionada busca mDNS na tela Conexões; achados ainda exigem autorização Cobre ID aprovada no Desktop.
- QR continua disponível e o token não faz parte do anúncio de rede.
- APK assinado com checksum publicado em [Cobre Mobile 0.15.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.15.0). Build, validação de assinatura e publicação passaram no [GitHub Actions](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44946606790).
- `:app:assembleDebug`, `:app:lintDebug`, `:app:assembleRelease` e `:app:lintVitalRelease` passaram localmente. O APK local era unsigned; a release oficial foi assinada no CI.
- A descoberta ainda precisa ser validada em celular físico e em diferentes redes/roteadores.

## Versão 0.14.0 — refinamento da biblioteca

- Filtros de origem mostram ícones e totais de faixas para Celular, Computador e Tudo.
- A tela deixa visíveis a remoção de duplicatas na visão Tudo e a presença/ausência da biblioteca do Desktop.
- Atalho direto para Conexões quando o computador precisa ser pareado ou conferido.
- Mantidos o pareamento Cobre ID/QR e o fluxo atual de reprodução.
- `assembleRelease` e `lintVitalRelease` passaram localmente. GitHub Actions compilou, verificou a assinatura e publicou o APK em [Cobre Mobile 0.14.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.14.0); falta validação desta versão no aparelho pelo autor.

## Versão 0.13.1 — diagnóstico de conexão

- Mensagens de timeout, conexão recusada e endereço inválido foram convertidas em instruções de rede e disponibilidade do Server.

## Versão 0.13.0 — conexão simplificada e biblioteca Desktop

- Uma conexão única por Cobre ID + QR; endereço e concessão salvos automaticamente após a aprovação no Desktop.
- Tela Conexões reúne conta, estado do Desktop, QR, dispositivos e controles. Configurações apontam para esse mesmo fluxo.
- Erros HTTP 401/403/503 agora orientam para corrigir autorização, permissão ou disponibilidade do Server.
- Cabeçalho e organização das configurações ajustados à identidade cobre do Desktop; detalhes avançados de saída de áudio ficam recolhidos.
- Atualizador verifica versões ao abrir, permite busca manual, baixa APK de release, confere hash (quando a API do GitHub o informa), pacote, versão e certificado antes de entregar a instalação ao Android.
- O Android solicita permissão para instalar apps desta origem e confirmação final; as notas ficam guardadas e aparecem após a primeira abertura da nova versão.
- APK assinado publicado em [Cobre Mobile 0.13.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.13.0), com checksum SHA-256.
- O workflow [44924814319](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44924814319) concluiu o build e confirmou assinatura do APK via apksigner. A compilação local passou; a análise lintVital ficou a cargo do workflow.
- Requer Cobre Desktop 3.12.0 para receber códigos de erro detalhados.

## Versão 0.12.0 — pré-release assinada publicada

- APK disponível em [Cobre Mobile 0.12.0](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.12.0): `Cobre-Mobile-0.12.0.apk`.
- GitHub Actions compilou o APK de release, confirmou a assinatura com `apksigner verify` e publicou o arquivo no [run 44796230905](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44796230905).
- Chave estável de distribuição configurada nos segredos do repositório. Cópia local protegida pelo Windows em `C:\Users\Bruno\Documents\Cobre-Mobile-Signing`; manter essa chave é necessário para assinar futuras atualizações.
- APKs antigos de debug podem exigir migração única: exportar o backup do app, desinstalar a instalação incompatível e instalar este APK. Depois da migração, versões com a mesma chave atualizam por cima.
- Continua pré-release: falta validação física desta build 0.12.0 no aparelho, incluindo QR, aprovação Desktop, stream prolongado, controles e restauração do backup.

- Solicitação e aprovação de acesso do Mobile no Desktop via Cobre ID; consentimento duradouro e tokens de mídia curtos renovados automaticamente.
- Catálogo, capas, áudio HTTP Range e comandos remotos usam rotas protegidas do Desktop. Server autoriza, mídia flui diretamente na rede local.
- Player reorganizado com capa em destaque, origem, progresso, controles e volume visível; configurações de música do computador, aparência e saída de áudio ficam em grupos identificados.
- Equalizador Android de cinco bandas implementado e preferências adicionadas ao backup seletivo.
- Revogação do acesso Cobre ID permanece efetiva no Mobile e não reabre automaticamente o modo legado com chave LAN.
- Conta, lista de dispositivos, acesso Desktop e pareamento TV estão separados em blocos; o Mobile busca e exibe faixa/estado real dos controles do Desktop.
- QR de pareamento do Desktop implementado: scanner sem permissão de câmera, validade de cinco minutos, nenhuma credencial no QR, solicitação de acesso Cobre ID e gravação do endereço após aprovação. Endereço manual continua disponível.
- O QR requer Cobre Desktop 3.10.0; o acesso protegido sem QR continua compatível com Desktop 3.9.0 ou posterior.

## Versão 0.9.0 — pré-release publicada

- GitHub Actions compilou e publicou o APK `Cobre-Mobile-0.9.0.apk` em [Releases](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/tag/mobile-v0.9.0).
- Backup seletivo inicial habilitado para banco local e cores.
- Certificados debug 0.8.0 e 0.9.0 foram comparados e são diferentes. Não é possível instalar 0.9.0 por cima da 0.8.0; não desinstalar se houver dados locais a preservar.
- A chave estável de distribuição continua sem configurar; APK debug não deve ser tratado como canal de atualização estável.

## Versão 0.11.0 — não publicada; alterações incorporadas à 0.12.0

- Backup do Android foi ampliado para endereço do Cobre Server, email, pasta e Desktop; o refresh token fica em arquivo separado protegido por Keystore e fora do backup.
- Migração de token antigo entre preferências é feita ao abrir o app sem limpar sessão.
- Build debug passou no GitHub Actions [44746930132](https://github.com/bruncosta077-boop/Cobre-Mobile/actions/runs/44746930132); restauração ainda não foi validada em aparelho. Pode exigir novo login e nova autorização SAF da pasta.
- A assinatura estável de distribuição e a migração segura de APKs debug continuam pendentes.

## Versão 0.2.0 — validada pelo autor

No aparelho, o autor confirmou login Cobre ID, leitura das músicas, reprodução normal e ícone do app.

## Versão 0.3.0 — incorporada à 0.4.0

- Filtro da biblioteca por pasta escolhida no seletor de documentos do Android.
- Paletas de destaque correspondentes às opções do Desktop.
- Aba Configurações, volume de música do Android e informações detalhadas das saídas de áudio disponíveis.
- Ajuste da interface e da navegação para aproximar o app da identidade visual Desktop.

## Versão 0.4.0 — incorporada à 0.5.0

- Favoritos, histórico recente e playlists locais persistidos em SQLite.
- Criar playlist a partir da fila; reproduzir playlists e administrar favoritos na aba Coleção.

## Versão 0.5.0 — incorporada à 0.6.0

- Biblioteca local combinada com o catálogo do Cobre Desktop.
- Reprodução das faixas do computador usando o endpoint LAN já existente no Desktop e suporte a HTTP Range do Media3.
- A conexão usa o endereço e a chave mostrados em **Acesso remoto** no Desktop; exige a mesma rede local e não passa pelo Cobre Server.
- Biblioteca LAN e áudio direto do Desktop.

## Versão 0.6.0 — conexão validada pelo autor

- O autor confirmou que a conexão com a biblioteca do Desktop funcionou bem.
- A tela informa quantidade de faixas e tempo de resposta do catálogo; isso não mede a taxa contínua do áudio.

## Versão 0.7.0 — em validação

- Alternância entre celular, computador e biblioteca conjunta; elimina faixas duplicadas na visão conjunta.
- Player reorganizado com volume visível e informações de álbum, ano, origem e faixa.
- Toque longo em álbum abre ações rápidas; paletas ajustadas para tons mais suaves.

## Versão 0.8.0 — em desenvolvimento

- Media3 mede latência até o primeiro bloco e taxa recebida durante streams HTTP do Desktop; arquivos locais não entram na medição.
- Medidas recentes são enviadas no heartbeat Cobre ID e exibidas no diagnóstico do Cobre Server.
- O pipeline de APK publica um arquivo instalável direto em Releases nas tags `mobile-v*`; a build de desenvolvimento ainda aguarda validação no telefone.
- A leitura expira após dois minutos sem atividade. Não representa a rede até o Server e não habilita transmissão pela internet.
- Próxima validação: tocar uma faixa do Desktop por mais de 5 segundos, conferir a taxa no painel Server e testar pausa, retomada, busca e próxima faixa.

### Próxima validação
1. Gerar e instalar o APK 0.8.0 pelo GitHub Actions.
2. Conferir no aparelho as fontes separadas e a visão conjunta, as ações por toque longo, volume, aparência do player e paletas.
3. Favoritos e playlists permanecem armazenados localmente; sincronizá-los com o servidor é etapa posterior.

## Funções do Desktop que ainda faltam

Estatísticas, letras, correção de metadados, créditos de encarte, equalizador, DSP, crossfade, sincronização de playlists/bibliotecas e acesso do Desktop pela internet.

## Limites da integração atual

Cobre ID autentica e envia presença, mas não anuncia o endpoint LAN do Desktop. O áudio atual usa o servidor HTTP local do Desktop; ambos os aparelhos precisam estar na mesma rede. O Cobre Server ainda não faz relay de áudio nem sincroniza dados.

## Versão 0.9.0 — backup seletivo

- Backup Android inclui o banco local e cores, sem salvar token Cobre ID, chave/endereço LAN do Desktop ou permissão de pasta.
- Migração das configurações antigas ao abrir a nova versão.
- Precisa validar instalação por cima da versão existente e restauração do backup num aparelho real.

## Anotado para a próxima evolução

- Perfil editável no Mobile: exibir a conta Cobre ID com mais contexto e definir um nome de perfil/aparelho. A edição sincronizada entre Desktop, Mobile e TV depende de uma API de perfil no Cobre ID; não simular como se já estivesse sincronizada.
