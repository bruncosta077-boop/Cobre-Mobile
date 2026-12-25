# Cobre Mobile — roadmap de paridade com Desktop

## Feito na 0.83.0

| Área | O que mudou | Conferido em |
| --- | --- | --- |
| Carro | Android Auto com álbuns, artistas, playlists, baixadas e busca por voz. | Android 14 emulado, pelo mesmo caminho que o carro usa |
| Tela inicial | Widget com capa e controles. | Android 14 emulado |
| Retomada | Botão do fone e widget voltam à última fila com o app fechado. | Android 14 emulado |
| Playlists | M3U8, reordenar, renomear, tirar músicas, tocar em seguida. | Android 14 emulado |
| Reprodução | Temporizador e volume igual com medição própria. | Android 14 emulado e comparação com o FFmpeg |

**A validar em um celular e em um carro:** o painel do Android Auto, o widget na tela inicial de cada fabricante, fones Bluetooth e o temporizador com a tela apagada.

## Feito na 0.82.1

- Letras das tags, do Desktop e do LRCLIB, com preferência para a sincronizada.
- Memória das capas devolvida ao Android em segundo plano.
- Ordenação em português e nota e capa próprias para álbuns em outros alfabetos.
- **A validar em um celular:** letras de arquivos com tags, volta do segundo plano e reprodução com a tela apagada. Até aqui, só os testes automáticos passaram.

## Próximos pacotes

### Biblioteca do celular no Cobre

- Em **Conexões**, o Mobile ganha a opção **Compartilhar biblioteca** para selecionar as pastas disponíveis na rede local. A biblioteca compartilhada aparece como fonte no Desktop e pode ser usada para navegar por álbuns e tocar faixas.
- O Cobre Server reconhece os aparelhos capazes de compartilhar uma biblioteca, associa a autorização à Conta Cobre e permite revogar o acesso. O áudio segue diretamente do celular ao aparelho que toca.
- A primeira etapa usa Wi-Fi e um compartilhamento ativado no celular. A notificação indica que a biblioteca está disponível e permite encerrar a atividade. Validar reprodução com a tela apagada, impacto na bateria e o comportamento quando o Android encerra o serviço.
- Critério inicial de pronto: abrir um álbum que só existe no celular, reproduzir e avançar a posição no Desktop com a tela do Android apagada, e encerrar o acesso pelo celular. Depois, avaliar suporte à TV e acesso pela VPN. Na TV, validar com o computador desligado.

### Qualidade de transmissão por conexão

- Mobile e TV terão as opções **Original**, **Automático** e **Economia** em Conexões. O modo automático preserva a qualidade da fonte quando o aparelho e a rede comportam a faixa e usa uma versão mais leve quando necessário.
- O aparelho que compartilha a biblioteca prepara a versão adaptada. Começar no Desktop e retomar a faixa no mesmo ponto após falhas de rede. No Server, mostrar o perfil em uso e interrupções recentes.
- Critério de pronto: tocar uma faixa pesada numa conexão limitada, verificar a recuperação sem reiniciar a música e confirmar a qualidade da fonte na rede local quando o aparelho for compatível.

## Ideias para pacotes futuros

| Pacote | O que entrega | Teste de pronto |
| --- | --- | --- |
| Biblioteca unificada | Mostra uma vez cada edição que existe no celular e no computador. Prefere a cópia local ou já baixada e permite escolher a fonte pelo menu do álbum. Remasters, versões ao vivo e edições diferentes ficam separados. | Duplicar uma edição nos dois aparelhos, incluir um remaster e desconectar uma fonte. A edição em comum continua disponível pela outra cópia e o remaster mantém sua posição na biblioteca. |
| Playlists portáteis (Desktop e Mobile prontos; falta a TV) | Importar e exportar M3U8 no Desktop e no Mobile, preservando ordem e repetições. Na importação, mostrar faixas encontradas, ausentes ou ambíguas para revisão. Playlists recuperadas aparecem na TV pela Coleção Cobre ID quando forem compartilhadas. | Exportar uma playlist, mover a pasta das músicas e importá-la de novo. A ordem se mantém e correspondências ambíguas ficam disponíveis para revisão. |
| Perfis por saída de áudio | Lembrar os ajustes de cada DAC, fone Bluetooth e saída HDMI. Mostrar o perfil ativo no caminho do sinal e aplicar apenas os ajustes suportados pela saída. | Alternar entre DAC, Bluetooth e HDMI e conferir que cada um recupera seus próprios ajustes de áudio. |
| Cobre Replay da conta | Consolidar o histórico de Desktop, Mobile e TV e incluir reproduções offline quando o aparelho reconectar. Usar o mesmo identificador de sessão para evitar dupla contagem em transferências. | Começar uma faixa no PC, continuar na TV e sincronizar uma escuta offline do Mobile. O resumo conta uma vez a faixa transferida e inclui a escuta offline. |
| Prateleiras de álbuns | Organizar discos inteiros em coleções próprias, como Para ouvir, Ao vivo e Favoritos de jazz. Sincronizar a seleção e a ordem pela Conta Cobre. | Montar uma prateleira no Mobile e abri-la na TV e no Desktop com os mesmos álbuns na ordem escolhida. |
| Fila por álbum | Colocar vários discos na fila e mover ou remover cada álbum como bloco, preservando a ordem das faixas e dos discos duplos. | Enfileirar três álbuns, mover um deles e conferir que a faixa em reprodução continua no mesmo ponto e a próxima sequência segue a nova ordem. |

