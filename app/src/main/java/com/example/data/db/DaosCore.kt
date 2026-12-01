package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun findByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'")
    suspend fun countAdmins(): Int

    @Query("SELECT * FROM users ORDER BY createdAt DESC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Update
    suspend fun update(user: UserEntity)

    @Query("UPDATE users SET language = :lang WHERE id = :userId")
    suspend fun updateLanguage(userId: Long, lang: String)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteById(userId: Long)
}

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspaces WHERE ownerUserId = :ownerUserId LIMIT 1")
    suspend fun findByOwner(ownerUserId: Long): WorkspaceEntity?

    @Query("SELECT * FROM workspaces WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): WorkspaceEntity?

    @Query("SELECT * FROM workspaces WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<WorkspaceEntity?>

    @Query("SELECT * FROM workspaces ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<WorkspaceEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(workspace: WorkspaceEntity): Long

    @Update
    suspend fun update(workspace: WorkspaceEntity)

    @Query("DELETE FROM workspaces WHERE id = :workspaceId")
    suspend fun deleteById(workspaceId: Long)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions WHERE token = :token LIMIT 1")
    suspend fun findByToken(token: String): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SessionEntity)

    @Query("DELETE FROM sessions WHERE token = :token")
    suspend fun deleteByToken(token: String)

    @Query("DELETE FROM sessions WHERE userId = :userId")
    suspend fun deleteByUser(userId: Long)
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM plans ORDER BY priceInr ASC, id ASC")
    fun observeAll(): Flow<List<PlanEntity>>

    @Query("SELECT * FROM plans WHERE active = 1 AND archived = 0 ORDER BY priceInr ASC")
    suspend fun getActivePlans(): List<PlanEntity>

    @Query("SELECT * FROM plans WHERE code = :code LIMIT 1")
    suspend fun findByCode(code: String): PlanEntity?

    @Query("SELECT * FROM plans WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): PlanEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(plan: PlanEntity): Long

    @Update
    suspend fun update(plan: PlanEntity)
}

@Dao
interface EntitlementDao {
    @Query("SELECT * FROM entitlements WHERE workspaceId = :workspaceId ORDER BY updatedAt DESC, id DESC LIMIT 1")
    suspend fun findLatestForWorkspace(workspaceId: Long): EntitlementEntity?

    @Query("SELECT * FROM entitlements WHERE workspaceId = :workspaceId ORDER BY updatedAt DESC, id DESC LIMIT 1")
    fun observeLatestForWorkspace(workspaceId: Long): Flow<EntitlementEntity?>

    @Query("SELECT * FROM entitlements WHERE workspaceId = :workspaceId ORDER BY updatedAt DESC, id DESC")
    fun observeHistoryForWorkspace(workspaceId: Long): Flow<List<EntitlementEntity>>

    @Query("SELECT * FROM entitlements ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<EntitlementEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entitlement: EntitlementEntity): Long

    @Update
    suspend fun update(entitlement: EntitlementEntity)
}

@Dao
interface ManualPaymentDao {
    @Query("SELECT * FROM manual_payments WHERE workspaceId = :workspaceId ORDER BY createdAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<ManualPaymentEntity>>

    @Query("SELECT * FROM manual_payments ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ManualPaymentEntity>>

    @Query("SELECT * FROM manual_payments WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ManualPaymentEntity?

    @Query("SELECT * FROM manual_payments WHERE LOWER(utrReference) = LOWER(:utr) AND status != 'REJECTED' LIMIT 1")
    suspend fun findNonRejectedByUtr(utr: String): ManualPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(payment: ManualPaymentEntity): Long

    @Update
    suspend fun update(payment: ManualPaymentEntity)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE workspaceId = :workspaceId ORDER BY createdAt DESC LIMIT 100")
    fun observeForWorkspace(workspaceId: Long): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: NotificationEntity): Long

    @Query("UPDATE notifications SET isRead = 1 WHERE workspaceId = :workspaceId")
    suspend fun markAllRead(workspaceId: Long)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 250")
    fun observeRecent(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE targetWorkspaceId = :workspaceId ORDER BY createdAt DESC LIMIT 100")
    fun observeForWorkspace(workspaceId: Long): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity): Long
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    suspend fun get(): AppSettingsEntity?

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    fun observe(): Flow<AppSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}
