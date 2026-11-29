# App com a aparência do Cobre Desktop — design

Data: 2026-11-29 · Branch: `codex/player-cobre` · Versão alvo: 0.49.0-rc.2 (junto com a barra de progresso, `2026-11-29-barra-progresso-design.md`)

## Intenção

A pessoa quer que o Cobre Mobile **pareça o Cobre Desktop**, otimizado para o celular, mudando **só design e aparência**, sem funcionalidades novas nem removidas. O foco é a **tela inicial** (Biblioteca) e as **Configurações**. Hoje o app usa os componentes padrão do Android (chips, cards e barra de navegação do Material) e parece genérico ao lado do Desktop e do player novo.

Mockup aprovado: `.superpowers/brainstorm/*/content/app-inicio-config.html`, com a opção **A** para Configurações. Mudança pedida pela pessoa: **álbuns quadrados, não discos**.

## Metas

1. **Base visual do app inteiro**, a partir dos tokens do Desktop (`CobreTokens.kt`, que já existe):
   - `MaterialTheme.typography` passa a usar `CobreDisplay` em todos os estilos, com títulos em peso 800 e espaçamento negativo;
   - os rótulos pequenos (`labelSmall`) usam `CobreMono`;
   - cores do esquema: fundo carvão `#121110`, superfície grafite `#181614`, `surfaceVariant` `#1D1A18`, contornos linha `#2A2623` e trilho `#3A3430`. A cor `primary` continua sendo a paleta escolhida pela pessoa.
   - As telas que não são redesenhadas (álbum, artista, coleção, fila, conta, diálogos) herdam isso sem mudar a estrutura.
2. **Componentes compartilhados** (novo `CobreUi.kt`):
   - `CobreBrandRing` (o anel aberto com três barras) e `CobrePageTitle` (30 sp, peso 800, −0,032 em);
   - `CobreSectionLabel` (mono maiúscula, 10 sp, cor "faint" `#6B635B`, espaçamento 0,14 em);
   - `CobrePill` (pílula de 32 dp com contagem em mono);
   - `CobreTabs` (abas sublinhadas em cobre);
   - `CobreCard` (fundo `#1D1A18`, borda de 1 dp na cor linha, raio de 14 dp);
   - `CobreActionRow` (quadro de ícone de 34 dp, título, descrição e seta, como o `.pact` do Desktop);
   - `CobreSwitchRow` (título, descrição e interruptor);
   - `CobreSegmented` (escolha entre opções em pílula).
3. **Cabeçalho** (`Header`): anel e "Cobre" à esquerda e as mesmas ações de hoje à direita (coleção, fila, atualizar). O título da página (Biblioteca, Buscar, Configurações...) fica grande, logo abaixo. A busca usa um campo em pílula no estilo do Desktop.
4. **Tela inicial** (`LibraryPage`):
   - as fontes (Tudo, Celular, Computador, Baixadas) viram `CobrePill`, com contagem em mono;
   - o cartão de status do computador vira uma linha discreta (ponto pátina ou cobre, texto e ação "Conexão"/"Conectar");
   - a mensagem de download vira um `CobreCard` fino com a barra de progresso;
   - as abas Álbuns, Artistas e Faixas viram `CobreTabs`, com o total de faixas em mono à direita;
   - **grade de álbuns:** 2 colunas, capa **quadrada** com raio de 14 dp, contorno de 1 dp, reflexo `sheen` e sombra. O álbum que está tocando ganha a moldura de cobre do Desktop (contorno externo de 1,5 dp a 3 dp de distância, na cor de destaque). Título em 600, centralizado; artista e ano em mono maiúscula, 10,5 sp;
   - **artistas:** avatar redondo com a inicial (como os artistas do Desktop), nome em 600 e contagem em mono;
   - **faixas:** número em mono, título e artista. A faixa tocando fica em pátina, com fundo pátina a 9 % e as barrinhas animadas no lugar do número. Duração em mono à direita. Download e menus de hoje continuam.
