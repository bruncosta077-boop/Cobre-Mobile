# Licenças de terceiros — Cobre Mobile

O código do Cobre é proprietário; consulte [LICENSE](LICENSE). Este inventário descreve dependências declaradas em app/build.gradle.kts. As versões de produção são fixadas nesse arquivo e o grafo resolvido pelo Gradle pode incluir dependências transitivas.

| Dependência direta | Versão declarada | Licença / termos |
| --- | --- | --- |
| AndroidX Activity Compose | 1.9.2 | Apache-2.0 |
| Jetpack Compose UI, Foundation, Animation e Material 3 | Compose BOM 2024.09.00 | Apache-2.0 |
| AndroidX Media3 ExoPlayer e MediaSession | 1.11.1 | Apache-2.0 |
| Kotlin Coroutines Android | 1.8.1 | Apache-2.0 |
| Google Play services Code Scanner | 16.1.0 | SDK do Google; sujeito aos termos aplicáveis do Google Play services e do ML Kit, não classificado aqui como Apache-2.0 |

As bibliotecas AndroidX publicam os termos Apache-2.0 no repositório oficial do [AndroidX](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt). Kotlin Coroutines publica a licença Apache-2.0 em seu [repositório oficial](https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt).

O [Google Code Scanner](https://developers.google.com/ml-kit/vision/barcode-scanning/code-scanner) é integrado pelo SDK Google Play services. Consulte também os [termos dos Google APIs](https://developers.google.com/terms) e os termos específicos do serviço antes de alterar ou redistribuir essa integração.

JUnit 4 e org.json estão declarados somente para testes e não são dependências de runtime do APK. Para o inventário completo das versões resolvidas, consulte os arquivos Gradle e os workflows de build.
