package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    @Query("SELECT * FROM locked_apps ORDER BY appName ASC")
    fun observeLockedApps(): Flow<List<LockedAppEntity>>

    @Query("SELECT packageName FROM locked_apps")
    suspend fun getLockedPackageNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLockedApp(app: LockedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLockedApps(apps: List<LockedAppEntity>)

    @Query("DELETE FROM locked_apps WHERE packageName = :packageName")
    suspend fun deleteLockedApp(packageName: String)

    @Query("DELETE FROM locked_apps")
    suspend fun deleteAllLockedApps()

    @Query("SELECT * FROM security_events ORDER BY timestamp DESC LIMIT 150")
    fun observeSecurityEvents(): Flow<List<SecurityEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSecurityEvent(event: SecurityEventEntity)

    @Query("DELETE FROM security_events")
    suspend fun clearSecurityEvents()

    @Query("SELECT * FROM masked_notifications ORDER BY receivedAt DESC LIMIT 120")
    fun observeMaskedNotifications(): Flow<List<MaskedNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaskedNotification(item: MaskedNotificationEntity)

    @Query("DELETE FROM masked_notifications WHERE id = :id")
    suspend fun deleteMaskedNotification(id: Long)

    @Query("DELETE FROM masked_notifications")
    suspend fun clearMaskedNotifications()
}
