package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlatformRegistryDao {
    @Query("SELECT * FROM platform_registry ORDER BY opportunityScore DESC, updatedAtMs DESC")
    fun observeAllPlatforms(): Flow<List<PlatformRegistryEntity>>

    @Query("SELECT * FROM platform_registry ORDER BY opportunityScore DESC, updatedAtMs DESC")
    suspend fun getAllPlatformsOnce(): List<PlatformRegistryEntity>

    @Query("SELECT * FROM platform_registry WHERE platformId = :platformId LIMIT 1")
    suspend fun findById(platformId: String): PlatformRegistryEntity?

    @Query("SELECT * FROM platform_registry WHERE normalizedUrl = :normalizedUrl AND :normalizedUrl != '' LIMIT 1")
    suspend fun findByNormalizedUrl(normalizedUrl: String): PlatformRegistryEntity?

    @Query("SELECT * FROM platform_registry WHERE normalizedName = :normalizedName AND :normalizedName != '' LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): PlatformRegistryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlatform(entity: PlatformRegistryEntity)

    @Query("UPDATE platform_registry SET platformStatus = :status, approvalStatus = :approvalStatus, riskLevel = :riskLevel, verificationStatus = :verificationStatus, lastVerified = :lastVerified, updatedAtMs = :updatedAtMs WHERE platformId = :platformId")
    suspend fun updatePlatformStatuses(
        platformId: String,
        status: String,
        approvalStatus: String,
        riskLevel: String,
        verificationStatus: String,
        lastVerified: String,
        updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Query("SELECT COUNT(*) FROM platform_registry")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM platform_registry WHERE platformStatus = 'VERIFIED' OR approvalStatus = 'APPROVED'")
    fun observeVerifiedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM platform_registry WHERE platformStatus LIKE '%NEEDS REVIEW%' OR verificationStatus = 'NEEDS_REVIEW'")
    fun observeNeedsReviewCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM platform_registry WHERE riskLevel IN ('HIGH_RISK', 'SUSPICIOUS') OR approvalStatus = 'REJECTED_SCAM'")
    fun observeHighRiskCount(): Flow<Int>
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchDateMs DESC LIMIT 200")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY searchDateMs DESC LIMIT 200")
    suspend fun getSearchHistoryOnce(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SearchHistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SearchHistoryEntity)

    @Query("SELECT COUNT(*) FROM search_history WHERE error = ''")
    fun observeCompletedSearchCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM search_history WHERE error != ''")
    fun observeFailedSearchCount(): Flow<Int>
}

@Dao
interface TelegramDao {
    @Query("SELECT * FROM telegram_sources ORDER BY lastSyncMs DESC, channelHandleOrId ASC")
    fun observeSources(): Flow<List<TelegramSourceEntity>>

    @Query("SELECT * FROM telegram_sources ORDER BY lastSyncMs DESC, channelHandleOrId ASC")
    suspend fun getSourcesOnce(): List<TelegramSourceEntity>

    @Query("SELECT * FROM telegram_sources WHERE sourceId = :sourceId LIMIT 1")
    suspend fun findSource(sourceId: String): TelegramSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: TelegramSourceEntity)

    @Query("DELETE FROM telegram_sources WHERE sourceId = :sourceId")
    suspend fun deleteSource(sourceId: String)

    @Query("SELECT * FROM telegram_posts ORDER BY fetchedAtMs DESC LIMIT 250")
    fun observePosts(): Flow<List<TelegramPostEntity>>

    @Query("SELECT * FROM telegram_posts ORDER BY fetchedAtMs DESC LIMIT 250")
    suspend fun getPostsOnce(): List<TelegramPostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPosts(posts: List<TelegramPostEntity>)

    @Query("SELECT COUNT(*) FROM telegram_posts WHERE processed = 1")
    fun observeProcessedPostsCount(): Flow<Int>
}

@Dao
interface YouTubeDao {
    @Query("SELECT * FROM youtube_findings ORDER BY createdAtMs DESC")
    fun observeFindings(): Flow<List<YouTubeFindingEntity>>

    @Query("SELECT * FROM youtube_findings ORDER BY createdAtMs DESC")
    suspend fun getFindingsOnce(): List<YouTubeFindingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinding(entity: YouTubeFindingEntity)
}

@Dao
interface WorkTaskDao {
    @Query("SELECT * FROM work_tasks ORDER BY updatedAtMs DESC")
    fun observeTasks(): Flow<List<WorkTaskEntity>>

    @Query("SELECT * FROM work_tasks ORDER BY updatedAtMs DESC")
    suspend fun getTasksOnce(): List<WorkTaskEntity>

    @Query("SELECT * FROM work_tasks WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): WorkTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(entity: WorkTaskEntity)
}

@Dao
interface ResearchLogDao {
    @Query("SELECT * FROM research_logs ORDER BY executedAtMs DESC LIMIT 100")
    fun observeLogs(): Flow<List<ResearchLogEntity>>

    @Query("SELECT * FROM research_logs ORDER BY executedAtMs DESC LIMIT 100")
    suspend fun getLogsOnce(): List<ResearchLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entity: ResearchLogEntity)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAtMs ASC LIMIT 250")
    fun observeThread(threadId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAtMs ASC LIMIT 500")
    suspend fun getAllMessagesOnce(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(entity: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ChatMessageEntity>)

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId")
    suspend fun clearThread(threadId: String)
}

@Dao
interface AiMemoryDao {
    @Query("SELECT * FROM ai_memories ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observeMemories(): Flow<List<AiMemoryEntity>>

    @Query("SELECT * FROM ai_memories ORDER BY isPinned DESC, updatedAtMs DESC")
    suspend fun getMemoriesOnce(): List<AiMemoryEntity>

    @Query("SELECT * FROM ai_memories WHERE isActive = 1 ORDER BY isPinned DESC, updatedAtMs DESC")
    suspend fun getActiveMemoriesOnce(): List<AiMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(entity: AiMemoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AiMemoryEntity>)

    @Query("DELETE FROM ai_memories WHERE id = :id")
    suspend fun deleteMemory(id: String)
}

@Dao
interface AgentOrchestrationDao {
    @Query("SELECT * FROM agent_tasks ORDER BY updatedAtMs DESC LIMIT 150")
    fun observeAgentTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks ORDER BY updatedAtMs DESC LIMIT 150")
    suspend fun getAgentTasksOnce(): List<AgentTaskEntity>

    @Query("SELECT * FROM agent_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun findTask(taskId: String): AgentTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(entity: AgentTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(entities: List<AgentTaskEntity>)

    @Query("SELECT * FROM agent_handoff_logs ORDER BY createdAtMs DESC LIMIT 150")
    fun observeHandoffLogs(): Flow<List<AgentHandoffLogEntity>>

    @Query("SELECT * FROM agent_handoff_logs ORDER BY createdAtMs DESC LIMIT 150")
    suspend fun getHandoffLogsOnce(): List<AgentHandoffLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHandoff(entity: AgentHandoffLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHandoffs(entities: List<AgentHandoffLogEntity>)
}

@Dao
interface InstalledToolDao {
    @Query("SELECT * FROM installed_tools ORDER BY displayName ASC")
    fun observeInstalledTools(): Flow<List<InstalledToolEntity>>

    @Query("SELECT * FROM installed_tools ORDER BY displayName ASC")
    suspend fun getInstalledToolsOnce(): List<InstalledToolEntity>

    @Query("SELECT * FROM installed_tools WHERE toolId = :toolId LIMIT 1")
    suspend fun findTool(toolId: String): InstalledToolEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTool(entity: InstalledToolEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<InstalledToolEntity>)
}
