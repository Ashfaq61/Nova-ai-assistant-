package com.example.gaming.engine

data class SudokuSolveResult(
    val solved: Boolean,
    val solvedGrid: Array<IntArray>,
    val searchNodesExplored: Int,
    val constraintBacktracks: Int,
    val verifiedValid: Boolean,
    val formattedBoard: String,
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = solved.hashCode() * 31 + searchNodesExplored
}

data class PatternPuzzleResult(
    val inputSequence: List<Long>,
    val detectedRule: String,
    val nextTerm: Long?,
    val confidencePercent: Int,
)

class PuzzleAiEngine {

    fun defaultBenchmarkSudoku(): Array<IntArray> = arrayOf(
        intArrayOf(5, 3, 0, 0, 7, 0, 0, 0, 0),
        intArrayOf(6, 0, 0, 1, 9, 5, 0, 0, 0),
        intArrayOf(0, 9, 8, 0, 0, 0, 0, 6, 0),
        intArrayOf(8, 0, 0, 0, 6, 0, 0, 0, 3),
        intArrayOf(4, 0, 0, 8, 0, 3, 0, 0, 1),
        intArrayOf(7, 0, 0, 0, 2, 0, 0, 0, 6),
        intArrayOf(0, 6, 0, 0, 0, 0, 2, 8, 0),
        intArrayOf(0, 0, 0, 4, 1, 9, 0, 0, 5),
        intArrayOf(0, 0, 0, 0, 8, 0, 0, 7, 9),
    )

    fun solveSudoku(initialGrid: Array<IntArray>): SudokuSolveResult {
        val board = Array(9) { r -> initialGrid[r].copyOf() }
        if (!isInitialConsistent(board)) {
            return SudokuSolveResult(
                solved = false,
                solvedGrid = board,
                searchNodesExplored = 0,
                constraintBacktracks = 0,
                verifiedValid = false,
                formattedBoard = formatBoard(board),
            )
        }

        var nodes = 0
        var backtracks = 0

        fun candidates(r: Int, c: Int): List<Int> {
            val used = BooleanArray(10)
            for (i in 0..8) {
                used[board[r][i]] = true
                used[board[i][c]] = true
            }
            val br = (r / 3) * 3
            val bc = (c / 3) * 3
            for (dr in 0..2) {
                for (dc in 0..2) {
                    used[board[br + dr][bc + dc]] = true
                }
            }
            val list = ArrayList<Int>(9)
            for (v in 1..9) {
                if (!used[v]) list.add(v)
            }
            return list
        }

        fun backtrackMrv(): Boolean {
            nodes++
            var bestR = -1
            var bestC = -1
            var bestCands: List<Int>? = null

            for (r in 0..8) {
                for (c in 0..8) {
                    if (board[r][c] == 0) {
                        val cands = candidates(r, c)
                        if (cands.isEmpty()) return false
                        if (bestCands == null || cands.size < bestCands.size) {
                            bestR = r
                            bestC = c
                            bestCands = cands
                            if (cands.size == 1) break
                        }
                    }
                }
                if (bestCands?.size == 1) break
            }

            if (bestR == -1) return true // All cells filled cleanly

            for (v in bestCands!!) {
                board[bestR][bestC] = v
                if (backtrackMrv()) return true
                board[bestR][bestC] = 0
                backtracks++
            }
            return false
        }

        val solved = backtrackMrv()
        val verified = solved && isCompleteValidSudoku(board)
        return SudokuSolveResult(
            solved = solved,
            solvedGrid = board,
            searchNodesExplored = nodes,
            constraintBacktracks = backtracks,
            verifiedValid = verified,
            formattedBoard = formatBoard(board),
        )
    }

    fun isCompleteValidSudoku(board: Array<IntArray>): Boolean {
        if (board.size != 9) return false
        for (i in 0..8) {
            val rowMask = BooleanArray(10)
            val colMask = BooleanArray(10)
            for (j in 0..8) {
                val rv = board[i][j]
                val cv = board[j][i]
                if (rv !in 1..9 || rowMask[rv]) return false
                if (cv !in 1..9 || colMask[cv]) return false
                rowMask[rv] = true
                colMask[cv] = true
            }
        }
        for (br in 0..6 step 3) {
            for (bc in 0..6 step 3) {
                val boxMask = BooleanArray(10)
                for (dr in 0..2) {
                    for (dc in 0..2) {
                        val v = board[br + dr][bc + dc]
                        if (v !in 1..9 || boxMask[v]) return false
                        boxMask[v] = true
                    }
                }
            }
        }
        return true
    }

    private fun isInitialConsistent(board: Array<IntArray>): Boolean {
        if (board.size != 9) return false
        for (r in 0..8) {
            if (board[r].size != 9) return false
            val seen = BooleanArray(10)
            for (c in 0..8) {
                val v = board[r][c]
                if (v != 0) {
                    if (v !in 1..9 || seen[v]) return false
                    seen[v] = true
                }
            }
        }
        for (c in 0..8) {
            val seen = BooleanArray(10)
            for (r in 0..8) {
                val v = board[r][c]
                if (v != 0) {
                    if (seen[v]) return false
                    seen[v] = true
                }
            }
        }
        return true
    }

    fun solvePatternSequence(seq: List<Long>): PatternPuzzleResult {
        if (seq.size < 3) {
            return PatternPuzzleResult(seq, "Insufficient terms", null, 0)
        }
        val firstDiffs = seq.zipWithNext { a, b -> b - a }
        if (firstDiffs.distinct().size == 1) {
            val step = firstDiffs.first()
            return PatternPuzzleResult(
                inputSequence = seq,
                detectedRule = "Arithmetic progression (+$step)",
                nextTerm = seq.last() + step,
                confidencePercent = 99,
            )
        }
        val secondDiffs = firstDiffs.zipWithNext { a, b -> b - a }
        if (secondDiffs.distinct().size == 1) {
            val nextDiff = firstDiffs.last() + secondDiffs.first()
            return PatternPuzzleResult(
                inputSequence = seq,
                detectedRule = "Quadratic difference progression (2nd diff = ${secondDiffs.first()})",
                nextTerm = seq.last() + nextDiff,
                confidencePercent = 96,
            )
        }
        if (seq.all { it != 0L }) {
            val ratios = seq.zipWithNext { a, b -> if (b % a == 0L) b / a else null }
            if (ratios.none { it == null } && ratios.distinct().size == 1) {
                val r = ratios.first()!!
                return PatternPuzzleResult(
                    inputSequence = seq,
                    detectedRule = "Geometric progression (x$r)",
                    nextTerm = seq.last() * r,
                    confidencePercent = 98,
                )
            }
        }
        val isFibLike = (2 until seq.size).all { idx -> seq[idx] == seq[idx - 1] + seq[idx - 2] }
        if (isFibLike) {
            return PatternPuzzleResult(
                inputSequence = seq,
                detectedRule = "Fibonacci additive recurrence",
                nextTerm = seq[seq.lastIndex] + seq[seq.lastIndex - 1],
                confidencePercent = 97,
            )
        }
        return PatternPuzzleResult(seq, "No closed-form pattern verified", null, 20)
    }

    fun formatBoard(grid: Array<IntArray>): String = buildString {
        for (r in 0..8) {
            if (r == 3 || r == 6) append("------+-------+------\n")
            for (c in 0..8) {
                if (c == 3 || c == 6) append("| ")
                val v = grid[r][c]
                append(if (v == 0) "." else v.toString())
                append(' ')
            }
            if (r < 8) append('\n')
        }
    }
}
