package com.engtap.app.core.ocr

import kotlin.math.max
import kotlin.math.min

/**
 * Snapshot of a visible AccessibilityNodeInfo's text and screen bounds.
 * Extracted synchronously before taking the screenshot so no AccessibilityNodeInfo leaks.
 */
data class AccessibilityTextNode(
    val text: String,
    val bounds: OcrRect
)

/**
 * Pure Kotlin OCR post-processor that reconciles ML Kit OCR tokens against ground-truth
 * text from the Android Accessibility tree (e.g. fixing "triendly" -> "friendly", "l0cal" -> "local").
 */
object OcrTextCorrector {

    private val tokenRegex = Regex("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*")
    private val leadingPunctRegex = Regex("^[^\\p{L}\\p{N}]+")
    private val trailingPunctRegex = Regex("[^\\p{L}\\p{N}]+$")

    private val visualConfusionPairs: Set<Pair<Char, Char>> = setOf(
        'f' to 't', 't' to 'f',
        'l' to 'i', 'i' to 'l',
        'l' to '1', '1' to 'l',
        'i' to '1', '1' to 'i',
        'o' to '0', '0' to 'o',
        's' to '5', '5' to 's',
        'c' to 'e', 'e' to 'c',
        'n' to 'h', 'h' to 'n',
        'b' to 'h', 'h' to 'b',
        'g' to 'q', 'q' to 'g',
        'r' to 'n', 'n' to 'r',
        'u' to 'v', 'v' to 'u',
        'z' to '2', '2' to 'z',
        'b' to '6', '6' to 'b',
        'g' to '9', '9' to 'g',
        'p' to 'b', 'b' to 'p'
    )

    private data class CandidateToken(
        val text: String,
        val lower: String,
        val prevLower: String?,
        val nextLower: String?
    )

    /**
     * Reconciles all words inside [doc] against [nodes] extracted from the Accessibility tree.
     * Rebuilds [OcrLine.text] and [OcrBlock.text] when any word is corrected so context sentences are clean.
     */
    fun reconcile(doc: OcrDocument, nodes: List<AccessibilityTextNode>): OcrDocument {
        if (doc.blocks.isEmpty() || nodes.isEmpty()) return doc

        // Pre-tokenize each node once with neighbor context
        val nodeWithTokens = nodes.mapNotNull { node ->
            val raw = node.text.trim()
            if (raw.isBlank()) return@mapNotNull null
            val rawTokens = tokenRegex.findAll(raw).map { it.value }.toList()
            if (rawTokens.isEmpty()) return@mapNotNull null
            val candidates = rawTokens.mapIndexed { idx, tok ->
                CandidateToken(
                    text = tok,
                    lower = tok.lowercase(),
                    prevLower = rawTokens.getOrNull(idx - 1)?.lowercase(),
                    nextLower = rawTokens.getOrNull(idx + 1)?.lowercase()
                )
            }
            node.bounds to candidates
        }
        if (nodeWithTokens.isEmpty()) return doc

        val updatedBlocks = doc.blocks.map { block ->
            var blockChanged = false
            val updatedLines = block.lines.map { line ->
                var lineChanged = false
                val updatedWords = line.words.mapIndexed { wIdx, word ->
                    val cx = word.box.centerX
                    val cy = word.box.centerY
                    val candidates = nodeWithTokens
                        .filter { (bounds, _) -> bounds.expanded(24f).contains(cx, cy) }
                        .flatMap { it.second }

                    if (candidates.isEmpty()) return@mapIndexed word

                    val prevOcrLower = line.words.getOrNull(wIdx - 1)?.let { coreWord(it.text).lowercase() }
                    val nextOcrLower = line.words.getOrNull(wIdx + 1)?.let { coreWord(it.text).lowercase() }

                    val corrected = reconcileSingleWord(
                        rawOcr = word.text,
                        candidates = candidates,
                        prevOcrLower = prevOcrLower,
                        nextOcrLower = nextOcrLower
                    )

                    if (corrected != word.text) {
                        lineChanged = true
                        blockChanged = true
                        word.copy(text = corrected)
                    } else {
                        word
                    }
                }
                if (lineChanged) {
                    line.copy(
                        text = updatedWords.joinToString(" ") { it.text },
                        words = updatedWords
                    )
                } else {
                    line
                }
            }
            if (blockChanged) {
                block.copy(
                    text = updatedLines.joinToString("\n") { it.text },
                    lines = updatedLines
                )
            } else {
                block
            }
        }

        return doc.copy(blocks = updatedBlocks)
    }