5. **Mini player:** barra flutuante (margem de 10 dp, raio de 18 dp, fundo `#1D1A18` com alfa 0,94, contorno linha e sombra), capa **redonda** de 44 dp com anel de cobre enquanto toca, título em 600, artista em pedra, play em disco de cobre de 40 dp com ícone `onAccentInk` e progresso de 2 dp na base. O toque abre o player, como hoje.
6. **Navegação inferior:** fundo carvão com borda superior na cor linha. O item ativo fica em creme, peso 600, com ícone na cor de destaque e um traço de cobre de 3 dp no topo (a versão "deitada" do traço lateral do Desktop). Sem a pílula de seleção do Material. Os três itens de hoje: Início, Buscar e Ajustes.
7. **Configurações por categorias** (opção A):
   - a tela inicial de Ajustes mostra o título "Configurações", uma frase de apoio e dois grupos de `CobreActionRow`:
     - **Geral:** Biblioteca (pasta e downloads offline), Aparência (paleta, vinil, cores da arte, barra de progresso), Som (volume, saídas, equalizador e efeitos);
     - **Conta e aparelhos:** Conexões (o cartão atual "Conexão", com o botão que abre a página de conta), Backup (exportar e importar), Aplicativo (versão, atualizações, notas e "Sobre");
   - no rodapé, o anel pequeno com "COBRE MOBILE <versão>" em mono e "Com contribuição de dilucas00", texto que já existe hoje;
   - **tocar numa categoria** abre a tela dela: voltar (seta e voltar do sistema), título da categoria e o mesmo conteúdo dos cartões atuais, reorganizado em `CobreCard`, `CobreSwitchRow` e botões com o visual Cobre. Todos os controles, textos e diálogos de hoje continuam;
   - na categoria Som, o bloco "Equalizador, graves e áudio espacial" deixa de ser recolhido, porque a categoria já é uma tela própria. Os controles continuam iguais.
8. **Botões e campos:**
   - primário: pílula na cor de destaque, texto `onAccentInk`;
   - secundário: pílula com contorno trilho;
   - campo de texto: contorno linha, foco na cor de destaque.
   - Aplicado por `CobreButtonDefaults`/`fieldColors()` nas telas redesenhadas e no tema.

## Fora do escopo

- Funcionalidade nova, ou remover ou mover funções entre telas. A única mudança de navegação é Configurações abrir por categorias, aprovada pela pessoa.
- Tema claro.
- Redesenho estrutural das telas de álbum, artista, coleção, fila e conta. Elas só herdam fontes e cores.

## Anti-metas

- Esconder ou perder alguma opção das Configurações atuais. Cada controle de hoje precisa existir em alguma categoria.
- Piorar o toque: áreas mínimas de 48 dp em linhas, pílulas e abas.
- Quebrar a paleta escolhida pela pessoa: o destaque continua vindo de `settings.accentPrimary`.

## Restrições

As do design do player continuam valendo: sem dependências novas, Compose BOM 2024.09, verificação pelo GitHub Actions e teste pelo atualizador do app depois da publicação com confirmação.

## Abordagens

| Abordagem | Escolha |
|---|---|
| **Componentes Cobre próprios em `CobreUi.kt` + tema Material ajustado (tipografia/cores), aplicados nas telas redesenhadas** | **Escolhida** (decisão minha; a pessoa delegou o "como") |
| Só trocar o tema do Material e manter os componentes padrão | Descartada: chips, cards e barra de navegação continuariam com cara de Android padrão |
| Biblioteca de UI de terceiros | Descartada: dependência nova e visual que não é o do Desktop |

Para as categorias de Configurações: **um estado interno em `SettingsPage`** (`category: SettingsCategory?`, com `rememberSaveable` + `BackHandler`), sem mexer na navegação do `MainActivity`. Assim todo o estado e os callbacks atuais continuam onde estão. Decisão minha.

## Decisões minhas (para a pessoa conferir)

- Artistas continuam com avatar redondo, porque o Desktop usa círculos para artistas e o pedido de quadrado era sobre álbuns.
- O mini player usa capa redonda, como a barra do Desktop. Se a pessoa preferir, vira quadrada como os álbuns.
- O equalizador deixa de ser recolhido dentro da categoria Som.

## Verificação

- CI verde, incluindo um teste JVM novo para a lista de categorias: as 6 categorias, na ordem e com os títulos acima.
- Publicação da 0.49.0-rc.2 com confirmação. Teste no aparelho: tela inicial nas três abas, as fontes da biblioteca, o mini player, a navegação inferior e cada categoria de Configurações (conferindo que cada controle de hoje está lá e funciona).
