package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GlobalV4Dao {

    // 34 Global Marketplaces
    @Query("SELECT * FROM v4_global_marketplaces ORDER BY category ASC, name ASC")
    fun observeGlobalMarketplaces(): Flow<List<GlobalMarketplaceEntity>>

    @Query("SELECT * FROM v4_global_marketplaces ORDER BY category ASC, name ASC")
    suspend fun getGlobalMarketplacesOnce(): List<GlobalMarketplaceEntity>

    @Query("SELECT * FROM v4_global_marketplaces WHERE marketplaceId = :id LIMIT 1")
    suspend fun findGlobalMarketplace(id: String): GlobalMarketplaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalMarketplace(entity: GlobalMarketplaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalMarketplaces(entities: List<GlobalMarketplaceEntity>)

    // Worldwide Customer Discovery Opportunities
    @Query("SELECT * FROM v4_global_opportunities ORDER BY demandScore DESC, createdAtMs DESC")
    fun observeGlobalOpportunities(): Flow<List<GlobalMarketOpportunityEntity>>

    @Query("SELECT * FROM v4_global_opportunities ORDER BY demandScore DESC, createdAtMs DESC")
    suspend fun getGlobalOpportunitiesOnce(): List<GlobalMarketOpportunityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalOpportunity(entity: GlobalMarketOpportunityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalOpportunities(entities: List<GlobalMarketOpportunityEntity>)

    // Exchange Rates
    @Query("SELECT * FROM v4_exchange_rates ORDER BY currencyCode ASC")
    fun observeExchangeRates(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM v4_exchange_rates ORDER BY currencyCode ASC")
    suspend fun getExchangeRatesOnce(): List<ExchangeRateEntity>

    @Query("SELECT * FROM v4_exchange_rates WHERE currencyCode = :code LIMIT 1")
    suspend fun findExchangeRate(code: String): ExchangeRateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExchangeRates(entities: List<ExchangeRateEntity>)

    // Multilingual Localized Listings
    @Query("SELECT * FROM v4_localized_listings ORDER BY updatedAtMs DESC")
    fun observeLocalizedListings(): Flow<List<LocalizedProductListingEntity>>

    @Query("SELECT * FROM v4_localized_listings ORDER BY updatedAtMs DESC")
    suspend fun getLocalizedListingsOnce(): List<LocalizedProductListingEntity>

    @Query("SELECT * FROM v4_localized_listings WHERE listingId = :id LIMIT 1")
    suspend fun findLocalizedListing(id: String): LocalizedProductListingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalizedListing(entity: LocalizedProductListingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalizedListings(entities: List<LocalizedProductListingEntity>)

    // Global Multi-Currency Orders & Subscriptions
    @Query("SELECT * FROM v4_global_orders ORDER BY createdAtMs DESC")
    fun observeGlobalOrders(): Flow<List<GlobalOrderEntity>>

    @Query("SELECT * FROM v4_global_orders ORDER BY createdAtMs DESC")
    suspend fun getGlobalOrdersOnce(): List<GlobalOrderEntity>

    @Query("SELECT * FROM v4_global_orders WHERE orderId = :id LIMIT 1")
    suspend fun findGlobalOrder(id: String): GlobalOrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalOrder(entity: GlobalOrderEntity)

    // Multilingual Global Support Tickets
    @Query("SELECT * FROM v4_global_support_tickets ORDER BY updatedAtMs DESC")
    fun observeGlobalSupportTickets(): Flow<List<GlobalSupportTicketEntity>>

    @Query("SELECT * FROM v4_global_support_tickets ORDER BY updatedAtMs DESC")
    suspend fun getGlobalSupportTicketsOnce(): List<GlobalSupportTicketEntity>

    @Query("SELECT * FROM v4_global_support_tickets WHERE ticketId = :id LIMIT 1")
    suspend fun findGlobalSupportTicket(id: String): GlobalSupportTicketEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalSupportTicket(entity: GlobalSupportTicketEntity)

    // International Compliance Audits
    @Query("SELECT * FROM v4_global_compliance_audits ORDER BY createdAtMs DESC")
    fun observeGlobalComplianceAudits(): Flow<List<GlobalComplianceAuditEntity>>

    @Query("SELECT * FROM v4_global_compliance_audits ORDER BY createdAtMs DESC")
    suspend fun getGlobalComplianceAuditsOnce(): List<GlobalComplianceAuditEntity>

    @Query("SELECT * FROM v4_global_compliance_audits WHERE auditId = :id LIMIT 1")
    suspend fun findGlobalComplianceAudit(id: String): GlobalComplianceAuditEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlobalComplianceAudit(entity: GlobalComplianceAuditEntity)
}
