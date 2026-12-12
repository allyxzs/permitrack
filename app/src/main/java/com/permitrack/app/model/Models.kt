package com.permitrack.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_records")
data class AppRecord(
    @PrimaryKey val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val lastScanned: Long
)

@Entity(primaryKeys = ["packageName", "permissionName"], tableName = "permission_records")
data class PermissionRecord(
    val packageName: String,
    val permissionName: String,
    val groupName: String?,
    val protection: String,
    val risk: RiskLevel,
    val granted: Boolean,
    val potentiallyExcessive: Boolean,
    val scanTime: Long
)

/**
 * Histórico de mudanças entre varreduras. [changeType] guarda o nome de
 * [com.permitrack.app.data.ChangeType]: GRANTED, REVOKED, REMOVED,
 * APP_INSTALLED ou APP_REMOVED. Nos dois últimos casos [permissionName] é
 * vazio, pois a mudança é do aplicativo inteiro.
 */
@Entity(tableName = "permission_changes")
data class PermissionChange(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val permissionName: String,
    val changeType: String,
    val detectedAt: Long
)
