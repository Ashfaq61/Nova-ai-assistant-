package com.example.data.local

import com.example.data.local.db.AiProviderConfigEntity
import com.example.data.local.db.BrowserSessionLogEntity
import com.example.data.local.db.BusinessV3Dao
import com.example.data.local.db.ClientCrmEntity
import com.example.data.local.db.CompanyAgentEntity
import com.example.data.local.db.DigitalProductEntity
import com.example.data.local.db.EarningOpportunityEntity
import com.example.data.local.db.FinancialOrderEntity
import com.example.data.local.db.FreelanceJobEntity
import com.example.data.local.db.GitHubRepoDiscoveryEntity
import com.example.data.local.db.HuggingFaceModelEntity
import com.example.data.local.db.MarketingCampaignEntity
import com.example.data.local.db.SupportTicketEntity
import org.json.JSONArray
import org.json.JSONObject

object BusinessV3BackupCodec {

    suspend fun appendV3ToRoot(root: JSONObject, dao: BusinessV3Dao): Int {
        val providers = dao.getAiProvidersOnce()
        val opps = dao.getOpportunitiesOnce()
        val repos = dao.getGitHubReposOnce()
        val models = dao.getHuggingFaceModelsOnce()
        val agents = dao.getCompanyAgentsOnce()
        val products = dao.getDigitalProductsOnce()
        val jobs = dao.getFreelanceJobsOnce()
        val clients = dao.getClientCrmOnce()
        val orders = dao.getFinancialOrdersOnce()
        val campaigns = dao.getMarketingCampaignsOnce()
        val tickets = dao.getSupportTicketsOnce()
        val browsers = dao.getBrowserSessionsOnce()

        root.put("v3AiProviders", JSONArray().apply { providers.forEach { put(it.toJson()) } })
        root.put("v3Opportunities", JSONArray().apply { opps.forEach { put(it.toJson()) } })
        root.put("v3GitHubRepos", JSONArray().apply { repos.forEach { put(it.toJson()) } })
        root.put("v3HfModels", JSONArray().apply { models.forEach { put(it.toJson()) } })
        root.put("v3CompanyAgents", JSONArray().apply { agents.forEach { put(it.toJson()) } })
        root.put("v3DigitalProducts", JSONArray().apply { products.forEach { put(it.toJson()) } })
        root.put("v3FreelanceJobs", JSONArray().apply { jobs.forEach { put(it.toJson()) } })
        root.put("v3ClientCrm", JSONArray().apply { clients.forEach { put(it.toJson()) } })
        root.put("v3FinancialOrders", JSONArray().apply { orders.forEach { put(it.toJson()) } })
        root.put("v3MarketingCampaigns", JSONArray().apply { campaigns.forEach { put(it.toJson()) } })
        root.put("v3SupportTickets", JSONArray().apply { tickets.forEach { put(it.toJson()) } })
        root.put("v3BrowserSessions", JSONArray().apply { browsers.forEach { put(it.toJson()) } })

        return providers.size + opps.size + repos.size + models.size + agents.size +
            products.size + jobs.size + clients.size + orders.size + campaigns.size +
            tickets.size + browsers.size
    }

