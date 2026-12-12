package com.permitrack.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import com.permitrack.app.model.AppRecord
import com.permitrack.app.model.PermissionChange
import com.permitrack.app.model.PermissionRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Inventário de permissões via [PackageManager], persistido com Room.
 *
 * Correções da 0.3.0 sobre a 0.2.0:
 * - nível de proteção traduzido de verdade ([ProtectionLevel]) e grupo da
 *   permissão preenchido (antes: `"1"` e grupo sempre nulo);
 * - aplicativos de sistema atualizados pela loja (Chrome, Gmail etc.)
 *   entram no inventário; o próprio PermiTrack fica de fora;
 * - um pacote que some no meio da varredura é ignorado, sem derrubar tudo;
 * - a troca do inventário acontece numa única transação (antes, limpar e
 *   reinserir eram passos separados e a UI via o banco vazio no meio);
 * - varreduras simultâneas são serializadas com [Mutex];
 * - histórico sem eventos falsos da primeira varredura e com detecção de
 *   permissões/aplicativos removidos ([PermissionChangeDetector]);
 * - `longVersionCode` só é lido em API 28+ (o minSdk é 26).
 */
class PermissionRepository(
    private val context: Context,
    private val db: PermiTrackDatabase
) {
    private val pm: PackageManager = context.packageManager
    private val dao = db.dao()
    private val refreshMutex = Mutex()

    data class Stats(val apps: Int, val granted: Int, val highRisk: Int)

    fun apps(): Flow<List<AppRecord>> = dao.apps()

    fun permissions(packageName: String): Flow<List<PermissionRecord>> = dao.permissions(packageName)

    fun recentChanges(limit: Int = 50): Flow<List<PermissionChange>> = dao.recentChanges(limit)

    fun stats(): Flow<Stats> =
        combine(dao.appCount(), dao.grantedCount(), dao.highRiskCount()) { apps, granted, highRisk ->
            Stats(apps, granted, highRisk)
        }

    /** Refaz o inventário e devolve quantos aplicativos foram inventariados. */
    suspend fun refreshInventory(): Int = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val oldApps = dao.allApps()
            val isFirstScan = oldApps.isEmpty()
            val previous: Map<String, Map<String, Boolean>> =
                dao.allPermissions()
                    .groupBy { it.packageName }
                    .mapValues { (_, perms) -> perms.associate { it.permissionName to it.granted } }

            val protectionCache = mutableMapOf<String, Pair<String, String?>>()
            val newApps = mutableListOf<AppRecord>()
            val newPermissions = mutableListOf<PermissionRecord>()
            val current = mutableMapOf<String, Map<String, Boolean>>()

            for (app in installedUserApps()) {
                val scanned = runCatching { scanApp(app, now, protectionCache) }.getOrNull()
                    ?: continue // pacote removido/atualizado no meio da varredura
                newApps += scanned.first
                newPermissions += scanned.second
                current[app.packageName] =
                    scanned.second.associate { it.permissionName to it.granted }
            }

            val changes = PermissionChangeDetector.detect(previous, current, isFirstScan)
                .map {
                    PermissionChange(
                        packageName = it.packageName,
                        permissionName = it.permissionName,
                        changeType = it.changeType.name,
                        detectedAt = now
                    )
                }

            db.withTransaction {
                dao.clearApps()
                dao.clearPermissions()
                dao.upsertApps(newApps)
                dao.upsertPermissions(newPermissions)
                if (changes.isNotEmpty()) dao.addChanges(changes)
                dao.pruneChanges(MAX_HISTORY)
            }
            newApps.size
        }
    }

    private fun installedUserApps(): List<ApplicationInfo> {
        val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }
        return installed.filter { app ->
            val isSystem = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val isUpdatedSystem = app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
            // Apps de sistema puros ficam de fora; os atualizados pela loja
            // (que o usuário usa e pode desinstalar atualizações) entram.
            (!isSystem || isUpdatedSystem) && app.packageName != context.packageName
        }
    }

    private fun scanApp(
        app: ApplicationInfo,
        now: Long,
        protectionCache: MutableMap<String, Pair<String, String?>>
    ): Pair<AppRecord, List<PermissionRecord>> {
        val info = packageInfo(app.packageName)
        val record = AppRecord(
            packageName = app.packageName,
            label = pm.getApplicationLabel(app).toString(),
            versionName = info.versionName ?: "?",
            versionCode = versionCodeOf(info),
            lastScanned = now
        )
        // distinctBy depois de indexar: os índices precisam continuar
        // alinhados com requestedPermissionsFlags.
        val requested = info.requestedPermissions.orEmpty()
            .withIndex().distinctBy { it.value }
        val flags = info.requestedPermissionsFlags
        val permissions = requested.map { (index, name) ->
            val (protection, group) = protectionCache.getOrPut(name) { protectionAndGroup(name) }
            val snapshot = PermissionRiskClassifier.classify(name, protection, group)
            val granted = flags != null && index < flags.size &&
                flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            PermissionRecord(
                packageName = app.packageName,
                permissionName = name,
                groupName = snapshot.group,
                protection = snapshot.protection,
                risk = snapshot.risk,
                granted = granted,
                potentiallyExcessive = snapshot.potentiallyExcessive,
                scanTime = now
            )
        }
        return record to permissions
    }

    private fun packageInfo(packageName: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    /** (nível de proteção traduzido, grupo) ou ("unknown", null) se a permissão não existir mais. */
    private fun protectionAndGroup(name: String): Pair<String, String?> =
        try {
            val info = pm.getPermissionInfo(name, 0)
            @Suppress("DEPRECATION") // protection é o campo disponível desde a API 1
            ProtectionLevel.fromAndroidProtection(info.protection) to info.group
        } catch (_: PackageManager.NameNotFoundException) {
            ProtectionLevel.UNKNOWN to null
        }

    /**
     * Exporta o relatório Markdown para o destino escolhido pelo usuário no
     * Storage Access Framework. Devolve `false` se o destino não pôde ser
     * aberto (na 0.2.0 a falha era silenciosa).
     */
    suspend fun exportReport(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val apps = dao.allApps()
        val permissionsByApp = dao.allPermissions().groupBy { it.packageName }
        val reportApps = apps.map { app ->
            ReportApp(
                label = app.label,
                packageName = app.packageName,
                versionName = app.versionName,
                permissions = permissionsByApp[app.packageName].orEmpty().map { permission ->
                    ReportPermission(
                        name = permission.permissionName,
                        risk = permission.risk,
                        granted = permission.granted,
                        potentiallyExcessive = permission.potentiallyExcessive,
                        explanation = PermissionRiskClassifier.explanation(permission.permissionName)
                    )
                }
            )
        }
        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
        val reportChanges = dao.recentChangesOnce(50).map { change ->
            ReportChange(
                packageName = change.packageName,
                permissionName = change.permissionName,
                changeType = change.changeType,
                detectedAtLabel = dateFormat.format(Date(change.detectedAt))
            )
        }
        val markdown = ReportBuilder.build(
            generatedAtLabel = dateFormat.format(Date()),
            apps = reportApps,
            changes = reportChanges
        )
        val output = context.contentResolver.openOutputStream(uri) ?: return@withContext false
        output.bufferedWriter(Charsets.UTF_8).use { it.write(markdown) }
        true
    }

    private companion object {
        const val MAX_HISTORY = 500
    }
}
