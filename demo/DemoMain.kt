import com.permitrack.app.data.PermissionChangeDetector
import com.permitrack.app.data.PermissionRiskClassifier
import com.permitrack.app.data.ReportApp
import com.permitrack.app.data.ReportBuilder
import com.permitrack.app.data.ReportChange
import com.permitrack.app.data.ReportPermission
import com.permitrack.app.data.TextSearch

/**
 * Demonstração executável do núcleo lógico do PermiTrack na JVM comum,
 * sem Android SDK: classificação de risco, detecção de mudanças entre
 * varreduras, busca sem acento e o relatório Markdown exportado.
 *
 * Os dados abaixo são um cenário fictício e determinístico (nenhum dado
 * real de aparelho). As capturas do README foram geradas da saída deste
 * programa — não são screenshots do aplicativo Android.
 *
 * Compilar e rodar (na raiz do repositório, com kotlinc 2.0.21):
 *
 *   kotlinc app/src/main/java/com/permitrack/app/model/PermissionTypes.kt \
 *     app/src/main/java/com/permitrack/app/data/PermissionRiskClassifier.kt \
 *     app/src/main/java/com/permitrack/app/data/PermissionChangeDetector.kt \
 *     app/src/main/java/com/permitrack/app/data/ReportBuilder.kt \
 *     app/src/main/java/com/permitrack/app/data/TextSearch.kt \
 *     demo/DemoMain.kt -include-runtime -d permitrack-demo.jar
 *   java -jar permitrack-demo.jar
 */

private data class DemoApp(
    val label: String,
    val packageName: String,
    val versionName: String,
    // nome curto -> (proteção, concedida)
    val permissions: Map<String, Pair<String, Boolean>>
)

private val demoApps = listOf(
    DemoApp(
        "Bloco de Notas", "com.exemplo.notas", "4.2.1",
        mapOf(
            "CAMERA" to ("dangerous" to true),
            "READ_MEDIA_IMAGES" to ("dangerous" to true),
            "INTERNET" to ("normal" to true),
            "POST_NOTIFICATIONS" to ("dangerous" to false)
        )
    ),
    DemoApp(
        "Banco Exemplo", "com.exemplo.banco", "9.0.0",
        mapOf(
            "CAMERA" to ("dangerous" to true),
            "ACCESS_FINE_LOCATION" to ("dangerous" to true),
            "USE_BIOMETRIC" to ("normal" to true),
            "INTERNET" to ("normal" to true)
        )
    ),
    DemoApp(
        "Lanterna Grátis", "com.exemplo.lanterna", "1.7",
        mapOf(
            "FLASHLIGHT" to ("normal" to true),
            "ACCESS_COARSE_LOCATION" to ("dangerous" to true),
            "BLUETOOTH_SCAN" to ("dangerous" to true),
            "READ_SMS" to ("dangerous" to false),
            "SYSTEM_ALERT_WINDOW" to ("signature" to true)
        )
    )
)

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "classificacao" -> printClassification()
        "mudancas" -> printChanges()
        "relatorio" -> printReport()
        "busca" -> printSearch()
        else -> {
            printClassification()
            println()
            printChanges()
            println()
            printSearch()
            println()
            printReport()
        }
    }
}

private fun printClassification() {
    println("== Classificação de risco (cenário fictício) ==")
    for (app in demoApps) {
        println()
        println("${app.label} (${app.packageName}) v${app.versionName}")
        val classified = app.permissions.map { (short, protectionAndGranted) ->
            val (protection, granted) = protectionAndGranted
            PermissionRiskClassifier.classify("android.permission.$short", protection) to granted
        }.sortedWith(
            compareByDescending<Pair<com.permitrack.app.model.PermissionSnapshot, Boolean>> {
                it.first.risk.ordinal
            }.thenBy { it.first.name }
        )
        for ((snapshot, granted) in classified) {
            val status = if (granted) "concedida" else "negada"
            val flag = if (granted && snapshot.potentiallyExcessive) " ⚠️ potencialmente excessiva" else ""
            println(
                "  [${snapshot.risk}] ${PermissionRiskClassifier.shortName(snapshot.name)}" +
                    " · $status$flag"
            )
            println("      ${snapshot.explanation}")
        }
    }
}

private fun printChanges() {
    println("== Detecção de mudanças entre varreduras ==")
    val previous = mapOf(
        "com.exemplo.notas" to mapOf(
            "android.permission.CAMERA" to false,
            "android.permission.INTERNET" to true
        ),
        "com.exemplo.antigo" to mapOf("android.permission.CAMERA" to true)
    )
    val current = mapOf(
        "com.exemplo.notas" to mapOf(
            "android.permission.CAMERA" to true,
            "android.permission.INTERNET" to true
        ),
        "com.exemplo.novo" to mapOf("android.permission.INTERNET" to true)
    )
    println("Primeira varredura (banco vazio): " +
        "${PermissionChangeDetector.detect(emptyMap(), current, isFirstScan = true).size} eventos (esperado: 0)")
    println("Varredura seguinte:")
    for (change in PermissionChangeDetector.detect(previous, current, isFirstScan = false)) {
        val permission = if (change.permissionName.isEmpty()) ""
        else " ${PermissionRiskClassifier.shortName(change.permissionName)}"
        println("  ${change.packageName}$permission -> ${ReportBuilder.changeLabel(change.changeType.name)}")
    }
}

private fun printSearch() {
    println("== Busca insensível a acentos ==")
    for (query in listOf("gratis", "notas", "banco", "xyz")) {
        val found = demoApps.filter { TextSearch.matches(query, it.label, it.packageName) }
            .map { it.label }
        println("  \"$query\" -> ${if (found.isEmpty()) "nenhum app" else found.joinToString(", ")}")
    }
}

private fun printReport() {
    println("== Relatório Markdown exportado ==")
    val reportApps = demoApps.map { app ->
        ReportApp(
            label = app.label,
            packageName = app.packageName,
            versionName = app.versionName,
            permissions = app.permissions.map { (short, protectionAndGranted) ->
                val (protection, granted) = protectionAndGranted
                val snapshot = PermissionRiskClassifier.classify("android.permission.$short", protection)
                ReportPermission(
                    name = snapshot.name,
                    risk = snapshot.risk,
                    granted = granted,
                    potentiallyExcessive = snapshot.potentiallyExcessive,
                    explanation = snapshot.explanation
                )
            }
        )
    }
    val changes = listOf(
        ReportChange("com.exemplo.notas", "android.permission.CAMERA", "GRANTED", "12/12/2026 19:00"),
        ReportChange("com.exemplo.antigo", "", "APP_REMOVED", "12/12/2026 18:30")
    )
    print(ReportBuilder.build("12/12/2026 20:00", reportApps, changes))
}
