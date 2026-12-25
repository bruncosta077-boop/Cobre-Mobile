<div align="center">

  <img src="assets/branding/cobre-logo.png" alt="Logo do Cobre" width="128">

  <h1>Cobre Mobile</h1>
  <p>Player Android do ecossistema Cobre</p>
  <p><strong>Versão do código: 0.83.0</strong></p>
</div>

Desenvolvimento principal: Bruno C S Moraes · Contribuição ao projeto: [@dilucas00](https://github.com/dilucas00).

## Download e notas

- [Baixar a release mais recente](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/latest) (APK e, quando disponível, AAB).
- [Histórico completo de versões](CHANGELOG.md).
- [Estado e pendências do Mobile](STATUS.md) · [Roadmap](ROADMAP.md).

O Mobile reproduz bibliotecas do celular e do Desktop, mantém fila e favoritos, oferece cache e reprodução offline, letras, modo vinil e conexão com Desktop, Server e TV.

Requer Android 10 ou posterior.

## O que mudou na 0.83.0

- **Android Auto:** álbuns, artistas, playlists e busca por voz no painel do carro.
- **Widget:** capa, faixa e controles na tela inicial. O botão do fone retoma a última fila com o app fechado.
- **Playlists:** importar e exportar em M3U8, abrir, reordenar, renomear e tirar músicas.
- **Tocar em seguida** e **Adicionar à playlist** em faixas, álbuns e playlists.
- **Temporizador para dormir**, com o volume baixando aos poucos.
- **Volume igual entre as músicas**, mesmo quando o arquivo não traz a marca de volume.

### Ligar no Android Auto

O Android Auto só mostra apps de fora da Play Store depois de uma liberação, feita uma vez:

1. Abra as configurações do **Android Auto** no celular e toque dez vezes em **Versão**.
2. No menu do canto, abra **Configurações do desenvolvedor**.
3. Ligue **Fontes desconhecidas** e reconecte o celular ao carro.

## O que mudou na 0.82.1

- **Letras:** aparecem as das tags do arquivo e, para músicas do computador, a mesma do Desktop 3.45.0. A busca prefere a sincronizada.
- **Memória:** fora da tela, as capas são liberadas para o Android sem parar a música.
- **Ordem em português:** nomes com acento ficam no lugar certo.
- **Outros alfabetos:** álbuns em japonês, russo ou árabe têm nota e capa próprias.

A lista completa está no [histórico de versões](CHANGELOG.md).

## Ecossistema Cobre

| Aplicativo | Papel |
| --- | --- |
| [Cobre Desktop](https://github.com/bruncosta077-boop/Cobre) | Biblioteca e reprodução no Windows; compartilha o áudio com aparelhos autorizados. |
| [Cobre Server](https://github.com/bruncosta077-boop/Cobre-Server) | Conta Cobre ID, autorização, presença e Connect. Não armazena nem retransmite áudio. |
| **Cobre Mobile** (este repositório) | Player Android para as músicas do celular e do Desktop. |
| [Cobre TV](https://github.com/bruncosta077-boop/Cobre-TV) | Player para Android TV e Google TV. |

## Conectar ao Desktop

1. Entre na mesma conta Cobre ID no Desktop e no Mobile.
2. Na tela **Conexões** do Mobile, encontre o computador na rede ou use o QR.
3. Aprove o pedido no Desktop. O áudio segue diretamente do Desktop ao celular.
4. Para acesso fora de casa, conecte ambos ao mesmo Tailscale e informe os endereços VPN nas configurações de conexão.

O Cobre Server coordena identidade e autorização; ele não retransmite nem guarda música. Para a TV, vincule os aparelhos à mesma conta e escolha a biblioteca de origem na tela de conexões.

## Atualizações

O aplicativo verifica versões ao abrir e em **Configurações → Aplicativo**. Mostra as notas, baixa e valida o APK e solicita a confirmação do Android para instalar. A assinatura do APK precisa corresponder à instalação atual para permitir atualização por cima e preservar os dados.

## Compilar

Requer JDK 17 e Android SDK 36. Para testar e gerar um APK de depuração:

```powershell
.\gradlew.bat :app:testDirectDebugUnitTest
.\gradlew.bat :app:assembleDirectDebug
```

No Linux e no macOS, use `./gradlew`. O APK sai em `app/build/outputs/apk/direct/debug/`.

Esse build não inclui o conversor de formatos como ALAC, APE e DSD (`libcobrecodec.so`). No CI ele é compilado por `scripts/build-android-audio.sh`, que exige Linux e o Android NDK (`ANDROID_NDK_HOME`).

O APK de depuração não substitui uma release assinada. Os fluxos de distribuição e as variantes Play/direct estão definidos nos workflows do GitHub Actions.

## Licença

O código é proprietário e publicado para inspeção. Consulte [LICENSE](LICENSE) e o [inventário de licenças de terceiros](THIRD-PARTY-LICENSES.md); componentes mantêm os termos de seus autores.
