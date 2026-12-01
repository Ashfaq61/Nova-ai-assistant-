package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlatformRegistryEntity::class,
        SearchHistoryEntity::class,
        TelegramSourceEntity::class,
        TelegramPostEntity::class,
        YouTubeFindingEntity::class,
        WorkTaskEntity::class,
        ResearchLogEntity::class,
        ChatMessageEntity::class,
        AiMemoryEntity::class,
        AgentTaskEntity::class,
        AgentHandoffLogEntity::class,
        InstalledToolEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformRegistryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun telegramDao(): TelegramDao
    abstract fun youTubeDao(): YouTubeDao
    abstract fun workTaskDao(): WorkTaskDao
    abstract fun researchLogDao(): ResearchLogDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun aiMemoryDao(): AiMemoryDao
    abstract fun agentOrchestrationDao(): AgentOrchestrationDao
    abstract fun installedToolDao(): InstalledToolDao

    companion object {
        const val DB_NAME = "nova_research_registry.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` TEXT NOT NULL,
                        `threadId` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `toolUsed` TEXT NOT NULL,
                        `requiresApproval` INTEGER NOT NULL,
                        `approvalStatus` TEXT NOT NULL,
                        `proposedActionJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_threadId` ON `chat_messages` (`threadId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_createdAtMs` ON `chat_messages` (`createdAtMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_memories` (
                        `id` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `memoryKey` TEXT NOT NULL,
                        `memoryValue` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_memories_memoryKey` ON `ai_memories` (`memoryKey`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_tasks` (
                        `taskId` TEXT NOT NULL,
                        `goalId` TEXT NOT NULL,
                        `assignedAgent` TEXT NOT NULL,
                        `delegatedBy` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `inputPayload` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `resultSummary` TEXT NOT NULL,
                        `verificationPassed` INTEGER NOT NULL,
                        `verificationNotes` TEXT NOT NULL,
                        `requiresApproval` INTEGER NOT NULL,
                        `approvedByUser` INTEGER NOT NULL,
                        `errorDetails` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`taskId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_tasks_goalId` ON `agent_tasks` (`goalId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_tasks_status` ON `agent_tasks` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_handoff_logs` (
                        `id` TEXT NOT NULL,
                        `goalId` TEXT NOT NULL,
                        `fromAgent` TEXT NOT NULL,
                        `toAgent` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_handoff_logs_goalId` ON `agent_handoff_logs` (`goalId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installed_tools` (
                        `toolId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `installed` INTEGER NOT NULL,
                        `installedVersion` TEXT NOT NULL,
                        `lastCheckStatus` TEXT NOT NULL,
                        `lastCheckDetails` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`toolId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        @Volatile
        private var instance: NovaDatabase? = null

        fun getInstance(context: Context): NovaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    DB_NAME,
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
