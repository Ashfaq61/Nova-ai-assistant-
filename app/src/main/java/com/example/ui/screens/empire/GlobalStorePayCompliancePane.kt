package com.example.ui.screens.empire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.domain.GlobalLocalizationAndSeoEngine
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalStorePayCompliancePane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    val g = state.globalState
    val cfg = state.credentialsConfig

    var locTitle by rememberSaveable { mutableStateOf("NOVA AI Lead Automation Kit") }
    var locPriceUsd by rememberSaveable { mutableStateOf("29.00") }
    var locLang by rememberSaveable { mutableStateOf("es") }
    var locCountry by rememberSaveable { mutableStateOf("ES") }

    var payGateway by rememberSaveable { mutableStateOf("LEMON_SQUEEZY") }
    var payCountry by rememberSaveable { mutableStateOf("US") }
    var payIsSubscription by rememberSaveable { mutableStateOf(false) }

    var supName by rememberSaveable { mutableStateOf("") }
    var supCountry by rememberSaveable { mutableStateOf("DE") }
    var supLang by rememberSaveable { mutableStateOf("de") }
    var supSubject by rememberSaveable { mutableStateOf("") }
    var supMsg by rememberSaveable { mutableStateOf("") }

    var auditCountry by rememberSaveable { mutableStateOf("DE") }
    var auditMarket by rememberSaveable { mutableStateOf("lemon_squeezy") }

    var shopifyDomain by rememberSaveable { mutableStateOf(cfg.shopifyStoreDomain) }
    var shopifyToken by rememberSaveable { mutableStateOf("") }
    var wooUrl by rememberSaveable { mutableStateOf(cfg.wooStoreUrl) }
    var wooKey by rememberSaveable { mutableStateOf("") }
    var wooSecret by rememberSaveable { mutableStateOf("") }
    var payhipKey by rememberSaveable { mutableStateOf("") }
    var kofiToken by rememberSaveable { mutableStateOf("") }
    var itchIoKey by rememberSaveable { mutableStateOf("") }
    var wiseToken by rememberSaveable { mutableStateOf("") }
    var payoneerEmail by rememberSaveable { mutableStateOf(cfg.payoneerEmail) }
    var etsyKey by rememberSaveable { mutableStateOf("") }
    var initKeys by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(cfg.shopifyStoreDomain, cfg.wooStoreUrl, cfg.payoneerEmail) {
        if (!initKeys) {
            shopifyDomain = cfg.shopifyStoreDomain
            wooUrl = cfg.wooStoreUrl
            payoneerEmail = cfg.payoneerEmail
            initKeys = true
        }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Multilingual Store & International SEO
        item {
            NovaPanelCard {
                SectionHeader(title = "Multilingual Global Store & SEO (${g.localizedListings.size})", icon = Icons.Filled.Translate)
                OutlinedTextField(value = locTitle, onValueChange = { locTitle = it }, label = { Text("Product Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlobalLocalizationAndSeoEngine.SUPPORTED_LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = locLang == lang.code,
                            onClick = {
                                locLang = lang.code
                                locCountry = lang.defaultCountryCode
                            },
                            label = { Text("${lang.code.uppercase()} • ${lang.nativeName}") },
                        )
                    }
                }
                Button(
                    onClick = {
                        viewModel.generateLocalizedStoreListing(
                            productId = state.products.firstOrNull()?.productId.orEmpty(),
                            title = locTitle,
                            priceUsd = locPriceUsd.toDoubleOrNull() ?: 29.0,
                            languageCode = locLang,
                            countryCode = locCountry,
                        )
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("v4_generate_localized_btn"),
                ) {
                    Text("Generate Localized Listing, SEO & Docs ($locCountry/$locLang)")
                }
            }
        }

        items(g.localizedListings.take(6), key = { it.listingId }) { l ->
            NovaPanelCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${l.languageName} (${l.countryCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    StatusPill(
                        label = l.publishStatus,
                        containerColor = if (l.legalReviewApproved) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (l.legalReviewApproved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                    )
                }
                Text(l.localizedTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Display Price: ${l.currencyCode} ${"%.2f".format(l.localizedPrice)} (Settlement: ${l.settlementCurrency} • ${l.fxSourceLabel})", style = MaterialTheme.typography.labelSmall)
                Text("SEO: ${l.seoKeywords}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(l.complianceNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!l.legalReviewApproved) {
                    OutlinedButton(onClick = { viewModel.approveLocalizedLegalReview(l.listingId) }) {
                        Text("Approve Human Legal Review")
                    }
                }
            }
        }

        // 2. Global Payments, Country Verification, Invoices & Subscriptions
        item {
            NovaPanelCard {
                SectionHeader(title = "Global Payment Rails, Invoices & Subscriptions", icon = Icons.Filled.AccountBalanceWallet)
                g.paymentProviderReports.forEach { r ->
                    Text(
                        text = "• ${r.displayName}: Eligible(${state.preferences.ownerCountryCode})=${r.availableForOwnerCountry} | Connected=${r.verifiedConnected}\n  ${r.availabilityReason} | Action: ${r.requiredOwnerAction}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LEMON_SQUEEZY", "STRIPE", "PAYPAL", "WISE").forEach { gw ->
                        FilterChip(selected = payGateway == gw, onClick = { payGateway = gw }, label = { Text(gw) })
                    }
                    listOf("US", "GB", "DE", "AE", "JP", "PK").forEach { cc ->
                        FilterChip(selected = payCountry == cc, onClick = { payCountry = cc }, label = { Text(cc) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = payIsSubscription, onCheckedChange = { payIsSubscription = it })
                    Text("Recurring Monthly Subscription Billing", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        viewModel.verifyGlobalPaymentOrder(
                            gateway = payGateway,
                            title = locTitle,
                            countryCode = payCountry,
                            langCode = locLang,
                            priceUsd = locPriceUsd.toDoubleOrNull() ?: 29.0,
                            isSub = payIsSubscription,
                        )
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("v4_verify_global_payment_btn"),
                ) {
                    Text("Verify $payGateway API & Record Verified Order/Invoice")
                }
                g.globalOrders.take(4).forEach { ord ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${ord.invoiceNumber} [${ord.paymentMode} • ${ord.refundStatus}] ${ord.countryCode}: ${ord.chargeCurrency} ${"%.2f".format(ord.chargeAmount)} -> Settle $${"%.2f".format(ord.settlementAmountUsd)} ${ord.settlementCurrency} (Net $${"%.2f".format(ord.netProfitUsd)})",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (ord.refundStatus == "NONE") {
                            OutlinedButton(onClick = { viewModel.refundGlobalOrder(ord.orderId) }) {
                                Text("Issue Verified Refund Record")
                            }
                        }
                    }
                }
            }
        }

        // 3. Multilingual Customer Support Agent
        item {
            NovaPanelCard {
                SectionHeader(title = "Multilingual Customer Support Agent (${g.globalSupportTickets.size})", icon = Icons.Filled.SupportAgent)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("en", "ur", "ar", "es", "fr", "de").forEach { lc ->
                        FilterChip(selected = supLang == lc, onClick = { supLang = lc }, label = { Text(lc.uppercase()) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = supName, onValueChange = { supName = it }, label = { Text("Customer") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = supCountry, onValueChange = { supCountry = it }, label = { Text("Country") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = supSubject, onValueChange = { supSubject = it }, label = { Text("Subject") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = supMsg, onValueChange = { supMsg = it }, label = { Text("Customer Inquiry / Dispute") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(
                    onClick = {
                        if (supName.isNotBlank() && supMsg.isNotBlank()) {
                            viewModel.triageGlobalSupportTicket(supName, supCountry, supLang, "SUPPORT", supSubject.ifBlank { "Order Help" }, supMsg)
                            supName = ""; supSubject = ""; supMsg = ""
                        }
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("v4_triage_support_btn"),
                ) {
                    Text("Draft Localized Support Reply ($supLang)")
                }
                g.globalSupportTickets.take(3).forEach { t ->
                    Text("• [${t.status}] ${t.englishSummaryForOwner}\n  Reply: ${t.localizedAiReply}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 4. International Compliance & Legal Gate
        item {
            NovaPanelCard {
                SectionHeader(title = "International Compliance, Sanctions, GDPR & VAT", icon = Icons.Filled.Security)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = auditCountry, onValueChange = { auditCountry = it }, label = { Text("Target Country (e.g. DE, US, KP)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = auditMarket, onValueChange = { auditMarket = it }, label = { Text("Marketplace ID") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Button(
                    onClick = { viewModel.runInternationalComplianceAudit(auditCountry, auditMarket, locTitle) },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("v4_run_compliance_btn"),
                ) {
                    Text("Run International Compliance Audit")
                }
                g.globalComplianceAudits.take(3).forEach { a ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("• ${a.summary}\n  VAT/Tax: ${a.vatOrSalesTaxNote}", style = MaterialTheme.typography.bodySmall)
                        if (!a.ownerApproved) {
                            OutlinedButton(onClick = { viewModel.approveGlobalComplianceAudit(a.auditId) }) {
                                Text("Owner Approve Legal & Tax Terms")
                            }
                        }
                    }
                }
            }
        }

        // 5. Encrypted Global Platform & Payout Keys (V4)
        item {
            NovaPanelCard {
                SectionHeader(title = "Global Marketplaces & Payout Keys (Encrypted)", icon = Icons.Filled.Key)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = shopifyDomain, onValueChange = { shopifyDomain = it }, label = { Text("Shopify Domain") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = shopifyToken, onValueChange = { shopifyToken = it }, label = { Text("Shopify Token (${if (cfg.hasShopifyToken) "Saved" else "Unset"})") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = wooUrl, onValueChange = { wooUrl = it }, label = { Text("WooCommerce URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = wooKey, onValueChange = { wooKey = it }, label = { Text("Woo Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = wooSecret, onValueChange = { wooSecret = it }, label = { Text("Woo Secret") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = payhipKey, onValueChange = { payhipKey = it }, label = { Text("Payhip Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = kofiToken, onValueChange = { kofiToken = it }, label = { Text("Ko-fi Token") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = itchIoKey, onValueChange = { itchIoKey = it }, label = { Text("Itch.io Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = wiseToken, onValueChange = { wiseToken = it }, label = { Text("Wise API Token") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = payoneerEmail, onValueChange = { payoneerEmail = it }, label = { Text("Payoneer Email") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = etsyKey, onValueChange = { etsyKey = it }, label = { Text("Etsy API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), singleLine = true)
                }
                Button(
                    onClick = {
                        viewModel.saveGlobalV4Credentials(
                            shopifyDomain = shopifyDomain,
                            shopifyToken = shopifyToken.takeIf { it.isNotBlank() },
                            wooUrl = wooUrl,
                            wooKey = wooKey.takeIf { it.isNotBlank() },
                            wooSecret = wooSecret.takeIf { it.isNotBlank() },
                            payhipKey = payhipKey.takeIf { it.isNotBlank() },
                            kofiToken = kofiToken.takeIf { it.isNotBlank() },
                            itchIoKey = itchIoKey.takeIf { it.isNotBlank() },
                            wiseToken = wiseToken.takeIf { it.isNotBlank() },
                            payoneerEmail = payoneerEmail,
                            etsyKey = etsyKey.takeIf { it.isNotBlank() },
                        )
                    },
                    modifier = Modifier.testTag("v4_save_global_keys_btn"),
                ) {
                    Text("Encrypt & Save Global Store / Payout Credentials")
                }
            }
        }
    }
}
