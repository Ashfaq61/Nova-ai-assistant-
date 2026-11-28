package com.example.gaming.domain

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.QaSupportStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GameDiscoveryService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
) {

    fun builtInAdapterCatalog(): List<GameCatalogItem> = listOf(
        GameCatalogItem(
            id = "builtin_chess_minimax",
            gameName = "Nova Chess Arena (8x8)",
            packageOrUrl = "sandbox://nova/chess-v5",
            sourceType = "BUILTIN_ADAPTER",
            category = GameCategory.CHESS.name,
            rulesSummary = "Standard 8x8 chess rules with check legality, piece promotion, and endgame evaluation.",
            supportedControls = "UCI move coordinates, board state grid",
            androidCompatible = true,
            automationPermission = "SANDBOX_FULL",
            hasDemoMode = true,
            compatibilityScore = 98L,
            qaStatus = QaSupportStatus.FULLY_SUPPORTED.name,
            qaPassedChecks = 9L,
            qaTotalChecks = 9L,
            aiEngineName = "ChessAiEngine (Alpha-Beta Minimax)",
            moduleVersion = "5.0.1",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Local autonomous benchmark & strategy research (no deposit)",
        ),
        GameCatalogItem(
            id = "builtin_sudoku_logic",
            gameName = "Sudoku & Logic Solver (9x9)",
            packageOrUrl = "sandbox://nova/sudoku-v5",
            sourceType = "BUILTIN_ADAPTER",
            category = GameCategory.PUZZLE.name,
            rulesSummary = "9x9 Latin square + 3x3 subgrid constraints plus sequence recurrence puzzles.",
            supportedControls = "Grid cell insertion, constraint propagation",
            androidCompatible = true,
            automationPermission = "SANDBOX_FULL",
            hasDemoMode = true,
            compatibilityScore = 99L,
            qaStatus = QaSupportStatus.FULLY_SUPPORTED.name,
            qaPassedChecks = 9L,
            qaTotalChecks = 9L,
            aiEngineName = "PuzzleAiEngine (MRV Backtracking)",
            moduleVersion = "5.0.1",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Free offline logic solving & deterministic verification",
        ),
        GameCatalogItem(
            id = "builtin_racing_sim",
            gameName = "Velocity Track Sim (3-Lane)",
            packageOrUrl = "sandbox://nova/racing-v5",
            sourceType = "BUILTIN_ADAPTER",
            category = GameCategory.RACING.name,
            rulesSummary = "Multi-lane dynamic traffic avoidance with lookahead speed modulation and collision penalty.",
            supportedControls = "LEFT / STAY / RIGHT steering + ACCELERATE / COAST / BRAKE",
            androidCompatible = true,
            automationPermission = "SANDBOX_FULL",
            hasDemoMode = true,
            compatibilityScore = 94L,
            qaStatus = QaSupportStatus.FULLY_SUPPORTED.name,
            qaPassedChecks = 9L,
            qaTotalChecks = 9L,
            aiEngineName = "RacingAiEngine (Lookahead Kinematic Controller)",
            moduleVersion = "5.0.0",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Offline autonomous track simulation & parameter tuning",
        ),
        GameCatalogItem(
            id = "builtin_arcade_dodge",
            gameName = "Orbital Dodge & Intercept",
            packageOrUrl = "sandbox://nova/arcade-v5",
            sourceType = "BUILTIN_ADAPTER",
            category = GameCategory.ARCADE.name,
            rulesSummary = "Real-time falling hazard avoidance and energy star interception across 7 columns.",
            supportedControls = "LEFT / STAY / RIGHT frame reaction",
            androidCompatible = true,
            automationPermission = "SANDBOX_FULL",
            hasDemoMode = true,
            compatibilityScore = 93L,
            qaStatus = QaSupportStatus.FULLY_SUPPORTED.name,
            qaPassedChecks = 9L,
            qaTotalChecks = 9L,
            aiEngineName = "ArcadeAiEngine (2-Frame Trajectory Utility)",
            moduleVersion = "5.0.0",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Offline frame-reaction learning lab",
        ),
        GameCatalogItem(
            id = "builtin_quiz_trivia",
            gameName = "Open Trivia Knowledge Arena",
            packageOrUrl = "https://opentdb.com",
            sourceType = "OFFICIAL_API",
            category = GameCategory.QUIZ.name,
            rulesSummary = "Live multiple-choice trivia verified via Open Trivia DB API & Gemini reasoning.",
            supportedControls = "Option selection + confidence threshold check",
            androidCompatible = true,
            automationPermission = "API_SANDBOX_ALLOWED",
            hasDemoMode = true,
            compatibilityScore = 90L,
            qaStatus = QaSupportStatus.FULLY_SUPPORTED.name,
            qaPassedChecks = 8L,
            qaTotalChecks = 9L,
            aiEngineName = "QuizAiEngine (OpenTDB + Gemini Flash)",
            moduleVersion = "5.0.0",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Educational & skill quiz practice (zero deposit)",
        ),
        GameCatalogItem(
            id = "builtin_card_blackjack",
            gameName = "Blackjack 21 Probability Lab",
            packageOrUrl = "sandbox://nova/card21-v5",
            sourceType = "BUILTIN_ADAPTER",
            category = GameCategory.CARD.name,
            rulesSummary = "52-card shoe simulation calculating exact remaining-card bust probability & EV play.",
            supportedControls = "HIT / STAND / DOUBLE strategy evaluator",
            androidCompatible = true,
            automationPermission = "SANDBOX_DEMO_ONLY",
            hasDemoMode = true,
            compatibilityScore = 92L,
            qaStatus = QaSupportStatus.DEMO_ONLY.name,
            qaPassedChecks = 8L,
            qaTotalChecks = 9L,
            aiEngineName = "CardAiEngine (Exact Shoe EV Engine)",
            moduleVersion = "5.0.0",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Demo & probability training only — zero real-money wagering",
        ),
        GameCatalogItem(
            id = "builtin_crash_aviator_demo",
            gameName = "Aviator / Crash Statistical Lab",
            packageOrUrl = "sandbox://nova/crash-demo-v5",
            sourceType = "BUILTIN_ADAPTER",
            category = GameCategory.CRASH_DEMO.name,
            rulesSummary = "Heavy-tailed crash curve backtesting & variance telemetry. Never guarantees round prediction.",
            supportedControls = "DEMO_ONLY target multiplier backtest",
            androidCompatible = true,
            automationPermission = "DEMO_ANALYSIS_ONLY",
            hasDemoMode = true,
            compatibilityScore = 88L,
            qaStatus = QaSupportStatus.DEMO_ONLY.name,
            qaPassedChecks = 7L,
            qaTotalChecks = 9L,
            aiEngineName = "CrashAnalyzerEngine (Distribution & Risk Lab)",
            moduleVersion = "5.0.0",
            marketplaceInstalled = true,
            pakistanEligible = false,
            rewardConditions = "STRICT DEMO ONLY: Real-money betting disabled by Fair-Play Policy",
        ),
        GameCatalogItem(
            id = "reward_chess_lichess_studies",
            gameName = "Lichess Daily Puzzle & Open Chess",
            packageOrUrl = "https://lichess.org/api/puzzle/daily",
            sourceType = "OFFICIAL_API",
            category = GameCategory.REWARD_SKILL.name,
            rulesSummary = "Official public Lichess puzzle API for tactical training. Strictly analysis-only; no automated ranked play.",
            supportedControls = "Read-only board analysis & move study",
            androidCompatible = true,
            automationPermission = "ANALYSIS_ONLY_TOS",
            hasDemoMode = true,
            compatibilityScore = 82L,
            qaStatus = QaSupportStatus.ANALYSIS_ONLY.name,
            qaPassedChecks = 6L,
            qaTotalChecks = 9L,
            aiEngineName = "ChessAiEngine (Analysis Mode)",
            moduleVersion = "5.0.0",
            marketplaceInstalled = true,
            pakistanEligible = true,
            rewardConditions = "Free open skill competition practice (human must play official rated games manually)",
        ),
        GameCatalogItem(
            id = "reward_kaggle_open_competitions",
            gameName = "Open Coding & AI Game Competitions",
            packageOrUrl = "https://www.codingame.com",
            sourceType = "WEB_PLATFORM",
            category = GameCategory.REWARD_SKILL.name,
            rulesSummary = "Legitimate programming & bot arena platform where autonomous AI agents are explicitly welcomed.",
            supportedControls = "Official arena bot submissions",
            androidCompatible = true,
            automationPermission = "BOT_ARENA_PERMITTED",
            hasDemoMode = true,
            compatibilityScore = 86L,
            qaStatus = QaSupportStatus.PARTIALLY_SUPPORTED.name,
            qaPassedChecks = 7L,
            qaTotalChecks = 9L,
            aiEngineName = "Strategy Research + Chess/Puzzle AI",
            moduleVersion = "5.0.0",
            marketplaceInstalled = false,
            pakistanEligible = true,
            rewardConditions = "Zero joining fee • Works in Pakistan • Prizes/job visibility verified on official site",
        ),
    )

    fun discoverInstalledAndroidGames(context: Context): List<GameCatalogItem> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val results = mutableListOf<GameCatalogItem>()
        for (info in resolveInfos) {
            val appInfo = info.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName ?: continue
            if (pkg == context.packageName) continue

            val isDeclaredGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appInfo.category == ApplicationInfo.CATEGORY_GAME
            } else {
                @Suppress("DEPRECATION")
                (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            }
            val label = info.loadLabel(pm).toString().trim()
            val inferredGame = isDeclaredGame ||
                label.contains("chess", ignoreCase = true) ||
                label.contains("sudoku", ignoreCase = true) ||
                label.contains("puzzle", ignoreCase = true) ||
                label.contains("racing", ignoreCase = true) ||
                label.contains("ludo", ignoreCase = true) ||
                label.contains("quiz", ignoreCase = true)
            if (!inferredGame || label.isBlank()) continue

            val category = inferCategory(label, pkg)
            results.add(
                GameCatalogItem(
                    id = "installed_${pkg.replace('.', '_')}",
                    gameName = label,
                    packageOrUrl = pkg,
                    sourceType = "INSTALLED_ANDROID_APP",
                    category = category.name,
                    rulesSummary = "Installed Android app detected via launcher query. External apps default to Vision Analysis Only unless permitted.",
                    supportedControls = "Accessibility foreground inspection + Screenshot Vision",
                    androidCompatible = true,
                    automationPermission = "USER_ANALYSIS_ONLY",
                    hasDemoMode = false,
                    compatibilityScore = 64L,
                    qaStatus = QaSupportStatus.ANALYSIS_ONLY.name,
                    qaPassedChecks = 4L,
                    qaTotalChecks = 9L,
                    aiEngineName = "GameVisionEngine (Gemini Multimodal)",
                    moduleVersion = "installed",
                    marketplaceInstalled = true,
                    pakistanEligible = true,
                    rewardConditions = "Do not automate competitive multiplayer apps; vision/study assist only.",
                )
            )
        }
        return results.distinctBy { it.packageOrUrl }
    }

    suspend fun discoverExternalOpenSourceAndApiGames(): Pair<List<GameCatalogItem>, List<String>> =
        withContext(Dispatchers.IO) {
            val discovered = mutableListOf<GameCatalogItem>()
            val notes = mutableListOf<String>()

            // 1. GitHub Open-Source Android Games
            runCatching {
                val req = Request.Builder()
                    .url("https://api.github.com/search/repositories?q=topic:android-game+stars:>80&sort=stars&per_page=4")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "NovaEarningAI-Gaming/5.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("GitHub Search HTTP ${resp.code}")
                    val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val repo = items.optJSONObject(i) ?: continue
                            val fullName = repo.optString("full_name").trim()
                            val htmlUrl = repo.optString("html_url").trim()
                            val desc = repo.optString("description").ifBlank { "Open-source Android game project on GitHub" }
                            if (fullName.isBlank() || htmlUrl.isBlank()) continue
                            val cat = inferCategory("$fullName $desc", htmlUrl)
                            discovered.add(
                                GameCatalogItem(
                                    id = "gh_${fullName.lowercase().replace(Regex("[^a-z0-9]"), "_").take(50)}",
                                    gameName = fullName.substringAfter('/'),
                                    packageOrUrl = htmlUrl,
                                    sourceType = "GITHUB_OPEN_SOURCE",
                                    category = cat.name,
                                    rulesSummary = desc.take(400),
                                    supportedControls = "Open-source project inspection (requires user approval before install)",
                                    androidCompatible = true,
                                    automationPermission = "OPEN_SOURCE_INSPECT",
                                    hasDemoMode = true,
                                    compatibilityScore = 72L,
                                    qaStatus = QaSupportStatus.ANALYSIS_ONLY.name,
                                    qaPassedChecks = 5L,
                                    qaTotalChecks = 9L,
                                    aiEngineName = "Strategy Research + Source Inspection",
                                    moduleVersion = "github",
                                    marketplaceInstalled = false,
                                    pakistanEligible = true,
                                    rewardConditions = "Never auto-installed; inspect source and license first.",
                                )
                            )
                        }
                    }
                    notes.add("GitHub open-source search returned ${discovered.size} game repositories.")
                }
            }.onFailure { err ->
                notes.add("GitHub open-source game search unavailable: ${err.message}")
            }

            // 2. Verify Lichess Daily Puzzle API availability
            runCatching {
                val req = Request.Builder()
                    .url("https://lichess.org/api/puzzle/daily")
                    .header("User-Agent", "NovaEarningAI-Gaming/5.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val puzzleId = json.optJSONObject("puzzle")?.optString("id").orEmpty()
                        if (puzzleId.isNotBlank()) {
                            notes.add("Verified live Lichess Daily Puzzle API (id=$puzzleId).")
                        }
                    }
                }
            }

            discovered to notes
        }

    private fun inferCategory(name: String, ref: String): GameCategory {
        val text = "$name $ref".lowercase()
        return when {
            text.contains("chess") || text.contains("lichess") -> GameCategory.CHESS
            text.contains("sudoku") || text.contains("puzzle") || text.contains("2048") -> GameCategory.PUZZLE
            text.contains("rac") || text.contains("drift") || text.contains("car") -> GameCategory.RACING
            text.contains("quiz") || text.contains("trivia") -> GameCategory.QUIZ
            text.contains("card") || text.contains("poker") || text.contains("blackjack") -> GameCategory.CARD
            text.contains("crash") || text.contains("aviator") -> GameCategory.CRASH_DEMO
            else -> GameCategory.ARCADE
        }
    }
}
