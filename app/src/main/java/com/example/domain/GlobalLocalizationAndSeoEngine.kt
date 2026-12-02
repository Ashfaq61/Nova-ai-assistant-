package com.example.domain

import android.content.Context
import com.example.data.local.db.LocalizedProductListingEntity
import com.example.data.local.db.MarketingCampaignEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

data class StoreLanguageSpec(
    val code: String,
    val nativeName: String,
    val defaultCountryCode: String,
    val localizedBuyCta: String,
    val complianceNotice: String,
    val supportGreeting: String,
)

class GlobalLocalizationAndSeoEngine(
    private val context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val aiRouter: MultiProviderAiRouter = MultiProviderAiRouter(context, database = database),
    private val currencyEngine: GlobalCurrencyAndPricingEngine = GlobalCurrencyAndPricingEngine(context, database = database),
) {
    private val globalDao = database.globalV4Dao()
    private val v3Dao = database.businessV3Dao()

    suspend fun generateLocalizedListing(
        productId: String,
        productTitle: String,
        productSummary: String,
        basePriceUsd: Double,
        languageCode: String,
        targetCountryCode: String,
        marketplaceCommissionPercent: Double = 10.0,
    ): Result<LocalizedProductListingEntity> = withContext(Dispatchers.IO) {
        val cleanTitle = productTitle.trim()
        require(cleanTitle.isNotBlank()) { "Product title is required for localization." }
        val lang = SUPPORTED_LANGUAGES.firstOrNull { it.code.equals(languageCode, ignoreCase = true) }
            ?: SUPPORTED_LANGUAGES.first()
        val cc = targetCountryCode.uppercase(Locale.US).ifBlank { lang.defaultCountryCode }

        val pricing = currencyEngine.calculateCountryPricing(
            basePriceUsd = basePriceUsd,
            targetCountryCode = cc,
            marketplaceRatePercent = marketplaceCommissionPercent,
        )

        val prompt = """
            Localize this digital software product authentically into ${lang.nativeName} (${lang.code}) for buyers in $cc.
            Original Title: $cleanTitle
            Summary: $productSummary
            Local Price Display: ${pricing.currencySymbol}${"%.2f".format(pricing.regionalLocalizedDisplayPrice)} (${pricing.displayCurrency})
            Provide in JSON or clearly labeled sections:
            1) Localized Title
            2) Localized Description (honest capabilities, no hype/fake claims)
            3) 6 International SEO Keywords for $cc
            4) Short ethical launch post
            5) Polite support auto-reply
            6) Quickstart docs summary
        """.trimIndent()

        val aiText = aiRouter.generateTextWithFallback(
            prompt = prompt,
            systemInstruction = "You are NOVA Global Localization Lead. Produce natural, accurate ${lang.nativeName} copy without misleading claims.",
        ).map { it.text }.getOrNull()

        val titleLocalized = aiText?.lineSequence()?.firstOrNull { it.contains("Title", true) && it.length < 140 }
            ?.substringAfter(":")?.trim()?.ifBlank { null }
            ?: buildTemplateTitle(cleanTitle, lang.code)

        val descLocalized = aiText?.take(600)
            ?: buildTemplateDescription(cleanTitle, productSummary, lang, pricing)

        val seoKeys = buildSeoKeywords(cleanTitle, cc, lang.code)
        val campaign = "${lang.localizedBuyCta} — $titleLocalized (${pricing.currencySymbol}${"%.2f".format(pricing.regionalLocalizedDisplayPrice)} ${pricing.displayCurrency}). Verified specs, documentation & consent-first updates."
        val docsSummary = "${lang.nativeName} Quickstart: 1) Extract downloaded ZIP; 2) Review README & SPEC; 3) Run setup checklist; 4) Refund & License Terms flagged for human legal review."

        val listing = LocalizedProductListingEntity(
            listingId = "loc_${productId.take(10)}_${lang.code}_$cc",
            productId = productId.ifBlank { "global_${cleanTitle.hashCode().toString().takeLast(6)}" },
            languageCode = lang.code,
            languageName = lang.nativeName,
            countryCode = cc,
            currencyCode = pricing.displayCurrency,
            localizedPrice = pricing.regionalLocalizedDisplayPrice,
            settlementCurrency = pricing.actualSettlementCurrency,
            fxRateUsed = pricing.fxRateUsed,
            fxSourceLabel = pricing.fxSourceName,
            localizedTitle = titleLocalized,
            localizedDescription = descLocalized,
            seoKeywords = seoKeys,
            marketingCampaign = campaign,
            supportResponseTemplate = "${lang.supportGreeting} — Order & setup assistance for $titleLocalized.",
            documentationSummary = docsSummary,
            requiresHumanLegalReview = true,
            legalReviewApproved = false,
            complianceNotes = "${lang.complianceNotice} | Legal & tax terms require human owner sign-off before live publishing.",
            publishStatus = "AWAITING_HUMAN_LEGAL_REVIEW",
            updatedAtMs = System.currentTimeMillis(),
        )
        globalDao.upsertLocalizedListing(listing)

        // Write localized landing page & international SEO JSON into product folder if product exists
        v3Dao.findDigitalProduct(productId)?.let { prod ->
            val dir = File(prod.artifactDirectory)
            if (dir.exists() && dir.isDirectory) {
                File(dir, "landing_${lang.code}_$cc.html").writeText(
                    buildLocalizedHtml(listing, pricing),
                    Charsets.UTF_8,
                )
            }
        }

        // Also register an International SEO campaign in V3 Marketing studio
        v3Dao.upsertMarketingCampaign(
            MarketingCampaignEntity(
                campaignId = "mkt_intl_${lang.code}_${UUID.randomUUID().toString().take(6)}",
                campaignType = "INTERNATIONAL_SEO",
                title = "[$cc/${lang.code.uppercase(Locale.US)}] $titleLocalized",
                targetChannel = "Global Search & Localized Storefront ($cc)",
                affiliateProgram = "",
                destinationUrl = "",
                contentDraft = "$campaign\nSEO Keywords: $seoKeys\nComparison positioning: Transparent pricing (${pricing.currencySymbol}${pricing.regionalLocalizedDisplayPrice}), clear license, zero fake reviews.",
                seoKeywords = seoKeys,
                approvalStatus = "AWAITING_APPROVAL",
                clicksOrConversionsNote = "Human legal review required for $cc consumer compliance",
                updatedAtMs = System.currentTimeMillis(),
            ),
        )

        Result.success(listing)
    }

    suspend fun approveLegalReviewForListing(listingId: String, approved: Boolean): Result<LocalizedProductListingEntity> =
        withContext(Dispatchers.IO) {
            val existing = globalDao.findLocalizedListing(listingId)
                ?: return@withContext Result.failure(IllegalArgumentException("Localized listing not found."))
            val updated = existing.copy(
                legalReviewApproved = approved,
                publishStatus = if (approved) "READY_FOR_AUTHORIZED_PUBLISH" else "LEGAL_REVISION_NEEDED",
                updatedAtMs = System.currentTimeMillis(),
            )
            globalDao.upsertLocalizedListing(updated)
            Result.success(updated)
        }

    suspend fun generateAll10LanguagesForProduct(
        productId: String,
        productTitle: String,
        productSummary: String,
        basePriceUsd: Double,
    ): List<LocalizedProductListingEntity> = withContext(Dispatchers.IO) {
        SUPPORTED_LANGUAGES.mapNotNull { lang ->
            generateLocalizedListing(
                productId = productId,
                productTitle = productTitle,
                productSummary = productSummary,
                basePriceUsd = basePriceUsd,
                languageCode = lang.code,
                targetCountryCode = lang.defaultCountryCode,
            ).getOrNull()
        }
    }

    private fun buildTemplateTitle(title: String, langCode: String): String = when (langCode) {
        "ur" -> "$title — مکمل آٹومیشن اور ڈیجیٹل کٹ"
        "ar" -> "$title — حزمة الأتمتة والأدوات الرقمية"
        "es" -> "$title — Kit Profesional de Automatización IA"
        "fr" -> "$title — Suite Professionnelle d'Automatisation IA"
        "de" -> "$title — Professionelles KI-Automatisierungspaket"
        "pt" -> "$title — Pacote Profissional de Automação IA"
        "zh" -> "$title — AI 自动化工具套件"
        "ja" -> "$title — AI自動化プロフェッショナルキット"
        "hi" -> "$title — एआई ऑटोमेशन टूलकिट"
        else -> "$title — Global Production Kit"
    }

    private fun buildTemplateDescription(
        title: String,
        summary: String,
        lang: StoreLanguageSpec,
        pricing: CountryPricingBreakdown,
    ): String {
        val base = summary.ifBlank { "Verified software toolkit, landing page, documentation & QA suite." }
        return "[${lang.nativeName}] $title (${pricing.currencySymbol}${"%.2f".format(pricing.regionalLocalizedDisplayPrice)} ${pricing.displayCurrency} | Settled in ${pricing.actualSettlementCurrency}). $base ${lang.complianceNotice}"
    }

    private fun buildSeoKeywords(title: String, countryCode: String, langCode: String): String {
        val slugWords = title.lowercase(Locale.US).replace(Regex("[^a-z0-9 ]"), " ").trim().split(Regex("\\s+")).take(3).joinToString(" ")
        return "$slugWords, $slugWords $countryCode, ai automation tool $langCode, software download $countryCode, commercial license toolkit"
    }

    private fun buildLocalizedHtml(
        listing: LocalizedProductListingEntity,
        pricing: CountryPricingBreakdown,
    ): String {
        val dir = if (listing.languageCode in setOf("ar", "ur")) "rtl" else "ltr"
        val t = escapeHtml(listing.localizedTitle)
        val d = escapeHtml(listing.localizedDescription)
        val k = escapeHtml(listing.seoKeywords)
        return """
            <!DOCTYPE html>
            <html lang="${listing.languageCode}" dir="$dir">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <meta name="keywords" content="$k" />
              <meta name="description" content="${d.take(150)}" />
              <link rel="alternate" hreflang="${listing.languageCode}-${listing.countryCode}" href="./landing_${listing.languageCode}_${listing.countryCode}.html" />
              <title>$t (${listing.countryCode})</title>
            </head>
            <body style="font-family:system-ui,sans-serif;max-width:760px;margin:32px auto;padding:16px;">
              <h1>$t</h1>
              <p><strong>${pricing.currencySymbol}${"%.2f".format(pricing.regionalLocalizedDisplayPrice)} ${listing.currencyCode}</strong> (Settlement currency: ${listing.settlementCurrency})</p>
              <p>$d</p>
              <p><small>${escapeHtml(listing.complianceNotes)}</small></p>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    companion object {
        val SUPPORTED_LANGUAGES = listOf(
            StoreLanguageSpec("en", "English", "US", "Buy Verified License", "Includes transparent refund & licensing terms.", "Hello! Thank you for contacting support."),
            StoreLanguageSpec("ur", "اردو (Urdu)", "PK", "ابھی حاصل کریں", "واضح لائسنس اور ریفنڈ پالیسی شامل ہے۔", "السلام علیکم! آپ کی سپورٹ درخواست موصول ہو گئی ہے۔"),
            StoreLanguageSpec("ar", "العربية (Arabic)", "AE", "احصل على الترخيص", "يتضمن شروط الترخيص والاسترداد الواضحة.", "مرحبًا! شكرًا لتواصلك مع فريق الدعم."),
            StoreLanguageSpec("es", "Español (Spanish)", "ES", "Obtener Licencia", "Incluye política transparente de reembolso y licencia.", "¡Hola! Gracias por contactar con soporte."),
            StoreLanguageSpec("fr", "Français (French)", "FR", "Obtenir la Licence", "Conforme au droit de rétractation et RGPD UE.", "Bonjour ! Merci d'avoir contacté notre support."),
            StoreLanguageSpec("de", "Deutsch (German)", "DE", "Lizenz Erwerben", "DSGVO-konform mit klarer Widerrufsbelehrung.", "Hallo! Vielen Dank für Ihre Support-Anfrage."),
            StoreLanguageSpec("pt", "Português (Portuguese)", "BR", "Adquirir Licença", "Inclui termos transparentes de licença e reembolso.", "Olá! Obrigado por entrar em contato com o suporte."),
            StoreLanguageSpec("zh", "中文 (Chinese)", "SG", "获取授权", "包含明确的商业授权与退款说明。", "您好！感谢您联系技术支持。"),
            StoreLanguageSpec("ja", "日本語 (Japanese)", "JP", "ライセンスを購入", "特定商取引法に基づく表記と返金規定を含みます。", "お問い合わせありがとうございます。サポート担当です。"),
            StoreLanguageSpec("hi", "हिन्दी (Hindi)", "IN", "लाइसेंस प्राप्त करें", "स्पष्ट लाइसेंस और रिफंड नीति शामिल है।", "नमस्ते! सहायता टीम से संपर्क करने के लिए धन्यवाद।"),
        )
    }
}
