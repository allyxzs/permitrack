# PermiTrack 0.3.0

![versão](https://img.shields.io/badge/vers%C3%A3o-0.3.0-365A7A)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF)
![Android](https://img.shields.io/badge/Android-SDK_35-3DDC84)
![Compose](https://img.shields.io/badge/Compose-Material_3-4285F4)
![testes](https://img.shields.io/badge/testes-32%2F32-2EA44F)
![licença](https://img.shields.io/badge/licen%C3%A7a-MIT-blue)

> Auditor **offline** de permissões Android: inventaria os aplicativos
> instalados, classifica o risco de cada permissão com regras explícitas e
> auditáveis, guarda o histórico de mudanças entre varreduras e exporta um
> relatório de privacidade em Markdown. Sem internet, sem telemetria, sem
> contas.

![Demonstração do núcleo lógico](assets/demo.gif)

*As imagens deste README são a saída real do núcleo lógico executado na JVM
([`demo/DemoMain.kt`](demo/DemoMain.kt), cenário fictício e determinístico),
não capturas de tela do aplicativo Android — ver "Limites honestos".*

## O que ele faz

- **Inventário real** via `PackageManager`: aplicativos do usuário e de
  sistema atualizados pela loja, com versão, permissões declaradas e o estado
  concedido/negado de cada uma.
- **Classificação de risco determinística** (`LOW`, `MEDIUM`, `HIGH`,
  `CRITICAL`) com explicação em pt-BR de cada permissão — por exemplo,
  `BLUETOOTH_SCAN` "pode procurar dispositivos Bluetooth próximos (pode
  revelar localização)".
- **"Potencialmente excessiva"** marca permissões concedidas de risco alto ou
  crítico. É um convite à revisão no contexto do aplicativo, **não** uma
  afirmação de que o acesso é desnecessário (um app de câmera precisa da
  câmera).
- **Histórico de mudanças**: permissões concedidas/revogadas/removidas e
  aplicativos instalados/removidos entre varreduras, na tela e no relatório.
- **Busca insensível a acentos** ("gratis" encontra "Lanterna Grátis"),
  varredura automática ao abrir, tema escuro do sistema e estados vazios
  explicados.
- **Relatório Markdown** exportado pelo Storage Access Framework (você
  escolhe o destino), com resumo, permissões concedidas e negadas ordenadas
  por risco e mudanças recentes.
- **Persistência local** com Room; backup automático desabilitado para o
  banco não sair do aparelho sem você perceber.

![Classificação de risco](assets/print-1-classificacao.png)

![Mudanças entre varreduras e busca](assets/print-2-mudancas.png)

![Relatório Markdown exportado](assets/print-3-relatorio.png)

## Novidades da 0.3.0

Super update da 0.2.0, com os bugs **medidos executando o código original**
(classificador compilado na JVM, consulta SQL no SQLite):

- **O bug principal**: o repositório passava `PermissionInfo.protection`
  convertido para texto (`"1"`), nunca `"dangerous"`. Toda permissão perigosa
  fora das listas fixas — localização aproximada, `BLUETOOTH_SCAN`, leitura de
  mídia, SMS recebido, sensores corporais e até `MANAGE_EXTERNAL_STORAGE`,
  `SYSTEM_ALERT_WINDOW` e `REQUEST_INSTALL_PACKAGES` — era classificada como
  **LOW** no aparelho. Agora o nível de proteção é traduzido de verdade, o
  grupo da permissão é preenchido, acessos especiais são `CRITICAL` e
  qualquer permissão perigosa/privilegiada desconhecida é no mínimo `MEDIUM`.
- **Ordenação por risco** corrigida: `ORDER BY risk DESC` sobre o nome em
  texto produzia MEDIUM, LOW, HIGH, CRITICAL — o pior risco por último.
- **Histórico sem eventos falsos**: a primeira varredura não gera mais um
  "concedida" para cada permissão; remoções de permissão/aplicativo são
  detectadas; o histórico, antes gravado e nunca exibido, aparece na tela.
- **Inventário robusto**: apps de sistema atualizados pela loja entram na
  lista; um pacote que some no meio da varredura não derruba tudo; a troca do
  banco é uma transação só; varreduras simultâneas são serializadas.
- **Compatibilidade**: `longVersionCode` só em API 28+ (minSdk 26), flags do
  `PackageManager` nas variantes novas em API 33+.
- **Build de verdade**: wrapper oficial do Gradle 8.9 (a 0.2.0 tinha um
  `gradlew` que delegava para um Gradle de sistema), imports que faltavam
  (a 0.2.0 não compilava), ícone declarado no manifesto.
- **Núcleo lógico puro** (classificação, detecção de mudanças, relatório,
  busca) sem dependência de Android, com demo executável e testes de 3 → 32.

Detalhes em [CHANGELOG.md](CHANGELOG.md).

## Critérios de risco

| Nível | Exemplos |
|---|---|
| `CRITICAL` | SMS (ler/enviar/receber), microfone, localização precisa e em segundo plano, acesso a todos os arquivos, desenhar sobre outros apps, instalar pacotes, serviço de acessibilidade |
| `HIGH` | Câmera, contatos, registro de chamadas, armazenamento legado, mídia (fotos/vídeos/áudios), Bluetooth (conectar/procurar/anunciar), sensores corporais, número de telefone, estatísticas de uso, ver todos os apps, dados de saúde |
| `MEDIUM` | Calendário, estado do telefone, notificações, localização aproximada, reconhecimento de atividade, alarmes exatos — e qualquer outra permissão perigosa ou privilegiada |
| `LOW` | Permissões normais (internet, vibrar, lanterna…) e personalizadas desconhecidas |

As regras estão em
[`PermissionRiskClassifier.kt`](app/src/main/java/com/permitrack/app/data/PermissionRiskClassifier.kt),
são deliberadamente determinísticas, offline e auditáveis. É uma heurística
de triagem, não um veredito de segurança.

## Como usar

Requisitos: JDK 17, Android SDK 35. O wrapper baixa o Gradle 8.9 sozinho.

```bash
./gradlew testDebugUnitTest   # testes unitários
./gradlew assembleDebug       # APK de depuração em app/build/outputs/apk/debug/
```

Instale o APK num aparelho/emulador (API 26+), abra o PermiTrack e a
varredura roda automaticamente. Toque em "Ver permissões" em cada aplicativo,
pesquise pelo nome e use o ícone de download para exportar o relatório
Markdown para onde você escolher.

### Demo do núcleo lógico (sem Android SDK)

Classificação, detecção de mudanças, busca e relatório são Kotlin puro e
rodam na JVM comum com um cenário fictício:

```bash
kotlinc app/src/main/java/com/permitrack/app/model/PermissionTypes.kt \
  app/src/main/java/com/permitrack/app/data/PermissionRiskClassifier.kt \
  app/src/main/java/com/permitrack/app/data/PermissionChangeDetector.kt \
  app/src/main/java/com/permitrack/app/data/ReportBuilder.kt \
  app/src/main/java/com/permitrack/app/data/TextSearch.kt \
  demo/DemoMain.kt -include-runtime -d permitrack-demo.jar
java -jar permitrack-demo.jar            # tudo
java -jar permitrack-demo.jar relatorio  # só o relatório
```

## Estrutura

```text
app/src/main/java/com/permitrack/app/
├── MainActivity.kt              # UI Compose + ViewModel
├── PermiTrackApplication.kt
├── data/
│   ├── PermissionRiskClassifier.kt   # regras de risco (puro)
│   ├── PermissionChangeDetector.kt   # histórico entre varreduras (puro)
│   ├── ReportBuilder.kt              # relatório Markdown (puro)
│   ├── TextSearch.kt                 # busca sem acento (puro)
│   ├── PermissionRepository.kt       # PackageManager + Room
│   └── PermiTrackDatabase.kt         # DAO e banco Room
└── model/
    ├── PermissionTypes.kt       # RiskLevel, PermissionSnapshot (puro)
    └── Models.kt                # entidades Room
demo/DemoMain.kt                 # demo executável do núcleo lógico
```

Stack: Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, Jetpack Compose (Material 3),
Room 2.6.1 com KSP, compile/target SDK 35, minSdk 26.

## Privacidade e limitações do Android

- Nenhum acesso à rede, rastreamento, telemetria ou credencial. O relatório
  só sai do aparelho pelo destino que você escolhe no seletor de arquivos.
- `QUERY_ALL_PACKAGES` é declarado somente no manifesto e nunca solicitado
  em tempo de execução, pois é uma permissão especial de visibilidade. O
  Android e o Google Play restringem seu uso a casos cuja função principal
  realmente exige conhecer todos os aplicativos instalados — que é o caso de
  um auditor de permissões — mas uma publicação real deve avaliar a política
  vigente e, se suficiente, usar `<queries>` para declarar apenas os pacotes
  necessários.
- Aplicativos de sistema puros ficam fora do inventário (os atualizados pela
  loja entram). Permissões de assinatura só aparecem como declaradas; o
  estado concedido reflete o que o Android informa para cada pacote.

## Limites honestos

- O **núcleo lógico foi executado e testado de verdade** na JVM (demo acima e
  32 testes unitários passando). O **APK Android não foi compilado nem
  executado neste ambiente** (sem Android SDK); a compilação completa é
  validada pelo CI (`.github/workflows/ci.yml`: `testDebugUnitTest` +
  `assembleDebug`) e o comportamento em aparelho real ainda precisa de
  conferência manual.
- As imagens são saída do demo JVM com dados fictícios, rotuladas como tal —
  nenhum mockup é apresentado como captura do aplicativo.
- A classificação é uma heurística de triagem: contexto importa, e
  "potencialmente excessiva" não prova abuso.
- Sem migrações de banco ainda (schema versão 1, `exportSchema = false`) e
  sem testes instrumentados de UI.

## Licença

MIT — ver [LICENSE](LICENSE).
