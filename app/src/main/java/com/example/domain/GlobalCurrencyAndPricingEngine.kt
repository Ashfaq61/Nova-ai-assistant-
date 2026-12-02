package com.example.domain

import android.content.Context
import com.example.data.local.db.ExchangeRateEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class SupportedCurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String,
    val fallbackRatePerUsd: Double,
    val regionalPurchasingFactor: Double,
    val decimalPlaces: Int = 2,
)

data class CountryPricingBreakdown(
    val countryCode: String,
    val countryName: String,
    val displayCurrency: String,
    val currencySymbol: String,
    val basePriceUsd: Double,
    val fxRateUsed: Double,
    val fxIsLiveVerified: Boolean,
    val fxSourceName: String,
    val regionalLocalizedDisplayPrice: Double,
    val estimatedSettlementUsd: Double,
    val actualSettlementCurrency: String,
    val marketplaceCommissionPercent: Double,
    val estimatedMarketplaceFeeUsd: Double,
    val paymentGatewayFeeUsd: Double,
    val netEstimatedProfitUsd: Double,
    val pricingStrategyNote: String,
)

class GlobalCurrencyAndPricingEngine(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val primaryFxUrl: String = "https://open.er-api.com/v6/latest/USD",
    private val secondaryFxUrl: String = "https://api.frankfurter.app/latest?from=USD",
) {
    private val dao = database.globalV4Dao()

    suspend fun ensureRatesSeeded(): List<ExchangeRateEntity> = withContext(Dispatchers.IO) {
        val existing = dao.getExchangeRatesOnce()
        if (existing.size >= SUPPORTED_CURRENCIES.size) return@withContext existing
        val now = System.currentTimeMillis()
        val seeded = SUPPORTED_CURRENCIES.map { c ->
            ExchangeRateEntity(
                currencyCode = c.code,
                currencyName = c.name,
                symbol = c.symbol,
                ratePerUsd = c.fallbackRatePerUsd,
                sourceName = "BASELINE_REFERENCE_UNVERIFIED",
                isLiveVerified = false,
                fetchedAtMs = now,
            )
        }
        dao.upsertExchangeRates(seeded)
        seeded
    }

    suspend fun refreshLiveExchangeRates(): Result<List<ExchangeRateEntity>> = withContext(Dispatchers.IO) {
        ensureRatesSeeded()
        val now = System.currentTimeMillis()

        // Try Primary Live FX API (open.er-api.com supports USD, EUR, GBP, CAD, AUD, AED, SAR, PKR, INR, JPY, SGD, MYR)
        val primaryAttempt = runCatching {
            val req = Request.Builder().url(primaryFxUrl).header("User-Agent", "NOVA-EARNING-V4").get().build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Primary FX HTTP ${resp.code}")
                val json = JSONObject(raw)
                val ratesObj = json.optJSONObject("rates") ?: error("Missing rates object in FX response")
                SUPPORTED_CURRENCIES.map { c ->
                    val rate = if (c.code == "USD") 1.0 else ratesObj.optDouble(c.code, 0.0)
                    ExchangeRateEntity(
                        currencyCode = c.code,
                        currencyName = c.name,
                        symbol = c.symbol,
                        ratePerUsd = if (rate > 0.0) rate else c.fallbackRatePerUsd,
                        sourceName = "open.er-api.com (Live)",
                        isLiveVerified = rate > 0.0,
                        fetchedAtMs = now,
                    )
                }
            }
        }

        if (primaryAttempt.isSuccess) {
            val list = primaryAttempt.getOrThrow()
            dao.upsertExchangeRates(list)
            return@withContext Result.success(list)
        }

        // Secondary ECB Live FX API (frankfurter.app; note ECB doesn't include AED/SAR/PKR so preserves cached/ref with clear source)
        val secondaryAttempt = runCatching {
            val existing = dao.getExchangeRatesOnce().associateBy { it.currencyCode }
            val req = Request.Builder().url(secondaryFxUrl).header("User-Agent", "NOVA-EARNING-V4").get().build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Secondary FX HTTP ${resp.code}")
                val ratesObj = JSONObject(raw).optJSONObject("rates") ?: error("Missing ECB rates")
                SUPPORTED_CURRENCIES.map { c ->
                    val ecbRate = if (c.code == "USD") 1.0 else ratesObj.optDouble(c.code, -1.0)
                    val prev = existing[c.code]
                    if (ecbRate > 0.0) {
                        ExchangeRateEntity(c.code, c.name, c.symbol, ecbRate, "api.frankfurter.app (ECB Live)", true, now)
                    } else {
                        ExchangeRateEntity(
                            currencyCode = c.code,
                            currencyName = c.name,
                            symbol = c.symbol,
                            ratePerUsd = prev?.ratePerUsd ?: c.fallbackRatePerUsd,
                            sourceName = "BASELINE_REFERENCE_UNVERIFIED",
                            isLiveVerified = false,
                            fetchedAtMs = now,
                        )
                    }
                }
            }
        }

        secondaryAttempt.fold(
            onSuccess = { list ->
                dao.upsertExchangeRates(list)
                Result.success(list)
            },
            onFailure = { err ->
                Result.failure(
                    IllegalStateException("Live FX fetch failed (${primaryAttempt.exceptionOrNull()?.message}; ${err.message}). Keeping cached/reference rates clearly marked unverified."),
                )
            },
        )
    }

    suspend fun calculateCountryPricing(
        basePriceUsd: Double,
        targetCountryCode: String,
        marketplaceRatePercent: Double = 10.0,
        settlementCurrency: String = "USD",
        applyPurchasingPowerAdjustment: Boolean = true,
    ): CountryPricingBreakdown = withContext(Dispatchers.IO) {
        val rates = ensureRatesSeeded().associateBy { it.currencyCode }
        val target = TARGET_MARKETS.firstOrNull { it.countryCode.equals(targetCountryCode, ignoreCase = true) }
            ?: TargetMarketProfile(targetCountryCode.uppercase(Locale.US), targetCountryCode, "Global", "USD", "en", 1.0, "Card / PayPal", "Standard Global Pricing")
        val curr = SUPPORTED_CURRENCIES.firstOrNull { it.code == target.currencyCode }
            ?: SUPPORTED_CURRENCIES.first()
        val rateRow = rates[curr.code]
        val fx = rateRow?.ratePerUsd ?: curr.fallbackRatePerUsd

        val factor = if (applyPurchasingPowerAdjustment) target.pppFactor else 1.0
        val adjustedUsd = (basePriceUsd * factor).coerceAtLeast(1.0)
        val rawLocal = adjustedUsd * fx
        val roundedLocal = applyPsychologicalRounding(rawLocal, curr.decimalPlaces)

        // Estimated settlement in USD separates clearly from actual settlement currency
        val estUsdAfterLocal = (roundedLocal / fx)
        val mktFee = estUsdAfterLocal * (marketplaceRatePercent.coerceIn(0.0, 60.0) / 100.0)
        val gatewayFee = (estUsdAfterLocal * 0.029) + 0.30
        val netUsd = (estUsdAfterLocal - mktFee - gatewayFee).coerceAtLeast(0.0)

        CountryPricingBreakdown(
            countryCode = target.countryCode,
            countryName = target.countryName,
            displayCurrency = curr.code,
            currencySymbol = curr.symbol,
            basePriceUsd = basePriceUsd,
            fxRateUsed = fx,
            fxIsLiveVerified = rateRow?.isLiveVerified ?: false,
            fxSourceName = rateRow?.sourceName ?: "BASELINE_REFERENCE_UNVERIFIED",
            regionalLocalizedDisplayPrice = roundedLocal,
            estimatedSettlementUsd = estUsdAfterLocal,
            actualSettlementCurrency = settlementCurrency.uppercase(Locale.US),
            marketplaceCommissionPercent = marketplaceRatePercent,
            estimatedMarketplaceFeeUsd = mktFee,
            paymentGatewayFeeUsd = gatewayFee,
            netEstimatedProfitUsd = netUsd,
            pricingStrategyNote = if (applyPurchasingPowerAdjustment && target.pppFactor < 1.0) {
                "Regional PPP (${(target.pppFactor * 100).toInt()}%) boosts conversion in ${target.countryName}; actual settlement remains $settlementCurrency."
            } else {
                "${target.pricingStrategy}; display ${curr.code}, settle in $settlementCurrency."
            },
        )
    }

    private fun applyPsychologicalRounding(amount: Double, decimals: Int): Double {
        return if (decimals == 0) {
            // JPY integer rounding to nearest 100
            (((amount / 100.0).roundToInt() * 100).coerceAtLeast(100)).toDouble()
        } else {
            val whole = amount.toInt().coerceAtLeast(1)
            (whole - 0.01).coerceAtLeast(0.99)
        }
    }

    data class TargetMarketProfile(
        val countryCode: String,
        val countryName: String,
        val regionGroup: String,
        val currencyCode: String,
        val primaryLanguageCode: String,
        val pppFactor: Double,
        val preferredPayments: String,
        val pricingStrategy: String,
    )

    companion object {
        val SUPPORTED_CURRENCIES = listOf(
            SupportedCurrencyInfo("USD", "US Dollar", "$", 1.0, 1.0, 2),
            SupportedCurrencyInfo("EUR", "Euro", "€", 0.92, 1.0, 2),
            SupportedCurrencyInfo("GBP", "British Pound", "£", 0.79, 1.0, 2),
            SupportedCurrencyInfo("CAD", "Canadian Dollar", "C$", 1.38, 1.0, 2),
            SupportedCurrencyInfo("AUD", "Australian Dollar", "A$", 1.52, 1.0, 2),
            SupportedCurrencyInfo("AED", "UAE Dirham", "AED ", 3.6725, 1.0, 2),
            SupportedCurrencyInfo("SAR", "Saudi Riyal", "SAR ", 3.75, 1.0, 2),
            SupportedCurrencyInfo("PKR", "Pakistani Rupee", "Rs ", 278.5, 0.45, 0),
            SupportedCurrencyInfo("INR", "Indian Rupee", "₹", 84.4, 0.45, 0),
            SupportedCurrencyInfo("JPY", "Japanese Yen", "¥", 150.0, 0.95, 0),
            SupportedCurrencyInfo("SGD", "Singapore Dollar", "S$", 1.34, 1.0, 2),
            SupportedCurrencyInfo("MYR", "Malaysian Ringgit", "RM ", 4.45, 0.70, 2),
        )

        val TARGET_MARKETS = listOf(
            TargetMarketProfile("US", "United States", "North America", "USD", "en", 1.0, "Cards, Apple Pay, PayPal", "Value-anchored USD .99 tiers"),
            TargetMarketProfile("GB", "United Kingdom", "Europe", "GBP", "en", 1.0, "Cards, Apple Pay, PayPal, Faster Payments", "UK VAT-inclusive GBP pricing"),
            TargetMarketProfile("CA", "Canada", "North America", "CAD", "en", 0.95, "Cards, Interac, PayPal", "Bilingual EN/FR appeal in CAD"),
            TargetMarketProfile("AU", "Australia", "Oceania", "AUD", "en", 0.95, "Cards, Apple Pay, PayPal", "GST-aware AUD SaaS tiers"),
            TargetMarketProfile("DE", "Germany", "Europe", "EUR", "de", 1.0, "SEPA, Klarna, Cards, PayPal", "GDPR-first German invoice & EUR pricing"),
            TargetMarketProfile("FR", "France", "Europe", "EUR", "fr", 0.95, "Carte Bancaire, SEPA, PayPal", "Localized French value-tier EUR"),
            TargetMarketProfile("NL", "Netherlands", "Europe", "EUR", "en", 1.0, "iDEAL, SEPA, Cards", "iDEAL & EU VAT compliant B2B SaaS"),
            TargetMarketProfile("AE", "United Arab Emirates", "Middle East", "AED", "ar", 1.0, "Cards, Apple Pay, Tabby", "High-margin AED enterprise & agency tiers"),
            TargetMarketProfile("SA", "Saudi Arabia", "Middle East", "SAR", "ar", 1.0, "Mada, Apple Pay, Cards", "Vision 2030 Arabic/English B2B tools"),
            TargetMarketProfile("PK", "Pakistan", "South Asia", "PKR", "ur", 0.45, "Payoneer, Cards, JazzCash/SadaPay", "Purchasing-Power Parity PKR + Urdu onboarding"),
            TargetMarketProfile("IN", "India", "South Asia", "INR", "hi", 0.45, "UPI, Cards, Razorpay/MoR", "High-volume PPP INR SaaS & dev kits"),
            TargetMarketProfile("JP", "Japan", "Asia Pacific", "JPY", "ja", 0.95, "Cards, Konbini, PayPay", "Zero-decimal JPY quality-focused docs"),
            TargetMarketProfile("SG", "Singapore", "Asia Pacific", "SGD", "en", 1.0, "PayNow, Cards, Apple Pay", "APAC FinTech & AI hub SGD tiers"),
            TargetMarketProfile("MY", "Malaysia", "Asia Pacific", "MYR", "en", 0.70, "FPX, Cards, GrabPay", "ASEAN regional MYR growth tier"),
        )

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