    suspend fun restoreV3FromRoot(root: JSONObject, dao: BusinessV3Dao): Pair<Int, Int> {
        var tables = 0
        var count = 0

        root.optJSONArray("v3AiProviders")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toAiProvider()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertAiProviders(list)
            count += list.size
        }
        root.optJSONArray("v3Opportunities")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toOpportunity()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertOpportunities(list)
            count += list.size
        }
        root.optJSONArray("v3GitHubRepos")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toGitHubRepo()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertGitHubRepos(list)
            count += list.size
        }
        root.optJSONArray("v3HfModels")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toHfModel()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertHuggingFaceModels(list)
            count += list.size
        }
        root.optJSONArray("v3CompanyAgents")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toCompanyAgent()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertCompanyAgents(list)
            count += list.size
        }
        root.optJSONArray("v3DigitalProducts")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toDigitalProduct()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertDigitalProducts(list)
            count += list.size
        }
        root.optJSONArray("v3FreelanceJobs")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toFreelanceJob()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertFreelanceJobs(list)
            count += list.size
        }
        root.optJSONArray("v3ClientCrm")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toClientCrm()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertClientsCrm(list)
            count += list.size
        }
        root.optJSONArray("v3FinancialOrders")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toFinancialOrder()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertFinancialOrders(list)
            count += list.size
        }
        root.optJSONArray("v3MarketingCampaigns")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toMarketingCampaign()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertMarketingCampaigns(list)
            count += list.size
        }
        root.optJSONArray("v3SupportTickets")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toSupportTicket()?.let(::add) }
            if (list.isNotEmpty()) dao.upsertSupportTickets(list)
            count += list.size
        }
        root.optJSONArray("v3BrowserSessions")?.let { arr ->
            tables++
            val list = buildList { for (i in 0 until arr.length()) arr.optJSONObject(i)?.toBrowserSession()?.let(::add) }
            if (list.isNotEmpty()) dao.insertBrowserSessions(list)
            count += list.size
        }
        return tables to count
    }
}

