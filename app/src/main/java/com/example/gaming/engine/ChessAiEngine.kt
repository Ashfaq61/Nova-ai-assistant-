package com.example.gaming.engine

import kotlin.math.max
import kotlin.math.min

enum class ChessColor { WHITE, BLACK; fun opposite() = if (this == WHITE) BLACK else WHITE }

enum class ChessPieceType(val symbol: Char, val materialValue: Int) {
    PAWN('P', 100),
    KNIGHT('N', 320),
    BISHOP('B', 330),
    ROOK('R', 500),
    QUEEN('Q', 900),
    KING('K', 20000),
}

data class ChessPiece(val type: ChessPieceType, val color: ChessColor) {
    fun charCode(): Char = if (color == ChessColor.WHITE) type.symbol else type.symbol.lowercaseChar()
}

data class ChessMove(
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val promotion: ChessPieceType? = null,
) {
    fun toUci(): String {
        val fCol = ('a' + fromCol)
        val fRow = (8 - fromRow)
        val tCol = ('a' + toCol)
        val tRow = (8 - toRow)
        val promo = promotion?.symbol?.lowercaseChar()?.toString().orEmpty()
        return "$fCol$fRow$tCol$tRow$promo"
    }
}

data class ChessMatchReport(
    val winner: String,
    val moveHistory: List<String>,
    val totalPlies: Int,
    val finalEvalCentipawns: Int,
    val whiteMaterial: Int,
    val blackMaterial: Int,
    val endgameDetected: Boolean,
    val finalBoardAscii: String,
)

class ChessAiEngine {

    class BoardState(
        val grid: Array<Array<ChessPiece?>> = Array(8) { arrayOfNulls(8) },
        var turn: ChessColor = ChessColor.WHITE,
        var halfMoveClock: Int = 0,
    ) {
        fun copy(): BoardState {
            val nextGrid = Array(8) { r -> Array(8) { c -> grid[r][c] } }
            return BoardState(nextGrid, turn, halfMoveClock)
        }

        fun applyMove(move: ChessMove): BoardState {
            val next = copy()
            val moving = next.grid[move.fromRow][move.fromCol] ?: return next
            val captured = next.grid[move.toRow][move.toCol]
            next.grid[move.fromRow][move.fromCol] = null
            val placed = if (move.promotion != null) {
                ChessPiece(move.promotion, moving.color)
            } else {
                moving
            }
            next.grid[move.toRow][move.toCol] = placed
            next.halfMoveClock = if (moving.type == ChessPieceType.PAWN || captured != null) 0 else halfMoveClock + 1
            next.turn = turn.opposite()
            return next
        }

        fun toAscii(): String = buildString {
            for (r in 0..7) {
                append("${8 - r} ")
                for (c in 0..7) {
                    append(grid[r][c]?.charCode() ?: '.')
                    append(' ')
                }
                append('\n')
            }
            append("  a b c d e f g h")
        }

        companion object {
            fun standardInitial(): BoardState = fromFenRows(
                listOf(
                    "rnbqkbnr",
                    "pppppppp",
                    "........",
                    "........",
                    "........",
                    "........",
                    "PPPPPPPP",
                    "RNBQKBNR",
                ),
                ChessColor.WHITE,
            )

            fun fromFenRows(rows: List<String>, turn: ChessColor = ChessColor.WHITE): BoardState {
                val b = BoardState(turn = turn)
                for (r in 0 until min(8, rows.size)) {
                    val rowStr = rows[r]
                    for (c in 0 until min(8, rowStr.length)) {
                        val ch = rowStr[c]
                        if (ch == '.') continue
                        val color = if (ch.isUpperCase()) ChessColor.WHITE else ChessColor.BLACK
                        val type = ChessPieceType.entries.firstOrNull { it.symbol == ch.uppercaseChar() }
                        if (type != null) {
                            b.grid[r][c] = ChessPiece(type, color)
                        }
                    }
                }
                return b
            }
        }
    }

    fun generateLegalMoves(board: BoardState, color: ChessColor = board.turn): List<ChessMove> {
        val pseudoMoves = generatePseudoLegalMoves(board, color)
        return pseudoMoves.filter { move ->
            val after = board.applyMove(move)
            !isKingInCheck(after, color)
        }
    }

