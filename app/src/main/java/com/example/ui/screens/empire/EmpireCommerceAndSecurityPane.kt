package com.example.ui.screens.empire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.AiProviderId
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@Composable
fun EmpireFreelanceAndCrmPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var leadName by rememberSaveable { mutableStateOf("") }
    var leadOrg by rememberSaveable { mutableStateOf("") }
    var leadContact by rememberSaveable { mutableStateOf("") }
    var leadConsent by rememberSaveable { mutableStateOf(true) }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Freelancing & Remote Jobs Center (${state.freelanceJobs.size})", icon = Icons.Filled.Work)
                Button(
                    onClick = { viewModel.discoverLiveOpportunities("software automation") },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("freelance_sync_btn"),
                ) {
                    Text("Fetch Live Remotive & RemoteOK Jobs")
                }
            }
        }

        items(state.freelanceJobs.take(12), key = { it.jobId }) { job ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(job.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${job.platform} • ${job.clientInfo}", style = MaterialTheme.typography.labelSmall)
                    }
                    StatusPill(
                        label = if (job.pakistanEligible) "PK Eligible" else "Check Region",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.secondary,
                    )
                }
                Text("Scam Check: ${job.scamFlags} • Status: ${job.status}", style = MaterialTheme.typography.bodySmall)
                if (job.proposalDraft.isNotBlank()) {
                    Text("Draft Proposal:\n${job.proposalDraft}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(
                    onClick = { viewModel.draftFreelanceProposal(job.jobId) },
                    enabled = !state.isBusy,
                ) {
                    Text("Draft Proposal (Approval Gate)")
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Consent-First Client CRM (${state.crmClients.size})", icon = Icons.Filled.SupportAgent)
                OutlinedTextField(
                    value = leadName,
                    onValueChange = { leadName = it },
                    label = { Text("Client Name") },
                    modifier = Modifier.fillMaxWidth().testTag("crm_name_input"),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = leadOrg,
                        onValueChange = { leadOrg = it },
                        label = { Text("Company") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = leadContact,
                        onValueChange = { leadContact = it },
                        label = { Text("Email / Handle") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = leadConsent, onCheckedChange = { leadConsent = it })
                    Text("Explicit opt-in consent verified", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        if (leadName.isNotBlank()) {
                            viewModel.addCrmLead(leadName, leadOrg, leadContact, "Inbound Inquiry", leadConsent)
                            leadName = ""; leadOrg = ""; leadContact = ""
                        }
                    },
                    modifier = Modifier.testTag("crm_add_lead_btn"),
                ) {
                    Text("Add Lead & Compliance Check")
                }
            }
        }

        items(state.crmClients, key = { it.clientId }) { client ->
            NovaPanelCard {
                Text("${client.nameOrHandle} (${client.organization})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("${client.stage} • ${client.complianceNote}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(client.outreachDraft, style = MaterialTheme.typography.bodySmall)
                if (client.consentGranted && client.stage == "DRAFT_READY") {
                    OutlinedButton(onClick = { viewModel.advanceCrmStage(client.clientId, "APPROVED_FOLLOWUP") }) {
                        Text("Approve Follow-Up")
                    }
                }
            }
        }
    }
}

