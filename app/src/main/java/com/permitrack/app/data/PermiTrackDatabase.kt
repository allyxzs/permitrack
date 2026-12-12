package com.permitrack.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.permitrack.app.model.AppRecord
import com.permitrack.app.model.PermissionChange
import com.permitrack.app.model.PermissionRecord
import com.permitrack.app.model.RiskLevel
import kotlinx.coroutines.flow.Flow

@Dao
interface PermiTrackDao {
    @Query("SELECT * FROM app_records ORDER BY label COLLATE NOCASE")
    fun apps(): Flow<List<AppRecord>>

    /**
     * Ordenação por severidade real. Na 0.2.0 era `ORDER BY risk DESC` sobre
     * o nome em texto, o que produzia MEDIUM, LOW, HIGH, CRITICAL — o pior
     * risco por último.
     */
    @Query(
        """
        SELECT * FROM permission_records
        WHERE packageName = :packageName
        ORDER BY CASE risk
            WHEN 'CRITICAL' THEN 0
            WHEN 'HIGH' THEN 1
            WHEN 'MEDIUM' THEN 2
            ELSE 3
        END, permissionName
        """
    )
    fun permissions(packageName: String): Flow<List<PermissionRecord>>

    @Query("SELECT * FROM permission_changes ORDER BY detectedAt DESC, id DESC LIMIT :limit")
    fun recentChanges(limit: Int): Flow<List<PermissionChange>>

    @Query("SELECT COUNT(*) FROM app_records")
    fun appCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM permission_records WHERE granted = 1")
    fun grantedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM permission_records WHERE risk IN ('HIGH', 'CRITICAL') AND granted = 1")
    fun highRiskCount(): Flow<Int>

    @Query("SELECT * FROM permission_records")
    suspend fun allPermissions(): List<PermissionRecord>

    @Query("SELECT * FROM app_records")
    suspend fun allApps(): List<AppRecord>

    @Query("SELECT * FROM permission_changes ORDER BY detectedAt DESC, id DESC LIMIT :limit")
    suspend fun recentChangesOnce(limit: Int): List<PermissionChange>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApps(items: List<AppRecord>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPermissions(items: List<PermissionRecord>)

    @Insert
    suspend fun addChanges(items: List<PermissionChange>)

    @Query("DELETE FROM app_records")
    suspend fun clearApps()

    @Query("DELETE FROM permission_records")
    suspend fun clearPermissions()

    /** Mantém o histórico limitado às [keep] mudanças mais recentes. */
    @Query(
        """
        DELETE FROM permission_changes
        WHERE id NOT IN (
            SELECT id FROM permission_changes ORDER BY detectedAt DESC, id DESC LIMIT :keep
        )
        """
    )
    suspend fun pruneChanges(keep: Int)
}

@Database(
    entities = [AppRecord::class, PermissionRecord::class, PermissionChange::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(RiskConverters::class)
abstract class PermiTrackDatabase : RoomDatabase() {
    abstract fun dao(): PermiTrackDao

    companion object {
        fun create(context: Context): PermiTrackDatabase =
            Room.databaseBuilder(context, PermiTrackDatabase::class.java, "permitrack.db").build()
    }
}

class RiskConverters {
    @TypeConverter
    fun fromRisk(value: RiskLevel): String = value.name

    /** Valor desconhecido no banco não derruba o app: vira LOW. */
    @TypeConverter
    fun toRisk(value: String): RiskLevel =
        runCatching { RiskLevel.valueOf(value) }.getOrDefault(RiskLevel.LOW)
}