    fun isKingInCheck(board: BoardState, kingColor: ChessColor): Boolean {
        var kingRow = -1
        var kingCol = -1
        for (r in 0..7) {
            for (c in 0..7) {
                val p = board.grid[r][c]
                if (p != null && p.color == kingColor && p.type == ChessPieceType.KING) {
                    kingRow = r
                    kingCol = c
                    break
                }
            }
        }
        if (kingRow == -1) return true
        return isSquareAttacked(board, kingRow, kingCol, kingColor.opposite())
    }

    fun isSquareAttacked(board: BoardState, row: Int, col: Int, byColor: ChessColor): Boolean {
        // Pawn attacks
        val pawnDir = if (byColor == ChessColor.WHITE) 1 else -1
        for (dc in listOf(-1, 1)) {
            val pr = row + pawnDir
            val pc = col + dc
            if (inBounds(pr, pc)) {
                val p = board.grid[pr][pc]
                if (p != null && p.color == byColor && p.type == ChessPieceType.PAWN) return true
            }
        }
        // Knight attacks
        for ((dr, dc) in KNIGHT_OFFSETS) {
            val nr = row + dr
            val nc = col + dc
            if (inBounds(nr, nc)) {
                val p = board.grid[nr][nc]
                if (p != null && p.color == byColor && p.type == ChessPieceType.KNIGHT) return true
            }
        }
        // King attacks
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val kr = row + dr
                val kc = col + dc
                if (inBounds(kr, kc)) {
                    val p = board.grid[kr][kc]
                    if (p != null && p.color == byColor && p.type == ChessPieceType.KING) return true
                }
            }
        }
        // Orthogonal sliding (Rook / Queen)
        for ((dr, dc) in ORTHOGONAL_DIRS) {
            var rr = row + dr
            var cc = col + dc
            while (inBounds(rr, cc)) {
                val p = board.grid[rr][cc]
                if (p != null) {
                    if (p.color == byColor && (p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                rr += dr
                cc += dc
            }
        }
        // Diagonal sliding (Bishop / Queen)
        for ((dr, dc) in DIAGONAL_DIRS) {
            var rr = row + dr
            var cc = col + dc
            while (inBounds(rr, cc)) {
                val p = board.grid[rr][cc]
                if (p != null) {
                    if (p.color == byColor && (p.type == ChessPieceType.BISHOP || p.type == ChessPieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                rr += dr
                cc += dc
            }
        }
        return false
    }

    fun findBestMoveAlphaBeta(
        board: BoardState,
        depth: Int = 2,
    ): Pair<ChessMove?, Int> {
        val legal = orderMoves(board, generateLegalMoves(board, board.turn))
        if (legal.isEmpty()) {
            val score = if (isKingInCheck(board, board.turn)) -100_000 else 0
            return null to score
        }
        val maximizing = board.turn == ChessColor.WHITE
        var bestMove: ChessMove = legal.first()
        var bestScore = if (maximizing) Int.MIN_VALUE / 2 else Int.MAX_VALUE / 2
        var alpha = Int.MIN_VALUE / 2
        var beta = Int.MAX_VALUE / 2

        for (move in legal) {
            val child = board.applyMove(move)
            val eval = alphaBeta(child, depth - 1, alpha, beta)
            if (maximizing) {
                if (eval > bestScore) {
                    bestScore = eval
                    bestMove = move
                }
                alpha = max(alpha, eval)
            } else {
                if (eval < bestScore) {
                    bestScore = eval
                    bestMove = move
                }
                beta = min(beta, eval)
            }
        }
        return bestMove to bestScore
    }

    private fun alphaBeta(
        board: BoardState,
        depth: Int,
        initialAlpha: Int,
        initialBeta: Int,
    ): Int {
        val legal = generateLegalMoves(board, board.turn)
        if (legal.isEmpty()) {
            return if (isKingInCheck(board, board.turn)) {
                if (board.turn == ChessColor.WHITE) -90_000 - depth else 90_000 + depth
            } else {
                0
            }
        }
        if (depth <= 0) {
            return evaluatePosition(board)
        }

        val ordered = orderMoves(board, legal)
        var alpha = initialAlpha
        var beta = initialBeta
        return if (board.turn == ChessColor.WHITE) {
            var value = Int.MIN_VALUE / 2
            for (move in ordered) {
                value = max(value, alphaBeta(board.applyMove(move), depth - 1, alpha, beta))
                alpha = max(alpha, value)
                if (alpha >= beta) break
            }
            value
        } else {
            var value = Int.MAX_VALUE / 2
            for (move in ordered) {
                value = min(value, alphaBeta(board.applyMove(move), depth - 1, alpha, beta))
                beta = min(beta, value)
                if (beta <= alpha) break
            }
            value
        }
    }

    fun isEndgame(board: BoardState): Boolean {
        var nonKingMaterial = 0
        for (r in 0..7) {
            for (c in 0..7) {
                val p = board.grid[r][c] ?: continue
                if (p.type != ChessPieceType.KING && p.type != ChessPieceType.PAWN) {
                    nonKingMaterial += p.type.materialValue
                }
            }
        }
        return nonKingMaterial <= 2600
    }

    fun evaluatePosition(board: BoardState): Int {
        val endgame = isEndgame(board)
        var score = 0
        for (r in 0..7) {
            for (c in 0..7) {
                val p = board.grid[r][c] ?: continue
                val sign = if (p.color == ChessColor.WHITE) 1 else -1
                val pstRow = if (p.color == ChessColor.WHITE) r else 7 - r
                val centerBonus = (3 - kotlin.math.abs(3 - c)) + (3 - kotlin.math.abs(3 - r))
                val positional = when (p.type) {
                    ChessPieceType.PAWN -> {
                        val advance = (6 - pstRow) * 10
                        advance + if (endgame) advance else centerBonus * 3
                    }
                    ChessPieceType.KNIGHT, ChessPieceType.BISHOP -> centerBonus * 7
                    ChessPieceType.ROOK -> if (pstRow == 1) 20 else 5
                    ChessPieceType.QUEEN -> centerBonus * 3
                    ChessPieceType.KING -> if (endgame) centerBonus * 12 else (pstRow - 4) * 6
                }
                score += sign * (p.type.materialValue + positional)
            }
        }
        return score
    }

    fun playAutonomousSandboxMatch(
        maxPlies: Int = 24,
        whiteDepth: Int = 2,
        blackDepth: Int = 1,
    ): ChessMatchReport {
        var board = BoardState.standardInitial()
        val moves = mutableListOf<String>()
        var winner = "ONGOING_LIMIT"

        for (ply in 1..maxPlies) {
            val depth = if (board.turn == ChessColor.WHITE) whiteDepth else blackDepth
            val (bestMove, _) = findBestMoveAlphaBeta(board, depth = depth)
            if (bestMove == null) {
                winner = if (isKingInCheck(board, board.turn)) {
                    if (board.turn == ChessColor.WHITE) "BLACK_CHECKMATE" else "WHITE_CHECKMATE"
                } else {
                    "STALEMATE_DRAW"
                }
                break
            }
            moves.add("${ply}.${bestMove.toUci()}")
            board = board.applyMove(bestMove)
            if (board.halfMoveClock >= 100) {
                winner = "FIFTY_MOVE_DRAW"
                break
            }
        }

        val finalEval = evaluatePosition(board)
        val (wMat, bMat) = countMaterial(board)
        if (winner == "ONGOING_LIMIT") {
            winner = when {
                finalEval >= 120 -> "WHITE_ADVANTAGE"
                finalEval <= -120 -> "BLACK_ADVANTAGE"
                else -> "BALANCED_DRAW"
            }
        }

        return ChessMatchReport(
            winner = winner,
            moveHistory = moves,
            totalPlies = moves.size,
            finalEvalCentipawns = finalEval,
            whiteMaterial = wMat,
            blackMaterial = bMat,
            endgameDetected = isEndgame(board),
            finalBoardAscii = board.toAscii(),
        )
    }

    private fun countMaterial(board: BoardState): Pair<Int, Int> {
        var w = 0
        var b = 0
        for (r in 0..7) {
            for (c in 0..7) {
                val p = board.grid[r][c] ?: continue
                if (p.type == ChessPieceType.KING) continue
                if (p.color == ChessColor.WHITE) w += p.type.materialValue else b += p.type.materialValue
            }
        }
        return w to b
    }

    private fun orderMoves(board: BoardState, moves: List<ChessMove>): List<ChessMove> =
        moves.sortedByDescending { m ->
            val target = board.grid[m.toRow][m.toCol]?.type?.materialValue ?: 0
            val promo = m.promotion?.materialValue ?: 0
            target * 10 + promo
        }

    private fun generatePseudoLegalMoves(board: BoardState, color: ChessColor): List<ChessMove> {
        val out = mutableListOf<ChessMove>()
        for (r in 0..7) {
            for (c in 0..7) {
                val piece = board.grid[r][c] ?: continue
                if (piece.color != color) continue
                when (piece.type) {
                    ChessPieceType.PAWN -> addPawnMoves(board, r, c, color, out)
                    ChessPieceType.KNIGHT -> addJumpMoves(board, r, c, color, KNIGHT_OFFSETS, out)
                    ChessPieceType.KING -> {
                        for (dr in -1..1) {
                            for (dc in -1..1) {
                                if (dr == 0 && dc == 0) continue
                                val nr = r + dr
                                val nc = c + dc
                                if (inBounds(nr, nc) && board.grid[nr][nc]?.color != color) {
                                    out.add(ChessMove(r, c, nr, nc))
                                }
                            }
                        }
                    }
                    ChessPieceType.BISHOP -> addSlidingMoves(board, r, c, color, DIAGONAL_DIRS, out)
                    ChessPieceType.ROOK -> addSlidingMoves(board, r, c, color, ORTHOGONAL_DIRS, out)
                    ChessPieceType.QUEEN -> {
                        addSlidingMoves(board, r, c, color, DIAGONAL_DIRS, out)
                        addSlidingMoves(board, r, c, color, ORTHOGONAL_DIRS, out)
                    }
                }
            }
        }
        return out
    }

    private fun addPawnMoves(
        board: BoardState,
        r: Int,
        c: Int,
        color: ChessColor,
        out: MutableList<ChessMove>,
    ) {
        val dir = if (color == ChessColor.WHITE) -1 else 1
        val startRow = if (color == ChessColor.WHITE) 6 else 1
        val promoRow = if (color == ChessColor.WHITE) 0 else 7
        val oneR = r + dir
        if (inBounds(oneR, c) && board.grid[oneR][c] == null) {
            if (oneR == promoRow) {
                out.add(ChessMove(r, c, oneR, c, ChessPieceType.QUEEN))
            } else {
                out.add(ChessMove(r, c, oneR, c))
                val twoR = r + dir * 2
                if (r == startRow && inBounds(twoR, c) && board.grid[twoR][c] == null) {
                    out.add(ChessMove(r, c, twoR, c))
                }
            }
        }
        for (dc in listOf(-1, 1)) {
            val cr = r + dir
            val cc = c + dc
            if (inBounds(cr, cc)) {
                val target = board.grid[cr][cc]
                if (target != null && target.color != color) {
                    if (cr == promoRow) {
                        out.add(ChessMove(r, c, cr, cc, ChessPieceType.QUEEN))
                    } else {
                        out.add(ChessMove(r, c, cr, cc))
                    }
                }
            }
        }
    }

    private fun addJumpMoves(
        board: BoardState,
        r: Int,
        c: Int,
        color: ChessColor,
        offsets: List<Pair<Int, Int>>,
        out: MutableList<ChessMove>,
    ) {
        for ((dr, dc) in offsets) {
            val nr = r + dr
            val nc = c + dc
            if (inBounds(nr, nc) && board.grid[nr][nc]?.color != color) {
                out.add(ChessMove(r, c, nr, nc))
            }
        }
    }

    private fun addSlidingMoves(
        board: BoardState,
        r: Int,
        c: Int,
        color: ChessColor,
        dirs: List<Pair<Int, Int>>,
        out: MutableList<ChessMove>,
    ) {
        for ((dr, dc) in dirs) {
            var nr = r + dr
            var nc = c + dc
            while (inBounds(nr, nc)) {
                val occupant = board.grid[nr][nc]
                if (occupant == null) {
                    out.add(ChessMove(r, c, nr, nc))
                } else {
                    if (occupant.color != color) {
                        out.add(ChessMove(r, c, nr, nc))
                    }
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }

    private fun inBounds(r: Int, c: Int): Boolean = r in 0..7 && c in 0..7

    companion object {
        private val KNIGHT_OFFSETS = listOf(
            -2 to -1, -2 to 1, -1 to -2, -1 to 2,
            1 to -2, 1 to 2, 2 to -1, 2 to 1,
        )
        private val ORTHOGONAL_DIRS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        private val DIAGONAL_DIRS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    }
}
