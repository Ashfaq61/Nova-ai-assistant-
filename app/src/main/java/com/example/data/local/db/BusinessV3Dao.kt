package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BusinessV3Dao {

    // AI Providers
    @Query("SELECT * FROM v3_ai_providers ORDER BY priorityOrder ASC")
    fun observeAiProviders(): Flow<List<AiProviderConfigEntity>>

    @Query("SELECT * FROM v3_ai_providers ORDER BY priorityOrder ASC")
    suspend fun getAiProvidersOnce(): List<AiProviderConfigEntity>

    @Query("SELECT * FROM v3_ai_providers WHERE providerId = :id LIMIT 1")
    suspend fun findAiProvider(id: String): AiProviderConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiProvider(entity: AiProviderConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiProviders(entities: List<AiProviderConfigEntity>)

    // Dynamic Earning Opportunities
    @Query("SELECT * FROM v3_earning_opportunities ORDER BY marginScore DESC, updatedAtMs DESC")
    fun observeOpportunities(): Flow<List<EarningOpportunityEntity>>

    @Query("SELECT * FROM v3_earning_opportunities ORDER BY marginScore DESC, updatedAtMs DESC")
    suspend fun getOpportunitiesOnce(): List<EarningOpportunityEntity>

    @Query("SELECT * FROM v3_earning_opportunities WHERE id = :id LIMIT 1")
    suspend fun findOpportunity(id: String): EarningOpportunityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOpportunity(entity: EarningOpportunityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOpportunities(entities: List<EarningOpportunityEntity>)

    @Query("DELETE FROM v3_earning_opportunities WHERE id = :id")
    suspend fun deleteOpportunity(id: String)

    // GitHub Discovery
    @Query("SELECT * FROM v3_github_repos ORDER BY stars DESC, lastSyncedMs DESC")
    fun observeGitHubRepos(): Flow<List<GitHubRepoDiscoveryEntity>>

    @Query("SELECT * FROM v3_github_repos ORDER BY stars DESC, lastSyncedMs DESC")
    suspend fun getGitHubReposOnce(): List<GitHubRepoDiscoveryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGitHubRepo(entity: GitHubRepoDiscoveryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGitHubRepos(entities: List<GitHubRepoDiscoveryEntity>)

    // Hugging Face Models
    @Query("SELECT * FROM v3_hf_models ORDER BY downloads DESC, likes DESC")
    fun observeHuggingFaceModels(): Flow<List<HuggingFaceModelEntity>>

    @Query("SELECT * FROM v3_hf_models ORDER BY downloads DESC, likes DESC")
    suspend fun getHuggingFaceModelsOnce(): List<HuggingFaceModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHuggingFaceModel(entity: HuggingFaceModelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHuggingFaceModels(entities: List<HuggingFaceModelEntity>)

    // 26 Company AI Agents
    @Query("SELECT * FROM v3_company_agents ORDER BY department ASC, displayName ASC")
    fun observeCompanyAgents(): Flow<List<CompanyAgentEntity>>

    @Query("SELECT * FROM v3_company_agents ORDER BY department ASC, displayName ASC")
    suspend fun getCompanyAgentsOnce(): List<CompanyAgentEntity>

    @Query("SELECT * FROM v3_company_agents WHERE roleId = :roleId LIMIT 1")
    suspend fun findCompanyAgent(roleId: String): CompanyAgentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanyAgent(entity: CompanyAgentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanyAgents(entities: List<CompanyAgentEntity>)

    // Product Factory
    @Query("SELECT * FROM v3_digital_products ORDER BY updatedAtMs DESC")
    fun observeDigitalProducts(): Flow<List<DigitalProductEntity>>

    @Query("SELECT * FROM v3_digital_products ORDER BY updatedAtMs DESC")
    suspend fun getDigitalProductsOnce(): List<DigitalProductEntity>

    @Query("SELECT * FROM v3_digital_products WHERE productId = :id LIMIT 1")
    suspend fun findDigitalProduct(id: String): DigitalProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDigitalProduct(entity: DigitalProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDigitalProducts(entities: List<DigitalProductEntity>)

    // Freelance Jobs
    @Query("SELECT * FROM v3_freelance_jobs ORDER BY feasibilityScore DESC, updatedAtMs DESC")
    fun observeFreelanceJobs(): Flow<List<FreelanceJobEntity>>

    @Query("SELECT * FROM v3_freelance_jobs ORDER BY feasibilityScore DESC, updatedAtMs DESC")
    suspend fun getFreelanceJobsOnce(): List<FreelanceJobEntity>

    @Query("SELECT * FROM v3_freelance_jobs WHERE jobId = :id LIMIT 1")
    suspend fun findFreelanceJob(id: String): FreelanceJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFreelanceJob(entity: FreelanceJobEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFreelanceJobs(entities: List<FreelanceJobEntity>)

    // Client CRM
    @Query("SELECT * FROM v3_client_crm ORDER BY updatedAtMs DESC")
    fun observeClientCrm(): Flow<List<ClientCrmEntity>>

    @Query("SELECT * FROM v3_client_crm ORDER BY updatedAtMs DESC")
    suspend fun getClientCrmOnce(): List<ClientCrmEntity>

    @Query("SELECT * FROM v3_client_crm WHERE clientId = :id LIMIT 1")
    suspend fun findClientCrm(id: String): ClientCrmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClientCrm(entity: ClientCrmEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClientsCrm(entities: List<ClientCrmEntity>)

    // Financial Orders
    @Query("SELECT * FROM v3_financial_orders ORDER BY createdAtMs DESC")
    fun observeFinancialOrders(): Flow<List<FinancialOrderEntity>>

    @Query("SELECT * FROM v3_financial_orders ORDER BY createdAtMs DESC")
    suspend fun getFinancialOrdersOnce(): List<FinancialOrderEntity>

    @Query("SELECT * FROM v3_financial_orders WHERE orderId = :id LIMIT 1")
    suspend fun findFinancialOrder(id: String): FinancialOrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinancialOrder(entity: FinancialOrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinancialOrders(entities: List<FinancialOrderEntity>)

    // Marketing Campaigns & SEO & Affiliate
    @Query("SELECT * FROM v3_marketing_campaigns ORDER BY updatedAtMs DESC")
    fun observeMarketingCampaigns(): Flow<List<MarketingCampaignEntity>>

    @Query("SELECT * FROM v3_marketing_campaigns ORDER BY updatedAtMs DESC")
    suspend fun getMarketingCampaignsOnce(): List<MarketingCampaignEntity>

    @Query("SELECT * FROM v3_marketing_campaigns WHERE campaignId = :id LIMIT 1")
    suspend fun findMarketingCampaign(id: String): MarketingCampaignEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarketingCampaign(entity: MarketingCampaignEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarketingCampaigns(entities: List<MarketingCampaignEntity>)

    // Support Tickets
    @Query("SELECT * FROM v3_support_tickets ORDER BY updatedAtMs DESC")
    fun observeSupportTickets(): Flow<List<SupportTicketEntity>>

    @Query("SELECT * FROM v3_support_tickets ORDER BY updatedAtMs DESC")
    suspend fun getSupportTicketsOnce(): List<SupportTicketEntity>

    @Query("SELECT * FROM v3_support_tickets WHERE ticketId = :id LIMIT 1")
    suspend fun findSupportTicket(id: String): SupportTicketEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupportTicket(entity: SupportTicketEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupportTickets(entities: List<SupportTicketEntity>)

    // Browser Sandbox Sessions
    @Query("SELECT * FROM v3_browser_sessions ORDER BY createdAtMs DESC LIMIT 100")
    fun observeBrowserSessions(): Flow<List<BrowserSessionLogEntity>>

    @Query("SELECT * FROM v3_browser_sessions ORDER BY createdAtMs DESC LIMIT 100")
    suspend fun getBrowserSessionsOnce(): List<BrowserSessionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBrowserSession(entity: BrowserSessionLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBrowserSessions(entities: List<BrowserSessionLogEntity>)
}
