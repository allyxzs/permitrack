# Changelog

Todas as mudanças relevantes do PermiTrack, da mais recente para a mais antiga.

## 0.3.0 — 2026-12-12

Super update da base 0.2.0, com os bugs medidos executando o código original
(classificador compilado na JVM e consulta SQL no SQLite).

### Corrigido

- **Classificação de risco no aparelho**: o repositório passava
  `PermissionInfo.protection.toString()` (`"1"`), nunca `"dangerous"`, então
  toda permissão perigosa fora das listas fixas — localização aproximada,
  `BLUETOOTH_SCAN`, leitura de mídia, SMS recebido, sensores corporais e até
  `MANAGE_EXTERNAL_STORAGE`, `SYSTEM_ALERT_WINDOW` e
  `REQUEST_INSTALL_PACKAGES` — era classificada como LOW. Agora o nível de
  proteção é traduzido de verdade, o grupo da permissão é preenchido e
  qualquer permissão perigosa/privilegiada desconhecida é no mínimo MEDIUM.
- **Ordenação por risco**: `ORDER BY risk DESC` sobre o nome em texto
  produzia MEDIUM, LOW, HIGH, CRITICAL (o pior por último). A consulta agora
  ordena por severidade real.
- **Histórico de mudanças**: a primeira varredura não gera mais um evento
  "concedida" falso para cada permissão; permissões removidas do manifesto e
  aplicativos instalados/removidos entre varreduras são detectados; o
  histórico (antes gravado e nunca exibido) aparece na tela e no relatório,
  limitado às 500 mudanças mais recentes.
- **Inventário**: aplicativos de sistema atualizados pela loja (Chrome,
  Gmail etc.) entram na lista; o próprio PermiTrack fica de fora; um pacote
  que some no meio da varredura não derruba mais o inventário inteiro; a
  troca do banco acontece numa única transação e varreduras simultâneas são
  serializadas.
- **Compatibilidade**: `longVersionCode` só é lido em API 28+ (minSdk 26);
  APIs de flags do `PackageManager` usam as variantes novas em API 33+.
- **Build**: wrapper oficial do Gradle 8.9 (scripts, jar e properties com
  SHA-256 da distribuição) no lugar do `gradlew` que delegava para um Gradle
  de sistema inexistente; imports que faltavam na `MainActivity` e no modelo
  (a 0.2.0 não compilava); ícone do aplicativo declarado no manifesto;
  dependências não usadas removidas (Navigation Compose, plugin kapt).
- **Exportação**: relatório em UTF-8 explícito, com resumo, permissões
  concedidas e negadas ordenadas por risco, explicação de cada permissão,
  mudanças recentes e rótulos escapados para Markdown; falha ao abrir o
  destino não é mais silenciosa.

### Adicionado

- Núcleo lógico puro, sem dependência de Android (`PermissionRiskClassifier`,
  `PermissionChangeDetector`, `ReportBuilder`, `TextSearch`), testável na
  JVM comum, com demo executável em `demo/DemoMain.kt`.
- Explicações específicas em pt-BR para dezenas de permissões (antes só 4).
- Busca insensível a acentos ("gratis" encontra "Lanterna Grátis").
- Varredura automática ao abrir, estados vazios, data da última varredura,
  versão de cada aplicativo, permissões negadas visíveis com explicação,
  cores por risco e tema escuro do sistema.
- Testes unitários de 3 para 32, cobrindo classificação, detecção de
  mudanças, relatório e busca.

## 0.2.0 — 2026-11-26

- Projeto Android estruturado: inventário via `PackageManager`, classificação
  de risco determinística, persistência com Room/KSP, histórico de mudanças,
  dashboard Compose com pesquisa e exportação de relatório pelo Storage
  Access Framework. Build e testes não validados na época; wrapper incompleto.
