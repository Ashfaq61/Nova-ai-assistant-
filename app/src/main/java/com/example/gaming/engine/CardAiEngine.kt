package com.example.gaming.engine

enum class CardAction { HIT, STAND, DOUBLE }

data class PlayingCard(val rank: Int, val label: String) {
    fun blackjackValue(): Int = when {
        rank == 1 -> 11
        rank >= 10 -> 10
        else -> rank
    }
}

data class CardHandDecision(
    val action: CardAction,
    val playerTotal: Int,
    val dealerUpCard: Int,
    val bustProbabilityIfHit: Double,
    val rationale: String,
)

data class CardSessionReport(
    val playerCards: List<String>,
    val dealerCards: List<String>,
    val playerTotal: Int,
    val dealerTotal: Int,
    val actionsTaken: List<String>,
    val outcome: String,
    val bustProbabilityAtStart: Double,
    val score: Double,
)

class CardAiEngine {

    fun calculateBustProbabilityIfHit(
        currentTotal: Int,
        hasUsableAce: Boolean,
        remainingShoe: List<PlayingCard>,
    ): Double {
        if (remainingShoe.isEmpty() || hasUsableAce || currentTotal <= 11) return 0.0
        val bustCards = remainingShoe.count { card ->
            val minValue = if (card.rank == 1) 1 else card.blackjackValue()
            currentTotal + minValue > 21
        }
        return bustCards.toDouble() / remainingShoe.size.toDouble()
    }

    fun evaluateHandTotal(cards: List<PlayingCard>): Pair<Int, Boolean> {
        var total = 0
        var acesAsEleven = 0
        for (c in cards) {
            val v = c.blackjackValue()
            total += v
            if (c.rank == 1) acesAsEleven++
        }
        while (total > 21 && acesAsEleven > 0) {
            total -= 10
            acesAsEleven--
        }
        return total to (acesAsEleven > 0)
    }

    fun decideOptimalAction(
        playerCards: List<PlayingCard>,
        dealerUpCard: PlayingCard,
        remainingShoe: List<PlayingCard>,
    ): CardHandDecision {
        val (total, soft) = evaluateHandTotal(playerCards)
        val dealerVal = dealerUpCard.blackjackValue()
        val bustProb = calculateBustProbabilityIfHit(total, soft, remainingShoe)

        val action = when {
            total >= 19 -> CardAction.STAND
            total == 11 && playerCards.size == 2 && dealerVal in 2..10 -> CardAction.DOUBLE
            !soft && total >= 17 -> CardAction.STAND
            !soft && total in 13..16 && dealerVal in 2..6 -> CardAction.STAND
            !soft && total == 12 && dealerVal in 4..6 -> CardAction.STAND
            soft && total == 18 && dealerVal in 2..8 -> CardAction.STAND
            total <= 11 -> CardAction.HIT
            bustProb > 0.65 && dealerVal <= 6 -> CardAction.STAND
            else -> CardAction.HIT
        }

        val rationale = "Total=$total (${if (soft) "Soft" else "Hard"}) vs Dealer $dealerVal; " +
            "exact shoe bust prob=${"%.1f".format(bustProb * 100)}%"

        return CardHandDecision(
            action = action,
            playerTotal = total,
            dealerUpCard = dealerVal,
            bustProbabilityIfHit = bustProb,
            rationale = rationale,
        )
    }

    fun playVerifiedBlackjackHand(seed: Long = 77L): CardSessionReport {
        val shoe = buildShuffledShoe(seed).toMutableList()
        val player = mutableListOf(shoe.removeFirst(), shoe.removeFirst())
        val dealer = mutableListOf(shoe.removeFirst(), shoe.removeFirst())
        val actions = mutableListOf<String>()

        val initialDecision = decideOptimalAction(player, dealer.first(), shoe)
        val initialBustProb = initialDecision.bustProbabilityIfHit

        var safetySteps = 0
        while (safetySteps++ < 6) {
            val (total, _) = evaluateHandTotal(player)
            if (total >= 21) break
            val decision = decideOptimalAction(player, dealer.first(), shoe)
            actions.add("${decision.action.name} (${decision.rationale})")
            if (decision.action == CardAction.STAND) break
            player.add(shoe.removeFirst())
            if (decision.action == CardAction.DOUBLE) break
        }

        val (playerTotal, _) = evaluateHandTotal(player)
        while (evaluateHandTotal(dealer).first < 17 && playerTotal <= 21) {
            dealer.add(shoe.removeFirst())
        }
        val (dealerTotal, _) = evaluateHandTotal(dealer)

        val outcome = when {
            playerTotal > 21 -> "LOSS"
            dealerTotal > 21 -> "WIN"
            playerTotal > dealerTotal -> "WIN"
            playerTotal < dealerTotal -> "LOSS"
            else -> "DRAW"
        }
        val score = when (outcome) {
            "WIN" -> 100.0
            "DRAW" -> 50.0
            else -> 15.0
        }

        return CardSessionReport(
            playerCards = player.map { it.label },
            dealerCards = dealer.map { it.label },
            playerTotal = playerTotal,
            dealerTotal = dealerTotal,
            actionsTaken = actions.ifEmpty { listOf("STAND (natural)") },
            outcome = outcome,
            bustProbabilityAtStart = initialBustProb,
            score = score,
        )
    }

    private fun buildShuffledShoe(seed: Long): List<PlayingCard> {
        val labels = mapOf(1 to "A", 11 to "J", 12 to "Q", 13 to "K")
        val deck = mutableListOf<PlayingCard>()
        val suits = listOf("S", "H", "D", "C")
        for (suit in suits) {
            for (rank in 1..13) {
                val lbl = "${labels[rank] ?: rank.toString()}$suit"
                deck.add(PlayingCard(rank, lbl))
            }
        }
        val rng = java.util.Random(seed)
        return deck.shuffled(rng)
    }
}
