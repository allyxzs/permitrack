package com.permitrack.app

import com.permitrack.app.data.ReportApp
import com.permitrack.app.data.ReportBuilder
import com.permitrack.app.data.ReportChange
import com.permitrack.app.data.ReportPermission
import com.permitrack.app.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportBuilderTest {

    private fun app(label: String, pkg: String, vararg permissions: ReportPermission) =
        ReportApp(label, pkg, "1.0", permissions.toList())

    private fun permission(name: String, risk: RiskLevel, granted: Boolean) = ReportPermission(
        name = "android.permission.$name",
        risk = risk,
        granted = granted,
        potentiallyExcessive = risk == RiskLevel.HIGH || risk == RiskLevel.CRITICAL,
        explanation = "explicação de $name"
    )

    @Test
    fun reportHasSummaryAndCounts() {
        val report = ReportBuilder.build(
            generatedAtLabel = "12/12/2026 20:00",
            apps = listOf(
                app(
                    "Notas", "com.exemplo.notas",
                    permission("CAMERA", RiskLevel.HIGH, granted = true),
                    permission("INTERNET", RiskLevel.LOW, granted = true),
                    permission("READ_SMS", RiskLevel.CRITICAL, granted = false)
                )
            ),
            changes = emptyList()
        )
        assertTrue(report.contains("Aplicativos inventariados: 1"))
        assertTrue(report.contains("Permissões concedidas: 2"))
        assertTrue(report.contains("risco alto ou crítico: 1"))
        assertTrue(report.contains("potencialmente excessivas: 1"))
    }

    @Test
    fun permissionsAreOrderedBySeverityNotAlphabetically() {
        // Regressão da ordenação da 0.2.0 (MEDIUM, LOW, HIGH, CRITICAL).
        val report = ReportBuilder.build(
            generatedAtLabel = "agora",
            apps = listOf(
                app(
                    "Notas", "com.exemplo.notas",
                    permission("INTERNET", RiskLevel.LOW, granted = true),
                    permission("READ_CALENDAR", RiskLevel.MEDIUM, granted = true),
                    permission("CAMERA", RiskLevel.HIGH, granted = true),
                    permission("RECORD_AUDIO", RiskLevel.CRITICAL, granted = true)
                )
            ),
            changes = emptyList()
        )
        val order = listOf("RECORD_AUDIO", "CAMERA", "READ_CALENDAR", "INTERNET")
            .map { report.indexOf(it) }
        assertEquals(order.sorted(), order)
    }

    @Test
    fun deniedPermissionsAppearWithoutExcessiveFlag() {
        val report = ReportBuilder.build(
            generatedAtLabel = "agora",
            apps = listOf(app("Notas", "com.exemplo.notas", permission("CAMERA", RiskLevel.HIGH, granted = false))),
            changes = emptyList()
        )
        assertTrue(report.contains("`CAMERA` [HIGH] negada"))
        assertFalse(report.contains("potencialmente excessiva —"))
    }

    @Test
    fun emptyInventoryIsExplained() {
        val report = ReportBuilder.build("agora", emptyList(), emptyList())
        assertTrue(report.contains("Nenhum aplicativo inventariado"))
    }

    @Test
    fun labelsAreEscapedForMarkdown() {
        val report = ReportBuilder.build(
            generatedAtLabel = "agora",
            apps = listOf(app("App | Malicioso\n## Título falso", "com.exemplo.x")),
            changes = emptyList()
        )
        assertTrue(report.contains("App \\| Malicioso ## Título falso"))
        assertFalse(report.lines().any { it == "## Título falso" })
    }

    @Test
    fun changesSectionUsesFriendlyLabels() {
        val report = ReportBuilder.build(
            generatedAtLabel = "agora",
            apps = emptyList(),
            changes = listOf(
                ReportChange("com.exemplo.notas", "android.permission.CAMERA", "GRANTED", "12/12/2026 19:00"),
                ReportChange("com.exemplo.antigo", "", "APP_REMOVED", "12/12/2026 18:00")
            )
        )
        assertTrue(report.contains("## Mudanças recentes"))
        assertTrue(report.contains("`CAMERA`: permissão concedida"))
        assertTrue(report.contains("com.exemplo.antigo: aplicativo removido"))
    }
}