## Pacotes de maior impacto

| Pacote | O que entrega | Teste de pronto |
| --- | --- | --- |
| Caixa de entrada da biblioteca | No Desktop, monitorar uma pasta escolhida, identificar álbuns por edição e mostrar uma prévia de capas, tags e ordem de disco e faixa antes de adicionar à biblioteca. Deixar os casos ambíguos para revisão. | Colocar um álbum duplo com tags ruins na pasta, revisar a edição sugerida e confirmar que a ordem correta aparece no Desktop, no Mobile e na TV. |
| Cobre em várias salas | Agrupar aparelhos para tocar a mesma música de forma sincronizada, com volume por aparelho. Começar com dois aparelhos em Wi-Fi e compensar o atraso de cada saída. | Ouvir a mesma faixa em dois aparelhos, pausar, mudar de posição e medir se voltam a tocar juntos após uma oscilação da rede. |
| Biblioteca no NAS | Oferecer um serviço leve para indexar e compartilhar músicas de um armazenamento de rede como outra fonte autorizada. Desktop, Mobile e TV usam a mesma biblioteca do NAS quando o computador pessoal está desligado. | Desligar o computador pessoal, abrir um álbum e tocar a partir do NAS no Mobile e na TV com as permissões da Conta Cobre. |
| Verificar e normalizar a coleção | Fazer uma varredura opcional para encontrar faixas que o decodificador não consegue ler até o fim e calcular ReplayGain por faixa e álbum quando as tags faltarem. Guardar os resultados no Cobre. | Detectar um arquivo truncado e tocar dois álbuns com níveis diferentes, mantendo a dinâmica e as diferenças de volume entre faixas de cada disco. |
| Cobre no Android Auto (feito na 0.83.0; falta validar em um carro) | Expor álbuns baixados, playlists, recentes e controles essenciais no painel do carro. Começar pelo catálogo disponível offline. | No emulador do Android Auto, escolher um álbum baixado, iniciar a reprodução e trocar de faixa sem usar a tela do celular nem a rede. |

## Histórico de propostas

## 0.21.0 em desenvolvimento — controles de áudio

- Perfis Plano, Rock, Metal, Voz e Jazz para o equalizador de cinco bandas; ajustes manuais continuam disponíveis.
- Reforço de graves e espacialização vinculados à sessão ativa do Android, com controle de intensidade e indicação de compatibilidade.
- APK assinado e build das variantes aguardam validação do GitHub Actions; depois, conferir os efeitos em alto-falante, fones e Bluetooth no aparelho do autor.

## 0.20.0 em desenvolvimento — letras, capas e player

- Busca de letras sincronizadas e simples no LRCLIB, cache local e suporte a arquivos `.lrc`/`.txt` ao lado de faixas offline.
- Busca de capas com correspondência exata e escolha manual em Apple Music e MusicBrainz/Cover Art Archive; capas ficam no celular e não modificam a biblioteca do Desktop.
- Modo visual de vinil com giro enquanto toca e preferência persistente.
- Próxima etapa: validar compilação, leitura dos estados vazio/sem internet e comportamento do painel de letras e da capa escolhida.

## 0.19.0 — publicada como pré-release no GitHub