private fun AiProviderConfigEntity.toJson() = JSONObject().apply {
    put("providerId", providerId)
    put("displayName", displayName)
    put("baseUrl", baseUrl)
    put("modelName", modelName)
    put("priorityOrder", priorityOrder)
    put("enabled", enabled)
    put("lastStatus", lastStatus)
    put("lastLatencyMs", lastLatencyMs)
    put("totalTokensUsed", totalTokensUsed)
    put("estimatedCostUsd", estimatedCostUsd)
    put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toAiProvider(): AiProviderConfigEntity? {
    val id = optString("providerId")
    if (id.isBlank()) return null
    return AiProviderConfigEntity(
        providerId = id,
        displayName = optString("displayName", id),
        baseUrl = optString("baseUrl"),
        modelName = optString("modelName"),
        priorityOrder = optInt("priorityOrder", 10),
        enabled = optBoolean("enabled", true),
        lastStatus = optString("lastStatus"),
        lastLatencyMs = optLong("lastLatencyMs", 0L),
        totalTokensUsed = optLong("totalTokensUsed", 0L),
        estimatedCostUsd = optDouble("estimatedCostUsd", 0.0),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun EarningOpportunityEntity.toJson() = JSONObject().apply {
    put("id", id); put("categoryCode", categoryCode); put("categoryName", categoryName)
    put("title", title); put("description", description); put("sourceType", sourceType)
    put("sourceUrl", sourceUrl); put("demandScore", demandScore); put("competitionScore", competitionScore)
    put("startupCostUsd", startupCostUsd); put("marginScore", marginScore)
    put("pakistanEligible", pakistanEligible); put("riskLevel", riskLevel); put("scamFlags", scamFlags)
    put("status", status); put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toOpportunity(): EarningOpportunityEntity? {
    val id = optString("id")
    if (id.isBlank()) return null
    return EarningOpportunityEntity(
        id = id,
        categoryCode = optString("categoryCode", "K"),
        categoryName = optString("categoryName", "Other"),
        title = optString("title"),
        description = optString("description"),
        sourceType = optString("sourceType"),
        sourceUrl = optString("sourceUrl"),
        demandScore = optInt("demandScore", 50),
        competitionScore = optInt("competitionScore", 50),
        startupCostUsd = optDouble("startupCostUsd", 0.0),
        marginScore = optInt("marginScore", 50),
        pakistanEligible = optBoolean("pakistanEligible", true),
        riskLevel = optString("riskLevel", "LOW"),
        scamFlags = optString("scamFlags"),
        status = optString("status", "DISCOVERED"),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun GitHubRepoDiscoveryEntity.toJson() = JSONObject().apply {
    put("fullName", fullName); put("displayName", displayName); put("roleInNova", roleInNova)
    put("description", description); put("stars", stars); put("forks", forks)
    put("licenseName", licenseName); put("defaultBranch", defaultBranch); put("latestReleaseTag", latestReleaseTag)
    put("htmlUrl", htmlUrl); put("language", language); put("securityNotes", securityNotes)
    put("compatibilityNotes", compatibilityNotes); put("integrationStatus", integrationStatus)
    put("lastSyncedMs", lastSyncedMs)
}

private fun JSONObject.toGitHubRepo(): GitHubRepoDiscoveryEntity? {
    val full = optString("fullName")
    if (full.isBlank()) return null
    return GitHubRepoDiscoveryEntity(
        fullName = full,
        displayName = optString("displayName", full),
        roleInNova = optString("roleInNova"),
        description = optString("description"),
        stars = optInt("stars", 0),
        forks = optInt("forks", 0),
        licenseName = optString("licenseName"),
        defaultBranch = optString("defaultBranch", "main"),
        latestReleaseTag = optString("latestReleaseTag"),
        htmlUrl = optString("htmlUrl"),
        language = optString("language"),
        securityNotes = optString("securityNotes"),
        compatibilityNotes = optString("compatibilityNotes"),
        integrationStatus = optString("integrationStatus", "EVALUATED_LIVE"),
        lastSyncedMs = optLong("lastSyncedMs", System.currentTimeMillis()),
    )
}

private fun HuggingFaceModelEntity.toJson() = JSONObject().apply {
    put("modelId", modelId); put("taskCategory", taskCategory); put("downloads", downloads)
    put("likes", likes); put("licenseName", licenseName); put("inferenceReady", inferenceReady)
    put("hardwareTier", hardwareTier); put("recommendedUse", recommendedUse)
    put("evaluationNotes", evaluationNotes); put("lastSyncedMs", lastSyncedMs)
}

private fun JSONObject.toHfModel(): HuggingFaceModelEntity? {
    val id = optString("modelId")
    if (id.isBlank()) return null
    return HuggingFaceModelEntity(
        modelId = id,
        taskCategory = optString("taskCategory"),
        downloads = optLong("downloads", 0L),
        likes = optInt("likes", 0),
        licenseName = optString("licenseName"),
        inferenceReady = optBoolean("inferenceReady", false),
        hardwareTier = optString("hardwareTier"),
        recommendedUse = optString("recommendedUse"),
        evaluationNotes = optString("evaluationNotes"),
        lastSyncedMs = optLong("lastSyncedMs", System.currentTimeMillis()),
    )
}

private fun CompanyAgentEntity.toJson() = JSONObject().apply {
    put("roleId", roleId); put("displayName", displayName); put("department", department)
    put("mission", mission); put("status", status); put("currentTask", currentTask)
    put("sharedContextNotes", sharedContextNotes); put("executionCount", executionCount)
    put("totalTokensUsed", totalTokensUsed); put("lastRunMs", lastRunMs)
}

private fun JSONObject.toCompanyAgent(): CompanyAgentEntity? {
    val id = optString("roleId")
    if (id.isBlank()) return null
    return CompanyAgentEntity(
        roleId = id,
        displayName = optString("displayName", id),
        department = optString("department"),
        mission = optString("mission"),
        status = optString("status", "IDLE"),
        currentTask = optString("currentTask"),
        sharedContextNotes = optString("sharedContextNotes"),
        executionCount = optInt("executionCount", 0),
        totalTokensUsed = optLong("totalTokensUsed", 0L),
        lastRunMs = optLong("lastRunMs", 0L),
    )
}

private fun DigitalProductEntity.toJson() = JSONObject().apply {
    put("productId", productId); put("opportunityId", opportunityId); put("title", title)
    put("category", category); put("summary", summary); put("currentStep", currentStep)
    put("stepLabel", stepLabel); put("specMarkdown", specMarkdown)
    put("artifactDirectory", artifactDirectory); put("generatedFilesCsv", generatedFilesCsv)
    put("qaReport", qaReport); put("qaPassed", qaPassed); put("priceUsd", priceUsd)
    put("targetPlatform", targetPlatform); put("listingUrl", listingUrl)
    put("listingStatus", listingStatus); put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toDigitalProduct(): DigitalProductEntity? {
    val id = optString("productId")
    if (id.isBlank()) return null
    return DigitalProductEntity(
        productId = id,
        opportunityId = optString("opportunityId"),
        title = optString("title"),
        category = optString("category"),
        summary = optString("summary"),
        currentStep = optInt("currentStep", 1),
        stepLabel = optString("stepLabel"),
        specMarkdown = optString("specMarkdown"),
        artifactDirectory = optString("artifactDirectory"),
        generatedFilesCsv = optString("generatedFilesCsv"),
        qaReport = optString("qaReport"),
        qaPassed = optBoolean("qaPassed", false),
        priceUsd = optDouble("priceUsd", 0.0),
        targetPlatform = optString("targetPlatform"),
        listingUrl = optString("listingUrl"),
        listingStatus = optString("listingStatus", "BUILDING"),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun FreelanceJobEntity.toJson() = JSONObject().apply {
    put("jobId", jobId); put("platform", platform); put("title", title)
    put("clientInfo", clientInfo); put("budgetText", budgetText); put("budgetUsd", budgetUsd)
    put("pakistanEligible", pakistanEligible); put("scamFlags", scamFlags)
    put("feasibilityScore", feasibilityScore); put("proposalDraft", proposalDraft)
    put("deliverableNotes", deliverableNotes); put("status", status)
    put("sourceUrl", sourceUrl); put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toFreelanceJob(): FreelanceJobEntity? {
    val id = optString("jobId")
    if (id.isBlank()) return null
    return FreelanceJobEntity(
        jobId = id,
        platform = optString("platform"),
        title = optString("title"),
        clientInfo = optString("clientInfo"),
        budgetText = optString("budgetText"),
        budgetUsd = optDouble("budgetUsd", 0.0),
        pakistanEligible = optBoolean("pakistanEligible", true),
        scamFlags = optString("scamFlags"),
        feasibilityScore = optInt("feasibilityScore", 50),
        proposalDraft = optString("proposalDraft"),
        deliverableNotes = optString("deliverableNotes"),
        status = optString("status", "DISCOVERED"),
        sourceUrl = optString("sourceUrl"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun ClientCrmEntity.toJson() = JSONObject().apply {
    put("clientId", clientId); put("nameOrHandle", nameOrHandle); put("organization", organization)
    put("emailOrContact", emailOrContact); put("leadSource", leadSource)
    put("consentGranted", consentGranted); put("complianceNote", complianceNote)
    put("stage", stage); put("outreachDraft", outreachDraft)
    put("followUpNote", followUpNote); put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toClientCrm(): ClientCrmEntity? {
    val id = optString("clientId")
    if (id.isBlank()) return null
    return ClientCrmEntity(
        clientId = id,
        nameOrHandle = optString("nameOrHandle"),
        organization = optString("organization"),
        emailOrContact = optString("emailOrContact"),
        leadSource = optString("leadSource"),
        consentGranted = optBoolean("consentGranted", false),
        complianceNote = optString("complianceNote"),
        stage = optString("stage", "NEW_LEAD"),
        outreachDraft = optString("outreachDraft"),
        followUpNote = optString("followUpNote"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun FinancialOrderEntity.toJson() = JSONObject().apply {
    put("orderId", orderId); put("productId", productId); put("productTitle", productTitle)
    put("platform", platform); put("grossAmountUsd", grossAmountUsd)
    put("platformFeeUsd", platformFeeUsd); put("aiExpenseUsd", aiExpenseUsd)
    put("netProfitUsd", netProfitUsd); put("currency", currency)
    put("paymentMode", paymentMode); put("externalTransactionId", externalTransactionId)
    put("webhookVerified", webhookVerified); put("status", status); put("createdAtMs", createdAtMs)
}

private fun JSONObject.toFinancialOrder(): FinancialOrderEntity? {
    val id = optString("orderId")
    if (id.isBlank()) return null
    return FinancialOrderEntity(
        orderId = id,
        productId = optString("productId"),
        productTitle = optString("productTitle"),
        platform = optString("platform"),
        grossAmountUsd = optDouble("grossAmountUsd", 0.0),
        platformFeeUsd = optDouble("platformFeeUsd", 0.0),
        aiExpenseUsd = optDouble("aiExpenseUsd", 0.0),
        netProfitUsd = optDouble("netProfitUsd", 0.0),
        currency = optString("currency", "USD"),
        paymentMode = optString("paymentMode", "SANDBOX_VERIFIED"),
        externalTransactionId = optString("externalTransactionId"),
        webhookVerified = optBoolean("webhookVerified", false),
        status = optString("status", "PENDING"),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
    )
}

private fun MarketingCampaignEntity.toJson() = JSONObject().apply {
    put("campaignId", campaignId); put("campaignType", campaignType); put("title", title)
    put("targetChannel", targetChannel); put("affiliateProgram", affiliateProgram)
    put("destinationUrl", destinationUrl); put("contentDraft", contentDraft)
    put("seoKeywords", seoKeywords); put("approvalStatus", approvalStatus)
    put("clicksOrConversionsNote", clicksOrConversionsNote); put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toMarketingCampaign(): MarketingCampaignEntity? {
    val id = optString("campaignId")
    if (id.isBlank()) return null
    return MarketingCampaignEntity(
        campaignId = id,
        campaignType = optString("campaignType"),
        title = optString("title"),
        targetChannel = optString("targetChannel"),
        affiliateProgram = optString("affiliateProgram"),
        destinationUrl = optString("destinationUrl"),
        contentDraft = optString("contentDraft"),
        seoKeywords = optString("seoKeywords"),
        approvalStatus = optString("approvalStatus", "DRAFT"),
        clicksOrConversionsNote = optString("clicksOrConversionsNote"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun SupportTicketEntity.toJson() = JSONObject().apply {
    put("ticketId", ticketId); put("customerName", customerName); put("sourceChannel", sourceChannel)
    put("subject", subject); put("customerMessage", customerMessage)
    put("aiSuggestedReply", aiSuggestedReply); put("faqMatched", faqMatched)
    put("refundRequested", refundRequested); put("status", status); put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toSupportTicket(): SupportTicketEntity? {
    val id = optString("ticketId")
    if (id.isBlank()) return null
    return SupportTicketEntity(
        ticketId = id,
        customerName = optString("customerName"),
        sourceChannel = optString("sourceChannel"),
        subject = optString("subject"),
        customerMessage = optString("customerMessage"),
        aiSuggestedReply = optString("aiSuggestedReply"),
        faqMatched = optString("faqMatched"),
        refundRequested = optBoolean("refundRequested", false),
        status = optString("status", "OPEN"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun BrowserSessionLogEntity.toJson() = JSONObject().apply {
    put("sessionId", sessionId); put("url", url); put("domain", domain)
    put("allowlisted", allowlisted); put("status", status); put("pageTitle", pageTitle)
    put("extractedSummary", extractedSummary); put("authOrCaptchaDetected", authOrCaptchaDetected)
    put("createdAtMs", createdAtMs)
}

private fun JSONObject.toBrowserSession(): BrowserSessionLogEntity? {
    val id = optString("sessionId")
    if (id.isBlank()) return null
    return BrowserSessionLogEntity(
        sessionId = id,
        url = optString("url"),
        domain = optString("domain"),
        allowlisted = optBoolean("allowlisted", false),
        status = optString("status"),
        pageTitle = optString("pageTitle"),
        extractedSummary = optString("extractedSummary"),
        authOrCaptchaDetected = optBoolean("authOrCaptchaDetected", false),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
    )
}
