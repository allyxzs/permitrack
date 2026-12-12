package com.permitrack.app.data

import com.permitrack.app.model.RiskLevel

data class ReportPermission(
    val name: String,
    val risk: RiskLevel,
    val granted: Boolean,
    val potentiallyExcessive: Boolean,
    val explanation: String
)

data class ReportApp(
    val label: String,
    val packageName: String,
    val versionName: String,
    val permissions: List<ReportPermission>
)

data class ReportChange(
    val packageName: String,
    val permissionName: String,
    val changeType: String,
    val detectedAtLabel: String
)

/**
 * Monta o relatório Markdown exportado pelo Storage Access Framework.
 * Lógica pura e determinística: quem chama formata a data e entrega os
 * dados já lidos do banco.
 *
 * Melhorias sobre a 0.2.0 (que só listava permissões concedidas, sem
 * resumo, sem histórico e sem escapar o Markdown dos rótulos):
 * resumo com contagens, permissões concedidas e negadas ordenadas por
 * risco real (CRITICAL primeiro), explicação de cada permissão e seção
 * de mudanças recentes.
 */
object ReportBuilder {

    fun build(generatedAtLabel: String, apps: List<ReportApp>, changes: List<ReportChange>): String {
        val sortedApps = apps.sortedBy { it.label.lowercase() }
        val granted = sortedApps.flatMap { it.permissions }.filter { it.granted }
        val highRiskGranted = granted.count { it.risk == RiskLevel.HIGH || it.risk == RiskLevel.CRITICAL }
        val excessiveGranted = granted.count { it.potentiallyExcessive }

        val out = StringBuilder()
        out.appendLine("# PermiTrack — Relatório de privacidade")
        out.appendLine()
        out.appendLine("Gerado em: $generatedAtLabel")
        out.appendLine()
        out.appendLine("## Resumo")
        out.appendLine()
        out.appendLine("- Aplicativos inventariados: ${sortedApps.size}")
        out.appendLine("- Permissões concedidas: ${granted.size}")
        out.appendLine("- Concedidas de risco alto ou crítico: $highRiskGranted")
        out.appendLine("- Concedidas potencialmente excessivas: $excessiveGranted")
        out.appendLine()
        out.appendLine(
            "> \"Potencialmente excessiva\" significa apenas que a permissão é sensível " +
                "e merece revisão no contexto do aplicativo; não é uma afirmação de que " +
                "o acesso é desnecessário."
        )
        out.appendLine()

        if (sortedApps.isEmpty()) {
            out.appendLine("Nenhum aplicativo inventariado ainda. Abra o PermiTrack e atualize o inventário.")
            out.appendLine()
        }

        for (app in sortedApps) {
            out.appendLine("## ${escape(app.label)} (${escape(app.packageName)})")
            out.appendLine()
            out.appendLine("Versão: ${escape(app.versionName)}")
            out.appendLine()
            val ordered = app.permissions.sortedWith(
                compareByDescending<ReportPermission> { it.risk.ordinal }.thenBy { it.name }
            )
            if (ordered.isEmpty()) {
                out.appendLine("Nenhuma permissão declarada.")
                out.appendLine()
                continue
            }
            for (permission in ordered) {
                val status = if (permission.granted) "concedida" else "negada"
                val flag = if (permission.granted && permission.potentiallyExcessive) " ⚠️ potencialmente excessiva" else ""
                out.appendLine(
                    "- `${PermissionRiskClassifier.shortName(permission.name)}` " +
                        "[${permission.risk}] $status$flag — ${permission.explanation}"
                )
            }
            out.appendLine()
        }

        if (changes.isNotEmpty()) {
            out.appendLine("## Mudanças recentes")
            out.appendLine()
            for (change in changes) {
                val permission = if (change.permissionName.isEmpty()) ""
                else " `${PermissionRiskClassifier.shortName(change.permissionName)}`"
                out.appendLine("- ${change.detectedAtLabel} — ${escape(change.packageName)}$permission: ${changeLabel(change.changeType)}")
            }
            out.appendLine()
        }

        return out.toString()
    }

    fun changeLabel(changeType: String): String = when (changeType) {
        ChangeType.GRANTED.name -> "permissão concedida"
        ChangeType.REVOKED.name -> "permissão revogada"
        ChangeType.REMOVED.name -> "permissão removida do aplicativo"
        ChangeType.APP_INSTALLED.name -> "aplicativo instalado"
        ChangeType.APP_REMOVED.name -> "aplicativo removido"
        else -> changeType
    }

    /** Evita que rótulos de apps quebrem a estrutura do Markdown. */
    private fun escape(text: String): String =
        text.replace("\\", "\\\\")
            .replace("|", "\\|")
            .replace("`", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { "(sem nome)" }
}
