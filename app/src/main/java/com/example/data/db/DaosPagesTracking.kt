package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PageDao {
    @Query("SELECT * FROM pages WHERE workspaceId = :workspaceId ORDER BY updatedAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE workspaceId = :workspaceId ORDER BY updatedAt DESC")
    suspend fun listForWorkspace(workspaceId: Long): List<PageEntity>

    @Query("SELECT * FROM pages ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): PageEntity?

    @Query("SELECT * FROM pages WHERE smartTrackingToken = :token LIMIT 1")
    suspend fun findBySmartTrackingToken(token: String): PageEntity?

    @Query("SELECT COUNT(*) FROM pages WHERE workspaceId = :workspaceId")
    suspend fun countForWorkspace(workspaceId: Long): Int

    @Query("SELECT COUNT(*) FROM pages WHERE workspaceId = :workspaceId AND trackingMethod = 'SMART_TRACKING'")
    suspend fun countSmartTrackingPages(workspaceId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(page: PageEntity): Long

    @Update
    suspend fun update(page: PageEntity)

    @Query("DELETE FROM pages WHERE id = :pageId AND workspaceId = :workspaceId")
    suspend fun deleteOwned(pageId: Long, workspaceId: Long)
}

@Dao
interface PageAssetDao {
    @Query("SELECT * FROM page_assets WHERE pageId = :pageId AND workspaceId = :workspaceId ORDER BY isFolder DESC, relativePath ASC")
    fun observeForPage(pageId: Long, workspaceId: Long): Flow<List<PageAssetEntity>>

    @Query("SELECT * FROM page_assets WHERE pageId = :pageId AND workspaceId = :workspaceId ORDER BY isFolder DESC, relativePath ASC")
    suspend fun listForPage(pageId: Long, workspaceId: Long): List<PageAssetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(asset: PageAssetEntity): Long

    @Query("DELETE FROM page_assets WHERE pageId = :pageId AND workspaceId = :workspaceId AND relativePath = :relativePath")
    suspend fun deleteByPath(pageId: Long, workspaceId: Long, relativePath: String)

    @Query("DELETE FROM page_assets WHERE pageId = :pageId AND workspaceId = :workspaceId")
    suspend fun deleteAllForPage(pageId: Long, workspaceId: Long)

    @Query("UPDATE page_assets SET isPublished = :published WHERE pageId = :pageId AND workspaceId = :workspaceId")
    suspend fun setPublishedStateForPage(pageId: Long, workspaceId: Long, published: Boolean)
}

@Dao
interface DomainDao {
    @Query("SELECT * FROM domains WHERE workspaceId = :workspaceId ORDER BY createdAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<DomainEntity>>

    @Query("SELECT * FROM domains ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DomainEntity>>

    @Query("SELECT * FROM domains WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): DomainEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(domain: DomainEntity): Long

    @Update
    suspend fun update(domain: DomainEntity)

    @Query("DELETE FROM domains WHERE id = :id AND workspaceId = :workspaceId")
    suspend fun deleteOwned(id: Long, workspaceId: Long)
}

@Dao
interface TelegramConnectionDao {
    @Query("SELECT * FROM telegram_connections WHERE workspaceId = :workspaceId ORDER BY createdAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<TelegramConnectionEntity>>

    @Query("SELECT * FROM telegram_connections ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TelegramConnectionEntity>>

    @Query("SELECT * FROM telegram_connections WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): TelegramConnectionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(conn: TelegramConnectionEntity): Long

    @Update
    suspend fun update(conn: TelegramConnectionEntity)

    @Query("DELETE FROM telegram_connections WHERE id = :id AND workspaceId = :workspaceId")
    suspend fun deleteOwned(id: Long, workspaceId: Long)
}

@Dao
interface TrackingSessionDao {
    @Query("SELECT * FROM tracking_sessions WHERE workspaceId = :workspaceId ORDER BY createdAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<TrackingSessionEntity>>

    @Query("SELECT * FROM tracking_sessions WHERE workspaceId = :workspaceId AND createdAt >= :sinceMs ORDER BY createdAt DESC")
    suspend fun listSince(workspaceId: Long, sinceMs: Long): List<TrackingSessionEntity>

    @Query("SELECT * FROM tracking_sessions WHERE sessionToken = :token LIMIT 1")
    suspend fun findBySessionToken(token: String): TrackingSessionEntity?

    @Query("SELECT * FROM tracking_sessions WHERE inviteLinkUrl = :inviteLink LIMIT 1")
    suspend fun findByInviteLink(inviteLink: String): TrackingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: TrackingSessionEntity): Long

    @Update
    suspend fun update(session: TrackingSessionEntity)

    @Query("DELETE FROM tracking_sessions WHERE workspaceId = :workspaceId AND createdAt < :cutoffMs")
    suspend fun purgeOlderThan(workspaceId: Long, cutoffMs: Long): Int
}

@Dao
interface TelegramUpdateDao {
    @Query("SELECT * FROM telegram_updates WHERE workspaceId = :workspaceId ORDER BY receivedAt DESC LIMIT 200")
    fun observeForWorkspace(workspaceId: Long): Flow<List<TelegramUpdateEntity>>

    @Query("SELECT * FROM telegram_updates ORDER BY receivedAt DESC LIMIT 200")
    fun observeAll(): Flow<List<TelegramUpdateEntity>>

    @Query("SELECT * FROM telegram_updates WHERE telegramConnectionId = :connId AND updateId = :updateId LIMIT 1")
    suspend fun findExisting(connId: Long, updateId: Long): TelegramUpdateEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(update: TelegramUpdateEntity): Long
}

@Dao
interface JoinRequestDao {
    @Query("SELECT * FROM join_requests WHERE workspaceId = :workspaceId ORDER BY receivedAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<JoinRequestEntity>>

    @Query("SELECT * FROM join_requests ORDER BY receivedAt DESC LIMIT 200")
    fun observeAll(): Flow<List<JoinRequestEntity>>

    @Query(
        "SELECT * FROM join_requests WHERE workspaceId = :workspaceId AND pageId = :pageId " +
            "AND telegramUserIdHash = :userHash AND receivedAt >= :windowStartMs AND isDuplicate = 0 LIMIT 1"
    )
    suspend fun findRecentMatching(
        workspaceId: Long,
        pageId: Long,
        userHash: String,
        windowStartMs: Long
    ): JoinRequestEntity?

    @Query("SELECT * FROM join_requests WHERE trackingSessionId = :sessionId ORDER BY receivedAt DESC LIMIT 1")
    suspend fun findLatestBySession(sessionId: Long): JoinRequestEntity?

    @Query("SELECT * FROM join_requests WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): JoinRequestEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(req: JoinRequestEntity): Long

    @Update
    suspend fun update(req: JoinRequestEntity)
}

@Dao
interface MetaEventDao {
    @Query("SELECT * FROM meta_events WHERE workspaceId = :workspaceId ORDER BY createdAt DESC")
    fun observeForWorkspace(workspaceId: Long): Flow<List<MetaEventEntity>>

    @Query("SELECT * FROM meta_events ORDER BY createdAt DESC LIMIT 200")
    fun observeAll(): Flow<List<MetaEventEntity>>

    @Query("SELECT * FROM meta_events WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): MetaEventEntity?

    @Query("SELECT * FROM meta_events WHERE eventId = :eventId LIMIT 1")
    suspend fun findByEventId(eventId: String): MetaEventEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: MetaEventEntity): Long

    @Update
    suspend fun update(event: MetaEventEntity)
}
