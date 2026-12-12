package com.permitrack.app

import com.permitrack.app.data.ChangeType
import com.permitrack.app.data.PermissionChangeDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionChangeDetectorTest {

    private val camera = "android.permission.CAMERA"
    private val sms = "android.permission.READ_SMS"
    private val internet = "android.permission.INTERNET"

    @Test
    fun firstScanProducesNoHistory() {
        // Regressão da 0.2.0: a primeira varredura gerava um "GRANTED"
        // falso para cada permissão concedida.
        val current = mapOf("com.exemplo.notas" to mapOf(camera to true, internet to true))
        assertTrue(PermissionChangeDetector.detect(emptyMap(), current, isFirstScan = true).isEmpty())
    }

    @Test
    fun grantAndRevokeAreDetected() {
        val previous = mapOf("com.exemplo.notas" to mapOf(camera to false, sms to true))
        val current = mapOf("com.exemplo.notas" to mapOf(camera to true, sms to false))
        val changes = PermissionChangeDetector.detect(previous, current, isFirstScan = false)
        assertEquals(
            listOf(
                Triple("com.exemplo.notas", camera, ChangeType.GRANTED),
                Triple("com.exemplo.notas", sms, ChangeType.REVOKED)
            ),
            changes.map { Triple(it.packageName, it.permissionName, it.changeType) }
        )
    }

    @Test
    fun unchangedScanProducesNoChanges() {
        val scan = mapOf("com.exemplo.notas" to mapOf(camera to true, internet to false))
        assertTrue(PermissionChangeDetector.detect(scan, scan, isFirstScan = false).isEmpty())
    }

    @Test
    fun removedGrantedPermissionIsDetected() {
        val previous = mapOf("com.exemplo.notas" to mapOf(camera to true, internet to true))
        val current = mapOf("com.exemplo.notas" to mapOf(internet to true))
        val changes = PermissionChangeDetector.detect(previous, current, isFirstScan = false)
        assertEquals(1, changes.size)
        assertEquals(ChangeType.REMOVED, changes.single().changeType)
        assertEquals(camera, changes.single().permissionName)
    }

    @Test
    fun removedDeniedPermissionIsSilent() {
        val previous = mapOf("com.exemplo.notas" to mapOf(camera to false))
        val current = mapOf("com.exemplo.notas" to emptyMap<String, Boolean>())
        assertTrue(PermissionChangeDetector.detect(previous, current, isFirstScan = false).isEmpty())
    }

    @Test
    fun newlyRequestedGrantedPermissionIsDetected() {
        val previous = mapOf("com.exemplo.notas" to mapOf(internet to true))
        val current = mapOf("com.exemplo.notas" to mapOf(internet to true, camera to true))
        val changes = PermissionChangeDetector.detect(previous, current, isFirstScan = false)
        assertEquals(listOf(ChangeType.GRANTED), changes.map { it.changeType })
    }

    @Test
    fun installedAndRemovedAppsAreDetected() {
        val previous = mapOf("com.exemplo.antigo" to mapOf(camera to true))
        val current = mapOf("com.exemplo.novo" to mapOf(camera to true))
        val changes = PermissionChangeDetector.detect(previous, current, isFirstScan = false)
        assertEquals(
            listOf(
                Triple("com.exemplo.antigo", "", ChangeType.APP_REMOVED),
                Triple("com.exemplo.novo", "", ChangeType.APP_INSTALLED)
            ),
            changes.map { Triple(it.packageName, it.permissionName, it.changeType) }
        )
    }
}
