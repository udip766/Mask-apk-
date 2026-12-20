package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "locked_apps")
data class LockedAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val lockedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val eventType: String,
    val authMethod: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "masked_notifications")
data class MaskedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val originalTitle: String,
    val originalPreview: String,
    val receivedAt: Long = System.currentTimeMillis()
)

object SecurityEventType {
    const val UNLOCK_SUCCESS = "UNLOCK_SUCCESS"
    const val UNLOCK_FAILED = "UNLOCK_FAILED"
    const val APP_LOCKED = "APP_LOCKED"
    const val APP_UNLOCKED = "APP_UNLOCKED"
    const val PROTECTION_STARTED = "PROTECTION_STARTED"
    const val PROTECTION_STOPPED = "PROTECTION_STOPPED"
    const val PIN_CHANGED = "PIN_CHANGED"
    const val APP_UPDATED = "APP_UPDATED"
    const val NOTIFICATION_HIDDEN = "NOTIFICATION_HIDDEN"
}

object AuthMethod {
    const val BIOMETRIC = "Biometric"
    const val PIN = "PIN"
    const val SYSTEM = "System"
}
