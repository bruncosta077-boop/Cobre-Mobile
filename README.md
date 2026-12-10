<div align="center">

  <img src="assets/branding/cobre-logo.png" alt="Logo do Cobre" width="128">

  <h1>Cobre Mobile</h1>
  <p>Player Android do ecossistema Cobre</p>
  <p><strong>Versão atual: 0.82.0</strong></p>
</div>

Desenvolvimento principal: Bruno C S Moraes · Contribuição ao projeto: [@dilucas00](https://github.com/dilucas00).

## Download e notas

- [Baixar a release mais recente](https://github.com/bruncosta077-boop/Cobre-Mobile/releases/latest) (APK e, quando disponível, AAB).
- [Histórico completo de versões](CHANGELOG.md).
- [Estado e pendências do Mobile](STATUS.md).

O Mobile reproduz bibliotecas do celular e do Desktop, mantém fila e favoritos, oferece cache e reprodução offline, letras, modo vinil e conexão com Desktop, Server e TV.

## Conectar ao Desktop

1. Entre na mesma conta Cobre ID no Desktop e no Mobile.
2. Na tela **Conexões** do Mobile, encontre o computador na rede ou use o QR.
3. Aprove o pedido no Desktop. O áudio segue diretamente do Desktop ao celular.
4. Para acesso fora de casa, conecte ambos ao mesmo Tailscale e informe os endereços VPN nas configurações de conexão.

O Cobre Server coordena identidade e autorização; ele não retransmite nem guarda música. Para a TV, vincule os aparelhos à mesma conta e escolha a biblioteca de origem na tela de conexões.

## Atualizações

O aplicativo verifica versões ao abrir e em **Configurações → Aplicativo**. Mostra as notas, baixa e valida o APK e solicita a confirmação do Android para instalar. A assinatura do APK precisa corresponder à instalação atual para permitir atualização por cima e preservar os dados.

## Compilar

Requer JDK 17 e Android SDK. Para gerar um APK de depuração:

```powershell
.gradlew.bat :app:assembleDirectDebug
```

O APK de depuração não substitui uma release assinada. Os fluxos de distribuição e as variantes Play/direct estão definidos nos workflows do GitHub Actions.

## Licença

O código é proprietário e publicado para inspeção. Consulte [LICENSE](LICENSE) e o [inventário de licenças de terceiros](THIRD-PARTY-LICENSES.md); componentes mantêm os termos de seus autores.
