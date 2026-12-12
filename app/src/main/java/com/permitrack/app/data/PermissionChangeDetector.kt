package com.permitrack.app.data

enum class ChangeType { GRANTED, REVOKED, REMOVED, APP_INSTALLED, APP_REMOVED }

data class DetectedChange(
    val packageName: String,
    val permissionName: String,
    val changeType: ChangeType
)

/**
 * Compara duas varreduras e produz o histórico de mudanças. Lógica pura,
 * testável na JVM.
 *
 * Correções em relação à 0.2.0:
 * - a primeira varredura não gera histórico (antes, toda permissão concedida
 *   virava um evento "GRANTED" falso, inundando o histórico);
 * - permissão que some do manifesto de um app existente gera REMOVED quando
 *   estava concedida (antes, nada era detectado);
 * - aplicativo instalado/removido entre varreduras gera APP_INSTALLED /
 *   APP_REMOVED (antes, desinstalações eram invisíveis).
 *
 * Os mapas são `pacote -> (permissão -> concedida)`.
 */
object PermissionChangeDetector {

    fun detect(
        previous: Map<String, Map<String, Boolean>>,
        current: Map<String, Map<String, Boolean>>,
        isFirstScan: Boolean
    ): List<DetectedChange> {
        if (isFirstScan) return emptyList()
        val changes = mutableListOf<DetectedChange>()

        for ((pkg, currentPerms) in current) {
            val previousPerms = previous[pkg]
            if (previousPerms == null) {
                changes += DetectedChange(pkg, "", ChangeType.APP_INSTALLED)
                continue
            }
            for ((permission, granted) in currentPerms) {
                val wasGranted = previousPerms[permission]
                when {
                    wasGranted == null && granted ->
                        changes += DetectedChange(pkg, permission, ChangeType.GRANTED)
                    wasGranted == false && granted ->
                        changes += DetectedChange(pkg, permission, ChangeType.GRANTED)
                    wasGranted == true && !granted ->
                        changes += DetectedChange(pkg, permission, ChangeType.REVOKED)
                }
            }
            for ((permission, wasGranted) in previousPerms) {
                if (permission !in currentPerms && wasGranted) {
                    changes += DetectedChange(pkg, permission, ChangeType.REMOVED)
                }
            }
        }

        for (pkg in previous.keys) {
            if (pkg !in current) {
                changes += DetectedChange(pkg, "", ChangeType.APP_REMOVED)
            }
        }

        return changes.sortedWith(
            compareBy<DetectedChange> { it.packageName }
                .thenBy { it.permissionName }
                .thenBy { it.changeType.name }
        )
    }
}