@Composable
fun EmpireMarketingAndFinancePane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var mktTitle by rememberSaveable { mutableStateOf("Best AI Workflow Tools for Agencies 2026") }
    var mktChannel by rememberSaveable { mutableStateOf("SEO Blog + YouTube") }
    var mktAffiliate by rememberSaveable { mutableStateOf("PartnerStack SaaS") }
    var ticketCust by rememberSaveable { mutableStateOf("") }
    var ticketMsg by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val f = state.financeSummary
            NovaPanelCard {
                SectionHeader(title = "Verified Revenue, Fees & Net Profit Ledger", icon = Icons.Filled.AccountBalanceWallet)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Gross", "$${"%.2f".format(f.totalGrossUsd)}", modifier = Modifier.weight(1f), monoValue = true)
                    MetricTile("Fees+AI", "$${"%.2f".format(f.totalFeesUsd + f.totalExpensesUsd)}", modifier = Modifier.weight(1f), monoValue = true)
                    MetricTile("Net Profit", "$${"%.2f".format(f.netProfitUsd)}", modifier = Modifier.weight(1f), monoValue = true)
                }
                Text(
                    text = "Live Verified Orders: ${f.liveVerifiedOrdersCount} • Sandbox Verified: ${f.sandboxOrdersCount} • Refunds: $${"%.2f".format(f.totalRefundsUsd)}. Zero fake revenue ever recorded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.verifyPaymentGateway("STRIPE", "NOVA Sandbox Check", 19.0) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("verify_stripe_btn"),
                    ) { Text("Verify Stripe API") }
                    OutlinedButton(
                        onClick = { viewModel.verifyPaymentGateway("PAYPAL", "NOVA PayPal Sandbox Check", 19.0) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("verify_paypal_btn"),
                    ) { Text("Verify PayPal API") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.testStorefrontConnection("GUMROAD") },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("test_gumroad_btn"),
                    ) { Text("Test Gumroad API") }
                    OutlinedButton(
                        onClick = { viewModel.testStorefrontConnection("LEMON_SQUEEZY") },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("test_lemonsqueezy_btn"),
                    ) { Text("Test Lemon Squeezy") }
                }
            }
        }

        items(state.financialOrders, key = { it.orderId }) { order ->
            NovaPanelCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(order.productTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    StatusPill(
                        label = "${order.paymentMode} • ${order.status}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "Gross $${"%.2f".format(order.grossAmountUsd)} | Fee $${"%.2f".format(order.platformFeeUsd)} | Net $${"%.2f".format(order.netProfitUsd)} | Tx: ${order.externalTransactionId}",
                    style = MaterialTheme.typography.labelSmall,
                )
                if (order.status == "PAID") {
                    OutlinedButton(onClick = { viewModel.recordRefund(order.orderId) }) {
                        Text("Record Refund")
                    }
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Content, SEO & Affiliate Studio (${state.marketingCampaigns.size})", icon = Icons.Filled.Campaign)
                OutlinedTextField(
                    value = mktTitle,
                    onValueChange = { mktTitle = it },
                    label = { Text("Article / Affiliate Campaign Title") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mktChannel, onValueChange = { mktChannel = it }, label = { Text("Channel") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = mktAffiliate, onValueChange = { mktAffiliate = it }, label = { Text("Affiliate / Store") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Button(
                    onClick = { viewModel.createMarketingCampaign("SEO_AFFILIATE", mktTitle, mktChannel, mktAffiliate, "ai automation, workflow") },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("create_campaign_btn"),
                ) {
                    Text("Generate Compliant Draft")
                }
                state.marketingCampaigns.take(3).forEach { c ->
                    Text("• [${c.approvalStatus}] ${c.title}: ${c.contentDraft.take(120)}...", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Customer Support Triage (${state.supportTickets.size})", icon = Icons.Filled.SupportAgent)
                OutlinedTextField(value = ticketCust, onValueChange = { ticketCust = it }, label = { Text("Customer Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = ticketMsg, onValueChange = { ticketMsg = it }, label = { Text("Customer Inquiry / Refund Question") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(
                    onClick = {
                        if (ticketCust.isNotBlank() && ticketMsg.isNotBlank()) {
                            viewModel.createSupportTicket(ticketCust, "Email", "Order Support", ticketMsg)
                            ticketCust = ""; ticketMsg = ""
                        }
                    },
                    modifier = Modifier.testTag("submit_ticket_btn"),
                ) {
                    Text("Triage & Draft AI Reply")
                }
                state.supportTickets.take(4).forEach { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("• [${t.status}] ${t.customerName} (${t.faqMatched}): ${t.aiSuggestedReply}", style = MaterialTheme.typography.bodySmall)
                        if (t.status != "RESOLVED") {
                            OutlinedButton(onClick = { viewModel.resolveSupportTicket(t.ticketId) }) {
                                Text("Mark Resolved")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmpireAiProvidersAndCommerceKeysPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    val cfg = state.credentialsConfig
    var selectedProv by rememberSaveable { mutableStateOf(state.preferences.selectedAiProviderId) }
    var fallbackEnabled by rememberSaveable { mutableStateOf(state.preferences.fallbackProvidersEnabled) }
    var spendLimit by rememberSaveable { mutableStateOf(state.preferences.monthlyAiSpendLimitUsd.toString()) }

    var openAiKey by rememberSaveable { mutableStateOf("") }
    var openAiBase by rememberSaveable { mutableStateOf(cfg.openAiBaseUrl) }
    var openAiModel by rememberSaveable { mutableStateOf(cfg.openAiModel) }
    var openRouterKey by rememberSaveable { mutableStateOf("") }
    var groqKey by rememberSaveable { mutableStateOf("") }
    var deepSeekKey by rememberSaveable { mutableStateOf("") }
    var hfToken by rememberSaveable { mutableStateOf("") }
    var ollamaUrl by rememberSaveable { mutableStateOf(cfg.ollamaBaseUrl) }
    var ollamaModel by rememberSaveable { mutableStateOf(cfg.ollamaModel) }

    var gumroadToken by rememberSaveable { mutableStateOf("") }
    var lsKey by rememberSaveable { mutableStateOf("") }
    var lsStoreId by rememberSaveable { mutableStateOf(cfg.lemonSqueezyStoreId) }
    var stripeKey by rememberSaveable { mutableStateOf("") }
    var ppId by rememberSaveable { mutableStateOf("") }
    var ppSec by rememberSaveable { mutableStateOf("") }
    var ppSandbox by rememberSaveable { mutableStateOf(cfg.payPalSandboxMode) }
    var initializedPrefs by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(
        state.preferences.selectedAiProviderId,
        state.preferences.monthlyAiSpendLimitUsd,
        cfg.openAiBaseUrl,
        cfg.ollamaBaseUrl,
        cfg.lemonSqueezyStoreId,
    ) {
        if (!initializedPrefs) {
            selectedProv = state.preferences.selectedAiProviderId
            fallbackEnabled = state.preferences.fallbackProvidersEnabled
            spendLimit = state.preferences.monthlyAiSpendLimitUsd.toString()
            openAiBase = cfg.openAiBaseUrl
            openAiModel = cfg.openAiModel
            ollamaUrl = cfg.ollamaBaseUrl
            ollamaModel = cfg.ollamaModel
            lsStoreId = cfg.lemonSqueezyStoreId
            ppSandbox = cfg.payPalSandboxMode
            initializedPrefs = true
        }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Multi-Provider AI Router & Budget Limits", icon = Icons.Filled.Key)
                FlowFilterChips(
                    options = listOf("AUTO") + AiProviderId.entries.map { it.id },
                    selected = selectedProv,
                    onSelect = { selectedProv = it },
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Automatic Fallback Across Providers", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = fallbackEnabled, onCheckedChange = { fallbackEnabled = it })
                }
                OutlinedTextField(value = spendLimit, onValueChange = { spendLimit = it }, label = { Text("Monthly AI Spend Limit (USD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = openAiKey, onValueChange = { openAiKey = it }, label = { Text("OpenAI / Compatible Key (${if (cfg.hasOpenAiKey) "Saved" else "Not set"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = openAiBase, onValueChange = { openAiBase = it }, label = { Text("OpenAI Base URL") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = openAiModel, onValueChange = { openAiModel = it }, label = { Text("Model") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = openRouterKey, onValueChange = { openRouterKey = it }, label = { Text("OpenRouter Key (${if (cfg.hasOpenRouterKey) "Saved" else "Not set"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = groqKey, onValueChange = { groqKey = it }, label = { Text("Groq Key (${if (cfg.hasGroqKey) "Saved" else "Not set"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = deepSeekKey, onValueChange = { deepSeekKey = it }, label = { Text("DeepSeek Key (${if (cfg.hasDeepSeekKey) "Saved" else "Not set"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = hfToken, onValueChange = { hfToken = it }, label = { Text("Hugging Face Token (${if (cfg.hasHuggingFaceToken) "Saved" else "Not set"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ollamaUrl, onValueChange = { ollamaUrl = it }, label = { Text("Ollama URL") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = ollamaModel, onValueChange = { ollamaModel = it }, label = { Text("Ollama Model") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Button(
                    onClick = {
                        viewModel.saveAiProvidersAndBudget(
                            selectedProviderId = selectedProv,
                            fallbackEnabled = fallbackEnabled,
                            spendLimitUsd = spendLimit.toDoubleOrNull() ?: 25.0,
                            openAiKey = openAiKey.takeIf { it.isNotBlank() },
                            openAiBaseUrl = openAiBase,
                            openAiModel = openAiModel,
                            openRouterKey = openRouterKey.takeIf { it.isNotBlank() },
                            openRouterModel = null,
                            groqKey = groqKey.takeIf { it.isNotBlank() },
                            groqModel = null,
                            hfToken = hfToken.takeIf { it.isNotBlank() },
                            hfModel = null,
                            ollamaUrl = ollamaUrl,
                            ollamaModel = ollamaModel,
                            deepSeekKey = deepSeekKey.takeIf { it.isNotBlank() },
                            deepSeekModel = null,
                        )
                    },
                    modifier = Modifier.testTag("save_ai_providers_btn"),
                ) {
                    Text("Encrypt & Save AI Providers")
                }
            }
        }

        items(state.aiProviders, key = { it.providerId }) { prov ->
            val enumId = AiProviderId.fromId(prov.providerId)
            val probe = state.providerProbes[prov.providerId]
            NovaPanelCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prov.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Model: ${prov.modelName} • Tokens: ${prov.totalTokensUsed} • Est: $${"%.4f".format(prov.estimatedCostUsd)}", style = MaterialTheme.typography.labelSmall)
                    }
                    if (enumId != null) {
                        OutlinedButton(onClick = { viewModel.probeAiProvider(enumId) }, enabled = !state.isBusy) {
                            Text("Test")
                        }
                    }
                }
                Text(probe?.message ?: "Status: ${prov.lastStatus}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Storefront & Payment Credentials (Encrypted)", icon = Icons.Filled.AccountBalanceWallet)
                OutlinedTextField(value = gumroadToken, onValueChange = { gumroadToken = it }, label = { Text("Gumroad Access Token (${if (cfg.hasGumroadToken) "Saved" else "Not set"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = lsKey, onValueChange = { lsKey = it }, label = { Text("Lemon Squeezy Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = lsStoreId, onValueChange = { lsStoreId = it }, label = { Text("LS Store ID") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = stripeKey, onValueChange = { stripeKey = it }, label = { Text("Stripe Key (sk_test_... / live)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ppId, onValueChange = { ppId = it }, label = { Text("PayPal Client ID") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = ppSec, onValueChange = { ppSec = it }, label = { Text("PayPal Secret") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = ppSandbox, onCheckedChange = { ppSandbox = it })
                    Text("PayPal Sandbox Mode", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        viewModel.saveCommerceKeys(
                            gumroadToken = gumroadToken.takeIf { it.isNotBlank() },
                            lemonSqueezyKey = lsKey.takeIf { it.isNotBlank() },
                            lemonSqueezyStoreId = lsStoreId,
                            stripeKey = stripeKey.takeIf { it.isNotBlank() },
                            payPalClientId = ppId.takeIf { it.isNotBlank() },
                            payPalSecret = ppSec.takeIf { it.isNotBlank() },
                            payPalSandbox = ppSandbox,
                        )
                    },
                    modifier = Modifier.testTag("save_commerce_keys_btn"),
                ) {
                    Text("Encrypt & Save Commerce Keys")
                }
            }
        }
    }
}
