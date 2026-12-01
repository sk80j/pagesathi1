package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        WorkspaceEntity::class,
        SessionEntity::class,
        PlanEntity::class,
        EntitlementEntity::class,
        ManualPaymentEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
        AppSettingsEntity::class,
        PageEntity::class,
        PageAssetEntity::class,
        DomainEntity::class,
        TelegramConnectionEntity::class,
        TrackingSessionEntity::class,
        TelegramUpdateEntity::class,
        JoinRequestEntity::class,
        MetaEventEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class PageSathiDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun sessionDao(): SessionDao
    abstract fun planDao(): PlanDao
    abstract fun entitlementDao(): EntitlementDao
    abstract fun manualPaymentDao(): ManualPaymentDao
    abstract fun notificationDao(): NotificationDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun pageDao(): PageDao
    abstract fun pageAssetDao(): PageAssetDao
    abstract fun domainDao(): DomainDao
    abstract fun telegramConnectionDao(): TelegramConnectionDao
    abstract fun trackingSessionDao(): TrackingSessionDao
    abstract fun telegramUpdateDao(): TelegramUpdateDao
    abstract fun joinRequestDao(): JoinRequestDao
    abstract fun metaEventDao(): MetaEventDao

    companion object {
        @Volatile
        private var INSTANCE: PageSathiDatabase? = null

        /**
         * Backward-compatible migration registry. Never uses destructive fallback
         * so existing user workspaces, pages, payments, and audit logs are preserved.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    val existingCols = mutableSetOf<String>()
                    db.query("PRAGMA table_info(workspaces)").use { cursor ->
                        val nameIdx = cursor.getColumnIndex("name")
                        while (cursor.moveToNext()) {
                            if (nameIdx >= 0) existingCols.add(cursor.getString(nameIdx))
                        }
                    }
                    if ("metaConnectionStatus" !in existingCols) {
                        db.execSQL("ALTER TABLE workspaces ADD COLUMN metaConnectionStatus TEXT NOT NULL DEFAULT 'SETUP_REQUIRED'")
                    }
                    if ("metaLastTestEventId" !in existingCols) {
                        db.execSQL("ALTER TABLE workspaces ADD COLUMN metaLastTestEventId TEXT NOT NULL DEFAULT ''")
                    }
                    if ("metaLastTestTraceId" !in existingCols) {
                        db.execSQL("ALTER TABLE workspaces ADD COLUMN metaLastTestTraceId TEXT NOT NULL DEFAULT ''")
                    }
                    if ("metaVerifiedAt" !in existingCols) {
                        db.execSQL("ALTER TABLE workspaces ADD COLUMN metaVerifiedAt INTEGER")
                    }
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_logs_createdAt ON audit_logs(createdAt)")
                }
            },
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    val existingCols = mutableSetOf<String>()
                    db.query("PRAGMA table_info(workspaces)").use { cursor ->
                        val nameIdx = cursor.getColumnIndex("name")
                        while (cursor.moveToNext()) {
                            if (nameIdx >= 0) existingCols.add(cursor.getString(nameIdx))
                        }
                    }
                    if ("defaultMetaActionSource" !in existingCols) {
                        db.execSQL("ALTER TABLE workspaces ADD COLUMN defaultMetaActionSource TEXT NOT NULL DEFAULT 'website'")
                    }
                }
            }
        )

        fun getInstance(context: Context): PageSathiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PageSathiDatabase::class.java,
                    "page_sathi_prod.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun createInMemory(context: Context): PageSathiDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                PageSathiDatabase::class.java
            )
                .allowMainThreadQueries()
                .build()
        }
    }
}
