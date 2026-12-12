package com.permitrack.app

import com.permitrack.app.data.PermissionRiskClassifier
import com.permitrack.app.data.ProtectionLevel
import com.permitrack.app.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionRiskClassifierTest {

    private fun classify(name: String, protection: String = "dangerous") =
        PermissionRiskClassifier.classify("android.permission.$name", protection)

    @Test
    fun microphoneIsCritical() {
        assertEquals(RiskLevel.CRITICAL, classify("RECORD_AUDIO").risk)
    }

    @Test
    fun smsAndBackgroundLocationAreCritical() {
        assertEquals(RiskLevel.CRITICAL, classify("READ_SMS").risk)
        assertEquals(RiskLevel.CRITICAL, classify("RECEIVE_SMS").risk)
        assertEquals(RiskLevel.CRITICAL, classify("ACCESS_BACKGROUND_LOCATION").risk)
    }

    @Test
    fun specialAccessPermissionsAreCritical() {
        // Na 0.2.0 todas estas caíam em LOW no aparelho.
        assertEquals(RiskLevel.CRITICAL, classify("MANAGE_EXTERNAL_STORAGE", "signature").risk)
        assertEquals(RiskLevel.CRITICAL, classify("SYSTEM_ALERT_WINDOW", "signature").risk)
        assertEquals(RiskLevel.CRITICAL, classify("REQUEST_INSTALL_PACKAGES", "signature").risk)
        assertEquals(RiskLevel.CRITICAL, classify("BIND_ACCESSIBILITY_SERVICE", "signature").risk)
    }

    @Test
    fun cameraIsHighAndPotentiallyExcessive() {
        val permission = classify("CAMERA")
        assertEquals(RiskLevel.HIGH, permission.risk)
        assertTrue(permission.potentiallyExcessive)
    }

    @Test
    fun bluetoothScanAndMediaAreHigh() {
        assertEquals(RiskLevel.HIGH, classify("BLUETOOTH_SCAN").risk)
        assertEquals(RiskLevel.HIGH, classify("BLUETOOTH_ADVERTISE").risk)
        assertEquals(RiskLevel.HIGH, classify("READ_MEDIA_IMAGES").risk)
        assertEquals(RiskLevel.HIGH, classify("WRITE_EXTERNAL_STORAGE").risk)
        assertEquals(RiskLevel.HIGH, classify("BODY_SENSORS").risk)
        assertEquals(RiskLevel.HIGH, classify("QUERY_ALL_PACKAGES", "normal").risk)
    }

    @Test
    fun healthPermissionsAreHigh() {
        val permission = PermissionRiskClassifier.classify(
            "android.permission.health.READ_HEART_RATE", "dangerous"
        )
        assertEquals(RiskLevel.HIGH, permission.risk)
    }

    @Test
    fun coarseLocationAndCalendarAreMedium() {
        assertEquals(RiskLevel.MEDIUM, classify("ACCESS_COARSE_LOCATION").risk)
        assertEquals(RiskLevel.MEDIUM, classify("READ_CALENDAR").risk)
        assertEquals(RiskLevel.MEDIUM, classify("POST_NOTIFICATIONS").risk)
    }

    @Test
    fun unknownDangerousPermissionIsAtLeastMedium() {
        // Rede de segurança: permissão perigosa fora das listas nunca é LOW.
        val permission = classify("SOME_FUTURE_DANGEROUS_PERMISSION")
        assertEquals(RiskLevel.MEDIUM, permission.risk)
        assertFalse(permission.potentiallyExcessive)
    }

    @Test
    fun legacyNumericProtectionIsNormalized() {
        // Regressão da 0.2.0: o repositório passava "1" (o inteiro de
        // PermissionInfo.protection como texto) e tudo virava LOW.
        assertEquals(RiskLevel.MEDIUM, classify("ACCESS_COARSE_LOCATION", "1").risk)
        assertEquals("dangerous", classify("CAMERA", "1").protection)
        assertEquals(RiskLevel.LOW, classify("INTERNET", "0").risk)
    }

    @Test
    fun normalPermissionIsLow() {
        val permission = classify("INTERNET", "normal")
        assertEquals(RiskLevel.LOW, permission.risk)
        assertFalse(permission.potentiallyExcessive)
    }

    @Test
    fun customPermissionIsLowWithHonestExplanation() {
        val permission = PermissionRiskClassifier.classify(
            "com.exemplo.permission.SINCRONIZAR", "unknown"
        )
        assertEquals(RiskLevel.LOW, permission.risk)
        assertTrue(permission.explanation.contains("personalizada"))
    }

    @Test
    fun groupIsPreserved() {
        val permission = PermissionRiskClassifier.classify(
            "android.permission.CAMERA", "dangerous", group = "android.permission-group.CAMERA"
        )
        assertEquals("android.permission-group.CAMERA", permission.group)
    }

    @Test
    fun explanationsAreSpecificForSensitivePermissions() {
        assertTrue(classify("READ_SMS").explanation.contains("SMS"))
        assertTrue(classify("ACCESS_BACKGROUND_LOCATION").explanation.contains("fechado"))
        assertTrue(classify("BLUETOOTH_SCAN").explanation.contains("Bluetooth"))
    }

    @Test
    fun shortNameStripsAndroidPrefixOnly() {
        assertEquals("CAMERA", PermissionRiskClassifier.shortName("android.permission.CAMERA"))
        assertEquals(
            "com.exemplo.permission.X",
            PermissionRiskClassifier.shortName("com.exemplo.permission.X")
        )
    }

    @Test
    fun protectionLevelTranslatesAndroidIntegers() {
        assertEquals("normal", ProtectionLevel.fromAndroidProtection(0))
        assertEquals("dangerous", ProtectionLevel.fromAndroidProtection(1))
        assertEquals("signature", ProtectionLevel.fromAndroidProtection(2))
        assertEquals("signatureOrSystem", ProtectionLevel.fromAndroidProtection(3))
        assertEquals("unknown", ProtectionLevel.fromAndroidProtection(99))
        assertEquals("dangerous", ProtectionLevel.normalize(" Dangerous "))
        assertEquals("unknown", ProtectionLevel.normalize("qualquer-coisa"))
    }
}
