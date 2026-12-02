package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppUserPreferences
import com.example.data.local.AutonomyLevel
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.AgentHandoffLogEntity
import com.example.data.local.db.AgentTaskEntity
import com.example.data.local.db.AiProviderConfigEntity
import com.example.data.local.db.BrowserSessionLogEntity
import com.example.data.local.db.ClientCrmEntity
import com.example.data.local.db.CompanyAgentEntity
import com.example.data.local.db.DigitalProductEntity
import com.example.data.local.db.EarningOpportunityEntity
import com.example.data.local.db.FinancialOrderEntity
import com.example.data.local.db.FreelanceJobEntity
import com.example.data.local.db.GitHubRepoDiscoveryEntity
import com.example.data.local.db.HuggingFaceModelEntity
import com.example.data.local.db.MarketingCampaignEntity
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.SupportTicketEntity
import com.example.data.remote.GitHubAndHuggingFaceExplorerService
import com.example.domain.AiProviderId
import com.example.domain.Company26AgentCoordinator
import com.example.domain.CountryPricingBreakdown
import com.example.domain.FinanceSummarySnapshot
import com.example.domain.GlobalAiProductType
import com.example.domain.MultiProviderAiRouter
import com.example.domain.PaymentProviderAvailabilityReport
import com.example.domain.ProductFactoryAndCommerceEngine
import com.example.domain.ProviderHealthReport
import com.example.domain.UniversalBusinessEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BusinessEmpireUiState(
    val preferences: AppUserPreferences = AppUserPreferences(),
    val credentialsConfig: ResearchCredentialsConfig = ResearchCredentialsConfig(),
    val aiProviders: List<AiProviderConfigEntity> = emptyList(),
    val opportunities: List<EarningOpportunityEntity> = emptyList(),
    val githubRepos: List<GitHubRepoDiscoveryEntity> = emptyList(),
    val hfModels: List<HuggingFaceModelEntity> = emptyList(),
    val companyAgents: List<CompanyAgentEntity> = emptyList(),
    val agentTasks: List<AgentTaskEntity> = emptyList(),
    val handoffLogs: List<AgentHandoffLogEntity> = emptyList(),
    val products: List<DigitalProductEntity> = emptyList(),
    val freelanceJobs: List<FreelanceJobEntity> = emptyList(),
    val crmClients: List<ClientCrmEntity> = emptyList(),
    val financialOrders: List<FinancialOrderEntity> = emptyList(),
    val marketingCampaigns: List<MarketingCampaignEntity> = emptyList(),
    val supportTickets: List<SupportTicketEntity> = emptyList(),
    val browserSessions: List<BrowserSessionLogEntity> = emptyList(),
    val financeSummary: FinanceSummarySnapshot = FinanceSummarySnapshot(0.0, 0.0, 0.0, 0.0, 0.0, 0, 0),
    val providerProbes: Map<String, ProviderHealthReport> = emptyMap(),
    val globalState: GlobalV4StateSlice = GlobalV4StateSlice(),
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class BusinessEmpireViewModel(
    appContext: Context,
) : ViewModel() {

    private val context = appContext.applicationContext
    private val database = NovaDatabase.getInstance(context)
    private val dao = database.businessV3Dao()
    private val preferencesStore = AppPreferencesStore(context)
    private val credentialsStore = ResearchCredentialsStore(context)

    private val aiRouter = MultiProviderAiRouter(context, database, credentialsStore, preferencesStore)
    private val explorerService = GitHubAndHuggingFaceExplorerService(context, database)
    private val agentCoordinator = Company26AgentCoordinator(context, database, preferencesStore, aiRouter)
    private val factoryEngine = ProductFactoryAndCommerceEngine(context, database, credentialsStore, aiRouter)
    private val businessEngine = UniversalBusinessEngine(context, database, aiRouter)
    private val globalCoordinator = BusinessGlobalCoordinator(
        context = context,
        database = database,
        preferencesStore = preferencesStore,
        credentialsStore = credentialsStore,
        aiRouter = aiRouter,
        factoryEngine = factoryEngine,
    )

    private data class ActionSlice(
        val providerProbes: Map<String, ProviderHealthReport> = emptyMap(),
        val paymentProviderReports: List<PaymentProviderAvailabilityReport> = emptyList(),
        val latestPricingPreview: CountryPricingBreakdown? = null,
        val isBusy: Boolean = false,
        val busyLabel: String = "",
        val statusMessage: String? = null,
        val errorMessage: String? = null,
    )

    private val actionState = MutableStateFlow(ActionSlice())

    private val catalogFlow = combine(
        dao.observeAiProviders().catch { emit(emptyList()) },
        dao.observeOpportunities().catch { emit(emptyList()) },
        dao.observeGitHubRepos().catch { emit(emptyList()) },
        dao.observeHuggingFaceModels().catch { emit(emptyList()) },
        dao.observeCompanyAgents().catch { emit(emptyList()) },
    ) { prov, opps, repos, hf, agents ->
        CatalogSlice(prov, opps, repos, hf, agents)
    }

    private data class CatalogSlice(
        val providers: List<AiProviderConfigEntity>,
        val opps: List<EarningOpportunityEntity>,
        val repos: List<GitHubRepoDiscoveryEntity>,
        val hf: List<HuggingFaceModelEntity>,
        val agents: List<CompanyAgentEntity>,
    )

    private val opsFlow = combine(
        dao.observeDigitalProducts().catch { emit(emptyList()) },
        dao.observeFreelanceJobs().catch { emit(emptyList()) },
        dao.observeClientCrm().catch { emit(emptyList()) },
        dao.observeFinancialOrders().catch { emit(emptyList()) },
        dao.observeMarketingCampaigns().catch { emit(emptyList()) },
    ) { prods, jobs, crm, orders, mkt ->
        OpsSlice(prods, jobs, crm, orders, mkt)
    }

    private data class OpsSlice(
        val products: List<DigitalProductEntity>,
        val jobs: List<FreelanceJobEntity>,
        val crm: List<ClientCrmEntity>,
        val orders: List<FinancialOrderEntity>,
        val campaigns: List<MarketingCampaignEntity>,
    )

    private val metaFlow = combine(
        preferencesStore.preferencesFlow.catch { emit(AppUserPreferences()) },
        credentialsStore.configFlow.catch { emit(ResearchCredentialsConfig()) },
        database.agentOrchestrationDao().observeAgentTasks().catch { emit(emptyList()) },
        database.agentOrchestrationDao().observeHandoffLogs().catch { emit(emptyList()) },
        dao.observeSupportTickets().catch { emit(emptyList()) },
        dao.observeBrowserSessions().catch { emit(emptyList()) },
    ) { arr: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        MetaSlice(
            prefs = arr[0] as AppUserPreferences,
            creds = arr[1] as ResearchCredentialsConfig,
            tasks = arr[2] as List<AgentTaskEntity>,
            handoffs = arr[3] as List<AgentHandoffLogEntity>,
            tickets = arr[4] as List<SupportTicketEntity>,
            browsers = arr[5] as List<BrowserSessionLogEntity>,
        )
    }

    private data class MetaSlice(
        val prefs: AppUserPreferences,
        val creds: ResearchCredentialsConfig,
        val tasks: List<AgentTaskEntity>,
        val handoffs: List<AgentHandoffLogEntity>,
        val tickets: List<SupportTicketEntity>,
        val browsers: List<BrowserSessionLogEntity>,
    )

    val uiState: StateFlow<BusinessEmpireUiState> = combine(
        catalogFlow,
        opsFlow,
        metaFlow,
        globalCoordinator.globalTablesFlow,
        actionState,
    ) { cat, ops, meta, glob, act ->
        val aiSpend = cat.providers.sumOf { it.estimatedCostUsd }
        val publishedCount = ops.products.count { it.listingStatus == "PUBLISHED_LIVE" || it.listingStatus == "EXPORTED_BUNDLE" }
        val metrics = globalCoordinator.paymentEngine.computeWorldwideMetrics(
            marketplaces = glob.globalMarketplaces,
            opportunitiesCount = glob.globalOpportunities.size,
            publishedProductsCount = publishedCount,
            localizedListingsCount = glob.localizedListings.size,
            globalOrders = glob.globalOrders,
        )
        BusinessEmpireUiState(
            preferences = meta.prefs,
            credentialsConfig = meta.creds,
            aiProviders = cat.providers,
            opportunities = cat.opps,
            githubRepos = cat.repos,
            hfModels = cat.hf,
            companyAgents = cat.agents,
            agentTasks = meta.tasks,
            handoffLogs = meta.handoffs,
            products = ops.products,
            freelanceJobs = ops.jobs,
            crmClients = ops.crm,
            financialOrders = ops.orders,
            marketingCampaigns = ops.campaigns,
            supportTickets = meta.tickets,
            browserSessions = meta.browsers,
            financeSummary = factoryEngine.computeFinanceSummary(ops.orders, aiSpend),
            providerProbes = act.providerProbes,
            globalState = glob.copy(
                paymentProviderReports = act.paymentProviderReports,
                latestPricingPreview = act.latestPricingPreview,
                worldwideMetrics = metrics,
            ),
            isBusy = act.isBusy,
            busyLabel = act.busyLabel,
            statusMessage = act.statusMessage,
            errorMessage = act.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BusinessEmpireUiState(),
    )

    init {
        viewModelScope.launch {
            aiRouter.ensureDefaultProvidersSeeded()
            explorerService.ensureCuratedCatalogSeeded()
            agentCoordinator.ensureAll26AgentsRegistered()
            businessEngine.ensureDynamicOpportunitiesSeeded()
            globalCoordinator.bootstrapInitialCatalogAndRates()
            val payReports = globalCoordinator.evaluatePayments()
            actionState.update { it.copy(paymentProviderReports = payReports) }
        }
    }

    fun toggleEmergencyStop(activate: Boolean) {
        viewModelScope.launch {
            if (activate) {
                agentCoordinator.triggerEmergencyStop()
                actionState.update { it.copy(statusMessage = "GLOBAL EMERGENCY STOP ACTIVE — autonomous operations halted.") }
            } else {
                agentCoordinator.clearEmergencyStop()
                actionState.update { it.copy(statusMessage = "Emergency STOP cleared. Agents returned to IDLE.") }
            }
        }
    }

    fun setAutonomyLevel(level: AutonomyLevel) {
        viewModelScope.launch {
            preferencesStore.setAutonomyLevel(level)
            actionState.update { it.copy(statusMessage = "Autonomy level set to ${level.label}.") }
        }
    }

    fun runCeoMission(objective: String) {
        runBusy("Running CEO 26-Agent Mission...") {
            agentCoordinator.runCeoCompanyMission(objective).fold(
                onSuccess = { tasks ->
                    val pending = tasks.count { it.status == "AWAITING_APPROVAL" }
                    val done = tasks.count { it.status == "COMPLETED" }
                    "CEO Mission processed: $done completed, $pending awaiting owner approval."
                },
                onFailure = { throw it },
            )
        }
    }

    fun runAll26AgentsMission(objective: String) {
        runBusy("Running Full 26-Agent Organization Mission...") {
            agentCoordinator.runFull26AgentCompanyMission(objective).fold(
                onSuccess = { tasks ->
                    val pending = tasks.count { it.status == "AWAITING_APPROVAL" }
                    val done = tasks.count { it.status == "COMPLETED" }
                    "All 26 agents processed: $done completed, $pending awaiting owner approval."
                },
                onFailure = { throw it },
            )
        }
    }

    fun resolveAgentTask(taskId: String, approve: Boolean) {
        runBusy("Updating agent approval gate...") {
            agentCoordinator.approveAndRunPendingV3Task(taskId, approve).getOrThrow()
            if (approve) "Agent task approved & completed." else "Agent task rejected."
        }
    }

    fun discoverLiveOpportunities(focus: String) {
        runBusy("Scanning Remotive & RemoteOK live feeds...") {
            val (opps, jobs) = businessEngine.discoverLiveOpportunitiesAndFreelanceLeads(focus).getOrThrow()
            "Synced $opps earning opportunities and $jobs remote/freelance leads."
        }
    }

    fun addCustomOpportunity(code: String, categoryName: String, title: String, desc: String, costUsd: Double, pkOk: Boolean) {
        viewModelScope.launch {
            val opp = businessEngine.addCustomOpportunity(code, categoryName, title, desc, costUsd, pkOk)
            actionState.update { it.copy(statusMessage = "Added opportunity '${opp.title}' (${opp.status}).") }
        }
    }

    fun buildProductPackage(title: String, category: String, priceUsd: Double, targetPlatform: String) {
        runBusy("Building digital product artifacts & running QA...") {
            val res = factoryEngine.createAndBuildProductPackage(title, category, priceUsd, targetPlatform).getOrThrow()
            "Built ${res.createdFiles.size} files for '${res.product.title}' (QA=${if (res.qaPassed) "PASS" else "FAIL"})."
        }
    }

    fun publishProduct(productId: String, ownerApproved: Boolean) {
        runBusy("Verifying store listing / export package...") {
            val res = factoryEngine.publishOrExportProduct(productId, ownerApproved).getOrThrow()
            "Product status updated: ${res.listingStatus} — ${res.stepLabel}"
        }
    }

    fun exportProductZip(productId: String, uri: Uri) {
        runBusy("Exporting product ZIP package...") {
            val bytes = factoryEngine.exportProductZipToUri(productId, uri).getOrThrow()
            "Downloaded ZIP package ($bytes bytes) safely."
        }
    }

    fun loadProductPreview(productId: String, onLoaded: (Map<String, String>) -> Unit) {
        viewModelScope.launch {
            factoryEngine.readProductArtifactsPreview(productId).fold(
                onSuccess = { onLoaded(it) },
                onFailure = { err -> actionState.update { it.copy(errorMessage = err.message) } },
            )
        }
    }

    fun testStorefrontConnection(platform: String) {
        runBusy("Testing $platform API...") {
            factoryEngine.testStorefrontConnection(platform).getOrThrow()
        }
    }

    fun syncGitHubExplorer(query: String) {
        runBusy("Syncing 9 AI repos & GitHub trending...") {
            val repos = explorerService.syncCuratedAndTrendingGitHubRepos(query).getOrThrow()
            "Synced ${repos.size} GitHub repositories via live REST API."
        }
    }

    fun inspectCustomGitHubRepo(fullName: String) {
        runBusy("Inspecting $fullName on GitHub...") {
            val repo = explorerService.inspectSingleGitHubRepo(fullName).getOrThrow()
            "Inspected ${repo.fullName}: ${repo.stars} stars, license=${repo.licenseName}."
        }
    }

    fun syncHuggingFaceModels(query: String) {
        runBusy("Syncing Hugging Face Hub models...") {
            val models = explorerService.syncCuratedAndTrendingHfModels(query).getOrThrow()
            "Synced ${models.size} Hugging Face models with live downloads/likes."
        }
    }

    fun draftFreelanceProposal(jobId: String) {
        runBusy("Drafting tailored proposal...") {
            val job = businessEngine.draftProposalForFreelanceJob(jobId).getOrThrow()
            "Proposal drafted for '${job.title}' — waiting owner send approval."
        }
    }

    fun addCrmLead(name: String, org: String, contact: String, source: String, consent: Boolean) {
        viewModelScope.launch {
            val client = businessEngine.addCrmLeadWithComplianceDraft(name, org, contact, source, consent)
            actionState.update { it.copy(statusMessage = "CRM Lead '${client.nameOrHandle}' saved (${client.stage}).") }
        }
    }

    fun createMarketingCampaign(type: String, title: String, channel: String, affiliate: String, keywords: String) {
        runBusy("Generating compliant campaign draft...") {
            val c = businessEngine.createMarketingOrAffiliateCampaign(type, title, channel, affiliate, seoKeywords = keywords).getOrThrow()
            "Campaign '${c.title}' saved (${c.approvalStatus})."
        }
    }

    fun createSupportTicket(customer: String, channel: String, subject: String, msg: String) {
        runBusy("Triaging support ticket...") {
            val t = businessEngine.createAndResolveSupportTicket(customer, channel, subject, msg)
            "Support ticket triaged (${t.status}, FAQ=${t.faqMatched})."
        }
    }

    fun advanceCrmStage(clientId: String, stage: String) {
        viewModelScope.launch {
            businessEngine.updateCrmStage(clientId, stage).fold(
                onSuccess = { c -> actionState.update { it.copy(statusMessage = "CRM '${c.nameOrHandle}' moved to ${c.stage}.") } },
                onFailure = { e -> actionState.update { it.copy(errorMessage = e.message) } },
            )
        }
    }

    fun resolveSupportTicket(ticketId: String) {
        viewModelScope.launch {
            businessEngine.resolveSupportTicket(ticketId, "RESOLVED").fold(
                onSuccess = { t -> actionState.update { it.copy(statusMessage = "Support ticket '${t.subject}' marked RESOLVED.") } },
                onFailure = { e -> actionState.update { it.copy(errorMessage = e.message) } },
            )
        }
    }

    fun verifyPaymentGateway(gateway: String, productTitle: String, amountUsd: Double) {
        runBusy("Verifying $gateway gateway...") {
            val ord = factoryEngine.verifyPaymentGatewayOrRecordSandboxOrder(gateway, "", productTitle, amountUsd).getOrThrow()
            "${ord.platform} verified (${ord.paymentMode}): ${ord.externalTransactionId}"
        }
    }

    fun recordRefund(orderId: String) {
        viewModelScope.launch {
            factoryEngine.recordVerifiedRefund(orderId).fold(
                onSuccess = { actionState.update { s -> s.copy(statusMessage = "Order marked REFUNDED.") } },
                onFailure = { e -> actionState.update { s -> s.copy(errorMessage = e.message) } },
            )
        }
    }

    fun inspectBrowserUrl(url: String) {
        runBusy("Inspecting allowlisted URL...") {
            val res = businessEngine.inspectAllowlistedUrl(url).getOrThrow()
            "${res.status}: ${res.pageTitle}"
        }
    }

    fun saveAiProvidersAndBudget(
        selectedProviderId: String,
        fallbackEnabled: Boolean,
        spendLimitUsd: Double,
        openAiKey: String?,
        openAiBaseUrl: String?,
        openAiModel: String?,
        openRouterKey: String?,
        openRouterModel: String?,
        groqKey: String?,
        groqModel: String?,
        hfToken: String?,
        hfModel: String?,
        ollamaUrl: String?,
        ollamaModel: String?,
        deepSeekKey: String?,
        deepSeekModel: String?,
    ) {
        viewModelScope.launch {
            preferencesStore.setSelectedAiProviderId(selectedProviderId)
            preferencesStore.setFallbackProvidersEnabled(fallbackEnabled)
            preferencesStore.setMonthlyAiSpendLimitUsd(spendLimitUsd)
            credentialsStore.saveAiProviderCredentials(
                openAiKey = openAiKey,
                openAiBaseUrl = openAiBaseUrl,
                openAiModel = openAiModel,
                openRouterKey = openRouterKey,
                openRouterModel = openRouterModel,
                groqKey = groqKey,
                groqModel = groqModel,
                huggingFaceToken = hfToken,
                huggingFaceModel = hfModel,
                ollamaBaseUrl = ollamaUrl,
                ollamaModel = ollamaModel,
                deepSeekKey = deepSeekKey,
                deepSeekModel = deepSeekModel,
            )
            aiRouter.ensureDefaultProvidersSeeded()
            actionState.update { it.copy(statusMessage = "AI providers, models & budget encrypted and saved.") }
        }
    }

    fun saveCommerceKeys(
        gumroadToken: String?,
        lemonSqueezyKey: String?,
        lemonSqueezyStoreId: String?,
        stripeKey: String?,
        payPalClientId: String?,
        payPalSecret: String?,
        payPalSandbox: Boolean,
    ) {
        viewModelScope.launch {
            credentialsStore.saveCommerceCredentials(
                gumroadToken = gumroadToken,
                lemonSqueezyKey = lemonSqueezyKey,
                lemonSqueezyStoreId = lemonSqueezyStoreId,
                stripeKey = stripeKey,
                payPalClientId = payPalClientId,
                payPalSecret = payPalSecret,
                payPalSandboxMode = payPalSandbox,
            )
            actionState.update { it.copy(statusMessage = "Commerce & payment credentials encrypted locally.") }
        }
    }

    fun probeAiProvider(providerId: AiProviderId) {
        runBusy("Testing ${providerId.displayName}...") {
            val report = aiRouter.probeProvider(providerId)
            actionState.update {
                it.copy(providerProbes = it.providerProbes + (providerId.id to report))
            }
            if (!report.healthy) {
                error(report.message)
            }
            report.message
        }
    }

    fun clearMessages() {
        actionState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    // V4 Global Worldwide Selling Actions
    fun updateGlobalSellerProfile(countryCode: String, entityType: String) {
        runBusy("Updating Global Seller & Tax Eligibility Profile...") {
            val msg = globalCoordinator.saveGlobalSellerProfile(countryCode, entityType)
            val reports = globalCoordinator.evaluatePayments()
            actionState.update { it.copy(paymentProviderReports = reports) }
            msg
        }
    }

    fun verifyGlobalMarketplace(marketplaceId: String) {
        runBusy("Testing $marketplaceId live API & eligibility...") {
            globalCoordinator.verifyMarketplace(marketplaceId)
        }
    }

    fun discoverWorldwideMarkets(query: String) {
        runBusy("Scanning 14+ target countries & live demand...") {
            globalCoordinator.discoverWorldwide(query)
        }
    }

    fun refreshGlobalExchangeRates() {
        runBusy("Fetching live FX rates vs USD...") {
            globalCoordinator.refreshLiveFx()
        }
    }

    fun previewCountryPricing(priceUsd: Double, countryCode: String, commissionPercent: Double = 10.0) {
        viewModelScope.launch {
            val preview = globalCoordinator.calculatePricingPreview(priceUsd, countryCode, commissionPercent)
            actionState.update {
                it.copy(
                    latestPricingPreview = preview,
                    statusMessage = "Calculated ${preview.countryName} price: ${preview.currencySymbol}${"%.2f".format(preview.regionalLocalizedDisplayPrice)} (${preview.displayCurrency}).",
                )
            }
        }
    }

    fun buildGlobalProductSuite(title: String, type: GlobalAiProductType, priceUsd: Double, marketplace: String) {
        runBusy("Building ${type.label}, pricing plans & multilingual pages...") {
            globalCoordinator.createGlobalProduct(title, type, priceUsd, marketplace)
        }
    }

    fun generateLocalizedStoreListing(productId: String, title: String, priceUsd: Double, languageCode: String, countryCode: String) {
        runBusy("Generating $languageCode ($countryCode) store listing & SEO...") {
            globalCoordinator.localizeProduct(productId, title, priceUsd, languageCode, countryCode)
        }
    }

    fun approveLocalizedLegalReview(listingId: String) {
        runBusy("Recording human legal review sign-off...") {
            globalCoordinator.approveLocalizedListing(listingId)
        }
    }

    fun verifyGlobalPaymentOrder(gateway: String, title: String, countryCode: String, langCode: String, priceUsd: Double, isSub: Boolean) {
        runBusy("Verifying $gateway payment & FX settlement...") {
            globalCoordinator.verifyGlobalGatewayOrder(gateway, title, countryCode, langCode, priceUsd, isSub)
        }
    }

    fun refundGlobalOrder(orderId: String) {
        runBusy("Processing refund record...") {
            globalCoordinator.refundGlobalOrder(orderId)
        }
    }

    fun triageGlobalSupportTicket(name: String, countryCode: String, langCode: String, category: String, subject: String, message: String) {
        runBusy("Triaging multilingual support inquiry...") {
            globalCoordinator.triageSupport(name, countryCode, langCode, category, subject, message)
        }
    }

    fun runInternationalComplianceAudit(countryCode: String, marketplace: String, productTitle: String) {
        runBusy("Auditing sanctions, GDPR, VAT & license rules...") {
            globalCoordinator.auditCompliance(countryCode, marketplace, productTitle)
        }
    }

    fun approveGlobalComplianceAudit(auditId: String) {
        runBusy("Recording owner legal/compliance approval...") {
            globalCoordinator.approveComplianceAudit(auditId)
        }
    }

    fun saveGlobalV4Credentials(
        shopifyDomain: String?,
        shopifyToken: String?,
        wooUrl: String?,
        wooKey: String?,
        wooSecret: String?,
        payhipKey: String?,
        kofiToken: String?,
        itchIoKey: String?,
        wiseToken: String?,
        payoneerEmail: String?,
        etsyKey: String?,
    ) {
        runBusy("Encrypting global store & payout credentials...") {
            credentialsStore.saveGlobalCommerceCredentials(
                payhipKey = payhipKey,
                kofiToken = kofiToken,
                shopifyDomain = shopifyDomain,
                shopifyToken = shopifyToken,
                wooStoreUrl = wooUrl,
                wooKey = wooKey,
                wooSecret = wooSecret,
                itchIoKey = itchIoKey,
                wiseToken = wiseToken,
                payoneerEmail = payoneerEmail,
                etsyKey = etsyKey,
            )
            globalCoordinator.catalogEngine.syncCatalogForOwnerProfile()
            val payReports = globalCoordinator.evaluatePayments()
            actionState.update { it.copy(paymentProviderReports = payReports) }
            "V4 global storefront & payout keys encrypted locally."
        }
    }

    private fun runBusy(label: String, block: suspend () -> String) {
        viewModelScope.launch {
            actionState.update { it.copy(isBusy = true, busyLabel = label, errorMessage = null) }
            runCatching { block() }.fold(
                onSuccess = { msg ->
                    actionState.update { it.copy(isBusy = false, busyLabel = "", statusMessage = msg) }
                },
                onFailure = { err ->
                    actionState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.message ?: "Operation failed.",
                        )
                    }
                },
            )
        }
    }
}