    private fun reconcileSingleWord(
        rawOcr: String,
        candidates: List<CandidateToken>,
        prevOcrLower: String?,
        nextOcrLower: String?
    ): String {
        val leading = leadingPunctRegex.find(rawOcr)?.value.orEmpty()
        val trailing = trailingPunctRegex.find(rawOcr)?.value.orEmpty()
        val core = rawOcr.removePrefix(leading).removeSuffix(trailing)
        if (core.length < 2) return rawOcr
        val coreLower = core.lowercase()

        // Exact match -> preserve original OCR casing/punctuation (already accurate)
        val exact = candidates.firstOrNull { it.lower == coreLower }
        if (exact != null) {
            return rawOcr
        }

        val maxLenLimit = when {
            core.length <= 2 -> 0.6f
            core.length <= 5 -> 1.1f
            else -> 2.1f
        }

        var bestCandidate: CandidateToken? = null
        var bestScore = Float.MAX_VALUE
        var bestNeighborMatch = -1

        for (cand in candidates) {
            if (kotlin.math.abs(cand.lower.length - coreLower.length) > 2) continue
            val dist = visualLevenshtein(coreLower, cand.lower)
            val maxLen = max(coreLower.length, cand.lower.length).toFloat()
            val normalized = dist / maxLen

            if (dist <= maxLenLimit && normalized <= 0.34f) {
                var neighborMatch = 0
                if (prevOcrLower != null && cand.prevLower == prevOcrLower) neighborMatch++
                if (nextOcrLower != null && cand.nextLower == nextOcrLower) neighborMatch++

                val isBetter = when {
                    dist < bestScore - 0.05f -> true
                    kotlin.math.abs(dist - bestScore) <= 0.05f && neighborMatch > bestNeighborMatch -> true
                    else -> false
                }
                if (isBetter) {
                    bestScore = dist
                    bestCandidate = cand
                    bestNeighborMatch = neighborMatch
                }
            }
        }

        if (bestCandidate == null) return rawOcr
        val matchedText = preserveCasingStyle(core, bestCandidate.text)
        return "$leading$matchedText$trailing"
    }

    private fun coreWord(raw: String): String {
        return raw.replace(leadingPunctRegex, "").replace(trailingPunctRegex, "")
    }

    private fun preserveCasingStyle(ocrCore: String, truthCore: String): String {
        return when {
            ocrCore.all { it.isUpperCase() } && ocrCore.length > 1 -> truthCore.uppercase()
            ocrCore.firstOrNull()?.isUpperCase() == true && truthCore.firstOrNull()?.isLowerCase() == true ->
                truthCore.replaceFirstChar { it.uppercase() }
            else -> truthCore
        }
    }

    /**
     * Weighted Levenshtein distance giving reduced cost (0.5) to common OCR visual confusions
     * such as f↔t, l↔i↔1, o↔0, c↔e, n↔h, plus multi-char ligature confusions rn↔m and cl↔d.
     */
    internal fun visualLevenshtein(a: String, b: String): Float {
        if (a == b) return 0f
        if (a.isEmpty()) return b.length.toFloat()
        if (b.isEmpty()) return a.length.toFloat()

        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { FloatArray(n + 1) }
        for (i in 0..m) dp[i][0] = i.toFloat()
        for (j in 0..n) dp[0][j] = j.toFloat()

        for (i in 1..m) {
            for (j in 1..n) {
                val ca = a[i - 1]
                val cb = b[j - 1]
                val subCost = when {
                    ca == cb -> 0f
                    (ca to cb) in visualConfusionPairs -> 0.5f
                    else -> 1f
                }

                var best = min(
                    min(dp[i - 1][j] + 1f, dp[i][j - 1] + 1f),
                    dp[i - 1][j - 1] + subCost
                )

                // Handle common multi-character OCR confusions: rn <-> m, cl <-> d
                if (i >= 2 && a[i - 2] == 'r' && ca == 'n' && cb == 'm') {
                    best = min(best, dp[i - 2][j - 1] + 0.5f)
                }
                if (j >= 2 && b[j - 2] == 'r' && cb == 'n' && ca == 'm') {
                    best = min(best, dp[i - 1][j - 2] + 0.5f)
                }
                if (i >= 2 && a[i - 2] == 'c' && ca == 'l' && cb == 'd') {
                    best = min(best, dp[i - 2][j - 1] + 0.5f)
                }
                if (j >= 2 && b[j - 2] == 'c' && cb == 'l' && ca == 'd') {
                    best = min(best, dp[i - 1][j - 2] + 0.5f)
                }

                dp[i][j] = best
            }
        }
        return dp[m][n]
    }
}