- Exclusão de conta Cobre ID com senha atual, remoção de sessões e permissões no Server e limpeza de tokens no Mobile.
- Downloads de faixas do Desktop para reprodução offline no armazenamento privado do Mobile. Limites atuais: 2 GB de biblioteca, 512 MB por faixa; só aceita o endpoint HTTP local versionado e o host configurado no app.
- Restauração local da fila, faixa atual, posição, aleatório e repetição; a retomada fica pausada até uma ação explícita do usuário.
- Transferência de uma faixa do Desktop do player Mobile para reprodução no computador, com confirmação explícita da substituição da fila. Primeiro fluxo de sessão compartilhada; transferência de fila completa e sincronização contínua continuam como passos separados.
- Build assinado, verificações de APK/AAB e publicação da pré-release concluídos no workflow 45086261665.
- Validação física pendente: transferência Mobile → Desktop, download interrompido/retomado, remoção do arquivo, falta de espaço, fila restaurada e exclusão da conta enquanto toca uma faixa remota.
- Próxima etapa de distribuição: página pública de privacidade e exclusão para a Play Console; configuração Play App Signing e ficha da loja. Requisitos condicionais incluem teste fechado de 12 pessoas por 14 dias para contas pessoais novas.

## Estado validado

**0.2.0 validado em aparelho pelo autor:** Cobre ID conectado, músicas lidas, reprodução normal e ícone instalado.

**0.3.0 incorporado em 0.4.0:** seletor de pasta, paletas de cor, tela de áudio/configurações.

**0.4.0 incorporado em 0.5.0:** favoritos, histórico recente e playlists locais persistidos em SQLite.

**0.5.0 incorporado em 0.6.0:** agrega a biblioteca LAN do Desktop e envia o áudio diretamente do computador para o Mobile.

**0.6.0 validado pelo autor:** conexão e reprodução da biblioteca Desktop funcionaram; a tela mostra também o tempo de resposta do catálogo.

**0.7.0 em código:** separa fontes local e Desktop, deduplica a visão conjunta, expõe o volume no player, adiciona ações de toque longo e refina a apresentação.

## Próximo passo

O foco do Mobile é paridade funcional com o Desktop, sem trabalho de Play Store nesta etapa:

1. Concluir a compilação assinada do 0.20.0 e validar no celular letras (sincronizadas, sem resultado e offline), busca/seleção de capa, rotação do vinil e preservação da reprodução existente.
2. Avançar metadados e organização da biblioteca: créditos/encartes, edição local de capa sem alterar os arquivos e sincronização clara entre fontes Celular e Computador.
3. Completar recursos de reprodução Android que têm efeito real: gapless e crossfade, com limites explícitos do que o sistema e o hardware permitem. O equalizador com perfis, o reforço de graves e a espacialização já controlam efeitos da sessão Android quando compatíveis.
4. Consolidar sincronização entre aparelhos: IDs estáveis, playlists/favoritos/histórico e transferência da sessão/fila, mantendo o áudio direto entre Desktop e Mobile.

Cada bloco deve compilar e manter as funções atuais antes de seguir para o próximo; distribuição para a loja permanece fora do escopo imediato.

## Streaming e sincronização: ordem técnica

O teste local vai usar o endpoint de acesso remoto existente no Desktop, com token e suporte a Range. Para atravessar redes diferentes/CGNAT, será preciso avaliar relay (por exemplo WebRTC) e HTTPS.

O 0.8.0 acrescenta observabilidade do trecho LAN (taxa recebida e latência inicial informadas pelo Mobile). Isso não implementa relay; o Cobre Server continua fora do caminho dos bytes de áudio.

Depois, registrar no Cobre Server a disponibilidade do Desktop e desenhar a sincronização de playlists, favoritos, histórico e preferências com IDs estáveis e regras de conflito. Presença de Cobre ID não equivale a streaming.

## Compatibilidade pendente do Desktop

| Recurso do Desktop | Mobile |
|---|---|
| Biblioteca, artistas, álbuns, faixas e reprodução | Base local 0.2 validada; fonte LAN Desktop implementada em 0.5, ainda sem confirmação no aparelho |
| Busca, fila, mini player e player completo | Na base 0.2 |
| Conta e dispositivos | Login/presença integrados; ainda sem relay de internet |
| Playlists, favoritos, histórico e estatísticas | Favoritos, histórico e playlists locais em 0.4; sincronização e estatísticas faltam |
| Letras, metadados e créditos de encarte | Ainda faltam |
| Equalizador, crossfade e DSP | Ainda faltam; saída Android precisa de medição |
| Biblioteca Desktop no celular e sincronização | Depende do transporte, backend e IDs estáveis |

## Segurança e plataforma

- Refresh token protegido pelo Android Keystore.
- HTTP aceito apenas para endereços locais privados; acesso pela internet requer HTTPS.
- A tela de áudio lista saídas que o Android anuncia e o volume do sistema. A troca da rota ativa fica sob controle do Android.
- O Cobre Server atual faz contas, sessões, dispositivos e presença; não transmite áudio nem mede velocidade do stream.
